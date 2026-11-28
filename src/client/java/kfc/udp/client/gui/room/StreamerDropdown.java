package kfc.udp.client.gui.room;

import kfc.udp.client.gui.ConfirmPopup;

import kfc.udp.client.util.P2PConfig;
import kfc.udp.client.streamer.StreamerSearch;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CancellationException;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.function.Consumer;
import java.util.function.Predicate;

/**
 * 스트리머 채널 검색 목록 — 방 만들기 마법사(RoomWizardScreen)의 스트리머 단계와 태그 및 채널 설정(ChannelScreen)이 같이 쓴다.
 * <p>
 * 화면은 지금 적고 있는 검색어를 {@link #onQuery}로 알리고, 매 틱 {@link #tick}을 부르고, 키·휠·클릭을 먼저 넘기고({@link #keyPressed},
 * {@link #mouseScrolled}, {@link #click}), 다른 레이어에 맨 나중에 {@link #draw} 한다. 고른 줄을 넣는 일(칩 추가, 쉼표 칸 바꾸기)은
 * 화면이 받아서 한다(onChoose).
 * <p>
 * 보이는 첫 줄({@code scroll})은 따로 기억한다. 휠은 이것만 한 줄씩 넘기고, ↑↓ 는 고른 줄이 보이게 첫 줄을 맞추고, 마우스를 올리면 가리킨
 * 줄만 고른다. 예전엔 매 프레임 고른 줄로 첫 줄을 다시 계산해서 휠이 먹지 않았고, ↓ 로 내린 뒤 마우스를 위쪽 줄에 대면 목록이 위로 튀었다.
 * 줄이 다 안 보이면 오른쪽에 바닐라 목록과 같은 스크롤바를 그린다.
 */
final class StreamerDropdown {

    /** 검색 목록 한 줄 — direct 면 "직접 입력" 줄(목록에 없는 이름을 그대로 넣는다). */
    record Row(String name, String id, int sameNameCount, boolean direct) { }

    private static final Logger LOG = LoggerFactory.getLogger("instant-p2p-streamer-drop");
    private static final int ROW_H = 18, HEAD_H = 12, BAR_W = RoomListScreen.SCROLLBAR_W;
    /** 입력을 멈추고 이만큼(틱) 지나면 찾는다 — 실 API 가 붙어도 글자마다 서버에 묻지 않게. */
    private static final int SEARCH_DELAY_TICKS = 3;
    /** 검색 결과는 이만큼까지 보인다(그 뒤에 "직접 입력" 한 줄). */
    private static final int MAX_RESULTS = 5;
    // 26.3에서 키 번호 체계가 통째로 바뀌었다(Enter 257 → 40, Esc 256 → 41, ↓ 264 → 81) — 26.x는 바닐라 상수를 그대로 쓴다(ConfirmPopup 과 같다).
    //? if >=26.1 {
    /*private static final int KEY_ENTER = com.mojang.blaze3d.platform.InputConstants.KEY_RETURN,
            KEY_KP_ENTER = com.mojang.blaze3d.platform.InputConstants.KEY_NUMPADENTER,
            KEY_ESCAPE = com.mojang.blaze3d.platform.InputConstants.KEY_ESCAPE,
            KEY_UP = com.mojang.blaze3d.platform.InputConstants.KEY_UP,
            KEY_DOWN = com.mojang.blaze3d.platform.InputConstants.KEY_DOWN;
    *///?} else {
    private static final int KEY_ENTER = 257, KEY_KP_ENTER = 335, KEY_ESCAPE = 256, KEY_UP = 265, KEY_DOWN = 264;
    //?}
    /** 채널 첫 글자 상자 색 — id(없으면 이름)로 고른다. 이름이 같은 채널끼리도 색이 갈린다. */
    private static final int[] AVATAR_COLORS = {0xFF8E5A3C, 0xFF3C8E6B, 0xFF3C5F8E, 0xFF7A3C8E, 0xFF8E3C5A, 0xFF5A8E3C, 0xFF3C838E, 0xFF8E7A3C};

    private final Predicate<String> isAdded;
    private final Consumer<Row> onChoose;

    private boolean open;
    private int ticks, searchDueTick = -1;
    private String pendingQuery = "";
    private CompletableFuture<List<StreamerSearch.Hit>> pending;
    private boolean searchFailed;
    private List<Row> rows = List.of();
    private int activeRow = -1, scroll;
    /** ↑↓·새 결과 뒤 다음 그리기에서 고른 줄이 보이게 첫 줄을 맞춘다 — 마우스로 고를 때는 맞추지 않는다. */
    private boolean reveal;
    private int lastMouseX = Integer.MIN_VALUE, lastMouseY = Integer.MIN_VALUE;
    /** 직전 그리기의 자리(안 그렸으면 null)와 줄 배치 — 클릭·휠 판정이 쓴다. */
    private int[] rect;
    private int rowsTop, first, shown;
    private boolean bar;

