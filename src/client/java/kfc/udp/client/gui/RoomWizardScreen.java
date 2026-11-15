package kfc.udp.client.gui;

import kfc.udp.client.KfcudpClient;
import kfc.udp.client.signaling.P2PConfig;
import kfc.udp.client.signaling.StreamerSearch;
//? if >=26.1 {
/*import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.level.GameType;
*///?} else {
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.widget.TextFieldWidget;
import net.minecraft.text.Text;
import net.minecraft.world.GameMode;
//?}
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.concurrent.CancellationException;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.function.Consumer;

/**
 * 새 방 만들기 — 단계형 마법사(방 정보 → 태그 → 스트리머 → 게임 → 확인). 디자인은 꼴드의 HTML 시안 v3(2026-11-09 확정)을 따른다.
 * <p>
 * 방이 없을 때만 열린다(일시정지 화면의 방 만들기 버튼 — KfcudpClient). 이미 켜진 방의 설정 변경은 지금처럼 {@link CustomRoomScreen}이 맡는다.
 * 이용 동의도 지금처럼 이 화면에 들어오기 전에 받고(PublicConsent.ask), 확인 단계는 동의 상태만 보여 준다. 초대 코드 방은 방 목록에 안 뜨니
 * 태그 단계를 건너뛴다.
 * <p>
 * 시안의 배치(칩·드롭다운·단계 표시)는 바닐라 위젯에 없어서 {@link SafetyWarningScreen}처럼 손으로 그리며 클릭·키 판정도 직접 한다.
 * 생김새는 바닐라를 따른다(2026-11-14) — 버튼·입력란·체크박스·스크롤바는 바닐라 스프라이트, 본문은 바닐라 목록 화면처럼 목록
 * 배경 텍스처와 위아래 구분선, 색은 다른 화면(ConfirmPopup·FilterPopup·ChannelScreen·RoomListScreen)과 같은 바닐라 색. 글자 입력만 바닐라
 * 입력란(테두리 없이)을 우리가 그린 상자 안에 얹어 쓴다 — 커서·선택·붙여넣기·한글 입력을 다시 만들 수는 없어서다. 화면은 매 프레임 상태에서 다시
 * 그리고(즉시 모드), 그리면서 누를 수 있는 자리({@link #hits})를 적어 둔다 — 클릭은 직전 프레임에 그린 그대로 판정된다.
 * 버전마다 다른 코드는 그리기 어댑터(Gfx)·키/마우스 콜백·입력란 도우미·번역 도우미에만 있다.
 * <p>
 * 설정은 "방 열기"를 누를 때 한꺼번에 반영한다(중간에 나가면 아무것도 안 바뀐다). 태그는 공개 방일 때만 바꾼다 — 방 목록 필터와 같은 값이라서
 * (P2PConfig.channels) 초대 코드 방을 만들다가 내 방 목록 필터가 바뀌면 안 된다. 초대 코드는 지금처럼 채팅의 "눌러서 복사"로만 알린다
 * (KfcudpClient.openRoomNow — 화면 공유·방송으로 코드가 새지 않게) — 시안의 "코드를 크게 보여 주는 완료 화면"은 그래서 두지 않는다.
 */
public class RoomWizardScreen extends Screen {

    private static final Logger LOG = LoggerFactory.getLogger("instant-p2p-wizard");

    // ---- 배치(마크 GUI 픽셀) — 본문 열 폭 310 은 CustomRoomScreen 의 cx-155..cx+155 와 같다. 머리는 제목 + 단계 줄, 꼬리는 바닐라
    //      바닥글(33)과 같은 높이. 체크박스는 바닐라 크기(17) — 줄이면 스프라이트 픽셀이 뭉개진다 ----
    private static final int COL_W = 310, HEAD_H = 36, FOOT_H = 33;
    private static final int PAD_TOP = 10, GAP = 14, LINE_H = 10;
    private static final int FIELD_H = 20, BTN_H = 20, BTN_W = 100, SMALL_BTN_H = 14, CARD_H = 36, CHECK = 17;
    private static final int CHIP_H = 14, CHIP_GAP = 4, CHIP_TEXT_MAX = 120;
    private static final int STEP_BOX = 13, ROW_H = 18, ROW_HEAD_H = 12, SUM_ROW_H = 16;
    private static final int SCROLL_STEP = 12, SEARCH_DELAY_TICKS = 3, MAX_DROP_RESULTS = 5;
    private static final int MIN_PLAYERS = 2, MAX_PLAYERS = 100;

    // ---- 색(ARGB) — 바닐라 글자색(§e 노랑·§b 하늘·§a 초록·§c 빨강)과 다른 화면의 상자색(검정 바탕·A0A0A0 테두리, 칩 303030) ----
    private static final int C_FG = 0xFFFFFFFF, C_LABEL = 0xFFE0E0E0, C_MUTED = 0xFFA0A0A0, C_HINT = 0xFF808080, C_DIM = 0xFF707070;
    private static final int C_YELLOW = 0xFFFFFF55, C_AQUA = 0xFF55FFFF, C_OK = 0xFF55FF55, C_ERR = 0xFFFF5555;
    private static final int C_BOX = 0xFF000000, C_BORDER = 0xFFA0A0A0, C_BORDER_HOVER = 0xFFFFFFFF, C_DIVIDER = 0xFF555555;
    private static final int C_SEL_BG = 0xFF1D1D1D, C_CHIP = 0xFF303030, C_ROW_SEL = 0xFF303030;
    /** 채널 첫 글자 상자 색 — id(없으면 이름)로 고른다. 이름이 같은 채널끼리도 색이 갈린다. */
    private static final int[] AVATAR_COLORS = {0xFF8E5A3C, 0xFF3C8E6B, 0xFF3C5F8E, 0xFF7A3C8E, 0xFF8E3C5A, 0xFF5A8E3C, 0xFF3C838E, 0xFF8E7A3C};

    /** 추천 태그 — 번역하지 않는다. 태그는 서로 맞춰 보는 값이라 클라이언트 언어와 상관없이 모두에게 같아야 한다(영어 화면에서 고른 "survival" 방은 "야생" 으로 찾는 사람에게 안 보인다). */
    private static final String[] SUGGESTED_TAGS = {"야생", "건축", "미니게임", "초보환영", "시참", "내전"};

    // 방 옵션 — 이름·설명은 기존 번역 키 그대로(CustomRoomScreen 의 체크박스·툴팁과 같은 말).
    private static final String[][] OPTIONS = {
            {"instant-p2p.custom_room.allow_commands", "instant-p2p.custom_room.allow_commands_tooltip"},
            {"instant-p2p.force_relay", "instant-p2p.force_relay_tooltip"},
            {"instant-p2p.custom_room.allow_broadcast", "instant-p2p.custom_room.allow_broadcast_tooltip"},
            {"instant-p2p.approval_gate", "instant-p2p.approval_gate_tooltip"},
    };

    // 26.3에서 키 번호 체계가 바뀌었다(ConfirmPopup 클래스 주석) — 26.x는 바닐라 상수를 그대로 쓴다.
    //? if >=26.1 {
    /*private static final int KEY_ENTER = com.mojang.blaze3d.platform.InputConstants.KEY_RETURN,
            KEY_KP_ENTER = com.mojang.blaze3d.platform.InputConstants.KEY_NUMPADENTER,
            KEY_ESCAPE = com.mojang.blaze3d.platform.InputConstants.KEY_ESCAPE,
            KEY_BACKSPACE = com.mojang.blaze3d.platform.InputConstants.KEY_BACKSPACE,
            KEY_UP = com.mojang.blaze3d.platform.InputConstants.KEY_UP,
            KEY_DOWN = com.mojang.blaze3d.platform.InputConstants.KEY_DOWN;
    private static final GameType[] MODES = {GameType.SURVIVAL, GameType.CREATIVE, GameType.ADVENTURE, GameType.SPECTATOR};
    *///?} else {
    private static final int KEY_ENTER = 257, KEY_KP_ENTER = 335, KEY_ESCAPE = 256, KEY_BACKSPACE = 259, KEY_UP = 265, KEY_DOWN = 264;
    private static final GameMode[] MODES = {GameMode.SURVIVAL, GameMode.CREATIVE, GameMode.ADVENTURE, GameMode.SPECTATOR};
    //?}

    private enum Step {
        ROOM("room"), TAGS("tags"), STREAMERS("streamers"), GAME("game"), CONFIRM("confirm");

        final String key;

        Step(String key) {
            this.key = key;
        }
    }

    /** 넣은 스트리머 — 프로토콜엔 이름만 실린다(P2PConfig.streamerChannels). id 는 검색에서 고른 경우의 동명이인 구분용(직접 입력·기존 설정이면 null). */
    private record Streamer(String name, String id) { }

    /** 검색 목록 한 줄 — direct 면 "직접 입력" 줄(목록에 없는 이름을 그대로 넣는다). */
    private record Row(String name, String id, int sameNameCount, boolean direct) { }

    private record SumRow(String label, String value, Step target) { }

    /** 직전 프레임에 그린 누를 수 있는 자리. sound=false 는 입력란 상자처럼 딸깍 소리 없이 초점만 옮기는 자리. */
    private record Hit(int x1, int y1, int x2, int y2, boolean sound, Runnable action) {
        boolean contains(double x, double y) {
            return x >= this.x1 && x < this.x2 && y >= this.y1 && y < this.y2;
        }
    }

    private final Screen parent;
    private Step step = Step.ROOM;

    // ---- 고른 값 — "방 열기" 때 한꺼번에 반영한다. 처음 값은 지금 설정, 게임 쪽은 CustomRoomScreen 의 새 방 기본값과 같다 ----
    private boolean publicRoom = false;
    private String title = "";
    private final List<String> tags = new ArrayList<>(P2PConfig.getChannels());
    private boolean tagsAnd = P2PConfig.isChannelAnd();
    private final List<Streamer> streamers = new ArrayList<>();
    private int mode = 2; // MODES[2] = 모험
    private int maxPlayers = 8;
    private String maxText = "8";
    private boolean allowCheats = false;
    private boolean forceRelay = P2PConfig.isRelayOnly();
    private boolean allowBroadcast = P2PConfig.isAllowBroadcast();
    private boolean approvalGate = P2PConfig.isApprovalGate();

