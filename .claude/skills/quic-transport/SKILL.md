---
name: quic-transport
description: Use when reading or changing src/core/.../core/quic/ or src/fabric/.../quic/ (QuicBridge, QuicHost, QuicClient, QuicIce, TURN/STUN, kwik, patched NewReno, ticket auth, path recovery, TURN over TCP). Contains the invariants and past relay bugs.
---

# QUIC transport (module `core`, `src/core/java/kfc/udp/core/quic/`; `QuicBridge` stays in `src/fabric/.../quic/`)

- **`QuicBridge`** — static facade (`start`/`stop` for the joiner, `startHost`/`stopHost` for the host),
  and the only place that touches game state (`HostHooks` is the seam so `QuicHost` stays game-free).
- **`QuicHost`** / **`QuicClient`** — host runs a kwik `ServerConnector`, joiner a `QuicClientConnection`;
  each QUIC bidirectional stream is piped to a local TCP socket by **`QuicPump`** (plain read/write loop —
  no batching layer; QUIC flow control does what WebRTC's `BatchPipe` used to, don't re-add it).
  The host cert is self-signed per room (**`QuicCert`**); the joiner disables kwik's CA check and instead
  compares the certificate **fingerprint** it received over signaling.
  **Connection ticket (1.4.3):** kwik accepts QUIC connections from *anyone* who reaches the host's UDP port (the
  address is advertised to every joiner, public rooms to everyone), which bypassed all rendezvous rate limits and
  allowed thread/TCP exhaustion. So the host sends each negotiated joiner a one-time random ticket next to the
  fingerprint (`description.spd = "<fp> <ticket>"`); the joiner writes it as the **first 16 bytes of every stream**
  (encrypted, unlike an ALPN-carried ticket). The host reads it in `QuicHost.admit`: first stream burns the ticket and
  marks the connection, later streams must repeat it; wrong/missing (3s watchdog closes the connection — kwik stream
  reads have no timeout) → connection closed. ≤32 unauthenticated connections at once, 16 streams per connection.
  Test with `RogueCheck`-style clients (direct QUIC connect without signaling).
- **`QuicIce`** — hand-rolled ICE on one shared UDP socket (`IceSocket extends DatagramSocket`, injected into
  kwik via `socketFactory`/`withSocket`). It intercepts STUN (RFC 7983 first-byte demux) and TURN framing so
  kwik only ever sees QUIC. Connection order is ported from the old WebRTC code: **phase 1 = direct
  candidates only for 2s** (relay candidates excluded, otherwise TURN wins the race over hole punching),
  **phase 2 = relay allowed for 15s (`QuicClient.RELAY_ATTEMPT_MS`)**; phase 1 is skipped if *either* side forces relay.
  **IPs are exchanged only for Direct (2026-12-27):** if either side forces relay, **both** use their own TURN allocation
  (relay↔relay) and only relay candidates cross. The host treats `relay=1` on join like its own setting; the joiner sends
  no candidate until the host's first one arrives (host sends host → srflx → relay, so a relay first means relay-only).
  In phase 2 (auto mode) the joiner sends raw to the
  host's relay for 3s (`RAW_RELAY_MS`), then goes through its **own** allocation (`punchViaOwnRelay`) — allocating without
  routing through it left VPN/firewalled joiners failing after 17s.
  Do not send joiner candidates on connect again. Needs coturn without `multiplex-peer`. Connection type
  shown to players is "relay if *either* side goes through TURN", rechecked 2s later.
  The socket buffers are raised to 4MB — the OS default (64KB) dropped packets under chunk bursts.
  **Path recovery (1.4.1, libwebrtc-style):** kwik only ever sends to the address a connection started on
  (`SenderImpl`, server sets `disable_active_migration`), so `IceSocket` keeps kwik on that original ("logical")
  address and remaps underneath: (A) a known QUIC connection ID (CID length pinned to 8 on both sides) arriving
  from a new address → STUN-check that address → `alias`/`reverse` move sends there (NAT rebinding, both sides);
  (B) the joiner's `startPathMonitor` checks the current path every 1s and, after 3s of silence, probes the other
  known candidates (incl. the host's relay) and moves to the first that answers, then PINGs kwik. Not covered (same
  as libwebrtc without ICE restart): a joiner's *own* TURN allocation dying with its 5-tuple. Test with
  `QuicProbe soak` + `-Dkfcudp.test.remotes=ip:port,...` (fake-NAT proxies; relay candidates are kept).
