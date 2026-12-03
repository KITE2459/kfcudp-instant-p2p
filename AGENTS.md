# AGENTS.md

Guidance for coding agents (Claude Code, omo, etc.) working in this repository. Details live in skills: edit `.agents/skills/`
(the source) and run `tools/sync-skills.sh` to mirror it to `.claude/skills/`, the only place Claude Code looks. This file keeps
only what is needed on every task. `CLAUDE.md` holds just the line `@AGENTS.md` (Claude Code 2.1.280 does not read AGENTS.md on
its own), so write guidance here, never there.

## What this is

A **client-side Fabric mod** (Minecraft 1.21–1.21.11 on Java 21, 26.1–26.3 on Java 25) that lets players connect
without port forwarding by typing a magic address into the vanilla Multiplayer screen. One transport, selected by prefix:

- `quic.<inviteCode>` — P2P tunnel over **QUIC** (`tech.kwik:kwik`) with a **hand-rolled ICE layer** (STUN hole punching +
  TURN relay fallback). Main path; players only see the bare invite code, the mod adds the prefix.

The host opens a singleplayer world to LAN and relays its TCP port through QUIC. Everything is done by intercepting vanilla
networking with Mixins — no server-side mod, no custom protocol visible to Minecraft.

History: until 1.2.3 the transport was WebRTC (`dev.onvoid.webrtc`, ~31MB of bundled natives; old code at git `030ad57`);
1.3 replaced it with QUIC (jar ~1MB, no natives). Comments in `quic/` saying
"libwebrtc did X for free" explain why something is hand-written — read them before simplifying.

## Language and conventions

- Comments and commit messages are written in **Korean**. Match that.
- `.gitignore` ignores `*.md`, `.claude/` and `server/` because the main developer's working folder also holds the
  **public** repo, which shares this file. `AGENTS.md`, `.agents/skills/` and `.claude/skills/` are the exceptions and are
  tracked (in the public repo too). The full repo is synced from that folder by `server/tools/gitfull.sh` (an INCLUDE
  allowlist) - add any new top-level path there.
- **Where code goes** follows skill `project-structure`: mod code in its feature package, mixins in `mixin/<area>/`, server scripts
  in `server/ops/` (they run on the server) or `server/tools/` (they run on a PC or in CI). When a feature's files change, update its
  feature map (`.agents/skills/project-structure/references/features.md`) in the same commit.
