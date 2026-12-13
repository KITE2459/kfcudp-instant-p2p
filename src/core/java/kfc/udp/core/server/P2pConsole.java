package kfc.udp.core.server;

import java.util.List;
import java.util.function.Supplier;
import java.util.function.UnaryOperator;

/**
 * 서버 어댑터(Paper·Velocity)의 콘솔 명령 {@code /p2p …} 한 벌 — 어댑터는 입출력(출력·비동기 실행)만 맡고 명령의 뜻은 여기 한 곳에 둔다.
 * (Fabric 서버는 브리가디어 트리로 같은 서비스 호출을 이어 붙인다.)
 */
public final class P2pConsole {

    private P2pConsole() {}

    /** 어댑터가 채우는 출력 쪽. */
    public interface Out {
        void reply(List<String> lines);

        /** 네트워크를 기다리는 일 — 서버 스레드를 막지 않게 따로 돌리고 결과를 같은 콘솔에 보낸다. */
        void async(Supplier<List<String>> job);
    }

    /** 탭 완성 후보. */
    public static final List<String> SUBS = List.of("status", "open", "close", "reload", "regenerate", "login", "logout", "consent", "ipban", "ipunban", "iplist");

    private static final String USAGE = "사용법: p2p status|reload|open|close|regenerate|login|logout|consent [accept]|ipban <이름>|ipunban <태그>|iplist";

    /** @param statusDecor status 답에 덧붙일 말(프록시 뒤 안내 등) — 없으면 그대로 */
    public static void run(P2pService svc, String[] args, Out out, UnaryOperator<List<String>> statusDecor) {
        if (svc == null) { out.reply(List.of("아직 시작 전이다")); return; }
        String sub = args.length > 0 ? args[0] : "status";
        switch (sub) {
            case "status" -> out.reply(statusDecor.apply(svc.status()));
            case "reload" -> out.async(() -> {
                try {
                    svc.stop();
                    svc.start();
                    return svc.status();
                } catch (Exception e) {
                    return List.of("다시 열지 못했다: " + e.getMessage());
                }
            });
            case "regenerate" -> out.async(() -> {
                try {
                    return List.of("새 초대 코드: " + svc.regenerateCode() + " (옛 코드는 닫혔다)");
                } catch (Exception e) {
                    return List.of("바꾸지 못했다: " + e.getMessage());
                }
            });
            case "open" -> out.async(() -> svc.setOpen(true));
            case "close" -> out.async(() -> svc.setOpen(false));
            case "login" -> out.reply(svc.loginStart());
            case "logout" -> out.async(svc::logout);
            case "consent" -> {
                if (args.length > 1 && "accept".equals(args[1])) out.async(svc::consentAccept);
                else out.reply(svc.consentInfo());
            }
            case "ipban" -> out.reply(args.length > 1 ? svc.ipBan(args[1]) : List.of("사용법: p2p ipban <접속자 이름>"));
            case "ipunban" -> out.reply(args.length > 1 ? svc.ipUnban(args[1]) : List.of("사용법: p2p ipunban <태그>"));
            case "iplist" -> out.reply(svc.ipList());
            default -> out.reply(List.of(USAGE));
        }
    }
}
