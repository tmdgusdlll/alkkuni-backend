package com.alkkuni.api.auth

import com.alkkuni.api.common.ApiException
import com.alkkuni.api.common.ApiResponse
import com.alkkuni.api.common.ErrorCode
import com.alkkuni.core.member.entity.Member
import com.alkkuni.core.member.enums.AuthProvider
import com.alkkuni.core.member.enums.MemberRole
import com.alkkuni.core.member.repository.MemberRepository
import com.alkkuni.core.member.repository.SocialAccountRepository
import org.springframework.data.repository.findByIdOrNull
import org.springframework.http.CacheControl
import org.springframework.http.ResponseEntity
import org.springframework.security.core.annotation.AuthenticationPrincipal
import org.springframework.security.oauth2.core.user.OAuth2User
import org.springframework.security.web.csrf.CsrfToken
import org.springframework.transaction.annotation.Transactional
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.RestController

// 로그인한 회원 정보. 프론트가 로그인 여부를 확인할 때 부른다(비로그인이면 401 UNAUTHORIZED).
@RestController
class MeController(
    private val memberRepository: MemberRepository,
    private val socialAccountRepository: SocialAccountRepository,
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
}

data class MeResponse(
    val id: Long,
    val nickname: String?,
    val email: String?,
    // false면 회수 알림을 받을 주소가 아직 없다는 뜻이다(직접 입력·확인은 4단계)
    val emailVerified: Boolean,
    val role: MemberRole,
    // 가입한 제공자. 제공자마다 따로 가입돼 다른 제공자로 들어오면 서랍이 비어 보이므로, 화면이 "카카오 로그인"처럼 알려 준다.
    // 회원당 제공자 계정이 하나라 지금은 로그인한 제공자와 같다. 계정 연결을 넣으면 세션의 registrationId로 바꾼다(PR #82 리뷰).
    // 제공자 계정이 없을 일은 없지만 화면을 깨지 않게 null을 허용한다
    val provider: AuthProvider?,
)

private fun Member.toMeResponse(provider: AuthProvider?) = MeResponse(id!!, nickname, email, emailVerified, role, provider)
