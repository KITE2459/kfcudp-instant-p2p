package kfc.udp.client.hostlog;

import com.google.gson.JsonArray;
import kfc.udp.core.hostlog.BookHistory;
import kfc.udp.core.hostlog.BookHistory.Book;
import static kfc.udp.core.hostlog.BookHistory.describe;
import static kfc.udp.core.hostlog.BookHistory.dimId;
import static kfc.udp.core.hostlog.BookHistory.normTitle;
import com.google.gson.JsonObject;

import java.util.ArrayList;
import java.util.List;

/**
 * 신고하는 순간 <b>내 클라이언트가 볼 수 있는 책</b>(책과 깃펜·서명된 책)의 글을 읽는다 — 간판(SignSnapshot)과 같은 취지와 같은 한계다: 서버가 나에게 실제로 보낸 내용이지만
 * 내 모드가 조작됐으면 거짓일 수 있어 서버는 참고로만 쓴다. 클라이언트 스레드(신고 버튼)에서만 부른다.
 * <ul>
 *   <li>읽는 곳: 로드된 청크의 <b>독서대</b>에 놓인 책, 주변 <b>액자</b>에 든 책, 바닥에 떨어진 책(아이템), 주변 <b>플레이어가 손에 든</b> 책(양손), 그리고 <b>내 인벤토리</b>의 책.
 *       상자 같은 보관함 안의 책은 신고자가 열어 본 적이 없으면 클라이언트가 내용을 받지 못해 읽지 못한다.</li>
 *   <li>책마다 앞쪽 쪽수와 글자 수까지만 글을 보내고(기록 크기), 책 <b>전체 내용의 해시</b>를 같이 보낸다 — 서버가 방장 모드에게 같은 책의 해시를 물어 맞춰 본다({@link #hostAnswer}).
 *       신고자와 방장이 <b>둘 다 같은 해시</b>를 말해야 일치로 표시되므로 한쪽만 조작해서는 일치를 만들 수 없다(한패이면 못 막는다).</li>
 *   <li>작성자는 서명된 책의 {@code author} 필드 그대로다(책을 만든 사람이 마음대로 적을 수 있는 글자) — 누가 썼는지의 증거가 아니다.</li>
 * </ul>
 * <p>
 * <b>내가 본 변화</b>: 모드 방에 있는 동안 {@value #OBSERVE_TICKS} 틱마다 위 책들을 훑어, 자리(독서대 위치 / 개체+칸)마다 처음 본 시각과 <b>바뀌기 전 내용</b>(최대 {@value #MAX_PREV}개, 앞쪽만)을
 * <b>메모리에만</b> 둔다. 신고할 때만 같이 나가고 파일에는 쓰지 않으며 방을 떠나면 지운다. 책과 깃펜은 쓰는 도중 지워질 수 있어 "썼다가 지운 글"이 여기서 드러난다. 누가 바꿨는지는 모른다.
 * <p>
 * <b>사라진 책</b>: 보이던 책이 다음 훑기에서 없어지면(버렸거나, 보관함에 넣었거나, 파괴됐거나, 그냥 시야 밖으로 나갔거나) 마지막으로 본 내용을 {@value #MAX_GONE}개까지 기록한다 — 나쁜 글을 쓰고
 * 책을 버려 흔적을 지우는 우회를 막으려는 것이다. 다른 자리에 같은 내용의 책이 나타났으면 "옮겨짐"으로 표시한다. 왜 사라졌는지(버림·파괴·시야 밖)는 구분하지 못한다.
 * 이 클래스 밖에는 게임 타입을 두지 않는다.
 */
public final class BookSnapshot {

    private static final int RADIUS_CHUNKS = 32;
    private static final double ENTITY_RADIUS = 64;
    private static final int OBSERVE_TICKS = 200;

    private BookSnapshot() {}

    private static double sq(double v) {
        return v * v;
    }

    private static int tickCount = 0;

