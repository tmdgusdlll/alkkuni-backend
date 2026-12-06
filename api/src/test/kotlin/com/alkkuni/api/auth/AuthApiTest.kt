package com.alkkuni.api.auth

import com.alkkuni.core.member.enums.AuthProvider
import org.hamcrest.Matchers.containsString
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.test.context.SpringBootTest
import org.springframework.boot.testcontainers.service.connection.ServiceConnection
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc
import org.springframework.jdbc.core.JdbcTemplate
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
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals

// 로그인 처리(회원 찾기·만들기)와 인증 경로의 응답 형식을 실제 DB로 확인한다. 제공자 통신은 로컬에서 직접 확인한다.
@SpringBootTest
@AutoConfigureMockMvc
@Testcontainers
@ActiveProfiles("test")
class AuthApiTest(
    @Autowired private val mvc: MockMvc,
    @Autowired private val jdbc: JdbcTemplate,
    @Autowired private val loginService: MemberLoginService,
) {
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

    private fun principal(memberId: Long) = DefaultOAuth2User(
        listOf(SimpleGrantedAuthority("ROLE_USER")),
        mapOf(MemberOAuth2UserService.MEMBER_ID to memberId.toString()),
        MemberOAuth2UserService.MEMBER_ID,
    )

    private fun count(table: String): Int = jdbc.queryForObject("SELECT count(*) FROM $table", Int::class.java)!!
}
