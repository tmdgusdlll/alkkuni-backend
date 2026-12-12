package com.alkkuni.core.member.repository

import com.alkkuni.core.member.entity.EmailVerification
import com.alkkuni.core.member.entity.Member
import com.alkkuni.core.member.entity.SocialAccount
import com.alkkuni.core.member.enums.AuthProvider
import jakarta.persistence.LockModeType
import org.springframework.data.jpa.repository.JpaRepository
import org.springframework.data.jpa.repository.Lock
import org.springframework.data.jpa.repository.Query

interface MemberRepository : JpaRepository<Member, Long> {
    // 회원 한 명의 쓰기(서랍 담기)를 줄 세운다. 동시에 담아도 한도를 넘지 않게 개수 확인 전에 잡는다.
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT m FROM Member m WHERE m.id = :id")
    fun findForUpdate(id: Long): Member?
}

// 확인 메일 링크의 토큰(해시)으로 찾는다. 토큰 해시는 부분 유니크 인덱스라 하나뿐이다
interface EmailVerificationRepository : JpaRepository<EmailVerification, Long> {
    fun findByTokenHash(tokenHash: String): EmailVerification?
}

interface SocialAccountRepository : JpaRepository<SocialAccount, Long> {
    fun findByProviderAndProviderUserId(provider: AuthProvider, providerUserId: String): SocialAccount?

    // 회원의 제공자 계정. 지금은 계정을 합치지 않아(같은 이메일도 제공자별 가입) 회원당 하나다
    fun findFirstByMemberIdOrderById(memberId: Long): SocialAccount?
}
