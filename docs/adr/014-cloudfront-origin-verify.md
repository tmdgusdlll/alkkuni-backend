# ADR-014 원본 보호: CloudFront 비밀 헤더를 Nginx가 확인한다

- 상태: 채택 (PR #99·#100, 2026-12-16 운영 배포·확인)
- 날짜: 2026-12-16

## 맥락

- 모든 요청은 CloudFront → EC2 Nginx로 들어온다. WAF(속도 제한·관리형 인젝션 규칙)는 CloudFront 배포에 붙어 있다.
- EC2 보안 그룹은 80번을 CloudFront 관리형 prefix list에만 연다(PLANNING.md "보안 운영"). 그런데 이 대역은 **우리 배포가 아니라 모든 CloudFront 배포**의 원본 쪽 IP다.
- 그래서 누구든 자기 CloudFront 배포를 만들어 원본을 우리 EC2로 두면 보안 그룹을 통과하고, **우리 WAF를 전혀 거치지 않는다**. Nginx `limit_req`(호출 제한 1겹)는 그대로 걸리지만 WAF가 빠진다.
- 2026-12-13 발견, 4단계(회수 알림) 뒤로 미뤄 두었다.

쉽게 말하면, 출입문(보안 그룹)이 "경비원 제복(CloudFront)"만 보고 "우리 경비원인지"는 보지 않았다. 누구나 같은 제복을 빌려 입을 수 있었다.

## 결정

**우리 배포만 아는 비밀을 헤더로 붙이고, Nginx가 값이 다르면 403을 낸다.**

- CloudFront 원본 설정에 사용자 지정 헤더 `X-Origin-Verify: <비밀>`을 둔다.
- 비밀은 SSM `/alkkuni/prod/ORIGIN_VERIFY_SECRET`(SecureString)에 둔다. deploy.sh가 이미 `/alkkuni/prod/*`로 `.env`를 만들어서 배포 코드는 바꾸지 않는다.
- Nginx는 server 단계에서 비교하고 틀리면 403을 낸다(위치 매칭·호출 제한 전).
  - `map "$from_host:$http_x_origin_verify" $origin_denied`로 비교하고, `if`에서는 `return 403`만 한다.
- 설정 파일에 비밀을 넣는 방법: nginx 공식 이미지의 템플릿 기능(`/etc/nginx/templates/*.template` → envsubst)을 쓰고, `NGINX_ENVSUBST_FILTER`로 이 변수 하나만 바꾼다. `$host` 같은 nginx 변수는 건드리지 않는다.
- 템플릿은 컨테이너가 기동할 때만 렌더링된다. 그래서 deploy.sh의 reload를 `reload_nginx`(렌더링 재실행 → `nginx -t` → reload)로 바꿨다.
- **예외: 서버 안에서 보내는 요청**은 헤더 없이 통과시킨다. 대상은 deploy.sh의 헬스 체크, 프론트 deploy-web.sh의 `curl localhost`다.
  - 이 요청은 Docker 포트 프록시를 거치면 127.0.0.1이 아니라 브리지 주소로 찍힐 수 있다(로컬 Docker Desktop `192.168.65.1`).
  - 그래서 루프백과 Docker 기본 대역(172.16/12·192.168/16)을 예외로 둔다.
  - 판단은 **실제 연결 주소**(`$realip_remote_addr`)로 한다. `$remote_addr`는 real_ip 설정 때문에 X-Forwarded-For 값이라 클라이언트가 꾸밀 수 있다.
- 포트는 IPv4에만 연다(`0.0.0.0:80:80`). IPv6 요청은 docker-proxy가 받아 브리지 주소로 넘기기 때문에, 열어 두면 예외에 걸려 보호가 꺼진다(PR #99 `/code-review` Important).
- 비밀은 api·web으로 넘기지 않는다. location마다 `proxy_set_header X-Origin-Verify ""`를 둔다.
- 비밀 줄은 정규식 키(`"~^0:<비밀>$"`, 대소문자 구분)로 둔다. 문자열 키로 두었다가 운영 배포가 실패했다(아래 "배포 실패"). 비밀은 정규식 특수문자가 없는 hex(`openssl rand -hex 32`)로만 만든다.

## 검토한 대안

| 대안 | 안 고른 이유 |
| --- | --- |
| 보안 그룹을 우리 배포 전용으로 좁히기 | 불가능하다. AWS는 배포별 원본 IP를 주지 않는다. prefix list는 CloudFront 전체 대역이다 |
| CloudFront VPC origin(원본 EC2를 사설 서브넷에 두고 CloudFront만 붙게) | 가장 확실하지만 EC2를 사설 서브넷으로 옮겨야 한다. 그러면 ECR pull·식약처 API·SES·SSM 같은 바깥 호출에 NAT 게이트웨이(월 고정비)나 VPC 엔드포인트가 필요하다. 지원 대상·요금은 확인 필요 |
| WAF를 원본 앞에 하나 더 두기 | 원본이 EC2라 붙일 곳이 없다(WAF는 CloudFront·ALB·API Gateway에만 붙는다) |
| 앱(Spring)에서 헤더 확인 | web(Next.js)으로 가는 요청은 못 막는다. 공격 요청이 앱까지 닿은 뒤에 거르게 된다 |
| 예외 없이 모든 요청에 헤더 요구 | 서버 안의 헬스 체크 스크립트(백엔드·프론트 두 레포)에 비밀을 넣어야 하고, 두 레포의 배포 순서가 묶인다 |
| 127.0.0.1만 예외 | 호스트 `curl localhost`가 브리지 주소로 찍히면 배포 헬스 체크가 403이 나서 배포가 롤백된다 |

## 결과

- 얻는 것: 남의 CloudFront 배포를 거친 요청이 Nginx에서 403으로 끝난다. WAF를 우회하는 길이 막힌다. 설정 문법 오류가 이제 배포 실패(롤백)로 드러난다.
- 잃는 것
  - 배포 순서가 생긴다. SSM 비밀 → CloudFront 헤더 → 머지 순서로 해야 하고, 거꾸로 하면 사이트 전체가 403이다.
  - 비밀 교체가 값 하나라, SSM과 CloudFront를 바꾸는 사이에 잠깐 403이 난다.
  - 부하 테스트 발생기(VPC 10.x)도 헤더를 붙여야 한다.
  - Docker가 외부 요청까지 사용자 공간 프록시로 받는 구성으로 바뀌면 보호가 조용히 꺼진다(장애는 아니다). 그래서 접근 로그에 `ra=$realip_remote_addr`를 남겨 배포 뒤 확인한다.
- 검증(로컬, nginx 1.30.8-alpine): 헤더 없음·틀린 값·빈 값·`1:` 위조·XFF `127.0.0.1` 위조는 모두 403, 맞는 값은 200, 서버 안 `localhost` 요청도 200이었다. 비밀 헤더가 upstream으로 넘어가지 않는 것도 확인했다. 운영 확인 절차는 PROGRESS.md "다음 할 일" 5에 있다.

## 배포 실패 (2026-12-16)

- PR #99 첫 배포에서 nginx가 기동하자마자 죽어 재시작을 반복했고, deploy.sh의 reload가 실패해 직전 배포로 자동 롤백됐다. 사이트는 계속 떠 있었다.
- 원인: `nginx: [emerg] could not build map_hash, you should increase map_hash_bucket_size: 64`. 문자열 map 키 `"0:" + 64자 비밀`(66바이트)이 해시 버킷(ARM t4g 기본 64바이트)을 넘었다. 로컬 검증에 9자 비밀을 써서 못 잡았다.
- 고침: 비밀 줄을 정규식 키로 바꿨다. 정규식 키는 해시 테이블에 들어가지 않아 길이 제한이 없고, 대소문자도 구분한다(리뷰 Nit이던 대소문자 무시 문제도 같이 풀림). `map_hash_bucket_size 128`도 되지만 비밀 길이에 묶인 숫자가 생겨 고르지 않았다.
- 교훈: 비밀·키처럼 길이가 의미 있는 값은 운영과 같은 길이로 검증한다.
- 운영 확인(PR #100 배포 뒤): 외부 요청의 `ra=`는 모두 CloudFront 원본 대역(ip-ranges `CLOUDFRONT_ORIGIN_FACING`), 배포 헬스 체크는 `172.18.0.1`(Docker 브리지 게이트웨이). 서버 안 요청 예외 대역이 실제로 필요했다.

## 재검토 조건

- EC2를 사설 서브넷으로 옮기거나 ALB를 들이면 CloudFront VPC origin으로 바꾸고 이 헤더는 걷는다.
- 비밀 교체가 잦아지면 map에 옛 값·새 값을 둘 다 두어 끊김 없이 바꾼다.
- 운영 로그의 `ra=`가 외부 요청인데도 사설 대역으로 찍히면, 예외 대역을 좁히거나 헬스 체크에 헤더를 붙이는 쪽으로 바꾼다.
