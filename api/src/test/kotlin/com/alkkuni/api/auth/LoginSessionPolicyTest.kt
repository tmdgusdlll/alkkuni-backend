package com.alkkuni.api.auth

import org.junit.jupiter.api.Test
import org.springframework.mock.web.MockHttpServletRequest
import org.springframework.mock.web.MockHttpServletResponse
import org.springframework.session.web.http.CookieSerializer
import java.time.Clock
import java.time.Instant
import java.time.ZoneOffset
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

// 로그인 성공 때 정하는 세션 수명과 세션 쿠키 유효기간
class LoginSessionPolicyTest {
    private val now = Instant.parse("2026-12-06T12:00:00Z")
    private val policy = LoginSessionPolicy(Clock.fixed(now, ZoneOffset.UTC))
    private val serializer = SessionCookieConfig().sessionCookieSerializer()

    @Test
    fun `기본 로그인은 3시간 무활동이면 끝나고 최대 1일이다`() {
        val request = startLogin(remember = null)
        policy.applyOnLogin(request)

        val session = request.session!!
        assertEquals(3 * 60 * 60, session.maxInactiveInterval)
        assertEquals(now.plusSeconds(24 * 60 * 60).toEpochMilli(), session.getAttribute(LoginSessionPolicy.EXPIRES_AT))
        assertFalse(policy.isRemembered(request))
    }

    @Test
    fun `로그인 유지를 고르면 7일이고 고른 값은 세션에서 지운다`() {
        val request = startLogin(remember = "true")
        policy.applyOnLogin(request)

        val session = request.session!!
        assertEquals(7 * 24 * 60 * 60, session.maxInactiveInterval)
        assertEquals(now.plusSeconds(7 * 24 * 60 * 60).toEpochMilli(), session.getAttribute(LoginSessionPolicy.EXPIRES_AT))
        assertNull(session.getAttribute(LoginSessionPolicy.REMEMBER_CHOICE))
        assertTrue(policy.isRemembered(request))
    }

    @Test
    fun `앞서 로그인 유지를 골랐어도 다시 시작할 때 안 고르면 기본이다`() {
        val request = startLogin(remember = "true")
        request.removeParameter(LoginSessionPolicy.REMEMBER_PARAM)
        policy.rememberChoice(request)
        policy.applyOnLogin(request)

        assertEquals(3 * 60 * 60, request.session!!.maxInactiveInterval)
    }

    @Test
    fun `관리자는 로그인 유지를 골라도 30분 무활동이면 끝나고 최대 1일이다`() {
        val request = startLogin(remember = "true")
        policy.applyOnLogin(request, admin = true)

        val session = request.session!!
        assertEquals(30 * 60, session.maxInactiveInterval)
        assertEquals(now.plusSeconds(24 * 60 * 60).toEpochMilli(), session.getAttribute(LoginSessionPolicy.EXPIRES_AT))
        assertNull(session.getAttribute(LoginSessionPolicy.REMEMBER_CHOICE))
        assertFalse(policy.isRemembered(request))
    }

    @Test
    fun `최대 수명 시각이 되면 만료다`() {
        val request = startLogin(remember = null)
        policy.applyOnLogin(request)
        val session = request.session!!

        assertFalse(policy.isExpired(session))
        assertFalse(LoginSessionPolicy(Clock.fixed(now.plusSeconds(24 * 60 * 60 - 1), ZoneOffset.UTC)).isExpired(session))
        assertTrue(LoginSessionPolicy(Clock.fixed(now.plusSeconds(24 * 60 * 60), ZoneOffset.UTC)).isExpired(session))
    }

    @Test
    fun `세션 쿠키는 로그인 유지일 때만 7일이고 아니면 브라우저를 닫으면 사라진다`() {
        val remembered = startLogin(remember = "true").also { policy.applyOnLogin(it) }
        assertTrue(cookie(remembered, "abc").contains("Max-Age=604800"))
        assertTrue(cookie(remembered, "abc").contains("HttpOnly; SameSite=Lax"))

        val plain = startLogin(remember = null).also { policy.applyOnLogin(it) }
        assertFalse(cookie(plain, "abc").contains("Max-Age"))

        // 로그아웃 등으로 쿠키를 지울 때는 유지 여부와 상관없이 바로 지운다
        assertTrue(cookie(remembered, "").contains("Max-Age=0"))
    }

    private fun startLogin(remember: String?): MockHttpServletRequest {
        val request = MockHttpServletRequest()
        remember?.let { request.setParameter(LoginSessionPolicy.REMEMBER_PARAM, it) }
        policy.rememberChoice(request)
        return request
    }

    private fun cookie(request: MockHttpServletRequest, value: String): String {
        val response = MockHttpServletResponse()
        val cookieValue = CookieSerializer.CookieValue(request, response, value)
        if (value.isEmpty()) cookieValue.cookieMaxAge = 0
        serializer.writeCookieValue(cookieValue)
        return response.getHeader("Set-Cookie")!!
    }
}
