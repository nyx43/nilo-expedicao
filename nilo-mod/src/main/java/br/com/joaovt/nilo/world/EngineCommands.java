package br.com.joaovt.nilo.world;

import static net.minecraft.commands.Commands.argument;
import static net.minecraft.commands.Commands.literal;

import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.player2.playerengine.TaskCatalogue;
import com.player2.playerengine.tasks.container.StoreInContainerTask;
import com.player2.playerengine.tasks.movement.GetToBlockTask;
import com.player2.playerengine.tasks.speedrun.beatgame.BeatMinecraftTask;
import com.player2.playerengine.util.ItemTarget;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.arguments.ResourceLocationArgument;
import net.minecraft.commands.arguments.coordinates.BlockPosArgument;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;

/** Comandos diretos do motor PlayerEngine (offline, sem IA). */
final class EngineCommands {
    private static final Item[] IRON_KIT = {
            Items.IRON_HELMET, Items.IRON_CHESTPLATE, Items.IRON_LEGGINGS, Items.IRON_BOOTS,
            Items.IRON_PICKAXE, Items.IRON_AXE, Items.IRON_SWORD, Items.IRON_SHOVEL, Items.IRON_HOE
    };
    private static final Item[] DIAMOND_KIT = {
            Items.DIAMOND_HELMET, Items.DIAMOND_CHESTPLATE, Items.DIAMOND_LEGGINGS, Items.DIAMOND_BOOTS,
            Items.DIAMOND_PICKAXE, Items.DIAMOND_AXE, Items.DIAMOND_SWORD, Items.DIAMOND_SHOVEL, Items.DIAMOND_HOE
    };

    private EngineCommands() {}