    // ---- 입력 중인 글자와 안내(입력란은 단계마다 새로 만들므로 글자는 여기 둔다) ----
    private String tagTyped = "", streamerTyped = "";
    private String tagError = "", streamerError = "", maxError = "";
    private String defaultTitle = "Room";
    private boolean consentOk;

    // ---- 스트리머 검색(드롭다운) ----
    private boolean dropOpen = false;
    private int searchDueTick = -1;
    private String pendingQuery = "";
    private CompletableFuture<List<StreamerSearch.Hit>> pending;
    private boolean searchFailed = false;
    private List<Row> rows = List.of();
    private int activeRow = -1;
    private int ticks = 0;
    private int dropMouseX = Integer.MIN_VALUE, dropMouseY = Integer.MIN_VALUE;

    // ---- 그릴 때마다 다시 적는 값 ----
    private final List<Hit> hits = new ArrayList<>();
    private int clipTop = 0, clipBottom = Integer.MAX_VALUE;
    private int scrollY = 0, contentH = 0;
    private int hoverOption = -1;
    private int dropAnchorX, dropAnchorY;
    private int[] dropRect, streamerBoxRect;

    //? if >=26.1 {
    /*private EditBox titleField, tagField, streamerField, maxField;
    *///?} else {
    private TextFieldWidget titleField, tagField, streamerField, maxField;
    //?}

    public RoomWizardScreen(Screen parent) {
        //? if >=26.1 {
        /*super(Component.translatable("instant-p2p.wizard.title"));
        *///?} else {
        super(Text.translatable("instant-p2p.wizard.title"));
        //?}
        this.parent = parent;
        for (String name : P2PConfig.getStreamerChannels()) this.streamers.add(new Streamer(name, null));
        // 방을 여는 순간 기다리지 않게 중계 계정을 미리 받아 둔다(CustomRoomScreen 과 같다 — 이미 있으면 바로 끝난다).
        kfc.udp.client.signaling.MojangAuth.prefetchTurnAsync();
    }

    // 단계가 바뀌거나 다른 화면(경고·동의서)에서 돌아올 때, 창 크기가 바뀔 때마다 불린다 — 지금 단계의 입력란만 만든다. 값은 전부 필드에 있다.
    @Override
    protected void init() {
        this.defaultTitle = "Room - " + this.playerName(); // KfcudpClient.openRoomNow 가 빈 제목 대신 쓰는 이름과 같다
        this.consentOk = PublicConsent.hasAll();
        this.titleField = null;
        this.tagField = null;
        this.streamerField = null;
        this.maxField = null;
        switch (this.step) {
            case ROOM -> {
                this.titleField = this.newField(RoomListScreen.MAX_TITLE_LENGTH, this.title, this::onTitleInput);
                this.updateTitleField();
                if (this.publicRoom) this.setInitialFocus(this.titleField);
            }
            case TAGS -> {
                this.tagField = this.newField(P2PConfig.MAX_CHANNEL_LENGTH + 1, this.tagTyped, this::onTagInput); // +1: 24자 뒤의 쉼표까지 받는다
                this.setInitialFocus(this.tagField);
            }
            case STREAMERS -> {
                this.streamerField = this.newField(P2PConfig.MAX_STREAMER_CHANNEL_LENGTH, this.streamerTyped, this::onStreamerInput);
                this.setInitialFocus(this.streamerField);
            }
            case GAME -> this.maxField = this.newField(3, this.maxText, this::onMaxInput);
            case CONFIRM -> { }
        }
        this.refreshChipFields();
    }

    @Override
    public void tick() {
        super.tick();
        this.ticks++;
        if (this.searchDueTick >= 0 && this.ticks >= this.searchDueTick) this.startSearch();
        if (this.pending != null && this.pending.isDone()) this.finishSearch();
    }

    // ======================= 단계 이동 =======================

    private boolean skipped(Step s) {
        return s == Step.TAGS && !this.publicRoom;
    }

    private int visibleCount() {
        int n = 0;
        for (Step s : Step.values()) if (!this.skipped(s)) n++;
        return n;
    }

    private int visibleIndex() {
        int n = 0;
        for (Step s : Step.values()) {
            if (this.skipped(s)) continue;
            n++;
            if (s == this.step) break;
        }
        return n;
    }

    private void next() {
        if (!this.leaveStep()) return;
        if (this.step == Step.CONFIRM) {
            this.openRoom();
            return;
        }
        Step n = this.step;
        do {
            n = Step.values()[n.ordinal() + 1];
        } while (this.skipped(n));
        this.go(n);
    }

    private void prev() {
        if (!this.commitTypedTag()) return;
        Step p = this.step;
        do {
            p = Step.values()[p.ordinal() - 1];
        } while (this.skipped(p));
        this.go(p);
    }

    private void go(Step s) {
        this.step = s;
        this.scrollY = 0;
        this.closeDrop();
        this.hits.clear();
        this.rebuild();
    }

    // 다음으로 넘어가기 전에 막는 건 인원 숫자뿐이다(나머지는 다 선택).
    private boolean leaveStep() {
        if (!this.commitTypedTag()) return false;
        if (this.step == Step.GAME && !this.validateMax()) {
            this.setFocused(this.maxField);
            return false;
        }
        return true;
    }

    // 태그 단계를 떠날 때 칩으로 안 만든 글자를 넣어 본다 — 못 넣으면(길이·중복·개수) 이유를 보여 주고 머문다. 조용히 버리지 않게.
    private boolean commitTypedTag() {
        if (this.step != Step.TAGS || this.tagTyped.isBlank()) return true;
        this.commitTag();
        return this.tagError.isEmpty();
    }

    private void closeWizard() {
        SafetyWarningScreen.open(this.parent);
    }

    // ======================= 1. 방 정보 =======================

    private void setPublic(boolean pub) {
        this.publicRoom = pub;
        this.updateTitleField();
        if (pub) this.setFocused(this.titleField);
        else if (this.getFocused() == this.titleField) this.setFocused(null);
    }

    private void updateTitleField() {
        if (this.titleField == null) return;
        this.titleField.setEditable(this.publicRoom);
        setHintOf(this.titleField, this.publicRoom ? tr("instant-p2p.wizard.room.title_placeholder", this.defaultTitle)
                : tr("instant-p2p.wizard.room.title_placeholder_invite"));
    }

    private void onTitleInput(String text) {
        // 방 목록 칸에 들어가는 폭까지만(CustomRoomScreen 과 같다) — 넘치면 잘라 다시 넣고, 다시 불린 응답이 값을 적는다.
        if (this.textW(text) > RoomListScreen.TITLE_TEXT_W) {
            setValueOf(this.titleField, this.trimTo(text, RoomListScreen.TITLE_TEXT_W));
            return;
        }
        this.title = text;
    }

    // ======================= 2. 태그 =======================

    private List<String> effTags() {
        return this.tags;
    }

    private boolean hasTag(String t) {
        return this.tags.stream().anyMatch(t::equalsIgnoreCase);
    }

    private void onTagInput(String text) {
        if (text.indexOf(',') < 0) {
            this.tagTyped = text;
            return;
        }
        this.tagTyped = "";
        setValueOf(this.tagField, ""); // 다시 불린 응답은 쉼표가 없으니 위에서 끝난다
        this.addTags(text);
    }

    private void commitTag() {
        if (this.tagTyped.isBlank()) return;
        String t = this.tagTyped;
        this.tagTyped = "";
        setValueOf(this.tagField, "");
        this.addTags(t);
    }

    // 쉼표로 여러 개 — 규칙은 P2PConfig.parseChannels 와 같되, 길이 초과·중복·개수 초과는 조용히 자르지 않고 알려 준다.
    private void addTags(String raw) {
        String msg = "";
        for (String part : raw.split(",")) {
            String v = part.trim();
            if (v.startsWith("#")) v = v.substring(1).trim();
            if (v.isEmpty()) continue;
            if (this.tags.size() >= P2PConfig.MAX_CHANNELS) {
                msg = tr("instant-p2p.wizard.tags.err.full", P2PConfig.MAX_CHANNELS);
                break;
            }
            if (v.length() > P2PConfig.MAX_CHANNEL_LENGTH) {
                msg = tr("instant-p2p.wizard.tags.err.long", P2PConfig.MAX_CHANNEL_LENGTH);
                continue;
            }
            if (this.hasTag(v)) {
                msg = tr("instant-p2p.wizard.tags.err.dup", v);
                continue;
            }
            this.tags.add(v);
        }
        this.tagError = msg;
        this.refreshChipFields();
    }

    private void removeChip(boolean streamer, int index) {
        if (streamer) {
            this.streamers.remove(index);
            this.streamerError = "";
        } else {
            this.tags.remove(index);
            this.tagError = "";
        }
        this.refreshChipFields();
    }

    // 칸이 다 차면 입력란을 잠그고 안내 글자를 "최대 N개"로 바꾼다.
    private void refreshChipFields() {
        if (this.tagField != null) {
            boolean full = this.tags.size() >= P2PConfig.MAX_CHANNELS;
            this.tagField.setEditable(!full);
            setHintOf(this.tagField, full ? tr("instant-p2p.channel.max_hint", P2PConfig.MAX_CHANNELS) : tr("instant-p2p.wizard.tags.placeholder"));
        }
        if (this.streamerField != null) {
            boolean full = this.streamers.size() >= P2PConfig.MAX_STREAMER_CHANNELS;
            this.streamerField.setEditable(!full);
            setHintOf(this.streamerField, full ? tr("instant-p2p.channel.max_hint", P2PConfig.MAX_STREAMER_CHANNELS)
                    : tr("instant-p2p.wizard.streamers.placeholder"));
        }
    }

