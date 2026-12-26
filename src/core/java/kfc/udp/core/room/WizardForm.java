package kfc.udp.core.room;

import kfc.udp.core.config.P2PConfig;
import kfc.udp.core.room.WizardSteps.Step;
import kfc.udp.core.streamer.StreamerPicker;

import java.util.ArrayList;
import java.util.List;
import java.util.function.IntFunction;

/**
 * 방 만들기 마법사가 모으는 값과 그 값에 대한 판단 — 화면(RoomWizardScreen)은 그리기·입력 위젯만 맡고, 태그·스트리머 추가/삭제, 정원 검사,
 * 옵션 켜고 끄기, 확인 단계의 요약 줄, 설정 파일에 반영하는 일은 여기서 한다. 번역은 {@link Tr} 로 받는다(화면이 게임의 번역기를 넘긴다).
 */
public final class WizardForm {

    /** 번역기 — 화면이 마크의 번역(Text.translatable)을 넘기고, 시험은 키를 그대로 돌려주는 것을 넘긴다. */
    @FunctionalInterface
    public interface Tr {
        String t(String key, Object... args);
    }

    public record Streamer(String name, String id) { }

    /** 게임 모드 번호 순서(바닐라 GameMode 의 순서와 같다). */
    public static final List<String> MODES = List.of("survival", "creative", "adventure", "spectator");

    /** 확인 단계의 한 줄 — {@code target} 은 그 줄을 누르면 돌아갈 단계. */
    public record SumRow(String label, String value, Step target) { }

    /** 방 옵션 — 이름·설명은 기존 번역 키 그대로(CustomRoomScreen 의 체크박스·툴팁과 같은 말). */
    public static final String[][] OPTIONS = {
            {"instant-p2p.custom_room.allow_commands", "instant-p2p.custom_room.allow_commands_tooltip"},
            {"instant-p2p.force_relay", "instant-p2p.force_relay_tooltip"},
            {"instant-p2p.custom_room.allow_broadcast", "instant-p2p.custom_room.allow_broadcast_tooltip"},
            {"instant-p2p.approval_gate", "instant-p2p.approval_gate_tooltip"},
            {"instant-p2p.discord_only", "instant-p2p.discord_only_tooltip"},
    };

    private final P2PConfig.LastRoom last = P2PConfig.lastRoom();
    public boolean publicRoom = last.publicRoom();
    public String title = last.title();
    public final List<String> tags = new ArrayList<>(P2PConfig.getChannels());
    public final List<Streamer> streamers = new ArrayList<>();
    public int mode = Math.max(0, MODES.indexOf(last.gameMode())); // 게임 모드 번호: 0 서바이벌 · 1 크리에이티브 · 2 모험(기본) · 3 관전
    public int maxPlayers = HostRoom.parseMaxPlayers(String.valueOf(last.maxPlayers())) > 0 ? last.maxPlayers() : 8;
    public String maxText = String.valueOf(maxPlayers);
    public boolean allowCheats = last.allowCheats();
    public boolean forceRelay = P2PConfig.isRelayOnly();
    public boolean allowBroadcast = P2PConfig.isAllowBroadcast();
    public boolean approvalGate = P2PConfig.isApprovalGate();
    public boolean discordOnly = P2PConfig.isDiscordOnly();
    public boolean streamerOnly = P2PConfig.isStreamerOnly();

    public String tagTyped = "", streamerTyped = "";
    public String tagError = "", streamerError = "", maxError = "";
    public String defaultTitle = "Room";

    public boolean hasTag(String t) {
        return TagInput.has(this.tags, t);
    }

    /** 쉼표로 이어 쓴 태그를 더한다 — 오류는 {@link #tagError} 에 번역해서 둔다. */
    public void addTags(String raw, Tr tr) {
        TagInput.Error err = TagInput.add(this.tags, raw);
        this.tagError = err == null ? "" : tr.t(err.key(), err.arg());
    }

    public void removeChip(boolean streamer, int index) {
        if (streamer) {
            this.streamers.remove(index);
            this.streamerError = "";
        } else {
            this.tags.remove(index);
            this.tagError = "";
        }
    }

    public boolean isAdded(String name) {
        return this.streamers.stream().anyMatch(s -> P2PConfig.sameStreamerChannel(s.name(), name));
    }

    /** 검색 결과에서 고른 스트리머를 더한다. 이미 있거나 가득 차면 {@link #streamerError} 를 두고 false. */
    public boolean addStreamer(StreamerPicker.Row r, Tr tr) {
        if (r == null || this.isAdded(r.name())) {
            this.streamerError = tr.t("instant-p2p.wizard.streamers.err.dup");
            return false;
        }
        if (this.streamers.size() >= P2PConfig.MAX_STREAMER_CHANNELS) {
            this.streamerError = tr.t("instant-p2p.wizard.streamers.err.full", P2PConfig.MAX_STREAMER_CHANNELS);
            return false;
        }
        this.streamers.add(new Streamer(r.name(), r.id()));
        this.streamerError = "";
        return true;
    }

