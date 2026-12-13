package kfc.udp.core.server;

import java.nio.file.Path;

/**
 * 게임 밖에서 서버 모드의 핵심(설정·고정 초대 코드·터널·하트비트·공개 방)을 시험하는 하니스 — 어댑터(Fabric 서버·Velocity) 없이
 * 아무 마인크래프트 서버(바닐라 포함)의 포트를 터널로 연다.
 * <pre>
 *   gradlew :core:serverProbe -Pargs="&lt;설정폴더&gt; &lt;이어줄 host:port&gt; [오프라인닉네임] [public] [login]"
 * </pre>
 * 처음 실행하면 설정 폴더에 p2p-server.json 이 만들어지고 초대 코드가 저장된다. Ctrl+C 로 끝낸다.
 */
public final class ServerProbe {

    private ServerProbe() {}

    public static void main(String[] args) throws Exception {
        if (args.length < 2) {
            System.out.println("사용법: ServerProbe <설정폴더> <host:port> [오프라인닉네임] [public]");
            System.exit(1);
        }
        Path dir = Path.of(args[0]);
        String target = args[1];
        String offline = args.length > 2 ? args[2] : "";
        boolean pub = args.length > 3 && "public".equals(args[3]);

        // 설정이 없으면 시험 값으로 한 번 만들어 준다
        Path file = dir.resolve("p2p-server.json");
        if (!java.nio.file.Files.exists(file)) {
            ServerConfig c = ServerConfig.load(file);
            c.offlineName = offline;
            c.save(file);
            java.nio.file.Files.writeString(dir.resolve("room.json"), "{\"publicRoom\":" + pub + ",\"title\":\"" + (pub ? "probe-server" : "") + "\"}");
        }

        ServerPlatform platform = new ServerPlatform() {
            @Override public String name() { return "probe"; }
            @Override public String modVersion() { return System.getProperty("kfcudp.modversion", "1.8"); }
            @Override public String mcVersion() { return System.getProperty("kfcudp.mcversion", "probe"); }
            @Override public Path configDir() { return dir; }
            @Override public String defaultTarget() { return target; }
            @Override public int onlinePlayers() { return 0; }
            @Override public int maxPlayers() { return 20; }
            @Override public void log(String level, String message) { System.out.println("[" + level + "] " + message); }
            @Override public boolean signedChatEnforced() { return !"false".equals(System.getProperty("kfcudp.probe.signed")); } // 바닐라 서버의 enforce-secure-profile 기본값(true)과 같게
        };
        ServerRoomService svc = new ServerRoomService(platform);
        if (args.length > 4 && "session".equals(args[4])) { // 받아 둔 정품 세션(-Dkfcudp.dev.session=<json: uuid,name,accessToken>)으로 동의·방 열기를 시험한다
            com.google.gson.JsonObject o = com.google.gson.JsonParser.parseString(java.nio.file.Files.readString(Path.of(System.getProperty("kfcudp.dev.session")))).getAsJsonObject();
            java.util.UUID id = java.util.UUID.fromString(o.get("uuid").getAsString().replaceFirst("(\\p{XDigit}{8})(\\p{XDigit}{4})(\\p{XDigit}{4})(\\p{XDigit}{4})(\\p{XDigit}+)", "$1-$2-$3-$4-$5"));
            String tok = o.get("accessToken").getAsString(), nm = o.get("name").getAsString();
            ServerCoreEnv.devSession = new kfc.udp.core.auth.McSession() {
                @Override public java.util.UUID uuid() { return id; }
                @Override public String accessToken() { return tok; }
                @Override public String name() { return nm; }
            };
            svc.consentAccept().forEach(System.out::println); // 서버가 동의를 받아 주는지
            svc.start();                                     // 인증 토큰(joinServer/hasJoined) → 랑데부 → 하트비트
            svc.status().forEach(System.out::println);
            Thread.sleep(Long.getLong("kfcudp.probe.holdMs", 20_000L));
            svc.stop();
            return;
        }
        if (args.length > 4 && "login".equals(args[4])) { // 로그인 안내만 확인하고 끝낸다(방은 열지 않는다)
            svc.loginStart().forEach(System.out::println);
            svc.awaitLogin(); // 사용자가 브라우저에서 로그인을 마칠 때까지(끝나면 방도 열린다)
            svc.status().forEach(System.out::println);
            svc.consentAccept().forEach(System.out::println);
            return;
        }
        Runtime.getRuntime().addShutdownHook(new Thread(svc::stop));
        svc.start();
        svc.status().forEach(System.out::println);
        Thread.currentThread().join();
    }
}
