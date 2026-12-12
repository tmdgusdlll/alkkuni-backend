package com.alkkuni.api.ratelimit

import com.alkkuni.api.auth.memberId
import com.alkkuni.api.common.ApiException
import com.alkkuni.api.common.ErrorCode
import com.github.benmanes.caffeine.cache.Cache
import com.github.benmanes.caffeine.cache.Caffeine
import io.github.bucket4j.Bandwidth
import io.github.bucket4j.Bucket
import io.micrometer.core.instrument.Counter
import io.micrometer.core.instrument.MeterRegistry
import io.micrometer.core.instrument.simple.SimpleMeterRegistry
import org.springframework.beans.factory.ObjectProvider
import jakarta.servlet.http.HttpServletRequest
import jakarta.servlet.http.HttpServletResponse
import org.slf4j.LoggerFactory
import org.springframework.boot.context.properties.ConfigurationProperties
import org.springframework.boot.context.properties.EnableConfigurationProperties
import org.springframework.context.annotation.Configuration
import org.springframework.http.HttpHeaders
import org.springframework.http.HttpMethod
import org.springframework.security.core.context.SecurityContextHolder
import org.springframework.security.oauth2.core.user.OAuth2User
import org.springframework.web.servlet.HandlerInterceptor
import org.springframework.web.servlet.HandlerMapping
import org.springframework.web.servlet.config.annotation.InterceptorRegistry
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer
import java.time.Duration

/**
 * 회원 단위 호출 제한(PLANNING.md "보안 운영" 2겹). 로그인한 회원의 쓰기 요청만 회원 id 기준으로 센다.
 * 비로그인·조회(GET 등)는 세지 않는다. IP 단위 제한은 Nginx `limit_req`가 이미 한다.
 *
 * 필터가 아니라 HandlerInterceptor로 둔다. Spring Security 필터를 모두 지난 뒤라 인증 정보가 있고,
 * 경로 패턴은 MVC 등록으로 고르며, SecurityConfig를 건드리지 않는다. 429는 ApiException으로 던져
 * GlobalExceptionHandler가 다른 오류와 같은 ApiResponse 형식으로 만든다.
 */
@Configuration
@EnableConfigurationProperties(RateLimitProperties::class)
class MemberRateLimitConfig(
    private val properties: RateLimitProperties,
    registry: ObjectProvider<MeterRegistry>,
) : WebMvcConfigurer {

    // @WebMvcTest 같은 슬라이스 테스트에는 지표 레지스트리가 없다. 그때는 어디에도 내보내지 않는 레지스트리에 센다
    private val meterRegistry = registry.getIfAvailable { SimpleMeterRegistry() }

    // 새 회원 쓰기 API는 여기 한 줄 + application.yaml limits에 한도 하나를 더한다. 버킷은 이름(API 묶음)마다 따로다.
    override fun addInterceptors(registry: InterceptorRegistry) {
        registry.addInterceptor(interceptor("drawer-write")).addPathPatterns("/api/drawer/items/**")
        // 확인 메일 발송은 서비스가 DB 기준으로 따로 막는다(1분 1통·하루 5통, EmailVerificationService)
        registry.addInterceptor(interceptor("alert-setting")).addPathPatterns("/api/me/email", "/api/me/recall-alert")
    }

    private fun interceptor(name: String) = MemberRateLimitInterceptor(
        name,
        properties.limits[name] ?: error("alkkuni.rate-limit.limits.$name 설정이 없습니다"),
        properties.mode,
        // 한도 초과 횟수. LOG_ONLY에서는 "ENFORCE였다면 막았을" 횟수라 전환 판단 근거가 된다(로그는 회원마다 period에 한 번뿐이라 횟수를 못 센다)
        Counter.builder("alkkuni.rate.limit.exceeded").tag("limit", name).tag("mode", properties.mode.name).register(meterRegistry),
    )
}

@ConfigurationProperties("alkkuni.rate-limit")
data class RateLimitProperties(
    // 처음엔 LOG_ONLY로 넘쳐도 막지 않고 로그만 남겨 정상 사용자가 걸리는지 본다
    val mode: RateLimitMode = RateLimitMode.LOG_ONLY,
    val limits: Map<String, RateLimit> = emptyMap(),
)

