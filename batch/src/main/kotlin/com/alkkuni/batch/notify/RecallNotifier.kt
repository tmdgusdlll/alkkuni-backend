package com.alkkuni.batch.notify

import org.slf4j.LoggerFactory
import org.springframework.beans.factory.annotation.Value
import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.stereotype.Service
import java.time.Clock
import java.time.LocalDateTime

/**
 * 회수 알림을 계산해 보낸다(PLANNING.md "회수 매칭·알림" ③④, ADR-007 수정).
 *
 * 1. 대상 계산: 연결된 LISTED 회수 × 그 제품을 회수 전에 담은 서랍 × 알림 주소를 확정하고 알림을 켠 회원 → PENDING.
 *    (회원, 회수) 유니크라 매일 다시 넣어도 늘지 않고, 이미 보낸 알림도 되살아나지 않는다.
 * 2. 그사이 조건에서 빠진 대기 알림(알림 끔·주소 확정 풀림·서랍에서 뺌·회수 목록에서 빠짐)은 지운다.
 *    나중에 다시 조건을 채우면 다음 날 다시 들어온다.
 * 3. 남은 PENDING을 회원의 지금 주소로 보낸다. 한 통마다 따로 커밋해서, 도중에 죽어도 보낸 메일을 다시 보내지 않는다.
 *    일시 오류는 다음 날 다시(3번째 FAILED). SES가 발송 자체를 거부하면([MailRejectedException]) 상태를 두고 그날 멈춘다.
 *    보낸 뒤 SENT로 바꾸므로 그 사이에 죽으면 드물게 한 통이 중복된다(최소 한 번).
 *
 * 실패해도 예외를 던지지 않고 건수로 돌려준다. 작업을 실패로 남길지는 [NotifyRecallsJob]이 정한다.
 */
