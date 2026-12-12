package com.alkkuni.batch.notify

import org.slf4j.LoggerFactory
import org.springframework.beans.factory.annotation.Value
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Configuration
import software.amazon.awssdk.awscore.exception.AwsServiceException
import software.amazon.awssdk.core.exception.SdkException
import software.amazon.awssdk.http.urlconnection.UrlConnectionHttpClient
import software.amazon.awssdk.regions.Region
import software.amazon.awssdk.services.sesv2.SesV2Client
import software.amazon.awssdk.services.sesv2.model.BadRequestException
import software.amazon.awssdk.services.sesv2.model.MessageRejectedException

/**
 * 텍스트 메일 한 통. SES가 발송을 거부하면 [MailRejectedException], 그 밖의 예외는 일시 오류로 보고 다음 날 다시 보낸다.
 * api의 확인 메일(api/mail/EmailSender.kt)과 같은 방식이지만, core가 AWS SDK를 모르게 batch에 따로 둔다.
 */
fun interface MailSender {
    fun send(to: String, subject: String, text: String)
}

// SES가 발송을 거부함. 회원 주소는 확인을 거쳤고 받는 쪽 주소 문제는 보통 나중에 반송(SNS)으로 오므로,
// 여기서의 거부는 계정 문제(샌드박스의 미인증 주소, 발신자 미인증)로 본다. 알림을 FAILED로 끝내지 않고 그날 발송을 멈춘다(PR #94 리뷰)
class MailRejectedException(message: String) : RuntimeException(message)

// 원인 예외를 붙이지 않는다. SES 오류 메시지·"Caused by"에 받는 주소가 들어갈 수 있다(PR #92 리뷰, REVIEW.md)
class MailSendException(message: String) : RuntimeException(message)

/** SES로 보낸다(운영, alkkuni.mail.type=ses). 자격 증명은 SDK 기본 체인이 EC2 인스턴스 역할(alkkuni-ec2)에서 찾는다. */
class SesMailSender(private val from: String) : MailSender {

    // 발송할 알림이 없는 날은 SDK 클라이언트를 만들지 않는다
    private val ses: SesV2Client by lazy {
        SesV2Client.builder()
            .region(Region.AP_NORTHEAST_2)
            .httpClientBuilder(UrlConnectionHttpClient.builder())
            .build()
    }

    override fun send(to: String, subject: String, text: String) {
        try {
            ses.sendEmail { req ->
                req.fromEmailAddress(from)
                    .destination { it.toAddresses(to) }
                    .content { content ->
                        content.simple { msg ->
                            msg.subject { it.data(subject).charset("UTF-8") }
                                .body { body -> body.text { it.data(text).charset("UTF-8") } }
                        }
                    }
            }
        } catch (ex: SdkException) {
            val code = (ex as? AwsServiceException)?.awsErrorDetails()?.errorCode()
            val message = "SES 발송 실패: ${ex.javaClass.simpleName} code=$code"
            // MessageRejected: 샌드박스의 미인증 주소·발신자 미인증 등. BadRequest: 요청 자체가 틀림(설정 문제)
            throw when (ex) {
                is MessageRejectedException, is BadRequestException -> MailRejectedException(message)
                else -> MailSendException(message)
            }
        }
    }
}

/** 보내지 않는다(로컬·테스트, alkkuni.mail.type=log). 주소는 로그에 남기지 않는다. 본문은 DEBUG로만 본다. */
class LogMailSender : MailSender {
    override fun send(to: String, subject: String, text: String) {
        log.info("메일 발송 생략(alkkuni.mail.type=log) subject={}", subject)
        log.debug("메일 본문(로컬 확인용)\n{}", text)
    }

    companion object {
        private val log = LoggerFactory.getLogger(LogMailSender::class.java)
    }
}

// alkkuni.mail.type은 기본값이 없다. 빠지면 MailSender 빈이 없어 기동이 실패한다(운영에서 조용히 로그로 새지 않게)
@Configuration(proxyBeanMethods = false)
class MailSenderConfig {

    @Bean
    @ConditionalOnProperty("alkkuni.mail.type", havingValue = "ses")
    fun sesMailSender(@Value("\${alkkuni.mail.from}") from: String): MailSender {
        require(from.isNotBlank()) { "alkkuni.mail.type=ses이면 alkkuni.mail.from이 필요하다" }
        return SesMailSender(from)
    }

    @Bean
    @ConditionalOnProperty("alkkuni.mail.type", havingValue = "log")
    fun logMailSender(): MailSender = LogMailSender()
}