    // ======================= 3. 스트리머 =======================

    private boolean isAdded(String name) {
        return this.streamers.stream().anyMatch(s -> P2PConfig.sameStreamerChannel(s.name(), name));
    }

    private void onStreamerInput(String text) {
        this.streamerTyped = text;
        this.streamerError = "";
        if (text.isBlank()) {
            this.closeDrop();
            return;
        }
        this.dropOpen = true;
        this.searchDueTick = this.ticks + SEARCH_DELAY_TICKS; // 잠깐 쉬었다 찾는다 — 실 API 가 붙어도 글자마다 요청하지 않게
    }

    private void focusStreamerField() {
        this.setFocused(this.streamerField);
        if (!this.streamerTyped.isBlank()) this.openDrop();
    }

    private void openDrop() {
        this.dropOpen = true;
        this.searchDueTick = this.ticks;
    }

    private void closeDrop() {
        this.dropOpen = false;
        this.searchDueTick = -1;
        this.pending = null;
        this.activeRow = -1;
    }

    private void startSearch() {
        this.searchDueTick = -1;
        String q = this.streamerTyped.trim();
        if (q.isEmpty()) {
            this.closeDrop();
            return;
        }
        this.pendingQuery = q;
        this.pending = StreamerSearch.search(q);
    }

    private void finishSearch() {
        CompletableFuture<List<StreamerSearch.Hit>> done = this.pending;
        this.pending = null;
        if (!this.pendingQuery.equals(this.streamerTyped.trim())) return; // 그사이 더 입력했다 — 새 검색이 곧 돈다
        List<StreamerSearch.Hit> found = List.of();
        this.searchFailed = false;
        try {
            found = done.join();
        } catch (CompletionException | CancellationException e) {
            LOG.warn("[wizard] 스트리머 검색 실패: {}", e.toString());
            this.searchFailed = true;
        }
        this.rows = this.buildRows(this.pendingQuery, found);
        this.activeRow = this.firstSelectable();
    }

    private List<Row> buildRows(String q, List<StreamerSearch.Hit> found) {
        List<Row> out = new ArrayList<>();
        for (StreamerSearch.Hit h : found) {
            if (out.size() >= MAX_DROP_RESULTS) break;
            out.add(new Row(h.channelName(), h.channelId(), h.sameNameCount(), false));
        }
        // 목록에 없는 이름도 그대로 넣을 수 있다 — 검색은 모드에 연동한 방송인 채널만 찾아 주므로, 그 밖의 진짜 치지직 채널도 넣을 수 있게. 다듬는 규칙은 설정 저장과 같다.
        String name = P2PConfig.cleanStreamerChannel(q.startsWith("@") ? q.substring(1) : q);
        boolean listed = out.stream().anyMatch(r -> P2PConfig.sameStreamerChannel(r.name(), name));
        if (!name.isEmpty() && !listed) out.add(new Row(name, null, 0, true));
        return out;
    }

    private int firstSelectable() {
        for (int i = 0; i < this.rows.size(); i++) if (!this.isAdded(this.rows.get(i).name())) return i;
        return -1;
    }

    private void moveActive(int dir) {
        int n = this.rows.size();
        if (n == 0) return;
        int i = this.activeRow < 0 ? (dir > 0 ? -1 : 0) : this.activeRow;
        for (int k = 0; k < n; k++) {
            i = Math.floorMod(i + dir, n);
            if (!this.isAdded(this.rows.get(i).name())) {
                this.activeRow = i;
                return;
            }
        }
    }

    private void choose(int index) {
        if (index < 0 || index >= this.rows.size()) {
            if (!this.rows.isEmpty()) this.streamerError = tr("instant-p2p.wizard.streamers.err.dup");
            return;
        }
        Row r = this.rows.get(index);
        if (this.isAdded(r.name())) {
            this.streamerError = tr("instant-p2p.wizard.streamers.err.dup");
            return;
        }
        if (this.streamers.size() >= P2PConfig.MAX_STREAMER_CHANNELS) {
            this.streamerError = tr("instant-p2p.wizard.streamers.err.full", P2PConfig.MAX_STREAMER_CHANNELS);
            return;
        }
        this.streamers.add(new Streamer(r.name(), r.id()));
        setValueOf(this.streamerField, ""); // 응답이 streamerTyped 를 비우고 목록을 닫는다
        this.closeDrop();
        this.streamerError = "";
        this.refreshChipFields();
    }

    // ======================= 4. 게임 =======================

    private void onMaxInput(String text) {
        this.maxText = text;
        this.validateMax();
    }

    private boolean validateMax() {
        String t = this.maxText.trim();
        int v = t.matches("\\d{1,3}") ? Integer.parseInt(t) : -1;
        if (v >= MIN_PLAYERS && v <= MAX_PLAYERS) {
            this.maxPlayers = v;
            this.maxError = "";
            return true;
        }
        this.maxError = tr("instant-p2p.wizard.game.err.max", MIN_PLAYERS, MAX_PLAYERS);
        return false;
    }

    private void stepMax(int delta) {
        int v = Math.max(MIN_PLAYERS, Math.min(MAX_PLAYERS, this.maxPlayers + delta));
        setValueOf(this.maxField, String.valueOf(v)); // 응답이 maxText·maxPlayers 를 맞춘다
    }

    private boolean option(int i) {
        return switch (i) {
            case 0 -> this.allowCheats;
            case 1 -> this.forceRelay;
            case 2 -> this.allowBroadcast;
            default -> this.approvalGate;
        };
    }

    private void toggleOption(int i) {
        switch (i) {
            case 0 -> this.allowCheats = !this.allowCheats;
            case 1 -> this.forceRelay = !this.forceRelay;
            case 2 -> {
                if (this.allowBroadcast) this.allowBroadcast = false;
                else if (P2PConfig.isStreamerProtectionWarningDismissed()) this.allowBroadcast = true;
                else this.showBroadcastWarning();
            }
            default -> this.approvalGate = !this.approvalGate;
        }
    }

    // 방송 허용을 켜는 순간의 경고 — CustomRoomScreen.showAllowBroadcastWarning 과 같은 화면·문구. 계속하기를 눌러야 켜진다
    // (SafetyWarningScreen 이 이 화면으로 먼저 돌아온 뒤 onAccept 를 부른다).
    private void showBroadcastWarning() {
        SafetyWarningScreen.open(new SafetyWarningScreen(this,
                "instant-p2p.streamer_protection.heading", "instant-p2p.streamer_protection.message",
                0xFF55FFFF, 0xFF002020,
                P2PConfig::setStreamerProtectionWarningDismissed,
                () -> this.allowBroadcast = true));
    }

    // ======================= 5. 확인 → 방 열기 =======================

    private List<SumRow> summary() {
        String none = tr("instant-p2p.wizard.confirm.none");
        List<SumRow> out = new ArrayList<>();
        out.add(new SumRow(tr("instant-p2p.wizard.confirm.kind"),
                tr(this.publicRoom ? "instant-p2p.wizard.room.public" : "instant-p2p.wizard.room.invite"), Step.ROOM));
        out.add(new SumRow(tr("instant-p2p.wizard.confirm.title"), !this.publicRoom ? tr("instant-p2p.wizard.confirm.no_title")
                : this.title.isBlank() ? this.defaultTitle : this.title.trim(), Step.ROOM));
        out.add(new SumRow(tr("instant-p2p.wizard.confirm.tags"), !this.publicRoom ? tr("instant-p2p.wizard.confirm.no_tags")
                : this.tags.isEmpty() ? none : String.join(", ", this.tags) + " · " + tr(this.tagsAnd ? "instant-p2p.wizard.tags.rule.and" : "instant-p2p.wizard.tags.rule.or"),
                this.publicRoom ? Step.TAGS : Step.ROOM));
        List<String> names = new ArrayList<>();
        for (Streamer s : this.streamers) names.add(s.name());
        out.add(new SumRow(tr("instant-p2p.wizard.confirm.streamers"), names.isEmpty() ? none : String.join(", ", names), Step.STREAMERS));
        out.add(new SumRow(tr("instant-p2p.wizard.confirm.game"),
                tr("instant-p2p.wizard.confirm.game_value", modeName(this.mode), this.maxPlayers), Step.GAME));
        List<String> on = new ArrayList<>();
        for (int i = 0; i < OPTIONS.length; i++) if (this.option(i)) on.add(tr(OPTIONS[i][0]));
        out.add(new SumRow(tr("instant-p2p.wizard.confirm.options"), on.isEmpty() ? none : String.join(", ", on), Step.GAME));
        return out;
    }

    private void openRoom() {
        // 동의는 이 화면에 들어오기 전에 받았다 — 그사이 서버가 동의 기록을 지운 드문 경우(Reject 의 need-consent)만 여기서 다시 받는다.
        if (!PublicConsent.hasAll()) {
            PublicConsent.ask(this, this::openRoom);
            return;
        }
        if (this.publicRoom) {
            P2PConfig.setChannels(String.join(",", this.tags));
            P2PConfig.setChannelAnd(this.tagsAnd);
        }
        List<String> names = new ArrayList<>();
        for (Streamer s : this.streamers) names.add(s.name());
        P2PConfig.setStreamerChannel(String.join(",", names));
        P2PConfig.setRelayOnly(this.forceRelay);
        P2PConfig.setAllowBroadcast(this.allowBroadcast);
        P2PConfig.setApprovalGate(this.approvalGate);
        this.start(this.publicRoom ? this.title.trim() : null);
    }

    // ======================= 입력(버전 공통) =======================

