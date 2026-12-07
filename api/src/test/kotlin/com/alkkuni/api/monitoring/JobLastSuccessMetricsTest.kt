package com.alkkuni.api.monitoring

import org.hamcrest.Matchers.containsString
import org.hamcrest.Matchers.not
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

// /actuator/prometheus가 열려 있고, job_run의 작업별 마지막 성공 시각이 지표로 나오는지 실제 DB로 확인한다.
@SpringBootTest
@AutoConfigureMockMvc
// 테스트는 기본으로 지표 내보내기(prometheus)를 끈다. 운영과 같게 켠다
@AutoConfigureMetrics
@Testcontainers
@ActiveProfiles("test")
class JobLastSuccessMetricsTest(
    @Autowired private val mvc: MockMvc,
    @Autowired private val jdbc: JdbcTemplate,
    @Autowired private val metrics: JobLastSuccessMetrics,
) {
    companion object {
        @Container
        @ServiceConnection
        val postgres = PostgreSQLContainer("postgres:17")
    }

    @Test
    fun `작업마다 가장 늦은 SUCCEEDED 종료 시각을 epoch 초로 내고 실패만 있는 작업은 0을 낸다`() {
        run("recall", "SUCCEEDED", "2026-12-01T04:30:10Z")
        run("recall", "SUCCEEDED", "2026-12-02T04:30:10Z") // epoch 1796185810
        run("recall", "FAILED", "2026-12-03T04:30:10Z") // 실패는 보지 않는다
        run("only-failed", "FAILED", "2026-12-03T04:30:10Z")

        metrics.refresh()

        mvc.get("/actuator/prometheus") // 이 요청이 http.server.requests에 남는지 아래에서 본다
        mvc.get("/actuator/prometheus").andExpect {
            status { isOk() }
            content { string(containsString("alkkuni_job_last_success_seconds{job=\"recall\"} 1.79618581E9")) }
            // 시계열이 없으면 알림이 안 울려 처음부터 계속 실패하는 작업을 못 잡는다
            content { string(containsString("alkkuni_job_last_success_seconds{job=\"only-failed\"} 0.0")) }
            // actuator 요청은 요청 지표에서 뺀다(MonitoringConfig)
            content { string(not(containsString("uri=\"/actuator"))) }
        }
    }

    private fun run(job: String, status: String, finishedAt: String) {
        jdbc.update(
            "INSERT INTO job_run (job_name, status, started_at, finished_at) VALUES (?, ?, ?::timestamptz, ?::timestamptz)",
            job, status, finishedAt, finishedAt,
        )
    }
}