// period 동안 capacity번. 한꺼번에 capacity번까지 쓸 수 있고, 쓴 만큼 period에 걸쳐 고르게 다시 찬다.
// 잘못된 값이면 첫 쓰기 요청에서 500이 나는 대신 기동 때 실패하게 한다(PR #83 리뷰)
data class RateLimit(val capacity: Long, val period: Duration) {
    init {
        require(capacity > 0) { "호출 한도 capacity는 1 이상이어야 합니다: $capacity" }
        require(!period.isZero && !period.isNegative) { "호출 한도 period는 0보다 커야 합니다: $period" }
    }
}

enum class RateLimitMode { LOG_ONLY, ENFORCE }

class MemberRateLimitInterceptor(
    private val name: String,
    private val limit: RateLimit,
    private val mode: RateLimitMode,
    private val exceeded: Counter,
) : HandlerInterceptor {

    // ponytail: 단일 인스턴스 메모리 버킷. api를 여러 대로 늘리면 공유 저장소(Postgres/Redis) 버킷으로 옮긴다(그 전엔 한도가 대수만큼 커진다).
    // period 동안 안 쓴 버킷은 어차피 가득 찬 상태라 지워도 결과가 같다. 회원 수만큼 쌓이지 않게 그때 비운다.
    private val buckets: Cache<Long, Bucket> = Caffeine.newBuilder().expireAfterAccess(limit.period).build()

    // 한도 초과 로그는 회원마다 period에 한 번만 남긴다. LOG_ONLY는 넘쳐도 통과시켜, 두드리는 회원 하나가
    // 요청마다 한 줄씩(Nginx 한도 10r/s면 분당 수백 줄) 로그를 쌓을 수 있다(PR #83 리뷰)
    private val logged: Cache<Long, Boolean> = Caffeine.newBuilder().expireAfterWrite(limit.period).build()

    override fun preHandle(request: HttpServletRequest, response: HttpServletResponse, handler: Any): Boolean {
        if (request.method in SAFE_METHODS) return true
        // 회원 id는 컨트롤러(@AuthenticationPrincipal OAuth2User)와 같은 방식으로 꺼낸다. 비로그인은 Security가 이미 401로 막는다.
        val memberId = (SecurityContextHolder.getContext().authentication?.principal as? OAuth2User)?.memberId() ?: return true
        val probe = buckets.get(memberId) { newBucket() }.tryConsumeAndReturnRemaining(1)
        if (probe.isConsumed) return true
        exceeded.increment()

        // 회원 id·경로 패턴·한도만 남긴다. 이메일·토큰·요청 바디는 남기지 않는다(REVIEW.md).
        if (logged.asMap().putIfAbsent(memberId, true) == null) {
            val pattern = request.getAttribute(HandlerMapping.BEST_MATCHING_PATTERN_ATTRIBUTE) ?: request.requestURI
            log.warn(
                "회원 호출 한도 초과 mode={} limit={} member={} {} {} ({}회/{}, 같은 회원은 {} 동안 다시 남기지 않음)",
                mode, name, memberId, request.method, pattern, limit.capacity, limit.period, limit.period,
            )
        }
        if (mode == RateLimitMode.LOG_ONLY) return true

        val retryAfterSeconds = maxOf(1, Duration.ofNanos(probe.nanosToWaitForRefill).toSeconds() + 1)
        response.setHeader(HttpHeaders.RETRY_AFTER, retryAfterSeconds.toString())
        throw ApiException(ErrorCode.TOO_MANY_REQUESTS)
    }

    private fun newBucket(): Bucket = Bucket.builder()
        .addLimit(Bandwidth.builder().capacity(limit.capacity).refillGreedy(limit.capacity, limit.period).build())
        .build()

    companion object {
        private val log = LoggerFactory.getLogger(MemberRateLimitInterceptor::class.java)
        private val SAFE_METHODS = setOf(HttpMethod.GET.name(), HttpMethod.HEAD.name(), HttpMethod.OPTIONS.name())
    }
}
