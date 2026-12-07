package com.alkkuni.api.auth

import com.alkkuni.core.member.entity.SocialAccount
import com.alkkuni.core.member.enums.AuthProvider
import com.alkkuni.core.member.repository.SocialAccountRepository
import jakarta.servlet.http.Cookie
import org.hamcrest.Matchers.containsString
import org.hamcrest.Matchers.not
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import org.junit.jupiter.api.extension.ExtendWith
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.test.context.SpringBootTest
import org.springframework.boot.test.system.CapturedOutput
import org.springframework.boot.test.system.OutputCaptureExtension
import org.springframework.boot.testcontainers.service.connection.ServiceConnection
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc
import org.springframework.dao.DataIntegrityViolationException
import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.security.core.authority.SimpleGrantedAuthority
import org.springframework.security.core.context.SecurityContextImpl
import org.springframework.security.oauth2.client.authentication.OAuth2AuthenticationToken
import org.springframework.security.oauth2.core.OAuth2AuthenticationException
import org.springframework.security.oauth2.core.user.DefaultOAuth2User
import org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf
import org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.oauth2Login
import org.springframework.security.web.context.HttpSessionSecurityContextRepository
import org.springframework.session.Session
import org.springframework.session.SessionRepository
import org.springframework.session.jdbc.JdbcIndexedSessionRepository
import org.springframework.test.context.ActiveProfiles
import org.springframework.test.web.servlet.MockMvc
import org.springframework.test.web.servlet.get
import org.springframework.test.web.servlet.post
import org.testcontainers.junit.jupiter.Container
import org.testcontainers.junit.jupiter.Testcontainers
import org.testcontainers.postgresql.PostgreSQLContainer
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import java.time.Duration
import java.util.Base64

