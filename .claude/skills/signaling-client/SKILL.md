---
name: signaling-client
description: "Use when changing the mod-side signaling/room code (rendezvous, P2PConfig, MojangAuth tokens, public room list and channels, the streamer channel tag and in-room streamer powers, Candidate.parse trust boundary, ModVersionCheck, Roles, ExpelManager)."
---

# Signaling & room services (`src/client/.../signaling/`)

- **Invite-code rooms use a server-mediated rendezvous** (`/rv/{code}/host?key=…` and `/rv/{code}/join`,
  server `rendezvous.go`). The host holds one connection per room code, guarded by a random key so nobody can
  grab the code while it reconnects; the **server** assigns each joiner's sid and routes joiner → that room's
  host (tagged with sid) and host → that joiner only. **Hosting requires a Mojang-verified token** (`HostHooks.authToken`
  → `&token=`; 401 unverified / 403 banned); **joiners need one too since 1.4.4** (`QuicBridge.start` → `ensureToken`; only the pre-join `probe=1` check is tokenless), so journal UUIDs/nicknames are server-verified and UUID bans apply to joins. `QuicProbe join` has no token, so against the real server it needs `QuicClient.authToken` set. Offline accounts pass only via the server's
  `offline-hosts.json` nickname list (operator testing; `-PdevName=<name>` pins the runClient nickname). Joiners can only send candidates; the host only
  description/candidate. A missing room fails in <1s (`no-host`). Per-room/per-IP/per-joiner caps bound the
  reflection surface. (Before 1.4 this used open VILLAS lobby/pair sessions where anyone with the code could read
  sids, inject a fake fingerprint or harvest candidates.) Public-room lobbies still use VILLAS sessions via
  `WebSocketClient`/`VillasMsg`.
- **`P2PConfig`** — endpoints and flags. Signaling is **`wss://kite-private-cloud.kro.kr`** (behind Caddy);
  STUN/TURN are hardcoded to the same host. All overridable via `-Dkfcudp.*`
  (`signaling`, `stun`, `turn`, `turn.user`, `turn.pass`, `ice.relayonly`, `quic.srflxonly`, `quic.verbose`).
  **The jar contains no TURN credentials** — `MojangAuth.turnCredentials()` fetches them from
  `/api/v1/turn/credentials` with the Mojang token (`turn.user/pass` are test overrides only). No creds → no TURN,
  direct only.
- **Signaling input is untrusted** — anyone who knows a room code can join the lobby/pair sessions and send
  messages (no sender identity). `Candidate.parse` is the trust boundary (numeric IPv4 only, max 8 per peer) and the
  host caps concurrent negotiations at 4; otherwise a fake candidate list turns the host into a reflection DDoS.
- **Public room list** — `PublicRoomAnnouncer` (host, peer `r…` in a per-channel/per-mod-version lobby
  `__instant_p2p_public_rooms__…`) and `PublicRoomBrowser` (viewers, peer `b…`). Publishing requires a
  Mojang-verified token from **`MojangAuth`** (challenge → `joinServer` → server-side `hasJoined`); both
  announcer and browser append it via `MojangAuth.withToken`. The server can switch the list
  `on`/`off`/`hidden`/`allowlist`; the room list screen shows a "closed" notice when it isn't `on`.
  **Invite codes work regardless** — they never touch the public lobby prefix.
- `ModVersionCheck` ("outdated mod" notice from `/api/v1/version`), `Roles`/`RoomRoles` (badges from the
  server's roles.json, pushed by the host so everyone judges the same), `ExpelManager`, `ChzzkLink`.
- **Streamer channel tag (2026-11-04, test server only):** the channel screen (`ChannelScreen`) has a separate "스트리머 채널"
  input (`P2PConfig.streamerChannel`, ≤30 chars, **always OR**, independent of the 5 normal tags and the and/or rule). It adds
  one extra effective channel (own lobby, `getEffectiveChannels`), is announced as `streamer=<name>` inside the channel string
  (stripped before matching like `broadcast`, `roomVisible(..., myStreamer)`), and the host pushes it to guests in
  `P2PNet.RoomState`. **Powers:** a streamer (rank 1) acts in a room only if broadcast is allowed **and** the room's streamer
  channel equals that streamer's Chzzk channel name (`ExpelManager.streamerEntitled`, NFKC+lowercase compare) — the name comes
  from the **signed roles response** (`streamerNames`: uuid→name, only linked channels with ≥1000 followers and not blocked,
  `chzzkAutoStreamerNames`), never from what a player says; manually listed streamers have no name → no powers. The announced
  string is only for listing; a hostile host can fake it but only in its own room. Names are matched by text, so a renamed
  channel loses powers until the host retypes it (and an old name taken by another linked channel would match — accepted).
  Refresh: the Chzzk link screen's refresh button calls `GET /api/v1/chzzk/link/refresh` (server: 5 s per account + 120/min
  global, `chzzkRefreshAllow`; failures keep old values), and the daily recheck also updates names. Streamer on/off toggle was
  dropped in the final design.
