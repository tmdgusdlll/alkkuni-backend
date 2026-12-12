# 관리자 회수 검수 (PR ④) Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** 관리자가 회수 매칭 후보를 수락·거절하고 잘못된 연결을 해제할 수 있게 하고, 모든 변경을 감사 로그에 남긴다.

**Architecture:** api 모듈에 `admin` 패키지(컨트롤러·서비스·감사 기록)를 더한다. 회수 상태 변경은 core `Recall` 엔티티 메서드로, 후보·감사 로그는 batch와 같은 방식으로 `JdbcTemplate`로 다룬다. 권한은 URL 규칙 + `@PreAuthorize` 두 겹, 관리자 세션은 `LoginSessionPolicy`에서 역할로 나눈다. batch `RecallMatcher`는 거절된 짝을 자동 연결하지 않게 한 줄 고친다.

**Tech Stack:** Kotlin, Spring Boot (MVC, Security, Data JPA), PostgreSQL 17, Flyway, Testcontainers, MockMvc

**Spec:** `docs/superpowers/specs/2026-12-12-admin-recall-review-design.md`

## Global Constraints

- 주석은 한글. Lombok 금지, 생성자 주입, 엔티티는 일반 class, DTO는 data class.
- `core`는 DTO·웹 계층을 모른다. Entity→DTO 변환은 api 모듈 확장 함수.
- 응답은 `ApiResponse`, 관리자 GET은 `Cache-Control: no-store`. 쓰기는 CSRF(`X-XSRF-TOKEN`) 필요.
- 에러 코드 이름은 바꾸거나 지우지 않는다(추가만).
- 마이그레이션 번호: `V31__admin_audit_log.sql` (`api/src/main/resources/db/migration/`).
- 관리자 세션: 무활동 30분, 로그인 유지 무시, 최대 수명 1일.
- 감사 로그는 변경과 같은 트랜잭션, 추가만(UPDATE·DELETE 경로 없음), `member_id`에 FK 없음.

## Review Focus

1. 일반 회원(`ROLE_USER`)이 `/api/admin/**`를 부르면 403이고 DB가 바뀌지 않아야 한다 → Task 2 테스트.
2. 이미 처리된 후보를 다시 수락·거절하거나, 연결 안 된 회수를 해제하면 409이고 감사 로그가 늘지 않아야 한다 → Task 3 테스트.
3. 연결 해제 후 다음 매칭 batch가 같은 신고번호 제품에 다시 자동 연결하지 않아야 한다 → Task 1 테스트.
4. 수락 후 회수 상태가 `CONFIRMED`이고 `matched_at`이 찍혀 다음 날 매칭 batch가 건드리지 않아야 한다(`findMatchTargets`에서 빠짐) → Task 3 테스트.
5. 다른 회수의 후보 id로 수락해도 그 후보가 속한 회수에만 반영되어야 한다(후보 → 회수를 서버가 찾음, 경로에 회수 id 없음) → Task 3 구조로 보장, 테스트에서 회수 두 개로 확인.

---

### Task 1: 매칭 batch가 거절된 짝을 자동 연결하지 않게

**Files:**
- Modify: `batch/src/main/kotlin/com/alkkuni/batch/recall/RecallMatcher.kt` (`match()`의 `byReportNo` 조회 부분)
- Test: `batch/src/test/kotlin/com/alkkuni/batch/recall/RecallMatcherTest.kt`

**Interfaces:**
- Produces: 없음(동작 변경만). Task 3의 연결 해제가 이 동작에 기댄다.

- [ ] **Step 1: 실패 테스트**

`거절된 짝은 신고번호가 같아도 자동 연결하지 않고 후보 검수로 보낸다`
- 신고번호 R1 제품 A, 회수(신고번호 R1, 이름 A와 비슷), `recall_match_candidate(recall, A, status='REJECTED')` 미리 넣기
- `match()` 후: `recall.product_id IS NULL`, `match_status`는 `PENDING_REVIEW` 또는 `NO_MATCH`, A는 PENDING 후보로 되살아나지 않음

- [ ] **Step 2: 실행해 실패 확인**

Run: `./gradlew :batch:test --tests '*RecallMatcherTest*'`
Expected: 새 테스트 FAIL (AUTO_MATCHED로 연결됨)

- [ ] **Step 3: 구현**

자동 연결 전에 `(recall.id, product.id)` 짝이 `REJECTED`면 `product = null`로 보고 후보 경로로 보낸다. 회수 수십 건이라 회수마다 `SELECT EXISTS` 한 번이면 된다. KDoc에 "연결 해제한 짝은 다시 자동 연결하지 않는다(PR ④)" 한 줄.

- [ ] **Step 4: 통과 확인** — 같은 명령, 전부 PASS

