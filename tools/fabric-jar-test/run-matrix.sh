#!/bin/bash
# 배포 jar 로 Fabric 클라이언트 시험(묶음마다 한 버전) — 개발 클래스가 아니라 jar 가 Fabric 에서 그 마크 버전에 맞게 로드되는지 본다.
#   tools/fabric-jar-test/run-matrix.sh <jar 경로> [마크 버전 ...]  → /tmp/fjt.out
# 버전마다: 믹스인 오류 없이 타이틀까지 뜨는지(배포 jar 에는 DevAuto 가 없어 방 목록 조회는 보지 않는다). 한 번에 하나씩(메모리).
cd "$(dirname "$0")/../.."
JARP=$(cygpath -m "$(realpath "$1")"); shift
VERS=${@:-1.21 1.21.2 1.21.6 1.21.9 1.21.11 26.1 26.2 26.3}
D=tools/fabric-jar-test
OUT=/tmp/fjt.out; : > $OUT
SSH="ssh -p 60720 -i $HOME/.ssh/kite2459 -o BatchMode=yes opc@kite-private-cloud.kro.kr"
SIG=wss://kite-private-cloud.kro.kr:444
export JAVA_HOME="C:/Program Files/Java/jdk-25.0.5.0.2"
kill_all() { powershell.exe -NoProfile -Command "Get-CimInstance Win32_Process -Filter \"Name='java.exe'\" | Where-Object { \$_.CommandLine -like '*KnotClient*' -and \$_.CommandLine -like '*fabric-jar-test*' } | ForEach-Object { Stop-Process -Id \$_.ProcessId -Force }" >/dev/null 2>&1; sleep 4; }
prop() { python - "$1" "$2" <<'PY'
import re,sys
s=open('stonecutter.properties.toml',encoding='utf-8').read()
m=re.search(r'\["%s"\]\s*(?:deps\.yarn\s*=\s*"([^"]+)"\s*)?deps\.fabric_api\s*=\s*"([^"]+)"'%re.escape(sys.argv[1]),s)
print(m.group(1 if sys.argv[2]=='yarn' else 2) or '')
PY
}
$SSH 'cd /home/opc/instant-p2p-test && cp offline-hosts.json offline-hosts.json.snap-fj && sed -i "s/\]}/, \"KITE2459Player4\"]}/" offline-hosts.json && sudo systemctl restart mc-signaling-test' && echo "names appended" >> $OUT
sleep 3
cat > $D/settings.gradle.kts <<'EOF'
pluginManagement { repositories { mavenCentral(); gradlePluginPortal(); maven("https://maven.fabricmc.net/") } }
rootProject.name = "fjt"
EOF
PASSN=0; FAILN=0
for V in $VERS; do
  YARN=$(prop $V yarn); FAPI=$(prop $V fapi)
  echo "##### $V (yarn=$YARN fapi=$FAPI)" >> $OUT
  if [ -n "$YARN" ]; then
    cat > $D/build.gradle.kts <<EOF
plugins { id("net.fabricmc.fabric-loom-remap") version "1.16-SNAPSHOT" }
repositories { mavenCentral(); maven("https://maven.fabricmc.net/") }
dependencies {
    minecraft("com.mojang:minecraft:$V")
    mappings("net.fabricmc:yarn:$YARN:v2")
    modImplementation("net.fabricmc:fabric-loader:0.19.5")
    modRuntimeOnly("net.fabricmc.fabric-api:fabric-api:$FAPI")
    modRuntimeOnly(files("$JARP"))
}
loom { runs { named("client") {
    runDir("run")
    programArgs("--username", "KITE2459Player4")
    vmArgs("-Dkfcudp.signaling=$SIG", "-XX:-UseBASE64Intrinsics", "-Xmx1200M")
} } }
EOF
  else
    cat > $D/build.gradle.kts <<EOF
plugins { id("net.fabricmc.fabric-loom") version "1.17-SNAPSHOT" }
repositories { mavenCentral(); maven("https://maven.fabricmc.net/") }
dependencies {
    minecraft("com.mojang:minecraft:$V")
    implementation("net.fabricmc:fabric-loader:0.19.5")
    runtimeOnly("net.fabricmc.fabric-api:fabric-api:$FAPI")
    runtimeOnly(files("$JARP"))
}
loom { runs { named("client") {
    runDir("run")
    programArgs("--username", "KITE2459Player4")
    vmArgs("-Dkfcudp.signaling=$SIG", "-XX:-UseBASE64Intrinsics", "-Xmx1200M")
} } }
EOF
  fi
  kill_all
  rm -rf $D/run; mkdir -p $D/run; cp versions/26.3-neoforge/run-bg/options.txt $D/run/ 2>/dev/null; for k in master music record weather block hostile neutral player ambient voice; do sed -i "/^soundCategory_$k:/d" $D/run/options.txt 2>/dev/null; echo "soundCategory_$k:0.0" >> $D/run/options.txt; done  # 시험 클라이언트는 소리 0
  (./gradlew -p $D runClient > /tmp/fjt-client.log 2>&1 &)
  for i in $(seq 1 120); do grep -aqE "Sound engine started|FATAL|Crash" $D/run/logs/latest.log 2>/dev/null && break; grep -q "BUILD FAILED" /tmp/fjt-client.log && break; sleep 3; done
  sleep 8
  L=$D/run/logs/latest.log
  echo "  모드: $(grep -a 'instant-p2p 1\.' $L | head -1 | tr -d '\t')" >> $OUT
  grep -aq 'instant-p2p 1\.' $L && ! grep -aqE 'FATAL|Mixin.*(fail|error)|InvalidInjection|Critical injection|NoClassDef|NoSuchMethod' $L && ! grep -aq 'BUILD FAILED' /tmp/fjt-client.log && { echo "  PASS $V" >> $OUT; PASSN=$((PASSN+1)); } || { echo "  FAIL $V" >> $OUT; FAILN=$((FAILN+1)); } # 모드가 로드됐고 오류 줄이 없으면 통과
  echo "  오류: $(grep -aE 'FATAL|Mixin.*(fail|error)|InvalidInjection|Critical injection|NoClassDef|NoSuchMethod' $L | cut -c1-160 | head -3 | tr '\n' ' ') $(grep -a 'BUILD FAILED' /tmp/fjt-client.log | head -1)" >> $OUT
  echo "  그룹: $(grep -aoE 'instant-p2p\.g[0-9]\.[a-z]+\.mixins' $D/run/logs/debug.log 2>/dev/null | sort -u | tr '\n' ' ')" >> $OUT
  kill_all
done
$SSH 'cd /home/opc/instant-p2p-test && cp offline-hosts.json.snap-fj offline-hosts.json && sudo systemctl restart mc-signaling-test' && echo restored >> $OUT
echo "== $PASSN 통과, $FAILN 실패 ==" >> $OUT
echo FJTDONE >> $OUT
