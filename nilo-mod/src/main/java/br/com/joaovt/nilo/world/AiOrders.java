package br.com.joaovt.nilo.world;

import static net.minecraft.commands.Commands.literal;

import java.io.IOException;
import java.nio.file.Path;
import java.util.Locale;
import java.util.concurrent.TimeUnit;

import br.com.joaovt.nilo.core.AiBridge;
import br.com.joaovt.nilo.core.CompanionBrain;
import br.com.joaovt.nilo.core.CompanionBrain.Order;
import br.com.joaovt.nilo.core.CompanionBrain.Snapshot;
import br.com.joaovt.nilo.fabric.NiloMod;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.ItemTags;

/** O servidor mantém a autoridade. Só a troca com o socket roda fora do tick. */
final class AiOrders {
    private record Pending(ServerPlayer owner, Thread thread) {}
    private static Pending pending;

    static void attach(LiteralArgumentBuilder<CommandSourceStack> root) {
        var ai = literal("ia").executes(ctx -> message(ctx.getSource().getPlayerOrException(), "ai.help"));
        ai.then(literal("cancelar").executes(ctx -> {
            var player = ctx.getSource().getPlayerOrException();
            return cancel(player) ? 1 : message(player, "no_order");
        }));
        ai.then(literal("desligar").executes(ctx -> {
            var player = ctx.getSource().getPlayerOrException();
            return cancel(player) ? 1 : message(player, "no_order");
        }));
        root.then(literal("falar").then(net.minecraft.commands.Commands.argument("fala",
                com.mojang.brigadier.arguments.StringArgumentType.greedyString()).executes(ctx -> {
            var player = ctx.getSource().getPlayerOrException();
            var nilo = NiloBonds.companionOf(player);
            var text = com.mojang.brigadier.arguments.StringArgumentType.getString(ctx, "fala");
            if (nilo == null || !allowed(player) || !nilo.canControl(player) || !nilo.tell(text))
                return message(player, "ai.talk_error");
            player.sendSystemMessage(Component.translatable("nilo.ai.queued"));
            return 1;
        })));
        ai.then(literal("livre").executes(ctx -> {
            var player = ctx.getSource().getPlayerOrException();
            if (!allowed(player) || player.gameMode.getGameModeForPlayer() != net.minecraft.world.level.GameType.SURVIVAL)
                return message(player, "ai.disabled");
            var nilo = NiloBonds.companionOf(player);
            if (nilo == null || !nilo.canControl(player)) return message(player, "not_near");
            if (pending != null || !snapshot(player, nilo).available()) return message(player, "busy");
            nilo.work(new FreePlay(player, nilo));
            player.sendSystemMessage(Component.translatable("nilo.ai.free"));
            return 1;
        }));
        for (var goal : AiBridge.Goal.values()) {
            ai.then(literal(goal.name().toLowerCase(Locale.ROOT)).executes(ctx ->
                    start(ctx.getSource().getPlayerOrException(), goal)));
        }
        root.then(ai);
    }

    static boolean cancel(ServerPlayer player) {
        if (pending == null || pending.owner != player) {
            var nilo = NiloBonds.companionOf(player);
            if (nilo == null || !nilo.belongsTo(player) || !nilo.freePlaying()) return false;
            nilo.disconnectBrain();
            return true;
        }
        pending.thread.interrupt();
        pending = null;
        message(player, "ai.cancelled");
        return true;
    }

    static boolean allowed(ServerPlayer player) {
        return NiloMod.config().ai().allows(player.getUUID(), player.server.isSingleplayerOwner(player.getGameProfile()));
    }

    private static Snapshot snapshot(ServerPlayer player, NiloEntity nilo) {
        boolean available = nilo.canControl(player) && !nilo.collecting() && nilo.woodOrder() == null
                && !nilo.isPassenger() && !nilo.isLeashed() && !nilo.onReturn() && nilo.preview == null
                && nilo.orders.queue.size() == 0;
        return new Snapshot(player.getUUID(), nilo.getUUID(), player.level().dimension().location().toString(),
                nilo.decisionRevision(), available);
    }

    private static int start(ServerPlayer player, AiBridge.Goal goal) {
        if (!allowed(player)) return message(player, "ai.disabled");
        var nilo = NiloBonds.companionOf(player);
        if (nilo == null || !nilo.canControl(player)) return message(player, "not_near");
        var before = snapshot(player, nilo);
        if (pending != null || !before.available()) return message(player, "busy");
        var order = nilo.order();
        var request = new AiBridge.Request(NiloMod.config().ai().model(), goal, order == Order.FOLLOW,
                nilo.defend, nilo.backpack().hasAnyMatching(stack -> stack.is(ItemTags.PICKAXES)));
        var server = player.server;
        long start = System.nanoTime();
        var worker = Thread.ofVirtual().unstarted(() -> {
            var source = Thread.currentThread();
            String answer = query(request, start);
            server.execute(() -> {
                if (pending == null || pending.thread != source) return;
                pending = null;
                if (server.getPlayerList().getPlayer(player.getUUID()) != player || !allowed(player)) return;
                if (answer == null) {
                    message(player, "ai.unavailable");
                    return;
                }
                if (NiloBonds.companionOf(player) != nilo || nilo.order() != order) {
                    message(player, "ai.nada");
                    return;
                }
                var decision = CompanionBrain.decide(answer, before, snapshot(player, nilo),
                        TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - start));
                switch (decision) {
                    case SEGUIR -> {
                        nilo.order(Order.FOLLOW);
                        message(player, "follow");
                    }
                    case ESPERAR -> {
                        nilo.order(Order.STAY);
                        message(player, "stay");
                    }
                    case DEFESA -> NiloCommands.defend(player, true);
                    case KIT_MADEIRA -> {
                        if (!nilo.plan(player, ToolRecipe.Material.WOOD, ResourceTask.Product.BASIC, null, 1))
                            message(player, "busy");
                        else message(player, "ai.kit");
                    }
                    case NADA -> message(player, "ai.nada");
                }
            });
        });
        pending = new Pending(player, worker);
        worker.start();
        player.sendSystemMessage(Component.translatable("nilo.ai.wait", request.model()));
        return 1;
    }

    private static String query(AiBridge.Request request, long start) {
        try {
            return AiBridge.ask(Path.of("config", "nilo-ia.sock"), request, start);
        } catch (IOException | UnsupportedOperationException | IllegalArgumentException | InterruptedException failure) {
            return null;
        }
    }

    private static int message(ServerPlayer player, String key) {
        player.sendSystemMessage(Component.translatable("nilo." + key));
        return 0;
    }
}
