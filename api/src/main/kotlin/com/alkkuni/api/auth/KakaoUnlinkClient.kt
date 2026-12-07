package com.alkkuni.api.auth

import org.springframework.beans.factory.annotation.Value
import org.springframework.http.HttpHeaders
import org.springframework.http.MediaType
import org.springframework.stereotype.Component
import org.springframework.util.LinkedMultiValueMap
import org.springframework.web.client.RestClient

/**
 * 카카오 연결 끊기(탈퇴 때). 사용자 토큰 대신 서비스 앱 어드민 키로 회원번호를 지정해 끊는다.
 * POST https://kapi.kakao.com/v1/user/unlink, Authorization: KakaoAK {어드민 키}, 본문 target_id_type=user_id&target_id={회원번호}.
 * 타임아웃은 spring.http.clients(application.yaml). 실패는 예외로 던지고 MemberWithdrawService가 로그만 남긴다.
 */
@Component
class KakaoUnlinkClient(
    restClientBuilder: RestClient.Builder,
    @Value("\${alkkuni.auth.kakao.admin-key}") private val adminKey: String,
) {
    init {
        // 빈 키면 끊기가 늘 실패하고, 웹훅 검증(UnlinkWebhookController)도 "KakaoAK " 헤더를 통과시킬 수 있어 기동 때 막는다
        require(adminKey.isNotBlank()) { "alkkuni.auth.kakao.admin-key(KAKAO_ADMIN_KEY)가 비어 있다" }
    }

    private val restClient = restClientBuilder.baseUrl(BASE_URL).build()

    fun unlink(kakaoUserId: String) {
        restClient.post()
            .uri("/v1/user/unlink")
            .header(HttpHeaders.AUTHORIZATION, "KakaoAK $adminKey")
            .contentType(FORM_UTF8)
            .body(LinkedMultiValueMap<String, String>().apply {
                add("target_id_type", "user_id")
                add("target_id", kakaoUserId)
            })
            .retrieve()
            .toBodilessEntity()
    }

    companion object {
        const val BASE_URL = "https://kapi.kakao.com"
        private val FORM_UTF8 = MediaType("application", "x-www-form-urlencoded", Charsets.UTF_8)
    }
}
