# instant-p2p 1.4

## 🇰🇷 한국어

> ⚠️ 이전 버전과 호환되지 않습니다 — 방장·접속자 모두 1.4로 업데이트하세요.
> 방 만들기와 접속 모두 **정품 계정**이 필요합니다.

**연결**
- 통신 방식을 WebRTC → QUIC으로 교체, 모드 용량 31MB → 1MB
- 직결을 먼저 시도하고 안 되면 자동으로 중계 연결
- UDP가 막힌 네트워크에서도 중계 접속 가능
- 중계 통신 강제를 켜면 접속이 안 되던 문제 수정
- 중계 접속이 10분쯤 뒤 끊기던 문제 수정
- 청크 로딩 중 끊김·타임아웃 감소
- 없는 방에 접속하면 1초 안에 안내
- 게임 종료 시 멈춤·크래시 수정

**보안**
- 초대코드 방 연결을 서버가 직접 중개해 가로채기·IP 노출 차단
- 모드 파일에서 중계 서버 계정 제거
- 로그에 방 코드·IP가 남지 않음

**방 관리**
- 명령어 허용 변경이 재접속 없이 바로 적용
- 직결/중계 표시 오류 수정
- 동시 접속·재접속 시 입장이 막히던 문제 수정

**기타**
- "채널"을 "태그"로 이름 변경, 설명 문구 정리
- 불필요한 로그 정리

---

## 🇺🇸 English

> ⚠️ Not compatible with earlier versions — hosts and players must all update to 1.4.
> A **premium (Mojang-verified) account** is required to host or join.

**Connection**
- Switched from WebRTC to QUIC; mod size 31MB → 1MB
- Tries Direct first, falls back to Relay automatically
- Relay now works on networks that block UDP
- Fixed connections failing when Force Relay was on
- Fixed relay connections dropping after about 10 minutes
- Fewer stutters and timeouts while loading chunks
- Joining a room that doesn't exist now fails within 1 second
- Fixed freezes and crashes when quitting the game

**Security**
- Invite-code rooms are now paired by the server, so others can't hijack the connection or see your IP
- Relay server credentials removed from the mod file
- Room codes and IPs are no longer written to logs

**Room management**
- Changing Allow Commands now applies instantly, without rejoining
- Fixed wrong Direct/Relay labels in join messages
- Fixed joins getting blocked when several players joined or rejoined at once

**Other**
- Renamed "Channels" to "Tags" and cleaned up descriptions
- Removed unnecessary log output
