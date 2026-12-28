# What the code enforces today (verified 2026-11-03, updated for 1.5.2 on 2026-11-04)

Paths: `S/` = `server/mc-signaling/cmd/server/` (the only server source; the separate production copy `server/prod/` was
removed on 2026-11-20 — production runs whichever commit the server-deploy workflow last installed there), `M/` = `src/fabric/java/kfc/udp/client/`.
Keep these behaviours unless a recorded decision changes them. Implementation details are in the `signaling-server`
and `signaling-client` skills.

## Logging and retention
- The host event log is sent from every mod room, public and invite alike, while a room is open
  (`M/hostlog/HostEventLog.java:53,82`, gate `core.room.HostRoom.isRoomActive()`). The server keeps it 30 days
  (`S/hostlog.go:34`), at most 600k rows and 30k per room (`S/hostlog.go:32-33`, raised from 150k/8k for chat by
  꼴드 on 2026-11-21).
- The server journal (who hosted and joined, when) is kept 30 days (`S/journal.go:36`). It stores room codes and IP
  addresses as they are (review B, G11).
- Reports are kept 30 days (`S/report.go:24`); rows held as evidence survive retention (see the `signaling-server`
  skill, reports and evidence).
- Chat is not streamed to the server. It travels only with a report (the reporter's context and Mojang-signed proofs)
  or in the host's answer to a report cross-check. D3's chat logging is therefore only partly implemented.

## Reports, sanctions and automatic actions
- A report never sanctions anyone by itself. The one automatic sanction is `autoRestrict`: when `triageStrict` finds
  an unambiguous hit in signature-verified chat, the target gets nohost + nopublic for 48 hours plus an evidence hold.
  It is never an account ban and is released when the admin dismisses, marks false or pardons
  (`S/triage.go:241,244`, `S/report.go:915-930`).
- Public-listing removal comes only from things the room's own host produces (title screen, ghost probe, heartbeat,
  `nopublic` sanction, strict content written by the host). Visitor content and reports only raise admin signals
  (`S/quarantine.go:101` `listBlockLocked`, `:69` `noteRoomSignal`, `:291` `reportQuorumSignal`).
- Other automatic protections (rate limits, IP cut-off for abusive clients, 10-minute account cooldowns, host-side
  ChatShield/ChatGuard) are described in the `signaling-server` skill (`references/dos-and-abuse.md`, `audits.md`).

## Consent
- Consent is enforced by the server at the rendezvous: without a consent record of at least the minimum revision the
  host/join is refused with 403 `need-consent-host|join` (`S/consent.go:121-136`).
- The server minimum is `-consent-min-rev`, default 2 (`S/consent.go:123`, `S/main.go:97`); the client dialog is
  revision 4 since 2026-11-15 (`M/gui/consent/PublicConsent.java:38`, revision 3 before). The server therefore still accepts revision-2 and -3 consents until the minimum is raised at the launch.

## Streamers
- The streamer role is granted automatically to Chzzk-linked accounts whose channel has at least 1000 followers and is
  not blocked, and merged into the signed roles list (`S/chzzk.go:24,38`, `S/roles.go:33,115`). Manual streamer
  entries are edited by hand in `roles.json` with no validation, approval or audit (review B, G15).
- Relay-only default (D2): checked when the client starts and after a Chzzk link; applied once per config (a stored
  "done" flag), turns relay-only on with a toast, and is not forced again after the user turns it off
  (`M/streamer/StreamerRelay.java:28-41`).
- In-room streamer powers (1.5.2) need both the room's "allow broadcast" flag and a room streamer channel tag equal to the
  streamer's Chzzk channel name from the signed roles response (`streamerNames`). Manually listed streamers have no name
  and therefore no in-room powers (`M/moderation/ExpelManager.java:190,195,198-199,328-329`, `S/roles.go:34-36,120`,
  `S/chzzk.go:528`). The server side is on the test server only. Live status is still not checked: D10 is not
  implemented. Details: skill `signaling-client`, streamer channel tag.

## Rooms
- Invite codes are generated on the host with `java.util.Random` (`core.room.HostRoom.generateCode`).
  The server checks the format and that the host owns the code, not how random it is.
- While a mod room is open the host forces signed chat and blocks the server `transfer` packet
  (`M/mixin/chat/SecureChatMixin.java`, `M/mixin/routing/TransferBlockMixin.java`); host-side `ChatShield` and `ChatGuard` filter
  and rate-limit chat (`core.chatguard.ChatShield`, `core.chatguard.ChatGate`).
- The automatic strict checks run in every mod room, invite rooms included (verified 2026-11-11; the D11 exception).
  `ChatGate.applies` = a mod room is active and not the host. A chat line that hits `ChatShield` (child /
  illegal) is not delivered, the host is told, and the signed message goes to the server as an automatic `illegal`
  report (`ChatGate.shieldDrop`, `ReportClient.submitShield`); a command that hits (/msg etc.) is dropped but not
  reported, since it has no signature. The server runs `triageStrict` on every non-title report and calls
  `autoRestrict` on a hit, with no room-type check (`S/report.go:588-592,662-664`). Signs and books in the host event
  log of either room type go through `hostEventCriminal`: the host's own text quarantines the room, a visitor's text
  only raises an admin signal (`S/hostlog.go:331,367-379`). The one-message-per-second chat limit applies only in
  public rooms (`ChatGate.allowDelivery`, `isActivePublicRoom()`).

## Admin access
- Requests from loopback without proxy headers are allowed with no login (`S/auth.go:36-39,64-74`). Remote requests
  pass only with the shared `-api-password` or `-api-token` (`S/auth.go:15-20,40-53`); no deploy script sets either.
- Admin actions are appended to `admin-audit.jsonl` (`S/guard.go:257`, `S/main.go:166`) without a per-person identity.
- Caddy 404 lists differ between the two Caddy deploy scripts in `server/`: the current one lacks `/api/v1/cooldowns`, and
  the older production copy lacks most admin paths. This is not an open door while no shared
  credential is set, but the live server's settings must be checked.

**1.11.1 (2026-12-28):** `/api/v1/roles` gives `streamerNames` only for the requester's own UUID (token); for everyone else it gives `streamerNameKeys` (uuid→SHA-256 of the normalized name; mod `Roles.isNamedIn` = server `streamerNameHash`, same fixed value in both tests). Never return other players' channel names. Streamer search matches channel names only, never ids (partial name matches are allowed by the owner).
