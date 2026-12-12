package com.alkkuni.api.admin

import com.alkkuni.api.common.ApiException
import com.alkkuni.api.common.ErrorCode
import com.alkkuni.core.recall.entity.Recall
import com.alkkuni.core.recall.enums.RecallMatchStatus
import com.alkkuni.core.recall.repository.RecallRepository
import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.security.access.prepost.PreAuthorize
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import java.time.Clock
import java.time.LocalDateTime

/**
 * 관리자 회수 검수(PLANNING.md "회수 매칭·알림" PR ④). 후보 수락·거절과 연결 해제.
 *
 * - 회수 행을 잠그고(findByIdForUpdate) 후보 상태를 잠근 뒤에 다시 읽는다. 새벽 매칭 batch·다른 탭과 겹쳐도 최신 상태로 판단한다.
 * - 조건이 안 맞으면(이미 처리됨) 409. 화면이 오래 열려 있다가 누른 경우다.
 * - 바꾼 내용은 같은 트랜잭션에서 감사 로그로 남긴다.
 * - 알림은 따로 건드리지 않는다. 발송 batch가 매일 recall.product_id로 대상을 다시 계산한다(수락은 다음 09:00 대상, 해제는 대기 알림이 지워진다).
 *
 * 후보 테이블은 batch(RecallMatcher)와 같이 JDBC로 다룬다.
 */
