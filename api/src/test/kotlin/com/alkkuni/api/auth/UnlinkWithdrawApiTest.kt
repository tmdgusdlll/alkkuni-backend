package com.alkkuni.api.auth

import com.alkkuni.core.member.enums.AuthProvider
import com.alkkuni.core.member.repository.MemberRepository
import jakarta.servlet.http.Cookie
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.mockito.ArgumentMatchers.anyString
import org.mockito.Mockito.doThrow
import org.mockito.Mockito.never
import org.mockito.Mockito.verify
import org.mockito.Mockito.verifyNoInteractions
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.test.context.SpringBootTest
import org.springframework.boot.testcontainers.service.connection.ServiceConnection
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc
import org.springframework.http.HttpHeaders
import org.springframework.http.MediaType
import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.security.core.authority.SimpleGrantedAuthority
import org.springframework.security.core.context.SecurityContextImpl
import org.springframework.security.oauth2.client.authentication.OAuth2AuthenticationToken
import org.springframework.security.oauth2.core.user.DefaultOAuth2User
import org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf
import org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.oauth2Login
import org.springframework.security.web.context.HttpSessionSecurityContextRepository
import org.springframework.session.Session
import org.springframework.session.SessionRepository
import org.springframework.session.jdbc.JdbcIndexedSessionRepository
import org.springframework.test.context.ActiveProfiles
import org.springframework.test.context.bean.override.mockito.MockitoBean
import org.springframework.test.web.servlet.MockMvc
import org.springframework.test.web.servlet.delete
import org.springframework.test.web.servlet.get
import org.springframework.test.web.servlet.post
import org.springframework.transaction.support.TransactionTemplate
import org.springframework.web.client.ResourceAccessException
import org.testcontainers.junit.jupiter.Container
import org.testcontainers.junit.jupiter.Testcontainers
import org.testcontainers.postgresql.PostgreSQLContainer
import java.util.Base64
import kotlin.test.assertEquals

