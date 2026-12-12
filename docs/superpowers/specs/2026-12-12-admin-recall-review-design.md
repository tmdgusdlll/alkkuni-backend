# 관리자 회수 검수 (4단계 PR ④) 설계

작성 2026-12-12. PLANNING.md "회수 매칭·알림"·"관리자 운영 도구"의 ④ 부분을 구현 단위로 푼다.

## 왜

- 운영에 검수 대기 회수 18건이 있다. 이름 유사도 후보만 있고 사람이 확정해야 알림 대상이 된다.
- SQL로 손으로 확정하면 누가·언제·무엇을 바꿨는지 남지 않아, 감사 로그가 있는 API로 처리하기로 했다(2026-12-12 사용자 결정).
- 사용자는 운영자 본인 한 명, 집 아이패드 가로(약 1180px)에서 쓴다.

## 목표

1. 회수 후보 수락·거절 API
2. 회수 연결 해제 API (잘못 연결된 회수를 되돌림)
3. `/api/admin/**`은 `ADMIN`만 (URL 규칙 + 서비스 `@PreAuthorize`)
4. 감사 로그 `admin_audit_log` (변경과 같은 트랜잭션, 추가만)
5. 관리자 세션 단축 (30분 무활동, 로그인 유지 없음)
6. 프론트 최소 화면 `/admin/recalls` (프론트 레포 별도 PR)

## 하지 않는 것

- 파싱 검수, 수집 현황·수동 실행, 이미지·구매 링크 등록 (5~6주차 관리자 운영 도구)
- 관리자 지정 API·허용 목록 설정. 운영자 한 명이라 운영 DB에서 SQL 한 번으로 `role = 'ADMIN'`
- 이미 보낸 메일 취소. 연결 해제는 아직 안 보낸 알림만 막는다
- 관리자 화면의 레이아웃·내비게이션 틀. 5~6주차에 화면이 늘 때 만든다

## 실패로 보는 것

- 관리자가 아닌 회원이 검수 API를 부를 수 있다
- 감사 로그 없이 회수 연결이 바뀐다 (기록 실패 시 변경도 롤백되어야 한다)
- 연결 해제한 회수가 다음 날 새벽 매칭에서 같은 제품에 다시 자동 연결된다

## 접근 방식

| 안 | 내용 | 판단 |
|---|---|---|
| A. API + 최소 화면 (채택) | 백엔드 API 4개, 프론트 `/admin/recalls` 한 화면 | 후보의 제품명·제조사·유사도를 나란히 봐야 해서 화면이 필요. 5~6주차 화면이 이 위에 붙는다 |
| B. API만, curl로 검수 | 프론트 작업 없음 | 18건을 터미널로 비교하기 어렵다 |
| C. 관리자 운영 도구 전체 | 파싱 검수·수집 현황까지 | 18건 처리가 늦어진다. 범위가 5~6주차 계획과 겹친다 |

## 현재 상태 (코드 확인)

- `Member.role`(`USER`/`ADMIN`)과 로그인 시 `ROLE_{role}` 권한 부여가 이미 있다(`MemberOAuth2UserService`). `/api/me`가 `role`을 준다.
- `recall.match_status`: `AUTO_MATCHED` / `PENDING_REVIEW` / `NO_MATCH` / `CONFIRMED`(아직 쓰는 곳 없음).
- `recall_match_candidate.status`: `PENDING` / `ACCEPTED` / `REJECTED`, `(recall_id, product_id)` 유니크.
- 새벽 매칭(`RecallMatcher`)은 `match_status`가 NULL·`PENDING_REVIEW`·`NO_MATCH`인 회수만 다시 본다. 신고번호가 같은 제품이 있으면 자동 연결한다. 후보 쿼리는 `REJECTED` 짝을 뺀다.
- 발송(`RecallNotifier`)은 `recall.product_id`로 서랍과 잇고 `matched_at` 전에 담긴 서랍에만 보낸다. 보내기 전에 조건을 다시 계산해 빠진 `PENDING` 알림을 지운다.

