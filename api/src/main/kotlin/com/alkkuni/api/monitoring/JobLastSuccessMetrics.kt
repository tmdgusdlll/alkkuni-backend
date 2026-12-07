package com.alkkuni.api.monitoring

import io.micrometer.core.instrument.MeterRegistry
import io.micrometer.core.instrument.MultiGauge
import io.micrometer.core.instrument.Tags
import org.slf4j.LoggerFactory
import org.springframework.jdbc.core.simple.JdbcClient
import org.springframework.scheduling.annotation.Scheduled
import org.springframework.stereotype.Component

/**
 * 작업별 마지막 성공 시각(`alkkuni_job_last_success_seconds{job="recall"}`, epoch 초)을 내보낸다.
 * batch는 한 번 돌고 끝나 Prometheus가 읽을 수 없어서, 실행 기록 `job_run`을 api가 읽어 지표로 바꾼다.
 * Grafana 알림은 `time() - 이 값`이 기준(예: 26시간)을 넘는지 본다. 실패·미실행(cron 누락, 서버 다운)을 함께 잡는다.
 * 실패 기록만 있는 작업은 0을 낸다. 시계열이 없으면 알림이 울리지 않으므로, 처음부터 계속 실패하는 작업도 바로 걸리게 한다.
 * 이 지표가 있어 계측 단계에서는 Grafana가 DB에 직접 붙지 않아도 된다(노션 "모니터링·알림" 2026-12-07 보완 3).
 *
 * 백업(`backup.sh`)도 끝날 때 `job_run`에 `backup` 한 줄을 써서 같은 지표로 잡힌다.
 */
@Component
class JobLastSuccessMetrics(private val jdbc: JdbcClient, registry: MeterRegistry) {

    private val gauge = MultiGauge.builder("alkkuni.job.last.success")
        .description("작업별 마지막 SUCCEEDED 실행의 종료 시각(epoch 초)")
        .baseUnit("seconds")
        .register(registry)

    // 스크레이프마다 DB를 읽지 않고 1분마다 한 번 읽는다. 실행 기록은 하루 수십 줄이라 인덱스 없이 집계해도 가볍다.
    // DB를 못 읽으면 직전 값을 그대로 둔다. 그 사이 DB 장애는 헬스 알림이 잡는다.
    @Scheduled(fixedDelay = 60_000, initialDelay = 0)
    fun refresh() {
        val rows = runCatching {
            jdbc.sql(
                """
                select job_name,
                       coalesce(extract(epoch from max(finished_at) filter (where status = 'SUCCEEDED')), 0)::float8
                from job_run group by job_name
                """.trimIndent(),
            ).query { rs, _ -> rs.getString(1) to rs.getDouble(2) }.list()
        }.getOrElse {
            log.warn("job_run을 읽지 못해 마지막 성공 시각 지표를 갱신하지 못했다", it)
            return
        }
        gauge.register(rows.map { (job, at) -> MultiGauge.Row.of(Tags.of("job", job), at) }, true)
    }

    companion object {
        private val log = LoggerFactory.getLogger(JobLastSuccessMetrics::class.java)
    }
}
