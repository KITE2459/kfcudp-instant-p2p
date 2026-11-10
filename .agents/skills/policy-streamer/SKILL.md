---
name: policy-streamer
description: Use before changing streamer roles, the relay-only (중계 통신 강제) default and its popup, the streamer channel tag, in-room kick/ban powers, permission grades, Chzzk/YouTube linking, or live-only powers. States the decided streamer rules (meeting 2026-10-25..11-04), code today, and open items.
---

# Streamer policy (스트리머 정책)

Decided in the meeting of 2026-10-25..11-04. Mod-side code: skill `signaling-client`. Server: `signaling-server`.

## Decided
- **Grades: 4 only** - developer, supporter, streamer, normal. Do not add more.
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
- Relay default is applied once per config with a toast, not a popup; no "don't show again" button exists. This is a
  gap against the decision; 꼴드 builds the popup with the room-creation UI rework (2026-11-05).
- Streamer role is granted automatically at 1000 Chzzk followers.

## Do not decide (open)
- Live-only powers (D10): depends on 꼴드's Chzzk live-status analysis (Chzzk has a "stream started" API per 카이트;
  unverified). Do not implement either side.
- YouTube linking and its criteria (draft: 10k subscribers, 2+ own videos excluding intro, upload in last month,
  manual review).
- Automatic streamer tagging and the final shape of the "allow broadcast" option.
- Manual approval cohort vs automatic enrolment (Q08).
