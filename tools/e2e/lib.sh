#!/bin/bash
# 개발 클라이언트 2개(방장·접속자)와 테스트 중계 서버(444)로 하는 시험들의 공용 함수. 각 시험 스크립트가 source 한다.
# 환경: SSH_KEY(기본 ~/.ssh/kite2459), SSH_HOST(기본 운영자 서버), SSH_PORT(60720). 테스트 서버만 건드린다(444).
# 결과는 check "이름" 조건… 으로 쌓고, finish 가 PASS/FAIL 표와 종료 코드(실패 수)를 낸다.
ROOT=$(cd "$(dirname "${BASH_SOURCE[0]}")/../.." && pwd)
cd "$ROOT" || exit 2
E2E_DIR="$ROOT/tools/e2e"
SIG=wss://kite-private-cloud.kro.kr:444
SSH="ssh -p ${SSH_PORT:-60720} -i ${SSH_KEY:-$HOME/.ssh/kite2459} -o BatchMode=yes ${SSH_HOST:-opc@kite-private-cloud.kro.kr}"
TESTDIR=/home/opc/instant-p2p-test
HOSTN=KITE2459Player1; GUESTN=KITE2459Player4
OUT=${OUT:-/tmp/e2e-$(basename "$0" .sh).out}; : > "$OUT"
PASS=0; FAIL=0; FAILED=()
say() { echo "$@" | tee -a "$OUT"; }

# check <이름> <명령…> — 명령이 0 으로 끝나면 통과
check() {
  local name=$1; shift
  if "$@" >/dev/null 2>&1; then PASS=$((PASS+1)); say "  PASS  $name"; else FAIL=$((FAIL+1)); FAILED+=("$name"); say "  FAIL  $name"; fi
}
# has <파일> <정규식> / lacks — grep 래퍼(바이너리 로그도 읽는다)
has() { grep -aqE "$2" "$1" 2>/dev/null; }
lacks() { ! grep -aqE "$2" "$1" 2>/dev/null; }
finish() { say "== $PASS 통과, $FAIL 실패 =="; [ $FAIL -gt 0 ] && say "실패: ${FAILED[*]}"; exit $FAIL; }

