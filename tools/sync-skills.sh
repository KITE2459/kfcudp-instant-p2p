#!/usr/bin/env bash
# .agents/skills (정본) -> .claude/skills 복사. 스킬을 고친 뒤 실행한다.
set -euo pipefail
cd "$(dirname "$0")/.."
rm -rf .claude/skills
mkdir -p .claude
cp -r .agents/skills .claude/skills
echo "synced $(find .claude/skills -name '*.md' | wc -l) files"
