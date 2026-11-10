# Signaling server overview, config, test pointers

### Signaling server (`signaling thing/mc-signaling/`, gitignored)

A modified VILLAS signaling server in Go (deployed as `villas-signaling`). Mod-specific pieces live in
`cmd/server/`: `mojangauth.go` (challenge/verify, tokens `uuid.name.exp.mac`, UUID bans), `publimit.go`
(per-IP public-room limits), `publicrooms.go` (list on/off/hidden/allowlist/**roles** = anyone holding a role (dev/supporter/streamer, incl. Chzzk auto) + allow list may publish, everyone browses), `version.go`, `journal.go`
(admin-only **interval journal**, append-only `journal.jsonl`, 30-day retention: one row = one real span. Host rows split whenever the
room settings change (title/max/mode/cheats/broadcast/relay-forced); join rows start at the join and end when the host reports the peer left.
The server only sees the rendezvous socket, so the host mod reports `{"room":…}` / `{"peer":{sid,up,relay}}` / `{"peers":[…]}` over it
(`QuicHost.pushRoomInfo`/`sendPeer`; the ticket → sid map tells which QUIC connection is which joiner). Identity comes from the token the
server read itself, never from the host. `/api/v1/journal`; `bans.go` persists
UUID/IP bans to `bans.json`; admin API only from the server shell — `localDirect`). Operate it with `signaling thing/p2p-lookup`
(`recent`/`live`/`who`/`stats`/`ban <nickname>`/`ban-ip`…), `rendezvous.go` (invite-room pairing, see above), `turncreds.go` (TURN credentials for verified players: `-turn-secret`
→ coturn `use-auth-secret` accounts `<exp>:<uuid>`; coturn has no static users). It listens on loopback only
— the public entry is Caddy (TLS); `clientIP` trusts `X-Forwarded-For` only from loopback.
**1.3 dropped compatibility with older mods** (they used plaintext signaling and the static TURN account).
Runtime config files (`version.json`, `public-rooms.json`) are read
from `-config-dir` (or `SIGNALING_CONFIG_DIR`; read **once at startup** — edits need a restart; comment with `"_comment"` keys, not `//`); examples and docs are in
`config-example/`. Verify changes with `go test ./...` there. TURN is a separate coturn deployment;
`multiplex-peer` must stay **off** (it breaks relay-to-relay and symmetric-NAT peers).
