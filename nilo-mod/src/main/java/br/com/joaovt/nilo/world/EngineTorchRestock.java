package br.com.joaovt.nilo.world;

import com.player2.playerengine.PlayerEngineController;
import com.player2.playerengine.TaskCatalogue;
import com.player2.playerengine.chains.SingleTaskChain;
import com.player2.playerengine.tasks.base.Task;
import com.player2.playerengine.tasks.container.SmeltInFurnaceTask;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.item.Items;

/** Reposição limitada de um lote de 4 tochas quando abaixo de 20 e há insumos próximos. */
final class EngineTorchRestock extends SingleTaskChain {
    private static final int SEARCH_RADIUS = 16;
    private static final int MAX_RESTOCK_TICKS = 1600;
    private static final int MAX_RESTOCK_DIST = 20;
    private static final int RESTOCK_COOLDOWN = 200;
    private final NiloEntity nilo;
    private ServerPlayer owner;
    private int cooldown;
    private int attemptsLeft = 8;

    EngineTorchRestock(PlayerEngineController controller, NiloEntity nilo) {
        super(controller.getTaskRunner());
        this.nilo = nilo;
    }

    void owner(ServerPlayer owner) { this.owner = owner; }

    @Override public boolean isActive() { return true; }

    @Override
    public float getPriority() {
        var current = controller.getUserTaskChain().getCurrentTask();
        boolean smelting = current != null && current.thisOrChildSatisfies(t -> t instanceof SmeltInFurnaceTask);
        if (!nilo.engineLights || owner == null || !nilo.canControl(owner)
                || !controller.getUserTaskChain().isActive() || smelting
                || nilo.getHealth() <= 10 || nilo.getHungerManager().getFoodLevel() <= 12
                || nilo.isInWaterOrBubble() || nilo.isInLava() || nilo.isOnFire() || nilo.isInWall()
                || controller.getEntityTracker().getHostiles().stream().anyMatch(mob -> mob.distanceToSqr(nilo) < 64)) {
            if (mainTask != null) onTaskFinish(controller);
            return Float.NEGATIVE_INFINITY;
        }
        if (mainTask != null && !mainTask.isFinished() && !mainTask.stopped()) {
            return 50.5F;
        }
        if (mainTask != null) onTaskFinish(controller);

        int tick = nilo.tickCount;
        var bag = nilo.getLivingInventory();
        if (attemptsLeft == 0 || tick < cooldown || !nilo.onGround()
                || EngineLights.countTorches(bag) >= EngineLights.RESTOCK_THRESHOLD
                || !(nilo.level() instanceof ServerLevel level)
                || !TreeFelling.allowed(level, owner)
                || !controller.getBaritone().getPathingBehavior().isSafeToCancel()) {
            return Float.NEGATIVE_INFINITY;
        }
        cooldown = tick + RESTOCK_COOLDOWN;

        int initialCoal = EngineLights.countPlain(bag, Items.COAL);
        int initialCharcoal = EngineLights.countPlain(bag, Items.CHARCOAL);
        boolean hasSurplusFuel = initialCharcoal > 0 || initialCoal > EngineLights.SMELT_COAL_RESERVE;
        boolean hasSticks = EngineLights.countPlain(bag, Items.STICK) >= 1
                || EngineLights.countPlainPlanks(bag) >= 2
                || bag.main.stream().anyMatch(stack -> !stack.isEmpty() && stack.is(ItemTags.LOGS) && BackpackCrafting.plain(stack));
        if (!hasNearbyInputs(level, nilo.blockPosition(), !hasSurplusFuel, !hasSticks)) {
            return Float.NEGATIVE_INFINITY;
        }

        int coalReserve = Math.min(initialCoal, EngineLights.SMELT_COAL_RESERVE);
        int targetCoal = initialCoal > 0 ? initialCoal + 1 : 1;
        setTask(new TorchRestockTask(nilo, nilo.blockPosition().immutable(), coalReserve, targetCoal));
        attemptsLeft--;
        return 50.5F;
    }

    private static boolean hasNearbyInputs(ServerLevel level, BlockPos origin, boolean needFuel, boolean needSticks) {
        if (!needFuel && !needSticks) return true;
        boolean foundCoal = !needFuel;
        boolean foundLog = !needSticks;
        for (int dx = -SEARCH_RADIUS; dx <= SEARCH_RADIUS; dx += 1) {
            for (int dz = -SEARCH_RADIUS; dz <= SEARCH_RADIUS; dz += 1) {
                for (int dy = -6; dy <= 6; dy++) {
                    BlockPos pos = origin.offset(dx, dy, dz);
                    if (!level.isLoaded(pos)) continue;
                    var state = level.getBlockState(pos);
                    if (!foundCoal && state.is(BlockTags.COAL_ORES)) foundCoal = true;
                    if (!foundLog && state.is(BlockTags.LOGS)) foundLog = true;
                    if (foundCoal && foundLog) return true;
                }
            }
        }
        return false;
    }

    @Override
    protected void onTaskFinish(PlayerEngineController ignored) {
        setTask(null);
        cooldown = nilo.tickCount + RESTOCK_COOLDOWN;
    }

    @Override
    public String getName() { return "Reposição de tochas"; }

    private static final class TorchRestockTask extends Task {
        private final NiloEntity nilo;
        private final BlockPos origin;
        private final int coalReserve;
        private final int targetCoal;
        private int age;
        private boolean done;

        TorchRestockTask(NiloEntity nilo, BlockPos origin, int coalReserve, int targetCoal) {
            this.nilo = nilo;
            this.origin = origin;
            this.coalReserve = coalReserve;
            this.targetCoal = targetCoal;
        }

        @Override protected void onStart() {}

        @Override
        protected Task onTick() {
            if (done) return null;
            if (++age > MAX_RESTOCK_TICKS || nilo.blockPosition().distSqr(origin) > MAX_RESTOCK_DIST * MAX_RESTOCK_DIST) {
                done = true;
                return null;
            }
            if (!(nilo.level() instanceof ServerLevel level)) {
                done = true;
                return null;
            }
            var bag = nilo.getLivingInventory();
            if (EngineLights.countTorches(bag) >= EngineLights.RESTOCK_THRESHOLD) {
                done = true;
                return null;
            }
            if (EngineLights.craftBatchFromSurplus(level, bag, coalReserve, true)) {
                done = true;
                return null;
            }
            if (EngineLights.countPlain(bag, Items.STICK) < 1) {
                setDebugState("Coletando graveto para tochas");
                return TaskCatalogue.getItemTask(Items.STICK, 1);
            }
            if (EngineLights.countPlain(bag, Items.COAL) <= coalReserve) {
                setDebugState("Coletando carvão para lote de tochas");
                return TaskCatalogue.getItemTask(Items.COAL, Math.max(targetCoal, coalReserve + 1));
            }
            done = true;
            return null;
        }

        @Override protected void onStop(Task interruptTask) {}
        @Override public boolean isFinished() { return done; }
        @Override protected boolean isEqual(Task other) { return this == other; }
        @Override protected String toDebugString() { return "Torch restock batch (reserve=" + coalReserve + ")"; }
    }
}
