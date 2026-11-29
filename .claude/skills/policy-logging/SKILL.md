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

- **Chat and whispers are collected in public and invite rooms alike (꼴드, 2026-11-20**, widening the 2026-11-14
  public-only decision) into the host event log, kept 30 days. The AI pre-detection agent still sees only public-room
  stretches, pseudonymised (D11). Terms 5-1/5-3 and consent p1 name it in the shortest form (꼴드: "최대한 요약해서",
  to avoid backlash); `PublicConsent.REV` stays 4 because REV 4 is not released yet. Judged lines are also kept 30 days
  as pseudonymised training excerpts for the in-house ML model (꼴드, 2026-11-14); the terms do not name that
  training purpose yet.

## Code today (see `operations-policy/references/enforced-today.md`)
- Host event log is uploaded from every mod room, public or invite (`HostEventLog.java`, gate `isRoomActive()`);
  server keeps 30 days / 600k rows (30k per room). So "extend logging to invite rooms" is already true for events; confirm what is
  still missing before building (카이트's task).
- Chat is streamed by the host mod into the host event log: every delivered or ChatGuard-blocked line as kind `chat`
  (`msg`, `blocked`) from `mixin/chat/ChatGuardMixin` → `HostEventLog.chat` (120 lines/min), and whisper bodies as
  `cmd` args (256 chars). Server: `hostlog.go` `cleanHostEvent`, `hostLogPerMin` 240; AI windows: `aiwindow.go`
  `aiEventLine` (public rooms only; whispers become `whisper` lines, ChatGuard-blocked chat is marked). Pseudonymised public
  windows can be exported from the server shell for offline evaluation (`aiexport.go`, audit `ai-export`); the export file is
  kept like training excerpts (30 days, outside every repo). Reports still carry the reporter's own chat separately. Caps were raised for chat on 2026-11-21
  (꼴드): 600k rows (~180MB file, similar RAM) and 30k per room; a room over its cap +10% drops its oldest rows in
  one pass. A room chatting more than ~1,000 lines a day can still lose rows before 30 days.
- Public-room daily metrics (꼴드, 2026-11-23/24/25): per-host daily counts for public rooms only (peak-time users, condition 1,
  6-hour-window average/max concurrency, room codes), frozen daily into `roomstats.json` and kept 30 days like the journal; no IP or nickname, not
  in backups (`roomstats.go`, skill `signaling-server`).
- **Server adapters (Fabric dedicated server, Paper, Velocity; 2026-11-29)** write the same host event log as the client mod: one shared `core.hostlog.HostEventLog`. Paper and Fabric servers have every kind (Fabric: Fabric API events + the common mixins in `mixin/common`, command log = `ServerCommandLogMixin`, server only). Anvil has no runtime test on servers. Bugs found on the way: the client's block-place mixin was never registered (so block placing was never counted), and book edits were compared before the server applied them (so books were never logged) - both fixed. Behind Velocity the backend only forwards its events to the proxy (plugin message `instant-p2p:hostlog`); the proxy alone holds the host connection, heartbeats, join/leave and the upload (one hash chain). Verified end to end on the test server for Paper (standalone and behind Velocity), Fabric (standalone and behind Velocity).
- The forged-data mark is not confirmed in the code - check before claiming it exists.

## Do not decide (open)
- Narrower logging, content off by default, consent first, retention numbers, pseudonymised room codes (draft only). The one
  retention number decided so far outside the meeting: the public-room daily metrics keep 30 days (꼴드, 2026-11-24).
- The lawyer check of the D4′ wording (Q13). D4′ itself is decided (above).
- Never log or show a peer's real IP (AGENTS.md hard rule).
