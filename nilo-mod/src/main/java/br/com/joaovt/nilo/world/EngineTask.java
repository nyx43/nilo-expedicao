package br.com.joaovt.nilo.world;

import java.util.function.Function;

import br.com.joaovt.nilo.core.CompanionBrain.Order;
import net.minecraft.nbt.CompoundTag;
import com.player2.playerengine.PlayerEngineController;
import com.player2.playerengine.automaton.api.IBaritone;
import com.player2.playerengine.automaton.api.entity.LivingEntityInventory;
import com.player2.playerengine.player2api.Character;
import com.player2.playerengine.tasks.base.Task;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.GameMasterBlock;

/** Ponte entre o ciclo de vida do NiloEntity e o motor PlayerEngine (offline, sem nuvem). */
final class EngineTask implements CompanionTask {
    private ServerPlayer owner;
    private final NiloEntity nilo;
    private final SimpleContainer bag;
    private final LivingEntityInventory engineBag;
    private final Function<ServerPlayer, WorkNote> completion;
    private final PlayerEngineController controller;
    private final Task rootTask;
    private final EngineLights lights;
    private final EngineOre ore;
    private final EngineTorchRestock torchRestock;
    private ServerPlayer offlinePermissions;
    private ServerPlayer currentPermissions;
    private final AutonomousGather autonomous;
    private final boolean previousDiggingDown;
    private static final int ACTIVE_TICK_LIMIT = 72000;
    private boolean started;
    private boolean finished;
    private boolean suspended;
    private boolean stopping;
    private int lastSyncedRevision;
    private int age;

    EngineTask(ServerPlayer owner, NiloEntity nilo, SimpleContainer bag, Function<ServerPlayer, WorkNote> completion,
               Function<PlayerEngineController, Task> factory) {
        this(owner, nilo, bag, completion, factory, null, 0);
    }

    EngineTask(NiloEntity nilo, SimpleContainer bag, AutonomousGather mission, int activeTicks) {
        this(null, nilo, bag, ignored -> mission.reached(bag, nilo.getLivingInventory())
                        ? WorkNote.COMPLETE : WorkNote.INTERRUPTED,
                ignored -> mission.createTask(nilo), mission, activeTicks);
    }

    private EngineTask(ServerPlayer owner, NiloEntity nilo, SimpleContainer bag, Function<ServerPlayer, WorkNote> completion,
                       Function<PlayerEngineController, Task> factory, AutonomousGather autonomous, int activeTicks) {
        this.owner = owner;
        this.nilo = nilo;
        this.bag = bag;
        this.engineBag = nilo.getLivingInventory();
        this.completion = completion;
        this.autonomous = autonomous;
        this.age = Math.clamp(activeTicks, 0, ACTIVE_TICK_LIMIT);
        Character character = new Character("Nilo", "Nilo", "", "", "", new String[0]);
        this.controller = new PlayerEngineController(IBaritone.KEY.get(nilo), character, "nilo-local");
        this.controller.setManageChunks(false);
        var diggingDown = this.controller.getBaritoneSettings().allowDiggingDown;
        this.previousDiggingDown = diggingDown.get();
        if (autonomous()) diggingDown.set(false);
        this.controller.setOwner(owner);
        this.controller.setShouldDefendFromHostiles(nilo.defend);
        this.rootTask = factory.apply(this.controller);
        this.lights = new EngineLights(nilo);
        this.ore = new EngineOre(controller, nilo, rootTask instanceof EngineDig);
        this.torchRestock = new EngineTorchRestock(controller, nilo);
        controller.getExtraBaritoneSettings().setPickaxeEconomy(nilo.enginePickaxeEconomy);
        controller.getFoodChain().enableMissionSurvival();
        refreshPermissions(owner);
        var interaction = nilo.getInteractionManager();
        interaction.setBreakGuard(this::canEngineBreak);
        interaction.setPlaceGuard(this::canEnginePlace);
        interaction.setBreakPostHook(this::afterEngineBreak);
        controller.setFurnaceAccessGuard(this::canEngineFurnace);
        controller.setContainerAccessGuard(this::canEngineContainer);
        copyBagToEngine();
        nilo.showAxe(ItemStack.EMPTY);
    }

