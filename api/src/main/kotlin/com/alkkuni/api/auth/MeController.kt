package com.alkkuni.api.auth

import com.alkkuni.api.common.ApiException
import com.alkkuni.api.common.ApiResponse
import com.alkkuni.api.common.ErrorCode
import com.alkkuni.core.member.entity.Member
import com.alkkuni.core.member.enums.AuthProvider
import com.alkkuni.core.member.enums.MemberRole
import com.alkkuni.core.member.repository.MemberRepository
import com.alkkuni.core.member.repository.SocialAccountRepository
import jakarta.servlet.http.HttpServletRequest
import org.springframework.data.repository.findByIdOrNull
import org.springframework.http.CacheControl
import org.springframework.http.ResponseEntity
import org.springframework.security.core.annotation.AuthenticationPrincipal
import org.springframework.security.core.context.SecurityContextHolder
import org.springframework.security.oauth2.core.user.OAuth2User
import org.springframework.security.web.csrf.CsrfToken
import org.springframework.transaction.annotation.Transactional
import org.springframework.web.bind.annotation.DeleteMapping
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.RestController

// 로그인한 회원 정보. 프론트가 로그인 여부를 확인할 때 부른다(비로그인이면 401 UNAUTHORIZED).
@RestController
class MeController(
    private val memberRepository: MemberRepository,
    private val socialAccountRepository: SocialAccountRepository,
    private val withdrawService: MemberWithdrawService,
) {

    // 회원마다 다른 응답이라 캐시하지 않는다(PLANNING.md "캐시").
    // csrfToken을 읽어 XSRF-TOKEN 쿠키를 만든다. 로그인 직후 프론트가 이 API를 먼저 부르므로, 이후 POST·DELETE에 쓸 토큰이 생긴다.
    @GetMapping("/api/me")
    @Transactional(readOnly = true)
    fun me(@AuthenticationPrincipal user: OAuth2User, csrfToken: CsrfToken): ResponseEntity<ApiResponse<MeResponse>> {
        csrfToken.token
        // 세션은 남았는데 회원이 지워진 경우(탈퇴 직후 등)는 비로그인으로 본다.
        val member = user.memberId()
            ?.let { memberRepository.findByIdOrNull(it) }
            ?: throw ApiException(ErrorCode.UNAUTHORIZED)
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(ApiResponse.ok(member.toMeResponse(socialAccountRepository.findFirstByMemberIdOrderById(member.id!!)?.provider)))
    }

    // 탈퇴(로그인·CSRF 필요). 회원·소셜 계정·서랍·이 회원의 모든 세션을 지우고 카카오 회원이면 카카오 연결도 끊는다(MemberWithdrawService).
    // 이미 지워진 회원(세션만 남음)이어도 204다(여러 번 보내도 결과가 같다).
    @DeleteMapping("/api/me")
    fun withdraw(@AuthenticationPrincipal user: OAuth2User, request: HttpServletRequest): ResponseEntity<Void> {
        val memberId = user.memberId() ?: throw ApiException(ErrorCode.UNAUTHORIZED)
        withdrawService.withdraw(memberId)
        // 세션 행은 위에서 지웠다. invalidate는 요청 끝에 Spring Session이 이 세션을 다시 저장하지 않게 하고 세션 쿠키를 비운다
        request.getSession(false)?.invalidate()
        SecurityContextHolder.clearContext()
        return ResponseEntity.noContent().build()
    }
}

data class MeResponse(
    val id: Long,
    val nickname: String?,
    val email: String?,
    // false면 회수 알림을 받을 주소가 아직 없다는 뜻이다. 직접 입력은 PUT /api/me/email → 확인 메일 링크
    val emailVerified: Boolean,
    // 회수 알림 받기(PUT /api/me/recall-alert). 꺼져 있거나 emailVerified가 false면 메일이 가지 않는다
    val recallAlertEnabled: Boolean,
    // 회원이 이 주소를 알림 받을 곳으로 확정했는지. 제공자 주소는 확인됐어도 "이 주소로 받기"(같은 주소로 PUT /api/me/email → 204)를
    // 누르기 전엔 false이고 메일이 가지 않는다(ADR-007 수정, 12-12). 출처 문구("카카오 계정 이메일이에요")는 provider로 정한다
    val alertEmailConfirmed: Boolean,
    val role: MemberRole,
    // 가입한 제공자. 제공자마다 따로 가입돼 다른 제공자로 들어오면 서랍이 비어 보이므로, 화면이 "카카오 로그인"처럼 알려 준다.
    // 회원당 제공자 계정이 하나라 지금은 로그인한 제공자와 같다. 계정 연결을 넣으면 세션의 registrationId로 바꾼다(PR #82 리뷰).
    // 제공자 계정이 없을 일은 없지만 화면을 깨지 않게 null을 허용한다
    val provider: AuthProvider?,
)

private fun Member.toMeResponse(provider: AuthProvider?) = MeResponse(id!!, nickname, email, emailVerified, recallAlertEnabled, emailVerified && emailFromUser, role, provider)
