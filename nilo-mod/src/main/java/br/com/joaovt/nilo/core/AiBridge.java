package br.com.joaovt.nilo.core;

import java.io.IOException;
import java.net.StandardProtocolFamily;
import java.net.UnixDomainSocketAddress;
import java.nio.ByteBuffer;
import java.nio.channels.SocketChannel;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.util.concurrent.TimeUnit;

/** Uma conexão local por decisão. O modo livre inclui somente a fala dirigida explicitamente ao Nilo. */
public final class AiBridge {
    private AiBridge() {}

    public enum Goal { VIAGEM, PAUSA, PERIGO, INICIO, AVENTURA }

    public record Request(String model, Goal goal, boolean following, boolean defend, boolean hasTools) {
        public String payload() {
            return model + " " + goal.name() + " " + following + " " + defend + " " + hasTools;
        }
    }

    public static String ask(Path socket, Request request, long started) throws IOException, InterruptedException {
        return exchange(socket, request.payload(), started, 15);
    }

    public static FreePlan play(String scene, long started) throws IOException, InterruptedException {
        if (scene.length() > 8192 || scene.indexOf('\n') >= 0) return null;
        return FreePlan.parse(exchange(Path.of("config", "nilo-livre.sock"), scene, started, 254));
    }

    private static String exchange(Path socket, String payload, long started, int limit)
            throws IOException, InterruptedException {
        if (Files.isSymbolicLink(socket) || Files.isSymbolicLink(socket.getParent())) return null;
        int parentMode = (int) Files.getAttribute(socket.getParent(), "unix:mode", LinkOption.NOFOLLOW_LINKS);
        if ((parentMode & 0022) != 0) return null;
        int mode = (int) Files.getAttribute(socket, "unix:mode", LinkOption.NOFOLLOW_LINKS);
        if ((mode & 0177077) != 0140000
                || !Files.getOwner(socket).equals(Files.getOwner(socket.getParent()))) return null;
        var address = UnixDomainSocketAddress.of(socket);
        try (var channel = SocketChannel.open(StandardProtocolFamily.UNIX)) {
            channel.configureBlocking(false);
            channel.connect(address);
            var message = StandardCharsets.US_ASCII.encode(payload + "\n");
            var reply = ByteBuffer.allocate(limit + 2);
            boolean sent = false;
            while (System.nanoTime() - started < TimeUnit.SECONDS.toNanos(55)) {
                if (channel.finishConnect()) {
                    if (!sent) {
                        var peer = channel.getOption(jdk.net.ExtendedSocketOptions.SO_PEERCRED);
                        if (!peer.user().equals(Files.getOwner(socket.getParent()))) return null;
                        channel.write(message);
                        sent = !message.hasRemaining();
                    }
                    if (sent && channel.read(reply) < 0) {
                        reply.flip();
                        if (reply.remaining() < 2 || Byte.toUnsignedInt(reply.get()) != reply.remaining()) return null;
                        return StandardCharsets.UTF_8.newDecoder().decode(reply).toString();
                    }
                    if (!reply.hasRemaining()) return null;
                }
                Thread.sleep(50);
            }
            return null;
        }
    }
}
