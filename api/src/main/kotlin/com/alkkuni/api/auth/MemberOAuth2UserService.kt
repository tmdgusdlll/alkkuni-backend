package com.alkkuni.api.auth

import org.springframework.security.core.authority.SimpleGrantedAuthority
import org.springframework.security.oauth2.client.userinfo.DefaultOAuth2UserService
import org.springframework.security.oauth2.client.userinfo.OAuth2UserRequest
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

    override fun loadUser(userRequest: OAuth2UserRequest): OAuth2User {
        val attributes = super.loadUser(userRequest).attributes
        val member = memberLoginService.login(SocialProfile.of(userRequest.clientRegistration.registrationId, attributes))
        return DefaultOAuth2User(
            listOf(SimpleGrantedAuthority("ROLE_${member.role.name}")),
            mapOf(MEMBER_ID to member.id.toString()),
            MEMBER_ID,
        )
    }

    companion object {
        const val MEMBER_ID = "memberId"
    }
}
