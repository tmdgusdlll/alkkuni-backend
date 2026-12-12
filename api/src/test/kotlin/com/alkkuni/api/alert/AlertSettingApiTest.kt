package com.alkkuni.api.alert

import com.alkkuni.api.auth.MemberLoginService
import com.alkkuni.api.auth.MemberOAuth2UserService
import com.alkkuni.api.auth.SocialProfile
import com.alkkuni.api.mail.EmailSender
import com.alkkuni.core.member.enums.AuthProvider
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.test.context.SpringBootTest
import org.springframework.boot.test.context.TestConfiguration
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Primary
import org.springframework.boot.testcontainers.service.connection.ServiceConnection
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc
import org.springframework.http.MediaType
import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.security.core.authority.SimpleGrantedAuthority
import org.springframework.security.oauth2.core.user.DefaultOAuth2User
import org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf
import org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.oauth2Login
import org.springframework.test.context.ActiveProfiles
import org.springframework.test.web.servlet.MockMvc
import org.springframework.test.web.servlet.get
import org.springframework.test.web.servlet.post
import org.springframework.test.web.servlet.put
import org.testcontainers.junit.jupiter.Container
import org.testcontainers.junit.jupiter.Testcontainers
import org.testcontainers.postgresql.PostgreSQLContainer
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

