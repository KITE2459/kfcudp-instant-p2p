# Signaling server overview, config, test pointers

### Signaling server (`server/mc-signaling/`, gitignored)

A modified VILLAS signaling server in Go (deployed as `villas-signaling`). Mod-specific pieces live in
`cmd/server/`: `mojangauth.go` (challenge/verify, tokens `uuid.name.exp.mac`, UUID bans), `publimit.go`
(per-IP public-room limits), `publicrooms.go` (list on/off/hidden/allowlist/**roles** = anyone holding a role (dev/supporter/streamer, incl. Chzzk auto) + allow list may publish, everyone browses), `version.go`, `journal.go`
(admin-only **interval journal**, append-only `journal.jsonl`, 30-day retention: one row = one real span. Host rows split whenever the
room settings change (title/max/mode/cheats/broadcast/relay-forced); join rows start at the join and end when the host reports the peer left.
The server only sees the rendezvous socket, so the host mod reports `{"room":…}` / `{"peer":{sid,up,relay}}` / `{"peers":[…]}` over it
(`QuicHost.pushRoomInfo`/`sendPeer`; the ticket → sid map tells which QUIC connection is which joiner). Identity comes from the token the
server read itself, never from the host. `/api/v1/journal`; `bans.go` persists
UUID/IP bans to `bans.json`; admin API only from the server shell — `localDirect`). Operate it with `server/ops/p2p-lookup`
(`recent`/`live`/`who`/`stats`/`ban <nickname>`/`ban-ip`/`bans`…), `hostbans.go` (**who banned whom**, admin only, `/api/v1/hostbans`, `hostbans.jsonl`, 30 days: a public room announce carries the host's ban list as `SHA-256(roomCode:dashed UUID)[:8]` hashes; the server hashes every account the journal knows and matches — the hash must use the **dashed** UUID like the mod's `UUID.toString()`, a dashless one never matches; hashes of accounts unknown to the server are only counted; invite rooms never announce so they are invisible; no IP is stored; client mods hash their own ban list, Paper/Fabric/NeoForge servers hash the server's `banned-players.json` via `core.server.ServerBans`, a proxy (Velocity) has none), `rendezvous.go` (invite-room pairing, see above), `turncreds.go` (TURN credentials for verified players: `-turn-secret`
→ coturn `use-auth-secret` accounts `<exp>:<uuid>`; coturn has no static users). It listens on loopback only
— the public entry is Caddy (TLS); `clientIP` trusts `X-Forwarded-For` only from loopback.
**1.3 dropped compatibility with older mods** (they used plaintext signaling and the static TURN account).
Runtime config files (`version.json` — incl. the signed auto-update `manifest`/`sig` that `mod-publish` writes and the server only
passes through — and `public-rooms.json`) are read
from `-config-dir` (or `SIGNALING_CONFIG_DIR`; read **once at startup** — edits need a restart; comment with `"_comment"` keys, not `//`); examples and docs are in
`config-example/`. The auto-update jars in `{config-dir}/dist` are the exception: `download.go` serves `GET /dl/instant-p2p-<ver>.jar`
straight from disk on every request (strict name regex, per-IP limit, no request log), so uploading one needs no restart. Verify changes with `go test ./...` there. TURN is a separate coturn deployment;
`multiplex-peer` must stay **off** (it breaks relay-to-relay and symmetric-NAT peers).

**Discord account link** (`discord.go`, contract `server/local/discord-link-contract.md`): one Minecraft account <-> one Discord
account, stored in `-discord-links-file` (env `SIGNALING_DISCORD_LINKS_FILE`, default `discord-links.json`, relative to the working
dir like `chzzk-links.json`; holds `links` and the `banned` Discord ids, which survive unlinking). The mod gets an 8-char code with its
token (`POST /discord/link/code`, 10 min, one per 10 s, a new code replaces the old one) and reads `GET /discord/link/status`; the warden
bot uses `-discord-bot-secret` (env `SIGNALING_DISCORD_BOT_SECRET`, `Authorization: Bearer`, constant-time compare; empty = bot paths
and code issue answer 503 `not-configured`) for `POST /discord/link/redeem`, `POST /discord/member`, `GET /discord/links`. Requests with
the right bot secret skip the per-IP API rate limit. Verified = link + `present` + Discord id not banned. Rooms: the host's rendezvous
`{"acl":{…,"discordOnly":true}}` makes `rvJoin` refuse unverified joiners with 403 `X-Reject: discord-required` (never probes, never
tokenless dev joins); `/api/v1/rooms` rows carry server-computed `official` (current host has a verified link with the official role; the mod shows it as the `Maker` tag next to the room title)
and `discord_only`. Admin: `GET|DELETE /api/v1/discord/link?uuid=|?discord=` (unlink audited as `discord-unlink`).
