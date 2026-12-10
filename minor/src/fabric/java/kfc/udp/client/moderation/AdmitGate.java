package kfc.udp.client.moderation;

import kfc.udp.core.moderation.AdmitFlow;

import net.minecraft.server.MinecraftServer;

//? if >=26.1 {
/*import net.minecraft.server.level.ServerPlayer;
*///?} else {
import net.minecraft.server.network.ServerPlayerEntity;
//?}

import java.util.UUID;

/**
 * 새 접속자는 <b>관전으로 시작</b>하고, 방장이 허용하면 처음 들어온 자리(월드 스폰)에서 방의 게임 모드로 입장한다 — 방장이 켠 방에서만(설정 {@link P2PConfig#isApprovalGate()}).
 * 낯선 사람(또는 알트 계정)이 들어오자마자 건물을 부수거나 함정을 파는 일을 막는 방장용 도구이고, 사람을 추측하는 규칙이 아니라 방장이 직접 정하는 규칙이다.
 * <ul>
 *   <li>방장, OP, 화이트리스트 사람, <b>예전에 허용한 사람</b>은 바로 입장한다. 허용한 사람은 {@code config/instant-p2p/admitted.json}에 남아 다음 방에서도 다시 묻지 않는다
 *       ({@code /unadmit} 으로 뺀다). 그래서 단골 친구는 첫 한 번만 허용하면 된다.</li>
 *   <li>대기 중에는 관전 모드이고 채팅은 할 수 없다({@link ChatGuard}). 방장에게는 [허용] [내보내기] 단추가 달린 안내가 뜬다 — {@code /admit}, {@code /deny} 와 같다.</li>
 *   <li>"처음 접속"의 기준은 "허용 목록에 없는 사람"이다 — 방을 연 시점이냐 월드에 들어온 시점이냐를 따지지 않는다(둘이 거의 같은 순간이고, 목록이 세션을 넘어 이어진다).</li>
 * </ul>
 * 게임 모드·텔레포트는 서버 명령으로 한다(버전마다 다른 API 를 피한다). 이름은 마인크래프트 규칙({@code [A-Za-z0-9_]})만 받는다.
 */
public final class AdmitGate {

    // 흐름은 core 의 AdmitFlow 한 벌이고, 마인크래프트 접근은 McGame(어댑터)이 한다 — 이 클래스는 둘을 잇는 얇은 정적 입구다.
    private static final McGame GAME = new McGame();
    private static final AdmitFlow FLOW = new AdmitFlow(GAME, GAME);

    private AdmitGate() {}

    /** 같은 패키지(관리 명령·추방)가 쓰는 어댑터 — 이 서버에 묶어서 준다. */
    static McGame game(MinecraftServer server) {
        return GAME.bind(server);
    }

    static AdmitFlow flow() {
        return FLOW;
    }

    /**
     * 방이 닫히면 대기자의 게임 모드를 되돌리고 기록을 지운다(허용 목록은 남는다). 연결을 끊기 <b>전에</b> 불러야 한다(끊긴 뒤에는 이미 저장됐다).
     */
    public static void reset(MinecraftServer server) {
        GAME.bind(server);
        FLOW.reset();
    }

    /** 대기 중에 나갔다 — 게임 모드를 되돌린다(플레이어 데이터가 저장되기 전인 DISCONNECT 시점에 부른다). */
    public static void onLeave(MinecraftServer server, UUID id) {
        GAME.bind(server);
        FLOW.onLeave(id);
    }

    //? if >=26.1 {
    /*public static void onJoin(MinecraftServer server, ServerPlayer p) {
    *///?} else {
    public static void onJoin(MinecraftServer server, ServerPlayerEntity p) {
    //?}
        GAME.bind(server);
        FLOW.onJoin(GAME.wrap(p));
    }

    /** 한 번만 부른다(P2PBanManager.registerCommands). 서버가 새로 떠도 이벤트는 그대로 쓰인다. */
    public static void registerTick() {
        net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents.END_SERVER_TICK.register(server -> {
            GAME.bind(server);
            FLOW.tick();
        });
    }

    /** 이 접속자를 대기시켜야 하는가(방장이 켠 방이고, 방장·OP·화이트리스트·예전에 허용한 사람이 아닐 때). 부작용 없음. */
    public static boolean shouldHold(MinecraftServer server, UUID id, String name) {
        GAME.bind(server);
        return FLOW.shouldHold(id, name);
    }

    /**
     * 대기시킬 접속자의 참여 안내를 <b>방장에게만</b> "OO 참여했습니다 (직결 통신) [허용] [내보내기]" 꼴로 보낸다. 다른 사람에게는 허용할 때까지 알리지 않는다.
     * joinMessage 는 바닐라가 만든 참여 안내(접미사 포함, 에라별 Text/Component) — PlayerJoinMessageMixin 이 넘긴다.
     */
    public static void announceHold(MinecraftServer server, UUID id, String name, Object joinMessage) {
        GAME.bind(server);
        FLOW.announceHold(id, name, joinMessage);
    }

    /** 허용 — 허용 목록에 올리고 방의 게임 모드로 바꿔 들어온 자리로 보낸다. 대기 중인 사람이 없으면 0. */
    public static int admit(MinecraftServer server, String name) {
        GAME.bind(server);
        return FLOW.admit(name);
    }

    /** 거절 — 내보낸다. */
    public static int deny(MinecraftServer server, String name) {
        GAME.bind(server);
        return FLOW.deny(name);
    }
}
