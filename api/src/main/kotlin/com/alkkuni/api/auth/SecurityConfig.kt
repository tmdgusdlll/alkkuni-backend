package com.alkkuni.api.auth

import com.alkkuni.api.common.ApiResponse
import com.alkkuni.api.common.ErrorCode
import jakarta.servlet.http.HttpServletRequest
import jakarta.servlet.http.HttpServletResponse
import org.springframework.beans.factory.annotation.Value
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Configuration
import org.springframework.http.HttpStatus
import org.springframework.http.MediaType
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity
import org.springframework.security.config.annotation.web.builders.HttpSecurity
import org.springframework.security.oauth2.client.registration.ClientRegistrationRepository
import org.springframework.security.oauth2.client.web.DefaultOAuth2AuthorizationRequestResolver
import org.springframework.security.oauth2.client.web.OAuth2AuthorizationRequestResolver
import org.springframework.security.oauth2.core.OAuth2AuthenticationException
import org.springframework.security.oauth2.core.endpoint.OAuth2AuthorizationRequest
import org.springframework.security.web.SecurityFilterChain
import org.springframework.security.web.authentication.logout.HttpStatusReturningLogoutSuccessHandler
import org.springframework.security.web.context.SecurityContextHolderFilter
import org.springframework.security.web.csrf.CsrfTokenRequestAttributeHandler
import org.springframework.security.web.savedrequest.NullRequestCache
import tools.jackson.databind.json.JsonMapper

/**
 * 소셜 로그인(PLANNING.md "인증"). 로그인 상태는 세션 쿠키, 세션은 Postgres(spring-session-jdbc)에 둔다.
 *
 * 흐름: 프론트 로그인 버튼 → /oauth2/authorization/{kakao|naver|google}[?remember=true] → 제공자 → /login/oauth2/code/{id}
 *   → MemberOAuth2UserService가 회원을 찾거나 만들고 → 프론트 주소(alkkuni.auth.front-url)로 돌려보낸다.
 *   실패하면 같은 주소에 ?loginError=1을 붙인다. 프론트는 GET /api/me로 로그인 여부를 안다.
 *
 * 공개 조회 API는 지금처럼 로그인 없이 열어 둔다. 로그인이 필요한 경로만 authenticated로 적는다.
 * API 응답이 JSON이라 로그인 화면으로 리다이렉트하지 않고 401·403을 ApiResponse 형식으로 준다.
 */
