#!/bin/bash
# 클라이언트가 방장인 LAN 공개 방의 버전 호환(Via 계열만): 방 목록 칸을 눌러 들어오는지.
#   A) 방장 26.4 + ViaFabric·ViaVersion·ViaBackwards, 접속자 1.21.5 (하위->상위)
#   B) 방장 1.21.5 (Via 없음), 접속자 26.4 + ViaFabricPlus (상위->하위, 접속자 쪽 변환)
# 사용: [CASES="A B"] tools/e2e/lan-via.sh — 모드 jar 는 Modrinth 에서 받아 개발 실행 폴더의 mods 에 잠깐 넣는다.
source "$(dirname "$0")/lib.sh"
M=/tmp/viamods; mkdir -p $M
getmod() { # <프로젝트> <마크 버전> -> $M/<파일>
  local u; u=$(python -c "import json,urllib.request,urllib.parse;q=urllib.parse.urlencode({'loaders':'[\"fabric\"]','game_versions':'[\"$2\"]'});print(json.load(urllib.request.urlopen(urllib.request.Request('https://api.modrinth.com/v2/project/$1/version?'+q,headers={'User-Agent':'dev-test'}),timeout=60))[0]['files'][0]['url'])" | tr -d '\r')
  [ -f "$M/$1-$2.jar" ] || curl -sL -o "$M/$1-$2.jar" "$u"; say "  $1 ($2): ${u##*/}"
}
addmods() { local d=$1 v=$2; shift 2; mkdir -p $d/mods; for p in "$@"; do getmod $p $v; cp $M/$p-$v.jar $d/mods/e2e-$p.jar; done; }
rmmods() { rm -f versions/*/run-bg/mods/e2e-*.jar versions/*/run-guest/mods/e2e-*.jar; }
jh() { case $1 in 26.*) export JAVA_HOME="C:/Program Files/Java/jdk-25.0.5.0.2";; esac; }
kill_all; prep_server; rmmods
trap 'kill_all; rmmods; restore_server' EXIT
run_case() { # <이름> <방장 버전> <접속자 버전>
  local name=$1 h=$2 g=$3
  jh $h; start_host $h $h -Dkfcudp.dev.public=true
  check "$name 방이 열림" test -n "$CODE"
  [ -n "$CODE" ] || return
  say "  공지 버전: $(curl -s -m 8 "$URL" | grep -aoE "\"[^{}]*\"$CODE\"[^{}]*" | grep -aoE '"version":"[^"]*"' | head -1)"
  sleep 5; jh $g; start_guest $g $g -Dkfcudp.dev.auto=roomjoin:$CODE
  for i in $(seq 1 100); do has "$HL" "$GUESTN.*joined the game" && break; sleep 3; done
  check "$name 접속자가 방 칸을 눌러 들어옴" has "$HL" "$GUESTN.*joined the game"
  sleep 12
  check "$name 12초 뒤에도 남아 있음" lacks "$HL" "$GUESTN (lost connection|left the game)"
  mkdir -p /tmp/e2e-logs; cp "$HL" /tmp/e2e-logs/via-$name-host.log; cp "$GL" /tmp/e2e-logs/via-$name-guest.log
  kill_all
}
for c in ${CASES:-A B}; do
  case $c in
    A) rmmods; addmods versions/26.4/run-bg 26.4 viafabric viaversion viabackwards; run_case A 26.4 1.21.5 ;;
    B) rmmods; addmods versions/26.4/run-guest 26.4 viafabricplus; run_case B 1.21.5 26.4 ;;
  esac
done
finish
