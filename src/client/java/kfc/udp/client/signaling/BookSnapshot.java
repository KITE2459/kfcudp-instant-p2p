package kfc.udp.client.signaling;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Map;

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

    private static final int MAX_BOOKS = 40;
    private static final int RADIUS_CHUNKS = 32;
    private static final int MAX_PAGES_SENT = 12;
    private static final int MAX_PAGE_CHARS = 600;
    private static final int MAX_TOTAL_CHARS = 20_000;
    private static final int MAX_TITLE = 64;
    private static final int MAX_AUTHOR = 32;
    private static final double ENTITY_RADIUS = 64;
    private static final int OBSERVE_TICKS = 200;
    private static final int MAX_PREV = 2;
    private static final int PREV_PAGES = 4;
    private static final int PREV_PAGE_CHARS = 300;
    private static final int MAX_TRACKED = 1500;
    private static final int MAX_GONE = 20;

    private BookSnapshot() {}

    private record PrevBook(long at, String hash, String kind, String title, String author, List<String> pages) {}

    private static final class Hist {
        String hash;
        long first;
        final List<PrevBook> prev = new ArrayList<>(); // 최신이 앞
    }

    private static final Map<String, Hist> history = new HashMap<>();
    private static int tickCount = 0;

    /** 한 번만 부른다(KfcudpClient 초기화). */
    public static void register() {
        net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents.END_CLIENT_TICK.register(c -> {
            if (!inWorld() || !kfc.udp.client.DevBadge.isP2pSessionActive()) { // 방을 떠나면 지운다
                if (!history.isEmpty()) { history.clear(); lastSeen.clear(); }
                goneList.clear();
                lastDim = null;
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

    /** 자리 이름 — 독서대는 차원+좌표, 나머지는 개체 UUID+칸. 같은 자리의 내용이 바뀌면 이전 내용이 기록에 남는다. */
    private static String keyOf(Book b) {
        return b.dim() != null ? b.src() + ":" + b.dim() + ":" + b.x() + "," + b.y() + "," + b.z() : b.src() + ":" + b.uuid() + ":" + b.slot();
    }

    /** 지금 보이는 책들을 훑어 변화를 기록한다. */
    private static void observe() {
        List<Book> books = new ArrayList<>();
        scan(books);
        observe(books);
    }

    /** 사라진 걸로 기록할 만큼 가까이 있던 책인가 — 시야 끝에서 그냥 멀어진 것까지 세지 않으려는 것이다. */
    private static boolean nearEnough(Book b) {
        if (b.src().equals("inv")) return true;
        return b.dist() <= (b.src().equals("lectern") ? 96 : ENTITY_RADIUS - 16);
    }

    private static void observe(List<Book> books) {
        long now = System.currentTimeMillis();
        String dimNow = curDim();
        if (lastDim != null && dimNow != null && !lastDim.equals(dimNow)) { // 차원을 옮기면 전부 안 보이게 되지만 사라진 것이 아니다
            history.clear();
            lastSeen.clear();
        }
        lastDim = dimNow;
        for (Book b : books) {
            String key = keyOf(b), h = hash(b);
            Hist hs = history.get(key);
            if (hs == null) {
                if (history.size() >= MAX_TRACKED) continue;
                hs = new Hist();
                hs.hash = h;
                hs.first = now;
                history.put(key, hs);
                lastSeen.put(key, b);
            } else if (!hs.hash.equals(h)) {
                Book old = lastSeen.get(key);
                if (old != null) {
                    List<String> pg = new ArrayList<>();
                    for (int i = 0; i < Math.min(PREV_PAGES, old.pages().size()); i++) pg.add(clip(old.pages().get(i), PREV_PAGE_CHARS));
                    hs.prev.add(0, new PrevBook(now, hs.hash, old.kind(), clip(old.title(), MAX_TITLE), clip(old.author(), MAX_AUTHOR), pg));
                    while (hs.prev.size() > MAX_PREV) hs.prev.remove(hs.prev.size() - 1);
                }
                hs.hash = h;
            }
            lastSeen.put(key, b);
        }
        // 지난 훑기에는 있었는데 이번에는 없는 자리 — 사라진 책
        HashSet<String> present = new HashSet<>();
        for (Book b : books) present.add(keyOf(b));
        for (Iterator<Map.Entry<String, Hist>> it = history.entrySet().iterator(); it.hasNext(); ) {
            Map.Entry<String, Hist> e = it.next();
            if (present.contains(e.getKey())) continue;
            Book last = lastSeen.remove(e.getKey());
            it.remove();
            if (last == null || !nearEnough(last)) continue;
            String moved = null;
            for (Book b : books) {
                if (hash(b).equals(e.getValue().hash)) {
                    moved = b.src();
                    break;
                }
            }
            if (last.src().equals("inv") && "inv".equals(moved)) continue; // 인벤토리 안에서 자리만 옮긴 것
            goneList.add(new Gone(now, last, moved));
            while (goneList.size() > MAX_GONE) goneList.remove(0);
        }
    }

    /** 자리별로 마지막에 본 책(바뀔 때 이전 내용을 꺼내려고). 기록과 같은 수명이다. */
    private static final Map<String, Book> lastSeen = new HashMap<>();

    /** 사라진 책 — 마지막으로 본 내용과 사라진 걸 안 시각, 같은 내용이 다른 자리에 있으면 그 출처(없으면 null). */
    private record Gone(long at, Book last, String movedTo) {}

    private static final List<Gone> goneList = new ArrayList<>();
    private static String lastDim = null;


    /** 게임에서 읽은 책 하나. src = lectern | frame | item | held | inv. */
    record Book(String src, String dim, int x, int y, int z, String uuid, int slot, String kind, String title, String author, int gen,
                List<String> pages, double dist) {}

    /** 같은 책인지 비교하는 해시 — 종류·제목·작성자·모든 쪽(글만, 쪽마다 줄 끝 공백 제거). 세대(복사 횟수)는 뺀다. */
    static String hash(Book b) {
        StringBuilder sb = new StringBuilder();
        sb.append(b.kind()).append('\n').append(b.title()).append('\n').append(b.author());
        for (String p : b.pages()) sb.append('\u0001').append(p.replace("\r\n", "\n").stripTrailing());
        try {
            byte[] d = MessageDigest.getInstance("SHA-256").digest(sb.toString().getBytes(StandardCharsets.UTF_8));
            StringBuilder hex = new StringBuilder();
            for (byte x : d) hex.append(String.format("%02x", x));
            return hex.toString();
        } catch (java.security.NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }

    /** 책 한 권의 요약 JSON(방장 기록용): 종류·제목·작성자·전체 해시·앞쪽 글. 책이 아니면 빈 문자열. */
    static String describe(Book b) {
        JsonObject o = new JsonObject();
        o.addProperty("kind", b.kind());
        o.addProperty("title", clip(b.title(), MAX_TITLE));
        o.addProperty("author", clip(b.author(), MAX_AUTHOR));
        o.addProperty("h", hash(b));
        o.addProperty("n", b.pages().size());
        JsonArray pages = new JsonArray();
        for (int p = 0; p < Math.min(PREV_PAGES, b.pages().size()); p++) pages.add(clip(b.pages().get(p), PREV_PAGE_CHARS));
        o.add("pages", pages);
        return o.toString();
    }

    private static String clip(String s, int n) {
        return s == null ? "" : (s.length() > n ? s.substring(0, n) : s);
    }

    private static double sq(double v) {
        return v * v;
    }

    /** @return 서버로 보낼 책 목록 JSON — 월드에 없거나 실패하면 빈 배열 */
    public static JsonArray capture() {
        JsonArray out = new JsonArray();
        try {
            List<Book> books = new ArrayList<>();
            scan(books);
            books.sort(Comparator.comparingDouble(Book::dist));
            observe(books); // 방금 상태도 기록에 넣는다(신고 직전에 바뀐 글)
            int total = 0;
            for (int i = 0; i < Math.min(MAX_BOOKS, books.size()); i++) {
                Book b = books.get(i);
                JsonObject o = new JsonObject();
                o.addProperty("src", b.src());
                if (b.dim() != null) {
                    o.addProperty("d", b.dim());
                    o.addProperty("x", b.x());
                    o.addProperty("y", b.y());
                    o.addProperty("z", b.z());
                }
                if (b.uuid() != null) {
                    o.addProperty("u", b.uuid());
                    o.addProperty("slot", b.slot());
                }
                o.addProperty("kind", b.kind());
                o.addProperty("title", clip(b.title(), MAX_TITLE));
                o.addProperty("author", clip(b.author(), MAX_AUTHOR));
                o.addProperty("gen", b.gen());
                o.addProperty("dist", (int) b.dist());
                o.addProperty("n", b.pages().size());
                o.addProperty("h", hash(b));
                Hist hs = history.get(keyOf(b));
                if (hs != null) {
                    o.addProperty("first", hs.first);
                    if (!hs.prev.isEmpty()) {
                        JsonArray prev = new JsonArray();
                        for (PrevBook pb : hs.prev) {
                            JsonObject po = new JsonObject();
                            po.addProperty("t", pb.at());
                            po.addProperty("h", pb.hash());
                            po.addProperty("kind", pb.kind());
                            po.addProperty("title", pb.title());
                            po.addProperty("author", pb.author());
                            JsonArray pg = new JsonArray();
                            for (String t : pb.pages()) pg.add(t);
                            po.add("pages", pg);
                            prev.add(po);
                        }
                        o.add("prev", prev);
                    }
                }
                JsonArray pages = new JsonArray();
                for (int p = 0; p < Math.min(MAX_PAGES_SENT, b.pages().size()); p++) {
                    String t = clip(b.pages().get(p), MAX_PAGE_CHARS);
                    if ((total += t.length()) > MAX_TOTAL_CHARS) break;
                    pages.add(t);
                }
                o.add("pages", pages);
                out.add(o);
            }
            for (Gone g : goneList) { // 사라진 책: 마지막으로 본 내용(앞쪽만)
                Book b = g.last();
                JsonObject o = new JsonObject();
                o.addProperty("src", b.src());
                o.addProperty("gone", true);
                o.addProperty("at", g.at());
                if (g.movedTo() != null) o.addProperty("moved", g.movedTo());
                o.addProperty("kind", b.kind());
                o.addProperty("title", clip(b.title(), MAX_TITLE));
                o.addProperty("author", clip(b.author(), MAX_AUTHOR));
                o.addProperty("n", b.pages().size());
                o.addProperty("h", hash(b));
                JsonArray pages = new JsonArray();
                for (int p = 0; p < Math.min(PREV_PAGES, b.pages().size()); p++) pages.add(clip(b.pages().get(p), PREV_PAGE_CHARS));
                o.add("pages", pages);
                out.add(o);
            }
        } catch (Throwable t) { // 게임 구조가 예상과 다르면 책만 포기한다 — 신고 자체는 간다
            return new JsonArray();
        }
        return out;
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
        JsonArray out = new JsonArray();
        for (JsonElement e : items) {
            if (out.size() >= MAX_BOOKS) break;
            try {
                JsonObject it = e.getAsJsonObject();
                Book b = readOne(server, it);
                if (b == null) continue;
                JsonObject o = new JsonObject();
                o.addProperty("i", it.get("i").getAsInt());
                o.addProperty("h", hash(b));
                out.add(o);
            } catch (RuntimeException ignored) { // 이상한 항목은 건너뛴다
            }
        }
        return out;
    }

    private static String dimId(String s) {
        int i = s.lastIndexOf(" / ");
        if (i >= 0) s = s.substring(i + 3);
        int j = s.indexOf(']');
        return j >= 0 ? s.substring(0, j) : s;
    }

    private static String normTitle(String s) {
        return s == null ? "" : s.strip();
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