    /**
     * @param isAdded  이미 넣은 이름인지 — 그 줄은 흐리게 "추가됨"으로 보이고 고를 수 없다
     * @param onChoose 고른 줄을 넣는다. 고를 줄이 하나도 없는데(전부 이미 넣은 채널) Enter 를 누르면 null 이 온다
     */
    StreamerDropdown(Predicate<String> isAdded, Consumer<Row> onChoose) {
        this.isAdded = isAdded;
        this.onChoose = onChoose;
    }

    boolean isOpen() {
        return this.open;
    }

    /** 검색어가 바뀌었다 — 비면 닫고, 아니면 잠깐 뒤에 찾는다. */
    void onQuery(String query) {
        if (query.isBlank()) {
            this.close();
            return;
        }
        this.open = true;
        this.searchDueTick = this.ticks + SEARCH_DELAY_TICKS;
    }

    /** 바로 연다(↓·Enter 로 다시 열 때) — 다음 틱에 찾는다. */
    void open() {
        this.open = true;
        this.searchDueTick = this.ticks;
    }

    void close() {
        this.open = false;
        this.searchDueTick = -1;
        this.pending = null;
        this.activeRow = -1;
        this.rect = null;
    }

    /** 매 틱 — 쉴 때가 지난 검색을 보내고, 온 답을 목록으로 바꾼다. query 는 지금 적혀 있는 검색어. */
    void tick(String query) {
        this.ticks++;
        if (this.searchDueTick >= 0 && this.ticks >= this.searchDueTick) this.startSearch(query);
        if (this.pending != null && this.pending.isDone()) this.finishSearch(query);
    }

    private void startSearch(String query) {
        this.searchDueTick = -1;
        String q = query.trim();
        if (q.isEmpty()) {
            this.close();
            return;
        }
        this.pendingQuery = q;
        this.pending = StreamerSearch.search(q);
    }

    private void finishSearch(String query) {
        CompletableFuture<List<StreamerSearch.Hit>> done = this.pending;
        this.pending = null;
        if (!this.pendingQuery.equals(query.trim())) return; // 그사이 더 적었다 — 새 검색이 곧 돈다
        List<StreamerSearch.Hit> found = List.of();
        this.searchFailed = false;
        try {
            found = done.join();
        } catch (CompletionException | CancellationException e) {
            LOG.warn("[streamer-drop] 스트리머 검색 실패: {}", e.toString());
            this.searchFailed = true;
        }
        this.rows = buildRows(this.pendingQuery, found);
        this.scroll = 0;
        this.activeRow = this.firstSelectable();
        this.reveal = true;
    }

    private static List<Row> buildRows(String q, List<StreamerSearch.Hit> found) {
        List<Row> out = new ArrayList<>();
        for (StreamerSearch.Hit h : found) {
            if (out.size() >= MAX_RESULTS) break;
            out.add(new Row(h.channelName(), h.channelId(), h.sameNameCount(), false));
        }
        // 목록에 없는 이름도 그대로 넣을 수 있다 — 검색은 모드에 연동한 방송인 채널만 찾아 주므로, 그 밖의 진짜 치지직 채널도 넣을 수 있게. 다듬는 규칙은 설정 저장과 같다.
        String name = P2PConfig.cleanStreamerChannel(q.startsWith("@") ? q.substring(1) : q);
        boolean listed = out.stream().anyMatch(r -> P2PConfig.sameStreamerChannel(r.name(), name));
        if (!name.isEmpty() && !listed) out.add(new Row(name, null, 0, true));
        return out;
    }

    private int firstSelectable() {
        for (int i = 0; i < this.rows.size(); i++) if (!this.isAdded.test(this.rows.get(i).name())) return i;
        return -1;
    }

    private void moveActive(int dir) {
        int n = this.rows.size();
        if (n == 0) return;
        int i = this.activeRow < 0 ? (dir > 0 ? -1 : 0) : this.activeRow;
        for (int k = 0; k < n; k++) {
            i = Math.floorMod(i + dir, n);
            if (!this.isAdded.test(this.rows.get(i).name())) {
                this.activeRow = i;
                this.reveal = true;
                return;
            }
        }
    }

    private void choose(int index) {
        if (index >= 0 && index < this.rows.size()) this.onChoose.accept(this.rows.get(index));
        else if (!this.rows.isEmpty()) this.onChoose.accept(null);
    }