// 회수 알림 이메일 입력·확인·알림 끄기를 실제 DB로 확인한다. 메일은 보내지 않고 받은 본문에서 토큰을 꺼낸다.
@SpringBootTest
@AutoConfigureMockMvc
@Testcontainers
@ActiveProfiles("test")
@org.springframework.context.annotation.Import(RecordingEmailSenderConfig::class)
class AlertSettingApiTest(
    @Autowired private val mvc: MockMvc,
    @Autowired private val jdbc: JdbcTemplate,
    @Autowired private val loginService: MemberLoginService,
    @Autowired private val emailSender: RecordingEmailSender,
) {
    companion object {
        @Container
        @ServiceConnection
        val postgres = PostgreSQLContainer("postgres:17")
    }

    @BeforeEach
    fun clean() {
        jdbc.update("DELETE FROM member") // email_verification은 ON DELETE CASCADE
        emailSender.reset()
    }

    @Test
    fun `입력한 주소는 링크를 누르기 전까지 바뀌지 않고 누르면 확인된 주소가 된다`() {
        val (memberId, user) = login("a", email = "old@kakao.com", verified = true)

        requestEmail(user, "  New@Example.com ".trim()).andExpect { status { isAccepted() } }
        val (to, text) = sentMail()
        assertEquals("new@example.com", to)
        assertTrue("http://localhost:3000/email/verify?token=" in text)
        // 토큰 원문은 DB에 없다
        assertFalse(token(text) in jdbc.queryForObject("SELECT token_hash FROM email_verification", String::class.java)!!)

        mvc.get("/api/me") { with(user) }.andExpect {
            jsonPath("$.data.email") { value("old@kakao.com") }
            jsonPath("$.data.recallAlertEnabled") { value(true) }
        }

        // 링크는 로그인·CSRF 없이 연다
        verifyToken(token(text)).andExpect { status { isNoContent() } }
        mvc.get("/api/me") { with(user) }.andExpect {
            jsonPath("$.data.email") { value("new@example.com") }
            jsonPath("$.data.emailVerified") { value(true) }
        }

        // 같은 링크는 다시 못 쓴다
        verifyToken(token(text)).andExpect {
            status { isBadRequest() }
            jsonPath("$.error.code") { value("EMAIL_TOKEN_INVALID") }
        }

        // 다음 로그인 때 제공자 이메일로 덮지 않는다
        loginService.login(SocialProfile(AuthProvider.KAKAO, "a", "old@kakao.com", true, null))
        assertEquals("new@example.com", jdbc.queryForObject("SELECT email FROM member WHERE id = ?", String::class.java, memberId))
    }

    @Test
    fun `새 메일을 받으면 이전 링크는 무효이고 만료된 링크도 못 쓴다`() {
        val (memberId, user) = login("a")
        requestEmail(user, "first@example.com").andExpect { status { isAccepted() } }
        val first = token(sentMail().second)
        jdbc.update("UPDATE email_verification SET sent_at = sent_at - interval '2 minutes'")
        emailSender.reset()

        requestEmail(user, "second@example.com").andExpect { status { isAccepted() } }
        val second = token(sentMail().second)
        verifyToken(first).andExpect { status { isBadRequest() } }

        jdbc.update("UPDATE email_verification SET expires_at = now() - interval '1 second'")
        verifyToken(second).andExpect { status { isBadRequest() } }
        assertNull(jdbc.queryForObject("SELECT email FROM member WHERE id = ?", String::class.java, memberId))
    }

    @Test
    fun `확인 메일은 1분에 한 통 하루 5통까지다`() {
        val (_, user) = login("a")
        requestEmail(user, "a@example.com").andExpect { status { isAccepted() } }
        requestEmail(user, "a@example.com").andExpect {
            status { isTooManyRequests() }
            jsonPath("$.error.code") { value("EMAIL_SEND_TOO_SOON") }
        }
        repeat(EmailVerificationService.DAILY_LIMIT - 1) {
            jdbc.update("UPDATE email_verification SET sent_at = sent_at - interval '2 minutes'")
            requestEmail(user, "a@example.com").andExpect { status { isAccepted() } }
        }
        jdbc.update("UPDATE email_verification SET sent_at = sent_at - interval '2 minutes'")
        requestEmail(user, "a@example.com").andExpect { status { isTooManyRequests() } }
        assertEquals(EmailVerificationService.DAILY_LIMIT, emailSender.sent.size)

        // 날이 바뀌면 다시 보낼 수 있다
        jdbc.update("UPDATE email_verification SET sent_at = sent_at - interval '1 day', sent_date = sent_date - 1")
        requestEmail(user, "a@example.com").andExpect { status { isAccepted() } }
    }

    @Test
    fun `발송이 실패하면 횟수가 남지 않아 바로 다시 보낼 수 있다`() {
        val (_, user) = login("a")
        emailSender.fail = true
        requestEmail(user, "a@example.com").andExpect { status { isInternalServerError() } }
        assertEquals(0, jdbc.queryForObject("SELECT count(*) FROM email_verification", Int::class.java))
    }

    @Test
    fun `이미 확인된 같은 주소면 메일을 보내지 않고 다음 로그인 때 덮이지 않게 한다`() {
        // 제공자가 대문자 섞인 주소를 줘도 같은 주소로 본다(PR #93 리뷰)
        val (memberId, user) = login("a", email = "Same@Example.com", verified = true)
        // 제공자 주소는 확인됐어도 회원이 "이 주소로 받기"를 누르기 전엔 알림 주소로 확정되지 않는다
        mvc.get("/api/me") { with(user) }.andExpect { jsonPath("$.data.alertEmailConfirmed") { value(false) } }

        requestEmail(user, "Same@Example.com").andExpect { status { isNoContent() } }
        assertTrue(emailSender.sent.isEmpty())
        mvc.get("/api/me") { with(user) }.andExpect { jsonPath("$.data.alertEmailConfirmed") { value(true) } }

        // 제공자 이메일 동의를 철회하고 다시 로그인해도 회원이 고른 주소는 남는다
        loginService.login(SocialProfile(AuthProvider.KAKAO, "a", null, false, null))
        assertEquals("same@example.com", jdbc.queryForObject("SELECT email FROM member WHERE id = ?", String::class.java, memberId))
    }

    @Test
    fun `잘못된 주소·비로그인·CSRF 없음은 막는다`() {
        val (_, user) = login("a")
        requestEmail(user, "not-an-email").andExpect {
            status { isBadRequest() }
            jsonPath("$.error.code") { value("INVALID_INPUT") }
        }
        mvc.put("/api/me/email") {
            with(csrf()); contentType = MediaType.APPLICATION_JSON; content = """{"email":"a@example.com"}"""
        }.andExpect { status { isUnauthorized() } }
        mvc.put("/api/me/email") {
            with(user); contentType = MediaType.APPLICATION_JSON; content = """{"email":"a@example.com"}"""
        }.andExpect { status { isForbidden() } }
        assertTrue(emailSender.sent.isEmpty())
    }

    @Test
    fun `회수 알림을 끄고 켠다`() {
        val (_, user) = login("a")
        mvc.put("/api/me/recall-alert") {
            with(user); with(csrf()); contentType = MediaType.APPLICATION_JSON; content = """{"enabled":false}"""
        }.andExpect { status { isNoContent() } }
        mvc.get("/api/me") { with(user) }.andExpect { jsonPath("$.data.recallAlertEnabled") { value(false) } }

        mvc.put("/api/me/recall-alert") {
            with(user); with(csrf()); contentType = MediaType.APPLICATION_JSON; content = """{}"""
        }.andExpect { status { isBadRequest() } }
        mvc.put("/api/me/recall-alert") {
            with(csrf()); contentType = MediaType.APPLICATION_JSON; content = """{"enabled":true}"""
        }.andExpect { status { isUnauthorized() } }
    }

    private fun requestEmail(user: org.springframework.test.web.servlet.request.RequestPostProcessor, email: String) =
        mvc.put("/api/me/email") {
            with(user); with(csrf()); contentType = MediaType.APPLICATION_JSON; content = """{"email":"$email"}"""
        }

    private fun verifyToken(token: String) = mvc.post("/api/email/verify") {
        contentType = MediaType.APPLICATION_JSON; content = """{"token":"$token"}"""
    }

    private fun sentMail(): Pair<String, String> = emailSender.sent.single()

    private fun token(text: String): String = Regex("token=([A-Za-z0-9_-]+)").find(text)!!.groupValues[1]

    private fun login(providerUserId: String, email: String? = null, verified: Boolean = false) =
        loginService.login(SocialProfile(AuthProvider.KAKAO, providerUserId, email, verified, null)).id!!.let { id ->
            id to oauth2Login().oauth2User(
                DefaultOAuth2User(
                    listOf(SimpleGrantedAuthority("ROLE_USER")),
                    mapOf(MemberOAuth2UserService.MEMBER_ID to id.toString()),
                    MemberOAuth2UserService.MEMBER_ID,
                ),
            )
        }
}

// 보내지 않고 받는 사람·본문만 적어 둔다. fail이면 SES 오류처럼 예외를 던진다
class RecordingEmailSender : EmailSender {
    val sent = mutableListOf<Pair<String, String>>()
    var fail = false

    override fun send(to: String, subject: String, text: String) {
        if (fail) throw RuntimeException("SES 오류")
        sent += to to text
    }

    fun reset() {
        sent.clear()
        fail = false
    }
}

@TestConfiguration
class RecordingEmailSenderConfig {
    @Bean
    @Primary
    fun recordingEmailSender() = RecordingEmailSender()
}
