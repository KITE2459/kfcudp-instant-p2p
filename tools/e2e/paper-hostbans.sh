#!/bin/bash
# 서버 사이드(Paper)의 밴 목록이 방 공지에 실려 운영 도구(p2p-lookup bans)에 뜨는지: banned-players.json 에 접속자 계정과 모르는 계정을 넣은 Paper 서버가 공개 방을 연다.
# 방을 열기만 하면 되므로 접속자(정품 계정)는 필요 없다. 테스트 서버(444)만 쓴다. 사용: tools/e2e/paper-hostbans.sh (플러그인 jar 는 :paper:jar 결과, 또는 PJAR=<경로>)
source "$(dirname "$0")/lib.sh"
B=/tmp/paperhostbans; JV="C:/Program Files/Java/jdk-25.0.5.0.2/bin/java.exe"
PJAR=${PJAR:-src/paper/build/libs/instant-p2p-paper.jar}
killpaper() { powershell.exe -NoProfile -Command "Get-CimInstance Win32_Process -Filter \"Name='java.exe'\" | Where-Object { \$_.CommandLine -like '*kfcudp.e2e=paper-hostbans*' } | ForEach-Object { Stop-Process -Id \$_.ProcessId -Force }" >/dev/null 2>&1; }
killpaper; prep_server
trap 'killpaper; restore_server' EXIT
rm -rf $B; mkdir -p $B/plugins/instant-p2p
PURL=$(python -c "import json,urllib.request;g=lambda u:json.load(urllib.request.urlopen(urllib.request.Request(u,headers={'User-Agent':'dev-test'}),timeout=60));print(g('https://fill.papermc.io/v3/projects/paper/versions/1.21.11/builds/latest')['downloads']['server:default']['url'])")
curl -sL -o $B/paper.jar "$PURL"; cp "$PJAR" $B/plugins/instant-p2p.jar; echo "eula=true" > $B/eula.txt
printf 'server-port=25591\nonline-mode=true\nwhite-list=false\ngamemode=creative\ndifficulty=peaceful\nview-distance=4\n' > $B/server.properties
cat > $B/banned-players.json <<J
[{"uuid":"$GUEST_UUID","name":"$GUESTN","created":"2026-12-20 00:00:00 +0900","source":"e2e","expires":"forever","reason":"e2e"},
 {"uuid":"00000000-0000-4000-8000-0000000000aa","name":"nobody","created":"2026-12-20 00:00:00 +0900","source":"e2e","expires":"forever","reason":"e2e"},
 {"uuid":"00000000-0000-4000-8000-0000000000bb","name":"expired","created":"2026-01-01 00:00:00 +0900","source":"e2e","expires":"2026-02-01 00:00:00 +0900","reason":"e2e"}]
J
echo '{"enabled":true,"inviteCode":"","target":"","publicRoom":true,"title":"paper-hostbans","offlineName":"KITE2459Player1"}' > $B/plugins/instant-p2p/p2p-server.json
(cd $B && "$JV" -Xmx1200M -Dkfcudp.e2e=paper-hostbans -Dfile.encoding=UTF-8 -Dstdout.encoding=UTF-8 -Dkfcudp.signaling=$SIG -jar paper.jar --nogui > server.log 2>&1 < /dev/null &)
for i in $(seq 1 90); do grep -aq "초대 코드" $B/server.log 2>/dev/null && break; sleep 2; done
CODE=$(grep -aoE "[A-Z0-9]{10}" <(grep -a "초대 코드" $B/server.log) | head -1); say "Paper 초대 코드: ${CODE:-없음}"
check "Paper 가 방을 엶" test -n "$CODE"
if [ -n "$CODE" ]; then
  sleep 40
  R=$($SSH "p2p-lookup-test bans $HOSTN" 2>&1)
  say "$R" | head -10
  check "서버가 밴한 사람에 접속자 닉네임이 뜸" grep -q "$GUESTN" <<<"$R"
  check "서버가 모르는 계정 1명은 개수로만(만료된 밴은 안 셈)" grep -q "서버가 모르는 계정 1명" <<<"$R"
  check "접속자 쪽에 이 사람을 밴한 방장이 뜸" grep -q "$HOSTN" <<<"$($SSH "p2p-lookup-test bans $GUESTN" 2>&1)"
fi
finish