    /** 한 번만 부른다(KfcudpClient 초기화). */
    public static void register() {
        net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents.END_CLIENT_TICK.register(c -> {
            if (!inWorld() || !kfc.udp.client.DevBadge.isP2pSessionActive()) { // 방을 떠나면 지운다
                BookHistory.clear();
                tickCount = 0;
                return;
            }
            if (++tickCount % OBSERVE_TICKS == OBSERVE_TICKS / 2) { // 표지판 훑기(SignSnapshot)와 겹치지 않게 반 주기 어긋낸다 — 한 틱에 둘이 몰려 프레임이 끊기지 않게
                try {
                    observe();
                } catch (Throwable ignored) { // 게임 구조가 예상과 다르면 이 기록만 포기한다
                }
            }
        });
    }

    /** 지금 보이는 책들을 훑어 변화를 기록한다. */
    private static void observe() {
        List<Book> books = new ArrayList<>();
        scan(books);
        BookHistory.observe(books, curDim(), System.currentTimeMillis());
    }

    /** @return 서버로 보낼 책 목록 JSON — 월드에 없거나 실패하면 빈 배열 */
    public static JsonArray capture() {
        try {
            List<Book> books = new ArrayList<>();
            scan(books);
            return BookHistory.capture(books, curDim(), System.currentTimeMillis());
        } catch (Throwable t) { // 게임 구조가 예상과 다르면 책만 포기한다 — 신고 자체는 간다
            return new JsonArray();
        }
    }

    /**
     * <b>방장 쪽</b>: 서버가 신고 교차 확인으로 물은 책 위치({@code [{i,src,d,x,y,z,u,slot}]})의 해시를 이 PC의 월드에서 읽어 {@code [{i,h}]} 로 돌려준다.
     * 로드된 청크·접속 중인 플레이어만 읽고(청크를 새로 불러오지 않는다), 없으면 그 항목은 뺀다. 서버 스레드에서 읽는다.
     */
    public static JsonArray hostAnswer(JsonArray items) {
        try {
            return readOnServerThread(items);
        } catch (Throwable t) {
            return new JsonArray();
        }
    }

    private static JsonArray readItems(Object server, JsonArray items) {
        return BookHistory.answer(items, it -> readOne(server, it));
    }

