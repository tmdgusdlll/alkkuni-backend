package com.alkkuni.core.member.entity

import com.alkkuni.core.member.enums.MemberRole
import jakarta.persistence.Column
import jakarta.persistence.Entity
import jakarta.persistence.EnumType
import jakarta.persistence.Enumerated
import jakarta.persistence.GeneratedValue
import jakarta.persistence.GenerationType
import jakarta.persistence.Id
import jakarta.persistence.Table
import java.time.LocalDateTime

// 회원. 소셜 계정(SocialAccount)으로만 가입한다. 여러 제공자 계정을 합치지 않으므로 지금은 회원 하나에 소셜 계정 하나다.
@Entity
@Table(name = "member")
class Member(
    email: String?,
    emailVerified: Boolean,
    nickname: String?,
    createdAt: LocalDateTime,
) {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    var id: Long? = null
        protected set

    var email: String? = email
        protected set

    @Column(nullable = false)
    var emailVerified: Boolean = emailVerified
        protected set

    var nickname: String? = nickname
        protected set

    // 관리자는 DB에서 직접 바꾼다(관리자 화면은 4단계). 감사 로그도 4단계 관리자 API와 함께 만든다(2026-12-06 정함).
    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    var role: MemberRole = MemberRole.USER
        protected set

    @Column(nullable = false)
    val createdAt: LocalDateTime = createdAt

    // 로그인할 때마다 제공자 값으로 맞춘다. 제공자가 이메일을 안 주면(동의 철회 등) 비운다. 옛 주소로 알림을 보내지 않게 하려는 것이다.
    // ponytail: 4단계에서 직접 입력한 이메일이 생기면 그 주소는 덮지 않도록 출처를 나눈다.
    fun syncProfile(email: String?, emailVerified: Boolean, nickname: String?) {
        this.email = email
        this.emailVerified = email != null && emailVerified
        this.nickname = nickname
    }

    override fun equals(other: Any?): Boolean = other is Member && id != null && id == other.id

    override fun hashCode(): Int = id?.hashCode() ?: 0
}