    private ServerPlayer refreshPermissions(ServerPlayer actor) {
        if (!(nilo.level() instanceof ServerLevel level)) {
            currentPermissions = null;
            return null;
        }
        ServerPlayer permissions = actor;
        if (permissions == null && autonomous()) {
            if (offlinePermissions == null || offlinePermissions.level() != level) {
                offlinePermissions = nilo.offlinePermissionContext(level);
            }
            offlinePermissions.setPos(nilo.getX(), nilo.getY(), nilo.getZ());
            permissions = offlinePermissions;
        }
        currentPermissions = permissions;
        return permissions;
    }

    private boolean canEngineBreak(BlockPos pos) {
        if (currentPermissions == null || !(nilo.level() instanceof ServerLevel level)) return false;
        if (!TreeFelling.allowed(level, currentPermissions)
                || !level.isLoaded(pos)
                || !level.getWorldBorder().isWithinBounds(pos)
                || !level.mayInteract(currentPermissions, pos)) return false;
        var state = level.getBlockState(pos);
        if (state.isAir() || state.hasBlockEntity() || state.getBlock() instanceof GameMasterBlock
                || state.getDestroySpeed(level, pos) < 0.0F) return false;
        for (var player : level.players()) {
            if (player.isAlive() && !player.isSpectator() && player.blockPosition().below().equals(pos)) {
                return false;
            }
        }
        return nilo.breakHooks.allowed(level, currentPermissions, pos, state);
    }

    private void afterEngineBreak(BlockPos pos, net.minecraft.world.level.block.state.BlockState state) {
        if (currentPermissions != null && nilo.level() instanceof ServerLevel level) {
            nilo.breakHooks.broken(level, currentPermissions, pos, state);
        }
    }

    private boolean canEnginePlace(BlockPos pos) {
        if (currentPermissions == null || !(nilo.level() instanceof ServerLevel level)) return false;
        return HomeBase.canPlace(level, currentPermissions, pos);
    }

    private boolean canEngineFurnace(BlockPos pos) {
        if (currentPermissions == null || !(nilo.level() instanceof ServerLevel level)) return false;
        return HomeBase.canAccessFurnace(level, currentPermissions, pos);
    }

    private boolean canEngineContainer(BlockPos pos) {
        if (currentPermissions == null) return false;
        return nilo.home.verified(currentPermissions, pos) != null;
    }

    @Override
    public String activity() {
        if (controller.getBaritone().getPathingBehavior().isPathing()) return "mining";
        return "planning";
    }

    @Override
    public int gathered() { return 0; }

    @Override
    public int goal() { return 0; }

    void setDefend(boolean enabled) {
        controller.setShouldDefendFromHostiles(enabled);
    }

    boolean suspended() {
        return suspended;
    }

    boolean autonomous() {
        return autonomous != null;
    }

    CompoundTag saveAutonomous() {
        return autonomous.save(age);
    }

    String statusSummary() {
        String state = suspended ? "suspenso" : (controller.getUserTaskChain().isActive() ? "ativo" : "inativo");
        String taskName = rootTask == null ? "nenhuma" : rootTask.getClass().getSimpleName();
        var activeChain = controller.getTaskRunner().getCurrentTaskChain();
        var activeTasks = activeChain == null ? java.util.List.<Task>of() : activeChain.getTasks();
        String current = activeTasks.isEmpty() ? "" : ", ação=" + activeTasks.getLast();
        return taskName + " (" + state + (autonomous() ? ", autônomo" : "")
                + ", pos=" + nilo.blockPosition().toShortString()
                + current
                + ", pathing=" + controller.getBaritone().getPathingBehavior().isPathing()
                + ", vida=" + (int) Math.ceil(nilo.getHealth())
                + "/" + (int) Math.ceil(nilo.getMaxHealth())
                + ", comida=" + nilo.getHungerManager().getFoodLevel() + ", nível XP=" + nilo.experienceLevel()
                + ", luzes=" + (nilo.engineLights ? "ligadas" : "desligadas")
                + ", minerio=" + (nilo.engineOre ? "ligado" : "desligado")
                + ", economia=" + (nilo.enginePickaxeEconomy ? "ligada" : "desligada") + ")";
    }

    void syncFromEngine() {
        copyEngineToBag();
    }

