# PROGRESS.md

알꾼이 백엔드의 진행 상황이다. **작업 PR 안에서 갱신하고, 머지되면 확정된다.** 머지 후 문서만 고치는 변경을 만들지 않는다.

- PR을 올리기 전: 작업 커밋에 결정 이유, 다음 할 일 정리 등 이미 아는 내용을 넣는다.
- PR을 올린 뒤 머지 전: PR 번호는 PR 생성 후 첫 커밋(보통 `/code-review` 반영 커밋)에 함께 넣는다. 반영할 게 없을 때만 번호 커밋을 따로 한다.
- CI 결과는 적지 않는다. `build`가 필수 체크라 머지됐다는 것 자체가 통과를 뜻한다. 실패를 고친 경우처럼 남길 이야기가 있을 때만 적는다.


- 지금 상태: 이번 주차 목차. 체크 안 된 첫 항목이 다음 작업이다. 해당 PR에서 체크한다.
- 다음 할 일: 항목별로 정할 것과 검증 기준. 끝난 항목은 지우고 "완료"에 날짜와 함께 옮긴다.
- 작업 로그: 결정과 그 이유. 최근 날짜가 위에 온다.

## 지금 상태

### 작업 순서 (2026-11-04 정함) — 단계별 메인 레인 ‖ 병렬 레인

체크 안 된 첫 항목이 다음 작업이다. 병렬 레인은 코드가 겹치지 않아 동시에 진행할 수 있다.

**사이트 공개 뒤 순서 (2026-11-18 정함, 2026-11-20 검색 표시 추가, 2026-11-21 구매 링크 1차를 앞으로, 작업 로그)**: 메인 통계·소식 API → 제품 이미지·구매 링크 1차(쿠팡 수동 링크로 파트너스 API 승인 기준 누적 15만 원을 빨리 채우려고 먼저) → 검색 결과 표시·노출 순서(아래 항목) → 백업·복구 훈련(5단계에서 당김) → 인증(3단계) → 계측 → 검색 목록 쿼리 개선. 아래 단계 목록과 순서가 다르면 이 줄을 따른다. 검색 화면 개선 후보(상세 "비슷한 제품"·공식 데이터 배지·인기 검색어)는 회수 알림(4단계) 뒤로 미룬다. 하나씩 끼워 넣으면 핵심 기능(로그인 → 서랍 → 회수 알림)이 밀려서다. 건강고민으로 찾기는 프론트만이라 검색 결과 카드 표시 때 같이 한다(2026-11-23).

- [ ] **1단계: 정규화 마무리** ‖ 기본 배포
  - [x] 섭취방법 파싱, 분모 확인 (PR #15)
  - [x] 1일 함량, 단위 통일, 섭취방법으로 원료 판정 (PR #16)
  - [x] 성분 사전: 동의어·성분명 정리, `ingredient_id` 연결, IU 성분별 환산 (PR #18)
  - [x] 화면·필터·정렬 결정을 PLANNING.md "검색·목록·비교 화면"에 기록 (PR #19에 포함)
  - [ ] ‖ 배포 준비(직접): ~~도메인 확보~~(`kuromi.click`), ~~SES 프로덕션 액세스 요청~~(2026-11-08 승인), 개인정보처리방침·약관 초안 (`docs/guide/deploy-prep.md`, 로컬 전용)
  - [x] ‖ 기본 배포: Dockerfile, 운영 compose, `ci-cd.yml` 배포 job, EC2에서 `/actuator/health` UP, 메모리 실측 (PR #37~#42, 2026-11-18)
- [ ] **2단계: 공개 API** ‖ 배포 계속(CloudFront, 도메인 연결)
  - [x] **먼저**: 사이트 공개(2026-11-18 당김, 작업 로그, `https://kuromi.click` 2026-11-18 공개, 검색 색인은 차단). 실제로 쓰면서 버그를 고치려고 메인 통계·소식 API보다 먼저 한다
    - [x] 백엔드: 프로젝트 이름 고정(`name: alkkuni`, 네트워크 `alkkuni_default` 유지), web 분리 배포 문서 (PR #44, 2026-11-18)
    - [x] 프론트: Dockerfile(standalone)·web 전용 compose·`deploy-web.sh`·CI(ECR `alkkuni-web` push → SSM), 검색 색인 차단(페이지 `noindex`) (프론트 PR #12, 2026-11-18 첫 배포 성공, EC2에서 화면·noindex 확인, web 51MiB)
      - [x] 백엔드 재배포 뒤 web 유지 (PR #45 배포, 2026-11-18)
      - [x] 남은 확인: batch 실행 중 `docker stats`(2026-11-25 KST 00:28, `run-job.sh incremental` 수동 실행, 10초 간격): api 404MiB·db 198MiB·web 55MiB·nginx 5MiB·batch 150MiB(약 1분이라 1회만 잡힘), 남은 메모리 최소 561MiB, swap 10MiB. 11-16 첫 적재(web 없음) 최소 337MiB보다 여유. 첫 적재 batch 피크 381MiB를 더해도 300MiB 이상 남는다
    - [x] CloudFront + Route 53: Nginx 실제 IP 복원·`limit_req`(PLANNING.md "보안 운영" 1겹), 보안 그룹 80은 CloudFront prefix list만 (PR #45 + 콘솔, 2026-11-18, 운영 확인은 작업 로그)
      - [x] WAF 속도 제한 모니터 → 차단 전환(2026-11-25): 11-18~11-24 규칙 `AWS-RateBasedRule-IP-1000-CreatedByCloudFront`(지표 전송 켜짐)의 CloudWatch `CountedRequests`가 한 번도 없음 = 걸린 요청 0건. 11-19~11-21 GPTBot이 `/explore?` 조합 URL을 몰아 부른 때(인증된 봇 99%, 사흘 약 26만 건, 11-20 하루 약 13만 건, 프론트 robots.txt로 막음 2026-11-21)도 닿지 않았다. WAF 규칙 편집에서 Block으로 바꿈. 무료 요금제 규칙 편집에 사용자 지정 응답이 없어 403(검색 엔진 공개 뒤 수집기가 걸리면 다시 본다). CloudFront 사용량(최근 30일, 11-25 확인): 요청 264,512건·전송 11.99GB, 거의 전부 11-19~11-21 GPTBot. 요청당 약 45KB
      - [x] nginx 1.29 → 1.30(2026-11-29, `fix/nginx-1.30`): 1.29는 legacy라 nginx2root(CVE-2026-123007 등, 1.30.7/1.30.8에서 고침) 패치가 없다. 우리는 HTTP/1.1 `listen 80`만 써 핵심 HTTP/2·3 버그엔 해당 없고 `resolver`(CVE-2026-123634)만 걸린다. 태그는 `1.30.8-alpine`으로 고정(마이너 태그는 롤백이 nginx를 되돌리지 못하고 배포마다 Docker Hub를 타서, PR #64 /code-review). 다음 패치도 이 줄을 PR로 올린다
      - [x] (직접, EC2) SCTP 모듈 차단(2026-11-29): `/etc/modprobe.d/disable-sctp.conf`에 `install sctp /bin/false`(nginx 취약점과 엮인 커널 SCTP use-after-free 우회책, 우리는 SCTP를 쓰지 않음). 커널 패치 여부와 상관없이 둔다
      - [x] (직접, EC2) AL2023 릴리스 업그레이드(2026-11-29): `dnf upgrade --releasever=2023.12.20261127` 후 재부팅. 커널 패키지 이름이 `kernel6.18`이라 `dnf update kernel`로는 안 바뀐다. 재부팅 뒤 컨테이너 모두 Up, 사이트·API 200
      - [ ] ACM 자동 갱신 확인: 만료 2026-12-27. 인증 CNAME이 Route 53에 남아 있고 ACM 갱신 자격이 "적격"인지
  - [x] `ApiResponse`·`@RestControllerAdvice` (PR #17)
  - [x] 수집 칼럼 추가(제형, 신고일, 기능성 원료, 기능성 원문, 주의사항) + 재적재 (PR #19)
  - [x] 검색 API(정렬만, V9 trigram 인덱스)
  - [x] 제품 비교 API(같은 성분 여러 행은 합치지 않음) (PR #21)
  - [x] 제품 상세 API(회수 이력은 신고번호 일치만) (PR #22)
  - [x] 성분별 제품 목록 API(JDSL, 성분 AND·제외·제형·함량 범위, 주 단위 정렬) + 성분 목록 API (PR #23)
  - [x] 1일 기준값: 기준값·상한 V11·상한 2배 초과 판정(PR #24), "기준 충족" 필터(PR #25), 응답의 기준 대비 %·충족·상한 초과 경고와 기능성 원료 상한 V12
  - [x] **다음**: ~~브랜드 사전(V13, 연결만)~~ → ~~응답 `brand`·검색 별칭·목록 브랜드 필터·브랜드 목록 API~~ → ~~수출용 제품 표시·정렬·필터(V14)~~ → ~~기능성 카테고리(판정·V15·`link-categories` → 목록 `category=` 필터·카테고리 목록 API·응답 `categories`)~~. 순서는 2026-11-08에 바꿨다(작업 로그). 수출용은 2026-11-13에 끼워 넣었다
  - [ ] ~~메인 인기 성분 비교(고정 목록)~~(백엔드 작업 없음: 프론트가 기존 성분별 목록 API로 고정 6개를 띄움, 2026-11-12 PLANNING.md "메인 인기 성분"), 제품 이미지 1차(V19 `product.image_url` 컬럼·응답 `imageUrl`, NULL이면 프론트가 제형 아이콘, 인기 제품 몇 개만 SQL로 넣음. 등록·수정 API는 4단계 관리자로 미룸, 2026-11-16), 구매 링크 1차(ADR-008. `ShoppingLink` 테이블·응답 링크·대가성 문구, 인기 제품 링크만 SQL로 넣음. 등록·수정 API는 4단계 관리자로 미룸, 2026-11-16). PLANNING.md MVP 표에 있는데 작업 순서에서 빠져 있었다(2026-11-07)
    - [x] 백엔드(2026-11-21): V19 `product.image_url`·`shopping_link`(쇼핑몰·상세/검색·URL·확인 시각, https만), 검색·목록·비교·상세 응답 `imageUrl`, 상세 응답 `purchaseLink`(대표 하나: 상세 링크 먼저, 같으면 최근 확인). 링크는 쿠팡 URL을 그대로 내린다(클릭 로그가 필요해지면 URL 값만 `/api/links/{id}` 리다이렉트로 바꾼다)
    - [x] 프론트: 구매 버튼·대가성 문구(쿠팡 파트너스 고지)·이미지(없으면 제형 아이콘) (프론트 PR #18, 2026-11-23)
    - [x] 구매 링크를 네이버 쇼핑 커넥트로 바꿈(2026-11-25, V25, ADR-009, 프론트 `feat/naver-shopping-connect`)
    - [x] (직접) 프론트 네이버 버튼 배포 뒤 상위 제품 네이버 링크·사진 SQL로 넣기(2026-11-28, 프론트 #22·#23 뒤 SSM). 대상 CSV `data/naver/naver-link-targets.csv`(Git 밖, 100개): 링크·사진 19개, 보류 6개(링크는 찾았지만 함량 미확인, 39·56·73·76·89·91번), 미연결 75개(쇼핑 커넥트에 같은 제품 없음 68, 제조사 다름·애매함 7). 메인 카드 상위 3개(16개, `data/naver/main-card-targets.csv`)는 이미 있는 1개 말고 모두 쇼핑 커넥트에 없었다(OEM 신고명·약국 판매용·브랜드몰 전용 등, 2026-11-29)
    - [x] 메인 카드를 구매 링크 있는 제품 먼저로(2026-11-29, 작업 로그)
  - [x] 메인 통계 API(`GET /api/stats`: 제품 수·성분 수·기준일, PR #47)와 소식 목록 API(`GET /api/news`: 건강기능식품 회수부터, 등록일·등급 V18) (2026-11-20). 프론트 메인이 기다리는 것. PLANNING.md "메인 통계·소식 API"
    - [x] 배포 다음 날: `SELECT count(*) FROM recall WHERE list_status='LISTED' AND registered_at IS NULL` = 0 (2026-11-21 확인)
    - [ ] 프론트: 메인 소식 4건·`/news`(위 확인 뒤, 프론트 `feat/news`)
  - [ ] (배포 뒤, 직접) 파서 VERSION 4(단위 뒤 괄호 IU) 운영 재판정: `run-job.sh initial-load` 한 번, 그 뒤 운영 12398 상세에 비타민 D 125μg·메인 비타민 D 카드 확인(작업 로그 2026-11-29)
  - [ ] 프로바이오틱스 `100,000,000 CFU(1억)/6g`(단위 뒤 괄호 억, 로컬 약 50개)를 규칙으로 읽기. VERSION 4부터 검수로 간다
  - [ ] **검색 결과 표시·노출 순서**(2026-11-20, PLANNING.md "검색 결과 표시·노출 순서")
    - [x] (직접) 식품안전나라 C005 바코드연계제품정보 활용신청(2026-11-21, I2570 유통바코드도 같이)
    - [x] 정답 표본 100개(2026-11-21, 로컬 `data/sale-sample/`, git 제외). 그룹 브랜드 40·브랜드 없음 30·10년 넘은 제품 30, 판정은 사용자가 브라우저 AI로. 판매 확인 37 / 미확인 63. 라벨은 확인·미확인 두 가지로 정함(PLANNING 4)
    - [ ] (선택) 미확인 10개 직접 재확인해 정답지 놓침 비율 보기(#2, #13, #23, #35, #41, #46, #57, #63, #77, #89)
    - [x] 표본에 1차 신호 수집·측정 → 규칙 확정(2026-11-21): 최신 연도 생산실적(I0310) > 0 이고 국내용이면 "판매 추정", 정밀도 84%(처음 87%, 표본 #92 누락을 고침, PLANNING 4)·재현율 73%. C005·I2570·생산종료 여부는 쓰지 않음. 측정 전 기준(정밀도 90%)에 못 미쳐 필터 토글은 보류, 메인 카드·검색 관련도순에만 사용. PLANNING 4, 로컬 `data/sale-sample/signals.csv`
    - [x] 판매 추정 저장·수집(2026-11-21): V20 `product.production_year`·`production_qty`, `alkkuni.job=production`(I0310 연도 전체 47회, 작년 없으면 재작년, 덜 찬 연도는 넘어가지 않음). 로컬 판매 추정 12,172개. PLANNING 4
      - [x] (배포 뒤, 직접) `run-job.sh production` 한 번 돌리고 EC2 root crontab에 매달 1일 KST 09:00 줄 추가(2026-11-21). 운영 첫 실행: 2025년 46,271행, 제품에 붙음 40,942, 판매 추정 12,165
      - [x] 2026-12-01 두 번째 실행에서 2025년 값이 바뀌었는지 본다: 46,271행 그대로, 바뀐 제품 0·비움 0이라 같은 해 정정은 없었다. 판매 추정 12,165 → 12,064는 데이터가 아니라 세는 기준이 바뀐 것(11-23 섭취방법 빈 값 제외, 당시 101개)
    - [x] 검색 관련도순(정확 일치 → 국내 → 브랜드 → 검색어 포함 → 오타 허용 → 성분 → 판매 추정 → 유사도, 성분 이름 검색은 정확 일치 제외), 메인 카드용 `explore?onSale=true`, 전후 상위 20개 비교(2026-11-22, PLANNING 3). 목록 "판매 추정 제품만" 필터는 2차 측정 뒤
    - [x] 판매 추정·유사도가 같으면 브랜드 연결 제품 먼저(2026-11-22, PLANNING 3). 로컬 "비타민D" 상위 10개가 모두 브랜드 연결 판매 추정 제품
    - [x] 밀크씨슬·오메가3 검색어를 성분 별칭으로(2026-11-24, V23: 밀크씨슬·밀크시슬 → 실리마린, 오메가3·오메가-3 → EPA와 DHA의 합). 로컬 국내용 상위 20개 판매 추정 밀크씨슬 7→20, 오메가3 11→20. 작업 로그 2026-11-24
      - [x] (배포 뒤, 직접) `run-job.sh link-ingredients` 한 번(2026-11-24, PR #60 배포 뒤): 바뀐 행 3건. 실행 전 운영 원문도 로컬과 같았다(밀크씨슬 130mg 2·210mg 1, 오메가3·오메가-3 0)
      - [x] 운영 검색 확인(2026-11-24, 국내용): 밀크씨슬 → 실리마린 1,547개, 1~5위 광동·알고케어·유한·위슬로 브랜드 제품. 오메가3 → EPA와 DHA의 합 2,710개, 1~5위 jw중외제약·헤라클레스·솔티스 등. 이름이 그냥 "밀크씨슬"·"오메가3"인 OEM 제품은 상위에서 빠졌다. 밀크시슬 1~4위는 이름에 검색어가 든 제품(생산 0 2개, 로컬과 같음). 응답에 생산실적이 없어 운영 판매 추정 수는 세지 않았다
    - [x] 브랜드 대표 이름을 회사 정식명으로, 웅진을 웅진식품·오직으로 나눔(2026-11-25, V24). 프론트 `fix/brand-official-name`(`splitBrandName` 꼬리 처리)을 먼저 배포한다. 작업 로그 2026-11-25
      - [x] (배포 뒤, 직접) `run-job.sh link-brands` 한 번(2026-11-25 SUCCEEDED 1.8초. 운영 오직 12·웅진식품 4·광동제약 192·일동제약 113·일양약품 111, 로컬보다 1개씩 많은 건 새 신고 제품)
      - [x] 운영 확인(2026-11-25, 사용자): `/api/brands`에 광동제약·일양약품·일동제약·웅진식품·오직, `/search?q=광동` 카드가 "광동제약 / 관절팩트"처럼 나뉘는지
  - **신제품 중립 처리**(2026-11-22, PLANNING 3 "생산실적 없음", PR #54)
    - [x] 검색 관련도순에서 최신 실적 연도 안이나 뒤에 신고된 생산실적 없음 제품을 판매 추정과 판매 추정 아님 사이로(2026-11-22, PR #54, V21 `production_year` 인덱스)
    - [x] 운영 확인(2026-11-22, PR #54 배포 뒤 "루테인" 국내용): 이름 일치 1,206개 중 판매 추정 1~371위, 2026년 신고 197개가 372~568위 한 덩어리. 밖에 남은 19개 중 18개가 2026-01·02 신고·2025 생산 0이었다
    - [x] 최신 실적 연도 뒤 신고·생산 0도 중립으로(2026-11-22, PR #55)
    - [x] PR #55 배포 뒤 운영 "루테인"(국내용, 이름 일치 1,206개) 재확인(2026-11-22): 2026년 신고 216개 중 215개가 372~586위 한 덩어리(판매 추정 바로 다음), 나머지 1개는 2025 생산 1,814라 판매 추정(226위). 마지막 2026년 신고 순위 1,097 → 586위
    - [x] (확인) 2025년 신고·2025 생산 0 국내 완제품 표본 확인(2026-11-23): 상반기 판매 확인 1/20(5%) → 그대로, 하반기 10/20(50%) → 중립. 하반기는 7~13개 구간이지만 21~30번이 모두 확인·미확인이어도 20/30·10/30이라 미리 정한 기준(21개 이상·9개 이하)에 닿지 않아 추가 확인 없이 "판매 가능성 순서(84% → 50% → 15%)"로 정했다. 작업 로그 2026-11-23
    - [x] 최신 실적 연도 하반기 이후 신고·생산 0을 중립으로(2026-11-23, PR #56. 로컬 중립 4,859 → 6,127)
    - [x] 배포 뒤 운영 "루테인"(국내용)에서 2025 하반기 신고·생산 0 제품이 중립 덩어리 안에 드는지 본다(2026-11-23: 이름 일치 1,206개 중 하반기 생산 0 26개가 모두 중립 372~612위 안. 작업 로그 2026-11-23)
    - [x] (확인) 섭취방법 빈 값인 비원료 제품 표본 확인(2026-11-23): 국내용 판매 추정 101개 중 30개, 원료 17 / 완제품 1 / 모름 12. 원료 개수로는 30개 기준선(21·9) 사이지만 소비자 판매 확인이 1/30이라 "판매 가능성 순서"로 판매 추정에서 뺀다. 포장방법 수집은 하지 않는다. 작업 로그 2026-11-23
    - [x] 섭취방법 빈 값을 판매 추정에서 제외(PR #57. 검색 정렬·탐색 onSale·배치 집계, 로컬 12,172 → 12,071. 검색 신제품 중립에서도 뺌, 로컬 34개)
      - [x] 운영 확인(2026-11-23, "홍삼농축액" 국내용 458개): 섭취방법 빈 생산 제품 31개가 모두 168위 이후 판매 추정 아님 구간. 작업 로그 2026-11-23
    - [ ] ~~(확인) `PRDCTN_QY` 단위(kg이라는 외부 설명) 출처 확인~~ 보류(2026-11-24 사용자): 생산량순을 쓰지 않아 지금은 확인할 이유가 없다. 생산량순을 다시 검토할 때 본다
  - **필라이즈 참고 기능**(2026-11-22 조사, PLANNING "검색·목록·비교 화면"의 "참고 서비스에서 가져올 것"). 순서는 다음 세션에서 격자 카드와 함께 정한다
    - [ ] 브랜드 목록(프론트만): `/api/brands`로 브랜드·제품 수를 보여 주고 누르면 `/search?q=브랜드명`(브랜드 검색은 이미 그 브랜드 제품 먼저). 필라이즈도 브랜드 클릭이 검색이다. 사전 193개(제품 12%)만 나오는 한계
    - [ ] 건강고민으로 찾기(프론트만, 검색 결과 카드 표시 때 같이): 기능성 카테고리 24개를 메인에 아이콘 목록으로 꺼내 `/explore?category=`로
    - [ ] (회수 알림 뒤) 상세 "비슷한 제품"(백엔드 새 API): 같은 카테고리·같은 주성분의 판매 추정 제품
    - [ ] (회수 알림 뒤) 공식 데이터 배지: 인기 순위 대신 "아연 함량 상위 10%"·"1일 기준 충족" 같은 계산 배지
    - [ ] (회수 알림 뒤) 인기 검색어: 검색 횟수 카운트 필요. 메인 인기 성분 카운트(2단계)와 같이
    - [ ] 검색 결과 격자 카드 HTML 시안 → 한 페이지 개수·열 수·카드 정보 결정
    - [ ] 프론트: 카드 표시(브랜드 위 · 브랜드 뺀 이름), 검색 격자·페이지, 메인 카드 조건·문구
    - [ ] (직접, 병렬) 구매 링크 1차 배포 뒤 메인 카드·인기 성분 상위 제품 수동 링크(2026-11-25 네이버 쇼핑 커넥트로 바꿈, 제조사·성분·함량 확인, 애매하면 넣지 않음). 연결한 제품은 2차 "판매 확인" 데이터로도 쓴다
    - [ ] (직접, 병렬) 애드픽 BIZ·링크프라이스 가입, 키워드 검색 API·상품 피드(EP) 제공 여부, 건강기능식품 쇼핑몰 참여, 승인 조건, 피드 저장·표시 약관 확인
    - [ ] 2차 쇼핑 매칭(애드픽·링크프라이스 피드 중 먼저 되는 쪽, 쿠팡은 제외 ADR-009, 1차 통과 상위 제품부터) → 같은 표본으로 다시 측정 → 필터 공개 판단
    - [ ] 브랜드 인식 넓히기 검토(이름 중간, 표본 정확도)
  - [ ] 인기 순위(MVP 이후, 순서 미정): 날짜별 조회 카운트·`GET /api/home/popular`(조회 시 7일 집계 + CloudFront 60초 캐시, 배치 없음)·k6로 카운트 성능 측정 → 결과로 DB 유지·Redis 도입 결정. PLANNING.md "메인 인기 성분" 2·3
  - [x] ‖ batch 실행 기록(`job_run`, V17): 작업마다 시작·끝·성공 여부·처리 건수·오류를 한 줄씩 남긴다. 계측·알림(아래)의 데이터 출처
  - [ ] ‖ 계측(기본 배포 메모리 실측 뒤): Micrometer Prometheus, 모니터링 EC2(Grafana·Prometheus·Loki, Tailscale 접속), 서비스·서버 대시보드. PLANNING.md "모니터링·알림"
    - [x] ① 앱 계측(`feat/metrics`, 2026-12-07, PR #85, 2026-12-08 운영 확인: 안 `/actuator/prometheus` 응답·바깥 404, 05:30 백업 뒤 `job_run` backup SUCCEEDED): api `/actuator/prometheus`(Nginx로 안 냄, 같은 Docker 네트워크의 Alloy만 읽음), `http.server.requests` 히스토그램(5ms~10s, p95용), 작업별 마지막 성공 시각 `alkkuni_job_last_success_seconds{job}`(api가 `job_run`을 1분마다 읽음), 회원 호출 한도 초과 횟수 `alkkuni_rate_limit_exceeded_total{limit,mode}`(LOG_ONLY에서 "막았을" 횟수, ENFORCE 전환 근거), `backup.sh`가 끝날 때 `job_run`에 `backup` 한 줄
    - [x] ② 모니터링 서버: 모니터링 EC2 compose(Grafana·Prometheus·Loki), 앱 compose에 Alloy + `config.alloy`, Postgres exporter, 모니터링 EC2 Alloy blackbox(바깥 접속 확인), Nginx 접근 로그에 응답 시간·upstream, ADR-004 예산 수정, PLANNING.md "인바운드 0" 문구 수정(5432는 SQL 대시보드 때만, 노션 "모니터링·알림" 2026-12-07 보완)
      - 코드(`feat/monitoring-server`, PR #86, 2026-12-08 머지·배포): `monitoring/`, `deploy/alloy/`(별도 compose), Nginx `log_format timed`, `run-job.sh run -T`
      - [x] (직접, 2026-12-08) 모니터링 EC2(t4g.small, 같은 VPC·AZ)·보안 그룹(9090·3100을 앱 SG에서만)·Tailscale, 앱 EC2 `/opt/alkkuni-alloy`에 alloy. 두 서버 파일은 `main` raw에서 받는다
      - [x] (머지·배포 뒤, 2026-12-08) Grafana(Tailscale)에서 `up{service="api"}`=1·`pg_up`=1·`probe_success` 2개=1·컨테이너 5개, Loki `service` alloy·api·db·nginx·web, Nginx 로그 `rt= urt= up=` 확인. 앱 EC2 평시(배치 없음) `docker stats`: alloy 112.6MiB·api 538.7MiB·web 93.6MiB·db 194.7MiB·nginx 6.4MiB, `free -m` available 540MiB·swap 22MiB
      - [x] **(2026-12-09 확인: 04:00~04:30 최저 약 465MiB, 12시간 최저 약 448MiB)** 새벽 증분 배치 중 남은 메모리: Grafana `node_memory_MemAvailable_bytes / 1024 / 1024`, 범위 Last 12 hours, 04:00~04:30 최저점이 300MiB 이상이면 ② 완료 체크. 예상 약 390MiB(평시 540 - batch 약 150). 300 미만이면 대응 순서: cAdvisor 빼기(alloy 메모리 가장 큰 몫) → 앱 EC2 t4g.medium(ADR-004). 첫 적재(batch 약 381MiB, 예상 약 160MiB)를 다시 돌릴 땐 그동안 `cd /opt/alkkuni-alloy && docker compose --env-file /opt/alkkuni/.env --env-file .env stop alloy`
      - [x] (2026-12-08 밤 확인: GC 직후 바닥 다시 70MiB대) api 힙이 배포(19:03) 뒤 평시 톱니로 돌아왔는지: `sum(jvm_memory_used_bytes{area="heap"}) / 1024 / 1024`. 배포 전 GC 직후 바닥 약 70MiB·꼭대기 약 120MiB·5분 주기. 위험 신호는 GC 직후 바닥이 몇 시간에 걸쳐 오르는 것(힙 상한 약 384MiB = 640m × MaxRAMPercentage 60%), 평시에 큰 GC(`jvm_gc_pause_seconds_count{gc="MarkSweepCompact"}` 증가)
      - [ ] (③ 대시보드 붙인 뒤 1~2주) 모니터링 EC2 `docker stats`·`free -m`로 피크 메모리를 재서 t4g.micro로 내릴지 정한다. 2026-12-08 small로 시작: 로컬 실측(빈 상태 약 340MiB)은 데이터·api 히스토그램·Prometheus 2시간 압축·kiosk 쿼리가 빠진 값이라 근거가 약하고, 일반 예산(Prometheus 500MB~, Loki 300MB~, Grafana 200MB~, OS 300MB~)이면 micro 1GB는 부족하다. 메모리 부족으로 모니터링이 불안정하면 알림이 끊긴다. 내리는 기준: 피크가 600MiB 아래로 꾸준하고 swap을 안 쓴다. 내리면 `monitoring/compose.yaml` mem_limit 합계를 1GB 안(예: prometheus 320·loki 192·grafana 256·alloy 96 = 864m)으로 줄이고 swap 1GB를 둔다
    - [x] ③ 대시보드 1·2와 ★ 알림 규칙(레포 파일), CloudWatch 상태 검사(2026-12-09 운영 확인 끝). 2026-12-08 추가(PLANNING "모니터링·알림"): 바깥 접속★, 프론트 페이지별 5xx·응답 시간, 재시작★, ERROR 로그 수★, 401·403·429 비율, Postgres 연결·락·데드락, 새 작업 `absent()`★
      - 알림 코드(`feat/monitoring-dashboards`, 2026-12-08): `monitoring/grafana/alerting/`(Slack 연락처 2개·정책·한글 템플릿, 규칙 9개). `#alkkuni-장애`: 바깥 접속 실패(3분)·api 다운(2분, 지표 끊김 포함)·5xx 5%(분당 1건 이상일 때)·api 재시작(배포 때도 울림)·앱 EC2 디스크 85%·api ERROR 로그. `#alkkuni-배치`: incremental·recall·backup 26시간째 성공 없음·`job_run` 기록 없음·batch ERROR 로그(새벽 휴대폰을 안 울리게). 같은 채널 30초 안의 알림은 한 메시지로 묶고, 4시간 동안 다시 보내지 않는다. 매달 도는 production은 넣지 않았다. 메시지는 발생 때 문제·확인·조치(규칙 annotations `summary`·`check`·`action`, 조치는 원인 후보별 첫 대응이라 장애를 겪을 때마다 보강), 복구 때 시각·걸린 분만. 문제 문장은 값으로 구체화: 바깥 접속은 대상(메인·api 헬스)과 응답 코드(0이면 응답 없음), api 다운은 api만 멈춤(`up`=0)과 앱 EC2 지표 통째 끊김(-1)을 가름, 5xx는 요청·5xx 건수, 재시작은 몇 분 전·몇 번, 디스크는 남은 공간, ERROR 로그는 로거(클래스)별로 따로 울림, 작업 성공 없음은 마지막 성공 KST 시각 또는 "한 번도 성공 못함", 작업 기록 없음은 빠진 작업 이름(`absent()`). 5xx의 엔드포인트는 싣지 못한다(라벨 없는 합계 규칙이라 uri별 값이 안 붙는다, 대시보드로 본다). 로컬에서 `promtool push metrics`(주소는 `/api/v1/write` 없이 `http://127.0.0.1:9090`, 파일의 `job` 라벨은 `exported_job`으로 밀린다)·Loki push로 가짜 지표·로그를 넣어 9개 중 8개를 울려 문장 확인(바깥 접속은 실제 사이트가 정상이라 Normal) 로컬에서 가짜 웹훅으로 api 다운 메시지 수신(KST 시각·규칙 보기·알림 끄기 링크)과 템플릿 미리보기(묶음·복구) 확인. 값을 쓰는 summary는 지표가 없거나 질의가 실패하면 문장 만들기가 깨져 `{{ if $values.A }}`로 감쌌다. 명령어에 `{{ }}`(예: `docker inspect -f`)를 쓰면 Grafana가 템플릿으로 읽어 깨진다
      - 대시보드 코드(`feat/monitoring-dashboards`, 2026-12-08): `monitoring/grafana/dashboards/`(`service.json`·`server.json`, 폴더 `alkkuni`), `dashboards.yaml`(화면에서 저장 막음, 고칠 땐 Export JSON으로 덮어쓰기). 1. 서비스: 지금 상태(바깥 접속·api·가동 시간·요청/분·5xx 비율·ERROR 1시간), 상태 코드별 요청, 5xx 비율, 엔드포인트별 p95·5xx, 401·403·429 비율, 호출 한도 초과, 바깥 접속 응답 시간, 재시작, Nginx 로그로 페이지별 5xx·응답 시간 p95(경로 숫자는 `{id}`로 묶고 `_next` 제외, `up`으로 web·api 가름), ERROR 로그 수·목록. 2. 서버 자원: available(300MiB 기준선)·swap·CPU·루트 디스크(85%), 컨테이너 메모리(한도 함께)·CPU, api 힙(사용·committed·상한)·GC 횟수·최장 멈춤, Hikari(사용·쉼·대기·최대·시간 초과), Postgres 크기·상태별 연결·모드별 락·데드락. 로컬에서 모니터링 스택 + 앱 Alloy(로컬 api를 긁게 바꾼 사본) + api bootRun에 트래픽(200·400·401·404)과 Nginx·ERROR 로그를 넣어 질의 42개 오류 0, 화면 확인. 401은 인증 전에 막혀 `uri="UNKNOWN"`으로 잡힌다. 로컬 api는 G1이라 운영(Serial) GC 이름은 운영에서 본다
      - 배치 결과(`feat/job-run-metrics`, 2026-12-09, 2026-12-08 사용자 결정: 알림은 실패 때만, 성공·실패는 대시보드에서 본다): `JobLastSuccessMetrics` → `JobRunMetrics`. 지표 추가: 마지막 실패 시각 `alkkuni_job_last_failure_seconds`(없으면 0), 마지막으로 끝난 실행의 결과 `alkkuni_job_last_run_status`(성공 1·실패 0, RUNNING 제외)·처리 건수 `alkkuni_job_last_run_processed`·바뀐 건수 `alkkuni_job_last_run_changed`(작업이 안 알려 준 NULL은 시계열 없음, backup). 오류 메시지는 지표에 넣지 않고 ERROR 로그로 본다. 대시보드 1 "지금 상태" 아래에 배치 작업 표(매일 작업만, 작업·마지막 결과·마지막 성공·성공 뒤 지난 시간(26시간 넘거나 성공 없음이면 빨강)·마지막 실패·바뀐 건수·처리 건수). batch ERROR 로그는 기존 ERROR 패널(`service=~"api|batch"`)로 본다
        - [x] (머지·api 배포 뒤, 직접, 2026-12-09 확인) 모니터링 EC2에서 `grafana/dashboards/service.json`을 `main`에서 다시 받는다(대시보드는 파일을 주기적으로 다시 읽어 재시작 없이 바뀐다). 배치 작업 표에 incremental·recall·backup 3줄과 건수가 나오는지 본다
      - [x] (직접, 2026-12-08) 모니터링 EC2 `/opt/monitoring/.env`에 `SLACK_WEBHOOK_INCIDENT`·`SLACK_WEBHOOK_BATCH`·`GF_ROOT_URL`(`http://<tailscale IP>:3000`)을 넣고 `monitoring/`을 `main`에서 다시 받아 `docker compose up -d`
      - [x] (2026-12-08 확인: 작업 라벨 `exported_job`·`mountpoint="/"` 1줄, 규칙 9개 Normal, api 다운 Slack 발생은 약 9분 뒤·alloy 다시 켜면 복구 도착 → 장애 채널을 규칙별로 묶음, 작업 로그 2026-12-09) Grafana Explore에서 가정 두 개 확인: `alkkuni_job_last_success_seconds`의 작업 라벨이 `exported_job`인지(2026-12-08 로컬에서 운영과 같은 Alloy 수집 경로로 `exported_job` 확인, 운영에서 한 번 더 본다), `node_filesystem_avail_bytes`에 `mountpoint="/"`가 있는지. 다르면 규칙 질의를 고친다. 알림 규칙 화면에서 9개가 Normal인지, 하나를 일부러 울려(예: 앱 EC2 `docker stop alkkuni-alloy-alloy-1` 2분 → api 다운) Slack 도착·복구 메시지 확인
      - [x] (직접, 2026-12-09) CloudWatch 두 EC2 상태 검사: 경보 `alkkuni-app-ec2-status-check`·`alkkuni-monitoring-ec2-status-check`(`StatusCheckFailed` 최대·1분·2/2 데이터 포인트 ≥ 1, 누락 데이터는 누락으로, ALARM·OK 둘 다 알림) → SNS 표준 주제 `alkkuni-ec2-status`(암호화 없음) → Amazon Q Developer in chat applications 채널 구성(역할 템플릿 알림 권한, 가드레일 `CloudWatchReadOnlyAccess`) → `#alkkuni-장애`. 모니터링 EC2가 죽어 Grafana 알림이 끊겨도 이 경로로 안다. `aws cloudwatch set-alarm-state`로 두 경보 모두 ALARM·OK 새 메시지 도착 확인
- [ ] **3단계: 인증 + 서랍** ‖ 회수 매칭(batch)
  - 먼저: 백업(`pg_dump` → S3, 매일 cron, 30일 보관)·복구 훈련(빈 Postgres에 복원, 행 수 대조, 걸린 시간 기록). 5단계에서 당김(2026-11-18), PLANNING.md "백업"
    - [x] 매일 백업(PR #67): `deploy/backup.sh`가 `pg_dump -Fc`를 파일로 받아 `pg_restore -f /dev/null`로 끝까지 풀리는지 본 뒤 백업 전용 버킷 `daily/<KST 날짜>.dump`로 올린다. 원본 버킷과 나눈 이유는 버킷 전체에 30일 수명 주기를 걸기 위해서다(2026-12-01 정함). 로컬 확인: 덤프 16.7MB·3초, 빈 Postgres에 복원 1초, 12개 테이블 행 수 일치(제품 46,255)
      - [x] (직접, 머지 전) 백업 버킷·수명 주기 30일, `alkkuni-ec2`에 `daily/*` `PutObject`, Parameter Store `/alkkuni/prod/BACKUP_BUCKET`
      - [x] (2026-12-08 ③ 알림 규칙 `#alkkuni-배치` backup 26시간째 성공 없음·작업 기록 없음으로 해결) 백업 실패 알림(계측 단계에서, ①에서 `job_run` 기록까지 함. 알림 규칙은 ③): 지금은 실패가 `cron-backup.log`에만 남는다. 수명 주기는 성공 여부와 상관없이 30일 지난 객체를 지워서, 조용한 실패가 30일 넘게 이어지면 백업이 하나도 남지 않는다. 알림 전까지는 S3 콘솔에서 오늘 날짜 객체를 가끔 본다(PR #67 리뷰)
      - [x] (배포 뒤, 직접) `backup.sh` 한 번 실행해 S3 객체 확인, root crontab에 `30 20 * * * bash /opt/alkkuni/deploy/backup.sh >> /opt/alkkuni/logs/cron-backup.log 2>&1`(UTC 20:30 = KST 05:30, 증분 04:00·회수 04:30 뒤). 운영 첫 수동 실행 2026-12-01: 15,774,187바이트·4초, crontab 4줄 확인
      - [ ] 2026-12-02 첫 자동 실행 확인: `sudo tail -3 /opt/alkkuni/logs/cron-backup.log`에 `daily/2026-12-02.dump` 완료 줄. 로그 파일은 첫 cron 실행 때 생긴다(수동 실행은 화면에만 찍음)
    - [x] 복구 훈련: 테스트용 EC2에 운영 매일 백업 객체(`daily/<날짜>.dump`)를 그대로 복원하고 행 수 대조·걸린 시간 기록. 아래 부하 테스트의 0단계라 덤프를 따로 뜨지 않는다(2026-12-01). 결과(2026-12-03): `daily/2026-12-03.dump` 복원 3.0초, 운영과 12개 테이블 행 수 모두 일치(제품 46,735)
    - [ ] 같은 날 부하 테스트(2026-11-22 정함): 복원 대상을 테스트용 EC2(t4g.small, 운영과 같은 sha)로 두고 부하·스트레스·배치 동시 실행을 잰다. 검색 목록 쿼리 개선 전 기준선이다. 계획·가이드는 노션 "부하 테스트 계획: 테스트용 EC2에서 부하·스트레스·배치 동시 실행". k6 스크립트는 레포 `loadtest/`에 둔다(2026-12-01 정함)
      - [x] `loadtest/` k6 스크립트(`feat/loadtest`): API 시나리오(메인 카드 `explore?onSale=true&size=18`·검색 `sort=amount` 포함)와 페이지 시나리오(`/`·`/explore`·상세)를 따로. 로컬에서 낮은 RPS로 모든 요청 200 확인(API 601건·페이지 61건·수집기 61건)
      - [x] 측정(2026-12-03 하루에 진행, 2026-12-05 끝): `run.sh load-api`·`load-page`(5·10 RPS 각 5분, 20 RPS 10분 3회) → `stress api`·`stress page`(20 RPS부터 5씩 40까지 3분, 단계마다 api·web 재시작을 기다림. 백엔드 한계와 사용자가 겪는 한계를 따로 잰다. 2026-12-04 변경) → `batch <한계의 절반>` 15분 × `cpus` 제한 전후 → 컨테이너 재시작 뒤 `crawler`(1·2·5 RPS 각 15분, 10 RPS 30분, 20 RPS 15분)
        - 진행(2026-12-03): `load-api` 개선 전(20 RPS 붕괴, 작업 로그)과 검색 개선 뒤 재측정(PR #72, 20 RPS 통과) 끝. `load-page`는 1차가 앞 단계 영향·web 재시작으로 오염돼 다시 잰다. `stress`는 개선 뒤 20 RPS에서 db CPU 98%라 2배씩 올리면 거칠어, 단계를 잘게 나누고 단계 사이 재시작을 넣고 돌린다
        - 진행(2026-12-04): 검색 개선 전·후 쿼리 EXPLAIN 5회 중앙값 571ms → 203ms. `load-page` 재측정 5단계 모두 통과(p95 156/209/467·361·395ms, 오류 0, 재시작 0), DB 시간 82%가 검색, 최대 CPU db 136%·web 92%·api 87%. 결과는 노션 "1차 부하 테스트 결과"
        - 진행(2026-12-04~05): `stress api` 20 RPS p95 369ms·오류 0, **25 RPS 오류 91.36%(p95 60s, dropped 2,721)**. 원인은 DB CPU가 아니라 **커넥션 풀 교착**: 25 RPS 구간 api CPU 0~27%·db CPU 0~5%, `pg_stat_activity` 5초×12번 모두 idle 10·active 0(마지막 쿼리 brand_alias 조회), idle 시간 30초 주기(= Hikari connectionTimeout). 검색 요청이 JPA 별칭 조회로 커넥션 A를 OSIV 때문에 요청 끝까지 쥔 채, 트랜잭션 없는 JdbcClient 검색 쿼리가 커넥션 B를 기다린다. 동시 요청이 풀 크기(10)를 넘으면 멈춘다. 노션 "25 RPS에서 CPU가 노는데 요청이 멈춘 이유"
        - 진행(2026-12-05, `fix/connection-deadlock`): 재현 테스트 `ProductSearchConnectionTest`(풀 1개, connectionTimeout 250ms, 검색 1회)가 수정 전 `active=1, idle=0` 타임아웃으로 실패. api 조회 서비스 4개에 `@Transactional(readOnly = true)`만 붙이자 OSIV를 켠 채로 통과(커밋을 나눔). 이어서 `spring.jpa.open-in-view: false`, 전체 빌드 통과(엔티티에 연관관계 매핑이 없어 지연 로딩 예외 자리 없음)
        - 진행(2026-12-05, PR #74 머지 뒤 `stress api` 재측정): 교착 해소. 25 RPS 오류 91.36% → 0.06%, Hikari 타임아웃 0, `pg_stat_activity` active 0~17(10 초과분은 parallel worker). 25 RPS는 p95 1.52s로 기준 실패 → 새 병목은 DB CPU(104~158%, 상위 쿼리 4개 모두 검색). 20 RPS p95 484ms(수정 전 369ms, 1회라 반복 필요). 결과는 노션 "25 RPS에서 CPU가 노는데…" 📊 결과
        - 진행(2026-12-05, PR #75): 위 측정의 500 4건(20 RPS 1·25 RPS 3)은 병렬 워커가 Docker 기본 `/dev/shm` 64MB를 넘긴 `could not resize shared memory segment`. shm을 키우면 db `mem_limit` 512m 안에서 같이 세져 OOM 위험이라, JIT처럼 api 접속 옵션에 `max_parallel_workers_per_gather=0`(batch는 그대로). 단건 7회 중앙값 켬(2회)→끔: 아연 관련도순 257·220→283ms, 함량순 274·221→302ms, "멀티비타민" DB 25·26→51ms
        - 진행(2026-12-05, PR #75 머지 뒤 `stress api` 재측정 2회): 500 0건·db 로그 shm 오류 0건·Hikari 타임아웃 0건, `pg_stat_activity`에 parallel worker 없음. 20 RPS p95 545·417ms 통과, 25 RPS 2.46s·1.07s 실패 → api 한계는 그대로 20 RPS 이상 25 미만, 병목 DB CPU(25 RPS 분 평균 139~152%, 동시 실행 쿼리 평균 3.5~6.7·최대 10)
        - 진행(2026-12-05, `stress page` 15·20 RPS, 20 RPS는 재시작 뒤 대기 3분으로 한 번 더): 15 RPS p95 702ms 통과, 20 RPS 2.18s·2.84s 실패 → 페이지 한계 15 RPS 이상 20 미만. 호스트 CPU 합 160~172%로 포화가 아니고 web이 분 평균 71~81%·최대 101%라 web(Node 단일 스레드) 상한이 유력하다(이벤트 루프 지연은 재지 않아 추정)
        - 진행(2026-12-05, `batch 10`·`crawler` 줄인 버전): 배치 동시 실행 p95 240 → 386ms(1.61배)·실패 0·배치 20회 정상 종료로 통과. 수집기는 5·10 RPS 각 10분(상세 9,000개)만 재서 p95 40·29ms·실패 0, web 메모리 67 → 104MiB. 결과는 노션 "부하 테스트 한눈에 보기"·"1차 부하 테스트 결과"
        - 진행(2026-12-06, 검색 페이지 캐시 전후 `stress page`, `SEARCH_POOL=wide`): 캐시 전 web `39fedd7` → 캐시 후 `c6ffd4e`(프론트 PR #31). 20 RPS 중앙값 315~350 → 40ms, db CPU 평균 65~77 → 25~33%, 15 RPS p95 607~717 → 476ms. 그러나 20 RPS p95 2.82~2.99 → 2.78~2.88s로 여전히 실패해 **페이지 한계는 그대로 15 RPS 이상 20 미만**. 페이지 종류별로 나누면 검색·상세·메인·탐색 모두 p50 30~110ms·p90 1.1~1.7s로 같은 모양이고 web CPU는 평균 74~80%·최대 100% 안팎 그대로라, 남은 병목은 web(Node 단일 스레드) 렌더링으로 본다(이벤트 루프 지연은 재지 않아 추정). 결과는 노션 "1차 부하 테스트 결과" 맨 아래
        - [ ] batch 연결은 병렬 쿼리를 그대로 둬 같은 `/dev/shm` 64MB를 쓴다(PR #75 리뷰). 2026-12-05 `batch 10`에서는 db 로그 `could not resize shared memory segment` 0건·parallel worker 없음이었지만, 연결이 끝난 DB라 배치가 바꾼 행이 0건인 가벼운 실행이었다. 첫 적재처럼 무거운 배치를 돌릴 때 다시 보고, 나면 batch 접속 옵션도 낮추거나 db `shm_size`+`mem_limit`를 함께 올린다
      - [ ] 통과 기준(2026-12-01 확정): 20 RPS에서 p95 < 500ms·오류율 < 0.1%, 배치 중 타임아웃 0회·p95가 배치 없을 때의 2배 이내
        - 결과(2026-12-05): 배치 기준은 통과. 20 RPS는 api 시나리오 p95 417~545ms(3회 중 1회 500ms 초과)·오류 0%로 경계이고, 페이지 시나리오는 2.18·2.84s로 미달이다. 개선 뒤 다시 잰다(다음 할 일 1 "부하 테스트 뒤 개선 후보")
        - 결과(2026-12-06): 검색 페이지 캐시 뒤에도 페이지 20 RPS는 p95 2.78~2.88s로 미달. 측정은 여기서 닫고(사용자 결정), web 상한 대응은 "다음 할 일" 개선 후보로 둔다. 15 RPS가 하루 내내 이어져도 약 130만 요청이라 급하지 않다
      - [ ] 측정 뒤: 페이지 시나리오에서 web CPU가 먼저 한계면 페이지 CloudFront 캐시 + 프론트 배포 때 무효화를 개선 작업으로 올리고 전후를 잰다(PLANNING "배포" 페이지 캐시 항목). 배치 `cpus` 제한 보류 건도 배치 동시 실행 전후 표로 닫는다
        - 결과(2026-12-05): 페이지 한계가 web 쪽이라 개선 작업으로 올린다(다음 할 일 1). `cpus` 제한 뒤 재측정은 하지 않았다. 제한 없이 기준을 통과했고, 바뀐 행이 0건인 가벼운 배치로는 제한 효과를 가릴 수 없어서다. 보류 그대로 둔다
    - [ ] 소크 테스트(1시간, 메모리 추세·CPU 크레딧): 이번엔 빼고 시간 날 때 따로 한다(2026-12-01 사용자)
    - [ ] 수집기 시나리오(노션 계획 5단계, 2026-12-02 추가): 서로 다른 상세 페이지를 Googlebot·Yeti User-Agent로 초당 1 → 2 → 5 → 10 → 20개, 단계마다 30분. 통과 기준 p95 < 1초·오류율 < 0.1%·web 메모리 안 늘어남을 지킨 최대 RPS가 N. 1~3단계와 섞지 않는다
    - [ ] 측정 뒤 검색 엔진 공개(프론트 PROGRESS "검색 엔진 공개" → "공개 때"). sitemap 1차 상세 수를 N에 맞춘다
      - [x] sitemap용 제품 id API(`GET /api/products/sitemap`, 2026-12-05, `feat/sitemap-product-ids`, PR #77): 판매 추정이거나 상세 구매 링크가 있는 제품의 id만 낸다(로컬 12,071개). 프론트 `app/sitemap.ts`가 부른다
  - 순서(2026-12-06 정함): A 소셜 로그인 → B 서랍 → C 연결 해제 웹훅·탈퇴 → D 회원 단위 호출 제한. 감사 로그(`admin_audit_log`)는 쓰는 곳(관리자 수정 API)이 4단계라 그때 만든다. 3단계에는 `Member.role`만 둔다
    - [x] A 소셜 로그인(`feat/social-login`): V26 `member`·`social_account`·Spring Session 테이블, 카카오·네이버·구글(`/oauth2/authorization/{id}` → `/login/oauth2/code/{id}` → 프론트 주소), `GET /api/me`, `POST /api/auth/logout`, CSRF(`XSRF-TOKEN` 쿠키 → `X-XSRF-TOKEN` 헤더), 401·403 JSON, Nginx 로그인 경로, 운영 `forward-headers-strategy`·리다이렉트 주소 고정
      - [x] (직접, 머지 전) 로컬 `.env`에 세 제공자 키를 넣고 실제 로그인 확인. Parameter Store `/alkkuni/prod/`에 `KAKAO_CLIENT_ID`·`KAKAO_CLIENT_SECRET`·`NAVER_CLIENT_ID`·`NAVER_CLIENT_SECRET`·`GOOGLE_CLIENT_ID`·`GOOGLE_CLIENT_SECRET` 추가. 없으면 compose `:?`에서 배포가 실패한다
      - [x] (배포 뒤) 운영에서 세 제공자 로그인, api 재시작 뒤에도 로그인 유지, 응답 쿠키 `Secure` 확인 (2026-12-07, 프론트 #34·#35 배포 뒤 사용자 확인)
      - 프론트와의 약속: 로그인 여부·CSRF 토큰은 **브라우저에서** `GET /api/me`로 받는다(Next 서버에서 부르면 쿠키가 브라우저에 안 온다). 쓰기 요청은 `X-XSRF-TOKEN` 헤더에 `XSRF-TOKEN` 쿠키 값. 로그인 실패는 `?loginError=1`. 세션 무활동 시간은 쿠키를 실은 api 요청으로만 늘어난다(화면은 Next 서버가 쿠키 없이 그린다)
      - 남긴 것(PR #80 리뷰): 제공자 액세스 토큰은 Spring 기본(api 메모리, 회원당 하나라 늘지 않음)에 둔다. 네이버 탈퇴 때 토큰 삭제 요청에 필요해 저장 위치는 C에서 정한다. Spring Security 버전을 올리면 세션 직렬화가 달라져 기존 세션을 못 읽을 수 있다(그때 한 번 로그아웃, 받아들임)
      - [x] (직접) CloudFront 보안 응답 헤더(2026-12-06): 동작 3개(`/_next/static/*`·`/api/*`·기본)에 관리형 `SecurityHeadersPolicy`. 전에는 보안 헤더가 하나도 없었다. 운영 확인: 화면·API·정적 파일 모두 `Strict-Transport-Security: max-age=31536000`(includeSubDomains 없음)·`X-Frame-Options: SAMEORIGIN`·`X-Content-Type-Options: nosniff`·`Referrer-Policy: strict-origin-when-cross-origin`. nosniff 뒤 JS·CSS·아이콘 형식 정상. HSTS는 정책을 떼도 1년간 브라우저에 남는다
      - [ ] CSP(프론트): nonce 없는 CSP로 한다(2026-12-07 사용자 결정, 프론트 PR #38). nonce는 모든 화면을 요청마다 새로 그려야 해 PPR과 앞으로의 페이지 CloudFront 캐시를 잃는다(Next 16 문서). `script-src 'self' 'unsafe-inline'`으로 외부 스크립트·`object`·`<base>`·다른 사이트로 폼 보내기·다른 사이트 안에 띄우기를 막고, 화면에 스크립트를 직접 넣는 XSS는 React 자동 이스케이프에 맡긴다(`dangerouslySetInnerHTML`은 메인 고정 JSON-LD뿐). 사용자 HTML을 그대로 보여주는 기능이 생기면 nonce를 다시 본다. 처음엔 Report-Only, 차단 전환 기준은 프론트 PROGRESS "CSP 차단 전환". 보안 점검 표: 노션 "보안 구성: 요청 흐름과 공격별 방어"
    - [x] B 서랍: `drawer_item`, 담기·빼기·목록(`no-store`). 비로그인으로 담기를 누르면 로그인 뒤 그 화면으로 돌아오기(돌아갈 경로는 우리 사이트 안의 경로만 허용, open redirect 방지)
      - [x] 백엔드(`feat/drawer`, 2026-12-07): V27 `drawer_item`, `GET /api/drawer`(`no-store`)·`PUT`·`DELETE /api/drawer/items/{productId}`(로그인·CSRF, 여러 번 보내도 결과 같음), 회원당 20개(넘으면 409 `DRAWER_FULL`), 로그인 시작 `?redirect=/경로` → 로그인 뒤 그 화면(`LoginRedirect`)
      - 프론트와의 약속: 목록 항목은 `productId`·`name`·`brand`·`form`·`imageUrl`·`recentlyProduced`·`delisted`·`addedAt`, 응답 `limit`(20). 상세 정보는 `/products/{productId}`로 넘어가서 본다. `recentlyProduced=false`면 "최근 생산 실적이 없는 제품이에요", `delisted=true`면 "식약처 목록에서 빠진 제품이에요"를 달고 상세로 넘어가지 않는다(상세 API가 404). 상세 화면의 "담김" 표시는 서랍 목록(최대 20개)에서 찾는다(별도 API 없음). 로그인 버튼은 `/oauth2/authorization/{id}?redirect=` 뒤에 `encodeURIComponent(경로+쿼리)`를 붙인다(`/`로 시작, `//`·역슬래시·공백·비ASCII는 버리고 메인으로). 로그인 실패는 지금처럼 `/?loginError=1`이고 돌아갈 화면이 있으면 `&redirect=`(인코딩)가 붙는다. 서랍 프론트 PR에서 `next.config.ts`의 `/login` 넘김이 이 값을 이어받게 하고, 로그인 화면 버튼이 다시 붙인다
      - [x] 카드 정보(`feat/drawer-card-info`, 2026-12-07): 목록 항목에 `mainIngredient`(성분표 첫 행의 이름·1일 함량·단위·표시 단위)와 `ingredientCount`(서로 다른 성분 수, 화면은 "외 N종"), `GET /api/me`에 `provider`(KAKAO·NAVER·GOOGLE). 검수 대기 제품·상한 2배 초과 함량은 `dailyAmount`가 null이라 카드는 이름만 보여준다. `basisCheck`도 실어 하루치인지 확인 못 한 함량에 "표시 기준량"을 붙인다(PR #82 리뷰)
    - [x] C 카카오 연결 해제 웹훅·탈퇴(회원·세션 삭제, 멱등). 네이버 연결 끊기 알림이 있는지는 개발자센터에서 먼저 확인
      - 백엔드(`feat/unlink-withdraw`, PR #84, 2026-12-07 머지·배포): `DELETE /api/me`(탈퇴), 카카오 `POST /api/auth/unlink/kakao`(콘솔도 POST로 등록), 네이버 `POST /api/auth/unlink/naver`(가이드 4.4에 알림이 있음). 회원 삭제는 `MemberWithdrawService` 한 곳(회원 행 삭제 → 소셜 계정·서랍 CASCADE, 세션은 `PRINCIPAL_NAME`으로 같은 트랜잭션). 구글 RISC는 보류(PLANNING.md "인증")
      - [x] (직접, 배포 전) Parameter Store `/alkkuni/prod/`에 `KAKAO_ADMIN_KEY`·`KAKAO_APP_ID` 추가(없으면 compose `:?`에서 배포 실패), 로컬 `.env`에도
      - [x] (배포 뒤) 카카오 콘솔 연결 해제 웹훅·네이버 개발자센터 연결끊기 Callback URL에 `https://kuromi.click/api/auth/unlink/{kakao|naver}` 등록, 실제 연결 끊기로 회원 삭제 확인 (2026-12-07 운영 확인)
    - [ ] 프론트: ~~로그인 버튼~~(#34·#35)·서랍. 인앱 브라우저 구글 로그인 대응(PLANNING.md "인증")
    - [x] 네이버 검수 신청(로그인이 운영에서 동작한 뒤, 4 "배포 준비"). 2026-12-07 신청, 2026-12-09 승인
  - 회원 단위 호출 제한(Bucket4j, PLANNING.md "보안 운영" 2겹): 서랍 쓰기·알림 설정·이메일 발송 요청부터. 처음엔 로그만 남기는 모드로 한도 확인
    - [x] D 백엔드(`feat/member-rate-limit`, 2026-12-07, PR #83, 머지·LOG_ONLY로 배포 끝. 2026-12-13 Loki 7일 `회원 호출 한도 초과` 0줄 확인 뒤 ENFORCE로 전환, `chore/notify-recalls-followup`): 로그인한 회원 id 기준 메모리 버킷(Bucket4j + Caffeine `expireAfterAccess`), 대상은 서랍 쓰기(`PUT`·`DELETE /api/drawer/items/**`). GET·비로그인은 세지 않는다(Nginx가 IP 단위로 이미 센다). 인증 뒤의 `HandlerInterceptor`라 `SecurityConfig`는 안 고쳤다. 한도 `alkkuni.rate-limit.limits.drawer-write` 기본 1분 30번(서랍 20개를 1분 안에 다 채우고 몇 개 바꿔도 남는 값). `alkkuni.rate-limit.mode=LOG_ONLY`로 시작해 넘쳐도 통과시키고 warn `회원 호출 한도 초과`만 남긴다. 운영 로그에서 정상 사용자가 안 걸리는 걸 본 뒤 `ENFORCE`(429 `TOO_MANY_REQUESTS` + `Retry-After`)로 바꾸고 체크한다. 새 회원 쓰기 API(탈퇴·알림 설정·이메일 발송)는 `MemberRateLimitConfig`에 경로 한 줄 + 한도 설정 하나로 붙인다 PR #83 리뷰(Important 0·Nit 3 모두 고침): 한도 초과 warn을 회원마다 period에 한 번만(LOG_ONLY에서 두드리는 회원 하나가 로그를 쌓지 않게), 잘못된 한도 값(capacity 0·period 0)은 첫 요청 500 대신 기동 때 실패, "조회는 세지 않는다" 테스트가 패턴 밖 경로라 아무것도 확인하지 못해 인터셉터 단위 테스트로 옮김
- [ ] **4단계: 회수 알림** ‖ 관리자·검수 API
  - 회수 매칭·알림(PLANNING.md "회수 매칭·알림", ADR-007 수정). PR 순서 ① 매칭 → ② 알림 이메일 → ③ `notification`·`notify-recalls` → ④ 관리자 검수
    - [x] ① 매칭(`feat/recall-match`, 2026-12-12, PR #91): V28(`recall.product_id`·`match_status`·`matched_at`, `recall_match_candidate`), `RecallMatcher`(번호 일치 + 건강기능식품만 자동, 아니면 제품명 `similarity` 0.4 이상 상위 5개 후보, 제조사 유사도는 순위 가점 0.1배만), 회수 수집 끝에 매칭 + `alkkuni.job=match-recalls`(수동, 같은 I0490 잠금), 상세 회수 이력은 `recall.product_id`로 찾는다
      - V28이 지금 번호로 연결되는 회수를 배포 때 바로 연결한다(상세 조회 전환 뒤 첫 수집까지 이력이 비지 않게). 검수 대기 후보는 다음 새벽 수집이나 배포 뒤 `run-job.sh match-recalls`로 생긴다
      - 로컬 실데이터(건강기능식품 회수 30건): 자동 12(V28), 검수 대기 18·후보 없음 0, 후보 76개(0.400~1.000, 0.5 이상 61개). 다시 돌려도 76개 그대로. 8081 상세 API에 연결된 회수가 나오는 것 확인
      - 리뷰(서브에이전트, Important 0·Nit 2 모두 고침): 거절한 후보가 상위 5개 자리를 계속 차지해 6위 이하 진짜 짝이 영영 안 올라오던 것(후보 쿼리에서 REJECTED 제외, PENDING은 빼지 않아 실행마다 늘지 않음), 검수 대기였던 회수가 번호로 자동 연결될 때 남은 PENDING 후보가 검수 목록에 떠서 수락하면 자동 연결을 덮을 수 있던 것(자동 연결 때 지움)
      - PR #91 `/code-review`(Important 1·Nit 1 모두 고침): `matched_at`에 작업 시작 시각(수집은 페이지를 받기 전)이 들어가, 그 뒤 커밋 전까지 서랍에 담은 회원이 메일(`created_at <= matched_at`)과 화면 경고를 모두 놓칠 수 있던 것 → 매칭을 마친 뒤 시계를 읽어 찍는다(남는 틈은 커밋까지 수 ms). CLAUDE.md·REVIEW.md의 "Outbox를 매칭과 같은 트랜잭션에" 규칙을 ADR-007 수정에 맞게 고쳤다(그대로면 PR ③이 매번 Important로 걸린다)
      - 남는 한계: 자동 연결된 회수의 신고번호를 식약처가 나중에 고쳐도 다시 맞추지 않는다(연결된 건은 다시 보지 않음). 검수 API(④)에서 연결 해제를 둘 때 같이 본다
      - 운영(2026-12-12 머지·배포 뒤 `run-job.sh match-recalls`): 건강기능식품 회수 34건 = 자동 연결 16(V28)·검수 대기 18·후보 없음 0, 후보 76개(0.400~1.000), `job_run` SUCCEEDED. 검수 대기 18건은 ④(검수 API)까지 알림 대상이 아니다(사용자 결정: SQL로 손으로 확정하면 감사 로그가 없다)
    - [x] ② 알림 이메일(`feat/recall-email`, 2026-12-12, PR #92): 직접 입력 `PUT /api/me/email` → 확인 메일(SES) → 링크 `POST /api/email/verify`(로그인·CSRF 없음, 토큰이 비밀), 알림 끄기 `PUT /api/me/recall-alert`, `GET /api/me`에 `recallAlertEnabled`. V29(`member.email_from_user`·`recall_alert_enabled`, `email_verification`)
      - 확인 메일은 api가 SES로 보낸다(`SesEmailSender`, SDK 클라이언트는 첫 발송 때 만든다). 회수 알림 발송은 그대로 batch(③). 사용자가 입력하는 순간 보내야 해서 batch로 미룰 수 없다
      - 토큰: 256비트 난수, DB에는 SHA-256만, 24시간, 새 메일을 받으면 이전 링크 무효, 한 번 쓰면 끝. 발송 한도: 회원마다 1분 1통·하루(KST) 5통(DB 기준, 회원 호출 제한이 아직 LOG_ONLY라서). 발송이 실패하면 횟수·토큰도 되돌린다
      - 확인한 주소는 다음 로그인 때 제공자 이메일로 덮지 않는다(`email_from_user`). 알림은 기본 켬(회수 안전 정보라 광고가 아니다)
      - (배포 전, 직접) EC2 역할 `alkkuni-ec2`에 `ses:SendEmail`(자격 증명 `kuromi.click`) 추가(`docs/guide/aws-setup.md`). 없으면 이메일 입력이 500이다
      - [ ] (직접) SES 반송·불만 → SNS 주제 `ses-bounce-complaint` → 운영자 이메일, 계정 억제 목록 확인(`docs/guide/deploy-prep.md` 2절). 억제 목록에 오른 주소는 SES가 보내지 않는다. 반송 주소를 회원 쪽에서 무효로 만드는 웹훅은 반송이 실제로 생기면 붙인다(deploy-prep 결정 그대로)
      - PR #92 `/code-review`(Important 3 모두 고침): 제공자 주소를 그대로 입력하면 204만 주고 "회원이 고른 주소" 표시를 안 해, 동의 철회 뒤 로그인하면 주소가 지워져 알림이 빠질 수 있던 것 → 그 경우도 `email_from_user`로 표시. 로그 발송기가 주소·본문(토큰)을 info로 남기던 것 → 제목만, 본문은 DEBUG. SES 오류 메시지(받는 주소가 들어갈 수 있음)가 500 처리 error 로그에 그대로 찍히던 것 → 오류 종류·SES 코드만 담은 `EmailSendException`으로 바꾸고 원인 예외는 붙이지 않는다
      - PR #92 `/security-review`: 확신도 높은 취약점 0건. 본 것: 확인 링크 CSRF 예외(토큰 행의 회원만 바뀌어 세션 회원을 쓰지 않음), 토큰 1회용·만료·해시 저장, 메일 헤더 주입(주소는 `@Email` 검증 뒤 SES 구조화 필드로만), `member.email`을 로그인·권한에 안 씀, 로그의 주소·토큰
      - 처음 한 번 확정(`feat/alert-email-confirm`, 2026-12-12): 운영 테스트에서 "로그인하면 알림 이메일이 이미 들어가 있다"는 지적 → 제공자 주소는 "이 주소로 받기"(같은 주소로 `PUT /api/me/email`, 204)를 눌러야 알림 주소가 된다. `GET /api/me`에 `alertEmailConfirmed`(= `email_verified AND email_from_user`). ③ 대상 조건은 `email_verified AND email_from_user AND recall_alert_enabled`(PLANNING "인증", ADR-007 수정 2). 프론트는 상세 첫 담기 모달·내 서랍 배너·알림 설정 "확인 전" 카드
        - PR #93 `/code-review`(Important 1 고침): 제공자 주소에 대문자가 섞여 있으면 같은 주소 비교가 실패해 "이 주소로 받기"가 확인 메일(202)로 빠지고 확정되지 않던 것 → 대소문자 무시 비교(확정하면 소문자로 저장)
      - (프론트) 알림 설정 화면(이메일 입력·알림 끄기)과 `/email/verify?token=` 화면(토큰을 POST로 보낸다. 메일 링크 미리보기가 GET으로 열어도 확정되지 않게 버튼이나 화면 로드 뒤 POST). 토큰이 URL 쿼리에 있어 그 화면은 `Referrer-Policy: no-referrer`(또는 토큰을 읽은 뒤 주소에서 지우기)로 외부 요청에 새지 않게 한다(보안 리뷰 참고 사항)
    - [x] ③ 발송(`feat/recall-notify`, 2026-12-12): V30 `notification`(회원·회수 유니크, 탈퇴 CASCADE), batch `alkkuni.job=notify-recalls`(`RecallNotifier`·`NotifyRecallsJob`, 잠금 `notify-recalls`), SES 발송기는 batch에 따로(`SesMailSender`, `sesv2`만 추가). 대상·발송 규칙은 PLANNING "회수 매칭·알림"
      - 대상 계산은 `INSERT … SELECT … ON CONFLICT DO NOTHING` 한 번, 보내기 직전 조건에서 빠진 `PENDING`은 지운다. 한 통마다 따로 커밋(도중에 죽어도 보낸 메일을 다시 보내지 않음). 실패(다시 보낼 것 포함)가 있으면 다 처리한 뒤 작업 실패
      - 지표: 대시보드 배치 표·"작업 성공 없음" 규칙에 `notify-recalls` 추가. "작업 기록 없음"(absent) 규칙은 운영 첫 자동 실행 뒤에 넣었다(먼저 넣으면 첫 09:00까지 계속 울린다)
      - [x] (배포 뒤, 직접, 2026-12-12) 수동 실행 대상 0(연결된 제품을 담은 서랍 없음). 본인 계정으로 서랍 담은 시각을 `matched_at` 앞으로 당겨 시험 → SENT·메일 수신 확인. EC2에서 `run-job.sh`는 `sudo bash`(ssm-user 권한 없음). 첫 실행 전에 대상 수를 SELECT로 보고, `run-job.sh notify-recalls`를 손으로 한 번 돌려 받은 메일·`job_run`·`notification` 확인. 그다음 root crontab에 `0 0 * * * bash /opt/alkkuni/deploy/run-job.sh notify-recalls >> /opt/alkkuni/logs/cron-notify-recalls.log 2>&1`(UTC 00:00 = KST 09:00)
      - [x] (첫 09:00 실행 뒤, 2026-12-13) 09:00:21 cron 실행 SUCCEEDED(47ms, 대상 0, 04:30 `recall` 먼저 성공), `notification`은 시험 1건 SENT뿐. batch 컨테이너 106MiB 약 1초, 남은 메모리 최저 약 470MiB, swap 36→43MiB. `rules.yaml` job-missing에 `notify-recalls` 추가(`chore/notify-recalls-followup`)
        - 컨테이너 7일 추세(2026-12-07~13, working set): api는 배포마다 약 500MiB에서 시작해 반나절~하루 오르다 580~600MiB에서 평평(누수 아님, 힙 상한·힙 밖 메모리를 다 잡은 뒤 돌려주지 않는 모양. 12-08의 538MiB는 오르던 중 값). web 80~118MiB. alloy 150~176MiB로 평평하지만 한도 192m와 16MiB 차이라 256m로 올렸다(같은 PR, 손 배포: 앱 EC2 `/opt/alkkuni-alloy`에서 `docker compose --env-file /opt/alkkuni/.env --env-file .env up -d --wait`). api 한도(640m)는 평시 재시작이 나면 다시 본다
      - [ ] (③ 머지 뒤 프론트) `/my/alerts` "발송 준비 중" 배지, `/login`·메인 "회수 알림" 준비 중 문구 걷기, `/terms` 2조
    - [x] ④ 관리자 검수(`feat/admin-recall-review`, 2026-12-12, 설계 `docs/superpowers/specs/2026-12-12-admin-recall-review-design.md`): `GET /api/admin/recalls?status=PENDING_REVIEW|NO_MATCH|LINKED`, 후보 `accept`·`reject`, 회수 `unlink`. V31 `admin_audit_log`(INSERT만, 회원 FK 없음, 변경과 같은 트랜잭션)
      - 권한: `/api/admin/**` `hasRole("ADMIN")` + 서비스 `@PreAuthorize`. 관리자 세션은 30분 무활동·로그인 유지 무시·최대 1일(`LoginSessionPolicy`)
      - 연결 해제는 그 짝을 후보 `REJECTED`로 남기고, `RecallMatcher`가 거절된 짝은 번호가 같아도 다시 자동 연결하지 않는다. 이미 보낸 메일은 되돌리지 않는다(대기 알림은 발송 직전 정리에서 지워진다)
      - 회수 행을 `FOR UPDATE`로 잠그고 판단한다. 이미 처리된 건 409 `ADMIN_ALREADY_PROCESSED`
      - PR #95 `/code-review`(Important 2 고침): ① 04:30 수집이 잠그지 않고 읽은 회수를 모든 칼럼 UPDATE로 저장해, 그사이 관리자가 확정한 연결을 옛 값으로 되돌릴 수 있던 것 → `Recall`에 `@DynamicUpdate`(수집은 매칭 칼럼을 바꾸지 않는다). ② 연결 해제 뒤 맞는 제품에 다시 연결해도 FAILED 알림이 남은 회원에게 새 알림이 안 생기던 것 → 해제 때 그 회수의 FAILED 알림을 지운다
      - 남는 한계: 잘못 연결된 제품 때문에 이미 SENT된 회원은 다시 연결해도 메일을 다시 받지 않는다(같은 회수를 두 번 보내지 않는다). 받은 메일의 제품명이 틀렸을 수 있다. 잘못된 자동 연결로 메일이 나간 일이 생기면 그때 따로 안내한다
      - Nginx `/admin` IP 제한은 넣지 않았다(사용자 결정 2026-12-12: 실제 보호는 API 권한, 집 IP가 바뀌면 잠김). 5~6주차 관리자 운영 도구 때 다시 본다
      - [x] (배포 뒤, 직접, 2026-12-13) V31 적용 확인, 운영 DB `UPDATE member SET role = 'ADMIN'` 뒤 로그아웃·재로그인(권한은 로그인 때 세션에 들어간다). 소셜 계정마다 회원이 따로라 관리자는 구글 계정 하나만 둔다(사용자 결정: 털릴 입구를 하나로)
      - [x] (프론트, 별도 PR) `/admin/recalls` 한 화면: 탭 검수 대기·후보 없음·연결됨, 수락·거절·연결 해제(확인 창), `role`이 ADMIN이 아니면 메인으로, noindex. 아이패드 가로 1180px 기준(프론트 PR #46 2026-12-13 배포, 아바타 메뉴 ADMIN 전용 "관리자" 링크 프론트 PR #47 2026-12-14 배포)
      - [x] (프론트 배포 뒤) 검수 대기 18건 처리(2026-12-14): 연결 4(`CONFIRMED`)·후보 없음 14(`NO_MATCH`), 자동 연결 16은 그대로. 감사 로그 수락 4·거절 61. 연결한 4건(메타그린 슬림업 3·슬림 플러스 1)을 담은 회원이 0이라 다음 `notify-recalls` 대상도 0이다. 09:00 실행은 12-13·12-14 모두 SUCCEEDED(대상 0), 04:30 `recall`도 매일 SUCCEEDED(399건)
  - 관리자: 파싱 검수, 회수 매칭 검수, `collect_request` 수집 현황·수동 실행, 제품 이미지 URL·구매 링크 등록·수정(2단계에서 저장 구조만 만든 것). 화면은 Next.js `/admin`(아이패드 가로 기준)
- [ ] **5단계: 공개 배포**
  - CD 자동화(헬스 체크 실패 시 롤백), ~~백업·복구 훈련~~(3단계 앞으로 당김), 보안 체크리스트, 알림(Grafana Alerting → Slack ★ 항목, CloudWatch는 두 EC2 상태 검사만 → SNS → Chatbot → Slack)
  - 공개 후 1~2주: 사용자·비즈니스 대시보드

## 다음 할 일

0. sitemap 상세를 전체 제품으로 넓힐 때(프론트 PROGRESS "검색 엔진 공개" 2차): `GET /api/products/sitemap`은 상한 없이 한 번에 준다. sitemap 한 파일 한도가 5만 URL인데 전체가 46,735개라 여유가 3천여 개뿐이다. 넓히는 PR에서 API에 페이지를 넣고 프론트는 `generateSitemaps`로 파일을 나눈다.

1. 수집 배치 공통
   - Spring Batch는 쓰지 않는다. 배치 작업은 `alkkuni.job=...`으로 켜는 `ApplicationRunner`(한 번 실행 후 종료)로 만들고, 매일 실행은 EC2 cron이 맡는다. 재시작·청크가 필요해지면 Spring Batch 도입
   - 실행 잠금은 `JobLock`(advisory lock, 출처별 키). 새 배치 작업도 `jobLock.withLock(출처)`로 감싼다
   - 날짜는 주입한 `Clock`(Asia/Seoul)으로 계산한다. `LocalDate.now()`를 직접 쓰지 않는다
   - (배포 때) `alkkuni.job` 값에 오타가 있으면 아무 작업도 안 하고 정상 종료한다. cron 명령을 만들 때 "성공 로그가 없으면 알람"으로 잡는다
   - 운영 원본 저장은 S3(`S3RawStore`, `alkkuni.raw-store.type=s3`). 로컬·테스트는 `LocalRawStore`(기본값)
   - (배포 때) V14 적용 뒤 `alkkuni.job=mark-export`를 한 번 돌린다. 그 전까지 기존 제품은 모두 국내용(false)으로 보인다. 판정 규칙(`ExportName`)을 바꿀 때도 이 작업만 다시 돌린다
   - (배포 때) V15 적용 뒤 `alkkuni.job=link-categories`를 한 번 돌린다. 그 전까지 기존 제품은 카테고리가 없다. 판정 규칙(`FunctionalCategory`)을 바꿀 때도 이 작업만 다시 돌린다
   - (배포 때) 브랜드 사전 마이그레이션(V13 이후 사전 수정 포함)을 적용한 뒤 `alkkuni.job=link-brands`를 한 번 돌린다. 적재 때 연결은 원본·판정 버전이 바뀐 제품만 타서, 이미 적재된 제품은 이 작업으로만 `brand_id`가 채워진다
   - 다음 브랜드 사전 마이그레이션은 브랜드 이름 오타가 보류(NULL)로 묻히지 않게, 표기 값을 임시 테이블에 넣고 "이름이 있는데 `brand`에 없으면 `RAISE EXCEPTION`"을 먼저 검사한다. V13은 스크립트로 대조해 문제없어 그대로 둔다
   - 판정 규칙을 바꾸면 `IngredientAmountParser.VERSION`을 올리고 초기 적재를 다시 돌린다. upsert는 원본 해시와 `product.parser_version`이 모두 같을 때만 건너뛰므로 다시 적재가 곧 재판정이다(`REVIEWED`는 `applyParse`가 지킨다). 운영 첫 적재 전까지는 버전을 올리지 않아도 된다
   - 파서: 최종제품 표기 변형 때문에 성분명이 `제품성`, `… (최종 제품)`으로 들어간 행이 있다. `finalProduct` 표시 제거가 `최종제품`만 지운다
   - 회수 매칭(4주차): `recall`에 `product_id`·`match_status`를 추가한다. 실제 목록 399건 중 건강기능식품은 30건(유형 빈 값 39건 포함 여부는 매칭 때 확인), 신고번호가 있는 건 205건
   - 네트워크 오류 재시도는 넣지 않았다. 매일 스케줄이 다음 날 다시 받는다. 초기 적재처럼 길게 도는 작업에서 문제가 되면 추가
   - API 목록에서 사라진 제품 6건이 갱신되지 않고 남았다(2026-11-07 기준, 신고일 NULL로 구분된다)(삭제 대사는 전체 대사 과제)
   - 네트워크 오류로 초기 적재가 중간에 멈춘 적이 있다(2026-11-07, 3페이지 `IOException closed`). 다시 돌리면 처음부터 받는다. 운영 첫 적재에서 또 끊기면 페이지 재시도를 넣는다
2. 성분 정규화: 1일 함량·단위 통일은 끝남(`daily_amount`). 남은 것은 성분 사전
   - 합의한 방식: `IngredientName.normalize` 키 → `ingredient_alias`(키 → `ingredient_id`) → `ingredient`(대표 이름). 대표 이름은 식약처 건강기능식품 기준·규격 고시 명칭(출처 확인). 사전 초기 데이터는 Flyway로 넣고, 사용자가 CSV 표로 먼저 검토한 뒤 SQL로 확정한다
   - 연결은 판정 버전(`VERSION`)과 분리한다. 사전을 고칠 때마다 식약처 API로 재적재하면 호출 한도에 걸리므로 `link-ingredients` 작업이 DB만 읽어 다시 연결한다
   - 기준 성분이 다른 것은 합치지 않는다(`진세노사이드 Rg1, Rb1 및 Rg3의 합` ≠ `Rg1과 Rb1의 합`)
   - 사전 검토 뒤 V7을 고치면(머지 전) 로컬은 `DELETE FROM flyway_schema_history WHERE version = '7'`, `DROP TABLE ingredient_alias`, `ALTER TABLE ingredient DROP COLUMN iu_per_mg, DROP COLUMN english_name, DROP COLUMN display_name`(CHECK 제약은 칼럼과 함께 지워진다), `UPDATE product_ingredient SET ingredient_id = NULL`, `DELETE FROM ingredient` 후 api를 띄워 V7을 다시 적용하고 `link-ingredients`를 돌린다. 초기화 SQL은 자동 모드 권한에 막혀 사용자가 `!`로 실행한다. 사전·V7은 `data/dict-tools/`(로컬 전용, README에 실행 명령)로 다시 만들고 손으로 고치지 않는다. 머지 뒤 사전 수정은 V8 이후 새 마이그레이션 + `link-ingredients`
   - `U`·`FU`(피브린용해효소 약 130행), 비타민A·E의 IU는 여전히 `daily_amount` NULL. `ingredient.iu_per_mg`에 값을 넣으면 `link-ingredients`가 IU 행을 다시 계산한다
   - 연결 안 된 상위 키는 `link-ingredients` 로그에 20개 나온다. 대부분 파서 조각(`최종제품`, `규격`)이나 원료명(`홍삼`, `EPA및DHA함유유지`)이라 사전보다 파서·검수 대상
   - 1일 함량을 알 수 없는 행 약 1,950건 중 약 940건은 분모가 `/g`인데 섭취방법에 중량이 없다(`1일 2캡슐`). 식약처 다른 API에 1회 중량·내용량 필드가 있는지 조사, 없으면 관리자 검수 대상
   - 정함(2026-11-06, 11-05 "추정" 표시를 바꿈): `UNVERIFIED`·`UNREADABLE`(분모를 확인하지 못한 값)은 "표시 기준량" 배지를 단다. 추정 비율(원료 제외 제품의 77%)을 줄이는 개선은 따로 시간을 들여 한다
   - 검수(`REVIEWED`) 제품은 원문이 같으면 성분 행을 다시 쓰지 않아 섭취방법이 바뀌어도 `daily_amount`가 그대로다. 관리자 검수 흐름을 만들 때 같이 본다
3. 공개 API 공통
   - 검색 API에서 확인한 것(2026-11-07): 함량순·`dailyAmount`는 같은 제품의 같은 성분 행 중 가장 큰 값 하나를 쓴다(비교 API에서 합산 규칙을 정하면 검색도 맞춘다). 한 성분 안에서도 단위가 섞여 있다(엽산 `mg DFE` 2,792행·`mg` 1,700행, 비타민 A `mg RAE`·`mg RE`·`mg`). 함량순은 단위를 보지 않고 숫자로만 정렬하므로 성분별 목록 API 전에 환산 또는 단위별 분리를 정한다
   - `아연` 함량순 1위가 `원기정 셀렌효모` 90mg이다(상한 35mg). 함량순 상위 의심 값 검수는 관리자 검수 흐름에서 본다. 검색 응답에 `basisCheck`·`parseStatus`를 내보내 화면이 "표시 기준량" 배지와 검수 대기 경고를 달 수 있게 했다
   - 2자 검색은 같은 쿼리를 반복하면 느려진다(2026-11-07 실측). PostgreSQL이 6번째 실행부터 검색어를 보지 않는 범용 계획(generic plan)으로 바꿀 수 있는데, 그 계획이 2자에도 GIN을 써 인덱스 전체(46,255건)를 훑는다. `아연` count 42ms → 62ms. 3자 이상(`루테인`)은 어느 계획이든 5~6ms. 응답이 60초 캐시되고 차이가 20ms라 지금은 두고, 운영에서 느리면 JDBC URL `prepareThreshold=0`(모든 쿼리에 적용) 또는 2자 검색만 다른 SQL로 나누는 것을 본다
   - 검색 남은 비용(2026-12-03 부하 테스트 뒤): 개선 후에도 검색 CTE가 DB 시간의 64%이고, 20 RPS에서 db CPU가 코어 1개(98%)를 채운다. 운영 복원본 "아연" 186ms 중 제품명 `ILIKE` 전체 스캔 약 60~70ms(2자라 trigram 불가), 걸린 12,503개의 정렬 키(`word_similarity`·판매 추정 CASE) 계산 약 63ms. 후보: 성분 이름 검색 첫 페이지 결과 캐시(배치 뒤 비움), 정렬 키를 배치에서 칼럼으로 미리 계산. 검색어가 성분이면 이름 검색을 건너뛰는 안은 이름에만 성분명이 있고 성분표에서 빠진 제품이 사라져 보류. 새 한계 RPS는 스트레스 테스트로 잰다
   - 부하 테스트 뒤 개선 후보(2026-12-05. 검색 페이지 캐시를 먼저 골랐다. 전후를 같은 시나리오로 잰다)
     - web 렌더링 상한(2026-12-06 측정 뒤): 검색 캐시로 DB는 비었지만 페이지 한계는 그대로다. 후보는 렌더 결과 자체 캐시(백엔드 응답이 아니라 화면), web 프로세스 2개(nginx가 둘에 나눠 주는지 먼저 확인 — 지금은 이름을 10초마다 다시 찾는 방식). 고르기 전에 web 이벤트 루프 지연을 재서 추정을 확인한다
     - ~~검색 페이지 캐시~~(프론트 PR #31, 2026-12-06 측정: db CPU 절반 이하·중앙값 8배, 한계는 그대로): 페이지 시나리오 요청의 70%가 검색(40)·상세(30)인데 둘 다 web 서버 캐시가 없다(`/explore`·메인 카드·사전·통계·소식만 `use cache`). 검색에 `/explore`와 같은 몇 분짜리 캐시를 붙이면 web 렌더링과 DB 호출이 함께 준다. 수집기 측정에서 상세는 쌌다(10 RPS에서 web CPU 16%·p95 29ms). 테스트 검색어가 20개 남짓이라 그대로 재면 거의 다 캐시에 걸리므로 검색어 분포를 넓힌 시나리오로 잰다
     - api 쪽 DB CPU: 위 "검색 남은 비용"의 결과 캐시·정렬 키 미리 계산. api 직접 호출 한계(20~25 RPS)를 올리는 쪽이다
     - DB 분리(RDS)·인스턴스 키우기는 그다음이다. 페이지 한계는 web 단일 스레드 쪽이라 DB를 빼도 크게 오르지 않고, api 25 RPS에서 db가 이미 139~152%라 vCPU 2개짜리로 옮겨도 200%까지만 는다
     - `ANALYZE product`가 배치 동시 실행 중 평균 36.3초(10회)였다. CPU 경합 중 값이라 단독 실행 시간부터 잰다
     - web 메모리: 서로 다른 상세 9,000개를 부르는 동안 67 → 104MiB로 계속 올랐고(한도 256MiB) 멈추는 지점은 못 봤다. 검색 엔진을 열기 전이나 소크 테스트 때 전체 id 한 바퀴로 본다
   - 과부하 때 죽지 않게(2026-12-03 부하 테스트): 1차 측정 20 RPS에서 커넥션 대기 요청이 Tomcat 스레드 약 200개에 쌓여 api(640MiB)가, API 지연으로 web(256MiB)이 각각 cgroup OOM으로 죽었다. 한계를 넘으면 느려지는 대신 일부만 거절하도록 Tomcat 최대 스레드·Hikari `connectionTimeout`(기본 30초)을 줄이는 것을 본다. 검증: 한계 위 RPS에서 재시작 0, 초과분은 503
   - 공개 조회 API 성공 응답에는 `Cache-Control: public, max-age=60`을 붙인다(검색과 같은 방식, PLANNING.md "캐시")
   - 상세 API의 회수 이력은 신고번호가 정확히 같은 건만 붙는다(로컬 건강기능식품 회수 30건 중 12건). 나머지 18건(번호 없음 13, 번호가 우리 DB에 없음 5)은 회수 매칭(검수) 때 `recall.product_id`로 붙이고 상세 조회도 그 기준으로 바꾼다. 회수 날짜는 수집하지 않아 응답에 없다. 같은 회수가 사유만 달리 두 번 올라온 건이 있어(프로폴리스) 화면이 구분하려면 I0490의 등록일 칼럼 수집이 필요하다
   - 인증 오류 형식(PR #17 리뷰 숙제, `feat/social-login`에서 처리): `UNAUTHORIZED`(401)·`FORBIDDEN`(403, CSRF 실패 포함) 코드를 추가하고 `AccessDeniedException`·`AuthenticationException`이 500이 되지 않게 했다. 이메일은 유니크가 아니라(제공자별 따로 가입) UNIQUE 위반 로그에 이메일이 찍힐 자리는 없다. `@ResponseStatus` 예외는 아직 없어 그대로 둔다
   - 오류 응답 캐시 헤더가 바뀌었다(`feat/social-login`): 전에는 `Cache-Control`이 없었고, 이제 Spring Security 기본값 `no-cache, no-store, max-age=0, must-revalidate`가 붙는다. 성공 응답의 `public, max-age=60`은 그대로다(컨트롤러가 정한 값은 덮지 않는다)
4. 배포 준비: 단계·출처는 `docs/guide/deploy-prep.md`(로컬 전용). 도메인·SES 도메인 인증·ACM·세 제공자 운영 URI는 끝남(2026-11-06)
   - 남은 것(직접): KIPRIS 상표 확인, 개인정보처리방침·약관 초안
   - ACM 인증서 만료가 2026-12-27이다. CloudFront에 연결한 뒤 자동 갱신 자격(인증 CNAME 유지)을 확인한다
   - SES 발신 주소는 `notifications@kuromi.click`(테스트 발송 확인). 설정값 `alkkuni.mail.from`에 쓴다
   - 네이버는 동작하는 서비스 URL로 검수를 받아야 해서 3단계(인증) 뒤에야 신청할 수 있다. 공개가 늦어질 수 있는 유일한 외부 대기
   - 리다이렉트 주소(`feat/social-login`): 운영 `alkkuni.auth.base-url`을 `https://kuromi.click`으로 고정해 요청 Host에 기대지 않는다. Nginx가 `X-Forwarded-Proto: https`를 넘기고 `forward-headers-strategy: native`로 쿠키에 `Secure`가 붙는다
5. 기본 배포 뒤 남은 것(2026-11-18). 기본 배포는 "완료"로 옮겼다
   - batch CPU 제한(`cpus:`)은 보류(PR #42 리뷰). 적재 중 검색 타임아웃은 batch와 db가 함께 바빠서였고, batch만 막아도 batch가 db에 시키는 쿼리 부하는 그대로라 효과가 불확실하다. 매일 증분은 몇 분짜리다. 낮에 큰 작업을 돌리게 되면(4단계 관리자 수동 실행) `cpus` 제한 전후 검색 시간을 재서 정한다
   - jar 레이어 분리 전후 ECR push 크기 측정(PR #36에서 미룸)
   - 쓰지 않는 기본 VPC(172.31) 삭제(콘솔)
   - 원본 보호 비밀 교체는 값 하나라 SSM·CloudFront를 바꾸는 사이 잠깐 403이 난다. 필요해지면 map에 옛 값·새 값을 둘 다 둔다(지금은 안 함). 교체 뒤에는 배포를 한 번 돌려 nginx가 새 값을 렌더링하게 한다
   - 부하 테스트를 다시 할 때: 발생기가 VPC 사설 IP(10.x)로 대상 nginx를 부르면 이제 403이다. k6 요청에 `X-Origin-Verify` 헤더를 붙이거나 테스트 EC2의 SSM 값으로 같은 비밀을 쓴다
   - 수출용 판정(`ExportName`)이 "일본 FFC" 표기를 못 잡는다(2026-12-14 회수 검수 중 발견, `메타그린 슬림업(일본 FFC)`이 국내용). 규칙에 넣고 `alkkuni.job=mark-export`를 다시 돌린다. 메인 작업 뒤
   - 관리자 배치 수동 실행(2026-12-17 목록에 올림, 메인 작업 뒤): PLANNING "관리자 운영 도구" 설계대로 API는 `job_run`에 요청 행만 쓰고(V17 주석의 `REQUESTED` 상태·요청자·요청 시각 추가, `started_at` NOT NULL 풀기) EC2 cron이 1분마다 집어 `run-job.sh`를 부른다. 그전에는 EC2에서 `run-job.sh <job>`을 직접 돌린다. 검증: 관리자 버튼 → 1분 안에 `RUNNING` → `SUCCEEDED`와 건수, 같은 작업이 겹치면 실행 잠금으로 막히는지
6. 1일 기준값 나머지(2026-11-09 계획)
   - 상한을 넣지 않은 기능성 원료: 프로바이오틱스 수·폴리감마글루탐산(개별인정형이 고시 최고량을 정상으로 넘음), 실리마린·포스파티딜세린·크레아틴(고시가 고정량), 식이섬유(원료마다 최고량이 다름). 개별인정형 원료 최고량을 따로 수집하게 되면 다시 본다
   - 기준값 보류 성분: 조단백질(대두단백 외 원료도 같은 이름), 총 플라보노이드(프로폴리스, 충족 41%·중앙값 17mg이라 용도별 하한 확인 필요), 로사빈·소포리코사이드(고시 값이 추출물 양). `docs/daily-reference.csv`의 `note`에 이유

## 완료
- [x] CloudFront 원본 보호(PR #99·#100, 2026-12-16 배포, ADR-014): 남의 CloudFront 배포를 거친 요청은 `X-Origin-Verify` 비밀이 없어 Nginx 403. 운영 확인: 배포 뒤 5분 nginx 로그 `ra=` 외부 요청 64건(15.158.231.234 60건·3.172.65.210 4건)이 모두 AWS ip-ranges `CLOUDFRONT_ORIGIN_FACING`, 배포 헬스 체크 curl은 `172.18.0.1`(Docker 브리지 게이트웨이, 예외 대역이 필요했음을 확인)

- [x] 검색 목록 쿼리 개선: 관련도순·최신순은 한 페이지를 고른 뒤 그 20개에만 함량 LATERAL을 붙이고, 전체 건수는 목록 쿼리에 `count(*) OVER ()`로 붙여 검색 CTE를 한 번만 돌린다. 운영 복원본 "아연" 검색 DB 시간 571ms → 203ms(목록+건수, EXPLAIN 5회 중앙값, 2026-12-04 재측정. 처음 적은 350→186ms는 1회 측정에 건수 추정이었다), 테스트용 EC2 부하 테스트 20 RPS p95 1m0s(오류 97.76%) → 301ms(오류 0%) (PR #72, 2026-12-03)
- [x] 매일 수집 cron 운영 확인: 2026-11-20 새벽(UTC 11-19 19:00·19:30) `incremental`·`recall` 모두 `job_run` SUCCEEDED, 건수가 로그와 같고 I0030 커서가 2026-11-20으로 옮겨짐. 측정값은 작업 로그 2026-11-20
  - EC2 root crontab 두 줄(`docs/guide/aws-setup.md` 10단계가 로컬 전용이라 원문을 여기 남긴다):
    `0 19 * * * bash /opt/alkkuni/deploy/run-job.sh incremental >> /opt/alkkuni/logs/cron-incremental.log 2>&1`
    `30 19 * * * bash /opt/alkkuni/deploy/run-job.sh recall >> /opt/alkkuni/logs/cron-recall.log 2>&1`
    `0 0 1 * * bash /opt/alkkuni/deploy/run-job.sh production >> /opt/alkkuni/logs/cron-production.log 2>&1` — EC2가 UTC라 UTC 1일 00:00 = KST 1일 09:00. KST 새벽(UTC 전날 밤)으로 하면 "달의 마지막 날"을 cron 식 하나로 못 적는다. 1분짜리 가벼운 작업이라 낮에 돌아도 된다
- [x] batch 실행 기록 `job_run`(V17): `JobLock.withLock`이 모든 작업의 실행을 RUNNING → SUCCEEDED/FAILED로 남기고, 수집 작업 3개(`initial-load`·`incremental`·`recall`)는 처리·변경 건수도 남긴다. 성공·예외·잠금 실패·Error·연결 끊김 테스트 (PR #43, 2026-11-18)
- [x] 기본 배포: Dockerfile·운영 compose·Nginx, `ci-cd.yml` 배포 job(OIDC, `main`만), `deploy.sh`(Parameter Store로 `.env`, healthy 확인, `.prev/` 자동 롤백), S3 `RawStore`, 운영 첫 적재 46,401건과 메모리 실측, `ANALYZE product` 단축(V16), api 연결 JIT 끔, 기본 배포 마무리 (PR #37~#42, 2026-11-16~18). 측정값은 작업 로그 2026-11-18
- [x] 수출용 제품 판정(`ExportName`, V14 `export_only`, `alkkuni.job=mark-export`, 로컬 2,608개), 응답 `exportOnly`, 검색·성분별 목록 기본 정렬에서 국내 제품 뒤로와 `market` 필터, 브랜드 목록 국내·수출 수, 로컬 실제 데이터로 확인 (PR #33, 2026-11-13)
- [x] 제품 응답(검색·목록·비교·상세)에 `brand`, 검색어가 브랜드 표기면 그 브랜드 제품을 더하고 `matchedBrand`, 성분별 목록 `brand=` 필터, 브랜드 목록 API(`GET /api/brands`, 제품 수 순), 로컬 실제 데이터로 호출·응답 시간 확인 (PR #32, 2026-11-12)
- [x] 비교·목록·상세 응답 함량 행에 `referencePercent`·`meetsReference`·`exceedsUpperLimit`, 성분에 기준값(`referenceAmount`·`referenceUnit`), 기능성 원료 23개 상한(V12, I2710 고시 최고량), 로컬 실제 데이터로 세 API 호출 확인 (2026-11-09)
- [x] 성분별 제품 목록 "기준 충족" 필터(`meetsReference`), 성분 목록 API에 `referenceAmount`·`referenceUnit`, 로컬 실제 데이터로 호출·응답 시간 확인 (PR #25, 2026-11-09)
- [x] 제품 상세 API(`GET /api/products/{id}`, 성분표 원문 순서, 기능성·주의사항, 신고번호 일치 회수 이력), 로컬 실제 데이터로 호출 확인 (PR #22, 2026-11-07)
- [x] 제품 비교 API(`GET /api/products/compare?ids=`, 2~3개, `PRODUCT_NOT_FOUND`), 로컬 실제 데이터로 호출 확인 (PR #21, 2026-11-07)
- [x] 제품 검색 API(`GET /api/products?q=&sort=&page=&size=`, `ProductSearchRepository` 네이티브 SQL, `ApiException`, V9 trigram 인덱스), 로컬 실제 데이터로 호출 확인 (PR #20, 2026-11-07)
- [x] 수집 칼럼 추가(V8 `form`·`reported_on`·`functional_materials`·`functionality`·`precautions`), 로컬 재적재로 46,249건 갱신 확인 (PR #19, 2026-11-07)
- [x] 성분 사전(V7, 성분 215개·키 424개, 영문명·표시명)과 연결(적재 시 + `link-ingredients`), 비타민 D IU 환산, 로컬 연결률 98.6% (PR #18, 2026-11-05)
- [x] 공통 응답 형식 `ApiResponse`·`GlobalExceptionHandler`, Spring 내장 에러도 같은 형식 (PR #17, 2026-11-05)
- [x] 1일 함량·단위 통일(`AmountUnit`, `Product.dailyAmount`, V6 `daily_amount`·`daily_unit`), 섭취방법으로 원료 판정, 로컬 재적재로 원료 제외 성분 행 98.8% 계산 확인 (2026-11-04)
- [x] 섭취방법 파싱과 분모 확인(`IntakeMethodParser`, V5 `basis_check`), I0030 건수 검사 완화(덜 받은 경우만 실패), 로컬에서 실제 API로 46,184건 재판정 확인 (PR #15, 2026-11-04)
- [x] I0490 회수 수집(`RecallCollectJob`, `RecallSnapshotApplier`, V4 `recall`), 로컬에서 실제 API로 399건 수집 확인 (PR #14, 2026-11-03)
- [x] I0030 `CHNG_DT` 증분 수집(`IncrementalCollectJob`, 초기 적재 끝에 커서 저장, `JobLock`), 로컬에서 실제 API로 실행 확인 (PR #13, 2026-11-03)
- [x] I0030 초기 적재(`InitialLoadJob`, `ProductUpserter`, 로컬 `RawStore`), 로컬 DB에 46,154건 적재 확인 (PR #12, 2026-11-02)
- [x] 식약처 API 클라이언트(batch `FoodSafetyClient`, `RestClient`), 실제 API 확인 (PR #11, 2026-11-02)
- [x] V2 마이그레이션(`product`, `ingredient`, `product_ingredient`, `ingestion_cursor`)과 core 엔티티 4개·enum 3개, api·batch `ddl-auto: validate` (PR #10, 2026-11-02)
- [x] 성분 함량 규칙 파서(`core`의 `IngredientAmountParser`)와 골든 테스트, 규칙 대상 194개 중 191개 정답(남은 3개는 원문 표기 오류) (2026-10-30)
- [x] 1주차 체크리스트: 멀티 모듈(PR #1), 로컬 DB·yaml 분리(PR #2), Flyway·Testcontainers(PR #5), CI(PR #6), CodeRabbit(PR #7)
- [x] CodeRabbit 연결(`.coderabbit.yaml`, 수동 리뷰), `@claude` 연동은 제외 (2026-10-29)
- [x] GitHub Actions CI(`ci.yml`), 브랜치 보호에 `build` 체크·대화 해결 필수 (2026-10-29)
- [x] Flyway `V1__enable_pg_trgm.sql`, Testcontainers 컨텍스트 테스트 3개 (2026-10-29)
- [x] 로컬 PostgreSQL `compose.yaml`·`.env.example`, api·batch yaml 공통/local/prod 분리 (2026-10-28)
- [x] 리뷰 문서 반영: `REVIEW.md`, PR 템플릿, `CLAUDE.md`·`PLANNING.md` 갱신 (2026-10-28)
- [x] `core` / `api` / `batch` 멀티 모듈 전환, Java toolchain 17 → 21, PR #1 머지 (2026-10-28)
- [x] `main` 브랜치 보호: PR 필수(승인 0명), 관리자에게도 적용, 강제 푸시·삭제 금지 (2026-10-28)
- [x] 서비스 주제 확정과 경쟁 서비스 조사 (2026-10-26)
- [x] 노션 설계 문서 v0.1, ADR-001~009 작성 (2026-10-26)
- [x] 데이터 스파이크 완료 (2026-10-27): 함량 추출률 80.8%, 정확도 78.5%, CHNG_DT 동작 확인, 회수 데이터 성격 확인, 상업 이용 조건 확인
- [x] 배포 준비(직접): 도메인 `kuromi.click`(Route 53), SES 서울 도메인·DKIM 인증과 테스트 발송, ACM `kuromi.click`·`cdn.kuromi.click` 발급(us-east-1, 만료 2026-12-27), 카카오·네이버·구글 운영 URI 추가, 구글 Search Console 소유권 인증 (2026-11-06)
- [x] 카카오 디벨로퍼스: 앱 생성("알꾼이"), 개인 개발자 비즈 앱 전환, 로그인 ON, 이메일 필수·닉네임 선택 동의, 로컬 리다이렉트 URI (2026-10-27)
- [x] 구글 OAuth: 프로젝트 `alkkuni`, 외부·테스트 중, 테스트 사용자 1명, 범위 `openid`·`email`·`profile`, 로컬 리디렉션 URI (2026-10-27)
- [x] 네이버 로그인: 앱 등록, 이메일 필수·별명, 로컬 Callback URL (2026-10-27)

## 미해결 질문

- [x] 2GB 메모리로 컨테이너 4개 운영이 가능한가 → 가능(2026-11-16 운영 첫 적재 실측). 피크 batch 381MiB, api 356MiB, db 254MiB, 남은 메모리 최소 337MiB, swap 4MiB, OOM 0회. 모자란 건 메모리가 아니라 CPU였다(적재 중 검색 타임아웃 2회)
- [ ] 무중단 배포를 할지 (2026-11-13 제기, 5단계 공개 배포 전에 정함). 지금 방식(`up -d --no-deps api`)은 새 api가 기동하는 동안 Nginx가 502를 낸다. 공개 전이라 짧은 중단은 받아들인다. 판단 근거는 끊김 시간과 api 2개 동시 기동 메모리(640m×2, t4g.small 2GB). 끊김은 잼(PR #39 배포, 2026-11-16): Nginx 502가 15~16초, `api healthy` 17초. api 2개 동시 메모리는 아직 안 잼(api 피크 356MiB라 2개면 약 710MiB, 적재 중이 아니면 남은 메모리 973MiB 안). 하게 되면 서비스를 2개로 늘려 새 것이 healthy가 되면 기존 것을 내리는 방식(`docker-rollout` 등)이 변경이 가장 작다. api에 `container_name`·`ports`가 없고 Nginx가 Docker DNS를 10초마다 다시 조회해서 구조는 맞는다(기존 컨테이너를 내린 직후 10초 동안 옛 IP로 가는지는 확인 필요). 이때부터 마이그레이션은 옛 버전과 함께 돌아도 깨지지 않게 추가 → 다음 배포에서 삭제로 나눈다
- [ ] 배포 중 batch와 마이그레이션 순서 (2026-11-24, PR #59 `/code-review`에서 제기). `deploy.sh`는 `.env`를 새 `BATCH_TAG`로 먼저 바꾸고, Flyway는 그 뒤 api가 새로 뜰 때 적용된다. 그 사이(api 기동 약 17초~최대 3분)에 cron이 batch를 돌리면 새 엔티티에 있는 칼럼이 DB에 아직 없어 `ddl-auto: validate`에서 실패한다. 엔티티에 칼럼을 추가하는 PR마다 생기는 틈이다. 배포는 머지 때(낮)이고 cron은 새벽이라 겹칠 일은 드물고, 겹쳐도 그 회차만 실패하고 다음 날 다시 받는다. 고친다면 batch 실행 전에 api가 healthy이고 같은 sha인지 확인한다. 무중단 배포를 정할 때 같이 본다
- [ ] 소셜 계정 연결 정책 (같은 이메일 자동 병합 여부, MVP는 병합 안 함)
- [ ] 인앱 브라우저 소셜 로그인 대응 방식
- [ ] LLM 정규화의 사용 범위와 월 비용 상한
- [ ] CHNG_DT로 삭제된 품목이 어떻게 보이는지 (전체 대사로 대응)
- [x] ~~쿠팡 파트너스 최종 승인 기간 제한~~ 쿠팡 제외(2026-11-25 ADR-009)로 필요 없음.
- [ ] 서비스 이름 표기 통일: 노션 문서의 "알꾼" → "알꾼이"로 바꿀지
- [ ] 상표(KIPRIS) 확인 (도메인은 `kuromi.click`으로 확보, 2026-11-06)

## 작업 로그

### 2026-12-25 (Meta 수집기 차단, `fix/block-meta-webindexer`)
- 문제: Nginx 로그 약 하루치(12-24 20:24 KST부터)에 Meta AI 검색 수집기(`meta-webindexer`) 요청이 38,134건, 그중 38,095건이 `/explore?` 조합 주소였다. 이 속도면 한 달에 100만 건을 넘어 CloudFront 무료 요금제 기준을 혼자 넘길 수 있다. `robots.txt`의 `*` 규칙이 `/explore?`를 이미 막고 있는데도 왔다
- 고침: Nginx에서 이름이 `meta-webindexer`이고 경로가 `/explore`면 403. 제품 상세 등은 열어 둔다(AI 검색 봇은 막지 않는 2026-12-05 방침). 프론트 `robots.txt`에도 이름을 적는다(프론트 `fix/robots-meta-webindexer`)
- 기각: WAF 사용자 지정 규칙(문자열 조건이 CloudFront Pro 전용, 콘솔에서 확인), IP 차단(목록 관리가 필요하고 링크 미리보기까지 막힐 수 있음)
- 남는 것: 403도 CloudFront를 거치므로 요청 수는 바로 줄지 않는다. 배포 며칠 뒤 요청 수를 다시 센다. 이름을 바꿔 오는 수집기는 못 막는다
- 확인(로컬, 운영과 같은 `nginx:1.30.8-alpine` ARM, 64자 비밀): `nginx -t` 통과, 수집기의 `/explore`·쿼리·인코딩 경로·대문자 이름 403, 수집기의 상세·메인·robots.txt와 일반 브라우저·Googlebot·facebookexternalhit의 `/explore` 200

### 2026-12-16 (원본 보호 배포 실패 수정, `fix/origin-verify-map-hash`)
- PR #99 배포 실패: 새 nginx가 `could not build map_hash, you should increase map_hash_bucket_size: 64`로 기동하지 못하고 재시작을 반복해, deploy.sh의 reload가 실패하고 직전 배포(da29d95)로 자동 롤백됐다. 문자열 map 키 `"0:"+64자 비밀`(66바이트)이 ARM 기본 해시 버킷 64바이트를 넘었다. 로컬 검증 비밀이 9자라 못 잡았다
- 고침: 비밀 줄을 정규식 키 `"~^0:<비밀>$"`로 바꿈(해시 테이블 밖이라 길이 제한 없음, 대소문자 구분). 64자 비밀로 로컬 재확인: 기동·`nginx -t` 통과, 헤더 없음·틀림·대문자·앞 32자만·뒤에 덧붙임·`1:`·XFF 위조 403, 맞는 값·호스트 localhost 200, `reload_nginx` 0
- SSM 비밀과 CloudFront 헤더는 이미 넣은 그대로 쓴다(롤백된 옛 nginx는 헤더를 무시한다)
- 운영 확인(PR #100 배포 뒤, 사용자): nginx 로그 `ra=` 외부 요청은 모두 CloudFront 원본 대역(ip-ranges `CLOUDFRONT_ORIGIN_FACING`), 헬스 체크는 `172.18.0.1`. EC2 리눅스에서도 `curl localhost`가 브리지 게이트웨이로 찍혀 127.0.0.1만 예외였다면 배포가 실패했을 것이다

### 2026-12-16 (CloudFront 원본 보호, `fix/cloudfront-origin-verify`)
- 문제: 보안 그룹 80이 CloudFront prefix list 전체를 열어, 남의 CloudFront 배포가 우리 EC2를 원본으로 삼으면 우리 WAF(속도 제한·관리형 규칙)를 거치지 않는다. Nginx `limit_req`는 그대로 걸리지만 WAF 0겹이 빠진다
- 해결: 우리 배포만 원본 사용자 지정 헤더 `X-Origin-Verify`에 SSM 비밀을 붙이고, Nginx가 값이 다르면 server 단계에서 403(위치 매칭·호출 제한 전). 비교는 `map "$from_host:$http_x_origin_verify"`로 하고 `if`는 `return`만 쓴다
- 비밀을 설정 파일에 넣는 방법: nginx 공식 이미지의 템플릿(`/etc/nginx/templates/*.template` → envsubst)으로 마운트하고 `NGINX_ENVSUBST_FILTER`로 그 변수 하나만 바꾼다. 파일 이름은 `default.conf` 그대로 둬 deploy.sh의 파일 묶음·롤백(.prev)을 바꾸지 않았다. 템플릿은 기동 때만 렌더링되므로 deploy.sh의 reload를 "렌더링 스크립트 재실행 → `nginx -t` → reload"(`reload_nginx`)로 바꿨다. 덤으로 설정 문법 오류가 이제 배포 실패(롤백)로 드러난다
- 예외: 서버 안의 `curl localhost`(deploy.sh 헬스 체크, 프론트 deploy-web.sh의 robots.txt)는 Docker 포트 프록시를 거치면 127.0.0.1이 아니라 브리지 게이트웨이로 찍힐 수 있어(로컬 Docker Desktop `192.168.65.1`, EC2 리눅스는 확인 필요), 루프백과 Docker 기본 대역(172.16/12·192.168/16)을 실제 연결 주소(`$realip_remote_addr`)로 통과시킨다. `$remote_addr`는 real_ip 때문에 XFF 값이라 꾸밀 수 있다. 처음 계획(127.0.0.1만 예외)으로는 배포 헬스 체크가 403이 됐을 것이다. 프론트 스크립트에 헤더를 넣는 안은 두 레포 배포 순서가 묶여 뺐다. VPC(10.x)는 예외가 아니다
- 대가: Docker가 외부 요청까지 사용자 공간 프록시로 받는 구성이면 CloudFront 요청도 172.x로 찍혀 보호가 꺼진다(장애는 아님). 기본 iptables 구성은 원래 출발지를 보존한다. 접근 로그에 `ra=$realip_remote_addr`를 붙여 배포 뒤 확인한다(대시보드 정규식은 `rt=` 앞을 `.*`로 넘겨 영향 없음)
- PR #99 `/code-review`: IPv6로 들어온 요청은 docker-proxy가 받아 브리지 주소로 넘겨 예외에 걸린다(Important) → 포트를 `0.0.0.0:80:80`으로 IPv4에만 묶음. 비밀 헤더가 api·web으로 넘어감(Nit) → location마다 `proxy_set_header X-Origin-Verify ""`. map 키 대소문자 무시(Nit) → 비밀은 hex만이라고 명시. `/security-review`는 지적 0건
- 로컬 확인(nginx 1.30.8-alpine, 가짜 api·web, 외부를 흉내 낸 10.99.0.0/24 네트워크): `nginx -t` 통과, 렌더링된 파일에서 `$host` 등 nginx 변수 그대로. 외부 헤더 없음·틀린 값·빈 값·`1:` 위조·XFF `127.0.0.1` 위조 모두 403, 맞는 값 200(`/`·`/actuator/health`). 호스트 `curl localhost`(Docker Desktop은 `ra=192.168.65.1`)·컨테이너 안 127.0.0.1은 200. `reload_nginx`가 바뀐 템플릿을 반영했고, 템플릿 디렉터리가 없는 옛 설정에서도 스크립트가 0으로 끝난다(롤백 경로). 비밀이 없거나 빈 값이면 `compose config`가 실패한다

### 2026-12-14 (4단계 회수 알림 운영 확인, `chore/recall-review-progress`, PR #98)
- 검수 기준은 제조사다. 후보 순위는 제품명 유사도라 같은 이름의 다른 회사 제품이 올라온다. 다른 회사 제품에 잘못 연결하면 엉뚱한 회원에게 회수 메일이 가고 되돌릴 수 없어, 확신이 없으면 연결하지 않았다
- 식약처가 신고번호를 새로 받은 제품(예: 메타그린 슬림업 …273 회수, 우리 DB에는 2025-11 재신고 …282만 있음)은 같은 이름·같은 제조사면 새 번호 제품에 연결했다. 소비자는 신고번호를 구분하지 못하고, 알림 누락이 더 위험하다
- 같은 제품이 같은 사유로 소비기한(로트)마다 따로 공지되면(메타그린 슬림업 3건, 식약처 일련번호가 다름) 회수 행도 메일도 공지마다 따로 둔다(사용자 결정). 발송 때 회원·제품·사유로 묶는 안을 검토했지만, 공지마다 소비기한이 다른 독립 정보이고 지금 구조(`(member_id, recall_id)` 유니크)를 바꿀 만큼의 문제가 아니다

### 2026-12-14 (시스템 흐름 다이어그램, `docs/system-diagrams`, PR #97)
- 아키텍처와 주요 흐름 9개(로그인 → 서랍, 제품 조회, 이메일 확인, 탈퇴·연결 해제, 제품 수집, 회수 알림, 매칭 상태, 발송 상태, CI/CD)를 `docs/diagrams/`에 HTML로 정리했다. 목차는 `index.html`
- 원본은 같은 이름의 JSON이다. 고칠 때는 JSON을 바꾸고 archify 스킬로 다시 렌더링한다. 검사 산출물(`*.visual-check.*`)은 `.gitignore`로 뺀다
- 코드 동작은 바꾸지 않았다. 다이어그램은 2026-12-14 `main`(#96) 기준이라 흐름이 바뀌면 같이 고친다

### 2026-12-12 (4단계 ③ 회수 알림 발송, `feat/recall-notify`)
- 보내기 직전 다시 확인: `PENDING` 행을 만든 뒤(일시 오류로 다음 날 다시 보낼 때) 회원이 알림을 끄거나 서랍에서 뺄 수 있다. 상태를 하나 더 두는 대신 조건에서 빠진 `PENDING`을 지운다. 다시 조건을 채우면 유니크 충돌 없이 다음 날 다시 들어온다(사용자 결정)
- SES 발송기는 api 것을 옮기지 않고 batch에 따로 뒀다. core가 AWS SDK를 알면 안 되고, batch는 SES 발송 거부(`MessageRejected`·`BadRequest`, 그날 멈춤)와 일시 오류(다음 날 다시)를 갈라야 해서 예외도 다르다. 로그·예외에 주소를 남기지 않는 건 같다
- 실패 판정은 작업이 한다. `RecallNotifier`는 건수만 돌려주고, `NotifyRecallsJob`이 다 보낸 뒤 실패가 있으면 `job_run` FAILED로 남긴다(한 회원 실패가 다른 회원 발송을 막지 않게)
- 테스트 7개(Testcontainers): 보냄·문구, 조건 7가지 제외, 다시 돌려도 한 번, 보내기 전 끔·서랍 뺌이면 지움, 지금 주소로 보냄, 일시 오류 3번째 FAILED, SES 거부면 멈추고 PENDING 유지, 도중 탈퇴는 건너뜀. 확정 조건(`email_from_user`)을 일부러 빼면 실패하는 것 확인
- PR #94 `/code-review`(Important 3 모두 고침): SES 거부를 주소 문제로 보고 바로 FAILED로 끝내, 샌드박스가 안 풀린 채 돌면 모든 알림이 영영 안 가던 것 → 계정 문제로 보고 상태를 두고 그날 멈춤. SENT 저장이 발송과 같은 try에 있어 저장 실패를 발송 실패로 세고 다음 날 다시 보내던 것 → try에는 발송만. 발송 도중 탈퇴하면 실패 기록 UPDATE가 0행이라 예외로 나머지 회원 발송이 멈추던 것 → 건너뜀

### 2026-12-12 (4단계 ② 알림 이메일, `feat/recall-email`)
- 확인 메일을 api에서 보낸다. PLANNING이 api에 AWS SDK를 두지 않으려 한 것은 매일 도는 발송 스케줄러 얘기였고(메모리), 확인 메일은 사용자가 입력하는 순간 가야 해서 batch로 미룰 수 없다. 대신 SES 클라이언트를 첫 발송 때 만들어 발송이 없으면 SDK가 메모리에 오르지 않게 했다. SMTP(starter-mail)는 IAM 사용자 SMTP 비밀번호가 필요해 인스턴스 역할로 키 없이 보내는 지금 방식을 깨므로 쓰지 않았다
- 확인 링크는 로그인 없이 연다. 메일 앱이 연 브라우저엔 로그인·XSRF 쿠키가 없을 수 있다. 남의 토큰으로 확인하게 만들어도 바뀌는 건 토큰 주인의 계정뿐이라 CSRF 보호가 지킬 게 없다
- 발송 한도는 DB로 센다. 회원 호출 제한(Bucket4j)은 LOG_ONLY라 막지 않고, 메모리 버킷은 재시작하면 비워진다. 확인 메일은 남의 주소로 쏟아부으면 SES 평판(반송·불만률)이 바로 깎여 막아야 한다
- `alkkuni.mail.type`에 기본값을 두지 않았다. 운영에서 설정이 빠지면 로그 발송기(본문에 토큰)로 조용히 새지 않고 기동이 실패한다

### 2026-12-09 (배치 결과 지표·표, `feat/job-run-metrics`)

- `JobRunMetrics`가 `job_run`에서 작업별 마지막 성공·실패 시각과 마지막으로 끝난 실행의 결과·건수를 한 쿼리로 읽는다(`distinct on (job_name)`으로 마지막 끝난 실행, 같은 시각이면 id가 큰 쪽). 테스트 3개(Testcontainers): 기존 성공 시각, 실패 시각·실패 없음 0, 마지막 결과·건수·NULL 건수는 시계열 없음·RUNNING 무시. 처음에 새 테스트 2개 실패를 보고 구현
- 로컬 Grafana 13.2.7 + Prometheus에 운영과 같은 모양(`exported_job`)의 지표를 넣어 표 질의 6개 오류 0, 화면에서 성공·실패 색, 0을 "없음"으로, 26시간 넘은 recall 빨강, backup 건수 빈칸 확인
- `/code-review`(Important 0·Nit 5) 모두 반영: 표를 알림과 같은 매일 작업(incremental·recall·backup)으로 거름(한 번만 도는 initial-load·매달 production이 수백 시간 빨강으로 섞임), 한 번도 성공 못 한 작업은 빈칸 대신 빨간 "성공 없음", PLANNING "수집 파이프라인"에 이번 결정, 건수 칼럼을 `Number`로 받아 타입이 바뀌어도 지표 전체가 멈추지 않게, 종료 시각이 없는 끝난 행은 마지막 실행으로 보지 않음(DESC에서 NULL이 맨 앞, 테스트 추가). 로컬 화면에서 initial-load 제외·"성공 없음" 확인

### 2026-12-09 (계측 ②③ 운영 확인, `fix/alert-grouping`)

- 새벽 메모리(앱 EC2 available, Grafana Last 12 hours): 04:00~04:30 최저 약 465MiB, 12시간 최저 약 448MiB로 기준 300MiB를 넘어 ② 완료. 증분은 실제로 돌았다(15:33에 `time() - alkkuni_job_last_success_seconds{exported_job="incremental"}` 약 11.55시간 → 04:00쯤 성공). 예상(약 390)과 달리 배치 시각에 뚜렷한 하락이 없는 건 그날 증분이 짧게 끝났기 때문으로 보인다. 평시도 12-08 `free -m` 540이 아닌 약 450~480이다. 첫 적재처럼 무거운 배치에서는 다시 본다
- 알림 시험(12-08, 앱 EC2 alloy 22:33:19 KST 정지): 상태 기록은 Pending 22:34:31 → Alerting 22:36:31 → Normal 22:42:31, Slack 발생은 약 22:42(정지 뒤 약 9분). 새 그룹이면 Alerting 30초 뒤(22:37)여야 하는데 약 5분(`group_interval`) 늦었다. 장애 채널을 채널 하나로 묶어서(`group_by: [channel]`) 이미 살아 있던 알림(배포 때 울린 api 재시작 후보)의 그룹에 들어가 다음 5분 차례까지 기다린 것이다
- 해결: 장애 채널은 규칙별로 묶는다(`group_by: [channel, alertname, rulename]`). 채널 하나로 묶은 채 1m로 줄이는 첫 안은 그룹 안 알림이 바뀔 때마다 1분마다 전체를 다시 보내 휴대폰이 자주 울려(로거별 ERROR 로그) 버렸다(PR #88 리뷰). 규칙별 봉투 위에서 `group_interval`은 장애 기본 1m(복구·같은 규칙 두 번째 대상을 1분 안에), 로거별로 자주 바뀌는 api ERROR 로그만 라우트로 5m. `rulename`은 NoData 알림이 모두 `DatasourceNoData`로 이름이 바뀌어 섞이는 걸 막는다. 배치 채널은 그룹 하나·5m 유지. 대가로 앱 EC2가 통째로 죽으면 api 다운·바깥 접속 실패가 메시지 2개로 온다. 감지(평가 1분 + api 다운 `for: 2m`, 약 3분)는 오탐을 거르려고 그대로 둔다
- 로컬 확인(Prometheus·Loki·Grafana 13.2.7 + 가짜 Slack, 지표는 promtool push): api 재시작이 울린 상태(06:40:05 도착)에서 api 다운 Alerting 06:42:30 → Slack 06:43:01(31초). 같은 시각 NoData가 된 바깥 접속 실패도 따로 왔고, 배치는 작업 성공 없음 2건·작업 기록 없음이 한 메시지로 묶였다. (5m일 때) api 다운 복구는 06:43:30 Normal → 06:48:01 도착(마지막 발송 뒤 5분 차례). 1m·ERROR 로그 라우트로 바꾼 뒤 다시 시험: api 복구 07:05:02 → 복구 메시지 07:05:41(39초), ERROR 로그는 로거 A 07:02:42 도착 뒤 로거 B(07:03:44 발생)가 5분 차례인 07:07:42에 묶여 도착
- api 다운 알림의 alloy 명령에 `--env-file /opt/alkkuni/.env --env-file .env`와 `--wait`를 붙였다. `--env-file`이 없으면 compose가 DB 접속 변수를 못 읽어 오류가 나고, `--wait`가 없으면 재시작을 반복해도 명령은 성공으로 끝난다. 첫 적재 때 alloy 멈추는 PROGRESS 명령도 같이 고쳤다(PR #88 리뷰)
- CloudWatch 두 EC2 상태 검사 알림(③ 마지막 항목): 시험 중 함정 세 가지. ① Amazon Q는 같은 경보의 상태 변화를 기본으로 첫 메시지의 스레드 댓글로 달아 휴대폰이 울리지 않는다 → 채널에서 `@Amazon Q preferences` → "Display notification updates in main channel"(홍보·설문 수신 체크도 끔). ② 경보 생성 화면의 기간 기본값이 5분이라 그대로면 2/2 감지가 10분 걸린다 → 1분으로 지정(메시지의 데이터 포인트 간격으로 확인). ③ Slack 채널 알림 기본값이 멘션만이라 봇 메시지가 조용히 쌓인다 → `#alkkuni-장애`는 "모든 새 메시지". `StatusCheckFailed`는 세부 모니터링 없이 1분 단위로 무료, 경보 2개도 무료 한도 안

### 2026-12-08 (계측 ③ 알림·대시보드, `feat/monitoring-dashboards`, PR #87)

- `/code-review`(Important 0·Nit 5) 모두 반영, 로컬에서 가짜 Slack 수신기로 확인: ① 작업 성공 시각이 `finished_at` 마이크로초라 값에 소수점이 붙어 "+0000 UTC"가 KST로 안 바뀐다 → `floor`(로컬 실제 값 `…733.655886`으로 재현·확인). ② NoData일 때 사이트 장애 문장이 나간다 → 바깥 접속은 `noDataState: NoData`로 따로 울린다(Alerting이면 직전 알림이 마지막 정상 평가 때 문장을 그대로 들고 울린다, 로컬 확인), 작업 기록 없음은 라벨 없을 때 문장 분리. ③ 앱 EC2 지표가 끊겨도 api 다운이 약 7분 뒤에 울린다(remote write라 stale 표시가 없어 마지막 up=1이 5분 남는다) → 60초 안 샘플만 인정, Alloy 정지 뒤 약 2.5분에 Slack 도착 확인. ④ 묶음 메시지 제목에 복구된 알림이 "발생"으로 나온다 → 제목은 발생 건만 센다. ⑤ 성공 없음이 반올림 값으로 비교해 26.5시간부터 울린다 → 비교는 원값, 표시만 반올림
- 리뷰 확인 중 찾음: NoData가 된 규칙은 `alertname`이 `DatasourceNoData`로 바뀌어 Slack 제목·본문에 그렇게 나온다 → 규칙 제목(`rulename` 라벨)을 먼저 쓴다

### 2026-12-08 (계측 ② 모니터링 서버, `feat/monitoring-server`)
- 모니터링 EC2는 `monitoring/compose.yaml` 하나(Prometheus remote write 수신·Loki·Grafana·바깥 접속 Alloy). 배포 파이프라인을 두지 않고 손으로 받아 띄운다. 바꾸는 일이 드물고, 두 번째 SSM 배포 경로·IAM을 만드는 비용이 더 크다.
- 앱 EC2 Alloy는 앱 배포와 분리한 별도 compose(`deploy/alloy/compose.yaml`, 프로젝트 `alkkuni-alloy`)다. web처럼 `alkkuni_default` 네트워크에 external로 붙는다. 처음엔 `compose.prod.yaml`에 넣고 `deploy.sh`가 띄웠는데, PR #86 리뷰에서 설정만 바뀐 배포가 반영되지 않음·롤백에서 alloy가 안 돌아감·PR 전 sha 롤백 실패가 나왔다. 고치려면 `deploy.sh`가 매번 alloy를 다시 만들고 롤백·옛 compose까지 다뤄야 해서, 앱 배포 경로를 PR 전으로 되돌리고 떼어 냈다. 앱 배포가 수집을 끊지 않고 수집기 설정이 틀려도 앱 배포가 막히지 않는다. 대신 config를 바꾸면 손으로 다시 띄운다(모니터링 EC2와 같다, 드물다).
- 헬스체크(`/-/ready`)는 유지한다. 없으면 재시작을 반복하는 alloy도 `up --wait`를 통과했다(로컬 확인). 이미지에 curl·wget이 없어 bash `/dev/tcp`로 부른다. DB 접속 값은 앱 `.env`를 `--env-file`로 함께 읽는다(띄울 때 한 번).
- cAdvisor는 containerd 소켓·호스트 `/sys`·`cgroup: host`가 있어야 컨테이너별 지표가 나온다(없으면 `id="/"` 한 줄만). Postgres exporter는 앱 DB 계정을 그대로 쓴다(같은 서버·같은 `.env`라 새 계정을 만들어도 막히는 경로가 없다).
- `/code-review`(Important 4·Nit 4) 반영: deploy.sh 관련 4건(설정만 바뀐 배포 미반영, 롤백에서 alloy 안 돌아감, PR 전 sha 롤백 실패, 이미지 pull 순서)은 alloy를 별도 compose로 떼어 내 없앴다(위). 검색 API는 CloudFront 60초 캐시라 api가 죽어도 프로브가 200일 수 있어 `/actuator/health`로 바꿨다. Nginx 로그의 OAuth `code`·`state` 값을 Alloy에서 `***`로 가린다(Loki 14일 보관, 로컬 확인). 의도됨: `PG_DSN`에 비밀번호를 인코딩 없이 넣는 것(운영 비밀번호는 hex, 주석), 모니터링 EC2 포트를 0.0.0.0에 여는 것(경계는 보안 그룹, Tailscale IP는 서버마다 달라 고정하기 어렵다)
- 2차 `/code-review`(Important 1·Nit 5) 반영: ① 첫 로그인이 겹쳐 member UNIQUE가 깨지면 db 로그와 api 스택트레이스에 소셜 계정 ID(`Key (provider, provider_user_id)=(KAKAO, …)`)가 찍혀 Loki로 간다 → 모든 로그에서 `***`로 가린다(로컬 Loki 확인). ② 호스트·컨테이너 지표 instance가 컨테이너 ID라 다시 만들 때마다 시계열이 끊긴다 → `hostname: alkkuni-prod`(확인). ③ `run-job.sh`를 손으로 돌리면 TTY로 ANSI 색 코드가 붙어 레벨을 못 읽는다 → `run -T`. ④ Nginx 로그에 `X-Forwarded-For` 원본을 다시 남기고, 재시도로 urt가 여러 값일 때도 읽히게 LogQL 예시를 고쳤다. ⑤ Grafana 관리자 비밀번호는 처음 뜰 때만 적용된다고 주석
- 운영 확인(머지·배포 뒤): api 컨테이너 538.7MiB는 누수가 아니다. 힙 실사용은 70~235MiB이고, 나머지는 JVM이 미리 받아 둔 힙(committed)과 힙 밖(클래스·스레드·JIT)이다. api GC는 G1이 아니라 Serial이다(`gc="Copy"`·`"MarkSweepCompact"`, 컨테이너 1,792MB 미만이면 JVM이 고른다). 기동 직후 5분은 작은 GC 약 12회·큰 GC 2회(Spring·Hibernate·Flyway)로 정상, 이후 힙을 넓혀 첫 GC까지 약 10분 걸렸다. 평시 큰 GC 횟수와 `jvm_gc_pause_seconds_max`는 ③ 대시보드 2에 넣는다. GC 종류 변경은 운영 데이터에서 멈춤이 p95에 영향을 줄 때 다룬다
- 로컬 확인: 앱 Alloy → 로컬 모니터링 스택으로 api(up=0, 로컬 api는 컨테이너가 아니라서)·호스트·컨테이너 13개·`pg_up=1`·blackbox 2개 `probe_success=1`, Loki에 컨테이너 로그. Spring 형식 가짜 로그로 `level` 라벨과 스택트레이스 합치기 확인. 처음 뜰 때 7일 넘은 옛 컨테이너 로그는 Loki가 거부한다(무해). Docker Desktop은 `/`를 `rslave`로 못 붙여 로컬에서만 뺐다.

### 2026-12-07 (계측 ① 앱 계측, `feat/metrics`)
- 결정 근거는 노션 "모니터링·알림 구성" 끝 "2026-12-07 보완". 수집기는 Alloy 하나(push), Grafana가 DB에 붙는 경로(5432)는 SQL 대시보드 때까지 열지 않는다.
- 작업별 마지막 성공 시각을 api 지표로 낸 이유: batch는 한 번 돌고 끝나 Prometheus가 읽을 수 없고, 5432를 열지 않으니 Grafana가 `job_run`을 SQL로 볼 수도 없다. api가 1분마다 `job_run`을 집계해 게이지로 낸다. 알림은 `time() - 값`으로 걸어 실패·미실행(cron 누락, 서버 다운)을 함께 잡는다. 실패 기록만 있는 작업은 0을 낸다(시계열이 없으면 알림이 안 울려 처음부터 계속 실패하는 백업을 못 잡는다, PR #85 리뷰). `job_run`에 한 줄도 없는 새 작업은 여전히 시계열이 없어 ③에서 작업 이름별 `absent()` 규칙을 둔다. DB를 못 읽으면 직전 값을 둔다(그 장애는 헬스 알림이 잡는다).
- 백업은 batch가 아니라 셸이라 `JobLock`을 지나지 않는다. `backup.sh`가 EXIT trap에서 `job_run`에 SUCCEEDED·FAILED 한 줄을 쓴다. DB가 죽어 못 쓰면 성공 기록이 늘지 않아 같은 알림에 걸린다. trap을 버킷 확인보다 먼저 걸어 `.env`에 버킷이 없는 날도 FAILED가 남는다.
- 호출 한도 초과는 warn 로그가 회원마다 period에 한 번이라(PR #83 리뷰) 횟수를 셀 수 없어 카운터를 따로 둔다. `@WebMvcTest` 슬라이스에는 `MeterRegistry`가 없어 그때는 내보내지 않는 레지스트리에 센다.
- 테스트는 기본으로 지표 내보내기를 꺼서 `/actuator/prometheus` 테스트에 `@AutoConfigureMetrics`를 붙였다. 스케줄링은 test 프로필에서 끈다(`MonitoringConfig`). 켜 두면 1분 집계가 테스트의 insert와 겹치고, 캐시된 컨텍스트가 멈춘 DB를 계속 읽어 경고가 쌓인다.
- actuator 요청(Alloy 수집, Docker 헬스체크 15초마다)은 `http.server.requests`에서 뺀다(`MeterFilter.deny`). 요청 수·p95에 하루 수천 건이 섞이고 히스토그램 시계열만 늘린다.
- 운영 로그는 JSON으로 바꾸지 않고 기본 텍스트로 둔다. Alloy는 텍스트도 읽고(레벨은 정규식, 스택트레이스는 `stage.multiline`으로 ②에서 처리), 서버에서 `docker compose logs`를 사람이 바로 읽어야 해서다. 필드 검색이 실제로 필요해지면 `logging.structured.format.console` 한 줄로 켠다.

### 2026-12-07 (3단계 C 연결 해제 웹훅·탈퇴, `feat/unlink-withdraw`)
- 회원 삭제를 `MemberWithdrawService` 하나로 모았다. 탈퇴·카카오 웹훅·네이버 알림이 같은 삭제를 쓰고, 없는 회원은 아무 일도 안 해 여러 번 와도 결과가 같다(REVIEW.md "연결 해제 멱등")
- 세션은 Spring Session의 `FindByIndexNameSessionRepository`로 하나씩 지우지 않고 `DELETE FROM spring_session WHERE principal_name = ?`로 회원 삭제와 같은 트랜잭션에서 지운다. 저장소 메서드는 자기 트랜잭션을 써서 회원만 지워지고 세션이 남는 틈이 생긴다
- 탈퇴 때 카카오 연결 끊기는 우리 쪽 커밋 뒤에 부른다. 카카오가 느리거나 실패해도 개인정보 삭제가 되돌려지지 않고 DB 커넥션을 쥐고 기다리지 않는다(타임아웃 연결 2초·읽기 3초). 실패하면 카카오 "연결된 서비스"에만 남는다
- 네이버·구글은 탈퇴 때 제공자 토큰 폐기를 하지 않는다. 토큰을 저장하지 않기로 해서다(A의 "토큰 저장 위치는 C에서 정한다"의 답). 저장하면 암호화·갱신이 따라오고, 끊지 않아도 우리 쪽 정보는 이미 지워져 있다
- 카카오 웹훅은 처리 결과와 상관없이 200(카카오 요구), 검증 실패만 401. 네이버는 가이드 응답 표대로 성공 204·검증 실패 403. 네이버는 실패한 알림을 다시 보내지 않아 검증 실패를 warn 로그로 남긴다(값은 남기지 않는다)
- 네이버 `timestamp` 허용 범위는 앞뒤 5분. 재시도가 없어 정상 알림은 바로 오고 남는 건 시계 차이뿐이다. 길게 두면 가로챈 알림으로 그 사이 다시 가입한 회원을 지울 수 있다
- 네이버 가이드에 키·암호문·서명 예제 값이 없어, 테스트는 가이드의 Java 암호화·서명 예제를 그대로 옮겨 만든 값으로 복호화·검증을 확인한다
- PR #84 `/code-review`(Important 2 / Nit 4) 반영: CloudFront `/api/*`가 GET 요청의 `Authorization`을 원본에 넘기지 않아 카카오 웹훅을 GET으로 등록하면 늘 401 → 카카오 웹훅은 POST만 받는다(GET은 405). 같은 회원을 동시에 지우면(탈퇴 더블클릭, 탈퇴와 웹훅이 겹침) `deleteById`가 늦은 쪽에서 0행 삭제로 500 → 행 수를 따지지 않는 `DELETE FROM member`로 바꾸고 재현 테스트를 둠. Nit: 웹훅 컨트롤러에도 빈 어드민 키 검사. 보류: 네이버 `timestamp` 단위(초로 가정)는 첫 실제 알림으로 확인, 웹훅 경로 Nginx 제한은 PLANNING "보안 운영"의 결정대로 두고 사용자가 따로 정한다
- PR #84 `/security-review`: 신뢰도 8 이상 없음. 확인한 경로: 카카오 웹훅 위조(키 전체 상수 시간 비교 + `app_id`, 빈 키는 기동 실패), 네이버 위조·재전송(서명 확인 뒤에만 복호화해 패딩 오라클 없음, 5분 창), 탈퇴 CSRF·인가(세션 주체의 회원만, CSRF 예외는 웹훅 경로뿐), 탈퇴 회원의 다른 기기 세션(같은 트랜잭션에서 삭제), SQL은 모두 바인딩

### 2026-12-07 (서랍 카드 정보, `feat/drawer-card-info`)
- 결정(사용자, 프론트 시안 확인 뒤): 서랍 카드 둘째 줄은 "첫 성분 1일 함량 + 외 N종"(초안 6번), 프로필 카드에 로그인 제공자 표시. 제형·담은 날짜는 쓸모가 적어 뺐다
- 첫 성분은 성분표 첫 행이다. 기준치 대비 %가 큰 성분을 고르면 비타민이 유산균·기능성 원료를 늘 밀어내 제품의 주성분과 어긋난다. 헤모힘처럼 지표 성분(클로로겐산)이 먼저 나오는 제품도 있지만 원문 그대로라 틀린 말은 아니다
- 카드에는 상세처럼 "검수 대기"·"오류 의심" 배지를 달 자리가 없어, 틀릴 수 있는 함량(검수 대기 제품, 상한 2배 초과)은 응답에서 빼고 이름만 준다(REVIEW.md "틀린 함량을 보여줌")
- PR #82 리뷰(Important): 분모를 확인 못 한 함량(`basisCheck` UNVERIFIED·UNREADABLE·null, 원료 제외 제품의 77%)을 카드가 1일 함량처럼 보여줄 뻔했다. 숨기면 대부분 카드에서 함량이 사라져 검색 카드처럼 `basisCheck`를 싣고 "표시 기준량"을 붙이기로 했다
- 제공자를 알려 주는 이유: 계정을 합치지 않아(제공자별 가입) 다른 제공자로 들어오면 서랍이 비어 보인다. 회원당 제공자 계정이 하나라 `social_account.member_id` 인덱스로 한 번 읽는다(세션에는 회원 ID·역할만 두는 원칙 유지)

### 2026-12-07 (3단계 B 서랍, `feat/drawer`)
- 결정(사용자): 서랍 한도는 20개로 시작해 필요하면 늘린다. 목록은 사진·이름·브랜드만 두고 누르면 상세 화면. 판매가 끝난 듯한 제품도 담을 수 있게 하고 안내 문구를 단다. 문구는 "판매 중단"이라고 단정하지 않는다(판매 추정 정밀도 84%라 팔리는 제품에 틀린 말을 할 수 있다). 생산실적이 없으면 "최근 생산 실적이 없는 제품", 식약처 목록에서 빠지면(`DELETED`) "식약처 목록에서 빠진 제품"
- `DELETED` 제품은 새로 담지 않는다(404, 검색·상세에도 안 나온다). 이미 담긴 것은 목록에 남긴다. 회수 알림은 단종 제품에도 가야 해서다
- 한도는 회원 행을 잠그고(`SELECT … FOR UPDATE`) 센다. 동시에 담기를 눌러도 20개를 넘지 않고, 세션만 남은 탈퇴 회원은 같은 조회에서 401이 된다
- 담기를 `POST`가 아니라 `PUT /api/drawer/items/{productId}`로 했다. 같은 요청을 여러 번 보내도 결과가 같다(이미 담긴 제품은 한도가 차 있어도 204, 새 제품은 한도 초과 시 409)
- 로그인 뒤 돌아갈 화면: 로그인 시작 때 `?redirect=`를 세션에 두고 성공 때 프론트 주소 뒤에 붙인다. 프론트 주소 뒤라 다른 호스트로는 못 가지만 `//`·역슬래시·공백·제어 문자·비ASCII는 버린다(헤더 분리, 브라우저별 해석 차이)
- 배치 테스트 6개가 `TRUNCATE product`로 정리하다 새 FK에 막혀 정리 목록에 `drawer_item`을 넣었다. 운영 코드·스크립트에는 `TRUNCATE`가 없다(확인함)
- sitemap: Search Console "가져올 수 없음". 구글 sitemap 작성 문서 기준(5만 URL·50MB, UTF-8, 절대 URL, robots.txt 등록, canonical 일치)과 Googlebot UA 요청이 모두 맞아 sitemap은 그대로 두고 사용자가 삭제 후 재제출했다. nginx 로그로 Google의 실제 요청 여부를 확인 중

### 2026-12-06 (3단계 시작: 소셜 로그인, `feat/social-login`)
- 결정(사용자): 감사 로그는 4단계로. 이메일은 3단계에서 제공자가 준 값과 인증 여부만 저장하고(없으면 NULL, 가입·서랍은 됨), 직접 입력·확인 메일은 4단계 알림 설정 때 만든다. 직접 입력한 주소를 확인 없이 쓰면 오타로 알림이 사라지거나 반송률이 올라 SES 발송이 막힐 수 있어서다. 인앱 브라우저 구글 로그인은 프론트에서 처리한다(PLANNING.md "인증")
- 구글은 `openid`를 빼고 `email`·`profile`만 받는다. 세 제공자가 같은 OAuth2 사용자 정보 경로를 타서 회원 처리 코드가 하나다
- 세션에는 회원 ID와 역할만 둔다(제공자 응답을 직렬화하지 않는다). 주체 이름이 회원 ID라 웹훅·탈퇴 때 `SPRING_SESSION.PRINCIPAL_NAME`으로 세션을 지울 수 있다
- 세션 수명(사용자, 처음 30일 안을 PR #80 리뷰 뒤 바꿈): 기본은 3시간 무활동이면 끝·로그인 뒤 최대 1일·브라우저를 닫으면 끝, "로그인 유지"(`?remember=true`)는 로그인 뒤 7일. 로그인을 시작만 한 세션은 30분. 30일 쿠키는 쓸 때마다 늘지 않아 "마지막 요청 기준"이라는 설명도 틀렸었다(리뷰 Nit). 최대 수명은 Spring Session에 없어 필터로 본다
- PR #80 리뷰 반영: 회원 처리 예외(첫 로그인 콜백 동시 2회의 유니크 위반 등)가 콜백 주소 500이 되던 것을 로그인 실패(`?loginError=1`)로 바꿨다. 같은 경우 Hibernate가 `Detail: Key (provider, provider_user_id)=(KAKAO, …)`를 ERROR 로그로 먼저 찍어서, api JDBC 접속에 `logServerErrorDetail=false`를 넣어 모든 DB 오류 메시지에서 값을 뺐다(제약 이름은 남는다, 테스트로 확인). CSRF 쿠키 수명을 세션과 맞췄다
- `csrf.spa()`를 쓰지 않았다. 처음 붙였더니 쿠키 없는 첫 요청마다 공개 GET(`/api/stats`) 응답에 `Set-Cookie: XSRF-TOKEN`이 붙었다(테스트로 확인). CloudFront가 캐시하는 응답이라 토큰을 읽을 때만 만드는 처리기로 바꾸고, 쿠키는 `GET /api/me`가 만든다
- 비로그인 요청 저장(request cache)을 껐다. 켜 두면 `/api/me` 401마다 세션 행이 생긴다
- 네이버 이메일은 인증 여부 필드가 없어 이메일이 있으면 인증으로 본다. 카카오는 `is_email_valid`·`is_email_verified`가 모두 true일 때만

### 2026-12-06 (검색 페이지 캐시 전후 측정)
- 코드 변경 없이 측정만 한 날이라 문서만 고친다. 수치는 "지금 상태" 부하 테스트 항목과 노션 "1차 부하 테스트 결과" 맨 아래에 있다.
- 테스트용 EC2의 web 태그 파일은 `/opt/alkkuni-web/web.env`(compose `/opt/alkkuni-web/deploy/compose.web.yaml`)로, 운영 경로 `/opt/alkkuni/web/`와 다르다.
- 캐시 전 15 RPS 한 번은 재시작 46초 뒤 시작해 p95 1.63s·최대 10.95s로 실패했다. 같은 조건 다른 두 번은 607·717ms로 통과해, 재시작 뒤 대기가 모자란 값으로 보고 뺐다. 그 앞 20 RPS는 Enter를 기다리던 창에 집계 명령을 붙여 넣어 재시작 없이 시작돼 버렸다. stress 실행 중엔 그 창에 아무것도 붙여 넣지 않는다.
- 판단을 가른 건 k6 요청 이름별 지연이다(`K6_OUT=csv=...`로 요청마다 기록). 전체 p95만으로는 "캐시 안 걸린 검색이 느리다"와 "web 앞 줄서기"를 가를 수 없었다. 상세가 수집기 단독 측정(10 RPS p95 29ms)과 달리 검색만큼 느려, 줄서기 쪽으로 봤다.
- 숙제: 캐시 상한(50MB)까지 찬 상태의 web 메모리는 318가지로는 못 봤다(프론트 PROGRESS).

### 2026-12-05 (검색 페이지 캐시 측정 준비, PR #78)
- 개선 후보 중 검색 페이지 캐시를 먼저 한다(사용자 결정). 검색 엔진 공개로 방문이 늘 텐데 페이지 한계가 15 RPS 이상 20 미만이라서다. 캐시 코드는 프론트 `feat/search-page-cache`(`getSearch`, 몇 분 캐시)에 있다.
- `loadtest/page.js`에 `SEARCH_POOL=wide`를 더했다. 기본(검색어 28개)으로 재면 검색이 거의 전부 캐시에 걸려 효과가 실제보다 크게 나온다. wide는 같은 검색어에 정렬·페이지(0~4)를 섞어 주소 가짓수를 318로 늘린다(결과가 5쪽에 못 미치는 센트룸·크릴오일의 빈 쪽 12개는 뺀다). `run.sh`가 이 값을 k6에 넘기고 결과 파일 이름에 붙인다(`out/stress-page-20-wide.*`). 모르는 값이면 멈춘다. 기본값은 그대로라 앞선 측정과 같은 조건으로도 다시 잴 수 있다.
- 성분·브랜드 이름 409개로 넓히는 안은 버렸다. 로컬 API에서 그 검색은 중앙값 7ms·p95 58ms(60개는 결과 0건)이고 기존 28개는 중앙값 21ms·p95 111ms라, 캐시 효과와 검색이 가벼워진 효과가 섞인다. 정렬·페이지를 섞은 쪽은 기존과 비슷하다(최신순 17ms, 1~4쪽 18ms, 함량순 39ms. 모두 로컬·2회째 값).
- 한계: 318가지 안에서 고르게 뽑는다. 실제 검색은 몇 개 검색어에 몰리므로 캐시에 걸리는 비율은 실제와 다르다. 프론트 캐시는 1시간이고(프론트 PR #31, 처음 둔 `"minutes"`는 60초라 리뷰에서 바꿈) 단계마다 web을 재시작해 빈 캐시로 시작하므로, 3분 단계에서 검색의 70~78%가 캐시에 걸린다(15 RPS는 검색 1,080건 중 처음 보는 주소 약 307건, 20 RPS는 1,440건 중 약 315건. 계산값, 미측정). 캐시 전 기준선도 wide로 다시 잰다.
- 로컬 확인: 빌드한 web + 로컬 백엔드에 k6(도커) 10 RPS 30초를 기본·wide로 각각 돌려 302건 모두 200.

### 2026-12-05 (sitemap용 제품 id API, PR #77)
- 검색 엔진 공개(프론트 PR) 준비. 제품 id 목록을 주는 API가 없어 `GET /api/products/sitemap`을 더했다. 검색·목록은 검색어나 성분이 필수이고 500쪽 상한이 있어 목록을 훑는 데 쓸 수 없다.
- 1차 sitemap에는 판매 추정 제품만 넣는다(사용자 결정, 2026-12-05). 조건은 검색·목록에 나오는 제품(ACTIVE·원료 제외) 중 `production_qty > 0`·수출 전용 아님·섭취방법 있음. 로컬 12,071개(전체 46,255개의 26%). 1주 동안 CloudFront 사용량·WAF·Search Console·web 메모리를 본 뒤 전체로 넓힌다(수집기 측정에서 web 메모리가 67→104MiB로 계속 조금씩 올랐다).
- 한 번에 다 준다(id 숫자 배열). sitemap 한 파일 한도가 5만 URL이라 전체(46,735개)로 넓혀도 나눌 필요가 없다. 응답은 다른 공개 조회처럼 60초 캐시하고, 프론트가 시간 단위로 한 번 더 캐시한다.
- 수정일(`lastmod`)은 주지 않는다. 제품에는 원본 수정일(`source_updated_at`)만 있는데, 상세 화면은 파서 재판정·구매 링크·회수 이력으로도 바뀌어 "페이지가 바뀐 날"과 다르다. sitemap에 꼭 필요한 값이 아니라 뺐고, 다시 수집이 느리면 그때 본다.
- `/code-review`(Important 0·Nit 4) 반영: ① 상세 구매 링크가 있는 제품도 넣는다(사용자). 판매처를 확인한 제품인데 생산실적이 없다는 이유로 빠지면 메인 카드에는 나오고 sitemap에는 없게 된다. 조건을 성분별 목록의 `onSale`과 똑같이 맞췄다(로컬은 링크 있는 제품이 모두 판매 추정이라 개수는 12,071개 그대로). ② 같은 조건이 여러 쿼리에 복사돼 있어 "같이 고친다" 주석을 서로 가리키게 했다(`Product.productionQty`, `ProductExploreRepository` onSale). ③ 응답은 숫자 배열 그대로 두고, 값을 더할 때는 새 엔드포인트로 한다고 주석에 적었다(프론트가 숫자로 읽어 모양을 바꾸면 깨진다). ④ 5만 URL 한도는 전체로 넓힐 때 본다(다음 할 일).

### 2026-12-05 (PR #75 뒤 재측정: stress api·page, 배치 동시 실행, 수집기, PR #76)
- 코드 변경 없이 측정만 한 날이라 문서만 고치는 PR이다. 수치는 "지금 상태" 부하 테스트 항목과 노션에 있다.
- `stress api` 2회: 500과 shm 오류는 0건이 됐고 한계는 그대로다(20 통과, 25 실패). 25 RPS p95가 병렬 켬 1.52s, 끔 2.46s·1.07s로 끔 안에서의 편차가 켬과의 차이보다 커서, 병렬을 꺼서 처리량이 줄었다고 볼 근거는 없다. 한계를 막 넘은 구간은 1회 값으로 판단하지 않는다.
- `stress page`: 처음엔 20 RPS 첫 1분의 CPU 합 209%를 보고 "web과 DB가 CPU 2개를 나눠 써서"로 봤다. 재시작 뒤 3분을 기다리고 다시 재도 p95 2.84s였고 CPU 합은 160~172%였다. 호스트 포화가 아니라 web이 코어 1개 상한에 가까운 쪽으로 판단을 고쳤다. 워밍업을 의심하면 대기 시간을 늘려 한 번 더 재는 것이 그래프를 여는 것보다 빨랐다.
- 테스트에서 뺀 것은 캐시가 아니라 Nginx `limit_req`다. CloudFront는 페이지를 캐시하지 않고 web은 api를 내부로 바로 불러 api의 `Cache-Control`도 효과가 없으므로, 페이지 시나리오는 운영과 같은 조건이다.
- 배치 동시 실행은 `link-ingredients`·`link-categories`·`ANALYZE product`를 14분 반복했다. 사전 실행 19초 중 약 14초가 JVM 기동이고 바뀐 행이 0건이라, 부하는 JVM 기동 CPU와 ANALYZE였다. 통과했지만 쓰기가 많은 배치를 대신하지는 못한다.
- 수집기는 90분 계획을 5·10 RPS 각 10분으로 줄였다(사용자 결정). 한계는 스트레스에서 이미 봤고, 남은 질문은 서로 다른 상세 페이지를 오래 부를 때 web 메모리였다.
- 측정 실수 둘: 1회차에 docker stats 루프를 켜지 않아 CPU 기록이 없어 20·25 RPS를 다시 쟀다. 시작 전에 `ps`로 수집 루프 두 개를 확인한다. 명령의 시각 자리표시자(`<시작>`)를 그대로 실행하면 `--since`가 비어 0건으로 보이므로, 집계 명령은 값을 채워서 쓴다.

### 2026-12-05 (커넥션 교착 수정 PR #74, 재측정, 병렬 쿼리 공유 메모리 부족 PR #75)
- PR #74: 재현 테스트(풀 1개 + 검색 1회)로 교착을 매번 재현했다. 조회 서비스 트랜잭션만으로(OSIV 켠 채) 풀리는 것을 먼저 커밋으로 증명하고 OSIV를 껐다. 리뷰 반영으로 OSIV를 켠 `@Nested` 케이스를 더해, 트랜잭션을 빼면 그 케이스만 실패한다.
- 대상 EC2 compose는 `compose.prod.yaml`이라 `docker compose -f compose.prod.yaml`이 필요하다(빠지면 "no such service: api").
- `stress api` 재측정: 25 RPS가 "멈춤"에서 "느림"으로 바뀌었다(오류 0.06%, p95 1.52s). `pg_stat_activity`를 셀 때 `backend_type`으로 나눠야 한다. 병렬 워커가 섞여 active가 풀 크기보다 커 보인다.
- 500 4건의 `DataAccessResourceFailureException`은 `/dev/shm` 부족(SQLSTATE 53100)이었다. 교착 때는 쿼리가 DB에 거의 안 가 드러나지 않았고, 운영 DB도 같은 compose라 같은 위험이 있다. 병렬 켬/끔은 `ALTER ROLE ... SET`+api 재시작으로 켬→끔→켬 순서로 쟀고 끝에 원복을 확인했다.

### 2026-12-04~05 (부하 테스트 재측정, stress 스크립트, 커넥션 교착 원인 확정, PR #73)
- 검색 개선 전·후 쿼리를 테스트용 EC2에서 `EXPLAIN (ANALYZE, BUFFERS)` 5회씩: "아연" 관련도순 1페이지 목록+건수 571.1ms → 203.2ms(중앙값). 개선 전 목록 실행 계획에서 함량 LATERAL 12,503번이 약 127ms(Nested Loop 311.8 − 입력 184.8ms), 건수 쿼리 제거가 약 165ms. 처음 기록한 350→186ms(1회 + 건수 추정)는 정정했다.
- `load-page` 재측정(깨끗한 상태): 5/10/20×3 RPS p95 156/209/467·361·395ms, 오류 0, 재시작 0. 최대 CPU db 136%·web 92%·api 87%(CPU 2개 = 200%), 메모리 합 약 1.1GB. DB 시간 82%가 검색 쿼리.
- PR #73: `./run.sh stress [api|page]`를 20·25·30·35·40 RPS 각 3분으로 바꾸고, 단계마다 대상 EC2 api·web 재시작을 Enter로 기다린다(앞 단계 오염 방지). 입력이 터미널이 아니면 시작하지 않고, 모든 단계 통과·첫 단계 실패 때 한계를 잘못 적지 않게 안내한다.
- `stress api`: 20 RPS 통과, 25 RPS에서 오류 91.36%. 처음엔 load-api의 DB CPU 98%를 보고 DB 포화로 봤지만, 시간대별 docker stats에서 25 RPS 구간 api·db CPU가 거의 0이었고 `pg_stat_activity`가 idle 10·active 0이었다. OSIV(설정 없음 = 기본 켜짐)로 Spring 7.0.10이 Hibernate에 `DELAYED_ACQUISITION_AND_HOLD`를 넘겨 JPA 커넥션을 요청 끝까지 쥐고, `ProductSearchService`에 트랜잭션이 없어 `ProductSearchRepository`(JdbcClient)가 커넥션을 하나 더 받는다. 동시 10개를 넘으면 교착이다. JdbcClient를 쓰는 api 경로는 검색뿐이다.
- 1차(개선 전 20 RPS)의 "OSIV 아님, 커넥션 풀은 결과" 판단도 같은 교착이었을 가능성이 크다(그때는 pg_stat_activity를 안 봐 확정 못 함). 풀 고갈 로그가 나오면 커넥션이 실제로 쿼리를 돌리는지(active/idle)부터 본다.
- 과부하가 끝나면 재시작 없이 회복했다(1차는 OOM으로 재시작). 커넥션 풀을 늘리는 안은 교착이 나는 동시 요청 수만 늦추므로 기각했다.

### 2026-12-03 (검색 목록 쿼리 개선, 부하 테스트 원인 분석, PR #72)
- 1차 부하 테스트(API 시나리오): 5 RPS p95 354ms, 10 RPS 500.2ms, 20 RPS에서 오류율 92~100%로 무너지고 web 5번·api 1번 cgroup OOM으로 재시작했다. api 로그에 Hikari `active=10, idle=0, waiting=199`, Nginx 타임아웃 1,612건. 2·3회차와 페이지 5 RPS는 앞 단계 영향을 받은 값이라 버렸다(`run.sh`가 단계 사이에 쉬지 않는다).
- 원인 추적: 테스트용 EC2에 `pg_stat_statements`를 켜고(`shared_preload_libraries`, 운영은 켜지 않음) 10 RPS 3분을 다시 잼. 쿼리 실행 시간 합계 182.5초로 커넥션 10개 × 180초의 약 10%라 풀이 아니라 DB CPU가 병목이고, 검색 CTE가 그중 63%였다. 호출 수는 요청 수에 비례해 N+1은 아니다. 부하 중 스레드 덤프에서 커넥션을 쥔 스레드는 쿼리 응답을 기다리고 있어 OSIV 가설도 버렸다. DB·api 재시작 직후(캐시가 빔)에는 같은 10 RPS가 p95 31초·오류 91%로 무너졌다. 10 RPS가 여유 없는 경계였다.
- `EXPLAIN (ANALYZE, BUFFERS)`(운영 복원본): "아연" 245ms(걸린 제품 12,503개 전부에 함량 LATERAL), "유산균" 30ms(trigram 사용). 함량을 LIMIT 뒤로 옮기고 count를 `count(*) OVER ()`로 합쳐 186ms. 처음엔 LATERAL 이동으로 130ms가 줄 거라 봤는데, `actual time`이 하위 노드를 포함한 누적값인 걸 그 노드만의 시간으로 읽은 실수였다. 줄어든 시간의 대부분은 count 중복 제거다.
- `product_ingredient(ingredient_id)` 인덱스는 넣지 않았다. 그 구간이 약 10ms이고 제품 스캔과 병렬로 돌며, V9 때 넣었더니 병렬 스캔을 버려 오히려 느려졌다. Hikari 풀 크기도 그대로 둔다(평소 사용률 약 10%).
- 재측정: 브랜치 api 이미지를 대상 EC2에서 직접 빌드(로컬 AWS 자격 증명 무효라 ECR을 거치지 않음)하고 같은 `run.sh load-api`. 5 RPS 185ms, 10 RPS 210ms, 20 RPS × 3회 301·275·287ms, 모두 오류 0%·dropped 0·재시작 0. 요청당 DB 시간 약 101ms → 60ms. 20 RPS에서 db CPU 98%라 다음 병목도 검색이다(다음 할 일 3).
- 대상 EC2 빌드 중 OOM으로 SSM이 끊겨 재부팅했다. `-Dorg.gradle.jvmargs`는 Gradle만 제한하고 Kotlin daemon이 따로 떠서다. 컨테이너를 멈추고 임시 스왑 2GB와 `-Pkotlin.compiler.execution.strategy=in-process`로 빌드한 뒤 스왑을 끄고 측정했다.

### 2026-12-03 (부하 테스트 k6 스크립트, 하루 진행판, PR #71)
- 결정(사용자): 부하 테스트를 이틀로 나누지 않고 오늘 하루에 한다. 측정 시간을 약 9시간에서 4시간 반으로 줄였다. 통과 기준은 그대로이고 반복과 단계 길이만 줄였다. ① 20 RPS만 3회 반복(통과 기준이 20 RPS라서, 5·10 RPS는 5분 1회), ⑤ UA 2종을 한 실행에 반반 섞음(서버가 UA로 다르게 답하지 않아서), 단계 길이는 1·2·5 RPS 15분·10 RPS 30분·20 RPS 15분. 20 RPS를 30분에서 15분으로 줄인 이유는 합계 43,200건이 제품 id 한 바퀴(운영 46,735)를 넘지 않게 하려는 것이다. 넘으면 같은 상세 페이지를 두 번 불러 서버 캐시에 걸린다.
- 스크립트 방식: `constant-arrival-rate`로 초당 요청 수를 고정해 서버가 느려져도 보내는 속도가 줄지 않게 했다. RPS 단계마다 k6를 따로 띄워 단계별 p95·오류율이 나뉘게 했다. 스트레스는 같은 `api.js`를 2배씩 올리며 돌리고 k6 종료 코드 99(기준 실패)에서 멈춘다. 결과는 `out/<단계>.json·.log·.html`(웹 대시보드)에 남는다.
- `/code-review`(Important 0·Nit 5, 모두 고침): 측정값을 잘못 읽게 하는 것들이라 다 반영했다. ① 서버가 포화돼 k6가 요청을 못 보내도(`dropped_iterations`) 남은 요청만으로 통과가 나서, 보내지 못한 요청도 오류율과 같은 비율까지만 허용했다. ② 스트레스가 기준 실패(99) 말고 setup 실패·중단으로 끝나도 "한계"로 찍혀서 99만 한계로 보고 나머지는 실행 오류로 멈춘다. ③ `maxVUs`가 320 RPS에서 6,400까지 늘어 발생기가 먼저 버티지 못할 수 있어 1,000으로 막았다(넘치면 ①로 잡힌다). ④ 수집기 요청 수가 `MAX_ID`를 넘으면 id가 조용히 겹쳐서 넘는 순간 멈춘다. ⑤ Nginx `sed -i` 뒤 반영 절차(아래).
- 제품 id 파일을 두지 않았다. id가 1부터 빈 곳 없이 이어져 범위에서 뽑는다. 스크립트는 로컬(46,255) 기준으로 만들었다가, 운영 복원본이 `count = max(id) = 46,735`라 기본값을 46,735로 바꿨다(로컬보다 최근 제품 480개가 더 있다). 수집기는 7919(46,735 = 5×13×719와 서로소)를 곱한 순서로 돌아 43,200건 안에서 중복이 없다. 값이 다르면 `-e MAX_ID`로 넘긴다.
- 검색 함량순(`sort=amount`)은 성분 이름 검색에서만 200이라(아니면 400) 검색어를 성분 이름과 일반 검색어로 나눴다. 2자 검색(전체 스캔이 나는 느린 경우)을 일부러 넣었다.
- 테스트용 Nginx는 별도 설정 파일 없이 대상 EC2에서 `sed -i '/limit_req zone=/d' deploy/nginx/default.conf`로 호출 제한만 뺀다. 발생기가 IP 하나라 그대로 두면 429가 난다. 설정 파일은 파일 단위 바인드 마운트라 `sed -i`(새 파일로 바꿔치기) 뒤에는 `reload`로 반영되지 않는다. nginx를 처음 띄우기 전에 고치거나 `up -d --force-recreate nginx`로 다시 만들고, `docker compose exec nginx grep -c 'limit_req zone=' /etc/nginx/conf.d/default.conf`가 0인지 확인한다(PR #71 리뷰).

### 2026-12-02 (검색 엔진 여는 조건, 부하 테스트 수집기 시나리오)
- 결정(사용자): 검색 엔진 공개를 로그인 뒤에서 부하 테스트 뒤로 당겼다. 지금 화면엔 로그인 버튼이 없어 검색으로 온 방문자가 막힐 길이 없고, 공개 전에 서버 한계를 알아야 sitemap 규모를 정할 수 있다.
- 수집기 시나리오를 따로 둔 이유: 수집기는 서로 다른 상세 URL을 하나씩 부르므로 CloudFront(페이지는 캐시 안 함)·web 서버 캐시 모두 첫 요청이라 web 렌더링 → api → db까지 간다. 같은 화면을 반복하는 1~4단계로는 이 모양을 못 잰다. CloudFront 무료 요금제 허용량은 테스트로 알 수 없어 공개 뒤 1주 사용량·WAF 차단·Search Console 크롤링 통계로 본다. GPTBot 때(11-20 하루 약 13만 건)는 평균 약 1.5 RPS라 1~2 RPS 단계가 그 수준이다.
- 없는 제품 상세는 HTTP 200이지만 Next가 noindex를 넣어 색인되지 않아 고치지 않는다(프론트 PROGRESS 2026-12-02).
- README를 새로 썼다(소개·문제·핵심 기능·아키텍처·주요 결정·구조·진행 상황·실행). ADR 본문 13개를 노션에서 `docs/adr/`로 옮겼다(README·PR에서 링크로 인용하려고). 새 ADR은 레포에 먼저 쓴다. ADR-004 예산을 월 3만원 → 5만원으로 고쳤다(사용자).

### 2026-12-01 (매일 DB 백업, PR #67)
- 결정: 백업 전용 버킷 `alkkuni-backup-<계정ID>`(원본 버킷과 분리해 버킷 전체에 30일 만료), 매일 KST 05:30(그날 수집 04:00·04:30 뒤), EC2 역할은 `daily/*` 쓰기만(서버가 뚫려도 지난 백업을 읽거나 지우지 못함). k6 스크립트는 레포 `loadtest/`, 소크 테스트는 나중에 따로(사용자).
- `backup.sh`: `pg_dump -Fc`를 S3로 바로 흘리지 않고 파일로 받는다(중간 실패 때 잘린 덤프가 올라가지 않게). 계정은 db 컨테이너 환경변수로 읽어 비밀번호를 꺼내지 않는다.
- `/code-review`(Important 1·Nit 4 모두 고침): 배포 묶음에 새로 넣은 `backup.sh` 때문에 이 PR 이전 sha로 수동 롤백하면 404로 배포가 시작도 못 했다. `OPTIONAL` 파일만 다운로드 404·서버에 없음·`.prev`에 없음을 건너뛰고, 필수 파일은 예전처럼 실패한다(처음엔 전부 건너뛰게 했다가 `.prev`가 일부만 찬 채 롤백되는 문제로 좁힘). 덤프 검사는 `--list`가 앞쪽 목차만 읽어 8MB로 자른 덤프도 통과해서(로컬 재현: `--list` 0, `-f /dev/null` 1) 끝까지 푸는 검사로 바꿨다. 묶음에 파일을 추가하면 `OPTIONAL`에도 넣는다.
- 측정: 로컬 덤프 16.7MB·3초, 빈 Postgres 복원 1초, 12개 테이블 행 수 일치(제품 46,255). 운영 첫 수동 실행 15,774,187바이트·4초. 머지 배포에서 서버에 없던 `backup.sh`를 건너뛰고 성공.
- production 두 번째 실행(12-01 09:00): 바뀐 제품 0·비움 0, 약 2분 17초. 판매 추정 수 변화는 위 단계 항목.
- 노션: "백업·복구" 토글과 "DB 백업 흐름" 페이지, 배치 흐름 시간표, 운영 점검 "매일 5", 서버 스크립트 정리(EC2 설정 밑으로 이동), EC2 설정 cron 4줄.
- 부하 테스트 계획 갱신(사용자 결정, 노션 계획 페이지 "2026-12-01 갱신"): 0단계는 매일 백업 객체를 복원(= 복구 훈련). 요청 비율에 메인 카드·`sort=amount`를 넣고, 페이지 요청을 API와 따로 잰다. 페이지는 CloudFront 캐시 없이 매번 EC2까지 오고 web이 `api:8080`을 바로 불러, API만 치면 web CPU가 빠진다. 통과 기준은 제안값 그대로 확정.
  - 개선은 측정 뒤에 한다(먼저 고치면 "개선 전" 수치가 없다). 후보는 페이지 CloudFront 캐시 + 프론트 배포 때 무효화. 메인 카드 6번 호출을 메인 전용 API로 합치는 안은 버렸다: 프론트 `getExplore`가 서버 캐시(`"use cache"`·`cacheLife("minutes")`)라 백엔드까지는 몇 분에 6번뿐이다.

### 2026-11-30 (함량순에 판매 추정 단계)
- 결정(사용자): 어느 결과 화면이든 판매 추정 제품을 먼저 보인다. 검색 `sort=amount`와 `/explore` 함량순에 관련도순과 같은 판매 추정 단계(판매 추정 → 신제품 → 나머지)를 함량보다 앞에 넣었다. 최신순은 넣지 않는다(PLANNING "노출 순서·판매 필터").
- 경위: 프론트 건강고민으로 찾기(`/concern`) 결과를 메인 카드처럼 `onSale=true`(판매 추정만 + 링크 먼저)로 하려다, 필터라 판매 추정이 놓친 제품이 빠지고 결과 개수가 성분 비교와 어긋나며 제휴 순서 예외가 늘어나는 문제가 있었다. 사용자가 "모든 결과에서 판매 추정 먼저"를 원해 필터 대신 정렬로 바꿨다.
- `/explore`는 JDSL이라 `salesTier`를 JDSL로 옮겼다. `production_year`는 엔티티에 없어 최신 실적 연도를 `ProductRepository.findMaxProductionYear()`(네이티브)로 함량순일 때 한 번 읽는다. 메인 카드(`onSale`)에는 넣지 않았다(처음엔 넣었다가 PR #66 `/code-review` Important: 링크 있는 제품끼리 함량 낮은 판매 추정 제품이 판매처를 확인한 고함량 제품을 앞지름).
- PR #66 리뷰 반영: PLANNING의 "함량순은 바꾸지 않는다"·검색 정렬 설명을 새 순서로 고침, JDSL `salesTier` 분기(하반기 생산 0·섭취방법 null/공백·실적 미수집) 테스트를 검색과 같은 입력으로 추가.
- 배포 순서: 프론트 PR #28(함량순 설명 "판매 중으로 보이는 제품부터")과 같이 나간다. 백엔드만 먼저 나가면 화면 설명이 "1일 함량 순서"라 순서가 어긋나 보인다.

### 2026-11-29 (단위 뒤 괄호 IU 병기 파싱, VERSION 4)
- 발견: 메인 카드 링크 제품 "라이프토콜 비타민D 5000IU"(운영 12398)가 함량 0개(`NO_AMOUNT`)라 어느 카드에도 안 나왔다. 원문 `비타민 D : 표시량(125μg(5000IU)/300mg)의 80~180%`. 엄격한 패턴은 단위 앞 괄호(`100,000,000(1억) CFU`)와 단위 뒤 쉼표 IU(`3 ㎍, 120 IU/2 g`)만 받아, 단위와 분모 사이의 괄호 IU를 못 읽었다. 못 읽은 줄을 찾는 느슨한 패턴도 괄호를 받지 않아 검수로도 안 갔다(조용히 빠짐).
- 영향(로컬, 같은 모양): 171개. `NO_AMOUNT` 50, `PARSED` 118(다른 성분은 있고 비타민D만 빠져 "비타민D 없음"으로 보임), `NEEDS_REVIEW` 3.
- 고침: 엄격한 패턴이 단위 뒤 `(숫자 IU)`를 넘기고 읽는다(쉼표 IU와 같은 자리). 느슨한 패턴은 단위와 분모 사이 괄호 하나를 받아, 엄격한 패턴이 못 읽는 다른 괄호 변형을 못 읽은 줄로 돌린다. `VERSION` 3 → 4.
- 전후 비교(로컬 전체 46,251건, 같은 원문을 옛·새 파서로): 바뀐 제품 251개. 기존 행이 바뀌거나 사라진 제품 0개. 185개는 행 추가만(비타민 D 166·E 24·A 13, `11mg α-TE(16 IU)`·`700㎍ RAE(…IU)`도 같은 모양). 66개는 못 읽은 줄이 새로 생겨 검수로 간다. 대부분 원래 조용히 빠지던 모양이다: `100,000,000 CFU(1억)/6g`(약 50), `20 IU(13.4mg)/4g`, `25 ㎍(=1,000 IU)/1 g`, `250mg(5mg)/1,300mg`, `1.3mg (표시량의 80 ~ 120%)/500mg`. 프로바이오틱스 `CFU(1억)/`는 규칙으로 읽을 수 있어 따로 본다.
- 테스트: 실제 원문 6줄(괄호 IU 변형: 붙임·띄움·`{}`·`[]`·µ/㎍/μ)로 행과 못 읽은 줄 없음, IU 아닌 괄호(`8.5mg(as 아연)/2g`, 합성)는 못 읽은 줄. 구현 전 실패 확인. 골든 200건 그대로.
- 운영 반영(배포 뒤, 직접): `run-job.sh initial-load` 한 번(I0030 47회, 시간당 한도 100 안). upsert가 VERSION이 다른 제품을 다시 판정하고 성분 연결·1일 함량도 같이 한다. 검수한 제품(`REVIEWED`)은 `applyParse`가 지킨다.

### 2026-11-29 (메인 카드 구매 링크 먼저)
- 메인 카드에 뜨던 판매 추정 함량 상위 3개(16개)를 쇼핑 커넥트에서 찾았는데 1개(이미 연결) 말고는 없었다. 함량 상위는 OEM 신고명·약국 판매용이 많아 구매 버튼이 거의 붙지 않는다.
- 결정(사용자): 메인 카드는 구매 링크 있는 제품을 먼저 낸다. `REVIEW.md`의 "제휴 여부가 순서에 영향" Important에 걸려(/code-review), 메인 카드만 예외로 두고 화면에 정렬 기준·대가성 문구를 보이며 1·2·3 순번을 빼기로 했다(PLANNING "노출 순서·판매 필터", 프론트 PR #26). 다른 방법은 정렬은 함량순 그대로, 링크는 판매 근거로만 쓰는 것이었는데 함량 낮은 링크 제품이 카드에 거의 안 올라 목적을 못 이룬다. `explore?onSale=true`(메인 카드만 씀)에서 링크 있는 국내용 제품은 판매 추정이 아니어도 포함하고(판매처를 직접 확인한 제품이라 판매 추정보다 강한 근거), 정렬 맨 앞(수출용 뒤로 보내는 키 다음)에 링크 개수를 둔다. 남는 자리는 지금처럼 판매 추정 함량순. 탐색 표(`onSale` 없음)는 그대로다.
- 링크 19개를 운영 상세 API의 연결 성분으로 세면 아연 6·비타민 D 8·B6 4·B1 4·B2 5·C 3(비타민B 복합·종합비타민이 여러 카드에 걸린다). 6개 카드 모두 링크 제품 3개 이상이라 성분 목록은 그대로 둔다. CSV "성분" 칸(찾을 때 쓴 성분)으로 세면 B1이 0이라 오메가3로 바꾸려다 다시 세고 취소했다. 19개 사진은 모두 Referer 없이 200(12~64KB).
- 발견: 링크 제품 "라이프토콜 비타민D 5000IU"(운영 12398)는 연결 성분이 없어 어느 카드에도 안 나온다. 따로 본다.
- 프론트: 카드 설명이 "1일 함량 상위 제품이에요"라 링크 먼저와 맞지 않아 "많이 찾는 성분의 제품을 1일 함량과 함께 보여 드려요."로 바꾼다(프론트 `feat/main-card-link-first`).
- 테스트: `ProductExploreApiTest`에 링크 제품이 함량이 낮거나 생산실적이 없어도 먼저 오고, 수출용은 링크가 있어도 빠지며, `onSale` 없는 목록은 순서가 그대로인지. 구현 전 실패를 확인했다.
- PR #63 /code-review(Important 1 / Nit 2) 반영: 링크 개수로 정렬해 링크 2개 제품이 함량과 상관없이 앞에 오던 것을 있다/없다(`CASE WHEN EXISTS`)로, 판매 근거와 정렬은 상세(DETAIL) 링크만(검색 링크는 ADR-008의 낮은 확신도 대체 링크). 테스트 추가(이전 구현에서 실패 확인). PLANNING 메인 카드 문장을 바뀐 규칙으로 다시 씀.

### 2026-11-25 (구매 링크를 네이버 쇼핑 커넥트로)
- 쿠팡 링크 대상 CSV(메인 인기 성분 6개 + 히어로 칩, 성분당 판매 추정 10개, 원료·수출용 제외, 운영 API 순서와 로컬 DB 판매 추정을 이름·제조사·신고일로 대조해 100개 모두 1:1)를 뽑아 사용자가 파트너스 링크를 만들었는데, 대부분 "법적으로 또는 판매자의 요청에 따라 파트너스 링크 생성이 제한된 상품"이었다. 네이버 쇼핑 커넥트는 표본 대부분이 만들어져 전체를 바꿨다(사용자, ADR-009). CSV는 Git 밖 `data/coupang/`(뽑은 스크립트 포함).
- V25: `shopping_link.store`를 `NAVER`만(운영 링크 0개 확인 뒤). `LinkStore.NAVER`. 프론트 `feat/naver-shopping-connect`: 버튼 "네이버에서 보기", 가이드 문구 그대로.
- 발견: "비타민B1" 검색에 B12 제품이 섞인다(검색어가 "비타민B12" 앞부분과 겹침). CSV 34~37번. 따로 고친다.

### 2026-11-25 (브랜드 정식명, 웅진 나누기)
- 결정(사용자): 대표 이름이 줄임말("광동")이고 정식명("광동제약")이 별칭이던 것을 반대로, 대표 이름을 정식명으로 바꾼다. 로컬 사전 193개 중 대상은 광동(191개)·일양(110개)·일동(112개)이다. 정식명 표기가 V13 별칭에 이미 있어 별칭은 그대로다. 보령은 회사 이름이 "보령"이라 그대로 둔다.
- 웅진(11개)을 보니 알로에겔 4개(2014~2017, 제조사 웅진식품)와 "웅진 오직 ○○" 6개가 섞여 있었다. 오직(Ogic)은 웅진헬스원의 브랜드다(출시·신제품 기사). "웅진" 없이 "오직 관절"·"오직:프로바이오틱스"처럼 신고된 6개는 브랜드가 없었다. 웅진 → 웅진식품, 새 브랜드 오직(별칭 `웅진오직`·`오직`(첫 단어)·`오직:`, "웅진오직"이 "웅진"보다 길어 먼저 맞는다). "웅진 어린이 홍삼"(2020, 위탁생산)은 판매사를 몰라 보류. 오직의 표시 이름은 "웅진 오직"이 아니라 브랜드 이름 그대로 "오직"(사용자). 그래서 "웅진 오직 뼈건강" 6개는 카드에 "오직 / 웅진 오직 뼈건강"으로 나온다.
- 프론트 영향: 카드는 제품명 앞의 브랜드를 떼는데 "광동 관절팩트"는 "광동제약"으로 시작하지 않는다. 프론트 `splitBrandName`이 브랜드 끝의 `약품`·`제약`·`식품`을 떼고 맞추도록 고쳤다. 로컬 브랜드 제품 5,429개에서 예전·새 코드와 예전·새 이름 조합의 결과가 모두 같아(달라진 0개), 프론트를 먼저 배포하면 깨지는 시간이 없다.
- 테스트: `BrandLinkerTest`에 실제 사전(V13~V24)으로 광동·일양·일동 정식명, 웅진 알로에겔 → 웅진식품, 웅진 오직·오직·오직: → 오직, 어린이 홍삼 → 없음. V24 없이 실패하는 것을 확인했다. 브랜드 이름을 쓰던 `BrandApiTest`·`ProductExploreApiTest`는 새 이름으로 바꿨다.
- PR #61 /code-review(Important 1 / Nit 2) 반영: V24가 브랜드 이름만 바꾸면 이미 웅진에 연결된 오직·어린이 홍삼 7개가 `link-brands` 전까지 "웅진식품"으로 보여, 바뀌는 제품의 `brand_id`도 V24에서 옮긴다(로컬 트랜잭션으로 적용해 오직 12·웅진식품 4·어린이 홍삼 없음 확인, 롤백). "오직"은 흔한 낱말이라 첫 단어 일치로 바꾸고 `오직:`을 따로 뒀다("오직홍삼 골드"는 연결 안 함, 테스트 추가). CSV 웅진식품 행의 예시·개수를 나눈 뒤 값으로. 프론트 PR #21 리뷰 반영: "일양약품아연"이 "약품아연"으로 남지 않게 브랜드 전체로 먼저 맞추고 안 맞을 때만 꼬리를 뗀다.

### 2026-11-24 (밀크씨슬·오메가3 검색 별칭)
- 운영 확인(PR #59·프론트 #20 배포 뒤): `/search?q=비타민D` 카드 함량이 `10μg`·`50μg`처럼 μg, `/explore?ingredient=10`(엽산) 값은 `2,040μg DFE`, 함량 범위 입력 옆 단위도 `μg DFE`.
- 문제: 사전에는 고시 지표 성분 이름(실리마린, EPA와 DHA의 합)만 있어 "밀크씨슬"·"오메가3"가 성분으로 걸리지 않았다. 그래서 성분 이름 검색이면 끄는 정확 일치가 켜져, 이름이 그냥 "밀크씨슬"·"오메가3"인 생산 0 OEM 제품이 맨 위를 차지했다.
- 고침: V23으로 별칭 4개(밀크씨슬·밀크시슬 → 실리마린, 오메가3·오메가-3 → EPA와 DHA의 합). 오메가3는 식물성(알파-리놀렌산 포함 합, 로컬 32개)도 있지만 대부분(2,714개)인 EPA와 DHA의 합으로 뒀다. 별칭은 성분 연결에도 쓰여, 원문이 "밀크씨슬"인 성분 행 3개(같은 제품에 실리마린 행 없음)가 실리마린으로 연결된다(로컬 `link-ingredients` 바뀐 행 3건). 1개는 "밀크씨슬 : 실리마린 표시량(130mg…)", 1개는 "표시량(130 mg…)"으로 고시량과 같고, 1개(전량수출용 GNC 210mg)는 실리마린인지 추출물 무게인지 원문으로 알 수 없다. 이미 연결된 실리마린 행에도 130mg 초과가 30개 있고 수출용이라 국내 제품 뒤라 그대로 둔다.
- 로컬 전후(국내용, 상위 20개 중 판매 추정 / 전체 건수): 밀크씨슬 7 → 20 / 745 → 1,538, 밀크시슬 2 → 18 / 4 → 1,526, 오메가3 11 → 20 / 1,862 → 2,694, 오메가-3 17 → 20 / 250 → 2,607. 밀크시슬 상위 4개는 이름에 "밀크시슬"이 든 제품(검색어 포함이 판매 추정보다 앞, 기존 순서)이라 생산 0 2개가 남는다.
- PR #60 /code-review(Important 2 / Nit 4) 반영: 별칭이 성분 연결에도 쓰여 원문 "오메가3" 행이 EPA+DHA로 잡힐 수 있다는 지적은, 로컬(운영과 같은 I0030 원천)에 원문이 `오메가 3`·`오메가-3`·`omega3`인 행이 0개라 그대로 뒀다(의도됨). 새로 생기면 `link-ingredients` 로그의 바뀐 행 수로 드러난다. 실제 원문으로 만든 연결 테스트(`IngredientLinkerTest`)와, 이름이 그냥 "밀크씨슬"인 생산 0 제품이 판매 추정 제품 뒤로 가는 검색 테스트를 더했다. 둘 다 V23 없이 실패하는 것을 확인했다. PLANNING.md 3의 "따로 정한다"를 결정으로 바꾸고 `docs/ingredient-dictionary.csv`에 4행을 더했다.

### 2026-11-24 (함량 표시 단위)
- 문제: 1일 함량은 비교·정렬을 위해 mg으로 저장해서(원문 단위는 `amount`·`unit`에 따로 있음) 비타민 D 10μg이 화면에 0.01mg, B12는 0.0006mg으로 보였다. 원문 단위로 보여 주는 방법은 쓸 수 없다. 같은 성분이어도 제품마다 `10μg`·`0.01mg`·`400IU`로 적어서 목록 줄마다 단위가 달라진다.
- 결정: 성분마다 표시 단위 하나를 정한다(`ingredient.display_unit`, V22). 영양성분 기준치를 μg으로 적는 10개(비타민 D·K·B12, 비오틴, 셀레늄, 크롬, 요오드, 몰리브덴, 엽산, 비타민 A)만 `μg`으로 두고 나머지는 null(mg 그대로)이다. 구리(기준 0.8mg)는 기준치 단위가 mg이라 넣지 않았다. 저장·정렬·함량 범위·기준 대비 %·상한 판정은 바꾸지 않는다. 바꾸는 건 화면 표시뿐이다.
- 환산 표기(DFE·RAE)는 값의 `dailyUnit`에서 이어 붙이므로 칼럼에는 `μg`만 둔다(`mg DFE` → `μg DFE`). 기존 `defaultUnit`(단위 섞임 구분용, 4개만 값 있음)과는 역할이 다르다.
- 응답 `displayUnit`: 성분 목록, explore `ingredients`, 비교 `ingredients`, 상세 성분 행, 검색 `matchedIngredient`. 로컬에서 비타민 D 647은 `μg`, 아연·EPA는 null로 확인했다.
- 프론트(다음 PR): 표시 함수 하나로 검색·목록·비교·상세·메인 카드를 같이 바꾸고, explore 함량 범위의 URL `min`·`max`도 표시 단위로 둔 뒤 API를 부를 때만 mg으로 바꾼다. 1일 함량을 모르는 행에 보여 주는 원문 값과 IU 병기는 바꾸지 않는다.

### 2026-11-23 (PR #56·#57 운영 확인)
- 방법: 운영 검색 API(`market=domestic&size=50`)를 전 페이지 받고, 응답에 생산실적·섭취방법이 없어 이름·제조사·신고일로 로컬 DB와 대조해 판매 추정 단계를 계산했다(운영·로컬 id가 달라 id로는 대조할 수 없다). 지난번처럼 이름 일치 제품만 따로 순서를 봤다.
- "루테인"(PR #56, 이름 일치 1,206개): 판매 추정 1~371위, 중립 372~612위, 판매 추정 아님 613~1,206위로 세 덩어리가 섞이지 않았다. 중립 236개는 실적 없음 191 / 2026년 신고·생산 0 19 / 2025 하반기 신고·생산 0 26이고, 하반기 26개가 모두 중립 안이다. 중립 끝이 586 → 612위로 늘어난 만큼이 하반기 제품이다. 로컬에 없는 6개 중 5개는 2026-11 신고 신제품(중립 위치), 1개는 2023년 신고(판매 추정 위치)다.
- "홍삼농축액"(PR #57, 국내용 458개 전부 대조): 루테인에는 섭취방법 빈 생산 제품이 없어 이런 제품이 많은 검색어로 봤다. 정확 일치 22개는 판매 추정 7 → 아님 15, 이름 일치 나머지는 판매 추정 23~123위 → 중립 124~133위 → 아님 134~455위. 섭취방법 빈 생산 제품 31개가 모두 168위 이후 아님 구간에 있다.

### 2026-11-23 (섭취방법 빈 값 제품 표본 확인과 판매 추정 제외)
- 표본(로컬 `data/sale-sample/blank-intake/sheet.csv`, git 제외, md5 순서 30개)을 사용자가 네이버 쇼핑·제조사 사이트로 확인했다. 1~20번 원료 10 / 완제품 1 / 모름 9라 미리 정한 7~13개 구간이어서 21~30번까지 봤고, 합계 원료 17 / 완제품 1 / 모름 12다.
- 판정: 원료 17개는 30개 기준선(21개 이상·9개 이하) 사이라 원료 개수로는 결론이 나지 않는다. 지난 생산 0 표본처럼 정렬 목적(판매 가능성)으로 보면 소비자 판매 확인은 1/30(그것도 해외용 구매대행)이고, 모름을 모두 판매로 쳐도 13/30(43%)로 판매 추정 정밀도 84%보다 한참 낮다. 모름 대부분은 "쇼핑에 같은 이름 상품 없음"이다. 그래서 판매 추정에서 뺀다. 원료로 숨기지 않고 판매 추정 아님으로 둔다.
- 한계: 제조사가 몰려 있다(뉴트라파낙스 6, 퍼스트바이오 3). 결론 방향은 같다고 봤다.
- PR #57 /code-review(Important 0 / Nit 3) 반영: 처음엔 중립(신제품)의 섭취방법 빈 제품(로컬 34개: 실적 없음 24, 하반기 생산 0 10)을 표본 밖이라 두었는데, 생산한 섭취방법 빈 제품(판매 추정 아님)보다 앞에 오는 역전이 생겨 중립에서도 뺐다. 원료일 가능성은 생산 여부와 상관없다고 봤다. ERD 주석·PLANNING 1차 규칙 문장에 조건을 더하고, 탐색 onSale 테스트에 운영에 실제로 있는 NULL 경우를 더했다.
- 고침: 판매 추정 조건에 `btrim(intake_method) <> ''`를 더했다(검색 salesTier, 탐색 onSale, 생산실적 배치 집계 로그). 로컬 국내용 판매 추정 12,172 → 12,071(−101).

### 2026-11-23 (2025년 신고·생산 0 표본 확인과 하반기 중립)
- 표본(로컬 `data/sale-sample/zero-2025/sheet.csv`, git 제외. 번호별 판정은 노션 "판매 추정 그룹 분포와 신제품 중립 판단"의 표본 확인 결과, md5 순서) 상·하반기 각 20개를 사용자가 확인했다. 상반기는 쿠팡·네이버, 하반기는 쿠팡 접속이 막혀 네이버만 봤다. 상반기에서 쿠팡에서만 나온 제품이 0개라 하반기를 덜 센 영향은 작다고 봤다.
- 결과: 상반기 1/20(5%, 판매 추정 아님 기준선 15%보다 낮음), 하반기 10/20(50%, 95% 신뢰구간 약 27~73%로 하한도 15%보다 높음). 하반기 확인 10개 중 4개(9: 신고서와 다른 공장 표기, 4·13·16: 제조사를 텍스트로 확인 못 함)를 빼면 6/20, 미확인 중 제조사만 다른 2개(14·17)를 넣으면 12/20이라 판정 엄격도에 따라 30~60%다. 어느 쪽이든 판매 추정(84%)과 판매 추정 아님(15%) 사이다.
- 판정: 미리 정한 7~13개 구간이면 21~30번까지 보기로 했는데, 남은 10개가 어떻든 30개 기준선(21개 이상 중립·9개 이하 그대로)에 닿지 않아 추가 확인으로 결론이 나지 않는다. 그래서 정렬 목적(판매 가능성 순서)대로 하반기를 중립에 넣었다. 하반기 안에서 확인 제품은 7~12월에 고르게 퍼져 있어 더 좁게 자르지 않는다.
- 고침: 생산 0 중립 조건을 `reported_on > max(production_year)의 12월 31일`에서 `>= 7월 1일`로 앞당겼다. 기준 연도를 따라 움직여 다음 해 실적이 들어와도 그대로 맞다. 로컬 국내용 완제품 중립 4,859 → 6,127(+1,268), 상반기 생산 0 488개는 판매 추정 아님에 남는다.
- PR #56 /code-review(Important 0 / Nit 3 / 기존 문제 1) 반영: 기준일이 최신 실적 연도를 따라 움직이는지 고정하는 테스트를 더했다(2026년 실적이 있으면 2025-08 신고·생산 0은 중립 아님). 상반기 신고라도 실적 없음(NULL, 로컬 약 23개)은 중립으로 남는 차이는 의도로 두고 이유를 주석에 적었다(회사가 0을 보고한 것과 달리 판매 여부를 모름). 표본 번호별 판정을 노션으로 옮겼다.

### 2026-11-22 (신제품 중립: 운영 확인과 생산 0 신제품)
- PR #54 배포 뒤 운영 "루테인"(국내용)을 페이지마다 받아 신고 연도 순서를 봤다. 처음엔 2026년 신고의 첫·마지막 순위만 봤는데, 정렬 앞쪽에 수출용 뒤로·매칭 단계(이름 일치 2 / 성분 0)가 있어 덩어리가 단계마다 따로 생긴다. 이름 일치 제품만 따로 보도록 확인 방법을 바꿨다.
- 결과: 판매 추정 1~371위, 2026년 신고 197개가 372~568위 한 덩어리(로컬 예상 373~563). 밖의 19개를 로컬 DB로 대조하니 1개는 2025 생산 1,814(판매 추정이 맞음), 18개는 2026-01·02 신고인데 2025 생산 0이었다.
- 원인: 2025 실적이 2026년 초에 제출돼 그때 신고된 제품이 0으로 실린다. 로컬 신고 월별(국내용 완제품) 생산 0: 2025-12 441, 2026-01 405, 2026-02 129, 2026-03 이후 0. "2026년 신고는 전부 NULL"이라는 처음 가정이 1·2월에는 틀렸다.
- 고침: 최신 연도 뒤 신고·생산 0도 중립(로컬 536개 추가, NULL 중립 4,323과 합쳐 4,859). 기준 연도 서브쿼리 두 번은 각각 InitPlan 1회, 인덱스로 0.05ms. 최신 연도 안 신고·생산 0(2,270개)은 그대로 표본 확인 뒤 정한다. 2025-12 신고 생산 0 441 / 생산 > 0 29는 "연말 신고는 생산 전" 가설을 뒷받침한다.
- PR #55 /code-review(Important 0 / Nit 2 / 기존 문제 1 + 확인 1) 반영: 기존 테스트 세 개의 "판매 추정 아님" 픽스처(2026-01-01 신고·생산 0)가 중립이 돼 0단계 비교를 잃어 2024년 신고로 바꿨다. 주석·PLANNING 식에 생산 0 조건을 더했다.
- 리뷰가 "reported_on이 변경신고일이면 단종 제품이 중립으로 올라간다"고 짚어 로컬에서 확인했다. 신고번호 뒤 5자리를 업체 안 일련번호로 보고, 2026-01·02 신고 제품 바로 다음 번호의 신고일이 더 이른 비율을 셌다: 생산 0 17/646(2.6%), 실적 없음 9/421(2.1%)로 전체 업체의 순서 뒤집힘 비율(1,073/46,002, 2.3%)과 같다. 한 업체(2004001508, 1,483개)는 뒤집힘 0이었다. 변경신고로 날짜가 바뀐다면 생산 0 쪽만 높아야 하므로, reported_on(I0030 PRMS_DT)은 최초 신고일로 본다. 운영 226위 "초임계 알티지오메가3 루테인지아잔틴 HMYH"(2026-01-08 신고, 2025 생산 1,814)도 앞뒤 번호와 날짜 순서가 맞아 재신고가 아니다(2026-01·02 신고인데 생산 > 0인 제품 7개, 원인 미확인).

### 2026-11-22 (신제품 중립 처리)
- 관련도순 판매 추정 기준을 2단(생산 > 0 / 나머지)에서 3단(판매 추정 / 신제품 중립 / 아님)으로 바꿨다. 중립 = 생산실적 없음(NULL)이고 신고일이 `max(production_year)`의 12월 31일보다 뒤. 2025년 12월 31일 신고는 중립이 아니다(테스트로 고정). (뒤에 바뀜: PR #54 리뷰로 연도 안 신고·실적 없음도 중립, PR #55로 연도 뒤 신고·생산 0도 중립. 현재 규칙은 PLANNING 3)
- `max(production_year)`가 인덱스 없이 seq scan 57ms라 검색마다 붙으면 안 돼 `idx_product_production_year`(V21)를 더했다. 인덱스 끝값만 읽어 0.03ms.
- 로컬 전후 비교(이름·제조사 일치, 국내용만 SQL로 흉내): 상위 20개는 6개 검색어 모두 판매 추정 20개로 그대로. 판매 추정 바로 다음 20개 중 신제품은 아연 5→20, 홍삼 1→20, 루테인 9→20, 밀크씨슬 5→20, 비타민D 15→20, 유산균 20→20. 마지막 신제품 순위는 홍삼 2,062→889위. 신제품은 원래 최신순으로 앞쪽이라 첫 신제품 순위는 같고, 브랜드 연결·유사도로 앞서던 옛 생산 0 제품만 뒤로 갔다.
- PR #54 /code-review(Important 0 / Nit 3) 반영: 처음엔 "최신 연도 뒤" 신고만 중립이라, 다음 해 실적이 들어오는 날 그해 연말 신고 제품이 한꺼번에 판매 추정 아님으로 내려갈 수 있었다. 최신 연도 안 신고·실적 없음(NULL)도 넣었다(로컬 4,300 → 4,323). 생산 0 보고는 그대로 제외. 생산실적을 한 번도 받지 않은 DB에서 신제품이 중립이 아님을 테스트로 고정했다.

### 2026-11-22 (외부 판매 필터 제안과 비교)
- 사용자가 붙여 준 3단계 필터 안(I0030 표기·섭취방법 → I0310 생산실적 → 쿠팡 매칭, `market_status` 칼럼)을 지금 구현과 대조했다. 대부분 같은 방향이고 이미 구현돼 있다.
- 4.6만 개를 두 규칙으로 나눠 봤다(로컬 활성 46,255). 우리: 판매 추정 12,172 / 중립(신제품) 4,300 / 아님 24,369 / 원료 2,806 / 수출 2,608. 외부: LIKELY 19,358 / UNKNOWN 21,994 / B2B 1,928 / EXPORT 2,975. 판매 추정의 99%, 중립의 99%가 외부 LIKELY와 겹친다. 크게 갈리는 건 2025년 신고·생산 0(2,293)과 우리만 원료로 잡는 738개.
- 놓친 것 하나: "신고 직후 제품은 실적이 없으니 중립으로". 로컬에서 재 보니 2026-03 이후 신고 제품은 전부 생산실적이 없다(I0310 최신 2025년). 검색에서 신제품 약 4,300개가 단종 제품과 같은 줄이었다. 다음 세션 첫 작업으로 정했다.

### 2026-11-22 (필라이즈 기능 조사)
- 사용자가 필라이즈처럼 브랜드로 접근하는 기능을 제안해 메인·`/products`·`/hig/home`·제품 상세를 브라우저로 봤다. 브랜드 Top 20의 링크는 별도 페이지가 아니라 `/search?query=브랜드명`이었다. 우리도 브랜드 검색이 그 브랜드 제품을 먼저 내므로 브랜드 목록은 프론트만으로 된다.
- 가져올 것 5개를 "다음 할 일"에 적었다. 리뷰·평점(인증·검수 운영, 초기엔 비어 있음), 칼럼·Q&A(콘텐츠 운영), 섭취 시간·원료사 설명(공식 데이터에 없고 의료 조언 위험)은 가져오지 않는다. 조합 분석은 3단계 서랍과 같다.

### 2026-11-22 (검색 판매 추정 안에서 브랜드 먼저)
- 배포 뒤 운영 "비타민D" 1위가 브랜드 없는 "100억 유산균 아연&비타민D"(메디오젠 OEM, 2025 생산 241)였다. 검색어를 포함한 판매 추정 제품끼리는 유사도가 같아 최신 신고순으로 갈렸다. 사용자가 브랜드 연결 제품 먼저를 골랐다(생산량순은 단위 미확인).
- 판매 추정·유사도 뒤, 최신순 앞에 `brand_id IS NOT NULL`을 넣었다(처음엔 유사도 앞이었는데 /code-review가 제조사·오타 허용으로 걸린 브랜드 제품이 이름이 더 비슷한 제품을 앞지른다고 짚어 옮겼다. "비타민D" 결과는 같다). 로컬 "비타민D"에서 판매 추정 459개 중 브랜드 연결은 91개, 상위 10개가 모두 브랜드 연결(마이핏·공스킨·뉴로랩스 …). 상위 20개 판매 추정 수는 그대로(비타민D·루테인·아연 20, 홍삼 19).

### 2026-11-22 (검색 관련도순·메인 카드 판매 추정 조건)
- 관련도순에 정확 일치와 판매 추정을 넣었다. 판매 추정을 맨 앞에 둘지 사용자와 이야기했고, 정확 일치·브랜드·이름 일치는 의도를 거의 틀리지 않고 판매 추정은 84% 추정이라 그 뒤에 두기로 했다.
- 상위 20개를 비교하다 이름이 그냥 "비타민D"·"밀크씨슬"인 생산 0 OEM 제품이 정확 일치로 맨 위를 차지하는 걸 봤다(밀크씨슬 29개 중 22개가 판매 추정 아님). 검색어가 성분 이름이면 정확 일치를 쓰지 않게 해 비타민D·루테인·아연은 상위 20개가 모두 판매 추정이 됐다. 밀크씨슬·오메가3는 사전에 없어 그대로다(검토 항목으로 남김).
- 제품명 검색 결과를 보다가, 오타 허용(`<%`)으로 걸린 판매 추정 제품("여에스더 비타민B")이 검색어를 그대로 포함한 제품("여에스더 비타민D 1000IU Essential")보다 앞에 오는 걸 봤다. 이름 일치를 그대로 포함·오타 허용으로 나눠 고쳤다. 표의 숫자는 그대로다.
- 생산실적 없음(NULL)이 생산 0보다 뒤로 가던 것을 테스트로 잡아 같게 고쳤다.
- 메인 카드는 성분별 목록 API에 `onSale=true`를 붙여 쓴다. 화면 필터 토글은 여전히 보류다. 프론트 반영은 프론트 레포에서 한다.

### 2026-11-21 (판매 추정 저장·I0310 batch)
- I0310은 `EVL_YR`만 주면 그해 전체가 온다(2025년 46,271행, 47회, 약 1분 30초). 표본 측정 때는 `LCNS_NO`가 필요한 줄 알고 회사별로 받았다. 회사 목록 순회가 필요 없어져 연도 전체를 덮어쓰는 단발 작업으로 만들었다.
- 실행 주기는 매달 1일 cron(사용자와 정함, KST 09:00).
- `/code-review` 반영: 연도를 고를 때와 달리 전체 조회가 비어 오면 모든 제품 값을 지우던 것, 반쯤 찬 연도로 넘어가던 것(절반 → 90%), 중복 번호 하나로 매달 실패하던 것(신고번호 수 → 행 수로 비교)을 재현 테스트로 확인하고 고쳤다. 다 받은 뒤 건수를 다시 세고, `changed_count`는 값이 바뀐 제품만 센다. 작년 실적 공개 날짜를 몰라 손으로 돌리면 잊었을 때 옛 연도 판정이 조용히 남는다.
- 확인 시각 칼럼은 두지 않기로 했다(처음 안은 3칼럼). 연도 전체를 한 번에 바꾸므로 `job_run`이 같은 정보를 가진다.
- 로컬 실제 실행으로 표본을 다시 대조하다 #92(측정 때 I0030 한도로 인허가번호 누락)가 판매 추정에 들어가 정밀도를 87% → 84%로 고쳤다. 필터 보류 결정은 그대로다.

### 2026-11-21 (판매 추정 1차 규칙 확정)
- C005·I2570은 품목제조보고번호로 조회되지만 건강기능식품이 거의 없었다(표본 100개 중 C005 5개, I2570 0개). 생산중단·폐업·I0030 생산종료 표시도 0개라 단종 신호로 못 쓴다.
- 대신 찾은 I0310 생산실적(제품별 연도 생산량)이 가장 강했다. "2025년 생산 > 0 + 수출용 제외"가 정밀도 87%·재현율 73%(무작위 37%). 후보 비교와 오판 분석은 PLANNING.md 4.
- 놓친 판매 제품 일부는 같은 이름의 옛 신고번호였다(정관장 홍삼정로얄 2009년 번호 생산 0, 2012년 번호 생산 중). 재고 판매로 보이는 제품은 2차 쇼핑 매칭에서 잡는다.
- 다음 순서(사용자와 정함): 문서 PR → 구매 링크·이미지 1차(쿠팡 수동 링크를 달 곳이 없어 먼저) → 판매 추정 저장·I0310 batch → 검색 관련도순·메인 카드 조건 → 격자 카드(병렬) → 2차 쇼핑 매칭. 2차 후보에 링크프라이스 등 제휴 플랫폼 상품 피드를 더했다. 네이버 검색광고 검색량은 성분명 OEM 제품에서 오히려 높게 나올 수 있어 보류.
- 표본 8행(#84, #92, #94, #96~#100)은 C005·I2570·I0030 1시간 100회 제한(`INFO-320`)으로 비었다. 셋 다 쓰지 않는 신호라 다시 받지 않았다.

### 2026-11-21 (판매 가능성 점수로 방향 변경)
- 정답 표본 100개 판정 결과 판매중 39·모름 61·단종 0. 단종은 확인되는 경우가 없어 라벨을 "판매 확인 / 미확인" 두 가지로 바꿨다. 해외에서만 파는 2건(#32, #100)은 미확인으로 고쳐 확인 37 / 미확인 63.
- 서비스 목적(비교 → 구매)상 순서만 바꾸는 걸로는 부족하다고 보고 "판매 추정 제품만" 필터를 두기로 했다. 판매 여부 데이터가 없어 신호(C005 바코드·생산중단, 브랜드 연결, 최근 신고, 수출용)를 점수로 합친다. 네이버 쇼핑 검색 API는 7/31 종료라(NAVER API HUB에도 없음) 쇼핑 매칭은 애드픽 BIZ나 쿠팡 파트너스 API가 되면 붙인다. 가중치·기준점은 사람이 확인한 정답 표본 약 100개의 정밀도·재현율로 정한다(PLANNING.md "검색 결과 표시·노출 순서" 3·4).

### 2026-11-20 (검색 결과 표시·노출 순서 설계 시작)
- 쿠팡 파트너스 가입(사용자). 수동 링크를 만들다 우리 제품명 대부분이 쇼핑몰에서 검색되지 않았다. 제품명은 I0030 원본 그대로(표본 3건 원본·DB 대조)라 파싱 문제가 아니고 신고명과 판매명이 다르다. 운영 `/products/25843` "아연 50 mg (Zinc 50 mg)"은 위탁생산 회사(노바렉스)가 성분명으로 신고한 이름이다.
- 정한 방향(PLANNING.md "검색 결과 표시·노출 순서"): 제품을 숨기지 않고 순서만 바꾼다. 메인 카드는 유통 제품 중 함량 상위, 검색 관련도순은 정확 일치 → 국내 → 유통 → 유사도, 함량순·최신순은 그대로, 구매 링크 유무는 순위에 쓰지 않는다. 카드는 브랜드 위·브랜드 뺀 이름 아래(제조사는 브랜드 자리에 쓰지 않음), 검색 결과는 격자 카드 + 페이지.
- 유통 신호 후보로 C005 바코드연계제품정보를 호출해 봤다. `INFO-110`(활용신청 내역 없음)이라 신청 뒤 커버리지를 잰다.

### 2026-11-20 (매일 수집 cron 첫 정상 실행, 메인 통계 API)
- 11-18 cron은 `logs/` 디렉터리가 없어 리다이렉트에서 실패해 작업이 시작도 못 했다(`job_run`에 기록 없음). 디렉터리를 만든 뒤 첫 실행(11-20 새벽):
  - `incremental`: CHNG_DT=2026-11-15부터(커서 11-16 − 1일, 빠진 날짜까지 한 번에) 259건 받음, 바뀐 제품 179건, 4.5초. 커서 2026-11-20
  - `recall`: 387건 받음, 새 회수 4·목록에서 빠짐 6·다시 올라옴 0(`changed_count` 10), 2.2초
  - 커서 `updated_at`은 앱 `Clock`(Asia/Seoul) 기준이라 `job_run`(timestamptz, UTC 표시)과 9시간 차이로 보인다. 같은 시점이다
- 메인 통계 API(`GET /api/stats`): 제품 수는 검색 목록과 같은 조건(ACTIVE·원료 제외·국내+수출), 성분 수는 성분 목록 API와 같은 사전 전체, 기준일은 I0030 커서 - 1일("이 날짜까지 반영", PR #47 리뷰). 테이블·배치 추가 없이 읽기만 한다. 소식 API는 다음 PR(PLANNING.md "메인 통계·소식 API"에 결정 기록). 소식이 V18(`recall` 등록일·등급)을 쓰므로 제품 이미지 마이그레이션은 V19로 밀린다
- 소식 목록 API(`GET /api/news`): V18로 `recall.registered_at`(CRET_DTM)·`grade`(RTRVL_GRDCD_NM 원문)를 추가하고 회수 수집이 덮어쓴다. 건강기능식품만, DELISTED 포함, `registered_at DESC NULLS LAST, id DESC`, 페이지(최대 50건), 60초 캐시. 항목은 `type`(RECALL)·제목(제품명)·제조사·사유·등급·날짜(등록일의 날짜)
  - CRET_DTM은 소수점 자릿수가 1~6자리로 섞여 온다(로컬 원본 798건). ISO 형식(0~9자리)으로 읽고, 읽지 못하면 수집을 멈추지 않고 null로 둔다. 배포 다음 날 LISTED 행의 null 개수로 확인한다
  - `건강기능식품` 유형 상수를 `Recall.HEALTH_FUNCTIONAL_FOOD`(core)로 옮겨 상세 API와 소식 API가 같이 쓴다

### 2026-11-18 (사이트 공개 뒤 작업 순서)
- 메인 통계·소식 API → 제품 이미지·구매 링크 1차 → 백업·복구 훈련 → 인증 → 계측 → 검색 목록 쿼리 개선으로 정했다.
  - 통계·소식은 프론트 메인이 기다리는 작은 조회 API라 먼저. 이미지·구매 링크는 저장 구조·응답 필드·수동 등록까지만(쿠팡 파트너스 API 자동 매칭은 최종 승인 뒤, PLANNING.md "제품 이미지").
  - 백업을 5단계에서 인증 앞으로 당겼다. 회원·서랍은 식약처에서 다시 받을 수 없는 첫 데이터라, 생기기 전에 백업과 복구 훈련이 있어야 한다.
  - 인증을 계측보다 앞에 둔 건 네이버 검수(동작하는 서비스로 2~3 영업일~1주)를 일찍 시작하려고. 그동안 알림이 없으니 매일 아침 점검(노션 "운영 점검 체크리스트")으로 대신한다. 계측은 4단계(회수 알림 발송)보다는 반드시 앞이다(발송 실패를 모르는 채 메일을 보내지 않는다).
  - 쿼리 개선을 계측 뒤에 둔 건 운영 지표로 개선 전후를 숫자로 비교하려고.
- AWS Budgets 월 예산 알림을 설정했다(사용자, 2026-11-18).

### 2026-11-18 (CloudFront·도메인 연결, 사이트 공개, PR #46)
- CloudFront 배포 `alkkuni-web`(무료 요금제)를 만들고 보안 그룹 80을 `com.amazonaws.global.cloudfront.origin-facing`(IPv4) prefix list로 열고, 배포 화면의 "도메인을 CloudFront로 라우팅"으로 Route 53 A·AAAA 별칭을 만들었다. 동작 3개는 PLANNING.md "배포" 표대로(`-QueryStrings` 포함 확인). 원본 HTTP 80, 기본 타임아웃, 압축 켬, 보안 정책 TLSv1.2_2021.
- 운영 확인(로컬 맥, 휴대폰 데이터):
  - 화면·검색·상세 이동 정상, 휴대폰 데이터 접속 정상, `https://kuromi.click` `HTTP/2 200`
  - 호출 제한: 캐시를 피해(`?t=`) `/api/categories` 60개 동시 → 23개 200·37개 429. 순서대로 40번은 모두 200(첫 요청 뒤 CloudFront 캐시가 답하고, 요청마다 TLS 연결이라 초당 10개를 넘지 않음)
  - 캐시: `/api/categories` 두 번째 `Hit`(`cache-control: max-age=60, public`), `/_next/static` JS `Miss` → `Hit`, 페이지는 `Miss`
  - HTTP → HTTPS `301`, EC2 IP 직접 접속은 타임아웃, Nginx access log에 내 실제 IP
- WAF 속도 제한을 쓰기로 바꿨다. 무료 요금제에 추가 비용 없이 들어 있어 "월 고정 비용"으로 뺐던 이유가 없어졌다. 기본값 300(5분, IP당)은 페이지 한 번에 요청 30~50개(캐시된 정적 파일도 셈)라 페이지 6~10번이면 닿아 1000으로 올렸다. 처음엔 모니터 모드(막지 않고 CloudWatch 지표만)로 시작한다. 기본 관리형 보호(흔한 취약점, IP 평판)는 차단 모드로 켰다.

### 2026-11-18 (Nginx 실제 IP 복원·호출 제한)
- `deploy/nginx/default.conf`에 실제 IP 복원(`set_real_ip_from 0.0.0.0/0`, 보안 그룹에 맡김)과 `limit_req`(`10r/s`, `burst=20 nodelay`, 429)를 넣었다. `/api/`와 `/`를 세고 `/_next/static/`·`/actuator/health`는 뺐다. `X-Forwarded-Proto`는 3단계 인증 PR로 미뤘다(PLANNING.md "보안 운영").
- 로컬 확인(nginx 1.29, 헤더를 돌려주는 가짜 api·web): `nginx -t` 통과. 같은 IP로 `/api/` 30번 연속 → 21번째까지 200, 이후 429(초당 10개가 다시 차서 중간에 200 한 번). 바로 다른 IP는 200. 같은 IP의 `/`도 같은 통이라 429. `/_next/static/` 30번은 모두 200, 헤더 없는 `/actuator/health` 200. `X-Forwarded-For: 1.1.1.1, 211.0.0.1`(앞이 꾸민 값)은 로그에 `211.0.0.1`로 찍혔다.
- PR #45 `/code-review`(Important 3 / Nit 4) 반영: 링크 미리 불러오기가 일반 통을 바로 넘겨 정상 사용자가 429를 받는 문제 → 미리 불러오기 헤더 요청은 따로 넉넉한 통(`30r/s`·`burst=100`). CloudFront 원본 요청 정책이 없어 헤더·쿠키·POST가 원본에 안 가는 문제와, 정적 페이지 `s-maxage` 1년 캐시로 재배포 뒤 옛 HTML이 404를 부르는 문제 → 페이지는 `CachingDisabled`, `/api/*`·페이지는 `AllViewer`·모든 메서드(PLANNING.md "배포"). Nit: `/actuator/health`에도 제한, api·web에 넘기는 XFF를 `$remote_addr` 하나로, IP 단위 한계와 웹훅 제외 시점을 문서에 적음.
- 재확인(로컬): `nginx -t` 통과. 꾸민 XFF는 뒤로 `211.0.0.1` 하나만 넘어감. 일반 `/api/` 30번 → 21번째까지 200. 미리 불러오기 60번 연속은 모두 200이고 바로 이어진 같은 IP 일반 요청도 200(별개 통). 미리 불러오기 200개 동시 → 109개 200·91개 429(상한 유지). 일반 60개 동시 → 21개 200. 같은 IP `/actuator/health` 30번 → 23개 200·7개 429, 헤더 없는 health 200.
- 남은 것(콘솔, 수동): CloudFront 배포, 보안 그룹, Route 53 별칭 → 같은 날 끝냄(위 "CloudFront·도메인 연결").

### 2026-11-18 (호출 제한 두 겹, 검색 색인 차단 방식)
- 호출 제한을 Nginx `limit_req`(IP 단위, 공개 때)와 앱 Bucket4j(회원 단위, 3단계 인증 뒤)로 나눴다(PLANNING.md "보안 운영"). IP로는 "회원 한 명"을 구분할 수 없고(통신사 NAT로 여러 명이 한 IP, 한 명이 IP를 바꿈), 쓰기·비싼 요청은 회원 기준이 맞다. 비로그인 요청은 Nginx에만 맡겨 같은 일을 두 번 하지 않는다. 저장소는 api가 한 대라 메모리로 시작하고, 두 대가 되면 공유 저장소로 옮긴다.
- 검색 색인 차단은 `robots.txt` Disallow·Nginx `X-Robots-Tag` 대신 프론트 페이지의 `noindex` 메타 하나로 했다(프론트 PR #12 `/code-review`). Disallow는 크롤링만 막아 외부 링크로 알려진 URL이 색인되고 noindex도 못 읽게 만든다. `X-Robots-Tag`까지 두면 다시 열 때 지울 곳이 두 군데라 넣지 않는다.

### 2026-11-18 (사이트 공개 당김, web 배포 분리)
- 사이트를 일찍 띄워 실제로 쓰며 버그를 고치려고 "프론트 배포 + CloudFront"를 메인 통계·소식 API보다 먼저 한다. 공개하되 검색 엔진에는 안 걸리게 `robots.txt`·`X-Robots-Tag`로 막고, CloudFront 캐시와 Nginx `limit_req`로 버틴다. IP 제한은 휴대폰 테스트가 불편해 넣지 않는다.
- web 배포를 백엔드와 파일까지 나눴다(PLANNING.md "배포"). 처음엔 `.env` 하나에 `WEB_TAG`를 두고 백엔드 배포가 이어받게 하려 했는데, 백엔드 롤백이 `.prev/.env`를 되살리며 그 사이 배포한 프론트 태그를 옛 값으로 되돌린다. compose·태그 파일을 레포별로 나누고 web compose는 이미지와 같은 sha로 받도록 프론트 레포에 둔다.
- 공유 네트워크는 지금 쓰는 `alkkuni_default`를 그대로 쓴다. 처음엔 이름을 `alkkuni`로 직접 정하고 머지 직전 EC2에서 `down`(볼륨 유지)한 뒤 배포하려 했다. 그냥 배포하면 순서(`up db nginx` → `up --no-deps api`) 때문에 compose가 아직 api가 붙은 옛 네트워크를 지우려다 실패해서다. 그런데 `/code-review`에서 롤백을 지적받아 로컬에서 재현해 보니, 롤백은 `.prev`의 옛 파일로 `up`해서 이름이 거꾸로 한 번 더 바뀐다. `down` 뒤 배포가 실패해 롤백하면 db·nginx·api가 모두 멈췄고(`network alkkuni not found`), `down`을 빠뜨리면 db·nginx는 `alkkuni`, api는 `alkkuni_default`로 갈라졌다. 이름을 그대로 두면 옛 파일과 새 파일이 같은 네트워크를 가리켜 롤백이 안전하고 수동 `down`도 필요 없다.
- 프로젝트 이름은 `name: alkkuni`로 고정했다. DB 볼륨(`alkkuni_db-data`)과 공유 네트워크(`alkkuni_default`) 이름이 프로젝트 이름(기본은 디렉터리 이름)에서 나와서, 디렉터리가 바뀌면 빈 볼륨으로 뜨고 web과 끊긴다. 지금 값과 같아 바뀌는 것은 없다. 다른 프로젝트(`alkkuni-web`)의 web을 nginx가 `web`으로 찾고, 백엔드 재배포가 web을 건드리지 않는 것은 로컬에서 확인했다.

### 2026-11-18 (batch 실행 기록 job_run)
- 4단계 관리자 수동 실행 요청(`collect_request`)과 한 테이블로 합치기로 했다. 요청 행이 그대로 실행 기록이 되는 설계라 테이블이 하나로 끝난다. 지금은 실행 기록 칼럼만 두고, 4단계에서 `REQUESTED` 상태·요청자·요청 시각을 더하고 `started_at`의 NOT NULL을 푼다(V17 주석).
- 기록은 `JobLock.withLock` 한 곳에서 한다. 모든 작업이 지나는 곳이라 작업마다 넣지 않아도 되고, 잠금 실패도 같은 자리에서 FAILED로 남는다. 작업 이름은 잠금 키가 아니라 `alkkuni.job` 값이다. 잠금 키 `I0030`은 수집·연결 작업 여섯 개가 같이 써서 무엇이 돌았는지 구분되지 않는다.
- 기록은 잠금 연결(autocommit)로 바로 커밋한다. 작업 트랜잭션과 따로라 작업이 롤백돼도 FAILED가 남는다(`RecallSnapshotApplier`처럼 먼저 커밋하고 뒤에서 실패하는 작업도 그대로 FAILED).
- 건수는 block 인자 `JobRun`으로 받는다. 기존 `{ linker.link() }` 같은 호출은 인자를 안 써도 그대로 컴파일돼, 건수가 필요한 수집 작업 3개만 고쳤다. 증분·초기 적재는 total_count 검사 전에 건수를 넣어 "덜 받아 실패"한 날도 몇 건 받았는지 남는다. 연결 작업(`link-*`, `mark-export`)은 손으로 돌리는 작업이라 건수 없이 상태만 남긴다.
- `/code-review` 반영: 시각을 `timestamptz`로 바꿨다(다른 테이블은 KST `TIMESTAMP`). 주 용도가 "DB `now()`로부터 몇 시간 지났나"인데, KST 숫자를 `TIMESTAMP`에 넣으면 UTC인 `now()`와 9시간 어긋나 "26시간째 성공 없음"이 35시간에야 울린다. 넣을 때는 `OffsetDateTime`을 쓴다(`LocalDateTime`이면 세션 시간대 UTC로 읽혀 또 어긋난다). 그 밖에 기록이 작업 결과를 바꾸지 않게 했다: `Throwable`(OOM)도 FAILED로 남기고, unlock·FAILED 기록이 연결 끊김으로 실패해도 원래 예외에 `addSuppressed`로 붙이며, SUCCEEDED 기록 실패는 로그만 남긴다. 건수는 페이지마다 갱신해 도중 실패에도 남는다. 제품 이미지 마이그레이션은 V18이 된다.
- 프로세스가 죽으면 RUNNING으로 남는다. 따로 정리하지 않는다. Grafana의 "26시간째 성공 없음" 규칙이 실패·미실행·멈춤을 함께 잡기 때문이다. `run-job.sh`가 api unhealthy로 JVM을 띄우지 않은 날도 행이 없어 같은 규칙에 걸린다.

### 2026-11-18 (기본 배포 마무리, PR #42)
- 1단계 기본 배포를 끝냈다. 운영 측정값을 한곳에 모은다.
  - 배포 끊김(PR #39): Nginx 502 15~16초, `api healthy` 17초(#37·#38은 31초, 끊김은 안 잼)
  - 첫 적재(2026-11-16): 46,401건, S3 원본 47페이지, 후처리 4개, 회수 389건. 메모리 피크는 위 미해결 질문 "2GB". 적재 중 검색 타임아웃 2회는 CPU 경합(batch+db가 vCPU 2개 포화)
  - `ANALYZE product`(PR #40 배포 뒤): 약 11분 → 31.8초(`attstattarget` 0 확인)
  - 검색 "비타민C" EC2 안 curl(PR #41 배포 직후 새 커넥션 풀): 370~404ms → 260~317ms(중앙값 약 285ms). 줄어든 양이 운영 JIT 컴파일 시간(108~120ms)과 맞는다
- `deploy.sh`가 Parameter Store 값의 앞뒤 공백을 거부한다. 콘솔에 붙여 넣다 버킷 이름 끝에 공백이 들어가 첫 적재가 S3 400으로 실패했다(2026-11-16). 작은따옴표 검사와 같은 자리이고, 거부하면 `pipefail`로 `.env`를 만들기 전에 배포가 멈춘다. 처음엔 스페이스·탭만 봤다가 `/code-review` 뒤 넓혔다: 끝 CR·NBSP(콘솔 붙여 넣기에서 잘 들어감)는 그냥 통과했고, 탭·줄바꿈은 `--output text`에서 칸이 늘거나 줄이 갈라져 값이 잘리거나 빈 줄이 `.env`에 들어갔다. 지금은 칸 수(`NF != 2`)와 `[[:space:]]`·NBSP를 본다. 끝 공백·앞 공백·끝 CR·끝 줄바꿈·끝 NBSP·앞 탭·가운데 탭 거부, 가운데 공백(비밀번호에 쓰일 수 있음) 통과를 macOS awk와 Amazon Linux 2023 gawk에서 확인.
- `compose.prod.yaml`의 `mem_limit` ponytail 주석을 실측 근거로 바꿨다. 값은 모두 한도 안이라 그대로다.
- cron은 레포 파일 + 배포 설치 대신 EC2에 직접 등록한다. 지금은 두 줄이고 거의 바뀌지 않아 배포 스크립트를 키울 이유가 약하다. 서버를 다시 만들 때 빠지지 않게 `docs/guide/aws-setup.md`(로컬 전용) 10단계에 명령을 적었다. 4단계 관리자 수동 실행(1분 폴링)으로 줄이 늘고 스크립트와 함께 바뀌게 되면 그때 레포 파일로 옮긴다.

### 2026-11-18 (인기 순위 배치 없앰, PR #42)
- 메인 인기 성분 순위를 하루 한 번 배치로 순위 테이블에 저장하던 계획을, `GET /api/home/popular`가 요청 때 최근 7일 카운트를 `GROUP BY`로 합치고 `max-age=60`으로 CloudFront에 맡기는 방식으로 바꿨다(PLANNING.md "메인 인기 성분" 2). 집계 대상이 7일 × 성분 수(많아야 약 1,500행)라 수 ms이고, 사용자 수와 상관없이 집계는 1분에 최대 한 번이다(CloudFront 캐시 정책에 이 경로가 있을 때). 배치 작업·순위 테이블·cron 줄이 없어지고 순위 반영이 하루에서 최대 약 2분(CloudFront 60초 + 브라우저 60초)으로 빨라진다. `/code-review`에서 응답 헤더를 `s-maxage` 방침에 맞추고, 프론트 서버 캐시(`"use cache"` 기본 15분)가 겹치면 더 늦어진다는 점을 PLANNING.md에 적었다. 기간·단위를 넓혀 집계가 느려지면 그때 배치를 들인다.
- 같은 날 cron으로 남는 것을 정리했다. 매일 증분·회수 수집(직접 등록), DB 백업(공개 전), 관리자 수동 실행 요청 확인(4단계, 1분 폴링). 관리자 실행은 상주 워커(`@Scheduled`·`LISTEN/NOTIFY`)로 바꾸면 즉시 시작되지만 batch JVM이 항상 메모리를 차지해(t4g.small 2GB, 첫 적재 때 남은 메모리 최소 337MiB) cron 폴링을 유지한다(ADR-009).

### 2026-11-17 (유휴 검색 지연, PostgreSQL JIT 끔, PR #41)
- 운영 유휴 검색("비타민C") API가 서버 안 curl로 370~404ms였다(로컬 약 95ms, 노션 실측의 "로컬 14~53ms"는 다른 검색어 값이라 비교 기준을 고침). 한 요청의 쿼리를 다 찍어 보니 목록 쿼리가 대부분이고 count가 그다음, 나머지는 1ms 미만이다.
- 원인: 목록 쿼리의 계획 cost(약 16만)가 `jit_above_cost`(기본 10만)를 넘어 실행마다 LLVM JIT 컴파일이 붙었다. 운영(t4g, ARM)에서 컴파일만 108~120ms로 목록 쿼리 270~299ms의 약 40%다(로컬은 31~39ms). 같은 커넥션에서 6번째부터는 generic plan으로 바뀌어 JIT가 빠지지만(운영 204~219ms), 트래픽이 적고 Hikari 커넥션이 30분마다 바뀌어 운영 요청은 대부분 JIT 구간에 있다. JIT는 결과를 재사용하지 않고 실행마다 버려 큰 분석 쿼리에서만 이득이다.
- 해결: api의 DB 접속 옵션(`spring.datasource.hikari.data-source-properties.options: "-c jit=off"`)으로 api 연결에만 JIT를 끈다. 로컬, api를 새로 띄운 직후 30회 × 2(DB 서버는 JIT 켬 그대로): 중앙값 104ms → 85~86ms, p90 178~181ms → 142ms. 같은 조건에서 DB 서버 전체를 끈 것(87~88ms)과 같다. 컨텍스트 테스트가 api 연결의 `SHOW jit` = `off`를 확인한다. 운영 수치는 배포 뒤 노션 트러블슈팅 글에 적는다.
- 처음엔 compose에서 DB 서버 전체를 껐다가(`postgres -c jit=off`) `/code-review` 뒤 접속 옵션으로 바꿨다. 서버 설정은 배포 때 db 컨테이너를 다시 만들어 옛 api 연결이 끊기고, 큰 쿼리를 도는 batch까지 JIT가 꺼지며, Testcontainers 테스트 DB에는 빠진다. 접속 옵션은 셋 다 없다. 운영에서 psql로 직접 잴 때는 서버 기본값(JIT 켬)이라 `SET jit = off`를 먼저 한다. `jit_above_cost`를 올리는 방법은 기준값을 또 정해야 하고 api에 JIT로 얻을 쿼리가 없어 끄는 쪽이 단순하다.
- 남은 것: JIT를 빼도 운영 목록 쿼리는 로컬의 2~3배다(t4g 코어). 걸린 9,042개 전부에 함량 LATERAL 조회와 `word_similarity`를 돌린 뒤 20개만 남기는 구조라, 함량순이 아닐 때 LIMIT 뒤로 옮기는 것을 따로 본다. "다음 할 일" 3번에 올렸다.

### 2026-11-17 (ANALYZE product 느림, PR #40)
- 운영 첫 적재 뒤 수동 `ANALYZE product`가 약 11분 걸렸다(4.6만 행, 16만 행인 `product_ingredient`는 금방 끝남). 로컬도 5분 30초로 재현됐다. 2026-11-07에 "원인 미확인"으로 취소했던 것과 같은 현상이다.
- 원인: DB collation이 libc `en_US.utf8`이고, glibc `strcoll`은 한글 문자열에서 길이의 제곱에 비례해 느려진다(길이 2배 → 시간 4배, 545자 비교 1회 16ms, ASCII는 선형). 통계를 만들 때 표본 값을 정렬하는데, 열별로 재 보니 `precautions` 264초, `functionality` 39초, `standard_text` 3초였다. `precautions`는 앞부분이 같은 긴 값이 많아 비교가 특히 비싸다. 같은 데이터를 `C` collation으로 정렬하면 0.13초.
- 해결: V16에서 두 열을 `SET STATISTICS 0`으로 ANALYZE 대상에서 뺐다. 두 열은 화면 표시와 Kotlin 카테고리 판정에만 쓰고 SQL 조건·정렬에는 쓰지 않아 플래너 통계가 필요 없다. 로컬 `ANALYZE product` 5분 30초 → 14.9초. DB collation을 `C`로 바꾸는 방법은 DB를 다시 만들어야(덤프·복원) 해서 고르지 않았다. 나중에 이 열을 조건·정렬에 쓰게 되면 `SET STATISTICS -1`로 되돌린다.
- 운영 측정(배포 뒤 `ANALYZE product` 시간)은 배포 마무리 PR에서 적는다. 유휴 검색 지연(280~386ms)은 이 문제와 별개로 따로 조사한다.
- 제품 이미지 마이그레이션은 V17로 밀렸다(이어 `job_run`이 V17을 써서 V18, 2026-11-18).

### 2026-11-16 (S3 RawStore, 첫 배포)
- 첫 배포(PR #37) 성공, `api healthy: 31초`. 처음엔 OIDC 신뢰 정책의 `sub`가 맞지 않아 `AssumeRoleWithWebIdentity`에서 거절됐다. 이 레포는 GitHub immutable subject가 켜져 있어 `sub`가 `repo:<owner>@<ownerID>/<repo>@<repoID>:ref:...` 형식이다. 신뢰 정책을 이 값으로 고쳤다(`StringEquals` 유지). 두 번째 배포(PR #38)도 31초, `.prev/` 백업 확인.
- 유휴 메모리 기준값(두 번째 배포 직후, 데이터 없음): api 316.5MiB/640, db 53.4MiB/512, nginx 4.3MiB/64, 호스트 used 671Mi·available 973Mi, swap 0. 컨테이너 합계 약 374MiB라 OS·Docker·SSM 몫이 약 300MiB. 평소(3개)는 여유가 있고, batch가 붙는 적재 중 피크는 운영 첫 적재에서 잰다(미해결 질문 "2GB로 컨테이너 4개").
- `RawStore`를 인터페이스로 바꾸고 `LocalRawStore`(기존 코드)·`S3RawStore`로 나눴다. `alkkuni.raw-store.type`(기본 local)으로 고르고, 운영 compose가 `s3`와 `RAW_STORE_BUCKET`(Parameter Store)을 넘긴다. 키는 `raw/{service}/{수집 시각}/{name}`으로 로컬 경로와 같은 모양이다. 자격 증명은 EC2 인스턴스 역할(SDK 기본 체인).
  - 고른 방식: batch 코드에서 페이지마다 바로 올린다. 호스트에서 batch가 끝난 뒤 `aws s3 sync`로 올리는 안(코드 변경 0)도 봤지만, Docker 볼륨 내부 경로에 묶이고 업로드 전에 EC2가 죽으면 그 회차 원본을 잃고 로컬 정리가 따로 필요해서 버렸다. 원본을 먼저 저장한다(ADR-002)는 순서도 코드에서 바로 올려야 지켜진다.
  - 올리기에 실패하면(SDK 재시도 뒤) 예외로 잡이 실패한다. 원본 없이 적재를 이어가지 않는다.
  - AWS SDK v2 `s3`만 직접 쓴다(쓰는 건 `putObject` 하나라 Spring Cloud AWS는 과하다). HTTP 클라이언트는 JDK 기반 `url-connection-client`만 두고 기본으로 딸려오는 `netty-nio-client`·`apache5-client`(2.59부터 동기 기본값)는 뺐다. batch.jar 52.5MB → 63.7MB(기본 클라이언트) → 61.3MB(+8.9MB, 대부분 `s3` 4.4MB·`sdk-core` 1.1MB·`regions` 1.0MB). 메모리 영향은 첫 적재에서 같이 잰다.
  - 테스트: LocalStack(Testcontainers, `localstack/localstack:4.9` 고정)으로 키·본문, 없는 버킷 예외, 설정값으로 구현 선택을 확인.
  - `/code-review` 8건 중 4건 반영: 버킷이 비면 기동에서 실패(`require`, 수집 시작 뒤가 아니라), `apache5-client` 대신 `url-connection-client`(위), Dockerfile의 `data/raw` 볼륨 주석·mkdir 정리, `destroyMethod` 중복 제거. 확인한 1건: 컨테이너가 인스턴스 역할을 받으려면 IMDSv2 hop limit 2 이상이어야 한다. EC2에서 `docker run --rm amazon/aws-cli sts get-caller-identity`가 `assumed-role/alkkuni-ec2`로 나와 통과(AL2023 기본값). 넘긴 3건: `RAW_STORE_BUCKET` 없으면 배포 실패(Parameter Store 값을 먼저 만들어 해결), 남는 `raw-data` 볼륨(비어 있음, EC2에서 `docker volume rm alkkuni_raw-data`), 리전 하드코딩(`deploy.sh`도 같은 값을 고정, 리전을 옮길 계획 없음).
  - 운영 `raw-data` 볼륨과 `RAW_STORE_DIR`은 지웠다(운영에서 batch를 돌린 적이 없어 옮길 원본이 없다). `RAW_STORE_BUCKET`이 `.env`에 없으면 compose가 시작되지 않으니, Parameter Store 값을 먼저 만들고 머지한다.

### 2026-11-16 (제품 이미지 작업 나눔)
- `product.image_url` 관리자 등록을 둘로 나눴다. 관리자 권한(`Member.role`)은 3단계, 관리자 API는 4단계에 있어서 2단계 안에서는 끝낼 수 없다. 2단계에서는 컬럼과 응답 필드만 만들고 인기 제품 몇 개는 SQL로 넣는다. 그러면 프론트가 아이콘과 이미지를 바로 나눠 보여줄 수 있다. 등록·수정 API는 4단계 관리자에 붙인다. 방법 자체(제형 아이콘 기본, URL만 저장)는 PLANNING.md "제품 이미지"(2026-11-06) 그대로다.
- 구매 링크(수동 등록)도 같은 이유로 나눴다. 2단계에서는 `ShoppingLink` 테이블과 응답 링크만 만들고 인기 제품 링크는 SQL로 넣는다. 등록·수정 API는 4단계다. 쿠팡 파트너스 API 자동 매칭은 최종 승인 뒤(다음 버전) 그대로다.

### 2026-11-15 (모니터링·관리자 화면·메인 API 계획)
- 모니터링·알림과 관리자 화면 위치를 정해 PLANNING.md에 기록(`docs/monitoring-plan`). 코드 변경 없음.
  - 모니터링 EC2에 Grafana·Prometheus·Loki 직접 운영. Grafana Cloud 무료 등급(에이전트만, 관리 부담 최소)도 비교했지만 직접 운영 경험을 택했다. 앱 EC2 2GB에 같이 올리는 안은 `mem_limit` 합계 때문에 제외. 서버가 늘어 ADR-004(월 3만원)를 넘으므로 띄울 때 ADR-004를 고친다.
  - 알림은 Grafana Alerting → Slack이 주, CloudWatch는 보조(두 EC2 상태 검사만, 모니터링 서버가 죽었을 때를 위해). n8n은 Slack을 Grafana가 직접 보내므로 지금 두지 않는다. 아침 요약·카카오톡·Slack 버튼 연동이 필요해지면 추가.
  - Grafana는 Tailscale로만 접속해 앱 EC2와 같은 "인바운드 0개" 원칙을 지킨다. 아이패드는 Grafana kiosk 현황판 + 관리자 웹.
  - 관리자 웹은 Next.js `/admin`(PLANNING.md "별도 관리자 서버 없음"과 같은 방향). 보기는 Grafana, 조작은 관리자 웹으로 나눈다.
- 메인 통계·소식 API를 계획에 추가(PLANNING.md "메인 통계·소식 API"). 프론트 PROGRESS의 "백엔드에 걸린 것"에 있었는데 백엔드 계획에 빠져 있었다. 2단계 남은 작업과 함께 한다. 소식의 날짜는 `recall`에 원본 등록일이 없어(`first_seen_at`만 있음) 구현 PR에서 정한다.

### 2026-11-15
- CI/CD 워크플로와 배포 스크립트(`chore/ci-cd`, PR #37)
  - `ci.yml`과 따로 두려던 `deploy.yml`을 `ci-cd.yml` 하나로 합쳤다(11-13 "분리" 결정을 뒤집음). 파일을 나누면 배포가 CI 완료를 `needs`로 기다릴 수 없어 `workflow_run`이 필요하고 흐름이 두 파일로 갈린다. 권한은 job별 `permissions`로 배포 job에만 `id-token: write`, 포크 PR은 `if`(main 푸시만)와 IAM 신뢰 정책 `sub`가 막는다. 필수 체크 이름은 job 이름(`build`)이라 바뀌지 않는다.
  - 워크플로 전체 `cancel-in-progress`는 PR일 때만 켠다. main에서 켜면 연속 푸시 때 배포 중인 실행이 취소된다. main 실행은 같은 그룹이라 한 번에 하나씩 돌아 배포가 겹치지 않는다. 배포 job에 따로 그룹을 두지 않는다(리뷰 반영, 중복).
  - 배포 job은 `ubuntu-24.04-arm`에서 arm64 이미지를 네이티브로 빌드, `provenance: false`(증명 매니페스트도 ECR 수명 주기 10개에 세어짐), 태그 sha·latest. SSM `send-command`로 이 커밋의 `deploy/deploy.sh`를 실행하고 결과를 5초 간격으로 최대 10분 기다린다(`aws ssm wait`는 약 100초로 짧다).
  - `deploy/deploy.sh`: 새 파일(compose·Nginx 설정·`run-job.sh`·`.env`)을 `.next/`에 받고 ECR pull까지 성공해야 교체한다. 교체 전 파일은 `.prev/`. 이후 `up -d --wait db nginx` → `up -d --no-deps --wait api`(180초) → Nginx reload → Nginx를 거친 `/actuator/health` 중 하나라도 실패하면 `.prev/`로 되돌려 다시 띄우고 실패로 끝난다(REVIEW.md "헬스 체크 실패 시 롤백"). 이미지 태그가 `.env`에 있어 파일 묶음을 되돌리면 이미지도 되돌아간다. 적용된 마이그레이션은 남고, 첫 배포는 되돌릴 것이 없어 실패만 한다. 가짜 docker·aws·curl로 성공·api 실패 롤백·pull 실패(무변경)·Nginx 실패 롤백·롤백 실패·작은따옴표 값 거부·첫 배포 실패 7가지를 확인.
  - `deploy/run-job.sh`: api healthy를 2분까지 확인한 뒤 `run --rm --no-deps batch`. PR #36에서 batch `depends_on: api`를 빼서 순서 확인을 여기로 모았다. cron 등록은 운영 첫 실행 때.
  - 확인: actionlint·shellcheck 통과, `compose.prod.yaml config` 통과. 배포 job은 AWS 리소스가 없어 실행하지 못했다.
  - `/code-review` 반영: 자동 롤백(위), ERR trap이 함수 안 실패에도 걸리게 `set -E`(시뮬레이션에서 롤백이 안 돈 원인), db를 healthy까지 기다림(api를 `--no-deps`로 띄워 첫 배포에 initdb 전 접속 실패), SSM 래퍼 `set -eu`(Ubuntu `/bin/sh`는 dash라 `pipefail`이 없어 첫 줄에서 실패), `.env` 값 작은따옴표 감싸기(compose가 `$`·` #`를 해석해 비밀번호가 조용히 잘림), 결과 폴링은 `InvocationDoesNotExist`만 대기로 보고 다른 오류는 바로 실패. 의도됨: 레포 경로를 `deploy.sh`에 둠(직접 롤백 실행 때 인자 하나로 끝나게), DB 비밀번호 변경은 `ALTER USER` 먼저(주석).
  - `/security-review`: 신뢰도 8 이상 없음. 보고 기준 아래(5)였던 "롤백 때 api 로그가 공개 Actions 로그로 나감"을 반영: 컨테이너 로그는 EC2 `/opt/alkkuni/logs/deploy-<sha>.log`(600)에만 쓰고 SSM 출력에는 경로만 남긴다. 공개 레포라 Actions 로그는 누구나 보고, 앱 로그에 나중에 개인정보가 섞이면 배포 실패 때 새어 나간다.
  - 역할 ARN·인스턴스 ID를 `vars`에서 `secrets`로 옮김(2026-11-16). 공개 레포라 Actions 로그를 누구나 보는데, `vars` 값은 스텝 헤더(`with:`·`env:`)에 그대로 찍혀 계정 ID와 인스턴스 ID가 공개된다. 자격 증명은 아니지만(신뢰 정책 `sub`가 main 고정) 역할 이름 추측 같은 정찰 재료라 가린다. 대가는 로그에서 값이 `***`로 보이는 것.

### 2026-11-13
- Dockerfile·운영 compose·Nginx(`chore/dockerfile`, PR #36). 기본 배포의 첫 단위다.
  - `Dockerfile`: `eclipse-temurin:21-jre-alpine`(툴체인 21, arm64 지원), 비루트 `app`, `-XX:MaxRAMPercentage=60.0`(리뷰 반영, 아래). 프로필은 이미지에 넣지 않고 compose에서 준다(같은 이미지를 로컬에서도 띄움). 헬스 체크는 api에만 필요해 compose에 뒀다(batch는 웹 서버 없이 끝나는 컨테이너).
  - `compose.prod.yaml`: nginx·api·db 상주, batch는 `profiles: [job]`이라 `run --rm --no-deps batch --alkkuni.job=…`으로만 돈다. api가 healthy(Flyway 끝)인 뒤에 돌리는 순서는 `deploy.yml`·cron이 지킨다. `mem_limit` nginx 64m·api 640m·batch 640m·db 512m는 첫 추정값이고 실측으로 고친다. 원본은 S3 `RawStore` 전까지 `raw-data` 볼륨.
  - 로컬 확인(arm64, 별도 compose 프로젝트): prod 프로필로 기동, Flyway V1~V15 적용, Nginx를 거친 `/actuator/health` UP·`/api/categories` 200·`/` 502(web 없음), batch `link-categories` 정상 종료, 볼륨 쓰기 권한(app 사용자) 확인. JVM 힙 상한 384MB(640MB의 60%). 유휴 메모리 api 317MB·db 47MB·nginx 11MB. 이미지 api 406MB·batch 386MB.
  - `/code-review` 반영: 힙 75% → 60%(640m에서 힙 밖 여유가 160MB뿐이라 커널 OOM 위험), 로그 회전(`max-size 10m`·3개), 운영 DB `postgres:17-alpine` → `postgres:17`(테스트와 같은 glibc 정렬), 필수 변수 `${…:?}`(빈 값이면 compose 단계에서 실패, 로컬로 확인), batch의 `depends_on: api` 제거와 `run --no-deps`(배치 실행이 api를 다시 만들거나, api unhealthy 때 배치가 막히지 않게), `stop_grace_period: 30s`(Spring graceful shutdown 30초).
  - 의도됨으로 둔 것: db `shm_size`(4.6만 건이라 64MB로 충분, shm은 메모리 한도에 들어가 늘리면 2GB 예산을 쓴다. "could not resize shared memory"가 보이면 올린다), `mem_limit` 합계 1,856MB(실측 대상, 힙을 낮춰 위험은 줄었다), jar 레이어 분리(`deploy.yml` PR에서 분리 전후 ECR push 크기를 재고 넣는다), 포트 80 전체 바인딩(보안 그룹이 막고 CloudFront 때 prefix list로 연다).
- 기능성으로 찾기(`feat/category-filter`, PR #35). 원래 의도는 "성분을 몰라도 눈 건강 제품을 쇼핑"이라, `category=`를 성분 목록 안의 필터로만 두지 않고 `/explore`의 `ingredient`를 선택으로 바꿨다(성분·카테고리 중 하나 필수). 카테고리만 고르면 최신순이고 함량 조건은 400, 항목에 `functionalMaterials`·`categories`를 붙인다. 카테고리 목록 API(`GET /api/categories`), 비교·상세 응답 `categories`. 결정은 PLANNING.md "기능성으로 찾기".
  - 카테고리는 하나만, 검색 API에는 붙이지 않음(2026-11-13 사용자 확인). 인기순은 아직 없어(계획만 있음) 인기 순위 작업 때 제품별 조회 카운트로 붙인다.
  - `product_category` 조회용 엔티티(`ProductCategory`, 복합 키)를 core에 뒀다. 쓰기는 지금처럼 batch `CategoryLinker`(JDBC)만 한다.
  - 로컬 측정(각 4회, 첫 회 제외): 카테고리 목록 27~30ms, `category=EYE`(3,832건) 23~26ms, 가장 큰 `CIRCULATION`(8,633건) 40~43ms, `category=EYE&ingredient=아연` 25~53ms. 필터는 PK `(product_id, category)` 상관 `EXISTS`다.
  - 프론트 연동 때 전달: `baseIngredientId`가 nullable이 됐고, `sort` 기본값이 성분 유무에 따라 다르다.
  - `/code-review` 반영: `sort`의 `defaultValue`를 없애며 `sort=`(빈 값)가 400이 되던 회귀를 고침(빈 값은 기본값), `category=`도 고르지 않은 것으로 봄. 성분이 없으면 함량 조회 쿼리를 보내지 않음, 상세의 단건 카테고리 조회 정리, 카테고리 목록의 `code`를 `toRef()` 한 곳에서 만듦, enum 값 변경 시 배포 순서(`link-categories` 먼저)를 `ProductCategory` KDoc에.
  - 의도됨으로 둔 것: `(category, product_id)` 인덱스는 넣지 않았다. 가장 큰 `CIRCULATION` 첫 페이지 `EXPLAIN ANALYZE` 45.6ms 중 `product_category` 스캔은 4.3ms(9,111행)이고 대부분은 `product` 전체 스캔(36.9ms, 최신순 정렬)이다. 인덱스로 줄일 수 있는 건 약 4ms라 마이그레이션을 늘리지 않는다. 느려지면 볼 곳은 최신순 정렬 쪽이다. 카테고리 목록 서버 캐시는 27~30ms이고 CloudFront 60초 캐시가 있어 보류, 모든 목록에 `functionalMaterials`를 싣는 건 성분 목록에서도 원료를 보여줄 수 있어 그대로.
- 기능성 카테고리 판정과 저장(`feat/functional-category`, PR #34). 화면의 "눈·간·혈당" 필터용이다. I0030 기능성 원문은 자유 문장이 아니라 고시 문구를 이어 붙인 것이어서(`[원료]`·①②·가운뎃점), 문구 단위로 쪼개면 표기가 거의 통일된다. 원료 기능 문구는 2,009종이고 상위 50개가 출현의 85%다. 조사 스크립트와 검토 표는 `data/category-tools/`(로컬 전용).
  - 카테고리 24개. 작은 카테고리(위 193·키 성장 95·모발 80개)도 그대로 둔다. 로컬 원료 제외 43,449개 중 31,142개에 하나 이상(혈행 8,633·장 7,556·항산화 7,331 … 뼈 504).
  - 영양소 기능 문구("…에 필요", 칼슘·비타민 D의 "골다공증 발생 위험 감소")는 쓰지 않는다. 쓰면 종합비타민이 눈(비타민 A)·면역(아연)·항산화(비타민 E)에 모두 들어가 카테고리가 종합비타민으로 채워진다. 골다공증 문구가 있는 10,704개 중 7,854개는 칼슘 없이 비타민 D만 있는 제품이라 뼈에서도 뺐다. 비타민·무기질은 성분으로 고른다. 그래서 영양소 문구만 있는 12,258개는 카테고리가 없다.
  - 문구마다 매핑하는 대신 어간 규칙 + 제외 어간으로 한다(롱테일이 길고 새 표기도 잡힌다). 실제 데이터에서 찾아 막은 오분류: "눈의 피로" → 피로, "갱년기 남성" → 여성, 요로·질내 유익균 → 장, 원료명 "루테인지아잔틴"의 "인지" → 기억력(콜론 앞이 문구가 아니면 원료명으로 지움), 영문 병기 때문에 체지방 문구가 통째로 빠지던 것. 사례는 `FunctionalCategoryTest`.
  - 카테고리 사전 테이블은 두지 않았다. 규칙(어간)이 코드에 있어 목록이 두 곳에 생긴다. `product_category`에는 enum 이름을 저장한다. 원문에서 계산하는 값이라 FK는 `ON DELETE CASCADE`.
  - 적재 때 `ProductUpserter`가 기능성 원문이 바뀐 제품만 다시 쓰고, 기존 제품과 규칙 변경은 `link-categories`(바뀐 행만 지우고 넣음, 로컬 첫 실행 75,068행 약 5초, 다시 돌리면 0행).
  - `/code-review` 반영: `면역증진`·`면역조절` 어간 추가(로컬 3개), `CategoryLinker` 파일 분리, INSERT 칼럼 이름 명시, 원문이 같으면 적재 때 다시 쓰지 않음(판정 버전을 올려 다시 적재할 때 왕복 약 9만 회), 카테고리가 사라지는 적재 테스트.
  - 의도됨으로 둔 것: `link()`가 원문 전체(약 17MB)를 한 번에 읽는다. 하루 한 번 이하 도는 배치이고 `BrandLinker`·`ExportMarker`와 같은 방식이다. 배포 때 batch 실행 중 `docker stats`로 재서 부족하면 키셋 페이지로 나눈다. 판정 규칙에 버전이 없어 규칙을 바꾼 뒤 `link-categories`를 빠뜨리면 옛 판정이 남는다. `mark-export`·`link-brands`도 같은 구조라 배포 PR에서 "배포 후 재판정 작업" 단계로 함께 다룬다.
- 수출용 제품 표시·정렬·필터(`feat/export-last`, PR #33). 브랜드 검색을 최신순으로 바꾸자 "애터미" 첫 페이지 20개 중 15개가 최근 몰려 신고된 국가별 수출용("석류미인(태국)", "(대만)" …)이 됐다. 국내에서 살 수 없어 지우지는 않고 모든 정렬의 첫 키로 뒤로 보낸다.
  - 식약처 데이터에 수출 여부 칸이 없어 제품명으로 판정한다. 이름에 "수출"이 있으면 수출용(2,569개)이고, "수출겸용"(국내도 판매)·"수출명: …"(국내 제품의 수출 이름) 5개는 뺀다. 괄호 안이 국가명만이면 수출용(39개, 대부분 애터미 국가별 제품)이고, "(호주산)" 같은 원산지는 걸리지 않는다.
  - 판정은 처음에 DB 생성 칼럼(정규식)으로 했다가 `/code-review` 뒤 Kotlin(`ExportName`) + 일반 칼럼으로 바꿨다. 생성 칼럼은 규칙(국가 목록)을 바꿀 때마다 칼럼을 지우고 테이블 전체를 다시 써야 하고(그 뒤 통계가 낡아 "루테인" 검색 68ms, `ANALYZE` 뒤 33~35ms), 표기 사례를 DB 없이 테스트할 수 없었다. 지금은 Product가 이름을 정할 때 판정하고, 기존 제품은 `mark-export`로 다시 판정한다(성분·브랜드 연결과 같은 방식). V14는 기본값 있는 칼럼 추가라 테이블을 다시 쓰지 않는다(로컬 0.009초). 같은 2,608개로 판정됐다.
  - 기본(`market=all`)은 모두 보여주되 수출용을 뒤로, `domestic`·`export`로 고른다. 기본을 국내용만으로 하지 않은 이유: 수출용만 있는 브랜드(ZIGUNUK 11개)를 검색하면 0건이 되고, 잘못 판정된 국내 제품을 찾을 길이 없어진다.
  - 응답 `exportOnly`로 화면이 "수출용" 배지를 단다. 브랜드 목록은 `domesticCount`·`exportCount`로 나누고 국내 수로 정렬한다. 애터미는 347개 중 245개가 수출용이라 전체 수로는 1위, 국내 수로는 6위다.
  - `/code-review`에서 의도됨·해당 없음으로 둔 것: 관련도순에서 이름이 정확히 맞는 수출용도 뒤로 간다("아연" 검색에서 이름 일치 수출용 9개). 국내 사용자 서비스라 국내 제품을 먼저 둔다. "수출/내수 겸용"·"(호주)" 같은 오판 표기는 로컬에 없다(수출용 2,608개 중 내수·겸·국내 0건, 국가명 규칙 39개 모두 수출 제품). 브랜드 검색에서도 브랜드 수출용이 다른 브랜드 국내 제품보다 뒤에 갈 수 있지만, 같은 원칙(수출용은 뒤, 필요하면 `market`)으로 둔다. 로컬에서 "애터미"가 이름·제조사에 든 다른 브랜드 제품은 0건이다.
  - 정렬 첫 키 추가 비용은 없다. "루테인" 검색 SQL `EXPLAIN ANALYZE` 6회: 키 없음 8.8~9.0ms, 키 있음 8.7~9.2ms. 최종 API: 루테인 27~30ms(`domestic`도 같음), 아연 목록 55~64ms, 브랜드 목록 6~8ms.

### 2026-11-12
- 브랜드 응답·검색·필터(`feat/brand-response`, PR #32). 연결된 5,326개 중 297개(5.6%)는 제품명에 브랜드 이름이 없어("ATOMY …" ↔ 애터미, "유한 …" ↔ 유한양행) 이름 검색으로 안 걸렸다. 검색어를 `BrandName.key`로 바꿔 `brand_alias`와 정확히 맞으면 그 브랜드 제품을 결과에 더하고, 관련도순에서는 브랜드 제품을 맨 앞에 두고 그 안은 유사도 대신 최신순이다. `/code-review`가 "ATOMY …"처럼 이름에 검색어가 없는 제품이 유사도 때문에 뒤로 밀린다고 지적했다. 브랜드 제품을 앞에 두는 것만으로는 "애터미"처럼 걸린 제품이 모두 그 브랜드인 경우를 못 고쳐(107개가 수정 전후 모두 241위 이후), 브랜드 제품끼리는 유사도를 같게 봤다. 브랜드 이름 검색 17개 중 첫 페이지(20개)에 이름 밖 브랜드 제품이 30개 → 81개, 애터미 첫 노출 241위 → 5위. 쿼리 시간은 그대로다(애터미 2.7 → 2.2ms). 유사도는 쓰지 않는다(브랜드 표기가 짧아 오타 허용이 엉뚱한 브랜드를 부른다).
  - 응답 `brand`는 `{id, name}` 객체다. 화면이 배지를 눌러 목록 `brand=` 필터로 넘길 id가 필요하다. 이름은 한 페이지 brandId를 모아 한 번에 조회한다.
  - 목록 `brand=`는 고른 것 중 하나(OR, 제형과 같은 방식)이고, 없는 id는 `INVALID_INPUT`이다(오타가 "제품 없음"처럼 보이지 않게).
  - 브랜드 목록 API는 공개 제품이 있는 브랜드만 제품 수 많은 순으로 낸다(로컬 193개). 처음엔 배지·`matchedBrand`로 충분하다고 봤지만, 사용자가 필터에서 브랜드를 고르는 화면을 원해 함께 넣었다.
  - `/code-review`에서 의도됨으로 둔 것: 목록 `brand=`의 빈 값·중복을 400으로 거절한다(성분 id와 같은 규칙, 제형은 문자열이라 합친다). `matchedBrand`는 공개 제품이 없는 브랜드에도 채워질 수 있지만, V13 브랜드는 모두 제품명 10회 이상에서 뽑아 지금은 해당이 없다(로컬 193개 모두 목록에 있음).
  - 로컬 측정(4회): 브랜드 목록 8~18ms, "애터미" 검색 347건 14~16ms, 아연 목록 + 애터미 필터 11~16ms(필터 없음 79~99ms, V13 부분 인덱스).
- 메인 인기 성분 계획(`chore/plan-popular-ranking`, PLANNING.md "메인 인기 성분"). 프론트가 고정 6개(제품 수 순)를 기존 성분별 목록 API로 띄운다(프론트 `feat/main-popular`). 메인 전용 API는 성분 목록이 고정인 동안 장점이 없어 미뤘다. 조회 기반 순위는 날짜별 카운트 테이블로 만들고 k6로 잰 뒤 Redis를 정한다. 조회 기록은 성분별 목록 API 안에서 세지 않는다(프론트 서버 캐시·`max-age=60`·CloudFront 뒤라 백엔드가 조회를 거의 못 봄).
- 브랜드 사전(`feat/brand-dictionary`). 제품명 첫 단어 후보(10회 이상, 성분명 제외) 220개를 사용자가 근거 URL과 함께 검토했다(승인 169, 보류 26, 별칭 2). `brand`·`brand_alias`·`product.brand_id`(V13), 적재 때 연결(`ProductUpserter`), 사전 수정 뒤 다시 연결하는 `alkkuni.job=link-brands`.
  - 연결 규칙: 제품명(앞 괄호·공백 제거, 대문자)이 표기로 시작하면 연결, 가장 긴 표기 우선. "종근당(鍾根堂)바이오 …" 4개가 "종근당"에 걸려 `종근당바이오`를 따로 뒀다. "필리"→"필리브"처럼 붙여 쓴 이름에서 겹치는 6개 표기는 첫 단어가 같을 때만 연결한다.
  - 보류 표기를 사전에서 빼면 더 짧은 표기가 가져갔다(유한M 67개가 "유한" → 유한양행, 80 → 147). 보류 표기를 `brand_id` NULL로 남겨 막았다(다시 80).
  - 로컬 결과: 원료 제외 43,449개 중 5,326개(12.3%) 연결. 상위 애터미 347, 광동 191, 여에스더 155, 듀오락 142. 원료 품목도 이름이 맞으면 연결된다(103개, 목록·검색에서 원료를 빼므로 화면 영향 없음).
  - 아직 응답·검색·필터에는 쓰지 않는다(다음 PR).

### 2026-11-11
- 비교 응답 성분 행에 `defaultUnit`(`feat/compare-default-unit`).
  - 프론트 비교 칸이 목록과 같은 규칙으로 "다른 단위 표기"를 판정하려면 성분의 주 단위가 필요하다(목록 `ingredients[].defaultUnit`과 같음). 프론트가 "기준값은 있는데 %가 null"로 대신 판정하면 기준값 없는 성분의 다른 단위 값을 못 잡는다.

### 2026-11-09
- 검색 응답에 상한 초과 판정(`feat/search-upper-limit`). 프론트 검색 화면을 실제 데이터로 보다가 발견했다. `아연` 함량순 1위 "원기정 셀렌효모" 90mg(상한 35mg의 2배 초과)이 경고 없이 보였다. 상한 판정은 비교·상세에만 있었고, 이 제품은 `parseStatus`도 `PARSED`라 화면이 구분할 방법이 없었다.
  - `ProductSearchItem.exceedsUpperLimit`을 더했다. `matchedIngredient`의 `Ingredient.exceedsUpperLimit`으로 계산해 비교·상세와 같은 판정이다. 성분 검색이 아니면(함량이 없으니) false다. 필드 추가라 기존 화면은 깨지지 않는다.
  - 로컬 `아연` 함량순 상위 3개(90, 80.64, 80mg)가 true, 50mg부터 false.
  - 리뷰 지적 반영: 플래그만으로는 함량순 첫 화면이 여전히 오류 의심 값으로 채워졌다. 검색·성분별 목록 모두 함량순 정렬에서 오류 의심 값(비교 가능한 단위로 상한 2배 초과)을 정렬 키에서 빼 모르는 값처럼 뒤로 보낸다. 응답 값, 범위·기준 충족 필터는 그대로다. 성분별 목록은 같은 제품의 정상 행으로 정렬하고, 검색은 보여주는 행이 의심 값이면 그 제품을 뒤로 보낸다(드문 경우라 행 선택은 그대로 둠).
- 응답 기준값 판정과 기능성 원료 상한(`feat/reference-response`, PR #26).
  - 함량 행마다 `referencePercent`(소수점 버림), `meetsReference`, `exceedsUpperLimit`를 응답 때 계산한다(`Ingredient`). 버림인 이유: 올리면 99.9%(미충족)가 100%로 보인다.
  - 충족은 필터와 같은 규칙(기준 이상, 상한 2배 이하). 판정할 수 없으면(사전에 없는 성분, 기준값 없음, 비교 못 하는 단위) 퍼센트·충족은 null이다.
  - 상한 2배를 넘으면 충족은 null(판정 안 함), 경고는 true, 퍼센트는 그대로 준다(`/code-review` 반영). false로 주면 941%인 제품이 "기준 미달"로 보인다. 퍼센트는 파싱 오류 값이 Int를 넘칠 수 있어 `Int.MAX_VALUE`로 자른다.
  - 같은 성분 행이 여러 개(멀티팩)면 행마다 판정한다. 아연 5.95mg + 2.55mg은 두 칸 모두 미충족이다. 합치지 않는다는 결정(PLANNING.md "함량 표시 규칙")을 따른 것이고, 화면 문구가 "행별 판정"임을 드러내야 한다(프론트 연동 때 전달).
  - 화면이 "기준 8.5mg"을 함께 보여주도록 성분 단위(비교의 성분 행, 목록의 `ingredients`, 상세의 성분 행)에 `referenceAmount`·`referenceUnit`을 넣었다. 이름은 성분 목록 API와 같다.
  - "표시 기준량"(`basisCheck`가 DAILY·PER_SERVING이 아님) 행도 판정한다. 화면이 배지로 구분한다.
  - V12: I2710 `DAY_INTK_HIGHLIMIT`를 기능성 원료 23개 `upper_limit`에 넣었다. 안전 상한이 아니라 고시 인정 최대량이고, 2배 초과만 판정하므로 오류 검출용이다. 새로 걸리는 제품은 로컬 13개(베타카로틴 420mg, HCA 5,400mg, 엽록소 2,000mg 등 대부분 명백한 오류). 이 13개는 "기준 충족" 필터(PR #25)에서도 빠진다. 원료가 여럿인 성분(총 엽록소)은 원료 중 큰 최고값을 쓴다.
  - 넣지 않은 성분: 프로바이오틱스(2배 초과 62개가 드시모네 등 실제 고함량 제품), 폴리감마글루탐산(17개, 개별인정형 730mg), 실리마린·포스파티딜세린·크레아틴(고시 하한=최고값이라 수출용 고함량 제품이 걸림), 식이섬유(원료별 최고량이 11g~제한 없음).
- "기준 충족" 필터(`feat/reference-filter`, PR #25).
  - 비교할 단위는 상한 판정과 같은 규칙(`Ingredient.comparableUnits`: 기준 단위 + 환산 표기를 뺀 "mg")이다. 엽산 mg(보충제 엽산)은 실제 DFE가 1.7배라 충족 판정이 보수적이다.
  - `basisCheck`는 보지 않는다. 같은 성분 행이 여러 개면 하나만 기준 이상이어도 충족이다.
  - 기준값이 없는 성분을 고르고 켜면 `INVALID_INPUT`(`meetsReference`). 성분 목록 API에서 `referenceAmount`가 null이면 화면이 필터를 끈다(215개 중 54개가 기준값 있음).
  - 상한 2배(`Ingredient.suspectAbove`)를 넘는 행은 충족 근거로 쓰지 않는다(`/code-review` 반영). 상한 판정과 같은 기준이라, 화면에 "상한 초과 의심"으로 뜰 값이 "기준 충족"으로 걸러지지 않는다. 로컬에서 충족 행 중 25개 제품이 해당한다. 제품 `parseStatus=NEEDS_REVIEW`는 거르지 않는다(122개 제품, 다른 성분 때문일 수 있고 응답에 상태가 나간다).
  - 기준 조건은 포함 EXISTS에 합쳐 성분당 서브쿼리 하나로 둔다(`/code-review` 반영).
  - 비타민 A `mg RE`(1,343행)는 비교하지 않는다. 베타카로틴이면 RE가 RAE보다 크게 잡혀 충족을 과대 판정한다. 상한 판정과 같은 보수 쪽이다. 표기 없는 비타민 A·E `mg` 행은 원문이 "비타민E"처럼 화합물을 밝히지 않아 환산 단위와 같게 본다(상한과 같은 규칙).
  - 로컬 응답 시간(5회 중앙값): 아연 79ms → 기준 충족 59ms(12,347 → 7,505건), 아연+엽산 49ms → 54ms(3,211 → 2,066건).
  - 로컬 DB의 V11 checksum이 파일과 달라 api가 뜨지 않았다. 커밋 전 초안이 적용된 것으로 보이고 기준값 54행은 파일과 같다. 측정은 `--spring.flyway.validate-on-migrate=false`로 했다. 로컬에서 `flyway repair`로 checksum을 맞추면 된다.
- 배포 구성 확정: 운영 compose·`nginx.conf`는 백엔드 레포 `deploy/`, Nginx는 기본 배포부터 넣는다(PLANNING.md "배포").
- 1일 기준값 앞부분: 기준값·상한(V11)과 상한 2배 초과 판정(`feat/daily-reference`, PR #24).
  - 출처는 원문을 직접 확인했다. 비타민·무기질 기준값은 식품표시광고법 시행규칙 별표 5(2022-11-28), 기능성 원료 기준값은 건기식 고시형 원료 1일 섭취량 하한(식품안전나라 I2710, 554행), 상한은 2025 한국인 영양소 섭취기준 성인 상한섭취량(19세 이상 최댓값). 대상은 제품 수 상위 62개 성분(성분 행 97%), 검토 표는 `docs/daily-reference.csv`.
  - 기준이 둘인 성분(EPA·DHA 330/500mg, 식이섬유 25/5g)은 건기식 최소량으로 정했다. 영양제 비교 서비스라 "효과를 표시할 수 있는 최소량"이 더 의미 있다.
  - 실측으로 고친 값: 로사빈·소포리코사이드는 고시 값(200·350mg)이 추출물 양이었다(제품 중앙값 4.4·35mg, 충족 0%). 기준값에서 뺐다.
  - 엽산 상한은 보충제 엽산(μg) 기준인데 1일 함량은 mg DFE다. 그대로 비교하면 정상 제품 207개가 초과로 잡혀(환산 후 16개) 상한을 1.7mg DFE로 저장했다(보충제 1μg = 1.7μg DFE, KDRI 각주).
  - 상한 초과 기준을 **상한의 2배 초과**로 바꿨다. 상한만 넘어도 잡으면 790개 제품이 걸리는데 대부분 실제 고함량 제품이다(비타민 D 125μg 171개, 비타민 C 3,000mg 181개, B6 60mg 70개, 마그네슘 400mg 67개). 2배면 25개이고 거의 모두 명백한 오류다(비타민 D 100mg, 엽산 120mg, 비타민 A 420mg, 셀레늄 27.5mg, 요오드 150mg). 차차 좁힌다.
  - 상한 초과는 **저장하지 않고 응답 때 계산**한다(`Ingredient.exceedsUpperLimit`). 계획은 `product.parse_status`를 `NEEDS_REVIEW`로 바꾸는 것이었으나, 파서 판정과 섞여 상한을 고쳤을 때 되돌릴 수 없다. 행 칼럼 저장도 검토했지만 성분 행을 쓰는 경로가 수집(`ProductUpserter`)·연결(`IngredientLinker`) 둘이라 둘 다 고쳐야 하고, 검수 제품은 재수집 때 행을 다시 쓰지 않아 옛 값이 남는다. 전체 16만 행을 판정해도 15ms(로컬)라 성능 차이는 없다.
  - 기준 구분·출처 칼럼은 넣지 않았다(쓰는 코드 없음, 출처는 성분 사전처럼 CSV). 대신 `reference_unit`을 두어 1일 함량 단위가 같을 때만 비교한다(`default_unit`을 쓰면 목록 정렬 동작까지 바뀐다).
  - `/code-review`(PR #24) 반영. 6건 중 3건 고침, 3건 의도됨:
    - 고침: 엽산 120mg 오류("리아나 생기 플러스")가 DFE 표기 없는 `mg` 행이라 "단위가 다르면 비교 안 함"에 걸려 잡히지 않았다. 환산 표기(DFE·RAE·NE·α-TE)만 빠진 `mg` 행도 비교한다(`mg RE`는 제외). 엽산 `mg` 행은 1.7로 비교해 느슨하다(ponytail 주석).
    - 고침: CSV의 엽산 상한(1.0)이 V11(1.7)과 달라 CSV로 다시 만들면 오탐 207건이 돌아올 뻔했다. CSV를 1.7로 맞췄다. `reference_unit`과 `default_unit`을 함께 고쳐야 한다는 규칙을 엔티티 주석에 옮겼다.
    - 의도됨: 나이아신 상한 850mg(니코틴산 35mg으로 하면 니코틴아미드 정상 제품 324개가 걸린다), 칼슘 상한 3,000mg(성인 최솟값 2,000으로 해도 걸리는 제품 0개), 판정 함수를 아직 응답에 쓰지 않음(다음 PR).

### 2026-11-08
- 성분별 제품 목록 API(`GET /api/products/explore`)와 성분 목록 API(`GET /api/ingredients`).
  - 순서 변경: 프론트 작업이 11/10부터라, 사전 작업(브랜드·기준값·카테고리)보다 목록 API를 먼저 만들어 프론트가 바로 붙게 했다. 필터는 사전이 생길 때마다 붙인다.
  - 쿼리는 계획대로 Kotlin JDSL(3.9.0, `spring-data-jpa-boot4-support`). 네이티브 SQL도 검토했다. 함량순의 "제품마다 최댓값 하나"는 LATERAL 대신 ORDER BY 상관 서브쿼리(`max`)로 JPQL에서 된다. 선택 조건을 null로 빼는 방식이 필터가 늘어날 이 API에 맞아 JDSL을 유지했다. 검색은 pg_trgm 때문에 계속 네이티브다.
  - 단위 섞임: 엽산(mg DFE 2,790 / mg 1,699 제품), 비타민 A(RAE 2,527 / RE 1,343 / mg 191), 나이아신(NE 4,450 / mg 1,332), 비타민 E(α-TE 6,705 / mg 256). 원료(합성/천연 등)를 몰라 환산하지 않고, 주 단위(`ingredient.default_unit`, V10)를 정해 주 단위 값 → 다른 단위 값 → 모르는 값 순으로 정렬한다. 함량 범위는 주 단위 값에만 건다. 다른 성분은 섞인 행이 1~5개라 비워 둔다.
  - 함량 범위는 기준 성분(`sort=amount:{id}`, 없으면 첫 성분) 하나에만 건다(PLANNING.md "성분을 하나 고정했을 때만").
  - 로컬 응답 시간(4.6만 건, 7회 중앙값, curl 전체 시간, 리뷰 반영 후): 아연 함량순 74ms, 엽산 함량순 71ms, 비타민 A 함량순 53ms, 아연+셀레늄+철 제외+제형+범위 96ms, 성분 5개 AND 51ms, 검색 엽산 함량순 50ms, 성분 목록 6ms. 개선은 아직 하지 않았다. 느려지면 `EXPLAIN`부터 본다(V9에서 `product_ingredient(ingredient_id)` 인덱스는 오히려 느려졌던 기록 있음).
  - `/code-review`(PR #23) 반영. 9건 모두 고침:
    - 응답 함량을 최댓값 하나에서 **행 전체**(비교 API의 `CompareAmount`, 원문 값 포함)로 바꿨다. PLANNING.md "같은 성분 여러 행은 합치지 않고 모두 보여준다", "1일 함량을 모르는 행은 원문 값을 보여준다"와 어긋나 있었다. 정렬만 최댓값을 쓴다.
    - "다른 단위" 묶음 안에서 비타민 A의 `mg RE`와 `mg`가 숫자로 섞여 정렬되던 것을 단위(내림차순)로 한 번 더 나눴다. 실데이터: RAE 0~2,526번째 → RE 2,527~3,869번째 → mg 3,870번째부터. 한 제품에 다른 단위가 두 종류 이상인 경우만 섞인다(ponytail 주석).
    - 검색 API도 같은 주 단위 규칙으로 행을 고르고 정렬한다. 같은 제품의 엽산이 검색과 목록에서 다른 값으로 보이던 문제.
    - 주 단위가 없는 성분은 "다른 단위" 정렬 서브쿼리를 빼고, 함량 범위는 서브쿼리 하나(`between`)로 계산한다.
    - 제형 개수 상한을 성분 상한(5)과 분리해 20으로(제형 14종을 모두 고를 수 있게). `min`·`max`에 상한 `1E15`(`1e999999999`가 PostgreSQL numeric 오버플로로 500이 되던 것). 60초 캐시 설정을 `api/common/PublicCache.kt` 한 곳으로.
  - 데이터 이상치 발견: "리아나 생기 플러스" 엽산 120mg(다른 단위 묶음 1위). 비타민 A `mg` 묶음 1위도 420mg이다(같은 종류로 보임, 상한 검사에서 함께 잡힌다). 원문 자체가 "(120mg/1,000mg)"라 파서는 맞게 읽었다(120μg 오기로 보임, 엽산 상한은 하루 1mg). 지금 `AmountSanityCheck`는 함량 > 분모, 분모 1000배 차이만 봐서 `PARSED`로 통과했다. 찾기: 1일 기준값 작업에서 성분별 상한을 사전에 넣고 상한 초과를 `NEEDS_REVIEW`로 표시한다(화면은 "검수 대기" 경고). 고치기: 4단계 관리자 검수 API(`REVIEWED`라 재수집에 덮이지 않음). 검수 대기 건이 많으면 검수 API를 로그인 직후로 당긴다.
- SES: 사용자 지정 MAIL FROM(`mail.kuromi.click`)·DMARC(`p=none`) 등록, 프로덕션 액세스 당일 승인(서울). 남은 건 SNS 반송·불만 피드백(4단계 발송기 전에). 설명은 노션 "회수 알림 메일: SES 발송 흐름과 메일 인증".

### 2026-11-07
- 제품 상세 API (`feat/api-detail`, PR #22). 회수 이력을 제품에 붙일 기준을 로컬 데이터로 조사해 신고번호 완전 일치로 정했다.
  - 회수 399건 중 신고번호가 있는 건 205건, 그중 우리 제품과 번호가 같은 건 12건(모두 건강기능식품, 제조사도 일치). 형식은 양쪽 모두 숫자 12~15자리라 숫자만 남겨 비교해도 12건 그대로다.
  - 이름 매칭은 넣지 않았다. "메타그린 슬림업"은 이름이 같아도 신고번호가 달라(`…031273` vs `…031282`) 같은 품목인지 알 수 없고, "멀티비타민 올인원"은 같은 이름 3개가 모두 회수 제조사와 다르다. 틀린 회수 표시는 없는 것보다 나쁘다.
  - 성분표는 원문 순서 그대로, 같은 성분 여러 행도 합치지 않는다(비교 API와 같은 이유). 원문 성분표(`standard_text`)는 행별 `amount`/`basis`로 충분해 내보내지 않는다.
  - `DELISTED` 회수도 내보낸다. 식약처 목록에서 빠졌어도 회수 사실은 남아야 한다.
  - `/code-review` 반영: I0490에는 일반 식품 회수도 섞여 있어 유형(`product_type = '건강기능식품'`)도 맞춘다. 로컬 12건은 모두 건강기능식품이라 결과는 같지만, 일반 식품 번호가 우연히 같을 때 엉뚱한 회수가 붙는 것을 막는다. 성분 조회는 비교용 다건 메서드 대신 단건 메서드로 바꿨다. 조회에 `@Transactional(readOnly)`을 걸라는 지적은 반영하지 않았다. 재파싱(`ProductUpserter`)이 성분 행 삭제·삽입을 한 트랜잭션으로 커밋해, 성분 조회는 이전 행 전체나 새 행 전체만 본다.
- 제품 비교 API (`feat/api-compare`, PR #21). 같은 성분 여러 행(505쌍)을 원문 표본으로 조사해 합치지 않기로 했다(분류와 수치는 PLANNING.md "함량 표시 규칙").
  - 합산과 최댓값 모두 일부에서 틀린다. 멀티팩(약 72%)은 최댓값이 과소, 수출국별·원료용 중복 규격은 합산이 과대다. 원문 판정 없이 행을 그대로 주면 틀린 숫자를 만들지 않는다.
  - 응답은 성분 행 × 제품 열이고 칸마다 함량 목록이다(없으면 빈 목록). 사전에 없는 성분(`ingredient_id` NULL)은 원문 이름이 같을 때만 같은 행이다. 여러 제품에 든 성분이 먼저 온다.
  - 기준 대비 %·충족은 1일 기준값(`ingredient` 칼럼)이 생기면 응답 필드를 더한다. 필드 추가라 화면 호환이 깨지지 않는다.
  - 없거나 삭제(`DELETED`)된 제품은 `PRODUCT_NOT_FOUND`(404), 개수(2~3)·중복은 `INVALID_INPUT`. 원료 품목은 막지 않는다(검색에서 빠져 담을 수 없고, 담겨도 1일 함량이 null일 뿐이다).
  - `/code-review` 반영: `ids=5,`의 빈 원소가 null로 바인딩돼 500이 났다(Kotlin은 `List<Long>` 원소 null을 검사하지 않음). `List<Long?>`로 받아 400으로 보낸다. 사전 밖 성분은 원문 그대로가 아니라 `IngredientName.normalize` 키로 묶어 띄어쓰기·대소문자 차이로 행이 갈라지지 않게 했다. 제품 수가 같은 성분은 앞 열 제품의 성분이 먼저 오게 했다(전에는 먼저 적재된 제품 순). 엔티티 전체 조회는 2~3행이라 두었다(ponytail 주석).
- 제품 검색 API (`feat/api-search`). 2026-11-05에 정한 규칙(원료 제외, 1자는 성분 정확 일치만, 성분은 사전 정확 일치, 제품명·제조사 일치 먼저)대로 만들었다.
  - 제품명·제조사는 부분 일치(`ILIKE '%q%'`)와 단어 유사도(`<%`, `word_similarity`)를 함께 쓴다. `<%`만으로는 "고함량아연"처럼 단어 중간의 2자를 못 찾고(유사도 0.33), `ILIKE`만으로는 "비타민씨" → "비타민C" 같은 오타를 못 찾는다.
  - `<%`는 3자 이상에서만 쓴다. 2자는 trigram이 모자라 오타 허용 의미가 없고, `아연` 제품 스캔이 32ms → 122ms로 4배가 됐다.
  - 인덱스 실측(로컬 4.6만 건, 트랜잭션 안에서 만들고 롤백): name·manufacturer GIN(`gin_trgm_ops`)은 `루테인` 목록 42ms → 6~9ms. `아연`(2자)은 인덱스를 못 타 그대로(count 26ms, 목록 85ms). `product_ingredient(ingredient_id)` 인덱스는 계획이 병렬 스캔을 버려 `아연` count가 26ms → 53ms로 오히려 느려져 넣지 않았다. V9는 GIN 두 개만.
  - 실측 중 인덱스를 만든 직후 `ANALYZE product`가 2분 넘게 끝나지 않아 취소했다(원인 미확인, 통계는 이미 있어 측정에는 필요 없었다).
  - 페이지는 OFFSET(`page` 0~500, `size` 1~50). `totalCount`는 별도 count 쿼리로 구한다. 창 함수(`count(*) OVER()`)는 범위를 벗어난 페이지에서 0이 나와서다.
  - `/code-review` 반영: 응답에 `basisCheck`·`parseStatus` 추가. 성분 조회를 alias → ingredient 2번 왕복에서 JOIN 1번(`IngredientRepository.findByAliasKey`)으로 줄였다. 검색 SQL에서 `hit` CTE가 응답 칼럼까지 가져와 product 재JOIN을 없앴다(`아연` 목록 약 60ms → 49ms). 공백 뺀 길이 기준은 `ProductSearchCondition` 한 곳으로 모았다. 과정은 노션 트러블 슈팅 "검색 API의 중복 조회 두 가지".
- 인프라·인증·캐시 결정(PR #19 머지 뒤 논의, 이 PR에 기록). 자세한 내용은 PLANNING.md "인증"·"배포"·"캐시".
  - EC2는 small로 시작하고 탄력적 IP를 붙인다. RDS 대신 medium 증설을 먼저 본다. 이 규모에서 메모리 피크는 Postgres보다 batch JVM이라 DB를 빼도 피크가 크게 줄지 않고(추정, 실측으로 확인), RDS 비용이면 medium이 메모리를 2GB 더 준다. RDS의 장점인 자동 백업은 `pg_dump` → S3로 거의 공짜로 대신한다.
  - 세션 vs JWT: "서버 한 대면 세션, 여러 대면 JWT"는 정확하지 않다. 세션도 공유 저장소에 두면 여러 대에서 쓴다. JWT는 즉시 무효화가 어려워 연결 해제 웹훅·탈퇴와 맞지 않는다.
  - Redis는 나중에 캐시로 들여 보고 싶다(사용자). 그 전에 브라우저 `max-age=60` → CloudFront `s-maxage` 순서로 간다.
- 수집 칼럼 추가 (`feat/collect-columns`, PR #19). I0030의 제형(`PRDT_SHAP_CD_NM`), 신고일(`PRMS_DT`), 기능성 원료(`INDIV_RAWMTRL_NM`), 기능성 원문(`PRIMARY_FNCLTY`), 주의사항(`IFTKN_ATNT_MATR_CN`)을 `product`에 원문 그대로 저장한다.
  - 주의사항은 처음 계획에 없었다. MVP 제품 상세에 들어가는데 지금 빼면 상세 API 때 47페이지를 다시 받아야 해서 같이 넣었다.
  - 기능성 원료는 목록이지만 텍스트 칼럼 하나로 둔다. 별도 테이블은 단일/복합 원료 필터를 만들 때 정한다.
  - 다섯 값을 `sourceHash`에 넣었다. 그래서 이번 재적재가 모든 제품을 다시 쓴다. 판정 버전(`VERSION`)은 올리지 않았다.
  - 로컬 재적재: 46,249건, 신고일 빈 값 0(사라진 제품 6건 제외), 제형 14종(정 14,031·캡슐 12,619·분말 10,230 순, 빈 값 3), 주의사항 빈 값 1,669. 성분 연결률 98.6%·1일 함량 98.8%로 그대로.
  - 첫 재적재는 3페이지에서 연결이 끊겨 실패했다. 재시도는 아직 넣지 않았다.
  - `/code-review`(high) (PR #19): Important 1(문서의 "추정" 표시가 11-06 결정과 엇갈림, 고침). 반영: `I0030Row.from` 매핑 테스트, 새 필드 기본값 제거(매핑 누락을 컴파일이 막게). 넘긴 것: `PRMS_DT` 형식 오류 시 수집이 멈춤(`LAST_UPDT_DTM`과 같은 방침, 전체 데이터 8자리), 이미 적재된 DB는 새 칼럼이 비어 있음(운영 첫 적재는 머지 뒤), 새 제품 생성 시 생성자·`updateSource` 이중 대입(생성자 시그니처 변경이 필요해 범위 밖).

### 2026-11-06
- 배포 준비 외부 작업(사용자 직접). 운영 도메인은 `kuromi.click`. SES 샌드박스 해제, 네이버 검수, 구글 브랜드 인증·게시는 아직이다. 네이버·구글은 서비스 페이지와 로그인이 있어야 신청할 수 있어 3단계 뒤로 둔다. 세부는 노션 "출시 준비 체크리스트".
- 디자인 초안(메인·성분 비교·상세·서랍)과 대조해 바꿈.
  - 함량 배지는 초안대로 "1일 기준"/"표시 기준량". "추정"·"상한 초과"는 뺐다. 1일 함량을 모르는 행은 원문 값으로 맨 뒤.
  - MVP에 메인 인기 성분 비교(고정 목록) 추가. 다음 버전에 사용자 후기, 후보에 AI 도우미. 제품 이미지는 PLANNING.md "제품 이미지": 네이버 쇼핑 검색 API는 2026-07-31 종료, 쿠팡 파트너스 API는 최종 승인(누적 15만 원) 뒤에만 쓸 수 있어, MVP는 제형 아이콘 + 인기 제품 관리자 등록.

### 2026-11-05
- 화면·필터·정렬 결정 (`chore/plan-explore-compare`). 로컬 DB 실제 제품으로 만든 버리는 HTML 예시를 Playwright로 띄워 보며 정했다.
  - 화면은 검색(정렬만), 성분별 제품 목록(필터 10개), 제품 비교(2~3개 나란히), 상세. "성분별 비교 페이지" 하나였던 MVP를 목록과 비교로 나눴다.
  - 여러 성분을 고르면 정렬 기준이 애매해지는 문제: 다른 서비스를 확인했다. SupLabel(NIH DSLD 기반)은 고른 성분 모두 포함(AND) + 성분별 열이고 함량순 정렬이 없다. 필라이즈 성분별 랭킹은 성분 하나 + 리뷰 기반 인기순. 그래서 "고른 성분 중 하나를 정렬 기준으로 고르게, 기본은 처음 고른 성분"으로 정했다. 합친 점수 정렬은 단위가 달라 합할 수 없고 순위가 되어 뺐다. 함량순 자체는 서비스 핵심이라 남기고, 위험은 "추정"·"상한 초과" 표시와 상위 값 검수로 줄인다.
  - 브랜드: I0030 `BSSH_NM`은 위탁생산 제조사다(이름에 "에스더"가 든 제품의 제조사가 10곳 넘음). 사용자는 브랜드로 찾으므로 브랜드 사전을 만든다.
  - 쿼리: 검색은 pg_trgm 때문에 네이티브 SQL, 필터가 많은 목록은 Kotlin JDSL(QueryDSL은 kapt·포크 문제), 비교는 고정 쿼리.
  - 발견: 같은 제품에 같은 성분 행이 여러 개인 쌍 505개(멀티팩 아연 8.5mg + 2.55mg 등). 합산 규칙을 비교 API 전에 정한다. 함량순 상위에 의심 값이 있다(`위드바인 비타민C 3000`이 6,000mg).
- 성분 사전과 연결 (`feat/ingredient-dictionary`).
  - 재적재 남은 7,200건 완료: 46,206건 모두 판정 버전 3, 원료 품목 2,805, `NEEDS_REVIEW` 296, 원료 제외 성분 행 1일 함량 계산률 98.8%(156,161 / 158,085).
  - 정리 규칙에 원 숫자(`㉑ 엽산`)와 `ㆍ` 앞 표시 제거를 더했다(167행). 끝의 `으로서`·`로서`도 지운다(`비타민B6으로서`는 원문 표기로 "B6 환산량"이라는 뜻, 59종 231행). 괄호 안 환산 표시(`실리마린(SILYBIN으로서)`)는 남는다.
  - 검토 중 바꾼 것: 대표 이름 띄어쓰기 유지(`비타민 D`). 영문 대표 이름 45개를 `한글(영문)`로(원문에 업체 한글 표기가 있는 15개는 그 표기, 30개는 대한화학회 명명법 기준 음역으로 CSV에 "음역(검토 필요)" 표시). 약어·펩타이드 11개(`EPA`, `AKBA`, `Gly-Pro-Hyp` 등)는 그대로. 비타민 D2·D3, K1·K2는 형태 차이라 표시 기준(μg)이 같아 각각 비타민 D·K에 합침.
  - `비타민B6염산염`·`비타민B1염산염`은 제외로 둠. `…염산염으로서`(환산량)와 맨 이름(염 무게인지 환산량인지 모름, 염 무게면 약 20% 큼)이 정리 규칙으로 같은 키가 되어 합치면 틀린 함량이 나갈 수 있다.
  - 사전 초안: 원료 제외 성분 행을 키별로 세어 상위부터 대표 성분에 묶었다. 같은 성분의 표기 변형은 행 4개 이상인 키까지 넣었다(진세노사이드 3종 합만 키 30개). 성분 215개, 키 428개. 대표 이름은 영양성분·기능성원료는 고시 명칭으로 적었으나 출처 대조는 못 해 검토 표에 "출처 구분"만 달았다. 개별인정형은 원문 표기.
  - 합치지 않은 것: 진세노사이드 3종 합 ≠ 2종 합 ≠ Rg1 단독, 프로바이오틱스 수 ≠ 비피더스균 수 ≠ 투입균수 ≠ 열처리배양균체 수, EPA·DHA 합 ≠ EPA·DHA·DPA·ALA 합, 글루코사민 황산염 ≠ 염산염 ≠ 글루코사민, 단백질 ≠ 조단백질. 원료명(`홍삼`, `EPA및DHA함유유지`)·염 형태(`판토텐산칼슘`)·파서 조각은 넣지 않았다.
  - 연결: 적재(`ProductUpserter`) 때 사전으로 `ingredient_id`를 채우고, `link-ingredients`가 DB의 성분명 종류(4,018)별로 대표 성분을 정해 임시 테이블 + UPDATE 한 번으로 맞춘다. 수집 작업과 같은 잠금(`I0030`).
  - IU: `ingredient.iu_per_mg`(비타민 D 40,000). `AmountUnit.normalize`는 배율을 받을 때만 IU를 mg으로 바꾸므로 사전 없이 계산하던 값은 그대로라 판정 버전을 올리지 않았다. IU 1일 함량은 연결에 달려 있어 `link-ingredients`가 IU 행(21행)을 다시 계산한다.
  - 실제 실행(검토 전 초안): V7 적용, `link-ingredients`로 원료 제외 성분 행 158,085건 중 155,772건(98.5%) 연결. `으로서` 규칙과 K2 추가 뒤 계산값 155,823건(98.6%), 로컬 DB에는 아직 미반영. 다시 돌리면 바뀐 행 0건. 비타민 D IU 7행이 mg으로 계산돼 1일 함량 계산 행 156,168건.
  - 사전 검토 반영(`data/dict-tools/review.py`): 대표 이름은 한글명, `한글(English)`의 영문은 영문명 열로 옮김(35개). 약칭은 `한글명(약칭)`(EPA → 에이코사펜타엔산(EPA) 등), 펩타이드 서열은 영문 그대로. `아이소`→`이소`, `-글루코시드`→`-글루코사이드`, 균 개수는 `~ 수`. 표시명은 대표 이름과 같고 HCA만 `총 HCA (하이드록시시트르산)`. '총'은 고시 기준명대로 두고 '총' 없는 표기는 같은 지표로 묶음(HCA와 같게 `지아잔틴`도 총 지아잔틴으로). 표기 확인이 필요한 4개(바릴티로신, 로르산, GABA, 푸닉산)는 이름을 두고 메모만.
  - 영문명·표시명은 CSV에만 두지 않고 V7에서 `ingredient.english_name`(NULL 가능)·`display_name`(NOT NULL)으로 넣음. 영문명 49개.
  - 재실행: 로컬 V7 초기화 → 재적용 → `link-ingredients` 158,187행 갱신, 원료 제외 성분 행 158,085건 중 155,828건(98.6%) 연결. `./gradlew build --rerun-tasks` 성공(core 66, batch 44 중 3 건너뜀, api 4).
  - `/code-review`(PR #18): Important 0. 반영 2건: `iu_per_mg`가 0이면 IU 환산에서 0으로 나눠 적재·연결 작업이 실패하므로 V7에 `CHECK (iu_per_mg > 0)`. IU 재계산 로그가 바뀐 행이 아니라 IU 행 전체 수라 문구를 그 뜻으로. 넘긴 것: 대괄호 뒤 `(%)`(`[비타민 C](%)`) 정리 순서는 로컬 원문 0건이라 실제 사례가 나오면 테스트와 함께. `display_name` NOT NULL은 V7 전 `ingredient`가 비어 있다는 가정이 깨지면 마이그레이션이 바로 실패하는 쪽을 택함. 1일 함량 계산 중복(적재·재연결)은 비타민 A·E IU 환산을 넣을 때 정리.
  - 테스트: `IngredientLinkerTest` 3개(재연결과 IU 재계산, 두 번 실행, 사전에서 빠진 키), `ProductUpserterTest` 1개(적재 시 연결, 표기 변형 `셀렌(%)` → 셀레늄), `AmountUnitTest` 1개(IU 배율), `IngredientNameTest` 변형 2개.
- 공통 응답 형식 (`feat/api-response`). 성공은 `{"data": ...}`, 실패는 `{"error": {"code", "message", "details"}}`이고 둘 중 하나만 나간다(`ApiResponse`). 컨트롤러가 직접 감싼다. 자동으로 감싸면(`ResponseBodyAdvice`) actuator 응답까지 바뀌어 배포 헬스 체크가 깨질 수 있다.
  - Spring 내장 에러는 `ResponseEntityExceptionHandler`를 상속해 `handleExceptionInternal` 한 곳에서 본문만 바꾼다. 예외 종류별 HTTP 상태는 Spring이 정한 그대로라, 검증 실패·필수 값 누락·타입 불일치·404·405·415를 하나씩 나열하지 않아도 된다. 상태 → 코드는 404 `NOT_FOUND`, 405 `METHOD_NOT_ALLOWED`, 5xx `INTERNAL_ERROR`, 나머지 4xx `INVALID_INPUT`.
  - `details`는 어느 입력이 틀렸는지 알 수 있는 예외만 채운다(본문 검증, 파라미터 제약, 필수 값, 타입).
  - 500은 고정 문구만 내보내고 예외는 로그에 남긴다. 필터에서 난 에러는 advice를 거치지 않아 Boot 기본 `/error` 형식으로 나간다(지금은 필터 없음, 인증 필터를 넣을 때 다시 본다).
  - 에러 코드 이름: 대문자 스네이크, 공통 코드는 접두어 없음, 도메인 코드는 `PRODUCT_NOT_FOUND`처럼 도메인 접두어. 코드를 던질 곳이 없어 도메인 예외 클래스는 아직 만들지 않았다.
  - `/code-review`(high) 10건 중 5건 반영 (PR #17): `handleExceptionInternal`이 부모를 부르지 않아 이미 나간 응답에 다시 쓰고 500 지표의 exception 태그가 비던 것, 본문·파라미터 검증이 함께 실패하면 본문 오류가 파라미터 이름으로 나가던 것, 클래스 단위 검증 오류가 `details`에서 빠지던 것, `ok(null)`이 `{}`가 되던 것(`T : Any`로 막음), null 아닌 Kotlin 필드가 빠진 JSON에 `details`가 없던 것(Jackson 경로 사용). 인증 관련 3건(`AccessDeniedException`이 500, 401·403 코드, 로그 속 이메일)은 회원·보안이 없어 지금 깨지는 경로가 없어 3단계로 미룸. JSON이 아닌 `Accept` 요청은 JSON API만 있어 넘김.
  - 확인: `GlobalExceptionHandlerTest`(WebMvc 슬라이스, 테스트 전용 컨트롤러) 8개. 로컬 실행에서 없는 경로 404·`POST /actuator/health` 405가 같은 형식이고 `GET /actuator/health`는 기본 형식 그대로인 것을 확인.

### 2026-11-04
- 성분명 정리 규칙 (`feat/ingredient-dictionary`). 번호(`14) `), 감싼 `[ ]`, 뒤의 `(%)`·`함량`·`(mg/g)`·`(정제)`, 띄어쓰기, 대소문자를 지운 키로 사전을 찾는다. 원문은 그대로. 같은 규칙을 SQL로 흉내 내 잰 근사치로 성분명 4,018종 → 키 약 1,804종, 상위 200개 키가 원료 제외 성분 행의 약 97.4%(계획 때 원문 기준 예상 91.5%). 사전 200행 정도면 목표 90%를 넘는다.
- 남은 작업 순서를 5단계로 정함. 처음 사용자 안은 정규화 → API 전부(마이페이지·관리자·검수 포함) → 인증·서랍 → 회수 매칭·알림 → 배포였다.
  - 마이페이지·관리자·검수 API는 회원과 `Member.role`·감사 로그가 있어야 해서 인증 뒤로 옮겼다. 먼저 만들면 권한 체크와 감사 로그를 넣으며 다시 고친다.
  - 배포를 맨 끝에 두면 소셜 연결 해제 웹훅(공개 HTTPS 필요), SES 운영 발송(도메인 인증 필요), 2GB 메모리 실측이 모두 막힌다. 기본 배포(서버 띄우기)는 1단계와 병렬로, 공개 배포는 마지막으로 나눴다. 기본 배포는 코드를 거의 건드리지 않아 병렬에 가장 맞다.
  - 회수 매칭은 batch 작업이라 인증과 상관없어 3단계 병렬 레인으로 뒀다.
  - 알림은 SES를 유지한다. 발송량이 월 몇 건이라 어느 서비스든 무료 구간이고, SES는 EC2 인스턴스 역할로 보내 서버에 키가 없다. 샌드박스 해제가 거절되면 Outbox 발송기만 Resend 등으로 바꾼다.
- 1일 함량과 단위 통일 (`feat/daily-amount`).
  - 공식: 1일 함량 = 함량 × (1일 섭취 중량 ÷ 분모). 제품 판정(`basis_check`) 대신 성분 행마다 분모와 1일 섭취 중량을 비교한다. 하루치면 그대로, 1회분이면 × 1일 횟수, `/g` 농도면 × 하루 섭취 중량(예: `12mg/g`, 1일 3회 3g → 108mg), 어느 것도 아니면 NULL(원문 오류 가능, 검수 대상).
  - 비교할 수 없으면(1회 중량 없음, 무게·부피 섞임, 섭취방법 못 읽음) 전체 중량 분모는 하루치로 가정한다. 확인된 제품의 94%가 하루치였다(`DAILY` 7,268 / `PER_SERVING` 497). 단, 확인된 제품은 중량이 적힌 분말·포 위주라 정제·캡슐에 그대로 맞는다는 보장은 없다. `/g` 분모는 하루에 몇 g 먹는지 몰라 NULL.
  - 처음엔 `UNREADABLE`과 `/g` 분모를 모두 NULL로 두려 했는데, 사용자 질문("NULL이면 1일 함량을 어떻게 아나")으로 데이터를 다시 보니 `/g`이어도 섭취 중량이 있으면 계산할 수 있어(100행) 공식을 하나로 합쳤다.
  - 단위(`AmountUnit`): 261종 표기를 질량 mg, 비타민 환산 단위 `mg α-TE`·`mg NE`·`mg RAE`·`mg RE`·`mg DFE`, 균수 `CFU`(억·`X 10^n` 곱함), 사균 `cells`로 모았다. RE와 RAE는 기준이 달라 합치지 않는다. IU·U·FU·`개`·단독 `억`·오타 단위는 NULL. `AmountSanityCheck`도 같은 질량 환산을 쓰게 바꿔 `mcg`, `mga-TE`도 검사한다.
  - 원료 판정 확장: 첫 재적재에서 NULL 4,369행을 이유별로 나눠 보니 약 2,430행이 원료 품목이었다. 기준규격에는 원료 표시가 없고 섭취방법에만 "건강기능식품 원료로 사용", "건강기능식품 제조 시 일일 섭취량에 적합한 양을 사용"으로 적힌 제품이다. `PLANNING.md`의 "섭취방법이 원료로 사용인 품목은 비교에서 뺀다"가 코드에 없었다. 섭취방법에 `원료`·`제조 시`가 있고 `1일 3회`·`1회 1g` 같은 소비자 섭취량이 없으면 원료로 본다(`IntakeMethodParser.isRawMaterialUse`). 섭취량이 함께 있으면 완제품으로도 팔려 원료로 보지 않는다. 걸리는 섭취방법 문구를 묶어 보고 소비자 제품이 섞이지 않은 것을 확인했다.
  - 실제 실행: V6 적용, 판정 버전 3으로 초기 적재 46,200건 재판정. 원료 품목 302 → 2,805개. 원료 제외 성분 행 158,038건 중 156,087건(98.8%) 계산. `DAILY` 99.4%, `PER_SERVING` 100%, `UNVERIFIED` 99.1%, `UNREADABLE` 86.4%, `MISMATCH` 48.8%. NULL 1,951행: `/g` 분모 + 섭취 중량 없음 약 940, 환산 안 하는 단위(`개`·U·FU·단독 `억`·IU 등) 약 420, 섭취방법 비어 있음 약 280, 분모·섭취 중량 불일치 107 등. 검수 상태(원료 제외)는 `NEEDS_REVIEW` 295 / `NO_AMOUNT` 619.
  - 테스트: `AmountUnitTest` 6개(실제 표기 변형), `IntakeMethodParserTest` 1개(마침표 천 단위 mg), `ProductTest` 8개(실제 제품 예: 하루치·1회분·`/g`·가정·단위·NULL 7가지, 섭취방법 원료 판정, 원료는 1일 함량 없음).
- `/code-review`(high) 10건 중 5건 반영 (PR #16):
  - 분모 → 1일량 배율 판단이 `checkBasis`와 `dailyAmount`에 복사돼 있었다. 허용 오차를 한쪽만 바꾸면 `DAILY`로 표시된 제품의 1일 함량이 NULL이 되는 식으로 어긋난다. → `servingRatio` 하나로 합침.
  - 분모가 0(`100mg/0mg`, 원문 오기)이면 "비교할 수 없음"으로 빠져 함량이 1일 함량으로 저장됐다. → NULL(로컬 0건).
  - 이상치 검사(`AmountSanityCheck`)가 `AmountUnit`의 엄격한 단위 판정을 쓰면서 `mg E`, `mg 𝛂-TE`처럼 모르는 접미사 단위(약 30행)를 검사하지 않게 됐다. → `toMg`는 영문자로 바로 이어지지 않는 접미사도 질량으로 본다. 1일 함량(`normalize`)은 엄격하게, 이상치 검사는 넓게.
  - `mg alpha-TE`, `mg 𝛂-TE`, `mg DLα-TE`도 `mg α-TE`로. TE는 α-TE 하나뿐이라 섞일 위험이 없다. `AmountSanityCheck`의 위임만 하던 `toMg` 제거.
  - 넘긴 5건: 검수 제품의 1일 함량 미갱신(관리자 도구 때, 위 "다음 할 일"), 최종제품 기준 + 섭취방법 원료(로컬 2건 모두 실제 원료), "원료의 특성상" 같은 문구 오판(원료 판정 중 소비자 섭취 문구가 있는 제품 0건. 리뷰 대안인 "섭취방법 파싱 성공 여부"는 `1일 1~2회` 같은 범위 표기 소비자 제품을 원료로 오판한다), `/100g` 농도 미계산(분모 불일치 오류와 구분할 수 없어 일반 비율로 계산하면 `12mg/20g` 같은 제품이 틀린 값이 된다, 3행), `㎍` 분모 비교 불가(1행).
  - 반영 후 재적재: 원료 제외 성분 행 158,038건 중 156,093건(98.8%) 계산, `NEEDS_REVIEW` 295 → 296.
- 재적재 결과에서 원문 대비 배율이 큰 행을 하나씩 확인하다 찾은 2건 (PR #16):
  - 분모 `1.000mg`(1,000mg을 마침표로 적은 오기)을 파서가 1mg으로 읽고, 분모 숫자가 1이라 "1mg당 농도"로 처리해 1일 함량이 1000배가 됐다(백세시크릿 부아메라 루테인 `10mg/1.000mg` → 10,000mg, 징코플러스 30,000mg, 4행). → 단위당 농도는 분모가 `g`·`ml`일 때만 본다. mg 분모는 섭취량과 비교해 맞지 않으면 NULL.
  - 섭취방법 `1회 2정(2.000 mg)`을 2mg으로 읽어 `/g` 분모 1일 함량이 1/1000이 됐다(덴티솔루션 `17mg/1g` → 0.034mg). → mg 1회 중량이 `2.000`처럼 소수점 세 자리면 2mg인지 2,000mg인지 추측하지 않고 비운다(기준규격 `1,5g`을 버리는 것과 같은 원칙). g은 `1.500g`(1.5g)이 자연스러워 그대로 읽는다. 해당 제품 3개.
  - 남은 큰 배율 6행(식이섬유 `900mg/1g` × 하루 20g → 18,000mg, 홍삼정 `17mg/1g` × 0.4g → 6.8mg 등)은 `/g` 농도에 하루 섭취량을 곱한 맞는 값이다.
  - `NEEDS_REVIEW` 제품도 1일 함량은 저장한다. 비교 페이지에서 뺄지 "검수 중"으로 보일지는 API 때 `parse_status`로 정한다.
  - 재적재는 39,000건에서 `INFO-320`(파라미터 없는 호출 1시간 100회)으로 멈췄다. 한 시간 안에 초기 적재(47회)를 네 번 돌려서다. 처리된 39,000건 기준 계산률 98.8%(156,112행), 위 1000배·1/1000 값 사라짐 확인. 남은 7,200건은 한도가 풀린 뒤 다시 돌린다.
- 섭취방법 파싱과 분모 확인 (`feat/intake-parser`, PR #15).
  - 기준규격 `표시량(500mg/2,400mg)`의 분모는 제품 중량이고, 대체로 1일 섭취량이지만 보장되지 않는다. 섭취방법(`NTK_MTHD`)으로 "1일 횟수 × 1회 중량 = 분모"인지 확인한다. 분모의 96%가 중량(mg·g)이라 정 수만으로는 이을 수 없어, 처음 "정할 것"이던 분모의 정 수 저장(333건)은 하지 않았다.
  - `IntakeMethodParser`(core): `1일 2회, 1회 2캡슐(1,200mg)` → 횟수·개수·단위·1회 중량. 범위(`1~2정`)·선택(`또는 1일 3회`)은 읽지 않는다. 원료 제외 43,499건 중 41,761건(96.0%) 읽음, 1회 중량까지 8,119건.
  - 단위: 처음엔 1회 중량을 mg로 통일하려 했는데, 액상(ml)은 밀도를 몰라 mg로 바꿀 수 없다는 사용자 지적으로 무게는 mg, 부피는 ml로 통일하고 같은 종류끼리만 비교하게 바꿨다. 섞인 경우는 70건이라 `UNVERIFIED`로 둔다.
  - `Product.basis_check`(V5): `DAILY` 7,268 / `PER_SERVING` 497 / `MISMATCH` 117(대부분 `4mg/g`처럼 g당 표기) / `UNVERIFIED` 33,233 / `UNREADABLE` 1,649(원료 제외, 함량 있는 제품, 리뷰 반영 후 재적재 기준). 허용 오차 2%(표기 반올림).
  - 판정은 `applyParse` 안에서 하고, 검수(`REVIEWED`)로 기준규격 판정을 건너뛰어도 섭취방법은 매번 파싱한다. 섭취방법 규칙도 `IngredientAmountParser.VERSION`으로 묶어 2로 올렸다(재판정이 버전 하나로 움직이게).
  - 실제 실행: 초기 적재를 다시 돌려 46,182건 재판정. 두 번 모두 "받은 수 > `total_count`"로 실패로 끝났지만 페이지마다 커밋돼 반영됨. 원인과 수정은 아래 "I0030 건수 검사 완화".
  - 테스트: `IntakeMethodParserTest` 10개(실제 원문 변형), `ProductTest` 8개 추가(앞의 예시: 검증됨·1회분·불일치·액상·섞임·못 읽음·검수 제품). 허용 오차를 0으로 바꾸면 실패하는 것 확인.
- I0030 건수 검사 완화 (PR #15, 위 재적재 중 발견).
  - 초기 적재가 두 번 연속 실패했다. 47페이지 모두 `total_count` 46,179였는데 받은 신고번호(중복 없음)는 46,181 → 46,182건. 두 실행 사이에 늘어난 1건은 당일(11-04) 신고 제품이었다. 당일 신고 제품이 행에는 바로 나오고 `total_count`는 늦게 따라오는 것으로 보인다(추정). 이런 날엔 다시 실행해도 계속 실패하고, 증분은 커서를 옮기지 못한다.
  - 초기 적재·증분 모두 "받은 수 < `total_count`"(빠짐)만 실패로 두고, 더 많으면 경고 로그만 남긴다. 더 받은 행은 전부 저장해서 잃는 데이터가 없다. 실패해도 페이지마다 커밋된 데이터는 남고, 커서만 옮기지 않는다. 회수 수집은 그대로 둔다(덜 받은 목록으로 빠짐 처리하면 잘못된 알림이 나가서 엄격하게 유지).
  - 알려진 한계: 새 행과 빠진 행이 함께 생기면 빠짐이 가려진다. `forEachPage`는 `total_count`까지만 페이지를 요청하므로 늘어난 행이 다음 페이지로 넘어가면 이번 실행에서 받지 못한다. 둘 다 다음 증분(커서 - 1일)이나 전체 대사가 받는다.
  - 리뷰 반영 후 다시 적재(로컬 판정 버전을 1로 되돌려 전체 재판정): 받은 46,184건 > `total_count` 46,179건으로 경고만 남기고 정상 종료, 커서 11-04로 이동.
  - 테스트: `InitialLoadJobTest` 2개(더 많음 → 통과·커서 저장, 더 적음 → 실패), `IncrementalCollectJobTest` 1개(더 많음 → 커서 이동). 수정을 되돌리면 새 테스트 2개가 실패하는 것 확인.
- `/code-review`(high) 10건 중 6건 반영:
  - 곱셈 표기 `1회 3g×2포`에 중량 괄호가 없으면 1회 중량을 3g으로 읽었다(실제 6g). 분모 6g 제품이 `PER_SERVING`이어야 하는데 `DAILY`로 판정돼 1일 함량이 절반이 된다. → 1회 2포, 1회 중량 3g × 2로 읽음.
  - 검수(`REVIEWED`) 제품은 `applyParse`가 일찍 끝나 판정 버전이 옛 값으로 남아, upsert 건너뛰기 조건을 영영 못 맞춰 적재 때마다 다시 처리된다. → 섭취방법은 새 규칙으로 판정했으니 버전을 올린다. 지금 로컬에 검수 제품은 0건.
  - 분모 비교가 `BigDecimal.equals`(scale까지 비교)라 `/2,400mg`과 `/2.4g`이 다른 분모로 잡혀 `UNVERIFIED`가 됐다(로컬 96건). → scale을 지우고 비교.
  - `forEachPage`가 `total_count`까지만 페이지를 요청해, 늘어난 행이 다음 페이지로 넘어가면 받지 않았다(`total_count`가 1000의 배수면 경고도 없이 빠짐). → 마지막 페이지가 꽉 차 있으면 한 페이지 더 받는다.
  - 주석 정정: 증분 클래스 문서("다르면 실패"), 가려진 빠짐이 "다음 증분이 받는다"는 틀린 설명(커서가 옮겨져 받지 않음, 전체 대사가 필요), 테스트 주석 위치.
  - 넘긴 4건: 검수 제품의 `basis_check`가 사람이 고친 성분 행이 아니라 자동 파싱으로 계산됨(성분 행을 고치는 흐름이 아직 없음, 관리자 도구 때), 섭취방법 규칙만 바꿔도 성분 파서 버전이 올라 성분 행을 전부 다시 씀(운영 첫 적재 전이라 피해 없음, `ingredient_id`를 채우는 정규화 때 판정 버전 분리 검토), 배포 직후 `basis_check`가 NULL(운영 첫 적재가 채움), 두 파서의 숫자 정규식 중복(Nit).

### 2026-11-03
- 회수 수집 (`feat/recall-collect`).
  - `alkkuni.job=recall`, 잠금 키 `I0490`. 목록 전체(약 400건)를 받아 DB와 비교한다. 처음 보는 건 저장, 있던 건은 값 덮어쓰기, 사라진 건은 지우지 않고 `DELISTED`, 빠졌다 돌아온 건은 다시 `LISTED`. 반영은 한 트랜잭션.
  - "목록에 없으면 빠짐"이라 덜 받은 목록을 반영하면 멀쩡한 회수가 빠짐이 된다. 받은 일련번호 수가 `total_count`와 다르거나 `LISTED`의 절반 넘게 한 번에 빠지면(빈 응답 포함), 새 건 저장·갱신은 하고 빠짐 처리만 건너뛴 뒤 실패로 끝낸다. 전부 멈추면 덜 받은 목록 안의 새 회수도 저장되지 않아 알림이 늦어지기 때문이다. 제품명이 빈 행은 그 행만 건너뛴다(건수가 모자라 빠짐 처리도 건너뜀). 기준 50%는 하루 회수 변동(수 건)보다 훨씬 커서 정상 실행에서는 걸리지 않는다.
  - 커서는 쓰지 않는다. 매번 전체를 받으므로 이어 받을 기준이 없다. 수집 이력은 관리자 도구의 `collect_request`(5~6주차)가 맡는다.
  - 저장 범위: 건강기능식품만 거르지 않고 전체를 저장한다(399건 중 30건). 유형이 빈 행이 39건이라 거르면 놓칠 수 있고, 거르는 건 매칭 단계에서 한다. `product_id`·`match_status`는 매칭(4주차) 때 추가하고, 알림(Outbox)도 그때 붙인다.
  - I0490 `total_count` 391 vs 행 390 문제는 오늘 다시 받았을 때 399 = 399로 재현되지 않았다. 다시 생기면 건수 검사에서 실패로 드러난다.
  - 리팩터링: 세 수집 작업에 똑같이 있던 "페이지마다 `total_count`가 첫 페이지와 같은지" 검사를 `FoodSafetyClient.forEachPage`로 옮겼다(PR #13에서 세 번째 작업 때 보기로 한 것). `forEachPage`가 페이지 번호를 넘기고 `total_count`를 돌려준다.
  - 실제 실행: 로컬 DB에 V4 적용 후 실행, 399건 받음·새 회수 399건. 바로 다시 실행하니 새 회수 0건, 빠짐 0건(멱등).
  - 테스트: `RecallCollectJobTest` 4개(새 건·빠짐·다시 올라옴, 빈 목록, 절반 넘게 빠짐, 건수 불일치). DB 없이 저장소 mock.
- `CHNG_DT` 증분 수집 (`feat/incremental-collect`, PR #13).
  - 조회 기준일은 `커서 - 1일`. 커서가 오늘보다 뒤면 API를 부르기 전에 실패하므로 조회일은 항상 어제 이전이다(오늘 날짜는 19시 전 `INFO-700`). 겹친 하루는 수집 도중·직후에 바뀐 행을 다시 받고, 겹친 행은 upsert가 해시·판정 버전으로 건너뛴다.
  - 초기 적재와 같은 `total_count` 검사(페이지마다 같은지, 받은 신고번호 수와 같은지)를 한다. 다르면 커서를 옮기지 않고 실패로 끝내 다음 실행이 같은 구간부터 다시 받는다. 처음엔 "하루 겹침이 놓친 행을 다시 받는다"며 검사를 뺐는데, `/code-review`에서 틀렸다고 지적받음(아래).
  - 실행 방식: 처음 구현은 `@Scheduled`(앱 상주)였는데 ADR-009("필요할 때만 뜨는 컨테이너")와 `PLANNING.md`의 "스케줄·수동 실행 모두 지원"에 어긋나서 `ApplicationRunner`로 바꿨다. 상주하면 메모리 200~300MB(2GB 중)를 늘 쓰고, 수동 실행 경로가 따로 필요하다. 커서가 없으면 예외로 끝내 종료 코드로 cron이 실패를 알게 했다. `matchIfMissing`은 빼서 옵션 없이 띄운 앱에서 수집이 돌지 않는다.
  - 관리자 버튼 수집은 사용자 제안. API가 batch를 직접 띄우려면 Docker 소켓이나 AWS 권한이 필요해서, DB 요청 테이블에 쓰고 1분 cron이 실행하는 방식으로 정했다(`PLANNING.md` "관리자 운영 도구"). 구현은 5~6주차.
  - 실제 실행: 로컬 DB 커서가 없어(초기 적재가 커서 저장 커밋 전에 돌았음) `I0030`, `2026-11-02`로 SQL로 넣고 실행. `CHNG_DT=2026-11-01`, 155건 받음, 새로 쓰거나 바뀐 제품 88건(제품 46,154 → 46,178), 커서 11-03으로 이동, 원본 `changed_001.json` 저장. 바로 다시 실행하니 155건 받고 0건 변경(멱등).
  - 테스트: `IncrementalCollectJobTest` 6개(한국 날짜 기준 조회·커서 이동, 건수 불일치, total_count 변경, 미래 커서, 커서 없음, 커서 역행 금지), `JobLockTest` 2개(Testcontainers: 같은 키 거부·다른 키 허용, 실패해도 잠금 해제).
  - `/code-review`(high) 반영:
    - 하루 겹침으로는 경계에서 빠진 행이 다 돌아오지 않는다. 조회 시작일(D-2) 날짜의 행을 놓치면 다음 실행(D-1부터)이 받지 않는다. → 건수 검사 추가, 주석·`FoodSafetyClient` 설명 정정.
    - 실행 잠금 없음(`REVIEW.md` Important). 초기 적재와 증분이 겹치면 같은 신고번호 INSERT로 UNIQUE 위반, 초기 적재 끝의 커서 역행 예외. → `JobLock`(`pg_try_advisory_lock`, 세션 잠금, 연결 하나를 작업 끝까지 붙잡음)을 두 작업에 같은 키 `I0030`으로. 처음엔 관리자 수동 실행 때 넣으려 했으나 지금도 두 작업을 동시에 띄울 수 있다.
    - 시간대: `@Scheduled`를 지우면서 `zone = "Asia/Seoul"`도 사라져 JVM 기본(컨테이너는 UTC)을 썼다. 한국 00~09시 실행이면 오늘이 하루 전으로 잡혀 커서 역행 예외. → `Clock`(Asia/Seoul) 빈 주입. 테스트 자정 걸침 문제도 고정 시계로 해결.
    - `changedSince`의 `min(…, 어제)`는 정상 상태에서 쓰이지 않는 분기라 지우고, 미래 커서를 시작 시 거르게 바꿈. `ProductUpserterTest` TRUNCATE에 `ingestion_cursor` 추가.
    - 넘김: `alkkuni.job` 오타 시 정상 종료(기동 검사를 넣으면 `alkkuni.job` 없이 뜨는 `@SpringBootTest`가 깨짐, 배포 때 알람으로), 두 잡의 페이지 루프 중복(4줄, 세 번째 수집 작업 때 다시 봄).
  - 반영 후 실제 실행: `TZ=UTC`로 띄워도 커서 날짜가 한국 기준(11-03)으로 저장됨. psql 세션이 `I0030` 잠금을 잡은 동안 실행하면 "이미 실행 중"으로 실패함.
- 계획 추가: 관리자 운영 도구(파싱·회수 검수, 수집 현황·수동 실행, `ADMIN` 권한, 감사 로그)와 보안 운영(CloudFront 뒤 실제 IP 복원, 보안 그룹으로 직접 접속 차단, 호출 제한 등)을 `PLANNING.md`에 넣고 5~6주차로 잡았다. 검수 대기 데이터(`NEEDS_REVIEW` 300, `NO_AMOUNT` 1,062)가 실제로 쌓여 DB 직접 수정 대신 화면과 이력으로 처리하려는 것.

### 2026-11-02
- 초기 적재 (`feat/initial-load`, PR #12).
  - 방식을 파일 방식에서 페이징으로 바꿈. 시간당 100회(식품안전나라 안내상 낮에는 300회) 한도에서 전체가 47회라 한 번에 받는다. 파일 방식은 CSV 읽기·파일 받기·행 변환이 새로 필요해서 미룸. 페이징 경계에서 행이 빠지는 문제는 받은 신고번호 수를 `total_count`와 비교해 실패로 끝내고, 멱등이라 다시 돌린다. "목록에 없으면 삭제"로 판단하는 전체 대사는 경계 누락을 삭제로 오판하므로 파일 방식으로 남김(`PLANNING.md`).
  - 원본 저장: `RawStore`가 페이지 응답 본문을 `data/raw/{service}/{수집 시각}/page_NNN.json`에 그대로 남긴다(`.gitignore`). 가공 전에 먼저 저장. 운영 S3는 배포 때.
  - 판정은 `Product.applyParse`: 못 읽은 줄 또는 이상치 → `NEEDS_REVIEW`(사유를 `parse_issue`에), 함량 0건 → `NO_AMOUNT`. `REVIEWED`는 원문이 같으면 그대로 두고, 원문이 바뀌면 옛 원문 기준 검수라 다시 판정한다. 기준규격은 이 메서드로만 바뀐다.
  - upsert: 페이지(1000건) 단위 트랜잭션, 신고번호로 기존 제품을 한 번에 읽는다. `source_hash`(적재에 쓰는 값만 SHA-256)가 같으면 건너뛴다. 성분 행은 제품 단위로 JPQL delete 한 번 + 재삽입.
  - `product.parser_version`(V3) 추가: 판정 버전이 성분 행에만 있으면 함량 0건 제품(1,062개, 원료성 제품 대부분)은 재판정 대상으로 찾을 수 없다. 운영 데이터가 생기기 전이라 지금 넣음. 함량 행의 `parser_version`은 그대로 둔다.
  - `raw_material`: 원료성 기준만 있고 최종제품 기준이 없는 제품(로컬 적재 305건). 최종제품은 `최종 제품`(띄어쓰기)·`제품성`으로도 적어서 함께 인식한다(처음 규칙은 이 39건을 원료로 잘못 판정). "(원료성)"이 중금속 기준에만 붙은 29건은 실제 원료가 섞여 있어 원료로 둔다. 이 값을 검색·비교에서 어떻게 쓸지는 검색 기능 때 정한다. 파서 버전은 `IngredientAmountParser.VERSION = "1"`.
  - `/code-review` 9건 중 4건 반영: 페이지마다 `total_count`가 첫 페이지와 같은지 확인(받은 범위에서 삭제되고 개수가 함께 줄면 끝의 개수 비교만으로는 못 잡고, 빠진 제품은 수정일이 옛날이라 증분으로도 안 들어온다), `raw_material` 판정을 `applyParse` 안으로(밖에 두면 재판정 때 원료 여부만 옛 값으로 남고 버전은 새 값이 돼 다시 찾을 수 없다), 건너뛰는 조건에 판정 버전 추가(재판정 작업을 따로 만들 필요가 없어짐), 페이지 안 신고번호 중복 제거. 넘긴 5건: 행 하나 오류에 전체 중단(빈 제품명·날짜 오류 0건, 사람이 지켜보는 작업이라 멈추는 게 낫다), 해시에 수정일 포함(주석만 고침), 기준규격 trim(전체 1건, 원문은 `RawStore`에 있음), INSERT 배치(전체 81초), `제품성상` 오탐(0건).
  - 실행: `./gradlew :batch:bootRun --args='--alkkuni.job=initial-load'`. 새 DB는 api를 먼저 띄워 Flyway를 적용해야 한다.
  - 테스트: `ProductTest` 6개(판정 규칙, DB 없음), `ProductUpserterTest` 3개(Testcontainers, 두 번 넣어도 행 수 같음·원문 변경 시 성분 교체·검수 보존). 삭제를 빼면 실패하는 것 확인. batch는 Flyway가 없어 테스트에서만 api 마이그레이션 파일로 스키마를 만든다.
  - 실제 적재: 46,154건, 성분 행 160,155개. `NEEDS_REVIEW` 300(PR #9 결과 299와 같은 수준), `NO_AMOUNT` 1,062, `PARSED` 44,792. 전체 81초.
  - 첫 실행이 42페이지 뒤 15분 멈췄다. 원인은 API가 아니라 맥 유휴 잠자기(`pmset -g log`: 18:54:06 잠듦 → 19:09:35 깨어남). Spring의 `read-timeout`은 요청 하나의 전체 시간 타이머(`JdkClientHttpRequest$TimeoutHandler`)인데 JVM 단조 시계라 잠든 동안 흐르지 않아 안 끊긴 게 맞다. 깨어난 21초 동안 43~46페이지를 받고 다시 잠들어 47페이지 중 중단됐다. 다시 돌리니 바뀐 제품 154건(남은 1페이지)만 썼다. 실제 데이터로 멱등 확인. 로컬에서 길게 돌릴 때는 `caffeinate -i`로 실행한다. EC2는 잠들지 않아 운영과는 무관.
- 식약처 API 클라이언트 (`feat/foodsafety-client`, PR #11). CI `build` 통과(1분 1초), CodeRabbit은 수동 요청이라 건너뜀. batch에 `spring-boot-starter-restclient`만 추가(웹 서버 없음).
  - `fetchPage`가 `RESULT.CODE`를 해석: `INFO-000` 페이지, `INFO-200` 빈 페이지, `INFO-320` `FoodSafetyRateLimitException`(재시도 없음), 나머지 `FoodSafetyApiException`. `forEachPage`가 1000건씩 끝까지 받는다. 페이지에 응답 본문(`rawBody`)을 담아 원본 저장에 그대로 쓴다.
  - 인증키가 URL 경로에 들어가 네트워크 오류 메시지에 섞인다. 메시지에서 키를 가리고 원인 예외는 붙이지 않는다. 마스킹을 빼면 테스트가 실패하는 것 확인.
  - 키는 `foodsafety.api-key: ${FOODSAFETY_API_KEY}`. 로컬 `.env`, 운영 Parameter Store. 비어 있으면 기동 실패.
  - 테스트: `MockRestServiceServer` 7개(정상 응답은 스파이크 실제 응답을 2행으로 자름). 실제 호출 `FoodSafetyClientLiveTest` 3개는 `FOODSAFETY_LIVE_TEST=true`일 때만.
  - `/code-review` 8건 중 6건 반영: 오류 메시지에서 키가 든 URL 제거(키를 찾아 가리던 방식은 `+/=`가 인코딩되면 놓침), JSON 아닌 응답·`total_count` 누락·배열 아닌 `row`를 API 예외로 통일, `FoodSafetyPage` `toString`에서 본문 제외, 안 쓰는 `jackson-module-kotlin` 제거. 넘긴 2건: 위치 기반 페이징 누락(전체 적재는 파일 방식이라 해당 없음, 주석만 수정), `INFO-700` 전용 처리(증분에서 조회 날짜를 어제로 제한).
  - api 응답 형식은 공통 객체로 감싸는 방식(A)으로 결정. `ProblemDetail`(성공은 DTO 그대로, 에러만 RFC 9457)과 비교해 사용자가 익숙하고 성공·에러 모양이 하나인 쪽을 골랐다.
  - 실제 확인: I0030 1000건 한 번에 4.2초(전체 46,119건), CHNG_DT 최근 7일 327건, I0490 391건. `INFO-200`은 서비스 객체 안에 `RESULT`가 온다(스파이크 코드는 최상위도 봤음). `INFO-320` 본문은 못 봐서 두 위치 모두 읽는다. 오늘 날짜 CHNG_DT는 19시 전 `INFO-700`.
- V2 엔티티와 마이그레이션 (`feat/v2-entities`, PR #10). 엔티티는 사용자가 직접 작성하고 Claude가 리뷰했다.
  - 패키지는 기능별: `core.product`(Product, ProductIngredient, enum), `core.ingredient`, `core.ingestion`.
  - `ProductIngredient`는 `@ManyToOne` 대신 `productId: Long`, `ingredientId: Long?` 값만 둔다. 처음 가이드는 `@ManyToOne(LAZY)` 단방향이었으나 사용자 제안으로 바꿈. 배치 대량 저장 때 프록시 없이 id만 넣으면 되고, 조회는 제품 id 기준이라 객체 탐색이 필요 없다. 참조 무결성은 V2의 FK 제약이 지킨다. 정리: 노션 「ProductIngredient: @ManyToOne 대신 FK 값만 보관」
  - `ingredient_id`가 null인 경우: 정규화 전, 또는 정규화 후에도 사전에 없는 성분(억지로 붙이면 틀린 비교가 됨).
  - 함량·기준량은 정밀도 미지정 `NUMERIC`/`BigDecimal`. 엔티티 리뷰에서 `Int`로 쓴 것을 잡음(2.4μg 같은 소수 함량이 잘림). 처음엔 `NUMERIC(20,6)`이었으나 `/code-review`에서 CFU 15자리 오버플로·소수 7자리 반올림을 지적받아 정밀도를 뺐다. `raw_name`도 같은 리뷰에서 `VARCHAR(255)` → `TEXT`(구분자 없는 원문은 이름 길이 상한이 없음).
  - `/code-review` 지적 중 확신도·원문 누락은 결정(2026-10-30)과 문서가 어긋난 것이라 `REVIEW.md`·`PLANNING.md` 문구를 지금 결정에 맞춤. 성분 행 멱등은 수집 배치 PR에서, `Ingredient.defaultUnit`·`Product.status` 변경 메서드는 쓰는 곳이 생길 때 추가.
  - CI `build` 통과(1분 1초). CodeRabbit은 시간당 한도로 건너뜀.
  - `var` 필드는 모두 `protected set`. `kotlin-jpa`/`allOpen`이 프로퍼티를 open으로 만들어 `private set`은 쓸 수 없다.
  - V2는 `erd.sql`에서 `raw_text`·`confidence`·`review_status`를 빼고 `parse_status`·`parse_issue`를 더했다. ID는 `GENERATED ALWAYS AS IDENTITY`. PostgreSQL은 FK에 인덱스를 만들지 않아 `product_ingredient.product_id` 인덱스를 추가. 제품명 `pg_trgm` GIN 인덱스는 검색 기능 때 V3로.
  - api·batch에 `ddl-auto: validate`. Flyway는 api에만 있어, 새 DB나 새 마이그레이션은 api가 먼저 적용해야 batch가 뜬다. batch에도 Flyway를 넣는 방법은 지금은 필요 없어 보류.
  - 검증: Testcontainers 컨텍스트 테스트에 V2 적용 확인 추가(api 테스트 4개 통과). 컬럼명을 일부러 틀려 `Schema validation: missing column`으로 실패하는 것도 확인.

### 2026-10-31
- 검수 대상 판단 (`feat/parser-review-flags`, PR #9). V2 엔티티에서 `NEEDS_REVIEW`를 정하려면 파서가 "못 읽음"을 알려야 해서 엔티티보다 먼저 한다. 엔티티는 사용자가 직접 작성하기로 해서 다음 PR로 나눔.
  - `parse()`가 `ParseResult(amounts, unreadLines)`를 돌려준다. 못 읽은 줄: 느슨한 함량 모양(숫자에 아무 쉼표·마침표, 분모 단위 무관)이 엄격한 패턴 매치 밖에 있는 줄. 일부러 버린 값(오염물질 `mg/kg`, 이하 상한, 세균수)과 원료성 제품 줄은 넣지 않는다.
  - 처음엔 18,702개 제품이 잡혔다. `1. 납(mg/kg)`의 항목 번호를 함량으로 읽어서다. 단위 자리에 괄호·콜론·한글을 받지 않게 해 246개로 줄임. 남은 오탐은 `세균수 : 1ml/당 100`, `1㎎/㎏ 이하` 류 44줄로 검수에서 거른다.
  - `AmountSanityCheck`: `1.600 mg`은 정상 숫자로 읽혀 못 읽은 줄이 아니다. 숫자 하나로는 오기인지 알 수 없어(소수점 3자리 규칙은 정상 값 포함 999개 제품) 값끼리 모순을 본다. 함량 > 분모(질량 단위끼리), 같은 제품 분모의 1000배 차이. 단위 오기(`2.4g/200mg`, `500mg`/`500g`)도 잡힌다. 값은 고치지 않는다.
  - 결과(I0030 46,057건): 못 읽은 줄 246개 제품, 이상치 56개 제품, 합쳐 299개(0.65%). 이상치 표본은 모두 실제 오기. 골든 200건에서 검수로 가는 제품 = 알려진 실패 3개.
  - 분모가 정(`0.138mg/4정(2,000mg)`)인 줄도 못 읽은 줄로 간다. 1일 기준 환산 단계에서 정 수를 저장하면 읽을 수 있다.
  - 정리: 노션 「함량 이상치 검사: 고치지 않고 검수로 보내기」
  - `/code-review` 10건 중 4건 반영: 분모 1 필터가 `1.000mg`(1,000mg의 오기)까지 빼던 문제(필터 삭제, 오탐 증가 0), `mg α-TE`·`mg NE` 단위를 질량으로 인식, 골든 상수 `knownFailures`/`needsReview` 분리, `unreadLines`가 나눈 조각이라는 주석.
  - 넘긴 6건(전체 데이터로 확인): 농도 `100g`과 1회 분량 `100mg` 섞임 오탐(같은 숫자 g/mg 8건 모두 실제 오기), `+` 뒤 숫자(1줄, 깨진 지수 표기라 검수가 맞음), `80%/120%`(0건), 메시지에 원문 표기 누락(원문은 검수 때 함께 봄), 정규식 중복 실행(전체 몇 초), 느슨한·엄격 패턴 문자 목록 중복(받는 범위가 일부러 다름).
  - 규칙 3(분모 질량 10mg 미만이면 의심)은 노션에 정리만 하고 보류. 모든 성분이 같은 오기 분모(`0.45 mg/1.400 mg`)를 쓰면 규칙 1·2로 못 잡는 4개 제품이 대상. 경계값을 이 데이터 분포로 정해서 검수 화면에서 실제 대상을 본 뒤 판단한다.
  - CI `build` 통과(58초).

### 2026-10-30
- 성분 함량 규칙 파서 (`feat/ingredient-parser`, PR #8). 방향은 노션 「성분 함량 파싱 방식」(규칙 → 실패분만 LLM → 사람 검수) 중 규칙 단계.
  - `core`에 순수 Kotlin `object`로 둔다. 스프링·DB 없이 테스트하고, 이후 재파싱·검수에서도 쓴다.
  - 출력은 원문 표기 그대로(`raw_name, amount, unit, basis_amount, basis_unit`). `㎍/μg`, `억CFU`, `X 10^11 CFU` 통일·환산은 정규화 단계.
  - "표시량(" 글자가 아니라 "숫자 단위/숫자 단위" 모양으로 찾도록 바꿈(개선 3번). 대괄호·중괄호·`표시량의(…)`·뒤에 오는 `(표시량 : …)`이 같은 규칙으로 잡힌다(개선 2번).
  - 프로바이오틱스 `100,000,000(1억) CFU`의 괄호 억 표기는 버림(개선 1번). 분모에 단위만 있으면 1(개선 6번). 원료성 제품 값은 버리고, 성분명이 위 줄에만 있으면 위 줄 이름을 쓴다.
  - 함량이 아닌 값 제외: 분모가 `kg`(오염물질), 뒤에 "이하"(EGCG 상한, 세균수).
  - 골든 데이터: `core/src/test/resources/golden/`. 스파이크 O 157개는 스파이크 출력, 나머지 43개는 Claude 초안을 기준으로 함. 단위가 성분명 괄호에 있는 6개는 `LLM` 대상이라 채점에서 뺌(194개 채점).
  - 스파이크 O 판정 중 3개를 정정: 놓친 프로바이오틱스 1행 추가, 분모 단위 `g 20정` → `g`, 원문 `4, 100mg` 오타를 4100mg으로.
  - 사람 검토 반영: 원문 분모 오타 `1.600 mg`을 1600으로 정정(같은 제품 다른 성분 분모가 1,600 mg), 지표성분으로 표시된 함량(`가르시니아캄보지아 추출물 : 총 HCA로서 750mg`)은 지표성분 이름을 성분명으로. 지수·억 표기는 원문 그대로 두고 환산은 정규화 단계에서 한다.
  - 결과: 스파이크 이식 160/194 → 191/194. 남은 실패 3개는 원문 표기 오류(분모 `1.600 mg`, `4, 100mg`, 소수점 쉼표 `5,5mg`)라 규칙으로 맞히지 않고 검수로 보낸다(개선 7번). 골든 테스트는 맞힌 개수가 아니라 이 3개와 실패 목록이 정확히 같은지 본다. 개수만 보면 하나가 고쳐지고 다른 하나가 깨져도 통과해서다.
  - `/code-review` 지적을 전체 품목(I0030 46,057건)에 파서를 돌려 실제 건수로 확인하고 고침. 리뷰 재현 문장은 지어낸 예시라 실제 원문으로 `IngredientAmountParserTest`를 만들었다.
    - 쉼표는 세 자리 구분일 때만 숫자로 읽는다. `1,5g`, `9,6g`은 소수점인지 오타인지 알 수 없어 추측하지 않고 버린다. 전에는 10배 값(분모 96g 등)이 경고 없이 들어갔다(61개 제품이 0건으로 바뀜).
    - 단위가 뒤 내용을 삼키던 문제(`3 ㎍, 120 IU`, `1. MSM 1.5g`), 범위 위쪽 값(`80~120mg/g`), 두 번째 성분명 오염(`, 비피더스균`), 세균수, 기타원료 유래 다당체 참고값, 같은 성분을 다시 적은 괄호 표기(`(2000IU/500mg)`), 성분명 없는 최종제품 줄이 위 항목명 "성상"을 가져가던 문제.
    - 전체 결과(수정 전 → 후): 단위 오염 55 → 13개 제품, 성분명 오염 158 → 7, 성상·세균 이름 142 → 9, 기타유래 다당체 172 → 1. 남은 것은 `10^9 CFU`, `E+11` 같은 지수 표기 변형이라 정규화 단계에서 본다.
    - 함량이 범위(`823.2mg~1,029mg/6,000mg`)면 아래값을 쓴다. 보장되는 최소량이라 비교에서 함량을 부풀리지 않는다. 전에는 위쪽 값이 들어갔다(전체 2개 제품).
    - 골든 정답에서 스파이크 O 판정 2개를 정정: 소수점 쉼표 `5,5`를 55로 적은 제품(10배 값), 성분명이 `.대장균군`으로 들어간 아연.
  - 골든 데이터에 맞춰 고친 결과라 과적합 가능성이 있어 전체 데이터 추출률과 새 표본 검수로 확인한다.
  - CI `build` 통과(58초). CodeRabbit 리뷰는 요청하지 않음(사용자 결정).
  - 확신도: 점수 대신 검수 필요 사유만 기록하기로 함. 저장 위치는 V2 엔티티 작업에서 정한다.

### 2026-10-29
- CodeRabbit 연결 (`chore/coderabbit`, PR #7)
  - `@claude` GitHub 연동은 하지 않기로 함. 1인 개발이라 질문은 로컬 Claude Code로 충분하고, 연결하면 시크릿과 워크플로 파일(위험 경로)만 늘어난다. (`PLANNING.md` "리뷰 구조")
  - `.coderabbit.yaml`: 한국어 리뷰, 자동 리뷰 끔(`@coderabbitai review`로 수동 요청).
  - CodeRabbit도 로컬과 같은 `REVIEW.md`·`CLAUDE.md` 기준으로 리뷰한다. 기본 설정(`code_guidelines`)이 두 파일을 읽으므로 따로 지정하지 않는다. 기준을 빼면 넓게 보지만 이미 정한 규칙(엔티티 `data class` 금지 등)과 부딪히는 오탐 처리 비용이 더 크다고 봄. 관점 차이는 기준보다 도구·모델 차이에서 나온다.
  - 검증: `@coderabbitai review`로 리뷰 받음(Minor 2건, 문서 표현). `REVIEW.md`·`CLAUDE.md`는 기본 탐색 패턴에 들어가 설정상 적용 대상임을 CodeRabbit 답변으로 확인. 실제 실행에서 지침으로 읽었는지는 리뷰 기록에 남지 않아 확인 불가. 이후 리뷰에서 `REVIEW.md` 기준(심각도 표기, "지적하지 말 것")을 따르는지로 판단한다.
  - 리뷰 한도: 이 레포는 시간당 리뷰 1회(OSS 등급, 개발자 단위, 최근 1시간 기준으로 다시 채워짐). 채팅은 별도 한도라 질문은 리뷰를 쓰지 않는다. 지적 반영은 모아서 푸시한다.
  - `CLAUDE.md`의 `PROGRESS.md` 갱신 규칙을 "작업을 마칠 때"에서 "작업 PR 안에서"로 바꿈. 새 `PROGRESS.md` 상단 규칙(머지 후 문서만 고치는 변경 금지)과 맞춤.
- GitHub Actions CI (`chore/ci`)
  - `ci.yml` 하나만 둔다. CD는 트리거(main 푸시)와 조건이 달라 3주차에 `deploy.yml`로 분리. 한 파일에서도 job별 `permissions`로 권한은 나눌 수 있지만, 파일을 나누면 조건이 단순하고 브랜치 보호 체크 이름이 CD 작업에 흔들리지 않는다.
  - Gradle 캐시는 `actions/cache` 대신 `setup-gradle`. `gradlew`는 git에 100755로 들어가 있어 `chmod` 단계 없음. checkout에 `persist-credentials: false`.
  - 테스트는 `@ActiveProfiles("test")`로 고정. `application-test.yaml`은 넣을 값이 없어 두지 않는다. 프로필을 지정하면 `profiles.default: local`이 무시돼 `.env` import를 타지 않고, DB는 `@ServiceConnection`이 덮어쓴다.
  - 러너(`ubuntu-latest`)의 기본 Docker로 Testcontainers 통과, 1분 49초.
  - 브랜치 보호: `build` 체크(GitHub Actions 앱으로 고정)와 대화 해결 필수 추가. 브랜치 최신화 필수(`strict`)는 1인 개발이라 매번 갱신하는 비용만 생겨 끔. CodeRabbit 리뷰 완료는 필수로 걸지 않는다(장애 시 머지가 막힘).
- Flyway·Testcontainers (`chore/flyway-testcontainers`)
  - `V1`은 `pg_trgm` 확장만 넣음. 비워 두면 Flyway가 SQL을 적용하는지 테스트로 확인할 수 없고, 테이블은 ERD가 2주차 수집 결과로 바뀔 수 있어 엔티티를 만들 때 V2부터 넣는다.
  - 컨텍스트 테스트(`postgres:17`, `@ServiceConnection`): Flyway V1 적용·`pg_trgm` 존재, 한글 trigram 생성, 헬스 UP. 테스트는 기본 프로필 `local`로 돈다. 작업 디렉터리가 루트면 `.env`가 섞일 수 있어 CI 작업에서 `test` 프로필을 정한다.
  - V1에 `WITH SCHEMA public`(사용자 이름 스키마에 설치되는 것 방지)과, `show_trgm('가')`가 비면 예외를 던지는 `DO` 블록을 넣음. 테스트는 컨테이너만 보므로 운영 DB가 C 로케일이면 배포 시점에 막는다. C 로케일 컨테이너에서 실패, en_US.utf8에서 통과 확인. PG16+는 `lc_ctype` 설정이 없어 `pg_database.datctype`으로 읽는다.
  - 한글 trigram 확인: `show_trgm('비타민')`이 `0x...`로 나와 처음엔 로케일 문제로 보였으나, 컨테이너 로케일은 `en_US.utf8`로 정상. 멀티바이트 trigram은 해시로 저장될 뿐이라 개수(4개)로 검증한다. 로케일이 `C`면 빈 배열이 나온다.
- EC2 배포를 1주차에서 3주차 첫 작업으로 미룸. 배포가 처음 필요한 건 3주차 CloudFront(EC2가 원본)와 4주차 소셜 로그인 웹훅(공개 HTTPS)이고, 2주차 수집·정규화는 로컬과 S3로 충분하다. 대신 도메인 확보와 SES·소셜 로그인 검수 기간 확인을 2주차에 끝내 승인 대기가 4주차 공개를 막지 않게 한다. (`PLANNING.md` 마일스톤)
- 2주차 체크리스트는 1주차가 끝나면 자세히 쓴다. 2주차 수집·정규화 결과를 봐야 3~4주차 모양이 정해진다.

### 2026-10-28
- 리뷰 구조 확정: 로컬 Claude `/code-review` + `REVIEW.md`, PR은 CI + CodeRabbit, 위험 경로는 `/security-review`와 직접 정독, 파서는 골든 테스트. (`PLANNING.md` "리뷰 구조")
- `REVIEW.md` 작성·검토, PR 템플릿 작성, `CLAUDE.md`에 브랜치 + PR 규칙, 빌드 결과 보고, `REVIEW.md` 연결 규칙 추가.
- 멀티 모듈 전환 (`chore/multi-module`)
  - 루트 `build.gradle.kts`는 플러그인 버전(`apply false`)과 공통 설정(`subprojects`)만 둔다. buildSrc·버전 카탈로그는 아직 쓰지 않음.
  - `core`: Boot 플러그인 없는 라이브러리. `spring-boot-starter-data-jpa`를 `api`로 노출, `kotlin-jpa`·`allOpen` 설정.
  - `api`: Boot 앱(`com.alkkuni.AlkkuniApiApplication`), web·actuator·validation·Flyway. `batch`: Boot 앱 골격만 둠(Spring Batch 도입 여부는 2주차에 결정).
  - 메인 클래스는 모듈 패키지가 아니라 최상위 `com.alkkuni`에 둔다. 기본 스캔 범위가 메인 클래스 패키지 아래라서, 이렇게 해야 `scanBasePackages`·`@EntityScan`·`@EnableJpaRepositories` 없이 core까지 스캔된다.
  - Java toolchain을 생성 시 값 17에서 문서대로 21로 맞춤.
  - 생성기가 만든 `contextLoads` 테스트 삭제: DB 설정이 없어 `main`에서도 실패하던 테스트. Testcontainers 컨텍스트 테스트로 대체 예정(다음 할 일의 Flyway·Testcontainers 항목).
- `gh` CLI 설치·로그인, PR #1 생성.
- `main` 브랜치 보호 설정(PR 필수, 승인 0명, 관리자 포함). CI 체크 필수는 CI를 만든 뒤 추가.
- 머지 방식 결정: Squash 대신 일반 머지. 리뷰 반영·수정 커밋까지 `main`에 남겨 작업 과정을 본다. (`PLANNING.md` "리뷰 구조")
- 로컬 DB와 yaml 분리 (`chore/local-db`)
  - 루트 `compose.yaml`에 `db`(postgres:17, 127.0.0.1:5432만 노출, named volume, healthcheck). 계정은 `.env`의 `DB_NAME`·`DB_USERNAME`·`DB_PASSWORD`.
  - yaml: 공통에 `spring.profiles.default: local`과 `username`·`password`(`${...}`), local은 `localhost` URL, prod는 `${DB_URL}`.
  - `.env` 읽기: local 프로필에서 `spring.config.import: optional:file:.env[.properties]`, `bootRun`의 작업 디렉터리를 레포 루트로 맞춤. IntelliJ 실행 구성도 작업 디렉터리를 루트로 둬야 한다.
  - 주의: `workingDir` 변경은 `.env`뿐 아니라 앱의 모든 상대 경로에 적용된다. `bootRun`은 루트 기준, jar·테스트는 모듈 기준이 되므로 상대 경로 파일을 쓰게 되면 다시 검토한다.
  - `/code-review` 반영: `spring-boot-docker-compose`로 바꾸자는 제안은 앱 실행과 DB 관리를 분리하려고 채택하지 않음. `profiles.default: local`과 `.env.example` 예시 비밀번호는 위험이 낮아 유지하고, 운영 배포 때 확인할 항목으로 다음 할 일 4번에 옮김.
  - batch에는 Flyway 의존성이 없어 따로 끌 설정이 없다(마이그레이션은 api만).
  - 확인: `:api:bootRun` → `/actuator/health` UP(PostgreSQL 17.11 연결), `:batch:bootRun` 기동, `./gradlew build` 성공.

### 2026-10-27
- 스파이크 마무리: 200개 정확도 검수, 회수 데이터 성격(소비기한이 남은 목록) 확인, CHNG_DT 동작 테스트, 상업 이용 조건 확인. 노션 보고서에 한 줄 결론과 "한눈에 보기" 표 추가.
- 카카오·네이버·구글 로컬 개발용 OAuth 설정 완료. 웹훅·운영 URI·검수 요청은 배포 후로 미룸 (노션 "출시 준비 체크리스트").
- IntelliJ 프로젝트 설정 결정: Spring Boot 제너레이터, Kotlin, Gradle - Kotlin, 그룹·패키지 `com.alkkuni`, Java 21, Jar, YAML.
  초기 의존성: Spring Web, Spring Data JPA, PostgreSQL Driver, Flyway Migration, Validation, Actuator. Security·OAuth2 Client는 로그인 단계에서 추가.
- Claude Code 협업용 `CLAUDE.md`, `docs/PLANNING.md`, `docs/PROGRESS.md` 작성.
- GitHub 레포 `alkkuni-backend` 생성, 첫 커밋 푸시.
