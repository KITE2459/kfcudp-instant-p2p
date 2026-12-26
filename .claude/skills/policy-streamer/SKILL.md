---
name: policy-streamer
description: Use before changing streamer roles, the relay-only (중계 통신 강제) default and its popup, the streamer channel tag, in-room kick/ban powers, permission grades, Chzzk/YouTube linking, or live-only powers. States the decided streamer rules (meeting 2026-10-25..11-04), code today, and open items.
---

# Streamer policy (스트리머 정책)

Decided in the meeting of 2026-10-25..11-04. Mod-side code: skill `signaling-client`. Server: `signaling-server`.

## Decided
- **Grades: 4 only** - developer, supporter, streamer, normal. Do not add more.
- **Maker room tag is not a grade (owner, 2026-11-22):** hosts holding the Discord role chosen in warden
  (`/설정 공식역할`, server field `official`) get a `Maker` tag next to their public room title ("Maker 등급 유저가 만든 공방").
  It is never shown on player names, chat or name tags. It is given on application after operators check self-made work, and
  to the 1st-place 공방잼 team's representative; it has no end date and is revoked for terms 3-1/section-4 breaks, a Discord
  ban or fraud in the event it came from. Its one perk (2026-12-26): a Maker may receive donations in their own public rooms
  under the Minecraft EULA, and a confirmed EULA violation also means a permanent ban
  (`operations-policy/references/decisions.md`, "Rules remake, second pass").
- **Relay-only default (D2):** streamers get 중계 통신 강제 ON by default, once at client start, with a notice popup
  on connect. The popup's "don't show again" button must be the large one. It is not system-enforced: the user turns
  it off themselves. Warn that turning it off can leak their IP. Never assume players or streamers live in Korea.
- **Streamer powers (kick/ban) only inside servers that allow broadcast AND carry that streamer's tag.**
- **Streamer tag is its own option**, separate from the existing 5 free tag slots, with its own channel-identifier
  input. Pick the streamer by **channel name**, never by Minecraft nickname (`l1l1l1` confusion). "All allowed" is
  the tag "전체(normal)".
- Terms: channel name; tag (free text); streamer tag (list of broadcast-allowed streamers).
- **Channel-name refresh has no polling:** refresh when the streamer connects to the client ("trigger lookup").
- Channel cap: keep the current structure.
- Only Chzzk is linked. YouTube is not planned for now (channel-trading risk, effort).

## Code today (1.5.2, test server only)
- Powers need "allow broadcast" plus a room streamer channel tag equal to the streamer's Chzzk channel name in the
  signed roles list. Manually listed streamers have no name, so no in-room powers.
- Relay default is still applied once per config with a toast at client start (`StreamerRelay`). Since 2026-11-10 the D2
  popup exists too: `gui/safety/RelayNoticeScreen` opens for a streamer account **every time** it joins a `quic.` room
  (`ConnectScreenMixin`) or opens a room (`room/RoomHosting.startCustomRoom`). On: notice + [Continue]/[Cancel]; off: IP
  warning + [Turn on and continue]/[Continue as is]; a large "don't show again" button below continues as is. Esc
  cancels the join/open. Roles not loaded yet = not a streamer = no popup.
- "Don't show again" scope (former open item B3), decided by 꼴드 2026-11-10: **per Minecraft account, stored only on
  this PC** (`settings.json` `relayNoticeHidden`, `P2PConfig.hideRelayNotice`), never sent to the server.
- Streamer search for the streamer tag (`StreamerSearch` → server `GET /api/v1/streamers/search?q=`) only finds
  linked Chzzk channels with ≥1000 followers that are not blocked; other channels are typed in by hand.
- Streamer role is granted automatically at 1000 Chzzk followers.

## Do not decide (open)
- Live-only powers (D10): depends on 꼴드's Chzzk live-status analysis (Chzzk has a "stream started" API per 카이트;
  unverified). Do not implement either side.
- YouTube linking and its criteria (draft: 10k subscribers, 2+ own videos excluding intro, upload in last month,
  manual review).
- Automatic streamer tagging and the final shape of the "allow broadcast" option. Already decided (꼴드, 2026-11-11):
  joiners are told on entry that a broadcast-allowed room may appear on a stream, and covert streaming in a
  broadcast-disallowed room is a report reason (skill `policy-public-room`).
- Manual approval cohort vs automatic enrolment (Q08).