    /** 입력한 정원이 맞으면 반영하고 true, 아니면 {@link #maxError} 를 두고 false. */
    public boolean validateMax(Tr tr) {
        int v = HostRoom.parseMaxPlayers(this.maxText);
        if (v > 0) {
            this.maxPlayers = v;
            this.maxError = "";
            return true;
        }
        this.maxError = tr.t("instant-p2p.wizard.game.err.max", HostRoom.MIN_PLAYERS, HostRoom.MAX_PLAYERS);
        return false;
    }

    /** 정원 입력란을 {@code delta} 만큼 옮긴 값(범위 안으로). */
    public int steppedMax(int delta) {
        return Math.max(HostRoom.MIN_PLAYERS, Math.min(HostRoom.MAX_PLAYERS, this.maxPlayers + delta));
    }

    public boolean option(int i) {
        return switch (i) {
            case 0 -> this.allowCheats;
            case 1 -> this.forceRelay;
            case 2 -> this.allowBroadcast;
            case 3 -> this.approvalGate;
            default -> this.discordOnly;
        };
    }

    /**
     * 옵션을 켜고 끈다. 방송 허용을 켜려는데 스트리머 보호 경고를 아직 안 닫았으면 켜지 않고 true 를 돌려준다 —
     * 화면이 경고를 띄우고, 확인하면 {@link #allowBroadcast} 를 켠다.
     */
    public boolean toggleOption(int i) {
        switch (i) {
            case 0 -> this.allowCheats = !this.allowCheats;
            case 1 -> this.forceRelay = !this.forceRelay;
            case 2 -> {
                if (this.allowBroadcast) this.allowBroadcast = false;
                else if (P2PConfig.isStreamerProtectionWarningDismissed()) this.allowBroadcast = true;
                else return true;
            }
            case 3 -> this.approvalGate = !this.approvalGate;
            default -> this.discordOnly = !this.discordOnly;
        }
        return false;
    }

    /** 확인 단계에 보일 줄들. {@code modeName} 은 게임 모드 번호 → 이름(게임의 번역). */
    public List<SumRow> summary(Tr tr, IntFunction<String> modeName) {
        String none = tr.t("instant-p2p.wizard.confirm.none");
        List<SumRow> out = new ArrayList<>();
        out.add(new SumRow(tr.t("instant-p2p.wizard.confirm.kind"),
                tr.t(this.publicRoom ? "instant-p2p.wizard.room.public" : "instant-p2p.wizard.room.invite"), Step.ROOM));
        out.add(new SumRow(tr.t("instant-p2p.wizard.confirm.title"), !this.publicRoom ? tr.t("instant-p2p.wizard.confirm.no_title")
                : this.title.isBlank() ? this.defaultTitle : this.title.trim(), Step.ROOM));
        out.add(new SumRow(tr.t("instant-p2p.wizard.confirm.tags"), !this.publicRoom ? tr.t("instant-p2p.wizard.confirm.no_tags")
                : this.tags.isEmpty() ? none : String.join(", ", this.tags),
                this.publicRoom ? Step.TAGS : Step.ROOM));
        List<String> names = new ArrayList<>();
        for (Streamer s : this.streamers) names.add(s.name());
        String joined = String.join(", ", names);
        out.add(new SumRow(tr.t("instant-p2p.wizard.confirm.streamers"), names.isEmpty() ? none
                : this.publicRoom && this.streamerOnly ? tr.t("instant-p2p.wizard.confirm.streamers_only", joined) : joined, Step.STREAMERS));
        out.add(new SumRow(tr.t("instant-p2p.wizard.confirm.game"),
                tr.t("instant-p2p.wizard.confirm.game_value", modeName.apply(this.mode), this.maxPlayers), Step.GAME));
        List<String> on = new ArrayList<>();
        for (int i = 0; i < OPTIONS.length; i++) if (this.option(i)) on.add(tr.t(OPTIONS[i][0]));
        out.add(new SumRow(tr.t("instant-p2p.wizard.confirm.options"), on.isEmpty() ? none : String.join(", ", on), Step.GAME));
        return out;
    }

    /** 방을 열기 전에 고른 값을 설정에 적는다(공개 방이면 태그도). */
    public void applyToConfig() {
        if (this.publicRoom) {
            P2PConfig.setChannels(String.join(",", this.tags));
            P2PConfig.setStreamerOnly(this.streamerOnly);
        }
        List<String> names = new ArrayList<>();
        for (Streamer s : this.streamers) names.add(s.name());
        P2PConfig.setStreamerChannel(String.join(",", names));
        P2PConfig.setRelayOnly(this.forceRelay);
        P2PConfig.setAllowBroadcast(this.allowBroadcast);
        P2PConfig.setApprovalGate(this.approvalGate);
        P2PConfig.setDiscordOnly(this.discordOnly);
        P2PConfig.setLastRoom(new P2PConfig.LastRoom(this.publicRoom, this.title.trim(), this.maxPlayers, MODES.get(this.mode), this.allowCheats));
    }

    /** 방을 열 때 넘길 제목 — 초대 코드 방이면 null. */
    public String titleOrNull() {
        return this.publicRoom ? this.title.trim() : null;
    }
}
