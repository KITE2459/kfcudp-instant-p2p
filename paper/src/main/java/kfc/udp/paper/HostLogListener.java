package kfc.udp.paper;

import io.papermc.paper.event.player.AsyncChatEvent;
import kfc.udp.core.hostlog.Digests;
import kfc.udp.core.hostlog.HostEventLog;
import kfc.udp.core.server.ServerRoomService;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.Material;
import org.bukkit.block.Block;
import org.bukkit.block.Container;
import org.bukkit.block.Sign;
import org.bukkit.block.sign.Side;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.block.SignChangeEvent;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.player.PlayerCommandPreprocessEvent;
import org.bukkit.event.player.PlayerEditBookEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.inventory.AnvilInventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.BookMeta;
import org.bukkit.inventory.meta.ItemMeta;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;

/**
 * 방장(서버) 쪽 게임 사건을 방장 기록({@link HostEventLog})으로 이어 준다 — 클라이언트 모드의 기록과 같은 종류·같은 모양이다: 접속·퇴장, 채팅, 명령어, 블록
 * 부수기·놓기(청크별 1분 요약), 보관함 열기, 사망, 표지판 글, 책, 모루 이름 바꾸기. 약관이 알리는 "행동이 기록된다"는 범위를 서버에서도 그대로 지킨다.
 * 방이 안 열려 있으면 HostEventLog 가 버린다. 프록시 뒤 백엔드이면 접속·퇴장은 프록시가 만들므로 여기서는 건너뛰고, 나머지는 프록시로 보낸다(KfcudpPaper.Platform).
 * 이벤트는 {@code ignoreCancelled} 로 실제 일어난 것만 본다.
 */
final class HostLogListener implements Listener {

    private static final PlainTextComponentSerializer PLAIN = PlainTextComponentSerializer.plainText();

    private final Supplier<ServerRoomService> service;

    HostLogListener(Supplier<ServerRoomService> service) {
        this.service = service;
    }

    private boolean backend() {
        ServerRoomService s = service.get();
        return s != null && s.isBackend();
    }

    private static String id(Player p) { return p.getUniqueId().toString(); }

    private static String dim(Block b) { return b.getWorld().getKey().asString(); }

    private static String text(Component c) { return c == null ? "" : PLAIN.serialize(c); }

    // ── 접속·퇴장 ─────────────────────────────────────────────────────────

