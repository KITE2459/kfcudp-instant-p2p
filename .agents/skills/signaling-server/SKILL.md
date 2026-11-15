---
name: signaling-server
description: "Use for anything about the Go signaling/rendezvous server (signaling thing/mc-signaling, gitignored): reports, triage, sanctions, journal, host log, quarantine, consent, rate limits, admin page, audits, deployment, and the mod-side counterparts (ChatGuard, ChatShield, AdmitGate, SignSnapshot, HostEventLog)."
---

# Signaling server

Read the reference that matches the task. Nothing here is auto-loaded.

| File | Topic |
|---|---|
| references/overview.md | what the server is, rendezvous, journal, config files, TURN creds, restart rules |
| references/reports-and-evidence.md | reports, late reports, signed chat, proofs, triage model, sanctions, evidence, hostile-client policy |
| references/dos-and-abuse.md | rate limits, bot defence, host-side flood, UDP FloodGuard, ghost rooms |
| references/admin-and-ops.md | /admin page rules (no innerHTML, loopback only or Discord login + TOTP), test server, block screen |
| references/audits.md | 2026-10 security audits (what was fixed, what was left on purpose), no-inference defences, ChatShield |
| references/host-evidence-quarantine.md | Chzzk channel block, streamer names in roles, sign/book snapshots, host event log hash chain, room quarantine |
| references/consent.md | consent dialog and the in-mod rules/terms screen (REV 4 is current; older paragraphs are history) |
| references/deploy-env.md | production vs test signaling endpoints |

Standing principles (also in AGENTS.md): users and clients are not trusted; reports and anomalies are signals for the admin, never automatic sanctions except the narrow signature-verified `autoRestrict`; never log or show real IPs; add a positive and a negative case to tools/shield-cases.json whenever a ChatShield rule changes. Verify server changes with `go test ./...`.
