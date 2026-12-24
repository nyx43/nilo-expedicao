package br.com.joaovt.nilo.world;

import java.util.Iterator;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.FallingBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/** Um bloco por vez, com ferramenta do slot real e sem abrir túneis através de paredes. */
final class OreMining {

    enum Step { WORKING, MINED, NO_ORE, DENIED, TOOL_CHANGED, FULL, NO_DROPS }
    private final ServerPlayer player;
    private final ServerLevel level;
    private final NiloEntity nilo;
    private final SimpleContainer bag;
    private final OreKind ore;
    private final Iterator<BlockPos> search;
    private int walking;
    private final CompanionTask job;
    private BlockPos target;
    private BlockState state;
    private int slot, age, hits, needed;
    private ItemStack expected;
    private boolean protectedArea;

    OreMining(ServerPlayer player, NiloEntity nilo, SimpleContainer bag, OreKind ore, BlockPos center, CompanionTask job) {
        this.player = player;
        level = player.serverLevel();
        this.nilo = nilo;
        this.bag = bag;
        this.ore = ore;
        this.job = job;
        search = BlockPos.withinManhattan(center, OreKind.HORIZONTAL, OreKind.VERTICAL, OreKind.HORIZONTAL).iterator();
    }

    static int pickaxe(SimpleContainer bag, BlockState block) {
        int slot = -1;
        float speed = 0;
        for (int i = 0; i < bag.getContainerSize(); ++i) {
            var pick = bag.getItem(i);
            if (!pick.is(ItemTags.PICKAXES) || !pick.isCorrectToolForDrops(block)
                    || pick.has(net.minecraft.core.component.DataComponents.CUSTOM_NAME)) continue;
            if (pick.isDamageableItem() && pick.getDamageValue() + 1 >= pick.getMaxDamage()
                    && !pick.is(Items.WOODEN_PICKAXE) && !pick.is(Items.STONE_PICKAXE)) continue;
            float candidate = pick.getDestroySpeed(block);
            if (candidate > speed) {
                slot = i;
                speed = candidate;
            }
        }
        return slot;
    }

    void stop() {
        if (target != null && hits > 0) level.destroyBlockProgress(nilo.getId(), target, -1);
        nilo.getNavigation().stop();
        walking = 0;
        nilo.showAxe(ItemStack.EMPTY);
        target = null;
        hits = 0;
    }

    private boolean safe(BlockPos pos) {
        if (!level.isLoaded(pos) || !level.getWorldBorder().isWithinBounds(pos)
                || !ore.matches(level.getBlockState(pos))
                || level.getBlockState(pos.below()).isAir()
                || level.getBlockState(pos.above()).getBlock() instanceof FallingBlock) return false;
        for (var occupant : level.players()) if (pos.equals(occupant.blockPosition().below())) return false;
        boolean exposed = false;
        for (var direction : Direction.values()) {
            var neighbor = pos.relative(direction);
            if (!level.isLoaded(neighbor)) return false;
            var side = level.getBlockState(neighbor);
            if (side.hasBlockEntity() || !side.getFluidState().isEmpty()) return false;
            if (direction != Direction.DOWN && side.isAir()) exposed = true;
        }
        return exposed;
    }

    private boolean inReach() {
        return !target.equals(nilo.blockPosition().below()) && visible(nilo.getEyePosition(), 3.65);
    }

    private boolean visible(Vec3 eyes, double reach) {
        Vec3 point = Vec3.atCenterOf(target);
        if (eyes.distanceToSqr(point) > reach * reach) return false;
        var hit = level.clip(new ClipContext(eyes, point, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, nilo));
        return hit.getType() == HitResult.Type.BLOCK && hit.getBlockPos().equals(target);
    }

