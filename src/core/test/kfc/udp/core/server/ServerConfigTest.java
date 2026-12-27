package kfc.udp.core.server;

import static org.junit.jupiter.api.Assertions.*;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import kfc.udp.core.TestEnv;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class ServerConfigTest {
    @BeforeEach
    void env() { TestEnv.install(); }

    @Test
    void 공지_채널에_방송과_스트리머_표지를_붙인다() {
        ServerConfig c = new ServerConfig();
        c.channel = "a,b";
        assertEquals("a,b", c.announcedChannel());
        c.streamerChannel = " 하나 , 둘 ";
        c.allowBroadcast = true;
        assertEquals("a,b,streamer=하나,streamer=둘,broadcast", c.announcedChannel());
    }

    @Test
    void 태그_칸에_적은_broadcast_는_설정을_대신하지_못한다() {
        ServerConfig c = new ServerConfig();
        c.channel = "a,broadcast";
        assertEquals("a", c.announcedChannel());
    }

    @Test
    void 디스코드_인증자만은_끈_값도_보낸다() {
        ServerConfig c = new ServerConfig();
        assertEquals("{\"banned\":[],\"ipBanned\":[],\"allow\":null,\"discordOnly\":false}", c.aclJson(java.util.List.of()));
        c.discordOnly = true;
        assertEquals("{\"banned\":[],\"ipBanned\":[],\"allow\":null,\"discordOnly\":true}", c.aclJson(java.util.List.of()));
    }

    @Test
    void 옛_설정의_방_값은_room_json_으로_옮기고_비밀값만_남긴다(@TempDir Path dir) throws IOException {
        Path file = dir.resolve("p2p-server.json"), room = dir.resolve("room.json");
        Files.writeString(file, "{\"publicRoom\":true,\"title\":\"우리 서버\",\"channel\":\"a\",\"maxPlayers\":30}");
        ServerConfig c = ServerConfig.load(file);
        assertTrue(c.publicRoom);
        assertEquals("우리 서버", c.title);
        assertTrue(Files.readString(room).contains("\"channels\": \"a\""));
        String left = Files.readString(file);
        assertTrue(left.contains("hostKey"));
        assertFalse(left.contains("title") || left.contains("channel") || left.contains("publicRoom"));
        assertFalse(Files.readString(room).contains("hostKey"));
        assertEquals(30, ServerConfig.load(file).maxPlayers); // 다시 읽어도 그대로
    }

    @Test
    void 클라이언트에서_복사한_room_json_이_이기고_모르는_키는_남는다(@TempDir Path dir) throws IOException {
        Path file = dir.resolve("p2p-server.json"), room = dir.resolve("room.json");
        ServerConfig.load(file);
        Files.writeString(room, "{\"channels\":\"b,c\",\"discordOnly\":true,\"approvalGate\":true}");
        ServerConfig c = ServerConfig.load(file);
        assertEquals("b,c", c.channel);
        assertTrue(c.discordOnly);
        assertTrue(Files.readString(room).contains("approvalGate"));
    }

    @Test
    void room_json_이_깨지면_열지도_덮어쓰지도_않는다(@TempDir Path dir) throws IOException {
        Path file = dir.resolve("p2p-server.json"), room = dir.resolve("room.json");
        ServerConfig.load(file);
        String before = Files.readString(file);
        Files.writeString(room, "{\"discordOnly\": tru");
        ServerConfig c = ServerConfig.load(file);
        assertNotNull(c.loadError);
        assertFalse(c.enabled);
        c.save(file);
        assertEquals(before, Files.readString(file));
        assertEquals("{\"discordOnly\": tru", Files.readString(room));
    }
}
