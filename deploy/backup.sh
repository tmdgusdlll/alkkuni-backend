#!/usr/bin/env bash
# 운영 DB를 pg_dump(-Fc)로 떠서 S3 백업 버킷에 올린다. root crontab이 매일 KST 05:30에 부른다(증분 04:00·회수 04:30 뒤).
# 사용: bash /opt/alkkuni/deploy/backup.sh
# 버킷은 .env의 BACKUP_BUCKET(Parameter Store /alkkuni/prod/BACKUP_BUCKET). 보관 기간은 버킷 수명 주기(30일)가 정한다.
# 시점 복구는 안 된다(최대 하루치 손실, PLANNING.md "백업").
# 복원(2026-12-01 로컬 확인, 운영 덤프 훈련은 부하 테스트 날): S3에서 받기(관리자 권한, 서버 역할은 쓰기만) →
#   createdb <새 DB> → pg_restore -d <새 DB> --no-owner <덤프> → ANALYZE(통계는 덤프에 없다) → 테이블별 행 수 대조
set -euo pipefail

cd /opt/alkkuni
umask 077
compose() { docker compose -f compose.prod.yaml "$@"; }

# S3로 바로 흘려보내지 않고 파일로 받는다. 스트림이면 pg_dump가 중간에 실패해도 잘린 덤프가 올라간다.
start=$(date +%s)
TMP=$(mktemp /opt/alkkuni/backup.XXXXXX)

# 끝날 때 job_run에 'backup' 한 줄을 남긴다. api가 작업별 마지막 성공 시각 지표로 내고 Grafana가 "26시간째 성공 없음"을 잡는다
# (JobLastSuccessMetrics, 성공이 한 번도 없으면 0). 실패도 FAILED로 남기고, DB가 죽어 못 남기면 성공 기록이 안 늘어 같은 알림에 걸린다.
# 버킷 확인보다 먼저 trap을 걸어 설정 누락으로 끝나는 날도 FAILED가 남게 한다.
record() {
  local code=$? status=SUCCEEDED
  rm -f "$TMP"
  [ "$code" -eq 0 ] || status=FAILED
  compose exec -T db sh -c 'psql -q -v ON_ERROR_STOP=1 -U "$POSTGRES_USER" -d "$POSTGRES_DB"' <<SQL \
    || echo "job_run에 백업 기록($status)을 남기지 못했다" >&2
insert into job_run (job_name, status, started_at, finished_at) values ('backup', '$status', to_timestamp($start), now());
SQL
  exit "$code"
}
trap record EXIT

BUCKET=$(grep '^BACKUP_BUCKET=' .env | cut -d= -f2 | tr -d "'" || true)
[ -n "$BUCKET" ] || { echo ".env에 BACKUP_BUCKET이 없다" >&2; exit 1; }
KEY="daily/$(TZ=Asia/Seoul date +%F).dump"

# 계정·DB 이름은 db 컨테이너 환경변수로 읽는다(.env의 비밀번호를 스크립트로 꺼내지 않는다).
compose exec -T db sh -c 'pg_dump -U "$POSTGRES_USER" -d "$POSTGRES_DB" -Fc' > "$TMP"
# 덤프를 끝까지 SQL로 풀어 본다(버림). --list는 앞쪽 목차만 읽어 뒤쪽 데이터가 잘려도 통과한다.
compose exec -T db pg_restore -f /dev/null < "$TMP"
aws s3 cp --only-show-errors "$TMP" "s3://$BUCKET/$KEY"

echo "$(date -Is) 백업 완료 s3://$BUCKET/$KEY $(stat -c %s "$TMP")바이트 $(( $(date +%s) - start ))초"
