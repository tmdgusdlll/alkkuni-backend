# ADR (Architecture Decision Records)

설계 결정과 그 이유를 남긴다. 결정이 바뀌면 파일을 지우지 않고 "갱신" 날짜와 바뀐 내용을 적는다.

| 번호 | 결정 | 상태 |
| --- | --- | --- |
| [001](001-kotlin-spring-mvc-jpa.md) | Kotlin 100% (Spring MVC + JPA) | 채택 |
| [002](002-raw-s3-normalized-db.md) | 원본은 S3에 보존, 정규화 결과는 DB에 분리 | 채택 |
| [003](003-search-postgresql-pg-trgm.md) | 검색은 PostgreSQL(pg_trgm)로 시작 | 채택 |
| [004](004-single-ec2-with-db.md) | EC2 한 대에 DB까지 | 채택 |
| [005](005-nextjs-separate-repo-same-ec2.md) | Next.js는 별도 레포, 같은 EC2에 배포 | 채택 |
| [006](006-social-login-providers.md) | 소셜 로그인: 카카오·네이버·구글, 애플 보류 | 채택 (PR #80, 2026-12-06 운영) |
| [007](007-outbox-for-recall-alerts.md) | 회수 알림에 Outbox 패턴 (2026-12-09 수정: 발송 batch가 대상을 다시 계산) | 채택 (PR #91·#92·#94, 2026-12-12 운영) |
| [008](008-affiliate-links.md) | 제휴 링크: 서버가 내려주는 링크와 혼합 링크 | 채택 |
| [009](009-batch-multi-module-on-demand-container.md) | 배치: 멀티 모듈 + 필요할 때만 뜨는 컨테이너 | 채택 |
| [010](010-api-response-wrapper.md) | API 응답 형식: 공통 래퍼 `ApiResponse` | 채택 |
| [011](011-session-spring-session-jdbc.md) | 로그인 상태 유지: 세션 + `spring-session-jdbc` | 채택 (PR #80, 2026-12-06 운영) |
| [012](012-cache-order.md) | 캐시 순서: 브라우저 → CloudFront → Redis | 채택 |
| [013](013-sales-estimate-for-ordering.md) | 판매 여부는 생산실적으로 추정하고 순서에만 쓴다 | 채택 |
| [014](014-cloudfront-origin-verify.md) | 원본 보호: CloudFront 비밀 헤더를 Nginx가 확인 | 채택 |

새 ADR은 다음 번호로 이 폴더에 먼저 쓴다. 형식: 상태·날짜 / 맥락 / 결정 / 검토한 대안 / 결과 / 재검토 조건.