kill_all() {
  powershell.exe -NoProfile -Command "Get-CimInstance Win32_Process -Filter \"Name='java.exe'\" | Where-Object { \$_.CommandLine -like '*kfc-udplib*' -and (\$_.CommandLine -like '*devlaunch*' -or \$_.CommandLine -like '*KnotClient*') } | ForEach-Object { Stop-Process -Id \$_.ProcessId -Force }" >/dev/null 2>&1
  sleep 4
}
# 개발 닉네임 두 개를 테스트 서버의 오프라인 허용 목록에 잠깐 넣는다(끝나면 restore_server). 같은 시험이 겹쳐 돌면 안 된다.
prep_server() {
  local snap=snap-e2e; local extra=${1:-}
  $SSH "cd $TESTDIR && cp offline-hosts.json offline-hosts.json.$snap && sed -i 's/\]}/, \"$HOSTN\", \"$GUESTN\"$extra]}/' offline-hosts.json && sudo systemctl restart mc-signaling-test" && say "서버: 시험 닉네임 추가"
  sleep 3
}
restore_server() { revoke_perk; $SSH "cd $TESTDIR && cp offline-hosts.json.snap-e2e offline-hosts.json && sudo systemctl restart mc-signaling-test" && say "서버: 원래대로"; }
# 실행 폴더 준비: prep_dir <gradle 프로젝트 폴더 이름> <run-bg|run-guest> <세계 버전>
prep_dir() {
  local d=versions/$1/$2; mkdir -p "$d/saves"
  [ -f "$d/options.txt" ] || cp versions/26.3/run-bg/options.txt "$d/"
  local w=server/local/dev-world/$3; [ -d "$w/FlatTest" ] || w=server/local/dev-world/1.21.5 # 이 버전용 세계가 없으면 1.21.5 것(마크가 업그레이드 경고를 띄울 수 있다)
  [ -d "$d/saves/FlatTest" ] || cp -r "$w/FlatTest" "$d/saves/"
  rm -f "$d/logs/latest.log"
}
# 방장 시작: start_host <프로젝트> <버전> <추가 -D 인자…> — 초대 코드를 CODE 에, 로그 경로를 HL 에 둔다. 월드 경고 화면이 뜨면 키를 눌러 넘긴다.
start_host() {
  local p=$1 v=$2; shift 2
  prep_dir "$p" run-bg "$v"
  write_settings "versions/$p/run-bg/config/instant-p2p" "${HOST_SET:-$DEFAULT_SET}"; HOST_SET=
  HL=versions/$p/run-bg/logs/latest.log
  (./gradlew ":$p:runClient" -PdevName=$HOSTN -Psignaling=$SIG -PrunDir=run-bg -PquickPlay=FlatTest "-PvmArgs=-Xmx1200M -Dkfcudp.dev.auto=host $* -XX:-UseBASE64Intrinsics" > /tmp/e2e-host.log 2>&1 &)
  for i in $(seq 1 150); do
    has "$HL" "dev-auto\] invite=[A-Z0-9]{10}" && break
    if [ $i -ge 18 ] && [ $((i % 6)) -eq 0 ] && lacks "$HL" "Preparing spawn|Time elapsed"; then powershell.exe -NoProfile -File "$(cygpath -w "$E2E_DIR/click-world-warning.ps1")" >/dev/null 2>&1; fi
    sleep 2
  done
  CODE=$(grep -aoE "invite=[A-Z0-9]{10}" "$HL" 2>/dev/null | head -1 | sed 's/.*=//')
  say "방장 초대 코드: ${CODE:-없음}"
}
# 접속자 시작: start_guest <프로젝트> <버전> <-D 인자…> — 로그 경로를 GL 에
start_guest() {
  local p=$1 v=$2; shift 2
  prep_dir "$p" run-guest "$v"
  write_settings "versions/$p/run-guest/config/instant-p2p" "${GUEST_SET:-$DEFAULT_SET}"; GUEST_SET=
  GL=versions/$p/run-guest/logs/latest.log
  (./gradlew ":$p:runClient" -PdevName=$GUESTN -Psignaling=$SIG -PrunDir=run-guest "-PvmArgs=-Xmx1200M $* -XX:-UseBASE64Intrinsics" > /tmp/e2e-guest.log 2>&1 &)
}
# 창 그림: shot <저장 경로(윈도우 형식)> — 접속자 창
shot() { powershell.exe -NoProfile -File "$(cygpath -w "$E2E_DIR/shot.ps1")" -Out "$1" -Name $GUESTN >/dev/null 2>&1; }
# 접속자 설정 파일을 쓴다: guest_settings <프로젝트> '<json>'
# 설정은 start_host/start_guest 가 쓴다 — 안 정하면 기본값으로 덮어써서 앞선 시험의 설정(discordOnly 등)이 새지 않게 한다.
MODVER=$(sed -n 's/^mod\.version *= *"\(.*\)".*/\1/p' "$ROOT/stonecutter.properties.toml") # lastSeenVersion 을 지금 버전으로 두어야 "달라진 점" 화면이 시험을 가로막지 않는다
DEFAULT_SET='{"lastSeenVersion":"'$MODVER'","broadcastJoinWarningDismissed":true,"capacityBypassWarningDismissed":true}'
guest_settings() { GUEST_SET=$2; }
host_settings() { HOST_SET=$2; }
write_settings() { mkdir -p "$1"; rm -f "$1/room.json"; echo "$2" > "$1/settings.json"; } # room.json 은 settings.json 에서 다시 옮겨진다
# 서버 로그에서 이 시험 중 찍힌 줄: srvlog <몇 분 전부터> <정규식>
srvlog() { $SSH "sudo journalctl -u mc-signaling-test --since '$1 min ago' --no-pager 2>/dev/null | grep -aE '$2'"; }
# 테스트 서버 roles.json 의 supporter 에 접속자 닉네임의 오프라인 UUID 를 잠깐 넣는다(정원 특권 시험). restore_server 가 같이 되돌린다.
GUEST_UUID=f1b6cefc-7fab-350b-9fe9-80a611f20a57   # OfflinePlayer:KITE2459Player4
grant_perk() { $SSH "cd $TESTDIR && cp roles.json roles.json.snap-e2e && sed -i 's/\"supporter\": \[/\"supporter\": [\"$GUEST_UUID\",/' roles.json" && say "서버: 접속자에게 supporter 부여"; }
revoke_perk() { $SSH "cd $TESTDIR && [ -f roles.json.snap-e2e ] && cp roles.json.snap-e2e roles.json"; }
# before <파일> <정규식1> <정규식2> — 둘 다 있고 1 이 2 보다 먼저 나온다
before() { local a b; a=$(grep -anE "$2" "$1" | head -1 | cut -d: -f1); b=$(grep -anE "$3" "$1" | head -1 | cut -d: -f1); [ -n "$a" ] && [ -n "$b" ] && [ "$a" -lt "$b" ]; }
# 공개 방 목록 인원: cur 는 방(CODE)의 현재 인원, want <n> <초> 는 그 값이 될 때까지 기다림, kill_guest 는 접속자 클라이언트만 끈다
COMPAT=$(echo "$MODVER" | awk -F. '{print $1"."$2}'); TAG=$(printf %s "$COMPAT" | sha256sum | cut -c1-16)
URL="https://kite-private-cloud.kro.kr:444/api/v1/rooms?v=$TAG"
cur() { curl -s -m 8 "$URL" | grep -aoE "\"[^{}]*\"$CODE\"[^{}]*" | grep -aoE '"current":[0-9]+' | head -1 | cut -d: -f2; }
want() { local n=$1 i; for i in $(seq 1 $(( $2 / 3 ))); do [ "$(cur)" = "$n" ] && return 0; sleep 3; done; return 1; }
kill_guest() { powershell.exe -NoProfile -Command "Get-CimInstance Win32_Process -Filter \"Name='java.exe'\" | Where-Object { \$_.CommandLine -like '*KnotClient*' -and \$_.CommandLine -like '*kfc-udplib*' -and \$_.CommandLine -like '*KITE2459Player4*' } | ForEach-Object { Stop-Process -Id \$_.ProcessId -Force }" >/dev/null 2>&1; }
