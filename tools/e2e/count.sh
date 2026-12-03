#!/bin/bash
# 현재 인원 표시: 방장이 공개 방을 열면 1, 접속자가 들어오면 2, 접속자가 나가면 다시 1 로 목록(GET /api/v1/rooms)에 보이는지.
# 사용: tools/e2e/count.sh <마크 버전>
source "$(dirname "$0")/lib.sh"
V=${1:-26.3}
kill_all; prep_server
trap 'kill_all; restore_server' EXIT
rm -f versions/$V/run-bg/config/instant-p2p/{banned-players,ops}.json
start_host $V $V -Dkfcudp.dev.public=true ${E2E_TMP:+-Djava.io.tmpdir=$E2E_TMP}
check "방이 열려 초대 코드가 나옴" test -n "$CODE"
if [ -n "$CODE" ]; then
  check "방장 혼자일 때 목록 인원 1" want 1 60
  start_guest $V $V -Dkfcudp.dev.auto=roomjoin:$CODE ${E2E_TMP:+-Djava.io.tmpdir=$E2E_TMP}
  for i in $(seq 1 100); do has "$HL" "KITE2459Player4.*joined the game" && break; sleep 3; done
  check "접속자가 들어오면 목록 인원 2" want 2 45
  kill_guest
  check "접속자가 나가면 목록 인원 1" want 1 90
fi
finish
