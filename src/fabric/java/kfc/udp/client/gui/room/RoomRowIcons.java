package kfc.udp.client.gui.room;

import static kfc.udp.client.gui.room.RoomListScreen.*;

import kfc.udp.core.room.PublicRoomBrowser;
//? if >=26.1 {
/*import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
*///?} else {
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.text.Text;
//?}

import java.util.List;

/**
 * 방 목록 칸 안의 작은 그림들 — 핑 막대, ❌·♻·⚡ 같은 글리프 버튼, 방송·디스코드 전용 표시, Maker 표시와 그 툴팁.
 * 칸 배치(RoomListScreen)와 차단 목록(BlockedPlayersScreen)이 같은 모양을 쓰도록 한곳에 모았다.
 */
final class RoomRowIcons {
    private RoomRowIcons() {
    }

    // 핑 막대 스프라이트 그리기 — 그리는 API가 1.21.2(RenderLayer)·1.21.6(RenderPipeline)·26.x(blitSprite)에서
    // 바뀌어 버전별로 나눈다. 툴팁 문구는 바닐라 서버 목록과 같은 번역 키("%s ms" / "Pinging...").
    //? if >=26.1 {
    /*static void drawPingSprite(GuiGraphicsExtractor context, String sprite, int x, int y) {
        context.blitSprite(net.minecraft.client.renderer.RenderPipelines.GUI_TEXTURED,
                net.minecraft.resources.Identifier.withDefaultNamespace(sprite), x, y, PING_W, PING_H);
    }

    static Component pingTooltip(PublicRoomBrowser.RoomEntry r) {
        long ping = r.estimatedPingMs();
        return ping < 0 ? Component.translatable("multiplayer.status.pinging")
                : Component.translatable("multiplayer.status.ping", ping);
    }

    *///?}

    //? if >=1.21.6 <26.1 {
    /*static void drawPingSprite(DrawContext context, String sprite, int x, int y) {
        context.drawGuiTexture(net.minecraft.client.gl.RenderPipelines.GUI_TEXTURED,
                net.minecraft.util.Identifier.ofVanilla(sprite), x, y, PING_W, PING_H);
    }
    *///?}
    //? if >=1.21.2 <1.21.6 {
    static void drawPingSprite(DrawContext context, String sprite, int x, int y) {
        context.drawGuiTexture(net.minecraft.client.render.RenderLayer::getGuiTextured,
                net.minecraft.util.Identifier.ofVanilla(sprite), x, y, PING_W, PING_H);
    }
    //?}
    //? if <1.21.2 {
    /*static void drawPingSprite(DrawContext context, String sprite, int x, int y) {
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
    static final int[][] BADGE_PIXELS = {
            {0, 2, 9, 3}, {0, 7, 9, 8}, {0, 3, 1, 7}, {8, 3, 9, 7},
            {2, 0, 3, 1}, {3, 1, 4, 2}, {6, 0, 7, 1}, {5, 1, 6, 2}};
    // 디스코드 인증자만 입장 표시 — 같은 9×8 칸의 자물쇠, 옅은 디스코드 색.
    static final int[][] DISCORD_ONLY_PIXELS = {
            {3, 0, 6, 1}, {2, 1, 3, 3}, {6, 1, 7, 3}, {1, 3, 8, 4}, {1, 4, 4, 6}, {5, 4, 8, 6}, {1, 6, 8, 7}};
    static final int DISCORD_ONLY_COLOR = 0xFF9DA5F7;
    // Maker 표시 — 곡괭이 아이콘(디스코드 색 글리프, 바탕 없음). 마우스를 올리면 설명(maker_tip)이 뜬다.
    static final String MAKER_LABEL = "⛏";
    static final int MAKER_PAD = 0, MAKER_GAP = 4, MAKER_H = 11, MAKER_COLOR = 0xFF5865F2;

    /** 방송 표시 위인지 — 9×8이라 작아서 2px씩 넓혀 판정한다. */
    static boolean overBadge(int mouseX, int mouseY, int x, int y) {
        return mouseX >= x - 2 && mouseX < x + BADGE_W + 2 && mouseY >= y - 2 && mouseY < y + BADGE_H + 2;
    }

    /** 정원이 찬 방 — 인원을 빨갛게 그린다. */
    static boolean isFull(PublicRoomBrowser.RoomEntry r) {
        return r.maxPlayers() > 0 && r.currentPlayers() >= r.maxPlayers();
    }

