#!/bin/bash
# 테스트 중계 서버의 "공지했지만 목록에 없는 방" 로그(listtrace) 확인 — 제목에 외부 링크가 든 공개 방은 목록 조건(title)에 걸려야 하고,
# 서버가 그 이유를 한 줄로 적어야 한다. 정상 방은 그런 줄이 없어야 한다. 사용: tools/e2e/listtrace.sh [마크 버전=26.3]
source "$(dirname "$0")/lib.sh"
V=${1:-26.3}
kill_all; prep_server
trap 'kill_all; restore_server' EXIT
T0=$(date +%s)
start_host $V $V -Dkfcudp.dev.public=true "-Dkfcudp.dev.title=see+http://example.com/free"
check "방이 열려 초대 코드가 나옴" test -n "$CODE"
sleep 60   # 15초 유예 + 5초 주기 + 여유
MIN=$(( ($(date +%s) - T0) / 60 + 2 ))
LOG=$(srvlog $MIN "$CODE")
say "서버 로그($CODE):"; echo "$LOG" | cut -c1-300 | tee -a "$OUT"
check "목록에서 빠진 이유가 서버 로그에 남음(why=title)" bash -c "echo '$LOG' | grep -a 'announced but not listed' | grep -aq 'why=title\|why\":\"title\|why=\"title\"'"
check "방장이 등록돼 있다고 적힘" bash -c "echo '$LOG' | grep -aq 'hostRegistered=true'"
check "같은 이유는 되풀이하지 않음(1분 안에 1줄)" test "$(echo "$LOG" | grep -ac 'announced but not listed')" -le 1
finish
