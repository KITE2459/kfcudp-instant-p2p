# 릴리스 노트(changelog.json)에 "a.b.x간에 공방이 호환됩니다"를 버전에서 만들어 첫 줄로 붙인다 — 1.8 부터(그 전 항목은 손으로 쓴 문구 그대로).
# 업데이트 매니페스트를 만드는 곳(sign-release.sh, build-mod-release.sh, release.yml)이 이 결과를 notes 로 쓴다. jar 안 노트("달라진 점")는
# 모드가 같은 문장을 붙인다(core ReleaseNotes.withCompatLine) — 문장을 바꾸면 양쪽을 같이 바꾼다.
{versions: [.versions[:50][]
  | if (.version | split(".") | map(tonumber)) >= [1, 8]
    then (.version | split(".")[0:2] | join(".")) as $c
      | .ko = ["**\($c).x간에 공방이 호환됩니다.**"] + .ko
      | .en = ["**Public rooms are compatible across \($c).x.**"] + .en
    else . end]}
