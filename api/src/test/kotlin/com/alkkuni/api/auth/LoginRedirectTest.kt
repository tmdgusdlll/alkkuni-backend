package com.alkkuni.api.auth

import org.junit.jupiter.api.Test
import org.springframework.mock.web.MockHttpServletRequest
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class LoginRedirectTest {

    @Test
    fun `사이트 안 경로만 받는다`() {
        listOf("/", "/products/12", "/search?q=%EB%B9%84%ED%83%80%EB%AF%BC&page=2", "/@evil.com").forEach {
            assertTrue(LoginRedirect.isSafePath(it), it)
        }
        listOf(
            "", "products/12", "https://evil.com", "//evil.com", "/\\evil.com", "/\\/evil.com",
            "/a\r\nSet-Cookie: x=1", "/a b", "/\tevil", "/검색", "/" + "a".repeat(512),
        ).forEach { assertFalse(LoginRedirect.isSafePath(it), it) }
    }

    @Test
    fun `돌아갈 화면은 한 번 꺼내면 지워지고 없으면 메인이다`() {
        val request = MockHttpServletRequest().apply { addParameter(LoginRedirect.PARAM, "/products/12") }
        LoginRedirect.remember(request)

        assertEquals("/products/12", LoginRedirect.pop(request))
        assertEquals("/", LoginRedirect.pop(request))
        assertEquals("/", LoginRedirect.pop(MockHttpServletRequest()))
    }

    @Test
    fun `안전하지 않은 값으로 다시 시작하면 앞서 적은 화면도 지운다`() {
        val request = MockHttpServletRequest().apply { addParameter(LoginRedirect.PARAM, "/products/12") }
        LoginRedirect.remember(request)
        request.removeAllParameters()
        request.addParameter(LoginRedirect.PARAM, "//evil.com")
        LoginRedirect.remember(request)

        assertEquals("/", LoginRedirect.pop(request))
    }
}
