package kfc.udp.client.signaling;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * 신고하는 순간 <b>내 클라이언트에 로드된 모든 간판(매달린 간판 포함) 글</b>을 읽는다 — 방장이 만든 기록이 아니라 서버가 나에게 실제로 보낸 내용이다(방장 모드가 조작돼도
 * 접속자가 본 간판은 바꿀 수 없다). 신고에 같이 보내며 서버는 이 글에도 금칙어·개인정보 분석을 돌린다(evidence.go). 내 모드가 조작됐으면 거짓일 수 있어
 * 서버는 참고로만 쓴다. 클라이언트 스레드(신고 버튼)에서만 부른다.
 * <p>
 * 로드된 청크(시야 거리 안)의 간판을 가까운 순 {@value #MAX_SIGNS}개까지, 앞·뒤 면의 네 줄을 " / "로 이어 256자까지. 이 클래스 밖에는 게임 타입을 두지 않는다.
 * <p>
 * <b>방장 월드와 맞춰 보기</b>: 간판마다 차원·좌표를 같이 보내면 서버가 방장 모드에게 그 위치의 글을 물어({@link #hostAnswer}) 신고자의 글과 맞춰 본다(evidence/report.go).
 * 신고자 모드와 방장 모드가 <b>둘 다 같은 말</b>을 해야 일치로 표시되므로, 한쪽만 조작해서는 일치를 만들 수 없다(둘이 한패이면 못 막는다).
 * <p>
 * <b>내가 본 변화</b>: 모드 방에 있는 동안 {@value #OBSERVE_TICKS} 틱마다 로드된 간판을 훑어, 간판마다 처음 본 시각과 바뀌기 전 글(최대 {@value #MAX_PREV}개)을 <b>메모리에만</b> 둔다.
 * 신고할 때만 같이 나가고 파일에는 쓰지 않으며 방을 떠나면 지운다. 클라이언트가 받는 정보에는 <b>누가 썼는지가 없다</b> — 작성자는 모르고, "이 글이 언제 나타났고 무엇이었는지"만 안다.
 */
public final class SignSnapshot {

    private static final int MAX_SIGNS = 200;
    /** 시야 거리 최대(32청크)까지 — 안 받은 청크는 getChunk(…, false)가 null 이라 건너뛴다. */
    private static final int RADIUS_CHUNKS = 32;
    private static final int MAX_TEXT = 256;
    private static final int OBSERVE_TICKS = 200;
    private static final int MAX_PREV = 3;
    private static final int MAX_TRACKED = 3000;
    /** 방장 모드가 돌려줄 답의 크기 상한 — 서버가 방장에게서 받는 메시지 한도(64KB) 아래로. */
    private static final int MAX_REPLY_BYTES = 48 << 10;

    private SignSnapshot() {}

    /** 게임에서 읽은 간판 하나. key = 차원+좌표. */
    private record Raw(String key, String dim, String text, int x, int y, int z) {}

    private record Prev(long at, String text) {}

    private static final class Hist {
        String text;
        long first;
        final List<Prev> prev = new ArrayList<>(); // 최신이 앞
    }

    private static final Map<String, Hist> history = new HashMap<>();
    private static int tickCount = 0;

    /** 한 번만 부른다(KfcudpClient 초기화). */
    public static void register() {
        net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents.END_CLIENT_TICK.register(c -> {
            if (!inWorld() || !kfc.udp.client.DevBadge.isP2pSessionActive()) { // 방을 떠나면 지운다
                if (!history.isEmpty()) history.clear();
                tickCount = 0;
                return;
            }
            if (++tickCount % OBSERVE_TICKS == 0) {
                try {
                    observe();
                } catch (Throwable ignored) { // 게임 구조가 예상과 다르면 이 기록만 포기한다
                }
            }
        });
    }

    /** 지금 로드된 간판을 훑어 변화를 기록한다. */
    private static void observe() {
        List<Raw> raws = new ArrayList<>();
        scan(raws);
        long now = System.currentTimeMillis();
        for (Raw r : raws) {
            Hist h = history.get(r.key());
            if (h == null) {
                if (history.size() >= MAX_TRACKED) continue;
                h = new Hist();
                h.text = r.text();
                h.first = now;
                history.put(r.key(), h);
            } else if (!h.text.equals(r.text())) {
                h.prev.add(0, new Prev(now, h.text)); // 바뀌기 전 글과 바뀐 시각
                while (h.prev.size() > MAX_PREV) h.prev.remove(h.prev.size() - 1);
                h.text = r.text();
            }
        }
    }

    /** @return 서버로 보낼 {@code [{text, dist, d, x, y, z, first?, prev?[{t,text}]}]} — 월드에 없거나 실패하면 빈 배열 */
    public static JsonArray capture() {
        JsonArray out = new JsonArray();
        try {
            double[] me = playerPos();
            if (me == null) return out;
            List<Raw> raws = new ArrayList<>();
            scan(raws);
            raws.sort(Comparator.comparingDouble(r -> sq(r.x() - me[0]) + sq(r.y() - me[1]) + sq(r.z() - me[2])));
            observe(); // 방금 상태도 기록에 넣는다(신고 직전에 바뀐 글)
            for (int i = 0; i < Math.min(MAX_SIGNS, raws.size()); i++) {
                Raw r = raws.get(i);
                JsonObject o = new JsonObject();
                o.addProperty("text", r.text());
                o.addProperty("dist", (int) Math.sqrt(sq(r.x() - me[0]) + sq(r.y() - me[1]) + sq(r.z() - me[2])));
                o.addProperty("d", r.dim());
                o.addProperty("x", r.x());
                o.addProperty("y", r.y());
                o.addProperty("z", r.z());
                Hist h = history.get(r.key());
                if (h != null) {
                    o.addProperty("first", h.first);
                    if (!h.prev.isEmpty()) {
                        JsonArray prev = new JsonArray();
                        for (Prev p : h.prev) {
                            JsonObject po = new JsonObject();
                            po.addProperty("t", p.at());
                            po.addProperty("text", p.text());
                            prev.add(po);
                        }
                        o.add("prev", prev);
                    }
                }
                out.add(o);
            }
        } catch (Throwable t) { // 게임 구조가 예상과 다르면 간판만 포기한다 — 신고 자체는 간다
            return new JsonArray();
        }
        return out;
    }

    /**
     * <b>방장 쪽</b>: 서버가 신고 교차 확인으로 물은 간판 위치({@code [{i,d,x,y,z}]})의 글을 이 PC의 월드에서 읽어 {@code [{i,text}]} 로 돌려준다.
     * 로드된 청크만 읽고(청크를 새로 불러오지 않는다), 없거나 비었으면 그 항목은 뺀다. 서버 스레드에서 읽는다.
     */
    public static JsonArray hostAnswer(JsonArray items) {
        try {
            return readOnServerThread(items);
        } catch (Throwable t) {
            return new JsonArray();
        }
    }

    private static JsonArray readItems(Object server, JsonArray items) {
        JsonArray out = new JsonArray();
        int bytes = 0;
        for (JsonElement e : items) {
            if (out.size() >= MAX_SIGNS) break;
            try {
                JsonObject it = e.getAsJsonObject();
                String t = readAt(server, it.get("d").getAsString(), it.get("x").getAsInt(), it.get("y").getAsInt(), it.get("z").getAsInt());
                if (t == null) continue;
                if ((bytes += t.length() * 3 + 24) > MAX_REPLY_BYTES) break; // 한글은 UTF-8 로 3바이트
                JsonObject o = new JsonObject();
                o.addProperty("i", it.get("i").getAsInt());
                o.addProperty("text", t);
                out.add(o);
            } catch (RuntimeException ignored) { // 이상한 항목은 건너뛴다
            }
        }
        return out;
    }

    /** 차원 이름을 "minecraft:overworld" 꼴로 맞춘다 — 버전마다 ResourceKey 의 문자열 모양이 달라("ResourceKey[minecraft:dimension / minecraft:overworld]") 신고자와 방장이 같은 말을 쓰게. */
    private static String dimId(String s) {
        int i = s.lastIndexOf(" / ");
        if (i >= 0) s = s.substring(i + 3);
        int j = s.indexOf(']');
        return j >= 0 ? s.substring(0, j) : s;
    }

    private static double sq(double v) {
        return v * v;
    }

    private static String clip(String s) {
        return s.length() > MAX_TEXT ? s.substring(0, MAX_TEXT) : s;
    }

    // 간판(SignBlockEntity)은 매달린 간판(HangingSignBlockEntity)의 부모 클래스라 instanceof 하나로 둘 다 잡힌다.
    // textOf: 앞·뒤 면의 비지 않은 줄을 " / "로 이은 것(간판이 아니거나 비었으면 null) — 신고자 쪽 scan 과 방장 쪽 readAt 이 같은 모양을 쓴다.
    //? if >=26.3 {
    /*private static boolean inWorld() {
        net.minecraft.client.Minecraft mc = net.minecraft.client.Minecraft.getInstance();
        return mc.level != null && mc.player != null;
    }

    private static double[] playerPos() {
        net.minecraft.client.Minecraft mc = net.minecraft.client.Minecraft.getInstance();
        if (mc.level == null || mc.player == null) return null;
        return new double[]{mc.player.getX(), mc.player.getY(), mc.player.getZ()};
    }

    public static String signText(Object be) {
        return be instanceof net.minecraft.world.level.block.entity.BlockEntity b ? textOf(b) : null;
    }

    private static String textOf(net.minecraft.world.level.block.entity.BlockEntity be) {
        if (!(be instanceof net.minecraft.world.level.block.entity.SignBlockEntity sign)) return null;
        StringBuilder sb = new StringBuilder();
        for (net.minecraft.world.level.block.entity.SignTextSlot slot : net.minecraft.world.level.block.entity.SignTextSlot.values()) {
            for (net.minecraft.network.chat.Component line : sign.getText(slot).getMessages(false)) {
                String s = line.getString().trim();
                if (!s.isEmpty()) sb.append(sb.length() > 0 ? " / " : "").append(s);
            }
        }
        return sb.length() == 0 ? null : clip(sb.toString());
    }

    private static String readAt(Object serverObj, String dim, int x, int y, int z) {
        net.minecraft.server.MinecraftServer server = (net.minecraft.server.MinecraftServer) serverObj;
        for (net.minecraft.server.level.ServerLevel w : server.getAllLevels()) {
            if (!dimId(String.valueOf(w.dimension())).equals(dim)) continue;
            net.minecraft.core.BlockPos pos = new net.minecraft.core.BlockPos(x, y, z);
            if (!w.hasChunkAt(pos)) return null; // 청크를 새로 불러오지 않는다
            return textOf(w.getBlockEntity(pos));
        }
        return null;
    }

    private static JsonArray readOnServerThread(JsonArray items) throws Exception {
        net.minecraft.server.MinecraftServer server = net.minecraft.client.Minecraft.getInstance().getSingleplayerServer();
        if (server == null) return new JsonArray();
        return server.submit(() -> readItems(server, items)).get(5, java.util.concurrent.TimeUnit.SECONDS);
    }

    private static void scan(List<Raw> found) {
        net.minecraft.client.Minecraft mc = net.minecraft.client.Minecraft.getInstance();
        if (mc.level == null || mc.player == null) return;
        String dim = dimId(String.valueOf(mc.level.dimension()));
        int pcx = mc.player.blockPosition().getX() >> 4, pcz = mc.player.blockPosition().getZ() >> 4;
        for (int dx = -RADIUS_CHUNKS; dx <= RADIUS_CHUNKS; dx++) {
            for (int dz = -RADIUS_CHUNKS; dz <= RADIUS_CHUNKS; dz++) {
                net.minecraft.world.level.chunk.LevelChunk chunk = mc.level.getChunkSource()
                        .getChunk(pcx + dx, pcz + dz, net.minecraft.world.level.chunk.status.ChunkStatus.FULL, false);
                if (chunk == null) continue;
                for (net.minecraft.world.level.block.entity.BlockEntity be : chunk.getBlockEntities().values()) {
                    String text = textOf(be);
                    if (text == null) continue;
                    int x = be.getBlockPos().getX(), y = be.getBlockPos().getY(), z = be.getBlockPos().getZ();
                    found.add(new Raw(dim + ":" + x + "," + y + "," + z, dim, text, x, y, z));
                }
            }
        }
    }
    *///?} else if >=26.1 {
    /*private static boolean inWorld() {
        net.minecraft.client.Minecraft mc = net.minecraft.client.Minecraft.getInstance();
        return mc.level != null && mc.player != null;
    }

    private static double[] playerPos() {
        net.minecraft.client.Minecraft mc = net.minecraft.client.Minecraft.getInstance();
        if (mc.level == null || mc.player == null) return null;
        return new double[]{mc.player.getX(), mc.player.getY(), mc.player.getZ()};
    }

    public static String signText(Object be) {
        return be instanceof net.minecraft.world.level.block.entity.BlockEntity b ? textOf(b) : null;
    }

    private static String textOf(net.minecraft.world.level.block.entity.BlockEntity be) {
        if (!(be instanceof net.minecraft.world.level.block.entity.SignBlockEntity sign)) return null;
        StringBuilder sb = new StringBuilder();
        for (net.minecraft.world.level.block.entity.SignText face : new net.minecraft.world.level.block.entity.SignText[]{sign.getFrontText(), sign.getBackText()}) {
            for (net.minecraft.network.chat.Component line : face.getMessages(false)) {
                String s = line.getString().trim();
                if (!s.isEmpty()) sb.append(sb.length() > 0 ? " / " : "").append(s);
            }
        }
        return sb.length() == 0 ? null : clip(sb.toString());
    }

    private static String readAt(Object serverObj, String dim, int x, int y, int z) {
        net.minecraft.server.MinecraftServer server = (net.minecraft.server.MinecraftServer) serverObj;
        for (net.minecraft.server.level.ServerLevel w : server.getAllLevels()) {
            if (!dimId(String.valueOf(w.dimension())).equals(dim)) continue;
            net.minecraft.core.BlockPos pos = new net.minecraft.core.BlockPos(x, y, z);
            if (!w.hasChunkAt(pos)) return null; // 청크를 새로 불러오지 않는다
            return textOf(w.getBlockEntity(pos));
        }
        return null;
    }

    private static JsonArray readOnServerThread(JsonArray items) throws Exception {
        net.minecraft.server.MinecraftServer server = net.minecraft.client.Minecraft.getInstance().getSingleplayerServer();
        if (server == null) return new JsonArray();
        return server.submit(() -> readItems(server, items)).get(5, java.util.concurrent.TimeUnit.SECONDS);
    }

    private static void scan(List<Raw> found) {
        net.minecraft.client.Minecraft mc = net.minecraft.client.Minecraft.getInstance();
        if (mc.level == null || mc.player == null) return;
        String dim = dimId(String.valueOf(mc.level.dimension()));
        int pcx = mc.player.blockPosition().getX() >> 4, pcz = mc.player.blockPosition().getZ() >> 4;
        for (int dx = -RADIUS_CHUNKS; dx <= RADIUS_CHUNKS; dx++) {
            for (int dz = -RADIUS_CHUNKS; dz <= RADIUS_CHUNKS; dz++) {
                net.minecraft.world.level.chunk.LevelChunk chunk = mc.level.getChunkSource()
                        .getChunk(pcx + dx, pcz + dz, net.minecraft.world.level.chunk.status.ChunkStatus.FULL, false);
                if (chunk == null) continue;
                for (net.minecraft.world.level.block.entity.BlockEntity be : chunk.getBlockEntities().values()) {
                    String text = textOf(be);
                    if (text == null) continue;
                    int x = be.getBlockPos().getX(), y = be.getBlockPos().getY(), z = be.getBlockPos().getZ();
                    found.add(new Raw(dim + ":" + x + "," + y + "," + z, dim, text, x, y, z));
                }
            }
        }
    }
    *///?} else {
    private static boolean inWorld() {
        net.minecraft.client.MinecraftClient mc = net.minecraft.client.MinecraftClient.getInstance();
        return mc.world != null && mc.player != null;
    }

    private static double[] playerPos() {
        net.minecraft.client.MinecraftClient mc = net.minecraft.client.MinecraftClient.getInstance();
        if (mc.world == null || mc.player == null) return null;
        return new double[]{mc.player.getX(), mc.player.getY(), mc.player.getZ()};
    }

    public static String signText(Object be) {
        return be instanceof net.minecraft.block.entity.BlockEntity b ? textOf(b) : null;
    }

    private static String textOf(net.minecraft.block.entity.BlockEntity be) {
        if (!(be instanceof net.minecraft.block.entity.SignBlockEntity sign)) return null;
        StringBuilder sb = new StringBuilder();
        for (net.minecraft.block.entity.SignText face : new net.minecraft.block.entity.SignText[]{sign.getFrontText(), sign.getBackText()}) {
            for (net.minecraft.text.Text line : face.getMessages(false)) {
                String s = line.getString().trim();
                if (!s.isEmpty()) sb.append(sb.length() > 0 ? " / " : "").append(s);
            }
        }
        return sb.length() == 0 ? null : clip(sb.toString());
    }

    private static String readAt(Object serverObj, String dim, int x, int y, int z) {
        net.minecraft.server.MinecraftServer server = (net.minecraft.server.MinecraftServer) serverObj;
        for (net.minecraft.server.world.ServerWorld w : server.getWorlds()) {
            if (!dimId(String.valueOf(w.getRegistryKey().getValue())).equals(dim)) continue;
            net.minecraft.util.math.BlockPos pos = new net.minecraft.util.math.BlockPos(x, y, z);
            if (!w.isChunkLoaded(pos)) return null; // 청크를 새로 불러오지 않는다
            return textOf(w.getBlockEntity(pos));
        }
        return null;
    }

    private static JsonArray readOnServerThread(JsonArray items) throws Exception {
        net.minecraft.server.MinecraftServer server = net.minecraft.client.MinecraftClient.getInstance().getServer();
        if (server == null) return new JsonArray();
        return server.submit(() -> readItems(server, items)).get(5, java.util.concurrent.TimeUnit.SECONDS);
    }

    private static void scan(List<Raw> found) {
        net.minecraft.client.MinecraftClient mc = net.minecraft.client.MinecraftClient.getInstance();
        if (mc.world == null || mc.player == null) return;
        String dim = dimId(String.valueOf(mc.world.getRegistryKey().getValue()));
        int pcx = mc.player.getBlockPos().getX() >> 4, pcz = mc.player.getBlockPos().getZ() >> 4;
        for (int dx = -RADIUS_CHUNKS; dx <= RADIUS_CHUNKS; dx++) {
            for (int dz = -RADIUS_CHUNKS; dz <= RADIUS_CHUNKS; dz++) {
                net.minecraft.world.chunk.WorldChunk chunk = mc.world.getChunkManager()
                        .getChunk(pcx + dx, pcz + dz, net.minecraft.world.chunk.ChunkStatus.FULL, false);
                if (chunk == null) continue;
                for (net.minecraft.block.entity.BlockEntity be : chunk.getBlockEntities().values()) {
                    String text = textOf(be);
                    if (text == null) continue;
                    int x = be.getPos().getX(), y = be.getPos().getY(), z = be.getPos().getZ();
                    found.add(new Raw(dim + ":" + x + "," + y + "," + z, dim, text, x, y, z));
                }
            }
        }
    }
    //?}
}
