#!/bin/bash
# Fabric 전용 서버(온라인 모드, 통합 jar)가 공개 방을 열었을 때 목록 인원: 0 → 접속자 들어오면 1 → 나가면 0. 접속자는 정품 계정(paper-count.sh 와 같은 이유).
# 사용: UJAR=<통합 jar> tools/e2e/fabric-count.sh   (기본 versions/dev 의 최신 -dev jar)
source "$(dirname "$0")/lib.sh"
V=1.21.11; B=/tmp/fabriccount; JV="C:/Program Files/Java/jdk-25.0.5.0.2/bin/java.exe"
UJAR=${UJAR:-$(ls versions/dev/instant-p2p-*-dev.jar | sort -V | tail -1)}
eval "$(python - <<'PY'
import json,os
a=json.load(open(os.path.expandvars(r'%APPDATA%\PrismLauncher\accounts.json'),encoding='utf-8'))['accounts'][0]
print(f"export KFC_DEV_UUID={a['profile']['id']} KFC_DEV_TOKEN={a['ygg']['token']}; REALNAME={a['profile']['name']}")
PY
)"
killsrv() { powershell.exe -NoProfile -Command "Get-CimInstance Win32_Process -Filter \"Name='java.exe'\" | Where-Object { \$_.CommandLine -like '*kfcudp.e2e=fabric-count*' } | ForEach-Object { Stop-Process -Id \$_.ProcessId -Force }" >/dev/null 2>&1; }
kill_all; killsrv; prep_server
trap 'kill_all; killsrv; restore_server' EXIT
rm -rf $B; mkdir -p $B/mods $B/config/instant-p2p
URLS=$(python - <<'PY'
import json,urllib.request
g=lambda u:json.load(urllib.request.urlopen(urllib.request.Request(u,headers={'User-Agent':'dev-test'}),timeout=60))
l=g('https://meta.fabricmc.net/v2/versions/loader/1.21.11')[0]['loader']['version']
i=g('https://meta.fabricmc.net/v2/versions/installer')[0]['version']
print(f'https://meta.fabricmc.net/v2/versions/loader/1.21.11/{l}/{i}/server/jar')
print(g('https://api.modrinth.com/v2/project/fabric-api/version?game_versions=%5B%221.21.11%22%5D&loaders=%5B%22fabric%22%5D')[0]['files'][0]['url'])
PY
)
curl -sL -o $B/server.jar "$(echo "$URLS" | sed -n 1p)"; curl -sL -o $B/mods/fabric-api.jar "$(echo "$URLS" | sed -n 2p)"; cp "$UJAR" $B/mods/instant-p2p.jar; echo "eula=true" > $B/eula.txt
printf 'server-port=25591\nonline-mode=true\nwhite-list=false\ngamemode=creative\ndifficulty=peaceful\nview-distance=4\n' > $B/server.properties
echo '{"enabled":true,"inviteCode":"","target":"","publicRoom":true,"title":"fabric-count","offlineName":"KITE2459Player1"}' > $B/config/instant-p2p/p2p-server.json
(cd $B && "$JV" -Xmx1500M -Dkfcudp.e2e=fabric-count -Dfile.encoding=UTF-8 -Dstdout.encoding=UTF-8 -Dkfcudp.signaling=$SIG -jar server.jar nogui > server.log 2>&1 < /dev/null &)
for i in $(seq 1 120); do grep -aq "초대 코드" $B/server.log 2>/dev/null && break; sleep 2; done
CODE=$(grep -aoE "[A-Z0-9]{10}" <(grep -a "초대 코드" $B/server.log) | head -1); say "Fabric 서버 초대 코드: ${CODE:-없음}"
check "Fabric 서버가 방을 엶" test -n "$CODE"
if [ -n "$CODE" ]; then
  check "아무도 없을 때 목록 인원 0" want 0 60
  GUESTN=$REALNAME
  start_guest $V $V -Dkfcudp.dev.auto=join:$CODE ${E2E_TMP:+-Djava.io.tmpdir=$E2E_TMP}
  for i in $(seq 1 100); do grep -aq "$REALNAME joined the game" $B/server.log && break; sleep 3; done
  check "접속자가 들어오면 목록 인원 1" want 1 45
  powershell.exe -NoProfile -Command "Get-CimInstance Win32_Process -Filter \"Name='java.exe'\" | Where-Object { \$_.CommandLine -like '*KnotClient*' -and \$_.CommandLine -like '*kfc-udplib*' -and \$_.CommandLine -like '*$REALNAME*' -and \$_.CommandLine -notlike '*KITE2459Player*' } | ForEach-Object { Stop-Process -Id \$_.ProcessId -Force }" >/dev/null 2>&1
  check "접속자가 나가면 목록 인원 0" want 0 90
fi
finish
