---
name: policy-public-room
description: Use before changing public room (공방) vs invite room (초방) behaviour - donation/for-profit server blocking, automatic title/chat detection (profanity, grooming), room listing removal, or invite-room treatment. States decided rules (meeting 2026-10-25..11-04), code today, and open items.
---

# Public vs invite room policy (공방/초방)

Decided in the meeting of 2026-10-25..11-04. Rooms in code: skills `signaling-client`, `signaling-server`.

## Decided
- **Public rooms: donation/for-profit servers are blocked.** Target = rooms whose only purpose is to take donations
  on top of this service ("병어서버" style, 24h open). Being online 24h alone is not a violation.
- **The action is manual**, not automatic (e.g. ask to rename or remove from the list).
- **AI-assisted donation monitoring is to be trialled** by 꼴드; if it works, extend to grooming/profanity.
- **Detection vs action (꼴드, 2026-11-05):** detection is done by a custom agent that uses the Claude API; a person
  takes every action. The automatic delisting of `금전유도` titles (below) is to become an admin alert, together with 카이트.
- **Automatic detection scope today (owner 카이트):** public-room title profanity and chat grooming only, Korean
  patterns, no LLM. Profanity stays flexible (streamers swear); a room-creation option is being considered.
- **Invite rooms are not checked proactively.** They are logged (skill `policy-logging`) and handled when someone
  reports from outside.
- Never present a user report as an automatic sanction; reports are signals for the admin (AGENTS.md).

## Code today
- Public-listing removal comes only from things the room's own host produces; visitor content and reports raise
  admin signals only. `autoRestrict` (strict chat hit -> 48h nohost+nopublic) is the one automatic sanction.
  See `operations-policy/references/enforced-today.md`.
- Money/donation solicitation already has a keyword rule (server: `signaling thing/mc-signaling/cmd/server/`):
  tag `금전유도` for demand/condition phrases (후원해야, 후원자만, 랭크판매, vip판매 ...) and a weak `후원언급` tag that only
  raises admin priority (`triage.go:30-35`). `금전유도` is in `titleBlockTags`, so a public room whose title has
  those phrases is kept off the list automatically (`titleViolation`, `triage.go:204-206`; logged at
  `rendezvous.go:964`). Reports have a `money` category (`report.go:40`). Tests: `triage_money_test.go`.
- Removing or sanctioning a donation server itself is still a manual operator action (D5). The meeting did not
  decide this; on 2026-11-05 꼴드 decided the automatic title block should become an admin alert. The server change is
  카이트's, so until it lands the code still delists automatically; do not widen it.

## Do not decide (open)
- Whether money trading inside invite rooms is banned. Only logging + cooperation was settled (Q09 draft: allow
  private settlement, ban trading businesses and illegal trades). Do not implement either side.
- Profanity action scope / the room-creation option.
- Which sanction ladder, thresholds or SLA numbers apply (draft only).
