---
name: operations-policy
description: Use before changing anything that carries an operations/safety policy - reports and sanctions, automatic detection, logging and retention, consent, streamer roles and the relay default, public vs invite rooms (공방/초방), money/donation rules, investigation requests, or the admin tool. Says what is decided, what the code enforces today, and which decisions an agent must not make.
---

# Operations policy (운영 정책)

State on 2026-11-11. Only decided rules and verified code behaviour are written here as rules. Everything else is
listed as open.

The policy texts are local working notes in `temp-docs/` (`*.md` is gitignored, so other clones may not have them):
a draft bundle written on 2026-10-31 for the 2026-11-07 opening, and review notes in `temp-docs/review/`
(`A_정책_정리.md` = every draft rule with its status, `B_갭_현행대조.md` = draft gaps checked against the current code,
`C_관리도구_준비.md` = admin tool requirements against the current server). The bundle was written without reading
the server and against a 2026-09-26 WebRTC-era client, so its "current state" claims are outdated unless B confirms
them. In that bundle `01_운영설계서_종합.md` holds a T4 alternative draft (not the overview), `constants.md` is a
digest and the real constants table is `context.md` - do not treat 01 or constants.md as authoritative.

## How to treat a rule

| Source | Status | What an agent may do |
|---|---|---|
| Meeting decision D1-D12 (🟢) and later owner decisions | decided | follow it - `references/decisions.md` |
| Current code behaviour | fact | keep it unless a recorded decision changes it - `references/enforced-today.md` |
| Draft proposal (🟡, about 210 rules in the bundle) | not a rule | do not implement it as policy; cite it only as background |
| Open decision (🔴) or legal check (⚖) | undecided | never settle it in code; ask 꼴드 (operations policy) or 카이트 (server and code) - `references/open-decisions.md` |

When a draft and the code disagree, the code is the current behaviour and the draft is a change request that needs a
human decision. Do not copy draft numbers (SLA hours, retention days, sanction ladders, thresholds) into code.

## Decided principles

- Brokerage platform (2026-12-09): the mod and the public list connect players and rooms; order inside a room is the
  host's. Operators act only on crimes and service abuse (terms 3-1) and the public-room rules (section 4: titles,
  for-profit, hate and sexual harassment; general swearing went back to the host on 2026-12-26); everything else follows the host's room
  rules (3-2), defaults the host may change except sexual harassment and cheats. `references/decisions.md`,
  "Brokerage principle" and "Rules remake".
- Users and clients are not trusted. Reports and anomalies are signals for the admin; user reports never sanction or
  delist anything by themselves. The automatic actions that exist are listed in `references/enforced-today.md`.
- No real-time human monitoring to punish people (D4); activity is logged (D3).
- Public rooms (공방) are checked: automatic detection and the ban on donation/for-profit servers (D5, D6, D11). Only a
  Maker may receive donations, under the Minecraft EULA (2026-12-26).
  Invite rooms (초방) are not checked proactively by people; they are logged and handled when someone reports from
  outside (D11). The stated exception (꼴드, 2026-11-11): the automatic strict filter (child-targeted sexual
  approaches, drug deals, scams) runs in every room.
- Logs leave only on a lawful request from a court or an investigative agency, within its scope, never to private
  reporters (D4′, 꼴드 2026-11-11).
- Do not assume players or streamers live in Korea (D2).
- Admin tool: a website reached directly from the internet; never propose Tailscale, VPNs or SSH tunnels as the
  access model; never `innerHTML`; keep the strict CSP; audit every admin action, and make each action attributable to
  a person (D8: Discord OAuth with the maintainer role + TOTP, decided 2026-11-05).

## Topic skills (load the one that matches the change)

- `policy-logging` - what is logged, retained, handed over; logging vs monitoring.
- `policy-streamer` - streamer grades, relay-only default, streamer tag, in-room powers, Chzzk/YouTube.
- `policy-public-room` - 공방/초방, donation/for-profit blocking, automatic detection scope.

They record the meeting of 2026-10-25..11-04 (`meeting-새로운-행성-지배자들의-모임-20261025-0100.md`, local). New
decisions from it: 4 grades only; streamer tag is a separate option picked by channel name and refreshed by trigger
lookup (no polling); organization-invite repo access; deploy to the test server first. Open from it: live-only
powers, invite-room donations, YouTube. Later (2026-11-05, 꼴드): the opening was postponed one week. Later
(2026-11-11, 꼴드): D4′ adopted, the invite-room automatic-filter exception, the public-room for-profit line, the
12-tag title rule, what "allow broadcast" means for joiners, what the public rules say about actions, the report
channels, false-report handling and where notices appear (`references/decisions.md` D4, D5, D6, D11 and
"Public-room rules discussion"). Later (2026-11-15, 꼴드): trading accounts or in-game goods for real money is
banned in every room, invite rooms included (Q09), and hate incitement is banned in public rooms only
(`references/decisions.md` D11, D6). Later (2026-12-12, goldfrosch account): the rules remake - terms 2.0 (three layers,
public-room swearing ban) and new Discord rules with a discretion clause and the Maker title; the AI review rules B3/B1 catch public-room
swearing and sexual harassment, and mod crime sanctions also apply on Discord
(`references/decisions.md`, "Rules remake"). Later (2026-12-26, goldfrosch account): the second pass - terms 2.1, general
swearing back to the host, Maker on application with EULA-bound donations, promotion of rooms' own Discords and the
responsibility boundary (`references/decisions.md`, "Rules remake, second pass").

## People and change flow

- 카이트 (KITE2459): main developer, owns the server and deployment.
- 꼴드 (goldfrosch): operations, policy and rulebook, the admin tool. 꼴드 owns operations and decides operations
  policy (stated 2026-11-11); server code changes still go through 카이트.
- Server changes go to the test server first; production only when 카이트 says so.

## Updating this skill

Move a rule into `references/decisions.md` only with its date and who decided it, and update
`references/open-decisions.md` in the same change. Edit `.agents/skills/` and run `tools/sync-skills.sh`.