- [ ] **Step 5: Commit** `fix: 거절(연결 해제)한 회수·제품 짝은 신고번호가 같아도 다시 자동 연결하지 않는다`

---

### Task 2: 관리자 권한과 관리자 세션

**Files:**
- Modify: `api/src/main/kotlin/com/alkkuni/api/auth/SecurityConfig.kt` (`authorizeHttpRequests`, `successHandler`, 클래스에 `@EnableMethodSecurity`)
- Modify: `api/src/main/kotlin/com/alkkuni/api/auth/LoginSessionPolicy.kt`
- Test: `api/src/test/kotlin/com/alkkuni/api/auth/LoginSessionPolicyTest.kt`
- (권한 테스트는 Task 3의 `AdminRecallApiTest`에 둔다. 이 Task에는 아직 `/api/admin` 엔드포인트가 없다)

**Interfaces:**
- Produces: `LoginSessionPolicy.applyOnLogin(request: HttpServletRequest, admin: Boolean = false)`, `LoginSessionPolicy.ADMIN_IDLE_TIMEOUT: Duration = 30분`
- Produces: `/api/admin/**` → `hasRole("ADMIN")` (Task 3·4가 기댄다)

- [ ] **Step 1: 실패 테스트**

`관리자는 로그인 유지를 골라도 30분 무활동이면 끝나고 최대 1일이다`
- `startLogin(remember = "true")` → `applyOnLogin(request, admin = true)`
- `maxInactiveInterval == 30 * 60`, `EXPIRES_AT == now + 24h`, `isRemembered(request) == false`

- [ ] **Step 2: 실패 확인** `./gradlew :api:test --tests '*LoginSessionPolicyTest*'` → 컴파일 실패(인자 없음)

- [ ] **Step 3: 구현**
- `applyOnLogin`: `admin`이면 remember를 false로 보고 무활동 `ADMIN_IDLE_TIMEOUT`, 최대 `MAX_LIFETIME`. 선택값(`REMEMBER_CHOICE`) 제거는 그대로.
- `successHandler { request, response, auth -> loginSessionPolicy.applyOnLogin(request, auth.authorities.any { it.authority == "ROLE_ADMIN" }) ... }`
- `requestMatchers("/api/admin/**").hasRole("ADMIN")`를 기존 authenticated 규칙 앞에.
- `@EnableMethodSecurity`를 `SecurityConfig`에.
- 클래스 KDoc(LoginSessionPolicy)에 관리자 줄 추가.

- [ ] **Step 4: 통과 확인** — 같은 명령 PASS, 이어서 `./gradlew :api:test --tests '*AuthApiTest*'` PASS(기존 로그인 흐름 회귀)

- [ ] **Step 5: Commit** `feat: /api/admin은 ADMIN만 쓰고, 관리자 세션은 30분 무활동이면 끝나게 한다`

---

### Task 3: 수락·거절·연결 해제 + 감사 로그

**Files:**
- Create: `api/src/main/resources/db/migration/V31__admin_audit_log.sql` (스펙의 DDL 그대로)
- Modify: `core/src/main/kotlin/com/alkkuni/core/recall/entity/Recall.kt`
- Modify: `core/src/main/kotlin/com/alkkuni/core/recall/repository/RecallRepository.kt`
- Modify: `core/src/main/kotlin/com/alkkuni/core/recall/enums/RecallMatchStatus.kt` (CONFIRMED 주석만)
- Create: `api/src/main/kotlin/com/alkkuni/api/admin/AdminAuditLogger.kt`
- Create: `api/src/main/kotlin/com/alkkuni/api/admin/AdminRecallService.kt`
- Create: `api/src/main/kotlin/com/alkkuni/api/admin/AdminRecallController.kt`
- Modify: `api/src/main/kotlin/com/alkkuni/api/common/ErrorCode.kt`
- Test: `api/src/test/kotlin/com/alkkuni/api/admin/AdminRecallApiTest.kt`

**Interfaces:**
- Consumes: Task 2의 `/api/admin/**` 규칙
- Produces (core):
  - `Recall.confirm(productId: Long, at: LocalDateTime)` → product_id·CONFIRMED·matched_at
  - `Recall.unlink(hasPendingCandidates: Boolean)` → product_id·matched_at null, `PENDING_REVIEW`/`NO_MATCH`
  - `Recall.isLinked: Boolean` (AUTO_MATCHED 또는 CONFIRMED)
  - `RecallRepository.findByIdForUpdate(id: Long): Recall?` — `@Lock(PESSIMISTIC_WRITE)` + `@Query`
