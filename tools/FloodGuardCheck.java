package kfc.udp.client.quic;

/**
 * FloodGuard 가 의도대로 거르는지 확인한다 — 게임 없이 돈다(같은 패키지라 package-private 에 닿는다).
 * 실행(저장소 루트에서, 경로는 슬래시): javac -encoding UTF-8 -d $TMP/fg src/fabric/java/kfc/udp/client/quic/FloodGuard.java tools/FloodGuardCheck.java && java -cp $TMP/fg kfc.udp.client.quic.FloodGuardCheck
 */
public class FloodGuardCheck {
    static int fail = 0;

    static void check(boolean ok, String what) {
        if (!ok) { fail++; System.out.println("실패: " + what); }
    }

    public static void main(String[] args) {
        int[] events = new int[2]; // [켜짐, 꺼짐]
        FloodGuard g = new FloodGuard(on -> events[on ? 0 : 1]++);
        long t = 1_000_000;

        // 1) 아는 주소는 얼마를 보내도 받는다(게임 트래픽)
        for (int i = 0; i < 5000; i++) check(g.admit("1.1.1.1", true, t), "아는 주소는 늘 받는다");
        check(events[0] == 0, "아는 주소 트래픽은 방어 모드를 켜지 않는다");

        // 2) 모르는 주소 하나가 한도(60/초)를 넘기면 넘친 것만 버린다
        int ok = 0;
        for (int i = 0; i < 200; i++) if (g.admit("6.6.6.6", false, t + 1000)) ok++;
        check(ok == FloodGuard.PER_IP_PPS, "한 주소는 1초에 " + FloodGuard.PER_IP_PPS + "개까지: " + ok);
        check(g.admit("7.7.7.7", false, t + 1000), "다른 모르는 주소(정상 핸드셰이크)는 영향이 없다");

        // 3) 다음 초에는 다시 받는다(방어 모드가 아닌 동안)
        check(g.admit("6.6.6.6", false, t + 2500), "창이 지나면 다시 받는다");

        // 4) 여러 주소에서 퍼붓는 홍수 → 방어 모드: 모르는 주소는 전부 버리고 아는 주소만 받는다
        long f = t + 10_000;
        for (int i = 0; i < FloodGuard.UNKNOWN_PPS + 50; i++) g.admit("9.9." + (i / 250) + "." + (i % 250), false, f);
        check(events[0] == 1, "방어 모드가 켜졌다고 한 번 알린다: " + events[0]);
        check(!g.admit("8.8.8.8", false, f + 10), "방어 모드에서는 모르는 주소를 받지 않는다");
        check(g.admit("1.1.1.1", true, f + 10), "방어 모드에서도 아는 주소는 받는다");
        check(g.defending(f + 10), "방어 중");

        // 5) 공격이 이어지는 동안은 끝나지 않는다
        long later = f + FloodGuard.DEFENSE_MS - 1000;
        for (int i = 0; i < FloodGuard.UNKNOWN_PPS + 50; i++) g.admit("9.8." + (i / 250) + "." + (i % 250), false, later);
        check(g.defending(later + FloodGuard.DEFENSE_MS - 1), "공격이 이어지면 방어 시간이 늘어난다");

        // 6) 공격이 멎고 시간이 지나면 풀리고 한 번 알린다
        long end = later + FloodGuard.DEFENSE_MS + 5000;
        check(g.admit("8.8.8.8", false, end), "끝나면 다시 받는다");
        check(events[1] == 1, "끝났다고 한 번 알린다: " + events[1]);

        System.out.println(fail == 0 ? "모두 통과" : "실패 " + fail + "개");
        System.exit(fail == 0 ? 0 : 1);
    }
}
