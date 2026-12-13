#!/bin/bash
# 통합 jar 를 NeoForge 개발 클라이언트에 올려 Fabric 개발 클라이언트와 서로 접속한다.
# 사용: tools/e2e/neo.sh <마크 버전> <neo-host|neo-guest>   (NeoForge 빌드 번호는 stonecutter.properties.toml 에서 읽는다)
#   neo-guest = Fabric 이 방을 열고 NeoForge 가 방 목록 칸을 눌러 들어옴 / neo-host = NeoForge 가 방을 열고 Fabric 이 들어옴
source "$(dirname "$0")/lib.sh"
V=${1:-26.3}; ROLE=${2:-neo-guest}
# NeoForge 1.21 / 1.21.2 는 Java 21 전용(Mixin 이 Java 25 클래스를 못 읽는다)이고 보안 패치된 21.0.13 이상이어야 한다(중계 서버가 낡은 Java 를 거절한다)
case $V in 1.21|1.21.2) export JAVA_HOME="${JAVA_HOME_21:-C:/Users/kjw64/jdk21patched/jdk-21.0.13.1+2}"; JV=21;; *) export JAVA_HOME="${JAVA_HOME_25:-C:/Program Files/Java/jdk-25.0.5.0.2}"; JV=25;; esac
NF=$(awk -v k="[\"$V-neoforge\"]" '$0==k{f=1;next} f&&/deps.neoforge/{gsub(/[" ]/,"",$3);print $3;exit}' stonecutter.properties.toml)
JAR=$(ls versions/dev/instant-p2p-*-dev.jar | sort -V | tail -1); J=$(cygpath -m "$PWD/$JAR")   # DevAuto 가 든 시험용 통합 jar: ./gradlew mergeJars -PdevJar (SKIP_SIGN=1)
R=tools/neo-jar-test/run
say "마크 $V, NeoForge $NF, jar $JAR, 역할 $ROLE"
check "NeoForge 빌드 번호를 찾음" test -n "$NF"
kill_all; prep_server
trap 'kill_all; restore_server' EXIT
neo_dir() { rm -rf $R; mkdir -p $R/saves $R/mods; cp versions/26.3/run-bg/options.txt $R/
  local w=server/local/dev-world/$V; [ -d $w/FlatTest ] || w=server/local/dev-world/1.21.5; cp -r $w/FlatTest $R/saves/
  case $V in 26.*) ;; *) cp "$JAR" $R/mods/instant-p2p.jar;; esac; }   # 26.x 는 -PmodJar 클래스패스, 1.21.x(NeoForge 21)는 mods/ 에서 읽는다
neo_run() { # <-D 인자…> — 이름과 -P 설정은 호출한 쪽이 정한다
  (./gradlew -p tools/neo-jar-test runClient -PmodJar=$J -Pnf=$NF -Pjava=$JV "$@" > /tmp/e2e-neo.log 2>&1 &); }
if [ "$ROLE" = neo-guest ]; then
  start_host $V $V -Dkfcudp.dev.public=true
  neo_dir; write_settings $R/config/instant-p2p "$DEFAULT_SET"
  NL=$R/logs/latest.log; sleep 8
  [ -n "$CODE" ] && neo_run -PrunDir=run -PdevName=$GUESTN "-PvmArgs=-Xmx1200M -Dkfcudp.dev.auto=roomjoin:$CODE -XX:-UseBASE64Intrinsics"
  for i in $(seq 1 100); do has "$HL" "KITE2459Player4.*joined the game|KITE2459Player4.*lost connection" && break; sleep 3; done; sleep 8
  mkdir -p /tmp/e2e-logs; cp "$HL" /tmp/e2e-logs/neo-$V-$ROLE-host.log; cp $NL /tmp/e2e-logs/neo-$V-$ROLE-neo.log
  check "NeoForge 접속자가 방 칸을 눌러 들어옴" has "$HL" "KITE2459Player4.*joined the game"
  check "NeoForge 쪽 오류 없음" lacks "$NL" "NoClassDefFound|NullPointer|ClassCast|AbstractMethod|IllegalAccess|InvalidInjection|Mixin.*(fail|error)|FATAL|방 칸 누르기 실패"
else
  neo_dir; NL=$R/logs/latest.log;
  write_settings $R/config/instant-p2p '{"lastSeenVersion":"'$MODVER'"}'
  neo_run -PrunDir=run -PquickPlay=FlatTest -PdevName=$HOSTN "-PvmArgs=-Xmx1200M -Dkfcudp.dev.auto=host -Dkfcudp.dev.public=true -XX:-UseBASE64Intrinsics"
  for i in $(seq 1 150); do
    has "$NL" "dev-auto\] invite=[A-Z0-9]{10}" && break
    # 더 높은 버전의 세계를 열 때 뜨는 경고 화면은 키로 넘긴다(Fabric 방장은 start_host 가 같은 일을 한다)
    if [ $i -ge 18 ] && [ $((i % 6)) -eq 0 ] && lacks "$NL" "Preparing spawn|Time elapsed"; then powershell.exe -NoProfile -File "$(cygpath -w "$E2E_DIR/click-world-warning.ps1")" >/dev/null 2>&1; fi
    sleep 2
  done
  CODE=$(grep -aoE "invite=[A-Z0-9]{10}" $NL 2>/dev/null | head -1 | sed 's/.*=//'); say "NeoForge 방장 초대 코드: ${CODE:-없음}"
  check "NeoForge 방장이 방을 엶" test -n "$CODE"
  if [ -n "$CODE" ]; then
    sleep 8
    start_guest $V $V -Dkfcudp.dev.auto=roomjoin:$CODE
    for i in $(seq 1 100); do has "$NL" "KITE2459Player4.*joined the game|KITE2459Player4.*lost connection" && break; sleep 3; done; sleep 8 # 끊겼으면 더 안 기다린다
    mkdir -p /tmp/e2e-logs; cp $NL /tmp/e2e-logs/neo-$V-$ROLE-neo.log; cp "$GL" /tmp/e2e-logs/neo-$V-$ROLE-fabric.log
    check "Fabric 접속자가 NeoForge 방에 들어옴" has "$NL" "KITE2459Player4.*joined the game"
    check "NeoForge 방 목록 인원 2" want 2 45
    kill_guest
    check "접속자가 나가면 목록 인원 1" want 1 90
    check "NeoForge 방장 쪽 오류 없음" lacks "$NL" "NoClassDefFound|NullPointer|ClassCast|AbstractMethod|IllegalAccess|InvalidInjection|Mixin.*(fail|error)|FATAL"
  fi
fi
finish
