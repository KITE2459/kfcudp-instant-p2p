#!/bin/bash
# 방 목록 화면을 GUI 배율 4·1920×1080(사용자 화면)으로 띄워 창 그림 영역을 PNG 로 저장한다 — 바닐라 서버 목록 화면과 자리를 픽셀로 맞출 때.
# 사용: [WIN=1920x1080 GUI=4 EXTRA="-Dkfcudp.dev.outdated=1.7.6:link"] tools/e2e/layout.sh [마크 버전=26.3] [저장 경로(윈도우 형식)]
# WIN/GUI 로 해상도·GUI 배율을, EXTRA 로 개발 스위치(업데이트 배너 흉내 등)를 준다.
source "$(dirname "$0")/lib.sh"
WIN=${WIN:-1920x1080}; V=${1:-26.3}; PNG=${2:-C:\Users\kjw64\AppData\Local\Temp\layout-$V.png}
export JAVA_HOME="${JAVA_HOME_25:-C:/Program Files/Java/jdk-25.0.5.0.2}"
kill_all; prep_server
trap 'kill_all; restore_server' EXIT
prep_dir $V run-gui4 $V
D=versions/$V/run-gui4
sed -i -e 's/^guiScale:.*/guiScale:'${GUI:-4}'/' -e 's/^overrideWidth:.*/overrideWidth:'${WIN%x*}'/' -e 's/^overrideHeight:.*/overrideHeight:'${WIN#*x}'/' $D/options.txt
grep -q '^guiScale' $D/options.txt || echo "guiScale:${GUI:-4}" >> $D/options.txt
write_settings $D/config/instant-p2p "$DEFAULT_SET"
[ -n "$LANGC" ] && sed -i "s/^lang:.*/lang:$LANGC/" $D/options.txt
(./gradlew ":$V:runClient" -PdevName=$GUESTN -Psignaling=$SIG -PrunDir=run-gui4 "-PvmArgs=-Xmx1200M -Dkfcudp.dev.auto=roomlist -Dkfcudp.debug.fakeRooms=${ROOMS:-12} $EXTRA -XX:-UseBASE64Intrinsics" > /tmp/e2e-layout.log 2>&1 &)
WAITFOR="화면을 연다"; [ -n "$EXTRA" ] && WAITFOR="배너 켬"
for i in $(seq 1 150); do has $D/logs/latest.log "$WAITFOR" && break; sleep 2; done
sleep 8
powershell.exe -NoProfile -File "$(cygpath -w "$E2E_DIR/shot-client.ps1")" -Out "$PNG" -Name $GUESTN
