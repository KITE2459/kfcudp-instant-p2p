#!/bin/bash
# Paper(1.21.11)+ViaVersion+ViaBackwards 서버의 공개 방에 낮은 버전·높은 버전 접속자가 방 목록 칸을 눌러 들어오는지(하위->상위, 상위->하위).
# 사용: tools/e2e/paper-via.sh  (PJAR=<플러그인 jar, 기본 versions/all 의 지금 버전>, PV=<Paper 버전>, GUESTS="<버전...>",
#       MCV=<p2p-server.json 의 mcVersion>, VFP=1 접속자에 ViaFabricPlus 를 넣고 대상 버전이 자기 버전인지 본다)
source "$(dirname "$0")/lib.sh"
V=${PV:-1.21.11}; B=/tmp/papervia; JV="C:/Program Files/Java/jdk-25.0.5.0.2/bin/java.exe"
PJAR=${PJAR:-versions/all/instant-p2p-$MODVER.jar}
eval "$(python - <<'PY'
import json,os
a=json.load(open(os.path.expandvars(r'%APPDATA%\PrismLauncher\accounts.json'),encoding='utf-8'))['accounts'][0]
print(f"export KFC_DEV_UUID={a['profile']['id']} KFC_DEV_TOKEN={a['ygg']['token']}; REALNAME={a['profile']['name']}")
PY
)"
killpaper() { powershell.exe -NoProfile -Command "Get-CimInstance Win32_Process -Filter \"Name='java.exe'\" | Where-Object { \$_.CommandLine -like '*kfcudp.e2e=paper-via*' } | ForEach-Object { Stop-Process -Id \$_.ProcessId -Force }" >/dev/null 2>&1; }
kill_guest_real() { powershell.exe -NoProfile -Command "Get-CimInstance Win32_Process -Filter \"Name='java.exe'\" | Where-Object { \$_.CommandLine -like '*KnotClient*' -and \$_.CommandLine -like '*kfc-udplib*' -and \$_.CommandLine -like '*$REALNAME*' } | ForEach-Object { Stop-Process -Id \$_.ProcessId -Force }" >/dev/null 2>&1; sleep 5; }
M=/tmp/viamods; mkdir -p $M
rmmods() { rm -f versions/*/run-guest/mods/e2e-*.jar; }
addvfp() { local u; u=$(python -c "import json,urllib.request,urllib.parse;q=urllib.parse.urlencode({'loaders':'[\"fabric\"]','game_versions':'[\"$1\"]'});print(json.load(urllib.request.urlopen(urllib.request.Request('https://api.modrinth.com/v2/project/viafabricplus/version?'+q,headers={'User-Agent':'dev-test'}),timeout=60))[0]['files'][0]['url'])" | tr -d '\r'); mkdir -p versions/$1/run-guest/mods; curl -sL -o versions/$1/run-guest/mods/e2e-viafabricplus.jar "$u"; say "  접속자 모드: ${u##*/}"; }
kill_all; killpaper; rmmods; prep_server
trap 'kill_all; killpaper; rmmods; restore_server' EXIT
rm -rf $B; mkdir -p $B/plugins/instant-p2p
dl() { curl -sL -o "$2" "$1"; }
PURL=$(python -c "import json,urllib.request;g=lambda u:json.load(urllib.request.urlopen(urllib.request.Request(u,headers={'User-Agent':'dev-test'}),timeout=60));print(g('https://fill.papermc.io/v3/projects/paper/versions/$V/builds/latest')['downloads']['server:default']['url'])")
dl "$PURL" $B/paper.jar
for p in viaversion viabackwards; do
  U=$(python -c "import json,urllib.request;g=lambda u:json.load(urllib.request.urlopen(urllib.request.Request(u,headers={'User-Agent':'dev-test'}),timeout=60));print([v for v in g('https://api.modrinth.com/v2/project/$p/version?loaders=%5B%22paper%22%5D') if v['version_type']=='release'][0]['files'][0]['url'])")
  dl "$U" $B/plugins/$p.jar; say "$p: ${U##*/}"
done
cp "$PJAR" $B/plugins/instant-p2p.jar; echo "eula=true" > $B/eula.txt
printf 'server-port=25590\nonline-mode=true\nwhite-list=false\ngamemode=creative\ndifficulty=peaceful\nview-distance=4\n' > $B/server.properties
echo '{"enabled":true,"inviteCode":"","target":"","publicRoom":true,"title":"paper-via","offlineName":"KITE2459Player1","mcVersion":"'"${MCV:-}"'"}' > $B/plugins/instant-p2p/p2p-server.json
(cd $B && "$JV" -Xmx1200M -Dkfcudp.e2e=paper-via -Dfile.encoding=UTF-8 -Dstdout.encoding=UTF-8 -Dkfcudp.signaling=$SIG -jar paper.jar --nogui > server.log 2>&1 < /dev/null &)
for i in $(seq 1 90); do grep -aq "초대 코드" $B/server.log 2>/dev/null && break; sleep 2; done
CODE=$(grep -aoE "[A-Z0-9]{10}" <(grep -a "초대 코드" $B/server.log) | head -1); say "Paper 초대 코드: ${CODE:-없음}"
check "Paper 가 방을 엶" test -n "$CODE"
if [ -n "$CODE" ]; then
  check "아무도 없을 때 목록 인원 0" want 0 60
  say "공지 버전: $(curl -s -m 8 "$URL" | grep -aoE "\"[^{}]*\"$CODE\"[^{}]*" | grep -aoE '"version":"[^"]*"' | head -1)"
  GUESTN=$REALNAME
  for G in ${GUESTS:-1.21.5 26.4}; do
    N0=$(grep -ac "$REALNAME joined the game" $B/server.log)
    case $G in 26.*) export JAVA_HOME="C:/Program Files/Java/jdk-25.0.5.0.2";; esac
    [ -n "${VFP:-}" ] && addvfp $G
    start_guest $G $G -Dkfcudp.dev.auto=roomjoin:$CODE ${GARGS:-}
    for i in $(seq 1 100); do [ "$(grep -ac "$REALNAME joined the game" $B/server.log)" -gt "$N0" ] && break; sleep 3; done
    check "$G 접속자가 방 칸을 눌러 $V 서버에 들어옴" test "$(grep -ac "$REALNAME joined the game" $B/server.log)" -gt "$N0"
    sleep 10
    [ -n "${VFP:-}" ] && check "$G ViaFabricPlus 대상이 접속자 자기 버전" has "$GL" "\[via\] 이번 접속의 대상 버전 $G\$"
    check "$G 접속자가 10초 뒤에도 남아 있음" want 1 15
    check "$G 접속자 쪽 연결 오류 없음" lacks "$GL" "Failed to connect|Disconnected from server|Connection refused|DecoderException"
    cp "$GL" $B/guest-$G.log 2>/dev/null
    kill_guest_real
    want 0 90
  done
fi
finish
