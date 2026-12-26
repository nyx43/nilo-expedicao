package br.com.joaovt.nilo.world;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;

/** Assinatura efêmera por servidor e vínculo. Não carrega regiões nem retém jogadores. */
final class CompanionMonitor {
    private final Map<UUID, UUID> viewers = new HashMap<>();

    void stop(UUID owner) { viewers.remove(owner); }
    boolean enabled(UUID owner) { return viewers.containsKey(owner); }

    void start(ServerPlayer player, NiloEntity n) {
        viewers.put(player.getUUID(), n.getUUID());
        player.displayClientMessage(CompanionReport.summary(n), true);
    }

    void tick(MinecraftServer server) {
        if (viewers.isEmpty() || server.getTickCount() % 20 != 0) return;
        viewers.entrySet().removeIf(entry -> {
            var player = server.getPlayerList().getPlayer(entry.getKey());
            if (player == null) return true;
            var n = NiloBonds.companionOf(player);
            if (n == null || !n.getUUID().equals(entry.getValue()) || !player.isAlive() || n.level() != player.level()) {
                player.sendSystemMessage(Component.literal("Monitor encerrado • companheiro indisponível."));
                return true;
            }
            player.displayClientMessage(CompanionReport.summary(n), true);
            return false;
        });
    }
}