    /** 열려 있을 때의 키 — ↑↓ 고르기, Esc 목록만 닫기(화면은 그대로), Enter 넣기. query 는 지금 적혀 있는 검색어. 먹었으면 true. */
    boolean keyPressed(int key, String query) {
        if (!this.open) return false;
        if (key == KEY_UP || key == KEY_DOWN) {
            this.moveActive(key == KEY_DOWN ? 1 : -1);
            return true;
        }
        if (key == KEY_ESCAPE) {
            this.close();
            return true;
        }
        if (key == KEY_ENTER || key == KEY_KP_ENTER) {
            // 쉬는 중인 검색은 바로 돌리고, 결과가 와 있으면 고른 줄을 넣는다(서버 응답을 기다리는 중이면 이번 Enter 는 넘긴다)
            if (this.searchDueTick >= 0) this.startSearch(query);
            if (this.pending != null && this.pending.isDone()) this.finishSearch(query);
            if (this.pending == null) this.choose(this.activeRow);
            return true;
        }
        return false;
    }

    /** 직전에 그린 목록 위인지 — 화면이 그 아래 요소의 강조·클릭을 막을 때 쓴다. */
    boolean contains(double x, double y) {
        int[] r = this.rect;
        return r != null && x >= r[0] && x < r[2] && y >= r[1] && y < r[3];
    }

    /** 목록 위 휠 — 줄이 넘치면 한 칸에 한 줄씩 넘긴다. 목록 위라면 넘칠 게 없어도 먹는다(뒤 화면이 같이 굴러가지 않게). */
    boolean mouseScrolled(double x, double y, double verticalAmount) {
        if (!this.contains(x, y)) return false;
        int max = Math.max(0, this.rows.size() - this.shown);
        if (max > 0 && verticalAmount != 0) this.scroll = Math.max(0, Math.min(max, this.first - (int) Math.signum(verticalAmount)));
        return true;
    }

    /** 목록 위 클릭 — 고를 수 있는 줄이면 넣는다. 목록 안이면 늘 먹는다(아래 위젯으로 새지 않게). */
    boolean click(double x, double y) {
        if (!this.contains(x, y)) return false;
        boolean onBar = this.bar && x >= this.rect[2] - 1 - BAR_W;
        int idx = y >= this.rowsTop ? this.first + (int) ((y - this.rowsTop) / ROW_H) : -1;
        if (!onBar && idx >= this.first && idx < this.first + this.shown && idx < this.rows.size()
                && !this.isAdded.test(this.rows.get(idx).name())) {
            RoomListScreen.playClick();
            this.choose(idx);
        }
        return true;
    }

