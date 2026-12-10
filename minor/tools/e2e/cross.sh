#!/bin/bash
# 서로 다른 모드 버전의 접속 시험(26.3): 방장 = minor/ 개발 클라이언트(1.7.4.x 소스, 공개 방), 접속자 = 배포 jar(기본 1.7.3)가 quic.<초대코드> 주소로 바로 접속(--quickPlayMultiplayer).
# 공방 목록을 합치기 전에 "그 버전들이 한 방에서 같이 놀 수 있는가"를 본다. 배포 jar 에는 자동 시험 코드가 없어서 접속자는 주소로 붙고, 방 목록 클릭은 보지 않는다.
# 사용: tools/e2e/cross.sh [접속자 jar]   (한 번에 하나씩)
source "$(dirname "$0")/lib.sh"
GJAR=$(cygpath -m "$(realpath "${1:-server/local/releases/1.7.3/instant-p2p-1.7.3.jar}")")
GVER=$(echo "$GJAR" | sed -E 's/.*instant-p2p-([0-9.]+)\.jar/\1/')
V=26.3; D=tools/fabric-jar-test
export JAVA_HOME="C:/Program Files/Java/jdk-25.0.5.0.2"
FAPI=$(python - <<'PY'
import re
s=open('stonecutter.properties.toml',encoding='utf-8').read()
print(re.search(r'\["26.3"\]\s*(?:deps\.yarn\s*=\s*"[^"]+"\s*)?deps\.fabric_api\s*=\s*"([^"]+)"',s).group(1))
PY
)
kill_all; prep_server
trap 'kill_all; restore_server' EXIT
# 방장: minor 개발 클라이언트
HD=minor/versions/$V/run-bg; mkdir -p $HD/saves $HD/config/instant-p2p
[ -f $HD/options.txt ] || cp versions/26.3/run-bg/options.txt $HD/
[ -d $HD/saves/FlatTest ] || cp -r server/local/dev-world/26.3/FlatTest $HD/saves/ 2>/dev/null || cp -r server/local/dev-world/1.21.5/FlatTest $HD/saves/
rm -f $HD/logs/latest.log $HD/config/instant-p2p/{banned-players,ops}.json
echo '{"lastSeenVersion":"1.7.4.3","broadcastJoinWarningDismissed":true,"capacityBypassWarningDismissed":true}' > $HD/config/instant-p2p/settings.json
HL=$HD/logs/latest.log
(cd minor && ./gradlew ":$V:runClient" -PdevName=$HOSTN -Psignaling=$SIG -PrunDir=run-bg -PquickPlay=FlatTest "-PvmArgs=-Xmx1200M -Dkfcudp.dev.auto=host -Dkfcudp.dev.public=true -XX:-UseBASE64Intrinsics" > /tmp/e2e-cross-host.log 2>&1 &)
for i in $(seq 1 150); do
  has "$HL" "dev-auto\] invite=[A-Z0-9]{10}" && break
  if [ $i -ge 18 ] && [ $((i % 6)) -eq 0 ] && lacks "$HL" "Preparing spawn|Time elapsed"; then powershell.exe -NoProfile -File "$(cygpath -w "$E2E_DIR/click-world-warning.ps1")" >/dev/null 2>&1; fi
  sleep 2
done
CODE=$(grep -aoE "invite=[A-Z0-9]{10}" "$HL" 2>/dev/null | head -1 | sed 's/.*=//')
say "방장(minor 개발 클라이언트) 초대 코드: ${CODE:-없음}"
check "방장 모드 버전이 1.7.4.x" has "$HL" "instant-p2p 1\.7\.4"
if [ -n "$CODE" ]; then
  sleep 5
  cat > $D/settings.gradle.kts <<'EOF'
pluginManagement { repositories { mavenCentral(); gradlePluginPortal(); maven("https://maven.fabricmc.net/") } }
rootProject.name = "fjt"
EOF
  cat > $D/build.gradle.kts <<EOF
plugins { id("net.fabricmc.fabric-loom") version "1.17-SNAPSHOT" }
repositories { mavenCentral(); maven("https://maven.fabricmc.net/") }
dependencies {
    minecraft("com.mojang:minecraft:$V")
    implementation("net.fabricmc:fabric-loader:0.19.5")
    runtimeOnly("net.fabricmc.fabric-api:fabric-api:$FAPI")
    runtimeOnly(files("$GJAR"))
}
loom { runs { named("client") {
    runDir("run")
    programArgs("--username", "$GUESTN", "--quickPlayMultiplayer", "quic.$CODE")
    vmArgs("-Dkfcudp.signaling=$SIG", "-XX:-UseBASE64Intrinsics", "-Xmx1200M")
} } }
EOF
  rm -rf $D/run; mkdir -p $D/run/config/instant-p2p; cp versions/26.3/run-bg/options.txt $D/run/ 2>/dev/null
  echo '{"lastSeenVersion":"'$GVER'","broadcastJoinWarningDismissed":true,"capacityBypassWarningDismissed":true}' > $D/run/config/instant-p2p/settings.json
  GL=$D/run/logs/latest.log
  (./gradlew -p $D runClient > /tmp/e2e-cross-guest.log 2>&1 &)
  for i in $(seq 1 100); do has "$HL" "$GUESTN joined the game" && break; grep -q "BUILD FAILED" /tmp/e2e-cross-guest.log && break; sleep 3; done
  sleep 20 # 들어온 뒤 끊기지 않는지 본다
  mkdir -p /tmp/e2e-logs; cp "$HL" "/tmp/e2e-logs/cross-$GVER-host.log"; cp "$GL" "/tmp/e2e-logs/cross-$GVER-guest.log" 2>/dev/null
  check "접속자 모드 버전이 $GVER" has "$GL" "instant-p2p $GVER"
  check "방장 쪽에 접속자가 들어옴" has "$HL" "$GUESTN joined the game"
  check "20초 뒤에도 접속자가 나가지 않음" lacks "$HL" "$GUESTN (left the game|lost connection)"
  check "접속자 쪽 연결 끊김·디코딩 오류 없음" lacks "$GL" "Disconnected|Lost connection|DecoderException|Network Protocol Error|InvalidInjection|NoClassDefFound|NoSuchMethod"
  check "방장 쪽 오류 없음" lacks "$HL" "NoClassDefFound|NullPointer|ClassCast|DecoderException|EncoderException"
  say "접속자 로그 일부: $(grep -aE 'instant-p2p|Disconnected|Lost connection|Connecting to' "$GL" 2>/dev/null | cut -c1-140 | head -6 | tr '\n' '|')"
fi
finish
