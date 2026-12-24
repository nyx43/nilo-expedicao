package br.com.joaovt.nilo.world;

import static net.minecraft.commands.Commands.literal;

import br.com.joaovt.nilo.core.VillagePlans.Model;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.ai.village.poi.PoiManager;
import net.minecraft.world.entity.ai.village.poi.PoiTypes;
import net.minecraft.world.level.block.Blocks;

/** O dono visualiza o local antes de autorizar qualquer consumo ou mudança no terreno. */
final class ProjectCommands {
    private ProjectCommands() {}

    static void attach(LiteralArgumentBuilder<CommandSourceStack> root) {
        root.then(literal("aldeia").executes(c -> village(c.getSource().getPlayerOrException())));
        root.then(literal("obra")
                .then(literal("caminho").executes(c -> start(c.getSource().getPlayerOrException(), Model.PATH, false)))
                .then(literal("luzes").executes(c -> start(c.getSource().getPlayerOrException(), Model.LIGHTS, false)))
                .then(literal("horta").executes(c -> start(c.getSource().getPlayerOrException(), Model.GARDEN, false)))
                .then(literal("confirmar").executes(c -> start(c.getSource().getPlayerOrException(), null, false))));
        root.then(literal("colher").executes(c -> start(c.getSource().getPlayerOrException(), null, true)));
    }

    private static int village(ServerPlayer player) {
        var nilo = NiloBonds.companionOf(player);
        if (nilo == null || !nilo.canControl(player)) return fail(player, "nilo.not_near");
        var level = player.serverLevel();
        var bell = level.getPoiManager().findClosest(type -> type.is(PoiTypes.MEETING),
                pos -> level.isLoaded(pos) && level.getWorldBorder().isWithinBounds(pos)
                        && level.getBlockState(pos).is(Blocks.BELL),
                nilo.blockPosition(), Math.min(96, nilo.settings.radius()), PoiManager.Occupancy.ANY);
        if (bell.isEmpty()) return fail(player, "nilo.no_bell");
        player.sendSystemMessage(Component.translatable("nilo.bell", bell.get().toShortString()));
        return 1;
    }

    private static int start(ServerPlayer player, Model model, boolean harvest) {
        var nilo = NiloBonds.companionOf(player);
        if (nilo == null || !nilo.canControl(player)) return fail(player, "nilo.not_near");
        if (nilo.collecting() || nilo.woodOrder() != null) return fail(player, "nilo.busy");
        if (model != null) {
            nilo.preview = Site.preview(player, model);
            return 1;
        }
        var site = harvest ? nilo.garden : nilo.preview;
        if (site == null || !site.valid(player))
            return fail(player, harvest ? "nilo.no_garden" : WorkNote.PREVIEW.key());
        if (!harvest) {
            var note = site.check(player, nilo.backpack());
            if (note != WorkNote.IDLE) return fail(player, note.key());
        }
        nilo.work(new ProjectTask(player, nilo, nilo.backpack(), site, harvest));
        player.sendSystemMessage(Component.translatable(harvest ? "nilo.harvesting" : "nilo.building"));
        return 1;
    }

    private static int fail(ServerPlayer player, String key) {
        player.sendSystemMessage(Component.translatable(key));
        return 0;
    }
}
