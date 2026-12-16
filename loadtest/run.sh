#!/usr/bin/env bash
# 부하 테스트 단계 실행(노션 "부하 테스트 계획" 하루 진행판, 2026-12-03). 부하 발생기 EC2에서 돌린다.
#   BASE_URL=http://<대상 사설 IP> ./run.sh load-api
#   ./run.sh load-page | stress [api|page] | batch <RPS> | crawler
# 결과는 out/<단계>.json(요약)·.log(화면 출력)·.html(웹 대시보드 그래프)에 남는다.
# 대상 Nginx는 limit_req를 뺀 설정이어야 한다(안 빼면 같은 IP라 429가 난다).
# 대상 Nginx는 원본 보호로 X-Origin-Verify 헤더가 없으면 403이다(사설 10.x는 예외 아님). 다시 잴 때 k6 요청에 헤더를 붙인다(PROGRESS 다음 할 일 5).
# 설정 파일은 파일 단위 바인드 마운트라 sed -i(새 파일로 바꿔치기) 뒤엔 nginx를 다시 만들어야 반영된다(--force-recreate nginx).
set -uo pipefail
cd "$(dirname "$0")"
mkdir -p out
: "${BASE_URL:?대상 주소를 BASE_URL로 넘긴다}"
K6=${K6:-k6}

# 단계 하나: run <이름> <RPS> <시간> [추가 -e 옵션...]. k6 종료 코드를 그대로 돌려준다(99 = 통과 기준 실패).
run() {
  local name=$1 rate=$2 dur=$3 script=$4; shift 4
  # SEARCH_POOL(page.js 검색 주소 범위)을 넘기고 결과 이름에 붙인다. 안 붙이면 기본·wide 결과가 같은 out 파일을 덮어쓴다
  if [ -n "${SEARCH_POOL:-}" ]; then name="$name-$SEARCH_POOL"; set -- -e SEARCH_POOL="$SEARCH_POOL" "$@"; fi
  echo "=== $name: ${rate} RPS × $dur ($(date '+%H:%M:%S'))"
  # 웹 대시보드: 실행 중엔 발생기 5665 포트(SSM 포트 포워딩으로 본다), 끝나면 그래프를 out/<단계>.html로 남긴다
  K6_WEB_DASHBOARD=true K6_WEB_DASHBOARD_EXPORT="out/$name.html" $K6 run -e BASE_URL="$BASE_URL" -e RATE="$rate" -e DURATION="$dur" "$@" \
    --summary-export "out/$name.json" "$script" 2>&1 | tee "out/$name.log"
  return "${PIPESTATUS[0]}"
}

case "${1:-}" in
  # ① 부하: 5·10 RPS 각 5분, 20 RPS 10분 3회. 기준 미달이어도 다음 단계는 그대로 돈다(기준선 측정이라).
  load-api|load-page)
    s=${1#load-}.js
    run "$1-5" 5 5m "$s"
    run "$1-10" 10 5m "$s"
    for i in 1 2 3; do run "$1-20-$i" 20 10m "$s"; done
    ;;
  # ② 스트레스: 20부터 5씩 3분. p95 1초 또는 오류율 1%를 넘으면 멈춘다. 마지막으로 통과한 RPS가 한계다.
  #   ./run.sh stress [api|page]. api는 Nginx → api(백엔드·DB 한계), page는 Nginx → web → api(사용자가 겪는 한계)다.
  #   web이 api·db와 같은 CPU 2개를 나눠 써서(load-page 20 RPS에서 web CPU 최대 92%) 두 한계가 다를 수 있어 둘 다 잰다.
  # 2배씩 올리면 20 다음이 40이라 한계가 그 사이 어디인지 모른다(2026-12-04 20 RPS p95: load-api 301ms·db CPU 98%, load-page 467ms).
  # 앞 단계에서 쌓인 대기 요청·메모리가 다음 단계를 오염시키므로(1차 load-page), 단계마다 대상 EC2 api·web 재시작을 기다린다.
  # api 시나리오도 web을 재시작한다. 두 시나리오의 단계 시작 상태를 같게 둬야 한계를 비교할 수 있다.
  # 단계는 STRESS_RATES로 바꿀 수 있다(예: STRESS_RATES="40 45 50").
  stress)
    kind=${2:-api}
    case "$kind" in api|page) ;; *) echo "stress 시나리오는 api 또는 page" >&2; exit 1 ;; esac
    # Enter를 기다리는 게 이 단계의 핵심이라, 입력이 터미널이 아니면(nohup·</dev/null) 재시작 없이 단계가 이어지므로 시작하지 않는다
    [ -t 0 ] || { echo "stress는 터미널에서 돌린다(단계마다 Enter를 기다린다). 끊김이 걱정되면 tmux 안에서 실행" >&2; exit 1; }
    passed=""
    # 99(기준 실패)만 한계로 본다. 그 밖의 코드(setup 실패·스크립트 오류·중단)는 한계가 아니라 실행 오류다.
    for r in ${STRESS_RATES:-20 25 30 35 40}; do
      echo "=== 대상 EC2에서 재시작 후 Enter: docker restart alkkuni-api-1 alkkuni-web-web-1"
      echo "    (curl $BASE_URL/api/categories 와 curl $BASE_URL/ 이 모두 200이면 준비 끝. 쿨다운 겸 1분쯤 두고 누른다)"
      read -r || { echo "입력이 끊겨 멈춤" >&2; exit 1; }
      run "stress-$kind-$r" "$r" 3m "$kind.js" -e P95=1000 -e MAX_ERROR=0.01; code=$?
      [ "$code" -eq 0 ] && { passed=$r; continue; }
      if [ "$code" -eq 99 ]; then echo "=== $r RPS에서 기준 실패로 멈춤. 한계는 ${passed:-첫 단계 미만(STRESS_RATES를 낮춰 다시 잰다)}"; else echo "=== $r RPS 실행 오류(종료 코드 $code). 한계로 기록하지 않는다" >&2; exit "$code"; fi
      exit 0
    done
    echo "=== 모든 단계 통과. 한계는 $passed RPS 이상이라 STRESS_RATES로 더 올려 다시 잰다"
    ;;
  # ③ 배치 동시 실행: ② api 한계의 절반을 15분. 시작 뒤 대상 EC2에서 배치를 돌린다. cpus 제한 전후로 두 번(이름에 붙일 값을 2번째 인자로).
  batch)
    rate=${2:?② 한계의 절반 RPS를 넘긴다}
    run "batch-$rate-${3:-nolimit}" "$rate" 15m api.js
    ;;
  # ⑤ 수집기: 1·2·5 RPS 각 15분, 10 RPS 30분, 20 RPS 15분(합계 43,200건이 id 한 바퀴(운영 46,735)를 넘지 않게 30분에서 줄임).
  crawler)
    offset=0
    for stage in 1:15 2:15 5:15 10:30 20:15; do
      r=${stage%:*} m=${stage#*:}
      run "crawler-$r" "$r" "${m}m" crawler.js -e OFFSET=$offset
      offset=$((offset + r * m * 60))
    done
    ;;
  *) sed -n '2,6p' "$0"; exit 1 ;;
esac