@Service
@PreAuthorize("hasRole('ADMIN')")
class AdminRecallService(
    private val recallRepository: RecallRepository,
    private val jdbc: JdbcTemplate,
    private val auditLogger: AdminAuditLogger,
    private val clock: Clock,
) {
    // ponytail: 페이지 없이 전부 준다. 건강기능식품 회수 수십 건 기준, 수백 건이 되면 페이지를 둔다
    @Transactional(readOnly = true)
    fun list(filter: AdminRecallFilter): AdminRecallListResponse {
        val statuses = when (filter) {
            AdminRecallFilter.PENDING_REVIEW -> listOf(RecallMatchStatus.PENDING_REVIEW)
            AdminRecallFilter.NO_MATCH -> listOf(RecallMatchStatus.NO_MATCH)
            AdminRecallFilter.LINKED -> listOf(RecallMatchStatus.AUTO_MATCHED, RecallMatchStatus.CONFIRMED)
        }.map { it.name }.toTypedArray()

        val recalls = jdbc.query(
            """
            SELECT r.id, r.product_name, r.manufacturer, r.report_no, r.reason, r.expiry_text, r.registered_at, r.grade,
                   r.list_status, r.match_status, r.matched_at,
                   p.id AS p_id, p.name AS p_name, p.manufacturer AS p_manufacturer, p.report_no AS p_report_no
            FROM recall r
            LEFT JOIN product p ON p.id = r.product_id
            WHERE r.product_type = ? AND r.match_status = ANY (?)
            ORDER BY r.registered_at DESC NULLS LAST, r.id DESC
            """.trimIndent(),
            { rs, _ ->
                AdminRecallItem(
                    id = rs.getLong("id"),
                    productName = rs.getString("product_name"),
                    manufacturer = rs.getString("manufacturer"),
                    reportNo = rs.getString("report_no"),
                    reason = rs.getString("reason"),
                    expiryText = rs.getString("expiry_text"),
                    registeredAt = rs.getObject("registered_at", LocalDateTime::class.java),
                    grade = rs.getString("grade"),
                    listStatus = rs.getString("list_status"),
                    matchStatus = rs.getString("match_status"),
                    matchedAt = rs.getObject("matched_at", LocalDateTime::class.java),
                    linkedProduct = (rs.getObject("p_id") as Long?)?.let {
                        AdminProductRef(it, rs.getString("p_name"), rs.getString("p_manufacturer"), rs.getString("p_report_no"))
                    },
                    candidates = emptyList(),
                )
            },
            Recall.HEALTH_FUNCTIONAL_FOOD, statuses,
        )
        if (recalls.isEmpty()) return AdminRecallListResponse(recalls)

        val candidates = jdbc.query(
            """
            SELECT c.id, c.recall_id, c.score, p.id AS p_id, p.name, p.manufacturer, p.report_no
            FROM recall_match_candidate c
            JOIN product p ON p.id = c.product_id
            WHERE c.recall_id = ANY (?) AND c.status = 'PENDING'
            ORDER BY c.score DESC, c.id
            """.trimIndent(),
            { rs, _ ->
                rs.getLong("recall_id") to AdminCandidate(
                    rs.getLong("id"),
                    rs.getBigDecimal("score"),
                    AdminProductRef(rs.getLong("p_id"), rs.getString("name"), rs.getString("manufacturer"), rs.getString("report_no")),
                )
            },
            recalls.map { it.id }.toTypedArray(),
        ).groupBy({ it.first }, { it.second })

        return AdminRecallListResponse(recalls.map { it.copy(candidates = candidates[it.id].orEmpty()) })
    }

    @Transactional
    fun accept(adminId: Long, candidateId: Long) {
        val (recall, candidate) = lockCandidate(candidateId)
        val before = recall.snapshot() + candidate.snapshot()

        jdbc.update("UPDATE recall_match_candidate SET status = 'ACCEPTED' WHERE id = ?", candidate.id)
        // 남겨 두면 검수 목록에 떠서 확정 연결을 덮을 수 있다(자동 연결 때와 같은 처리)
        jdbc.update("DELETE FROM recall_match_candidate WHERE recall_id = ? AND status = 'PENDING'", recall.id)
        recall.confirm(candidate.productId, LocalDateTime.now(clock))

        auditLogger.record(adminId, ACCEPT, recall.id!!, before, recall.snapshot() + candidate.snapshot("ACCEPTED"))
    }

    @Transactional
    fun reject(adminId: Long, candidateId: Long) {
        val (recall, candidate) = lockCandidate(candidateId)
        val before = recall.snapshot() + candidate.snapshot()

        jdbc.update("UPDATE recall_match_candidate SET status = 'REJECTED' WHERE id = ?", candidate.id)
        recall.needsReview(hasPendingCandidates(recall.id!!))

        auditLogger.record(adminId, REJECT, recall.id!!, before, recall.snapshot() + candidate.snapshot("REJECTED"))
    }

    @Transactional
    fun unlink(adminId: Long, recallId: Long) {
        val recall = recallRepository.findByIdForUpdate(recallId) ?: throw ApiException(ErrorCode.NOT_FOUND)
        if (!recall.isLinked) throw ApiException(ErrorCode.ADMIN_ALREADY_PROCESSED)
        val before = recall.snapshot()
        val productId = requireNotNull(recall.productId)

        // 이 짝을 거절로 남긴다. 매칭 batch가 신고번호로 다시 자동 연결하지 않고, 후보로도 다시 올리지 않는다.
        // 수락했던 후보(ACCEPTED)가 있으면 그 행을 거절로 바꾼다. 유사도는 알 수 없어 0으로 둔다(번호 일치 자동 연결은 후보 행이 없다)
        jdbc.update(
            """
            INSERT INTO recall_match_candidate (recall_id, product_id, score, status, created_at)
            VALUES (?, ?, 0, 'REJECTED', ?)
            ON CONFLICT (recall_id, product_id) DO UPDATE SET status = 'REJECTED'
            """.trimIndent(),
            recallId, productId, LocalDateTime.now(clock),
        )
        // 보내지 못한 알림(FAILED)을 지운다. 알림은 (회원, 회수) 유니크라 남겨 두면 맞는 제품에 다시 연결해도 그 회원에게 새 알림이 생기지 않는다.
        // 보낸 알림(SENT)은 남긴다. 그 회원은 이 회수 메일을 이미 받았고, 같은 회수를 두 번 보내지 않는다(PR #95 리뷰).
        // PENDING은 발송 batch가 보내기 직전 조건을 다시 보고 지운다
        jdbc.update("DELETE FROM notification WHERE recall_id = ? AND status = 'FAILED'", recallId)
        recall.unlink(hasPendingCandidates(recallId))

        auditLogger.record(adminId, UNLINK, recallId, before, recall.snapshot())
    }

    private data class Candidate(val id: Long, val recallId: Long, val productId: Long, val status: String) {
        fun snapshot(status: String = this.status): Map<String, Any?> = mapOf("candidateId" to id, "candidateStatus" to status)
    }

    // 후보 → 회수를 찾아 회수를 잠그고, 잠근 뒤 후보를 다시 읽어 아직 대기인지 본다
    private fun lockCandidate(candidateId: Long): Pair<Recall, Candidate> {
        val recallId = findCandidate(candidateId)?.recallId ?: throw ApiException(ErrorCode.NOT_FOUND)
        val recall = recallRepository.findByIdForUpdate(recallId) ?: throw ApiException(ErrorCode.NOT_FOUND)
        val candidate = findCandidate(candidateId) ?: throw ApiException(ErrorCode.ADMIN_ALREADY_PROCESSED)
        if (candidate.status != "PENDING" || recall.matchStatus != RecallMatchStatus.PENDING_REVIEW) {
            throw ApiException(ErrorCode.ADMIN_ALREADY_PROCESSED)
        }
        return recall to candidate
    }

    private fun findCandidate(id: Long): Candidate? = jdbc.query(
        "SELECT id, recall_id, product_id, status FROM recall_match_candidate WHERE id = ?",
        { rs, _ -> Candidate(rs.getLong(1), rs.getLong(2), rs.getLong(3), rs.getString(4)) },
        id,
    ).singleOrNull()

    private fun hasPendingCandidates(recallId: Long): Boolean = jdbc.queryForObject(
        "SELECT EXISTS (SELECT 1 FROM recall_match_candidate WHERE recall_id = ? AND status = 'PENDING')",
        Boolean::class.java, recallId,
    )!!

    private fun Recall.snapshot(): Map<String, Any?> =
        mapOf("productId" to productId, "matchStatus" to matchStatus?.name, "matchedAt" to matchedAt)

    companion object {
        const val ACCEPT = "RECALL_CANDIDATE_ACCEPT"
        const val REJECT = "RECALL_CANDIDATE_REJECT"
        const val UNLINK = "RECALL_UNLINK"
    }
}