    //? if >=26.1 {
    /*private static boolean inWorld() {
        net.minecraft.client.Minecraft mc = net.minecraft.client.Minecraft.getInstance();
        return mc.level != null && mc.player != null;
    }

    private static String curDim() {
        net.minecraft.client.Minecraft mc = net.minecraft.client.Minecraft.getInstance();
        return mc.level == null ? null : dimId(String.valueOf(mc.level.dimension()));
    }

    // 책/깃펜 아이템이면 내용을, 아니면 null.
    public static String describeStack(Object stack) {
        if (!(stack instanceof net.minecraft.world.item.ItemStack st)) return "";
        Book b = fromStack(st, "x", null, 0, 0, 0, null, 0, 0);
        return b == null ? "" : describe(b);
    }

    private static Book fromStack(net.minecraft.world.item.ItemStack st, String src, String dim, int x, int y, int z, String uuid, int slot, double dist) {
        if (st == null || st.isEmpty()) return null;
        var written = st.get(net.minecraft.core.component.DataComponents.WRITTEN_BOOK_CONTENT);
        if (written != null) {
            List<String> pages = new ArrayList<>();
            for (var p : written.pages()) pages.add(p.raw().getString());
            return new Book(src, dim, x, y, z, uuid, slot, "written", normTitle(written.title().raw()), normTitle(written.author()), written.generation(), pages, dist);
        }
        var writable = st.get(net.minecraft.core.component.DataComponents.WRITABLE_BOOK_CONTENT);
        if (writable != null) {
            List<String> pages = new ArrayList<>();
            for (var p : writable.pages()) pages.add(p.raw());
            return new Book(src, dim, x, y, z, uuid, slot, "writable", "", "", 0, pages, dist);
        }
        return null;
    }

    private static void scan(List<Book> found) {
        net.minecraft.client.Minecraft mc = net.minecraft.client.Minecraft.getInstance();
        if (mc.level == null || mc.player == null) return;
        String dim = dimId(String.valueOf(mc.level.dimension()));
        double px = mc.player.getX(), py = mc.player.getY(), pz = mc.player.getZ();
        int pcx = mc.player.blockPosition().getX() >> 4, pcz = mc.player.blockPosition().getZ() >> 4;
        for (int dx = -RADIUS_CHUNKS; dx <= RADIUS_CHUNKS; dx++) {
            for (int dz = -RADIUS_CHUNKS; dz <= RADIUS_CHUNKS; dz++) {
                net.minecraft.world.level.chunk.LevelChunk chunk = mc.level.getChunkSource()
                        .getChunk(pcx + dx, pcz + dz, net.minecraft.world.level.chunk.status.ChunkStatus.FULL, false);
                if (chunk == null) continue;
                for (net.minecraft.world.level.block.entity.BlockEntity be : chunk.getBlockEntities().values()) {
                    if (!(be instanceof net.minecraft.world.level.block.entity.LecternBlockEntity l)) continue;
                    int x = be.getBlockPos().getX(), y = be.getBlockPos().getY(), z = be.getBlockPos().getZ();
                    Book b = fromStack(l.getBook(), "lectern", dim, x, y, z, null, 0, Math.sqrt(sq(x - px) + sq(y - py) + sq(z - pz)));
                    if (b != null) found.add(b);
                }
            }
        }
        for (net.minecraft.world.entity.Entity e : mc.level.entitiesForRendering()) {
            double d = Math.sqrt(sq(e.getX() - px) + sq(e.getY() - py) + sq(e.getZ() - pz));
            if (d > ENTITY_RADIUS) continue;
            String u = e.getUUID().toString();
            if (e instanceof net.minecraft.world.entity.decoration.ItemFrame f) {
                Book b = fromStack(f.getItem(), "frame", null, 0, 0, 0, u, 0, d);
                if (b != null) found.add(b);
            } else if (e instanceof net.minecraft.world.entity.item.ItemEntity it) {
                Book b = fromStack(it.getItem(), "item", null, 0, 0, 0, u, 0, d);
                if (b != null) found.add(b);
            } else if (e instanceof net.minecraft.world.entity.player.Player pl && pl != mc.player) {
                Book m = fromStack(pl.getMainHandItem(), "held", null, 0, 0, 0, u, 0, d);
                if (m != null) found.add(m);
                Book o = fromStack(pl.getOffhandItem(), "held", null, 0, 0, 0, u, 1, d);
                if (o != null) found.add(o);
            }
        }
        String me = mc.player.getUUID().toString();
        for (int i = 0; i < mc.player.getInventory().getContainerSize(); i++) {
            Book b = fromStack(mc.player.getInventory().getItem(i), "inv", null, 0, 0, 0, me, i, 0);
            if (b != null) found.add(b);
        }
    }

    private static Book readOne(Object serverObj, JsonObject it) {
        net.minecraft.server.MinecraftServer server = (net.minecraft.server.MinecraftServer) serverObj;
        String src = it.get("src").getAsString();
        if (src.equals("lectern")) {
            String dim = it.get("d").getAsString();
            for (net.minecraft.server.level.ServerLevel w : server.getAllLevels()) {
                if (!dimId(String.valueOf(w.dimension())).equals(dim)) continue;
                net.minecraft.core.BlockPos pos = new net.minecraft.core.BlockPos(it.get("x").getAsInt(), it.get("y").getAsInt(), it.get("z").getAsInt());
                if (!w.hasChunkAt(pos)) return null; // 청크를 새로 불러오지 않는다
                if (w.getBlockEntity(pos) instanceof net.minecraft.world.level.block.entity.LecternBlockEntity l) return fromStack(l.getBook(), src, dim, 0, 0, 0, null, 0, 0);
                return null;
            }
            return null;
        }
        java.util.UUID id = java.util.UUID.fromString(it.get("u").getAsString());
        int slot = it.has("slot") ? it.get("slot").getAsInt() : 0;
        if (src.equals("held") || src.equals("inv")) {
            net.minecraft.server.level.ServerPlayer p = server.getPlayerList().getPlayer(id);
            if (p == null) return null;
            net.minecraft.world.item.ItemStack st = src.equals("inv") ? (slot >= 0 && slot < p.getInventory().getContainerSize() ? p.getInventory().getItem(slot) : null)
                    : (slot == 0 ? p.getMainHandItem() : p.getOffhandItem());
            return fromStack(st, src, null, 0, 0, 0, null, 0, 0);
        }
        for (net.minecraft.server.level.ServerLevel w : server.getAllLevels()) {
            net.minecraft.world.entity.Entity e = w.getEntity(id);
            if (e instanceof net.minecraft.world.entity.decoration.ItemFrame f && src.equals("frame")) return fromStack(f.getItem(), src, null, 0, 0, 0, null, 0, 0);
            if (e instanceof net.minecraft.world.entity.item.ItemEntity ie && src.equals("item")) return fromStack(ie.getItem(), src, null, 0, 0, 0, null, 0, 0);
        }
        return null;
    }

    private static JsonArray readOnServerThread(JsonArray items) throws Exception {
        net.minecraft.server.MinecraftServer server = net.minecraft.client.Minecraft.getInstance().getSingleplayerServer();
        if (server == null) return new JsonArray();
        return server.submit(() -> readItems(server, items)).get(5, java.util.concurrent.TimeUnit.SECONDS);
    }
    *///?} else {
    private static boolean inWorld() {
        net.minecraft.client.MinecraftClient mc = net.minecraft.client.MinecraftClient.getInstance();
        return mc.world != null && mc.player != null;
    }

