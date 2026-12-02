package kfc.udp.client.gui.room;

import kfc.udp.client.gui.ConfirmPopup;
import kfc.udp.client.gui.OfficialDiscordButton;
import kfc.udp.client.gui.consent.TermsScreen;
import kfc.udp.client.gui.safety.SafetyWarningScreen;

import kfc.udp.client.KfcudpClient;
import kfc.udp.client.room.PublicRoomBrowser;
//? if >=26.1 {
/*import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Checkbox;
import net.minecraft.client.gui.components.CycleButton;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.StringWidget;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;
*///?} else {
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.client.gui.widget.CheckboxWidget;
import net.minecraft.client.gui.widget.CyclingButtonWidget;
import net.minecraft.client.gui.widget.TextFieldWidget;
import net.minecraft.client.gui.widget.TextWidget;
import net.minecraft.screen.ScreenTexts;
import net.minecraft.text.Text;
//?}
import org.jetbrains.annotations.Nullable;

import java.util.List;
import java.util.Locale;
import java.util.Objects;

/**
 * 공개 방 목록 — 카트라이더 공방 목록처럼, 내부적으로는 초대 코드를 주고받지만
 * 사용자한테는 "방 제목 + 방장 닉네임" 목록만 보여주고, 클릭으로 고른 방에 더블클릭(또는 Enter)으로 접속시킨다.
 * 데이터 출처는 {@link PublicRoomBrowser} 클래스 주석 참고.
 * <p>
 * 각 행은 실제 클릭 처리는 (숨겨진, alpha=0) 버튼 위젯에 맡기고 — 히트 테스트/호버
 * 판정을 새로 구현할 필요 없이 그대로 재사용 — 시각적으로는 화면 렌더 단계에서
 * 기존 마크 멀티플레이 서버 목록처럼 검은 배경 + 회색 테두리 + 흰색 방 제목 +
 * 회색 닉네임으로 직접 그린다({@link #renderRows} 참고).
 * <p>
 * 코드로 직접 접속하는 기능은 예전엔 별도 화면(JoinRoomScreen)이었지만, 굳이 화면을
 * 나눌 이유가 없어서 이 화면 하단에 그대로 붙였다 — 리스트에서 보이는 방을 골라 들어가도,
 * 코드를 직접 입력해도 결과(코드로 접속)는 같기 때문.
 * <p>
 * 배치(2026-11-13 개편, 꼴드 승인 시안 v2): 맨 위 [커스텀 방 | 서버 목록] 탭(2026-11-22 순서 바꿈), 그 아래 찾기 줄(검색 + [새로고침] + [필터]),
 * 가운데 방 칸(가로 최대 3칸, 세로 스크롤), 맨 아래 두 줄(초대코드 + [코드로 접속] / 차단 목록·스트리머 보호 설정·
 * 중계 통신 강제). 어떤 방을 볼지는 전부 필터 창(FilterPopup)에서 바꾼다.
 */
public class RoomListScreen extends Screen {

    /** 넓은 칸(초대코드 입력란, 찾기 줄은 검색창+[새로고침]) 폭 — 오른쪽 좁은 칸([필터]·[코드로 접속], CHANNEL_FIELD_W)과 4px를 띄우면 합이
     * 308(화면 가운데 ±154)이 된다. 바닐라 멀티플레이 화면 아래 버튼 줄과 같은 폭·같은 좌우 끝이다(뒤로 버튼 cx+80~cx+154). */
    private static final int WIDE_FIELD_W = 204;
    /** 찾기 줄의 [새로 고침] 아이콘 버튼(정사각형) 폭과 그만큼 줄인 검색창 폭 — 검색창·[새로 고침]을 4px 띄워 합이 WIDE_FIELD_W로 그대로다. */
    private static final int REFRESH_BUTTON_W = 20;
    /** [새로 고침] 아이콘 — 게임 글꼴(유니폰트)에서 ↻·⟳보다 굵게 나와 다른 아이콘 버튼(❌·♻·📶)과 무게가 맞는다. 이름은 툴팁으로 알린다. */
    private static final String REFRESH_ICON = "🔄";
    private static final int SEARCH_FIELD_W = WIDE_FIELD_W - REFRESH_BUTTON_W - 4;
    /** [새로고침]을 누른 뒤 다시 누를 수 있을 때까지 — 연타로 서버를 두드리지 않게. */
    private static final long REFRESH_COOLDOWN_MS = 3_000;
    /** 불러오는 중 점 애니메이션 — 옆 바닐라 탭의 LAN 검색 표시와 같은 모양·속도(300ms). 바닐라 도우미는 매핑마다 이름이 달라 직접 둔다. */
    private static final String[] LOADING_FRAMES = {"O o o", "o O o", "o o O", "o O o"};

    private static String loadingFrame() {
        return LOADING_FRAMES[(int) (System.currentTimeMillis() / 300L % LOADING_FRAMES.length)];
    }

    /** 탭 줄 바로 아래 찾기 줄 — 검색창(왼쪽)·[새로고침]·[필터](오른쪽). 맨 위는 바닐라 멀티플레이 화면과 같은
     * [커스텀 방 | 서버 목록] 탭 줄(MultiplayerTabs)이라 화면 제목은 따로 그리지 않는다(탭 이름이 제목).
     * 차단 목록 화면과 CustomRoomScreen은 탭이 없어 예전 높이(맨 위 10)를 그대로 쓴다. */
    static final int TOOLBAR_Y = MultiplayerTabs.BOTTOM + 6;
    static final int CHANNEL_FIELD_W = 100;
    static final int CHANNEL_FIELD_H = 20;

    /** 체크박스(중계 통신 강제)를 버튼과 같은 줄에서 세로 가운데에 오게 이만큼 내린다. */
    private static final int CHECKBOX_DY = 2;

    /** 아래 둘째 줄(내 설정 줄) — [차단 목록][스트리머 보호 설정]을 100에서 96으로 줄여 끝에 [규칙·약관] 아이콘 버튼(20×20) 자리를 냈고(약관 화면 시안 v1, 2026-11-15),
     * 2026-11-22 에 84로 더 줄여 그 왼쪽에 [디스코드 연동] 아이콘 버튼(같은 20×20) 자리를 냈다. 아이콘들을 윗줄로 올리고 [뒤로]를 넣으며(맨 아래 줄 오른쪽 끝) 다시 113 으로 넓혔다. */
    private static final int SETTINGS_BTN_W = 113, TERMS_BTN_W = 20;
    /** [규칙·약관] 버튼에 얹는 바닐라 책 아이템 그림(16×16). */
    private static final String BOOK_ICON = "textures/item/book.png";

    /** 방송 필터 값의 번역 키 접미사 — enum 이름을 그대로 안 쓰는 이유는 lang 키를 소문자·스네이크케이스 관례로
     * 맞추기 위함. 필터 창(FilterPopup)도 쓴다. */
    static String broadcastFilterKey(kfc.udp.client.util.P2PConfig.BroadcastFilter f) {
        return switch (f) {
            case ALL -> "all";
            case ALLOWED_ONLY -> "allowed_only";
            case DISALLOWED_ONLY -> "disallowed_only";
        };
    }

    /** 찾기 줄과 목록 사이 구분선 — 바닐라 멀티플레이 화면이 위·목록·아래를 가로줄로 나누는 것을 따른다
     * ({@link #renderRows}에서 실제로 그림). */
    static final int DIVIDER1_Y = TOOLBAR_Y + CHANNEL_FIELD_H + 6;
    static final int LIST_Y = DIVIDER1_Y + 6;
    /** 아래 구분선부터 화면 끝까지 — 초대코드 줄·아이콘 줄·내 설정 줄(버튼 세 줄, 4px 간격)과 위아래 여백. */
    private static final int BOTTOM_H = 82;
    static final int ROW_H        = 26;
    /** 방 칸 — 크기는 고정, 열은 2개로 고정, 칸 폭과 행 수는 화면(GUI 크기·해상도)에 맞춰 init()에서 정한다. 줄 우선으로
     * 채우고(1줄의 왼쪽→오른쪽, 그다음 2줄…) 휠 한 칸에 한 줄씩 아래로 넘긴다. */
    static final int CELL_GAP = 4;
    static final int CELL_W = 340;
    /** 가로 칸 수 — 해상도·GUI 크기와 상관없이 항상 2열(2026-12-02). 좁은 화면에서는 칸 폭이 줄고(최소 GUI 폭 320 에서 약 145), 넓은 화면에서는 CELL_W 를 넘지 않고
     * 남는 폭이 양옆 여백이 된다. 차단 목록 화면도 CELL_W 를 같이 쓴다. 방 목록의 실제 칸 폭은 {@link #cellW}. */
    private static final int COLS = 2;
    /** 목록과 그 오른쪽 세로 스크롤바 사이 간격. */
    private static final int VBAR_GAP = 4;
    /** 방 목록 좌우 최소 여백 — 세로 스크롤바 자리까지 넣고도 480 폭(1080p 기본 배율)에 3칸이 들어가게 LIST_MARGIN보다 좁다. */
    private static final int ROOM_LIST_MARGIN = 8;
    /** 목록 좌우 최소 여백(차단 목록 화면). */
    static final int LIST_MARGIN = 10;
    /** 방 칸 안쪽 여백 — 글자가 테두리에 붙어 답답해 보이지 않게(2026-11-21 좌우 5·위아래 6, 4줄을 넣으려고 위아래 5로 줄임). */
    private static final int CELL_PAD_X = 5, CELL_PAD_Y = 5;
    /** 둘째 줄(닉네임·버전·인원)의 세로 위치 — 첫째 줄(9px 글자) 바로 아래 2px. */
    private static final int LINE2_Y = CELL_PAD_Y + 11;
    private static final int CELL_H = LINE2_Y + 9 + CELL_PAD_Y;
    /** 방 칸과 칸 사이 세로 간격의 범위 — 남는 높이를 채우려고 이 안에서 늘어난다(layoutRows). 예전 최대 8px은 칸이
     * 떨어져 보여 1/3로 줄였다(2026-11-21). 차단 목록 화면은 ROW_H를 그대로 쓴다. */
    private static final int ROW_GAP_MIN = 1, ROW_GAP_MAX = 3;
    /** 방 칸 우측 끝의 차단 버튼(정사각형) — 접속용 히든 버튼(rowButtons)은 이 버튼과 여백만큼 폭을
     * 줄여서 클릭 영역이 안 겹친다. 그리기·클릭 판정은 renderRows/mouseClicked에서 직접 한다
     * (P2PBanManager 클래스 주석 참고 — 개인 차단(=밴) 기능). */
    static final int BLOCK_BTN = 15; // 홀수 — 테두리 안쪽(13px)이라 5px 글자가 양쪽 4px로 딱 맞는다
    /** 방 칸에서 차단 버튼과 오른쪽 테두리 사이 — 핑 막대와 차단 버튼 사이 간격과 같게(보이는 간격 3px). 세로는 칸 가운데다. */
    private static final int BLOCK_INSET = 4; // 테두리 1px + 3px — 차단 버튼 오른쪽 간격을 핑 막대 오른쪽 끝~차단 버튼 왼쪽 끝 간격(3px)과 같게 한다(제목 말고 나머지 요소가 그만큼 오른쪽으로 붙는다)
    static final int BLOCK_BTN_COLOR = 0xFF505050;
    static final int BLOCK_BTN_HOVER_COLOR = 0xFF707070;
    /** 버튼 안 아이콘(❌·♻·⚡·📶 등)의 세로 위치 — 가로는 이모지마다 실측 너비가 달라 glyphX로
     * 매번 다시 재는데, 세로는 전부 9px 높이 글자라 이 오프셋 하나로 공통 중앙 정렬이 된다:
     * (15-5)/2-2=3 (그림자는 어두워 눈에 안 잡히므로 밝은 5×5 글자 기준으로 잡은 값). */
    static final int BLOCK_X_DY = (BLOCK_BTN - 5) / 2 - 2;
    /** 차단 버튼 바로 왼쪽의 핑 막대 — 바닐라 서버 목록 스프라이트 크기 그대로. 세로는 칸 가운데가
     * 아니라 첫째 줄(제목) 높이에 맞춰 위쪽에 둔다(PING_Y) — 둘째 줄 오른쪽 끝의 인원 표기와 세로로
     * 두 줄처럼 보이게, 인원의 오른쪽 끝도 이 핑 막대의 오른쪽 끝(bx-3)에 맞춘다. */
    private static final int PING_W = 10;
    private static final int PING_H = 8;
    /** 핑 막대를 칸 위쪽(제목 줄 높이)에 붙이는 오프셋 — <b>그리는 쪽과 호버 판정이 같은 값을
     * 써야 한다</b>. 예전엔 그리기는 +4, 판정은 세로 중앙(+8)이라 툴팁이 뜨는 영역이 4px 아래로
     * 밀려 실제 막대와 안 맞았다. */
    private static final int PING_Y = CELL_PAD_Y + 1;
    /** 둘째 줄 오른쪽 끝 인원(N/M)과 그 왼쪽 방송 표시·닉네임 사이 간격 — 공백 한 칸(바닐라 폰트에서 4px).
     * "닉네임 · 버전"은 그 앞까지만 잘린다. */
    private static final int COUNT_GAP = 4;
    /** 방송 허용 표시(작은 TV, drawBroadcastIcon) 크기와 색 — 칸 둘째 줄 인원 바로 왼쪽. */
    private static final int BADGE_W = 9, BADGE_H = 8, BADGE_COLOR = 0xFF55FFFF;
    /** 개발 환경 전용 — 모든 방에 Maker 표식을 그려 배치를 눈으로 본다(-Dkfcudp.dev.maker=true). 배포 jar 에서는 켜지지 않는다. */
    private static final boolean DEV_MAKER = net.fabricmc.loader.api.FabricLoader.getInstance().isDevelopmentEnvironment() && Boolean.getBoolean("kfcudp.dev.maker");
    /** 첫째 줄 오른쪽 닉네임의 최대 폭과 그 앞 간격 — 닉네임이 길면 줄인다. */
    private static final int NICK_ZONE_MAX = 96, NICK_GAP = 4;
    /** 방 제목 글자 수 상한 — 공지 payload가 커지지 않게. 서버는 100자까지 받는다(lobbyguard cleanText). */
    public static final int MAX_TITLE_LENGTH = 32;
    static final int DIVIDER_COLOR = 0xFF555555;
    /** 두 구분선 사이(방 목록 섹션) 배경을 살짝 어둡게 — 기존 마크 멀티플레이/LAN
     * 화면의 서버 목록 섹션처럼 가운데가 위아래보다 더 짙어 보이게 한다. 각 행은
     * 자기 배경(ROW_BG_COLOR, 완전 불투명)을 그 위에 덮어 그리므로 이 배경은 행과
     * 행 사이·리스트 여백에서만 보인다. */
    static final int MIDDLE_SECTION_BG = 0x40000000;

    /** 아래 두 줄(초대코드 줄·내 설정 줄)은 리스트 길이와 무관하게 화면 하단에 고정
     * — {@link #init()}에서 {@code this.height} 기준으로 계산해 인스턴스 필드에 채운다.
     * divider2Y도 여기 종속시켜서(리스트 쪽 고정값이 아니라) 작은 화면에서 리스트/구분선이
     * 하단 섹션을 침범하지 않게 한다. */
    private int codeRowY, iconRowY, bottomRowY, divider2Y;
    /** 아래 줄 [규칙·약관] 아이콘 버튼의 자리 — render 가 그 위에 책 그림을 그린다. */
    private int termsBtnX, termsBtnY;
    /** [디스코드 연동] 아이콘 버튼 x — y 는 termsBtnY 와 같다(공식 인증 체크 그림은 render 가 얹는다). */
    private int discordBtnX;

    static final int ROW_BG_COLOR          = 0xFF000000;
    static final int ROW_BORDER_COLOR      = 0xFFA0A0A0;
    static final int ROW_BORDER_HOVER_COLOR = 0xFFFFFFFF;
    /** 고른 칸 배경 — 테두리는 마우스를 올린 칸과 같은 흰색. */
    static final int ROW_SELECTED_BG_COLOR = 0xFF1D1D1D;

    //? if >=26.1 {
    /*private static final Component TITLE_TEXT      = Component.translatable("instant-p2p.room_list.title");
    private static final Component EMPTY_TEXT      = Component.translatable("instant-p2p.room_list.empty");
    private static final Component NO_MATCH_TEXT   = Component.translatable("instant-p2p.room_list.no_match");
    private static final Component PUBLIC_OFF_TEXT = Component.translatable("instant-p2p.room_list.public_off");
    private static final Component CODE_LABEL_TEXT = Component.translatable("instant-p2p.join_room.code_label");
    private static final Component JOIN_BY_CODE_TEXT = Component.translatable("instant-p2p.join_room.join_by_code");
    private static final Component FORCE_RELAY_TEXT = Component.translatable("instant-p2p.force_relay");
    private static final Component FORCE_RELAY_TOOLTIP_TEXT = Component.translatable("instant-p2p.force_relay_tooltip");
    private static final Component SEARCH_LABEL_TEXT = Component.translatable("instant-p2p.room_list.search_label");
    private static final Component BLOCKED_LIST_TEXT = Component.translatable("instant-p2p.room_list.blocked_list");
    private static final Component CHZZK_LINK_TEXT = Component.translatable("instant-p2p.room_list.chzzk_link");
    private static final Component BLOCK_TOOLTIP_TEXT = Component.translatable("instant-p2p.room_list.block_tooltip");
    private static final Component RESET_FILTERS_TEXT = Component.translatable("instant-p2p.room_list.reset_filters");
    private static final Component REFRESH_TEXT = Component.translatable("instant-p2p.room_list.refresh");
    private static final Component REMOVED_TEXT = Component.translatable("instant-p2p.room_list.removed");
    private static final Component OTHER_VERSION_TOOLTIP_TEXT = Component.translatable("instant-p2p.room_list.other_version_tooltip");
    private static final Component LOADING_TEXT = Component.translatable("instant-p2p.room_list.loading");
    private static final Component LOAD_FAILED_TEXT = Component.translatable("instant-p2p.room_list.load_failed");
    private static final Component TERMS_TOOLTIP_TEXT = Component.translatable("instant-p2p.terms.tooltip");
    private static final Component DISCORD_LINK_TOOLTIP_TEXT = Component.translatable("instant-p2p.room_list.discord_link");
    private static final Component MAKER_TOOLTIP_TEXT = Component.translatable("instant-p2p.room_list.maker_tip");
    private static final Component DISCORD_ONLY_TOOLTIP_TEXT = Component.translatable("instant-p2p.room_list.discord_only_tip");
    *///?} else {
    private static final Text TITLE_TEXT      = Text.translatable("instant-p2p.room_list.title");
    private static final Text EMPTY_TEXT      = Text.translatable("instant-p2p.room_list.empty");
    private static final Text NO_MATCH_TEXT   = Text.translatable("instant-p2p.room_list.no_match");
    private static final Text PUBLIC_OFF_TEXT = Text.translatable("instant-p2p.room_list.public_off");
    private static final Text CODE_LABEL_TEXT = Text.translatable("instant-p2p.join_room.code_label");
    private static final Text JOIN_BY_CODE_TEXT = Text.translatable("instant-p2p.join_room.join_by_code");
    private static final Text FORCE_RELAY_TEXT = Text.translatable("instant-p2p.force_relay");
    private static final Text FORCE_RELAY_TOOLTIP_TEXT = Text.translatable("instant-p2p.force_relay_tooltip");
    private static final Text SEARCH_LABEL_TEXT = Text.translatable("instant-p2p.room_list.search_label");
    private static final Text BLOCKED_LIST_TEXT = Text.translatable("instant-p2p.room_list.blocked_list");
    private static final Text CHZZK_LINK_TEXT = Text.translatable("instant-p2p.room_list.chzzk_link");
    private static final Text BLOCK_TOOLTIP_TEXT = Text.translatable("instant-p2p.room_list.block_tooltip");
    private static final Text RESET_FILTERS_TEXT = Text.translatable("instant-p2p.room_list.reset_filters");
    private static final Text REFRESH_TEXT = Text.translatable("instant-p2p.room_list.refresh");
    private static final Text REMOVED_TEXT = Text.translatable("instant-p2p.room_list.removed");
    private static final Text OTHER_VERSION_TOOLTIP_TEXT = Text.translatable("instant-p2p.room_list.other_version_tooltip");
    private static final Text LOADING_TEXT = Text.translatable("instant-p2p.room_list.loading");
    private static final Text LOAD_FAILED_TEXT = Text.translatable("instant-p2p.room_list.load_failed");
    private static final Text TERMS_TOOLTIP_TEXT = Text.translatable("instant-p2p.terms.tooltip");
    private static final Text DISCORD_LINK_TOOLTIP_TEXT = Text.translatable("instant-p2p.room_list.discord_link");
    private static final Text MAKER_TOOLTIP_TEXT = Text.translatable("instant-p2p.room_list.maker_tip");
    private static final Text DISCORD_ONLY_TOOLTIP_TEXT = Text.translatable("instant-p2p.room_list.discord_only_tip");
    //?}

