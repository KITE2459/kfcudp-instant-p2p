# Feature map for the Fabric mod, Go signaling server, and React admin web
Paths use the new layout: Mod = class path under `src/fabric/java/kfc/udp/client/` (omit `.java`), or `core:<path>` for the platform-free module under `src/core/java/kfc/udp/core/` (omit `.java`); Server = filename under `server/mc-signaling/cmd/server/` (tools are repo-relative); Admin web = path under `server/admin-web/src/`; Skill = name under `.agents/skills/`.
Update this file in the same commit when you add, move or rename a feature's files.

`—` means no verified counterpart or applicable skill. API paths below are relative to `/api/v1` unless shown otherwise; the admin SPA and its login are served under `/admin`.

## Connection & transport

| Feature | Mod | Server | Admin web | Skill |
| --- | --- | --- | --- | --- |
| Address routing and transfer (주소 라우팅 및 서버 이동) | `mixin/routing/ConnectScreenMixin` → `core:quic/QuicBridge`, `mixin/routing/ServerAddressMixin`, `mixin/routing/TransferBlockMixin` | — | — | quic-transport |
| Room busy wait (방 입장 대기) | `core:quic/QuicClient.connectWaitingForRoom` ← `core:signaling/WebSocketClient` (`X-Busy` → `busy=`); `room/HostCallbacks.onRoomBusyWait` → `mixin/routing/ConnectScreenAccessor` | `rendezvous.go` (`rvJoin`, `X-Busy`), `abuse.go` (no strike) | — | quic-transport, signaling-server |
| Invite rendezvous and candidate exchange (초대코드 랑데부 및 후보 교환) | `core:quic/QuicBridge`, `core:quic/QuicHost`, `core:quic/QuicClient`, `core:signaling/WebSocketClient`, `core:signaling/SignalingMsg`, `core:Reject` | `rendezvous.go` (`/rv/{code}/{role}`, `join`, `candidate`, `description`) | — | quic-transport, signaling-client, signaling-server |
| QUIC tunnel and diagnostics (QUIC 터널 및 진단) | `core:quic/QuicHost`, `core:quic/QuicClient`, `core:quic/QuicCert`, `core:quic/QuicPump`, `core:quic/KwikLog`, `core:quic/QuicProbe` | — | — | quic-transport |
| Server adapter (Fabric dedicated server; 서버 모드) | `src/fabric/java/kfc/udp/server/KfcudpServer`, `merged/ServerEntry`, `merged/Variants` (in `src/fabric/java/kfc/udp/`); `core:server/ServerConfig`, `core:server/ServerRoomService`, `core:server/ServerCoreEnv`, `core:auth/MsLogin`, `core:auth/ServerAccount`, `core:auth/TokenStore`, `core:auth/KeyFile` (operator Microsoft login, encrypted), `core:server/IpBanList` (server IP bans: accounts only, old HMAC tags), `core:server/ServerProbe`, `core:HostBridge`, `core:JreFix` | `lobbyrelay.go` (player count is shown as reported) | — | `quic-transport` |
| Server adapter (Velocity proxy plugin) | `src/velocity/java/kfc/udp/velocity/KfcudpVelocity`, `src/velocity/build.gradle.kts`, `velocity-plugin.json`; same `core:server/*` as the Fabric adapter (console commands: `core:server/P2pConsole`, shared with Paper); player count = per backend max(players the proxy sees, count the backend reported: `core:server/ProxyCounts`, report built by `ServerRoomService.reportCountToProxy`) | `lobbyrelay.go` (player count is shown as reported) | — | `quic-transport` |
| Server adapter (Paper plugin) | `src/paper/java/kfc/udp/paper/KfcudpPaper`, `HostLogListener`, `ValidateLogin`, `src/paper/build.gradle.kts`, `plugin.yml`; same `core:server/*` | `lobbyrelay.go` (player count is shown as reported), `hostlog.go` | — | `quic-transport`, `policy-logging` |
| Host event log on servers (방장 기록) | `core:hostlog/HostEventLog`, `core:hostlog/Digests`, `server/ServerHostLog`, `server/HostEvents`, `server/ProxyChannel`, `core:server/ProxyOutbox` (backend→proxy queue, sends only over a connection that listens on the channel), `server/LogTexts`, `client/mixin/common/*` (sign/book/anvil/place/command log mixins, common source set), `merged/MixinSelectCommon`, `src/paper/.../HostLogListener`, `src/velocity/.../KfcudpVelocity` (receiver) | `hostlog.go` (`cleanHostEvent`) | — | `policy-logging`, `signaling-server` |
| ICE, STUN and TURN (ICE·STUN·TURN 통신) | `core:quic/QuicIce`, `core:quic/Stun`, `core:quic/Turn`, `core:quic/TurnAllocation`, `core:quic/FloodGuard`; `core:signaling/MojangAuth` requests credentials | `turncreds.go` (`/turn/credentials`) | — | quic-transport, signaling-client, signaling-server |
| Signaling latency indicator (시그널링 지연 표시) | `gui/room/RoomListScreen` → `core:signaling/SignalingRtt` ↔ `core:signaling/WebSocketClient` | — | — | signaling-client |

