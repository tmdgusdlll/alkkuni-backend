package com.alkkuni.api

import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.health.actuate.endpoint.HealthEndpoint
import org.springframework.boot.health.contributor.Status
import org.springframework.boot.test.context.SpringBootTest
import org.springframework.boot.testcontainers.service.connection.ServiceConnection
import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.test.context.ActiveProfiles
import org.testcontainers.junit.jupiter.Container
import org.testcontainers.junit.jupiter.Testcontainers
import org.testcontainers.postgresql.PostgreSQLContainer
import kotlin.test.assertEquals
import kotlin.test.assertTrue

// 실제 PostgreSQL에 붙어 컨텍스트가 뜨고 Flyway 마이그레이션이 적용되는지 확인한다.
@SpringBootTest
@Testcontainers
// 기본 프로필(local)의 .env·로컬 DB 설정을 타지 않도록 test로 고정한다. application-test.yaml은 아직 필요 없어 두지 않음.
@ActiveProfiles("test")
class AlkkuniApiApplicationTest(
    @Autowired private val jdbcTemplate: JdbcTemplate,
    @Autowired private val healthEndpoint: HealthEndpoint,
) {
    companion object {
        // 로컬 compose와 같은 버전
        @Container
        @ServiceConnection
        val postgres = PostgreSQLContainer("postgres:17")
    }

    // application.yaml의 접속 옵션(options)이 api 연결에 적용되는지 본다. 이유는 그 설정의 주석.
    @Test
    fun `api의 DB 연결은 JIT가 꺼져 있다`() {
        assertEquals("off", jdbcTemplate.queryForObject("SHOW jit", String::class.java))
    }

    @Test
    fun `api의 DB 연결은 병렬 쿼리가 꺼져 있다`() {
        assertEquals("0", jdbcTemplate.queryForObject("SHOW max_parallel_workers_per_gather", String::class.java))
    }

    @Test
    fun `Flyway가 V1을 적용해 pg_trgm 확장이 생긴다`() {
        val versions = jdbcTemplate.queryForList(
            "SELECT version FROM flyway_schema_history WHERE success",
            String::class.java,
        )
        assertTrue("1" in versions, "V1이 적용되지 않음: $versions")

        val extensions = jdbcTemplate.queryForObject(
            "SELECT count(*) FROM pg_extension WHERE extname = 'pg_trgm'",
            Int::class.java,
        )
        assertEquals(1, extensions)
    }

    // 컨텍스트가 떴다는 것 자체가 ddl-auto=validate 통과(엔티티와 V2·V3 테이블 일치)를 뜻한다.
    @Test
    fun `Flyway가 V2를 적용해 제품 테이블이 생긴다`() {
        val versions = jdbcTemplate.queryForList(
            "SELECT version FROM flyway_schema_history WHERE success",
            String::class.java,
        )
        assertTrue("2" in versions, "V2가 적용되지 않음: $versions")
        assertTrue("3" in versions, "V3가 적용되지 않음: $versions")
    }

    @Test
    fun `pg_trgm이 한글을 글자로 인식해 trigram을 만든다`() {
        // 로케일이 C면 한글을 글자로 보지 않아 빈 배열이 나온다.
        // 멀티바이트 trigram은 해시(0x...)로 저장되므로 내용 대신 개수로 확인한다: "  비", " 비타", "비타민", "타민 "
        val trigrams = jdbcTemplate.queryForList("SELECT unnest(show_trgm('비타민'))", String::class.java)
        assertEquals(4, trigrams.size, "한글 trigram 개수가 다름: $trigrams")
    }

    @Test
    fun `헬스 체크가 UP이다`() {
        assertEquals(Status.UP, healthEndpoint.health().status)
    }
}
