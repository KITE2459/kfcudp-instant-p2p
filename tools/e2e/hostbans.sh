#!/bin/bash
# 방장이 누구를 밴했는지 운영 도구에 뜨는지: 방장의 밴 목록에 접속자(서버가 아는 계정)와 서버가 모르는 계정을 넣고 공개 방을 연다
#   → 테스트 서버의 p2p-lookup-test bans 가 (1) 방장이 밴한 사람 (2) 접속자 쪽에서 "이 사람을 밴한 방장" 을 보여 주는지.
# 사용: tools/e2e/hostbans.sh [마크 버전]   (테스트 서버 444 만 쓴다)
source "$(dirname "$0")/lib.sh"
V=${1:-1.21.5}
kill_all; prep_server
D=versions/$V/run-bg/config/instant-p2p
trap 'kill_all; rm -f "$D/banned-players.json"; restore_server' EXIT
mkdir -p "$D"
cat > "$D/banned-players.json" <<J
[{"uuid":"$GUEST_UUID","name":"$GUESTN","created":"2026-12-20 00:00:00 +0900","source":"instant-p2p","expires":"forever","reason":"e2e"},
 {"uuid":"00000000-0000-4000-8000-0000000000aa","name":"nobody","created":"2026-12-20 00:00:00 +0900","source":"instant-p2p","expires":"forever","reason":"e2e"}]
J
start_host $V $V -Dkfcudp.dev.public=true
check "방이 열려 초대 코드가 나옴" test -n "$CODE"
if [ -n "$CODE" ]; then
  sleep 25
  B=$($SSH "p2p-lookup-test bans $HOSTN" 2>&1)
  say "$B" | head -12
  check "방장이 밴한 사람에 접속자 닉네임이 뜸" grep -q "$GUESTN" <<<"$B"
  check "밴 목록에 있음으로 표시" grep -q "지금도 밴 목록에 있음" <<<"$B"
  check "서버가 모르는 계정 1명은 개수로만 나옴" grep -q "서버가 모르는 계정 1명" <<<"$B"
  G=$($SSH "p2p-lookup-test bans $GUESTN" 2>&1)
  check "접속자 쪽에 이 사람을 밴한 방장이 뜸" grep -q "$HOSTN" <<<"$G"
  check "전체 목록에도 뜸" grep -q "$HOSTN" <<<"$($SSH 'p2p-lookup-test bans' 2>&1)"
  check "출력에 IP 가 없음" bash -c "! grep -qE '[0-9]{1,3}(\.[0-9]{1,3}){3}' <<<\"\$0\"" "$B$G"
fi
finish