## Rooms, lobby & invite codes

| Feature | Mod | Server | Admin web | Skill |
| --- | --- | --- | --- | --- |
| Room setup and invite UI (방 설정 및 초대 UI) | `KfcudpClient`, `room/RoomHosting`, `room/RoomJoin`, `gui/room/PauseMenu`, `core:room/RoomListFilter`, `core:room/RoomListState`, `core:room/TagInput`, `core:room/WizardSteps`, `core:room/WizardForm`, `gui/room/JoinChecks`, `gui/room/RoomRowIcons`, `gui/GuiDraw`, `gui/Gfx`, `gui/room/BlockedEntries`, `gui/room/RoomWizardScreen`, `gui/room/CustomRoomScreen`, `gui/room/RoomListScreen`, `gui/room/MultiplayerTabs`, `gui/room/FilterPopup` ("server list first" checkbox, `P2PConfig.serverListFirst`), `mixin/ui/ScreenTitleAccessor`, `gui/ConfirmPopup` | — | — | signaling-client, policy-public-room |
| Joining older versions (낮은 버전 방 접속: 접속자의 ViaFabricPlus 또는 방장의 ViaVersion) | `core:room/PublicRoomBrowser` (`joinsOlder` set in `KfcudpClient`; `RoomEntry.joinable`/`baseVersion`/`acceptsNewer`), `core:CoreEnv.acceptsNewerClients` → `core:room/PublicRoomAnnouncer` (version `+`) from `ClientCoreEnv`, `KfcudpServer`, `KfcudpPaper`; `room/ViaBridge`, `gui/room/RoomListScreen`, `core:quic/QuicClient` (tunnel closes only after the last connection - auto detect pings first) | — | — |
| Public room availability and directory (공개 방 사용 가능 여부 및 목록) | `gui/room/RoomListScreen` → `core:room/PublicRoomBrowser`; `gui/room/FilterPopup` | `publicrooms.go` (`/public-rooms`), `roomindex.go` (`/rooms`) | — | signaling-client, signaling-server, policy-public-room |
| Public room announcements (공개 방 게시) | `core:room/PublicRoomAnnouncer` → `core:signaling/SignalingMsg` (`RoomUpdate`), `core:signaling/WebSocketClient` | `ws.go`, `connection.go` → `lobbyrelay.go` → `roomindex.go`; `reconcile.go` (remembers each room's last announce, even a rejected one, and re-lists the room every 5 s once the host is registered and the list conditions pass), `roomindex.go` `roomTagFor`/`compatVersion` (the server computes the list tag from the host's `?v=`, not from the lobby name), `liststatus.go` (admin: is the room in the in-game list, and why not) | `components/JournalTable.tsx` (공방 목록 column), `types.ts` | signaling-client, signaling-server, policy-public-room |
| Ready checks and ghost rooms (입장 전 확인 및 유령 방) | `core:room/RoomMembersProbe` requests a check; `core:quic/QuicHost` answers using `core:quic/HostHooks` | `rendezvous.go` (`probe`), `ghost.go` (server-side checks) | — | signaling-client, signaling-server, policy-public-room |
| Lobby admission and publishing limits (로비 접속 및 게시 제한) | — | `ws.go`, `connection.go`, `lobbyguard.go`, `publimit.go` | — | signaling-server, policy-public-room |
| Public room consent (공개 방 이용 동의) | `gui/room/RoomWizardScreen` → `gui/consent/PublicConsent`, `core:consent/ConsentStore`, `gui/consent/TermsScreen` (on `gui/DocScreen`, layout `core:ui/DocLayout`), `gui/safety/SafetyWarningScreen` | `consent.go` (`/consent`) | — | signaling-client, signaling-server, operations-policy, policy-public-room |

