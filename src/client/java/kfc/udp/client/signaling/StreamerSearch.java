package kfc.udp.client.signaling;

import java.text.Normalizer;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.CompletableFuture;

/**
 * 스트리머 채널 검색 — 방 만들기 마법사(RoomWizardScreen)의 스트리머 단계가 쓴다.
 * <p>
 * <b>MOCK: 실 데이터 연동 필요.</b> 지금은 아래 고정 목록에서 찾는다. 서버에 스트리머 검색 API(예: {@code GET /api/v1/streamers/search?q=})가
 * 생기면 {@link #search} 안을 HTTP 요청(MojangAuth.withToken + HttpClient.sendAsync)으로 바꾼다 — 화면은 이미 결과를 비동기로 기다린다.
 * 응답에는 채널 id·채널 이름·동명 수가 있어야 한다(동명이인 수는 서버가 세는 편이 맞다).
 * <p>
 * 지금 프로토콜은 채널 <b>이름</b>만 싣는다(P2PConfig.streamerChannels, 방송인 권한도 ExpelManager.streamerEntitled 가 이름으로 비교한다) —
 * id 는 화면에서 동명이인을 구분하는 용도뿐이다.
 * <p>
 * 가짜 목록이 실제 배포판 사용자에게 보이지 않게, 개발 실행(runClient)이나 {@code -Dkfcudp.streamer.mock=true} 일 때만 결과를 돌려준다.
 * 그 밖에는 늘 빈 결과라 화면의 "직접 입력"만 쓸 수 있다.
 */
public final class StreamerSearch {

    /** 검색 결과 한 줄 — sameNameCount 는 이름이 같은 채널 수(동명이인 표시용). */
    public record Hit(String channelId, String channelName, int sameNameCount) { }

    private static final int LIMIT = 8;

    // MOCK 데이터 — 시안 v3 와 같은 가짜 채널(동명이인을 일부러 넣었다). 실 API 가 붙으면 통째로 지운다.
    private static final String[][] MOCK = {
            {"hanbit_live", "한빛"}, {"hanbit0712", "한빛"}, {"hanbit_gg", "한빛"},
            {"moonrise_tv", "달빛"}, {"dalbit_play", "달빛"},
            {"luna_ch", "루나"}, {"lunamoon77", "루나"},
            {"seoyeon_tv", "서연"}, {"sky_jun", "하늘준"}, {"haneul_d", "하늘"},
            {"mintchoco_k", "민트초코"}, {"byeolha", "별하"}, {"byeol_ha2", "별하"},
            {"gom_dori", "곰돌이"}, {"tiger_kim", "김호랑"}, {"rookie_park", "박루키"},
            {"noona_plays", "누나"}, {"dosa_master", "도사"},
    };

    private StreamerSearch() { }

    /**
     * 이름이나 id 로 찾는다(앞의 @ 는 뗀다). 결과는 비동기로 온다 — 지금 목업은 이미 끝난 future 를 돌려준다.
     * MOCK: 실 데이터 연동 필요 — 여기를 서버 검색 API 호출로 바꾼다.
     */
    public static CompletableFuture<List<Hit>> search(String query) {
        String raw = query.trim();
        String q = key(raw.startsWith("@") ? raw.substring(1) : raw);
        if (q.isEmpty() || !mockEnabled()) return CompletableFuture.completedFuture(List.of());
        record Scored(int score, String id, String name) { }
        List<Scored> found = new ArrayList<>();
        for (String[] m : MOCK) {
            int s = score(q, key(m[0]), key(m[1]));
            if (s >= 0) found.add(new Scored(s, m[0], m[1]));
        }
        found.sort(Comparator.comparingInt(Scored::score).thenComparing(Scored::name).thenComparing(Scored::id));
        List<Hit> out = new ArrayList<>();
        for (Scored s : found) {
            if (out.size() >= LIMIT) break;
            out.add(new Hit(s.id(), s.name(), sameName(s.name())));
        }
        return CompletableFuture.completedFuture(List.copyOf(out));
    }

    // 시안 v3 와 같은 순위 — 이름·id 가 같음 > 이름이 그걸로 시작 > 이름에 포함 > id 가 시작 > id 에 포함. 안 맞으면 -1.
    private static int score(String q, String id, String name) {
        if (name.equals(q) || id.equals(q)) return 0;
        if (name.startsWith(q)) return 1;
        if (name.contains(q)) return 2;
        if (id.startsWith(q)) return 3;
        if (id.contains(q)) return 4;
        return -1;
    }

    private static int sameName(String name) {
        int n = 0;
        for (String[] m : MOCK) if (m[1].equals(name)) n++;
        return n;
    }

    /** 비교 키 — P2PConfig.sameStreamerChannel 과 같은 정규화(NFKC·앞뒤 공백·소문자). */
    private static String key(String s) {
        return Normalizer.normalize(s, Normalizer.Form.NFKC).trim().toLowerCase(Locale.ROOT);
    }

    /** 가짜 목록은 개발 실행(runClient)이나 -Dkfcudp.streamer.mock=true 에서만 — 배포판 사용자에게 없는 채널이 보이지 않게. */
    private static boolean mockEnabled() {
        return net.fabricmc.loader.api.FabricLoader.getInstance().isDevelopmentEnvironment()
                || Boolean.getBoolean("kfcudp.streamer.mock");
    }
}
