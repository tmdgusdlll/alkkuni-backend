package com.alkkuni.api.monitoring

import io.micrometer.core.instrument.config.MeterFilter
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Configuration
import org.springframework.context.annotation.Profile
import org.springframework.scheduling.annotation.EnableScheduling

@Configuration
class MonitoringConfig {

    // actuator 요청(Alloy의 지표 수집, Docker 헬스체크)은 요청 수·p95에 넣지 않는다
    @Bean
    fun dropActuatorRequests(): MeterFilter = MeterFilter.deny {
        it.name == "http.server.requests" && it.getTag("uri")?.startsWith("/actuator") == true
    }

    // 테스트에서는 스케줄을 돌리지 않는다. 1분 집계가 테스트 데이터와 겹치고, 캐시된 컨텍스트가 멈춘 DB를 계속 읽는다.
    // 테스트는 refresh()를 직접 부른다
    @Configuration
    @EnableScheduling
    @Profile("!test")
    class Scheduling
}
