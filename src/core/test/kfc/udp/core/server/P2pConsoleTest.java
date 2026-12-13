package kfc.udp.core.server;

import static org.junit.jupiter.api.Assertions.*;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;
import org.junit.jupiter.api.Test;

class P2pConsoleTest {

    /** 호출을 기록하는 가짜 서비스. */
    private static final class Fake implements P2pService {
        final List<String> calls = new ArrayList<>();
        boolean failStart;

        @Override public List<String> status() { calls.add("status"); return List.of("열림"); }
        @Override public void start() throws Exception { calls.add("start"); if (failStart) throw new Exception("포트 사용 중"); }
        @Override public void stop() { calls.add("stop"); }
        @Override public List<String> setOpen(boolean on) { calls.add("open:" + on); return List.of(on ? "열림" : "닫힘"); }
        @Override public String regenerateCode() { calls.add("regenerate"); return "ABC123"; }
        @Override public List<String> loginStart() { calls.add("login"); return List.of("코드 입력"); }
        @Override public List<String> logout() { calls.add("logout"); return List.of("로그아웃"); }
        @Override public List<String> consentInfo() { calls.add("consentInfo"); return List.of("약관"); }
        @Override public List<String> consentAccept() { calls.add("consentAccept"); return List.of("동의함"); }
        @Override public List<String> ipBan(String p) { calls.add("ipban:" + p); return List.of("밴 " + p); }
        @Override public List<String> ipUnban(String t) { calls.add("ipunban:" + t); return List.of("해제 " + t); }
        @Override public List<String> ipList() { calls.add("iplist"); return List.of("목록"); }
    }

    /** 출력을 모으고, 비동기 작업은 바로 실행한다. */
    private static final class Out implements P2pConsole.Out {
        final List<String> lines = new ArrayList<>();
        int asyncJobs;

        @Override public void reply(List<String> l) { lines.addAll(l); }
        @Override public void async(Supplier<List<String>> job) { asyncJobs++; lines.addAll(job.get()); }
    }

    private static Out run(Fake f, String... args) {
        Out out = new Out();
        P2pConsole.run(f, args, out, l -> l);
        return out;
    }

    @Test
    void 인자가_없으면_상태() {
        Fake f = new Fake();
        assertEquals(List.of("열림"), run(f).lines);
        assertEquals(List.of("status"), f.calls);
    }

    @Test
    void 서비스가_없으면_안내() {
        Out out = new Out();
        P2pConsole.run(null, new String[]{"status"}, out, l -> l);
        assertEquals(List.of("아직 시작 전이다"), out.lines);
    }

    @Test
    void 상태_답에_덧붙임() {
        Out out = new Out();
        P2pConsole.run(new Fake(), new String[]{"status"}, out, l -> { var x = new ArrayList<>(l); x.add("프록시 뒤"); return x; });
        assertEquals(List.of("열림", "프록시 뒤"), out.lines);
    }

    @Test
    void 다시_열기는_멈추고_시작하고_상태를_준다() {
        Fake f = new Fake();
        Out out = run(f, "reload");
        assertEquals(List.of("stop", "start", "status"), f.calls);
        assertEquals(1, out.asyncJobs);
        assertEquals(List.of("열림"), out.lines);
    }

    @Test
    void 다시_열기가_실패하면_이유를_준다() {
        Fake f = new Fake();
        f.failStart = true;
        assertEquals(List.of("다시 열지 못했다: 포트 사용 중"), run(f, "reload").lines);
    }

    @Test
    void 열고_닫기() {
        Fake f = new Fake();
        assertEquals(List.of("닫힘"), run(f, "close").lines);
        Out out = run(f, "open");
        assertEquals(List.of("열림"), out.lines);
        assertEquals(1, out.asyncJobs);
        assertEquals(List.of("open:false", "open:true"), f.calls);
        assertTrue(P2pConsole.SUBS.containsAll(List.of("open", "close")));
    }

    @Test
    void 새_코드() {
        assertEquals(List.of("새 초대 코드: ABC123 (옛 코드는 닫혔다)"), run(new Fake(), "regenerate").lines);
    }

    @Test
    void 동의는_accept_일_때만_실행한다() {
        Fake f = new Fake();
        assertEquals(List.of("약관"), run(f, "consent").lines);
        assertEquals(0, run(f, "consent").asyncJobs);
        Out out = run(f, "consent", "accept");
        assertEquals(List.of("동의함"), out.lines);
        assertEquals(1, out.asyncJobs);
    }

    @Test
    void IP_밴_명령은_인자를_요구한다() {
        Fake f = new Fake();
        assertEquals(List.of("사용법: p2p ipban <접속자 이름>"), run(f, "ipban").lines);
        assertEquals(List.of("사용법: p2p ipunban <태그>"), run(f, "ipunban").lines);
        assertEquals(List.of("밴 Alice"), run(f, "ipban", "Alice").lines);
        assertEquals(List.of("해제 Zq9"), run(f, "ipunban", "Zq9").lines);
        assertEquals(List.of("목록"), run(f, "iplist").lines);
    }

    @Test
    void 모르는_명령은_사용법() {
        Out out = run(new Fake(), "nonsense");
        assertEquals(1, out.lines.size());
        assertTrue(out.lines.get(0).startsWith("사용법: p2p status|reload"));
    }

    @Test
    void 탭_완성_후보에_모든_명령이_있다() {
        assertTrue(P2pConsole.SUBS.containsAll(List.of("status", "reload", "regenerate", "login", "logout", "consent", "ipban", "ipunban", "iplist")));
    }
}
