#!/bin/bash
# neo.sh 를 NeoForge 가 있는 모든 버전·두 역할로 차례로 돌린다. 사용: tools/e2e/neo-matrix.sh [버전…]
cd "$(dirname "$0")/../.." || exit 2
VERS=("$@"); [ ${#VERS[@]} -eq 0 ] && VERS=(1.21 1.21.1 1.21.2 1.21.3 1.21.4 1.21.5 1.21.6 1.21.7 1.21.8 1.21.9 1.21.10 1.21.11 26.1 26.1.1 26.1.2 26.2 26.3)
SUM=/tmp/e2e-neo-matrix.summary; : > $SUM
for v in "${VERS[@]}"; do for role in neo-guest neo-host; do
  bash tools/e2e/neo.sh "$v" $role > "/tmp/e2e-neo-$v-$role.run" 2>&1
  r=$(grep -aE "통과.*실패" "/tmp/e2e-neo-$v-$role.run" | tail -1); f=$(grep -a "^실패:" "/tmp/e2e-neo-$v-$role.run" | tail -1)
  echo "$v $role  ${r:-(끝나지 않음)}  $f" | tee -a $SUM
done; done