@Service
class RecallNotifier(
    private val jdbc: JdbcTemplate,
    private val sender: MailSender,
    private val clock: Clock,
    @Value("\${alkkuni.front-url}") private val frontUrl: String,
) {
    data class Result(val sent: Int, val retrying: Int, val failed: Int)

    private class Pending(
        val id: Long,
        val email: String,
        val productId: Long,
        val productName: String,
        val reason: String?,
        val expiryText: String?,
    )

    fun notifyAll(): Result {
        jdbc.update(
            """
            INSERT INTO notification (member_id, recall_id, status, attempts, created_at)
            SELECT e.member_id, e.recall_id, 'PENDING', 0, ? FROM ($ELIGIBLE) e
            ON CONFLICT (member_id, recall_id) DO NOTHING
            """.trimIndent(),
            LocalDateTime.now(clock),
        )
        val dropped = jdbc.update(
            """
            DELETE FROM notification n
            WHERE n.status = 'PENDING'
              AND NOT EXISTS (SELECT 1 FROM ($ELIGIBLE) e WHERE e.member_id = n.member_id AND e.recall_id = n.recall_id)
            """.trimIndent(),
        )
        if (dropped > 0) log.info("조건에서 빠진 대기 알림 {}건을 지웠다", dropped)

        var sent = 0
        var retrying = 0
        var failed = 0
        for (p in pending()) {
            val now = LocalDateTime.now(clock)
            // try에는 발송만 넣는다. SES가 받은 뒤 SENT 저장이 실패하면 발송 실패로 세지 않고 작업을 멈춘다(PR #94 리뷰)
            try {
                sender.send(p.email, subject(p), body(p))
            } catch (ex: MailRejectedException) {
                // 계정 문제(샌드박스·발신자 미인증)라 다른 회원도 다 거부된다. 상태를 그대로 두고 멈춰 고친 뒤 다시 보낸다
                log.error("SES가 발송을 거부해 회수 알림을 멈춘다(notification id={}, 보냄 {}건): {}", p.id, sent, ex.message)
                throw ex
            } catch (ex: Exception) {
                // 로그에 주소를 남기지 않는다. SES 예외는 MailSender가 주소 없는 메시지로 바꿔 둔다.
                // 목록을 읽은 뒤 탈퇴했으면(CASCADE) 행이 없어 결과가 비고, 그 건은 건너뛴다
                val status = jdbc.queryForList(
                    """
                    UPDATE notification
                    SET attempts = attempts + 1, last_attempt_at = ?,
                        status = CASE WHEN attempts + 1 >= $MAX_ATTEMPTS THEN 'FAILED' ELSE 'PENDING' END
                    WHERE id = ? RETURNING status
                    """.trimIndent(),
                    String::class.java, now, p.id,
                ).firstOrNull() ?: continue
                log.warn("회수 알림 발송 실패(notification id={}, 결과 {}): {}", p.id, status, ex.message)
                if (status == "FAILED") failed++ else retrying++
                continue
            }
            jdbc.update(
                "UPDATE notification SET status = 'SENT', attempts = attempts + 1, last_attempt_at = ?, sent_at = ? WHERE id = ?",
                now, now, p.id,
            )
            sent++
        }
        return Result(sent, retrying, failed)
    }

    private fun pending(): List<Pending> = jdbc.query(
        """
        SELECT n.id, m.email, p.id AS product_id, p.name, r.reason, r.expiry_text
        FROM notification n
        JOIN member m ON m.id = n.member_id
        JOIN recall r ON r.id = n.recall_id
        JOIN product p ON p.id = r.product_id
        WHERE n.status = 'PENDING'
        ORDER BY n.id
        """.trimIndent(),
    ) { rs, _ ->
        Pending(
            rs.getLong("id"), rs.getString("email"), rs.getLong("product_id"), rs.getString("name"),
            rs.getString("reason"), rs.getString("expiry_text"),
        )
    }

    private fun subject(p: Pending) = "[알꾼이] 서랍에 담은 제품이 회수 대상이에요: ${p.productName}"

    // 회수는 특정 생산분만 대상인데 회원이 가진 생산분은 모른다. 소비기한 원문을 보여 주고 확인을 부탁한다.
    // 소비기한 형식이 제각각(2027.11.1, 20270811, 제조일로부터 24개월)이라 날짜로 바꾸지 않는다
    private fun body(p: Pending): String {
        val check = p.expiryText?.takeIf { it.isNotBlank() }
            ?.let { "갖고 계신 제품의 소비기한이 $it 이면 섭취를 멈추고 구입처에 문의하세요." }
            ?: "회수 대상 소비기한이 공지에 없어요. 제품 상세의 회수 이력을 확인하고, 해당되면 섭취를 멈추고 구입처에 문의하세요."
        return """
            |서랍에 담아 두신 제품에 식약처 회수·판매중지가 등록됐어요.
            |
            |제품: ${p.productName}
            |회수 사유: ${p.reason?.takeIf { it.isNotBlank() } ?: "공지에 없음"}
            |대상 소비기한: ${p.expiryText?.takeIf { it.isNotBlank() } ?: "공지에 없음"}
            |
            |회수는 특정 생산분만 대상이에요. $check
            |
            |제품 상세: ${frontUrl}products/${p.productId}
            |
            |알꾼이에서 회수 알림을 받기로 한 주소로 보낸 메일입니다. 알림 끄기: ${frontUrl}my/alerts
        """.trimMargin()
    }

    companion object {
        private val log = LoggerFactory.getLogger(RecallNotifier::class.java)

        // 하루 한 번 도니 세 번째 실패가 사흘째다
        const val MAX_ATTEMPTS = 3

        // 보낼 (회원, 회수). 주소는 회원이 확정한 것만(email_verified AND email_from_user, PLANNING.md "인증").
        // 회수 뒤에 담은 서랍(created_at > matched_at)은 메일 없이 상세 화면 경고만 본다
        private val ELIGIBLE = """
            SELECT d.member_id, r.id AS recall_id
            FROM recall r
            JOIN drawer_item d ON d.product_id = r.product_id
            JOIN member m ON m.id = d.member_id
            WHERE r.list_status = 'LISTED'
              AND d.created_at <= r.matched_at
              AND m.email IS NOT NULL AND m.email_verified AND m.email_from_user AND m.recall_alert_enabled
        """.trimIndent()
    }
}