    static void attach(LiteralArgumentBuilder<CommandSourceStack> root) {
        var motor = literal("motor")
                .then(literal("autonomo").then(literal("pegar")
                        .then(argument("item", ResourceLocationArgument.id())
                                .executes(ctx -> get(ctx.getSource().getPlayerOrException(),
                                        ResourceLocationArgument.getId(ctx, "item"), 1, true))
                                .then(argument("quantidade", IntegerArgumentType.integer(1, AutonomousGather.MAX_AMOUNT))
                                        .executes(ctx -> get(ctx.getSource().getPlayerOrException(),
                                                ResourceLocationArgument.getId(ctx, "item"),
                                                IntegerArgumentType.getInteger(ctx, "quantidade"), true))))))
                .then(literal("pegar")
                        .then(argument("item", ResourceLocationArgument.id())
                                .executes(ctx -> get(ctx.getSource().getPlayerOrException(),
                                        ResourceLocationArgument.getId(ctx, "item"), 1, false))
                                .then(argument("quantidade", IntegerArgumentType.integer(1, 640))
                                        .executes(ctx -> get(ctx.getSource().getPlayerOrException(),
                                                ResourceLocationArgument.getId(ctx, "item"),
                                                IntegerArgumentType.getInteger(ctx, "quantidade"), false)))))
                .then(literal("guardar")
                        .then(argument("item", ResourceLocationArgument.id())
                                .executes(ctx -> store(ctx.getSource().getPlayerOrException(),
                                        ResourceLocationArgument.getId(ctx, "item"), 1))
                                .then(argument("quantidade", IntegerArgumentType.integer(1, 640))
                                        .executes(ctx -> store(ctx.getSource().getPlayerOrException(),
                                                ResourceLocationArgument.getId(ctx, "item"),
                                                IntegerArgumentType.getInteger(ctx, "quantidade"))))))
                .then(literal("kit")
                        .then(literal("ferro").executes(ctx -> kit(ctx.getSource().getPlayerOrException(), IRON_KIT, "ferro")))
                        .then(literal("diamante").executes(ctx -> kit(ctx.getSource().getPlayerOrException(), DIAMOND_KIT, "diamante"))
                                .then(literal("encantar").executes(ctx -> enchantedKit(ctx.getSource().getPlayerOrException())))))
                .then(literal("zerar")
                        .executes(ctx -> beat(ctx.getSource().getPlayerOrException())))
                .then(literal("ir")
                        .then(argument("x", IntegerArgumentType.integer(-29999984, 29999984))
                                .then(argument("y", IntegerArgumentType.integer(-64, 320))
                                        .then(argument("z", IntegerArgumentType.integer(-29999984, 29999984))
                                                .executes(ctx -> goTo(ctx.getSource().getPlayerOrException(),
                                                        IntegerArgumentType.getInteger(ctx, "x"),
                                                        IntegerArgumentType.getInteger(ctx, "y"),
                                                        IntegerArgumentType.getInteger(ctx, "z")))))))
                .then(literal("escavar")
                        .then(argument("inicio", BlockPosArgument.blockPos())
                                .then(argument("fim", BlockPosArgument.blockPos())
                                        .executes(ctx -> dig(ctx.getSource().getPlayerOrException(),
                                                BlockPosArgument.getBlockPos(ctx, "inicio"),
                                                BlockPosArgument.getBlockPos(ctx, "fim"))))))
                .then(literal("status")
                        .executes(ctx -> status(ctx.getSource().getPlayerOrException())))
                .then(literal("diagnostico")
                        .executes(ctx -> diagnostic(ctx.getSource().getPlayerOrException()))
                        .then(literal("detalhado")
                                .executes(ctx -> diagnosticDetailed(ctx.getSource().getPlayerOrException(), null))
                                .then(literal("ligar").executes(ctx -> diagnosticDetailed(ctx.getSource().getPlayerOrException(), true)))
                                .then(literal("desligar").executes(ctx -> diagnosticDetailed(ctx.getSource().getPlayerOrException(), false)))))
                .then(literal("historico")
                        .executes(ctx -> history(ctx.getSource().getPlayerOrException())))
                .then(literal("rota")
                        .executes(ctx -> route(ctx.getSource().getPlayerOrException(), null))
                        .then(literal("ligar").executes(ctx -> route(ctx.getSource().getPlayerOrException(), true)))
                        .then(literal("desligar").executes(ctx -> route(ctx.getSource().getPlayerOrException(), false))))
                .then(literal("luzes")
                        .executes(ctx -> lights(ctx.getSource().getPlayerOrException(), null))
                        .then(literal("ligar").executes(ctx -> lights(ctx.getSource().getPlayerOrException(), true)))
                        .then(literal("desligar").executes(ctx -> lights(ctx.getSource().getPlayerOrException(), false))))
                .then(literal("tochas")
                        .executes(ctx -> lights(ctx.getSource().getPlayerOrException(), null))
                        .then(literal("ligar").executes(ctx -> lights(ctx.getSource().getPlayerOrException(), true)))
                        .then(literal("desligar").executes(ctx -> lights(ctx.getSource().getPlayerOrException(), false))))
                .then(literal("minerio")
                        .executes(ctx -> ore(ctx.getSource().getPlayerOrException(), null))
                        .then(literal("ligar").executes(ctx -> ore(ctx.getSource().getPlayerOrException(), true)))
                        .then(literal("desligar").executes(ctx -> ore(ctx.getSource().getPlayerOrException(), false))))
                .then(literal("economia")
                        .executes(ctx -> economy(ctx.getSource().getPlayerOrException(), null))
                        .then(literal("ligar").executes(ctx -> economy(ctx.getSource().getPlayerOrException(), true)))
                        .then(literal("desligar").executes(ctx -> economy(ctx.getSource().getPlayerOrException(), false))))
                .then(literal("picareta")
                        .executes(ctx -> economy(ctx.getSource().getPlayerOrException(), null))
                        .then(literal("ligar").executes(ctx -> economy(ctx.getSource().getPlayerOrException(), true)))
                        .then(literal("desligar").executes(ctx -> economy(ctx.getSource().getPlayerOrException(), false))));
        root.then(motor);
    }

