#!/usr/bin/env bash
# 운영 DB를 pg_dump(-Fc)로 떠서 S3 백업 버킷에 올린다. root crontab이 매일 KST 05:30에 부른다(증분 04:00·회수 04:30 뒤).
# 사용: bash /opt/alkkuni/deploy/backup.sh
# 버킷은 .env의 BACKUP_BUCKET(Parameter Store /alkkuni/prod/BACKUP_BUCKET). 보관 기간은 버킷 수명 주기(30일)가 정한다.
# 시점 복구는 안 된다(최대 하루치 손실, PLANNING.md "백업"). 복원 절차는 docs/PROGRESS.md 작업 로그의 복구 훈련 기록을 본다.
set -euo pipefail

cd /opt/alkkuni
umask 077
compose() { docker compose -f compose.prod.yaml "$@"; }

BUCKET=$(grep '^BACKUP_BUCKET=' .env | cut -d= -f2 | tr -d "'" || true)
[ -n "$BUCKET" ] || { echo ".env에 BACKUP_BUCKET이 없다" >&2; exit 1; }
KEY="daily/$(TZ=Asia/Seoul date +%F).dump"

# S3로 바로 흘려보내지 않고 파일로 받는다. 스트림이면 pg_dump가 중간에 실패해도 잘린 덤프가 올라간다.
TMP=$(mktemp /opt/alkkuni/backup.XXXXXX)
trap 'rm -f "$TMP"' EXIT

start=$(date +%s)
# 계정·DB 이름은 db 컨테이너 환경변수로 읽는다(.env의 비밀번호를 스크립트로 꺼내지 않는다).
compose exec -T db sh -c 'pg_dump -U "$POSTGRES_USER" -d "$POSTGRES_DB" -Fc' > "$TMP"
# 목차를 읽을 수 있어야 복원할 수 있는 덤프다. 빈 파일·깨진 파일이면 여기서 멈춘다.
compose exec -T db pg_restore --list < "$TMP" > /dev/null
aws s3 cp --only-show-errors "$TMP" "s3://$BUCKET/$KEY"

echo "$(date -Is) 백업 완료 s3://$BUCKET/$KEY $(stat -c %s "$TMP")바이트 $(( $(date +%s) - start ))초"
