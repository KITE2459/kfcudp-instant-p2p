# Open decisions - do not settle these in code

An agent must not implement either side of these until the decision is recorded in `decisions.md` with a date and
who decided. Owners and deadlines are as written in the draft bundle; IDs refer to `temp-docs/review/A_정책_정리.md`
section 5 (Q), review B and review C section 7.

## Draft deadlines already passed (as of 2026-11-03)
- Q01 key handover: stop sending private keys, exchange public keys instead (D9).
- Q03 how much time 꼴드 and 카이트 can give before the opening.
- Q04 admin tool tier for the opening.
- Q05 a limited emergency account for 꼴드.
- Q06 카이트's server checks (log/detection location, uploads, retention, actions, access, hold).
- Q07 accept that D10 is not applied on 2026-11-07.
- Q08 streamer powers only for a manually approved cohort, no automatic enrolment.

## Due soon
- Q09 money inside invite rooms (D11; the draft recommends allowing private settlement but banning trading
  businesses and illegal trades) - 2026-11-04. Settled 2026-11-15 (`decisions.md` D11): cash trading is banned in
  every room, invite rooms included.
- Q10 players under 14 - 2026-11-04. Wording changed by 꼴드 on 2026-11-21: the consent page and the terms no
  longer say a guardian's consent is required; they recommend reading and agreeing together with a guardian. Whether
  that is enough under the Korean privacy law's under-14 guardian-consent rule (PIPA art. 22-2) is still open (Q13).
- Q11 how logging consent is collected - 2026-11-04.
- Q12 chat content logging on or off (draft default off) - 2026-11-05 evening. Settled for public rooms on
  2026-11-14 (`decisions.md`, "AI pre-detection"); invite-room chat logging is still open.
- Q13 lawyer consultation - 2026-11-05 evening. Includes the wording of D4′, which 꼴드 adopted on 2026-11-11.

## Code vs draft - each needs a decision before anyone changes it
- Content logging: the code uploads content events from every room and keeps them 30 days; the draft wants content
  off by default, a closed event list, 100-day metadata and pseudonymised room references.
- Journal privacy: the journal stores room codes and IPs as they are; the draft wants pseudonymised references.
- Streamer enrolment: automatic by follower count today; the draft wants a manually approved cohort (Q08). Since 1.5.2
  manually listed streamers get no in-room powers (they have no Chzzk name), so a manual cohort would need a new mechanism.
- D10 live-only powers: not implemented (1.5.2 added the streamer channel tag condition instead); Chzzk live detection
  unverified.
- Consent revision: the server accepts revision 2, the client shows revision 4 (2026-11-15). Raising the server minimum to 4 at the launch is decided (꼴드); doing it is 카이트's deploy step.
- Invite codes: `java.util.Random` today; whether to switch to a secure generator.
- Sanction ladder, report SLA hours, protection and appeal periods, retention numbers: draft values only (Q17, Q31). Exception:
  the public-room daily metrics keep 30 days (꼴드, 2026-11-24, `decisions.md` Grade metrics).
- `autoRestrict`: whether the signature-verified automatic restriction stays under the new policy (review C).

## Admin tool scope (review C section 7) - decide with 카이트 before building
- What must ship before the opening (postponed one week from 2026-11-07), and whether the service opening and the
  admin site opening are separated.
- Domain, TLS, Caddy host, an admin listener separate from the game API, deploy path (카이트). 2026-11-05: extend the
  existing deploy pipeline; the details wait until deployment is planned.
- Personal accounts: decided 2026-11-05 as Discord OAuth (maintainer role) + TOTP (`decisions.md` D8). Still open: TOTP
  recovery, how many operators, who unlocks a locked operator.
- Role permissions and conflicts (who may stop the service, revoke roles, act alone vs two-person approval).
- Whether operators may enter raw IPs or CIDRs, or only target what the server observed.
- Which existing powers stay closed on the internet site at first (report details, host log, search, export, false,
  forward, pardon).
- Audit design: failure handling, chaining, off-site anchoring, retention.
- Test-server secrets shared with production (role signing key, TURN, Chzzk) and the plan to separate them.

## Settled since this list was made
- 2026-11-11, 꼴드: Q02 D4′ adopted (`decisions.md` D4); the invite-room automatic-filter exception (D11); the
  public-room for-profit line (D5); the chat part of the detection scope and the 12-tag title rule (D6); what "allow
  broadcast" means for joiners, what the public rules say about actions, the report channels, false-report handling
  and where warnings and sanction notices appear (`decisions.md`, "Public-room rules discussion").
- 2026-11-15, 꼴드, while writing the player rules: Q09 (cash trading banned in every room, `decisions.md` D11)
  and hate incitement (banned in public rooms only, D6).

## Raised 2026-12-09 (brokerage principle)
- The in-mod report screen: whether "성희롱·괴롭힘" and "행위 괴롭힘" reports should first tell the reporter to contact
  the host, go to the host, or leave the operator queue (client and server change; 카이트 for the server side).
- How hosts learn about 3-2 reports at all: nothing sends a report to the room's host today.
- How "caught again and again in several rooms" is shown for a cheat global ban (hosts' reports, Discord, evidence).

## Raised 2026-11-14 (AI pre-detection)
- Per-rule precision bar for turning alerts on after shadow mode.
- Hourly or daily batch as the starting cadence; which machine hosts the worker.
- Consent wording for chat collection (REV 5 — REV 4 went to the in-mod rules and terms on 2026-11-15); whether collecting whispers counts as interception (add to Q13).
- Whether the host can capture whisper signatures (카이트).
- The ML graduation bar and random-sample rate per rule; the retraining cadence (proposed: weekly). The training
  excerpt retention (30 days) and training on LLM outputs were settled on 2026-11-14 (`decisions.md`).

## Raised 2026-11-11 (public-room rules discussion)
- The legal-request email address (the operator name Team.GB and the Discord invite were set by 꼴드 on 2026-11-15).
- How a Discord notice reaches a player: nothing links a Minecraft account to a Discord account.