- Produces (api):
  - `AdminAuditLogger.record(adminId: Long, action: String, recallId: Long, before: Map<String, Any?>, after: Map<String, Any?>)` — `JdbcTemplate` INSERT, JSON은 `JsonMapper`로 문자열 → `?::jsonb`, `created_at`은 `Clock`
  - `AdminRecallService.accept(adminId: Long, candidateId: Long)`, `reject(adminId: Long, candidateId: Long)`, `unlink(adminId: Long, recallId: Long)` — 클래스에 `@PreAuthorize("hasRole('ADMIN')")`, 메서드마다 `@Transactional`
  - `ErrorCode.NOT_FOUND`(후보·회수 없음) 재사용, 새 코드 `ADMIN_ALREADY_PROCESSED(HttpStatus.CONFLICT, "이미 처리된 항목입니다. 화면을 새로고침해 주세요.")`
  - action 값: `RECALL_CANDIDATE_ACCEPT` / `RECALL_CANDIDATE_REJECT` / `RECALL_UNLINK`
  - 엔드포인트: `POST /api/admin/recall-candidates/{id}/accept`, `POST /api/admin/recall-candidates/{id}/reject`, `POST /api/admin/recalls/{id}/unlink` → 204

감사 로그 엔티티는 두지 않는다(스펙의 "core 엔티티"에서 바꿈: Hibernate JSON 매핑과 Jackson 3 조합 확인을 피하고, 쓰기 경로가 INSERT 하나뿐이라 추가만 하는 성질이 코드 구조로 보장된다. batch의 notification도 같은 방식).

서비스 흐름(세 동작 공통): 후보면 `SELECT recall_id, product_id, status FROM recall_match_candidate WHERE id = ?`로 회수를 찾고 → `findByIdForUpdate`로 회수를 잠근 뒤 → 후보 상태를 **잠근 뒤에 다시 읽어** 조건 확인(스펙 "상태 전이" 표) → 변경 → `AdminAuditLogger.record`. 조건이 틀리면 `ApiException(ADMIN_ALREADY_PROCESSED)`.
- 수락: 이 후보 `ACCEPTED`, 같은 회수의 나머지 `PENDING` 후보 DELETE, `recall.confirm(productId, now)`.
- 거절: 이 후보 `REJECTED`, 남은 PENDING이 없으면 `matchStatus`를 `NO_MATCH`로(`Recall.needsReview(false)` 재사용).
- 해제: `INSERT ... (recall, 연결 제품, 'REJECTED') ON CONFLICT (recall_id, product_id) DO UPDATE SET status = 'REJECTED'`, `recall.unlink(남은 PENDING 존재)`.
- before/after에 담을 값: `productId`, `matchStatus`, `matchedAt`, `candidateId`, `candidateStatus`(후보 동작일 때).

- [ ] **Step 1: 실패 테스트 (`AdminRecallApiTest`, DrawerApiTest의 Testcontainers·login 패턴, 관리자는 `ROLE_ADMIN` principal)**

1. `일반 회원은 403이고 아무것도 바뀌지 않는다` — USER로 accept → 403 `FORBIDDEN`, 후보 PENDING 유지, audit 0건
2. `비로그인은 401이다`
3. `수락하면 회수가 그 제품에 확정 연결되고 다른 후보는 지워지고 감사 로그가 남는다` — 후보 2개 중 1개 수락 → `product_id`=그 제품, `CONFIRMED`, `matched_at` NOT NULL, 수락 후보 `ACCEPTED`, 다른 후보 행 없음, audit 1건(action `RECALL_CANDIDATE_ACCEPT`, target_id=회수, member_id=관리자, `after->>'matchStatus' = 'CONFIRMED'`). 다른 회수(후보 보유)는 그대로.
4. `수락한 회수는 다음 매칭 대상이 아니다` — 수락 뒤 `recallRepository.findMatchTargets("건강기능식품")`에 없음
5. `거절하고 남은 후보가 없으면 후보 없음이 된다` — 후보 1개 거절 → 후보 `REJECTED`, 회수 `NO_MATCH`, audit 1건
6. `거절해도 남은 후보가 있으면 검수 대기 그대로다`
7. `연결 해제하면 연결이 지워지고 그 짝은 거절로 남는다` — AUTO_MATCHED 회수 해제 → `product_id`·`matched_at` NULL, 매칭 상태 `NO_MATCH`, (회수, 제품) 후보 `REJECTED`, audit 1건(before에 productId)
8. `이미 처리된 후보를 다시 수락하면 409이고 감사 로그가 늘지 않는다` — 수락 두 번 → 두 번째 409 `ADMIN_ALREADY_PROCESSED`, audit 1건
9. `연결 안 된 회수를 해제하면 409다`
10. `없는 후보는 404다`
11. `CSRF 없는 수락은 403이다`

- [ ] **Step 2: 실패 확인** `./gradlew :api:test --tests '*AdminRecallApiTest*'` → 컴파일 실패/404