    private boolean handleKey(int key) {
        boolean enter = key == KEY_ENTER || key == KEY_KP_ENTER;
        boolean inTag = this.tagField != null && this.tagField.isFocused();
        boolean inStreamer = this.streamerField != null && this.streamerField.isFocused();
        if (inStreamer && this.dropOpen) {
            if (key == KEY_UP || key == KEY_DOWN) {
                this.moveActive(key == KEY_DOWN ? 1 : -1);
                return true;
            }
            if (key == KEY_ESCAPE) {
                this.closeDrop();
                return true;
            }
            if (enter) {
                // 쉬는 중인 검색은 바로 돌리고, 결과가 와 있으면 고른 줄을 넣는다(서버 응답을 기다리는 중이면 이번 Enter 는 넘긴다)
                if (this.searchDueTick >= 0) this.startSearch();
                if (this.pending != null && this.pending.isDone()) this.finishSearch();
                if (this.pending == null) this.choose(this.activeRow);
                return true;
            }
        }
        if (inStreamer && key == KEY_DOWN && !this.streamerTyped.isBlank()) {
            this.openDrop();
            return true;
        }
        if (key == KEY_BACKSPACE) {
            if (inTag && this.tagTyped.isEmpty() && !this.tags.isEmpty()) {
                this.removeChip(false, this.tags.size() - 1);
                return true;
            }
            if (inStreamer && this.streamerTyped.isEmpty() && !this.streamers.isEmpty()) {
                this.removeChip(true, this.streamers.size() - 1);
                return true;
            }
            return false;
        }
        if (!enter) return false;
        if (inTag && !this.tagTyped.isBlank()) this.commitTag();
        else if (inStreamer && !this.streamerTyped.isBlank()) this.openDrop(); // 적던 이름을 버리고 넘어가지 않게 — 목록을 다시 연다
        else this.next();
        return true;
    }

    private boolean handleClick(double x, double y) {
        boolean inDrop = inRect(this.dropRect, x, y);
        if (!inDrop && this.overField(x, y)) return false; // 입력란 위는 바닐라가 처리한다(커서 위치·선택)
        if (this.dropOpen && !inDrop && !inRect(this.streamerBoxRect, x, y)) this.closeDrop();
        for (int i = this.hits.size() - 1; i >= 0; i--) {
            Hit h = this.hits.get(i);
            if (!h.contains(x, y)) continue;
            if (h.sound()) RoomListScreen.playClick();
            h.action().run();
            return true;
        }
        return false;
    }

    private boolean overField(double x, double y) {
        return over(this.titleField, x, y) || over(this.tagField, x, y) || over(this.streamerField, x, y) || over(this.maxField, x, y);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double horizontalAmount, double verticalAmount) {
        int max = Math.max(0, this.contentH - (this.height - FOOT_H - HEAD_H));
        if (max > 0 && mouseY >= HEAD_H && mouseY < this.height - FOOT_H) {
            this.scrollY = Math.max(0, Math.min(max, this.scrollY - (int) Math.round(verticalAmount * SCROLL_STEP)));
            return true;
        }
        return super.mouseScrolled(mouseX, mouseY, horizontalAmount, verticalAmount);
    }

    // ======================= 그리기(버전 공통) =======================

    private void drawAll(Gfx g, int mouseX, int mouseY) {
        this.hits.clear();
        // 드롭다운은 맨 나중(drawOverlay)에 그린다 — 그 아래 요소가 같이 강조되지 않게 마우스를 숨긴다
        boolean overDrop = inRect(this.dropRect, mouseX, mouseY);
        int mx = overDrop ? -1 : mouseX, my = overDrop ? -1 : mouseY;
        int x = this.width / 2 - COL_W / 2;
        // 바탕은 바닐라 화면 배경(super 가 그린 흐림·어둠) 그대로 — 머리·꼬리는 칠하지 않는다
        this.drawBody(g, x, mx, my);
        this.drawHeader(g);
        this.drawFooter(g, x, mx, my);
    }

    // 머리 — 바닐라처럼 가운데 제목, 그 아래 단계 줄. 지금 단계는 흰 테두리(바닐라 목록의 선택 표시), 지난 단계는 초록 숫자,
    // 건너뛰는 단계(초대 코드 방의 태그)는 흐리게.
    private void drawHeader(Gfx g) {
        String title = tr("instant-p2p.wizard.title");
        g.text(title, (this.width - this.textW(title)) / 2, 7, C_FG);
        String cur = tr("instant-p2p.wizard.step." + this.step.key);
        int groupW = Step.values().length * (STEP_BOX + 2) - 2 + 4 + this.textW(cur);
        int bx = (this.width - groupW) / 2, by = 19;
        for (Step s : Step.values()) {
            boolean now = s == this.step, skip = this.skipped(s), done = !skip && s.ordinal() < this.step.ordinal();
            int fg = now ? C_FG : done ? C_OK : skip ? C_DIVIDER : C_MUTED;
            box(g, bx, by, STEP_BOX, STEP_BOX, C_BOX, now ? C_BORDER_HOVER : C_DIVIDER);
            String n = String.valueOf(s.ordinal() + 1);
            g.textFlat(n, bx + (STEP_BOX - this.textW(n)) / 2 + 1, by + 3, fg);
            bx += STEP_BOX + 2;
        }
        g.text(cur, bx + 2, by + 3, C_FG);
    }

    private void drawFooter(Gfx g, int x, int mx, int my) {
        int y = this.height - FOOT_H + (FOOT_H - BTN_H) / 2 + 1; // 구분선(2) 아래 가운데
        boolean first = this.step == Step.ROOM, last = this.step == Step.CONFIRM;
        this.button(g, x, y, BTN_W, BTN_H, tr(first ? "gui.cancel" : "instant-p2p.wizard.prev"), true, mx, my,
                first ? this::closeWizard : this::prev);
        String where = tr("instant-p2p.wizard.progress", this.visibleIndex(), this.visibleCount());
        g.text(where, x + (COL_W - this.textW(where)) / 2, y + 6, C_MUTED);
        this.button(g, x + COL_W - BTN_W, y, BTN_W, BTN_H, tr(last ? "instant-p2p.wizard.open" : "instant-p2p.wizard.next"), true, mx, my, this::next);
    }

    // 본문 — 머리·아래 막대 사이를 잘라 그리고, 넘치면 휠로 내린다(작은 창·큰 GUI 배율).
    private void drawBody(Gfx g, int x, int mx, int my) {
        int top = HEAD_H, bottom = this.height - FOOT_H;
        int maxScroll = Math.max(0, this.contentH - (bottom - top));
        this.scrollY = Math.max(0, Math.min(this.scrollY, maxScroll));
        g.menuList(0, top, this.width, bottom, this.scrollY);
        this.clipTop = top;
        this.clipBottom = bottom;
        g.scissor(0, top, this.width, bottom);
        int y = top + PAD_TOP - this.scrollY;
        int end = switch (this.step) {
            case ROOM -> this.drawRoom(g, x, y, mx, my);
            case TAGS -> this.drawTags(g, x, y, mx, my);
            case STREAMERS -> this.drawStreamers(g, x, y, mx, my);
            case GAME -> this.drawGame(g, x, y, mx, my);
            case CONFIRM -> this.drawConfirm(g, x, y, mx, my);
        };
        g.unscissor();
        this.clipTop = 0;
        this.clipBottom = Integer.MAX_VALUE;
        this.contentH = end + this.scrollY - top + PAD_TOP;
        if (maxScroll > 0) {
            int view = bottom - top;
            int thumb = Math.max(32, view * view / Math.max(view, this.contentH)); // 바닐라 목록과 같은 최소 32
            int ty = top + (view - thumb) * this.scrollY / maxScroll;
            int sx = this.width - RoomListScreen.SCROLLBAR_W;
            g.sprite("widget/scroller_background", sx, top, RoomListScreen.SCROLLBAR_W, view);
            g.sprite("widget/scroller", sx, ty, RoomListScreen.SCROLLBAR_W, thumb);
        }
    }

    private int drawRoom(Gfx g, int x, int y, int mx, int my) {
        y = this.heading(g, x, y, "instant-p2p.wizard.room.heading", "instant-p2p.wizard.room.desc") + GAP;
        int half = (COL_W - 6) / 2;
        this.choice(g, x, y, half, false, mx, my);
        this.choice(g, x + half + 6, y, half, true, mx, my);
        y += CARD_H + GAP;
        int max = RoomListScreen.MAX_TITLE_LENGTH;
        this.labelRow(g, x, y, COL_W, tr("instant-p2p.wizard.room.title_label"), tr("instant-p2p.wizard.optional"),
                this.title.length() + " / " + max, this.title.length() >= max);
        y += LINE_H + 3;
        boolean focused = this.titleField != null && this.titleField.isFocused();
        this.fieldBox(g, x, y, COL_W, FIELD_H, this.publicRoom, focused, false, () -> this.setFocused(this.titleField));
        if (this.titleField != null) place(this.titleField, x + 4, y + 6, COL_W - 8, this.inView(y, FIELD_H), this.publicRoom);
        y += FIELD_H + 4;
        return this.lines(g, x, y, tr(this.publicRoom ? "instant-p2p.wizard.room.title_note" : "instant-p2p.wizard.room.title_note_invite"), C_MUTED);
    }

    // 초대 코드 방 / 공개 방 카드 — 방 목록 칸과 같은 상자(검정 바탕·회색 테두리, 가리키면 흰 테두리). 고른 쪽은 흰 테두리에
    // 바닐라 체크박스가 켜져 둘 중 하나만 고르는 칸임을 보여 준다.
    private void choice(Gfx g, int x, int y, int w, boolean pub, int mx, int my) {
        boolean sel = this.publicRoom == pub, hover = !sel && inside(mx, my, x, y, w, CARD_H);
        box(g, x, y, w, CARD_H, sel ? C_SEL_BG : C_BOX, sel || hover ? C_BORDER_HOVER : C_BORDER);
        g.sprite(checkboxSprite(sel, hover), x + 5, y + (CARD_H - CHECK) / 2, CHECK, CHECK);
        String base = pub ? "instant-p2p.wizard.room.public" : "instant-p2p.wizard.room.invite";
        int tx = x + 5 + CHECK + 5;
        g.text(this.ellipsis(tr(base), x + w - 5 - tx), tx, y + 8, C_FG);
        g.text(this.ellipsis(tr(base + ".desc"), x + w - 5 - tx), tx, y + 20, C_MUTED);
        if (!sel) this.hit(x, y, x + w, y + CARD_H, () -> this.setPublic(pub));
    }

