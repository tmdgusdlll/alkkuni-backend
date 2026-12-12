package com.alkkuni.batch.notify

import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.test.context.SpringBootTest
import org.springframework.boot.test.context.TestConfiguration
import org.springframework.boot.testcontainers.service.connection.ServiceConnection
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Primary
import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.test.context.ActiveProfiles
import org.testcontainers.junit.jupiter.Container
import org.testcontainers.junit.jupiter.Testcontainers
import org.testcontainers.postgresql.PostgreSQLContainer
import java.time.LocalDateTime
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

// 규칙: PLANNING.md "회수 매칭·알림" 대상 계산(③)·발송(④)
@SpringBootTest(
    properties = [
        "spring.flyway.locations=filesystem:../api/src/main/resources/db/migration",
        "foodsafety.api-key=test-key",
    ],
)
@Testcontainers
@ActiveProfiles("test")
class RecallNotifierTest(
    @Autowired private val notifier: RecallNotifier,
    @Autowired private val sender: FakeSender,
    @Autowired private val jdbc: JdbcTemplate,
) {
    companion object {
        @Container
        @ServiceConnection
        val postgres = PostgreSQLContainer("postgres:17")
    }

    /** 보낸 메일을 모으고, 주소별로 정한 예외를 던진다. */
    class FakeSender : MailSender {
        val sent = mutableListOf<Pair<String, String>>()
        val failures = mutableMapOf<String, () -> Exception>()

        override fun send(to: String, subject: String, text: String) {
            failures[to]?.let { throw it() }
            sent += to to text
        }
    }

    @TestConfiguration
    class SenderConfig {
        @Bean
        @Primary
        fun fakeSender() = FakeSender()
    }

    private val matchedAt = LocalDateTime.of(2026, 12, 12, 4, 30)
    private var seq = 0

    @BeforeEach
    fun clean() {
        jdbc.execute("TRUNCATE notification, drawer_item, recall, product, member CASCADE")
        sender.sent.clear()
        sender.failures.clear()
    }

    @Test
    fun `확정한 주소로 알림을 켠 회원이 회수 전에 담은 제품이면 보낸다`() {
        val product = product("메타그린 슬림업")
        recall(product, expiry = "2027.11.1")
        drawer(member("a@x.com"), product)

        val result = notifier.notifyAll()

        assertEquals(listOf("a@x.com"), sender.sent.map { it.first })
        val text = sender.sent.single().second
        assertTrue("메타그린 슬림업" in text && "2027.11.1" in text && "/products/$product" in text && "/my/alerts" in text, text)
        assertEquals(listOf("SENT"), statuses())
        assertEquals(RecallNotifier.Result(sent = 1, retrying = 0, failed = 0), result)
    }

    @Test
    fun `조건 하나라도 어긋나면 보내지 않는다`() {
        val product = product("메타그린 슬림업")
        recall(product)
        drawer(member("unverified@x.com", verified = false), product)
        drawer(member("provider@x.com", fromUser = false), product) // 처음 한 번 확정 전
        drawer(member("off@x.com", alertEnabled = false), product)
        drawer(member(null), product)
        drawer(member("late@x.com"), product, createdAt = matchedAt.plusMinutes(1)) // 회수 뒤에 담음(화면 경고만)
        val delisted = product("다른 제품")
        recall(delisted, listStatus = "DELISTED")
        drawer(member("delisted@x.com"), delisted)
        val unmatched = product("연결 안 된 제품")
        recall(null)
        drawer(member("unmatched@x.com"), unmatched)

        notifier.notifyAll()

        assertEquals(emptyList(), sender.sent)
        assertEquals(emptyList(), statuses())
    }

    @Test
    fun `다시 돌려도 이미 보낸 알림은 또 보내지 않는다`() {
        val product = product("메타그린 슬림업")
        recall(product)
        drawer(member("a@x.com"), product)

        notifier.notifyAll()
        notifier.notifyAll()

        assertEquals(1, sender.sent.size)
    }

    @Test
    fun `보내기 전에 알림을 끄거나 서랍에서 빼면 대기 알림을 지운다`() {
        val product = product("메타그린 슬림업")
        recall(product)
        val off = member("off@x.com")
        val removed = member("removed@x.com")
        drawer(off, product)
        drawer(removed, product)
        sender.failures["off@x.com"] = { RuntimeException("일시 오류") }
        sender.failures["removed@x.com"] = { RuntimeException("일시 오류") }
        runCatching { notifier.notifyAll() }
        assertEquals(listOf("PENDING", "PENDING"), statuses())
        sender.failures.clear()

        jdbc.update("UPDATE member SET recall_alert_enabled = false WHERE id = ?", off)
        jdbc.update("DELETE FROM drawer_item WHERE member_id = ?", removed)
        notifier.notifyAll()

        assertEquals(emptyList(), sender.sent)
        assertEquals(emptyList(), statuses())
    }

    @Test
    fun `보낼 때는 지금 주소로 보낸다`() {
        val product = product("메타그린 슬림업")
        recall(product)
        val member = member("old@x.com")
        drawer(member, product)
        sender.failures["old@x.com"] = { RuntimeException("일시 오류") }
        runCatching { notifier.notifyAll() }

        jdbc.update("UPDATE member SET email = 'new@x.com' WHERE id = ?", member)
        notifier.notifyAll()

        assertEquals(listOf("new@x.com"), sender.sent.map { it.first })
    }

    @Test
    fun `일시 오류는 다시 보내고 세 번째 실패하면 FAILED로 끝낸다`() {
        val product = product("메타그린 슬림업")
        recall(product)
        drawer(member("a@x.com"), product)
        sender.failures["a@x.com"] = { RuntimeException("일시 오류") }

        val first = runCatching { notifier.notifyAll() }
        runCatching { notifier.notifyAll() }
        assertEquals(listOf("PENDING"), statuses())
        runCatching { notifier.notifyAll() }

        assertTrue(first.isSuccess, "실패 판정은 작업(NotifyRecallsJob)이 결과로 한다")
        assertEquals(listOf("FAILED"), statuses())
        assertEquals(3, jdbc.queryForObject("SELECT attempts FROM notification", Int::class.java))
        notifier.notifyAll()
        assertEquals(emptyList(), sender.sent)
    }

    @Test
    fun `SES가 발송을 거부하면 그날은 멈추고 알림은 시도 횟수도 올리지 않고 남긴다`() {
        // 샌드박스·발신자 미인증이면 모든 주소가 거부된다. FAILED로 끝내면 운영 접근이 풀려도 다시 보내지 않는다(PR #94 리뷰)
        val product = product("메타그린 슬림업")
        recall(product)
        drawer(member("a@x.com"), product)
        drawer(member("b@x.com"), product)
        sender.failures["a@x.com"] = { MailRejectedException("발송 거부") }

        assertFailsWith<MailRejectedException> { notifier.notifyAll() }

        assertEquals(emptyList(), sender.sent)
        assertEquals(listOf("PENDING", "PENDING"), statuses())
        assertEquals(0, jdbc.queryForObject("SELECT max(attempts) FROM notification", Int::class.java))
        sender.failures.clear()
        notifier.notifyAll()
        assertEquals(2, sender.sent.size)
    }

    @Test
    fun `발송 도중 탈퇴한 회원의 실패는 건너뛰고 다음 회원에게 계속 보낸다`() {
        val product = product("메타그린 슬림업")
        recall(product)
        val leaving = member("leaving@x.com")
        drawer(leaving, product)
        drawer(member("next@x.com"), product)
        // 목록을 읽은 뒤 탈퇴(CASCADE로 알림 행도 지워짐)하고 발송은 일시 오류
        sender.failures["leaving@x.com"] = {
            jdbc.update("DELETE FROM member WHERE id = ?", leaving)
            RuntimeException("일시 오류")
        }

        val result = notifier.notifyAll()

        assertEquals(listOf("next@x.com"), sender.sent.map { it.first })
        assertEquals(RecallNotifier.Result(sent = 1, retrying = 0, failed = 0), result)
    }

    private fun statuses(): List<String> =
        jdbc.queryForList("SELECT status FROM notification ORDER BY status", String::class.java).filterNotNull()

    private fun member(
        email: String?,
        verified: Boolean = true,
        fromUser: Boolean = true,
        alertEnabled: Boolean = true,
    ): Long = jdbc.queryForObject(
        """
        INSERT INTO member (email, email_verified, email_from_user, recall_alert_enabled, role, created_at)
        VALUES (?, ?, ?, ?, 'USER', now()) RETURNING id
        """.trimIndent(),
        Long::class.java, email, verified, fromUser, alertEnabled,
    )!!

    private fun product(name: String): Long = jdbc.queryForObject(
        """
        INSERT INTO product (report_no, name, raw_material, parse_status, parser_version, status)
        VALUES (?, ?, false, 'NO_AMOUNT', 'test', 'ACTIVE') RETURNING id
        """.trimIndent(),
        Long::class.java, "P${seq++}", name,
    )!!

    private fun recall(productId: Long?, listStatus: String = "LISTED", expiry: String? = null): Long = jdbc.queryForObject(
        """
        INSERT INTO recall (source_seq, product_name, product_type, reason, expiry_text, list_status, first_seen_at, last_seen_at,
                            product_id, match_status, matched_at)
        VALUES (?, '회수 제품', '건강기능식품', '기준 규격 부적합', ?, ?, now(), now(), ?, ?, ?) RETURNING id
        """.trimIndent(),
        Long::class.java, "S${seq++}", expiry, listStatus, productId,
        productId?.let { "AUTO_MATCHED" } ?: "NO_MATCH", productId?.let { matchedAt },
    )!!

    private fun drawer(memberId: Long, productId: Long, createdAt: LocalDateTime = matchedAt.minusDays(1)) {
        jdbc.update(
            "INSERT INTO drawer_item (member_id, product_id, created_at) VALUES (?, ?, ?)",
            memberId, productId, createdAt,
        )
    }
}
