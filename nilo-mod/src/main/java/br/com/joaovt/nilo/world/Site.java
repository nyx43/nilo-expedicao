package br.com.joaovt.nilo.world;

import java.util.List;

import br.com.joaovt.nilo.core.VillagePlans;
import br.com.joaovt.nilo.core.VillagePlans.Model;
import br.com.joaovt.nilo.core.VillagePlans.Part;
import br.com.joaovt.nilo.core.VillagePlans.Step;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

/** A confirmação usa exatamente a dimensão, orientação e origem mostradas na prévia. */
record Site(ServerLevel level, BlockPos center, Model model, List<Step> steps, long expires) {
    static Site garden(ServerLevel level, BlockPos center) {
        return new Site(level, center, Model.GARDEN, VillagePlans.steps(Model.GARDEN, 0), Long.MAX_VALUE);
    }

    static Site preview(ServerPlayer player, Model model) {
        var level = player.serverLevel();
        var center = player.blockPosition().relative(player.getDirection(), 5);
        var plan = VillagePlans.steps(model, player.getDirection().get2DDataValue());
        var site = new Site(level, center, model, plan, level.getGameTime() + 1200);
        for (var step : plan) {
            var p = site.position(step);
            if (!level.isLoaded(p)) continue;
            level.sendParticles(player, level.getBlockState(p).isAir() ? ParticleTypes.HAPPY_VILLAGER : ParticleTypes.SMOKE,
                    false, p.getX() + 0.5, p.getY() + 0.25, p.getZ() + 0.5, 5, 0.1, 0.05, 0.1, 0);
        }
        player.sendSystemMessage(Component.translatable("nilo.preview", center.toShortString(),
                Component.translatable("nilo.model." + model.name().toLowerCase(java.util.Locale.ROOT))));
        return site;
    }

    BlockPos position(Step step) { return center.offset(step.x(), step.y(), step.z()); }

    static BlockState state(Part part) {
        return switch (part) {
            case OAK_SLAB -> Blocks.OAK_SLAB.defaultBlockState();
            case FENCE -> Blocks.OAK_FENCE.defaultBlockState();
            case TORCH -> Blocks.TORCH.defaultBlockState();
            case WHEAT_SEEDS -> Blocks.WHEAT.defaultBlockState();
        };
    }

    static Item item(Part part) {
        return part == Part.WHEAT_SEEDS ? Items.WHEAT_SEEDS : state(part).getBlock().asItem();
    }

    boolean valid(ServerPlayer player) {
        return player.serverLevel() == level && level.getGameTime() <= expires
                && center.distToCenterSqr(player.position()) <= 144 && TreeFelling.allowed(level, player);
    }

    WorkNote check(ServerPlayer player, SimpleContainer bag) {
        if (!valid(player)) return WorkNote.PREVIEW;
        if (model == Model.GARDEN && !level.getBlockState(center.below()).is(Blocks.WATER)) return WorkNote.FARMLAND;
        for (var step : steps) {
            var pos = position(step);
            if (!canPlace(player, pos)) return WorkNote.OBSTACLE;
            if (step.y() == 0 && !state(step.part()).canSurvive(level, pos)) return WorkNote.FARMLAND;
            if (step.y() == 0 && step.part() != Part.WHEAT_SEEDS && !level.getBlockState(pos.below())
                    .isFaceSturdy(level, pos.below(), net.minecraft.core.Direction.UP)) return WorkNote.OBSTACLE;
        }
        for (var part : Part.values()) {
            long required = steps.stream().filter(s -> s.part() == part).count();
            if (required > Smelting.count(bag, item(part))) return WorkNote.NEED_MATERIAL;
        }
        return WorkNote.IDLE;
    }

    boolean canPlace(ServerPlayer player, BlockPos pos) {
        return player.serverLevel() == level && level.isLoaded(pos) && level.getWorldBorder().isWithinBounds(pos)
                && !level.isOutsideBuildHeight(pos) && level.mayInteract(player, pos)
                && level.getBlockState(pos).isAir() && level.getBlockEntity(pos) == null
                && !level.getBlockState(pos.below()).hasBlockEntity();
    }
}