    private static int get(ServerPlayer owner, ResourceLocation id, int amount, boolean autonomous) {
        var nilo = NiloBonds.companionOf(owner);
        if (nilo == null || !nilo.canControl(owner)) return fail(owner, "nilo.not_near");
        var opt = BuiltInRegistries.ITEM.getOptional(id);
        if (opt.isEmpty() || opt.get() == Items.AIR) return fail(owner, "nilo.engine.unknown_item");
        Item item = opt.get();
        var goal = new AutonomousGather(item, amount);
        boolean started = autonomous
                ? nilo.runAutonomous(owner, goal)
                : nilo.runEngine(owner, actor -> goal.reached(nilo.backpack(), nilo.getLivingInventory())
                        ? WorkNote.COMPLETE : WorkNote.INTERRUPTED,
                mod -> TaskCatalogue.getItemTask(new ItemTarget(item, amount)));
        if (!started) {
            return fail(owner, "nilo.busy");
        }
        owner.sendSystemMessage(Component.translatable("nilo.engine.started", amount + "x " + id));
        return 1;
    }

    private static int store(ServerPlayer owner, ResourceLocation id, int amount) {
        var nilo = NiloBonds.companionOf(owner);
        if (nilo == null || !nilo.canControl(owner)) return fail(owner, "nilo.not_near");
        BlockPos depot = nilo.home.primary();
        if (depot == null || nilo.home.verified(owner, depot) == null) return fail(owner, "nilo.engine.no_depot");
        var opt = BuiltInRegistries.ITEM.getOptional(id);
        if (opt.isEmpty() || opt.get() == Items.AIR) return fail(owner, "nilo.engine.unknown_item");
        Item item = opt.get();
        StoreInContainerTask[] taskRef = new StoreInContainerTask[1];
        if (!nilo.runEngine(owner, actor -> {
                    var task = taskRef[0];
                    if (actor == null || !HomeBase.supported(actor.serverLevel(), depot)) return WorkNote.DEPOT_MISSING;
                    if (task != null && task.isAccessDenied()) return WorkNote.DENIED;
                    var container = nilo.home.verified(actor, depot);
                    if (container == null) return WorkNote.DEPOT_MISSING;
                    if (task != null && task.isDestinationFull()) return WorkNote.DEPOT_FULL;
                    return container.countItem(item) >= amount ? WorkNote.DELIVERED : WorkNote.INTERRUPTED;
                },
                mod -> taskRef[0] = new StoreInContainerTask(depot, true, new ItemTarget(item, amount)))) {
            return fail(owner, "nilo.busy");
        }
        owner.sendSystemMessage(Component.translatable("nilo.engine.started", "guardar " + amount + "x " + id));
        return 1;
    }

    private static int enchantedKit(ServerPlayer owner) {
        var nilo = NiloBonds.companionOf(owner);
        if (nilo == null || !nilo.canControl(owner)) return fail(owner, "nilo.not_near");
        if (!nilo.runAutonomous(owner, AutonomousGather.enchantedKit(nilo))) return fail(owner, "nilo.busy");
        owner.sendSystemMessage(Component.translatable("nilo.engine.started", "kit diamante encantado"));
        return 1;
    }

    private static int kit(ServerPlayer owner, Item[] items, String material) {
        var nilo = NiloBonds.companionOf(owner);
        if (nilo == null || !nilo.canControl(owner)) return fail(owner, "nilo.not_near");
        var targets = java.util.Arrays.stream(items).map(item -> new ItemTarget(item, 1)).toArray(ItemTarget[]::new);
        if (!nilo.runEngine(owner, actor -> java.util.Arrays.stream(items).allMatch(item ->
                        new AutonomousGather(item, 1).reached(nilo.backpack(), nilo.getLivingInventory()))
                        ? WorkNote.KIT_READY : WorkNote.INTERRUPTED,
                mod -> TaskCatalogue.getSquashedItemTask(targets))) {
            return fail(owner, "nilo.busy");
        }
        owner.sendSystemMessage(Component.translatable("nilo.engine.started", "kit " + material + " completo"));
        return 1;
    }