// 탈퇴와 제공자 연결 해제 알림이 회원·소셜 계정·서랍·세션을 지우는지 실제 DB로 확인한다. 카카오 API 호출은 가짜로 바꾼다.
@SpringBootTest
@AutoConfigureMockMvc
@Testcontainers
@ActiveProfiles("test")
class UnlinkWithdrawApiTest(
    @Autowired private val mvc: MockMvc,
    @Autowired private val jdbc: JdbcTemplate,
    @Autowired private val loginService: MemberLoginService,
    @Autowired jdbcSessions: JdbcIndexedSessionRepository,
    @Autowired private val transaction: TransactionTemplate,
    @Autowired private val memberRepository: MemberRepository,
    @Autowired private val withdrawService: MemberWithdrawService,
) {
    @MockitoBean
    private lateinit var kakaoUnlinkClient: KakaoUnlinkClient

    @Suppress("UNCHECKED_CAST")
    private val sessions = jdbcSessions as SessionRepository<Session>

    companion object {
        @Container
        @ServiceConnection
        val postgres = PostgreSQLContainer("postgres:17")

        private const val KAKAO_AUTH = "KakaoAK test-kakao-admin-key"
        private const val KAKAO_APP_ID = "1234567"
    }

    private var seq = 0

    @BeforeEach
    fun clean() {
        jdbc.update("DELETE FROM spring_session")
        jdbc.update("DELETE FROM member") // social_account·drawer_item은 ON DELETE CASCADE
        jdbc.update("DELETE FROM product")
    }

    // ── 탈퇴 ──

    @Test
    fun `탈퇴하면 회원·소셜 계정·서랍·그 회원의 모든 세션이 사라지고 다시 내 정보는 401이다`() {
        val member = member(AuthProvider.NAVER, "nv-1")
        val other = member(AuthProvider.NAVER, "nv-2")
        val current = loggedInSession(member)
        val otherDevice = loggedInSession(member)
        val otherMember = loggedInSession(other)

        mvc.delete("/api/me") { cookie(sessionCookie(current)); with(csrf()) }.andExpect { status { isNoContent() } }

        assertEquals(listOf(other), ids("SELECT id FROM member"))
        assertEquals(listOf(other), ids("SELECT member_id FROM social_account"))
        assertEquals(listOf(other), ids("SELECT member_id FROM drawer_item"))
        assertEquals(listOf(otherMember), jdbc.queryForList("SELECT session_id FROM spring_session", String::class.java).map { it!!.trim() })
        mvc.get("/api/me") { cookie(sessionCookie(current)) }.andExpect { status { isUnauthorized() } }
        mvc.get("/api/me") { cookie(sessionCookie(otherDevice)) }.andExpect { status { isUnauthorized() } }
        verifyNoInteractions(kakaoUnlinkClient) // 네이버·구글은 제공자 연결을 끊지 않는다
    }

    @Test
    fun `비로그인 탈퇴는 401, CSRF 토큰이 없으면 403이고 아무것도 지우지 않는다`() {
        val member = member(AuthProvider.KAKAO, "k-1")
        mvc.delete("/api/me") { with(csrf()) }.andExpect { status { isUnauthorized() } }
        mvc.delete("/api/me") { with(oauth2Login().oauth2User(principal(member))) }.andExpect {
            status { isForbidden() }
            jsonPath("$.error.code") { value("FORBIDDEN") }
        }
        assertEquals(1, count("member"))
    }

    @Test
    fun `카카오 회원이 탈퇴하면 회원번호로 카카오 연결을 끊는다`() {
        val member = member(AuthProvider.KAKAO, "4127")
        mvc.delete("/api/me") { with(oauth2Login().oauth2User(principal(member))); with(csrf()) }.andExpect { status { isNoContent() } }
        verify(kakaoUnlinkClient).unlink("4127")
        assertEquals(0, count("member"))
    }

    @Test
    fun `카카오 연결 끊기가 실패(타임아웃)해도 우리 쪽 삭제는 끝나고 204다`() {
        doThrow(ResourceAccessException("timeout")).`when`(kakaoUnlinkClient).unlink(anyString())
        val member = member(AuthProvider.KAKAO, "4127")
        mvc.delete("/api/me") { with(oauth2Login().oauth2User(principal(member))); with(csrf()) }.andExpect { status { isNoContent() } }
        assertEquals(0, count("member"))
        assertEquals(0, count("drawer_item"))
    }

    @Test
    fun `이미 지워진 회원의 탈퇴도 204다`() {
        mvc.delete("/api/me") { with(oauth2Login().oauth2User(principal(999_999))); with(csrf()) }.andExpect { status { isNoContent() } }
    }

    // 탈퇴 두 번(더블클릭)이나 탈퇴와 웹훅이 겹치는 경우. 두 쪽이 모두 회원을 읽은 뒤 한쪽이 먼저 커밋하면,
    // 엔티티를 읽어 지우는 방식(deleteById)은 늦은 쪽 DELETE가 0행이라 커밋 때 StaleStateException(500)이 난다(PR #84 리뷰).
    // 늦은 쪽 트랜잭션이 회원을 먼저 읽어 두고, 그 사이 다른 스레드의 탈퇴가 커밋된 상황을 그대로 만든다.
    @Test
    fun `같은 회원을 동시에 지워도 늦은 쪽이 실패하지 않는다`() {
        val id = member(AuthProvider.KAKAO, "4127")
        transaction.executeWithoutResult {
            memberRepository.findById(id) // 늦은 쪽이 회원을 이미 읽음
            Thread { withdrawService.withdraw(id) }.apply { start(); join() } // 먼저 온 쪽이 지우고 커밋
            withdrawService.withdraw(id)
        }
        assertEquals(0, count("member"))
    }

    // ── 카카오 연결 해제 웹훅 ──

    @Test
    fun `카카오 웹훅은 POST form으로 받은 회원을 지우고 200이며 두 번 와도 같다`() {
        val member = member(AuthProvider.KAKAO, "4127")
        val other = member(AuthProvider.KAKAO, "9999")
        loggedInSession(member)

        repeat(2) {
            mvc.post("/api/auth/unlink/kakao") {
                header(HttpHeaders.AUTHORIZATION, KAKAO_AUTH)
                contentType = MediaType.APPLICATION_FORM_URLENCODED
                param("app_id", KAKAO_APP_ID)
                param("user_id", "4127")
                param("referrer_type", "UNLINK_FROM_APPS")
            }.andExpect { status { isOk() } }
        }

        assertEquals(listOf(other), ids("SELECT id FROM member"))
        assertEquals(0, count("spring_session"))
        verifyNoInteractions(kakaoUnlinkClient) // 이미 끊긴 연결이라 다시 부르지 않는다
    }

    @Test
    fun `카카오 웹훅은 GET으로 받지 않고 지우지 않는다`() {
        // CloudFront가 GET의 Authorization을 넘기지 않아 POST만 받는다(UnlinkWebhookController)
        member(AuthProvider.KAKAO, "4127")
        mvc.get("/api/auth/unlink/kakao?app_id=$KAKAO_APP_ID&user_id=4127&referrer_type=ACCOUNT_DELETE") {
            header(HttpHeaders.AUTHORIZATION, KAKAO_AUTH)
        }.andExpect { status { isMethodNotAllowed() } }
        assertEquals(1, count("member"))
    }

    @Test
    fun `카카오 웹훅은 없는 회원이어도 200이다`() {
        mvc.post("/api/auth/unlink/kakao?app_id=$KAKAO_APP_ID&user_id=1&referrer_type=INCOMPLETE_SIGN_UP") {
            header(HttpHeaders.AUTHORIZATION, KAKAO_AUTH)
        }.andExpect { status { isOk() } }
    }

    @Test
    fun `어드민 키나 앱 ID가 틀린 카카오 웹훅은 401이고 지우지 않는다`() {
        member(AuthProvider.KAKAO, "4127")
        val query = "user_id=4127&referrer_type=UNLINK_FROM_APPS"
        mvc.post("/api/auth/unlink/kakao?app_id=$KAKAO_APP_ID&$query") { header(HttpHeaders.AUTHORIZATION, "KakaoAK wrong-key") }
            .andExpect { status { isUnauthorized() } }
        mvc.post("/api/auth/unlink/kakao?app_id=$KAKAO_APP_ID&$query").andExpect { status { isUnauthorized() } }
        mvc.post("/api/auth/unlink/kakao?app_id=7654321&$query") { header(HttpHeaders.AUTHORIZATION, KAKAO_AUTH) }
            .andExpect { status { isUnauthorized() } }
        assertEquals(1, count("member"))
    }

    // ── 네이버 연결 끊기 알림 ──

    @Test
    fun `네이버 알림은 서명과 암호문을 확인해 회원을 지우고 본문 없는 204이며 두 번 와도 같다`() {
        member(AuthProvider.NAVER, "abcdefgABCDEFG1234567")
        val other = member(AuthProvider.KAKAO, "abcdefgABCDEFG1234567") // 같은 ID라도 다른 제공자는 지우지 않는다
        val sent = NaverNotice.of("abcdefgABCDEFG1234567", System.currentTimeMillis() / 1000)

        repeat(2) {
            naver(sent).andExpect {
                status { isNoContent() }
                content { string("") }
            }
        }
        assertEquals(listOf(other), ids("SELECT id FROM member"))
        verify(kakaoUnlinkClient, never()).unlink(anyString())
    }

    @Test
    fun `서명이 틀리거나 오래된 네이버 알림은 403이고 지우지 않는다`() {
        member(AuthProvider.NAVER, "nv-1")
        val now = System.currentTimeMillis() / 1000
        val sent = NaverNotice.of("nv-1", now)
        naver(sent.copy(signature = NaverNotice.of("nv-2", now).signature)).andExpect { status { isForbidden() } }
        naver(NaverNotice.of("nv-1", now - 3600)).andExpect { status { isForbidden() } }
        assertEquals(1, count("member"))
    }

    @Test
    fun `없는 회원의 네이버 알림도 204다`() {
        naver(NaverNotice.of("nobody", System.currentTimeMillis() / 1000)).andExpect { status { isNoContent() } }
    }

    private fun naver(sent: NaverNotice) = mvc.post("/api/auth/unlink/naver") {
        contentType = MediaType.APPLICATION_FORM_URLENCODED
        param("clientId", NaverUnlinkNoticeTest.CLIENT_ID)
        param("encryptUniqueId", sent.encryptUniqueId)
        param("timestamp", sent.timestamp)
        param("signature", sent.signature)
    }

    // 서랍에 제품 하나를 담은 회원
    private fun member(provider: AuthProvider, providerUserId: String): Long {
        val id = loginService.login(SocialProfile(provider, providerUserId, null, false, null)).id!!
        val productId = jdbc.queryForObject(
            "INSERT INTO product (report_no, name, raw_material, status, parse_status, parser_version, export_only) VALUES (?, '루테인', false, 'ACTIVE', 'PARSED', '1', false) RETURNING id",
            Long::class.java, "U${seq++}",
        )
        jdbc.update("INSERT INTO drawer_item (member_id, product_id, created_at) VALUES (?, ?, now())", id, productId)
        return id
    }

    // 로그인 성공 뒤와 같은 세션을 DB에 직접 만든다(AuthApiTest와 같다). 주체 이름(PRINCIPAL_NAME)은 회원 ID가 된다
    private fun loggedInSession(memberId: Long): String {
        val session = sessions.createSession()
        val user = principal(memberId)
        session.setAttribute(
            HttpSessionSecurityContextRepository.SPRING_SECURITY_CONTEXT_KEY,
            SecurityContextImpl(OAuth2AuthenticationToken(user, user.authorities, "naver")),
        )
        sessions.save(session)
        return session.id
    }

    private fun sessionCookie(id: String) = Cookie("SESSION", Base64.getEncoder().encodeToString(id.toByteArray()))

    private fun principal(memberId: Long) = DefaultOAuth2User(
        listOf(SimpleGrantedAuthority("ROLE_USER")),
        mapOf(MemberOAuth2UserService.MEMBER_ID to memberId.toString()),
        MemberOAuth2UserService.MEMBER_ID,
    )

    private fun ids(sql: String): List<Long> = jdbc.queryForList(sql, Long::class.java).map { it!! }

    private fun count(table: String): Int = jdbc.queryForObject("SELECT count(*) FROM $table", Int::class.java)!!
}
