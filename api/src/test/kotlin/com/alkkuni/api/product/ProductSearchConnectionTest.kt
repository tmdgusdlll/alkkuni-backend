package com.alkkuni.api.product

import org.junit.jupiter.api.Nested
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.test.context.SpringBootTest
import org.springframework.boot.testcontainers.service.connection.ServiceConnection
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc
import org.springframework.test.context.ActiveProfiles
import org.springframework.test.context.TestPropertySource
import org.springframework.test.web.servlet.MockMvc
import org.springframework.test.web.servlet.get
import org.testcontainers.junit.jupiter.Container
import org.testcontainers.junit.jupiter.Testcontainers
import org.testcontainers.postgresql.PostgreSQLContainer

// 2026-12-05 stress api 25 RPS 붕괴(커넥션 교착) 재현 테스트.
// 검색 한 번이 JPA 별칭 조회 커넥션(A)을 쥔 채 JdbcClient 검색 쿼리용 커넥션(B)을 또 받으면,
// 동시 요청이 풀 크기를 넘는 순간 모두 A만 쥐고 B를 기다리며 멈춘다.
// 풀을 1개로 두면 요청 하나만으로 같은 상황이 타이밍과 상관없이 매번 생긴다.
// 요청 하나가 커넥션을 하나만 써야 통과한다.
@SpringBootTest(
    properties = [
        "spring.datasource.hikari.maximum-pool-size=1",
        "spring.datasource.hikari.connection-timeout=250",
    ],
)
@AutoConfigureMockMvc
@Testcontainers
@ActiveProfiles("test")
class ProductSearchConnectionTest(
    @Autowired private val mvc: MockMvc,
) {
    companion object {
        @Container
        @ServiceConnection
        val postgres = PostgreSQLContainer("postgres:17")
    }

    // 운영 설정(OSIV 꺼짐 + 서비스 트랜잭션). 두 방어 중 하나만 남아도 통과한다.
    @Test
    fun `검색 요청 하나는 커넥션을 하나만 쓴다`() {
        // "아연"은 성분 사전에 있어 JPA 별칭 조회 → JdbcClient 검색 쿼리 순서를 모두 탄다
        searchZinc(mvc)
    }

    // OSIV를 다시 켜도 서비스 트랜잭션만으로 교착이 안 나는지 따로 지킨다.
    // 서비스의 @Transactional을 빼면 이 테스트가 커넥션 타임아웃으로 실패한다.
    @Nested
    @TestPropertySource(properties = ["spring.jpa.open-in-view=true"])
    inner class OsivOn(
        @Autowired private val mvc: MockMvc,
    ) {
        @Test
        fun `OSIV가 켜져 있어도 서비스 트랜잭션이 커넥션을 하나로 묶는다`() {
            searchZinc(mvc)
        }
    }

    private fun searchZinc(mvc: MockMvc) {
        mvc.get("/api/products") { param("q", "아연") }.andExpect {
            status { isOk() }
        }
    }
}
