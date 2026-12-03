#!/bin/bash
# Velocity 플러그인 시험: 바닐라 백엔드(Paper, 우리 플러그인) ← Velocity(+플러그인) ← P2P 접속자(개발 클라이언트). 사용: UJAR=<통합 jar 절대경로> tools/e2e/paper-velocity.sh [Velocity 버전=3.5.1]
cd "$(dirname "$0")/../.." || exit 2
SP=tools/e2e
OUT=/tmp/e2e-paper-velocity.out; : > $OUT
say() { echo "$@" | tee -a $OUT; }
SSH="ssh -p 60720 -i $HOME/.ssh/kite2459 -o BatchMode=yes opc@kite-private-cloud.kro.kr"
SIG=wss://kite-private-cloud.kro.kr:444
JV="/c/Program Files/Java/jdk-25.0.5.0.2/bin/java.exe"
V=1.21.11
VEL=${1:-3.5.1}
B=/tmp/papervel-backend; D=/tmp/papervel-proxy
killmc() { powershell.exe -NoProfile -Command "Get-CimInstance Win32_Process -Filter \"Name='java.exe'\" | Where-Object { \$_.CommandLine -like '*KnotClient*' -and \$_.CommandLine -like '*kfc-udplib*versions*' -and \$_.CommandLine -like '*$1*' } | ForEach-Object { Stop-Process -Id \$_.ProcessId -Force }" >/dev/null 2>&1; }
cmd() { echo "$1" >> $D/in.txt; sleep ${2:-4}; }

rm -rf $B $D; mkdir -p $B $D/plugins
# 백엔드 — Paper(우리 플러그인 설치). 처음 한 번 띄워 설정을 만든 뒤 Velocity 전달을 켠다
PURL=$(python -c "import json,urllib.request;g=lambda u:json.load(urllib.request.urlopen(urllib.request.Request(u,headers={'User-Agent':'dev-test'}),timeout=60));print(g('https://fill.papermc.io/v3/projects/paper/versions/1.21.11/builds/latest')['downloads']['server:default']['url'])")
curl -sL -o $B/paper.jar "$PURL"
mkdir -p $B/plugins/instant-p2p; cp ${UJAR:-src/paper/build/libs/instant-p2p-paper.jar} $B/plugins/instant-p2p.jar
echo "eula=true" > $B/eula.txt
cat > $B/server.properties <<EOF
server-port=25588
online-mode=false
white-list=false
gamemode=creative
difficulty=peaceful
view-distance=4
EOF
(cd $B && "$JV" -Xmx1200M -Dkfcudp.e2e=pv-paper -jar paper.jar --nogui > gen.log 2>&1 < /dev/null &)
for i in $(seq 1 90); do grep -aq "Done (" $B/gen.log 2>/dev/null && break; sleep 2; done
say "paper standalone gen: $(grep -a 'Done (' $B/gen.log | cut -c1-60)"
powershell.exe -NoProfile -Command "Get-CimInstance Win32_Process -Filter \"Name='java.exe'\" | Where-Object { \$_.CommandLine -like '*kfcudp.e2e=pv-paper*' } | ForEach-Object { Stop-Process -Id \$_.ProcessId -Force }" >/dev/null 2>&1
sleep 3
python "$SP/fix_paper_global.py" "$(cygpath -w $B/config/paper-global.yml)"
say "paper-global velocity: $(grep -A3 '^  velocity:' $B/config/paper-global.yml | tr '\n' ' ' | cut -c1-140)"
cat > $B/plugins/instant-p2p/p2p-server.json <<EOF
{"enabled":true,"inviteCode":"","target":"","publicRoom":false,"offlineName":"KITE2459Player1"}
EOF
(cd $B && "$JV" -Xmx1200M -Dkfcudp.e2e=pv-paper -Dkfcudp.signaling=$SIG -jar paper.jar --nogui > server.log 2>&1 < /dev/null &)
# Velocity — 한 번 띄워 설정을 만든 뒤 고친다
URL=$(python -c "import json,urllib.request;g=lambda u:json.load(urllib.request.urlopen(urllib.request.Request(u,headers={'User-Agent':'dev-test'})));print(g('https://fill.papermc.io/v3/projects/velocity/versions/$VEL/builds/latest')['downloads']['server:default']['url'])")
curl -sL -o $D/velocity.jar "$URL"
cp ${UJAR:-src/velocity/build/libs/instant-p2p-velocity.jar} $D/plugins/
$SSH 'cd /home/opc/instant-p2p-test && cp offline-hosts.json offline-hosts.json.snap-vel && sed -i "s/\]}/, \"KITE2459Player1\", \"KITE2459Player4\"]}/" offline-hosts.json && sudo systemctl restart mc-signaling-test' && say "server: names appended (snapshot kept)"
sleep 3
(cd $D && "$JV" -Xmx512M -Dkfcudp.e2e=pv-vel -jar velocity.jar > gen.log 2>&1 < /dev/null &)
for i in $(seq 1 60); do [ -f $D/velocity.toml ] && break; sleep 2; done
sleep 8
powershell.exe -NoProfile -Command "Get-CimInstance Win32_Process -Filter \"Name='java.exe'\" | Where-Object { \$_.CommandLine -like '*kfcudp.e2e=pv-vel*' } | ForEach-Object { Stop-Process -Id \$_.ProcessId -Force }" >/dev/null 2>&1
sleep 2
python - "$(cygpath -w $D/velocity.toml)" <<'PY'
import re,sys
p=sys.argv[1]; s=open(p,encoding='utf-8').read()
s=re.sub(r'(?m)^bind\s*=.*$','bind = "0.0.0.0:25577"',s)
s=re.sub(r'(?m)^online-mode\s*=.*$','online-mode = false',s)
s=re.sub(r'(?m)^force-key-authentication\s*=.*$','force-key-authentication = false',s)
s=re.sub(r'(?m)^player-info-forwarding-mode\s*=.*$','player-info-forwarding-mode = "modern"',s)
s=re.sub(r'(?ms)^\[servers\].*?(?=^\[)','[servers]\nlobby = "127.0.0.1:25588"\ntry = ["lobby"]\n\n',s,count=1)
s=re.sub(r'(?ms)^\[forced-hosts\].*?(?=^\[)','[forced-hosts]\n\n',s,count=1)
open(p,'w',encoding='utf-8').write(s)
PY
mkdir -p $D/plugins/instant-p2p
printf "testsecret" > $D/forwarding.secret
python - "$(cygpath -w $D/plugins/instant-p2p/p2p-server.json)" <<'PY'
import json,sys
json.dump({"enabled":True,"inviteCode":"","target":"","publicRoom":False,"title":"","channel":"","channelAnd":False,"relayOnly":False,"maxPlayers":0,"offlineName":"KITE2459Player1"},open(sys.argv[1],"w",encoding="utf-8"),ensure_ascii=False)
PY
for i in $(seq 1 60); do grep -aq "Done (" $B/server.log 2>/dev/null && break; sleep 2; done
say "velocity version: $VEL"
say "backend: $(grep -a 'Done (' $B/server.log | cut -c12-60)"
: > $D/in.txt
(cd $D && tail -n +1 -f in.txt | "$JV" -Xmx512M -Dkfcudp.e2e=pv-vel -Dfile.encoding=UTF-8 -Dstdout.encoding=UTF-8 -Dkfcudp.signaling=$SIG -jar velocity.jar > velocity.log 2>&1 &)
for i in $(seq 1 90); do grep -aq "초대 코드" $D/velocity.log 2>/dev/null && break; sleep 2; done
CODE=$(grep -aoE "초대 코드 [A-Z0-9]{10}" $D/velocity.log | head -1 | sed 's/.* //')
say "velocity: $(grep -aE 'instant-p2p|Done|Listening' $D/velocity.log | head -4 | cut -c1-150 | tr '\n' ';') code=$CODE"
say "--- p2p status"; cmd "p2p status" 4
say "$(grep -aE '상태:|초대 코드:|이어 주는 곳|접속 중:' $D/velocity.log | tail -4 | cut -c1-120)"

