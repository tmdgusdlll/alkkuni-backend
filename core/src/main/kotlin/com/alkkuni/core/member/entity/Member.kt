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

    // true면 회원이 알림 받을 곳으로 고른 주소다: 직접 입력해 확인 메일로 확인했거나, 제공자 주소를 "이 주소로 받기"로 확정했다.
    // 회수 알림은 emailVerified와 이 값이 모두 true일 때만 보낸다(ADR-007 수정, 12-12)
    @Column(nullable = false)
    var emailFromUser: Boolean = false
        protected set

    // 회수 알림 받기. 발송 batch(PR ③)가 false인 회원을 뺀다
    @Column(nullable = false)
    var recallAlertEnabled: Boolean = true
        protected set

    // 로그인할 때마다 제공자 값으로 맞춘다. 제공자가 이메일을 안 주면(동의 철회 등) 비운다. 옛 주소로 알림을 보내지 않게 하려는 것이다.
    // 직접 입력해 확인한 주소는 덮지 않는다. 회원이 알림 받을 곳으로 고른 주소라서다.
    fun syncProfile(email: String?, emailVerified: Boolean, nickname: String?) {
        if (!emailFromUser) {
            this.email = email
            this.emailVerified = email != null && emailVerified
        }
        this.nickname = nickname
    }

    // 확인 메일의 링크를 누른 주소로 바꾼다
    fun verifyEmail(email: String) {
        this.email = email
        this.emailVerified = true
        this.emailFromUser = true
    }

    fun changeRecallAlert(enabled: Boolean) {
        this.recallAlertEnabled = enabled
    }

    override fun equals(other: Any?): Boolean = other is Member && id != null && id == other.id

    override fun hashCode(): Int = id?.hashCode() ?: 0
}
