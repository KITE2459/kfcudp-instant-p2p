# Admin web page, test server badges, block screen

**Admin web page** (`/admin`, `cmd/server/admin/`, embedded): the React build of `server/admin-web` (a copy of its `dist/` made by `server/tools/build-admin.sh`; not committed — every deploy build rebuilds it, and local `go test` needs it built first), served **only to loopback without `X-Forwarded-For`**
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
**Public room daily metrics (`roomstats.go`, 2026-11-24):** `GET /api/v1/roomstats?code=|uuid=` (admin only, in the Caddy 404 lists) gives
per-host daily numbers for **public rooms only**, cut in Korean time: peak-time users (weekdays 18-24, weekends 09-24), condition 1
(`meets`: peak-time users >= `roomStatsNeed` 10), all-day users, the day's room codes, and concurrency in **6-hour windows** (꼴드,
2026-11-25): one window starts at every whole hour 0-23 of the day (18-24, 19-01, 20-02 ...; a window crossing midnight belongs to the
day it starts), `win_avg[i]` = time-weighted average (person-time / 6 h, closed time counts 0), `win_max[i]` = max concurrency in the
same window, only ended windows; `best_from/best_avg/best_max` = the window with the highest average (ties: higher max, then earlier;
-1 if nobody). A room code resolves to the host who opened it publicly (codes are new on every room open); with no parameter it lists
hosts with summary counts (`days`, `meets`, `best_avg`/`best_max`/`best_day`/`best_from` = best window over the 30 days, `last`). People = the host + joined joiners (UUID, else one per IP, IP never output), merged per
person; host rows count only while `info.public`. Leave times come from the host mod and can be forged, so the numbers are reference
only and grades are set by people. Startup and `journalSweepLoop` freeze each day once its last window (23-05) has ended plus a 15 min
grace (05:15 KST next day) into `<config-dir>/roomstats.json` (`through` + `days`; the first run backfills the 28 days the journal still
holds whole; days frozen before windows existed get only their windows counted once from the journal, other numbers kept), kept 30 days
like the journal, no IP or nickname, not in `backupFiles`; today and the unfrozen yesterday are counted live from the journal (`partial`
while a window is still open). Admin web `#/roomstats` ("공개 방 지표", `g m`; host detail `#/roomstats/<code|uuid>?day=` draws the
day's 24 windows as a bar chart: average = bar, max = line); server shell `p2p-lookup dau [code|uuid]`. Decisions: `operations-policy`
`references/decisions.md` (Grade metrics).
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
invite stretch are dropped), a title line when a public segment starts in that hour, and host-log chat/sign/book/anvil/cmd/join/
leave/death/blocks/open events. Chat lines carry `blocked:true` when the host mod's ChatGuard dropped them; `/msg` `/tell` `/w`
become `whisper` lines with `to` = the recipient's alias (`?` for a name not in the window, only `@a`-style heads for selectors,
so no raw nickname leaks). Each window starts with up to 20 `ctx:true` lines from the previous half window (30 min) so a
conversation across the hour boundary keeps its start; a stretch with only such lines makes no window, and a flag whose evidence
is only ctx lines is rejected. People become P1 (host), P2...; nickname tokens in text become the same aliases and PII is masked by
`piiMask` (`triage_pii.go`, same rules as `piiHits`). Since 2026-12-09 a digit match glued to an ASCII letter or a decimal point
is not PII (UUID/hex fragments, decimal coordinates), and `cmd` lines of coordinate commands without NBT or quotes (`aiCoordOnly`:
`/tp`, `/fill`, `/setblock` ...) keep their numbers; e-mail, address and links are still masked there. Before this, most masks in
command lines of the production export were such artefacts and the model read them as "account number shown". Window IDs are `w` + HMAC(`<config-dir>/ai-window.key`, code|hour)[:12 bytes]:
stable across restarts, no room code, short enough for a Batch API `custom_id`. `POST flags` takes at most 100 per call, validates
rule (`^[SBPA][1-9][0-9]?$`, the internal public-room rule IDs), severity, confidence, 1-20 cited line numbers and summary, finds
the window among the last 72 h by recomputing IDs, rebuilds it, rejects a flag whose `hash` no longer matches, and stores the
cited lines from the server's own original text (real UUID/nick), never the worker's; the same window + rule is stored once.
`aiflags.jsonl` keeps 30 days (later line wins), `ai-status.json` the latest worker status. `GET labels?after=<RFC3339>` gives the
worker id, window, rule and label ("" when cleared) only. Admin side (`admin()`, in the non-prod Caddy 404 lists; `prod/` not
touched): `GET /api/v1/ai/flags?status=open|labeled|all&rule=&limit=` (newest first; counts ignore status; `worker.configured`,
latest status) and `POST /api/v1/ai/flags/label?id=&label=ok|no|unsure|clear&note=` (audit `ai-label` via `opKV`; a no-op answers
`changed:false`). Whisper evidence text on the admin side is `→<recipient> <body>`. The admin web screen is `#/ai` ("AI 검토",
shortcut `g i`). Export (`aiexport.go`, 2026-11-21): `GET /api/v1/ai/export?days=1..30` is server-shell only (`localOnly` +
`admin()`, also in the Caddy 404 lists) and streams JSONL `{room, window, flags}` of the last N days of public windows in the
worker's pseudonymised shape, with each window's AI flags and operator labels (evidence re-matched by time and kind). Window IDs
and room pseudonyms (`R...`) use a fresh random key per export, so they link windows within one file but not to server IDs, room
codes or other exports; audit `ai-export`. It reads the live server's memory on purpose: a second process on the config dir would
rewrite the journal on load. Worker (`server/ai-worker/`, deployed by `server/tools/deploy-ai-worker.sh test|prod`): `worker.py`
fake/claude modes, `rules_ko.txt`, `scenario.py` seed/check, README with the test stages; worker state and training excerpts live
outside the repo. Brokerage scope (2026-12-09): `worker.PLATFORM_RULES` (S1-S5, P1, P2, B1 sexual harassment and B3 swearing/hate in public rooms since 2026-12-12, B4 impersonating
operators) is the tool's `rule` enum and `clean_flags` drops anything else (and merges flags of one rule per window); B2/A1/P3 and non-sexual bullying are the host's. The server still accepts
any `^[SBPA]..` ID, so old flags stay readable. Input to Claude (2026-12-09): `window_text` sends one line per record
(`n HH:MM who[→to] kind [막힘][맥락]: "text"`, server line numbers kept so evidence still matches) and leaves out `OMIT_KINDS`
(blocks, open, death - B2 evidence, about 46% of window text); a window with no other own line is not sent. Prompt caching works
(rules + tool = about 3,000 tokens, read from cache within 5 minutes); the uncached part is the window itself. Prefilter (`prefilter.py`): logistic regression on hashed 1-3-gram text features
trained on the export (`train`), pure-Python scoring on the server; `--filter <ai-filter.json> --sample-rate <r>` sends only
windows above the threshold plus a hash-chosen sample of the rest, and counts flags from sampled below-threshold windows as
`sample_misses` per rule in the status (`llm_ratio` = sent/seen). Windows with no title/chat/whisper/sign/book/anvil line always
score 0. The model file stays under `server/local/` (`FILTER=... SAMPLE=...` on deploy). Not built yet: Batch API, the consent
revision.

**Test server + role badges:** the mod ignores `/api/v1/roles` unless it carries a valid ed25519 signature, and `roles.json` is looked up relative to the
service's working dir (not the config dir). the test deploy script therefore copies `SIGNALING_ROLES_SIGN_KEY` from the prod unit (server-side, never
printed) and starts the test unit with `-roles-file <config-dir>/roles.json`; without both, badges/kick perks vanish on the test server.
**Block screen:** a name that matches nothing in the list is looked up on Mojang (`MojangLookup`, debounced) so anyone can be blocked by nickname; reporting
still needs a shared-room record. Admin web screens (React, `server/admin-web`): overview, reports (open / decided), full log (with an
"in progress only" filter), bans·sanctions (+auto-blocked IPs, room signals, quarantine, Chzzk blocks), supporters·streamers (roles), audit log, stats, person, search.
