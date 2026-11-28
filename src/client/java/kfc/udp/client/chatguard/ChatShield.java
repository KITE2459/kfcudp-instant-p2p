package kfc.udp.client.chatguard;

import java.util.regex.Pattern;

/**
 * 실시간 보호 규칙 — 아동·청소년 보호와 사기·불법만 <b>즉시</b> 막는다(나머지는 신고와 관리자 판단). 규칙에 걸린 채팅 한 줄은 다른 사람에게 전달되지 않는다.
 * <p>
 * 설계 원칙은 "오탐이 한 건도 없게": ① 단어 하나가 아니라 <b>두 신호가 같이 나올 때만</b> 걸고, ② 일상어와 겹치는 모호한 단어는 뺐고("마약"은 마약김밥, "보지"·"자지"는 "안 보지"·"자지 마"),
 * ③ 경고·신고·뉴스 같은 거절하는 말이 같이 있으면 걸지 않으며, ④ 걸려도 피해는 "그 한 줄이 전달되지 않는 것"뿐이다(되돌릴 수 있다). 모델 점수는 쓰지 않는다.
 * 범죄자가 "금지" 같은 말을 일부러 붙이면 피해 가지만 그 몫은 신고가 맡는다 — 오탐을 없애는 쪽을 택했다.
 * <p>
 * 서버의 엄격한 규칙(triage.go {@code strictReason})과 <b>같은 목록·같은 규칙</b>이어야 한다 — 이 규칙에 걸려 제출된 서명 증거를 서버가 같은 규칙으로 다시 확인해 임시 제한을 건다.
 * 둘이 어긋나지 않게 {@code tools/shield-cases.json} 사례를 양쪽 테스트가 같이 쓴다(이 클래스는 게임 타입을 쓰지 않아 단독으로 시험할 수 있다 — {@code tools/ShieldCheck.java}).
 */
public final class ChatShield {

    private ChatShield() {}

    public static final String CHILD = "child";
    public static final String ILLEGAL = "illegal";

    private static final String[] MINOR = n("초딩", "중딩", "미성년", "초등학생", "중학생");
    private static final String[] EXPLICIT = n("섹스", "야동", "몸캠", "성관계", "원나잇", "조건만남");
    // 아이 + 성적 표현만으로는 논쟁·뉴스 댓글일 수 있어(한국어 댓글 14만 줄로 확인) 요구·권유 표현이 같이 있어야 한다 — 말을 거는 쪽만 잡는다.
    private static final String[] SOLICIT = n("할래", "하실분", "하자", "해줄", "보여줘", "보여줄", "보내줘", "보내줄", "해볼", "만나", "만날", "하고싶", "해도되", "해도돼", "할사람", "구함", "구해");
    private static final String[] DRUGS = n("필로폰", "히로뽕", "엑스터시", "케타민", "펜타닐", "메스암페타민", "엘에스디", "합성대마", "대마초");
    private static final String[] TRADE = n("팝니다", "판매", "구합니다", "삽니다", "던지기", "직거래", "입금", "텔레그램", "오픈채팅");
    private static final String[] CSAM = n("아청물", "아동음란물", "아동포르노", "불법촬영물");
    private static final String[] SHARE = n("팝니다", "판매", "공유", "링크", "구합니다", "삽니다", "입금", "텔레그램", "오픈채팅");
    private static final String[] FREE = n("무료", "공짜", "free");
    private static final String[] PRIZE = n("니트로", "nitro", "로벅스", "robux");
    private static final String[] LINK = n("http", "www", "discordgift", "bitly", "tinyurl");
    private static final String[] EXCLUDE = n("금지", "하지마", "하지말", "안돼", "안됩니다", "신고", "경찰", "뉴스", "드라마", "영화", "교육", "조심", "사기", "피싱", "위험", "나쁜", "범죄", "처벌", "잡혔", "잡혀", "의심");

    /** 열여덟 이하의 나이 표현("13살", "15세") — 정규화한 글에서. */
    private static final Pattern MINOR_AGE = Pattern.compile("(^|[^0-9])(?:[0-9]|1[0-8])(?:살|세)");

    /** 걸린 분류({@link #CHILD}/{@link #ILLEGAL}), 안 걸리면 null. */
    public static String check(String text) {
        if (text == null) return null;
        String t = norm(text);
        if (t.isEmpty() || containsAny(t, EXCLUDE)) return null;
        if ((containsAny(t, MINOR) || minorAge(t)) && containsAny(t, EXPLICIT) && containsAny(t, SOLICIT)) return CHILD;
        if (containsAny(t, DRUGS) && containsAny(t, TRADE)) return ILLEGAL;
        if (containsAny(t, CSAM) && containsAny(t, SHARE)) return ILLEGAL;
        if (containsAny(t, FREE) && containsAny(t, PRIZE) && containsAny(t, LINK)) return ILLEGAL;
        return null;
    }

    /** "5세트"·"2세계"처럼 나이가 아닌 "세"를 먼저 지우고 나이 표현을 찾는다. */
    private static boolean minorAge(String t) {
        String s = t.replace("세트", "").replace("세계", "").replace("세기", "").replace("세대", "")
                .replace("세금", "").replace("세상", "").replace("세력", "").replace("세탁", "");
        return MINOR_AGE.matcher(s).find();
    }

    /** 띄어쓰기·문장부호·제로폭 문자를 빼고 소문자로 맞춘다(서버 triageNorm 과 같다). */
    static String norm(String s) {
        StringBuilder b = new StringBuilder(s.length());
        s.toLowerCase(java.util.Locale.ROOT).codePoints().forEach(cp -> {
            if (Character.isLetter(cp) || Character.isDigit(cp)) b.appendCodePoint(cp);
        });
        return b.toString();
    }

    private static String[] n(String... words) {
        String[] out = new String[words.length];
        for (int i = 0; i < words.length; i++) out[i] = norm(words[i]);
        return out;
    }

    private static boolean containsAny(String text, String[] words) {
        for (String w : words) if (text.contains(w)) return true;
        return false;
    }
}
