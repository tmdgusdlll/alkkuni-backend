package com.alkkuni.api.drawer

import com.alkkuni.api.auth.memberId
import com.alkkuni.api.common.ApiException
import com.alkkuni.api.common.ApiResponse
import com.alkkuni.api.common.ErrorCode
import org.springframework.http.CacheControl
import org.springframework.http.ResponseEntity
import org.springframework.security.core.annotation.AuthenticationPrincipal
import org.springframework.security.oauth2.core.user.OAuth2User
import org.springframework.web.bind.annotation.DeleteMapping
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.PathVariable
import org.springframework.web.bind.annotation.PutMapping
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RestController

/**
 * 내 서랍. 로그인이 필요하고(SecurityConfig), 쓰기는 CSRF 토큰(X-XSRF-TOKEN)이 필요하다.
 * 담기는 같은 주소에 여러 번 보내도 결과가 같아 PUT으로 둔다.
 */
@RestController
@RequestMapping("/api/drawer")
class DrawerController(private val drawerService: DrawerService) {

    // 회원마다 다른 응답이라 CloudFront·브라우저에 남지 않게 no-store(PLANNING.md "캐시")
    @GetMapping
    fun list(@AuthenticationPrincipal user: OAuth2User): ResponseEntity<ApiResponse<DrawerResponse>> =
        ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(ApiResponse.ok(drawerService.list(user.requireMemberId())))

    @PutMapping("/items/{productId}")
    fun add(@AuthenticationPrincipal user: OAuth2User, @PathVariable productId: Long): ResponseEntity<Void> {
        drawerService.add(user.requireMemberId(), productId)
        return ResponseEntity.noContent().build()
    }

    @DeleteMapping("/items/{productId}")
    fun remove(@AuthenticationPrincipal user: OAuth2User, @PathVariable productId: Long): ResponseEntity<Void> {
        drawerService.remove(user.requireMemberId(), productId)
        return ResponseEntity.noContent().build()
    }

    private fun OAuth2User.requireMemberId(): Long = memberId() ?: throw ApiException(ErrorCode.UNAUTHORIZED)
}
