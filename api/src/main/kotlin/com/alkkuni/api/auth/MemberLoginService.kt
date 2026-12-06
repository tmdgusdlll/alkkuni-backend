package com.alkkuni.api.auth

import com.alkkuni.core.member.entity.Member
import com.alkkuni.core.member.entity.SocialAccount
import com.alkkuni.core.member.repository.MemberRepository
import com.alkkuni.core.member.repository.SocialAccountRepository
import org.springframework.data.repository.findByIdOrNull
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import java.time.Clock
import java.time.LocalDateTime

// 소셜 로그인 한 번 = 소셜 계정으로 회원을 찾고, 없으면 회원과 소셜 계정을 함께 만든다.
@Service
class MemberLoginService(
    private val memberRepository: MemberRepository,
    private val socialAccountRepository: SocialAccountRepository,
    private val clock: Clock,
) {
    // ponytail: 같은 사람이 첫 로그인을 동시에 두 번 하면 (provider, provider_user_id) 유니크 위반으로 한쪽이 로그인 실패한다.
    // 다시 누르면 들어가지므로 재시도 로직은 두지 않는다.
    @Transactional
    fun login(profile: SocialProfile): Member {
        val account = socialAccountRepository.findByProviderAndProviderUserId(profile.provider, profile.providerUserId)
        if (account != null) {
            val member = memberRepository.findByIdOrNull(account.memberId) ?: error("소셜 계정의 회원이 없다(FK라 생기지 않는다)")
            member.syncProfile(profile.email, profile.emailVerified, profile.nickname)
            return member
        }
        val now = LocalDateTime.now(clock)
        val member = memberRepository.save(Member(profile.email, profile.email != null && profile.emailVerified, profile.nickname, now))
        socialAccountRepository.save(SocialAccount(member.id!!, profile.provider, profile.providerUserId, now))
        return member
    }
}
