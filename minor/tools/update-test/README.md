# 자동 업데이트 시험 (옛 jar → 새 버전)

배포 전에 "옛 버전을 쓰는 사람이 새 버전으로 업데이트되는가"를 진짜 클라이언트로 확인한다. 개발 클래스가 아니라 **배포된 jar** 를 모드로 얹는다(Loom 이 jar 를 리매핑해 실행).

1. 새 버전을 **테스트 서버**에 게시한다(`publish-mod.sh test <릴리스 폴더>`) — 이 시험은 테스트 서버(:444)가 알리는 것을 본다.
2. 옛 jar 로 클라이언트를 띄운다(보안 수정이 들어간 JDK 로 — PATH 의 Java 가 오래됐으면 서버가 거절한다):
   `JAVA_HOME=<jdk> ./gradlew -p tools/update-test runClient -PmodJar=<옛 jar 절대경로>`
3. 타이틀에서 **Update 화면**(릴리스 노트 목록 + [Update])이 떠야 한다 — 서명·형식·크기·버전 비교를 옛 jar 의 코드가 통과했다는 뜻이다.
4. [Update] → 받아서 `…jar.pending` → 게임이 스스로 종료 → 옛 jar 자리에 `instant-p2p-<새 버전>.jar` 가 생기고 그 sha256 이 릴리스의 `update-manifest.json` 과 같아야 한다.
5. 새 jar 로 다시 띄운다(`-PmodJar=<새 jar>`) — 시작 때 "What's new — Updated to …" 화면이 한 번 뜨고 믹스인 오류가 없어야 한다(`run/logs/debug.log` 의 `Mixing … from instant-p2p.gN.common.mixins.json`).

창을 화면 밖에 두고 키·클릭만 보내려면 `keys.ps1`(`-Keys tab,enter`, `-Click x,y` — 창 좌표, 창 메시지라 마우스 커서를 움직이지 않는다)를 쓴다. 사용자의 마인크래프트(프리즘 등)는 건드리지 않는다.
이 폴더의 프로젝트는 저장소 루트와 따로 돈다(`-p`). 옛 jar 는 로컬 빌드 산출물(`versions/all/instant-p2p-<옛 버전>.jar`) 또는 `server/local/releases/<옛 버전>/` 에 있다.

2026-11-29 확인: 1.7.1 jar → 테스트 서버의 1.7.4 → Update 화면 → 받기 → 종료 시 교체(sha256 일치) → 1.7.4 로 다시 시작해 "What's new" 화면·믹스인 적용 확인.
