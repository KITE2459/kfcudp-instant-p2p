package kfc.udp.core.moderation;

/** 명령을 실행한 사람에게 보내는 한 줄 — 번역 키(모드 접두사 없이)와 영어 대체 문구. */
public interface Reply {
    void reply(String key, String fallback, Object... args);
}