## Host session, bans, ops & whitelist

| Feature | Mod | Server | Admin web | Skill |
| --- | --- | --- | --- | --- |
| LAN host lifecycle and capacity (LAN 방 열기·닫기 및 정원) | `room/RoomHosting`, `room/McClient`, `room/HostCallbacks`, `core:room/HostRoom`, `core:room/GuestRoom`, `core:room/HostNotices`, `core:quic/HostHooks`, `mixin/host/IntegratedServerAccessor`, `mixin/host/IntegratedServerMaxPlayersMixin`, `mixin/host/PlayerManagerAccessor`, `mixin/host/IntegratedServerStopMixin`, `mixin/host/ServerDisconnectStopMixin` | — | — | signaling-client, quic-transport |
| Host bans and whitelist (방장 차단 및 허용 목록) | `mixin/host/PlayerManagerMixin` → `moderation/P2PBanManager` (명령·로그인 거부) + `core:moderation/BanList` (밴 데이터); `moderation/P2PWhitelistManager` (등록) + `core:moderation/ModerationCommands` (명령의 뜻), `core:moderation/LoginGate` (거부 순서), `core:moderation/WhiteList` (명단 데이터), `moderation/CommandNodes`; `core:quic/QuicHost` sends `acl` | `rendezvous.go` → `roomacl.go`, `hostipban.go` (IP bans: the server remembers the address, the host never gets it) | — | signaling-client, signaling-server |
| Room operators (방 운영자 권한) | `room/RoomHosting` → `moderation/P2POpManager` | — | — | — |
| Admission, expulsion and roster (입장 승인·추방 및 접속자 명단) | `mixin/host/PlayerJoinMessageMixin` → `moderation/AdmitGate` → `core:moderation/AdmitFlow`; `moderation/ExpelManager` → `core:moderation/ExpelFlow`, `moderation/McGame`, `room/P2PNet`, `core:room/SessionRoster`, `room/SessionRosterEvents`, `core:room/PlayerListView`, `gui/room/BlockedPlayersScreen` | — | — | signaling-client, policy-streamer |

## Chat safety

| Feature | Mod | Server | Admin web | Skill |
| --- | --- | --- | --- | --- |
| Live chat and command filtering (실시간 채팅 및 명령 필터) | `mixin/chat/ChatGuardMixin`, `mixin/chat/ChatGuardCommandMixin` → `chatguard/ChatGuard` → `core:chatguard/ChatGate`, `core:chatguard/CommandNames`, `core:chatguard/ChatShield`, `chatguard/CommandForge` | — | — | operations-policy, policy-public-room |
| Local chat hiding (로컬 채팅 숨기기) | `mixin/chat/SocialHideMixin` ↔ `ChatHideSync` | — | — | operations-policy |
| Unsigned chat observation (서명 없는 채팅 관측) | `mixin/chat/SecureChatMixin`, `room/RoomHosting`, `core:moderation/ReportClient` | `observe.go` (`/observe`) → `journal.go` | — | signaling-server, policy-logging |
| Signed chat proof and host cross-check (채팅 서명 증명 및 방장 교차 확인) | `core:chat/Proof`, `core:chat/ChatContext`, `chatguard/ChatContextEvents` → `core:moderation/ReportClient`; `core:quic/QuicHost` answers `chatquery` | `report.go` (`/report`), `proofs.go`, `evidence.go`, `rendezvous.go` (`chatreply`) | `views/reports/ReportDetail.tsx` → `components/Evidence.tsx` | signaling-server, policy-logging |

## Host event log & evidence

