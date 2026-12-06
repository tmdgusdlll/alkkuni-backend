package com.alkkuni.api.auth

import com.alkkuni.core.member.enums.AuthProvider

/**
 * 제공자마다 다른 사용자 정보 응답을 같은 모양으로 바꾼다.
 * emailVerified는 제공자가 "인증된 주소"라고 한 경우만 true다. 회수 알림은 인증된 주소로만 보낸다(4단계).
 */
data class SocialProfile(
    val provider: AuthProvider,
    val providerUserId: String,
    val email: String?,
    val emailVerified: Boolean,
    val nickname: String?,
) {
    companion object {
        fun of(registrationId: String, attributes: Map<String, Any?>): SocialProfile =
            when (val provider = AuthProvider.valueOf(registrationId.uppercase())) {
                // {"id": 123, "kakao_account": {"email": ..., "is_email_valid": true, "is_email_verified": true, "profile": {"nickname": ...}}}
                // 이메일은 비즈 앱 필수 동의라 보통 온다. 유효하지 않은(휴면 등) 주소는 인증으로 보지 않는다.
                AuthProvider.KAKAO -> {
                    val account = attributes.map("kakao_account")
                    SocialProfile(
                        provider = provider,
                        providerUserId = attributes.required("id"),
                        email = account.text("email"),
                        emailVerified = account["is_email_valid"] == true && account["is_email_verified"] == true,
                        nickname = account.map("profile").text("nickname"),
                    )
                }
                // {"resultcode": "00", "response": {"id": "...", "email": ..., "nickname": ...}}
                // 네이버는 인증 여부를 따로 주지 않는다. 네이버 계정 이메일이나 회원이 등록한 연락처 이메일이라 인증된 것으로 본다.
                AuthProvider.NAVER -> {
                    val response = attributes.map("response")
                    val email = response.text("email")
                    SocialProfile(provider, response.required("id"), email, email != null, response.text("nickname"))
                }
                // openid 범위 없이 받는 userinfo(v3): {"sub": ..., "email": ..., "email_verified": true, "name": ...}
                AuthProvider.GOOGLE -> SocialProfile(
                    provider = provider,
                    providerUserId = attributes.required("sub"),
                    email = attributes.text("email"),
                    emailVerified = attributes["email_verified"] == true,
                    nickname = attributes.text("name"),
                )
            }

        @Suppress("UNCHECKED_CAST")
        private fun Map<String, Any?>.map(key: String): Map<String, Any?> = this[key] as? Map<String, Any?> ?: emptyMap()

        private fun Map<String, Any?>.text(key: String): String? = (this[key] as? String)?.takeIf { it.isNotBlank() }

        // 사용자 ID가 없으면 회원을 찾을 수 없으니 로그인 실패로 끝낸다. 카카오 id는 숫자로 온다.
        private fun Map<String, Any?>.required(key: String): String =
            this[key]?.toString()?.takeIf { it.isNotBlank() } ?: throw IllegalStateException("제공자 응답에 사용자 ID($key)가 없다")
    }
}
