package kfc.udp.core.moderation;

import static kfc.udp.core.moderation.BanList.*;

import java.util.List;
import java.util.Optional;
import java.util.function.Predicate;
import java.util.stream.Collectors;
import kfc.udp.core.game.GamePlayer;
import kfc.udp.core.game.ModerationServer;

/**
 * 방장 명령({@code /ban /ban-ip /pardon /pardon-ip /kick /op /deop /admit /deny /unadmit})의 뜻 — 마인크래프트를 모른다.
 * 명령 등록(브리가디어)·자동완성·권한 확인은 클라이언트의 {@code P2PBanManager} 가 하고, 여기는 서버 포트({@link ModerationServer})만 쓴다.
 * 반환값은 브리가디어 명령 결과(1 = 했음, 0 = 안 함).
 */
public final class ModerationCommands {

    private static final String DEFAULT_BAN_REASON = "Banned by operator.";
    private static final String DEFAULT_KICK_REASON = "Kicked by an operator.";

    private final ModerationServer server;
    private final AdmitFlow admit;

    public ModerationCommands(ModerationServer server, AdmitFlow admit) {
        this.server = server;
        this.admit = admit;
    }

    // ── 자동완성 후보 — 이미 그 상태인 사람은 뺀다(바닐라처럼) ──

    public List<String> onlineNames() {
        return names(p -> true);
    }

    public List<String> opCandidates() {
        return names(p -> !server.isHost(p.id(), p.name()) && !server.isOperator(p.id(), p.name()) && !OpList.contains(p.id().toString()));
    }

    public List<String> banCandidates() {
        return names(p -> !server.isHost(p.id(), p.name()) && !isPlayerBanned(p.id().toString()));
    }

    public List<String> whitelistCandidates() {
        return names(p -> !WhiteList.whitelist.containsKey(p.id().toString()));
    }

    private List<String> names(Predicate<GamePlayer> keep) {
        return server.players().stream().filter(keep).map(GamePlayer::name).toList();
    }

    // ── 화이트리스트 ──

    public int whitelistEnabled(Reply out, boolean on) {
        WhiteList.setEnabled(on);
        if (on) out.reply("cmd.wl_on", "§aWhitelist is now enabled.");
        else out.reply("cmd.wl_off", "§aWhitelist is now disabled.");
        return 1;
    }

    /** @return 등록 인원 */
    public int whitelistList(Reply out) {
        if (WhiteList.whitelist.isEmpty()) return no(out, "cmd.wl_none", "§7There are no whitelisted players.");
        String names = WhiteList.whitelist.values().stream().map(o -> o.get("name").getAsString()).collect(Collectors.joining(", "));
        int n = WhiteList.whitelist.size();
        out.reply("cmd.wl_list", "§7There are %s whitelisted player(s): %s", String.valueOf(n), names);
        return n;
    }

    public int whitelistAdd(Reply out, String name) {
        ModerationServer.Profile p = server.lookupProfile(name).orElse(null);
        if (p == null) return notFound(out, name);
        if (WhiteList.whitelist.containsKey(p.id().toString())) return no(out, "cmd.wl_already", "§cPlayer is already whitelisted");
        WhiteList.addPlayer(p.id().toString(), p.name());
        out.reply("cmd.wl_added", "§aAdded %s to the whitelist", p.name());
        return 1;
    }

    public int whitelistRemove(Reply out, String name) {
        if (!WhiteList.removePlayer(name)) return no(out, "cmd.wl_not", "§cPlayer is not whitelisted: %s", name);
        out.reply("cmd.wl_removed", "§aRemoved %s from the whitelist", name);
        return 1;
    }

    public int ban(Reply out, String name, String reason) {
        if (!server.hosting()) return notHosting(out);
        // 접속 중이 아니어도 계정 조회(바닐라 ban 과 같다)
        ModerationServer.Profile p = server.lookupProfile(name).orElse(null);
        if (p == null) return notFound(out, name);
        if (server.isHost(p.id(), p.name())) return no(out, "cmd.ban_owner", "§cYou cannot ban the room owner.");
        if (isPlayerBanned(p.id().toString())) return no(out, "cmd.ban_already", "§cNothing changed. The player is already banned");
        String r = reason != null ? reason : DEFAULT_BAN_REASON;
        banPlayer(p.id().toString(), p.name(), r);
        server.player(p.id()).ifPresent(online -> server.kick(online, "msg.disc_banned", "§cYou have been banned: %s", r));
        out.reply("cmd.banned", "§aBanned %s", p.name());
        return 1;
    }

