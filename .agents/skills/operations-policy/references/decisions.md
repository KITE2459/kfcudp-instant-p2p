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
- "Don't show again" scope, decided by 꼴드 2026-11-10: per Minecraft account, stored only on the player's PC.
- Open: whether every Chzzk-linked account counts as a streamer here.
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
- Later owner decision (2026-11-11, 꼴드, as the operations owner): D4′ replaces the meeting's "submit all logs".
  Logs go out only on a lawful request from a court or an investigative agency, and only within the scope that
  request covers. Private reporters (victims, informants, press) get no IPs, records or chat; their reports are still
  received. The shipped consent text already promises this (`public_consent.p4`: "수사기관의 적법한 요청에만
  제공해요"). Still open: the lawyer check of the wording (Q13).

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
- Later owner decision (2026-11-11, 꼴드): where the public-room for-profit line runs. Banned: tying money to entry
  or to anything in the room (paid entry, donor-only rooms, items, permissions or ranks for donations) and asking for
  donations in room titles, signs or chat. Allowed: the donations a streamer normally receives on the streaming
  platform, and thanking donors. This is the same split the server already makes between `금전유도` (demand or
  condition phrases) and the weak `후원언급` tag (admin priority only). The action stays manual.
- Later owner decision (2026-12-26, goldfrosch account): Makers are an exception. A Maker may receive donations in their
  own public rooms as long as the Minecraft EULA and usage guidelines are followed; a confirmed violation means the Maker
  title is revoked and the account is permanently banned. See "Rules remake, second pass".

## D6 - automatic detection scope (`meeting.md:16`)
- Decided (as the current scope, owned by 카이트): public-room title profanity detection and chat grooming detection,
  based on Korean patterns, no LLM. Profanity handling stays flexible because some streamers swear in chat; a room
  option at creation is being considered.
- Later owner decision (2026-11-11, 꼴드): the chat scope is the automatic strict filter for child-targeted sexual
  approaches, drug deals and scams, in every room (see D11).
- Later owner decision (2026-11-11, 꼴드): the title rule is all 12 tags the code delists for (욕설, 혐오, 성적,
  성착취의심, 약물거래, 사기·재화, 개인정보, 성적접근, 초대링크, 외부링크, IP노출, 금전유도), not profanity alone. For
  `금전유도` the action stays as decided on 2026-11-05 under D5: an admin alert and a person acts, not automatic
  delisting (server change pending with 카이트).
- Later owner decision (2026-11-15, 꼴드, while writing the player rules): hate incitement is banned in public
  rooms only; invite rooms are not covered by this rule. General chat profanity stays flexible as above.
- Later owner decision (2026-12-12, goldfrosch account, rules remake): swearing is banned in public rooms (chat, signs,
  books), which replaces the flexible handling of chat profanity there. Hate rules widen from incitement to hateful
  speech, and hateful speech and sexual harassment count in whispers too. Swearing in invite rooms is the host's call.
  See "Rules remake".
- Later owner decision (2026-12-26, goldfrosch account): general swearing in public rooms is the host's call again - banned
  by default, the host may allow it. Hateful speech and sexual harassment stay with operators, whispers included, and
  titles still ban swearing. See "Rules remake, second pass".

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
- Was open until 2026-11-15: whether money trading inside invite rooms is banned (settled below).
- Later owner decision (2026-11-11, 꼴드): a stated exception to "invite rooms are not checked". People never look
  into invite rooms ahead of a report, but the automatic strict checks run in every room, invite rooms included: the
  host-PC chat filter (child-targeted sexual approaches, drug deals, scams), which drops the message and files an
  automatic report that can lead to `autoRestrict`, and the server's strict check on signs and books (code:
  `enforced-today.md`, Rooms). The rules state it as: "사람은 초방을 들여다보지 않는다. 아동 대상 성범죄·마약·사기
  문구 자동 필터만 모든 방에 적용된다."
