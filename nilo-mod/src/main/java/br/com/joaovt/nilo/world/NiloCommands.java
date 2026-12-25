package br.com.joaovt.nilo.world;

import static net.minecraft.commands.Commands.argument;
import static net.minecraft.commands.Commands.literal;

import br.com.joaovt.nilo.core.CompanionBrain.Order;
import br.com.joaovt.nilo.core.OrderQuantity;
import br.com.joaovt.nilo.core.OrderQueue;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.arguments.ResourceLocationArgument;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;

/** Ordens privadas. O remetente nunca fornece o dono nem o alvo. */
public final class NiloCommands {
    private NiloCommands() {}

    public static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
        var root = literal("nilo")
                .requires(source -> source.getEntity() instanceof ServerPlayer || source.hasPermission(2))
                .executes(ctx -> help(ctx.getSource().getPlayerOrException()))
                .then(literal("painel").executes(ctx -> panel(ctx.getSource().getPlayerOrException())))
                .then(literal("base").executes(ctx -> base(ctx.getSource().getPlayerOrException(), false))
                        .then(literal("esquecer").executes(ctx -> base(ctx.getSource().getPlayerOrException(), true))))
                .then(literal("entrega")
                        .then(literal("base").executes(ctx -> destination(ctx, OrderBook.Destination.BASE)))
                        .then(literal("mochila").executes(ctx -> destination(ctx, OrderBook.Destination.BAG)))
                        .then(literal("jogador").executes(ctx -> destination(ctx, OrderBook.Destination.PLAYER))))
                .then(literal("explorar").then(argument("x", IntegerArgumentType.integer(-29999984, 29999984))
                        .then(argument("z", IntegerArgumentType.integer(-29999984, 29999984))
                                .executes(ctx -> Expedition.start(ctx.getSource().getPlayerOrException(),
                                        IntegerArgumentType.getInteger(ctx, "x"), IntegerArgumentType.getInteger(ctx, "z"), null)))))
                .then(literal("bioma").then(argument("nome", ResourceLocationArgument.id())
                        .executes(ctx -> Expedition.start(ctx.getSource().getPlayerOrException(), null, null,
                                ResourceLocationArgument.getId(ctx, "nome")))))
                .then(literal("status").executes(ctx -> status(ctx.getSource().getPlayerOrException())))
                .then(literal("cancelar").executes(ctx -> cancel(ctx.getSource().getPlayerOrException())))
                .then(literal("pausar").executes(ctx -> pause(ctx.getSource().getPlayerOrException())))
                .then(literal("continuar").executes(ctx -> start(ctx.getSource().getPlayerOrException(), 0)))
                .then(literal("madeira")
                        .executes(ctx -> start(ctx.getSource().getPlayerOrException(), 8))
                        .then(argument("quantidade", StringArgumentType.greedyString()).executes(NiloCommands::wood)))
                .then(literal("fila").executes(ctx -> panel(ctx.getSource().getPlayerOrException()))
                        .then(argument("posicao", IntegerArgumentType.integer(1, OrderQueue.LIMIT))
                            .then(literal("remover").executes(ctx -> change(ctx, "remove")))
                            .then(literal("subir").executes(ctx -> change(ctx, "up")))
                            .then(literal("descer").executes(ctx -> change(ctx, "down")))
                            .then(literal("pausar").executes(ctx -> change(ctx, "toggle")))
                            .then(literal("editar").then(argument("quantidade", StringArgumentType.greedyString())
                                    .executes(ctx -> change(ctx, "edit"))))));
        root.then(literal("defesa").then(literal("ligar").executes(ctx -> defend(ctx.getSource().getPlayerOrException(), true)))
                .then(literal("desligar").executes(ctx -> defend(ctx.getSource().getPlayerOrException(), false))));
        AiOrders.attach(root);
        EngineCommands.attach(root);
        ProjectCommands.attach(root);
        ResourceCommands.attach(root);
        dispatcher.register(root);
    }

    static int defend(ServerPlayer owner, boolean enabled) {
        var nilo = NiloBonds.companionOf(owner);
        if (nilo == null || !nilo.canControl(owner)) return fail(owner, "nilo.not_near");
        nilo.invalidateDecision();
        nilo.defend = enabled;
        nilo.setEngineDefend(enabled);
        if (!nilo.collecting()) nilo.getNavigation().stop();
        owner.sendSystemMessage(Component.translatable(enabled ? "nilo.guard_on" : "nilo.guard_off"));
        return 1;
    }

    private static int base(ServerPlayer player, boolean forget) {
        var nilo = NiloBonds.companionOf(player);
        if (nilo == null || !nilo.canControl(player)) return fail(player, "nilo.not_near");
        if (forget) {
            if (nilo.collecting() || nilo.woodOrder() != null) return fail(player, "nilo.busy");
            nilo.home.forget(player);
            player.sendSystemMessage(Component.translatable("nilo.depot_removed", 0));
            return 1;
        }
        if (nilo.home.primary() == null) return fail(player, "nilo.depot_tip");
        if (!nilo.home.active(player.serverLevel())) return fail(player, "nilo.depot_dimension");
        for (var pos : nilo.home.destinations(player)) {
            player.sendSystemMessage(Component.translatable(pos.equals(nilo.home.primary()) ? "nilo.primary" : "nilo.extra",
                    pos.toShortString()));
        }
        return 1;
    }

    private static int destination(CommandContext<CommandSourceStack> ctx, OrderBook.Destination destination)
            throws CommandSyntaxException {
        var player = ctx.getSource().getPlayerOrException();
        var nilo = NiloBonds.companionOf(player);
        if (nilo == null || !nilo.canControl(player)) return fail(player, "nilo.not_near");
        if (nilo.collecting() || nilo.woodOrder() != null) return fail(player, "nilo.busy");
        nilo.invalidateDecision();
        nilo.orders.destination = destination;
        player.sendSystemMessage(Component.translatable("nilo.destination." + destination.name().toLowerCase(java.util.Locale.ROOT)));
        return 1;
    }

    private static int panel(ServerPlayer player) {
        var nilo = NiloBonds.companionOf(player);
        return nilo != null && nilo.openControls(player) ? 1 : fail(player, "nilo.not_near");
    }

    private static int pause(ServerPlayer owner) {
        var nilo = NiloBonds.companionOf(owner);
        if (nilo == null || !nilo.canControl(owner)) return fail(owner, "nilo.not_near");
        if (!nilo.collecting() || nilo.woodOrder() == null) return fail(owner, "nilo.no_order");
        nilo.order(Order.STAY);
        owner.sendSystemMessage(Component.translatable("nilo.note.paused"));
        return 1;
    }

    private static int wood(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        ServerPlayer player = ctx.getSource().getPlayerOrException();
        int quantity;
        try {
            quantity = OrderQuantity.parse(StringArgumentType.getString(ctx, "quantidade"));
        } catch (IllegalArgumentException invalid) {
            return fail(player, "nilo.invalid_amount");
        }
        return start(player, quantity);
    }

    private static int change(CommandContext<CommandSourceStack> ctx, String action) throws CommandSyntaxException {
        var owner = ctx.getSource().getPlayerOrException();
        var nilo = NiloBonds.companionOf(owner);
        if (nilo == null || !nilo.canControl(owner)) return fail(owner, "nilo.not_near");
        var queue = nilo.orders.queue;
        int i = IntegerArgumentType.getInteger(ctx, "posicao") - 1;
        boolean changed;
        try {
            changed = switch (action) {
                case "remove" -> queue.remove(i);
                case "up" -> queue.move(i, i - 1);
                case "down" -> queue.move(i, i + 1);
                case "toggle" -> queue.toggle(i);
                case "edit" -> queue.replace(i, OrderQuantity.parse(StringArgumentType.getString(ctx, "quantidade")));
                default -> false;
            };
        } catch (IllegalArgumentException invalid) {
            return fail(owner, "nilo.invalid_amount");
        }
        return changed ? 1 : fail(owner, "nilo.no_order");
    }

    private static int help(ServerPlayer player) {
        player.sendSystemMessage(Component.translatable("nilo.help").withStyle(ChatFormatting.GOLD));
        player.sendSystemMessage(suggestion("painel").append("  ").append(suggestion("madeira 2p+9")).append("  ").append(suggestion("madeira 2 packs")));
        player.sendSystemMessage(suggestion("status").append("  ").append(suggestion("continuar"))
                .append("  ").append(suggestion("cancelar")));
        player.sendSystemMessage(suggestion("kit ferro completo").append("  ").append(suggestion("minerar ferro 12")));
        player.sendSystemMessage(suggestion("base").append("  ").append(suggestion("bioma minecraft:dark_forest")));
        player.sendSystemMessage(suggestion("defesa ligar").append("  ").append(suggestion("aldeia")));
        player.sendSystemMessage(suggestion("obra caminho").append("  ").append(suggestion("obra luzes")));
        player.sendSystemMessage(suggestion("obra horta").append("  ").append(suggestion("colher")));
        status(player);
        return 1;
    }

    private static net.minecraft.network.chat.MutableComponent suggestion(String command) {
        String input = "/nilo " + command;
        return Component.literal(input).withStyle(style -> style.withColor(ChatFormatting.AQUA)
                .withClickEvent(new ClickEvent(ClickEvent.Action.SUGGEST_COMMAND, input)));
    }

    private static int status(ServerPlayer player) {
        var nilo = NiloBonds.companionOf(player);
        if (nilo == null) {
            var last = NiloBonds.lastPosition(player);
            if (last == null) return fail(player, "nilo.not_near");
            player.sendSystemMessage(Component.translatable("nilo.last_position",
                    last.dimension().location().toString(), last.pos().toShortString()));
            return 1;
        }
        var state = Component.translatable("nilo." + nilo.activity());
        if (!nilo.lastLocation.isEmpty()) player.sendSystemMessage(Component.translatable("nilo.found", nilo.lastLocation));
        var pos = nilo.blockPosition();
        player.sendSystemMessage(Component.translatable("nilo.status", state,
                nilo.level().dimension().location().getPath(), pos.getX(), pos.getY(), pos.getZ()));
        if (nilo.woodOrder() != null) {
            var order = nilo.woodOrder();
            player.sendSystemMessage(Component.translatable("nilo.balance", order.gathered(), order.requested(),
                    order.remaining()));
        }
        return 1;
    }

    private static int start(ServerPlayer player, int amount) {
        var nilo = NiloBonds.companionOf(player);
        if (nilo == null || !nilo.canControl(player)) return fail(player, "nilo.not_near");
        var result = amount == 0 ? nilo.wood.resumeWood(player) : nilo.wood.requestWood(player, amount);
        return switch (result) {
            case STARTED, QUEUED, STOCK -> 1;
            default -> fail(player, result.key);
        };
    }

    private static int cancel(ServerPlayer player) {
        var nilo = NiloBonds.companionOf(player);
        if (nilo == null) return fail(player, "nilo.not_near");
        if (!nilo.canControl(player)) return fail(player, "nilo.denied");
        if (!nilo.collecting() && nilo.woodOrder() == null) {
            if (AiOrders.cancel(player)) return 1;
            if (nilo.preview == null) return fail(player, "nilo.no_order");
            nilo.preview = null;
            player.sendSystemMessage(Component.translatable("nilo.preview_cancel"));
            return 1;
        }
        nilo.cancelOrder(player);
        return 1;
    }

    private static int fail(ServerPlayer player, String key) {
        player.sendSystemMessage(Component.translatable(key).withStyle(ChatFormatting.YELLOW));
        return 0;
    }
}
