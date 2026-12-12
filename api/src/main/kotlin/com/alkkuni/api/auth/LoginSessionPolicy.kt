package com.alkkuni.api.auth

import jakarta.servlet.FilterChain
import jakarta.servlet.http.HttpServletRequest
import jakarta.servlet.http.HttpServletResponse
import jakarta.servlet.http.HttpSession
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Configuration
import org.springframework.security.core.context.SecurityContextHolder
import org.springframework.security.web.csrf.CookieCsrfTokenRepository
import org.springframework.security.web.csrf.CsrfToken
import org.springframework.security.web.csrf.CsrfTokenRepository
import org.springframework.session.web.http.CookieSerializer
import org.springframework.session.web.http.DefaultCookieSerializer
import org.springframework.stereotype.Component
import org.springframework.web.filter.OncePerRequestFilter
import java.time.Clock
import java.time.Duration

/**
 * 로그인 세션 수명(2026-12-06 정함, ADR-011 보강).
 * - 기본: 3시간 동안 요청이 없으면 끝, 로그인 뒤 최대 1일. 쿠키는 브라우저를 닫으면 사라진다.
 * - 로그인 유지(로그인 시작 때 ?remember=true): 로그인 뒤 7일. 그 안에서는 쉬어도 유지되고 쿠키도 7일 남는다.
 * - 관리자(ROLE_ADMIN, 2026-12-12): 30분 동안 요청이 없으면 끝, 최대 1일. 로그인 유지를 골라도 무시한다(PLANNING.md "관리자 운영 도구").
 * - 로그인을 시작만 하고 끝내지 않은 세션: 30분(server.servlet.session.timeout) 뒤 지워진다.
 * 무활동 만료는 Spring Session이 하고(maxInactiveInterval), 최대 수명은 Spring Session에 없어 LoginExpiryFilter가 본다.
 * "활동"은 세션 쿠키를 실은 api 요청이다. 화면은 Next 서버가 쿠키 없이 api를 부르므로, 브라우저의 /api/me·서랍 호출이 활동이 된다.
 */
@Component
class LoginSessionPolicy(private val clock: Clock) {

    // 로그인 시작(/oauth2/authorization/{id}) 때 고른 값을 세션에 적어 콜백까지 넘긴다. 앞서 고른 값이 남지 않게 매번 덮는다.
    fun rememberChoice(request: HttpServletRequest) {
        val session = request.getSession(true)
        if (request.getParameter(REMEMBER_PARAM) == "true") session.setAttribute(REMEMBER_CHOICE, true) else session.removeAttribute(REMEMBER_CHOICE)
    }

    // 로그인 성공 직후, 리다이렉트 응답이 나가기 전에 부른다. 세션 ID는 이미 바뀐 뒤라(세션 고정 방지) 새 쿠키가 이 응답에 실린다.
    // 관리자는 로그인 유지를 고를 수 없고 무활동 시간이 짧다. 관리자 계정이 열린 채 남는 시간을 줄인다
    fun applyOnLogin(request: HttpServletRequest, admin: Boolean = false) {
        val session = request.getSession(true)
        val remember = !admin && session.getAttribute(REMEMBER_CHOICE) == true
        session.removeAttribute(REMEMBER_CHOICE)
        val idle = when {
            admin -> ADMIN_IDLE_TIMEOUT
            remember -> REMEMBER_LIFETIME
            else -> IDLE_TIMEOUT
        }
        session.maxInactiveInterval = idle.toSeconds().toInt()
        session.setAttribute(EXPIRES_AT, clock.millis() + (if (remember) REMEMBER_LIFETIME else MAX_LIFETIME).toMillis())
        if (remember) {
            session.setAttribute(REMEMBERED, true)
            request.setAttribute(REMEMBERED, true) // 세션 쿠키 유효기간(sessionCookieSerializer)이 읽는다
        } else {
            session.removeAttribute(REMEMBERED)
        }
    }

    fun isExpired(session: HttpSession): Boolean = (session.getAttribute(EXPIRES_AT) as? Long)?.let { clock.millis() >= it } ?: false

    fun isRemembered(request: HttpServletRequest): Boolean =
        request.getAttribute(REMEMBERED) == true || request.getSession(false)?.getAttribute(REMEMBERED) == true