    public int banIp(Reply out, String target, String reason) {
        if (!server.hosting()) return notHosting(out);
        // 플레이어 이름이면 IP 로 바꾸고, 아니면 입력을 IP 로 본다
        String ip = target;
        Optional<GamePlayer> p = server.playerByName(target);
        if (p.isPresent()) {
            if (server.isHost(p.get().id(), p.get().name())) return no(out, "cmd.ban_owner", "§cYou cannot ban the room owner.");
            // 터널 때문에 게임이 보는 IP 는 항상 127.0.0.1 → 로그인 때 기록한 실제 IP 를 쓴다
            ip = realIpOf(p.get().id());
            if (ip == null || ip.startsWith("127.")) return no(out, "cmd.ip_unresolved", "§cCannot resolve the real IP of %s.", target);
        }
        if (isIpBanned(ip)) return no(out, "cmd.ip_ban_already", "§cNothing changed. That IP is already banned");
        String r = reason != null ? reason : DEFAULT_BAN_REASON;
        BanList.banIp(ip, r);
        for (GamePlayer sp : server.players()) {
            if (server.isHost(sp.id(), sp.name())) continue;
            if (ip.equals(realIpOf(sp.id()))) server.kick(sp, "msg.disc_ip_banned", "§cYour IP has been banned: %s", r);
        }
        if (p.isPresent()) out.reply("cmd.ip_banned_player", "§aBanned the IP of %s (tag %s)", target, ipTag(ip));
        else out.reply("cmd.ip_banned", "§aBanned IP: %s", ip);
        return 1;
    }

    public int pardon(Reply out, String name) {
        if (bannedNames().stream().noneMatch(n -> n.equalsIgnoreCase(name))) {
            return no(out, "cmd.pardon_none", "§cNothing changed. The player is not banned");
        }
        pardonPlayer(name);
        out.reply("cmd.unbanned", "§aUnbanned %s", name);
        return 1;
    }

    public int pardonAddress(Reply out, String ip) {
        String banned = resolveBannedIp(ip);
        if (!isIpBanned(banned)) return no(out, "cmd.pardon_ip_none", "§cNothing changed. That IP is not banned");
        pardonIp(banned);
        out.reply("cmd.ip_unbanned", "§aUnbanned IP: %s", ip); // 사용자가 친 값(표식 또는 IP)만 되돌려 준다
        return 1;
    }

    public int kick(Reply out, String name, String reason) {
        if (!server.hosting()) return notHosting(out);
        GamePlayer target = server.playerByName(name).orElse(null);
        if (target == null) return notFound(out, name);
        if (server.isHost(target.id(), target.name())) return no(out, "cmd.kick_owner", "§cYou cannot kick the room owner.");
        server.kickLiteral(target, "§c" + (reason != null ? reason : DEFAULT_KICK_REASON));
        out.reply("cmd.kicked", "§aKicked %s", target.name());
        return 1;
    }

    public int op(Reply out, String name) {
        if (!server.hosting()) return notHosting(out);
        ModerationServer.Profile p = server.lookupProfile(name).orElse(null);
        if (p == null) return notFound(out, name);
        // OP 의 기준은 파일(ops.json) — 월드 OP 목록에만 있는 사람은 파일에 올려 준다. 둘 다 있으면 "바뀐 것 없음".
        boolean inWorld = server.isOperator(p.id(), p.name());
        boolean inFile = OpList.contains(p.id().toString());
        if (inWorld && inFile) return no(out, "cmd.op_already", "§cNothing changed. The player already is an operator");
        server.grantOp(p, 2); // 통합 서버 기본 레벨 — ban·kick 은 우리 명령이 OP 목록 소속으로 판단하므로 레벨이 더 높을 필요가 없다
        OpList.noteGranted(p.id().toString()); // 방을 닫을 때 월드 OP 목록에서 내린다(파일에는 남는다)
        OpList.add(p.id().toString(), p.name());
        out.reply("cmd.opped", "§aMade %s a server operator", p.name());
        return 1;
    }

    public int deop(Reply out, String name) {
        ModerationServer.Profile p = server.lookupProfile(name).orElse(null);
        if (p == null) return notFound(out, name);
        boolean inWorld = server.isOperator(p.id(), p.name());
        boolean inFile = OpList.contains(p.id().toString());
        if (!inWorld && !inFile) return no(out, "cmd.deop_none", "§cNothing changed. The player is not an operator");
        if (inWorld) server.revokeOp(p);
        OpList.remove(p.id().toString()); // 파일에서도 뺀다 — 다음 방부터 OP 가 되지 않는다
        out.reply("cmd.deopped", "§aMade %s no longer a server operator", p.name());
        return 1;
    }

    /** @param mode 0 = 허용, 1 = 거절(내보냄), 2 = 허용 목록에서 뺌 */
    public int admit(Reply out, String name, int mode) {
        if (!server.hosting()) return notHosting(out);
        int r = mode == 0 ? admit.admit(name) : mode == 1 ? admit.deny(name) : AdmitList.untrust(name);
        if (r == 0) {
            if (mode == 2) out.reply("cmd.unadmit_none", "§cNothing changed. %s is not on the admitted list", name);
            else out.reply("cmd.admit_none", "§cNobody named %s is waiting to be admitted", name);
            return 0;
        }
        out.reply(mode == 0 ? "cmd.admit_ok" : mode == 1 ? "cmd.deny_ok" : "cmd.unadmit_ok",
                mode == 0 ? "§aAdmitted %s" : mode == 1 ? "§aRemoved %s" : "§aRemoved %s from the admitted list", name);
        return 1;
    }

    private static int notHosting(Reply out) {
        return no(out, "cmd.not_hosting", "§cOnly available while hosting a room.");
    }

    private static int notFound(Reply out, String name) {
        return no(out, "cmd.player_not_found", "§cCould not find a player named %s", name);
    }

    private static int no(Reply out, String key, String fallback, Object... args) {
        out.reply(key, fallback, args);
        return 0;
    }
}