## 상태 전이

| 동작 | 대상 조건 | recall | 후보 |
|---|---|---|---|
| 수락 | 후보 `PENDING`, 회수 `PENDING_REVIEW` | `product_id`=후보 제품, `CONFIRMED`, `matched_at`=지금 | 이 후보 `ACCEPTED`, 같은 회수의 다른 `PENDING` 후보는 지움 (자동 연결 때와 같은 방식) |
| 거절 | 후보 `PENDING`, 회수 `PENDING_REVIEW` | 남은 `PENDING` 후보가 없으면 `NO_MATCH` | 이 후보 `REJECTED` |
| 연결 해제 | 회수 `AUTO_MATCHED`·`CONFIRMED` | `product_id`·`matched_at` NULL, 남은 `PENDING` 후보가 있으면 `PENDING_REVIEW` 없으면 `NO_MATCH` | (회수, 연결됐던 제품) 짝을 `REJECTED`로 (있으면 갱신, 없으면 추가) |

조건이 안 맞으면 409(이미 처리됨)로 거절한다. 화면이 오래 열려 있다가 누른 경우다.

세 동작 모두 회수 행을 `SELECT ... FOR UPDATE`로 잠그고 조건을 본다. 새벽 매칭 batch(한 트랜잭션)와 겹쳐도 한쪽이 끝난 뒤 다른 쪽이 최신 상태로 판단한다(제 판단: `recall`에 버전 칼럼이 없어 비관적 잠금이 가장 작은 변경).

### 매칭 batch 변경 (재연결 방지)

`RecallMatcher`의 신고번호 자동 연결이 `REJECTED` 짝을 건너뛰게 한다. 연결 해제한 회수는 다음 새벽에 다시 후보를 받는다(거절된 짝 제외).

### 알림에 미치는 영향

- 수락: 다음 09:00 `notify-recalls`가 대상에 넣는다. `matched_at`이 수락 시각이라, 그 전에 서랍에 담은 회원에게 간다.
- 연결 해제: `product_id`가 사라져 대상 계산에서 빠지고, 남아 있던 `PENDING` 알림은 발송 직전 정리에서 지워진다. 이미 `SENT`인 건 그대로다.
- 제품 상세의 회수 이력도 `product_id` 기준이라 즉시 바뀐다.

## API

모두 `/api/admin` 아래. 쓰기는 기존처럼 CSRF 헤더(`X-XSRF-TOKEN`) 필요. 응답은 `ApiResponse`, `Cache-Control: no-store`.

- `GET /api/admin/recalls?status=PENDING_REVIEW` — 상태별 회수 목록. `status`는 `PENDING_REVIEW`(기본)·`NO_MATCH`·`LINKED`(자동+확정, 프론트 탭과 1:1). 건강기능식품 회수만.
  - 회수: id, 제품명, 업체명, 신고번호, 사유, 소비기한 원문, 등록일, 목록 상태(LISTED/DELISTED), 매칭 상태, 연결 제품(id·이름·제조사·신고번호, 있으면), 연결 시각
  - 후보(`PENDING`만): 후보 id, 유사도, 제품 id·이름·제조사·신고번호
  - 18~수십 건이라 페이지 없이 전부 준다 (`ponytail:` 주석으로 한계 표시)
- `POST /api/admin/recall-candidates/{id}/accept` → 204
- `POST /api/admin/recall-candidates/{id}/reject` → 204
- `POST /api/admin/recalls/{id}/unlink` → 204

## 권한

- `SecurityConfig`: `/api/admin/**` → `hasRole("ADMIN")`. 비로그인 401, 일반 회원 403 (기존 핸들러 그대로).
- `@EnableMethodSecurity` 켜고 관리자 서비스 클래스에 `@PreAuthorize("hasRole('ADMIN')")`.
- 권한은 로그인 때 세션에 들어간다. SQL로 `ADMIN`을 준 뒤에는 다시 로그인해야 반영된다(운영 절차에 적는다).

