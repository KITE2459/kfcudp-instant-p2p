#!/bin/bash
# Velocity(온라인 모드, 공개 방) + Paper 백엔드 2대: 목록 인원 0 → 접속자가 백엔드 lobby 에 붙으면 1 → /server second 로 옮겨도 1(합계) → 나가면 0.
# 접속자는 정품 계정(paper-count.sh 와 같은 이유). 사용: tools/e2e/velocity-count.sh [Velocity 버전=3.5.1]
source "$(dirname "$0")/lib.sh"
SP=tools/e2e; V=1.21.11; VEL=${1:-3.5.1}; B=/tmp/velcount-b1; B2=/tmp/velcount-b2; D=/tmp/velcount-proxy
JV="C:/Program Files/Java/jdk-25.0.5.0.2/bin/java.exe"
PJAR=${PJAR:-src/paper/build/libs/instant-p2p-paper.jar}; VJAR=${VJAR:-src/velocity/build/libs/instant-p2p-velocity.jar}
eval "$(python - <<'PY'
import json,os
a=json.load(open(os.path.expandvars(r'%APPDATA%\PrismLauncher\accounts.json'),encoding='utf-8'))['accounts'][0]
print(f"export KFC_DEV_UUID={a['profile']['id']} KFC_DEV_TOKEN={a['ygg']['token']}; REALNAME={a['profile']['name']}")
PY
)"
killsrv() { local pat=${1:-velcount}; powershell.exe -NoProfile -Command "Get-CimInstance Win32_Process -Filter \"Name='java.exe'\" | Where-Object { \$_.CommandLine -like '*kfcudp.e2e=$pat*' } | ForEach-Object { Stop-Process -Id \$_.ProcessId -Force }; Get-CimInstance Win32_Process -Filter \"Name='tail.exe'\" | Where-Object { \$_.CommandLine -like '*velcount-in.txt*' } | ForEach-Object { Stop-Process -Id \$_.ProcessId -Force }" >/dev/null 2>&1; }
kill_all; killsrv; prep_server
trap 'kill_all; killsrv; restore_server' EXIT
rm -rf $B $B2 $D; mkdir -p $B/plugins $D/plugins/instant-p2p
J() { "$JV" -Xmx1000M -Dkfcudp.e2e=$MARK -Dfile.encoding=UTF-8 -Dstdout.encoding=UTF-8 "$@"; }
PURL=$(python -c "import json,urllib.request;g=lambda u:json.load(urllib.request.urlopen(urllib.request.Request(u,headers={'User-Agent':'dev-test'}),timeout=60));print(g('https://fill.papermc.io/v3/projects/paper/versions/1.21.11/builds/latest')['downloads']['server:default']['url'])")
curl -sL -o $B/paper.jar "$PURL"; echo "eula=true" > $B/eula.txt
printf 'server-port=25592\nonline-mode=false\nwhite-list=false\ngamemode=creative\ndifficulty=peaceful\nview-distance=4\n' > $B/server.properties
MARK=velcount-p; (cd $B && J -jar paper.jar --nogui > gen.log 2>&1 < /dev/null &)
for i in $(seq 1 90); do grep -aq "Done (" $B/gen.log 2>/dev/null && break; sleep 2; done
killsrv velcount-p; sleep 3
python "$SP/fix_paper_global.py" "$(cygpath -w $B/config/paper-global.yml)" >/dev/null
cp -r $B $B2; sed -i 's/server-port=25592/server-port=25593/' $B2/server.properties
MARK=velcount-p; (cd $B && J -jar paper.jar --nogui > server.log 2>&1 < /dev/null &); (cd $B2 && J -jar paper.jar --nogui > server.log 2>&1 < /dev/null &)
VURL=$(python -c "import json,urllib.request;g=lambda u:json.load(urllib.request.urlopen(urllib.request.Request(u,headers={'User-Agent':'dev-test'})));print(g('https://fill.papermc.io/v3/projects/velocity/versions/$VEL/builds/latest')['downloads']['server:default']['url'])")
curl -sL -o $D/velocity.jar "$VURL"; cp "$VJAR" $D/plugins/
MARK=velcount-v; (cd $D && J -jar velocity.jar > gen.log 2>&1 < /dev/null &)
for i in $(seq 1 60); do [ -f $D/velocity.toml ] && break; sleep 2; done; sleep 8; killsrv velcount-v; sleep 2
python - "$(cygpath -w $D/velocity.toml)" <<'PY'
import re,sys
p=sys.argv[1]; s=open(p,encoding='utf-8').read()
s=re.sub(r'(?m)^bind\s*=.*$','bind = "0.0.0.0:25579"',s)
s=re.sub(r'(?m)^online-mode\s*=.*$','online-mode = true',s)
s=re.sub(r'(?m)^player-info-forwarding-mode\s*=.*$','player-info-forwarding-mode = "modern"',s)
s=re.sub(r'(?ms)^\[servers\].*?(?=^\[)','[servers]\nlobby = "127.0.0.1:25592"\nsecond = "127.0.0.1:25593"\ntry = ["lobby"]\n\n',s,count=1)
s=re.sub(r'(?ms)^\[forced-hosts\].*?(?=^\[)','[forced-hosts]\n\n',s,count=1)
open(p,'w',encoding='utf-8').write(s)
PY
printf "testsecret" > $D/forwarding.secret
echo '{"enabled":true,"inviteCode":"","target":"","publicRoom":true,"title":"velocity-count","offlineName":"KITE2459Player1","relayOnly":false,"maxPlayers":0}' > $D/plugins/instant-p2p/p2p-server.json
for i in $(seq 1 60); do grep -aq "Done (" $B/server.log 2>/dev/null && grep -aq "Done (" $B2/server.log 2>/dev/null && break; sleep 2; done
: > $D/velcount-in.txt
MARK=velcount-v; (cd $D && tail -n +1 -f velcount-in.txt | J -Dkfcudp.signaling=$SIG -jar velocity.jar > velocity.log 2>&1 &)
for i in $(seq 1 90); do grep -aq "초대 코드" $D/velocity.log 2>/dev/null && break; sleep 2; done
CODE=$(grep -aoE "[A-Z0-9]{10}" <(grep -a "초대 코드" $D/velocity.log) | head -1); say "Velocity 초대 코드: ${CODE:-없음}"
check "Velocity 가 방을 엶" test -n "$CODE"
if [ -n "$CODE" ]; then
  check "아무도 없을 때 목록 인원 0" want 0 60
  GUESTN=$REALNAME
  start_guest $V $V -Dkfcudp.dev.auto=join:$CODE ${E2E_TMP:+-Djava.io.tmpdir=$E2E_TMP}
  for i in $(seq 1 100); do grep -aq "$REALNAME joined the game" $B/server.log && break; sleep 3; done
  check "lobby 백엔드에 붙으면 목록 인원 1" want 1 45
  echo "send $REALNAME second" >> $D/velcount-in.txt   # 콘솔 명령으로 둘째 백엔드로 옮긴다
  for i in $(seq 1 30); do grep -aq "$REALNAME joined the game" $B2/server.log && break; sleep 2; done
  check "둘째 백엔드로 옮겨졌음" grep -aq "$REALNAME joined the game" $B2/server.log
  sleep 8
  check "옮긴 뒤에도 목록 인원 1(합계)" want 1 30
  powershell.exe -NoProfile -Command "Get-CimInstance Win32_Process -Filter \"Name='java.exe'\" | Where-Object { \$_.CommandLine -like '*KnotClient*' -and \$_.CommandLine -like '*kfc-udplib*' -and \$_.CommandLine -like '*$REALNAME*' -and \$_.CommandLine -notlike '*KITE2459Player*' } | ForEach-Object { Stop-Process -Id \$_.ProcessId -Force }" >/dev/null 2>&1
  check "접속자가 나가면 목록 인원 0" want 0 90
fi
finish