    private final Screen parent;
    private final PublicRoomBrowser browser = new PublicRoomBrowser();
    /** 차단 확인 팝업 — 떠 있는 동안 입력은 전부 팝업이 받는다(ConfirmPopup 클래스 주석). */
    private final ConfirmPopup popup = new ConfirmPopup();
    /** [필터] 창 — 떠 있는 동안 입력은 전부 이 창이 받는다(FilterPopup 클래스 주석). */
    private final FilterPopup filterPopup = new FilterPopup();
    /** 맨 위에 보이는 줄 번호 — 휠 한 칸에 1씩 바뀐다. */
    private int scrollRow = 0;
    /** 열마다의 행 수 — 화면 높이(GUI 크기·해상도)에 따라 init()에서 정한다. */
    private int rows = 1;
    /** 이 화면의 방 칸 폭 — layoutCols 가 화면 폭과 열 수로 정한다. */
    private int cellW = CELL_W;
    /** 칸(slot)별로 지금 보이는 방과 좌상단 좌표. slot = 화면상 줄 * COLS + 칸. */
    private PublicRoomBrowser.RoomEntry[] rowRoom = new PublicRoomBrowser.RoomEntry[0];
    /** 칸별로 "삭제됨"(방장이 닫았거나 끊긴 방)인지 — 회색 표시·선택 막기용. 정리 버튼·스크롤 전까지 자리에 남는다. */
    private boolean[] rowRemoved = new boolean[0];
    private int[] rowX = new int[0];
    private int[] rowY = new int[0];
    private String searchQuery = "";
    /** 검색어까지 반영된 현재 목록 — 화면에 보이는 칸, 스크롤 범위, Enter로 들어갈 고른 방 찾기에 쓴다. */
    private List<PublicRoomBrowser.RoomEntry> filteredRooms = List.of();
    /** 고른 방의 초대 코드 — 클릭으로 고르고 더블클릭·Enter로 들어간다(onRowClicked). 칸이 밀려도 코드로 따라간다. */
    @Nullable private String selectedCode;
    /** 마지막으로 칸을 누른 시각 — 같은 칸을 DOUBLE_CLICK_MS 안에 다시 누르면 더블클릭이다. */
    private long lastRowClickMs;
    private static final long DOUBLE_CLICK_MS = 250;
    /** [새로고침]을 다시 누를 수 있는 시각(REFRESH_COOLDOWN_MS). */
    private long refreshReadyAt;
    /** 입장 직전 확인(PublicRoomBrowser.checkListed)이 도는 중인 방 코드와 그 결과 — 결과는 HTTP 스레드에서 오므로 tick에서 읽는다(finishJoinCheck). */
    @Nullable private String checkingCode;
    @Nullable private java.util.concurrent.CompletableFuture<Boolean> checking;

    //? if >=26.1 {
    /*private final java.util.List<Button> rowButtons = new java.util.ArrayList<>();
    @Nullable private StringWidget emptyLabel;
    @Nullable private StringWidget loadingDots;
    @Nullable private EditBox searchField;
    @Nullable private EditBox codeField;
    @Nullable private Button joinButton;
    @Nullable private Button filterButton;
    @Nullable private Button refreshButton;
    @Nullable private Button resetFiltersButton;
    *///?} else {
    private final java.util.List<ButtonWidget> rowButtons = new java.util.ArrayList<>();
    @Nullable private TextWidget emptyLabel;
    @Nullable private TextWidget loadingDots;
    @Nullable private TextFieldWidget searchField;
    @Nullable private TextFieldWidget codeField;
    @Nullable private ButtonWidget joinButton;
    @Nullable private ButtonWidget filterButton;
    @Nullable private ButtonWidget refreshButton;
    @Nullable private ButtonWidget resetFiltersButton;
    //?}

    /** init 이 업데이트 배너 자리를 넣었는지 — 버전 확인 답이 달라지면 tick 이 위젯을 다시 짠다. */
    private boolean updateBannerShown;

    public RoomListScreen(Screen parent) {
        super(TITLE_TEXT);
        this.parent = parent;
        // 방송 표시 툴팁이 허용 스트리머의 인증 여부를 서명된 방송인 목록과 대조한다 — 화면을 열 때 한 번 받아 온다.
        kfc.udp.client.room.Roles.refreshAsync();
        // "디스코드 인증자만" 방을 누를 때 기다리지 않고 판단하도록 내 연동 상태를 미리 받아 둔다(DiscordLink.cached).
        kfc.udp.client.streamer.DiscordLink.refreshAsync();
        // 구버전이면 목록 맨 위에 업데이트 배너 — 초대 코드를 넣는 화면이라 접속 전에 반드시 지나간다. 답은 tick 이 본다.
        kfc.udp.client.signaling.ModVersionCheck.checkAsync(() -> { });
    }

    /** 방 칸이 시작하는 높이 — 업데이트 배너는 아래 아이콘 줄에 있어 목록 높이를 빼앗지 않는다. */
    private int listY() {
        return LIST_Y;
    }

    // 칸 줄 간격 — 고정이면 GUI 배율·해상도에 따라 목록 아래에 줄 하나 미만의 빈 공간이 버려진다. 줄 간격을 살짝 좁혀(최소 ROW_MIN) 줄을 하나 더 넣거나 늘려서(최대 ROW_MAX)
    // 남은 높이를 균등하게 채우고, 그래도 남으면 위아래로 나눠 목록을 가운데에 둔다.
    private static final int ROW_MIN = CELL_H + ROW_GAP_MIN, ROW_MAX = CELL_H + ROW_GAP_MAX;
    private int rowStep = ROW_MAX, listTop = LIST_Y;

    private void layoutRows() {
        int avail = this.divider2Y - 2 - this.listY();
        this.rows = Math.max(1, avail / ROW_MIN);
        this.rowStep = Math.max(ROW_MIN, Math.min(ROW_MAX, avail / this.rows));
        this.listTop = this.listY() + Math.max(0, (avail - this.rows * this.rowStep) / 2);
    }

    //? if >=26.1 {
    /*@Override
    protected void init() {
        KfcudpClient.onRoomListShown();
        int cx = this.width / 2;
        // 아래는 세 줄 — 초대코드 줄, 중계 통신 강제·아이콘 줄, 맨 아래 줄(차단 목록·스트리머 보호 설정과 바닐라 멀티플레이 화면과 같은 자리의 [뒤로]).
        this.bottomRowY = this.height - 28; // 바닐라 멀티플레이 화면의 맨 아래 줄(편집·삭제·새로 고침·뒤로)과 같은 높이
        this.iconRowY = this.bottomRowY - 24;
        this.codeRowY = this.bottomRowY - 48;
        this.divider2Y = this.height - BOTTOM_H;

        // 맨 위 탭 줄 — 이 화면이 '커스텀 방' 탭이고, '서버 목록'은 부모(바닐라 멀티플레이 화면)로 돌아간다. ESC 는 메인 메뉴로 간다(onClose).
        for (Button tab : MultiplayerTabs.buttons(this.width, this::backToServerList, () -> { })) this.addRenderableWidget(tab);

        // 찾기 줄 — 검색창(왼쪽)·[새로고침]·[필터](오른쪽). [새로고침]은 목록을 처음부터 새로 받는다(onRefresh).
        // 어떤 방을 볼지(태그·채널, 방송 필터, 다른 버전 숨기기)는 전부 필터 창
        // (FilterPopup) 한 곳에서 바꾸고, 버튼에는 켜 둔 조건 수가 붙는다. 창 크기가 바뀌어 init이 다시 불려도 검색어는 남긴다.
        this.searchField = new EditBox(this.font, cx - 154, TOOLBAR_Y, SEARCH_FIELD_W, 20, SEARCH_LABEL_TEXT);
        this.searchField.setMaxLength(32);
        this.searchField.setHint(Component.translatable("instant-p2p.room_list.search_placeholder").withStyle(ChatFormatting.DARK_GRAY));
        this.searchField.setValue(this.searchQuery);
        this.searchField.setResponder(text -> {
            this.searchQuery = text;
            this.scrollRow = 0;
            this.refreshRooms();
        });
        this.addRenderableWidget(this.searchField);
        this.refreshButton = Button.builder(Component.literal(REFRESH_ICON), b -> this.onRefresh())
                .bounds(cx - 154 + SEARCH_FIELD_W + 4, TOOLBAR_Y, REFRESH_BUTTON_W, CHANNEL_FIELD_H)
                .tooltip(Tooltip.create(REFRESH_TEXT)).build();
        this.refreshButton.active = System.currentTimeMillis() >= this.refreshReadyAt;
        this.addRenderableWidget(this.refreshButton);
        this.filterButton = Button.builder(this.filterLabel(), b -> this.openFilterPopup())
                .bounds((cx + 154) - CHANNEL_FIELD_W, TOOLBAR_Y, CHANNEL_FIELD_W, CHANNEL_FIELD_H).build();
        this.addRenderableWidget(this.filterButton);

        // 칸 폭 = 두 칸이 나눠 쓴다(layoutCols). 행 수 = 위 구분선(LIST_Y는
        // 그 6px 아래)부터 아래 구분선 2px 위까지 칸이 겹치지 않고 들어가는 만큼.
        this.layoutCols();
        this.layoutRows();
        int slots = COLS * this.rows;
        this.rowRoom = new PublicRoomBrowser.RoomEntry[slots];
        this.rowRemoved = new boolean[slots];
        this.rowX = new int[slots];
        this.rowY = new int[slots];
        this.rowButtons.clear();
        for (int i = 0; i < slots; i++) {
            int slot = i;
            Button btn = Button.builder(Component.empty(), b -> this.onRowClicked(slot))
                    .bounds(0, LIST_Y, this.cellW - BLOCK_INSET - BLOCK_BTN - 3, CELL_H) // 위치는 refreshRooms가 칸마다 잡는다
                    .build();
            btn.visible = false;
            btn.setAlpha(0.0F); // 실제 렌더는 renderRows()가 서버 목록 스타일로 직접 그린다
            this.addRenderableWidget(btn);
            this.rowButtons.add(btn);
        }

        // 빈 목록 안내 — 문구는 refreshRooms가 고른다(공개 방 닫힘 / 조건에 맞는 방 없음 / 방 없음). 검색어·방송 필터·
        // 다른 버전 숨기기 때문에 비었으면 그 셋을 한 번에 푸는 [조건 초기화]도 띄운다(태그·채널은 건드리지 않는다).
        this.emptyLabel = new StringWidget(EMPTY_TEXT, this.font);
        this.emptyLabel.setX(cx - this.emptyLabel.getWidth() / 2);
        this.emptyLabel.setY(this.listY() + 8);
        this.addRenderableWidget(this.emptyLabel);
        // 불러오는 중일 때 안내 아래 줄의 점 애니메이션(바닐라 LAN 검색 표시와 같은 자리) — 보일지·모양은 refreshRooms가 정한다.
        this.loadingDots = new StringWidget(Component.literal(loadingFrame()), this.font);
        this.loadingDots.setY(this.listY() + 20);
        this.loadingDots.visible = false;
        this.addRenderableWidget(this.loadingDots);
        this.resetFiltersButton = Button.builder(RESET_FILTERS_TEXT, b -> this.resetFilters())
                .bounds(cx - 50, this.listY() + 24, 100, 20).build();
        this.resetFiltersButton.visible = false;
        this.addRenderableWidget(this.resetFiltersButton);

        // 초대코드 줄 — 입력란(왼쪽)과 [코드로 접속](오른쪽, 입력이 있을 때만 눌린다).
        this.codeField = new EditBox(this.font, cx - 154, this.codeRowY, WIDE_FIELD_W, 20, CODE_LABEL_TEXT);
        this.codeField.setMaxLength(20);
        this.codeField.setHint(Component.translatable("instant-p2p.join_room.code_placeholder").withStyle(ChatFormatting.DARK_GRAY));
        this.codeField.setResponder(text -> this.joinButton.active = !text.trim().isEmpty());
        this.addRenderableWidget(this.codeField);
        this.joinButton = Button.builder(JOIN_BY_CODE_TEXT, btn -> this.onJoinByCode())
                .bounds((cx + 154) - CHANNEL_FIELD_W, this.codeRowY, CHANNEL_FIELD_W, 20)
                .build();
        this.joinButton.active = false;
        this.addRenderableWidget(this.joinButton);

        // 내 설정 줄 — 차단 목록 · 스트리머 보호 설정(치지직 연동), 오른쪽 끝에 [뒤로]. 중계 통신 강제와 아이콘 버튼은 바로 윗줄이다.
        this.addRenderableWidget(
                Button.builder(BLOCKED_LIST_TEXT, b ->
                        Objects.requireNonNull(this.minecraft).setScreenAndShow(new BlockedPlayersScreen(this)))
                        .bounds(cx - 154, this.bottomRowY, SETTINGS_BTN_W, 20)
                        .build()
        );
        this.addRenderableWidget(
                Button.builder(CHZZK_LINK_TEXT, b ->
                        Objects.requireNonNull(this.minecraft).setScreenAndShow(new ChzzkLinkScreen(this)))
                        .bounds(cx - 154 + SETTINGS_BTN_W + 4, this.bottomRowY, SETTINGS_BTN_W, 20)
                        .build()
        );
        // Checkbox.Builder.build()의 tooltip()은 라벨이 한 줄을 넘칠 때만(overflowsRowLimit) 실제로
        // setTooltip을 불러준다(바이트코드로 확인) — 우리 라벨은 한 줄이라 빌더로는 절대 안 뜬다.
        // build() 뒤에 Checkbox.setTooltip을 직접 불러야 라벨 길이와 무관하게 항상 붙는다.
        var forceRelayCheckbox = Checkbox.builder(FORCE_RELAY_TEXT, this.font)
                .pos(cx - 154, this.iconRowY + CHECKBOX_DY)
                .selected(kfc.udp.client.util.P2PConfig.isRelayOnly())
                .onValueChange((cb, value) -> kfc.udp.client.util.P2PConfig.setRelayOnly(value))
                .build();
        forceRelayCheckbox.setTooltip(net.minecraft.client.gui.components.Tooltip.create(FORCE_RELAY_TOOLTIP_TEXT));
        this.addRenderableWidget(forceRelayCheckbox);
        // [규칙·약관] — 아래 줄 오른쪽 끝의 아이콘 버튼(책 그림은 render 가 얹는다). 누르면 약관 화면.
        this.termsBtnX = (cx + 154) - TERMS_BTN_W;
        this.termsBtnY = this.iconRowY;
        this.addRenderableWidget(Button.builder(Component.empty(), b -> TermsScreen.open(this, false))
                .bounds(this.termsBtnX, this.termsBtnY, TERMS_BTN_W, 20)
                .tooltip(Tooltip.create(TERMS_TOOLTIP_TEXT)).build());
        // [디스코드 연동] — [규칙·약관] 바로 왼쪽 아이콘 버튼. 누르면 연동 화면(DiscordLinkScreen).
        this.discordBtnX = this.termsBtnX - 4 - TERMS_BTN_W;
        this.addRenderableWidget(Button.builder(Component.empty(), b ->
                        Objects.requireNonNull(this.minecraft).setScreenAndShow(new DiscordLinkScreen(this)))
                .bounds(this.discordBtnX, this.termsBtnY, TERMS_BTN_W, 20)
                .tooltip(Tooltip.create(DISCORD_LINK_TOOLTIP_TEXT)).build());

        // 구버전이면 아이콘 줄의 [중계 통신 강제]와 아이콘 버튼 사이 빈 자리에 업데이트 배너 — 목록 높이를 빼앗지 않는다. 서명된 자동 업데이트가
        // 있으면 눌러서 릴리스 노트·[업데이트] 화면을 열고, 받아 두었으면 "다시 시작하면 적용" 글자만. 그게 없고 서버가 받을 주소(url)를
        // 주면 눌러서 바닐라 링크 확인 창을 열고, 없으면 글자만 띄운다. 추가 안내(notice)는 툴팁으로. 글자는 그 자리에 들어가게 짧다.
        this.updateBannerShown = kfc.udp.client.signaling.ModVersionCheck.isOutdated();
        if (this.updateBannerShown) {
            String url = kfc.udp.client.signaling.ModVersionCheck.downloadUrl();
            kfc.udp.client.update.UpdateManifest update = kfc.udp.client.signaling.ModVersionCheck.update();
            int bx = cx - 154 + forceRelayCheckbox.getWidth() + 6, bw = Math.max(40, this.discordBtnX - 6 - bx); // 체크박스 글자 바로 오른쪽부터 [디스코드] 아이콘 왼쪽까지
            boolean ready = kfc.udp.client.update.ModUpdater.phase() == kfc.udp.client.update.ModUpdater.Phase.READY;
            Component label = ready ? Component.translatable("instant-p2p.room_list.update_chip_ready", kfc.udp.client.update.ModUpdater.readyVersion())
                    : update != null ? Component.translatable("instant-p2p.room_list.update_chip_install", update.version())
                    : Component.translatable(url.isEmpty() ? "instant-p2p.room_list.update_chip" : "instant-p2p.room_list.update_chip_link",
                    kfc.udp.client.signaling.ModVersionCheck.latestVersion());
            net.minecraft.client.gui.components.AbstractWidget banner;
            if (ready || (update == null && url.isEmpty())) {
                StringWidget text = new StringWidget(label, this.font);
                text.setX(bx + (bw - text.getWidth()) / 2);
                text.setY(this.iconRowY + 6);
                banner = text;
            } else if (update != null) {
                banner = Button.builder(label, b -> kfc.udp.client.gui.update.ReleaseNotesScreen.openOffer(this, update))
                        .bounds(bx, this.iconRowY, bw, 20).build();
            } else {
                banner = Button.builder(label, b -> net.minecraft.client.gui.screens.ConfirmLinkScreen.confirmLinkNow(this, java.net.URI.create(url)))
                        .bounds(bx, this.iconRowY, bw, 20).build();
            }
            String notice = kfc.udp.client.signaling.ModVersionCheck.notice();
            if (!notice.isBlank()) banner.setTooltip(Tooltip.create(Component.literal(notice)));
            this.addRenderableWidget(banner);
        }

        // [뒤로] — 바닐라 멀티플레이 화면의 [뒤로]와 같은 자리(맨 아래 줄 오른쪽 끝, 74폭)이고 같은 일(메인 메뉴로)을 한다. ESC 와 같다.
        this.addRenderableWidget(Button.builder(net.minecraft.network.chat.CommonComponents.GUI_BACK, b -> this.onClose())
                .bounds(cx + 80, this.bottomRowY, 74, 20).build());
        this.setInitialFocus(this.codeField);
        this.browser.start();
        this.refreshRooms();
    }
    *///?} else {
    @Override
    protected void init() {
        KfcudpClient.onRoomListShown();
        int cx = this.width / 2;
        // 아래 두 줄·찾기 줄·칸 배치는 26.1 분기 주석 참고.
        this.bottomRowY = this.height - 28; // 바닐라 멀티플레이 화면의 맨 아래 줄(편집·삭제·새로 고침·뒤로)과 같은 높이
        this.iconRowY = this.bottomRowY - 24;
        this.codeRowY = this.bottomRowY - 48;
        this.divider2Y = this.height - BOTTOM_H;

        for (ButtonWidget tab : MultiplayerTabs.buttons(this.width, this::backToServerList, () -> { })) this.addDrawableChild(tab);

        this.searchField = new TextFieldWidget(this.textRenderer, cx - 154, TOOLBAR_Y, SEARCH_FIELD_W, 20, SEARCH_LABEL_TEXT);
        this.searchField.setMaxLength(32);
        this.searchField.setPlaceholder(Text.translatable("instant-p2p.room_list.search_placeholder").formatted(net.minecraft.util.Formatting.DARK_GRAY));
        this.searchField.setText(this.searchQuery);
        this.searchField.setChangedListener(text -> {
            this.searchQuery = text;
            this.scrollRow = 0;
            this.refreshRooms();
        });
        this.addDrawableChild(this.searchField);
        this.refreshButton = ButtonWidget.builder(Text.literal(REFRESH_ICON), b -> this.onRefresh())
                .dimensions(cx - 154 + SEARCH_FIELD_W + 4, TOOLBAR_Y, REFRESH_BUTTON_W, CHANNEL_FIELD_H)
                .tooltip(net.minecraft.client.gui.tooltip.Tooltip.of(REFRESH_TEXT)).build();
        this.refreshButton.active = System.currentTimeMillis() >= this.refreshReadyAt;
        this.addDrawableChild(this.refreshButton);
        this.filterButton = ButtonWidget.builder(this.filterLabel(), b -> this.openFilterPopup())
                .dimensions((cx + 154) - CHANNEL_FIELD_W, TOOLBAR_Y, CHANNEL_FIELD_W, CHANNEL_FIELD_H).build();
        this.addDrawableChild(this.filterButton);

        this.layoutCols();
        this.layoutRows();
        int slots = COLS * this.rows;
        this.rowRoom = new PublicRoomBrowser.RoomEntry[slots];
        this.rowRemoved = new boolean[slots];
        this.rowX = new int[slots];
        this.rowY = new int[slots];
        this.rowButtons.clear();
        for (int i = 0; i < slots; i++) {
            int slot = i;
            ButtonWidget btn = ButtonWidget.builder(Text.empty(), b -> this.onRowClicked(slot))
                    .dimensions(0, LIST_Y, this.cellW - BLOCK_INSET - BLOCK_BTN - 3, CELL_H) // 위치는 refreshRooms가 칸마다 잡는다
                    .build();
            btn.visible = false;
            btn.setAlpha(0.0F); // 실제 렌더는 renderRows()가 서버 목록 스타일로 직접 그린다
            this.addDrawableChild(btn);
            this.rowButtons.add(btn);
        }

        this.emptyLabel = new TextWidget(EMPTY_TEXT, this.textRenderer);
        this.emptyLabel.setX(cx - this.emptyLabel.getWidth() / 2);
        this.emptyLabel.setY(this.listY() + 8);
        this.addDrawableChild(this.emptyLabel);
        this.loadingDots = new TextWidget(Text.literal(loadingFrame()), this.textRenderer);
        this.loadingDots.setY(this.listY() + 20);
        this.loadingDots.visible = false;
        this.addDrawableChild(this.loadingDots);
        this.resetFiltersButton = ButtonWidget.builder(RESET_FILTERS_TEXT, b -> this.resetFilters())
                .dimensions(cx - 50, this.listY() + 24, 100, 20).build();
        this.resetFiltersButton.visible = false;
        this.addDrawableChild(this.resetFiltersButton);

        this.codeField = new TextFieldWidget(this.textRenderer, cx - 154, this.codeRowY, WIDE_FIELD_W, 20, CODE_LABEL_TEXT);
        this.codeField.setMaxLength(20);
        this.codeField.setPlaceholder(Text.translatable("instant-p2p.join_room.code_placeholder").formatted(net.minecraft.util.Formatting.DARK_GRAY));
        this.codeField.setChangedListener(text -> this.joinButton.active = !text.trim().isEmpty());
        this.addDrawableChild(this.codeField);
        this.joinButton = ButtonWidget.builder(JOIN_BY_CODE_TEXT, btn -> this.onJoinByCode())
                .dimensions((cx + 154) - CHANNEL_FIELD_W, this.codeRowY, CHANNEL_FIELD_W, 20)
                .build();
        this.joinButton.active = false;
        this.addDrawableChild(this.joinButton);

        this.addDrawableChild(
                ButtonWidget.builder(BLOCKED_LIST_TEXT, b ->
                        Objects.requireNonNull(this.client).setScreen(new BlockedPlayersScreen(this)))
                        .dimensions(cx - 154, this.bottomRowY, SETTINGS_BTN_W, 20)
                        .build()
        );
        this.addDrawableChild(
                ButtonWidget.builder(CHZZK_LINK_TEXT, b ->
                        Objects.requireNonNull(this.client).setScreen(new ChzzkLinkScreen(this)))
                        .dimensions(cx - 154 + SETTINGS_BTN_W + 4, this.bottomRowY, SETTINGS_BTN_W, 20)
                        .build()
        );
        var forceRelayCheckbox = CheckboxWidget.builder(FORCE_RELAY_TEXT, this.textRenderer)
                .pos(cx - 154, this.iconRowY + CHECKBOX_DY)
                .checked(kfc.udp.client.util.P2PConfig.isRelayOnly())
                .tooltip(net.minecraft.client.gui.tooltip.Tooltip.of(FORCE_RELAY_TOOLTIP_TEXT))
                .callback((cb, value) -> kfc.udp.client.util.P2PConfig.setRelayOnly(value))
                .build();
        this.addDrawableChild(forceRelayCheckbox);
        // [규칙·약관] — 아래 줄 오른쪽 끝의 아이콘 버튼(책 그림은 render 가 얹는다). 누르면 약관 화면.
        this.termsBtnX = (cx + 154) - TERMS_BTN_W;
        this.termsBtnY = this.iconRowY;
        this.addDrawableChild(ButtonWidget.builder(Text.empty(), b -> TermsScreen.open(this, false))
                .dimensions(this.termsBtnX, this.termsBtnY, TERMS_BTN_W, 20)
                .tooltip(net.minecraft.client.gui.tooltip.Tooltip.of(TERMS_TOOLTIP_TEXT)).build());
        // [디스코드 연동] — [규칙·약관] 바로 왼쪽 아이콘 버튼. 누르면 연동 화면(DiscordLinkScreen).
        this.discordBtnX = this.termsBtnX - 4 - TERMS_BTN_W;
        this.addDrawableChild(ButtonWidget.builder(Text.empty(), b ->
                        Objects.requireNonNull(this.client).setScreen(new DiscordLinkScreen(this)))
                .dimensions(this.discordBtnX, this.termsBtnY, TERMS_BTN_W, 20)
                .tooltip(net.minecraft.client.gui.tooltip.Tooltip.of(DISCORD_LINK_TOOLTIP_TEXT)).build());

        // 업데이트 배너 — 26.1 분기 주석 참고.
        this.updateBannerShown = kfc.udp.client.signaling.ModVersionCheck.isOutdated();
        if (this.updateBannerShown) {
            String url = kfc.udp.client.signaling.ModVersionCheck.downloadUrl();
            kfc.udp.client.update.UpdateManifest update = kfc.udp.client.signaling.ModVersionCheck.update();
            int bx = cx - 154 + forceRelayCheckbox.getWidth() + 6, bw = Math.max(40, this.discordBtnX - 6 - bx); // 체크박스 글자 바로 오른쪽부터 [디스코드] 아이콘 왼쪽까지
            boolean ready = kfc.udp.client.update.ModUpdater.phase() == kfc.udp.client.update.ModUpdater.Phase.READY;
            Text label = ready ? Text.translatable("instant-p2p.room_list.update_chip_ready", kfc.udp.client.update.ModUpdater.readyVersion())
                    : update != null ? Text.translatable("instant-p2p.room_list.update_chip_install", update.version())
                    : Text.translatable(url.isEmpty() ? "instant-p2p.room_list.update_chip" : "instant-p2p.room_list.update_chip_link",
                    kfc.udp.client.signaling.ModVersionCheck.latestVersion());
            net.minecraft.client.gui.widget.ClickableWidget banner;
            if (ready || (update == null && url.isEmpty())) {
                TextWidget text = new TextWidget(label, this.textRenderer);
                text.setX(bx + (bw - text.getWidth()) / 2);
                text.setY(this.iconRowY + 6);
                banner = text;
            } else if (update != null) {
                banner = ButtonWidget.builder(label, b -> kfc.udp.client.gui.update.ReleaseNotesScreen.openOffer(this, update))
                        .dimensions(bx, this.iconRowY, bw, 20).build();
            } else {
                banner = ButtonWidget.builder(label, b -> net.minecraft.client.gui.screen.ConfirmLinkScreen.open(this, java.net.URI.create(url)))
                        .dimensions(bx, this.iconRowY, bw, 20).build();
            }
            String notice = kfc.udp.client.signaling.ModVersionCheck.notice();
            if (!notice.isBlank()) banner.setTooltip(net.minecraft.client.gui.tooltip.Tooltip.of(Text.literal(notice)));
            this.addDrawableChild(banner);
        }

        // [뒤로] — 바닐라 멀티플레이 화면의 [뒤로]와 같은 자리(맨 아래 줄 오른쪽 끝, 74폭)이고 같은 일(메인 메뉴로)을 한다. ESC 와 같다.
        this.addDrawableChild(ButtonWidget.builder(net.minecraft.screen.ScreenTexts.BACK, b -> this.close())
                .dimensions(cx + 80, this.bottomRowY, 74, 20).build());
        this.setInitialFocus(this.codeField);
        this.browser.start();
        this.refreshRooms();
    }
    //?}

