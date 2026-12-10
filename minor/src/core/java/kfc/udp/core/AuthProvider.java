package kfc.udp.core;

/**
 * 시그널링 서버에 낼 신원 — 클라이언트 모드는 플레이어의 정품 마인크래프트 세션(모장 joinServer/hasJoined 로 서버가 확인),
 * 서버 모드는 운영자 계정으로 한 번 로그인해 보관한 토큰으로 같은 신원을 낸다. 코어는 어느 쪽인지 모른다.
 */
public interface AuthProvider {

    /** 서버가 요구하는 인증 토큰 — 남아 있으면 그대로, 없으면 받아 온다(<b>블로킹</b>일 수 있다). 못 받으면 null. */
    String ensureToken();

    /** 서버가 토큰을 거절했다(401) — 버려서 다음 호출이 새로 받게 한다. */
    void invalidate();

    /** TURN 중계 자격 {사용자, 비밀번호}. 없으면 null(직접 연결만 된다). 비밀번호는 jar 에 두지 않고 서버가 토큰과 맞바꿔 준다. */
    String[] turnCredentials();

    /** 시그널링 URL 에 토큰을 붙인다({@code &token=…} 또는 {@code ?token=…}). 토큰이 없으면 그대로. */
    String withToken(String url);
}