    private static String curDim() {
        net.minecraft.client.MinecraftClient mc = net.minecraft.client.MinecraftClient.getInstance();
        return mc.world == null ? null : dimId(String.valueOf(mc.world.getRegistryKey().getValue()));
    }

    // 책/깃펜 아이템이면 내용을, 아니면 null.
    public static String describeStack(Object stack) {
        if (!(stack instanceof net.minecraft.item.ItemStack st)) return "";
        Book b = fromStack(st, "x", null, 0, 0, 0, null, 0, 0);
        return b == null ? "" : describe(b);
    }

    private static Book fromStack(net.minecraft.item.ItemStack st, String src, String dim, int x, int y, int z, String uuid, int slot, double dist) {
        if (st == null || st.isEmpty()) return null;
        var written = st.get(net.minecraft.component.DataComponentTypes.WRITTEN_BOOK_CONTENT);
        if (written != null) {
            List<String> pages = new ArrayList<>();
            for (var p : written.pages()) pages.add(p.raw().getString());
            return new Book(src, dim, x, y, z, uuid, slot, "written", normTitle(written.title().raw()), normTitle(written.author()), written.generation(), pages, dist);
        }
        var writable = st.get(net.minecraft.component.DataComponentTypes.WRITABLE_BOOK_CONTENT);
        if (writable != null) {
            List<String> pages = new ArrayList<>();
            for (var p : writable.pages()) pages.add(p.raw());
            return new Book(src, dim, x, y, z, uuid, slot, "writable", "", "", 0, pages, dist);
        }
        return null;
    }