// 로그인 처리(회원 찾기·만들기)와 인증 경로의 응답 형식을 실제 DB로 확인한다. 제공자 통신은 로컬에서 직접 확인한다.
@SpringBootTest
@AutoConfigureMockMvc
@Testcontainers
@ActiveProfiles("test")
@ExtendWith(OutputCaptureExtension::class)
class AuthApiTest(
    @Autowired private val mvc: MockMvc,
    @Autowired private val jdbc: JdbcTemplate,
    @Autowired private val loginService: MemberLoginService,
    @Autowired private val userService: MemberOAuth2UserService,
    @Autowired private val socialAccountRepository: SocialAccountRepository,
    @Autowired jdbcSessions: JdbcIndexedSessionRepository,
) {
    // 구현 세션 타입(JdbcSession)이 패키지 전용이라 인터페이스로 다룬다
    @Suppress("UNCHECKED_CAST")
    private val sessions = jdbcSessions as SessionRepository<Session>

    companion object {
        @Container
        @ServiceConnection
        val postgres = PostgreSQLContainer("postgres:17")
    }

    @BeforeEach
    fun clean() {
        jdbc.update("DELETE FROM spring_session")
        jdbc.update("DELETE FROM member") // social_account는 ON DELETE CASCADE
    }

    @Test
    fun `첫 로그인은 회원을 만들고 다음 로그인은 같은 회원을 찾아 제공자 값으로 맞춘다`() {
        val first = loginService.login(SocialProfile(AuthProvider.KAKAO, "4127", "old@kakao.com", true, "알꾼"))
        val again = loginService.login(SocialProfile(AuthProvider.KAKAO, "4127", "new@kakao.com", false, null))

        assertEquals(first.id, again.id)
        assertEquals(1, count("member"))
        assertEquals(mapOf("email" to "new@kakao.com", "email_verified" to false, "nickname" to null),
            jdbc.queryForMap("SELECT email, email_verified, nickname FROM member"))
    }

    @Test
    fun `같은 사람이라도 다른 제공자로 들어오면 따로 가입된다`() {
        val kakao = loginService.login(SocialProfile(AuthProvider.KAKAO, "1", "a@b.com", true, null))
        val google = loginService.login(SocialProfile(AuthProvider.GOOGLE, "1", "a@b.com", true, null))

        assertNotEquals(kakao.id, google.id)
        assertEquals(2, count("social_account"))
    }

    @Test
    fun `이메일이 없으면 인증 여부를 true로 받아도 false로 저장한다`() {
        loginService.login(SocialProfile(AuthProvider.NAVER, "nv", null, true, null))
        assertEquals(false, jdbc.queryForObject("SELECT email_verified FROM member", Boolean::class.java))
    }

    @Test
    fun `비로그인 내 정보 요청은 로그인 화면으로 보내지 않고 401 JSON을 준다`() {
        mvc.get("/api/me").andExpect {
            status { isUnauthorized() }
            jsonPath("$.error.code") { value("UNAUTHORIZED") }
        }
        assertEquals(0, count("spring_session")) // 요청을 세션에 저장하지 않는다
    }

    @Test
    fun `로그인하면 내 정보를 캐시 없이 주고 CSRF 토큰 쿠키를 만든다`() {
        val member = loginService.login(SocialProfile(AuthProvider.GOOGLE, "g", "a@gmail.com", true, "Kun"))

        mvc.get("/api/me") { with(oauth2Login().oauth2User(principal(member.id!!))) }.andExpect {
            status { isOk() }
            header { string("Cache-Control", "no-store") }
            cookie { exists("XSRF-TOKEN") }
            jsonPath("$.data.id") { value(member.id!!) }
            jsonPath("$.data.email") { value("a@gmail.com") }
            jsonPath("$.data.emailVerified") { value(true) }
            jsonPath("$.data.role") { value("USER") }
            jsonPath("$.data.provider") { value("GOOGLE") }
        }
    }

    @Test
    fun `세션은 남았는데 회원이 지워졌으면 401이다`() {
        mvc.get("/api/me") { with(oauth2Login().oauth2User(principal(999_999))) }.andExpect {
            status { isUnauthorized() }
            jsonPath("$.error.code") { value("UNAUTHORIZED") }
        }
    }

    @Test
    fun `공개 조회 응답은 Security가 캐시 헤더를 덮지 않고 쿠키도 붙이지 않는다`() {
        mvc.get("/api/stats").andExpect {
            status { isOk() }
            header { string("Cache-Control", "max-age=60, public") }
            header { doesNotExist("Set-Cookie") }
        }
    }

    @Test
    fun `CSRF 토큰 없는 로그아웃은 403 JSON이고 토큰이 있으면 204다`() {
        val member = loginService.login(SocialProfile(AuthProvider.KAKAO, "k", null, false, null))
        val user = oauth2Login().oauth2User(principal(member.id!!))

        mvc.post("/api/auth/logout") { with(user) }.andExpect {
            status { isForbidden() }
            jsonPath("$.error.code") { value("FORBIDDEN") }
        }
        mvc.post("/api/auth/logout") { with(user); with(csrf()) }.andExpect { status { isNoContent() } }
    }

    @Test
    fun `로그인 시작은 제공자로 보내고 인가 요청을 DB 세션에 저장한다`() {
        mvc.get("/oauth2/authorization/kakao").andExpect {
            status { is3xxRedirection() }
            header { string("Location", containsString("https://kauth.kakao.com/oauth/authorize")) }
            header { string("Location", containsString("redirect_uri=http://localhost:8080/login/oauth2/code/kakao")) }
        }
        assertEquals(1, count("spring_session"))
    }

    @Test
    fun `로그인 시작 때 로그인 유지 선택을 세션에 적고 끝내지 않은 세션은 30분이다`() {
        val remembered = startLogin("?remember=true")
        assertEquals(true, remembered.getAttribute<Boolean>(LoginSessionPolicy.REMEMBER_CHOICE))
        assertEquals(Duration.ofMinutes(30), remembered.maxInactiveInterval)

        assertNull(startLogin("").getAttribute<Boolean>(LoginSessionPolicy.REMEMBER_CHOICE))
    }

    @Test
    fun `로그인 시작 때 돌아갈 화면을 사이트 안 경로일 때만 세션에 적는다`() {
        assertEquals("/products/12?tab=1", startLogin("", redirect = "/products/12?tab=1").getAttribute<String>(LoginRedirect.ATTRIBUTE))
        assertNull(startLogin("", redirect = "//evil.com").getAttribute<String>(LoginRedirect.ATTRIBUTE))
        assertNull(startLogin("", redirect = "https://evil.com").getAttribute<String>(LoginRedirect.ATTRIBUTE))
    }

    @Test
    fun `최대 수명이 지난 세션은 비로그인으로 보고 DB에서 지운다`() {
        val member = loginService.login(SocialProfile(AuthProvider.KAKAO, "k", null, false, null))
        val live = loggedInSession(member.id!!, expiresAt = System.currentTimeMillis() + 60_000)
        val expired = loggedInSession(member.id!!, expiresAt = System.currentTimeMillis() - 1)

        mvc.get("/api/me") { cookie(sessionCookie(live)) }.andExpect { status { isOk() } }
        mvc.get("/api/me") { cookie(sessionCookie(expired)) }.andExpect {
            status { isUnauthorized() }
            jsonPath("$.error.code") { value("UNAUTHORIZED") }
        }
        assertNull(sessions.findById(expired))
        assertNotNull(sessions.findById(live))
    }

    @Test
    fun `CSRF 쿠키는 로그인 유지 세션이면 7일이고 아니면 브라우저 세션 쿠키다`() {
        val member = loginService.login(SocialProfile(AuthProvider.KAKAO, "k", null, false, null))
        val remembered = loggedInSession(member.id!!, System.currentTimeMillis() + 60_000, remembered = true)
        val plain = loggedInSession(member.id!!, System.currentTimeMillis() + 60_000)

        mvc.get("/api/me") { cookie(sessionCookie(remembered)) }.andExpect { cookie { maxAge("XSRF-TOKEN", 604800) } }
        mvc.get("/api/me") { cookie(sessionCookie(plain)) }.andExpect { cookie { maxAge("XSRF-TOKEN", -1) } }
    }

    @Test
    fun `회원 처리에 실패하면 500이 아니라 로그인 실패로 바꾼다`() {
        val ex = assertThrows<OAuth2AuthenticationException> { userService.principalOf("naver", mapOf("response" to mapOf("email" to "a@naver.com"))) }
        assertEquals(MemberOAuth2UserService.MEMBER_LOGIN_FAILED, ex.error.errorCode)
    }

    @Test
    fun `유니크 위반이 나도 예외 메시지와 로그에 소셜 계정 ID가 남지 않는다`(output: CapturedOutput) {
        val member = loginService.login(SocialProfile(AuthProvider.KAKAO, "kakao-id-94170", null, false, null))
        val ex = assertThrows<DataIntegrityViolationException> {
            socialAccountRepository.save(SocialAccount(member.id!!, AuthProvider.KAKAO, "kakao-id-94170", java.time.LocalDateTime.now()))
        }
        assertFalse(ex.stackTraceToString().contains("kakao-id-94170"))
        assertFalse(output.all.contains("kakao-id-94170"))
        assertEquals(true, output.all.contains("social_account_provider_provider_user_id_key")) // 원인(제약 이름)은 남는다
    }

    // 로그인 시작 요청이 만든 세션을 DB에서 읽는다
    private fun startLogin(query: String, redirect: String? = null): Session {
        val result = mvc.get("/oauth2/authorization/kakao$query") { redirect?.let { param(LoginRedirect.PARAM, it) } }.andExpect {
            header { string("Location", containsString("code_challenge=")) } // 직접 만든 시작 처리기도 PKCE를 그대로 쓴다
        }.andReturn()
        val id = String(Base64.getDecoder().decode(result.response.getCookie("SESSION")!!.value))
        return sessions.findById(id)!!
    }

    // 로그인 성공 뒤와 같은 세션을 DB에 직접 만든다(제공자 통신 없이)
    private fun loggedInSession(memberId: Long, expiresAt: Long, remembered: Boolean = false): String {
        val session = sessions.createSession()
        val user = principal(memberId)
        session.setAttribute(
            HttpSessionSecurityContextRepository.SPRING_SECURITY_CONTEXT_KEY,
            SecurityContextImpl(OAuth2AuthenticationToken(user, user.authorities, "kakao")),
        )
        session.setAttribute(LoginSessionPolicy.EXPIRES_AT, expiresAt)
        if (remembered) session.setAttribute(LoginSessionPolicy.REMEMBERED, true)
        sessions.save(session)
        return session.id
    }

    private fun sessionCookie(id: String) = Cookie("SESSION", Base64.getEncoder().encodeToString(id.toByteArray()))

    private fun principal(memberId: Long) = DefaultOAuth2User(
        listOf(SimpleGrantedAuthority("ROLE_USER")),
        mapOf(MemberOAuth2UserService.MEMBER_ID to memberId.toString()),
        MemberOAuth2UserService.MEMBER_ID,
    )

    private fun count(table: String): Int = jdbc.queryForObject("SELECT count(*) FROM $table", Int::class.java)!!
}
