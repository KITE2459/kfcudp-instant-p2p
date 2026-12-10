#!/bin/bash
# Paper 단독 서버(온라인 모드)가 공개 방을 열었을 때 목록 인원: 0 → 접속자 들어오면 1 → 나가면 0.
# 공개 목록은 서명 채팅을 강제하는(온라인 모드) 서버만 받으므로 접속자는 정품 계정이어야 한다 — Prism 의 첫 계정 세션을 환경변수로만 넘긴다(출력·로그에 안 남김).
# 사용: tools/e2e/paper-count.sh (플러그인 jar 는 :paper:jar 결과, 또는 PJAR=<경로>)
source "$(dirname "$0")/lib.sh"
V=1.21.11; B=/tmp/papercount; JV="C:/Program Files/Java/jdk-25.0.5.0.2/bin/java.exe"
PJAR=${PJAR:-src/paper/build/libs/instant-p2p-paper.jar}
eval "$(python - <<'PY'
import json,os
a=json.load(open(os.path.expandvars(r'%APPDATA%\PrismLauncher\accounts.json'),encoding='utf-8'))['accounts'][0]
print(f"export KFC_DEV_UUID={a['profile']['id']} KFC_DEV_TOKEN={a['ygg']['token']}; REALNAME={a['profile']['name']}")
PY
)"
killpaper() { powershell.exe -NoProfile -Command "Get-CimInstance Win32_Process -Filter \"Name='java.exe'\" | Where-Object { \$_.CommandLine -like '*kfcudp.e2e=paper-count*' } | ForEach-Object { Stop-Process -Id \$_.ProcessId -Force }" >/dev/null 2>&1; }
kill_all; killpaper; prep_server
trap 'kill_all; killpaper; restore_server' EXIT
rm -rf $B; mkdir -p $B/plugins/instant-p2p
PURL=$(python -c "import json,urllib.request;g=lambda u:json.load(urllib.request.urlopen(urllib.request.Request(u,headers={'User-Agent':'dev-test'}),timeout=60));print(g('https://fill.papermc.io/v3/projects/paper/versions/1.21.11/builds/latest')['downloads']['server:default']['url'])")
curl -sL -o $B/paper.jar "$PURL"; cp "$PJAR" $B/plugins/instant-p2p.jar; echo "eula=true" > $B/eula.txt
printf 'server-port=25590\nonline-mode=true\nwhite-list=false\ngamemode=creative\ndifficulty=peaceful\nview-distance=4\n' > $B/server.properties
echo '{"enabled":true,"inviteCode":"","target":"","publicRoom":true,"title":"paper-count","offlineName":"KITE2459Player1"}' > $B/plugins/instant-p2p/p2p-server.json
(cd $B && "$JV" -Xmx1200M -Dkfcudp.e2e=paper-count -Dfile.encoding=UTF-8 -Dstdout.encoding=UTF-8 -Dkfcudp.signaling=$SIG -jar paper.jar --nogui > server.log 2>&1 < /dev/null &)
for i in $(seq 1 90); do grep -aq "초대 코드" $B/server.log 2>/dev/null && break; sleep 2; done
CODE=$(grep -aoE "[A-Z0-9]{10}" <(grep -a "초대 코드" $B/server.log) | head -1); say "Paper 초대 코드: ${CODE:-없음}"
check "Paper 가 방을 엶" test -n "$CODE"
if [ -n "$CODE" ]; then
  check "아무도 없을 때 목록 인원 0" want 0 60
  GUESTN=$REALNAME
  start_guest $V $V -Dkfcudp.dev.auto=join:$CODE ${E2E_TMP:+-Djava.io.tmpdir=$E2E_TMP}
  for i in $(seq 1 100); do grep -aq "$REALNAME joined the game" $B/server.log && break; sleep 3; done
  check "접속자가 들어오면 목록 인원 1" want 1 45
  kill_guest_named() { powershell.exe -NoProfile -Command "Get-CimInstance Win32_Process -Filter \"Name='java.exe'\" | Where-Object { \$_.CommandLine -like '*KnotClient*' -and \$_.CommandLine -like '*kfc-udplib*' -and \$_.CommandLine -like '*$REALNAME*' -and \$_.CommandLine -notlike '*KITE2459Player*' } | ForEach-Object { Stop-Process -Id \$_.ProcessId -Force }" >/dev/null 2>&1; }
  kill_guest_named
  check "접속자가 나가면 목록 인원 0" want 0 90
fi
finish
