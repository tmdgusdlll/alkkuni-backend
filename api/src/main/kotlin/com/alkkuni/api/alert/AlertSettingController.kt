package com.alkkuni.api.alert

import com.alkkuni.api.auth.memberId
import com.alkkuni.api.common.ApiException
import com.alkkuni.api.common.ErrorCode
import com.alkkuni.core.member.repository.MemberRepository
import jakarta.validation.Valid
import jakarta.validation.constraints.Email
import jakarta.validation.constraints.NotBlank
import jakarta.validation.constraints.NotNull
import jakarta.validation.constraints.Size
import org.springframework.http.ResponseEntity
import org.springframework.security.core.annotation.AuthenticationPrincipal
import org.springframework.security.oauth2.core.user.OAuth2User
import org.springframework.transaction.annotation.Transactional
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.PutMapping
import org.springframework.web.bind.annotation.RequestBody
import org.springframework.web.bind.annotation.RestController

// 회수 알림 설정: 받을 이메일 입력·확인, 알림 끄기. 현재 상태는 GET /api/me가 준다(email·emailVerified·recallAlertEnabled).
@RestController
class AlertSettingController(
    private val verificationService: EmailVerificationService,
    private val memberRepository: MemberRepository,
) {

    // 확인 메일을 보낸다(로그인·CSRF). 링크를 누르기 전까지 지금 주소는 그대로다.
    // 202: 메일을 보냄, 204: 이미 확인된 같은 주소라 보내지 않음. 1분 안에 다시 또는 하루 5통을 넘으면 429 EMAIL_SEND_TOO_SOON
    @PutMapping("/api/me/email")
    fun requestEmail(@AuthenticationPrincipal user: OAuth2User, @Valid @RequestBody request: EmailRequest): ResponseEntity<Void> {
        val memberId = user.memberId() ?: throw ApiException(ErrorCode.UNAUTHORIZED)
        val sent = verificationService.request(memberId, request.email!!)
        return if (sent) ResponseEntity.accepted().build() else ResponseEntity.noContent().build()
    }

    // 메일 링크(프론트 /email/verify?token=)에서 부른다. 로그인·CSRF 없이 연다(SecurityConfig): 토큰이 비밀이고,
    // 메일 앱이 연 브라우저에는 로그인도 XSRF 쿠키도 없을 수 있다. 만료·없는 토큰은 400 EMAIL_TOKEN_INVALID
    @PostMapping("/api/email/verify")
    fun verify(@Valid @RequestBody request: EmailVerifyRequest): ResponseEntity<Void> {
        verificationService.verify(request.token!!)
        return ResponseEntity.noContent().build()
    }

    // 회수 알림 켜기·끄기(로그인·CSRF). 여러 번 보내도 결과가 같다
    @PutMapping("/api/me/recall-alert")
    @Transactional
    fun changeRecallAlert(@AuthenticationPrincipal user: OAuth2User, @Valid @RequestBody request: RecallAlertRequest): ResponseEntity<Void> {
        val memberId = user.memberId() ?: throw ApiException(ErrorCode.UNAUTHORIZED)
        val member = memberRepository.findById(memberId).orElseThrow { ApiException(ErrorCode.UNAUTHORIZED) }
        member.changeRecallAlert(request.enabled!!)
        return ResponseEntity.noContent().build()
    }
}

data class EmailRequest(
    @field:NotBlank
    @field:Email
    @field:Size(max = 254)
    val email: String?,
)

data class EmailVerifyRequest(
    @field:NotBlank
    @field:Size(max = 100)
    val token: String?,
)

data class RecallAlertRequest(
    @field:NotNull
    val enabled: Boolean?,
)