- Later owner decision (2026-11-15, 꼴드, while writing the player rules): trading accounts or in-game goods for
  real money is banned in every room, invite rooms included (Q09). The draft's "allow private settlement" was not
  adopted. Invite rooms are still not checked ahead of a report; such cases are handled when reported.

## D12 - 꼴드's task list (`meeting.md:22`)
- Decided tasks: rulebook, admin tool improvement, a public-server showcase channel, managing public-room chat and
  usage, telling the external stakeholder that operators and an abuse-handling structure are being set up.
- Open: an automatic pipeline that searches for harmful structures.

## Player rules and terms in the mod (2026-11-15, 꼴드)
- The player rules and terms are shown inside the mod instead of Discord: a full-text screen (`gui/consent/TermsScreen`) opened from
  the consent dialog ([전문 보기]), the room list bottom row (book icon) and the wizard confirm step ([약관 보기]). Design:
  `약관 화면 시안 v1.html` (repo root, untracked), approved as recommended (table of contents on, button in the consent
  dialog, book icon).
- Consent moments stay as they are: first entry to the Create Room screen or the room list, every room type.
- New launch: every account agrees again — consent REV 4 in the client, and the server `-consent-min-rev` raised to 4 with
  the release (카이트's deploy step).
- Wording: plain language built around one promise — records are collected but operators never use them privately — and no
  legal phrasing. The five 【…】 blanks in the text (date, operator, channel, email, invite link) are left for now and must
  be filled before release.

## AI pre-detection in public rooms (2026-11-14, 꼴드)
Owner decisions for the Claude-API detection agent of D5 (design draft: `temp-docs/AI감지_설계_초안_20261114.md`, local).
- Public-room chat is collected (settles Q12 for public rooms), whispers included (`/msg`, `/tell`, `/w` bodies).
  Invite rooms are unchanged. Retention: 30 days, the same as the host event log.
- The agent runs as a separate worker on its own deployment; the signaling server only serves pseudonymised windows
  and stores the results. No IP, UUID or room code goes to the model.
- Detection does not need to be real time: hourly or daily batches are fine. Budget: about 60 USD a month.
- Content goes to Anthropic only pseudonymised, and the agent runs in shadow mode (no alerts) until the consent text
  is revised and the Q13 legal check is done.
- AI results are review requests for operators, never automatic actions (D5, 2026-11-05).
- Approach: hybrid. An in-house ML model (same family as the report triage model) scores every window first; the LLM
  sees only what it flags, wide pre-signals for context rules, and a random sample. Operator decisions (gold) and
  high-confidence LLM verdicts (silver) retrain the ML model periodically, so LLM volume falls over time.
- Training data: judged lines are kept as pseudonymised excerpts in a separate store (no UUID, IP, room code or
  original nickname; contact details masked) for 30 days, the same as chat (꼴드, 2026-11-14). LLM verdicts may be
  used as training labels (꼴드, 2026-11-14); Anthropic's commercial terms give outputs to the customer (section B)
  and forbid only training competing AI models (D.4), checked 2026-11-14.
- Code today: on main since 2026-11-14 (not deployed) the server serves pseudonymised public-room
  windows from existing data (titles, signs, books, commands), stores worker flags and operator labels, and the admin
  web has the "AI 검토" screen (skill `signaling-server`, admin-and-ops). Chat/whisper collection was built on
  2026-11-20 (host event log kind `chat`, whisper bodies in `cmd`; public and invite rooms, 꼴드 2026-11-20; AI windows
  public only) together with the short terms/consent wording (terms 5-1/5-3, `public_consent.p1`). Not built: the
  production worker (only the local test kit `server/ai-worker/`), the ML model.
- Later (agent-observed 2026-12-09): the worker runs on test and production in claude mode (shadow) since mid-November. The ML
  prefilter was built on 2026-12-09 (`server/ai-worker/prefilter.py`) from the production export: of 669 flags, 424 were rules
  now left to hosts and 88 of the 104 operator "no" labels were on those; no operator "ok" label existed yet. It is not
  switched on: the sample rate and the graduation bar are still open (`open-decisions.md`, "Raised 2026-11-14").

## Public-room rules discussion (2026-11-11, 꼴드)
Owner decisions from organizing the public-room terms and rules. Items 1-3 of that discussion are recorded above under
D4, D5, D6 and D11.
- "Allow broadcast": a room with it on tells joiners on entry that they may appear on a stream. Streaming covertly in
  a broadcast-disallowed room is a report reason. Code today: no such entry notice yet; the only related client text
  is `join_broadcast_warning` ("방송 비허용 방입니다. 접속하시겠습니까?").
- What the public rules say about actions: the violation reasons, the kinds of action and the appeal channel.
  Sanction numbers (durations, thresholds) are set after some time in operation; draft numbers stay drafts.
- Report channels: players report and ask through the official Discord server; courts, investigative agencies and
  other legal requests use an email address. Not set yet: the address, the Discord channel and the operator's name in
  the terms. Later (2026-11-15, 꼴드): operator name Team.GB, effective date 2026-11-15; the player contact is the official Discord invite https://discord.gg/q4D3BjGSKy (no specific channel); there is no legal-request email yet, so the terms leave it out. The `no-public` refusal still says only "공지된 운영 채널".
- False reports: judged case by case, since a report can be an honest mistake. The response runs from a warning up to
  a ban at most; nobody is banned just for being one of the reporters. Code today: deciding "false" bans every
  reporter with an open report on that target (`S/report.go:784-793`); changing it is server work for 카이트, and
  the admin-web decision options follow it.
- Warning and sanction notices: shown both on Discord and inside the client (for example, the client says the player
  was banned). Code today: the client shows a refusal with the end time only when a sanctioned account tries to
  connect or open a room (`err.reject.banned`, `no-host-perm`, `no-public`, `msg.host_restricted`); there is no
  warning notice, the refusal texts point to "공지된 운영 채널", and nothing links a Minecraft account to a Discord
  account, so how a Discord notice reaches a player is open.

## Player-facing texts (2026-11-15, 꼴드)
- The consent dialog is one short page. Player-facing consent and terms texts state the bans, say that operators act on
  crimes, and keep the plain promise about records; they do not describe how detection works: where checks run, what
  is not collected (for example chat outside reports), that host records can be forged, how invite rooms are or are not
  checked, automatic restriction lengths, technical conditions for the public list. Reason (꼴드): four pages hurt
  accessibility, the detail can scare players, and it shows offenders how to evade. This replaces the 2026-11-11
  public wording of the invite-room exception ("사람은 초방을 들여다보지 않는다 …"); the exception itself (D11) is unchanged.
- Code today: `ConsentStore.REV` 4 with one page (`public_consent.p1`); the full text is
  `assets/instant-p2p/terms/<lang>.txt`, shown by `gui/consent/TermsScreen`.
- Later the same day (꼴드): the consent page itself does not name crimes. Writing "don't commit crimes" on the main
  page can pull attention toward them (the "don't think of an elephant" effect), so the page uses an indirect line
  (help keep the place safe; operators help too) and the direct bans stay in the rules text only.
- 2026-11-21 (꼴드): the rules text must tell players to follow the Minecraft EULA and Mojang's usage guidelines.
  We do not accept donations ourselves, but complying with the EULA is the baseline for every room. Code today: terms
  3-1 rule 11 in `terms/<lang>.txt` (section 3 rule 15 before v1.1); the 4-2 note says the donation ban is a mod rule and EULA compliance is
  required separately. The short consent page is unchanged, so `ConsentStore.REV` was not bumped.
- 2026-11-22 (owner request in a coding session; 꼴드 to confirm the wording): the rules text says hacks, cheat mods,
  macros, auto-clickers, X-ray and similar unfair-advantage tools are allowed only when the host of that room (public or
  invite) permits them, and that using them without permission can lead to a global ban (every room of the mod). Code
  today: terms 3-2 rule 17 in `terms/<lang>.txt` (rule 16 before 2.0). It is a possible operator action, not an automatic sanction; no
  cheat detection exists. The short consent page is unchanged, so `ConsentStore.REV` was not bumped.
- 2026-11-22 (owner, coding session): the Discord-role room mark is a separate `Maker` tag, not a fifth grade. It is shown only
  next to the public room title in the room list ("Maker 등급 유저가 만든 공방"), never on players, and grants no powers. Code
  today: `gui/room/RoomListScreen` draws it from the server's `official` row flag (warden `/설정 공식역할` picks the role).
  Later (2026-12-12): the title goes to people the operators pick (for example the 1st-place 공방잼 team's representative), has no end date, and is revoked
  for 3-1/section-4 breaks, a Discord ban or fraud in the event it came from ("Rules remake").
  Later (2026-12-26): it is given on application after a check of self-made work, and its one perk is receiving donations
  under the Minecraft EULA ("Rules remake, second pass").

## Brokerage principle - problems inside a room stay in the room (2026-12-09, owner in a coding session, goldfrosch account)
The owner's aim: "서버 내부에서 일어난 문제는 욬만해서는 서버 내에서 해결하고 공방은 중개 플랫폼임을 더 확실하게". Four
choices were picked from the agent's recommended options:
- Platform scope: operators act directly only on crimes, the public-list and for-profit rules, and abuse of the service.
  Terms 3-1 (rules 1-11): child-targeted sexual approaches, exploitation material, drugs, scams and illegal or cash
  trading, threats/stalking/doxxing, impersonating operators, service abuse (bots, floods, load), ban evasion,
  disabling logs or consent, deliberate false reports, Minecraft EULA. Section 4 (titles, for-profit, hate incitement,
  public-room restriction) stays with operators because the public list is theirs.
- Inside the room the host decides. Terms 3-2 (rules 12-16): harassment, griefing and stream disruption,
  impersonating other players, chat spam, the broadcast setting, cheats. Operators point such reports to the host and do
  not act; the same act is handled under 3-1 when it is a crime. Repeated harassment across several rooms was offered
  as a platform case and not chosen.
- Cheats (rule 16): handled by the room's host. Exception: when the same account is caught again and again in several
  rooms, operators may give a global ban (a person decides; there is no cheat detection and no threshold).
- Host powers: a host's kick or ban in their own room is the host's call; operators take no appeals against it. Only
  use for crimes (doxxing, threats, sexual exploitation) is a platform matter, under 3-1. This replaces the old rule 13
  "abuse of powers to harass".
- AI detection: the operator queue covers the platform scope only (see "AI pre-detection"). The rule book drops
  B1 (verbal harassment), B2 (griefing), A1 (spam) and P3 (covert streaming); B3 narrows to hate incitement in public
  rooms and B4 to impersonating operators.
- Training data: the production AI export (`GET /api/v1/ai/export`, pseudonymised, public rooms only, up to 30 days)
  may be used to evaluate and train the in-house filter; the file stays under `server/local/` and is deleted within 30
  days, like the training excerpts.
- Code today (2026-12-09): terms v1.1 in `resources/` carried 3-1/3-2; terms 2.0 replaced it on 2026-12-12 ("Rules
  remake"). The `minor/` 1.8.x copy is v1.0 (checked 2026-12-12). The consent page already says "유저끼리 생긴
  문제는 책임지지 않아요" and nothing collected changed, so `ConsentStore.REV` was not bumped. Not changed yet: the
  in-mod report screen still offers "성희롱·괴롭힘" and "행위 괴롭힘" and sends them to operators like every other
  category, and the server triages them the same way (`open-decisions.md`, "Raised 2026-12-09").

## Grade metrics (2026-11-23..24, 꼴드)
- 2026-11-23: a certain user grade will use DAU and the maximum number of concurrent players. Condition 1: on any one day, 10 or
  more users during the peak time (weekdays 18-24, weekends 09-24). The numbers are shown per day and found by room code.
- 2026-11-24: only public rooms (공방) count, and the per-day results are kept 30 days - the same as the journal, so the privacy
  notice's 30-day promise is unchanged.
- 2026-11-25: concurrency is measured in 6-hour windows starting at every whole hour (18-24, 19-01, 20-02 ...): the window's
  time-weighted average concurrency is the headline number, shown with the max concurrency of the same window, and the host detail
  shows the day's windows as a graph. It replaces "peak-time users best" and "max concurrency best" in the host list. Condition 1
  (peak-time users >= 10) is unchanged.
- Implementation choices to confirm (made in the coding session, not decided): days and peak times are cut in Korean time (D2 says not
  to assume players live in Korea); the host counts as a user and in concurrency; a joiner without a UUID counts once per IP; the
  window average counts closed hours as 0; a window crossing midnight belongs to the day it starts; a room code resolves to the host
  who opened it, because codes are new on every room open.
- Open: the grade itself (name, powers, who grants it) and its other conditions. The numbers are reference only; a person sets the
  grade, nothing is granted automatically.
- Code today: `roomstats.go` (`GET /api/v1/roomstats`, `roomstats.json`), admin web `#/roomstats` ("공개 방 지표"),
  `p2p-lookup dau` (skill `signaling-server`, references/admin-and-ops.md).

## Rules remake (2026-12-12, owner in a coding session, goldfrosch account)
Partly replaced on 2026-12-26 - general swearing, the Maker title, promotion and donations, the form of the Discord rules:
see "Rules remake, second pass" below.

The owner asked to remake the mod rules and the Discord rules: public rooms mostly follow their own rules, and only
common crimes, donations and swearing are platform-wide; the Discord keeps minimal rules plus operator judgment and
says the rules cannot list every case. Settled through question-tool answers and a comparison page
(`temp-docs/규정개편_논의안_20261212.md`, local); the owner approved the drafts with "이렇게 진행하자".
- Terms 2.0, three layers: 3-1 rules operators act on (every room, numbers 1-11 unchanged), section 4 public-room rules
  (operators), 3-2 room rules (set and handled by the host). Hosts cannot change 3-1 or section 4. A narrow clause closes
  gaps only inside 3-1 and section 4 ("the examples are not a complete list"); the mod terms have no broad
  operator-discretion clause, so the brokerage principle holds.
- Room rules (3-2): defaults the host may change or add to - 12 bullying, 13 griefing and stream disruption,
  14 impersonating players and spam, 15 the broadcast setting. Fixed rules the host handles but cannot change -
  16 sexual harassment, 17 cheats (wording unchanged: allowed with the host's permission; a global ban when one account
  is caught repeatedly in several rooms).
- Public rooms (4-3): swearing is banned in chat, signs, books and other text several people can see, disguised spellings
  included; general swearing in whispers is not covered. Hateful speech or incitement and sexual harassment or insults
  are banned, whispers included. The writer is responsible; the host only for their own text and the room settings.
  Invite rooms: swearing is the host's call. This replaces D6's flexible chat profanity for public rooms and widens the
  old 4-3 (hate incitement only).
- Donation and swearing rules apply to public rooms only; an invite room advertised in public is not treated as a public
  room (the agent's proposal was not adopted).
- 3-1 rule 4: trading items or in-game money inside the game is allowed (cash trades stay banned). 3-1 rule 9: chat
  signatures join what must not be disabled or faked. "Fake room info" (old Discord 공방 규칙 2-3) was dropped, and
  links in content other than titles are not banned (titles only, as before).
- 4-4 states what the public-room restriction means: no opening or joining public rooms, invite rooms still allowed
  (the server `nopublic` sanction).
- Discord rules, rewritten on the posted 서버 규칙 (2026-11-15) and 공방 규칙 (2026-11-20): section 0 says the rules
  cannot cover every case, operators judge what is not written by "is it safe and enjoyable for everyone", loophole
  abuse can be acted on, and repeated judgments become rules; swearing is banned; other servers and games may not be
  promoted (mentioning them is allowed, promoting this mod's rooms is allowed); donation or for-profit servers may not be
  promoted whatever the room type (a Discord posting rule, separate from the mod's public-only donation rule); contests
  are separate events (second round below);
  sanctions and appeals through #관리자-문의하기, reviewed by a different operator when possible. The Discord 공방 규칙
  post is a summary of terms 2.0.
- Maker title: people the operators pick (for example the 1st-place 공방잼 team's representative); no end date; revoked for 3-1/section-4
  breaks, a Discord ban or fraud in the event it came from. It stays a room tag with no powers (2026-11-22); the Maker role is the warden official role.
- Code today: terms 2.0 in `resources/assets/instant-p2p/terms/{ko_kr,en_us}.txt` (players see it with the next mod
  release; nothing collected changed, so `ConsentStore.REV` stays 4). Discord post text:
  `temp-docs/공지_디스코드_규칙_20261212.md` (local, posted by hand; in-game notices: `temp-docs/공지_게임_20261212.md`). Since 2026-12-13 the `minor/` 1.8.x
  terms carry the same 2.0 text, and the 1.9 release notes (`changelog.json`, ko and en) open with four lines on the
  rules and one on 공방잼. Not changed: the in-mod report screen. Discord posting checklist:
  `temp-docs/디스코드_공지_체크리스트_20261213.md` (local). Open items: `open-decisions.md`,
  "Raised 2026-12-12".
- Second round (2026-12-12, same session):
  - The public-room swearing ban is enforced through the AI review rules. B3 is "swearing and hate" again (swearing in
    chat, signs, books, anvil names and /say·/me, disguised spellings included, general swearing in whispers excluded;
    hateful speech or incitement, whispers included; light teasing is not B3; one B3 flag per window), and B1 is back
    as sexual harassment or sexual insults only (whispers included). `worker.PLATFORM_RULES` gains B1, and
    `clean_flags` merges flags of the same rule in a window because the server keeps one flag per window and rule
    (`aiflag.go` byKey). Checked on 2026-12-12 with claude-haiku-5-5 on two synthetic windows; not deployed - the owner reviews the change note
    (`temp-docs/AI규칙_변경_정리_20261212.md`, local) and hands it over.
  - Contests are events run apart from the rules, named 공방잼 (Gongbang Jam) on 2026-12-12; the owner sets rewards per
    round. The Discord rules keep only the Maker title. Notices: `temp-docs/공지_공방잼_20261212.md` (local).
  - Public-room promotion is not tied to 공방잼 (corrected the same day): this mod's rooms may be promoted in the
    promotion channel, whose pinned notice sets the interval (Discord rules 4 and 5). 공방잼 runs in its own channel.
  - 공방잼 format (owner): a monthly theme; about 2 weeks to build and 1 week of evaluation, then 1st-3rd by score;
    minigames and maintained content both count; individuals or teams, one entry per team; one reward per entry, not
    per member (simple gift cards for now, decided per round); score = operators 30% + Contributors 30% + users 40%
    (adjustable). Added by the agent in the notice (the owner did not object): each group's score scaled to 100 before
    weighting, the user score is an average rating, only linked accounts rate (once per entry, not their own team),
    judges skip their own team, and ties go to the higher operator+Contributor score. Maker title: the 1st-place
    team's representative only, for now (owner). User ratings will come from a planned warden 공방잼 feature (entry
    registration with a description, voting, tallying; owner). Notice: `temp-docs/공지_공방잼_20261212.md` (local).
    Purpose (owner): make public rooms livelier and actively support varied content; anyone can take part, and AI
    tools are allowed. Rounds start on the 1st of each month, the first on 2027-01-01 (agent's schedule: build 1-14,
    evaluation 15-21, results on the 22nd). Launch notice and image: `temp-docs/공지_공방잼_출범_20261212.md`,
    `server/local/promo/` (local).
  - warden automatic escalation is managed by the owner outside the rules; the rules only say warnings accumulate
    (the action paragraph of the Discord rules).
  - A mod sanction for a crime (terms 3-1 rules 1-5) also applies to the linked Discord account (terms 6-3, the Discord
    rules and the Discord 공방 규칙 summary). Code today: nothing sends mod sanctions to Discord; an operator looks up the
    linked Discord ID on the admin user screen and bans through warden. Automating it was considered and dropped the
    same day (owner): users who are not on Discord or not linked make it hard, so it stays a manual step.
  - Discord posts are kept short (owner): 서버 규칙 = an intro paragraph (gaps, operator judgment) + six numbered rules +
    short paragraphs on actions, the Maker title and the mod; the Discord 공방 규칙 post is a summary that points to the
    full terms in the mod, which may stay long. 공방잼 notices are rewritten after the owner describes the event.

## Rules remake, second pass (2026-12-26, owner in a coding session, goldfrosch account)
Input: the meeting of 2026-12-20 (`meeting----20261220-1529.md`, local) and the rules on Discord at the time (서버 규칙
2026-11-15, 공방 규칙 2026-11-20; originals in `temp-docs/디스코드_규칙_현행_202611.md`, local). The owner's aim: the official
Discord is a community for the people who make public rooms, users' own room Discords are promoted in the 공방 홍보 channel,
and responsibility for breaking a room's own rules must not come to us. The answers came through the question tool and chat.
- Responsibility: a room and its Discord (a server the host set up) are run by the host. Operators do not judge or punish
  what happens there, except what the terms give to operators (3-1 and section 4). A promotion post is no endorsement; it
  comes down for a crime or a Discord-guideline violation at the promoted place, or when the post itself breaks our rules.
  A disclaimer alone does not protect us, so posts are not picked or approved beforehand and confirmed illegal posts are
  removed (Supreme Court 2008다53812, 약관규제법 art. 7; not checked by a lawyer, Q13).
- Promotion: any host, one post per room, with a form (linked Minecraft account, responsible person, room rules, room
  Discord). No pre-approval.
- Swearing: general swearing in public rooms is a room rule (terms 3-2 rule 14), banned unless the host says otherwise.
  Terms 4-3 keeps hateful speech and sexual harassment, whispers included. Titles still ban swearing (4-1).
- Maker: given on application after operators check self-made work in a room that runs (by playing it, or by video or map
  file). Headcount is only a reference, a room that is only vanilla survival does not qualify, and the 1st-place 공방잼
  team's representative gets it without applying.
- Maker perk: a Maker may receive donations in their own public rooms. Following the Minecraft EULA is mandatory, and a
  confirmed violation means the Maker title is revoked and the account is permanently banned; a person decides. The usage
  guidelines allow asking for donations only when donors are not offered something only they can use; server-wide rewards
  for a donation goal are fine (https://www.minecraft.net/en-us/usage-guidelines, "Servers and hosting", read 2026-12-26).
  Limits written by the agent: entry fees and sales stay banned for Makers, donations stay out of titles, and refunds and
  disputes are the Maker's.
- Main chat: channels for making things come first; small talk goes in one channel.
- The Discord rules keep the chapter and number format of the posted ones; the six-rule summary of 2026-12-12 was never
  posted. 서버 규칙 chapters 1-5 keep their numbers and 6-9 are new. Each 공방 규칙 chapter title says which rooms it covers
  and who acts.
- 공방잼 judging and the vote ratio stay out of the rules; they are written in each month's forum. warden copies the
  guidelines of the previous forum to the new one, so fixed rules written there once carry over.
- Code today: terms 2.1 in `resources/assets/instant-p2p/terms/{ko_kr,en_us}.txt` and two lines in the 1.11 release notes
  (nothing collected changed, so `ConsentStore.REV` stays 4). The `minor/` 1.8.x terms carry the same text. Discord posts are in
  `temp-docs/공지_디스코드_규칙_20261226.md` (local), to be posted by hand on the 1.11 release day. Titles with donation phrases
  are delisted for every host (`titleBlockTags`), Makers included. The AI review rules still flag general swearing (B3).
  Neither AI windows nor reports show that a host is a Maker; the admin user screen shows a Maker badge.