    private static void scan(List<Book> found) {
        net.minecraft.client.MinecraftClient mc = net.minecraft.client.MinecraftClient.getInstance();
        if (mc.world == null || mc.player == null) return;
        String dim = dimId(String.valueOf(mc.world.getRegistryKey().getValue()));
        double px = mc.player.getX(), py = mc.player.getY(), pz = mc.player.getZ();
        int pcx = mc.player.getBlockPos().getX() >> 4, pcz = mc.player.getBlockPos().getZ() >> 4;
        for (int dx = -RADIUS_CHUNKS; dx <= RADIUS_CHUNKS; dx++) {
            for (int dz = -RADIUS_CHUNKS; dz <= RADIUS_CHUNKS; dz++) {
                net.minecraft.world.chunk.WorldChunk chunk = mc.world.getChunkManager()
                        .getChunk(pcx + dx, pcz + dz, net.minecraft.world.chunk.ChunkStatus.FULL, false);
                if (chunk == null) continue;
                for (net.minecraft.block.entity.BlockEntity be : chunk.getBlockEntities().values()) {
                    if (!(be instanceof net.minecraft.block.entity.LecternBlockEntity l)) continue;
                    int x = be.getPos().getX(), y = be.getPos().getY(), z = be.getPos().getZ();
                    Book b = fromStack(l.getBook(), "lectern", dim, x, y, z, null, 0, Math.sqrt(sq(x - px) + sq(y - py) + sq(z - pz)));
                    if (b != null) found.add(b);
                }
            }
        }
        for (net.minecraft.entity.Entity e : mc.world.getEntities()) {
            double d = Math.sqrt(sq(e.getX() - px) + sq(e.getY() - py) + sq(e.getZ() - pz));
            if (d > ENTITY_RADIUS) continue;
            String u = e.getUuid().toString();
            if (e instanceof net.minecraft.entity.decoration.ItemFrameEntity f) {
                Book b = fromStack(f.getHeldItemStack(), "frame", null, 0, 0, 0, u, 0, d);
                if (b != null) found.add(b);
            } else if (e instanceof net.minecraft.entity.ItemEntity it) {
                Book b = fromStack(it.getStack(), "item", null, 0, 0, 0, u, 0, d);
                if (b != null) found.add(b);
            } else if (e instanceof net.minecraft.entity.player.PlayerEntity pl && pl != mc.player) {
                Book m = fromStack(pl.getMainHandStack(), "held", null, 0, 0, 0, u, 0, d);
                if (m != null) found.add(m);
                Book o = fromStack(pl.getOffHandStack(), "held", null, 0, 0, 0, u, 1, d);
                if (o != null) found.add(o);
            }
        }
        String me = mc.player.getUuid().toString();
        for (int i = 0; i < mc.player.getInventory().size(); i++) {
            Book b = fromStack(mc.player.getInventory().getStack(i), "inv", null, 0, 0, 0, me, i, 0);
            if (b != null) found.add(b);
        }
    }

    private static Book readOne(Object serverObj, JsonObject it) {
        net.minecraft.server.MinecraftServer server = (net.minecraft.server.MinecraftServer) serverObj;
        String src = it.get("src").getAsString();
        if (src.equals("lectern")) {
            String dim = it.get("d").getAsString();
            for (net.minecraft.server.world.ServerWorld w : server.getWorlds()) {
                if (!dimId(String.valueOf(w.getRegistryKey().getValue())).equals(dim)) continue;
                net.minecraft.util.math.BlockPos pos = new net.minecraft.util.math.BlockPos(it.get("x").getAsInt(), it.get("y").getAsInt(), it.get("z").getAsInt());
                if (!w.isChunkLoaded(pos)) return null; // 청크를 새로 불러오지 않는다
                if (w.getBlockEntity(pos) instanceof net.minecraft.block.entity.LecternBlockEntity l) return fromStack(l.getBook(), src, dim, 0, 0, 0, null, 0, 0);
                return null;
            }
            return null;
        }
        java.util.UUID id = java.util.UUID.fromString(it.get("u").getAsString());
        int slot = it.has("slot") ? it.get("slot").getAsInt() : 0;
        if (src.equals("held") || src.equals("inv")) {
            net.minecraft.server.network.ServerPlayerEntity p = server.getPlayerManager().getPlayer(id);
            if (p == null) return null;
            net.minecraft.item.ItemStack st = src.equals("inv") ? (slot >= 0 && slot < p.getInventory().size() ? p.getInventory().getStack(slot) : null)
                    : (slot == 0 ? p.getMainHandStack() : p.getOffHandStack());
            return fromStack(st, src, null, 0, 0, 0, null, 0, 0);
        }
        for (net.minecraft.server.world.ServerWorld w : server.getWorlds()) {
            net.minecraft.entity.Entity e = w.getEntity(id);
            if (e instanceof net.minecraft.entity.decoration.ItemFrameEntity f && src.equals("frame")) return fromStack(f.getHeldItemStack(), src, null, 0, 0, 0, null, 0, 0);
            if (e instanceof net.minecraft.entity.ItemEntity ie && src.equals("item")) return fromStack(ie.getStack(), src, null, 0, 0, 0, null, 0, 0);
        }
        return null;
    }

    private static JsonArray readOnServerThread(JsonArray items) throws Exception {
        net.minecraft.server.MinecraftServer server = net.minecraft.client.MinecraftClient.getInstance().getServer();
        if (server == null) return new JsonArray();
        return server.submit(() -> readItems(server, items)).get(5, java.util.concurrent.TimeUnit.SECONDS);
    }
    //?}
}
