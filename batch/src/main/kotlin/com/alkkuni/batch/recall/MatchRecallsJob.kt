package com.alkkuni.batch.recall

import com.alkkuni.batch.JobLock
import org.slf4j.LoggerFactory
import org.springframework.boot.ApplicationArguments
import org.springframework.boot.ApplicationRunner
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty
import org.springframework.stereotype.Component
import java.time.Clock
import java.time.LocalDateTime

/**
 * 회수 매칭만 다시 돌린다. 매일은 회수 수집(RecallCollectJob) 끝에 함께 돈다.
 * 제품을 새로 적재했거나 수집 끝 매칭이 실패한 날 수동으로 쓴다. 식약처 API를 부르지 않고, 몇 번 돌려도 결과가 같다.
 * 수집과 같은 잠금(I0490)으로 겹치지 않게 한다.
 * `alkkuni.job=match-recalls`로 띄우면 한 번 돌고 끝난다.
 */
@Component
@ConditionalOnProperty(name = ["alkkuni.job"], havingValue = "match-recalls")
class MatchRecallsJob(
    private val matcher: RecallMatcher,
    private val jobLock: JobLock,
    private val clock: Clock,
) : ApplicationRunner {

    override fun run(args: ApplicationArguments) {
        val result = jobLock.withLock(RecallCollectJob.SERVICE) { run ->
            matcher.match(LocalDateTime.now(clock)).also {
                run.processed = it.autoMatched + it.pendingReview + it.noMatch
                run.changed = it.autoMatched
            }
        }
        log.info(
            "회수 매칭 완료: 자동 연결 {}건, 검수 대기 {}건, 후보 없음 {}건",
            result.autoMatched, result.pendingReview, result.noMatch,
        )
    }

    companion object {
        private val log = LoggerFactory.getLogger(MatchRecallsJob::class.java)
    }
}