    @Override
    public void tick() {
        super.tick();
        // 버전 확인 답이 화면을 연 뒤에 오면(또는 바뀌면) 배너를 넣거나 빼려고 위젯을 다시 짠다.
        if (kfc.udp.client.signaling.ModVersionCheck.isOutdated() != this.updateBannerShown) {
            //? if >=26.1 {
            /*this.rebuildWidgets();
            *///?} else {
            this.clearAndInit();
            //?}
        }
        this.refreshRooms();
        if (this.refreshButton != null) this.refreshButton.active = System.currentTimeMillis() >= this.refreshReadyAt;
        this.finishJoinCheck();
    }

    //? if >=26.1 {
    /*private String myUuid() {
        return this.minecraft != null && this.minecraft.getUser() != null
                ? this.minecraft.getUser().getProfileId().toString() : null;
    }
    *///?} else {
    private String myUuid() {
        if (this.client == null) return null;
        java.util.UUID id = this.client.getSession().getUuidOrNull();
        return id != null ? id.toString() : null;
    }
    //?}

    // 필터 결과 캐시 — 입력(방 목록 참조·채널·검색어·밴 목록 버전)이 그대로면 매 tick(초당
    // 20번) 전체 목록을 다시 거르지 않는다. 방 목록은 바뀔 때만 새 리스트로 교체되므로
    // 참조 비교로 충분하다.
    private List<PublicRoomBrowser.RoomEntry> filterSource;
    private String filterChannel;
    private String filterQuery;
    private int filterBanVersion = -1;

    /** {@link PublicRoomBrowser}가 들고 있는 현재 방 목록에 채널·버전·차단·검색어를
     * 적용해 행들을 다시 채운다. 필터를 여기(매 tick)에서 거는 이유는
     * PublicRoomBrowser 클래스 주석 참고 — 입력란에서 채널을 바로 바꿔도 다음
     * tick에 곧장 반영된다. 버전은 사용자가 못 건드리는 자동 필터(P2PConfig.MC_VERSION
     * 클래스 주석 참고) — 애초에 접속이 안 되는 상대는 안 보여준다. 차단은 양방향
     * (내가 차단한 방장의 방 / 나를 차단한 방장의 방)이라 두 줄로 나눠서 건다
     * (P2PBanManager 클래스 주석 참고). */
    // 방 목록 갱신 — 항상 서버 목록을 그대로 따라간다(새 방은 바로 들어온다). 사라진 방은 바로 빼지 않는다 — 인원이
    // 바뀔 때 방장이 재공지하느라 잠깐(보통 1초 안) 끊겼다 다시 붙으므로 FLICKER_GRACE_MS 동안은 원래대로 두고, 그 뒤로도
    // 없으면 "삭제됨"으로 표시만 하고 자리에 남긴다. 마우스가 목록 밖에 있거나 목록을 스크롤할 때 뺀다(cleanupRemoved) —
    // 고르려던 방이 멋대로 자리를 옮기지 않게. 정렬은 연 시각 순(오래된 방이 앞)이라 새 방은 뒤에 붙는다.
    // 단 질문이 바뀐 뒤의 첫 답(새 기준 — 검색어·필터·새로고침·화면 복귀)은 통째로 갈아 끼운다. 그 답에 없는 방은 닫힌 게 아니라
    // 범위(처음 30개) 밖으로 밀렸을 수 있어서 "삭제됨"을 붙이면 안 된다(PublicRoomBrowser 클래스 주석).
    private static final long FLICKER_GRACE_MS = 1_500;

    /**
     * 새 방을 붙잡아 두는 시간 — <b>무더기로 쏟아질 때만</b> 적용한다.
     * <p>
     * 처음에는 새 방을 전부 이 시간만큼 지연시켰는데, 정상 사용자 전원이 대가를 치렀다(방을 열어도
     * 자기 방이 몇 초 안 보이고, 바로 부른 친구도 못 찾는다는 피드백). 트롤의 특징은 "한꺼번에
     * 많이"이지 "새로 생긴 것" 자체가 아니므로, 버스트일 때만 보류한다.
     * 되돌리려면 {@code -Dkfcudp.roomlist.holdms=0}.
     */
    private static final long NEW_ROOM_HOLD_MS =
            Long.getLong("kfcudp.roomlist.holdms", 4_000);
    /** 이 시간 안에 새 코드가 {@link #BURST_THRESHOLD}개 넘게 들어오면 버스트로 본다. */
    private static final long BURST_WINDOW_MS = 10_000;
    /** 정상적으로 방이 이만큼 동시에 새로 열리는 일은 거의 없다. 넘으면 보류를 켠다. */
    private static final int BURST_THRESHOLD = 5;
    /** 마지막으로 목록에 반영한 서버 답과 그 방들(코드 → 정보). */
    private PublicRoomBrowser.Snapshot liveSnap;
    private java.util.Map<String, PublicRoomBrowser.RoomEntry> liveByCode = java.util.Map.of();
    /** 지금 보여주는 방(살아 있는 방 + 삭제됨 표시 방) — 코드 → 마지막으로 받은 정보. */
    private final java.util.Map<String, PublicRoomBrowser.RoomEntry> shown = new java.util.HashMap<>();
    /** 버스트라 잠시 붙잡아 둔 방 — shown에는 없다. 목록이 그대로여도 NEW_ROOM_HOLD_MS가 지나면 올린다(holdUntil). */
    private final java.util.Set<String> held = new java.util.HashSet<>();
    /** held 중 가장 먼저 풀리는 시각, 없으면 0. */
    private long holdUntil;
    private final java.util.Map<String, Long> missingSince = new java.util.HashMap<>();
    /** 코드별 첫 관측 시각 — 버스트일 때 NEW_ROOM_HOLD_MS 를 넘긴 방만 목록에 올린다. */
    private final java.util.Map<String, Long> firstSeen = new java.util.HashMap<>();
    /** 최근 새 코드가 들어온 시각들 — 버스트 판정용(BURST_WINDOW_MS 안의 개수만 센다). */
    private final java.util.ArrayDeque<Long> newCodeTimes = new java.util.ArrayDeque<>();
    private List<PublicRoomBrowser.RoomEntry> displayList = List.of();

    /** 보여줄 목록 — 구성이 바뀔 때만 새 리스트를 만들어서, 참조가 같으면 내용도 같다(필터 캐시가 이걸 믿는다). */
    private List<PublicRoomBrowser.RoomEntry> displayRooms() {
        PublicRoomBrowser.Snapshot snap = this.browser.snapshot();
        // 질문이 바뀌어 새 답을 기다리는 중이면 옛 질문의 답으로 고치지 않고 지금 목록을 그대로 둔다.
        if (snap.baseline() != this.browser.baseline()) return this.displayList;
        long now = System.currentTimeMillis();
        if (snap == this.liveSnap) {
            // 같은 답이어도 붙잡아 둔 방은 시간이 되면 올린다 — 예전엔 목록이 바뀔 때만 다시 계산해서, 조용한 서버에서는 끝내 안 떴다.
            if (this.holdUntil == 0 || now < this.holdUntil) return this.displayList;
            this.releaseHeld(now);
            this.rebuildDisplayList();
            return this.displayList;
        }
        PublicRoomBrowser.Snapshot prev = this.liveSnap;
        this.liveSnap = snap;
        java.util.Map<String, PublicRoomBrowser.RoomEntry> byCode = new java.util.HashMap<>();
        for (PublicRoomBrowser.RoomEntry r : snap.rooms()) byCode.put(r.code(), r);
        this.liveByCode = byCode;

        if (prev == null || prev.baseline() != snap.baseline()) {
            // 새 기준의 첫 답 — 그대로 갈아 끼운다. 빠진 방은 범위 밖일 수 있어 "삭제됨"을 붙이지 않고, 새로 보이는 방도 새로 열린 게
            // 아니라 원래 있던 방이라 붙잡지 않는다(화면을 열 때 30개가 한꺼번에 들어와도 버스트가 아니다).
            this.shown.clear();
            this.shown.putAll(byCode);
            this.missingSince.clear();
            this.held.clear();
            this.holdUntil = 0;
            this.firstSeen.keySet().retainAll(byCode.keySet());
            for (String code : byCode.keySet()) this.firstSeen.putIfAbsent(code, now);
            this.rebuildDisplayList();
            return this.displayList;
        }

        // 같은 질문의 새 답. 끝까지 스크롤해 범위가 늘었으면 새로 보이는 방은 원래 있던 방이라 버스트로 세지 않는다.
        boolean extended = snap.limit() > prev.limit();
        // 새로 본 코드를 기록하고, 최근 창 안에 몰려 들어왔는지 본다.
        for (String code : byCode.keySet()) {
            if (this.firstSeen.putIfAbsent(code, now) == null && !extended) this.newCodeTimes.addLast(now);
        }
        while (!this.newCodeTimes.isEmpty() && now - this.newCodeTimes.peekFirst() > BURST_WINDOW_MS) {
            this.newCodeTimes.removeFirst();
        }
        boolean burst = !extended && NEW_ROOM_HOLD_MS > 0 && this.newCodeTimes.size() > BURST_THRESHOLD;

        // 버스트가 아니면 즉시 올린다 — 평소 UX 는 예전과 완전히 같다.
        // 버스트면 갓 들어온 코드만 잠시 붙잡는다. 단 내가 연 방과 이미 화면에 있는 방은 건드리지 않는다.
        String myCode = kfc.udp.client.KfcudpClient.activeRoomCode();
        this.held.retainAll(byCode.keySet()); // 붙잡아 둔 사이 닫힌 방은 잊는다
        for (var e : byCode.entrySet()) {
            boolean hold = burst
                    && !e.getKey().equals(myCode)
                    && !this.shown.containsKey(e.getKey())
                    && now - this.firstSeen.get(e.getKey()) < NEW_ROOM_HOLD_MS;
            if (hold) {
                this.held.add(e.getKey());
            } else {
                this.held.remove(e.getKey());
                this.shown.put(e.getKey(), e.getValue());
            }
        }
        this.holdUntil = this.nextRelease();
        for (var e : this.shown.entrySet()) {
            PublicRoomBrowser.RoomEntry latest = byCode.get(e.getKey());
            if (latest != null) {
                e.setValue(latest);
                this.missingSince.remove(e.getKey());
            } else {
                this.missingSince.putIfAbsent(e.getKey(), now);
            }
        }
        this.rebuildDisplayList();
        return this.displayList;
    }