    private static int beat(ServerPlayer owner) {
        var nilo = NiloBonds.companionOf(owner);
        if (nilo == null || !nilo.canControl(owner)) return fail(owner, "nilo.not_near");
        if (!nilo.runEngine(owner, WorkNote.COMPLETE, BeatMinecraftTask::new)) {
            return fail(owner, "nilo.busy");
        }
        owner.sendSystemMessage(Component.translatable("nilo.engine.started", "zerar"));
        return 1;
    }

    private static int goTo(ServerPlayer owner, int x, int y, int z) {
        var nilo = NiloBonds.companionOf(owner);
        if (nilo == null || !nilo.canControl(owner)) return fail(owner, "nilo.not_near");
        BlockPos pos = new BlockPos(x, y, z);
        if (!nilo.runEngine(owner, actor -> nilo.blockPosition().distManhattan(pos) <= 3
                ? WorkNote.COMPLETE : WorkNote.INTERRUPTED, mod -> new GetToBlockTask(pos))) {
            return fail(owner, "nilo.busy");
        }
        owner.sendSystemMessage(Component.translatable("nilo.engine.started", pos.toShortString()));
        return 1;
    }

    private static int dig(ServerPlayer owner, BlockPos start, BlockPos end) {
        var nilo = NiloBonds.companionOf(owner);
        if (nilo == null || !nilo.canControl(owner)) return fail(owner, "nilo.not_near");
        var task = new EngineDig(nilo, owner, start, end, false);
        WorkNote check = task.check();
        if (check != WorkNote.COMPLETE) return fail(owner, check.key());
        if (!nilo.runEngine(owner, actor -> task.result(), ignored -> task)) return fail(owner, "nilo.busy");
        owner.sendSystemMessage(Component.translatable("nilo.engine.started", "escavar " + start.toShortString()
                + " / " + end.toShortString()));
        return 1;
    }

    private static int lights(ServerPlayer owner, Boolean enabled) {
        var nilo = NiloBonds.companionOf(owner);
        if (nilo == null || !nilo.canControl(owner)) return fail(owner, "nilo.not_near");
        boolean next = enabled == null ? !nilo.engineLights : enabled;
        nilo.engineLights = next;
        owner.sendSystemMessage(Component.translatable(next ? "nilo.engine.lights_on" : "nilo.engine.lights_off"));
        return 1;
    }

    private static int ore(ServerPlayer owner, Boolean enabled) {
        var nilo = NiloBonds.companionOf(owner);
        if (nilo == null || !nilo.canControl(owner)) return fail(owner, "nilo.not_near");
        boolean next = enabled == null ? !nilo.engineOre : enabled;
        nilo.engineOre = next;
        owner.sendSystemMessage(Component.translatable(next ? "nilo.engine.ore_on" : "nilo.engine.ore_off"));
        return 1;
    }

    private static int economy(ServerPlayer owner, Boolean enabled) {
        var nilo = NiloBonds.companionOf(owner);
        if (nilo == null || !nilo.canControl(owner)) return fail(owner, "nilo.not_near");
        boolean next = enabled == null ? !nilo.enginePickaxeEconomy : enabled;
        nilo.enginePickaxeEconomy = next;
        owner.sendSystemMessage(Component.translatable(next ? "nilo.engine.economy_on" : "nilo.engine.economy_off"));
        return 1;
    }

