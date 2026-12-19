#!/bin/bash
# join.sh 를 여러 버전에 차례로 돌려 표로 모은다(한 번에 하나씩 — 메모리·결과 오염 방지). 사용: tools/e2e/matrix.sh [버전…] (기본: Fabric 17개 전부)
cd "$(dirname "$0")/../.." || exit 2
VERS=("$@"); [ ${#VERS[@]} -eq 0 ] && VERS=(1.21 1.21.1 1.21.2 1.21.3 1.21.4 1.21.5 1.21.6 1.21.7 1.21.8 1.21.9 1.21.10 1.21.11 26.1 26.1.1 26.1.2 26.2 26.3 26.4 26.4.1)
SUM=/tmp/e2e-matrix.summary; : > $SUM
for v in "${VERS[@]}"; do
  bash tools/e2e/join.sh "$v" > "/tmp/e2e-join-$v.run" 2>&1
  r=$(grep -aE "통과.*실패" "/tmp/e2e-join-$v.run" | tail -1); f=$(grep -a "^실패:" "/tmp/e2e-join-$v.run" | tail -1)
  echo "$v  ${r:-(끝나지 않음)}  $f" | tee -a $SUM
done
