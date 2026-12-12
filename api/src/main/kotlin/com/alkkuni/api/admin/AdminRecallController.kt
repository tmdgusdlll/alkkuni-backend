package com.alkkuni.api.admin

import com.alkkuni.api.auth.memberId
import com.alkkuni.api.common.ApiException
import com.alkkuni.api.common.ApiResponse
import com.alkkuni.api.common.ErrorCode
import org.springframework.http.CacheControl
import org.springframework.http.ResponseEntity
import org.springframework.security.core.annotation.AuthenticationPrincipal
import org.springframework.security.oauth2.core.user.OAuth2User
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.PathVariable
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RequestParam
import org.springframework.web.bind.annotation.RestController

/**
 * 관리자 회수 검수. ADMIN만(SecurityConfig URL 규칙 + 서비스 @PreAuthorize), 쓰기는 CSRF 토큰(X-XSRF-TOKEN)이 필요하다.
 * 경로에 회수 id를 받지 않고 후보 id로 서버가 회수를 찾는다. 다른 회수의 후보를 섞어 보낼 수 없다.
 */
@RestController
@RequestMapping("/api/admin")
class AdminRecallController(private val service: AdminRecallService) {

    // 검수 화면 목록. 관리자 데이터라 CloudFront·브라우저에 남지 않게 no-store
    @GetMapping("/recalls")
    fun list(@RequestParam(defaultValue = "PENDING_REVIEW") status: AdminRecallFilter): ResponseEntity<ApiResponse<AdminRecallListResponse>> =
        ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(ApiResponse.ok(service.list(status)))

    @PostMapping("/recall-candidates/{id}/accept")
    fun accept(@AuthenticationPrincipal user: OAuth2User, @PathVariable id: Long): ResponseEntity<Void> {
        service.accept(user.requireMemberId(), id)
        return ResponseEntity.noContent().build()
    }

    @PostMapping("/recall-candidates/{id}/reject")
    fun reject(@AuthenticationPrincipal user: OAuth2User, @PathVariable id: Long): ResponseEntity<Void> {
        service.reject(user.requireMemberId(), id)
        return ResponseEntity.noContent().build()
    }

    @PostMapping("/recalls/{id}/unlink")
    fun unlink(@AuthenticationPrincipal user: OAuth2User, @PathVariable id: Long): ResponseEntity<Void> {
        service.unlink(user.requireMemberId(), id)
        return ResponseEntity.noContent().build()
    }

    private fun OAuth2User.requireMemberId(): Long = memberId() ?: throw ApiException(ErrorCode.UNAUTHORIZED)
}
