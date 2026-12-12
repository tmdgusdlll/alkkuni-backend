plugins {
    kotlin("jvm")
    kotlin("plugin.spring")
    id("org.springframework.boot")
    id("io.spring.dependency-management")
}

dependencies {
    implementation(project(":core"))
    implementation("org.springframework.boot:spring-boot-starter-actuator")
    // /actuator/prometheus(계측 ①). 앱 EC2의 Alloy가 읽어 모니터링 EC2로 밀어 보낸다(PLANNING.md "모니터링·알림")
    runtimeOnly("io.micrometer:micrometer-registry-prometheus")
    // Flyway 마이그레이션은 API 배포가 책임진다.
    implementation("org.springframework.boot:spring-boot-starter-flyway")
    // 소셜 로그인(PLANNING.md "인증"). 로그인 상태는 세션, 저장소는 Postgres(spring-session-jdbc, ADR-011)
    implementation("org.springframework.boot:spring-boot-starter-security")
    implementation("org.springframework.boot:spring-boot-starter-oauth2-client")
    implementation("org.springframework.boot:spring-boot-starter-session-jdbc")
    // 탈퇴 때 카카오 연결 끊기 API 호출(KakaoUnlinkClient). batch와 같은 RestClient
    implementation("org.springframework.boot:spring-boot-starter-restclient")
    implementation("org.springframework.boot:spring-boot-starter-validation")
    implementation("org.springframework.boot:spring-boot-starter-webmvc")
    implementation("org.flywaydb:flyway-database-postgresql")
    implementation("tools.jackson.module:jackson-module-kotlin")
    // 회원 단위 호출 제한(MemberRateLimit). 버킷은 메모리, 오래 안 쓴 버킷은 Caffeine이 비운다(버전은 Spring Boot 관리)
    implementation("com.bucket4j:bucket4j_jdk17-core:8.23.0")
    implementation("com.github.ben-manes.caffeine:caffeine")
    // 회수 알림 이메일 확인 메일(SesEmailSender). batch와 같은 SDK 버전·HTTP 클라이언트(url-connection, Netty·Apache 빼기)
    implementation(platform("software.amazon.awssdk:bom:2.59.1"))
    implementation("software.amazon.awssdk:sesv2") {
        exclude(group = "software.amazon.awssdk", module = "netty-nio-client")
        exclude(group = "software.amazon.awssdk", module = "apache5-client")
    }
    implementation("software.amazon.awssdk:url-connection-client")
    runtimeOnly("org.postgresql:postgresql")
    testImplementation("org.springframework.boot:spring-boot-starter-actuator-test")
    testImplementation("org.springframework.boot:spring-boot-starter-data-jpa-test")
    testImplementation("org.springframework.boot:spring-boot-starter-flyway-test")
    testImplementation("org.springframework.boot:spring-boot-starter-restclient-test")
    testImplementation("org.springframework.boot:spring-boot-starter-security-test")
    testImplementation("org.springframework.boot:spring-boot-starter-validation-test")
    testImplementation("org.springframework.boot:spring-boot-starter-webmvc-test")
    testImplementation("org.springframework.boot:spring-boot-testcontainers")
    testImplementation("org.testcontainers:testcontainers-junit-jupiter")
    testImplementation("org.testcontainers:testcontainers-postgresql")
}

// 루트 .env를 local 프로필에서 읽도록 작업 디렉터리를 레포 루트로 맞춘다.
tasks.bootRun {
    workingDir = rootDir
}

// Dockerfile이 모듈 이름으로 jar를 찾는다(-plain.jar와 섞이지 않게 이름을 고정).
tasks.bootJar {
    archiveFileName = "api.jar"
}
