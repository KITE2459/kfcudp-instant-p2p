package kfc.udp.server;

import kfc.udp.core.hostlog.Digests;

import java.util.ArrayList;
import java.util.List;

/**
 * 방장 기록에 실을 표지판 글·책 내용을 게임 객체에서 꺼낸다 — 믹스인(클라이언트 내장 서버와 전용 서버가 같이 쓴다)이 부른다. 클라이언트 쪽 SignSnapshot·
 * BookSnapshot 의 같은 부분과 <b>같은 결과</b>를 내야 접속자가 올린 증거와 방장 기록이 맞는다(모양은 {@link Digests}). 공통(main) 소스에 둔다 — 클라이언트 소스는
 * 전용 서버에서 못 읽는다.
 */
public final class LogTexts {

    private LogTexts() {}

    // 표지판이면 앞·뒤 면 글(비지 않은 줄을 " / " 로 이은 것), 아니면(또는 비었으면) null.
    //? if >=26.3 {
    /*public static String signText(Object be) {
        if (!(be instanceof net.minecraft.world.level.block.entity.SignBlockEntity sign)) return null;
        List<String> lines = new ArrayList<>();
        for (net.minecraft.world.level.block.entity.SignTextSlot slot : net.minecraft.world.level.block.entity.SignTextSlot.values()) {
            for (net.minecraft.network.chat.Component line : sign.getText(slot).getMessages(false)) lines.add(line.getString());
        }
        return Digests.signText(lines);
    }
    *///?} else if >=26.1 {
    /*public static String signText(Object be) {
        if (!(be instanceof net.minecraft.world.level.block.entity.SignBlockEntity sign)) return null;
        List<String> lines = new ArrayList<>();
        for (net.minecraft.world.level.block.entity.SignText face : new net.minecraft.world.level.block.entity.SignText[]{sign.getFrontText(), sign.getBackText()}) {
            for (net.minecraft.network.chat.Component line : face.getMessages(false)) lines.add(line.getString());
        }
        return Digests.signText(lines);
    }
    *///?} else {
    public static String signText(Object be) {
        if (!(be instanceof net.minecraft.block.entity.SignBlockEntity sign)) return null;
        List<String> lines = new ArrayList<>();
        for (net.minecraft.block.entity.SignText face : new net.minecraft.block.entity.SignText[]{sign.getFrontText(), sign.getBackText()}) {
            for (net.minecraft.text.Text line : face.getMessages(false)) lines.add(line.getString());
        }
        return Digests.signText(lines);
    }
    //?}

    //? if >=26.1 {
    /*public static String bookJson(Object stack) {
        if (!(stack instanceof net.minecraft.world.item.ItemStack st) || st.isEmpty()) return "";
        var written = st.get(net.minecraft.core.component.DataComponents.WRITTEN_BOOK_CONTENT);
        if (written != null) {
            List<String> pages = new ArrayList<>();
            for (var p : written.pages()) pages.add(p.raw().getString());
            return Digests.bookJson("written", norm(written.title().raw()), norm(written.author()), pages);
        }
        var writable = st.get(net.minecraft.core.component.DataComponents.WRITABLE_BOOK_CONTENT);
        if (writable != null) {
            List<String> pages = new ArrayList<>();
            for (var p : writable.pages()) pages.add(p.raw());
            return Digests.bookJson("writable", "", "", pages);
        }
        return "";
    }
    *///?} else {
    public static String bookJson(Object stack) {
        if (!(stack instanceof net.minecraft.item.ItemStack st) || st.isEmpty()) return "";
        var written = st.get(net.minecraft.component.DataComponentTypes.WRITTEN_BOOK_CONTENT);
        if (written != null) {
            List<String> pages = new ArrayList<>();
            for (var p : written.pages()) pages.add(p.raw().getString());
            return Digests.bookJson("written", norm(written.title().raw()), norm(written.author()), pages);
        }
        var writable = st.get(net.minecraft.component.DataComponentTypes.WRITABLE_BOOK_CONTENT);
        if (writable != null) {
            List<String> pages = new ArrayList<>();
            for (var p : writable.pages()) pages.add(p.raw());
            return Digests.bookJson("writable", "", "", pages);
        }
        return "";
    }
    //?}

    private static String norm(String s) {
        return s == null ? "" : s.strip();
    }
}
