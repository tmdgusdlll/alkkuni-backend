package com.alkkuni.api.monitoring

import org.hamcrest.Matchers.allOf
import org.hamcrest.Matchers.containsString
import org.hamcrest.Matchers.not
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.micrometer.metrics.test.autoconfigure.AutoConfigureMetrics
import org.springframework.boot.test.context.SpringBootTest
import org.springframework.boot.testcontainers.service.connection.ServiceConnection
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc
import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.test.context.ActiveProfiles
import org.springframework.test.web.servlet.MockMvc
import org.springframework.test.web.servlet.get
import org.testcontainers.junit.jupiter.Container
import org.testcontainers.junit.jupiter.Testcontainers
import org.testcontainers.postgresql.PostgreSQLContainer

// /actuator/prometheus가 열려 있고, job_run이 작업별 지표(마지막 성공·실패 시각, 마지막 결과·건수)로 나오는지 실제 DB로 확인한다.
@SpringBootTest
@AutoConfigureMockMvc
// 테스트는 기본으로 지표 내보내기(prometheus)를 끈다. 운영과 같게 켠다
@AutoConfigureMetrics
@Testcontainers
@ActiveProfiles("test")
class JobRunMetricsTest(
    @Autowired private val mvc: MockMvc,
    @Autowired private val jdbc: JdbcTemplate,
    @Autowired private val metrics: JobRunMetrics,
) {
    companion object {
        @Container
        @ServiceConnection
        val postgres = PostgreSQLContainer("postgres:17")
    }

    @BeforeEach
    fun clean() {
        jdbc.update("DELETE FROM job_run")
    }

    @Test
    fun `작업마다 가장 늦은 SUCCEEDED 종료 시각을 epoch 초로 내고 실패만 있는 작업은 0을 낸다`() {
        run("recall", "SUCCEEDED", "2026-12-01T04:30:10Z")
        run("recall", "SUCCEEDED", "2026-12-02T04:30:10Z") // epoch 1796185810
        run("recall", "FAILED", "2026-12-03T04:30:10Z") // 실패는 보지 않는다
        run("only-failed", "FAILED", "2026-12-03T04:30:10Z")

        metrics.refresh()

        mvc.get("/actuator/prometheus") // 이 요청이 http.server.requests에 남는지 아래에서 본다
        prometheus(
            containsString("alkkuni_job_last_success_seconds{job=\"recall\"} 1.79618581E9"),
            // 시계열이 없으면 알림이 안 울려 처음부터 계속 실패하는 작업을 못 잡는다
            containsString("alkkuni_job_last_success_seconds{job=\"only-failed\"} 0.0"),
            // actuator 요청은 요청 지표에서 뺀다(MonitoringConfig)
            not(containsString("uri=\"/actuator")),
        )
    }

    @Test
    fun `마지막 실패 시각을 내고 실패가 없는 작업은 0을 낸다`() {
        run("recall", "FAILED", "2026-12-02T04:30:10Z")
        run("recall", "FAILED", "2026-12-03T04:30:10Z") // epoch 1796272210
        run("recall", "SUCCEEDED", "2026-12-04T04:30:10Z")
        run("backup", "SUCCEEDED", "2026-12-04T05:30:10Z")

        metrics.refresh()

        prometheus(
            containsString("alkkuni_job_last_failure_seconds{job=\"recall\"} 1.79627221E9"),
            containsString("alkkuni_job_last_failure_seconds{job=\"backup\"} 0.0"),
        )
    }

    @Test
    fun `마지막으로 끝난 실행의 결과와 건수를 내고 RUNNING은 보지 않는다`() {
        run("recall", "SUCCEEDED", "2026-12-02T04:30:10Z", processed = 30, changed = 2)
        run("recall", "FAILED", "2026-12-03T04:30:10Z", processed = 5) // 마지막 끝난 실행. 바뀐 건수는 모름
        run("incremental", "FAILED", "2026-12-02T04:00:10Z", processed = 1, changed = 1)
        run("incremental", "SUCCEEDED", "2026-12-03T04:00:10Z", processed = 120, changed = 7)
        run("incremental", "RUNNING", null) // 지금 도는 중(또는 죽은 프로세스)은 결과가 아니다
        run("backup", "SUCCEEDED", "2026-12-03T05:30:10Z") // backup.sh는 건수를 남기지 않는다
        run("backup", "FAILED", null) // 손으로 고친 행처럼 종료 시각이 없으면 마지막 실행으로 보지 않는다
        run("running-only", "RUNNING", null)

        metrics.refresh()

        prometheus(
            containsString("alkkuni_job_last_run_status{job=\"recall\"} 0.0"),
            containsString("alkkuni_job_last_run_processed{job=\"recall\"} 5.0"),
            containsString("alkkuni_job_last_run_status{job=\"incremental\"} 1.0"),
            containsString("alkkuni_job_last_run_processed{job=\"incremental\"} 120.0"),
            containsString("alkkuni_job_last_run_changed{job=\"incremental\"} 7.0"),
            containsString("alkkuni_job_last_run_status{job=\"backup\"} 1.0"),
            // 모르는 건수는 0이 아니라 값 없음이다(0건 바뀜과 구별)
            not(containsString("alkkuni_job_last_run_changed{job=\"recall\"}")),
            not(containsString("alkkuni_job_last_run_processed{job=\"backup\"}")),
            // 끝난 실행이 없으면 결과도 없다
            not(containsString("alkkuni_job_last_run_status{job=\"running-only\"}")),
        )
    }

    private fun prometheus(vararg matchers: org.hamcrest.Matcher<in String>) {
        mvc.get("/actuator/prometheus").andExpect {
            status { isOk() }
            content { string(allOf(*matchers)) }
        }
    }

    private fun run(job: String, status: String, finishedAt: String?, processed: Int? = null, changed: Int? = null) {
        jdbc.update(
            """
            INSERT INTO job_run (job_name, status, started_at, finished_at, processed_count, changed_count)
            VALUES (?, ?, coalesce(?::timestamptz, now()), ?::timestamptz, ?, ?)
            """.trimIndent(),
            job, status, finishedAt, finishedAt, processed, changed,
        )
    }
}
