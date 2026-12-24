package br.com.joaovt.nilo.world;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;

import br.com.joaovt.nilo.fabric.DepotMarker;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.entity.AbstractFurnaceBlockEntity;
import net.minecraft.world.level.block.entity.RandomizableContainerBlockEntity;

/** Somente o lado do baú ou barril que o dono autorizou pessoalmente com o apito. */
final class HomeBase {
    static final int LIMIT = 4;
    private final List<BlockPos> depots = new ArrayList<>();
    private String dimension = "";

    boolean active(ServerLevel level) {
        return !depots.isEmpty() && dimension.equals(level.dimension().location().toString());
    }

    int size() { return depots.size(); }
    BlockPos primary() { return depots.isEmpty() ? null : depots.getFirst(); }

    static boolean supported(ServerLevel level, BlockPos pos) {
        if (!level.isLoaded(pos)) return false;
        var state = level.getBlockState(pos);
        return state.is(Blocks.CHEST) || state.is(Blocks.BARREL);
    }

    private static RandomizableContainerBlockEntity accessible(ServerPlayer player, BlockPos pos) {
        ServerLevel level = player.serverLevel();
        if (!supported(level, pos) || !level.getWorldBorder().isWithinBounds(pos)
                || !level.mayInteract(player, pos) || !player.mayBuild() || player.isSpectator() || !player.isAlive()
                || !(level.getBlockEntity(pos) instanceof RandomizableContainerBlockEntity target)
                || target.isRemoved() || target.getLootTable() != null || !target.canOpen(player)
                || level.getBlockState(pos).is(Blocks.CHEST) && ChestBlock.isChestBlockedAt(level, pos)) return null;
        return target;
    }

    void toggle(ServerPlayer player, BlockPos clicked) {
        ServerLevel level = player.serverLevel();
        var target = accessible(player, clicked);
        if (target == null || !player.canInteractWithBlock(clicked, 1.0)) {
            player.sendSystemMessage(Component.translatable("nilo.depot_locked"));
            return;
        }
        var marker = DepotMarker.owner(target);
        UUID owner = player.getUUID();
        if (marker != null && !marker.equals(owner)) {
            player.sendSystemMessage(Component.translatable("nilo.depot_locked"));
            return;
        }
        if (!depots.isEmpty() && !active(level)) {
            player.sendSystemMessage(Component.translatable("nilo.depot_dimension"));
            return;
        }
        if (marker != null && depots.remove(clicked)) {
            DepotMarker.mark(target, null);
            player.sendSystemMessage(Component.translatable("nilo.depot_removed", depots.size()));
            return;
        }
        depots.remove(clicked);
        if (depots.size() == LIMIT) {
            player.sendSystemMessage(Component.translatable("nilo.depot_limit"));
            return;
        }
        DepotMarker.mark(target, owner);
        dimension = level.dimension().location().toString();
        depots.addFirst(clicked.immutable());
        player.sendSystemMessage(Component.translatable("nilo.depot_added", clicked.toShortString(), depots.size()));
    }

    void forget(ServerPlayer owner) {
        if (active(owner.serverLevel())) {
            for (var pos : depots) {
                var target = accessible(owner, pos);
                if (target != null && owner.getUUID().equals(DepotMarker.owner(target))) DepotMarker.mark(target, null);
            }
        }
        depots.clear();
        dimension = "";
    }

    static boolean canPlace(ServerLevel level, ServerPlayer owner, BlockPos pos) {
        return owner != null && owner.isAlive() && !owner.isSpectator() && owner.mayBuild()
                && owner.level() == level
                && level.getGameRules().getBoolean(GameRules.RULE_MOBGRIEFING)
                && level.isLoaded(pos) && level.getWorldBorder().isWithinBounds(pos)
                && level.mayInteract(owner, pos);
    }

    static boolean canAccessFurnace(ServerLevel level, ServerPlayer owner, BlockPos pos) {
        return canPlace(level, owner, pos)
                && level.getBlockEntity(pos) instanceof AbstractFurnaceBlockEntity furnace
                && !furnace.isRemoved()
                && furnace.canOpen(owner);
    }

    Container verified(ServerPlayer owner, BlockPos pos) {
        if (owner == null || !active(owner.serverLevel()) || !depots.contains(pos)) return null;
        var target = accessible(owner, pos);
        return target != null && owner.getUUID().equals(DepotMarker.owner(target)) ? target : null;
    }

    List<BlockPos> destinations(ServerPlayer owner) {
        if (!active(owner.serverLevel())) return List.of();
        var choices = new ArrayList<>(depots);
        var first = primary();
        choices.sort(Comparator.<BlockPos>comparingInt(pos -> pos.equals(first) ? 0
                : LogTransfer.hasLogs(verified(owner, pos)) ? 1 : 2)
                .thenComparingDouble(pos -> pos.distSqr(first)));
        return choices;
    }

    void save(CompoundTag tag) {
        if (depots.isEmpty()) return;
        tag.putString("NiloBaseDimension", dimension);
        tag.putLongArray("NiloDepots", depots.stream().mapToLong(BlockPos::asLong).toArray());
    }

    void load(CompoundTag tag) {
        dimension = tag.getString("NiloBaseDimension");
        depots.clear();
        for (long value : tag.getLongArray("NiloDepots")) {
            var pos = BlockPos.of(value);
            if (!depots.contains(pos)) depots.add(pos);
            if (depots.size() == LIMIT) break;
        }
    }
}