    // 방송 표시 툴팁 — 방송 허용 안내, 그리고 방장이 적은 허용 스트리머 이름(P2PConfig.streamerTagsOf, 최대 5개). 이름마다
    // 서버가 서명한 방송인 목록(Roles)에 같은 치지직 채널이 있으면 인증, 없으면 미인증을 붙인다 — 이름은 방장이 마음대로
    // 적을 수 있어서, 남의 유명 채널 이름을 걸어 사람을 모으는 방을 가려내려는 것. 목록을 아직 못 받았으면 둘 다 붙이지 않는다.
    //? if >=26.1 {
    /*static void drawBroadcastIcon(GuiGraphicsExtractor context, int x, int y) {
        for (int[] p : BADGE_PIXELS) context.fill(x + p[0], y + p[1], x + p[2], y + p[3], BADGE_COLOR);
    }

    static void drawDiscordOnlyIcon(GuiGraphicsExtractor context, int x, int y) {
        for (int[] p : DISCORD_ONLY_PIXELS) context.fill(x + p[0], y + p[1], x + p[2], y + p[3], DISCORD_ONLY_COLOR);
    }

    static void drawMakerTag(GuiGraphicsExtractor context, net.minecraft.client.gui.Font font, int x, int y, int w) {
        context.text(font, MAKER_LABEL, x + MAKER_PAD, y + 1, MAKER_COLOR);
    }

    static List<Component> broadcastTooltip(PublicRoomBrowser.RoomEntry r) {
        List<Component> lines = new java.util.ArrayList<>();
        lines.add(Component.translatable("instant-p2p.room_list.broadcast_tip.title"));
        lines.add(Component.translatable("instant-p2p.room_list.broadcast_tip.body").withStyle(ChatFormatting.GRAY));
        List<String> streamers = kfc.udp.core.config.P2PConfig.streamerTagsOf(r.channel());
        if (streamers.isEmpty()) {
            lines.add(Component.translatable("instant-p2p.room_list.broadcast_tip.streamers_none"));
            return lines;
        }
        lines.add(Component.translatable("instant-p2p.room_list.broadcast_tip.streamers"));
        boolean known = kfc.udp.core.room.Roles.isLoaded();
        for (String name : streamers) {
            var line = Component.literal(" · " + name);
            if (known) {
                boolean linked = kfc.udp.core.room.Roles.isLinkedStreamerChannel(name);
                line.append("  ").append(Component.translatable(linked
                                ? "instant-p2p.room_list.broadcast_tip.verified" : "instant-p2p.room_list.broadcast_tip.unverified")
                        .withStyle(linked ? ChatFormatting.GREEN : ChatFormatting.GRAY));
            }
            lines.add(line);
        }
        return lines;
    }
    *///?} else {
    static void drawBroadcastIcon(DrawContext context, int x, int y) {
        for (int[] p : BADGE_PIXELS) context.fill(x + p[0], y + p[1], x + p[2], y + p[3], BADGE_COLOR);
    }

    static void drawDiscordOnlyIcon(DrawContext context, int x, int y) {
        for (int[] p : DISCORD_ONLY_PIXELS) context.fill(x + p[0], y + p[1], x + p[2], y + p[3], DISCORD_ONLY_COLOR);
    }

    static void drawMakerTag(DrawContext context, net.minecraft.client.font.TextRenderer font, int x, int y, int w) {
        context.drawTextWithShadow(font, MAKER_LABEL, x + MAKER_PAD, y + 1, MAKER_COLOR);
    }

    static List<Text> broadcastTooltip(PublicRoomBrowser.RoomEntry r) {
        List<Text> lines = new java.util.ArrayList<>();
        lines.add(Text.translatable("instant-p2p.room_list.broadcast_tip.title"));
        lines.add(Text.translatable("instant-p2p.room_list.broadcast_tip.body").formatted(net.minecraft.util.Formatting.GRAY));
        List<String> streamers = kfc.udp.core.config.P2PConfig.streamerTagsOf(r.channel());
        if (streamers.isEmpty()) {
            lines.add(Text.translatable("instant-p2p.room_list.broadcast_tip.streamers_none"));
            return lines;
        }
        lines.add(Text.translatable("instant-p2p.room_list.broadcast_tip.streamers"));
        boolean known = kfc.udp.core.room.Roles.isLoaded();
        for (String name : streamers) {
            var line = Text.literal(" · " + name);
            if (known) {
                boolean linked = kfc.udp.core.room.Roles.isLinkedStreamerChannel(name);
                line.append("  ").append(Text.translatable(linked
                                ? "instant-p2p.room_list.broadcast_tip.verified" : "instant-p2p.room_list.broadcast_tip.unverified")
                        .formatted(linked ? net.minecraft.util.Formatting.GREEN : net.minecraft.util.Formatting.GRAY));
            }
            lines.add(line);
        }
        return lines;
    }
    //?}

    //? if <26.1 {
    static Text pingTooltip(PublicRoomBrowser.RoomEntry r) {
        long ping = r.estimatedPingMs();
        return ping < 0 ? Text.translatable("multiplayer.status.pinging")
                : Text.translatable("multiplayer.status.ping", ping);
    }

    //?}
}
