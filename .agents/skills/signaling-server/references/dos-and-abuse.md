# DoS hardening, bot defence, flood guards, ghost rooms

**DoS hardening (server):** `ratelimit.go` puts a per-IP token bucket (IPv6 grouped by /64) in front of the whole `/api/v1` router — a
"strict" bucket for `/auth/*`, `/turn/credentials`, `/report`, `/chzzk/*` and a looser one for the other public reads; loopback calls from
the server shell are exempt; WebSockets keep their own limits (`rendezvous.go`, `publimit.go`). `/auth/challenge` is unauthenticated, so
`newChallenge` caps pending challenges (20k, then 503) and prunes expired ones at most every 5s (it used to scan the whole map per
request). coturn: its deploy script sets `max-bps` (per allocation, bytes/s, default 4MB/s) and optional `bps-capacity`.
**Bot defence (abuse.go):** outermost middleware. Per-IP *strikes* for 401 / 429 / 400-on-`/auth/*`; 30 strikes in a minute → the IP is
cut with **no response** (connection hijacked+closed) for 10 min, doubling per repeat (cap 2 h, forgiven after 24 h quiet). Loopback exempt.
**Room busy (rvJoin):** a room allows 8 joins negotiating at once (`rvMaxJoinsPerRoom`). The 9th gets 429 with `X-Busy: room` and
`Retry-After: 2`, and `abuseMiddleware` gives **no strike** for it (strikes would cut a whole school/PC-bang network trying to join a popular
room). The attempt still counts toward `allowJoin` (20/min per IP), which is what stops a bot from hammering a full room. Other join 429s
(per-IP/per-account limits) keep the plain 429 and the strike. The mod (since this change) shows a waiting status on the connect screen and retries
up to 5 times over ~20 s (`QuicClient.connectWaitingForRoom`); old mods ignore the header and do their usual two quiet retries.
`rvLimiter` (120/min, burst 40 per IP) guards the `/rv` WebSockets *before* the upgrade (auth failures there used to be unlimited);
rendezvous connections are closed on >50 msg/s (burst 200) and the IP struck; a host's `room` changes are capped at 20/min so it can't
flood the journal and evict other history. Reports: ≤40/h per *target*, 20k rows total. Admin: `p2p-lookup blocked` / `unblock-auto <IP>`
(`/api/v1/abuse`) and a card on the admin page — release false positives (shared school/CGNAT IPs). Caddy still answers 502 for a
cut backend connection; true network-level blocking needs the firewall.
**Host-side flood (mod):** `QuicPump.Throttle` caps joiner→host traffic per QUIC connection (1 MB/s, 2 MB burst); it pauses reads (QUIC
flow control slows the sender) and if >20 s of a minute is throttled the connection is closed and that real IP is denied for 10 min
(`QuicHost.denied`, in-memory, never logged); ≤6 concurrent connections per IP. Vanilla's own chat-spam kick still applies.
**UDP flood guard (`FloodGuard`, in `IceSocket.receive`):** direct (non-TURN, non-loopback) packets from *unknown* IPs are rate-limited before kwik/STUN see them — 60 pkt/s per IP, and >300 unknown pkt/s total switches on defense mode for 5 min (extended while the flood lasts) that drops all unknown sources; host gets a chat notice (`HostHooks.onFloodDefense`). Known IPs = negotiated remote candidates (`addRemote`), STUN/TURN servers, and peers that passed the ticket check (`QuicHost.bridge`). Tradeoff: a joiner whose real IP differs from its advertised candidates (CGNAT) is blocked during defense mode until admitted. Test: `tools/FloodGuardCheck.java` (no game needed). Link saturation is not covered.
**Ghost rooms (server, `ghost.go`):** `ghostSweep` (from `journalSweepLoop`) probes every public room's host via a fake joiner (`rvConn.sink`, `probe:true`); 3 consecutive failures → `delist` (closes the publisher's lobby sockets; `publicListable` stays false until the host answers again). Hosts gone >30 s with a lobby entry left are delisted too. Never relies on joiner reports.
Not covered: volumetric floods on a single VM (would need an upstream scrubbing service; TURN/UDP can't sit behind a normal CDN),
and Caddy itself has no rate limit.
