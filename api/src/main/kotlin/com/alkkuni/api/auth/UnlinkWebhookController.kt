package com.alkkuni.api.auth

import com.alkkuni.core.member.enums.AuthProvider
import org.slf4j.LoggerFactory
import org.springframework.beans.factory.annotation.Value
import org.springframework.http.HttpHeaders
import org.springframework.http.HttpStatus
import org.springframework.http.ResponseEntity
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.RequestHeader
import org.springframework.web.bind.annotation.RequestParam
import org.springframework.web.bind.annotation.RestController
import java.security.MessageDigest
import java.time.Clock

/**
 * 제공자 쪽에서 연결이 끊겼다는 알림(사용자가 제공자에서 연결을 끊거나 제공자를 탈퇴함). 받으면 그 회원을 지운다(MemberWithdrawService, 멱등).
 * 제공자 서버가 부르므로 로그인 없이 열고 CSRF에서 뺀다(SecurityConfig). 대신 요청마다 키·서명으로 보낸 곳을 확인한다.
 * 제공자 콘솔에 등록할 주소: https://kuromi.click/api/auth/unlink/kakao, https://kuromi.click/api/auth/unlink/naver
 * 구글 연결 해제 알림(RISC)은 받지 않는다(PROGRESS.md 2026-12-07).
 */
@RestController
class UnlinkWebhookController(
    private val withdrawService: MemberWithdrawService,
    clock: Clock,
    @Value("\${alkkuni.auth.kakao.admin-key}") kakaoAdminKey: String,
    @Value("\${alkkuni.auth.kakao.app-id}") private val kakaoAppId: String,
    @Value("\${spring.security.oauth2.client.registration.naver.client-id}") naverClientId: String,
    @Value("\${spring.security.oauth2.client.registration.naver.client-secret}") naverClientSecret: String,
) {
    init {
        // 빈 키면 "KakaoAK " 헤더만으로 검증을 통과해 아무 카카오 회원이나 지울 수 있다. KakaoUnlinkClient에도 같은 검사가 있지만 여기서 직접 막는다(PR #84 리뷰)
        require(kakaoAdminKey.isNotBlank()) { "alkkuni.auth.kakao.admin-key(KAKAO_ADMIN_KEY)가 비어 있다" }
    }

    private val kakaoAuthorization = "KakaoAK $kakaoAdminKey".toByteArray(Charsets.UTF_8)
    private val naverNotice = NaverUnlinkNotice(naverClientId, naverClientSecret, clock)

    /**
     * 카카오 연결 해제 웹훅. POST(form)로 app_id·user_id(회원번호)·referrer_type이 온다.
     * 카카오 콘솔에서 GET도 고를 수 있지만 POST만 받는다. CloudFront의 /api 동작은 GET 요청의 Authorization 헤더를
     * 캐시 정책에 넣지 않으면 원본에 넘기지 않아, GET으로 등록하면 진짜 웹훅이 늘 401이 된다(PR #84 리뷰).
     * Authorization: KakaoAK {대표 어드민 키}가 우리 키와 같고 app_id가 우리 앱이어야 처리한다.
     * 카카오는 사용자가 없거나 처리 오류여도 200을 받기를 원한다(3초 안). 그래서 없는 회원도 200이다.
     * 키가 틀리면 카카오가 보낸 요청이 아니라 401로 끝낸다(카카오는 우리 키를 알아 이 응답을 받을 일이 없다).
     */
    @PostMapping("/api/auth/unlink/kakao")
    fun kakao(
        @RequestHeader(HttpHeaders.AUTHORIZATION, required = false) authorization: String?,
        @RequestParam("app_id", required = false) appId: String?,
        @RequestParam("user_id", required = false) userId: String?,
    ): ResponseEntity<Void> {
        // 키를 길이 외에는 시간 차로 알아낼 수 없게 상수 시간으로 비교한다
        val keyMatches = authorization != null && MessageDigest.isEqual(authorization.toByteArray(Charsets.UTF_8), kakaoAuthorization)
        if (!keyMatches || appId != kakaoAppId) {
            log.warn("카카오 연결 해제 웹훅 검증 실패")
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).build()
        }
        if (!userId.isNullOrBlank()) withdrawService.deleteBySocialAccount(AuthProvider.KAKAO, userId)
        return ResponseEntity.ok().build()
    }

    /**
     * 네이버 연결 끊기 알림(개발 가이드 4.4). POST form으로 clientId·encryptUniqueId·timestamp·signature가 온다.
     * 성공은 본문 없는 204, 검증 실패는 403(가이드의 응답 코드 표), 빠진 값은 400(GlobalExceptionHandler).
     * 네이버는 실패한 알림을 다시 보내지 않는다. 우리 쪽 오류로 놓치면 그 회원은 남으므로 warn 로그로 알아챈다.
     */
    @PostMapping("/api/auth/unlink/naver")
    fun naver(
        @RequestParam clientId: String,
        @RequestParam encryptUniqueId: String,
        @RequestParam timestamp: String,
        @RequestParam signature: String,
    ): ResponseEntity<Void> {
        val naverUserId = naverNotice.open(clientId, encryptUniqueId, timestamp, signature)
        if (naverUserId == null) {
            log.warn("네이버 연결 끊기 알림 검증 실패")
            return ResponseEntity.status(HttpStatus.FORBIDDEN).build()
        }
        withdrawService.deleteBySocialAccount(AuthProvider.NAVER, naverUserId)
        return ResponseEntity.noContent().build()
    }

    companion object {
        private val log = LoggerFactory.getLogger(UnlinkWebhookController::class.java)
    }
}