    /** 보류 시간이 지난 방을 올린다(같은 답 안에서). */
    private void releaseHeld(long now) {
        for (var it = this.held.iterator(); it.hasNext(); ) {
            String code = it.next();
            if (now - this.firstSeen.get(code) < NEW_ROOM_HOLD_MS) continue;
            it.remove();
            this.shown.put(code, this.liveByCode.get(code));
        }
        this.holdUntil = this.nextRelease();
    }

    private long nextRelease() {
        long next = 0;
        for (String code : this.held) {
            long at = this.firstSeen.get(code) + NEW_ROOM_HOLD_MS;
            if (next == 0 || at < next) next = at;
        }
        return next;
    }

    private void rebuildDisplayList() {
        this.displayList = this.shown.values().stream()
                .sorted(java.util.Comparator.comparingLong(PublicRoomBrowser.RoomEntry::openedAtMs)
                        .thenComparing(PublicRoomBrowser.RoomEntry::code))
                .toList();
    }

    /** 잠깐 끊긴 게 아니라 정말 사라진 방인지 — FLICKER_GRACE_MS가 지난 뒤부터 "삭제됨"이다. */
    private boolean isRemoved(String code) {
        Long since = this.missingSince.get(code);
        return since != null && System.currentTimeMillis() - since >= FLICKER_GRACE_MS;
    }

    /** 채널 설정 화면에서 적용을 눌렀을 때 — 새 채널들로 처음부터 다시 받고 보이던 목록은 비운다. */
    void onChannelsChanged() {
        this.browser.restart();
        this.shown.clear();
        this.missingSince.clear();
        this.firstSeen.clear();
        this.newCodeTimes.clear();
        this.held.clear();
        this.holdUntil = 0;
        this.liveSnap = null;
        this.liveByCode = java.util.Map.of();
        this.displayList = List.of();
        this.scrollRow = 0;
        this.selectedCode = null;
    }

    /** "삭제됨" 방을 목록에서 뺀다 — 마우스가 목록 밖에 있을 때(trackListHover)와 스크롤할 때. */
    private void cleanupRemoved() {
        boolean changed = false;
        var it = this.missingSince.entrySet().iterator();
        while (it.hasNext()) {
            var e = it.next();
            if (!this.isRemoved(e.getKey())) continue;
            this.shown.remove(e.getKey());
            this.firstSeen.remove(e.getKey()); // 다시 뜨면 보류를 처음부터 다시 받는다
            it.remove();
            changed = true;
        }
        if (changed) this.rebuildDisplayList();
    }

    /** 서버 질문에 실리는 설정(방송 필터·버전 숨기기)의 마지막 값 — 바뀌면 서버에 곧바로 다시 묻는다. */
    private String browserFilterKey;

    private void refreshRooms() {
        // 검색어·질문이 바뀌는 설정은 서버가 가려 준다(방 목록은 서버 색인에서 처음 30개, 그 뒤 70개씩 온다) — PublicRoomBrowser 클래스 주석.
        this.browser.setSearch(this.searchQuery);
        String filterKey = kfc.udp.client.util.P2PConfig.isHideOtherVersions() + "#" + kfc.udp.client.util.P2PConfig.getBroadcastFilter();
        if (!filterKey.equals(this.browserFilterKey)) {
            boolean first = this.browserFilterKey == null;
            this.browserFilterKey = filterKey;
            if (!first) this.browser.refreshNow();
        }
        List<PublicRoomBrowser.RoomEntry> all = this.displayRooms();
        // 채널 목록·버전 숨기기·방송 필터까지 캐시 키에 넣는다 — 안 넣으면 그 값만 바뀌었을 땐
        // all/searchQuery/banVersion이 그대로라 재계산을 건너뛰어서, 체크박스를 눌러도 화면을
        // 나갔다 들어와야(다른 값이 바뀌어 캐시가 깨져야) 반영되는 것처럼 보인다 — 방송 필터가
        // 실제로 이 버그였다.
        String channel = kfc.udp.client.util.P2PConfig.getChannelKey()
                + (kfc.udp.client.util.P2PConfig.isHideOtherVersions() ? "#v" : "")
                + "#b" + kfc.udp.client.util.P2PConfig.getBroadcastFilter();
        int banVersion = kfc.udp.client.moderation.P2PBanManager.banListVersion();
        if (all != this.filterSource || !channel.equals(this.filterChannel)
                || !this.searchQuery.equals(this.filterQuery) || banVersion != this.filterBanVersion) {
            String myUuid = this.myUuid();
            String q = this.searchQuery.trim().toLowerCase(Locale.ROOT);
            List<String> mine = kfc.udp.client.util.P2PConfig.getChannels();
            boolean mineAnd = kfc.udp.client.util.P2PConfig.isChannelAnd();
            boolean seesAll = kfc.udp.client.util.P2PConfig.seesAllRooms(); // 기본 채널뿐 = 태그 없음 → 모든 태그의 방
            List<String> myStreamer = kfc.udp.client.util.P2PConfig.getStreamerChannels();
            boolean hideOtherVersions = kfc.udp.client.util.P2PConfig.isHideOtherVersions();
            kfc.udp.client.util.P2PConfig.BroadcastFilter broadcastFilter = kfc.udp.client.util.P2PConfig.getBroadcastFilter();
            this.filteredRooms = all.stream()
                    .filter(r -> seesAll || kfc.udp.client.util.P2PConfig.roomVisible(
                            r.channel(), r.channelAnd(), mine, mineAnd, myStreamer))
                    .filter(r -> !hideOtherVersions || r.sameVersion())
                    .filter(r -> switch (broadcastFilter) {
                        case ALL -> true;
                        case ALLOWED_ONLY -> kfc.udp.client.util.P2PConfig.isBroadcastTagged(r.channel());
                        case DISALLOWED_ONLY -> !kfc.udp.client.util.P2PConfig.isBroadcastTagged(r.channel());
                    })
                    .filter(r -> !kfc.udp.client.moderation.P2PBanManager.isPlayerBanned(r.hostUuid()))
                    .filter(r -> !kfc.udp.client.moderation.P2PBanManager.isBannedIn(r.bannedHashes(), r.code(), myUuid))
                    .filter(r -> q.isEmpty()
                            || r.title().toLowerCase(Locale.ROOT).contains(q)
                            || r.hostNickname().toLowerCase(Locale.ROOT).contains(q))
                    .toList();
            this.filterSource = all;
            this.filterChannel = channel;
            this.filterQuery = this.searchQuery;
            this.filterBanVersion = banVersion;
        }
        List<PublicRoomBrowser.RoomEntry> rooms = this.filteredRooms;

        // 목록이 줄어들면(필터 변경 등) 스크롤 위치를 범위 안으로 당긴다.
        int maxRow = Math.max(0, this.totalRows() - this.rows);
        if (this.scrollRow > maxRow) this.scrollRow = maxRow;
        // 끝까지(또는 한 줄 전까지) 스크롤했고 서버에 더 있으면 70개를 더 받아 온다.
        if (this.scrollRow >= maxRow - 1 && this.browser.hasMore()) this.browser.loadMore();

        // 줄 우선 배치 — 화면 1줄에 scrollRow번째 줄의 방들(왼쪽→오른쪽), 2줄에 그다음 줄의 방들.
        int listX = this.listX();
        for (int i = 0; i < this.rowRoom.length; i++) {
            int row = i / COLS, col = i % COLS;
            int idx = (this.scrollRow + row) * COLS + col;
            var btn = this.rowButtons.get(i);
            this.rowX[i] = listX + col * (this.cellW + CELL_GAP);
            this.rowY[i] = this.listTop + row * this.rowStep;
            btn.setX(this.rowX[i]);
            btn.setY(this.rowY[i]);
            if (idx < rooms.size()) {
                PublicRoomBrowser.RoomEntry room = rooms.get(idx);
                this.rowRoom[i] = room;
                this.rowRemoved[i] = this.isRemoved(room.code());
                btn.visible = true;
            } else {
                this.rowRoom[i] = null;
                this.rowRemoved[i] = false;
                btn.visible = false;
            }
        }

        // 빈 목록 안내 — 서버가 공방을 닫아 뒀으면 목록이 비는 게 정상이다. "방이 없다"로 두면 고장으로
        // 읽힌다(PublicRoomBrowser.publicRoomsEnabled 주석). 초대코드는 그대로 된다. 조건 때문에 비었으면 그렇다고
        // 말하고, 검색어·방송 필터·다른 버전 숨기기 때문이면 [조건 초기화]도 띄운다.
        // 답을 아직 못 받았으면(처음 열 때·새로 고침·채널 변경 직후) "방이 없다" 대신 불러오는 중을, 받기에 실패했으면 그렇다고
        // 띄운다 — 다시 시도는 PublicRoomBrowser가 계속한다. 예전엔 받는 동안에도 "표시할 공개 방이 없습니다"가 떠서 방이 없는 것처럼 보였다.
        boolean publicOn = PublicRoomBrowser.publicRoomsEnabled();
        boolean failed = this.browser.loadFailed();
        boolean loading = !failed && this.browser.awaitingAnswer();
        if (this.emptyLabel != null) {
            this.emptyLabel.visible = rooms.isEmpty();
            this.setEmptyMessage(failed ? LOAD_FAILED_TEXT : loading ? LOADING_TEXT : !publicOn ? PUBLIC_OFF_TEXT
                    : filterCount() > 0 || !this.searchQuery.isBlank() ? NO_MATCH_TEXT : EMPTY_TEXT);
        }
        if (this.loadingDots != null) {
            this.loadingDots.visible = rooms.isEmpty() && loading;
            if (this.loadingDots.visible) this.setLoadingDots(loadingFrame());
        }
        if (this.resetFiltersButton != null) {
            this.resetFiltersButton.visible = rooms.isEmpty() && publicOn && !failed && !loading && this.resettableFilterActive();
        }
        if (this.filterButton != null) this.filterButton.setMessage(this.filterLabel());
    }

    /** 방 칸 클릭 = 고르기, 같은 칸을 빨리 한 번 더 누르면(더블클릭) 들어간다 — 옆 '서버 목록' 탭(바닐라 서버 목록)과
     * 같은 조작이다. 예전엔 한 번 클릭에 바로 들어가서, 바닐라 습관대로 누르면 모르는 방에 들어갔다. 더블클릭 판정은
     * 바닐라 목록과 같은 250ms — 클릭 콜백에 더블클릭 여부가 1.21.9부터만 넘어와서 직접 잰다. 삭제됨·다른 버전 방은
     * 고를 수도 없다(들어가 봐야 접속 실패만 뜨므로). */
    private void onRowClicked(int row) {
        PublicRoomBrowser.RoomEntry r = this.rowRoom[row];
        if (r == null || this.rowRemoved[row] || !r.sameVersion()) return;
        long now = System.currentTimeMillis();
        boolean doubleClick = r.code().equals(this.selectedCode) && now - this.lastRowClickMs < DOUBLE_CLICK_MS;
        this.selectedCode = r.code();
        this.lastRowClickMs = doubleClick ? 0 : now;
        if (doubleClick) this.joinSelected();
    }

    /** "디스코드 인증자만" 방인데 내가 미인증으로 확인돼 있으면 접속하지 않고 연동 화면을 이유와 함께 연다. 상태를 모르면(아직 못 받았거나
     * 조회 실패) 그냥 진행한다 — 실제로 막는 건 서버(discord-required)이고, 여기는 접속 화면을 거쳐 거절당하는 수고를 줄이는 안내일 뿐이다. */
    private void confirmDiscordThenJoin(PublicRoomBrowser.RoomEntry r) {
        kfc.udp.client.streamer.DiscordLink.Status s = kfc.udp.client.streamer.DiscordLink.cached();
        // 방송인 권한이 있으면 연동 없이 들어간다 — 서버(rendezvous.go isStreamer)도 같은 규칙으로 통과시킨다. 권한은 서명된 역할 응답(Roles)에서 온 값이다.
        boolean streamer = false;
        try {
            String me = kfc.udp.client.signaling.MojangAuth.currentUuidOrNull();
            streamer = me != null && kfc.udp.client.room.Roles.isStreamer(java.util.UUID.fromString(me));
        } catch (IllegalArgumentException ignored) {
            // UUID 모양이 아니면 방송인으로 보지 않는다
        }
        if (r.discordOnly() && s != null && !s.verified() && !streamer) {
            //? if >=26.1 {
            /*Objects.requireNonNull(this.minecraft).setScreenAndShow(new DiscordLinkScreen(this, true));
            *///?} else {
            Objects.requireNonNull(this.client).setScreen(new DiscordLinkScreen(this, true));
            //?}
            return;
        }
        this.confirmCapacityThenJoin(r);
    }

    /** 정원이 찬 방에 개발자·서포터 특권으로 밀고 들어가려 할 때 — "다시 보지 않기"를 안 눌렀다면
     * — 접속 전에 한 번 확인한다. 개발자·서포터도 이제 정원에 그대로 세이므로(P2PBanManager.
     * countedPlayers), 특권은 "정원이 차도 들어갈 수 있다"는 뜻이 됐다 — 조용히 들어가는 대신
     * 한 번은 스스로 확인하게 한다. 방 목록에 이미 있는 현재/최대 인원(r)만으로 판단하므로
     * (RoomMembersProbe 같은 별도 네트워크 조회 없이) 초대 코드로 직접 입장할 때는 이 확인이
     * 안 뜬다 — 그 경로는 사전에 정원을 알 방법이 없다. */
    private void confirmCapacityThenJoin(PublicRoomBrowser.RoomEntry r) {
        //? if >=26.1 {
        /*java.util.UUID me = net.minecraft.client.Minecraft.getInstance().getUser().getProfileId();
        *///?} else {
        java.util.UUID me = net.minecraft.client.MinecraftClient.getInstance().getSession().getUuidOrNull();
        //?}
        boolean full = r.maxPlayers() > 0 && r.currentPlayers() >= r.maxPlayers();
        if (!full || me == null || !kfc.udp.client.DevBadge.hasPerk(me)
                || kfc.udp.client.util.P2PConfig.isCapacityBypassWarningDismissed()) {
            this.confirmBroadcastThenJoin(r);
            return;
        }
        //? if >=26.1 {
        /*assert this.minecraft != null;
        this.minecraft.setScreenAndShow(new SafetyWarningScreen(this,
                "instant-p2p.join_capacity_warning.heading", "instant-p2p.join_capacity_warning.message",
                0xFFFFFF55, 0xFF1A1A00, kfc.udp.client.util.P2PConfig::setCapacityBypassWarningDismissed,
                () -> this.confirmBroadcastThenJoin(r)));
        *///?} else {
        assert this.client != null;
        this.client.setScreen(new SafetyWarningScreen(this,
                "instant-p2p.join_capacity_warning.heading", "instant-p2p.join_capacity_warning.message",
                0xFFFFFF55, 0xFF1A1A00, kfc.udp.client.util.P2PConfig::setCapacityBypassWarningDismissed,
                () -> this.confirmBroadcastThenJoin(r)));
        //?}
    }

    /** 방송 비허용 방(P2PConfig.isBroadcastTagged가 false)이면 — "다시 보지 않기"를 안 눌렀다면
     * — 접속 전에 노란 확인 팝업을 한 번 띄운다. 방송 중인 사람이 실수로 그런 방에 들어가는 걸
     * 막고, 방송 필터로 걸러 쓰라고 안내하기 위함(SafetyWarningScreen 클래스 주석 참고). */
    private void confirmBroadcastThenJoin(PublicRoomBrowser.RoomEntry r) {
        if (kfc.udp.client.util.P2PConfig.isBroadcastTagged(r.channel())
                || kfc.udp.client.util.P2PConfig.isBroadcastJoinWarningDismissed()) {
            this.joinRoom(r.code());
            return;
        }
        String code = r.code();
        //? if >=26.1 {
        /*assert this.minecraft != null;
        this.minecraft.setScreenAndShow(new SafetyWarningScreen(this,
                "instant-p2p.join_broadcast_warning.heading", "instant-p2p.join_broadcast_warning.message",
                0xFFFFFF55, 0xFF1A1A00, kfc.udp.client.util.P2PConfig::setBroadcastJoinWarningDismissed,
                () -> this.joinRoom(code)));
        *///?} else {
        assert this.client != null;
        this.client.setScreen(new SafetyWarningScreen(this,
                "instant-p2p.join_broadcast_warning.heading", "instant-p2p.join_broadcast_warning.message",
                0xFFFFFF55, 0xFF1A1A00, kfc.udp.client.util.P2PConfig::setBroadcastJoinWarningDismissed,
                () -> this.joinRoom(code)));
        //?}
    }

    /** 입장 직전 확인이 끝났으면(tick) — 서버 목록에서 사라졌으면 들어가지 않고 그 칸을 바로 "삭제됨"으로 바꾼 뒤(다시 눌러도 또
     * 시도하지 않게 missingSince를 만료시킨다) 목록 전체를 곧바로 다시 묻는다. 있거나 모르면(네트워크 실패) 들어간다 — 모를 때
     * 막으면 서버가 잠깐 느린 것만으로 못 들어가고, 정말 닫혔으면 접속 단계(QuicClient의 no-host)가 곧바로 알려 준다.
     * 예전엔 서버에 묻지 않고 5초마다 받는 로컬 목록만 봐서, 그 사이 닫힌 방을 누르면 접속 화면과 오류 화면을 거쳐 목록이
     * 처음부터 다시 열렸다. */
    private void finishJoinCheck() {
        if (this.checking == null || !this.checking.isDone()) return;
        Boolean listed = this.checking.getNow(null);
        String code = this.checkingCode;
        this.checking = null;
        this.checkingCode = null;
        if (Boolean.FALSE.equals(listed)) {
            this.missingSince.put(code, 0L);
            this.browser.pollNow();
            return;
        }
        // 확인하는 사이 검색어·필터가 바뀌어 목록에서 빠졌거나 "삭제됨"이 됐으면 들어가지 않는다.
        for (PublicRoomBrowser.RoomEntry r : this.filteredRooms) {
            if (!r.code().equals(code)) continue;
            if (!this.isRemoved(code)) this.confirmDiscordThenJoin(r);
            return;
        }
    }

