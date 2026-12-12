package com.alkkuni.batch.notify

import com.alkkuni.batch.JobLock
import org.slf4j.LoggerFactory
import org.springframework.boot.ApplicationArguments
import org.springframework.boot.ApplicationRunner
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty
import org.springframework.stereotype.Component

/**
 * 회수 알림 발송. cron이 매일 09:00 KST에 `alkkuni.job=notify-recalls`로 띄운다(새벽 수집 직후 보내면 새벽에 알림이 울린다).
 * 실패(다시 보낼 것 포함)가 한 건이라도 있으면 다 처리한 뒤 작업을 실패로 남긴다. 실패 알림은 job_run → #alkkuni-배치로 본다.
 * SES가 발송을 거부하면(계정 문제) 그 자리에서 멈추고 실패로 남는다. 남은 알림은 PENDING 그대로라 고친 뒤 다시 돌리면 된다.
 */
@Component
@ConditionalOnProperty(name = ["alkkuni.job"], havingValue = "notify-recalls")
class NotifyRecallsJob(
    private val notifier: RecallNotifier,
    private val jobLock: JobLock,
) : ApplicationRunner {

    override fun run(args: ApplicationArguments) {
        val result = jobLock.withLock(LOCK) { run ->
            notifier.notifyAll().also {
                run.processed = it.sent + it.retrying + it.failed
                run.changed = it.sent
                check(it.retrying + it.failed == 0) {
                    "회수 알림 발송 실패: 다시 보낼 것 ${it.retrying}건, 실패로 끝남 ${it.failed}건(보냄 ${it.sent}건). batch 로그의 notification id로 본다"
                }
            }
        }
        log.info("회수 알림 발송 완료: {}건", result.sent)
    }

    companion object {
        private val log = LoggerFactory.getLogger(NotifyRecallsJob::class.java)
        const val LOCK = "notify-recalls"
    }
}
