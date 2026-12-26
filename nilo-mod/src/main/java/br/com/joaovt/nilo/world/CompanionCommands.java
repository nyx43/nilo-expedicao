package br.com.joaovt.nilo.world;

import static net.minecraft.commands.Commands.argument;
import static net.minecraft.commands.Commands.literal;

import br.com.joaovt.nilo.core.CompanionBrain.Order;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import java.util.function.ToIntBiFunction;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;

final class CompanionCommands {
    private CompanionCommands() {}

    private enum Movement { FOLLOW, STAY, RECALL }

    static void attach(LiteralArgumentBuilder<CommandSourceStack> root) {
        root.then(literal("agora").executes(c -> read(c.getSource().getPlayerOrException(), CompanionReport::details)));
        root.then(literal("equipamento").executes(c -> read(c.getSource().getPlayerOrException(), CompanionReport::equipment)));
        root.then(literal("mochila")
                .executes(c -> read(c.getSource().getPlayerOrException(), (p, n) -> CompanionReport.bag(p, n, 1)))
                .then(argument("pagina", IntegerArgumentType.integer(1, NiloEntity.BACKPACK_SIZE / 9))
                        .executes(c -> read(c.getSource().getPlayerOrException(),
                                (p, n) -> CompanionReport.bag(p, n, IntegerArgumentType.getInteger(c, "pagina"))))));
        root.then(literal("monitor")
                .executes(c -> monitor(c.getSource().getPlayerOrException(), null))
                .then(literal("ligar").executes(c -> monitor(c.getSource().getPlayerOrException(), true)))
                .then(literal("desligar").executes(c -> monitor(c.getSource().getPlayerOrException(), false))));
        root.then(literal("seguir").executes(c -> move(c.getSource().getPlayerOrException(), Movement.FOLLOW)));
        root.then(literal("esperar").executes(c -> move(c.getSource().getPlayerOrException(), Movement.STAY)));
        root.then(literal("chamar").executes(c -> move(c.getSource().getPlayerOrException(), Movement.RECALL)));
    }

    static int read(ServerPlayer player, ToIntBiFunction<ServerPlayer, NiloEntity> report) {
        var n = NiloBonds.companionOf(player);
        if (n == null || n.level() != player.level() || !player.isAlive()) {
            player.sendSystemMessage(Component.translatable("nilo.not_near"));
            return 0;
        }
        return report.applyAsInt(player, n);
    }

    private static int monitor(ServerPlayer p, Boolean enabled) {
        var monitor = NiloBonds.of(p.server).monitor;
        if (Boolean.TRUE.equals(enabled)) {
            return read(p, (owner, n) -> {
                monitor.start(owner, n);
                owner.sendSystemMessage(Component.literal("Monitor ligado • /nilo monitor desligar"));
                return 1;
            });
        }
        if (Boolean.FALSE.equals(enabled)) {
            monitor.stop(p.getUUID());
            p.displayClientMessage(Component.empty(), true);
        }
        p.sendSystemMessage(Component.literal(monitor.enabled(p.getUUID()) ? "Monitor ligado" : "Monitor desligado"));
        return 1;
    }

    private static int move(ServerPlayer player, Movement movement) {
        return read(player, (p, n) -> {
            if (!n.canControl(p)) {
                p.sendSystemMessage(Component.literal("Use a conta dona fora do modo espectador."));
                return 0;
            }
            if (n.collecting() || n.hasPausedAutonomous()) {
                p.sendSystemMessage(Component.literal("Missão em curso. Pause a madeira ou cancele a missão primeiro."));
                return 0;
            }
            if (movement == Movement.RECALL) {
                var arrival = CompanionArrival.call(p, n, n.getType());
                if (arrival == CompanionArrival.Result.ARRIVED) return 1;
                p.sendSystemMessage(Component.translatable(arrival == CompanionArrival.Result.NO_ROOM
                        ? "nilo.no_room" : "nilo.unavailable"));
                return 0;
            }
            var order = movement == Movement.FOLLOW ? Order.FOLLOW : Order.STAY;
            n.order(order);
            p.sendSystemMessage(Component.translatable(order == Order.FOLLOW ? "nilo.follow" : "nilo.stay"));
            return 1;
        });
    }
}
