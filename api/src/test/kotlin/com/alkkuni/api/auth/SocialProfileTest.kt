package com.alkkuni.api.auth

import com.alkkuni.core.member.enums.AuthProvider
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import kotlin.test.assertEquals

// 제공자 응답 모양(공식 문서 예시 기준)을 회원 정보로 바꾸는 규칙
class SocialProfileTest {

    @Test
    fun `카카오는 숫자 id를 문자열로 쓰고 유효하고 인증된 이메일만 인증으로 본다`() {
        val profile = SocialProfile.of("kakao", kakao(valid = true, verified = true))
        assertEquals(SocialProfile(AuthProvider.KAKAO, "4127", "a@kakao.com", true, "알꾼"), profile)

        assertEquals(false, SocialProfile.of("kakao", kakao(valid = false, verified = true)).emailVerified)
        assertEquals(false, SocialProfile.of("kakao", kakao(valid = true, verified = false)).emailVerified)
    }

    @Test
    fun `카카오 닉네임 선택 동의를 안 하면 profile이 없어도 로그인된다`() {
        val profile = SocialProfile.of("kakao", mapOf("id" to 4127L, "kakao_account" to mapOf("email" to "a@kakao.com")))
        assertEquals(null, profile.nickname)
        assertEquals(false, profile.emailVerified)
    }

    @Test
    fun `네이버는 response 안의 값을 쓰고 이메일이 있으면 인증으로 본다`() {
        val withEmail = mapOf("resultcode" to "00", "response" to mapOf("id" to "nv-1", "email" to "a@naver.com", "nickname" to "꾼"))
        assertEquals(SocialProfile(AuthProvider.NAVER, "nv-1", "a@naver.com", true, "꾼"), SocialProfile.of("naver", withEmail))

        val noEmail = mapOf("response" to mapOf("id" to "nv-1", "email" to ""))
        assertEquals(SocialProfile(AuthProvider.NAVER, "nv-1", null, false, null), SocialProfile.of("naver", noEmail))
    }

    @Test
    fun `구글은 sub와 email_verified를 쓴다`() {
        val attributes = mapOf("sub" to "g-1", "email" to "a@gmail.com", "email_verified" to true, "name" to "Kun")
        assertEquals(SocialProfile(AuthProvider.GOOGLE, "g-1", "a@gmail.com", true, "Kun"), SocialProfile.of("google", attributes))
    }

    @Test
    fun `사용자 ID가 없으면 로그인을 실패시킨다`() {
        assertThrows<IllegalStateException> { SocialProfile.of("naver", mapOf("response" to mapOf("email" to "a@naver.com"))) }
    }

    private fun kakao(valid: Boolean, verified: Boolean) = mapOf(
        "id" to 4127L,
        "kakao_account" to mapOf(
            "email" to "a@kakao.com",
            "is_email_valid" to valid,
            "is_email_verified" to verified,
            "profile" to mapOf("nickname" to "알꾼"),
        ),
    )
}