- **`Stun`**, **`Turn`**, **`TurnAllocation`** — minimal STUN/TURN (RFC 5389/5766). `TurnAllocation` must
  (a) refresh the allocation **and re-send ChannelBind for every bound peer** (channel bindings expire at
  600s and permissions at 300s; an allocation Refresh does not renew them — forgetting this dropped every
  relay player at ~10.5 min), and (b) release on close with a `LIFETIME=0` Refresh (UDP gives coturn no
  close signal; leaked allocations caused `486 Allocation Quota Reached` server-wide)). **Host order matters:** kwik's `ServerConnector.close()` closes the socket it was given, so `QuicHost.close()` calls `agent.releaseTurn()` *before* `server.close()`; releasing after it failed with "Socket closed" and every opened/closed room (invite-code regeneration spam) leaked one allocation until the per-UUID quota (8) gave 486 to that account's next join. Leaked ones last ~10 min (coturn seems to clamp short lifetimes up to its 600 s default — inferred, not read from coturn). Test: `-Dkfcudp.dev.auto=host -Dkfcudp.dev.reopen=12` (use a fresh dev account; the quota is per UUID) and expect no `486` / `allocation 해제 실패` lines.
  **TURN over TCP:** if UDP allocate gets *no response at all*, it retries over TCP on the same port —
  client↔server only; the relay leg stays UDP. Frames are split like pion's `consumeSingleTURNFrame` (STUN =
  20+len, ChannelData = 4+len padded to 4) and **re-injected into the same UDP socket via its own loopback
  address**, so kwik and `IceSocket.receive` are unchanged (`fromServer`/`sendToServer` are the only TCP-aware
  points; the `WAKE` self-packet is filtered first). `-Dkfcudp.turn.forcetcp=true` skips UDP for testing.
  Server side: 1.4 uses its **own coturn instance** (`use-auth-secret`; ports and deploy scripts live in `server/ops/`).
  TCP 80 belongs to Caddy: kro.kr shares Let's Encrypt's weekly limit, so certificates often
  come from ZeroSSL, which only validates via HTTP-01 on port 80 — don't hand 80 to TURN. The original coturn keeps static users for the legacy
  clients and must not be touched — coturn can't serve static users and `use-auth-secret` at once.
- **Reference implementations — compare against these before changing `quic/`.** Local copies (gitignored)
  live in `server/local/ref/`: `libwebrtc/m137` (the p2p/TURN code 1.2.3 actually ran — webrtc-java 0.14.0
  was built from `branch-heads/7204`, between m137 and m144, whose TURN logic is identical) and `turn`/`ice`
  (pion, Go — easier to read). Every relay bug so far was behavior these already had: TURN/STUN requests must be
  **retransmitted** (RFC 5389 §7.2.1; RTO 200ms doubling), **438 Stale Nonce → take the new NONCE and resend**
  (coturn expires nonces after 600s by default), and never touch the shared socket's `SO_TIMEOUT` while kwik reads it.
- **Patched kwik congestion control** (`src/core/java/tech/kwik/core/cc/NewRenoCongestionController.java` — it must live in `src/core/`, never in a client-only class set: when it did, a dedicated Fabric server failed every QUIC connection with "Cannot load class … in environment type SERVER" (found 2026-11-28), LGPL, a modified copy of kwik 0.11's class): loss cuts cwnd to 4/5 (not 1/2), congestion-avoidance growth ×2, min window 4 packets. Same name/package, so it shadows the bundled original (our classes come first, `duplicatesStrategy = EXCLUDE`). Reason: relay paths with ~1% loss made stock NewReno crouch for too long (stutter). Benchmarked with a lossy UDP proxy harness (1% loss, 60ms RTT: echo median 87→70ms, chunk throughput ~1.7×); a harder bottleneck makes it a bit more tail-latency-prone — don't make it more aggressive without re-measuring. Re-diff against kwik when upgrading it.
- **`KwikLog`** — kwik → slf4j adapter (kwik has no default logger). Warnings only; `-Dkfcudp.quic.verbose=true`
  turns on flow/congestion/recovery logs. kwik's "sender is looping in busy wait; got 3 iterations" is benign
  (sub-ms ACK timers round to 0) and is demoted to DEBUG.
- Shutdown runs off the render thread and lowers `ServerConnectorImpl.DEFAULT_CLOSE_TIMEOUT_IN_SECONDS`
  (the 30s default froze the game on world close). The joiner enables kwik's `keepAlive` (PING every 15s) so
  the connection and the NAT/relay path survive quiet periods (host idle timeout is 30s).
