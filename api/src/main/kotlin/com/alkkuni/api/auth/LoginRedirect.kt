package com.alkkuni.api.auth

import jakarta.servlet.http.HttpServletRequest
import java.net.URLEncoder

/**
 * 로그인 뒤 돌아갈 화면(서랍 담기를 누른 제품 화면 등). 로그인 시작 때 ?redirect=/products/12 로 받아 세션에 두고,
 * 로그인 성공 때 프론트 주소 뒤에 붙여 보낸다. 세션 속성은 로그인 때 세션 ID가 바뀌어도 넘어간다.
 *
 * open redirect 방지: 우리 사이트 안 경로만 받는다. 프론트 주소 뒤에 붙이므로 다른 호스트로는 못 가지만,
 * "//evil.com"(프로토콜 상대 주소), 역슬래시(브라우저가 /로 읽음), 공백·제어 문자(헤더 분리)는 따로 막는다.
 * 한글 등은 프론트가 퍼센트 인코딩해서 보낸다(Location 헤더는 ASCII만).
 */
object LoginRedirect {
    const val PARAM = "redirect"
    const val ATTRIBUTE = "alkkuni.login.redirect"
    private const val MAX_LENGTH = 512

    // 앞서 고른 값이 남지 않게 매번 덮는다(LoginSessionPolicy.rememberChoice와 같다)
    fun remember(request: HttpServletRequest) {
        val session = request.getSession(true)
        val path = request.getParameter(PARAM)?.takeIf(::isSafePath)
        if (path != null) session.setAttribute(ATTRIBUTE, path) else session.removeAttribute(ATTRIBUTE)
    }

    // 로그인 성공: 돌아갈 화면(없으면 메인)
    fun successUrl(frontUrl: String, request: HttpServletRequest): String = frontUrl.trimEnd('/') + (pop(request) ?: "/")

    // 로그인 실패: 메인의 ?loginError=1(프론트가 로그인 화면으로 넘긴다)에 돌아갈 화면을 redirect로 덧붙여, 다시 로그인할 때 이어 쓰게 한다
    fun failureUrl(frontUrl: String, request: HttpServletRequest): String {
        val base = frontUrl.trimEnd('/') + "/?loginError=1"
        return pop(request)?.let { "$base&$PARAM=" + URLEncoder.encode(it, Charsets.UTF_8) } ?: base
    }

    // 한 번 꺼내고 지운다
    private fun pop(request: HttpServletRequest): String? {
        val session = request.getSession(false) ?: return null
        val path = session.getAttribute(ATTRIBUTE) as? String
        session.removeAttribute(ATTRIBUTE)
        return path
    }

    fun isSafePath(path: String): Boolean =
        path.length <= MAX_LENGTH &&
            path.startsWith("/") &&
            !path.startsWith("//") &&
            path.all { it in '!'..'~' && it != '\\' } // 보이는 ASCII만(공백·제어 문자·비ASCII 제외), 역슬래시 제외
}