    private boolean approach() {
        if (++walking > 120) return false;
        if (walking > 1 && !nilo.getNavigation().isDone()) return true;
        if (walking > 1) return false;
        var stands = new java.util.HashSet<BlockPos>();
        for (var p : BlockPos.betweenClosed(target.offset(-2, -2, -2), target.offset(2, 1, 2))) {
            var below = p.below();
            if (below.equals(target) || !level.isLoaded(p) || !level.getWorldBorder().isWithinBounds(p)) continue;
            if (!CompanionArrival.safeFloor(level, below)) continue;
            if (!level.getBlockState(p).isAir() || !level.getBlockState(p.above()).isAir()) continue;
            if (visible(Vec3.atBottomCenterOf(p).add(0, nilo.getEyeHeight(), 0), 3.1)) stands.add(p.immutable());
        }
        var path = stands.isEmpty() ? null : nilo.getNavigation().createPath(stands, 0);
        return path != null && path.canReach() && nilo.getNavigation().moveTo(path, 1);
    }

    Step tick() {
        if (!TreeFelling.allowed(level, player)) return Step.DENIED;
        if (++age > 1800) return Step.NO_ORE;
        if (target == null) {
            for (int i = 0; i < 400 && search.hasNext(); ++i) {
                var pos = search.next();
                if (!safe(pos)) continue;
                if (!level.mayInteract(player, pos)) {
                    protectedArea = true;
                    continue;
                }
                target = pos.immutable();
                state = level.getBlockState(pos);
                slot = pickaxe(bag, state);
                if (slot < 0) return Step.TOOL_CHANGED;
                expected = bag.getItem(slot).copy();
                float hardness = state.getDestroySpeed(level, pos);
                if (hardness < 0) return Step.DENIED;
                needed = Math.max(6, (int) Math.ceil(hardness * 30 / expected.getDestroySpeed(state)));
                break;
            }
            if (target == null && !search.hasNext()) return protectedArea ? Step.DENIED : Step.NO_ORE;
            return Step.WORKING;
        }
        if (level.getBlockState(target) != state || !safe(target)) {
            stop();
            return Step.WORKING;
        }
        if (!ItemStack.matches(expected, bag.getItem(slot))) return Step.TOOL_CHANGED;
        if (!inReach()) {
            if (hits > 0 || !approach()) stop();
            return Step.WORKING;
        }
        nilo.getNavigation().stop();
        nilo.getLookControl().setLookAt(Vec3.atCenterOf(target));
        if (hits == 0) nilo.showAxe(expected.copy());
        if (hits % 8 == 0) nilo.swing(InteractionHand.MAIN_HAND, true);
        level.destroyBlockProgress(nilo.getId(), target, hits * 10 / needed);
        if (++hits < needed) return Step.WORKING;
        if (!nilo.breakHooks.allowed(level, player, target, state)) {
            protectedArea = true;
            stop();
            return Step.WORKING;
        }
        if (!nilo.workingOn(job) || !nilo.canControl(player) || !TreeFelling.allowed(level, player)
                || !level.mayInteract(player, target) || !safe(target) || !inReach()
                || !ItemStack.matches(expected, bag.getItem(slot)) || state != level.getBlockState(target)) return Step.DENIED;
        var tool = bag.getItem(slot);
        List<ItemStack> drops = Block.getDrops(state, level, target, null, nilo, tool);
        if (drops.isEmpty() || drops.stream().anyMatch(stack -> !stack.is(ore.drop()) || !BackpackCrafting.plain(stack)))
            return Step.NO_DROPS;
        var copy = new SimpleContainer(bag.getContainerSize());
        for (int i = 0; i < bag.getContainerSize(); i++) copy.setItem(i, bag.getItem(i).copy());
        for (var item : drops) if (!copy.addItem(item.copy()).isEmpty()) return Step.FULL;
        BlockPos mined = target;
        if (!level.destroyBlock(mined, false, nilo)) return Step.DENIED;
        for (var item : drops) {
            var rest = bag.addItem(item);
            if (!rest.isEmpty()) Block.popResource(level, mined, rest);
        }
        tool.hurtAndBreak(1, level, null, ignored -> nilo.playSound(SoundEvents.ITEM_BREAK, 1, 1));
        bag.setChanged();
        stop();
        nilo.breakHooks.broken(level, player, mined, state);
        return Step.MINED;
    }
}
