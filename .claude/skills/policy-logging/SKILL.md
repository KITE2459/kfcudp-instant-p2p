---
name: policy-logging
description: Use before changing what is logged, uploaded, retained or handed over - host event log, journal, report evidence, chat/sign/book capture, invite-room logging, forged-data marks, or giving logs to outsiders. States the decided logging rules (meeting 2026-10-25..11-04), what the code does today, and what is still open.
---

# Logging policy (로깅 정책)

Decided by 꼴드 and 카이트 in the meeting of 2026-10-25..11-04 (`meeting-새로운-행성-지배자들의-모임-20261025-0100.md`,
local, gitignored). Broader context: skill `operations-policy`. Server details: skill `signaling-server`.

## Decided
- **Monitoring is not logging.** Monitoring = watching in real time and punishing. Logging = backing up user
  actions in separate files. The service does logging only; no real-time human monitoring to punish people (D4).
- **Public (공방) and invite (초방) rooms are logged the same way.** Announce it plainly: "if you play multiplayer
  with this mod, your actions are logged".
- **Logged:** chat, signs, books, and every action measurable on the host side.
- **Host-measured data can be forged** (hard to do, impossible to prevent). Logs must carry a "possibly forged" mark
  on host-derived records; operators keep that in mind when reading them.
- **Why:** protection in later legal disputes (the operators must not carry the blame alone).
- **Outside reports / legal problems:** when a crime in an invite room is reported from outside, provide the logs.
  No proactive checking of invite rooms.

## Code today (see `operations-policy/references/enforced-today.md`)
- Host event log is uploaded from every mod room, public or invite (`HostEventLog.java`, gate `isRoomActive()`);
  server keeps 30 days / 150k rows. So "extend logging to invite rooms" is already true for events; confirm what is
  still missing before building (카이트's task).
- Chat is NOT streamed; it travels only with a report or a host cross-check answer. The "log chat" decision is only
  partly implemented.
- The forged-data mark is not confirmed in the code - check before claiming it exists.

## Do not decide (open)
- Narrower logging, content off by default, consent first, retention numbers, pseudonymised room codes (draft only).
- D4′ (hand over only what a lawful agency request covers). Needs 꼴드/카이트 and a lawyer check.
- Never log or show a peer's real IP (AGENTS.md hard rule).
