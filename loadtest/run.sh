#!/usr/bin/env bash
# 부하 테스트 단계 실행(노션 "부하 테스트 계획" 하루 진행판, 2026-12-03). 부하 발생기 EC2에서 돌린다.
#   BASE_URL=http://<대상 사설 IP> ./run.sh load-api
#   ./run.sh load-page | stress | batch <RPS> | crawler
# 결과는 out/<단계>.json(요약)·.log(화면 출력)·.html(웹 대시보드 그래프)에 남는다.
# 대상 Nginx는 limit_req를 뺀 설정이어야 한다(안 빼면 같은 IP라 429가 난다).
set -uo pipefail
cd "$(dirname "$0")"
mkdir -p out
: "${BASE_URL:?대상 주소를 BASE_URL로 넘긴다}"
K6=${K6:-k6}

# 단계 하나: run <이름> <RPS> <시간> [추가 -e 옵션...]. k6 종료 코드를 그대로 돌려준다(99 = 통과 기준 실패).
run() {
  local name=$1 rate=$2 dur=$3 script=$4; shift 4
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
  # ② 스트레스: 3분마다 2배. p95 1초 또는 오류율 1%를 넘으면 멈춘다. 마지막으로 통과한 RPS가 한계다.
  stress)
    for r in 20 40 80 160 320; do
      run "stress-$r" "$r" 3m api.js -e P95=1000 -e MAX_ERROR=0.01 || { echo "=== $r RPS에서 멈춤"; break; }
    done
    ;;
  # ③ 배치 동시 실행: ② 한계의 절반을 15분. 시작 뒤 대상 EC2에서 배치를 돌린다. cpus 제한 전후로 두 번(이름에 붙일 값을 2번째 인자로).
  batch)
    rate=${2:?② 한계의 절반 RPS를 넘긴다}
    run "batch-$rate-${3:-nolimit}" "$rate" 15m api.js
    ;;
  # ⑤ 수집기: 1·2·5 RPS 각 15분, 10 RPS 30분, 20 RPS 15분(합계 43,200건이 id 한 바퀴 46,255를 넘지 않게 30분에서 줄임).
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
