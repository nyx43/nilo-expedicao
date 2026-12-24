package br.com.joaovt.nilo.world;

import java.util.ArrayList;
import java.util.List;

import br.com.joaovt.nilo.core.WoodOrder;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.RotatedPillarBlock;
import net.minecraft.world.level.block.state.BlockState;

/** Plano imutável dos blocos que serão consultados, protegidos e cortados. */
record ForestTree(BlockPos base, BlockState trunk, List<BlockPos> logs) {
    private static final int MIN_HEIGHT = 4;
    private static final int MAX_STRAIGHT_HEIGHT = 7;
    private static final int MAX_ACACIA_HEIGHT = 9;

    ForestTree {
        base = base.immutable();
        logs = List.copyOf(logs);
    }

    int size() { return logs.size(); }

    static ForestTree find(ServerLevel level, BlockPos base) {
        if (!level.isLoaded(base)) return null;
        BlockState trunk = level.getBlockState(base);
        Block leaves = leavesOf(trunk.getBlock());
        if (leaves == null || trunk.getValue(RotatedPillarBlock.AXIS) != Direction.Axis.Y) return null;
        if (!level.getBlockState(base.below()).is(BlockTags.DIRT)) return null;
        // A copa e os galhos podem alcançar o chunk vizinho. Consultar sem gerar terreno.
        for (int dx : new int[]{-6, 6}) for (int dz : new int[]{-6, 6}) {
            if (!level.isLoaded(base.offset(dx, 0, dz))) return null;
        }

        List<BlockPos> logs = new ArrayList<>();
        if (trunk.is(Blocks.ACACIA_LOG)) {
            if (!acacia(level, base, trunk, logs)) return null;
        } else {
            for (int y = 0; level.getBlockState(base.above(y)) == trunk; y++) {
                if (y >= MAX_STRAIGHT_HEIGHT) return null;
                logs.add(base.above(y).immutable());
            }
            if (logs.size() < MIN_HEIGHT || !naturalLeaf(level.getBlockState(logs.getLast().above()), leaves))
                return null;
        }
        if (logs.size() > WoodOrder.MAX_TREE_LOGS) return null;
        int crown = 0;
        int top = logs.getLast().getY();
        for (BlockPos center : logs) {
            if (!level.getWorldBorder().isWithinBounds(center)) return null;
            for (var neighbor : BlockPos.betweenClosed(center.offset(-1, 0, -1), center.offset(1, 0, 1))) {
                if (logs.contains(neighbor)) continue;
                if (!level.isLoaded(neighbor)) return null;
                BlockState state = level.getBlockState(neighbor);
                if (state.isAir()) continue;
                if (naturalLeaf(state, leaves)) {
                    if (center.getY() >= top - 1) crown++;
                } else if (!naturalNeighbor(state, center.getY() - base.getY())) return null;
            }
        }
        return crown >= 5 ? new ForestTree(base, trunk, logs) : null;
    }

    // A acácia pode bifurcar cedo e formar uma copa baixa, inclusive ao lado
    // do tronco principal. Só avançar para o nível de cima, sem seguir vigas.
    private static boolean acacia(ServerLevel level, BlockPos base, BlockState trunk, List<BlockPos> logs) {
        List<BlockPos> layer = List.of(base.immutable());
        boolean forked = false;
        for (int height = 1; height <= MAX_ACACIA_HEIGHT; height++) {
            logs.addAll(layer);
            if (logs.size() > WoodOrder.MAX_TREE_LOGS) return false;
            List<BlockPos> next = new ArrayList<>(2);
            for (var current : layer) {
                var above = current.above();
                for (var pos : BlockPos.betweenClosed(above.offset(-1, 0, -1), above.offset(1, 0, 1))) {
                    if (!level.isLoaded(pos)) return false;
                    var below = pos.below(2);
                    // Rejeitar raízes concorrentes e ninhos junto a um desvio.
                    var bottom = level.getBlockState(below);
                    if (bottom.is(BlockTags.LOGS) && !logs.contains(below)) return false;
                    var state = level.getBlockState(pos);
                    if (hive(bottom) || hive(state)) return false;
                    if (!state.is(BlockTags.LOGS)) continue;
                    if (state != trunk) return false;
                    if (!next.contains(pos)) next.add(pos.immutable());
                }
            }
            if (next.isEmpty()) {
                if (height < MIN_HEIGHT) return false;
            } else if (next.size() > 2) return false;
            if (next.size() > layer.size()) {
                if (forked) return false;
                forked = true;
            }
            for (var child : next) {
                if (layer.stream().noneMatch(parent -> reaches(parent, child))) return false;
            }
            for (var parent : layer) {
                if (next.stream().noneMatch(child -> reaches(parent, child))
                        && !naturalLeaf(level.getBlockState(parent.above()), Blocks.ACACIA_LEAVES)) return false;
            }
            if (next.isEmpty()) return true;
            layer = next;
        }
        return false;
    }

    private static boolean reaches(BlockPos parent, BlockPos child) {
        return parent.above().distManhattan(child) <= 1;
    }

    private static boolean hive(BlockState state) {
        return state.is(Blocks.BEE_NEST) || state.is(Blocks.BEEHIVE);
    }

    private static boolean naturalNeighbor(BlockState state, int y) {
        if (!state.getFluidState().isEmpty()) return false;
        if (state.getBlock() instanceof LeavesBlock) return !state.getValue(LeavesBlock.PERSISTENT);
        if (y == 0 && state.is(BlockTags.DIRT)) return true;
        return state.is(Blocks.SHORT_GRASS) || state.is(Blocks.TALL_GRASS)
                || state.is(Blocks.FERN) || state.is(Blocks.LARGE_FERN)
                || state.is(BlockTags.FLOWERS) || state.is(BlockTags.SAPLINGS)
                || state.is(Blocks.SNOW) || state.is(Blocks.VINE);
    }

    private static boolean naturalLeaf(BlockState state, Block leaves) {
        return state.is(leaves) && !state.getValue(LeavesBlock.PERSISTENT) && state.getFluidState().isEmpty();
    }

    private static Block leavesOf(Block log) {
        if (log == Blocks.ACACIA_LOG) return Blocks.ACACIA_LEAVES;
        if (log == Blocks.OAK_LOG) return Blocks.OAK_LEAVES;
        if (log == Blocks.BIRCH_LOG) return Blocks.BIRCH_LEAVES;
        if (log == Blocks.SPRUCE_LOG) return Blocks.SPRUCE_LEAVES;
        if (log == Blocks.JUNGLE_LOG) return Blocks.JUNGLE_LEAVES;
        return null;
    }
}