mkdir -p versions/$V/run-p4; [ -f versions/$V/run-p4/options.txt ] || cp versions/$V/run-bg/options.txt versions/$V/run-p4/; rm -f versions/$V/run-p4/logs/latest.log
(./gradlew ":$V:runClient" -PdevName=KITE2459Player4 -Psignaling=$SIG -PrunDir=run-p4 "-PvmArgs=-Xmx1200M -Dkfcudp.dev.auto=join:$CODE -XX:-UseBASE64Intrinsics" > /tmp/vel-client.log 2>&1 &)
for i in $(seq 1 150); do grep -aq "KITE2459Player4 joined the game" $B/server.log 2>/dev/null && break; sleep 2; done
say "backend sees: $(grep -a 'KITE2459Player4 joined' $B/server.log | cut -c1-80) | velocity: $(grep -aE 'KITE2459Player4' $D/velocity.log | head -2 | cut -c1-120 | tr '\n' ';') | client: $(grep -aE 'quic-client\]' versions/$V/run-p4/logs/latest.log | tail -1 | cut -c12-100)"
sleep 3
say "--- p2p status (접속 후)"; cmd "p2p status" 4
say "$(grep -aE '접속 중:' $D/velocity.log | tail -1)"
say "--- regenerate"; cmd "p2p regenerate" 9
say "$(grep -aE '새 초대 코드' $D/velocity.log | tail -1 | cut -c1-120)"
say "--- reload"; cmd "p2p reload" 12
say "$(grep -aE '상태:|초대 코드:|다시 열지' $D/velocity.log | tail -2 | cut -c1-120)"
say "--- velocity reload"; cmd "velocity reload" 14
say "$(grep -aE '초대 코드 [A-Z0-9]{10} 로' $D/velocity.log | tail -2 | cut -c1-120)"
say "--- Paper 쪽(백엔드)"
say "paper plugin: $(grep -a '프록시' $B/server.log | head -1 | cut -c1-160)"
say "paper tunnel opened? $(grep -ac 'quic-host\] listening' $B/server.log) (0 이어야 한다), invite lines: $(grep -ac '초대 코드' $B/server.log) (0 이어야 한다)"
say "paper sees player: $(grep -a 'KITE2459Player4' $B/server.log | head -2 | cut -c1-120 | tr '
' ';')"
say "velocity errors: $(grep -aE 'ERROR|Exception' $D/velocity.log | head -3 | cut -c1-160)"
cmd "end" 5
killmc KITE2459Player4
powershell.exe -NoProfile -Command "Get-CimInstance Win32_Process -Filter \"Name='java.exe'\" | Where-Object { \$_.CommandLine -like '*kfcudp.e2e=pv*' }  | ForEach-Object { Stop-Process -Id \$_.ProcessId -Force }; Get-CimInstance Win32_Process | Where-Object { \$_.CommandLine -like '*tail*in.txt*' } | ForEach-Object { Stop-Process -Id \$_.ProcessId -Force }" >/dev/null 2>&1
$SSH 'cd /home/opc/instant-p2p-test && cp offline-hosts.json.snap-vel offline-hosts.json && sudo systemctl restart mc-signaling-test && cat offline-hosts.json' && say "server restored from snapshot"
say "DONE"
