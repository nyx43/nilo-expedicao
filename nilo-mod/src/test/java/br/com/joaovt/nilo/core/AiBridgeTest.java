package br.com.joaovt.nilo.core;

import java.net.StandardProtocolFamily;
import java.net.UnixDomainSocketAddress;
import java.nio.ByteBuffer;
import java.nio.channels.ServerSocketChannel;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.Properties;
import java.util.UUID;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.api.condition.EnabledOnOs;
import org.junit.jupiter.api.condition.OS;
import static org.junit.jupiter.api.Assertions.*;

class AiBridgeTest {
    @Test void disabledUnlessExplicitlyAuthorized() {
        var p = new Properties();
        UUID owner = UUID.randomUUID();
        assertFalse(AiSettings.read(p).allows(owner, true));
        p.setProperty("aiEnabled", "true");
        var local = AiSettings.read(p);
        assertEquals("gemini-helium-low", local.model());
        assertTrue(local.allows(owner, true));
        assertFalse(local.allows(owner, false));
        p.setProperty("aiPlayer", "invalid");
        assertEquals(AiSettings.OFF, AiSettings.read(p));
        p.setProperty("aiPlayer", owner.toString());
        p.setProperty("aiModel", "gemini-4-neon-low");
        assertTrue(AiSettings.read(p).allows(owner, false));
        assertFalse(AiSettings.read(p).allows(UUID.randomUUID(), true));
        assertEquals("gemini-4-neon-low", AiSettings.read(p).model());
        p.setProperty("aiModel", "--help");
        assertEquals(AiSettings.OFF, AiSettings.read(p));
    }

    @Test @EnabledOnOs(OS.LINUX)
    void socketCarriesOnlyGoalAndFlags(@TempDir Path dir) throws Exception {
        var path = dir.resolve("ai.sock");
        var request = new AiBridge.Request("gemini-helium-low", AiBridge.Goal.INICIO, true, false, false);
        try (var server = ServerSocketChannel.open(StandardProtocolFamily.UNIX)) {
            server.bind(UnixDomainSocketAddress.of(path));
            java.nio.file.Files.setPosixFilePermissions(path,
                    java.nio.file.attribute.PosixFilePermissions.fromString("rw-------"));
            for (var output : new String[]{"KIT_MADEIRA", "SEGUIR\n", "SEGUIR /nilo cancelar", "TRUNCATED"}) {
                var read = new FutureTask<>(() -> {
                    try (var peer = server.accept()) {
                        var bytes = ByteBuffer.allocate(128);
                        while (bytes.hasRemaining() && peer.read(bytes) >= 0) {
                            if (bytes.position() > 0 && bytes.get(bytes.position() - 1) == 10) break;
                        }
                        peer.write(ByteBuffer.wrap(new byte[]{(byte) (output.equals("TRUNCATED") ? 12 : output.length())}));
                        peer.write(StandardCharsets.US_ASCII.encode(output));
                        return StandardCharsets.US_ASCII.decode(bytes.flip()).toString();
                    }
                });
                Thread.startVirtualThread(read);
                String reply = AiBridge.ask(path, request, System.nanoTime());
                assertEquals("gemini-helium-low INICIO true false false\n", read.get(3, TimeUnit.SECONDS));
                assertEquals(output.length() >= 16 || output.equals("TRUNCATED") ? null : output, reply);
            }
        }
    }
}