    private int drawTags(Gfx g, int x, int y, int mx, int my) {
        y = this.heading(g, x, y, "instant-p2p.wizard.tags.heading", "instant-p2p.wizard.tags.desc") + GAP;
        this.labelRow(g, x, y, COL_W, tr("instant-p2p.channel.tags.label"), tr("instant-p2p.channel.max_hint", P2PConfig.MAX_CHANNELS),
                this.effTags().size() + " / " + P2PConfig.MAX_CHANNELS, this.tags.size() >= P2PConfig.MAX_CHANNELS);
        y = this.chipBox(g, x, y + LINE_H + 3, mx, my, false);
        y = this.suggestions(g, x, y + 4, mx, my) + 4;
        y = this.lines(g, x, y, tr("instant-p2p.wizard.tags.hint", P2PConfig.MAX_CHANNEL_LENGTH), C_MUTED);
        if (!this.tagError.isEmpty()) y = this.lines(g, x, y, this.tagError, C_ERR);
        y += GAP - 4;
        // 규칙 — 누를 때마다 바뀌는 버튼(게임 모드와 같은 바닐라 CycleButton 동작). 값은 ChannelScreen 의 규칙 버튼과 같은 P2PConfig.channelAnd
        g.text(tr("instant-p2p.wizard.tags.rule"), x, y + 6, C_FG);
        String or = tr("instant-p2p.wizard.tags.rule.or"), and = tr("instant-p2p.wizard.tags.rule.and");
        int rw = Math.max(this.textW(or), this.textW(and)) + 16;
        this.button(g, x + COL_W - rw, y, rw, BTN_H, this.tagsAnd ? and : or, true, mx, my, () -> this.tagsAnd = !this.tagsAnd);
        y += BTN_H + 4;
        return this.lines(g, x, y, tr(this.tagsAnd ? "instant-p2p.channel.rule.desc.and" : "instant-p2p.channel.rule.desc.or"), C_MUTED);
    }

    // 추천 태그 — 작은 바닐라 버튼. 이미 넣은 건 빼고, 다 차면 비활성. 다 넣어서 보일 게 없으면 줄 자체를 없앤다(뒤에서 4 를 더한다).
    private int suggestions(Gfx g, int x, int y, int mx, int my) {
        boolean full = this.tags.size() >= P2PConfig.MAX_CHANNELS;
        int cx = x, cy = y;
        boolean any = false;
        for (String s : SUGGESTED_TAGS) {
            if (this.hasTag(s)) continue;
            String label = "+ " + s;
            int w = this.textW(label) + 10;
            if (cx + w > x + COL_W && cx > x) {
                cx = x;
                cy += SMALL_BTN_H + 3;
            }
            this.button(g, cx, cy, w, SMALL_BTN_H, label, !full, mx, my, () -> this.addTags(s));
            cx += w + 3;
            any = true;
        }
        return any ? cy + SMALL_BTN_H : y - 4;
    }

    private int drawStreamers(Gfx g, int x, int y, int mx, int my) {
        y = this.heading(g, x, y, "instant-p2p.wizard.streamers.heading", "instant-p2p.wizard.streamers.desc") + GAP;
        this.labelRow(g, x, y, COL_W, tr("instant-p2p.wizard.streamers.label"), tr("instant-p2p.wizard.optional"),
                this.streamers.size() + " / " + P2PConfig.MAX_STREAMER_CHANNELS, this.streamers.size() >= P2PConfig.MAX_STREAMER_CHANNELS);
        y = this.chipBox(g, x, y + LINE_H + 3, mx, my, true);
        this.dropAnchorX = x;
        this.dropAnchorY = y + 2;
        y = this.lines(g, x, y + 4, tr("instant-p2p.wizard.streamers.hint"), C_MUTED);
        if (!this.streamerError.isEmpty()) y = this.lines(g, x, y, this.streamerError, C_ERR);
        y += GAP - 4;
        // 안내 상자(왼쪽 하늘색 띠 — 스트리머 보호 경고와 같은 §b) — 문구는 꼴드가 나중에 다듬는다
        List<String> info = this.wrap(tr("instant-p2p.wizard.streamers.info"), COL_W - 12);
        int h = info.size() * LINE_H + 6;
        box(g, x, y, COL_W, h, C_BOX, C_DIVIDER);
        g.fill(x, y, x + 2, y + h, C_AQUA);
        int ty = y + 4;
        for (String line : info) {
            g.text(line, x + 7, ty, C_MUTED);
            ty += LINE_H;
        }
        return y + h;
    }

    // 칩 상자 — 칩을 줄바꿈하며 늘어놓고 마지막 칩 뒤(자리가 모자라면 다음 줄)에 입력란을 얹는다. 상자 아래 y 를 돌려준다.
    private int chipBox(Gfx g, int x, int y, int mx, int my, boolean st) {
        int count = st ? this.streamers.size() : this.tags.size();
        int left = x + 3, right = x + COL_W - 3;
        int[][] at = new int[count][];
        int cx = left, cy = y + 3;
        for (int i = 0; i < count; i++) {
            int w = this.chipWidth(st, i);
            if (cx + w > right && cx > left) {
                cx = left;
                cy += CHIP_H + 2;
            }
            at[i] = new int[]{cx, cy, w};
            cx += w + CHIP_GAP;
        }
        int fx = cx, fy = cy;
        if (count > 0 && right - cx < 60) {
            fx = left;
            fy = cy + CHIP_H + 2;
        }
        int h = fy + CHIP_H + 3 - y;
        boolean focused = st ? this.streamerField != null && this.streamerField.isFocused()
                : this.tagField != null && this.tagField.isFocused();
        g.sprite(focused ? "widget/text_field_highlighted" : "widget/text_field", x, y, COL_W, h);
        this.hitQuiet(x, y, x + COL_W, y + h, st ? this::focusStreamerField : () -> this.setFocused(this.tagField));
        for (int i = 0; i < count; i++) this.drawChip(g, at[i], st, i, mx, my);
        boolean view = this.inView(fy, CHIP_H);
        if (st) {
            if (this.streamerField != null) place(this.streamerField, fx + 2, fy + 3, right - fx - 2, view, true);
            this.streamerBoxRect = new int[]{x, y, x + COL_W, y + h};
        } else if (this.tagField != null) {
            place(this.tagField, fx + 2, fy + 3, right - fx - 2, view, true);
        }
        return y + h;
    }

    // 칩 폭 — drawChip 과 같은 배치: 왼쪽 4(+스트리머는 첫 글자 상자 12) + 글자 + 3 + "×" + 3.
    private int chipWidth(boolean st, int i) {
        int close = 3 + this.textW("×") + 3;
        if (st) {
            Streamer s = this.streamers.get(i);
            int w = 16 + this.textW(this.trimTo(s.name(), CHIP_TEXT_MAX)) + close;
            return s.id() == null ? w : w + this.textW(this.trimTo(" (" + s.id() + ")", CHIP_TEXT_MAX));
        }
        return 4 + this.textW(this.trimTo(this.tags.get(i), CHIP_TEXT_MAX)) + close;
    }

    // 칩 — ChannelScreen 의 태그 칩과 같은 색(303030 바탕·A0A0A0 테두리). × 를 가리키면 테두리가 희고 × 가 빨간다.
    private void drawChip(Gfx g, int[] r, boolean st, int i, int mx, int my) {
        int x = r[0], y = r[1], w = r[2];
        int cx = x + w - 3 - this.textW("×");
        boolean hover = inside(mx, my, cx - 3, y, x + w - (cx - 3), CHIP_H);
        box(g, x, y, w, CHIP_H, C_CHIP, hover ? C_BORDER_HOVER : C_BORDER);
        if (st) {
            Streamer s = this.streamers.get(i);
            this.avatar(g, x + 2, y + 2, 10, s.name(), s.id());
            String main = this.trimTo(s.name(), CHIP_TEXT_MAX);
            g.text(main, x + 16, y + 3, C_FG);
            if (s.id() != null) g.text(this.trimTo(" (" + s.id() + ")", CHIP_TEXT_MAX), x + 16 + this.textW(main), y + 3, C_AQUA);
        } else {
            g.text(this.trimTo(this.tags.get(i), CHIP_TEXT_MAX), x + 4, y + 3, C_FG);
        }
        g.text("×", cx, y + 3, hover ? C_ERR : C_MUTED);
        this.hit(cx - 3, y, x + w, y + CHIP_H, () -> this.removeChip(st, i));
    }

    // 채널 첫 글자 상자 — 시안의 썸네일 자리(실 API 가 썸네일을 주면 그때 그림으로 바꾼다).
    private void avatar(Gfx g, int x, int y, int size, String name, String id) {
        String key = id != null ? id : name;
        g.fill(x, y, x + size, y + size, AVATAR_COLORS[Math.floorMod(key.hashCode(), AVATAR_COLORS.length)]);
        if (name.isEmpty()) return;
        String letter = name.substring(0, name.offsetByCodePoints(0, 1));
        g.textFlat(letter, x + (size - this.textW(letter) + 1) / 2, y + (size - 8) / 2 + 1, 0xFFFFFFFF);
    }