    /**
     * 입력란 아래 (x, y)에 폭 w 로 그린다 — bottom 아래로는 내려가지 않고, 자리가 없으면 그리지 않는다(그러면 클릭·휠도 가로채지 않는다).
     * 입력란 글자보다 위에 오도록 다른 레이어에 맨 나중에 부른다.
     */
    void draw(RoomWizardScreen.Gfx g, int x, int y, int w, int bottom, int mx, int my) {
        this.rect = null;
        if (!this.open) return;
        int room = bottom - y - 4 - HEAD_H;
        if (room < 0) return;
        boolean loading = this.pending != null || this.searchDueTick >= 0;
        int shown = loading ? 0 : Math.min(this.rows.size(), room / ROW_H);
        int max = Math.max(0, this.rows.size() - shown);
        if (this.reveal && !loading && this.activeRow >= 0 && shown > 0) { // ↑↓·새 결과 — 고른 줄이 보이게 첫 줄을 맞춘다
            if (this.activeRow < this.scroll) this.scroll = this.activeRow;
            else if (this.activeRow >= this.scroll + shown) this.scroll = this.activeRow - shown + 1;
        }
        if (!loading) this.reveal = false;
        int first = Math.max(0, Math.min(max, this.scroll));
        this.scroll = first;
        boolean bar = !loading && max > 0;
        int found = 0;
        for (Row r : this.rows) if (!r.direct()) found++;
        String head = loading ? tr("instant-p2p.wizard.streamers.searching")
                : this.searchFailed ? tr("instant-p2p.wizard.streamers.err.failed")
                : found == 0 ? tr("instant-p2p.wizard.streamers.none", this.pendingQuery)
                : tr("instant-p2p.wizard.streamers.results", found);
        int top = y + 2 + HEAD_H, h = 2 + HEAD_H + shown * ROW_H + 2;
        int rowRight = x + w - 1 - (bar ? BAR_W + 1 : 0);
        g.raise();
        // 다른 팝업(ConfirmPopup·FilterPopup)과 같은 검정 바탕·A0A0A0 테두리, 고른 줄은 바닐라 명령어 제안처럼 노랑 글자
        RoomWizardScreen.box(g, x, y, w, h, RoomWizardScreen.C_BOX, RoomWizardScreen.C_BORDER);
        g.text(ellipsis(g, head, w - 8), x + 4, y + 3, this.searchFailed && !loading ? RoomWizardScreen.C_ERR : RoomWizardScreen.C_MUTED);
        // 마우스가 실제로 움직였을 때만 가리킨 줄을 고른다 — 커서를 목록 위에 둔 채 ↑↓ 로 고른 걸 매 프레임 덮어쓰지 않게. 첫 줄은 그대로 둔다.
        boolean moved = mx != this.lastMouseX || my != this.lastMouseY;
        this.lastMouseX = mx;
        this.lastMouseY = my;
        for (int i = 0; i < shown; i++) {
            int idx = first + i, ry = top + i * ROW_H;
            Row r = this.rows.get(idx);
            boolean added = this.isAdded.test(r.name());
            if (moved && !added && mx >= x + 1 && mx < rowRight && my >= ry && my < ry + ROW_H) this.activeRow = idx;
            boolean active = idx == this.activeRow;
            if (active) g.fill(x + 1, ry, rowRight, ry + ROW_H, RoomWizardScreen.C_ROW_SEL);
            int right = rowRight - 4;
            if (added) {
                String a = tr("instant-p2p.wizard.streamers.added");
                right -= g.width(a);
                g.text(a, right, ry + 5, RoomWizardScreen.C_OK);
                right -= 4;
            }
            if (r.direct()) {
                g.text(ellipsis(g, tr("instant-p2p.wizard.streamers.direct", r.name()), right - x - 9), x + 5, ry + 5,
                        added ? RoomWizardScreen.C_MUTED : active ? RoomWizardScreen.C_YELLOW : RoomWizardScreen.C_AQUA);
                continue;
            }
            if (r.sameNameCount() > 1) {
                String d = tr("instant-p2p.wizard.streamers.same_name", r.sameNameCount());
                int bw = g.width(d) + 4;
                right -= bw;
                RoomWizardScreen.box(g, right, ry + 3, bw, 12, RoomWizardScreen.C_BOX, RoomWizardScreen.C_DIVIDER);
                g.text(d, right + 2, ry + 5, RoomWizardScreen.C_YELLOW);
                right -= 4;
            }
            avatar(g, x + 5, ry + 3, 12, r.name(), r.id());
            int tx = x + 21;
            String name = g.trim(r.name(), right - tx);
            g.text(name, tx, ry + 5, added ? RoomWizardScreen.C_MUTED : active ? RoomWizardScreen.C_YELLOW : RoomWizardScreen.C_FG);
            tx += g.width(name);
            if (r.id() != null && tx < right) g.text(g.trim(" (" + r.id() + ")", right - tx), tx, ry + 5, RoomWizardScreen.C_MUTED);
        }
        if (bar) { // 바닐라 목록과 같은 스크롤바 스프라이트 — 손잡이 길이는 보이는 줄 / 전체 줄
            int trackH = shown * ROW_H, thumb = Math.max(8, trackH * shown / this.rows.size());
            int sx = x + w - 1 - BAR_W, ty = top + (trackH - thumb) * first / max;
            g.sprite("widget/scroller_background", sx, top, BAR_W, trackH);
            g.sprite("widget/scroller", sx, ty, BAR_W, thumb);
        }
        g.lower();
        this.rect = new int[]{x, y, x + w, y + h};
        this.rowsTop = top;
        this.first = first;
        this.shown = shown;
        this.bar = bar;
    }

    /** 채널 첫 글자 상자 — 목록 줄과 마법사의 스트리머 칩이 같이 쓴다(시안의 썸네일 자리, 실 API 가 썸네일을 주면 그림으로 바꾼다). */
    static void avatar(RoomWizardScreen.Gfx g, int x, int y, int size, String name, String id) {
        String key = id != null ? id : name;
        g.fill(x, y, x + size, y + size, AVATAR_COLORS[Math.floorMod(key.hashCode(), AVATAR_COLORS.length)]);
        if (name.isEmpty()) return;
        String letter = name.substring(0, name.offsetByCodePoints(0, 1));
        g.textFlat(letter, x + (size - g.width(letter) + 1) / 2, y + (size - 8) / 2 + 1, 0xFFFFFFFF);
    }

    private static String ellipsis(RoomWizardScreen.Gfx g, String s, int w) {
        if (g.width(s) <= w) return s;
        return g.trim(s, w - g.width("…")) + "…";
    }

    //? if >=26.1 {
    /*private static String tr(String key, Object... args) {
        return net.minecraft.network.chat.Component.translatable(key, args).getString();
    }
    *///?} else {
    private static String tr(String key, Object... args) {
        return net.minecraft.text.Text.translatable(key, args).getString();
    }
    //?}
}
