# Open decisions - do not settle these in code

An agent must not implement either side of these until the decision is recorded in `decisions.md` with a date and
who decided. Owners and deadlines are as written in the draft bundle; IDs refer to `temp-docs/review/A_정책_정리.md`
section 5 (Q), review B and review C section 7.

## Draft deadlines already passed (as of 2026-11-03)
- Q01 key handover: stop sending private keys, exchange public keys instead (D9).
- Q02 D4′: give logs only for lawful agency requests, nothing to private reporters.
- Q03 how much time 꼴드 and 카이트 can give before the opening.
- Q04 admin tool tier for the opening.
- Q05 a limited emergency account for 꼴드.
- Q06 카이트's server checks (log/detection location, uploads, retention, actions, access, hold).
- Q07 accept that D10 is not applied on 2026-11-07.
- Q08 streamer powers only for a manually approved cohort, no automatic enrolment.

## Due soon
- Q09 money inside invite rooms (D11; the draft recommends allowing private settlement but banning trading
  businesses and illegal trades) - 2026-11-04.
- Q10 players under 14 - 2026-11-04.
- Q11 how logging consent is collected - 2026-11-04.
- Q12 chat content logging on or off (draft default off) - 2026-11-05 evening.
- Q13 lawyer consultation - 2026-11-05 evening.

## Code vs draft - each needs a decision before anyone changes it
- Content logging: the code uploads content events from every room and keeps them 30 days; the draft wants content
  off by default, a closed event list, 100-day metadata and pseudonymised room references.
- Journal privacy: the journal stores room codes and IPs as they are; the draft wants pseudonymised references.
- Streamer enrolment: automatic by follower count today; the draft wants a manually approved cohort (Q08). Since 1.5.2
  manually listed streamers get no in-room powers (they have no Chzzk name), so a manual cohort would need a new mechanism.
- D10 live-only powers: not implemented (1.5.2 added the streamer channel tag condition instead); Chzzk live detection
  unverified.
- Consent revision: the server accepts revision 2, the client shows revision 3.
- Invite codes: `java.util.Random` today; whether to switch to a secure generator.
- Sanction ladder, report SLA hours, protection and appeal periods, retention numbers: draft values only (Q17, Q31).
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
