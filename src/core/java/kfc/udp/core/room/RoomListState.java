package kfc.udp.core.room;

import java.util.ArrayDeque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import kfc.udp.core.room.PublicRoomBrowser.RoomEntry;
import kfc.udp.core.room.PublicRoomBrowser.Snapshot;

/**
 * 공개 방 목록에 "지금 보여 줄 방" — 서버 답을 그대로 따라가되 화면이 흔들리지 않게 다듬는다. 한 화면(렌더 스레드)이 하나씩 갖는다.
 * <ul>
 *   <li>사라진 방은 바로 빼지 않는다: 인원이 바뀌어 재공지하느라 잠깐 끊겼다 붙으므로 {@link #FLICKER_GRACE_MS} 동안은 그대로 두고, 그 뒤에는 "삭제됨"으로 자리에 남긴다.
 *       빼는 것은 {@link #cleanupRemoved}(스크롤할 때)와 목록을 통째로 새로 받을 때(새로고침·화면 진입)뿐이다 — 시간이 지나도 저절로 빠지지 않는다.</li>
 *   <li>새 방은 바로 넣는다. 단 <b>무더기로 쏟아질 때만</b>(도배) 잠깐 붙잡는다. 정상 사용자의 방은 늦어지지 않는다.</li>
 *   <li>질문이 바뀐 뒤의 첫 답(새 기준 — 검색어·필터·새로고침)은 통째로 갈아 끼운다. 그 답에 없는 방은 닫힌 게 아니라 범위 밖일 수 있다.</li>
 * </ul>
 */
public final class RoomListState {

    static final long FLICKER_GRACE_MS = 1_500;
    /** 버스트일 때 새 방을 붙잡는 시간. 되돌리려면 {@code -Dkfcudp.roomlist.holdms=0}. */
    static final long NEW_ROOM_HOLD_MS = Long.getLong("kfcudp.roomlist.holdms", 4_000);
    /** 이 시간 안에 새 코드가 {@link #BURST_THRESHOLD}개 넘게 들어오면 버스트로 본다. */
    static final long BURST_WINDOW_MS = 10_000;
    static final int BURST_THRESHOLD = 5;

    private Snapshot liveSnap;
    private Map<String, RoomEntry> liveByCode = Map.of();
    /** 지금 보여 주는 방(살아 있는 방 + 삭제됨 표시 방) — 코드 → 마지막으로 받은 정보. */
    private final Map<String, RoomEntry> shown = new HashMap<>();
    /** 버스트라 붙잡아 둔 방 — shown 에는 없다. */
    private final Set<String> held = new HashSet<>();
    /** held 중 가장 먼저 풀리는 시각, 없으면 0. */
    private long holdUntil;
    private final Map<String, Long> missingSince = new HashMap<>();
    private final Map<String, Long> firstSeen = new HashMap<>();
    private final ArrayDeque<Long> newCodeTimes = new ArrayDeque<>();
    private List<RoomEntry> displayList = List.of();

    /**
     * 보여 줄 목록 — 구성이 바뀔 때만 새 리스트를 만들어, 참조가 같으면 내용도 같다(필터 캐시가 이걸 믿는다).
     *
     * @param snap     마지막 서버 답
     * @param baseline 지금 질문의 기준 번호
     * @param myCode   내 방 코드(붙잡지 않는다), 없으면 null
     */
    public List<RoomEntry> update(Snapshot snap, int baseline, long now, String myCode) {
        // 새 답을 기다리는 중이면 옛 질문의 답으로 고치지 않는다.
        if (snap.baseline() != baseline) return displayList;
        if (snap == liveSnap) {
            // 같은 답이어도 붙잡아 둔 방은 시간이 되면 올린다(조용한 서버에서도 뜨게).
            if (holdUntil == 0 || now < holdUntil) return displayList;
            releaseHeld(now);
            rebuild();
            return displayList;
        }
        Snapshot prev = liveSnap;
        liveSnap = snap;
        Map<String, RoomEntry> byCode = new HashMap<>();
        for (RoomEntry r : snap.rooms()) byCode.put(r.code(), r);
        liveByCode = byCode;

        if (prev == null || prev.baseline() != snap.baseline()) {
            shown.clear();
            shown.putAll(byCode);
            missingSince.clear();
            held.clear();
            holdUntil = 0;
            firstSeen.keySet().retainAll(byCode.keySet());
            for (String code : byCode.keySet()) firstSeen.putIfAbsent(code, now);
            rebuild();
            return displayList;
        }
        // 같은 기준에서 물은 수가 늘었으면 끝까지 스크롤해 범위가 넓어진 것이라, 새로 보이는 방은 새로 열린 방이 아니다.
        boolean extended = snap.limit() > prev.limit();
        for (String code : byCode.keySet()) {
            if (firstSeen.putIfAbsent(code, now) == null && !extended) newCodeTimes.addLast(now);
        }
        while (!newCodeTimes.isEmpty() && now - newCodeTimes.peekFirst() > BURST_WINDOW_MS) newCodeTimes.removeFirst();
        boolean burst = !extended && NEW_ROOM_HOLD_MS > 0 && newCodeTimes.size() > BURST_THRESHOLD;

        held.retainAll(byCode.keySet()); // 붙잡아 둔 사이 닫힌 방은 잊는다
        for (var e : byCode.entrySet()) {
            boolean hold = burst
                    && !e.getKey().equals(myCode)
                    && !shown.containsKey(e.getKey())
                    && now - firstSeen.get(e.getKey()) < NEW_ROOM_HOLD_MS;
            if (hold) {
                held.add(e.getKey());
            } else {
                held.remove(e.getKey());
                shown.put(e.getKey(), e.getValue());
            }
        }
        holdUntil = nextRelease();
        for (var e : shown.entrySet()) {
            RoomEntry latest = byCode.get(e.getKey());
            if (latest != null) {
                e.setValue(latest);
                missingSince.remove(e.getKey());
            } else {
                missingSince.putIfAbsent(e.getKey(), now);
            }
        }
        dropReopened(byCode);
        rebuild();
        return displayList;
    }

