#!/bin/bash
# 서버 재시작 뒤 공개 방이 알아서 다시 목록에 오르는지: 방장이 공개 방을 열고 → 목록(GET /api/v1/rooms)에 뜬 것을 확인 → 테스트 서버를 재시작 → 클라이언트가 아무것도 안 해도 제한 시간 안에 다시 뜨는지.
# 서버가 거절된 공지를 기억해 두었다가 방장 등록 뒤 스스로 올리는 길(reconcile.go)과 클라이언트 재전송 모두 이 시험을 통과시킨다 — 서버 로그에 어느 길이었는지 남긴다.
# 사용: tools/e2e/relist.sh <마크 버전>
source "$(dirname "$0")/lib.sh"
V=${1:-26.3}; LIMIT=${LIMIT:-60}
COMPAT=$(echo "$MODVER" | awk -F. '{print $1"."$2}'); TAG=$(printf %s "$COMPAT" | sha256sum | cut -c1-16)
URL="https://kite-private-cloud.kro.kr:444/api/v1/rooms?v=$TAG"
listed() { curl -s -m 8 "$URL" | grep -aq "\"$CODE\""; }
wait_listed() { local i; for i in $(seq 1 $(( $1 / 2 ))); do listed && return 0; sleep 2; done; return 1; }
kill_all; prep_server
trap 'kill_all; restore_server' EXIT
rm -f versions/$V/run-bg/config/instant-p2p/{banned-players,ops}.json
start_host $V $V -Dkfcudp.dev.public=true
check "방이 열려 초대 코드가 나옴" test -n "$CODE"
if [ -n "$CODE" ]; then
  check "공개 방이 목록에 뜸(재시작 전)" wait_listed 60
  T0=$(date +%s)
  $SSH "sudo systemctl restart mc-signaling-test" && say "서버 재시작"
  sleep 3
  if wait_listed $LIMIT; then say "  다시 뜬 시간: $(( $(date +%s) - T0 ))초(재시작 명령부터)"; PASS=$((PASS+1)); say "  PASS  재시작 뒤 ${LIMIT}초 안에 다시 목록에 뜸"
  else FAIL=$((FAIL+1)); FAILED+=("재시작 뒤 다시 목록에 뜸"); say "  FAIL  재시작 뒤 ${LIMIT}초 안에 다시 목록에 뜸"; fi
  check "방이 계속 목록에 있음(10초 뒤에도)" bash -c "sleep 10; curl -s -m 8 '$URL' | grep -aq '\"$CODE\"'"
  say "서버 로그(방 목록 관련):"; srvlog 4 "Public room (update rejected|re-listed|announced but not listed|listed)|$CODE" | sed -E 's/^.*mc-signaling-test\[[0-9]+\]: //' | cut -c1-200 | tee -a "$OUT"
  mkdir -p /tmp/e2e-logs; cp "$HL" "/tmp/e2e-logs/relist-$V-host.log"
  check "방장 쪽 오류 없음" lacks "$HL" "NoClassDefFound|NullPointer|ClassCast|AbstractMethod|IllegalAccess|InvalidInjection"
fi
finish
