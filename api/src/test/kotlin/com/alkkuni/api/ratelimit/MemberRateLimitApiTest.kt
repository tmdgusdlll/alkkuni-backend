package com.alkkuni.api.ratelimit

import com.alkkuni.api.auth.MemberLoginService
import com.alkkuni.api.auth.MemberOAuth2UserService
import com.alkkuni.api.auth.SocialProfile
import com.alkkuni.core.member.enums.AuthProvider
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.extension.ExtendWith
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.test.context.SpringBootTest
import org.springframework.boot.test.system.CapturedOutput
import org.springframework.boot.test.system.OutputCaptureExtension
import org.springframework.boot.testcontainers.service.connection.ServiceConnection
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc
import org.springframework.security.core.authority.SimpleGrantedAuthority
import org.springframework.security.oauth2.core.user.DefaultOAuth2User
import org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf
import org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.oauth2Login
import org.springframework.test.context.ActiveProfiles
import org.springframework.test.web.servlet.MockMvc
import org.springframework.test.web.servlet.delete
import org.springframework.test.web.servlet.get
import org.springframework.test.web.servlet.put
import org.testcontainers.junit.jupiter.Container
import org.testcontainers.junit.jupiter.Testcontainers
import org.testcontainers.postgresql.PostgreSQLContainer
import kotlin.test.assertEquals
import kotlin.test.assertTrue

// 한도 2번, 다시 차는 데 1시간이라 테스트 중에 통이 다시 차지 않는다(시간에 기대지 않음).
// 서랍 빼기(DELETE)는 없는 제품이어도 204라 제품 데이터 없이 한도만 본다. 테스트마다 새 회원을 써서 버킷이 섞이지 않는다.
@SpringBootTest(
    properties = [
        "alkkuni.rate-limit.mode=ENFORCE",
        "alkkuni.rate-limit.limits.drawer-write.capacity=2",
        "alkkuni.rate-limit.limits.drawer-write.period=1h",
    ],
)
@AutoConfigureMockMvc
@Testcontainers
@ActiveProfiles("test")
class MemberRateLimitEnforceTest(
    @Autowired private val mvc: MockMvc,
    @Autowired private val loginService: MemberLoginService,
) {
    companion object {
        @Container
        @ServiceConnection
        val postgres = PostgreSQLContainer("postgres:17")
    }

    @Test
    fun `한도까지는 통과하고 넘으면 429·Retry-After·ApiResponse 형식이다`() {
        val user = login("enforce-a")
        repeat(2) { mvc.delete("/api/drawer/items/1") { with(user); with(csrf()) }.andExpect { status { isNoContent() } } }

        // 담기·빼기는 한 통을 나눠 쓴다
        val result = mvc.put("/api/drawer/items/1") { with(user); with(csrf()) }.andExpect {
            status { isTooManyRequests() }
            jsonPath("$.error.code") { value("TOO_MANY_REQUESTS") }
            jsonPath("$.error.message") { value("요청이 너무 잦습니다. 잠시 후 다시 시도해 주세요.") }
        }.andReturn()
        // 1시간에 2번이면 한 번 다시 차는 데 30분이다
        val retryAfter = result.response.getHeader("Retry-After")!!.toLong()
        assertTrue(retryAfter in 1700..1801, "Retry-After=$retryAfter")
        // 조회는 세지 않는다
        mvc.get("/api/drawer") { with(user) }.andExpect { status { isOk() } }
    }

    @Test
    fun `한 회원이 한도를 넘어도 다른 회원은 영향이 없다`() {
        val a = login("enforce-b")
        val b = login("enforce-c")
        repeat(3) { mvc.delete("/api/drawer/items/1") { with(a); with(csrf()) } }
        mvc.delete("/api/drawer/items/1") { with(a); with(csrf()) }.andExpect { status { isTooManyRequests() } }

        repeat(2) { mvc.delete("/api/drawer/items/1") { with(b); with(csrf()) }.andExpect { status { isNoContent() } } }
    }

    @Test
    fun `비로그인 요청은 앱 제한을 거치지 않고 401이다`() {
        repeat(5) {
            mvc.delete("/api/drawer/items/1") { with(csrf()) }.andExpect {
                status { isUnauthorized() }
                jsonPath("$.error.code") { value("UNAUTHORIZED") }
            }
        }
    }

    private fun login(providerUserId: String) = oauth2Login().oauth2User(principal(loginService, providerUserId))
}

@SpringBootTest(
    properties = [
        "alkkuni.rate-limit.mode=LOG_ONLY",
        "alkkuni.rate-limit.limits.drawer-write.capacity=2",
        "alkkuni.rate-limit.limits.drawer-write.period=1h",
    ],
)
@AutoConfigureMockMvc
@Testcontainers
@ActiveProfiles("test")
@ExtendWith(OutputCaptureExtension::class)
class MemberRateLimitLogOnlyTest(
    @Autowired private val mvc: MockMvc,
    @Autowired private val loginService: MemberLoginService,
) {
    companion object {
        @Container
        @ServiceConnection
        val postgres = PostgreSQLContainer("postgres:17")
    }

    @Test
    fun `LOG_ONLY면 한도를 넘어도 204이고 회원 id·경로 패턴·한도를 warn으로 남긴다`(output: CapturedOutput) {
        val user = oauth2Login().oauth2User(principal(loginService, "log-only"))
        repeat(2) { mvc.delete("/api/drawer/items/1") { with(user); with(csrf()) } }
        assertTrue("회원 호출 한도 초과" !in output.out)

        repeat(2) { mvc.delete("/api/drawer/items/1") { with(user); with(csrf()) }.andExpect { status { isNoContent() } } }
        val lines = output.out.lines().filter { "회원 호출 한도 초과" in it }
        assertEquals(2, lines.size)
        assertTrue(lines.all { "WARN" in it && "mode=LOG_ONLY limit=drawer-write" in it && "DELETE /api/drawer/items/{productId} (2회/PT1H)" in it })
    }
}

private fun principal(loginService: MemberLoginService, providerUserId: String): DefaultOAuth2User {
    val memberId = loginService.login(SocialProfile(AuthProvider.KAKAO, providerUserId, null, false, null)).id!!
    return DefaultOAuth2User(
        listOf(SimpleGrantedAuthority("ROLE_USER")),
        mapOf(MemberOAuth2UserService.MEMBER_ID to memberId.toString()),
        MemberOAuth2UserService.MEMBER_ID,
    )
}