| Feature | Mod | Server | Admin web | Skill |
| --- | --- | --- | --- | --- |
| Host event log and chain (방장 사건 기록 및 체인) | `core:hostlog/HostEventLog`, `server/HostEvents` → `core:quic/QuicHost` (`hostlog`) | `rendezvous.go` → `hostlog.go` (`/hostlog`); `server/ops/p2p-lookup` | `components/HostLog.tsx`, `views/Search.tsx` | signaling-server, policy-logging |
| Chat and whisper log (채팅·귓속말 기록) | `mixin/chat/ChatGuardMixin` (chat), `mixin/chat/ChatGuardCommandMixin` (whispers) → `core:hostlog/HostEventLog` | `hostlog.go` (`cleanHostEvent` `chat`), `aiwindow.go` (`aiEventLine`) | `components/HostLog.tsx`, `ai-format.ts` | signaling-server, policy-logging |
| Anvil rename log (모루 이름 기록) | `mixin/common/AnvilRenameLogMixin` → `core:hostlog/HostEventLog` | `hostlog.go` (`cleanHostEvent`) | `components/HostLog.tsx` | signaling-server, policy-logging |
| Block placement log (블록 설치 기록) | `mixin/common/BlockPlaceLogMixin` → `core:hostlog/HostEventLog`, `server/HostEvents` | `hostlog.go` (`cleanHostEvent`) | `components/HostLog.tsx` | signaling-server, policy-logging |
| Sign and book edit log (표지판 및 책 편집 기록) | `mixin/common/SignEditLogMixin`, `mixin/common/BookEditLogMixin` → `core:hostlog/HostEventLog` | `hostlog.go` (`cleanHostEvent`) | `components/HostLog.tsx` | signaling-server, policy-logging |
| Report sign and book snapshots (신고용 표지판 및 책 스냅샷) | `hostlog/SignSnapshot`, `hostlog/BookSnapshot` (월드에서 읽기) → `core:hostlog/SignHistory`, `core:hostlog/BookHistory` → `core:moderation/ReportClient`; `core:quic/QuicHost` answers `signquery` and `bookquery` | `report.go`, `evidence.go`, `bookevidence.go`, `rendezvous.go` (`signreply`, `bookreply`) | `views/reports/ReportDetail.tsx` → `components/Evidence.tsx` | signaling-server, policy-logging |
| Server-side room snapshot at report time (신고 시점 서버 방 스냅샷) | — | `report.go` → `roomsnap.go` (`roomSnapshot`) | `views/reports/ReportDetail.tsx` → `components/Evidence.tsx` | signaling-server, policy-logging |

## Reports, journal & sanctions

| Feature | Mod | Server | Admin web | Skill |
| --- | --- | --- | --- | --- |
| Report submission and results (신고 접수 및 결과) | `gui/room/RoomActionScreen`, `gui/safety/ReportScreen` → `core:moderation/ReportClient` | `report.go` (`/report`, `/report/results`) | — | signaling-client, signaling-server, operations-policy |
| Report queue and decisions (신고 목록 및 처리) | — | `report.go` (`/reports`, `/reports/decide`); `server/ops/p2p-lookup` | `views/reports/ReportsView.tsx`, `views/reports/ReportCard.tsx`, `views/reports/ReportItem.tsx`, `views/reports/groups.ts`, `views/reports/signals.ts` | signaling-server, operations-policy |
| Case and user evidence export (신고 및 사용자 자료 복사) | — | `report.go`, `journal.go` | `agent.ts`, `components/AgentCopy.tsx`, `views/reports/ReportCard.tsx`, `views/User.tsx` | operations-policy, policy-logging |
| Room and connection journal (방 및 접속 저널) | `core:quic/QuicHost` sends `room` | `rendezvous.go` → `journal.go` (`/journal`); `server/ops/p2p-lookup` | `api.ts`, `components/JournalTable.tsx`, `views/Log.tsx`, `views/Search.tsx`, `views/Stats.tsx`, `views/User.tsx` | signaling-server, policy-logging |
| Who banned whom (방장 밴 관계 — 공개 방 공지의 밴 해시를 서버가 아는 계정과 맞춰 풂, 30일, IP 없음) | `core:moderation/BanHash` (해시 = SHA-256("방코드:하이픈 있는 UUID") 앞 8바이트; 서버 어댑터도 같이 씀), `core:moderation/BanList` (`encodeBannedPlayerHashes`, 클라이언트 밴 목록), `core:server/ServerBans` + `ServerCoreEnv.bannedPlayerHashes` (Paper·Fabric·NeoForge 서버는 서버의 `banned-players.json` 을 읽는다, Velocity 는 밴 목록이 없어 비움) | `hostbans.go` (`/hostbans`, `hostbans.jsonl`) ← `lobbyrelay.go` (`flushRoomUpdate`); `server/ops/p2p-lookup` (`bans`, `who`) | `views/User.tsx` (밴 관계 tab), `types.ts` (`HostBanRow`), `dev/mock-api.ts` | signaling-server, policy-logging |
| Public room daily metrics (공개 방 일별 지표) | — | `roomstats.go` (`/roomstats`, `roomstats.json`) ← `journal.go`, `rendezvous.go` (`journalSweepLoop`); `server/ops/p2p-lookup` (`dau`) | `views/RoomStats.tsx` (6-hour window chart), `types.ts`, `Shell.tsx`, `styles.css` (`.wchart`), `dev/fixtures.ts`, `dev/mock-api.ts` | signaling-server, policy-logging, operations-policy |
| Account bans and graduated sanctions (계정 차단 및 단계 제재) | — | `mojangauth.go` (`/auth/bans`) → `bans.go`; `sanctions.go` (`/sanction`, `/sanctions`) | `views/Bans.tsx` (계정 제재), `views/User.tsx`, `components/SanctionForm.tsx`, `views/reports/ReportCard.tsx` | signaling-server, operations-policy |
| Public room quarantine (공개 방 격리) | — | `quarantine.go` (`/quarantine`), `listtrace.go` (unlisted-room log), `liststatus.go` (per-room list state for the admin log) | `views/Rooms.tsx` (방 격리), `Shell.tsx`, `views/Overview.tsx` | signaling-server, operations-policy, policy-public-room |
| IP abuse blocks and account cooldowns (IP 남용 차단 및 계정 대기) | — | `abuse.go` (`/abuse`), `cooldown.go` (`/cooldowns`) | `views/IpBlocks.tsx` (IP 차단), `views/Bans.tsx` (cooldowns) | signaling-server, operations-policy |
| Urgent report alerts (긴급 신고 알림) | — | `report.go` → `alert.go` | — | signaling-server, operations-policy |

