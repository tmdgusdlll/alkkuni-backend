package com.alkkuni.core.member.entity

import jakarta.persistence.Column
import jakarta.persistence.Entity
import jakarta.persistence.Id
import jakarta.persistence.Table
import java.time.LocalDate
import java.time.LocalDateTime

// 회원이 직접 입력한 이메일의 확인 대기 상태. 회원당 한 줄이고 확인 뒤에도 하루 발송 횟수를 세려고 남긴다.
@Entity
@Table(name = "email_verification")
class EmailVerification(
    @Id
    val memberId: Long,
) {
    var email: String? = null
        protected set

    // 토큰 원문이 아니라 SHA-256(hex)
    var tokenHash: String? = null
        protected set

    var expiresAt: LocalDateTime? = null
        protected set

    @Column(nullable = false)
    var sentAt: LocalDateTime = LocalDateTime.MIN
        protected set

    @Column(nullable = false)
    var sentDate: LocalDate = LocalDate.MIN
        protected set

    @Column(nullable = false)
    var sentCount: Int = 0
        protected set

    // 오늘(sentDate 기준) 보낸 횟수. 날이 바뀌면 0부터 다시 센다
    fun sentCountOn(today: LocalDate): Int = if (sentDate == today) sentCount else 0

    // 새 확인 메일을 보낼 때. 이전 토큰은 덮여 더는 쓸 수 없다
    fun issue(email: String, tokenHash: String, now: LocalDateTime, expiresAt: LocalDateTime) {
        sentCount = sentCountOn(now.toLocalDate()) + 1
        sentDate = now.toLocalDate()
        sentAt = now
        this.email = email
        this.tokenHash = tokenHash
        this.expiresAt = expiresAt
    }

    // 확인이 끝나면 토큰을 지워 같은 링크를 다시 못 쓰게 한다
    fun consume() {
        email = null
        tokenHash = null
        expiresAt = null
    }

    override fun equals(other: Any?): Boolean = other is EmailVerification && memberId == other.memberId

    override fun hashCode(): Int = memberId.hashCode()
}
