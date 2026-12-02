#!/bin/bash
# 한 버전의 기본 흐름: 방장이 공개 방을 열고 → 접속자가 방 목록에서 그 방 칸을 눌러 → 들어와서 채팅·명령이 방장 기록에 남는지.
# 사용: tools/e2e/join.sh <마크 버전> (Fabric 개발 노드)
source "$(dirname "$0")/lib.sh"
V=${1:-26.3}
kill_all; prep_server
trap 'kill_all; restore_server' EXIT
rm -f versions/$V/run-bg/config/instant-p2p/{banned-players,ops}.json
start_host $V $V -Dkfcudp.dev.public=true
check "방이 열려 초대 코드가 나옴" test -n "$CODE"
if [ -n "$CODE" ]; then
  sleep 8
  start_guest $V $V -Dkfcudp.dev.auto=roomjoin:$CODE -Dkfcudp.dev.say=hello+from+guest
  for i in $(seq 1 100); do has "$HL" "KITE2459Player4.*joined the game" && break; sleep 3; done
  sleep 8
  mkdir -p /tmp/e2e-logs; cp "$HL" "/tmp/e2e-logs/join-$V-host.log"; cp "$GL" "/tmp/e2e-logs/join-$V-guest.log"
  check "방 목록에 방이 떠서 칸을 누름" has "$GL" "방 칸을 눌렀다"
  check "방장 쪽에 접속자가 들어옴" has "$HL" "KITE2459Player4.*joined the game"
  check "직접(Direct) 연결 표시" has "$HL" "KITE2459Player4.*\(Direct\)"
  if has "$GL" "Chat disabled due to missing profile public key"; then say "  SKIP  채팅 도착(개발 계정에 채팅 서명 키가 없어 보낼 수 없음)"
else check "접속자 채팅이 방장에 도착" has "$HL" "hello from guest"; fi
  check "접속자 쪽 오류 없음" lacks "$GL" "NoClassDefFound|NullPointer|ClassCast|AbstractMethod|IllegalAccess|InvalidInjection|방 칸 누르기 실패"
  check "방장 쪽 오류 없음" lacks "$HL" "NoClassDefFound|NullPointer|ClassCast|AbstractMethod|IllegalAccess|InvalidInjection"
fi
finish