    /** 방장이 방을 닫았다 다시 열면 새 코드가 붙는다 — 같은 방장·같은 제목의 살아 있는 방이 있으면 옛 코드의 "삭제됨"은 치운다(같은 방이 둘로 보이지 않게). */
    private void dropReopened(Map<String, RoomEntry> live) {
        boolean changed = false;
        for (var it = missingSince.keySet().iterator(); it.hasNext(); ) {
            String code = it.next();
            RoomEntry old = shown.get(code);
            if (old == null || old.hostUuid() == null) continue;
            for (RoomEntry r : live.values()) {
                if (old.hostUuid().equals(r.hostUuid()) && java.util.Objects.equals(old.title(), r.title())) {
                    shown.remove(code);
                    firstSeen.remove(code);
                    it.remove();
                    changed = true;
                    break;
                }
            }
        }
        if (changed) held.retainAll(live.keySet());
    }

    /** 잠깐 끊긴 게 아니라 정말 사라진 방인가. */
    public boolean isRemoved(String code, long now) {
        Long since = missingSince.get(code);
        return since != null && now - since >= FLICKER_GRACE_MS;
    }

    /** 서버가 "그 방은 없다"고 답했다 — 유예 없이 바로 "삭제됨". */
    public void markRemoved(String code) {
        missingSince.put(code, 0L);
    }

    /** "삭제됨" 방을 목록에서 뺀다. */
    public void cleanupRemoved(long now) {
        boolean changed = false;
        var it = missingSince.keySet().iterator();
        while (it.hasNext()) {
            String code = it.next();
            if (!isRemoved(code, now)) continue;
            shown.remove(code);
            firstSeen.remove(code); // 다시 뜨면 보류를 처음부터 다시 받는다
            it.remove();
            changed = true;
        }
        if (changed) rebuild();
    }

    /** 처음부터 다시(채널을 바꿨을 때 등). */
    public void clear() {
        shown.clear();
        missingSince.clear();
        firstSeen.clear();
        newCodeTimes.clear();
        held.clear();
        holdUntil = 0;
        liveSnap = null;
        liveByCode = Map.of();
        displayList = List.of();
    }

    /** 새로고침 — 보이는 것은 비우되 처음 본 시각·최근 새 방 기록(버스트 판정)은 남긴다. 다음 답은 첫 답처럼 통째로 들어온다. */
    public void refresh() {
        shown.clear();
        missingSince.clear();
        held.clear();
        holdUntil = 0;
        liveSnap = null;
        displayList = List.of();
    }

    private void releaseHeld(long now) {
        for (var it = held.iterator(); it.hasNext(); ) {
            String code = it.next();
            if (now - firstSeen.get(code) < NEW_ROOM_HOLD_MS) continue;
            it.remove();
            shown.put(code, liveByCode.get(code));
        }
        holdUntil = nextRelease();
    }

    private long nextRelease() {
        long next = 0;
        for (String code : held) {
            long at = firstSeen.get(code) + NEW_ROOM_HOLD_MS;
            if (next == 0 || at < next) next = at;
        }
        return next;
    }

    private void rebuild() {
        displayList = RoomListFilter.sorted(shown.values());
    }
}
