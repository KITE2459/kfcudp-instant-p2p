# Decided rules

Source: meeting notes 2026-10-25..29, summarised in `temp-docs/meeting.md:11-22` (local). Each entry separates what
was decided from what was left open. "Code today" points to `enforced-today.md`.

## D1 - opening date and ownership (`meeting.md:11`)
- Decided: opening target 2026-11-07. The admin tool improvement is 꼴드's; SQL/data-storage work can be requested
  from 카이트.
- Note: the meeting saw the client as finished; review B found several client behaviours that still differ from the
  drafts, so "finished" is not a reason to skip checks.
- Later (2026-11-05, 꼴드): the opening is postponed by one week from 2026-11-07.

## D2 - relay default for streamers (`meeting.md:12`)
- Decided: accounts registered as streamers get "중계 통신 강제" (relay only) turned ON by default with a notice. It is
  not system-enforced: the user can turn it off. The check runs when the client starts and when the streamer link is
  confirmed. Do not assume Korean residence.
- Open: the scope of "don't show again", and whether every Chzzk-linked account counts as a streamer here.
- Code today: applied once per config, see `enforced-today.md` (Streamers).
- Later (2026-11-05, 꼴드): 꼴드 builds the notice popup as part of the room-creation UI rework.

## D3 - logging (`meeting.md:13`)
- Decided: log both public and invite rooms. Scope: chat, signs, books and everything measurable on the host side.
  Host-side records can be forged, so they must be marked as such. Purpose: protection in later legal disputes.
- Open: the draft (`05_개인정보_로그_정책.md`) proposes narrowing this (closed event list, content off by default,
  consent first). Not approved.
- Code today: content events from every room are uploaded; chat only travels with reports. See `enforced-today.md`.

## D4 - no real-time monitoring (`meeting.md:14`)
- Decided: no real-time monitoring to watch and punish people. Logging (backing up activity to separate files) is
  done. When a crime in an invite room is reported from outside, cooperate by submitting logs. The stated policy at
  the meeting was to submit all logs when there is a legal problem.
- Open: D4′ (submit only what a lawful agency request covers, nothing to private reporters) is a proposed change and
  is not approved.

## D5 - donation-purpose servers (`meeting.md:15`)
- Decided: public rooms run to collect donations (a public room kept open 24 hours taking donations, "병어서버") are
  blocked. The action is manual (they can rename the room). AI-assisted donation monitoring is to be trialled, and
  extended to grooming/profanity detection if it works. Being online 24 hours alone is not a violation.
- The for-profit ban covers donations, payments, paid entry and inducing text or links in public rooms; its basis is
  this service's own terms, not a claim that Mojang's rules are broken.
- Later owner decision (2026-11-05, 꼴드): detection is done by a custom agent that uses the Claude API; a person
  takes every action. The existing automatic delisting of public-room titles tagged `금전유도` is to become an admin
  alert as well. The server code is 카이트's, so change it together with him; until then the code still delists
  automatically.

## D6 - automatic detection scope (`meeting.md:16`)
- Decided (as the current scope, owned by 카이트): public-room title profanity detection and chat grooming detection,
  based on Korean patterns, no LLM. Profanity handling stays flexible because some streamers swear in chat; a room
  option at creation is being considered.

## D7 - infrastructure (`meeting.md:17`)
- Decided: P2P relay runs only on our own relay server; early bot attacks are absorbed by capacity; a per-user bandwidth
  limit is already in place.

## D8 - admin tool access (`meeting.md:18`)
- Decided (state at the meeting): the tool had no login, the server port is not exposed, access was by SSH key tunnel.
  Goal: 꼴드 adds a login so every action can be traced to a person.
- Later owner decision (2026-10-29, also in `AGENTS.md` hard rules): the admin tool is a website reached directly from
  the internet. Never propose or consider Tailscale or VPNs.
- Later owner decision (2026-11-05, 꼴드): operators sign in with Discord OAuth; only members holding the maintainer
  role in the official Discord server get in, and a Google Authenticator (TOTP) code is required as a second factor.
  Deployment extends the existing pipeline and is not part of this step.
- Open: RBAC (whether maintainers get different powers), what opens first on the internet site, TOTP recovery (see
  `open-decisions.md`).

## D9 - deployment (`meeting.md:19`)
- Decided: source changes are committed; deploying to the relay server needs the server key; there are two push tools
  (production and test); deploy to the test server first; GitHub automatic deployment is being considered.
- Open: changing how keys are handed over (public-key exchange instead of sharing a private key).

## D10 - streamer powers only while live (`meeting.md:20`)
- Open as a whole: whether streamer admin powers should work only while the streamer is live, and whether Chzzk live
  status can be detected.
- Code today (1.5.2): powers need "allow broadcast" plus the room's streamer channel tag matching the streamer's Chzzk
  channel name; live status is still not checked.

## D11 - public vs invite rooms (`meeting.md:21`)
- Decided: keep the public-room policies (no donation/for-profit servers, automatic detection). Invite rooms: logging
  plus cooperation when someone reports from outside.
- Open: whether money trading inside invite rooms is banned.

## D12 - 꼴드's task list (`meeting.md:22`)
- Decided tasks: rulebook, admin tool improvement, a public-server showcase channel, managing public-room chat and
  usage, telling the external stakeholder that operators and an abuse-handling structure are being set up.
- Open: an automatic pipeline that searches for harmful structures.
