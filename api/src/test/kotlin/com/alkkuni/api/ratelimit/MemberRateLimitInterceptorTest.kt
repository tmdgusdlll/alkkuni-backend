package com.alkkuni.api.ratelimit

import com.alkkuni.api.auth.MemberOAuth2UserService
import com.alkkuni.api.common.ApiException
import io.micrometer.core.instrument.simple.SimpleMeterRegistry
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import org.springframework.mock.web.MockHttpServletRequest
import org.springframework.mock.web.MockHttpServletResponse
import org.springframework.security.core.authority.SimpleGrantedAuthority
import org.springframework.security.core.context.SecurityContextHolder
import org.springframework.security.oauth2.client.authentication.OAuth2AuthenticationToken
import org.springframework.security.oauth2.core.user.DefaultOAuth2User
import java.time.Duration
import kotlin.test.assertEquals
import kotlin.test.assertTrue

// 경로 패턴(/api/drawer/items/**)에 걸리는 조회 요청은 MVC 테스트로 만들기 어려워(해당 경로에 GET 매핑이 없음) 인터셉터를 바로 부른다
class MemberRateLimitInterceptorTest {

    private val exceeded = SimpleMeterRegistry().counter("t")
    private val interceptor = MemberRateLimitInterceptor("t", RateLimit(1, Duration.ofHours(1)), RateLimitMode.ENFORCE, exceeded)

    @AfterEach
    fun clear() = SecurityContextHolder.clearContext()

    @Test
    fun `한도를 다 쓴 뒤에도 조회(GET·HEAD·OPTIONS)는 세지 않는다`() {
        loginAs(1)
        assertTrue(call("DELETE"))
        assertThrows<ApiException> { call("PUT") }
        listOf("GET", "HEAD", "OPTIONS").forEach { assertTrue(call(it), it) }
        assertEquals(1.0, exceeded.count()) // 넘친 PUT 한 번만 센다
    }

    @Test
    fun `비로그인은 세지 않는다(Security가 막는다)`() {
        repeat(3) { assertTrue(call("PUT")) }
    }

    @Test
    fun `잘못된 한도 값은 만들 때 실패한다`() {
        assertThrows<IllegalArgumentException> { RateLimit(0, Duration.ofMinutes(1)) }
        assertThrows<IllegalArgumentException> { RateLimit(1, Duration.ZERO) }
    }

    private fun call(method: String) =
        interceptor.preHandle(MockHttpServletRequest(method, "/api/drawer/items/1"), MockHttpServletResponse(), Any())

    private fun loginAs(memberId: Long) {
        val user = DefaultOAuth2User(
            listOf(SimpleGrantedAuthority("ROLE_USER")),
            mapOf(MemberOAuth2UserService.MEMBER_ID to memberId.toString()),
            MemberOAuth2UserService.MEMBER_ID,
        )
        SecurityContextHolder.getContext().authentication = OAuth2AuthenticationToken(user, user.authorities, "kakao")
    }
}