    @Override
    public void tick(ServerPlayer actor) {
        if (stopping) return;
        if (nilo.isLeashed() || nilo.isPassenger()) {
            nilo.order(Order.STAY);
            return;
        }
        if (actor != null && !nilo.canControl(actor)) actor = null;
        if (!autonomous() && actor == null) {
            if (!suspended) {
                if (nilo.isUsingItem()) nilo.stopUsingItem();
                controller.getBaritone().getPathingBehavior().forceCancel();
                controller.getBaritone().getInputOverrideHandler().clearAllKeys();
                nilo.setSpeed(0.0F);
                nilo.zza = 0;
                nilo.xxa = 0;
                nilo.setJumping(false);
                nilo.setSprinting(false);
                nilo.getNavigation().stop();
                suspended = true;
            }
            return;
        }
        if (suspended || actor != owner) {
            owner = actor;
            controller.setOwner(actor);
            suspended = false;
        }
        if (!started) {
            started = true;
            if (autonomous() && autonomous.reached(bag, engineBag)) {
                end(WorkNote.COMPLETE);
                return;
            }
            if (rootTask == null) {
                end(WorkNote.NO_RECIPE);
                return;
            }
            controller.runUserTask(rootTask, () -> this.finished = true);
        }
        if (++age > ACTIVE_TICK_LIMIT) {
            end(WorkNote.TIMEOUT);
            return;
        }
        if (nilo.backpackRevision() != lastSyncedRevision) {
            copyBagToEngine();
        }
        controller.setShouldDefendFromHostiles(nilo.defend);
        controller.getExtraBaritoneSettings().setPickaxeEconomy(nilo.enginePickaxeEconomy);
        nilo.showAxe(ItemStack.EMPTY);
        ServerPlayer permissions = refreshPermissions(actor);
        ore.owner(permissions);
        torchRestock.owner(permissions);
        controller.serverTick();
        var currentUserTask = controller.getUserTaskChain().getCurrentTask();
        boolean smelting = currentUserTask != null && currentUserTask.thisOrChildSatisfies(
                task -> task instanceof com.player2.playerengine.tasks.container.SmeltInFurnaceTask);
        lights.tick(permissions, engineBag, smelting);
        copyEngineToBag();
        if (!finished && controller.getFoodChain().missionFoodExhausted()
                && (nilo.getHungerManager().getFoodLevel() <= 6 || nilo.getHealth() <= 6)
                && nilo.onGround() && !nilo.isInLava() && !nilo.isInWaterOrBubble()) {
            end(WorkNote.NEED_FOOD);
        } else if (finished || !controller.getUserTaskChain().isActive()) {
            end(completion.apply(actor));
        }
    }

    private void end(WorkNote result) {
        if (!nilo.workingOn(this)) return;
        ServerPlayer target = owner;
        if (autonomous()) nilo.order(Order.STAY);
        else nilo.returnToOwner();
        nilo.orders.note = result;
        if (target != null && target.isAlive()) {
            target.sendSystemMessage(Component.translatable(result.key()));
        }
    }

    @Override
    public void stop() {
        if (stopping) return;
        stopping = true;
        try {
            controller.stop();
        } finally {
            var interaction = nilo.getInteractionManager();
            interaction.setBreakGuard(null);
            interaction.setPlaceGuard(null);
            interaction.setBreakPostHook(null);
            controller.setFurnaceAccessGuard(null);
            controller.setContainerAccessGuard(null);
            currentPermissions = null;
            if (autonomous()) controller.getBaritoneSettings().allowDiggingDown.set(previousDiggingDown);
            if (nilo.isUsingItem()) nilo.stopUsingItem();
            copyEngineToBag();
            nilo.showAxe(ItemStack.EMPTY);
        }
    }

    private void copyBagToEngine() {
        int size = Math.min(bag.getContainerSize(), engineBag.main.size());
        for (int i = 0; i < size; i++) {
            ItemStack stack = bag.getItem(i);
            engineBag.main.set(i, stack.isEmpty() ? ItemStack.EMPTY : stack.copy());
        }
        engineBag.setChanged();
        lastSyncedRevision = nilo.backpackRevision();
    }

    private void copyEngineToBag() {
        int size = Math.min(bag.getContainerSize(), engineBag.main.size());
        boolean changed = false;
        for (int i = 0; i < size; i++) {
            ItemStack src = engineBag.main.get(i);
            ItemStack dst = bag.getItem(i);
            if (!ItemStack.matches(src, dst)) {
                bag.setItem(i, src.isEmpty() ? ItemStack.EMPTY : src.copy());
                changed = true;
            }
        }
        if (changed) {
            bag.setChanged();
        }
        lastSyncedRevision = nilo.backpackRevision();
    }
}