    /** 접속 화면의 부모는 이 화면이다 — 접속 실패·취소·강퇴 화면의 [뒤로]가 검색어·스크롤을 그대로 두고 방 목록으로 돌아온다.
     * 예전엔 부모(바닐라 멀티플레이 화면)를 넘겨서, 실패할 때마다 서버 목록을 거쳐 방 목록을 다시 열어야 했다. */
    private void joinRoom(String code) {
        //? if >=26.1 {
        /*assert this.minecraft != null;
        KfcudpClient.joinRoomByCode(this.minecraft, this, code);
        *///?} else {
        assert this.client != null;
        KfcudpClient.joinRoomByCode(this.client, this, code);
        //?}
    }

    /** [코드로 접속]·Enter — 입력한 초대 코드로. */
    private void onJoinByCode() {
        assert this.codeField != null;
        //? if >=26.1 {
        /*String code = this.codeField.getValue().trim();
        *///?} else {
        String code = this.codeField.getText().trim();
        //?}
        if (code.isEmpty()) return;
        this.joinRoom(code);
    }

    /** 고른 방에 들어간다 — 들어가기 전에 그 방이 서버 목록에 아직 있는지 한 번 묻는다(결과는 tick의 finishJoinCheck). 고른 방이
     * 없거나 삭제됨·다른 버전이면 false, 확인을 시작했으면(이미 확인 중이어도) true(Enter가 다른 동작으로 넘어가지 않게). */
    private boolean joinSelected() {
        if (this.selectedCode == null) return false;
        PublicRoomBrowser.RoomEntry r = null;
        for (PublicRoomBrowser.RoomEntry e : this.filteredRooms) {
            if (e.code().equals(this.selectedCode)) {
                r = e;
                break;
            }
        }
        if (r == null || this.isRemoved(r.code()) || !r.sameVersion()) return false;
        if (this.checking == null) { // 확인하는 사이 또 눌러도(더블클릭 연타·Enter) 한 번만 들어간다
            this.checkingCode = r.code();
            this.checking = this.browser.checkListed(r.code());
        }
        return true;
    }

    /** Enter — 초대코드 입력란에 커서가 있고 코드가 있으면 그 코드로, 아니면 고른 방으로, 그것도 없으면 입력한 코드로 들어간다. */
    private boolean onEnter() {
        boolean codeReady = this.joinButton != null && this.joinButton.active;
        if (codeReady && this.getFocused() == this.codeField) {
            this.onJoinByCode();
            return true;
        }
        if (this.joinSelected()) return true;
        if (codeReady) {
            this.onJoinByCode();
            return true;
        }
        return false;
    }

    /** 매 프레임 — 마우스가 방 목록 밖에 있으면 "삭제됨" 방을 정리한다. 목록 위에 있는 동안은 그대로 둬서 누르려던
     * 순간 칸이 밀리지 않는다(예전엔 이 정리를 '삭제된 방 정리' 버튼으로 손수 했다). */
    private void trackListHover(int mouseX, int mouseY) {
        if (!this.missingSince.isEmpty() && !this.inListArea(mouseX, mouseY)) this.cleanupRemoved();
    }

    /** [필터] 버튼에 붙는 켜 둔 조건 수 — 태그·채널(기본 채널이 아니면), 방송 필터(전체가 아니면), 다른 버전 숨기기. */
    private static int filterCount() {
        return (kfc.udp.client.util.P2PConfig.seesAllRooms() ? 0 : 1)
                + (kfc.udp.client.util.P2PConfig.getBroadcastFilter()
                        != kfc.udp.client.util.P2PConfig.BroadcastFilter.ALL ? 1 : 0)
                + (kfc.udp.client.util.P2PConfig.isHideOtherVersions() ? 1 : 0);
    }

    /** [조건 초기화]로 풀 수 있는 조건이 걸려 있는지 — 검색어, 방송 필터, 다른 버전 숨기기. 태그·채널은 다른 사람과
     * 맞춰 둔 내 설정이라 여기서 풀지 않는다. */
    private boolean resettableFilterActive() {
        return !this.searchQuery.isBlank()
                || kfc.udp.client.util.P2PConfig.getBroadcastFilter() != kfc.udp.client.util.P2PConfig.BroadcastFilter.ALL
                || kfc.udp.client.util.P2PConfig.isHideOtherVersions();
    }

    /** [필터] — 보는 조건 창을 연다. 바꾼 값은 바로 저장되고 뒤의 목록이 그 자리에서 다시 걸러진다. */
    private void openFilterPopup() {
        this.setFocused(null); // 뒤의 입력란에 포커스가 남아 있으면 타이핑이 들어간다
        this.filterPopup.open(this::openChannelSettings, () -> {
            this.scrollRow = 0;
            this.refreshRooms();
        });
    }

    /** [새로 고침] — 보이던 방을 바로 비우고 목록을 처음(30개)부터 서버에서 새로 받는다(PublicRoomBrowser.refresh). 답이 올 때까지는
     * "불러오는 중", 받기에 실패하면 그렇다고 띄운다(refreshRooms). 위치는 맨 위로 간다. 연타로 서버를 두드리지 않게
     * REFRESH_COOLDOWN_MS 동안 버튼을 끈다(tick이 다시 켠다). liveSnap을 비워 두면 새 답은 항상 새 기준으로 들어온다. */
    private void onRefresh() {
        this.refreshReadyAt = System.currentTimeMillis() + REFRESH_COOLDOWN_MS;
        if (this.refreshButton != null) this.refreshButton.active = false;
        this.shown.clear();
        this.missingSince.clear();
        this.held.clear();
        this.holdUntil = 0;
        this.liveSnap = null;
        this.displayList = List.of();
        this.scrollRow = 0;
        this.browser.refresh();
        this.refreshRooms();
    }

    // 버전마다 이름이 다른 화면 전환·글자 폭·입력란 API를 쓰는 작은 도우미들. 빈 목록 안내 위젯은 만들 때 글자 폭으로
    // 너비가 정해지고 문구를 바꿔도 그대로라, 문구를 바꿀 때 너비도 다시 잡아 가운데 정렬이 어긋나지 않게 한다.
    //? if >=26.1 {
    /*private void openChannelSettings() {
        Objects.requireNonNull(this.minecraft).setScreenAndShow(new ChannelScreen(this));
    }

    private Component filterLabel() {
        int n = filterCount();
        return n == 0 ? Component.translatable("instant-p2p.room_list.filter")
                : Component.translatable("instant-p2p.room_list.filter_count", n);
    }

    private void resetFilters() {
        kfc.udp.client.util.P2PConfig.setBroadcastFilter(kfc.udp.client.util.P2PConfig.BroadcastFilter.ALL);
        kfc.udp.client.util.P2PConfig.setHideOtherVersions(false);
        if (this.searchField != null) this.searchField.setValue("");
        this.searchQuery = "";
        this.scrollRow = 0;
        this.refreshRooms();
    }

    private void setEmptyMessage(Component message) {
        if (this.emptyLabel == null) return;
        this.emptyLabel.setMessage(message);
        this.emptyLabel.setWidth(this.font.width(message));
        this.emptyLabel.setX(this.width / 2 - this.emptyLabel.getWidth() / 2);
    }

    private void setLoadingDots(String frame) {
        if (this.loadingDots == null) return;
        Component dots = Component.literal(frame).withStyle(ChatFormatting.GRAY);
        this.loadingDots.setMessage(dots);
        this.loadingDots.setWidth(this.font.width(dots));
        this.loadingDots.setX(this.width / 2 - this.loadingDots.getWidth() / 2);
    }
    *///?} else {
    private void openChannelSettings() {
        Objects.requireNonNull(this.client).setScreen(new ChannelScreen(this));
    }

    private Text filterLabel() {
        int n = filterCount();
        return n == 0 ? Text.translatable("instant-p2p.room_list.filter")
                : Text.translatable("instant-p2p.room_list.filter_count", n);
    }

    private void resetFilters() {
        kfc.udp.client.util.P2PConfig.setBroadcastFilter(kfc.udp.client.util.P2PConfig.BroadcastFilter.ALL);
        kfc.udp.client.util.P2PConfig.setHideOtherVersions(false);
        if (this.searchField != null) this.searchField.setText("");
        this.searchQuery = "";
        this.scrollRow = 0;
        this.refreshRooms();
    }

    private void setEmptyMessage(Text message) {
        if (this.emptyLabel == null) return;
        this.emptyLabel.setMessage(message);
        this.emptyLabel.setWidth(this.textRenderer.getWidth(message));
        this.emptyLabel.setX(this.width / 2 - this.emptyLabel.getWidth() / 2);
    }

    private void setLoadingDots(String frame) {
        if (this.loadingDots == null) return;
        Text dots = Text.literal(frame).formatted(net.minecraft.util.Formatting.GRAY);
        this.loadingDots.setMessage(dots);
        this.loadingDots.setWidth(this.textRenderer.getWidth(dots));
        this.loadingDots.setX(this.width / 2 - this.loadingDots.getWidth() / 2);
    }
    //?}

