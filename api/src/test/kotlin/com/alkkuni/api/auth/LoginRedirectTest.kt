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
    fun `성공하면 돌아갈 화면으로 보내고 한 번 꺼낸 값은 지워져 다음엔 메인이다`() {
        val request = started("/products/12?tab=1")

        assertEquals("https://kuromi.click/products/12?tab=1", LoginRedirect.successUrl(FRONT, request))
        assertEquals("https://kuromi.click/", LoginRedirect.successUrl(FRONT, request))
        assertEquals("http://localhost:3000/", LoginRedirect.successUrl("http://localhost:3000", MockHttpServletRequest()))
    }

    @Test
    fun `실패하면 메인 loginError에 돌아갈 화면을 인코딩해 붙이고 없으면 기존 주소 그대로다`() {
        assertEquals(
            "https://kuromi.click/?loginError=1&redirect=%2Fproducts%2F12%3Ftab%3D1",
            LoginRedirect.failureUrl(FRONT, started("/products/12?tab=1")),
        )
        assertEquals("https://kuromi.click/?loginError=1", LoginRedirect.failureUrl(FRONT, MockHttpServletRequest()))
    }

    @Test
    fun `안전하지 않은 값으로 다시 시작하면 앞서 적은 화면도 지운다`() {
        val request = started("/products/12")
        request.removeAllParameters()
        request.addParameter(LoginRedirect.PARAM, "//evil.com")
        LoginRedirect.remember(request)

        assertEquals("https://kuromi.click/", LoginRedirect.successUrl(FRONT, request))
    }

    private fun started(path: String) =
        MockHttpServletRequest().apply { addParameter(LoginRedirect.PARAM, path) }.also(LoginRedirect::remember)

    companion object {
        private const val FRONT = "https://kuromi.click/"
    }
}
