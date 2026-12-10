#!/bin/bash
# 방 목록 → 방 칸 더블클릭 → 접속 전 확인 팝업들(정원 특권·방송 비허용·디스코드 전용)과 최종 입장을 실제 클라이언트 둘로 확인한다.
# 사용: tools/e2e/popups.sh [마크 버전=26.3]   (Fabric 개발 노드)
source "$(dirname "$0")/lib.sh"
V=${1:-26.3}
kill_all; prep_server; grant_perk
trap 'kill_all; restore_server' EXIT

run_case() { # 이름 방장설정json 방장-D인자 접속자설정json
  local name=$1; CASEN=$((${CASEN:-0}+1)); say "--- $name"
  kill_all; rm -f versions/$V/run-bg/config/instant-p2p/{banned-players,ops}.json
  host_settings $V "$2"
  start_host $V $V -Dkfcudp.dev.public=true $3
  [ -n "$CODE" ] || { check "$name: 방이 열림" false; return; }
  guest_settings $V "$4"; sleep 8
  start_guest $V $V -Dkfcudp.dev.auto=roomjoin:$CODE -Dkfcudp.dev.confirm=true
  for i in $(seq 1 100); do has "$HL" "KITE2459Player4.*joined the game" && break; has "$GL" "화면 DiscordLinkScreen" && break; sleep 3; done
  sleep 5
  mkdir -p /tmp/e2e-logs; cp "$HL" "/tmp/e2e-logs/popups-$CASEN-host.log"; cp "$GL" "/tmp/e2e-logs/popups-$CASEN-guest.log"
  say "접속자 화면 기록: $(grep -aE 'dev-auto\] 화면' $GL | sed -E 's/.*dev-auto\] 화면 //' | tr '\n' '|')"
}

# 1) 정원이 찬 방 + 접속자는 supporter + 방송 비허용 → 정원 팝업 → 방송 팝업 → 입장
run_case "정원 특권 + 방송 비허용" '{"lastSeenVersion":"'$MODVER'","allowBroadcast":false}' "-Dkfcudp.dev.max=1" '{"lastSeenVersion":"'$MODVER'"}'
check "정원 경고 팝업이 뜸" has "$GL" "SafetyWarningScreen heading=.*Notice"
check "방송 경고 팝업이 뜸" has "$GL" "SafetyWarningScreen heading=.*Note!"
check "정원 팝업이 방송 팝업보다 먼저" before "$GL" "heading=.*Notice" "heading=.*Note!"
check "확인한 뒤 방장 쪽에 입장함" has "$HL" "KITE2459Player4.*joined the game"
check "오류 없음" lacks "$GL" "NoClassDefFound|NullPointer|ClassCast|IllegalAccess|방 칸 누르기 실패"

# 2) 디스코드 전용 방 → 연동 화면이 뜨고 입장하지 않음
run_case "디스코드 전용" '{"lastSeenVersion":"'$MODVER'","discordOnly":true}' "" '{"lastSeenVersion":"'$MODVER'","broadcastJoinWarningDismissed":true,"capacityBypassWarningDismissed":true}'
check "디스코드 연동 화면이 뜸" has "$GL" "화면 DiscordLinkScreen"
check "방장 쪽에 입장하지 않음" lacks "$HL" "KITE2459Player4.*joined the game"
check "오류 없음" lacks "$GL" "NoClassDefFound|NullPointer|ClassCast|IllegalAccess|방 칸 누르기 실패"
finish
