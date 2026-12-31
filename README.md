# kfcudp-instant-p2p

> P2P 기반의 간편한 친구 초대 멀티플레이 모드 · A lightweight P2P multiplayer invite mod for Minecraft

![QUIC P2P](https://img.shields.io/badge/QUIC-P2P-4caf50?style=flat-square)
![Seoul Oracle Cloud](https://img.shields.io/badge/Server-Seoul%20Oracle%20Cloud-1976d2?style=flat-square)
![Invite Code](https://img.shields.io/badge/방식-초대코드-00897b?style=flat-square)

---

## 📋 개요 / Overview

### 🇰🇷 한국어

이 모드는 **26.2-snapshot7**에서 실험된 P2P 멀티플레이 기능을 백포팅하여, 성능 개선·경량화·기능 간소화를 적용한 커스텀 버전입니다.

기존의 친구 추가·허가 절차를 완전히 제거하고, **e4mc**와 유사한 방식으로 초대코드 하나만으로 즉시 접속할 수 있습니다.
시그널링·STUN·TURN 서버는 **서울 오라클 클라우드**에 위치합니다.

### 🇺🇸 English

This mod is a custom, performance-optimized and slimmed-down, backporting the P2P multiplayer feature originally experimented in **26.2-snapshot7**.

The traditional friend-request and approval flow has been completely removed. Just like **e4mc**, a simple invite code is all you need to connect.
Signaling, STUN, and TURN servers are hosted on **Oracle Cloud Seoul**.

---

## 🚀 사용 방법 / How to Use

### 🖥️ 호스트 (방 만들기) / Host — Create a Room

1. **싱글플레이 세계에 접속 / Enter singleplayer world**
   기존에 플레이하던 싱글플레이 세계를 엽니다.
   Open your existing singleplayer world.

2. **우측 상단 버튼 클릭 / Click top-right button**
   화면 우측 상단의 **"커스텀 방 만들기"** 버튼을 클릭합니다.
   Click the **"Create Custom Room"** button in the top-right corner of the screen.

3. **초대코드 공유 / Share the invite code**
   생성된 초대코드를 접속자에게 전달합니다.
   Share the generated invite code with your friends.

> 방을 열려면 **정품 계정**이 필요합니다. 접속도 바닐라 LAN 월드와 같이 정품 로그인 확인을 거치므로 정품 계정이어야 합니다.
> Opening a room requires a **premium (Mojang-verified) account**. Joining does too — like any vanilla LAN world, the host verifies each player's login with Mojang.

---

### 🎮 접속자 (방 들어가기) / Client — Join a Room

1. **멀티플레이 화면으로 이동 / Go to multiplayer screen**
   타이틀 화면에서 **멀티플레이**를 선택합니다.
   Select **Multiplayer** from the title screen.

2. **"커스텀 방 들어가기" 클릭 / Click "Join Custom Room"**
   멀티플레이 화면에서 **"커스텀 방 들어가기"** 버튼을 클릭합니다.
   Click the **"Join Custom Room"** button on the multiplayer screen.

3. **초대코드 입력 / Enter the invite code**
   호스트에게 받은 초대코드를 입력하면 즉시 접속됩니다.
   Enter the invite code from the host to connect instantly.

---

## 🛡️ 방 관리 기능 / Room Management

### 🇰🇷 한국어

초대코드 하나로 누구나 접속할 수 있는 대신, 호스트가 방을 직접 통제할 수 있는 수단을 함께 제공합니다.

- **화이트리스트** — `/whitelist on`으로 켜면 등록된 플레이어만 입장할 수 있습니다. `/whitelist add|remove <닉네임>`으로 관리하고, `/whitelist list`로 목록을 확인합니다.
- **밴 / 킥** — `/ban <닉네임>`, `/ban-ip <닉네임>`(우회 재접속 차단), `/kick <닉네임>`, 해제는 `/pardon`·`/pardon-ip`. P2P 터널을 지나면 모든 접속자가 겉보기엔 같은 로컬 주소로 보이지만, 실제 원격 IP를 별도로 추적해 IP 밴이 정확히 동작합니다.
- **연결 경로 알림** — 각 플레이어가 직결(Direct)로 붙었는지, 중계 서버(Relay)를 거쳤는지 참여 메시지에 자동으로 표시됩니다. 접속자 본인에게도 월드 진입 시 알려줍니다. 네트워크 환경에 따른 지연 차이를 바로 파악할 수 있습니다.

이 명령어들은 방장(싱글플레이 소유자)이 실행할 수 있으며, 방을 열 때마다 자동으로 등록됩니다.

### 🇺🇸 English

Since anyone with the invite code can join, the host is given real tools to keep the room under control.

- **Whitelist** — Turn it on with `/whitelist on` to only allow registered players in. Manage it with `/whitelist add|remove <name>`, and check it with `/whitelist list`.
- **Ban / Kick** — `/ban <name>`, `/ban-ip <name>` (blocks reconnects via a new account), `/kick <name>`, and `/pardon` / `/pardon-ip` to undo. Every guest tunneled through P2P would normally look like it's coming from the same local address, but the mod tracks each guest's real remote IP separately so IP bans work correctly.
- **Connection-type indicator** — Whether each player connected directly (Direct) or through the relay server (Relay) is shown automatically in the join message, and joiners are told their own connection type when they enter the world — handy for spotting network-related latency differences at a glance.

These commands are available to the host (the singleplayer world owner) and are (re-)registered automatically whenever a room is opened.

---

## 🖧 서버에서 쓰기 / Server-side Setup

같은 jar 를 전용 서버에 넣으면, 포트 포워딩 없이 **고정 초대 코드**로 서버를 열 수 있습니다. 접속자는 모드를 켠 클라이언트에서 그 코드를 입력하면 됩니다.
Put the same jar on a dedicated server to open it under a **fixed invite code**, with no port forwarding. Players enter that code in a client running the mod.

| 서버 / Server | jar 위치 / Put it in | 설정 폴더 / Config folder |
|---|---|---|
| Paper | `plugins/` | `plugins/instant-p2p/` |
| Velocity | `plugins/` | `plugins/instant-p2p/` |
| Fabric (+ Fabric API) | `mods/` | `config/instant-p2p/` |
| NeoForge | `mods/` | `config/instant-p2p/` |

Java 21 이상이 필요합니다. Folia 는 지원하지 않습니다.
Java 21 or newer is required. Folia is not supported.

### 처음 한 번 / First run

서버를 한 번 켠 뒤 **콘솔**에서 순서대로 입력합니다. (`p2p` 명령은 콘솔 전용입니다.)
Start the server once, then type these in the **console**, in order (`p2p` commands are console only).

```
p2p login             # 안내되는 주소와 코드로 방을 열 정품 계정에 로그인 / sign in with the premium account that will host
p2p consent           # 약관 안내 확인 / read the terms notice
p2p consent accept    # 동의 / accept
p2p reload            # 방 열기 / open the room
p2p status            # 초대 코드와 상태 확인 / show the invite code and state
```

### 설정 / Settings

`room.json` — 방 설정입니다. 고친 뒤 `p2p reload`.
`room.json` holds the room settings. Run `p2p reload` after editing.

| 키 / Key | 뜻 / Meaning |
|---|---|
| `publicRoom` | `true` 면 공개 방 목록에 올림 (`online-mode=true` 필요) / list in the public room list (needs `online-mode=true`) |
| `title` | 방 제목 / room title |
| `channels` | 공개 방 태그 / public room tags |
| `maxPlayers` | 목록에 표시할 정원, `0` 이면 서버 설정값 / capacity shown in the list, `0` = the server's own |
| `discordOnly` | 디스코드 인증자만 입장 (서버 포트로 직접 들어오는 접속은 거르지 못함) / Discord-verified players only (does not filter direct connections to the server port) |
| `allowBroadcast` | 방송 허용 표시 / mark the room as broadcast-allowed |
| `streamerChannel`, `streamerOnly` | 스트리머 채널 태그 / streamer channel tag |

`p2p-server.json` 에는 초대 코드와 비밀 키가 들어 있으니 다른 사람에게 주지 마세요.
`p2p-server.json` contains the invite code and secret keys; do not share it.

### 명령 / Commands

| 명령 / Command | 하는 일 / Does |
|---|---|
| `p2p status` | 상태와 초대 코드 / state and invite code |
| `p2p open` · `p2p close` | 방 열기·닫기 / open or close the room |
| `p2p reload` | 설정 다시 읽고 다시 열기 / reload settings and reopen |
| `p2p regenerate` | 새 초대 코드 (옛 코드는 닫힘) / new invite code (the old one stops working) |
| `p2p logout` | 계정 로그아웃 / sign out |
| `p2p ipban <이름/name>` · `p2p ipunban <이름/name>` · `p2p iplist` | IP 밴 / IP bans |

화이트리스트와 계정 밴은 서버의 것을 그대로 쓰면 됩니다.
Use the server's own whitelist and account bans.

### Velocity 뒤에서 / Behind Velocity

- 터널은 **프록시에서만** 엽니다. 로그인과 동의도 프록시 콘솔에서 합니다.
  The tunnel is opened by the **proxy only**; log in and accept the terms on the proxy console.
- 백엔드에도 jar 를 넣으면 방장 기록이 프록시로 전달됩니다. Paper 는 프록시 뒤인지 자동으로 알아봅니다. Fabric·NeoForge 백엔드는 `p2p-server.json` 의 `role` 을 `"backend"` 로 바꿔 주세요.
  Install the jar on backends too so host logs reach the proxy. Paper detects the proxy by itself; on Fabric/NeoForge backends set `role` to `"backend"` in `p2p-server.json`.

---

## ⚙️ 기술 사양 / Technical Details

| 항목 / Item | 내용 / Details |
|---|---|
| 연결 방식 / Connection | QUIC 기반 P2P (홀펀칭 + 중계 폴백) / QUIC-based P2P (hole punching + relay fallback) |
| 서버 위치 / Server Region | 서울, 한국 / Seoul, South Korea |
| 서버 인프라 / Infrastructure | Oracle Cloud |
| 서버 구성 / Server Stack | Signaling + STUN + TURN |

---

## 🧭 소스 구조 / Source Layout (개발자용 / for developers)

한 jar 로 Fabric·NeoForge 클라이언트, Fabric 전용 서버, Paper·Velocity 플러그인을 모두 지원합니다. 빌드 끝에 `tools/MergeJars.java` 가 모듈별 결과를 jar 하나로 합칩니다.
One jar serves Fabric and NeoForge clients, Fabric dedicated servers and Paper/Velocity plugins; `tools/MergeJars.java` merges the per-module outputs at the end of the build.

```
src/
  core/        Minecraft·로더를 모르는 공용 로직 (Gradle 모듈 :core, 패키지 kfc.udp.core) + 단위 테스트(test/)
               Platform-free logic: transport, signaling, config, auth, updates, room list, moderation data/flows, server console
  fabric/      Fabric 쪽 소스 전부 — 클라이언트·전용 서버·공통 믹스인 (Stonecutter 소스 세트 "fabric", 버전 분기 //? if)
  neoforge/    NeoForge 호환 계층: 같은 이름의 net.fabricmc.* 클래스가 Fabric API 호출을 NeoForge 이벤트로 이어 준다
  paper/       Paper 플러그인 (:paper) — core 만 사용 / Paper plugin, uses only core
  velocity/    Velocity 플러그인 (:velocity) — core 만 사용 / Velocity plugin, uses only core
resources/     모든 버전·로더가 같이 쓰는 에셋: 언어 파일·텍스처·약관·릴리스 노트(changelog.json)
gradle/        빌드 스크립트: build-fabric-1.21 / build-fabric-26x / build-neoforge (settings.gradle.kts 의 .buildscript 로 연결)
versions/      Stonecutter 가 만든 버전별 노드(1.21 … 26.3, *-neoforge)와 최종 jar(versions/all)
tools/         통합 jar 병합(MergeJars)·NeoForge 리맵(NeoRemap)·시험 도구
server/        시그널링 서버(Go)·배포 스크립트 (공개 저장소에는 없음 / not in the public repo)
_local/        저장소에 올리지 않는 잡동사니 / untracked scratch
```

의존 방향 / Dependency direction: `src/core` ← (`src/fabric`, `src/paper`, `src/velocity`) , `src/neoforge` 는 `src/fabric` 이 부르는 Fabric API 를 NeoForge 로 이어 주기만 합니다. 폴더 이름이 곧 역할입니다.
- **Minecraft 를 쓰지 않는 로직은 먼저 `core` 에 둡니다.** 플랫폼이 core 에 알려 줘야 하는 것(세션·jar 경로·채팅창·토스트 …)은 `CoreEnv` 의 default 메서드로만 전달합니다.
- `src/fabric`·`src/neoforge` 는 Stonecutter 소스 세트 이름이 곧 폴더 이름이라 이름을 바꾸려면 소스 세트도 같이 바꿔야 합니다. 예전의 Loom 분리 소스 세트(client·main)는 `src/fabric` 하나로 합쳤고, 클라이언트 클래스가 서버 쪽에 섞이는 걸 막던 컴파일 단계 보호는 `verifyEnvSplit` 검사가 대신합니다.
  `src/fabric`/`src/neoforge` are Stonecutter source sets (folder = source-set name); the old Loom client/main split is replaced by one set plus the `verifyEnvSplit` check.
- 자세한 파일별 지도: `.agents/skills/project-structure/references/features.md` / Per-feature file map: same path.

