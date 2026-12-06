package com.alkkuni.core.member.entity

import com.alkkuni.core.member.enums.AuthProvider
import jakarta.persistence.Column
import jakarta.persistence.Entity
import jakarta.persistence.EnumType
import jakarta.persistence.Enumerated
import jakarta.persistence.GeneratedValue
import jakarta.persistence.GenerationType
import jakarta.persistence.Id
import jakarta.persistence.Table
import java.time.LocalDateTime

// 제공자 계정 하나. 회원은 이 (제공자, 제공자 사용자 ID)로 찾는다. 다른 엔티티처럼 연관관계 없이 FK 값만 둔다.
@Entity
@Table(name = "social_account")
class SocialAccount(
    @Column(nullable = false)
    val memberId: Long,

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    val provider: AuthProvider,

    @Column(nullable = false)
    val providerUserId: String,

    @Column(nullable = false)
    val createdAt: LocalDateTime,
) {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    var id: Long? = null
        protected set

    override fun equals(other: Any?): Boolean = other is SocialAccount && id != null && id == other.id

    override fun hashCode(): Int = id?.hashCode() ?: 0
}