## 감사 로그

`V31__admin_audit_log.sql`

```sql
CREATE TABLE admin_audit_log (
    id          BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    member_id   BIGINT      NOT NULL,  -- 관리자. FK를 두지 않는다: 탈퇴해도 기록은 남아야 한다
    action      VARCHAR(50) NOT NULL,  -- RECALL_CANDIDATE_ACCEPT / RECALL_CANDIDATE_REJECT / RECALL_UNLINK
    target_type VARCHAR(50) NOT NULL,  -- RECALL
    target_id   BIGINT      NOT NULL,  -- recall.id (후보 동작도 회수 기준으로 모아 본다)
    before      JSONB,                 -- 바뀐 칼럼만: product_id, match_status, matched_at, 후보 id·status
    after       JSONB,
    created_at  TIMESTAMP   NOT NULL
);
CREATE INDEX idx_admin_audit_log_target ON admin_audit_log (target_type, target_id);
```

- 엔티티 없이 api의 `AdminAuditLogger`가 `JdbcTemplate` INSERT 하나로 쓴다. 쓰기 경로가 INSERT뿐이라 추가만 하는 성질이 구조로 보장되고, Hibernate JSON 매핑·Jackson 3 조합을 확인할 필요가 없다(batch `notification`과 같은 방식).
- 기록은 변경과 같은 `@Transactional` 안에서 한다. 기록이 실패하면 변경도 롤백된다.
- 조회 API는 이번에 두지 않는다(확인은 SQL). 5~6주차 화면에서.

## 관리자 세션

- `LoginSessionPolicy.applyOnLogin`이 인증 객체의 권한을 받아, `ROLE_ADMIN`이면 무활동 30분, 로그인 유지 선택은 무시, 최대 수명은 기존 1일 그대로.
- 테스트: `LoginSessionPolicyTest`에 관리자 케이스 추가.

## 프론트 (`alkkuni-frontend`, 별도 PR)

- `app/admin/recalls/page.tsx` 한 화면. `/api/me`의 `role`이 `ADMIN`이 아니면 메인으로 보낸다(실제 보호는 API).
- 탭: 검수 대기 / 후보 없음 / 연결됨(자동·확정).
- 검수 대기 카드: 왼쪽에 회수(제품명·업체명·신고번호·사유·소비기한), 오른쪽에 후보 목록(제품명·제조사·신고번호·유사도, 수락·거절 버튼).
- 연결됨 카드: 회수와 연결 제품, "연결 해제" 버튼. 해제는 확인 창을 띄운다("이미 보낸 메일은 취소되지 않습니다").
- 아이패드 가로 1180px 기준. 검색 엔진에 안 잡히게 `robots` noindex.

## 배포·운영 순서

1. 백엔드 PR 머지·배포 (V31 적용)
2. 운영 DB에서 본인 회원 `role = 'ADMIN'` (SQL 한 줄), 다시 로그인
3. 프론트 PR 머지·배포
4. 검수 대기 18건 처리 → 다음 09:00 발송 확인

## Nginx `/admin` IP 제한: 이번에 넣지 않음 (2026-12-12 사용자 결정)

- 실제 보호는 API의 `ADMIN` 확인(401·403)과 소셜 제공자 2단계 인증이다. IP 제한은 PLANNING.md에서도 보조다.
- 가정용 IP는 바뀔 수 있어 운영자가 잠길 위험이 있다.
- 지금 관리자 기능은 회수 연결뿐이고 세션 30분·감사 로그로 보완한다. 수집 실행·데이터 수정이 생기는 5~6주차에 다시 본다.

## 구현자 재량

- 목록 조회 쿼리 방식(JPQL·JDBC), 응답 DTO 이름, 테스트 데이터 구성.
- 감사 로그 JSON 직렬화 방법(Map → JSONB).
