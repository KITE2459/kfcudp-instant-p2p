# Admin web page, test server badges, block screen

**Admin web page** (`/admin`, `cmd/server/admin/`, embedded): vanilla HTML/JS, served **only to loopback without `X-Forwarded-For`**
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

**Test server + role badges:** the mod ignores `/api/v1/roles` unless it carries a valid ed25519 signature, and `roles.json` is looked up relative to the
service's working dir (not the config dir). the test deploy script therefore copies `SIGNALING_ROLES_SIGN_KEY` from the prod unit (server-side, never
printed) and starts the test unit with `-roles-file <config-dir>/roles.json`; without both, badges/kick perks vanish on the test server.
**Block screen:** a name that matches nothing in the list is looked up on Mojang (`MojangLookup`, debounced) so anyone can be blocked by nickname; reporting
still needs a shared-room record. Admin web screens (React, `signaling thing/admin-web`): overview, reports (open / decided), full log (with an
"in progress only" filter), bans·sanctions (+auto-blocked IPs, room signals, quarantine, Chzzk blocks), supporters·streamers (roles), audit log, stats, person, search.
