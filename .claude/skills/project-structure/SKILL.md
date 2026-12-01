---
name: project-structure
description: "Use whenever you add, move, rename or look for code in this repository, or touch deploy/release files. Rules for where each kind of code goes (mod packages under kfc.udp.client, mixin and gui sub-packages, the server/ folder with ops/ tools/ docs/ local/), the feature map (references/features.md) that lists the mod, Go server and admin-web files of every feature, and the server deploy and mod release workflows."
---

# Where code goes

Look a feature up in `references/features.md` before changing it: it lists the mod classes, Go files and admin-web files per feature.
**Update that file in the same commit** whenever a feature's files are added, moved or renamed.

## Rules

1. **Mod code goes into its feature package** under `src/fabric/java/kfc/udp/client/`:

   | Package | Holds |
   |---|---|
   | `signaling/` | game-side signaling helpers: `MojangAuth` (tokens), `MojangLookup`, `ModVersionCheck`, `BuildProof` |
   | `room/` | rooms and lobbies: public room browse (announce lives in `core`), member probe, roles (`Roles`, `RoomRoles`), host↔joiner packets (`P2PNet`), recent players |
   | `moderation/` | bans, ops, whitelist, expel, admission gate, report upload (`ReportClient`), reject messages |
   | `chatguard/` | chat and command filtering, chat context, signed-chat proofs |
   | `hostlog/` | host event log, sign and book snapshots |
   | `streamer/` | streamer relay default, streamer search, Chzzk link |
   | `update/` | auto update: signed manifest check (`UpdateManifest`), jar download and swap (`ModUpdater`), release notes (`ReleaseNotes`) |
   | `util/` | `P2PConfig`, `JsonFiles`, `L10n` |
   | `quic/` | `QuicBridge`, the game-side facade for the QUIC transport (the transport itself lives in module `core`, skill `quic-transport`) |
   | `gui/room/` | room list and its tabs, room wizard and settings, channel/filter screens, blocked-players list (it shares `RoomListScreen`'s layout constants) |
   | `gui/safety/` | report screen, safety warning, relay notice |
   | `gui/consent/` | terms and public-room consent |
   | `gui/update/` | update offer and "what's new" screen (`ReleaseNotesScreen`) |
   | `gui/` | widgets shared by several screen packages (`ConfirmPopup`, `DocScreen` — the scrolling document screen under terms and release notes) |
   | package root | entry point and top-level wiring: `KfcudpClient`, `DevBadge`, `JreGuard`, `ChatHideSync` |

2. **Mixins live only in `kfc.udp.client.mixin.<area>`** — `routing` (connection routing), `host` (integrated server, player manager),
   `hostlog` (logging hooks), `chat`, `ui` — and are listed in `src/fabric/resources/instant-p2p.client.mixins.json` as `"<area>.<Name>"`.
   Never put a mixin anywhere else: the merged jar (`tools/MergeJars.java`) relocates only the `kfc/udp/client/mixin/` prefix.
   A mixin missing from the JSON never runs (`mixin/hostlog/BlockPlaceLogMixin` is in that state today).
3. **Never move** `kfc.udp.merged` (runtime group selector, a single copy in the merged jar) or
   `tech/kwik/core/cc/NewRenoCongestionController` (patched kwik class in `core/`, it must keep kwik's name to replace it and must not be in `src/client`).
4. **Crossing a package:** widen only the member the other package uses (`public`, or `protected` for something only a subclass reads),
   and mark overrides `@Override` so a package move cannot silently stop overriding a package-private method. Stitcher `//?` blocks hold
   one copy per version — change every copy, including the commented-out ones.
5. **After moving or renaming Java files** compile `:1.21`, `:1.21.5`, `:1.21.11` (`compileClientJava`, JDK 21) and `:26.3` (JDK 25),
   then `./gradlew build` for the merged jar (skill `stonecutter-build`).
6. **Server folder** (`server/`, private repo only):

   | Path | Holds |
   |---|---|
   | `server/mc-signaling/` | Go signaling server. `cmd/server/` is one Go package: do not split it into folders; name new files by domain (`report.go`, `hostlog.go`, …) |
   | `server/admin-web/` | React admin UI (`views/`, `ui/`, `components/`; its own `AGENTS.md`) |
   | `server/ai-worker/`, `server/triage-train/` | Python AI review worker; report-classifier training |
   | `server/ops/` | scripts that run **on the server**: `install-release.sh`, `setup-prod.sh`, `setup-test.sh`, Caddy/coturn, `p2p-lookup` |
   | `server/tools/` | scripts that run **on a PC or in CI**: `build-release.sh`, `deploy.sh`, `build-admin.sh`, `deploy-ai-worker.sh`, `gitfull.sh`, mod release (`publish-mod.sh`, `sign-release.sh`, `build-mod-release.sh`), local full-flow test (`local-stack.sh`, `fake-bot.sh`) |
   | `server/docs/` | server docs (`threat-model.md`) |
   | `server/local/` | never committed: datasets, reference sources (`ref/`), coturn and villas copies |

7. **New top-level paths** must be added to the INCLUDE list of `server/tools/gitfull.sh` (the main developer syncs the full repo with it).
   Local-only material goes to `server/local/`. Build outputs are never committed — the admin build in `cmd/server/admin/` is rebuilt
   by every deploy (`server/tools/build-admin.sh`; run it before a local `go test`).
8. **Server deploys** go through `.github/workflows/server-deploy.yml` (test server automatically, production only when run by hand from
   `main` with `production` on — our private-repo plan has no environment approval) or `server/tools/deploy.sh`; both run `server/ops/install-release.sh`. Never build on the server or copy sources
   to it, and deploy to production only when the owner says so. Human setup steps: `server/ops/README.md`.
9. **Mod releases:** add the version to `assets/instant-p2p/changelog.json` (top entry, ko and en) and bump `mod.version`; pushing tag
   `v<mod.version>` runs `.github/workflows/release.yml`, which checks the changelog, builds every version and drafts a GitHub Release with
   the merged jar, `SHA256SUMS` and an unsigned `update-manifest.json` whose jar url is the server-relative path
   `/dl/instant-p2p-<version>.jar`. The releaser signs it on their PC (`server/tools/sign-release.sh draft v<version>`, key in
   `server/local/keys/`, never in GitHub) and then publishes the draft, which runs `.github/workflows/mod-publish.yml` (full repo only):
   verify, then the test server; production only when mod-publish is run by hand with `production` on. Per server it uploads the jar to
   `{config-dir}/dist`, check it downloads from
   the public URL, and only then install `version.json`/`client-policy.json` (`server/tools/publish-mod.sh` →
   `server/ops/install-mod-version.sh put-jar`/`install`). The signaling server serves the jar itself (`download.go`). Details:
   `server/ops/README.md` (모드 릴리스와 자동 업데이트). Without Actions the same release is built and signed on a PC by
   `server/tools/build-mod-release.sh` (atomic: key/changelog/dirty-tree checks first, build + sign + verify in a temp folder, renamed to
   `server/local/releases/<version>` only on success; an existing version is never rebuilt) and published with
   `server/tools/publish-mod.sh test|prod <folder>` (prod only takes the exact release the test server is advertising; neither env may overwrite the
   advertised version with a different hash). `NO_RESTART=1` uploads the jar and places the new `version.json`/`client-policy.json` without restarting (the server reads them only at start; the owner restarts later; it refuses to overwrite the jar of the version the server is currently advertising).
10. **Public/private boundary:** `server/`, `.github/workflows/server-deploy.yml` and `.github/workflows/mod-publish.yml` are gitignored for the public repo; everything under
    `server/` reaches only the full repo.
