package br.com.joaovt.nilo.world;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.portal.DimensionTransition;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import br.com.joaovt.nilo.core.CompanionBrain.Order;

/** Busca um destino seguro para o primeiro encontro e para chamadas posteriores. */
final class CompanionArrival {
    private CompanionArrival() {}

    enum Result { ARRIVED, NO_ROOM, UNAVAILABLE }

    static Result call(ServerPlayer player, NiloEntity existing, EntityType<?> type) {
        ServerLevel level = player.serverLevel();
        Vec3 forward = Vec3.directionFromRotation(0, player.getYRot());
        Vec3 spot = findSpot(level, player, type, existing, forward);
        if (spot == null) return Result.NO_ROOM;

        NiloEntity companion;
        float yaw = (float) Math.toDegrees(Math.atan2(spot.x - player.getX(), player.getZ() - spot.z));
        if (existing == null) {
            companion = type.create(level) instanceof NiloEntity created ? created : null;
            if (companion == null) {
                return Result.UNAVAILABLE;
            }
            companion.moveTo(spot, yaw, 0);
            companion.bind(player);
            if (!level.addFreshEntity(companion)) {
                return Result.UNAVAILABLE;
            }
        } else if (existing.level() == level) {
            existing.stopRiding();
            existing.teleportTo(spot.x, spot.y, spot.z);
            companion = existing;
        } else {
            var transition = new DimensionTransition(level, spot, Vec3.ZERO, yaw, 0, DimensionTransition.DO_NOTHING);
            if (!(existing.changeDimension(transition) instanceof NiloEntity moved)) {
                return Result.UNAVAILABLE;
            }
            companion = moved;
        }

        companion.order(Order.FOLLOW);
        companion.setYRot(yaw);
        companion.setYBodyRot(yaw);
        companion.setYHeadRot(yaw);
        companion.setDeltaMovement(Vec3.ZERO);
        companion.resetFallDistance();
        companion.getLookControl().setLookAt(player, 90f, 90f);
        companion.updateBond(level);
        level.sendParticles(ParticleTypes.HAPPY_VILLAGER, spot.x, spot.y + 1.8, spot.z, 5, 0.3, 0.2, 0.3, 0);
        player.sendSystemMessage(Component.translatable(arrival(player, spot, forward, existing == null)));
        return Result.ARRIVED;
    }

    private static String arrival(Player player, Vec3 spot, Vec3 forward, boolean first) {
        Vec3 delta = spot.subtract(player.position());
        double ahead = delta.dot(forward);
        double left = delta.x * forward.z - delta.z * forward.x;
        if (ahead < -Math.abs(left)) return "nilo.behind";
        if (Math.abs(left) > 0.7 * ahead) return left > 0 ? "nilo.left" : "nilo.right";
        return first ? "nilo.hello" : "nilo.reunited";
    }

    // Considere também a inclinação do chão. No topo de um morro é preferível
    // aparecer um bloco abaixo, à vista, a aparecer às costas do jogador.
    private static Vec3 findSpot(ServerLevel level, Player player, EntityType<?> type,
                                 NiloEntity existing, Vec3 forward) {
        BlockPos center = player.blockPosition();
        Vec3 target = player.position().add(forward.scale(2));
        Vec3 best = null;
        double bestScore = Double.POSITIVE_INFINITY;
        for (var pos : BlockPos.betweenClosed(center.offset(-3, -1, -3), center.offset(3, 1, 3))) {
            Vec3 spot = Vec3.atBottomCenterOf(pos);
            double score = spot.distanceToSqr(target);
            if (score >= bestScore || spot.subtract(player.position()).horizontalDistanceSqr() < 0.8) continue;
            if (!level.isInWorldBounds(pos.above()) || !level.isLoaded(pos)) continue;

            if (!safeFloor(level, pos.below())) continue;
            if (!free(level.getBlockState(pos)) || !free(level.getBlockState(pos.above()))) continue;
            var box = type.getSpawnAABB(spot.x, spot.y, spot.z);
            if (!level.getWorldBorder().isWithinBounds(box) || !level.noCollision(box)
                    || box.intersects(player.getBoundingBox())) continue;
            if (!level.getEntities(existing, box, e -> e.isAlive() && e.isPickable() && !e.isSpectator()).isEmpty()) continue;
            var sight = new ClipContext(player.getEyePosition(), spot.add(0, 1.6, 0),
                    ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, player);
            if (level.clip(sight).getType() != HitResult.Type.MISS) continue;
            best = spot;
            bestScore = score;
        }
        return best;
    }

    static boolean safeFloor(ServerLevel level, BlockPos below) {
        var floor = level.getBlockState(below);
        return floor.isFaceSturdy(level, below, Direction.UP) && floor.getFluidState().isEmpty()
                && !floor.is(Blocks.MAGMA_BLOCK) && !floor.is(Blocks.CAMPFIRE) && !floor.is(Blocks.SOUL_CAMPFIRE)
                && !floor.is(Blocks.CACTUS) && !floor.is(Blocks.POWDER_SNOW);
    }

    private static boolean free(BlockState state) {
        return state.isAir() || state.is(Blocks.SHORT_GRASS) || state.is(Blocks.TALL_GRASS)
                || state.is(Blocks.FERN) || state.is(Blocks.LARGE_FERN);
    }
}
