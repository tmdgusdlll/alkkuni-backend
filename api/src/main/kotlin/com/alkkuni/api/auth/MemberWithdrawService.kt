package com.alkkuni.api.auth

import com.alkkuni.core.member.enums.AuthProvider
import com.alkkuni.core.member.repository.SocialAccountRepository
import org.slf4j.LoggerFactory
import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.stereotype.Service
import org.springframework.transaction.support.TransactionTemplate
import org.springframework.web.client.RestClientResponseException

/**
 * 회원 삭제를 한 곳에서 한다. 우리 사이트 탈퇴(DELETE /api/me)·카카오 연결 해제 웹훅·네이버 연결 끊기 알림이 같이 쓴다.
 * 회원 행을 지우면 소셜 계정·서랍은 FK ON DELETE CASCADE(V26·V27)로 함께 지워지고, 그 회원의 로그인 세션도 같은 트랜잭션에서 지운다.
 * 여러 번 불려도 결과가 같다(이미 없는 회원은 아무 일도 하지 않는다).
 */
@Service
class MemberWithdrawService(
    private val socialAccountRepository: SocialAccountRepository,
    private val jdbc: JdbcTemplate,
    private val transaction: TransactionTemplate,
    private val kakaoUnlinkClient: KakaoUnlinkClient,
) {

    // 우리 사이트 탈퇴. 우리 쪽을 먼저 지우고(커밋까지) 카카오 회원이면 카카오 연결도 끊는다. 네이버·구글은 제공자 쪽을 건드리지 않는다
    // (제공자 토큰을 저장하지 않기로 함, 2026-12-07). 카카오 호출을 트랜잭션 밖에 두는 이유: 응답을 기다리는 동안 DB 커넥션을 쥐지 않고,
    // 카카오가 실패해도 개인정보 삭제가 되돌려지지 않게 하려는 것이다. 끊기에 실패하면 카카오 "연결된 서비스"에만 남고,
    // 다시 로그인하면 빈 새 회원으로 가입된다.
    fun withdraw(memberId: Long) {
        val account = transaction.execute {
            val account = socialAccountRepository.findFirstByMemberIdOrderById(memberId)
            delete(memberId)
            account
        }
        if (account?.provider != AuthProvider.KAKAO) return
        try {
            kakaoUnlinkClient.unlink(account.providerUserId)
        } catch (e: RuntimeException) {
            // 회원번호·키가 섞일 수 있는 예외 메시지·응답 본문은 남기지 않는다(REVIEW.md 보안)
            log.warn("카카오 연결 끊기 실패(우리 쪽 삭제는 끝남): {} {}", e.javaClass.simpleName, (e as? RestClientResponseException)?.statusCode)
        }
    }

    // 제공자 쪽에서 연결이 끊긴 경우(웹훅·알림). 이미 끊겼으므로 제공자 API는 부르지 않는다.
    fun deleteBySocialAccount(provider: AuthProvider, providerUserId: String) {
        transaction.executeWithoutResult {
            socialAccountRepository.findByProviderAndProviderUserId(provider, providerUserId)?.let { delete(it.memberId) }
        }
    }

    private fun delete(memberId: Long) {
        // 세션의 주체 이름이 회원 ID다(MemberOAuth2UserService). 속성 행(SPRING_SESSION_ATTRIBUTES)은 FK ON DELETE CASCADE.
        // FindByIndexNameSessionRepository는 세션을 하나씩 읽어 따로 지우고 자기 트랜잭션을 써서, 회원 삭제와 한 번에 묶으려고 직접 지운다.
        jdbc.update("DELETE FROM spring_session WHERE principal_name = ?", memberId.toString())
        // 엔티티를 읽어 지우는 deleteById는 동시에 지운 쪽이 먼저 커밋하면 늦은 쪽이 0행 삭제로 실패(500)한다.
        // 행 수를 따지지 않는 DELETE로 지워, 이미 없는 회원이면 아무 일도 하지 않는다(PR #84 리뷰)
        jdbc.update("DELETE FROM member WHERE id = ?", memberId)
    }

    companion object {
        private val log = LoggerFactory.getLogger(MemberWithdrawService::class.java)
    }
}
