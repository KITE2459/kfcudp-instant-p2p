---
name: stonecutter-build
description: Use when building, switching Minecraft versions, adding a new version, or touching Stitcher //? splits, the gradle/ build scripts, CI matrix, or the jar dependency bundling.
---

# Multi-version build (Stonecutter)

The repo root is a **Stonecutter** controller project (`settings.gradle.kts`), not a directly
buildable Loom project. `src/` at the repo root is the editable source for whichever version is
currently **active** (`stonecutter.gradle.kts`, default `1.21.5` = `vcsVersion`, the state that
should be committed). Stonecutter generates a separate, preprocessed copy of `src/` per declared
version under `versions/<mc_version>/` (gitignored) at build time.

Version-specific API differences are marked inline with Stitcher's `//? if <cond> { ... //?}`
comment syntax (see `P2PBanManager.java`'s `profileId`/`profileName`/`isHost`/`requireAdmin`
helpers, `RoomListScreen.keyPressed` (three-way split), `CustomRoomScreen`'s `CyclingButtonWidget.builder`, and
`ServerAddressMixin` for real examples). Per-version dependency values (Yarn build, Fabric API)
live in `stonecutter.properties.toml`, keyed by `["<mc_version>"]` tables.

```bash
./gradlew ":1.21.11:build"       # build one version
./gradlew "Set active project to 1.21.11"   # switch the editable src/ to a different version
./gradlew "Reset active project"            # normalize src/ back to vcsVersion (1.21.5) before committing
./gradlew buildAllVersions                  # build every declared version, collect jars in versions/all/
```

The root project itself has no Loom-provided `build` task (Loom only applies to the per-version
subprojects) — `stonecutter.gradle.kts` registers one explicitly so that running `build` by
**name only** (no `:path:` prefix) — e.g. IntelliJ's Gradle tool window "kfc-udplib [build]" run
config, or plain `./gradlew build` from the root — also builds every version and finalizes into
`versions/all/`, same as `buildAllVersions`. A path-qualified single-version build
(`:1.21.5:build`) is unaffected and stays fast, since it doesn't match that task by name.

Building **all** versions in one invocation is memory-hungry (parallel Loom/remapJar per node);
`org.gradle.jvmargs=-Xmx1G` in `gradle.properties` is enough for one version at a time but will
OOM the daemon on `buildAllVersions` — bump the heap (e.g. `-Xmx4G`) if you need that task.

**Always run "Reset active project" before committing** — the working tree should reflect
`vcsVersion`, not whatever version you last built/tested against.

Two eras are wired up: 1.21–1.21.11 (obfuscated, Yarn, `gradle/build-fabric-1.21.gradle.kts`, Java 21) and 26.1–26.4
(unobfuscated, Mojang mappings, `gradle/build-fabric-26x.gradle.kts`, Java 25). Stitcher splits in `src/` are written
relative to the 1.21.5 active source, so a new 1.21.x patch mostly compiles as-is and only needs a split
where an API really changed (e.g. `ClickEvent`/`HoverEvent` became records in 1.21.5 — see
`room/McClient.kfcudp$copyOnClick`). Each jar's `minecraft` dependency is pinned to its exact version.
Loom for 26.x is pinned to 1.19.7 (needs Gradle 9.8; 1.17/1.18 crash on LWJGL `3.4.3-mojang` in 26.4). Keep the CI matrix in `.github/workflows/build.yml` in sync with `settings.gradle.kts`.

## Build & run (single version / day-to-day dev)

```bash
./gradlew ":1.21.5:build"
```

```bash
./gradlew ":1.21.5:runClient"
```

- `runClient` launches a dev Minecraft client (Fabric Loom); the game runs under `versions/<v>/run/` (gitignored). There is no server entrypoint that matters — see below.
- CI (`.github/workflows/build.yml`) runs a matrix build (`:<version>:build` for each declared version) on every push/PR with JDK 25; local toolchain target is Java 21.
- The mod version is set in `stonecutter.properties.toml` (`mod.version`), not a build script.
- There are **no unit tests** in the mod. "Testing" means launching `runClient` and exercising a connection.
  For the transport alone there is `quic/QuicProbe` — a headless harness that runs the real
  `QuicHost`/`QuicClient` (host/join/closetest modes) so NAT traversal can be checked by one person
  (`java -cp instant-p2p-*.jar kfc.udp.client.quic.QuicProbe host|join <ROOM>`).
- Always build with plain `./gradlew build` from the root (all versions → `versions/all/`). The same run also builds the Paper and Velocity plugin modules (`:paper`, `:velocity`, not Stonecutter versions) and `tools/MergeJars.java` merges them into the SAME jar (`plugin.yml`, `velocity-plugin.json`, unrelocated `kfc/udp/{core,paper,velocity}`, manifest `paperweight-mappings-namespace`), so a release is ONE jar `instant-p2p-<ver>.jar` that loads on Fabric (client and dedicated server), Paper and Velocity. Verified with that one jar on Paper 1.21.11, Velocity 3.5.1 (+ Paper and Fabric backends).
- Logs to read when debugging a connection: host `versions/26.3/run/logs/latest.log`, joiner
  `%APPDATA%/PrismLauncher/instances/Fabric 26.3/minecraft/logs/latest.log`.

## Dependency packaging

`gradle/build-fabric-1.21.gradle.kts` and `gradle/build-fabric-26x.gradle.kts` bundle **kwik and its runtime deps** (agent15 = TLS 1.3, hkdf,
siphash — ~650KB, pure Java, no natives) into the mod jar, stripping signature files. The bundling block must
read **`runtimeClasspath`**, not `compileClasspath`: kwik's POM puts agent15/hkdf/siphash in runtime scope,
and missing them only shows up in-game as `NoClassDefFoundError`. Keep both build files in sync.
kwik is **LGPL-3.0** (the mod itself is MIT since 1.4.1; releases up to 1.4.1 were CC0).

**Decided not to do (2026-12): compile 1.21.x with Mojang names too.** Measured: it removes ~2,250 duplicated lines (Yarn side outside gui ≈1,900 + mixins ≈360; branch blocks 431 → ~280), but the Yarn gui (~2,730 lines) must be *translated*, not deleted (1.21.x keeps the old drawing API; 26.x has `GuiGraphicsExtractor` and new input events), and mixin refmaps, NeoForge `NeoRemap` and all 17 versions need re-verification. Revisit if 1.21.x support is cut or the gui is reworked.