    private int drawGame(Gfx g, int x, int y, int mx, int my) {
        y = this.heading(g, x, y, "instant-p2p.wizard.game.heading", null) + GAP;
        int half = (COL_W - 6) / 2, rx = x + half + 6;
        g.text(tr("instant-p2p.custom_room.game_mode"), x, y, C_FG);
        this.labelRow(g, rx, y, half, tr("instant-p2p.wizard.game.max_label"), MIN_PLAYERS + "~" + MAX_PLAYERS, null, false);
        y += LINE_H + 3;
        // 게임 모드 — 누를 때마다 다음 모드(바닐라 CycleButton 과 같은 동작)
        this.button(g, x, y, half, BTN_H, tr("instant-p2p.wizard.game.mode_value", modeName(this.mode)), true, mx, my,
                () -> this.mode = (this.mode + 1) % MODES.length);
        // 최대 인원 — [-] 입력란 [+]
        this.button(g, rx, y, 20, BTN_H, "-", true, mx, my, () -> this.stepMax(-1));
        this.button(g, rx + half - 20, y, 20, BTN_H, "+", true, mx, my, () -> this.stepMax(1));
        int fx = rx + 22, fw = half - 44;
        boolean focused = this.maxField != null && this.maxField.isFocused();
        this.fieldBox(g, fx, y, fw, FIELD_H, true, focused, !this.maxError.isEmpty(), () -> this.setFocused(this.maxField));
        if (this.maxField != null) place(this.maxField, fx + 4, y + 6, fw - 8, this.inView(y, FIELD_H), true);
        y += FIELD_H;
        if (!this.maxError.isEmpty()) y = this.lines(g, x, y + 3, this.maxError, C_ERR);
        y += GAP;
        g.text(tr("instant-p2p.custom_room.room_options"), x, y, C_FG);
        y += LINE_H + 3;
        this.hoverOption = -1;
        for (int i = 0; i < OPTIONS.length; i++) {
            this.checkbox(g, x + (i % 2) * (half + 6), y + (i / 2) * (CHECK + 3), half, i, mx, my);
        }
        y += 2 * CHECK + 3 + 5;
        // 설명 칸 — 가리킨 옵션의 설명(마크 툴팁 자리). 높이는 가장 긴 설명에 맞춰 고정해 아래가 들썩이지 않게 한다.
        int lineCount = 1;
        for (String[] o : OPTIONS) lineCount = Math.max(lineCount, this.wrap(tr(o[1]), COL_W - 8).size());
        int h = lineCount * LINE_H + 5;
        box(g, x, y, COL_W, h, C_BOX, C_DIVIDER);
        String desc = this.hoverOption >= 0 ? tr(OPTIONS[this.hoverOption][1]) : tr("instant-p2p.wizard.game.options_hint");
        this.lines(g, x + 4, y + 3, desc, C_MUTED, COL_W - 8);
        return y + h;
    }

    // 바닐라 체크박스 — 스프라이트·글자색(E0E0E0)·간격(상자 뒤 4)이 바닐라 Checkbox 와 같다.
    private void checkbox(Gfx g, int x, int y, int w, int i, int mx, int my) {
        boolean on = this.option(i), hover = inside(mx, my, x, y, w, CHECK);
        if (hover) this.hoverOption = i;
        g.sprite(checkboxSprite(on, hover), x, y, CHECK, CHECK);
        g.text(this.ellipsis(tr(OPTIONS[i][0]), w - CHECK - 4), x + CHECK + 4, y + (CHECK - 8) / 2 + 1, C_LABEL);
        this.hit(x, y, x + w, y + CHECK, () -> this.toggleOption(i));
    }

    private int drawConfirm(Gfx g, int x, int y, int mx, int my) {
        y = this.heading(g, x, y, "instant-p2p.wizard.confirm.heading", "instant-p2p.wizard.confirm.desc") + GAP;
        List<SumRow> sum = this.summary();
        int labelW = 0;
        for (SumRow r : sum) labelW = Math.max(labelW, this.textW(r.label()));
        String edit = tr("instant-p2p.wizard.confirm.edit");
        int ew = this.textW(edit) + 10; // 줄마다 작은 바닐라 버튼 [수정]
        int h = sum.size() * SUM_ROW_H + 1;
        box(g, x, y, COL_W, h, C_BOX, C_BORDER);
        for (int i = 0; i < sum.size(); i++) {
            SumRow r = sum.get(i);
            int ry = y + i * SUM_ROW_H;
            if (i > 0) g.fill(x + 1, ry, x + COL_W - 1, ry + 1, C_DIVIDER);
            g.text(r.label(), x + 5, ry + 4, C_MUTED);
            int vx = x + 12 + labelW, ex = x + COL_W - 2 - ew;
            g.text(this.ellipsis(r.value(), ex - 6 - vx), vx, ry + 4, C_FG);
            Step target = r.target();
            this.button(g, ex, ry + 1 + (SUM_ROW_H - 1 - SMALL_BTN_H) / 2, ew, SMALL_BTN_H, edit, true, mx, my, () -> this.go(target));
        }
        y += h + GAP;
        String label = tr("instant-p2p.wizard.confirm.consent");
        g.text(label, x, y, C_FG);
        // 줄 오른쪽 끝에 약관 전문을 여는 작은 버튼 — 모양은 위 [수정]과 같다
        String view = tr("instant-p2p.wizard.confirm.view_terms");
        int vw = this.textW(view) + 10;
        this.button(g, x + COL_W - 2 - vw, y - 3, vw, SMALL_BTN_H, view, true, mx, my, () -> TermsScreen.open(this, false));
        String state = " · " + tr(this.consentOk ? "instant-p2p.wizard.confirm.consent_ok" : "instant-p2p.wizard.confirm.consent_need");
        g.text(this.ellipsis(state, COL_W - 2 - vw - 6 - this.textW(label)), x + this.textW(label), y, this.consentOk ? C_OK : C_YELLOW);
        return y + LINE_H + 1;
    }

    // 스트리머 검색 목록 — 입력란 글자 위에 오도록 다른 레이어에 맨 나중에 그린다.
    private void drawOverlay(Gfx g, int mx, int my) {
        this.dropRect = null;
        if (this.step != Step.STREAMERS || !this.dropOpen) return;
        int x = this.dropAnchorX, y = this.dropAnchorY, w = COL_W;
        // 아래 막대(이전·다음)는 덮지 않는다 — 작은 창에서 입력란이 아래로 밀려 자리가 없으면 목록을 그리지 않는다(클릭도 안 가로챈다).
        int room = this.height - FOOT_H - 3 - y - 4 - ROW_HEAD_H;
        if (room < 0) return;
        boolean loading = this.pending != null || this.searchDueTick >= 0;
        int fit = room / ROW_H;
        int shown = loading ? 0 : Math.min(this.rows.size(), fit);
        int first = !loading && this.activeRow >= shown ? Math.min(this.activeRow - shown + 1, this.rows.size() - shown) : 0;
        int found = 0;
        for (Row r : this.rows) if (!r.direct()) found++;
        String head = loading ? tr("instant-p2p.wizard.streamers.searching")
                : this.searchFailed ? tr("instant-p2p.wizard.streamers.err.failed")
                : found == 0 ? tr("instant-p2p.wizard.streamers.none", this.pendingQuery)
                : tr("instant-p2p.wizard.streamers.results", found);
        int h = 2 + ROW_HEAD_H + shown * ROW_H + 2;
        g.raise();
        // 다른 팝업(ConfirmPopup·FilterPopup)과 같은 검정 바탕·A0A0A0 테두리, 고른 줄은 바닐라 명령어 제안처럼 노랑 글자
        box(g, x, y, w, h, C_BOX, C_BORDER);
        g.text(this.ellipsis(head, w - 8), x + 4, y + 3, this.searchFailed && !loading ? C_ERR : C_MUTED);
        this.hitQuiet(x, y, x + w, y + h, () -> { }); // 드롭다운 위 클릭이 아래 요소로 새지 않게
        // 마우스가 실제로 움직였을 때만 가리킨 줄로 옮긴다 — 커서를 목록 위에 둔 채 ↑↓ 로 고른 걸 매 프레임 덮어쓰지 않게
        boolean moved = mx != this.dropMouseX || my != this.dropMouseY;
        this.dropMouseX = mx;
        this.dropMouseY = my;
        for (int i = 0; i < shown; i++) {
            int idx = first + i;
            Row r = this.rows.get(idx);
            int ry = y + 2 + ROW_HEAD_H + i * ROW_H;
            boolean added = this.isAdded(r.name());
            if (moved && !added && inside(mx, my, x + 1, ry, w - 2, ROW_H)) this.activeRow = idx;
            boolean active = idx == this.activeRow;
            if (active) g.fill(x + 1, ry, x + w - 1, ry + ROW_H, C_ROW_SEL);
            int right = x + w - 5;
            if (added) {
                String a = tr("instant-p2p.wizard.streamers.added");
                right -= this.textW(a);
                g.text(a, right, ry + 5, C_OK);
                right -= 4;
            }
            if (r.direct()) {
                g.text(this.ellipsis(tr("instant-p2p.wizard.streamers.direct", r.name()), right - x - 9), x + 5, ry + 5,
                        added ? C_MUTED : active ? C_YELLOW : C_AQUA);
            } else {
                if (r.sameNameCount() > 1) {
                    String d = tr("instant-p2p.wizard.streamers.same_name", r.sameNameCount());
                    int bw = this.textW(d) + 4;
                    right -= bw;
                    box(g, right, ry + 3, bw, 12, C_BOX, C_DIVIDER);
                    g.text(d, right + 2, ry + 5, C_YELLOW);
                    right -= 4;
                }
                this.avatar(g, x + 5, ry + 3, 12, r.name(), r.id());
                int tx = x + 21;
                String name = this.trimTo(r.name(), Math.max(0, right - tx));
                g.text(name, tx, ry + 5, added ? C_MUTED : active ? C_YELLOW : C_FG);
                tx += this.textW(name);
                if (r.id() != null && tx < right) g.text(this.trimTo(" (" + r.id() + ")", right - tx), tx, ry + 5, C_MUTED);
            }
            if (!added) this.hit(x + 1, ry, x + w - 1, ry + ROW_H, () -> this.choose(idx));
        }
        g.lower();
        this.dropRect = new int[]{x, y, x + w, y + h};
    }

