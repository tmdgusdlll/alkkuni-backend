package com.alkkuni.core.member.repository

import com.alkkuni.core.member.entity.Member
import com.alkkuni.core.member.entity.SocialAccount
import com.alkkuni.core.member.enums.AuthProvider
import org.springframework.data.jpa.repository.JpaRepository

interface MemberRepository : JpaRepository<Member, Long>

interface SocialAccountRepository : JpaRepository<SocialAccount, Long> {
    fun findByProviderAndProviderUserId(provider: AuthProvider, providerUserId: String): SocialAccount?
}