    //? if >=26.1 {
    /*@Override
    public boolean keyPressed(net.minecraft.client.input.KeyEvent input) {
        if (this.popup.keyPressed(input.key())) return true;
        if (this.filterPopup.keyPressed(input.key())) return true;
        if ((input.key() == com.mojang.blaze3d.platform.InputConstants.KEY_RETURN
                || input.key() == com.mojang.blaze3d.platform.InputConstants.KEY_NUMPADENTER) && this.onEnter()) return true;
        return super.keyPressed(input);
    }
    *///?}
    //? if >=1.21.9 <26.1 {
    /*@Override
    public boolean keyPressed(net.minecraft.client.input.KeyInput input) {
        if (this.popup.keyPressed(input.key())) return true;
        if (this.filterPopup.keyPressed(input.key())) return true;
        if ((input.key() == 257 || input.key() == 335) && this.onEnter()) return true; // Enter·키패드 Enter
        return super.keyPressed(input);
    }
    *///?}
    //? if <1.21.9 {
    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        if (this.popup.keyPressed(keyCode)) return true;
        if (this.filterPopup.keyPressed(keyCode)) return true;
        if ((keyCode == 257 || keyCode == 335) && this.onEnter()) return true; // Enter·키패드 Enter
        return super.keyPressed(keyCode, scanCode, modifiers);
    }
    //?}

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double horizontalAmount, double verticalAmount) {
        if (this.popup.isOpen() || this.filterPopup.isOpen()) return true;
        // 커서가 방 목록 섹션 안에 있을 때만 스크롤한다 — 검색란/초대 코드 섹션에서
        // 휠을 굴렸는데 안 보이는 방 목록이 넘어가버리는 건 직관적이지 않다.
        if (!this.inListArea(mouseX, mouseY))
            return super.mouseScrolled(mouseX, mouseY, horizontalAmount, verticalAmount);
        int maxRow = Math.max(0, this.totalRows() - this.rows);
        if (maxRow <= 0) return super.mouseScrolled(mouseX, mouseY, horizontalAmount, verticalAmount);
        // 휠 아래 = 한 줄 아래로, 위 = 한 줄 위로. 넘길 때 "삭제됨" 방도 정리한다.
        int newRow = Math.max(0, Math.min(maxRow, this.scrollRow - (int) Math.signum(verticalAmount)));
        if (newRow != this.scrollRow) {
            this.scrollRow = newRow;
            this.cleanupRemoved();
            this.refreshRooms();
        }
        return true;
    }

    /** 방 목록 섹션(두 구분선 사이) 안인지 — 휠과 "삭제됨" 방 자동 정리가 쓴다. */
    private boolean inListArea(double mouseX, double mouseY) {
        return mouseX >= 0 && mouseY > DIVIDER1_Y && mouseY < this.divider2Y;
    }

    /** 스크롤바 두께 — 바닐라 서버 목록 스크롤바와 같은 6px(차단 목록 화면은 가로로 눕혀 같이 쓴다). */
    public static final int SCROLLBAR_W = 6;

    /** 방 목록 전체의 줄 수(줄마다 cols개씩). */
    private int totalRows() {
        return (this.filteredRooms.size() + COLS - 1) / COLS;
    }

    /** 칸 폭 — 좌우 여백·세로 스크롤바 자리를 뺀 폭을 두 칸이 나눠 쓴다(최대 CELL_W). */
    private void layoutCols() {
        int avail = this.width - 2 * ROOM_LIST_MARGIN - (SCROLLBAR_W + VBAR_GAP);
        this.cellW = Math.min(CELL_W, (avail - (COLS - 1) * CELL_GAP) / COLS);
    }

    /** 첫째 줄 오른쪽 닉네임의 글자 위치 — 핑 막대 바로 왼쪽에 붙여 오른쪽 맞춤한다(버전은 둘째 줄 오른쪽으로 옮겼다). */
    private record NickParts(String name, int nameX) {}

    private NickParts nickParts(String nickname, int rightEdge) {
        int max = Math.min(NICK_ZONE_MAX, this.cellW / 3); // 좁은 칸에서는 닉네임을 줄여 제목 자리를 남긴다
        String name = this.textW(nickname) > max ? this.trimW(nickname, max) : nickname;
        return new NickParts(name, rightEdge - this.textW(name));
    }

    /**
     * 방 제목을 칸 폭에 맞춰 1~2줄로 나눈다 — 닉네임·버전이 첫째 줄 오른쪽으로 옮겨 가서 둘째 줄이 비었다. 글자 수 제한(MAX_TITLE_LENGTH)은 그대로고,
     * 첫째 줄(w1)에 안 들어가면 넘친 만큼을 둘째 줄(w2)로 내리며(가까운 공백이 있으면 거기서 끊는다), 둘째 줄도 넘치면 끝을 …로 줄인다.
     * tagW 는 마지막 줄 끝에 붙는 Maker 표식 폭(없으면 0).
     */
    private String[] titleLines(String title, int w1, int w2, int tagW) {
        if (this.textW(title) <= w1 - tagW) return new String[]{title, ""};
        String first = this.trimW(title, w1);
        int cut = first.length();
        if (cut >= title.length()) return new String[]{title, ""}; // 제목은 첫 줄에 들어가고 표식만 안 들어간다 — 표식을 둘째 줄로(그리는 쪽이 처리)
        int sp = first.lastIndexOf(' ');
        if (sp > cut / 4) { cut = sp; first = title.substring(0, sp); } // 단어 중간에서 끊기지 않게 — 첫 줄 앞쪽 1/4 뒤에 공백이 있으면 거기서 끊는다(공백 없는 한글은 글자 단위)
        String rest = title.substring(cut).stripLeading();
        return new String[]{first, this.fitTitle(rest, w2 - tagW)};
    }

    /** 한 화면(rows줄)에 다 들어오면 — 화면에 안 보이는 줄이 생기기 전까지는 — 그리지도, 드래그를 받지도 않는다. */
    private boolean hasScrollbar() {
        return this.totalRows() > this.rows;
    }

    /** 방 칸들이 차지하는 전체 폭. */
    private int listW() {
        return COLS * this.cellW + (COLS - 1) * CELL_GAP;
    }

    /** 목록과 그 오른쪽 세로 스크롤바를 한 덩어리로 화면 가운데에 둔다. */
    private int listX() {
        return (this.width - this.listW() - VBAR_GAP - SCROLLBAR_W) / 2;
    }

    /** 세로 스크롤바 — 목록 바로 오른쪽, 첫 줄 위부터 마지막 줄 아래까지를 트랙으로 쓴다. */
    private int scrollbarX() {
        return this.listX() + this.listW() + VBAR_GAP;
    }

    private int trackH() {
        return this.rows * this.rowStep - (this.rowStep - CELL_H);
    }

    /** 썸의 세로 위치·높이 — {y, height}. 줄이 많을수록 짧아지되 최소 10px은 남겨 손으로 집을 수 있게 한다. */
    private int[] scrollbarThumb() {
        int total = this.totalRows();
        int trackH = this.trackH();
        int thumbH = Math.max(10, trackH * this.rows / total);
        int maxRow = Math.max(1, total - this.rows);
        return new int[]{this.listTop + (trackH - thumbH) * this.scrollRow / maxRow, thumbH};
    }

    /** 트랙 안의 Y 위치(클릭/드래그)를 scrollRow로 환산 — 썸 중심이 그 Y에 오도록. */
    private void scrollToTrackY(double mouseY) {
        int maxRow = this.totalRows() - this.rows;
        if (maxRow <= 0) return;
        int thumbH = this.scrollbarThumb()[1];
        double rel = (mouseY - this.listTop - thumbH / 2.0) / (this.trackH() - thumbH);
        int newRow = Math.max(0, Math.min(maxRow, (int) Math.round(rel * maxRow)));
        if (newRow != this.scrollRow) {
            this.scrollRow = newRow;
            this.cleanupRemoved();
            this.refreshRooms();
        }
    }

    private boolean draggingScrollbar = false;

    /** 세로 스크롤바 트랙을 클릭했는지 — 마우스 입력 API가 버전마다 달라서(아래 3분기) 판정만 여기로 뽑아뒀다. */
    private boolean isOnScrollbarTrack(double mouseX, double mouseY) {
        if (!this.hasScrollbar()) return false;
        int x = this.scrollbarX();
        return mouseX >= x && mouseX < x + SCROLLBAR_W && mouseY >= this.listTop && mouseY < this.listTop + this.trackH();
    }

    /** (mouseX,mouseY)가 핑 막대 위에 있는 칸, 없으면 -1 — 툴팁용. */
    private int pingIconAt(double mouseX, double mouseY) {
        for (int i = 0; i < this.rowRoom.length; i++) {
            if (this.rowRoom[i] == null || this.rowRemoved[i]) continue;
            int px = this.rowX[i] + this.cellW - BLOCK_INSET - BLOCK_BTN - 3 - PING_W;
            int py = this.rowY[i] + PING_Y;
            if (mouseX >= px && mouseX < px + PING_W && mouseY >= py && mouseY < py + PING_H) return i;
        }
        return -1;
    }

    /** 바닐라 서버 목록과 같은 핑 막대 스프라이트(막대 기준도 바닐라, SignalingRtt.bars). 아직 모르면
     * 바닐라처럼 "측정 중" 애니메이션을 행마다 조금씩 어긋나게 돌린다. */
    private static String pingSprite(long pingMs, int row) {
        int bars = kfc.udp.core.signaling.SignalingRtt.bars(pingMs);
        if (bars > 0) return "server_list/ping_" + bars;
        int frame = (int) (System.currentTimeMillis() / 100L + row * 2L & 7L);
        return "server_list/pinging_" + ((frame > 4 ? 8 - frame : frame) + 1);
    }

    /** 마우스가 올라간 칸이 다른 버전 방이면 그 칸, 아니면 -1 — 왜 못 고르는지 툴팁으로 알려준다. */
    private int hoveredOtherVersionRow() {
        for (int i = 0; i < this.rowRoom.length; i++) {
            if (this.rowRoom[i] != null && !this.rowRoom[i].sameVersion() && this.rowButtons.get(i).isHovered()) return i;
        }
        return -1;
    }

    /** (mouseX,mouseY)가 차단 버튼 위에 있는 칸, 없으면 -1. 접속용 히든 버튼은 이 버튼 앞에서 끝나서
     * 클릭 영역이 안 겹친다. */
    private int blockButtonAt(double mouseX, double mouseY) {
        for (int i = 0; i < this.rowRoom.length; i++) {
            if (this.rowRoom[i] == null) continue;
            int bx = this.rowX[i] + this.cellW - BLOCK_INSET - BLOCK_BTN;
            int by = this.rowY[i] + (CELL_H - BLOCK_BTN) / 2;
            if (mouseX >= bx && mouseX < bx + BLOCK_BTN && mouseY >= by && mouseY < by + BLOCK_BTN) return i;
        }
        return -1;
    }

    /** 그 행 방장의 차단(=밴) 여부를 뒤집는다 — P2PBanManager 클래스 주석 참고,
     * 인게임 /ban·/pardon과 완전히 같은 목록을 그대로 건드리는 것이라 즉시
     * 로컬에 반영되고, 목록은 다음 tick(refreshRooms)에 자동으로 다시 걸러진다. */
    private void toggleBlockAt(int row) {
        PublicRoomBrowser.RoomEntry r = this.rowRoom[row];
        if (r == null) return;
        // ❌ → 선택 창: 이 방장을 차단(해제)하거나 이 방을 신고한다(RoomActionScreen)
        this.setFocused(null); // 뒤의 입력란에 포커스가 남아 있으면 타이핑이 들어간다
        RoomActionScreen.open(this, r.hostUuid(), r.hostNickname(), r.code(), r.title());
    }

    /** 들어가려는 방에 내가 차단한 유저가 있을 때(KfcudpClient.joinRoomByCode) — 화면을 바꾸지 않고 이 화면 위에
     * 팝업으로 묻는다. "네"면 join을 실행하고, "아니오"·Esc·10초 경과면 그냥 닫혀 방 목록에 남는다. */
    public void confirmBlockedJoin(List<String> names, Runnable join) {
        this.setFocused(null);
        this.popup.openBlockedJoin(names, join);
    }

    // 왼쪽 버튼 번호는 26.3에서 0 → 1로 바뀌었다(오른쪽 1 → 3) — 숫자 대신 InputConstants 상수로 비교한다.
    // 마우스 클릭/드래그/릴리즈 콜백 시그니처가 1.21.9에서 (double,double,int,...)에서
    // 값 타입(Click/MouseButtonEvent) 하나로 바뀌었다 — keyPressed의 KeyEvent/KeyInput/
    // 순수 int 3분기와 같은 이유·같은 패턴(독립된 3개 블록, 안 겹치는 조건이라
    // if/else로 안 엮어도 버전마다 정확히 하나만 살아남는다).
    //? if >=26.1 {
    /*@Override
    public boolean mouseClicked(net.minecraft.client.input.MouseButtonEvent click, boolean doubleClick) {
        if (this.popup.isOpen()) {
            if (click.button() == com.mojang.blaze3d.platform.InputConstants.MOUSE_BUTTON_LEFT) this.popup.mouseClicked(click.x(), click.y());
            return true;
        }
        if (this.filterPopup.isOpen()) {
            if (click.button() == com.mojang.blaze3d.platform.InputConstants.MOUSE_BUTTON_LEFT) this.filterPopup.mouseClicked(click.x(), click.y());
            return true;
        }
        if (click.button() == com.mojang.blaze3d.platform.InputConstants.MOUSE_BUTTON_LEFT && this.isOnScrollbarTrack(click.x(), click.y())) {
            this.draggingScrollbar = true;
            this.scrollToTrackY(click.y());
            return true;
        }
        if (click.button() == com.mojang.blaze3d.platform.InputConstants.MOUSE_BUTTON_LEFT) {
            int row = this.blockButtonAt(click.x(), click.y());
            if (row >= 0) { playClick(); this.toggleBlockAt(row); return true; }
        }
        return super.mouseClicked(click, doubleClick);
    }

    @Override
    public boolean mouseDragged(net.minecraft.client.input.MouseButtonEvent click, double deltaX, double deltaY) {
        if (this.draggingScrollbar) {
            this.scrollToTrackY(click.y());
            return true;
        }
        return super.mouseDragged(click, deltaX, deltaY);
    }

    @Override
    public boolean mouseReleased(net.minecraft.client.input.MouseButtonEvent click) {
        if (this.draggingScrollbar) {
            this.draggingScrollbar = false;
            return true;
        }
        return super.mouseReleased(click);
    }
    *///?}
    //? if >=1.21.9 <26.1 {
    /*@Override
    public boolean mouseClicked(net.minecraft.client.gui.Click click, boolean doubleClick) {
        if (this.popup.isOpen()) {
            if (click.button() == 0) this.popup.mouseClicked(click.x(), click.y());
            return true;
        }
        if (this.filterPopup.isOpen()) {
            if (click.button() == 0) this.filterPopup.mouseClicked(click.x(), click.y());
            return true;
        }
        if (click.button() == 0 && this.isOnScrollbarTrack(click.x(), click.y())) {
            this.draggingScrollbar = true;
            this.scrollToTrackY(click.y());
            return true;
        }
        if (click.button() == 0) {
            int row = this.blockButtonAt(click.x(), click.y());
            if (row >= 0) { playClick(); this.toggleBlockAt(row); return true; }
        }
        return super.mouseClicked(click, doubleClick);
    }

    @Override
    public boolean mouseDragged(net.minecraft.client.gui.Click click, double deltaX, double deltaY) {
        if (this.draggingScrollbar) {
            this.scrollToTrackY(click.y());
            return true;
        }
        return super.mouseDragged(click, deltaX, deltaY);
    }

    @Override
    public boolean mouseReleased(net.minecraft.client.gui.Click click) {
        if (this.draggingScrollbar) {
            this.draggingScrollbar = false;
            return true;
        }
        return super.mouseReleased(click);
    }
    *///?}
    //? if <1.21.9 {
    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (this.popup.isOpen()) {
            if (button == 0) this.popup.mouseClicked(mouseX, mouseY);
            return true;
        }
        if (this.filterPopup.isOpen()) {
            if (button == 0) this.filterPopup.mouseClicked(mouseX, mouseY);
            return true;
        }
        if (button == 0 && this.isOnScrollbarTrack(mouseX, mouseY)) {
            this.draggingScrollbar = true;
            this.scrollToTrackY(mouseY);
            return true;
        }
        if (button == 0) {
            int row = this.blockButtonAt(mouseX, mouseY);
            if (row >= 0) { playClick(); this.toggleBlockAt(row); return true; }
        }
        return super.mouseClicked(mouseX, mouseY, button);
    }

    @Override
    public boolean mouseDragged(double mouseX, double mouseY, int button, double deltaX, double deltaY) {
        if (this.draggingScrollbar) {
            this.scrollToTrackY(mouseY);
            return true;
        }
        return super.mouseDragged(mouseX, mouseY, button, deltaX, deltaY);
    }

    @Override
    public boolean mouseReleased(double mouseX, double mouseY, int button) {
        if (this.draggingScrollbar) {
            this.draggingScrollbar = false;
            return true;
        }
        return super.mouseReleased(mouseX, mouseY, button);
    }
    //?}

    @Override
    public void removed() {
        super.removed();
        this.browser.stop();
        // 입장 직전 확인 중에 화면을 벗어났으면 결과가 와도 들어가지 않는다(돌아와도 저절로 들어가지 않게).
        this.checking = null;
        this.checkingCode = null;
    }

    //? if >=26.1 {
    /*@Override
    public void extractRenderState(GuiGraphicsExtractor context, int mouseX, int mouseY, float deltaTicks) {
        int realX = mouseX, realY = mouseY;
        this.trackListHover(realX, realY);
        if (this.popup.isOpen() || this.filterPopup.isOpen()) { mouseX = -1; mouseY = -1; } // 팝업 뒤 위젯·툴팁이 호버되지 않게
        super.extractRenderState(context, mouseX, mouseY, deltaTicks);
        MultiplayerTabs.render(context, this.font, this.width, mouseX, mouseY, true);
        drawIcon16(context, BOOK_ICON, this.termsBtnX + 2, this.termsBtnY + 2); // [규칙·약관] 버튼 위 책 그림
        ChzzkLinkScreen.drawIcon(context, OfficialDiscordButton.SPRITE, this.discordBtnX + 2, this.termsBtnY + 2, 16, 16); // [디스코드 연동] 버튼 위 디스코드 그림
        // 기존 마크 멀티플레이 화면의 상단/목록/하단 3분할 구분선을 그대로 참조 —
        // 찾기 줄 / 방 목록 / 아래 두 줄을 가로줄로 나눠 보여준다. 두 구분선
        // 사이는 배경을 살짝 어둡게(MIDDLE_SECTION_BG) 칠해 목록 섹션이 구분되게 한다.
        context.fill(0, DIVIDER1_Y, this.width, DIVIDER1_Y + 1, DIVIDER_COLOR);
        context.fill(0, DIVIDER1_Y + 1, this.width, this.divider2Y, MIDDLE_SECTION_BG);
        context.fill(0, this.divider2Y, this.width, this.divider2Y + 1, DIVIDER_COLOR);
        this.renderRows(context, mouseX, mouseY);
        this.filterPopup.render(context, this.width, this.height, realX, realY);
        this.popup.render(context, this.width, this.height, realX, realY);
    }

    private void renderRows(GuiGraphicsExtractor context, int mouseX, int mouseY) {
        int hoveredBlock = this.blockButtonAt(mouseX, mouseY);
        int hoveredBadge = -1, hoveredMaker = -1, hoveredDiscordOnly = -1;
        for (int i = 0; i < this.rowRoom.length; i++) {
            PublicRoomBrowser.RoomEntry r = this.rowRoom[i];
            if (r == null) continue;
            int x = this.rowX[i], y = this.rowY[i];
            int bx = x + this.cellW - BLOCK_INSET - BLOCK_BTN, by = y + (CELL_H - BLOCK_BTN) / 2, right = bx - 3;
            boolean hovered = mouseX >= x && mouseX < x + this.cellW && mouseY >= y && mouseY < y + CELL_H;
            boolean closed = this.rowRemoved[i];
            boolean selected = !closed && r.code().equals(this.selectedCode);
            boolean otherVersion = !r.sameVersion();
            context.fill(x, y, x + this.cellW, y + CELL_H, selected ? ROW_SELECTED_BG_COLOR : ROW_BG_COLOR);
            context.outline(x, y, this.cellW, CELL_H, hovered || selected ? ROW_BORDER_HOVER_COLOR : ROW_BORDER_COLOR);
            // 제목 — 닉네임·버전이 핑 막대 왼쪽(첫째 줄 오른쪽)으로 갔으니 둘째 줄을 같이 써서 필요하면 두 줄로 나눈다. 글자 수 제한은 그대로다.
            // Maker 표시 — 서버가 계산한 official(warden 에서 고른 디스코드 역할을 가진 방장). 둘째 줄 오른쪽 묶음의 맨 왼쪽에 두고, 그 폭만큼 둘째 줄 제목이 줄어든다.
            int makerW = r.official() || DEV_MAKER ? this.font.width(MAKER_LABEL) + MAKER_PAD * 2 : 0;
            int pingX = right - PING_W;
            String count = r.currentPlayers() + "/" + r.maxPlayers();
            int countX = right - this.font.width(count);
            int limit = closed ? right : countX - COUNT_GAP; // 닫힌 방은 오른쪽 묶음(인원·아이콘)이 없다
            int bcX = -1, dcX = -1;
            if (!closed && kfc.udp.client.util.P2PConfig.isBroadcastTagged(r.channel())) { bcX = limit - BADGE_W; limit = bcX - COUNT_GAP; }
            if (!closed && r.discordOnly()) { dcX = limit - BADGE_W; limit = dcX - COUNT_GAP; } // 디스코드 인증자만 입장
            // Maker — 둘째 줄 오른쪽 끝에 둔다. 인증자·방송허용·인원수가 있으면 그 폭만큼 왼쪽으로 밀린다(없는 닫힌 방은 맨 오른쪽 끝).
            int makerX = -1;
            if (makerW > 0) { makerX = limit - makerW; limit = makerX - COUNT_GAP; }
            // 버전 — 다른 버전인 방에만, 둘째 줄 오른쪽 묶음에서 우선순위가 가장 왼쪽(Maker 보다도 왼쪽)이다. 같은 버전이면 안 보인다.
            int verX = -1;
            if (otherVersion) { verX = limit - this.font.width(r.version()); limit = verX - COUNT_GAP; }
            NickParts np = closed ? null : this.nickParts(r.hostNickname(), pingX - NICK_GAP);
            int line1W = (closed ? pingX - 2 : np.nameX() - NICK_GAP) - (x + CELL_PAD_X);
            int line2W = limit - (x + CELL_PAD_X);
            String[] tl = closed ? new String[]{this.fitTitle(r.title(), line1W), ""} : this.titleLines(r.title(), line1W, line2W, 0);
            int titleColor = closed || otherVersion ? 0xFF707070 : 0xFFFFFFFF;
            context.text(this.font, tl[0], x + CELL_PAD_X, y + CELL_PAD_Y, titleColor);
            if (!tl[1].isEmpty()) context.text(this.font, tl[1], x + CELL_PAD_X, y + LINE2_Y, titleColor);
            if (makerW > 0) {
                int my = y + LINE2_Y - 2;
                drawMakerTag(context, this.font, makerX, my, makerW);
                if (mouseX >= makerX && mouseX < makerX + makerW && mouseY >= my && mouseY < my + MAKER_H) hoveredMaker = i;
            }
            if (closed) {
                context.text(this.font, REMOVED_TEXT.getString(), x + CELL_PAD_X, y + LINE2_Y, 0xFFFF5555);
            } else {
                // 첫째 줄 오른쪽: 닉네임 [핑 막대]. 둘째 줄 오른쪽(왼쪽부터): [다른 버전일 때만 빨간 버전] [Maker] [인증자] [방송 표시] 인원(꽉 차면 빨강).
                this.drawPingSprite(context, pingSprite(r.estimatedPingMs(), i), pingX, y + PING_Y);
                context.text(this.font, np.name(), np.nameX(), y + CELL_PAD_Y, 0xFFA0A0A0);
                context.text(this.font, count, countX, y + LINE2_Y, isFull(r) ? 0xFFFF5555 : 0xFFE0E0E0);
                if (bcX >= 0) {
                    drawBroadcastIcon(context, bcX, y + LINE2_Y);
                    if (overBadge(mouseX, mouseY, bcX, y + LINE2_Y)) hoveredBadge = i;
                }
                if (dcX >= 0) {
                    drawDiscordOnlyIcon(context, dcX, y + LINE2_Y);
                    if (overBadge(mouseX, mouseY, dcX, y + LINE2_Y)) hoveredDiscordOnly = i;
                }
            }
            if (verX >= 0) context.text(this.font, r.version(), verX, y + LINE2_Y, 0xFFFF5555);
            // 차단 버튼 — 늘 보인다(예전엔 마우스를 올린 칸·고른 칸에만 보였다). 올리면 밝아진다.
            glyphButton(context, this.font, "❌", bx, by, 0xFFFF5555, hoveredBlock == i);
        }
        if (this.hasScrollbar()) {
            int sbX = this.scrollbarX();
            drawSprite(context, "widget/scroller_background", sbX, this.listTop, SCROLLBAR_W, this.trackH());
            int[] thumb = this.scrollbarThumb();
            drawSprite(context, "widget/scroller", sbX, thumb[0], SCROLLBAR_W, thumb[1]);
        }
        // 툴팁은 하나만 — 차단 버튼(누르면 생기는 일), 핑, 방송 표시(허용 스트리머·인증 여부), 다른 버전 순으로 본다.
        // 화면에 뜬 칸은 이미 필터를 통과한 것들이라 차단 버튼은 항상 "아직 안 차단됨"(X) 상태뿐이다(P2PBanManager 클래스 주석).
        int pingRow = this.pingIconAt(mouseX, mouseY);
        if (hoveredBlock >= 0) {
            context.setTooltipForNextFrame(this.font, BLOCK_TOOLTIP_TEXT, mouseX, mouseY);
        } else if (pingRow >= 0) {
            context.setTooltipForNextFrame(this.font, pingTooltip(this.rowRoom[pingRow]), mouseX, mouseY);
        } else if (hoveredBadge >= 0) {
            context.setComponentTooltipForNextFrame(this.font, broadcastTooltip(this.rowRoom[hoveredBadge]), mouseX, mouseY);
        } else if (hoveredMaker >= 0) {
            context.setTooltipForNextFrame(this.font, MAKER_TOOLTIP_TEXT, mouseX, mouseY);
        } else if (hoveredDiscordOnly >= 0) {
            context.setTooltipForNextFrame(this.font, DISCORD_ONLY_TOOLTIP_TEXT, mouseX, mouseY);
        } else if (this.hoveredOtherVersionRow() >= 0) {
            context.setTooltipForNextFrame(this.font, OTHER_VERSION_TOOLTIP_TEXT, mouseX, mouseY);
        }
    }
    *///?}
    //? if >=1.21.9 <26.1 {
    /*@Override
    public void render(DrawContext context, int mouseX, int mouseY, float deltaTicks) {
        int realX = mouseX, realY = mouseY;
        this.trackListHover(realX, realY);
        if (this.popup.isOpen() || this.filterPopup.isOpen()) { mouseX = -1; mouseY = -1; } // 팝업 뒤 위젯·툴팁이 호버되지 않게
        super.render(context, mouseX, mouseY, deltaTicks);
        MultiplayerTabs.render(context, this.textRenderer, this.width, mouseX, mouseY, true);
        drawIcon16(context, BOOK_ICON, this.termsBtnX + 2, this.termsBtnY + 2); // [규칙·약관] 버튼 위 책 그림
        ChzzkLinkScreen.drawIcon(context, OfficialDiscordButton.SPRITE, this.discordBtnX + 2, this.termsBtnY + 2, 16, 16); // [디스코드 연동] 버튼 위 디스코드 그림
        // 기존 마크 멀티플레이 화면의 상단/목록/하단 3분할 구분선을 그대로 참조 —
        // 찾기 줄 / 방 목록 / 아래 두 줄을 가로줄로 나눠 보여준다. 두 구분선
        // 사이는 배경을 살짝 어둡게(MIDDLE_SECTION_BG) 칠해 목록 섹션이 구분되게 한다.
        context.fill(0, DIVIDER1_Y, this.width, DIVIDER1_Y + 1, DIVIDER_COLOR);
        context.fill(0, DIVIDER1_Y + 1, this.width, this.divider2Y, MIDDLE_SECTION_BG);
        context.fill(0, this.divider2Y, this.width, this.divider2Y + 1, DIVIDER_COLOR);
        this.renderRows(context, mouseX, mouseY);
        this.filterPopup.render(context, this.width, this.height, realX, realY);
        this.popup.render(context, this.width, this.height, realX, realY);
    }

    private void renderRows(DrawContext context, int mouseX, int mouseY) {
        int hoveredBlock = this.blockButtonAt(mouseX, mouseY);
        int hoveredBadge = -1, hoveredMaker = -1, hoveredDiscordOnly = -1;
        for (int i = 0; i < this.rowRoom.length; i++) {
            PublicRoomBrowser.RoomEntry r = this.rowRoom[i];
            if (r == null) continue;
            int x = this.rowX[i], y = this.rowY[i];
            int bx = x + this.cellW - BLOCK_INSET - BLOCK_BTN, by = y + (CELL_H - BLOCK_BTN) / 2, right = bx - 3;
            boolean hovered = mouseX >= x && mouseX < x + this.cellW && mouseY >= y && mouseY < y + CELL_H;
            boolean closed = this.rowRemoved[i];
            boolean selected = !closed && r.code().equals(this.selectedCode);
            boolean otherVersion = !r.sameVersion();
            context.fill(x, y, x + this.cellW, y + CELL_H, selected ? ROW_SELECTED_BG_COLOR : ROW_BG_COLOR);
            context.drawStrokedRectangle(x, y, this.cellW, CELL_H, hovered || selected ? ROW_BORDER_HOVER_COLOR : ROW_BORDER_COLOR);
            // 제목 — 닉네임·버전이 핑 막대 왼쪽(첫째 줄 오른쪽)으로 갔으니 둘째 줄을 같이 써서 필요하면 두 줄로 나눈다. 글자 수 제한은 그대로다.
            // Maker 표시 — 서버가 계산한 official(warden 에서 고른 디스코드 역할을 가진 방장). 둘째 줄 오른쪽 묶음의 맨 왼쪽에 두고, 그 폭만큼 둘째 줄 제목이 줄어든다.
            int makerW = r.official() || DEV_MAKER ? this.textRenderer.getWidth(MAKER_LABEL) + MAKER_PAD * 2 : 0;
            int pingX = right - PING_W;
            String count = r.currentPlayers() + "/" + r.maxPlayers();
            int countX = right - this.textRenderer.getWidth(count);
            int limit = closed ? right : countX - COUNT_GAP; // 닫힌 방은 오른쪽 묶음(인원·아이콘)이 없다
            int bcX = -1, dcX = -1;
            if (!closed && kfc.udp.client.util.P2PConfig.isBroadcastTagged(r.channel())) { bcX = limit - BADGE_W; limit = bcX - COUNT_GAP; }
            if (!closed && r.discordOnly()) { dcX = limit - BADGE_W; limit = dcX - COUNT_GAP; } // 디스코드 인증자만 입장
            // Maker — 둘째 줄 오른쪽 끝에 둔다. 인증자·방송허용·인원수가 있으면 그 폭만큼 왼쪽으로 밀린다(없는 닫힌 방은 맨 오른쪽 끝).
            int makerX = -1;
            if (makerW > 0) { makerX = limit - makerW; limit = makerX - COUNT_GAP; }
            // 버전 — 다른 버전인 방에만, 둘째 줄 오른쪽 묶음에서 우선순위가 가장 왼쪽(Maker 보다도 왼쪽)이다. 같은 버전이면 안 보인다.
            int verX = -1;
            if (otherVersion) { verX = limit - this.textRenderer.getWidth(r.version()); limit = verX - COUNT_GAP; }
            NickParts np = closed ? null : this.nickParts(r.hostNickname(), pingX - NICK_GAP);
            int line1W = (closed ? pingX - 2 : np.nameX() - NICK_GAP) - (x + CELL_PAD_X);
            int line2W = limit - (x + CELL_PAD_X);
            String[] tl = closed ? new String[]{this.fitTitle(r.title(), line1W), ""} : this.titleLines(r.title(), line1W, line2W, 0);
            int titleColor = closed || otherVersion ? 0xFF707070 : 0xFFFFFFFF;
            context.drawTextWithShadow(this.textRenderer, tl[0], x + CELL_PAD_X, y + CELL_PAD_Y, titleColor);
            if (!tl[1].isEmpty()) context.drawTextWithShadow(this.textRenderer, tl[1], x + CELL_PAD_X, y + LINE2_Y, titleColor);
            if (makerW > 0) {
                int my = y + LINE2_Y - 2;
                drawMakerTag(context, this.textRenderer, makerX, my, makerW);
                if (mouseX >= makerX && mouseX < makerX + makerW && mouseY >= my && mouseY < my + MAKER_H) hoveredMaker = i;
            }
            if (closed) {
                context.drawTextWithShadow(this.textRenderer, REMOVED_TEXT.getString(), x + CELL_PAD_X, y + LINE2_Y, 0xFFFF5555);
            } else {
                // 첫째 줄 오른쪽: 닉네임 [핑 막대]. 둘째 줄 오른쪽(왼쪽부터): [다른 버전일 때만 빨간 버전] [Maker] [인증자] [방송 표시] 인원(꽉 차면 빨강).
                this.drawPingSprite(context, pingSprite(r.estimatedPingMs(), i), pingX, y + PING_Y);
                context.drawTextWithShadow(this.textRenderer, np.name(), np.nameX(), y + CELL_PAD_Y, 0xFFA0A0A0);
                context.drawTextWithShadow(this.textRenderer, count, countX, y + LINE2_Y, isFull(r) ? 0xFFFF5555 : 0xFFE0E0E0);
                if (bcX >= 0) {
                    drawBroadcastIcon(context, bcX, y + LINE2_Y);
                    if (overBadge(mouseX, mouseY, bcX, y + LINE2_Y)) hoveredBadge = i;
                }
                if (dcX >= 0) {
                    drawDiscordOnlyIcon(context, dcX, y + LINE2_Y);
                    if (overBadge(mouseX, mouseY, dcX, y + LINE2_Y)) hoveredDiscordOnly = i;
                }
            }
            if (verX >= 0) context.drawTextWithShadow(this.textRenderer, r.version(), verX, y + LINE2_Y, 0xFFFF5555);
            // 차단 버튼 — 늘 보인다(예전엔 마우스를 올린 칸·고른 칸에만 보였다). 올리면 밝아진다.
            glyphButton(context, this.textRenderer, "❌", bx, by, 0xFFFF5555, hoveredBlock == i);
        }
        if (this.hasScrollbar()) {
            int sbX = this.scrollbarX();
            drawSprite(context, "widget/scroller_background", sbX, this.listTop, SCROLLBAR_W, this.trackH());
            int[] thumb = this.scrollbarThumb();
            drawSprite(context, "widget/scroller", sbX, thumb[0], SCROLLBAR_W, thumb[1]);
        }
        // 툴팁은 하나만 — 차단 버튼(누르면 생기는 일), 핑, 방송 표시(허용 스트리머·인증 여부), 다른 버전 순으로 본다.
        // 화면에 뜬 칸은 이미 필터를 통과한 것들이라 차단 버튼은 항상 "아직 안 차단됨"(X) 상태뿐이다(P2PBanManager 클래스 주석).
        int pingRow = this.pingIconAt(mouseX, mouseY);
        if (hoveredBlock >= 0) {
            context.drawTooltip(this.textRenderer, BLOCK_TOOLTIP_TEXT, mouseX, mouseY);
        } else if (pingRow >= 0) {
            context.drawTooltip(this.textRenderer, pingTooltip(this.rowRoom[pingRow]), mouseX, mouseY);
        } else if (hoveredBadge >= 0) {
            context.drawTooltip(this.textRenderer, broadcastTooltip(this.rowRoom[hoveredBadge]), mouseX, mouseY);
        } else if (hoveredMaker >= 0) {
            context.drawTooltip(this.textRenderer, MAKER_TOOLTIP_TEXT, mouseX, mouseY);
        } else if (hoveredDiscordOnly >= 0) {
            context.drawTooltip(this.textRenderer, DISCORD_ONLY_TOOLTIP_TEXT, mouseX, mouseY);
        } else if (this.hoveredOtherVersionRow() >= 0) {
            context.drawTooltip(this.textRenderer, OTHER_VERSION_TOOLTIP_TEXT, mouseX, mouseY);
        }
    }
    *///?}
    //? if <1.21.9 {
    @Override
    public void render(DrawContext context, int mouseX, int mouseY, float deltaTicks) {
        int realX = mouseX, realY = mouseY;
        this.trackListHover(realX, realY);
        if (this.popup.isOpen() || this.filterPopup.isOpen()) { mouseX = -1; mouseY = -1; } // 팝업 뒤 위젯·툴팁이 호버되지 않게
        super.render(context, mouseX, mouseY, deltaTicks);
        MultiplayerTabs.render(context, this.textRenderer, this.width, mouseX, mouseY, true);
        drawIcon16(context, BOOK_ICON, this.termsBtnX + 2, this.termsBtnY + 2); // [규칙·약관] 버튼 위 책 그림
        ChzzkLinkScreen.drawIcon(context, OfficialDiscordButton.SPRITE, this.discordBtnX + 2, this.termsBtnY + 2, 16, 16); // [디스코드 연동] 버튼 위 디스코드 그림
        // 기존 마크 멀티플레이 화면의 상단/목록/하단 3분할 구분선을 그대로 참조 —
        // 찾기 줄 / 방 목록 / 아래 두 줄을 가로줄로 나눠 보여준다. 두 구분선
        // 사이는 배경을 살짝 어둡게(MIDDLE_SECTION_BG) 칠해 목록 섹션이 구분되게 한다.
        context.fill(0, DIVIDER1_Y, this.width, DIVIDER1_Y + 1, DIVIDER_COLOR);
        context.fill(0, DIVIDER1_Y + 1, this.width, this.divider2Y, MIDDLE_SECTION_BG);
        context.fill(0, this.divider2Y, this.width, this.divider2Y + 1, DIVIDER_COLOR);
        this.renderRows(context, mouseX, mouseY);
        this.filterPopup.render(context, this.width, this.height, realX, realY);
        this.popup.render(context, this.width, this.height, realX, realY);
    }

    private void renderRows(DrawContext context, int mouseX, int mouseY) {
        int hoveredBlock = this.blockButtonAt(mouseX, mouseY);
        int hoveredBadge = -1, hoveredMaker = -1, hoveredDiscordOnly = -1;
        for (int i = 0; i < this.rowRoom.length; i++) {
            PublicRoomBrowser.RoomEntry r = this.rowRoom[i];
            if (r == null) continue;
            int x = this.rowX[i], y = this.rowY[i];
            int bx = x + this.cellW - BLOCK_INSET - BLOCK_BTN, by = y + (CELL_H - BLOCK_BTN) / 2, right = bx - 3;
            boolean hovered = mouseX >= x && mouseX < x + this.cellW && mouseY >= y && mouseY < y + CELL_H;
            boolean closed = this.rowRemoved[i];
            boolean selected = !closed && r.code().equals(this.selectedCode);
            boolean otherVersion = !r.sameVersion();
            context.fill(x, y, x + this.cellW, y + CELL_H, selected ? ROW_SELECTED_BG_COLOR : ROW_BG_COLOR);
            context.drawBorder(x, y, this.cellW, CELL_H, hovered || selected ? ROW_BORDER_HOVER_COLOR : ROW_BORDER_COLOR);
            // 제목 — 닉네임·버전이 핑 막대 왼쪽(첫째 줄 오른쪽)으로 갔으니 둘째 줄을 같이 써서 필요하면 두 줄로 나눈다. 글자 수 제한은 그대로다.
            // Maker 표시 — 서버가 계산한 official(warden 에서 고른 디스코드 역할을 가진 방장). 둘째 줄 오른쪽 묶음의 맨 왼쪽에 두고, 그 폭만큼 둘째 줄 제목이 줄어든다.
            int makerW = r.official() || DEV_MAKER ? this.textRenderer.getWidth(MAKER_LABEL) + MAKER_PAD * 2 : 0;
            int pingX = right - PING_W;
            String count = r.currentPlayers() + "/" + r.maxPlayers();
            int countX = right - this.textRenderer.getWidth(count);
            int limit = closed ? right : countX - COUNT_GAP; // 닫힌 방은 오른쪽 묶음(인원·아이콘)이 없다
            int bcX = -1, dcX = -1;
            if (!closed && kfc.udp.client.util.P2PConfig.isBroadcastTagged(r.channel())) { bcX = limit - BADGE_W; limit = bcX - COUNT_GAP; }
            if (!closed && r.discordOnly()) { dcX = limit - BADGE_W; limit = dcX - COUNT_GAP; } // 디스코드 인증자만 입장
            // Maker — 둘째 줄 오른쪽 끝에 둔다. 인증자·방송허용·인원수가 있으면 그 폭만큼 왼쪽으로 밀린다(없는 닫힌 방은 맨 오른쪽 끝).
            int makerX = -1;
            if (makerW > 0) { makerX = limit - makerW; limit = makerX - COUNT_GAP; }
            // 버전 — 다른 버전인 방에만, 둘째 줄 오른쪽 묶음에서 우선순위가 가장 왼쪽(Maker 보다도 왼쪽)이다. 같은 버전이면 안 보인다.
            int verX = -1;
            if (otherVersion) { verX = limit - this.textRenderer.getWidth(r.version()); limit = verX - COUNT_GAP; }
            NickParts np = closed ? null : this.nickParts(r.hostNickname(), pingX - NICK_GAP);
            int line1W = (closed ? pingX - 2 : np.nameX() - NICK_GAP) - (x + CELL_PAD_X);
            int line2W = limit - (x + CELL_PAD_X);
            String[] tl = closed ? new String[]{this.fitTitle(r.title(), line1W), ""} : this.titleLines(r.title(), line1W, line2W, 0);
            int titleColor = closed || otherVersion ? 0xFF707070 : 0xFFFFFFFF;
            context.drawTextWithShadow(this.textRenderer, tl[0], x + CELL_PAD_X, y + CELL_PAD_Y, titleColor);
            if (!tl[1].isEmpty()) context.drawTextWithShadow(this.textRenderer, tl[1], x + CELL_PAD_X, y + LINE2_Y, titleColor);
            if (makerW > 0) {
                int my = y + LINE2_Y - 2;
                drawMakerTag(context, this.textRenderer, makerX, my, makerW);
                if (mouseX >= makerX && mouseX < makerX + makerW && mouseY >= my && mouseY < my + MAKER_H) hoveredMaker = i;
            }
            if (closed) {
                context.drawTextWithShadow(this.textRenderer, REMOVED_TEXT.getString(), x + CELL_PAD_X, y + LINE2_Y, 0xFFFF5555);
            } else {
                // 첫째 줄 오른쪽: 닉네임 [핑 막대]. 둘째 줄 오른쪽(왼쪽부터): [다른 버전일 때만 빨간 버전] [Maker] [인증자] [방송 표시] 인원(꽉 차면 빨강).
                this.drawPingSprite(context, pingSprite(r.estimatedPingMs(), i), pingX, y + PING_Y);
                context.drawTextWithShadow(this.textRenderer, np.name(), np.nameX(), y + CELL_PAD_Y, 0xFFA0A0A0);
                context.drawTextWithShadow(this.textRenderer, count, countX, y + LINE2_Y, isFull(r) ? 0xFFFF5555 : 0xFFE0E0E0);
                if (bcX >= 0) {
                    drawBroadcastIcon(context, bcX, y + LINE2_Y);
                    if (overBadge(mouseX, mouseY, bcX, y + LINE2_Y)) hoveredBadge = i;
                }
                if (dcX >= 0) {
                    drawDiscordOnlyIcon(context, dcX, y + LINE2_Y);
                    if (overBadge(mouseX, mouseY, dcX, y + LINE2_Y)) hoveredDiscordOnly = i;
                }
            }
            if (verX >= 0) context.drawTextWithShadow(this.textRenderer, r.version(), verX, y + LINE2_Y, 0xFFFF5555);
            // 차단 버튼 — 늘 보인다(예전엔 마우스를 올린 칸·고른 칸에만 보였다). 올리면 밝아진다.
            glyphButton(context, this.textRenderer, "❌", bx, by, 0xFFFF5555, hoveredBlock == i);
        }
        if (this.hasScrollbar()) {
            int sbX = this.scrollbarX();
            drawSprite(context, "widget/scroller_background", sbX, this.listTop, SCROLLBAR_W, this.trackH());
            int[] thumb = this.scrollbarThumb();
            drawSprite(context, "widget/scroller", sbX, thumb[0], SCROLLBAR_W, thumb[1]);
        }
        // 툴팁은 하나만 — 차단 버튼(누르면 생기는 일), 핑, 방송 표시(허용 스트리머·인증 여부), 다른 버전 순으로 본다.
        // 화면에 뜬 칸은 이미 필터를 통과한 것들이라 차단 버튼은 항상 "아직 안 차단됨"(X) 상태뿐이다(P2PBanManager 클래스 주석).
        int pingRow = this.pingIconAt(mouseX, mouseY);
        if (hoveredBlock >= 0) {
            context.drawTooltip(this.textRenderer, BLOCK_TOOLTIP_TEXT, mouseX, mouseY);
        } else if (pingRow >= 0) {
            context.drawTooltip(this.textRenderer, pingTooltip(this.rowRoom[pingRow]), mouseX, mouseY);
        } else if (hoveredBadge >= 0) {
            context.drawTooltip(this.textRenderer, broadcastTooltip(this.rowRoom[hoveredBadge]), mouseX, mouseY);
        } else if (hoveredMaker >= 0) {
            context.drawTooltip(this.textRenderer, MAKER_TOOLTIP_TEXT, mouseX, mouseY);
        } else if (hoveredDiscordOnly >= 0) {
            context.drawTooltip(this.textRenderer, DISCORD_ONLY_TOOLTIP_TEXT, mouseX, mouseY);
        } else if (this.hoveredOtherVersionRow() >= 0) {
            context.drawTooltip(this.textRenderer, OTHER_VERSION_TOOLTIP_TEXT, mouseX, mouseY);
        }
    }
    //?}

    // 핑 막대 스프라이트 그리기 — 그리는 API가 1.21.2(RenderLayer)·1.21.6(RenderPipeline)·26.x(blitSprite)에서
    // 바뀌어 버전별로 나눈다. 툴팁 문구는 바닐라 서버 목록과 같은 번역 키("%s ms" / "Pinging...").
    //? if >=26.1 {
    /*private void drawPingSprite(GuiGraphicsExtractor context, String sprite, int x, int y) {
        context.blitSprite(net.minecraft.client.renderer.RenderPipelines.GUI_TEXTURED,
                net.minecraft.resources.Identifier.withDefaultNamespace(sprite), x, y, PING_W, PING_H);
    }

    private static Component pingTooltip(PublicRoomBrowser.RoomEntry r) {
        long ping = r.estimatedPingMs();
        return ping < 0 ? Component.translatable("multiplayer.status.pinging")
                : Component.translatable("multiplayer.status.ping", ping);
    }

    *///?}

    //? if >=1.21.6 <26.1 {
    /*private void drawPingSprite(DrawContext context, String sprite, int x, int y) {
        context.drawGuiTexture(net.minecraft.client.gl.RenderPipelines.GUI_TEXTURED,
                net.minecraft.util.Identifier.ofVanilla(sprite), x, y, PING_W, PING_H);
    }
    *///?}
    //? if >=1.21.2 <1.21.6 {
    private void drawPingSprite(DrawContext context, String sprite, int x, int y) {
        context.drawGuiTexture(net.minecraft.client.render.RenderLayer::getGuiTextured,
                net.minecraft.util.Identifier.ofVanilla(sprite), x, y, PING_W, PING_H);
    }
    //?}
    //? if <1.21.2 {
    /*private void drawPingSprite(DrawContext context, String sprite, int x, int y) {
        context.drawGuiTexture(net.minecraft.util.Identifier.ofVanilla(sprite), x, y, PING_W, PING_H);
    }
    *///?}
    // ❌·♻·⚡·📶 전부 폭이 이모지마다 달라 고정 오프셋으로는 못 맞춘다 — 버튼 폭 안에서 실측
    // 너비로 가운데 정렬한다(가로). 세로는 전부 9px 높이라 BLOCK_X_DY 하나로 공통 중앙 정렬된다.
    //? if >=26.1 {
    /*static int glyphX(net.minecraft.client.gui.Font font, String glyph, int boxX) {
        return boxX + (BLOCK_BTN - font.width(glyph)) / 2;
    }
    *///?} else {
    static int glyphX(net.minecraft.client.font.TextRenderer font, String glyph, int boxX) {
        return boxX + (BLOCK_BTN - font.getWidth(glyph)) / 2;
    }
    //?}

    // ❌·⚡·♻ 아이콘만 실측 중앙 위치에서 살짝 처져 보여서 미세 조정한다.
    // ❌·♻는 아래로 1px(가로는 우측 보정 뒤 다시 왼쪽으로 1px 요청받아 결과적으로 0),
    // ⚡는 아래로 1px + 오른쪽으로 1px, 신고 버튼 ⚠도 우측 하단으로 1px씩.
    static int glyphNudgeX(String glyph) {
        if (glyph.equals("⚡") || glyph.equals("⚠")) return 1;
        return 0;
    }

    static int glyphNudgeY(String glyph) {
        return glyph.equals("❌") || glyph.equals("⚡") || glyph.equals("♻") || glyph.equals("⚠") ? 1 : 0;
    }

    // 아이콘 버튼 한 칸(회색 바탕 + 테두리 + 가운데 정렬 아이콘) — 방 목록의 ❌와 차단 목록의
    // ❌/♻/⚡/📶가 전부 같은 모양이어야 하므로 그리는 곳을 여기 하나로 모았다. 예전엔 화면마다
    // 이 세 줄을 각자 그려서 같은 동작인데 아이콘·색이 어긋나는 버그가 났다
    // (BlockedPlayersScreen 클래스 주석 참고). 방장 표시(📶)는 클릭이 안 되니 hovered=false로 부른다.
    // 테두리 메서드 이름이 1.21.9(drawStrokedRectangle)·26.1(outline)에서 바뀌어 셋으로 나눈다.
    //? if >=26.1 {
    /*static void glyphButton(GuiGraphicsExtractor ctx, net.minecraft.client.gui.Font font, String glyph,
                            int x, int y, int color, boolean hovered) {
        ctx.fill(x, y, x + BLOCK_BTN, y + BLOCK_BTN, hovered ? BLOCK_BTN_HOVER_COLOR : BLOCK_BTN_COLOR);
        ctx.outline(x, y, BLOCK_BTN, BLOCK_BTN, hovered ? ROW_BORDER_HOVER_COLOR : ROW_BORDER_COLOR);
        ctx.text(font, glyph, glyphX(font, glyph, x) + glyphNudgeX(glyph), y + BLOCK_X_DY + glyphNudgeY(glyph), color);
    }
    *///?}
    //? if >=1.21.9 <26.1 {
    /*static void glyphButton(DrawContext ctx, net.minecraft.client.font.TextRenderer font, String glyph,
                            int x, int y, int color, boolean hovered) {
        ctx.fill(x, y, x + BLOCK_BTN, y + BLOCK_BTN, hovered ? BLOCK_BTN_HOVER_COLOR : BLOCK_BTN_COLOR);
        ctx.drawStrokedRectangle(x, y, BLOCK_BTN, BLOCK_BTN, hovered ? ROW_BORDER_HOVER_COLOR : ROW_BORDER_COLOR);
        ctx.drawTextWithShadow(font, Text.literal(glyph), glyphX(font, glyph, x) + glyphNudgeX(glyph), y + BLOCK_X_DY + glyphNudgeY(glyph), color);
    }
    *///?}
    //? if <1.21.9 {
    static void glyphButton(DrawContext ctx, net.minecraft.client.font.TextRenderer font, String glyph,
                            int x, int y, int color, boolean hovered) {
        ctx.fill(x, y, x + BLOCK_BTN, y + BLOCK_BTN, hovered ? BLOCK_BTN_HOVER_COLOR : BLOCK_BTN_COLOR);
        ctx.drawBorder(x, y, BLOCK_BTN, BLOCK_BTN, hovered ? ROW_BORDER_HOVER_COLOR : ROW_BORDER_COLOR);
        ctx.drawTextWithShadow(font, Text.literal(glyph), glyphX(font, glyph, x) + glyphNudgeX(glyph), y + BLOCK_X_DY + glyphNudgeY(glyph), color);
    }
    //?}

    // 방송 허용 표시 — 9×8 작은 TV(테두리 + 안테나 두 가닥). 📺 글리프는 글꼴(유니폰트)에 따라 폭·모양이 달라 픽셀로 그린다.
    private static final int[][] BADGE_PIXELS = {
            {0, 2, 9, 3}, {0, 7, 9, 8}, {0, 3, 1, 7}, {8, 3, 9, 7},
            {2, 0, 3, 1}, {3, 1, 4, 2}, {6, 0, 7, 1}, {5, 1, 6, 2}};
    // 디스코드 인증자만 입장 표시 — 같은 9×8 칸의 자물쇠, 옅은 디스코드 색.
    private static final int[][] DISCORD_ONLY_PIXELS = {
            {3, 0, 6, 1}, {2, 1, 3, 3}, {6, 1, 7, 3}, {1, 3, 8, 4}, {1, 4, 4, 6}, {5, 4, 8, 6}, {1, 6, 8, 7}};
    private static final int DISCORD_ONLY_COLOR = 0xFF9DA5F7;
    // Maker 표시 — 곡괭이 아이콘(디스코드 색 글리프, 바탕 없음). 마우스를 올리면 설명(maker_tip)이 뜬다.
    private static final String MAKER_LABEL = "⛏";
    private static final int MAKER_PAD = 0, MAKER_GAP = 4, MAKER_H = 11, MAKER_COLOR = 0xFF5865F2;

    /** 방송 표시 위인지 — 9×8이라 작아서 2px씩 넓혀 판정한다. */
    private static boolean overBadge(int mouseX, int mouseY, int x, int y) {
        return mouseX >= x - 2 && mouseX < x + BADGE_W + 2 && mouseY >= y - 2 && mouseY < y + BADGE_H + 2;
    }

    /** 정원이 찬 방 — 인원을 빨갛게 그린다. */
    private static boolean isFull(PublicRoomBrowser.RoomEntry r) {
        return r.maxPlayers() > 0 && r.currentPlayers() >= r.maxPlayers();
    }

    // 방송 표시 툴팁 — 방송 허용 안내, 그리고 방장이 적은 허용 스트리머 이름(P2PConfig.streamerTagsOf, 최대 5개). 이름마다
    // 서버가 서명한 방송인 목록(Roles)에 같은 치지직 채널이 있으면 인증, 없으면 미인증을 붙인다 — 이름은 방장이 마음대로
    // 적을 수 있어서, 남의 유명 채널 이름을 걸어 사람을 모으는 방을 가려내려는 것. 목록을 아직 못 받았으면 둘 다 붙이지 않는다.
    //? if >=26.1 {
    /*private static void drawBroadcastIcon(GuiGraphicsExtractor context, int x, int y) {
        for (int[] p : BADGE_PIXELS) context.fill(x + p[0], y + p[1], x + p[2], y + p[3], BADGE_COLOR);
    }

    private static void drawDiscordOnlyIcon(GuiGraphicsExtractor context, int x, int y) {
        for (int[] p : DISCORD_ONLY_PIXELS) context.fill(x + p[0], y + p[1], x + p[2], y + p[3], DISCORD_ONLY_COLOR);
    }

    private static void drawMakerTag(GuiGraphicsExtractor context, net.minecraft.client.gui.Font font, int x, int y, int w) {
        context.text(font, MAKER_LABEL, x + MAKER_PAD, y + 1, MAKER_COLOR);
    }

    private static List<Component> broadcastTooltip(PublicRoomBrowser.RoomEntry r) {
        List<Component> lines = new java.util.ArrayList<>();
        lines.add(Component.translatable("instant-p2p.room_list.broadcast_tip.title"));
        lines.add(Component.translatable("instant-p2p.room_list.broadcast_tip.body").withStyle(ChatFormatting.GRAY));
        List<String> streamers = kfc.udp.client.util.P2PConfig.streamerTagsOf(r.channel());
        if (streamers.isEmpty()) {
            lines.add(Component.translatable("instant-p2p.room_list.broadcast_tip.streamers_none"));
            return lines;
        }
        lines.add(Component.translatable("instant-p2p.room_list.broadcast_tip.streamers"));
        boolean known = kfc.udp.client.room.Roles.isLoaded();
        for (String name : streamers) {
            var line = Component.literal(" · " + name);
            if (known) {
                boolean linked = kfc.udp.client.room.Roles.isLinkedStreamerChannel(name);
                line.append("  ").append(Component.translatable(linked
                                ? "instant-p2p.room_list.broadcast_tip.verified" : "instant-p2p.room_list.broadcast_tip.unverified")
                        .withStyle(linked ? ChatFormatting.GREEN : ChatFormatting.GRAY));
            }
            lines.add(line);
        }
        return lines;
    }
    *///?} else {
    private static void drawBroadcastIcon(DrawContext context, int x, int y) {
        for (int[] p : BADGE_PIXELS) context.fill(x + p[0], y + p[1], x + p[2], y + p[3], BADGE_COLOR);
    }

    private static void drawDiscordOnlyIcon(DrawContext context, int x, int y) {
        for (int[] p : DISCORD_ONLY_PIXELS) context.fill(x + p[0], y + p[1], x + p[2], y + p[3], DISCORD_ONLY_COLOR);
    }

    private static void drawMakerTag(DrawContext context, net.minecraft.client.font.TextRenderer font, int x, int y, int w) {
        context.drawTextWithShadow(font, MAKER_LABEL, x + MAKER_PAD, y + 1, MAKER_COLOR);
    }

    private static List<Text> broadcastTooltip(PublicRoomBrowser.RoomEntry r) {
        List<Text> lines = new java.util.ArrayList<>();
        lines.add(Text.translatable("instant-p2p.room_list.broadcast_tip.title"));
        lines.add(Text.translatable("instant-p2p.room_list.broadcast_tip.body").formatted(net.minecraft.util.Formatting.GRAY));
        List<String> streamers = kfc.udp.client.util.P2PConfig.streamerTagsOf(r.channel());
        if (streamers.isEmpty()) {
            lines.add(Text.translatable("instant-p2p.room_list.broadcast_tip.streamers_none"));
            return lines;
        }
        lines.add(Text.translatable("instant-p2p.room_list.broadcast_tip.streamers"));
        boolean known = kfc.udp.client.room.Roles.isLoaded();
        for (String name : streamers) {
            var line = Text.literal(" · " + name);
            if (known) {
                boolean linked = kfc.udp.client.room.Roles.isLinkedStreamerChannel(name);
                line.append("  ").append(Text.translatable(linked
                                ? "instant-p2p.room_list.broadcast_tip.verified" : "instant-p2p.room_list.broadcast_tip.unverified")
                        .formatted(linked ? net.minecraft.util.Formatting.GREEN : net.minecraft.util.Formatting.GRAY));
            }
            lines.add(line);
        }
        return lines;
    }
    //?}

    // 바닐라 버튼 클릭음 — 위젯이 아니라 직접 그린 버튼(차단 x, 팝업 확인/취소 등)은 소리를 안 내서 따로 튼다.
    // 정적 도우미가 1.21.2(ClickableWidget.playClickSound)·26.x(AbstractWidget.playButtonClickSound)에서 생겼고,
    // 그 전은 바닐라 버튼이 하던 대로 직접 재생한다.
    //? if >=26.1 {
    /*public static void playClick() {
        net.minecraft.client.gui.components.AbstractWidget.playButtonClickSound(
                net.minecraft.client.Minecraft.getInstance().getSoundManager());
    }
    *///?}
    //? if >=1.21.2 <26.1 {
    public static void playClick() {
        net.minecraft.client.gui.widget.ClickableWidget.playClickSound(
                net.minecraft.client.MinecraftClient.getInstance().getSoundManager());
    }
    //?}
    //? if <1.21.2 {
    /*public static void playClick() {
        net.minecraft.client.MinecraftClient.getInstance().getSoundManager().play(
                net.minecraft.client.sound.PositionedSoundInstance.master(net.minecraft.sound.SoundEvents.UI_BUTTON_CLICK, 1.0F));
    }
    *///?}

    // 스프라이트 한 장 그리기(ConfirmPopup 버튼 등) — API가 1.21.2·1.21.6·26.x에서 바뀌어 넷으로 나눈다.
    //? if >=26.1 {
    /*public static void drawSprite(GuiGraphicsExtractor context, String sprite, int x, int y, int w, int h) {
        context.blitSprite(net.minecraft.client.renderer.RenderPipelines.GUI_TEXTURED,
                net.minecraft.resources.Identifier.withDefaultNamespace(sprite), x, y, w, h);
    }
    *///?}
    //? if >=1.21.6 <26.1 {
    /*public static void drawSprite(DrawContext context, String sprite, int x, int y, int w, int h) {
        context.drawGuiTexture(net.minecraft.client.gl.RenderPipelines.GUI_TEXTURED,
                net.minecraft.util.Identifier.ofVanilla(sprite), x, y, w, h);
    }
    *///?}
    //? if >=1.21.2 <1.21.6 {
    public static void drawSprite(DrawContext context, String sprite, int x, int y, int w, int h) {
        context.drawGuiTexture(net.minecraft.client.render.RenderLayer::getGuiTextured,
                net.minecraft.util.Identifier.ofVanilla(sprite), x, y, w, h);
    }
    //?}
    //? if <1.21.2 {
    /*public static void drawSprite(DrawContext context, String sprite, int x, int y, int w, int h) {
        context.drawGuiTexture(net.minecraft.util.Identifier.ofVanilla(sprite), x, y, w, h);
    }
    *///?}

    // 텍스처 한 장(texW×texH 를 w×h 에 바둑판으로 — 탭 줄의 머리 구분선·메뉴 바탕) — 그리는 API 가 1.21.2·1.21.6·26.x 에서
    // 바뀌어 넷으로 나눈다(RoomWizardScreen.Gfx 의 구분선 그리기와 같은 호출).
    //? if >=26.1 {
    /*static void drawTexture(GuiGraphicsExtractor context, String texture, int x, int y, int w, int h, int texW, int texH) {
        context.blit(net.minecraft.client.renderer.RenderPipelines.GUI_TEXTURED,
                net.minecraft.resources.Identifier.withDefaultNamespace(texture), x, y, 0f, 0f, w, h, texW, texH);
    }

    static void drawIcon16(GuiGraphicsExtractor context, String texture, int x, int y) {
        drawTexture(context, texture, x, y, 16, 16, 16, 16);
    }
    *///?}
    //? if >=1.21.6 <26.1 {
    /*static void drawTexture(DrawContext context, String texture, int x, int y, int w, int h, int texW, int texH) {
        context.drawTexture(net.minecraft.client.gl.RenderPipelines.GUI_TEXTURED,
                net.minecraft.util.Identifier.ofVanilla(texture), x, y, 0f, 0f, w, h, texW, texH);
    }
    *///?}
    //? if >=1.21.2 <1.21.6 {
    static void drawTexture(DrawContext context, String texture, int x, int y, int w, int h, int texW, int texH) {
        context.drawTexture(net.minecraft.client.render.RenderLayer::getGuiTextured,
                net.minecraft.util.Identifier.ofVanilla(texture), x, y, 0f, 0f, w, h, texW, texH);
    }
    //?}
    //? if <1.21.2 {
    /*static void drawTexture(DrawContext context, String texture, int x, int y, int w, int h, int texW, int texH) {
        com.mojang.blaze3d.systems.RenderSystem.enableBlend();
        context.drawTexture(net.minecraft.util.Identifier.ofVanilla(texture), x, y, 0f, 0f, w, h, texW, texH);
        com.mojang.blaze3d.systems.RenderSystem.disableBlend();
    }
    *///?}

    // 16×16 텍스처 한 장(아래 줄 [규칙·약관] 버튼의 책 그림 = 바닐라 책 아이템 그림).
    //? if <26.1 {
    static void drawIcon16(DrawContext context, String texture, int x, int y) {
        drawTexture(context, texture, x, y, 16, 16, 16, 16);
    }
    //?}

    // 가로 스크롤바 — 바닐라 서버 목록의 세로 스크롤바 스프라이트(widget/scroller[_background], 6px 폭 nine-slice)를
    // 6×len 세로로 그린 뒤 시계 방향 90° 돌려 len×6 가로로 눕힌다. 행렬 API가 1.21.6(MatrixStack → Matrix3x2fStack)에서,
    // 스프라이트 API가 1.21.2·1.21.6·26.x에서 바뀌어 넷으로 나눈다. 차단 목록 화면도 같이 쓴다.
    //? if >=26.1 {
    /*static void drawHScroller(GuiGraphicsExtractor context, String sprite, int x, int y, int len) {
        context.pose().pushMatrix();
        context.pose().translate(x + len, y);
        context.pose().rotate((float) (Math.PI / 2));
        context.blitSprite(net.minecraft.client.renderer.RenderPipelines.GUI_TEXTURED,
                net.minecraft.resources.Identifier.withDefaultNamespace(sprite), 0, 0, SCROLLBAR_W, len);
        context.pose().popMatrix();
    }
    *///?}
    //? if >=1.21.6 <26.1 {
    /*static void drawHScroller(DrawContext context, String sprite, int x, int y, int len) {
        context.getMatrices().pushMatrix();
        context.getMatrices().translate(x + len, y);
        context.getMatrices().rotate((float) (Math.PI / 2));
        context.drawGuiTexture(net.minecraft.client.gl.RenderPipelines.GUI_TEXTURED,
                net.minecraft.util.Identifier.ofVanilla(sprite), 0, 0, SCROLLBAR_W, len);
        context.getMatrices().popMatrix();
    }
    *///?}
    //? if >=1.21.2 <1.21.6 {
    static void drawHScroller(DrawContext context, String sprite, int x, int y, int len) {
        context.getMatrices().push();
        context.getMatrices().translate(x + len, y, 0);
        context.getMatrices().multiply(new org.joml.Quaternionf().rotationZ((float) (Math.PI / 2)));
        context.drawGuiTexture(net.minecraft.client.render.RenderLayer::getGuiTextured,
                net.minecraft.util.Identifier.ofVanilla(sprite), 0, 0, SCROLLBAR_W, len);
        context.getMatrices().pop();
    }
    //?}
    //? if <1.21.2 {
    /*static void drawHScroller(DrawContext context, String sprite, int x, int y, int len) {
        context.getMatrices().push();
        context.getMatrices().translate(x + len, y, 0);
        context.getMatrices().multiply(new org.joml.Quaternionf().rotationZ((float) (Math.PI / 2)));
        context.drawGuiTexture(net.minecraft.util.Identifier.ofVanilla(sprite), 0, 0, SCROLLBAR_W, len);
        context.getMatrices().pop();
    }
    *///?}

    //? if <26.1 {
    private static Text pingTooltip(PublicRoomBrowser.RoomEntry r) {
        long ping = r.estimatedPingMs();
        return ping < 0 ? Text.translatable("multiplayer.status.pinging")
                : Text.translatable("multiplayer.status.ping", ping);
    }

    //?}

    // ESC 는 메인 메뉴로 바로 간다 — 이 화면은 멀티플레이 화면의 한 탭이라 부모(서버 목록)로 가면 ESC 를 두 번 눌러야 나간다.
    // 서버 목록으로는 맨 위 [서버 목록] 탭(backToServerList)으로 간다.
    //? if >=26.1 {
    /*@Override
    public void onClose() {
        Objects.requireNonNull(this.minecraft).setScreenAndShow(new net.minecraft.client.gui.screens.TitleScreen());
    }

    private void backToServerList() {
        Objects.requireNonNull(this.minecraft).setScreenAndShow(this.parent);
    }

    // 칸 폭을 넘는 제목은 끝을 …로 줄인다.
    private int textW(String s) { return this.font.width(s); }

    private String trimW(String s, int w) { return this.font.plainSubstrByWidth(s, w); }

    private String fitTitle(String title, int w) {
        if (this.font.width(title) <= w) return title;
        return this.font.plainSubstrByWidth(title, w - this.font.width("…")) + "…";
    }
    *///?} else {
    @Override
    public void close() {
        Objects.requireNonNull(this.client).setScreen(new net.minecraft.client.gui.screen.TitleScreen());
    }

    private void backToServerList() {
        Objects.requireNonNull(this.client).setScreen(this.parent);
    }

    // 칸 폭을 넘는 제목은 끝을 …로 줄인다.
    private int textW(String s) { return this.textRenderer.getWidth(s); }

    private String trimW(String s, int w) { return this.textRenderer.trimToWidth(s, w); }

    private String fitTitle(String title, int w) {
        if (this.textRenderer.getWidth(title) <= w) return title;
        return this.textRenderer.trimToWidth(title, w - this.textRenderer.getWidth("…")) + "…";
    }
    //?}
}
