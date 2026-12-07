package com.alkkuni.api.auth

import org.slf4j.LoggerFactory
import org.springframework.security.core.authority.SimpleGrantedAuthority
import org.springframework.security.oauth2.client.userinfo.DefaultOAuth2UserService
import org.springframework.security.oauth2.client.userinfo.OAuth2UserRequest
import org.springframework.security.oauth2.core.OAuth2AuthenticationException
import org.springframework.security.oauth2.core.OAuth2Error
import org.springframework.security.oauth2.core.user.DefaultOAuth2User
import org.springframework.security.oauth2.core.user.OAuth2User
import org.springframework.stereotype.Service

/**
 * 제공자 사용자 정보를 받아 회원을 찾거나 만들고, 세션에 둘 로그인 주체를 만든다.
 * 세션(SPRING_SESSION)에는 회원 ID와 역할만 남긴다. 제공자 응답(이메일 등)을 통째로 세션에 직렬화하지 않는다.
 * 주체 이름이 회원 ID라 SPRING_SESSION.PRINCIPAL_NAME으로 회원의 세션을 찾아 지울 수 있다(탈퇴·연결 해제 웹훅).
 * 역할은 로그인 때 정해진다. DB에서 ADMIN으로 바꾸면 다시 로그인해야 반영된다.
 */
@Service
class MemberOAuth2UserService(
    private val memberLoginService: MemberLoginService,
) : DefaultOAuth2UserService() {

    override fun loadUser(userRequest: OAuth2UserRequest): OAuth2User =
        principalOf(userRequest.clientRegistration.registrationId, super.loadUser(userRequest).attributes)

    // 제공자 응답 → 회원 → 로그인 주체. 회원 처리 실패는 OAuth2AuthenticationException으로 바꿔 SecurityConfig 실패 처리(?loginError=1)로 보낸다.
    // 그대로 던지면 유니크 위반(첫 로그인 콜백이 동시에 두 번)·사용자 ID 누락·DB 오류가 보안 필터 밖으로 나가 콜백 주소에서 500이 된다.
    fun principalOf(registrationId: String, attributes: Map<String, Any?>): OAuth2User {
        val member = try {
            memberLoginService.login(SocialProfile.of(registrationId, attributes))
        } catch (e: RuntimeException) {
            // 예외 메시지에 제약 위반 값(소셜 계정 ID 등)이 남지 않게 JDBC logServerErrorDetail=false를 켜 두어(application.yaml) 스택을 남겨도 된다
            log.warn("소셜 로그인 회원 처리 실패", e)
            throw OAuth2AuthenticationException(OAuth2Error(MEMBER_LOGIN_FAILED))
        }
        return DefaultOAuth2User(
            listOf(SimpleGrantedAuthority("ROLE_${member.role.name}")),
            mapOf(MEMBER_ID to member.id.toString()),
            MEMBER_ID,
        )
    }

    companion object {
        const val MEMBER_ID = "memberId"
        const val MEMBER_LOGIN_FAILED = "member_login_failed"
        private val log = LoggerFactory.getLogger(MemberOAuth2UserService::class.java)
    }
}

// 로그인 정보에 적어 둔 회원 ID. 로그인 성공 때 principalOf가 넣는다.
fun OAuth2User.memberId(): Long? = getAttribute<String>(MemberOAuth2UserService.MEMBER_ID)?.toLongOrNull()
