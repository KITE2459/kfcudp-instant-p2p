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
- **Outside reports / legal problems (D4′, 꼴드 2026-11-11, replacing the meeting's "provide the logs"):** outside
  reports, including crimes in invite rooms, are received. Logs go out only on a lawful request from a court or an
  investigative agency, within the scope it covers; private reporters get no IPs, records or chat. No proactive human
  checks of invite rooms; the automatic strict filter is the one exception (skill `policy-public-room`).

- **Public-room chat and whispers are collected (꼴드, 2026-11-14)** for the AI pre-detection agent, kept 30 days,
  sent to the model only pseudonymised. Invite-room chat is unchanged. Not built yet; the consent text must be revised
  first (`operations-policy/references/decisions.md`, "AI pre-detection"). Judged lines are also kept 30 days
  as pseudonymised training excerpts for the in-house ML model (꼴드, 2026-11-14); the consent must name that purpose.

## Code today (see `operations-policy/references/enforced-today.md`)
- Host event log is uploaded from every mod room, public or invite (`HostEventLog.java`, gate `isRoomActive()`);
  server keeps 30 days / 150k rows. So "extend logging to invite rooms" is already true for events; confirm what is
  still missing before building (카이트's task).
- Chat is NOT streamed; it travels only with a report or a host cross-check answer. The "log chat" decision is only
  partly implemented.
- The forged-data mark is not confirmed in the code - check before claiming it exists.

## Do not decide (open)
- Narrower logging, content off by default, consent first, retention numbers, pseudonymised room codes (draft only).
- The lawyer check of the D4′ wording (Q13). D4′ itself is decided (above).
- Never log or show a peer's real IP (AGENTS.md hard rule).