- User-visible strings are never hard-coded in one language: `assets/instant-p2p/lang/{en_us,ko_kr}.json`. Command feedback and
  refusal messages use `P2PBanManager.msgFb(key, englishFallback, args)` (`translatableWithFallback`: localized for clients with
  this mod's lang, readable English for vanilla LAN joiners); strings that must travel as `String` (exceptions) use `L10n.t(key)`.
- Terminology shown to players: **Direct** (never "P2P") and **Relay**. "P2P" as a generic tech term in class names is fine.
- Mod id is `instant-p2p`; Java package `kfc.udp` and class names (`KfcudpClient`) are deliberately unchanged.
- Never use `/** */` inside an inactive Stonecutter `/* */` branch.

## Build (details: skill `stonecutter-build`)

Repo root is a **Stonecutter** controller; `src/` is the editable source for the *active* version (default `1.21.5`).

```bash
./gradlew ":1.21.5:build"                    # one version
./gradlew ":1.21.5:runClient"                # dev client (runs under versions/<v>/run/)
./gradlew "Set active project to 1.21.11"    # switch editable src/
./gradlew "Reset active project"             # REQUIRED before committing (back to 1.21.5)
./gradlew build                              # all versions -> versions/all/instant-p2p-<ver>.jar (needs -Xmx4G) — SIGNED on every build (update-manifest.json + .sig next to the jar via `sign-release.sh build`; no key => the build fails, CI sets SKIP_SIGN=1; it also writes `version.patch.json` + `new-build-hash.txt` = the pieces to merge into the server's version.json / client-policy.json by hand, see server/ops/README.md). ONE jar for everything: Fabric client + Fabric server (17 versions) + Paper plugin + Velocity plugin
./gradlew :velocity:jar                      # Velocity plugin module only (intermediate; it is merged into the single jar)
./gradlew :paper:jar                         # Paper plugin module only (intermediate; merged into the single jar)
./gradlew :core:loginProbe                   # operator login against FAKE Microsoft/Xbox/Minecraft servers (login, refresh rotation, expiry, errors) - must end with ALL OK
./gradlew release                            # Git Bash: preflight -> build -> sign manifest -> verify -> server/local/releases/<version> (atomic; see server/ops/README.md)
```

- **NeoForge (1.21–1.21.11 and 26.1–26.3, client + dedicated server)**: nodes `<26.x>-neoforge` (`settings.gradle.kts` loop `version("$v-neoforge", v)`, buildscript `build-neoforge.gradle.kts`, ModDevGradle; NeoForge build numbers in `stonecutter.properties.toml`, 26.1/26.1.1 are beta-only) share `src/` with the Fabric nodes. Fabric API/Loader calls in shared code are NOT changed: `src/neoforge/java/` holds same-named `net.fabricmc.*` compat classes (Event lists fed by `Bridge`/`ClientBridge` from NeoForge events; `Net` collects payload types/handlers for `RegisterPayloadHandlersEvent`, optional channels; mixins `ScreenInvoker`, `ChatBroadcastMixin` (= ServerMessageEvents), `ServerLoginMixin` (= QUERY_START; NeoForge `PlayerNegotiationEvent` is never posted in 26.x)). NeoForge mod ids cannot contain `-`, so the id is `instant_p2p` (assets stay `instant-p2p`; the compat `FabricLoader.getModContainer` maps `-` to `_`). The only `@Mod` is `kfc.udp.nfmerged.NeoEntry`; it starts `KfcudpNeoForge(modBus, pkg)` (client -> `KfcudpClient`, dedicated server -> `KfcudpServer`). **Universal jar**: `tools/MergeJars.java` takes `neo:<mc>=<neoforge node jar>` inputs, makes NeoForge groups `n0…` (same relocation idea as the Fabric `g0…`, plus `net/fabricmc/**` -> `kfc/udp/nN/compat/**` so the compat classes never clash with the real Fabric API), writes `META-INF/neoforge.mods.toml` (mixin configs per group, version ranges widened) and `neo.<mc>=nN` + `pkg.<package>.*` keys in `instant-p2p-variants.properties` (read by `NeoVariants`/`NeoMixinSelect`, which live in `kfc/udp/nfmerged/` and are not relocated). `./gradlew mergeJars` collects the NeoForge node jars automatically. Tests: `./gradlew ":26.3-neoforge:runClient"` (same `-P` options as Fabric; `-Dkfcudp.dev.auto=pause` opens the pause menu for screenshots; `-Dkfcudp.debug.net=true` shows payload logs), `tools/neo-jar-test/` (universal jar on a NeoForge dev client), and a real NeoForge server install + the built jar (installer from maven.neoforged.net). Verified 2026-12-01 with the universal jar: real NeoForge dedicated servers on every version 1.21.1–26.3 (1.21 and 1.21.2: load + adapter start only), NeoForge dev clients load on every version except 1.21, NeoForge host + Fabric guest on 1.21.5/1.21.11/26.3, Fabric host + NeoForge guest on 1.21.5/26.3, Fabric dedicated servers one per group g0–g8; earlier NeoForge<->NeoForge on 26.x; real NeoForge dedicated servers with the universal jar (join, chat/cmd host log, `p2p ipban` blocks at login, no IP stored, `ipunban`). **1.21.x**: the shared source is Yarn-named, so the `1.21.x-neoforge` nodes compile only `src/neoforge` (Mojang names, shim) and `neoAssemble` (in `stonecutter.gradle.kts`) takes the Fabric node jar (intermediary names) through `tools/NeoRemap.java` (TinyRemapper intermediary->Mojang from the Loom cache + Mojang mappings, HARD mixin extension for `@Shadow`, mixin refmap values rewritten with a hierarchy-aware lookup) and overlays the shim jar; the result is shaped like a 26.x node jar so `MergeJars` treats both the same (refmaps are carried per group). The shim must match the real Fabric API shapes the Fabric build calls (interfaces vs classes, descriptors, return types): check with a bytecode comparison of the remapped jar against the shim jar (every `net/fabricmc` reference must exist). `kfc/udp/nfmerged/` (NeoEntry, NeoVariants, NeoMixinSelect, Compat) is the only code that is not relocated per group; `kfc/udp/core/**` is no longer relocated either (one copy). Dev test of a 1.21.x NeoForge client: `tools/neo-jar-test` with `-Pnf=21.x.y -Pjava=25` (21.x loads the jar from `run/mods/`). Fixed: NeoForge dedicated servers (seen on 1.21.9, 1.21.10 and 26.3) crashed on a tunnel join in roughly a fifth of runs - vanilla `PrepareSpawnTask.start` (1.21.9+) runs on the Netty thread and touches the chunk distance manager while the server thread ticks, corrupting fastutil sets (no kfc frame in any stack; the same flow without the mod or with a direct join was clean in 20+ runs). `src/neoforge/.../mixin/PrepareSpawnThreadMixin` (`@Pseudo`, skipped on versions without the class) moves `start` onto the server thread; 14 full runs afterwards (1.21.9 x3, 1.21.10 x5, 26.3 x5, 1.21.5 x1) had no crash. NeoForge 1.21 / 1.21.2 are Java-21-only (their Mixin cannot read Java 25 class files) and need a security-patched Java 21 (>= 21.0.13; the signaling server rejects an older one with `java-old`) - verified 2026-12-01 with Temurin 21.0.13.1: real NeoForge dedicated servers (full flow: join, chat/cmd log, ipban, no IP stored, unban) and NeoForge dev clients as host with a Fabric guest on both 1.21 and 1.21.2; that run found and fixed `ServerPlayNetworking.send` in the shim throwing `Payload may not be sent to the client` on NeoForge 21.0 (it now sends only when `hasChannel`). NeoForge backend behind Velocity 4.3.1 (`role: backend`, 26.3) verified: sign/book/anvil/death/blocks/cmd/chat reach the host log through the proxy, no tunnel on the backend, no IP. The universal jar is also checked on Fabric dev clients of every group (g0-g8, via `tools/fabric-jar-test/run-matrix.sh <jar>`: mixins applied, room list reachable). Not done: NeoForge client on production launchers (only dev runs), real Microsoft login (waiting for Mojang's app approval). The universal jar grew ~3MB (kfc classes are duplicated per NeoForge group). Fabric-only iteration code in `stonecutter.gradle.kts` uses `fabricVersions` (excludes `*-neoforge`).
- **Jar size**: everything under `src/fabric` is copied once per version group (Fabric g0–g8, NeoForge n0–n10 = 20 copies), `core` once, so version-independent logic belongs in `core`. Measured 2026-12: sharing identical classes between groups saves only ~0.4MB (the main packages differ in every group), so do not rewrite `MergeJars` for it. `kfc/udp/client/DevAuto*` (dev-only test hooks) is dropped from the merged jar by `MergeJars.read`; `KfcudpClient` tolerates the missing class, so a dev run of the jar has no `-Dkfcudp.dev.auto`.
- Version splits use `//? if <cond> { ... //?}`; per-version dependency values are in `stonecutter.properties.toml`
  (`mod.version` is set there too). Keep `.github/workflows/build.yml` in sync with `settings.gradle.kts`.
- **Mod version = `a.b` or `a.b.c`** (release.main.minor, from 1.8 on; comparison and the update manifest take up to 4 numeric parts).
  Public rooms (공방) are compatible when the **first two parts match** (`PublicRoomIds.compatVersion`; the lobby hash uses only those; the signaling server computes the same rule from the host's `?v=` in `roomindex.go` `compatVersion` and also merges 1.7.3+ into the 1.7.4 list; the rule lives in three places - root mod, `minor/`, Go - tied by the shared cases `tools/compat-cases.txt`: `:core:test`, `minor/tools/CompatCheck.java`, server `go test`; change all four together),
  so `1.8.1` sees `1.8` rooms and `1.9` is separate. UI fixes and bug hotfixes go in the third part (`1.8.1`, `1.8.2` …); bump the second
  part when the protocol or features change. The first line of every release note, `a.b.x간에 공방이 호환됩니다` (en: `Public rooms are compatible across a.b.x.`), is added from the version number — never write it in `changelog.json`: `tools/release-notes.jq` adds it to the update manifest (so old jars see it), `ReleaseNotes.withCompatLine` to the notes bundled in the jar (change both together). (The 1.7.4.x line in
  `minor/` keeps its old rule: first three parts.)
- **Unit tests** live in `src/core/test/` (JUnit 5, `./gradlew :core:test`, ~10 s, no game needed; they run in `src/core/build/test-work/` so config files do not touch the repo): `PublicRoomIds`, version compare, `SignalingMsg`, `ChatShield` (`tools/shield-cases.json`), `BanList`/`AdmitList`/`OpList`. `TestEnv` installs a minimal `CoreEnv`. Put new platform-free logic in `core/` with a test first; run `:core:test` after every core change, then the slower checks: `runClient` + a real connection, or headless `quic/QuicProbe`. The Minecraft-bound layers (`src/`) still have no unit tests.
- **Real-client tests** live in `tools/e2e/` (shared `lib.sh`; each script prints PASS/FAIL lines and exits with the number of failures; they only touch the test signaling server (444) and restore it on exit): `join.sh <ver>` (host opens a public room, guest clicks its row in the room list, joins, chat) and `matrix.sh` (all 17 Fabric versions), `popups.sh <ver>` (capacity / broadcast / Discord-only confirm popups), `neo.sh <ver> neo-host|neo-guest` and `neo-matrix.sh` (NeoForge client from the universal jar against a Fabric client, both directions, 1.21 and 1.21.2 on Java 21), `count.sh <ver>` (public-room player count in the list: 1 host, 2 with a guest, 1 after the guest leaves), `listtrace.sh` (the signaling server's "announced but not listed" log), `paper-velocity.sh` (needs `UJAR=<jar>`). `layout.sh <ver>` captures the room-list screen at a given `WIN=<w>x<h> GUI=<scale>` (default 1920x1080, GUI 4) for pixel checks against the vanilla server list (`EXTRA="-Dkfcudp.dev.outdated=1.7.6[:link]"` fakes the update banner). NeoForge runs need a jar that still contains `DevAuto`: `SKIP_SIGN=1 ./gradlew mergeJars -PdevJar` writes `versions/dev/instant-p2p-<ver>-dev.jar` (the distributable jar in `versions/all` is untouched). `tools/fabric-jar-test/run-matrix.sh <jar>` loads the real distributable jar on one version per Fabric group. Settings files of the two dev clients are rewritten by every run (`start_host`/`start_guest`), so a previous test cannot leak `discordOnly` and the like. Run one test at a time. Dev-only switches used by them: `-Dkfcudp.dev.auto=roomjoin:CODE`, `-Dkfcudp.dev.confirm=true` (press "continue" on warning popups), `-Dkfcudp.dev.max=N`, `-Dkfcudp.dev.title=…`.
- Bundling kwik deps must read `runtimeClasspath` (not `compileClasspath`); keep both build files in sync. kwik is LGPL-3.0, the mod MIT.

## Layers (what goes where)

`src/core/` (platform-free) holds everything that does not need Minecraft/loader APIs: transport, signaling, config (`core.config.P2PConfig`), auth (`core.signaling.MojangAuth` over `CoreEnv.session()`), update check/apply, room list/roles, ban/whitelist/admit/op/expel **data** (`core.moderation.BanList`/`WhiteList`/`AdmitList`/`OpList`/`ExpelList`), report + recent chat/players (`core.moderation.ReportClient`, `core.chat.ChatContext`, `core.room.SessionRoster`), `core.quic.QuicBridge`, streamer links, server-adapter console (`core.server.P2pConsole`). Game-facing flows are written against the **game-api ports** in `core.game` (`GameServer`, `GamePlayer`, `RoomContext`) so they have no Minecraft types and no version branches: `core.moderation.AdmitFlow` (admit), `ModerationCommands` (ban/ban-ip/pardon/kick/op/deop/admit meaning, replies via `Reply`), `LoginGate` (login refusal order, returns a `Refusal` key) and `ExpelFlow` (expel/readmit/kick by grade) - each tested in `src/core/test` with `FakeGame`. Their Minecraft side is the adapter `client/moderation/McGame` (`ModerationServer`; Yarn/Mojang branches live there) behind `AdmitGate`/`P2PBanManager`/`ExpelManager`, which keep only registration (brigadier, packets, mixin entry points). Migrate other features the same way (port + core flow + core test + adapter). A platform tells core what it needs only through `CoreEnv` (default methods: `session`, `ownJar`, `runOnGameThread`, `tellLocal`, `toast`, `hideChat`, `onLatestVersionHint`, `activeRoomCode`, `captureChatProof`/`captureSigns`/`captureBooks`, `currentSession`, `onlinePlayers`). Loader/game glue stays in the layer for that platform: Fabric+NeoForge client (`src/fabric/java/kfc/udp/client`, NeoForge through the `src/neoforge` compat shim: mixins, gui, command registration, networking payloads, `P2PBanManager`/`P2PWhitelistManager`/`ExpelManager`/`AdmitGate` = commands and kicks on the server object), Fabric server (`src/fabric/java/kfc/udp/server`), `src/paper/`, `src/velocity/`. New logic that does not touch Minecraft goes in `core/` first.

- **Where room and chat logic lives**: host room state/invite code/room info = `core.room.HostRoom`, what the joiner got from the host = `core.room.GuestRoom`, signaling/server notices -> lang keys = `core.room.HostNotices`, public list filter/order = `core.room.RoomListFilter`, chat flood/slow mode/ChatShield gate = `core.chatguard.ChatGate`, sign/book change history = `core.hostlog.SignHistory`/`BookHistory`. Which rooms to show without flicker = `core.room.RoomListState`, in-room ranks and what they allow = `core.room.Ranks`, report/block screen contents = `core.room.PlayerListView`, wizard tag input = `core.room.TagInput`, new-version alert timing = `core.update.UpdateAlerts`. Terms-consent record = `core.consent.ConsentStore`; screen math with no game types = `core.ui` (`DocLayout`, `TextWrap`, `Scrollbar`, `TextMeasure`); command names = `core.chatguard.CommandNames`; wizard steps = `core.room.WizardSteps`, wizard values/summary/config apply = `core.room.WizardForm`; streamer search rows = `core.streamer.StreamerPicker`. All three server adapters answer `p2p …` through `core.server.P2pConsole`. **After moving logic into core, delete the old copy and check the new function has a caller** (a leftover copy once left core code that only tests ran). The client side is split by job: `room/RoomHosting` (open/apply/close), `room/McClient` (per-version client and integrated-server API names), `room/HostCallbacks` (transport events -> screen), `room/RoomJoin`, `gui/room/PauseMenu`.

## `minor/` — patches for the previous release line

`minor/` is a complete, separate Gradle project holding the source of the **1.7.4.x** line in production (currently 1.7.4.3, old
folder layout: `src/client`, `src/main`, `core/`, `paper/`, `velocity/`). The root build does not include it and changes to the
root `src/` never reach it. Patch that line there: `cd minor && ./gradlew build` (JDK 25; `SKIP_SIGN=1` to skip signing), then sign
with `server/tools/sign-release.sh <release folder>` and publish test -> prod. Its guidance is this file (it has no AGENTS.md).

## Source layout

Final layout (everything under `src/`; each folder name is its role):

```
src/core/       platform-free logic (Gradle module :core, package kfc.udp.core) — JUnit tests in src/core/test
src/fabric/     Fabric side: client + dedicated server + common mixins in ONE Stonecutter source set (java/, resources/)
src/neoforge/   NeoForge compat layer (same-named net.fabricmc.* classes -> NeoForge events) + NeoForge entry
src/paper/      Paper plugin (:paper)       src/velocity/   Velocity plugin (:velocity)
resources/      shared assets (lang, terms, textures, changelog.json)      gradle/   build scripts per node type
```

- `src/core`, `src/paper`, `src/velocity` are plain Gradle modules (`java/`, `resources/`, `test/` directly under the folder; `settings.gradle.kts` sets their `projectDir`).
- `src/fabric` and `src/neoforge` are Stonecutter source sets named `fabric` / `neoforge` — Stonecutter finds `src/<source set name>` and converts the `//? if` branches per node, so **do not set `srcDirs` for them by hand** (that bypasses the per-node copy) and do not rename the folders without renaming the source set.
- The old Loom split (`src/client` + `src/main`) is gone. Its compile-time guard (client classes must not be used by code that also loads on a dedicated server) is replaced by the Gradle task `verifyEnvSplit` (`stonecutter.gradle.kts`, runs before `build`/`mergeJars`): files in `server/`, `client/mixin/common/` and the server-side `merged/` entry points must not reference `net.minecraft.client`, `fabric.api.client`, `blaze3d` or `kfc.udp.client.{gui,KfcudpClient,…}`. Keep server-loaded code in those places.
- Build scripts live in `gradle/` (`build-fabric-1.21.gradle.kts`, `build-fabric-26x.gradle.kts`, `build-neoforge.gradle.kts`, wired by `settings.gradle.kts` `.buildscript(...)`); the Fabric scripts declare the custom source set `fabric` (classpath/jar/dev-run wiring is explicit there: `fabric.compileClasspath`, `sourceSets.main { runtimeClasspath += fabric.output }`, `jar { from(fabric.output) }`, `loom.mixin.add(fabric, …)`). Shared assets live in `resources/assets/` and are added to the source sets with `resources.srcDir`.
- `src/fabric/java/kfc/udp/` holds the feature packages under `kfc.udp.client` (`signaling/`, `room/`, `moderation/`, `chatguard/`, `hostlog/`, `streamer/`, `gui/{room,safety,consent}/`), the server adapter `kfc.udp.server`, common mixins `kfc.udp.client.mixin.common`, and the entry/merge glue `kfc.udp.merged`. Two mixin configs: `instant-p2p.client.mixins.json` (mixins in `kfc.udp.client.mixin.<area>`, listed as `<area>.<Name>`) and `instant-p2p.common.mixins.json` (loads in both environments; its `server` list only on a dedicated server). A mixin target rename in a new MC version fails at load (`defaultRequire 1`) — re-check them per version.

## Address routing (Mixins)

- `ConnectScreenMixin` (`ConnectScreen.connect` HEAD) routes by prefix: `quic.` → `QuicBridge.parseRoomId` (`[A-Z0-9]{4,32}`,
  uppercased; anything else falls through to vanilla) + `QuicBridge.start(roomId)` opens a local TCP listener and MC reconnects to
  `127.0.0.1:<port>`.
- `ServerAddressMixin` (`MultiplayerServerListPinger.add` HEAD) never pings `quic.` entries (keeps the invite code out of DNS).

## Where the details are (skills)

| Task | Skill |
|---|---|
| where code goes (mod packages, mixin areas, `server/ops` vs `server/tools`), feature → files map, deploy and release workflows | `project-structure` |
| `src/fabric/.../quic/` (QuicHost/Client/Ice, TURN, kwik, ticket, path recovery) | `quic-transport` |
| mod-side signaling, auth tokens, public room list | `signaling-client` |
| Go signaling server, reports, sanctions, host log, consent, admin page | `signaling-server` |
| React admin UI `server/admin-web/` (DESIGN.md, oh-my-design skills installed only under its own `.claude/`) | its `AGENTS.md` |
| Stonecutter, versions, CI, jar bundling | `stonecutter-build` |
| policy: what is decided / enforced / still open for reports, sanctions, logging, consent, streamers, 공방·초방, admin tool | `operations-policy` |
| policy: logging, retention, handing logs over | `policy-logging` |
| policy: streamer grades, relay default, streamer tag, in-room powers | `policy-streamer` |
| policy: 공방/초방, donation servers, automatic detection | `policy-public-room` |

## Core module (`src/core/`)

Pure-Java Gradle module `:core` (package `kfc.udp.core`, no Minecraft/Fabric imports): the QUIC transport (`core.quic`: QuicHost/Client/Ice, TURN, `HostHooks`),
signaling transport (`core.signaling`: `WebSocketClient`, `SignalingMsg`, `SignalingRtt`), public room announce (`core.room.PublicRoomAnnouncer`), `Reject`, `PublicRoomIds`, `HostBridge` (host side facade: start/stop the tunnel, public room announce; `QuicBridge` in the client only delegates), `core.auth.SessionAuth` + `McSession` (Mojang joinServer/hasJoined identity flow, any session source), and `core.server` (server adapters: `ServerConfig` = `p2p-server.json` with a persistent invite code, `ServerPlatform` = what an adapter tells the core, `ServerRoomService` = open/close/regenerate/status + 30 s heartbeat; `ServerProbe` = headless harness, `gradlew :core:serverProbe`). **Fabric dedicated-server adapter** = `src/fabric/java/kfc/udp/server/KfcudpServer` (same jar as the client mod, `server` entrypoint via `kfc.udp.merged.ServerEntry` + `Variants`, in `src/fabric/java/kfc/udp/merged`): opens the server port as a fixed invite-code tunnel from `config/instant-p2p/p2p-server.json` (code and `hostKey` created once; the key lets a restart reuse the same code at once), console-only `/p2p status|reload|regenerate|login|logout|consent [accept]`, public-room player count = players actually in the game (direct + P2P; behind Velocity = players connected to a backend, counted on the proxy). Every host reports it in the room announce and the signaling server shows it as reported (range 0-1000 only; stats and sanctions use the journal, never this number). Max = the server's `server.properties` (Paper/Fabric/NeoForge server), the room setting (LAN room), `velocity.toml` `show-max-players` (proxy; display only). Test it with the real merged jar on a real Fabric server (dev `runServer` hides jar problems — e.g. client-source classes are refused on a server). A server adapter never forces relay (no `relayOnly` setting; `HostHooks.relayOnlyNow()` is false) and handles a joiner's real IP at the same level as the client mod: tunnel joiners stay `127.0.0.1` for Minecraft and plugins, the adapter keeps port->IP in memory only (`ServerCoreEnv.tunnelIps`), checks IP bans at login (`ServerRoomService.loginCheck`), and stores bans only as HMAC-SHA256 tags in `banned-ips.json` (`IpBanList`, key in `~/.instant-p2p/keys/<serverId>.ipban.key` via `core.auth.KeyFile`); never log/print an IP, console `p2p ipban <player>|ipunban <tag>|iplist` (relay joiners are never IP-banned - their source is the TURN server; Fabric checks at QUERY_START via a type-based reflection on the login handler, Velocity at PreLoginEvent; verified on Fabric 1.21.5/1.21.11/26.3 and Velocity 3.4.0/3.5.1/4.3.1; a relay joiner on Fabric is stopped by the vanilla `ban` (verified), on Velocity there is no ban list of its own - use a ban plugin or the backend's ban); a joiner may still choose relay for itself. Behind a proxy the operator account lives **only on the proxy** (`p2p login` / `p2p consent accept` on the Velocity console; a `role: backend` server answers those commands with a pointer to the proxy and needs no account). Operator identity: `p2p login` = Microsoft device-code login (`core.auth.MsLogin` → `ServerAccount`, refresh token kept AES-256-GCM encrypted in `account.dat` next to the config, key in `~/.instant-p2p/keys/<serverId>.key` outside the config folder (`core.auth.TokenStore`, same design as Instant-P2P-Bukkit); tokens never go to logs; needs `msClientId` = an Azure app client ID in `p2p-server.json`, still empty until the owner registers one); without a login only `offlineName` (test server `offline-hosts.json`) works. `p2p consent accept` posts the host consent (`ServerRoomService.CONSENT_REV`, = `core.consent.ConsentStore.REV`). Notes: a 26.x server has `white-list=true` by default; the operator account needs the terms consent recorded on the signaling server and a Java that passes `JreFix`. **Velocity adapter** = `src/velocity/` (Gradle module, merged into the single release jar by `tools/MergeJars.java`; `velocity-plugin.json`, bundles core + kwik; `KfcudpVelocity` plugin, config `plugins/instant-p2p/p2p-server.json`, console-only `p2p status|reload|regenerate`, count = `proxy.getPlayerCount()`; needs Java 21+, `/velocity reload` reopens the room, verified end to end on Velocity 3.4.0 / 3.5.1 / 4.3.1; `online-mode` proxy ⇒ signed-chat claim). **Paper adapter** = `src/paper/` (Gradle module, merged into the single release jar; `plugin.yml`, Bukkit API, `plugins/instant-p2p/p2p-server.json`, same console commands as the others; Java 21+, Folia not supported): standalone it opens the tunnel; behind Velocity (auto-detected from `config/paper-global.yml` `proxies.velocity.enabled` / `spigot.yml` bungeecord, or `role: backend`) it does not. **Host event log on servers (same kinds and JSON as the client mod)**: `core.hostlog.HostEventLog` (moved from the client; sink/active/heartbeat are pluggable) is fed by `src/paper/.../HostLogListener` (join/leave, chat, command, blocks, open, death, sign, book, anvil) and, on Fabric servers, by `server/ServerHostLog` + `HostEvents` (join/leave, chat, block break, open, death) plus the mixins in `src/fabric/.../client/mixin/common` (sign text, book, anvil, block place; `ServerCommandLogMixin` = every command, dedicated server only). That mixin set has its own config `instant-p2p.common.mixins.json` (loads in both environments; its `server` list only on a dedicated server; the merged jar picks per environment via `MixinSelectCommon`, `tools/MergeJars.java` handles the second config + refmap) - a dedicated server has no client classes, so anything it loads must not reference them (Gradle task `verifyEnvSplit`). Anvil is built but has no runtime test on servers; dev clients can drive place/sign/book/commands with `-Dkfcudp.dev.sim=true` (needs op) and `-Dkfcudp.dev.say/cmd` (`+` = space). `Digests` keeps the book hash / sign text format identical for client evidence and server log. **Behind Velocity (`role: backend`)**: the backend only records and forwards (`ServerPlatform.sendToProxy` = plugin message channel `instant-p2p:hostlog`, Paper via `sendPluginMessage`, Fabric via `server/ProxyChannel`); Velocity is the only one that opens the tunnel, sends heartbeats, makes join/leave, and uploads the forwarded events through its own host connection (`HostEventLog.forward` validates kind/size/rate, accepts only messages from a backend `ServerConnection`). Only one adapter may own the tunnel in a network (enable it on the proxy, not on the servers behind it).
It reaches the outside only through `Core.env()` (`CoreEnv`: addresses, versions, `AuthProvider`, translations, `HostHooks`, `PublicRoomEnv`);
the client mod installs `kfc.udp.client.ClientCoreEnv` at the top of `onInitializeClient`, and `QuicProbe` installs its own. Keep MC/Fabric/`kfc.udp.client` imports out of `core/`.
The merged jar carries core per version group like the rest of the mod.

## Host session and bans

- `KfcudpClient` (`ClientModInitializer`, event wiring only) adds `RoomListScreen` (opened from the Multiplayer screen; invite codes are typed there)
  and the "Custom Room" button (pause menu = `gui/room/PauseMenu`, singleplayer). `room/RoomHosting.startCustomRoom(...)` opens the world to LAN (`openToLan`), makes a
  10-char invite code (`core.room.HostRoom.generateCode`) (uppercase + digits without look-alikes) and calls
  `QuicBridge.startHost(code, "127.0.0.1:<lanPort>")`. On disconnect it waits ~2s before stopping the transport so vanilla's `0x1B`
  Disconnect packet is not lost (ghost players) — keep that delay.
- Ban checks run at **LOGIN** (`PlayerManagerMixin` → `PlayerManager.checkCanJoin`) so rejection causes no join/leave chat spam.
  Tunneled joiners arrive as `127.0.0.1`; `QuicHost` maps tunnel-local-port → real IP (kwik's
  `ServerConnection.getInitialClientAddress()`, via `HostHooks` → `P2PBanManager.registerTunnelPort`) so IP bans work.
- Ban lists, ops, whitelist persist as JSON under `config/instant-p2p/` (relative to the game run dir). Commands are re-registered
  on the integrated/LAN server; capacity is gated by `roomMaxPlayers`.
- OPs live in `config/instant-p2p/ops.json` (`P2POpManager`, vanilla format `{uuid,name,level,bypassesPlayerLimit}`). Opening a mod
  room (`startCustomRoom` → `applyToServer`, re-reads the file) puts them on the world's OP list; `/op` and `/deop` edit our file (an
  OP only in the world list is added to it on `/op`); closing the room (`closeRoomGracefully` → `revokeFromServer`) removes every OP
  in our file from the world list, because vanilla writes OPs into the game folder's own `ops.json` and they would outlive the room.
  OPs not in our file are never touched; plain LAN/singleplayer is untouched. OPs are granted at level 2; our ban/kick/op commands
  check op-list membership, not level.
- `/kick` is the vanilla command (selectors, reason, vanilla protects the owner). We only override its requirement to "host or our OP"
  (`moderation/CommandNodes`, reflection — NeoForge applies no mixins to brigadier); do not register a `/kick` of our own, it either
  loses to vanilla's `<targets>` or costs selectors.
- Slash commands mimic vanilla: suggestions exclude players already in the target state (`/op` skips ops, `/ban` skips banned,
  `/whitelist add` skips whitelisted); a no-op answers `Nothing changed…` (fail).
- The host is told when the rendezvous connection drops (first failed reconnect → `signaling_unreachable`, `host_restricted` (403),
  `host_outdated` (426), `host_need_premium` (401)) and when it recovers (`QuicHost.notifySignalingDown`, `HostHooks.onSignaling`);
  without this a dead rendezvous left the room open but unjoinable with no message.

## Hard rules (apply everywhere)

- **Never log or show a peer's real IP** — use sid/nickname/tags.
- **Users and clients are not trusted** (MIT, anyone can patch or re-implement). Client-side "I am official" is never proof;
  anything that matters is enforced on the server. Reports/anomalies are signals for the admin, never automatic sanctions.
- Signaling input is untrusted: `Candidate.parse` is the trust boundary; never parse signaling JSON with substring tricks.
- The jar contains **no TURN credentials**; they come from the server with a Mojang-verified token.
- `server/` (Go server, deploy scripts) is gitignored for the public repo and reaches only the private full repo through
  `gitfull.sh`. Datasets and reference sources (`ref/`, coturn, villas copies) — all kept under `server/local/` — trained model
  files (`triage-*.json`) and keys never go into any repo (`gitfull.sh` EXCLUDE list).
- Admin web page: never use `innerHTML`; keep the strict CSP. Do not propose Tailscale/VPN for admin access (it is a public website).
- **Auto-update compatibility is a hard rule for every release** (old jars decide whether they accept a new one): same signing keys (`UpdateManifest.PUBLIC_KEYS`), manifest `schema: 1` with only additive changes, jar <= 64MB, the `/api/v1/version` + `/dl/…` contract and the baked-in signaling domain, the new jar's sha256 in `client-policy.json` `builds`, never drop a supported Minecraft version silently. Checklist and the real old-jar update test (`tools/update-test/`): `server/ops/README.md` "릴리스 점검표".
- **Production patches go live Monday 09:00 KST only** (hotfixes excepted): upload with `NO_RESTART=1 server/tools/publish-mod.sh prod …` during the week; the Oracle timer `mc-signaling-weekly-restart.timer` (`server/ops/setup-weekly-restart.sh`) restarts `mc-signaling` then. Hotfix = manual restart. Details in `server/ops/README.md`.
- Production signaling is `wss://kite-private-cloud.kro.kr`; the test server is a separate endpoint (`-Dkfcudp.signaling=…`, see `server/ops/README.md`). Changes go to the
  test server first; production only when the owner says so — the `server-deploy` workflow installs on test automatically and on
  production only when someone runs it by hand from `main` with `production` on (our private-repo plan has no environment approval,
  so the workflows use no environments); manual fallback `server/tools/deploy.sh`. Mod update manifests are signed on the releaser's PC
  (`server/tools/sign-release.sh`), never in CI.
- Before changing `quic/`, compare against the reference implementations in `server/local/ref/` (see skill `quic-transport`).

## Logs when debugging a connection

Host: `versions/26.3/run/logs/latest.log`. Joiner: `%APPDATA%/PrismLauncher/instances/Fabric 26.3/minecraft/logs/latest.log`.
