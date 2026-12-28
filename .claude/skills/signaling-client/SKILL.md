---
name: signaling-client
description: "Use when changing the mod-side signaling/room code (rendezvous, P2PConfig, MojangAuth tokens, public room list and channels, the streamer channel tag and in-room streamer powers, Candidate.parse trust boundary, ModVersionCheck, Roles, ExpelManager)."
---

# Signaling & room services (`signaling/`, `room/`, `streamer/`, `moderation/`, `util/` under `src/fabric/java/kfc/udp/client/`)

- **Invite-code rooms use a server-mediated rendezvous** (`/rv/{code}/host?key=…` and `/rv/{code}/join`,
  server `rendezvous.go`). The host holds one connection per room code, guarded by a random key so nobody can
  grab the code while it reconnects; the **server** assigns each joiner's sid and routes joiner → that room's
  host (tagged with sid) and host → that joiner only. **Hosting requires a Mojang-verified token** (`HostHooks.authToken`
  → `&token=`; 401 unverified / 403 banned); **joiners need one too since 1.4.4** (`QuicBridge.start` → `ensureToken`; only the pre-join `probe=1` check is tokenless), so journal UUIDs/nicknames are server-verified and UUID bans apply to joins. `QuicProbe join` has no token, so against the real server it needs `QuicClient.authToken` set. Offline accounts pass only via the server's
  `offline-hosts.json` nickname list (operator testing; `-PdevName=<name>` pins the runClient nickname). Joiners can only send candidates; the host only
  description/candidate. A missing room fails in <1s (`no-host`). Per-room/per-IP/per-joiner caps bound the
  reflection surface. (Before 1.4 this used open VILLAS lobby/pair sessions where anyone with the code could read
  sids, inject a fake fingerprint or harvest candidates.) Public-room lobbies still use VILLAS sessions via
  `WebSocketClient`/`SignalingMsg`.
- **`P2PConfig`** — endpoints and flags. Signaling is **`wss://kite-private-cloud.kro.kr`** (behind Caddy);
  STUN/TURN are hardcoded to the same host. All overridable via `-Dkfcudp.*`
  (`signaling`, `stun`, `turn`, `turn.user`, `turn.pass`, `ice.relayonly`, `quic.srflxonly`, `quic.verbose`).
  **The jar contains no TURN credentials** — `MojangAuth.turnCredentials()` fetches them from
  `/api/v1/turn/credentials` with the Mojang token (`turn.user/pass` are test overrides only). No creds → no TURN,
  direct only.
- **Signaling input is untrusted** — anyone who knows a room code can join the lobby/pair sessions and send
  messages (no sender identity). `Candidate.parse` is the trust boundary (numeric IPv4 only, max 8 per peer) and the
  host caps concurrent negotiations at 4; otherwise a fake candidate list turns the host into a reflection DDoS.
- **Wire compatibility (invite-code rooms mix mod versions):** public rooms are split per mod version (`P2PConfig.versionTag`), but joining by invite code is not,
  so a host and a guest of different versions meet. **`P2PNet.RoomState` must keep its exact shape** (1.6.1–1.7.0 and 1.7.3+ are byte-identical; 1.7.1/1.7.2 added a field
  and were incompatible). Send new information as a **new payload type** (e.g. `UpdateHint`): an old mod does not know the id and discards it, and the host only sends it
  to guests that registered it (`ServerPlayNetworking.canSend`). Changing the signaling/relay wire format the same way needs the same care.
- **Public room list** — `PublicRoomAnnouncer` (host, peer `r…` in a per-channel/per-mod-version lobby
  `__instant_p2p_public_rooms__…`) and `PublicRoomBrowser` (viewers, peer `b…`). Publishing requires a
  Mojang-verified token from **`MojangAuth`** (challenge → `joinServer` → server-side `hasJoined`); both
  announcer and browser append it via `MojangAuth.withToken`. The server can switch the list
  `on`/`off`/`hidden`/`allowlist`; the room list screen shows a "closed" notice when it isn't `on`.
  **Invite codes work regardless** — they never touch the public lobby prefix.
- `ModVersionCheck` ("outdated mod" notice from `/api/v1/version`; its `manifest`/`sig` feed the auto update in `update/` — the
  manifest is trusted only through the Ed25519 keys in `UpdateManifest.PUBLIC_KEYS`, never because the server sent it, and a version
  not above `MOD_VERSION` is ignored so an old manifest cannot downgrade anyone; a path-only jar url like `/dl/...` resolves against
  `P2PConfig.SIGNALING_HTTP_URL`, so test clients download from the test server), `Roles`/`RoomRoles` (badges from the
  server's roles.json, pushed by the host so everyone judges the same), `ExpelManager`, `ChzzkLink`.
- **Streamer channel tag (2026-11-04, test server only):** the channel screen (`ChannelScreen`) has a separate "스트리머 채널"
  input (`P2PConfig.streamerChannel`, ≤30 chars, **always OR**, independent of the 5 normal tags, which are also always OR since 1.11). It adds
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
- **Discord link (2026-11-22, contract `server/local/discord-link-contract.md`):** `streamer/DiscordLink` gets a one-time code
  (`POST /api/v1/discord/link/code`, 8 chars, 10 min) and the status (`GET /api/v1/discord/link/status` →
  linked/verified/discordTag/official), both with the Mojang token; the last status is kept in `DiscordLink.cached()`.
  `gui/room/DiscordLinkScreen` (room list bottom row, Discord-sprite icon button left of Rules & Terms) shows the status, the code
  (2x, timer, copy), an [공식 디스코드 열기] button and four steps: open the official Discord → get the code → press
  **[마인크래프트 연동]** on the warden verify panel (not [인증하기], which only grants the rules role and answers "already
  verified" to members) → type the code in the modal, then Refresh. There is no slash command for linking (warden 26bbdb3).
  The invite URL lives only in `gui/OfficialDiscordButton.URL` (`open()` goes through vanilla `ConfirmLinkScreen`). (The Discord
  icon button that used to sit on the title screen was removed 2026-11-23.)
  Room option **디스코드 인증자만 입장** (`P2PConfig.discordOnly`, wizard + `CustomRoomScreen`) travels as `"discordOnly"` in
  `P2PBanManager.aclJson()`; applying it in a live room re-sends the acl via `roomInfoChanged` → `QuicHost.pushRoomInfo` →
  `pushAcl`. The server refuses unverified joiners with `discord-required` (`Reject` → `err.reject.discord-required`). Room
  list rows read server-computed `official` / `discord_only` (a `Maker` tag right after the room title / a lock badge on the second line, both with tooltips); joining a
  discordOnly room while `cached()` says unverified opens `DiscordLinkScreen(parent, true)` instead (unknown status → join
  and let the server decide). The mod never sees the Discord id.

**1.11.1 (2026-12-28):** `/api/v1/roles` gives `streamerNames` only for the requester's own UUID (token); for everyone else it gives `streamerNameKeys` (uuid→SHA-256 of the normalized name; mod `Roles.isNamedIn` = server `streamerNameHash`, same fixed value in both tests). Never return other players' channel names. Streamer search matches channel names only, never ids (partial name matches are allowed by the owner).