@Configuration
@EnableMethodSecurity
class SecurityConfig(
    private val memberOAuth2UserService: MemberOAuth2UserService,
    private val loginSessionPolicy: LoginSessionPolicy,
    private val clientRegistrationRepository: ClientRegistrationRepository,
    private val jsonMapper: JsonMapper,
    @Value("\${alkkuni.auth.front-url}") private val frontUrl: String,
) {

    @Bean
    fun securityFilterChain(http: HttpSecurity): SecurityFilterChain {
        http
            .authorizeHttpRequests {
                // 관리자 API. 서비스에도 @PreAuthorize를 건다(PLANNING.md "관리자 운영 도구" 권한)
                it.requestMatchers("/api/admin/**").hasRole("ADMIN")
                    .requestMatchers("/api/me", "/api/me/**", "/api/drawer", "/api/drawer/**").authenticated()
                    .anyRequest().permitAll()
            }
            .oauth2Login { login ->
                login.authorizationEndpoint { it.authorizationRequestResolver(rememberChoiceResolver()) }
                login.userInfoEndpoint { it.userService(memberOAuth2UserService) }
                // 세션 수명(로그인 유지 여부)을 정한 뒤 로그인 시작 때 받은 화면(없으면 메인)으로 보낸다(LoginRedirect)
                login.successHandler { request, response, authentication ->
                    loginSessionPolicy.applyOnLogin(request, admin = authentication.authorities.any { it.authority == "ROLE_ADMIN" })
                    response.sendRedirect(LoginRedirect.successUrl(frontUrl, request))
                }
                // 실패 이유(예외 메시지)는 화면에 내보내지 않는다. 제공자 응답이나 사용자 ID가 들어 있을 수 있다.
                // 오류 코드(authorization_request_not_found 등)는 사용자 정보가 없어 로그에 남긴다. 원인을 가려내는 데 필요하다.
                login.failureHandler { request, response, ex ->
                    log.warn("소셜 로그인 실패: {} {}", ex.javaClass.simpleName, (ex as? OAuth2AuthenticationException)?.error?.errorCode)
                    response.sendRedirect(LoginRedirect.failureUrl(frontUrl, request))
                }
            }
            .logout {
                it.logoutUrl("/api/auth/logout")
                    .logoutSuccessHandler(HttpStatusReturningLogoutSuccessHandler(HttpStatus.NO_CONTENT))
            }
            // 세션 쿠키를 쓰므로 CSRF를 켠다(PLANNING.md). 토큰은 XSRF-TOKEN 쿠키로 주고, 프론트가 X-XSRF-TOKEN 헤더로 돌려보낸다.
            // csrf.spa()는 쓰지 않는다. spa()는 모든 요청에서 토큰을 미리 만들어, 쿠키 없는 첫 요청이면 공개 GET 응답에도
            // Set-Cookie가 붙는다(테스트로 확인). CloudFront가 캐시하는 응답에 쿠키가 섞이지 않게, 토큰은 읽을 때만 만든다.
            // 쿠키는 GET /api/me가 만든다(MeController). 헤더 값은 쿠키 값 그대로 비교한다(BREACH 마스킹은 HTML 폼용이라 필요 없다).
            // 쿠키 수명은 세션과 맞춘다(LoginCsrfTokenRepository).
            .csrf {
                it.csrfTokenRepository(LoginCsrfTokenRepository(loginSessionPolicy))
                    .csrfTokenRequestHandler(CsrfTokenRequestAttributeHandler())
                    // 제공자 서버가 부르는 연결 해제 알림은 쿠키·토큰이 없다. 키·서명으로 확인한다(UnlinkWebhookController)
                    // 이메일 확인 링크는 메일 앱이 연 브라우저에서 와 로그인·XSRF 쿠키가 없을 수 있다. 비밀은 토큰이다(AlertSettingController)
                    .ignoringRequestMatchers("/api/auth/unlink/**", "/api/email/verify")
            }
            // 최대 수명(1일·7일)이 지난 세션은 로그인 정보를 읽은 직후 지운다(LoginSessionPolicy)
            .addFilterAfter(LoginExpiryFilter(loginSessionPolicy), SecurityContextHolderFilter::class.java)
            // 비로그인 요청을 세션에 저장하지 않는다. 켜 두면 401마다 세션 행이 DB에 생긴다.
            .requestCache { it.requestCache(NullRequestCache()) }
            .exceptionHandling {
                it.authenticationEntryPoint { _, response, _ -> response.writeError(ErrorCode.UNAUTHORIZED) }
                it.accessDeniedHandler { _, response, _ -> response.writeError(ErrorCode.FORBIDDEN) }
            }
        return http.build()
    }

    // 기본 로그인 시작 처리에 "로그인 유지" 선택(?remember=true)과 돌아갈 화면(?redirect=)을 세션에 적는 일만 더한다
    private fun rememberChoiceResolver(): OAuth2AuthorizationRequestResolver {
        val delegate = DefaultOAuth2AuthorizationRequestResolver(clientRegistrationRepository, "/oauth2/authorization")
        return object : OAuth2AuthorizationRequestResolver {
            override fun resolve(request: HttpServletRequest): OAuth2AuthorizationRequest? =
                delegate.resolve(request)?.also { rememberStart(request) }

            override fun resolve(request: HttpServletRequest, clientRegistrationId: String): OAuth2AuthorizationRequest? =
                delegate.resolve(request, clientRegistrationId)?.also { rememberStart(request) }
        }
    }

    private fun rememberStart(request: HttpServletRequest) {
        loginSessionPolicy.rememberChoice(request)
        LoginRedirect.remember(request)
    }

    private fun HttpServletResponse.writeError(code: ErrorCode) {
        status = code.status.value()
        contentType = MediaType.APPLICATION_JSON_VALUE
        characterEncoding = Charsets.UTF_8.name()
        writer.write(jsonMapper.writeValueAsString(ApiResponse.error(code)))
    }

    companion object {
        private val log = org.slf4j.LoggerFactory.getLogger(SecurityConfig::class.java)
    }
}
