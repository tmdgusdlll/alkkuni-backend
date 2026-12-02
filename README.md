# 알꾼이 (alkkuni) — 건강기능식품 성분·함량 비교 서비스

식약처 공공데이터 4.6만 건을 정규화해, 표기가 제각각인 영양제의 성분과 **1일 섭취 기준 함량**을 한 기준으로 비교하는 서비스의 백엔드입니다.

- 서비스: https://kuromi.click (운영 중)
- 프론트엔드: [alkkuni-frontend](https://github.com/tmdgusdlll/alkkuni-frontend)
- 1인 개발·운영 (2026.10 ~)

![Kotlin](https://img.shields.io/badge/Kotlin_2.3-7F52FF?style=flat-square&logo=kotlin&logoColor=white)
![Spring Boot](https://img.shields.io/badge/Spring_Boot_4.1-6DB33F?style=flat-square&logo=springboot&logoColor=white)
![Java](https://img.shields.io/badge/Java_21-ED8B00?style=flat-square&logo=openjdk&logoColor=white)
![PostgreSQL](https://img.shields.io/badge/PostgreSQL_17-4169E1?style=flat-square&logo=postgresql&logoColor=white)
![Flyway](https://img.shields.io/badge/Flyway-CC0200?style=flat-square&logo=flyway&logoColor=white)
![Testcontainers](https://img.shields.io/badge/Testcontainers-291A3F?style=flat-square&logo=testcontainers&logoColor=white)

![AWS](https://img.shields.io/badge/AWS-232F3E?style=flat-square&logo=amazonwebservices&logoColor=white)
![Amazon EC2](https://img.shields.io/badge/EC2-FF9900?style=flat-square&logo=amazonec2&logoColor=white)
![Amazon S3](https://img.shields.io/badge/S3-569A31?style=flat-square&logo=amazons3&logoColor=white)
![CloudFront](https://img.shields.io/badge/CloudFront_+_WAF-8C4FFF?style=flat-square&logo=amazonwebservices&logoColor=white)
![Docker](https://img.shields.io/badge/Docker-2496ED?style=flat-square&logo=docker&logoColor=white)
![Nginx](https://img.shields.io/badge/Nginx-009639?style=flat-square&logo=nginx&logoColor=white)
![GitHub Actions](https://img.shields.io/badge/GitHub_Actions_(OIDC)-2088FF?style=flat-square&logo=githubactions&logoColor=white)

---

## 왜 만들었나

영양제를 고를 때 제품끼리 성분 함량을 비교하기 어렵습니다. 같은 성분이라도 제품마다 표기 방식이 달라서, 숫자를 나란히 놓아도 같은 기준이 아닙니다.

- 제품마다 함량 기준이 다릅니다: 1일 / 1회 / g당
- 단위가 섞여 있습니다: `㎎`, `μg`, `ug`, `IU`
- 같은 성분도 이름이 다릅니다: `셀렌(%)`, `14) 셀레늄`, `[비타민 C]` — 성분명만 4,018종
- 공공데이터에 4.6만 개 제품이 있지만, 함량은 `아연 표시량(8.5mg/2,400mg)의 80~150%` 같은 자유 형식 문자열입니다

알꾼이는 원본을 보존한 채 이 문자열을 성분·수치·단위·1일 함량으로 정규화하고, 같은 기준으로 정렬·비교할 수 있게 합니다.

## 핵심 기능

| 영역 | 기능 | 상태 |
| --- | --- | --- |
| 수집 | 식약처 제품(I0030)·회수(I0490)·생산실적(I0310) 매일/매달 수집 | 운영 중 |
| 정규화 | 비정형 함량 문자열 → 성분·수치·단위·1일 함량, 성분명 사전 | 운영 중 |
| 검색 | 제품명·제조사 부분 일치 + 오타 허용, 성분 검색, 판매 추정 제품 우선 | 운영 중 |
| 비교·상세 | 성분별 함량순 탐색, 2~3개 제품 비교, 제품 상세·회수 이력 | 운영 중 |
| 로그인·서랍 | 카카오·네이버·구글 로그인, 관심 제품 담기 | 진행 예정 |
| 회수 알림 | 서랍에 담은 제품이 회수되면 이메일 | 진행 예정 |

## 아키텍처

```mermaid
flowchart LR
    U[사용자] --> R53[Route 53] --> CF[CloudFront + WAF]
    CF -->|80, CloudFront IP만 허용| NG

    subgraph EC2["EC2 t4g.small (2GB)"]
        NG[Nginx] -->|/api| API[api<br/>Spring Boot]
        NG -->|/| WEB[web<br/>Next.js]
        WEB --> API
        API --> DB[(PostgreSQL 17)]
        CRON[cron] -.->|필요할 때만 실행| BATCH[batch]
        BATCH --> DB
    end

    BATCH -->|원본 저장| S3RAW[(S3 원본)]
    BATCH <-->|공공 API| MFDS[식약처]
    CRON -.->|pg_dump 매일| S3BAK[(S3 백업)]
    GH[GitHub Actions] -->|OIDC, ECR push, SSM| EC2
```

- **월 AWS 비용 5만원 이하** ([ADR-004](docs/adr/004-single-ec2-with-db.md)): EC2 한 대에 Nginx·Next.js·API·PostgreSQL을 함께 둡니다. RDS 대신 매일 `pg_dump` → S3 백업(30일 보관)
- **직접 접속 차단**: 보안 그룹은 80번을 CloudFront prefix list에만 엽니다. SSH 없이 SSM으로만 접속
- **배치는 상주하지 않음** ([ADR-009](docs/adr/009-batch-multi-module-on-demand-container.md)): cron이 컨테이너를 띄우고, 작업이 끝나면 사라집니다. advisory lock으로 중복 실행 방지
- **배포**: GitHub Actions(OIDC, 장기 키 없음) → ECR → SSM으로 교체 → 헬스체크 실패 시 직전 버전으로 자동 롤백

## 주요 기술 결정

결정마다 측정 기준을 먼저 정하고, 로컬에서 고른 것은 운영에서 다시 쟀습니다.

| 결정 | 근거·결과 |
| --- | --- |
| 함량 파싱은 **규칙 → LLM → 사람 검수** 순서 | 규칙이 대부분을 처리해 비용·재현성 확보. 1일 함량 계산률 98.8%, 성분 사전 연결률 98.6% |
| 수집 원본은 S3, 정규화 결과는 DB로 분리 ([ADR-002](docs/adr/002-raw-s3-normalized-db.md)) | 원문 해시 + 파서 버전 저장 → 규칙을 바꾸면 재적재만으로 4.6만 건 재판정 |
| 검색은 Elasticsearch 없이 **PostgreSQL pg_trgm** ([ADR-003](docs/adr/003-search-postgresql-pg-trgm.md)) | 추가 인프라 없이 부분 일치 + 오타 허용. GIN 인덱스로 운영 이름 조건 107ms → 3.7ms. 오히려 느려진 성분 인덱스는 넣지 않음 |
| 판매 추정은 **기준 미달이라 필터로 공개하지 않음** ([ADR-013](docs/adr/013-sales-estimate-for-ordering.md)) | 정답 표본 100개, 미리 정한 기준 정밀도 90% vs 측정 84% → 정렬에만 사용 |
| 회수 매칭은 이름이 아니라 **신고번호 완전 일치** | 실데이터에서 동명 다른 제품 반례 확인. 틀린 회수 표시는 표시가 없는 것보다 나쁨 |
| 덜 받은 회수 목록은 **삭제 처리만 건너뜀** | `total_count` 불일치·절반 이상 빠짐이면 실패로 종료. 잘못된 회수 해제·알림 방지 |

운영 중 해결한 문제:

- **운영에서만 느린 검색**: 실행마다 붙는 PostgreSQL JIT 컴파일이 원인 → api 연결만 JIT 끔, 응답 약 25% 단축
- **ANALYZE 11분**: 긴 한글 문자열 정렬(glibc collation)이 원인 → 쓰지 않는 열의 통계 제외, 31.8초
- **GPTBot 사흘 약 26만 건**: robots.txt 차단, WAF 속도 제한을 1주 모니터링 후 차단 전환

자세한 과정은 [포트폴리오(Notion)](https://app.notion.com/p/411b42bce2db815094b7c27c24bc4c4f)의 기술 스토리·트러블슈팅에 있습니다. 전체 설계 결정은 [`docs/adr/`](docs/adr/)에 있습니다 (ADR 001~013).

## 프로젝트 구조

```
alkkuni-backend
├── core    엔티티·리포지토리, 함량/섭취방법 파서, 성분 정규화 (웹 계층을 모름)
├── api     REST API (검색·탐색·비교·상세·통계), Flyway 마이그레이션
├── batch   공공 API 수집 작업 (alkkuni.job=... 으로 한 번 실행 후 종료)
├── deploy  운영 배포·배치 실행·백업 스크립트, Nginx 설정
└── docs    기획(PLANNING), 진행 기록(PROGRESS), ERD, 성분·브랜드 사전
```

- 메인 클래스만 `com.alkkuni`에 두고, 모듈은 `com.alkkuni.core` / `.api` / `.batch`
- Entity → DTO 변환은 `api` 모듈의 확장 함수로 (`core`는 DTO를 모름)

### 진행 상황

- [x] 공공데이터 수집 파이프라인 (초기 적재 · 일일 증분 · 회수 · 생산실적)
- [x] 함량 파싱·성분 정규화, 검색·탐색·비교·상세 API
- [x] 운영 배포 (CloudFront·WAF, OIDC CI/CD, 자동 롤백, 매일 DB 백업)
- [ ] 부하 테스트 · 백업 복구 훈련
- [ ] 소셜 로그인 (카카오·네이버·구글) + 내 서랍
- [ ] 회수 알림 (Outbox + SES)
- [ ] 모니터링 (Prometheus · Grafana · Loki)

진행 기록은 [`docs/PROGRESS.md`](docs/PROGRESS.md)에 있습니다.

## 로컬 실행

필요: JDK 21, Docker

```bash
cp .env.example .env              # DB 접속 정보 (수집하려면 FOODSAFETY_API_KEY 입력)
docker compose up -d db           # 로컬 PostgreSQL
./gradlew :api:bootRun            # API (localhost:8080), 기동 시 Flyway 마이그레이션 적용
```

데이터 수집 (API를 한 번 띄워 스키마를 만든 뒤):

```bash
./gradlew :batch:bootRun --args='--alkkuni.job=initial-load'   # 전체 제품 초기 적재
./gradlew :batch:bootRun --args='--alkkuni.job=recall'         # 회수 목록
```

테스트·빌드 (Testcontainers 사용, Docker 필요):

```bash
./gradlew build
```

## 문서

- [포트폴리오 (Notion)](https://app.notion.com/p/411b42bce2db815094b7c27c24bc4c4f) — 기술 스토리, 트러블슈팅, 운영 지표
- [`docs/adr/`](docs/adr/) — 설계 결정 기록 (ADR)
- [`docs/PLANNING.md`](docs/PLANNING.md) — 기획, 데이터 설계, 배포·보안 운영
- [`docs/PROGRESS.md`](docs/PROGRESS.md) — 단계별 진행 상황과 작업 로그
- [`docs/erd.sql`](docs/erd.sql) — 테이블 구조
