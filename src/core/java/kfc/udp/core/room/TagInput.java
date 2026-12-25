package kfc.udp.core.room;

import java.util.List;
import kfc.udp.core.config.P2PConfig;

/** 방 만들기의 채널 입력 — 규칙은 {@code P2PConfig.parseChannels} 와 같되, 길이 초과·중복·개수 초과는 조용히 자르지 않고 알려 준다. */
public final class TagInput {

    private TagInput() {}

    /** 번역 키와 인자 — 화면에 보여 줄 마지막 문제. */
    public record Error(String key, Object arg) {}

    public static boolean has(List<String> tags, String tag) {
        return tags.stream().map(P2PConfig::channelKey).anyMatch(P2PConfig.channelKey(tag)::equals);
    }

    /** 쉼표로 여러 개를 {@code tags} 에 더한다. 문제가 없으면 null. */
    public static Error add(List<String> tags, String raw) {
        Error error = null;
        for (String part : raw.split(",")) {
            String v = part.trim();
            if (v.startsWith("#")) v = v.substring(1).trim();
            if (v.isEmpty()) continue;
            if (tags.size() >= P2PConfig.MAX_HOST_CHANNELS) return new Error("instant-p2p.wizard.tags.err.full", P2PConfig.MAX_HOST_CHANNELS);
            if (v.length() > P2PConfig.MAX_CHANNEL_LENGTH) error = new Error("instant-p2p.wizard.tags.err.long", P2PConfig.MAX_CHANNEL_LENGTH);
            else if (has(tags, v)) error = new Error("instant-p2p.wizard.tags.err.dup", v);
            else tags.add(v);
        }
        return error;
    }
}
