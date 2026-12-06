package com.alkkuni.api.common

import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Configuration
import java.time.Clock
import java.time.ZoneId

// batch(BatchConfig)와 같은 기준 시간대. 컨테이너 시간대(UTC)와 상관없이 KST로 기록한다.
@Configuration
class ClockConfig {
    @Bean
    fun clock(): Clock = Clock.system(ZoneId.of("Asia/Seoul"))
}