    @EventHandler(priority = EventPriority.MONITOR)
    public void onJoin(PlayerJoinEvent e) {
        if (!backend()) HostEventLog.join(id(e.getPlayer()), e.getPlayer().getName());
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onQuit(PlayerQuitEvent e) {
        if (!backend()) HostEventLog.leave(id(e.getPlayer()), e.getPlayer().getName());
    }

    // ── 채팅·명령어 ───────────────────────────────────────────────────────

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onChat(AsyncChatEvent e) {
        HostEventLog.chat(id(e.getPlayer()), e.getPlayer().getName(), text(e.message()), false);
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onCommand(PlayerCommandPreprocessEvent e) {
        HostEventLog.command(id(e.getPlayer()), e.getPlayer().getName(), e.getMessage());
    }

    // ── 블록·보관함 ───────────────────────────────────────────────────────

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onBreak(BlockBreakEvent e) {
        Block b = e.getBlock();
        Player p = e.getPlayer();
        String blockId = b.getType().getKey().asString();
        HostEventLog.block(id(p), p.getName(), dim(b), b.getX(), b.getY(), b.getZ(), false, blockId);
        if (blockId.contains("sign") || blockId.endsWith(":lectern")) { // 표지판·독서대가 치워졌다 — 격리를 건 글이 사라졌는지 서버가 안다
            HostEventLog.signBroken(id(p), p.getName(), dim(b), b.getX(), b.getY(), b.getZ());
        }
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onPlace(BlockPlaceEvent e) {
        Block b = e.getBlockPlaced();
        Player p = e.getPlayer();
        HostEventLog.block(id(p), p.getName(), dim(b), b.getX(), b.getY(), b.getZ(), true, b.getType().getKey().asString());
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onOpen(PlayerInteractEvent e) {
        Block b = e.getClickedBlock();
        if (e.getAction() != Action.RIGHT_CLICK_BLOCK || b == null) return;
        if (!(b.getState(false) instanceof Container)) return; // 상자·통·화로 같은 보관함만
        Player p = e.getPlayer();
        HostEventLog.open(id(p), p.getName(), dim(b), b.getX(), b.getY(), b.getZ(), b.getType().getKey().asString());
    }

    // ── 사망 ──────────────────────────────────────────────────────────────

    @EventHandler(priority = EventPriority.MONITOR)
    public void onDeath(PlayerDeathEvent e) {
        Player p = e.getEntity();
        String killer = null, kname = "";
        Player kp = p.getKiller();
        Entity cause = e.getDamageSource().getCausingEntity();
        if (kp != null) {
            killer = id(kp);
            kname = "player";
        } else if (cause != null) {
            kname = cause.getType().getKey().asString();
        }
        var loc = p.getLocation();
        HostEventLog.death(id(p), p.getName(), p.getWorld().getKey().asString(), loc.getBlockX(), loc.getBlockY(), loc.getBlockZ(), killer, kname);
    }

    // ── 표지판·책·모루 — 사람이 적은 글 ────────────────────────────────────

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onSign(SignChangeEvent e) {
        Block b = e.getBlock();
        if (!(b.getState(false) instanceof Sign sign)) return;
        List<String> before = new ArrayList<>(), after = new ArrayList<>();
        for (Side side : Side.values()) { // 앞면 다음 뒷면 — 클라이언트 SignSnapshot.signText 와 같은 순서
            List<String> cur = lines(sign.getSide(side).lines());
            before.addAll(cur);
            after.addAll(side == e.getSide() ? lines(e.lines()) : cur);
        }
        Player p = e.getPlayer();
        HostEventLog.sign(id(p), p.getName(), dim(b), b.getX(), b.getY(), b.getZ(), Digests.signText(before), Digests.signText(after));
    }

    private static List<String> lines(List<Component> cs) {
        List<String> out = new ArrayList<>();
        for (Component c : cs) out.add(text(c));
        return out;
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onBook(PlayerEditBookEvent e) {
        BookMeta prev = e.getPreviousBookMeta(), next = e.getNewBookMeta();
        String before = Digests.bookJson("writable", "", "", pages(prev));
        String after = e.isSigning()
                ? Digests.bookJson("written", text(next.title()).strip(), text(next.author()).strip(), pages(next))
                : Digests.bookJson("writable", "", "", pages(next));
        Player p = e.getPlayer();
        int slot;
        try {
            slot = e.getSlot(); // 제거 예정 API — 없어지면 칸을 모르는 채로(-1) 남긴다
        } catch (Throwable ex) {
            slot = -1;
        }
        HostEventLog.book(id(p), p.getName(), slot, before, after);
    }

    private static List<String> pages(BookMeta m) {
        List<String> out = new ArrayList<>();
        for (Component c : m.pages()) out.add(text(c));
        return out;
    }

    /** 모루로 아이템 이름을 바꿨다(결과물을 꺼낼 때) — 이름이 그대로면(수리·마법 부여만) HostEventLog 가 남기지 않는다. */
    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onAnvil(InventoryClickEvent e) {
        if (!(e.getInventory() instanceof AnvilInventory anvil) || e.getRawSlot() != 2 || !(e.getWhoClicked() instanceof Player p)) return;
        ItemStack result = e.getCurrentItem(), first = anvil.getFirstItem();
        if (result == null || result.getType() == Material.AIR || first == null) return;
        HostEventLog.anvil(id(p), p.getName(), result.getType().getKey().asString(), name(first), name(result));
    }

    private static String name(ItemStack s) {
        ItemMeta m = s.getItemMeta();
        return m == null || !m.hasDisplayName() ? "" : text(m.displayName()).strip();
    }
}