## Streamers & Chzzk

| Feature | Mod | Server | Admin web | Skill |
| --- | --- | --- | --- | --- |
| Chzzk account link (치지직 계정 연동) | `gui/room/ChzzkLinkScreen` → `core:streamer/ChzzkLink` | `chzzk.go` (`/chzzk/link/*`, `/chzzk/callback`) | — | signaling-client, signaling-server, policy-streamer |
| Streamer channel search (스트리머 채널 검색) | `gui/room/ChannelScreen`, `gui/room/StreamerDropdown`, `core:streamer/StreamerPicker` → `core:streamer/StreamerSearch` | `streamersearch.go` (`/streamers/search`) | — | signaling-client, signaling-server, policy-streamer |
| Chzzk channel blocks (치지직 채널 차단) | — | `chzzkblock.go` (`/chzzk/block`) | `views/Chzzk.tsx` | signaling-server, policy-streamer |
| Streamer relay default and notice (스트리머 중계 기본값 및 알림) | `core:streamer/StreamerRelay`, `gui/safety/RelayNoticeScreen`, `core:config/P2PConfig` | — | — | signaling-client, policy-streamer |

## Accounts, auth & roles

| Feature | Mod | Server | Admin web | Skill |
| --- | --- | --- | --- | --- |
| Mojang account verification (모장 계정 인증) | `core:signaling/MojangAuth` | `mojangauth.go` (`/auth/challenge`, `/auth/verify`), `offlinehosts.go` | — | signaling-client, signaling-server |
| Player name lookup (플레이어 이름 조회) | `gui/room/BlockedPlayersScreen` → `core:signaling/MojangLookup` | — | — | — |
| Public role list and in-room roles (공개 역할 목록 및 방 안 역할) | `core:room/Roles`, `core:room/Ranks`, `room/RoomRoles`, `DevBadge` | `roles.go` (`/roles`) | — | signaling-client, signaling-server, policy-streamer |
| Client tick follow (클라이언트 틱 따라가기: `/p2p clienttick`, scoreboard `p2p.ctick`) | client: `room/ClientTickSync`, `mixin/ui/ClientTickMixin`; server (LAN room + Fabric/NeoForge dedicated): `kfc.udp.server.ClientTickServer` (payloads, command); Paper: `src/paper/.../ClientTick` (same bytes as plugin messages); `core:room/ClientTickHost`, `core:room/ClientTickRate` (limit 100). Velocity needs nothing (backends do it) | — | — | project-structure |
| Role management (역할 관리) | — | `rolesadmin.go` (`/role`) | `views/Roles.tsx` | signaling-server, policy-streamer |
| Developer badges (개발자 배지) | `mixin/ui/TabNameMixin`, `mixin/ui/DevNameMixin` → `DevBadge` | — | — | signaling-client |
| 26.4 version splits (26.4 호환 도우미) | `gui/GuiPipe` (GUI 파이프라인 상수), `gui/ScreenHooks` (그리기 뒤 콜백), `gui/WidgetVis` (위젯 visible), `server/Perm` (명령 requires 를 `PermissionPredicates.custom` 으로 감쌈), `server/Args` (명령 인자·제안을 직렬화 가능한 것으로), `moderation/Suggest`, `chatguard/CommandForge` (ContextChain 판), `mixin/chat/ChatGuardCommandMixin`·`mixin/common/ServerCommandLogMixin` (`Commands.performCommand` 새 모양) | — | — | stonecutter-build |
| Discord account link (디스코드 계정 연동) | `core:streamer/DiscordLink`, `gui/room/DiscordLinkScreen`, `gui/OfficialDiscordButton` (invite URL + `open()`; the title-screen icon button was removed 2026-11-23), `assets/instant-p2p/textures/gui/sprites/discord.png` | `discord.go` (`/discord/link/code`, `/discord/link/status`, bot `/discord/link/redeem`, `/discord/member`, `/discord/links`, admin `/discord/link`), `roomacl.go` (`discordOnly`), `rendezvous.go` (`discord-required`), `roomindex.go` (`official`, `discord_only`), `ratelimit.go` | `views/User.tsx`, `views/Search.tsx`, `views/auditFormat.tsx`, `Shell.tsx`, `types.ts` | signaling-server, signaling-client |