    // ---- 그리기 조각 ----

    private int heading(Gfx g, int x, int y, String key, String descKey) {
        g.text(tr(key), x, y, C_YELLOW);
        y += LINE_H + 1;
        return descKey == null ? y : this.lines(g, x, y, tr(descKey), C_MUTED);
    }

    // 항목 제목줄 — 이름(흰색) · 덧말(회색), 오른쪽 끝에 개수(가득 차면 노랑 — ChannelScreen 의 HINT_FULL_COLOR 와 같다).
    private void labelRow(Gfx g, int x, int y, int w, String label, String extra, String count, boolean full) {
        g.text(label, x, y, C_FG);
        if (extra != null) g.text(" · " + extra, x + this.textW(label), y, C_MUTED);
        if (count != null) g.text(count, x + w - this.textW(count), y, full ? C_YELLOW : C_MUTED);
    }

    // 입력란 상자 — 바닐라 입력란 스프라이트(초점이면 흰 테두리)를 그리고 바닐라 입력란(테두리 없음)을 그 안에 얹는다.
    // 잘못된 값이면 빨간 테두리(CustomRoomScreen 의 INVALID_COLOR 와 같은 §c). 상자를 눌러도 그 입력란으로 간다.
    private void fieldBox(Gfx g, int x, int y, int w, int h, boolean enabled, boolean focused, boolean invalid, Runnable onClick) {
        g.sprite(focused && enabled ? "widget/text_field_highlighted" : "widget/text_field", x, y, w, h);
        if (invalid) frame(g, x, y, w, h, C_ERR);
        if (enabled) this.hitQuiet(x, y, x + w, y + h, onClick);
    }

    // 바닐라 버튼 — 다른 화면(ConfirmPopup·FilterPopup)처럼 바닐라 스프라이트와 흰 글자, 비활성이면 button_disabled 와 회색 글자.
    private void button(Gfx g, int x, int y, int w, int h, String label, boolean active, int mx, int my, Runnable action) {
        boolean hover = active && inside(mx, my, x, y, w, h);
        g.sprite(!active ? "widget/button_disabled" : hover ? "widget/button_highlighted" : "widget/button", x, y, w, h);
        String shown = this.ellipsis(label, w - 6);
        g.text(shown, x + (w - this.textW(shown)) / 2, y + (h - 8) / 2, active ? C_FG : C_MUTED);
        if (active) this.hit(x, y, x + w, y + h, action);
    }

    private static String checkboxSprite(boolean checked, boolean hovered) {
        if (checked) return hovered ? "widget/checkbox_selected_highlighted" : "widget/checkbox_selected";
        return hovered ? "widget/checkbox_highlighted" : "widget/checkbox";
    }

    private int lines(Gfx g, int x, int y, String text, int color) {
        return this.lines(g, x, y, text, color, COL_W);
    }

    private int lines(Gfx g, int x, int y, String text, int color, int w) {
        for (String line : this.wrap(text, w)) {
            g.text(line, x, y, color);
            y += LINE_H;
        }
        return y;
    }

    private boolean inView(int y, int h) {
        return y >= HEAD_H && y + h <= this.height - FOOT_H;
    }

    private void hit(int x1, int y1, int x2, int y2, Runnable action) {
        this.addHit(x1, y1, x2, y2, true, action);
    }

    private void hitQuiet(int x1, int y1, int x2, int y2, Runnable action) {
        this.addHit(x1, y1, x2, y2, false, action);
    }

    // 본문 안의 자리는 보이는 부분(잘라 그린 영역)만 누를 수 있게 잘라 적는다.
    private void addHit(int x1, int y1, int x2, int y2, boolean sound, Runnable action) {
        int top = Math.max(y1, this.clipTop), bottom = Math.min(y2, this.clipBottom);
        if (top < bottom) this.hits.add(new Hit(x1, top, x2, bottom, sound, action));
    }

    // 띄어쓰기 단위로 줄을 나누고("\n" 은 강제 줄바꿈), 한 줄보다 긴 낱말은 글자 단위로 끊는다.
    private List<String> wrap(String text, int w) {
        List<String> out = new ArrayList<>();
        for (String para : text.split("\n", -1)) {
            StringBuilder line = new StringBuilder();
            for (String word : para.split(" ")) {
                String cand = line.length() == 0 ? word : line + " " + word;
                if (this.textW(cand) <= w) {
                    line.setLength(0);
                    line.append(cand);
                    continue;
                }
                if (line.length() > 0) out.add(line.toString());
                line.setLength(0);
                String rest = word;
                while (this.textW(rest) > w) {
                    String head = this.trimTo(rest, w);
                    if (head.isEmpty()) head = rest.substring(0, rest.offsetByCodePoints(0, 1));
                    out.add(head);
                    rest = rest.substring(head.length());
                }
                line.append(rest);
            }
            out.add(line.toString());
        }
        return out;
    }

    private String ellipsis(String s, int w) {
        if (this.textW(s) <= w) return s;
        return this.trimTo(s, w - this.textW("…")) + "…";
    }

    private static void box(Gfx g, int x, int y, int w, int h, int fill, int border) {
        g.fill(x, y, x + w, y + h, border);
        g.fill(x + 1, y + 1, x + w - 1, y + h - 1, fill);
    }

    private static void frame(Gfx g, int x, int y, int w, int h, int color) {
        g.fill(x, y, x + w, y + 1, color);
        g.fill(x, y + h - 1, x + w, y + h, color);
        g.fill(x, y + 1, x + 1, y + h - 1, color);
        g.fill(x + w - 1, y + 1, x + w, y + h - 1, color);
    }

    private static boolean inside(int mx, int my, int x, int y, int w, int h) {
        return mx >= x && mx < x + w && my >= y && my < y + h;
    }

    private static boolean inRect(int[] r, double x, double y) {
        return r != null && x >= r[0] && x < r[2] && y >= r[1] && y < r[3];
    }

    // ======================= 버전별 =======================

    //? if >=26.1 {
    /*private static String tr(String key, Object... args) {
        return Component.translatable(key, args).getString();
    }

    private static String modeName(int i) {
        return MODES[i].getShortDisplayName().getString();
    }

    private int textW(String s) {
        return this.font.width(s);
    }

    private String trimTo(String s, int w) {
        return this.font.plainSubstrByWidth(s, Math.max(0, w));
    }

    private String playerName() {
        var player = Objects.requireNonNull(this.minecraft).player;
        return player == null ? "" : player.getName().getString();
    }

    private void rebuild() {
        this.rebuildWidgets();
    }

    private void start(String roomTitle) {
        KfcudpClient.startCustomRoom(Objects.requireNonNull(this.minecraft), MODES[this.mode], this.maxPlayers,
                this.allowCheats, this.publicRoom, roomTitle);
    }

    // 입력란 — 테두리 없이 만들어 우리가 그린 상자 안에 얹는다. 화면 자식으로만 넣고(입력·초점) 그리기는 render 에서 직접 한다.
    private EditBox newField(int maxLength, String value, Consumer<String> onChange) {
        EditBox f = new EditBox(this.font, 0, 0, 10, 10, Component.empty());
        f.setBordered(false);
        f.setMaxLength(maxLength);
        f.setValue(value);
        f.setTextColor(C_LABEL); // 바닐라 입력란 기본색(E0E0E0·707070)
        f.setTextColorUneditable(C_DIM);
        f.setResponder(onChange);
        f.visible = false; // 첫 프레임이 자리를 잡기 전엔 숨긴다
        return this.addWidget(f);
    }

    private static void place(EditBox f, int x, int y, int w, boolean visible, boolean active) {
        f.setX(x);
        f.setY(y);
        f.setWidth(Math.max(1, w));
        f.visible = visible;
        f.active = active;
    }

    private static boolean over(EditBox f, double x, double y) {
        return f != null && f.visible && f.isMouseOver(x, y);
    }

    private static void setValueOf(EditBox f, String s) {
        if (f != null) f.setValue(s);
    }

    private static void setHintOf(EditBox f, String hint) {
        if (f != null) f.setHint(Component.literal(hint).withColor(C_HINT));
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor context, int mouseX, int mouseY, float deltaTicks) {
        super.extractRenderState(context, mouseX, mouseY, deltaTicks);
        Gfx g = new Gfx(context, this.font, Objects.requireNonNull(this.minecraft).level != null);
        this.drawAll(g, mouseX, mouseY);
        for (EditBox f : new EditBox[]{this.titleField, this.tagField, this.streamerField, this.maxField}) {
            if (f != null && f.visible) f.extractRenderState(context, mouseX, mouseY, deltaTicks);
        }
        this.drawOverlay(g, mouseX, mouseY);
    }

    @Override
    public void onClose() {
        this.closeWizard();
    }

    // 약관 화면(TermsScreen)도 같이 쓴다.
    static final class Gfx {
        private final GuiGraphicsExtractor ctx;
        private final Font font;
        private final boolean inWorld;

        Gfx(GuiGraphicsExtractor ctx, Font font, boolean inWorld) {
            this.ctx = ctx;
            this.font = font;
            this.inWorld = inWorld;
        }

        void fill(int x1, int y1, int x2, int y2, int color) {
            this.ctx.fill(x1, y1, x2, y2, color);
        }

        void text(String s, int x, int y, int color) {
            this.ctx.text(this.font, s, x, y, color);
        }

        void textFlat(String s, int x, int y, int color) {
            this.ctx.text(this.font, s, x, y, color, false);
        }

        void sprite(String id, int x, int y, int w, int h) {
            RoomListScreen.drawSprite(this.ctx, id, x, y, w, h);
        }

        // 바닐라 목록 화면(옵션·서버 목록)과 같은 본문 바탕 — 목록 배경 텍스처(스크롤을 따라 같이 움직임)와 위아래 구분선.
        // 월드 안이면 바닐라처럼 inworld_* 텍스처를 쓴다.
        void menuList(int x1, int y1, int x2, int y2, int scroll) {
            Screen.extractMenuBackgroundTexture(this.ctx, net.minecraft.resources.Identifier.withDefaultNamespace(this.inWorld
                    ? "textures/gui/inworld_menu_list_background.png" : "textures/gui/menu_list_background.png"),
                    x1, y1, 0f, scroll, x2 - x1, y2 - y1);
            this.ctx.blit(net.minecraft.client.renderer.RenderPipelines.GUI_TEXTURED,
                    this.inWorld ? Screen.INWORLD_HEADER_SEPARATOR : Screen.HEADER_SEPARATOR, x1, y1 - 2, 0f, 0f, x2 - x1, 2, 32, 2);
            this.ctx.blit(net.minecraft.client.renderer.RenderPipelines.GUI_TEXTURED,
                    this.inWorld ? Screen.INWORLD_FOOTER_SEPARATOR : Screen.FOOTER_SEPARATOR, x1, y2, 0f, 0f, x2 - x1, 2, 32, 2);
        }

        void scissor(int x1, int y1, int x2, int y2) {
            this.ctx.enableScissor(x1, y1, x2, y2);
        }

        void unscissor() {
            this.ctx.disableScissor();
        }

        // 위 레이어로 — 드롭다운이 입력란 글자보다 확실히 위에 오게(ConfirmPopup 과 같은 방식).
        void raise() {
            this.ctx.nextStratum();
        }

        void lower() {
        }
    }
    *///?} else {
    private static String tr(String key, Object... args) {
        return Text.translatable(key, args).getString();
    }