- [ ] **Step 3: 구현** (위 Interfaces 대로. V31 → core → logger → service → controller 순)

- [ ] **Step 4: 통과 확인** — 같은 명령 PASS. 이어서 batch 테스트의 TRUNCATE 목록이 새 테이블과 충돌하지 않는지 `./gradlew :batch:test` PASS(admin_audit_log는 FK가 없어 추가 불필요할 것)

- [ ] **Step 5: Commit** `feat: 관리자가 회수 후보를 수락·거절하고 연결을 해제하며, 바꾼 내용을 감사 로그(V31)에 남긴다`

---

### Task 4: 검수 화면용 회수 목록 API

**Files:**
- Create: `api/src/main/kotlin/com/alkkuni/api/admin/AdminRecallResponse.kt`
- Modify: `AdminRecallService.kt`, `AdminRecallController.kt`
- Test: `AdminRecallApiTest.kt`

**Interfaces:**
- Consumes: Task 3의 서비스·컨트롤러
- Produces: `GET /api/admin/recalls?status={PENDING_REVIEW|NO_MATCH|LINKED}` (기본 `PENDING_REVIEW`; `LINKED`는 AUTO_MATCHED+CONFIRMED 합침. 프론트 탭과 1:1) → `ApiResponse<AdminRecallListResponse>`, `no-store`
  - `AdminRecallListResponse(items: List<AdminRecallItem>)`
  - `AdminRecallItem(id, productName, manufacturer, reportNo, reason, expiryText, registeredAt, grade, listStatus, matchStatus, matchedAt, linkedProduct: AdminProductRef?, candidates: List<AdminCandidate>)`
  - `AdminProductRef(id, name, manufacturer, reportNo)`
  - `AdminCandidate(id, score: BigDecimal, product: AdminProductRef)` — PENDING만, 유사도 내림차순
  - 정렬: 회수 `registered_at DESC NULLS LAST, id DESC`. 건강기능식품만.
  - 잘못된 status 값은 400 `INVALID_INPUT`(기존 enum 바인딩 처리)
- `AdminRecallFilter` enum(`PENDING_REVIEW`, `NO_MATCH`, `LINKED`)은 api 모듈에 둔다.

조회는 `JdbcTemplate` 두 번(회수+연결 제품 LEFT JOIN, 그 회수들의 PENDING 후보+제품 JOIN)으로 한다. `ponytail: 페이지 없이 전부. 건강기능식품 회수 수십 건 기준, 수백 건이면 페이지`.

- [ ] **Step 1: 실패 테스트**
1. `검수 대기 목록은 PENDING 후보를 유사도 순으로 붙여 준다` — 후보 0.5·0.9 → candidates[0].score 0.9, REJECTED 후보는 안 보임, 헤더 `Cache-Control` no-store
2. `연결됨 목록은 자동·확정 연결을 함께 연결 제품과 준다`
3. `일반 회원은 403이다`
4. `모르는 status는 400이다`

- [ ] **Step 2: 실패 확인** — 404/컴파일 실패
- [ ] **Step 3: 구현**
- [ ] **Step 4: 통과 확인** `./gradlew :api:test --tests '*AdminRecallApiTest*'`
- [ ] **Step 5: Commit** `feat: 관리자 검수 화면용 회수 목록 API(검수 대기·후보 없음·연결됨)를 더한다`

---

### Task 5: 문서와 전체 빌드

**Files:**
- Modify: `docs/PLANNING.md` ("회수 매칭·알림" 흐름의 "낮 api 관리자 검수"에 연결 해제·재연결 방지 한 줄, "관리자 운영 도구" 권한 항목에 세션 30분·IP 제한 보류(2026-12-12) 한 줄)
- Modify: `docs/PROGRESS.md` (4단계 ④ 완료 항목, 배포 뒤 할 일: 운영 DB `UPDATE member SET role = 'ADMIN' WHERE id = ?` 후 재로그인, 프론트 PR, 18건 처리 → 다음 09:00 확인)
- Modify: `core/.../RecallMatchStatus.kt` CONFIRMED 주석 (Task 3에서 안 했으면)

- [ ] **Step 1:** 문서 수정
- [ ] **Step 2:** `./gradlew build` → BUILD SUCCESSFUL, 실패 테스트 0 (결과를 사용자에게 보여 준다)
- [ ] **Step 3: Commit** `docs: 관리자 회수 검수(④)의 연결 해제 규칙·관리자 세션·배포 뒤 할 일을 적는다`

PR(백엔드)은 사용자 승인 뒤 생성. 프론트 `/admin/recalls` 화면은 백엔드 머지 뒤 `alkkuni-frontend`에서 별도 계획·PR로 진행한다(스펙 "프론트" 절).
