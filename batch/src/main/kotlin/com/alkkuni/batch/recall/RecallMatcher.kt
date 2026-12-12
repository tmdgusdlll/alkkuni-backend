package com.alkkuni.batch.recall

import com.alkkuni.core.product.repository.ProductRepository
import com.alkkuni.core.recall.entity.Recall
import com.alkkuni.core.recall.repository.RecallRepository
import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import java.time.Clock
import java.time.LocalDateTime

/**
 * 건강기능식품 회수를 제품에 연결한다(PLANNING.md "회수 매칭·알림"). 서랍은 보지 않는다. 받을 사람은 발송 batch가 매일 다시 계산한다.
 *
 * - 신고번호가 같은 제품이 있으면 자동 연결(AUTO_MATCHED).
 * - 없으면 제품명 trigram 유사도 [MIN_SCORE] 이상 상위 [MAX_CANDIDATES]개를 후보로 남긴다(PENDING_REVIEW, 없으면 NO_MATCH).
 *   이름으로는 자동 연결하지 않는다. 유사도 1.00이어도 같은 이름이 여러 회사에 있고, 0.60인 다른 제품도 있다.
 *
 * 관리자가 연결을 해제한 짝(후보 REJECTED)은 번호가 같아도 다시 자동 연결하지 않는다(PR ④).
 * 연결된 회수(자동·확정)는 다시 보지 않는다. 검수 대기·후보 없음은 매일 다시 맞춘다(그사이 제품이 적재될 수 있다).
 * 후보는 (회수, 제품) 유니크라 다시 넣어도 늘지 않고, 거절한 후보도 되살아나지 않는다. 몇 번 돌려도 결과가 같다.
 *
 * 건강기능식품 회수가 수십 건이라 한 건씩 맞춘다. 전체가 한 트랜잭션이다.
 */
@Service
class RecallMatcher(
    private val recallRepository: RecallRepository,
    private val productRepository: ProductRepository,
    private val jdbc: JdbcTemplate,
    private val clock: Clock,
) {
    data class Result(val autoMatched: Int, val pendingReview: Int, val noMatch: Int)

    @Transactional
    fun match(): Result {
        val startedAt = LocalDateTime.now(clock)
        val targets = recallRepository.findMatchTargets(Recall.HEALTH_FUNCTIONAL_FOOD)
        val byReportNo = productRepository.findAllByReportNoIn(targets.mapNotNull { it.reportNo }).associateBy { it.reportNo }

        var auto = 0
        var pending = 0
        var none = 0
        val autoMatched = mutableListOf<Pair<Recall, Long>>()
        for (recall in targets) {
            // 관리자가 연결을 해제한 짝(REJECTED)은 번호가 같아도 다시 붙이지 않고 후보 검수로 보낸다(PR ④)
            val product = recall.reportNo?.let(byReportNo::get)?.takeUnless { isRejected(requireNotNull(recall.id), requireNotNull(it.id)) }
            if (product != null) {
                autoMatched += recall to requireNotNull(product.id)
                // 검수 대기였다면 남은 후보는 의미가 없다. 남겨 두면 검수 목록에 떠서, 수락하면 자동 연결을 덮는다
                jdbc.update("DELETE FROM recall_match_candidate WHERE recall_id = ? AND status = 'PENDING'", recall.id)
                auto++
                continue
            }
            val hasCandidates = addCandidates(recall, startedAt)
            recall.needsReview(hasCandidates)
            if (hasCandidates) pending++ else none++
        }
        // 연결 시각은 일을 다 마친 뒤(커밋 직전)에 찍는다. 발송 batch는 이 시각 전에 담긴 서랍에만 메일을 보내는데,
        // 작업 시작 시각을 찍으면 그 뒤 커밋 전까지(상세 화면에 회수가 아직 안 보이는 동안) 담은 회원이 메일과 화면 경고를 모두 놓친다.
        // ponytail: 이 시각과 커밋 사이 수 ms는 남는다. 서랍 담기와 그 순간이 겹칠 일은 사실상 없어 따로 막지 않는다
        val matchedAt = LocalDateTime.now(clock)
        autoMatched.forEach { (recall, productId) -> recall.autoMatch(productId, matchedAt) }
        return Result(auto, pending, none)
    }

    private fun isRejected(recallId: Long, productId: Long): Boolean = jdbc.queryForObject(
        "SELECT EXISTS (SELECT 1 FROM recall_match_candidate WHERE recall_id = ? AND product_id = ? AND status = 'REJECTED')",
        Boolean::class.java, recallId, productId,
    )!!

    /** 후보를 더하고, 사람이 아직 보지 않은(PENDING) 후보가 남아 있는지 돌려준다. */
    private fun addCandidates(recall: Recall, at: LocalDateTime): Boolean {
        val id = requireNotNull(recall.id)
        // `%`(기본 0.3)로 trigram 인덱스(idx_product_name_trgm)를 탄 뒤 0.4로 거른다.
        // 회수 업체는 판매사라 제조사와 유사도가 0~0.3이다. 거르지 않고 순위에만 조금 더한다.
        jdbc.update(
            """
            INSERT INTO recall_match_candidate (recall_id, product_id, score, status, created_at)
            SELECT ?, c.id, round(c.score::numeric, 3), 'PENDING', ?
            FROM (
                SELECT p.id, similarity(p.name, ?::text) AS score,
                       similarity(p.name, ?::text) + $MANUFACTURER_WEIGHT * coalesce(similarity(p.manufacturer, ?::text), 0) AS rank
                FROM product p
                WHERE p.name % ?::text AND similarity(p.name, ?::text) >= $MIN_SCORE
                  -- 거절한 후보가 상위 자리를 차지하면 그다음 후보가 영영 올라오지 못한다.
                  -- 대기 중(PENDING) 후보는 빼지 않는다. 빼면 실행마다 다음 5개가 더해진다
                  AND NOT EXISTS (
                      SELECT 1 FROM recall_match_candidate x
                      WHERE x.recall_id = ? AND x.product_id = p.id AND x.status = 'REJECTED'
                  )
                ORDER BY rank DESC, p.id
                LIMIT $MAX_CANDIDATES
            ) c
            ON CONFLICT (recall_id, product_id) DO NOTHING
            """.trimIndent(),
            id, at, recall.productName, recall.productName, recall.manufacturer, recall.productName, recall.productName, id,
        )
        return jdbc.queryForObject(
            "SELECT EXISTS (SELECT 1 FROM recall_match_candidate WHERE recall_id = ? AND status = 'PENDING')",
            Boolean::class.java, id,
        )!!
    }

    companion object {
        // 후보 기준. 로컬 측정(2026-12-09)에서 맞는 짝은 모두 0.5 이상이었다. 놓치지 않는 쪽으로 낮춰 둔다
        const val MIN_SCORE = 0.4
        const val MAX_CANDIDATES = 5

        // ponytail: 제조사 가점 비중은 감으로 정했다(이름 유사도가 같을 때 순서를 가르는 정도). 검수 데이터가 쌓이면 다시 잰다
        const val MANUFACTURER_WEIGHT = 0.1
    }
}
