package com.alkkuni.api.monitoring

import io.micrometer.core.instrument.MeterRegistry
import io.micrometer.core.instrument.MultiGauge
import io.micrometer.core.instrument.Tags
import org.slf4j.LoggerFactory
import org.springframework.jdbc.core.simple.JdbcClient
import org.springframework.scheduling.annotation.Scheduled
import org.springframework.stereotype.Component

/**
 * 실행 기록 `job_run`을 작업별 지표로 내보낸다. batch는 한 번 돌고 끝나 Prometheus가 읽을 수 없어서 api가 대신 읽는다.
 * 이 지표가 있어 계측 단계에서는 Grafana가 DB에 직접 붙지 않아도 된다(노션 "모니터링·알림" 2026-12-07 보완 3).
 * 백업(`backup.sh`)도 끝날 때 `job_run`에 `backup` 한 줄을 써서 같은 지표로 잡힌다.
 *
 * - `alkkuni_job_last_success_seconds{job}`: 마지막 SUCCEEDED 종료 시각(epoch 초). 알림은 `time() - 이 값`이 26시간을 넘는지 본다.
 *   실패·미실행(cron 누락, 서버 다운)을 함께 잡는다. 성공이 없는 작업은 0을 낸다. 시계열이 없으면 알림이 울리지 않으므로,
 *   처음부터 계속 실패하는 작업도 바로 걸리게 한다.
 * - `alkkuni_job_last_failure_seconds{job}`: 마지막 FAILED 종료 시각. 실패가 없으면 0. 대시보드 표용(알림은 성공 없음이 맡는다).
 * - `alkkuni_job_last_run_status{job}`: 마지막으로 끝난 실행의 결과(성공 1, 실패 0). RUNNING은 결과가 아니라 보지 않는다.
 * - `alkkuni_job_last_run_processed{job}`·`alkkuni_job_last_run_changed{job}`: 그 실행의 처리·바뀐 건수.
 *   작업이 알려 주지 않았거나(backup) 세기 전에 실패한(잠금 충돌 등) 건수(NULL)는 0이 아니라 시계열을 내지 않는다. "0건 바뀜"과 "모름"을 구별한다.
 *
 * 오류 메시지는 지표에 넣지 않는다. 라벨로 넣으면 시계열이 끝없이 늘어난다. Loki의 batch ERROR 로그로 본다.
 */
@Component
class JobRunMetrics(private val jdbc: JdbcClient, registry: MeterRegistry) {

    private val lastSuccess = MultiGauge.builder("alkkuni.job.last.success")
        .description("작업별 마지막 SUCCEEDED 실행의 종료 시각(epoch 초)")
        .baseUnit("seconds")
        .register(registry)
    private val lastFailure = MultiGauge.builder("alkkuni.job.last.failure")
        .description("작업별 마지막 FAILED 실행의 종료 시각(epoch 초), 없으면 0")
        .baseUnit("seconds")
        .register(registry)
    private val lastRunStatus = MultiGauge.builder("alkkuni.job.last.run.status")
        .description("작업별 마지막으로 끝난 실행의 결과(성공 1, 실패 0)")
        .register(registry)
    private val lastRunProcessed = MultiGauge.builder("alkkuni.job.last.run.processed")
        .description("작업별 마지막으로 끝난 실행의 처리 건수")
        .register(registry)
    private val lastRunChanged = MultiGauge.builder("alkkuni.job.last.run.changed")
        .description("작업별 마지막으로 끝난 실행의 새로 쓰거나 바뀐 건수")
        .register(registry)

    private data class JobRow(
        val job: String,
        val lastSuccess: Double,
        val lastFailure: Double,
        val lastStatus: String?,
        val processed: Int?,
        val changed: Int?,
    )

    // 스크레이프마다 DB를 읽지 않고 1분마다 한 번 읽는다. 실행 기록은 하루 수십 줄이라 인덱스 없이 집계해도 가볍다.
    // DB를 못 읽으면 직전 값을 그대로 둔다. 그 사이 DB 장애는 헬스 알림이 잡는다.
    @Scheduled(fixedDelay = 60_000, initialDelay = 0)
    fun refresh() {
        val rows = runCatching {
            jdbc.sql(
                """
                with last_run as (
                    select distinct on (job_name) job_name, status, processed_count, changed_count
                    from job_run
                    where status in ('SUCCEEDED', 'FAILED') and finished_at is not null
                    order by job_name, finished_at desc, id desc
                )
                select a.job_name,
                       coalesce(extract(epoch from max(a.finished_at) filter (where a.status = 'SUCCEEDED')), 0)::float8,
                       coalesce(extract(epoch from max(a.finished_at) filter (where a.status = 'FAILED')), 0)::float8,
                       l.status, l.processed_count, l.changed_count
                from job_run a
                left join last_run l on l.job_name = a.job_name
                group by a.job_name, l.status, l.processed_count, l.changed_count
                """.trimIndent(),
            ).query { rs, _ ->
                JobRow(
                    job = rs.getString(1),
                    lastSuccess = rs.getDouble(2),
                    lastFailure = rs.getDouble(3),
                    lastStatus = rs.getString(4),
                    processed = (rs.getObject(5) as Number?)?.toInt(), // 칼럼 타입이 바뀌어도(BIGINT 등) 지표 전체가 멈추지 않게
                    changed = (rs.getObject(6) as Number?)?.toInt(),
                )
            }.list()
        }.getOrElse {
            log.warn("job_run을 읽지 못해 작업 지표를 갱신하지 못했다", it)
            return
        }
        lastSuccess.register(rows.map { row(it, it.lastSuccess) }, true)
        lastFailure.register(rows.map { row(it, it.lastFailure) }, true)
        lastRunStatus.register(
            rows.mapNotNull { r -> r.lastStatus?.let { row(r, if (it == "SUCCEEDED") 1.0 else 0.0) } },
            true,
        )
        lastRunProcessed.register(rows.mapNotNull { r -> r.processed?.let { row(r, it.toDouble()) } }, true)
        lastRunChanged.register(rows.mapNotNull { r -> r.changed?.let { row(r, it.toDouble()) } }, true)
    }

    private fun row(r: JobRow, value: Double) = MultiGauge.Row.of(Tags.of("job", r.job), value)

    companion object {
        private val log = LoggerFactory.getLogger(JobRunMetrics::class.java)
    }
}
