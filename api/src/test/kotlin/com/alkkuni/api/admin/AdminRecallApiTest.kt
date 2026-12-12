package com.alkkuni.api.admin

import com.alkkuni.api.auth.MemberLoginService
import com.alkkuni.api.auth.MemberOAuth2UserService
import com.alkkuni.api.auth.SocialProfile
import com.alkkuni.core.member.enums.AuthProvider
import com.alkkuni.core.recall.repository.RecallRepository
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.test.context.SpringBootTest
import org.springframework.boot.testcontainers.service.connection.ServiceConnection
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc
import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.transaction.support.TransactionTemplate
import org.springframework.security.core.authority.SimpleGrantedAuthority
import org.springframework.security.oauth2.core.user.DefaultOAuth2User
import org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf
import org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.oauth2Login
import org.springframework.test.context.ActiveProfiles
import org.springframework.test.web.servlet.MockMvc
import org.springframework.test.web.servlet.get
import org.springframework.test.web.servlet.post
import org.testcontainers.junit.jupiter.Container
import org.testcontainers.junit.jupiter.Testcontainers
import org.testcontainers.postgresql.PostgreSQLContainer
import java.time.LocalDateTime
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import kotlin.concurrent.thread
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNotNull
import kotlin.test.assertNull

// 관리자 회수 검수(PLANNING.md "회수 매칭·알림" PR ④). 수락·거절·연결 해제와 감사 로그를 실제 DB로 확인한다.
@SpringBootTest
@AutoConfigureMockMvc
@Testcontainers
@ActiveProfiles("test")
class AdminRecallApiTest(
    @Autowired private val mvc: MockMvc,
    @Autowired private val jdbc: JdbcTemplate,
    @Autowired private val loginService: MemberLoginService,
    @Autowired private val recallRepository: RecallRepository,
    @Autowired private val tx: TransactionTemplate,
) {
    companion object {
        @Container
        @ServiceConnection
        val postgres = PostgreSQLContainer("postgres:17")

        private const val HEALTH = "건강기능식품"
    }

    private var seq = 0
    private var adminId = 0L

    @BeforeEach
    fun clean() {
        jdbc.execute("TRUNCATE admin_audit_log, recall, recall_match_candidate, notification, product, product_ingredient, product_category, shopping_link, drawer_item, member CASCADE")
        adminId = loginService.login(SocialProfile(AuthProvider.KAKAO, "admin", null, false, null)).id!!
        jdbc.update("UPDATE member SET role = 'ADMIN' WHERE id = ?", adminId)
    }

    @Test
    fun `일반 회원은 403이고 아무것도 바뀌지 않는다`() {
        val recall = recall("멀티비타민")
        val candidate = candidate(recall, product("멀티비타민"))

        mvc.post("/api/admin/recall-candidates/$candidate/accept") { with(user()); with(csrf()) }.andExpect {
            status { isForbidden() }
            jsonPath("$.error.code") { value("FORBIDDEN") }
        }
        assertEquals("PENDING", candidateStatus(candidate))
        assertEquals(0, auditCount())
    }

    @Test
    fun `비로그인은 401이다`() {
        val candidate = candidate(recall("멀티비타민"), product("멀티비타민"))
        mvc.post("/api/admin/recall-candidates/$candidate/accept") { with(csrf()) }.andExpect { status { isUnauthorized() } }
    }

    @Test
    fun `CSRF 없는 수락은 403이다`() {
        val candidate = candidate(recall("멀티비타민"), product("멀티비타민"))
        mvc.post("/api/admin/recall-candidates/$candidate/accept") { with(admin()) }.andExpect { status { isForbidden() } }
        assertEquals("PENDING", candidateStatus(candidate))
    }

    @Test
    fun `수락하면 회수가 그 제품에 확정 연결되고 다른 후보는 지워지고 감사 로그가 남는다`() {
        val recall = recall("멀티비타민")
        val right = product("멀티비타민 A")
        val accepted = candidate(recall, right)
        val other = candidate(recall, product("멀티비타민 B"))
        // 다른 회수는 건드리지 않는다
        val otherRecall = recall("오메가3")
        val otherCandidate = candidate(otherRecall, product("오메가3"))

        accept(accepted).andExpect { status { isNoContent() } }

        val match = matchOf(recall)
        assertEquals(right, match.productId)
        assertEquals("CONFIRMED", match.status)
        assertNotNull(match.matchedAt)
        assertEquals("ACCEPTED", candidateStatus(accepted))
        assertNull(candidateStatus(other))
        assertEquals("PENDING_REVIEW", matchOf(otherRecall).status)
        assertEquals("PENDING", candidateStatus(otherCandidate))

        val log = audit().single()
        assertEquals(Audit(adminId, "RECALL_CANDIDATE_ACCEPT", recall, "PENDING_REVIEW", "CONFIRMED"), log)
    }

    @Test
    fun `수락한 회수는 다음 매칭 대상이 아니다`() {
        val recall = recall("멀티비타민")
        accept(candidate(recall, product("멀티비타민"))).andExpect { status { isNoContent() } }
        // 매칭 batch처럼 트랜잭션 안에서 읽는다(잠금 쿼리)
        assertEquals(emptyList(), tx.execute { recallRepository.findMatchTargets(HEALTH).map { it.id } })
    }

    @Test
    fun `거절하고 남은 후보가 없으면 후보 없음이 된다`() {
        val recall = recall("멀티비타민")
        val candidate = candidate(recall, product("멀티비타민"))

        reject(candidate).andExpect { status { isNoContent() } }

        assertEquals("REJECTED", candidateStatus(candidate))
        assertEquals(Match(null, "NO_MATCH", null), matchOf(recall))
        assertEquals(Audit(adminId, "RECALL_CANDIDATE_REJECT", recall, "PENDING_REVIEW", "NO_MATCH"), audit().single())
    }

    @Test
    fun `거절해도 남은 후보가 있으면 검수 대기 그대로다`() {
        val recall = recall("멀티비타민")
        val first = candidate(recall, product("멀티비타민 A"))
        candidate(recall, product("멀티비타민 B"))

        reject(first).andExpect { status { isNoContent() } }

        assertEquals("PENDING_REVIEW", matchOf(recall).status)
    }

    @Test
    fun `연결 해제하면 연결이 지워지고 그 짝은 거절로 남는다`() {
        val linked = product("메타그린")
        val recall = recall("메타그린")
        jdbc.update("UPDATE recall SET product_id = ?, match_status = 'AUTO_MATCHED', matched_at = now() WHERE id = ?", linked, recall)

        unlink(recall).andExpect { status { isNoContent() } }

        assertEquals(Match(null, "NO_MATCH", null), matchOf(recall))
        assertEquals("REJECTED", jdbc.queryForObject(
            "SELECT status FROM recall_match_candidate WHERE recall_id = ? AND product_id = ?", String::class.java, recall, linked,
        ))
        assertEquals(Audit(adminId, "RECALL_UNLINK", recall, "AUTO_MATCHED", "NO_MATCH"), audit().single())
        assertEquals(linked.toString(), jdbc.queryForObject("SELECT before ->> 'productId' FROM admin_audit_log", String::class.java))
    }

    @Test
    fun `연결 해제하면 보내지 못한 알림은 지워 다시 연결할 때 새로 보내고 보낸 알림은 남긴다`() {
        // 알림은 (회원, 회수) 유니크라, FAILED가 남으면 맞는 제품에 다시 연결해도 그 회원에게 새 알림이 생기지 않는다(PR #95 리뷰)
        val linked = product("메타그린")
        val recall = recall("메타그린")
        jdbc.update("UPDATE recall SET product_id = ?, match_status = 'AUTO_MATCHED', matched_at = now() WHERE id = ?", linked, recall)
        val failedMember = loginService.login(SocialProfile(AuthProvider.KAKAO, "failed", null, false, null)).id!!
        val sentMember = loginService.login(SocialProfile(AuthProvider.KAKAO, "sent", null, false, null)).id!!
        jdbc.update("INSERT INTO notification (member_id, recall_id, status, attempts, created_at) VALUES (?, ?, 'FAILED', 3, now())", failedMember, recall)
        jdbc.update("INSERT INTO notification (member_id, recall_id, status, attempts, created_at, sent_at) VALUES (?, ?, 'SENT', 1, now(), now())", sentMember, recall)

        unlink(recall).andExpect { status { isNoContent() } }

        assertEquals(listOf("SENT"), jdbc.queryForList("SELECT status FROM notification WHERE recall_id = ?", String::class.java, recall))
    }

    @Test
    fun `이미 처리된 후보를 다시 수락하면 409이고 감사 로그가 늘지 않는다`() {
        val candidate = candidate(recall("멀티비타민"), product("멀티비타민"))
        accept(candidate).andExpect { status { isNoContent() } }

        accept(candidate).andExpect {
            status { isConflict() }
            jsonPath("$.error.code") { value("ADMIN_ALREADY_PROCESSED") }
        }
        assertEquals(1, auditCount())
    }

    @Test
    fun `연결 안 된 회수를 해제하면 409다`() {
        val recall = recall("멀티비타민")
        candidate(recall, product("멀티비타민"))
        unlink(recall).andExpect { status { isConflict() } }
        assertEquals(0, auditCount())
    }

    @Test
    fun `없는 후보는 404다`() {
        accept(999_999).andExpect {
            status { isNotFound() }
            jsonPath("$.error.code") { value("NOT_FOUND") }
        }
    }

    @Test
    fun `검수 대기 목록은 대기 후보를 유사도 순으로 붙여 캐시 없이 준다`() {
        val recall = recall("멀티비타민")
        val low = product("멀티비타민 A")
        val high = product("멀티비타민 B")
        candidate(recall, low, "0.500")
        candidate(recall, high, "0.900")
        val rejected = candidate(recall, product("멀티비타민 C"), "0.950")
        jdbc.update("UPDATE recall_match_candidate SET status = 'REJECTED' WHERE id = ?", rejected)
        recall("오메가3", status = "NO_MATCH")

        mvc.get("/api/admin/recalls") { with(admin()) }.andExpect {
            status { isOk() }
            header { string("Cache-Control", "no-store") }
            jsonPath("$.data.items.length()") { value(1) }
            jsonPath("$.data.items[0].id") { value(recall) }
            jsonPath("$.data.items[0].productName") { value("멀티비타민") }
            jsonPath("$.data.items[0].matchStatus") { value("PENDING_REVIEW") }
            jsonPath("$.data.items[0].linkedProduct") { doesNotExist() }
            jsonPath("$.data.items[0].candidates.length()") { value(2) }
            jsonPath("$.data.items[0].candidates[0].product.id") { value(high) }
            jsonPath("$.data.items[0].candidates[0].score") { value(0.9) }
            jsonPath("$.data.items[0].candidates[1].product.id") { value(low) }
        }
    }

    @Test
    fun `연결됨 목록은 자동·확정 연결을 연결 제품과 함께 준다`() {
        val auto = recall("메타그린", status = "AUTO_MATCHED")
        val autoProduct = product("메타그린")
        jdbc.update("UPDATE recall SET product_id = ?, matched_at = now() WHERE id = ?", autoProduct, auto)
        val confirmed = recall("멀티비타민")
        accept(candidate(confirmed, product("멀티비타민"))).andExpect { status { isNoContent() } }
        recall("오메가3")

        mvc.get("/api/admin/recalls?status=LINKED") { with(admin()) }.andExpect {
            status { isOk() }
            jsonPath("$.data.items.length()") { value(2) }
            jsonPath("$.data.items[?(@.id == $auto)].linkedProduct.id") { value(autoProduct.toInt()) }
            jsonPath("$.data.items[?(@.id == $confirmed)].matchStatus") { value("CONFIRMED") }
        }
    }

    @Test
    fun `목록도 일반 회원은 403이다`() {
        mvc.get("/api/admin/recalls") { with(user()) }.andExpect { status { isForbidden() } }
    }

    @Test
    fun `모르는 상태 값은 400이다`() {
        mvc.get("/api/admin/recalls?status=WHATEVER") { with(admin()) }.andExpect {
            status { isBadRequest() }
            jsonPath("$.error.code") { value("INVALID_INPUT") }
        }
    }

    @Test
    fun `매칭 batch가 읽은 회수는 끝날 때까지 잠겨 관리자 변경과 엇갈려 덮어쓰지 않는다`() {
        // batch가 잠그지 않으면, batch가 읽은 뒤 관리자가 수락하고 batch가 옛 값을 저장해 확정 연결이 사라진다
        val recall = recall("멀티비타민")
        val loaded = CountDownLatch(1)
        val release = CountDownLatch(1)
        val batch = thread {
            tx.execute {
                recallRepository.findMatchTargets(HEALTH)
                loaded.countDown()
                release.await(10, TimeUnit.SECONDS)
            }
        }
        loaded.await(10, TimeUnit.SECONDS)
        try {
            assertFailsWith<Exception> {
                jdbc.queryForList("SELECT id FROM recall WHERE id = ? FOR UPDATE NOWAIT", recall)
            }
        } finally {
            release.countDown()
            batch.join()
        }
    }

    data class Match(val productId: Long?, val status: String?, val matchedAt: LocalDateTime?)
    data class Audit(val memberId: Long, val action: String, val targetId: Long, val beforeStatus: String?, val afterStatus: String?)

    private fun accept(candidateId: Long) = mvc.post("/api/admin/recall-candidates/$candidateId/accept") { with(admin()); with(csrf()) }
    private fun reject(candidateId: Long) = mvc.post("/api/admin/recall-candidates/$candidateId/reject") { with(admin()); with(csrf()) }
    private fun unlink(recallId: Long) = mvc.post("/api/admin/recalls/$recallId/unlink") { with(admin()); with(csrf()) }

    private fun admin() = oauth2Login().oauth2User(principal(adminId, "ROLE_ADMIN"))
    private fun user() =
        oauth2Login().oauth2User(principal(loginService.login(SocialProfile(AuthProvider.KAKAO, "user", null, false, null)).id!!, "ROLE_USER"))

    private fun principal(memberId: Long, role: String) = DefaultOAuth2User(
        listOf(SimpleGrantedAuthority(role)),
        mapOf(MemberOAuth2UserService.MEMBER_ID to memberId.toString()),
        MemberOAuth2UserService.MEMBER_ID,
    )

    private fun matchOf(recallId: Long): Match = jdbc.queryForObject(
        "SELECT product_id, match_status, matched_at FROM recall WHERE id = ?",
        { rs, _ -> Match(rs.getObject(1) as Long?, rs.getString(2), rs.getObject(3, LocalDateTime::class.java)) },
        recallId,
    )!!

    private fun candidateStatus(id: Long): String? =
        jdbc.queryForList("SELECT status FROM recall_match_candidate WHERE id = ?", String::class.java, id).singleOrNull()

    private fun auditCount(): Int = jdbc.queryForObject("SELECT count(*) FROM admin_audit_log", Int::class.java)!!

    private fun audit(): List<Audit> = jdbc.query(
        "SELECT member_id, action, target_id, before ->> 'matchStatus', after ->> 'matchStatus' FROM admin_audit_log WHERE target_type = 'RECALL' ORDER BY id",
    ) { rs, _ -> Audit(rs.getLong(1), rs.getString(2), rs.getLong(3), rs.getString(4), rs.getString(5)) }

    private fun product(name: String): Long = jdbc.queryForObject(
        """
        INSERT INTO product (report_no, name, raw_material, status, parse_status, parser_version, export_only)
        VALUES (?, ?, false, 'ACTIVE', 'PARSED', '1', false) RETURNING id
        """.trimIndent(),
        Long::class.java, "A${seq++}", name,
    )!!

    // 검수 대기 회수. 매칭 batch가 남긴 상태를 흉내 낸다
    private fun recall(productName: String, status: String = "PENDING_REVIEW"): Long = jdbc.queryForObject(
        """
        INSERT INTO recall (source_seq, report_no, product_name, product_type, list_status, match_status, first_seen_at, last_seen_at)
        VALUES (?, NULL, ?, ?, 'LISTED', ?, now(), now()) RETURNING id
        """.trimIndent(),
        Long::class.java, "S${seq++}", productName, HEALTH, status,
    )!!

    private fun candidate(recallId: Long, productId: Long, score: String = "0.800"): Long = jdbc.queryForObject(
        "INSERT INTO recall_match_candidate (recall_id, product_id, score, status, created_at) VALUES (?, ?, ?::numeric, 'PENDING', now()) RETURNING id",
        Long::class.java, recallId, productId, score,
    )!!
}
