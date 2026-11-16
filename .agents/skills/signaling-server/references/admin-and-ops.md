# Admin web page, test server badges, block screen

**Admin web page** (`/admin`, `cmd/server/admin/`, embedded): the React build of `signaling thing/admin-web` (a copy of its `dist/`; rebuild it before deploying or the old screens ship), served **only to loopback without `X-Forwarded-For`**
(`localDirect`) and with a loopback `Host` — reach it through an SSH tunnel (a local port forwarded to the server's loopback listener →
`http://localhost:<port>/admin`). Views: report queue (chat context, ban/dismiss/forward), live, search, per-user
(same-IP accounts, ban toggle, **report history**: reports received/filed with their decisions + active sanctions — numbers for reference only, `/reports?reporter=` / `?target=`), bans, stats. It shows attacker-controlled text (nicknames, chat, titles), so **never use innerHTML** —
`h()` in `app.js` only creates text nodes — and keep the strict CSP. `adminGuard` (wraps every admin API route via `admin()`) rejects a
non-loopback `Host` (DNS rebinding) and writes without `X-Admin-Request: 1` or with a foreign `Origin` (a website can't drive the tunnel);
`p2p-lookup` sends that header. Caddy also 404s `/admin`. Register `/admin` before the `/{session}` websocket route.

**Operator login (`adminlogin.go`, 2026-11-05, branch `admin-login`):** when all five `-admin-discord-*` values are set (env
`SIGNALING_ADMIN_DISCORD_CLIENT_ID`, `_CLIENT_SECRET`, `_REDIRECT_URI`, `_GUILD_ID`, `_ROLE_ID`; `main()` also reads a `.env` in the working dir,
see `.env.example`), `/admin` is served through the proxy too and the admin API accepts a browser session: Discord OAuth
(`identify guilds.members.read`; the maintainer role ID is checked at login and again every 10 min, failing closed) plus a Google
Authenticator TOTP code (RFC 6238, `totp.go`; keys per Discord user in `<config-dir>/admin-operators.json`, 0600, not backed up; delete a
person's entry to reset their OTP). Sessions live in memory for 12 h. Loopback requests without proxy headers still pass as `shell`. Every
admin audit row carries `operator`/`operator_name` via `opKV(r, ...)` (quarantine trigger/by use `adminBy(r)`): wrap new admin handlers with
`admin()` and pass `opKV`. With the login off, behaviour is unchanged. Deployment (Caddy `/admin` routes, domain) is not done yet.
**Audit read API:** `GET /api/v1/audit?limit=` (admin only, `guard.go` `handleAPIAudit`) returns the newest `admin-audit.jsonl` rows
oldest-first (default 300, max 2000, reads only the file's last 4 MB). The admin web's "감사 기록" screen and overview read it.
**Roles admin API (`rolesadmin.go`, 2026-11-06):** `GET/POST/DELETE /api/v1/role`, admin only (the mod still reads the signed public
`GET /api/v1/roles`). GET lists dev, supporter and manual streamer (with the last journal nick), Chzzk auto streamers (channel name, ID,
followers; read-only), `editable`, `signed` (sign key present) and `file_error`. POST/DELETE `?uuid=&role=supporter|streamer&note=` edit
only supporter and manual streamer: dev stays file-only (server shell) and Chzzk auto entries follow the follower sync (block the channel
instead). UUIDs are written dashed lowercase (the mod parses them with `UUID.fromString`), a roles.json that is not valid JSON is never
overwritten (409), a no-op answers `changed:false` without an audit row, and edits audit `role-add`/`role-remove` through `opKV`.
`rolesMu` serializes it with `syncChzzkStreamerToRolesFile`, since both rewrite the whole file. Both admin paths are in the Caddy 404
lists. Production caveat: the production deploy replaces the service folder together with its roles.json, so web edits there are lost
on the next deploy unless production points `-roles-file` at the config dir as the test server does.

**AI review API (`aiwindow.go`, `aiflag.go`, on main since 2026-11-14, not deployed):** public-room pre-detection
for operators (design: `temp-docs/AI감지_설계_초안_20261114.md`). AI results are review requests only: no automatic action and,
while in shadow mode, no webhook alert. Worker paths `/api/v1/ai/worker/{windows,flags,labels,status}` need
`Authorization: Bearer <-ai-worker-token>` (env `SIGNALING_AI_WORKER_TOKEN`, at least 24 characters; empty or shorter = the paths
404). Admin credentials and the server shell do not open them, and the worker token opens no admin path; they are left out of the
Caddy 404 lists on purpose so the worker on its own machine can reach them. `GET windows?after=<unix hour>` serves completed UTC
hours (at most 24 per call with `more:true` while older completed hours remain, none older than 48 h; `-ai-window-span 5m`
or `SIGNALING_AI_WINDOW_SPAN` shortens windows for local tests only, 5m-1h dividing an hour) of PUBLIC rooms only: journal host segments with `info.public` (events during an
invite stretch are dropped), a title line when a public segment starts in that hour, and host-log sign/book/cmd/join/leave/death/
blocks/open events. People become P1 (host), P2...; nickname tokens in text become the same aliases and PII is masked by
`piiMask` (`triage_pii.go`, same rules as `piiHits`). Window IDs are `w` + HMAC(`<config-dir>/ai-window.key`, code|hour)[:12 bytes]:
stable across restarts, no room code, short enough for a Batch API `custom_id`. `POST flags` takes at most 100 per call, validates
rule (`^[SBPA][1-9][0-9]?$`, the internal public-room rule IDs), severity, confidence, 1-20 cited line numbers and summary, finds
the window among the last 72 h by recomputing IDs, rebuilds it, rejects a flag whose `hash` no longer matches, and stores the
cited lines from the server's own original text (real UUID/nick), never the worker's; the same window + rule is stored once.
`aiflags.jsonl` keeps 30 days (later line wins), `ai-status.json` the latest worker status. `GET labels?after=<RFC3339>` gives the
worker id, window, rule and label ("" when cleared) only. Admin side (`admin()`, in the non-prod Caddy 404 lists; `prod/` not
touched): `GET /api/v1/ai/flags?status=open|labeled|all&rule=&limit=` (newest first; counts ignore status; `worker.configured`,
latest status) and `POST /api/v1/ai/flags/label?id=&label=ok|no|unsure|clear&note=` (audit `ai-label` via `opKV`; a no-op answers
`changed:false`). The admin web screen is `#/ai` ("AI 검토", shortcut `g i`). Not built yet: chat/whisper collection, the worker
itself, the consent revision. Local test kit: `signaling thing/ai-worker/` (`worker.py` fake/claude modes, `rules_ko.txt`,
`scenario.py` seed/check, README with the two test stages); worker state and training excerpts live outside the repo.

**Test server + role badges:** the mod ignores `/api/v1/roles` unless it carries a valid ed25519 signature, and `roles.json` is looked up relative to the
service's working dir (not the config dir). the test deploy script therefore copies `SIGNALING_ROLES_SIGN_KEY` from the prod unit (server-side, never
printed) and starts the test unit with `-roles-file <config-dir>/roles.json`; without both, badges/kick perks vanish on the test server.
**Block screen:** a name that matches nothing in the list is looked up on Mojang (`MojangLookup`, debounced) so anyone can be blocked by nickname; reporting
still needs a shared-room record. Admin web screens (React, `signaling thing/admin-web`): overview, reports (open / decided), full log (with an
"in progress only" filter), bans·sanctions (+auto-blocked IPs, room signals, quarantine, Chzzk blocks), supporters·streamers (roles), audit log, stats, person, search.
