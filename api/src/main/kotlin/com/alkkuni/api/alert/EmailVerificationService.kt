package com.alkkuni.api.alert

import com.alkkuni.api.common.ApiException
import com.alkkuni.api.common.ErrorCode
import com.alkkuni.api.mail.EmailSender
import com.alkkuni.core.member.entity.EmailVerification
import com.alkkuni.core.member.repository.EmailVerificationRepository
import com.alkkuni.core.member.repository.MemberRepository
import org.springframework.beans.factory.annotation.Value
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import java.security.MessageDigest
import java.security.SecureRandom
import java.time.Clock
import java.time.Duration
import java.time.LocalDateTime
import java.util.Base64

/**
 * 회수 알림 이메일 직접 입력과 확인(PLANNING.md "인증", "회수 매칭·알림" PR ②).
 * 확인 없이 받은 주소는 오타로 알림이 사라지거나 반송으로 SES가 막힐 수 있어, 링크를 누른 주소만 member.email로 쓴다.
 *
 * 남의 주소로 메일을 쏟아붓지 못하게 회원마다 1분에 한 통, 하루(KST) 5통까지만 보낸다. 회원 호출 제한(MemberRateLimit)은
 * 아직 LOG_ONLY라 막지 않으므로 여기서 DB 기준으로 막는다.
 */
@Service
class EmailVerificationService(
    private val memberRepository: MemberRepository,
    private val verificationRepository: EmailVerificationRepository,
    private val emailSender: EmailSender,
    private val clock: Clock,
    @Value("\${alkkuni.auth.front-url}") private val frontUrl: String,
) {

    // 확인 메일을 보낸다. 지금 확인된 주소와 같으면 보내지 않고(false) 회원이 고른 주소로만 표시한다.
    // 메일을 트랜잭션 안에서 보낸다. 발송이 실패하면 횟수·토큰이 되돌아가 사용자가 바로 다시 시도할 수 있다.
    @Transactional
    fun request(memberId: Long, rawEmail: String): Boolean {
        // 같은 회원의 동시 요청을 줄 세워 1분·하루 한도를 넘지 않게 한다(서랍 담기와 같은 회원 행 잠금)
        val member = memberRepository.findForUpdate(memberId) ?: throw ApiException(ErrorCode.UNAUTHORIZED)
        val email = rawEmail.trim().lowercase()
        // 제공자 주소는 받은 대소문자 그대로 저장돼 있어 대소문자를 무시하고 비교한다(PR #93 리뷰). 확정하면 소문자로 저장된다
        if (member.emailVerified && member.email.equals(email, ignoreCase = true)) {
            // 제공자가 준 주소를 그대로 입력한 경우. 이미 확인된 주소라 메일은 필요 없지만, 회원이 알림 받을 곳으로 골랐으니
            // 다음 로그인 때 제공자 값(동의 철회로 빈 값 등)으로 덮이지 않게 한다(PR #92 리뷰)
            if (!member.emailFromUser) member.verifyEmail(email)
            return false
        }

        val now = LocalDateTime.now(clock)
        val verification = verificationRepository.findById(memberId).orElseGet { EmailVerification(memberId) }
        if (verification.sentCountOn(now.toLocalDate()) > 0 && verification.sentAt.plus(RESEND_INTERVAL).isAfter(now)) {
            throw ApiException(ErrorCode.EMAIL_SEND_TOO_SOON)
        }
        if (verification.sentCountOn(now.toLocalDate()) >= DAILY_LIMIT) throw ApiException(ErrorCode.EMAIL_SEND_TOO_SOON)

        val token = newToken()
        verification.issue(email, sha256(token), now, now.plus(TOKEN_TTL))
        verificationRepository.save(verification)
        emailSender.send(email, SUBJECT, body(token))
        return true
    }

    // 확인 링크의 토큰으로 주소를 확정한다. 로그인 없이 부른다: 메일 앱이 연 브라우저엔 로그인이 없을 수 있고, 토큰이 비밀이다.
    @Transactional
    fun verify(token: String) {
        val verification = verificationRepository.findByTokenHash(sha256(token))
            ?.takeIf { it.expiresAt?.isAfter(LocalDateTime.now(clock)) == true }
            ?: throw ApiException(ErrorCode.EMAIL_TOKEN_INVALID)
        val member = memberRepository.findForUpdate(verification.memberId) ?: throw ApiException(ErrorCode.EMAIL_TOKEN_INVALID)
        member.verifyEmail(verification.email!!)
        verification.consume()
    }

    private fun body(token: String): String = """
        |알꾼이 회수 알림을 받을 이메일 주소를 확인해 주세요.
        |
        |아래 링크를 누르면 서랍에 담은 제품이 회수될 때 이 주소로 알려 드립니다. 링크는 24시간 동안 쓸 수 있습니다.
        |${frontUrl}email/verify?token=$token
        |
        |직접 요청하지 않았다면 이 메일을 무시해 주세요. 링크를 누르지 않으면 아무것도 바뀌지 않습니다.
    """.trimMargin()

    companion object {
        val RESEND_INTERVAL: Duration = Duration.ofMinutes(1)
        const val DAILY_LIMIT = 5
        val TOKEN_TTL: Duration = Duration.ofHours(24)
        private const val SUBJECT = "[알꾼이] 회수 알림 이메일 주소를 확인해 주세요"
        private val random = SecureRandom()

        // 256비트 난수. URL에 그대로 넣게 base64url(패딩 없음)로 만든다
        private fun newToken(): String = ByteArray(32).also(random::nextBytes).let { Base64.getUrlEncoder().withoutPadding().encodeToString(it) }

        fun sha256(token: String): String =
            MessageDigest.getInstance("SHA-256").digest(token.toByteArray()).joinToString("") { "%02x".format(it) }
    }
}