    companion object {
        const val REMEMBER_PARAM = "remember"
        const val REMEMBER_CHOICE = "alkkuni.login.rememberChoice"
        const val REMEMBERED = "alkkuni.login.remembered"
        const val EXPIRES_AT = "alkkuni.login.expiresAt"

        val IDLE_TIMEOUT: Duration = Duration.ofHours(3)
        val ADMIN_IDLE_TIMEOUT: Duration = Duration.ofMinutes(30)
        val MAX_LIFETIME: Duration = Duration.ofDays(1)
        val REMEMBER_LIFETIME: Duration = Duration.ofDays(7)
    }
}

// 최대 수명이 지난 세션을 지우고 이번 요청을 비로그인으로 처리한다. 보안 필터 안, 로그인 정보를 읽는 필터 바로 뒤에 둔다(SecurityConfig).
// 세션 쿠키가 있는 요청만 DB를 읽는다(쿠키가 없으면 getSession(false)가 바로 null).
class LoginExpiryFilter(private val policy: LoginSessionPolicy) : OncePerRequestFilter() {
    override fun doFilterInternal(request: HttpServletRequest, response: HttpServletResponse, chain: FilterChain) {
        val session = request.getSession(false)
        if (session != null && policy.isExpired(session)) {
            session.invalidate() // Spring Session이 DB 행을 지우고 쿠키도 비운다
            SecurityContextHolder.clearContext()
        }
        chain.doFilter(request, response)
    }
}

// CSRF 쿠키(XSRF-TOKEN)를 세션 쿠키와 같은 수명으로 둔다. 로그인 유지 세션인데 브라우저를 다시 열어 CSRF 쿠키만 사라지면
// 로그인된 화면에서 쓰기 요청이 403이 된다. CookieCsrfTokenRepository의 customizer는 쿠키를 지울 때(로그아웃)도 유효기간을
// 덮어써서, 유지 기간을 준 저장소와 기본 저장소를 나눠 두고 새 토큰을 저장할 때만 고른다.
class LoginCsrfTokenRepository(private val policy: LoginSessionPolicy) : CsrfTokenRepository {
    private val browserSession = CookieCsrfTokenRepository.withHttpOnlyFalse()
    private val remembered = CookieCsrfTokenRepository.withHttpOnlyFalse().apply {
        setCookieCustomizer { it.maxAge(LoginSessionPolicy.REMEMBER_LIFETIME) }
    }

    override fun generateToken(request: HttpServletRequest): CsrfToken = browserSession.generateToken(request)

    override fun saveToken(token: CsrfToken?, request: HttpServletRequest, response: HttpServletResponse) {
        val repository = if (token != null && policy.isRemembered(request)) remembered else browserSession
        repository.saveToken(token, request, response)
    }

    override fun loadToken(request: HttpServletRequest): CsrfToken? = browserSession.loadToken(request)
}

@Configuration
class SessionCookieConfig {
    // 세션 쿠키. Spring Boot 기본 직렬화기는 쿠키 유효기간이 하나라, 로그인 유지 세션만 7일을 주려고 직접 둔다.
    // 이 빈이 있으면 server.servlet.session.cookie.* 설정은 쓰이지 않는다. Secure는 요청이 HTTPS일 때 붙는다(운영은 forward-headers).
    // 쿠키는 세션 ID가 바뀔 때(로그인 성공)만 다시 내려가므로 7일은 로그인 시점부터 센다. 세션의 최대 수명과 같다.
    @Bean
    fun sessionCookieSerializer(): CookieSerializer {
        val delegate = DefaultCookieSerializer().apply {
            setCookieName("SESSION")
            setUseHttpOnlyCookie(true)
            // 제공자 콜백은 다른 사이트에서 오는 최상위 GET이라 Lax여야 쿠키가 실린다(Strict면 로그인 직후 세션을 못 찾는다)
            setSameSite("Lax")
        }
        return object : CookieSerializer by delegate {
            override fun writeCookieValue(cookieValue: CookieSerializer.CookieValue) {
                if (cookieValue.cookieValue.isNotEmpty() && cookieValue.request?.getAttribute(LoginSessionPolicy.REMEMBERED) == true) {
                    cookieValue.cookieMaxAge = LoginSessionPolicy.REMEMBER_LIFETIME.toSeconds().toInt()
                }
                delegate.writeCookieValue(cookieValue)
            }
        }
    }
}
