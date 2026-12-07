package kfc.udp.core.server;

import java.util.ArrayDeque;
import java.util.function.Predicate;

/**
 * 프록시 뒤 백엔드가 프록시로 보낼 메시지 대기열 — 플러그인 메시지는 접속자 연결을 타고 가서 접속자가 없거나 그 연결이 채널을 듣지 않으면 못 보낸다.
 * 못 보낸 건은 <b>대기열에서 빼지 않고</b> 남겨 두었다 다음에 다시 보낸다(보내기 성공을 확인한 뒤에만 뺀다). 인원 보고({@code {"k":"count"}})는 낡은 값이 쌓이지 않게 최신 하나만 둔다.
 * 어느 스레드에서든 부른다.
 */
public final class ProxyOutbox {

    static final int MAX = 500;
    private static final String COUNT = "{\"k\":\"count\"";

    private final ArrayDeque<String> queue = new ArrayDeque<>();
    private String count;

    public synchronized void add(String json) {
        if (json == null) return;
        if (json.startsWith(COUNT)) count = json;
        else if (queue.size() < MAX) queue.addLast(json);
    }

    /** 보낼 수 있는 연결이 있을 때 부른다 — send 가 false 를 주면(보내지 못함) 그 건부터 남기고 멈춘다. */
    public synchronized void drain(Predicate<String> send) {
        if (count != null) {
            if (!send.test(count)) return;
            count = null;
        }
        while (!queue.isEmpty()) {
            if (!send.test(queue.peekFirst())) return;
            queue.pollFirst();
        }
    }

    public synchronized int size() {
        return queue.size() + (count != null ? 1 : 0);
    }
}
