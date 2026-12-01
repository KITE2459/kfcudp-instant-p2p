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
core/        Minecraft·로더를 모르는 공용 로직 (Gradle 모듈 :core, 패키지 kfc.udp.core)
             전송(QUIC/ICE/TURN)·시그널링·설정·인증·업데이트·방 목록·차단/허용/OP 데이터·서버 콘솔 …
             Platform-free logic: transport, signaling, config, auth, updates, room list, ban/whitelist/OP data, server console
paper/       Paper 플러그인 (:paper) — core 만 사용 / Paper plugin, uses only core
velocity/    Velocity 플러그인 (:velocity) — core 만 사용 / Velocity plugin, uses only core
src/         마인크래프트 버전마다 분기하는 소스 — Stonecutter 가 활성 버전 하나만 편집용으로 보여 준다
  client/      Fabric 클라이언트: gui·mixin·이벤트 연결·서버 객체를 만지는 관리 명령 (NeoForge 도 이 소스를 그대로 쓴다)
  main/        Fabric 전용 서버 + 서버·클라이언트 공통 믹스인
  neoforge/    NeoForge 호환 계층: 같은 이름의 net.fabricmc.* 클래스가 Fabric API 호출을 NeoForge 이벤트로 이어 준다
resources/   모든 버전·로더가 같이 쓰는 에셋: 언어 파일·텍스처·약관·릴리스 노트(changelog.json)
gradle/      빌드 스크립트: build-fabric-1.21 / build-fabric-26x / build-neoforge (settings.gradle.kts 의 .buildscript 로 연결)
versions/    Stonecutter 가 만든 버전별 노드(1.21 … 26.3, *-neoforge)와 최종 jar(versions/all)
tools/       통합 jar 병합(MergeJars)·NeoForge 리맵(NeoRemap)·시험 도구
server/      시그널링 서버(Go)·배포 스크립트 (공개 저장소에는 없음 / not in the public repo)
_local/      저장소에 올리지 않는 잡동사니(옛 출력·브랜치 사본 등) / untracked scratch
```

의존 방향 / Dependency direction: `core` ← (`src/client`, `src/main`, `paper`, `velocity`) , `src/neoforge` 는 `src/client` 가 부르는 Fabric API 를 NeoForge 로 이어 주기만 합니다. 버전 분기가 필요 없는 것(에셋·빌드 설정·공용 로직)은 `src/` 밖에 둡니다.

- **Minecraft 를 쓰지 않는 로직은 먼저 `core` 에 둡니다.** 플랫폼이 core 에 알려 줘야 하는 것(세션·jar 경로·채팅창·토스트 …)은 `CoreEnv` 의 default 메서드로만 전달합니다.
- 폴더 이름 `client`/`main` 은 Fabric Loom 의 분리 소스 세트 이름이고 Stonecutter 도 소스 세트 이름으로 `src/<이름>` 을 찾기 때문에 바꿀 수 없습니다. 이름이 직관적이지 않은 이유가 이것이니 위 표를 기준으로 읽으세요.
  `client`/`main` are Loom's split source-set names and Stonecutter resolves `src/<name>` from them, so they cannot be renamed.
- 자세한 파일별 지도: `.agents/skills/project-structure/references/features.md` / Per-feature file map: same path.