    private static String modeName(int i) {
        return MODES[i].getSimpleTranslatableName().getString();
    }

    private int textW(String s) {
        return this.textRenderer.getWidth(s);
    }

    private String trimTo(String s, int w) {
        return this.textRenderer.trimToWidth(s, Math.max(0, w));
    }

    private String playerName() {
        var player = Objects.requireNonNull(this.client).player;
        return player == null ? "" : player.getName().getString();
    }

    private void rebuild() {
        this.clearAndInit();
    }

    private void start(String roomTitle) {
        KfcudpClient.startCustomRoom(Objects.requireNonNull(this.client), MODES[this.mode], this.maxPlayers,
                this.allowCheats, this.publicRoom, roomTitle);
    }

    // 입력란 — 테두리 없이 만들어 우리가 그린 상자 안에 얹는다. 화면 자식으로만 넣고(입력·초점) 그리기는 render 에서 직접 한다.
    private TextFieldWidget newField(int maxLength, String value, Consumer<String> onChange) {
        TextFieldWidget f = new TextFieldWidget(this.textRenderer, 0, 0, 10, 10, Text.empty());
        f.setDrawsBackground(false);
        f.setMaxLength(maxLength);
        f.setText(value);
        f.setEditableColor(C_LABEL); // 바닐라 입력란 기본색(E0E0E0·707070)
        f.setUneditableColor(C_DIM);
        f.setChangedListener(onChange);
        f.visible = false; // 첫 프레임이 자리를 잡기 전엔 숨긴다
        return this.addSelectableChild(f);
    }

    private static void place(TextFieldWidget f, int x, int y, int w, boolean visible, boolean active) {
        f.setX(x);
        f.setY(y);
        f.setWidth(Math.max(1, w));
        f.visible = visible;
        f.active = active;
    }

    private static boolean over(TextFieldWidget f, double x, double y) {
        return f != null && f.visible && f.isMouseOver(x, y);
    }

    private static void setValueOf(TextFieldWidget f, String s) {
        if (f != null) f.setText(s);
    }

    private static void setHintOf(TextFieldWidget f, String hint) {
        if (f != null) f.setPlaceholder(Text.literal(hint).withColor(C_HINT));
    }

    @Override
    public void render(DrawContext context, int mouseX, int mouseY, float deltaTicks) {
        super.render(context, mouseX, mouseY, deltaTicks);
        Gfx g = new Gfx(context, this.textRenderer, Objects.requireNonNull(this.client).world != null);
        this.drawAll(g, mouseX, mouseY);
        for (TextFieldWidget f : new TextFieldWidget[]{this.titleField, this.tagField, this.streamerField, this.maxField}) {
            if (f != null && f.visible) f.render(context, mouseX, mouseY, deltaTicks);
        }
        this.drawOverlay(g, mouseX, mouseY);
    }

    @Override
    public void close() {
        this.closeWizard();
    }

    // 약관 화면(TermsScreen)도 같이 쓴다.
    static final class Gfx {
        private final DrawContext ctx;
        private final TextRenderer font;
        private final boolean inWorld;

        Gfx(DrawContext ctx, TextRenderer font, boolean inWorld) {
            this.ctx = ctx;
            this.font = font;
            this.inWorld = inWorld;
        }

        void fill(int x1, int y1, int x2, int y2, int color) {
            this.ctx.fill(x1, y1, x2, y2, color);
        }

        void text(String s, int x, int y, int color) {
            this.ctx.drawTextWithShadow(this.font, s, x, y, color);
        }

        void textFlat(String s, int x, int y, int color) {
            this.ctx.drawText(this.font, s, x, y, color, false);
        }

        void sprite(String id, int x, int y, int w, int h) {
            RoomListScreen.drawSprite(this.ctx, id, x, y, w, h);
        }

        // 바닐라 목록 화면(옵션·서버 목록)과 같은 본문 바탕 — 목록 배경 텍스처(스크롤을 따라 같이 움직임)와 위아래 구분선.
        // 월드 안이면 바닐라처럼 inworld_* 텍스처를 쓴다.
        void menuList(int x1, int y1, int x2, int y2, int scroll) {
            Screen.renderBackgroundTexture(this.ctx, net.minecraft.util.Identifier.ofVanilla(this.inWorld
                    ? "textures/gui/inworld_menu_list_background.png" : "textures/gui/menu_list_background.png"),
                    x1, y1, 0f, scroll, x2 - x1, y2 - y1);
            this.separator(this.inWorld ? Screen.INWORLD_HEADER_SEPARATOR_TEXTURE : Screen.HEADER_SEPARATOR_TEXTURE, x1, y1 - 2, x2 - x1);
            this.separator(this.inWorld ? Screen.INWORLD_FOOTER_SEPARATOR_TEXTURE : Screen.FOOTER_SEPARATOR_TEXTURE, x1, y2, x2 - x1);
        }

        // 32x2 구분선 텍스처를 가로로 이어 그린다(바닐라 목록과 같은 호출) — 그리는 API 가 1.21.2·1.21.6 에서 바뀌었다.
        private void separator(net.minecraft.util.Identifier id, int x, int y, int w) {
            //? if >=1.21.6 {
            /*this.ctx.drawTexture(net.minecraft.client.gl.RenderPipelines.GUI_TEXTURED, id, x, y, 0f, 0f, w, 2, 32, 2);
            *///?}
            //? if >=1.21.2 <1.21.6 {
            this.ctx.drawTexture(net.minecraft.client.render.RenderLayer::getGuiTextured, id, x, y, 0f, 0f, w, 2, 32, 2);
            //?}
            //? if <1.21.2 {
            /*com.mojang.blaze3d.systems.RenderSystem.enableBlend();
            this.ctx.drawTexture(id, x, y, 0f, 0f, w, 2, 32, 2);
            com.mojang.blaze3d.systems.RenderSystem.disableBlend();
            *///?}
        }

        void scissor(int x1, int y1, int x2, int y2) {
            this.ctx.enableScissor(x1, y1, x2, y2);
        }

        void unscissor() {
            this.ctx.disableScissor();
        }

        // 위 레이어로 — 드롭다운이 입력란 글자보다 확실히 위에 오게. 1.21.6~ createNewRootLayer, 그 전은 즉시 그리기라
        // 툴팁처럼 z 를 400 앞으로 민다(ConfirmPopup 과 같다).
        void raise() {
            //? if >=1.21.6 {
            /*this.ctx.createNewRootLayer();
            *///?} else {
            this.ctx.draw();
            this.ctx.getMatrices().push();
            this.ctx.getMatrices().translate(0f, 0f, 400f);
            //?}
        }

        void lower() {
            //? if <1.21.6 {
            this.ctx.getMatrices().pop();
            //?}
        }
    }
    //?}

    // 키·마우스 콜백 시그니처가 버전마다 달라 RoomListScreen/SafetyWarningScreen 과 같은 3분기 — 판정은 handleKey/handleClick 이 한다.
    //? if >=26.1 {
    /*@Override
    public boolean keyPressed(net.minecraft.client.input.KeyEvent input) {
        return this.handleKey(input.key()) || super.keyPressed(input);
    }

    @Override
    public boolean mouseClicked(net.minecraft.client.input.MouseButtonEvent click, boolean doubleClick) {
        if (click.button() == com.mojang.blaze3d.platform.InputConstants.MOUSE_BUTTON_LEFT && this.handleClick(click.x(), click.y())) return true;
        return super.mouseClicked(click, doubleClick);
    }
    *///?}
    //? if >=1.21.9 <26.1 {
    /*@Override
    public boolean keyPressed(net.minecraft.client.input.KeyInput input) {
        return this.handleKey(input.key()) || super.keyPressed(input);
    }

    @Override
    public boolean mouseClicked(net.minecraft.client.gui.Click click, boolean doubleClick) {
        if (click.button() == 0 && this.handleClick(click.x(), click.y())) return true;
        return super.mouseClicked(click, doubleClick);
    }
    *///?}
    //? if <1.21.9 {
    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        return this.handleKey(keyCode) || super.keyPressed(keyCode, scanCode, modifiers);
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (button == 0 && this.handleClick(mouseX, mouseY)) return true;
        return super.mouseClicked(mouseX, mouseY, button);
    }
    //?}
}
