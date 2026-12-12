package com.alkkuni.api.mail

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

// 텍스트 메일 한 통. 실패하면 예외를 그대로 올린다(호출한 쪽 트랜잭션이 되돌아간다).
fun interface EmailSender {
    fun send(to: String, subject: String, text: String)
}

/**
 * SES로 보낸다(운영, alkkuni.mail.type=ses). 자격 증명은 SDK 기본 체인이 EC2 인스턴스 역할(alkkuni-ec2)에서 찾는다.
 * api에는 확인 메일 하나만 있어 SDK 클라이언트를 첫 발송 때 만든다. 발송이 없는 날은 SDK 클래스를 메모리에 올리지 않는다.
 * 회수 알림 발송은 batch(notify-recalls, PR ③)가 한다(PLANNING.md "회수 매칭·알림").
 */
class SesEmailSender(private val from: String) : EmailSender {

    private val ses: SesV2Client by lazy {
        SesV2Client.builder()
            .region(Region.AP_NORTHEAST_2)
            .httpClientBuilder(UrlConnectionHttpClient.builder())
            .build()
    }

    // SES 오류 메시지에는 받는 주소가 들어갈 수 있다(예: 샌드박스의 MessageRejected). 예외를 그대로 올리면
    // GlobalExceptionHandler가 메시지·스택을 error 로그로 남기므로, 오류 종류와 SES 오류 코드만 담은 예외로 바꾼다(PR #92 리뷰)
    override fun send(to: String, subject: String, text: String) {
        try {
            sendEmail(to, subject, text)
        } catch (ex: SdkException) {
            val code = (ex as? AwsServiceException)?.awsErrorDetails()?.errorCode()
            throw EmailSendException("SES 발송 실패: ${ex.javaClass.simpleName} code=$code")
        }
    }

    private fun sendEmail(to: String, subject: String, text: String) {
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
    }
}

// 원인 예외를 붙이지 않는다. 붙이면 스택의 "Caused by"에 SES 메시지(받는 주소)가 다시 찍힌다
class EmailSendException(message: String) : RuntimeException(message)

/**
 * 보내지 않는다(로컬·테스트, alkkuni.mail.type=log). 주소·본문(확인 토큰)은 info 로그에 남기지 않는다(REVIEW.md).
 * 로컬에서 확인 링크가 필요하면 logging.level.com.alkkuni.api.mail=DEBUG로 켜서 본문을 본다. 운영은 application-prod.yaml이 ses로 고정한다.
 */
class LogEmailSender : EmailSender {
    override fun send(to: String, subject: String, text: String) {
        log.info("메일 발송 생략(alkkuni.mail.type=log) subject={}", subject)
        log.debug("메일 본문(로컬 확인용)\n{}", text)
    }

    companion object {
        private val log = LoggerFactory.getLogger(LogEmailSender::class.java)
    }
}

// alkkuni.mail.type을 꼭 적게 기본값을 두지 않는다. 빠지면 EmailSender 빈이 없어 기동이 실패한다(운영에서 조용히 로그로 새지 않게).
@Configuration(proxyBeanMethods = false)
class EmailSenderConfig {

    @Bean
    @ConditionalOnProperty("alkkuni.mail.type", havingValue = "ses")
    fun sesEmailSender(@Value("\${alkkuni.mail.from}") from: String): EmailSender {
        require(from.isNotBlank()) { "alkkuni.mail.type=ses이면 alkkuni.mail.from이 필요하다" }
        return SesEmailSender(from)
    }

    @Bean
    @ConditionalOnProperty("alkkuni.mail.type", havingValue = "log")
    fun logEmailSender(): EmailSender = LogEmailSender()
}