## Client policy, version & Java guard

| Feature | Mod | Server | Admin web | Skill |
| --- | --- | --- | --- | --- |
| Client version checks (클라이언트 버전 확인) | `gui/room/RoomListScreen` → `core:signaling/ModVersionCheck` | `version.go` (`/version`) | — | signaling-client, signaling-server |
| Auto update & in-game release notes (자동 업데이트·릴리스 노트) | `KfcudpClient` (TitleScreen AFTER_INIT), `gui/room/RoomListScreen` (banner) → `gui/update/ReleaseNotesScreen` (on `gui/DocScreen`), `core:update/UpdateManifest` (Ed25519 verify, `PUBLIC_KEYS`), `core:update/ModUpdater` (download, swap on exit), `core:update/ReleaseNotes`, `gui/update/RestartCountdownScreen` ("closing in n" screen after the download; the player restarts the game), `gui/update/UpdateTitleButton` (bottom-left title button with the vanilla `!` badge), `update/UpdateNotifier` (all new-version alert channels: server `update` notice to hosts, `P2PNet.UpdateHint` host→guests (a separate packet: `RoomState` must never change shape), room-list `X-Mod-Version` header, open/join gate, 10-minute poll for title/singleplayer, chat `[Click to update]` = client command `/ip2p_update`), `core:room/PublicRoomBrowser`, `room/RoomRoles`, `core:streamer/StreamerRelay.toast`, `DevAuto` (dev-environment-only auto host/join for background tests), `core:signaling/ModVersionCheck.update()`, `core:update/UpdateAlerts`, `core:config/P2PConfig` (`lastSeenVersion`), `assets/instant-p2p/changelog.json` | `version.go` (`manifest`, `sig` passthrough), `download.go` (`GET /dl/instant-p2p-<ver>.jar` from `{config-dir}/dist`), `rendezvous.go` (`{"notice":"update"}` to a host whose mod is older than `version.json` current), `roomindex.go` (`X-Mod-Version` header on `/api/v1/rooms`); `.github/workflows/release.yml` (unsigned manifest), `server/tools/sign-release.sh` (signs on the releaser's PC), `server/tools/build-mod-release.sh` (PC release without Actions), `.github/workflows/mod-publish.yml`, `server/tools/publish-mod.sh` (`NO_RESTART=1` = upload and stage without restarting), `server/ops/install-mod-version.sh` (`put-jar`/`show`/`install`/`stage`) | — | signaling-client, signaling-server, project-structure |
| Build and Java policy metadata (빌드 및 자바 정책 메타데이터) | `core:quic/QuicBridge` → `core:signaling/BuildProof`, `JreGuard` | `rendezvous.go`, `clientpolicy.go`, `javaguard.go` (rendezvous query) | — | signaling-client, signaling-server |
| Stonecutter version splits (Stonecutter 버전 분기) | `room/McClient` and the other `src/fabric` files (`//?` branches) | — | — | stonecutter-build |

## AI review & triage

| Feature | Mod | Server | Admin web | Skill |
| --- | --- | --- | --- | --- |
| AI review windows and worker status (AI 검토 시간대 및 워커 상태) | — | `aiwindow.go`, `aiflag.go` (`/ai/worker/*`), `triage_pii.go` (masking); `server/ai-worker/` (`worker.py`, `prefilter.py`, `rules_ko.txt`), `server/tools/deploy-ai-worker.sh` | — | signaling-server, operations-policy, policy-logging |
| AI flags and operator labels (AI 검토 요청 및 운영진 판정) | — | `aiflag.go` (`/ai/flags`, `/ai/flags/label`); `server/ai-worker/` pulls labels | `views/AiReview.tsx`, `ai-format.ts` | signaling-server, operations-policy |
| AI data export for offline evaluation (AI 탐색 자료 내보내기) | — | `aiexport.go` (`/ai/export`, server shell only), uses `aiwindow.go` `aiBuild`; Caddy lists in `ops/deploy-caddy.sh`, `ops/setup-test.sh` | — | signaling-server, policy-logging |
| Report triage scoring and model training (신고 1차 분류 점수 및 모델 학습) | — | `report.go` → `triage.go`, `triage_model.go`; `server/triage-train/` produces `triage-model.json` | `views/reports/signals.ts`, `views/reports/ReportDetail.tsx` | signaling-server, operations-policy |
| Personal information detection and masking (개인정보 탐지 및 가림) | — | `triage.go` and `aiwindow.go` → `triage_pii.go` | — | signaling-server, policy-logging |

## Admin web shell & login

| Feature | Mod | Server | Admin web | Skill |
| --- | --- | --- | --- | --- |
| Admin SPA and navigation (관리 웹 및 화면 이동) | — | `admin_web.go` (`/admin`) | `main.tsx`, `App.tsx`, `Shell.tsx`, `router.ts`, `prefs.ts`, `styles.css` | signaling-server |
| Discord login, session and OTP (디스코드 로그인·세션 및 OTP) | — | `adminlogin.go` (`/admin/auth/*`), `totp.go`, `auth.go`, `guard.go` | `Login.tsx`, `auth.ts`, `App.tsx` | signaling-server, operations-policy |
| Overview dashboard (운영 현황) | — | `report.go`, `journal.go`, `quarantine.go`, `mojangauth.go`, `sanctions.go`, `abuse.go`, `guard.go` | `views/Overview.tsx` | signaling-server, operations-policy |
| Admin action audit (관리 작업 감사 기록) | — | `guard.go` (`/audit`) | `views/Audit.tsx`, `views/auditFormat.tsx` | signaling-server, operations-policy, policy-logging |
| Admin widgets and formatting (관리 화면 공용 위젯 및 표시 형식; `ui/table.tsx` batch selection + `ui/feedback.tsx` `useBatchAct`) | — | — | `format.ts`, `types.ts`, `ui/controls.tsx`, `ui/copy.tsx`, `ui/dialog.tsx`, `ui/display.tsx`, `ui/feedback.tsx`, `ui/icons.tsx`, `ui/index.ts`, `ui/table.tsx` | — |

## Server infrastructure & shared helpers

| Feature | Mod | Server | Admin web | Skill |
| --- | --- | --- | --- | --- |
| Startup, route registration and environment loading (서버 시작·경로 등록 및 환경 설정 로딩) | — | `main.go`, `dotenv.go` | — | signaling-server |
| Session and peer admin API (세션 및 피어 관리 API) | — | `api.go` (`/sessions`, `/session/{session}`, `/peer/{session}/{peer}`), `session.go`, `peer.go`, `types.go` | — | signaling-server |
| API rate limiting, metrics and disk guards (API 요청 제한·지표 및 디스크 보호) | — | `ratelimit.go`, `metrics.go`, `guard.go`, `guard_disk_linux.go`, `guard_disk_other.go` | — | signaling-server |
| Shared server API helpers (서버 공용 API 도우미) | — | `api_helpers.go` | — | signaling-server |
| Mod configuration, JSON and localization (모드 설정·JSON 및 현지화) | `core:config/P2PConfig`, `core:util/JsonFiles`, `core:util/L10n` | — | — | signaling-client |
