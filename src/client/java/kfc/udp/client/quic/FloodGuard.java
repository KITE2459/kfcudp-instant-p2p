package kfc.udp.client.quic;

import java.util.HashMap;
import java.util.Map;
import java.util.function.Consumer;

/**
 * 방장(또는 접속자) PC 의 UDP 포트로 <b>모르는 주소</b>가 퍼붓는 패킷을 소켓에서 바로 거른다 — kwik·STUN 처리·로그에 닿기 전에.
 * 주소(IP)를 알려 주는 것은 구조상 피할 수 없어서(직결 통신), 그 주소로 쏟아지는 패킷이 PC 의 CPU 와 게임을 잡아먹지 못하게 하는 마지막 방어선이다.
 * <ul>
 *   <li><b>아는 주소</b>: 시그널링으로 협상한 상대의 후보 주소, 접속에 성공한 상대, STUN·TURN 서버. 이 주소의 패킷은 늘 받는다.</li>
 *   <li><b>모르는 주소</b>: 한 주소가 1초에 {@value #PER_IP_PPS}개를 넘기면 넘친 것을 버린다(정상 핸드셰이크는 한참 아래다).</li>
 *   <li><b>방어 모드</b>: 모르는 주소의 패킷이 1초에 {@value #UNKNOWN_PPS}개를 넘기면(여러 주소에서 퍼붓거나 출처를 속인 홍수) {@value #DEFENSE_MS}ms 동안 모르는 주소의 패킷을 <b>모두</b> 버린다.
 *       공격이 이어지는 동안 연장된다. 이미 들어와 있거나 협상 중인 사람은 영향이 없다.</li>
 * </ul>
 * 회선을 가득 채우는 대규모 공격(PC 까지 오기 전에 회선이 막히는 것)은 막을 수 없다 — 이건 PC 가 처리해야 하는 일을 줄이는 방어다.
 * 게임 타입을 쓰지 않아 단독으로 시험할 수 있다({@code tools/FloodGuardCheck.java}).
 */
final class FloodGuard {

    static final int UNKNOWN_PPS = 300;
    static final int PER_IP_PPS = 60;
    static final long DEFENSE_MS = 5 * 60_000L;
    private static final int MAX_IPS = 4096;

    private final Consumer<Boolean> onChange;
    private long windowStart;
    private long unknownInWindow;
    private long defenseUntil;
    private boolean announced;
    private final Map<String, int[]> perIp = new HashMap<>();

    FloodGuard(Consumer<Boolean> onChange) {
        this.onChange = onChange;
    }

    /** @return true 면 받고, false 면 버린다. */
    synchronized boolean admit(String ip, boolean known, long now) {
        if (announced && now >= defenseUntil) { // 방어 모드가 끝났다
            announced = false;
            onChange.accept(false);
        }
        if (now - windowStart >= 1000) {
            windowStart = now;
            unknownInWindow = 0;
            perIp.clear();
        }
        if (known) return true;
        if (++unknownInWindow > UNKNOWN_PPS) {
            defenseUntil = now + DEFENSE_MS; // 공격이 이어지는 동안 계속 늘어난다
            if (!announced) {
                announced = true;
                onChange.accept(true);
            }
        }
        if (now < defenseUntil) return false;
        int[] c = perIp.get(ip);
        if (c == null) {
            if (perIp.size() >= MAX_IPS) return false; // 한 초에 이렇게 많은 새 주소는 정상이 아니다
            c = new int[1];
            perIp.put(ip, c);
        }
        return ++c[0] <= PER_IP_PPS;
    }

    synchronized boolean defending(long now) {
        return now < defenseUntil;
    }
}
