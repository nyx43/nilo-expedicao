package br.com.joaovt.nilo.world;

import static com.player2.playerengine.util.helpers.WorldHelper.supportsFeet;

import com.player2.playerengine.tasks.base.Task;
import java.util.UUID;
import java.util.function.Predicate;
import net.fabricmc.fabric.api.entity.FakePlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.block.FallingBlock;
import net.minecraft.world.level.block.GameMasterBlock;

final class EngineDig extends Task {
    private static final int MAX_VOLUME = 256;
    private final NiloEntity nilo;
    private final ServerLevel level;
    private final UUID ownerId;
    private final ServerPlayer offlineOwner;
    private final BlockPos min;
    private final BlockPos max;
    private final int timeout;
    private final boolean incidental;
    private Predicate<BlockPos> previousBreakGuard;
    private int ticks;
    private boolean done;
    private boolean running;
    private boolean started;

    EngineDig(NiloEntity nilo, ServerPlayer owner, BlockPos a, BlockPos b, boolean incidental) {
        this.nilo = nilo;
        this.level = (ServerLevel) nilo.level();
        this.ownerId = owner.getUUID();
        this.offlineOwner = owner instanceof FakePlayer ? owner : null;
        min = new BlockPos(Math.min(a.getX(), b.getX()), Math.min(a.getY(), b.getY()), Math.min(a.getZ(), b.getZ()));
        max = new BlockPos(Math.max(a.getX(), b.getX()), Math.max(a.getY(), b.getY()), Math.max(a.getZ(), b.getZ()));
        this.incidental = incidental;
        timeout = incidental ? 100 : 1200;
    }

    private ServerPlayer currentOwner() {
        if (level.getPlayerByUUID(ownerId) instanceof ServerPlayer live) return live;
        return offlineOwner;
    }

    WorkNote check() {
        ServerPlayer owner = currentOwner();
        if (owner == null) return WorkNote.DENIED;
        long volume = (max.getX() - (long) min.getX() + 1) * (max.getY() - (long) min.getY() + 1)
                * (max.getZ() - (long) min.getZ() + 1);
        if (volume > MAX_VOLUME || !min.closerThan(nilo.blockPosition(), 33)
                || !max.closerThan(nilo.blockPosition(), 33)) return WorkNote.REGION_LIMIT;
        if (!TreeFelling.allowed(level, owner)) return WorkNote.DENIED;
        for (var pos : BlockPos.betweenClosed(min, max)) {
            if (!level.isLoaded(pos) || level.isOutsideBuildHeight(pos)) return WorkNote.MISSING_LOAD;
            if (!level.getWorldBorder().isWithinBounds(pos)) return WorkNote.DENIED;
            if (fluidNearby(pos) || level.getBlockState(pos.above()).getBlock() instanceof FallingBlock
                    || supportsFeet(nilo, pos)
                    || supportsFeet(owner, pos)) return WorkNote.OBSTACLE;
        }
        return WorkNote.COMPLETE;
    }

    private boolean fluidNearby(BlockPos pos) {
        if (!level.getFluidState(pos).isEmpty()) return true;
        for (Direction face : Direction.values()) {
            BlockPos neighbor = pos.relative(face);
            if (!level.isOutsideBuildHeight(neighbor)
                    && (!level.isLoaded(neighbor) || !level.getFluidState(neighbor).isEmpty())) return true;
        }
        return false;
    }

    private boolean contains(BlockPos pos) {
        return pos.getX() >= min.getX() && pos.getX() <= max.getX()
                && pos.getY() >= min.getY() && pos.getY() <= max.getY()
                && pos.getZ() >= min.getZ() && pos.getZ() <= max.getZ();
    }

    private boolean canBreak(BlockPos pos) {
        ServerPlayer owner = currentOwner();
        if (owner == null || !contains(pos) || !level.isLoaded(pos) || !TreeFelling.allowed(level, owner)
                || !nilo.canControl(owner) || !level.mayInteract(owner, pos)
                || supportsFeet(nilo, pos) || supportsFeet(owner, pos)
                || fluidNearby(pos) || level.getBlockState(pos.above()).getBlock() instanceof FallingBlock) return false;
        var state = level.getBlockState(pos);
        return !state.isAir() && !state.hasBlockEntity() && !(state.getBlock() instanceof GameMasterBlock)
                && state.getDestroySpeed(level, pos) >= 0
                && (!incidental || nilo.getMainHandItem().isCorrectToolForDrops(state) || !state.requiresCorrectToolForDrops());
    }

    WorkNote result() {
        for (var pos : BlockPos.betweenClosed(min, max)) {
            if (!level.isLoaded(pos) || !level.isEmptyBlock(pos)) return WorkNote.PARTIAL_DIG;
        }
        return WorkNote.COMPLETE;
    }

    boolean didStart() { return started; }
    boolean isRunning() { return running; }
    BlockPos targetPos() { return min; }

    @Override protected void onStart() {
        if (ticks >= timeout || check() != WorkNote.COMPLETE || result() == WorkNote.COMPLETE) {
            done = true;
            return;
        }
        var behaviour = controller.getBehaviour();
        behaviour.push();
        behaviour.avoidBlockBreaking(pos -> !contains(pos));
        behaviour.avoidBlockPlacing(pos -> true);
        previousBreakGuard = nilo.getInteractionManager().getBreakGuard();
        Predicate<BlockPos> prev = previousBreakGuard;
        nilo.getInteractionManager().setBreakGuard(pos -> canBreak(pos) && prev.test(pos));
        running = true;
        started = true;
        controller.getBaritone().getBuilderProcess().clearArea(min, max);
    }

    @Override protected Task onTick() {
        var builder = controller.getBaritone().getBuilderProcess();
        if (!running || !builder.isActive() || ++ticks >= timeout || result() == WorkNote.COMPLETE) {
            done = true;
            release();
        }
        return null;
    }

    private void release() {
        if (!running) return;
        running = false;
        controller.getBaritone().getBuilderProcess().onLostControl();
        controller.getBaritone().getInputOverrideHandler().clearAllKeys();
        controller.getBaritone().getPathingBehavior().forceCancel();
        nilo.getInteractionManager().setBreakGuard(previousBreakGuard);
        previousBreakGuard = null;
        controller.getBehaviour().pop();
    }

    @Override protected void onStop(Task interruptTask) { release(); }
    @Override public boolean isFinished() { return done; }
    @Override protected boolean isEqual(Task other) { return this == other; }
    @Override protected String toDebugString() { return "Escavando " + min.toShortString() + " a " + max.toShortString(); }
}
