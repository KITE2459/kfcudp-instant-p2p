---
name: policy-public-room
description: Use before changing public room (공방) vs invite room (초방) behaviour - donation/for-profit server blocking, automatic title/chat detection (profanity, grooming), room listing removal, or invite-room treatment. States decided rules (meeting 2026-10-25..11-04), code today, and open items.
---

# Public vs invite room policy (공방/초방)

Decided in the meeting of 2026-10-25..11-04. Rooms in code: skills `signaling-client`, `signaling-server`.

## Decided
- **Public rooms: donation/for-profit servers are blocked.** Target = rooms whose only purpose is to take donations
  on top of this service ("병어서버" style, 24h open). Being online 24h alone is not a violation.
- **Where the for-profit line runs (꼴드, 2026-11-11):** banned = tying money to entry or to anything in the room
  (paid entry, donor-only rooms, items/permissions/ranks for donations) and asking for donations in titles, signs or
  chat. Allowed = the donations a streamer normally gets on the streaming platform, and thanking donors. Same split
  as the server's `금전유도` (demand/condition) and `후원언급` (mention, admin priority only) tags.
- **The action is manual**, not automatic (e.g. ask to rename or remove from the list).
- **AI-assisted donation monitoring is to be trialled** by 꼴드; if it works, extend to grooming/profanity.
- **Detection vs action (꼴드, 2026-11-05):** detection is done by a custom agent that uses the Claude API; a person
  takes every action. The automatic delisting of `금전유도` titles (below) is to become an admin alert, together with 카이트.
- **AI pre-detection (꼴드, 2026-11-14):** public rooms only; a separate worker reads pseudonymised hourly/daily
  windows (chat, whispers, titles, signs, books, commands, behaviour); an in-house ML model filters first, the LLM
  reviews what it flags plus a random sample, and both feed operator review requests and ML retraining; no
  automatic action; about 60 USD a month; shadow mode until the consent revision and the Q13 legal check. Details:
  `operations-policy/references/decisions.md`, "AI pre-detection". Not built yet.
- **Automatic detection scope (owner 카이트; titles and chat decided by 꼴드 2026-11-11):** public-room titles: all
  12 tags the code checks are the rule (`금전유도` is acted on by a person, see below). Chat: the automatic strict
  filter for child-targeted sexual approaches, drug deals and scams, in every room. Korean patterns, no LLM. Chat
  profanity: banned in public rooms since 2026-12-12 (terms 2.0 4-3; the AI review rule B3 detects it and a person acts); invite rooms leave it
  to the host.
- **Invite rooms: no proactive human checks; the automatic filter is the stated exception (꼴드, 2026-11-11).**
  People never look into invite rooms ahead of a report. The automatic strict filter (host-PC chat filter, server
  check on signs/books) runs in every room. Rule wording: "사람은 초방을 들여다보지 않는다. 아동 대상 성범죄·마약·사기
  문구 자동 필터만 모든 방에 적용된다." Public texts no longer spell this out (꼴드, 2026-11-15; see
  `operations-policy/references/decisions.md`, "Player-facing texts"). Invite rooms are logged (skill `policy-logging`) and handled when someone
  reports from outside.
- **"Allow broadcast" (꼴드, 2026-11-11):** a room with it on tells joiners on entry that they may appear on a stream;
  streaming covertly in a broadcast-disallowed room is a report reason. The entry notice is not built yet.
- **Actions and reports in the public rules (꼴드, 2026-11-11):** the rules list the violation reasons, the kinds of
  action and the appeal channel; sanction numbers come after some time in operation. Players report and ask through
  the official Discord server; courts, agencies and other legal requests use email (address and channel not set yet).
  Warnings and sanctions are shown both on Discord and inside the client. False reports are judged case by case,
  from a warning up to a ban at most (the code still bans every reporter on a "false" decision; server change
  pending).
- **Money inside invite rooms (Q09, 꼴드 2026-11-15):** trading accounts or in-game goods for real money is banned
  in every room, invite rooms included; the draft's "allow private settlement" was not adopted. Invite rooms are
  still handled only on report.
- **Swearing, hate and sexual harassment in public rooms (꼴드 2026-11-15, widened 2026-12-12):** public rooms ban
  swearing in chat, signs and books, hateful speech and incitement, and sexual harassment (the last two in whispers
  too). The writer is responsible; the host only for their own text and the room settings. Invite rooms: swearing is
  the host's call. Details: `operations-policy/references/decisions.md`, "Rules remake".
- **Brokerage principle (2026-12-09):** the public list is a brokerage platform. In every room, operators act only on
  crimes and service abuse (terms 3-1) plus the public-room rules of section 4; harassment, griefing, spam, cheats and
  the host's own kicks/bans are the host's (3-2). Cheats get a global ban only when one account is caught in several
  rooms. The AI rule book follows the same scope. Details: `operations-policy/references/decisions.md`.
  Refined 2026-12-12: the host's room rules (3-2) are defaults the host may change, except sexual harassment and
  cheats; sexual harassment in public rooms is an operator matter (4-3).
- Never present a user report as an automatic sanction; reports are signals for the admin (AGENTS.md).

## Code today
- Public-listing removal comes only from things the room's own host produces; visitor content and reports raise
  admin signals only. `autoRestrict` (strict chat hit -> 48h nohost+nopublic) is the one automatic sanction.
  See `operations-policy/references/enforced-today.md`.
- The automatic strict checks also run in invite rooms: a host-PC chat filter hit is dropped and auto-reported (it
  can lead to `autoRestrict`), and signs/books are checked by the server (`enforced-today.md`, Rooms).
- Money/donation solicitation already has a keyword rule (server: `server/mc-signaling/cmd/server/`):
  tag `금전유도` for demand/condition phrases (후원해야, 후원자만, 랭크판매, vip판매 ...) and a weak `후원언급` tag that only
  raises admin priority (`triage.go:30-35`). `금전유도` is in `titleBlockTags`, so a public room whose title has
  those phrases is kept off the list automatically (`titleViolation`, `triage.go:204-206`; logged at
  `rendezvous.go:964`). Reports have a `money` category (`report.go:40`). Tests: `triage_money_test.go`.
- Removing or sanctioning a donation server itself is still a manual operator action (D5). The meeting did not
  decide this; on 2026-11-05 꼴드 decided the automatic title block should become an admin alert. The server change is
  카이트's, so until it lands the code still delists automatically; do not widen it.

## Do not decide (open)
- Which sanction ladder, thresholds or SLA numbers apply (draft only).