    private static int diagnosticDetailed(ServerPlayer owner, Boolean enabled) {
        var nilo = NiloBonds.companionOf(owner);
        if (nilo == null || !nilo.isAlive() || !nilo.belongsTo(owner) || nilo.level() != owner.level() || !owner.isAlive()) {
            return fail(owner, "nilo.not_near");
        }
        long now = nilo.level().getGameTime();
        boolean next = enabled == null ? !nilo.trace.isDetailed(now) : enabled;
        if (next) {
            nilo.trace.enableDetailed(now);
            owner.sendSystemMessage(Component.literal("Diagnóstico detalhado ligado por "
                    + MissionTrace.DETAILED_DURATION_TICKS + " ticks."));
        } else {
            nilo.trace.disableDetailed();
            owner.sendSystemMessage(Component.literal("Diagnóstico detalhado desligado."));
        }
        return 1;
    }

    private static int diagnostic(ServerPlayer owner) {
        var nilo = NiloBonds.companionOf(owner);
        if (nilo == null || !nilo.isAlive()) {
            var death = MissionTrace.lastDeath(owner.getUUID());
            var bondedEntity = NiloBonds.lastEntityId(owner);
            if (death == null || !owner.isAlive()
                    || (bondedEntity != null && !bondedEntity.equals(death.entityUuid()))) {
                return fail(owner, "nilo.not_near");
            }
            owner.sendSystemMessage(Component.literal("Nilo pós-morte • causa=" + death.cause()
                    + " t=" + death.tick() + " • " + death.timing()));
            var events = death.events();
            for (var line : events.subList(Math.max(0, events.size() - 4), events.size())) {
                owner.sendSystemMessage(Component.literal(MissionTrace.truncate(line, 240)));
            }
            if (MissionTrace.dumpDeath(owner.getUUID(), owner.level().getGameTime(), death)) {
                owner.sendSystemMessage(Component.literal("Histórico pós-morte salvo no log do servidor."));
            }
            return 1;
        }
        if (!nilo.belongsTo(owner) || nilo.level() != owner.level() || !owner.isAlive()) {
            return fail(owner, "nilo.not_near");
        }
        if (nilo.engineStatus() != null) nilo.trace.event(nilo, "consulta", "consulta", "-");
        var events = nilo.trace.recent(nilo.level().getGameTime());
        owner.sendSystemMessage(Component.literal("Nilo • " + nilo.trace.timing()));
        if (events.isEmpty()) {
            owner.sendSystemMessage(Component.literal("Sem eventos recentes do motor."));
            return 1;
        }
        for (var line : events.subList(Math.max(0, events.size() - 4), events.size())) {
            owner.sendSystemMessage(Component.literal(MissionTrace.truncate(line, 240)));
        }
        if (nilo.trace.dump(nilo, "pedido")) {
            owner.sendSystemMessage(Component.literal("Histórico recente salvo no log do servidor."));
        }
        return 1;
    }

    private static int history(ServerPlayer owner) {
        var nilo = NiloBonds.companionOf(owner);
        if (nilo == null || !nilo.canControl(owner)) return fail(owner, "nilo.not_near");
        nilo.sendTelemetryChat(owner);
        return 1;
    }

    private static int route(ServerPlayer owner, Boolean enabled) {
        var nilo = NiloBonds.companionOf(owner);
        if (nilo == null || !nilo.canControl(owner)) return fail(owner, "nilo.not_near");
        boolean next = nilo.toggleRouteViewer(owner, enabled);
        owner.sendSystemMessage(Component.translatable(next ? "nilo.engine.route_on" : "nilo.engine.route_off"));
        return 1;
    }

    private static int status(ServerPlayer owner) {
        var nilo = NiloBonds.companionOf(owner);
        if (nilo == null || !nilo.canControl(owner)) return fail(owner, "nilo.not_near");
        String summary = nilo.engineStatus();
        owner.sendSystemMessage(Component.translatable(summary == null ? "nilo.engine.idle" : "nilo.engine.status",
                summary == null ? "" : summary));
        return 1;
    }

    private static int fail(ServerPlayer player, String key) {
        player.sendSystemMessage(Component.translatable(key).withStyle(ChatFormatting.YELLOW));
        return 0;
    }
}
