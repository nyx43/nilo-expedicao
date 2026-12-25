package br.com.joaovt.nilo.world;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Function;

import br.com.joaovt.nilo.core.CompanionBrain.Order;
import net.minecraft.nbt.CompoundTag;
import com.player2.playerengine.PlayerEngineController;
import com.player2.playerengine.automaton.api.IBaritone;
import com.player2.playerengine.automaton.api.entity.LivingEntityInventory;
import com.player2.playerengine.automaton.api.pathing.calc.IPath;
import com.player2.playerengine.automaton.api.utils.BetterBlockPos;
import com.player2.playerengine.player2api.Character;
import com.player2.playerengine.tasks.base.Task;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameRules;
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
    private final boolean previousBreakFromAbove;
    private static final int ACTIVE_TICK_LIMIT = 72000;
    private boolean started;
    private boolean finished;
    private boolean suspended;
    private boolean stopping;
    private int lastSyncedRevision;
    private int age;
    private String lastRecordedPhase = "";
    private String lastChain = "";
    private String lastChainName = "";
    private String lastAction = "";
    private String lastDecision = "";
    private BlockPos lastProgressPos;
    private int lastProgressAge;
    private int lastProgressItems = -1;
    private boolean reportedStall;
    private int nextSample;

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
        this.previousBreakFromAbove = this.controller.getBaritoneSettings().breakFromAbove.get();
        if (autonomous()) {
            diggingDown.set(false);
            this.controller.getBaritoneSettings().breakFromAbove.set(true);
        }
        this.controller.setOwner(owner);
        this.controller.setShouldDefendFromHostiles(nilo.defend);
        this.rootTask = factory.apply(this.controller);
        this.lights = new EngineLights(nilo);
        this.ore = new EngineOre(controller, nilo, rootTask instanceof EngineDig);
        this.torchRestock = new EngineTorchRestock(controller, nilo);
        controller.getExtraBaritoneSettings().setPickaxeEconomy(nilo.enginePickaxeEconomy);
        controller.getBehaviour().addProtectedItems(
                Items.COOKED_BEEF, Items.COOKED_PORKCHOP, Items.COOKED_MUTTON, Items.COOKED_CHICKEN,
                Items.COOKED_RABBIT, Items.COOKED_COD, Items.COOKED_SALMON, Items.BREAD, Items.BAKED_POTATO,
                Items.GOLDEN_CARROT, Items.GOLDEN_APPLE, Items.ENCHANTED_GOLDEN_APPLE, Items.APPLE,
                Items.CARROT, Items.SWEET_BERRIES, Items.BEEF, Items.PORKCHOP, Items.MUTTON, Items.CHICKEN,
                Items.RABBIT, Items.COD, Items.SALMON, Items.POTATO);
        controller.getFoodChain().enableMissionSurvival();
        if (nilo.level() instanceof ServerLevel level) {
            refreshPermissions(owner == null ? nilo.engineOwner(level) : owner);
        }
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
        currentPermissions = permissions != null && nilo.canControl(permissions) ? permissions : null;
        return currentPermissions;
    }

    private boolean canEngineBreak(BlockPos pos) {
        ServerPlayer actor = currentPermissions;
        if (actor == null || !(nilo.level() instanceof ServerLevel level) || !canModifyForDrops(level, actor, pos)) return false;
        var state = level.getBlockState(pos);
        if (state.isAir() || state.hasBlockEntity() || state.getBlock() instanceof GameMasterBlock
                || state.getDestroySpeed(level, pos) < 0.0F) return false;
        return canRemoveSupport(level, pos)
                && nilo.breakHooks.allowed(level, actor, pos, state)
                && actor == currentPermissions && canModifyForDrops(level, actor, pos)
                && level.getBlockState(pos) == state && canRemoveSupport(level, pos);
    }

    private boolean canModifyForDrops(ServerLevel level, ServerPlayer actor, BlockPos pos) {
        return canModify(level, actor, pos) && level.getGameRules().getBoolean(GameRules.RULE_DOBLOCKDROPS);
    }

    private boolean canModify(ServerLevel level, ServerPlayer actor, BlockPos pos) {
        return !stopping && level.getServer().isSameThread() && !level.isOutsideBuildHeight(pos)
                && nilo.canControl(actor) && HomeBase.canPlace(level, actor, pos);
    }

    private boolean canRemoveSupport(ServerLevel level, BlockPos pos) {
        if (autonomous() && pos.getY() == nilo.getBlockY() - 1) {
            var box = nilo.getBoundingBox();
            if (box.maxX > pos.getX() && box.minX < pos.getX() + 1
                    && box.maxZ > pos.getZ() && box.minZ < pos.getZ() + 1) return false;
        }
        for (var player : level.players()) {
            if (player.isAlive() && !player.isSpectator() && player.blockPosition().below().equals(pos)) return false;
        }
        return true;
    }

    private void afterEngineBreak(BlockPos pos, net.minecraft.world.level.block.state.BlockState state) {
        if (currentPermissions != null && nilo.level() instanceof ServerLevel level) {
            nilo.breakHooks.broken(level, currentPermissions, pos, state);
        }
    }

    private boolean canEnginePlace(BlockPos pos) {
        if (currentPermissions == null || !(nilo.level() instanceof ServerLevel level)) return false;
        return canModify(level, currentPermissions, pos);
    }

    private boolean canEngineFurnace(BlockPos pos) {
        if (currentPermissions == null || !(nilo.level() instanceof ServerLevel level)) return false;
        return HomeBase.canAccessFurnace(level, currentPermissions, pos);
    }

    private boolean canEngineContainer(BlockPos pos) {
        return !stopping && currentPermissions != null && nilo.canControl(currentPermissions)
                && nilo.level() instanceof ServerLevel level && HomeBase.canPlace(level, currentPermissions, pos)
                && nilo.home.verified(currentPermissions, pos) != null;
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
                + ", rota=" + routeSummary()
                + ", pathing=" + controller.getBaritone().getPathingBehavior().isPathing()
                + ", vida=" + (int) Math.ceil(nilo.getHealth())
                + "/" + (int) Math.ceil(nilo.getMaxHealth())
                + ", comida=" + nilo.getHungerManager().getFoodLevel()
                + ", armadura=" + nilo.getArmorValue()
                + ", nível XP=" + nilo.experienceLevel()
                + ", luzes=" + (nilo.engineLights ? "ligadas" : "desligadas")
                + ", minerio=" + (nilo.engineOre ? "ligado" : "desligado")
                + ", economia=" + (nilo.enginePickaxeEconomy ? "ligada" : "desligada") + ")";
    }

    String routeSummary() {
        var pathing = controller.getBaritone().getPathingBehavior();
        var pathOpt = pathing.getPath();
        if (pathOpt.isPresent()) {
            IPath path = pathOpt.get();
            BetterBlockPos dest = path.getDest();
            int nodes = path.length();
            double dist = Math.sqrt(nilo.blockPosition().distSqr(dest));
            return dest.getX() + ", " + dest.getY() + ", " + dest.getZ()
                    + " (" + (int) Math.round(dist) + "m, " + nodes + " nós)";
        }
        var goal = pathing.getGoal();
        if (goal != null) {
            return pathing.isPathing() ? "calculando rota" : "alvo " + goal;
        }
        return "sem rota";
    }

    List<BlockPos> routeNodes() {
        var current = controller.getBaritone().getPathingBehavior().getCurrent();
        if (current == null) return List.of();
        return visibleRoute(current.getPath().positions(), current.getPosition());
    }

    static List<BlockPos> visibleRoute(List<? extends BlockPos> positions, int index) {
        if (positions.isEmpty()) return List.of();
        int start = Math.clamp(index, 0, positions.size() - 1);
        return List.copyOf(positions.subList(start, Math.min(positions.size(), start + 28)));
    }

    BlockPos routeDestination() {
        return controller.getBaritone().getPathingBehavior().getPath().map(IPath::getDest).orElse(null);
    }

    List<String> nextSteps() {
        if (rootTask instanceof EnchantDiamondKit kit) {
            return kit.plannedNextSteps();
        }
        List<String> steps = new ArrayList<>();
        var activeChain = controller.getTaskRunner().getCurrentTaskChain();
        if (activeChain != null) {
            for (Task t : activeChain.getTasks()) {
                String label = summarizeTask(t);
                if (!label.isEmpty() && !steps.contains(label)) {
                    steps.add(label);
                }
            }
        }
        if (steps.isEmpty() && rootTask != null) {
            steps.add(rootTask.getClass().getSimpleName());
        }
        return steps;
    }

    private void recordPhaseIfChanged() {
        var activeChain = controller.getTaskRunner().getCurrentTaskChain();
        if (activeChain == null) return;
        String chainName = activeChain.getName();
        var tasks = activeChain.getTasks();
        String action = tasks.isEmpty() ? "-" : tasks.getLast().getClass().getSimpleName();
        String decision = rootTask instanceof EnchantDiamondKit kit ? kit.decision() : "-";
        String chain = controller.getTaskRunner().statusReport;
        boolean chainChanged = !chainName.equals(lastChainName);
        boolean stateChanged = !chain.equals(lastChain) || !action.equals(lastAction) || !decision.equals(lastDecision)
                || age >= nextSample;
        String threat = null;
        if (chainChanged && !lastChainName.isEmpty()) {
            threat = nearestThreat();
            String type;
            if ("User Tasks".equals(lastChainName) && !"User Tasks".equals(chainName)) {
                type = "interrupcao";
            } else if (!"User Tasks".equals(lastChainName) && "User Tasks".equals(chainName)) {
                type = "retomada_cadeia";
            } else {
                type = "troca";
            }
            var path = controller.getBaritone().getPathingBehavior().getPath();
            String route = path.isPresent() ? path.get().getDest().toShortString() : "-";
            nilo.trace.event(nilo, type,
                    "de=" + lastChainName + "/" + lastAction
                            + " para=" + chainName + "/" + action
                            + " " + chain
                            + " últimaDecisãoKit=" + decision
                            + " destino=" + route,
                    threat);
        }
        if (stateChanged) {
            if (threat == null) threat = nearestThreat();
            lastChain = chain;
            lastChainName = chainName;
            lastAction = action;
            lastDecision = decision;
            nextSample = age + 40;
            var path = controller.getBaritone().getPathingBehavior().getPath();
            String route = path.isPresent() ? path.get().getDest().toShortString() : "-";
            nilo.trace.event(nilo, "estado",
                    chain + " ação=" + action + " últimaDecisãoKit=" + decision + " destino=" + route,
                    threat);
        }
        if (rootTask instanceof EnchantDiamondKit kit && kit.controller != null && age % 20 == 0) {
            kit.observeProgress(age);
        }
        observeGenericProgress(chainName, action, decision, threat);
        String leaf = tasks.isEmpty() ? chainName : summarizeTask(tasks.getLast());
        String phase = describeMilestone(chainName, leaf);
        if (phase != null && !phase.equals(lastRecordedPhase)) {
            lastRecordedPhase = phase;
            nilo.recordHistory(phase);
        }
    }

    private void observeGenericProgress(String chainName, String action, String decision, String threat) {
        if (age % 20 != 0) return;
        BlockPos pos = nilo.blockPosition();
        int itemCount = 0;
        for (ItemStack stack : engineBag.main) {
            if (!stack.isEmpty()) itemCount += stack.getCount();
        }
        boolean moved = lastProgressPos == null || pos.distManhattan(lastProgressPos) >= 2;
        boolean changedItems = itemCount != lastProgressItems;
        if (moved || changedItems) {
            lastProgressPos = pos.immutable();
            lastProgressItems = itemCount;
            lastProgressAge = age;
            reportedStall = false;
        } else if (!reportedStall && age - lastProgressAge >= MissionTrace.WINDOW) {
            reportedStall = true;
            String actualThreat = threat != null ? threat : nearestThreat();
            nilo.trace.event(nilo, "sem_progresso",
                    "ticksSemAvanco=" + (age - lastProgressAge)
                            + " cadeia=" + chainName + " ação=" + action + " decisão=" + decision,
                    actualThreat);
            nilo.trace.dump(nilo, "sem progresso por " + MissionTrace.WINDOW + " ticks");
        }
    }

    private String nearestThreat() {
        var hostiles = controller.getEntityTracker().getHostiles();
        if (hostiles == null || hostiles.isEmpty()) return "-";
        net.minecraft.world.entity.LivingEntity best = null;
        double bestDist = Double.MAX_VALUE;
        for (var mob : hostiles) {
            if (mob == null || !mob.isAlive()) continue;
            double dist = mob.distanceToSqr(nilo);
            if (dist < bestDist) {
                bestDist = dist;
                best = mob;
            }
        }
        if (best == null) return "-";
        String key = net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE.getKey(best.getType()).toString();
        return key + "@" + (int) Math.round(Math.sqrt(bestDist)) + "m";
    }

    private static String summarizeTask(Task task) {
        if (task == null) return "";
        String raw = String.valueOf(task);
        int end = raw.indexOf('>');
        if (raw.startsWith("<") && end > 1) {
            raw = raw.substring(1, end);
        }
        return raw.length() > 48 ? raw.substring(0, 45) + "..." : raw;
    }

    private static String describeMilestone(String chainName, String leaf) {
        String lower = (chainName + " " + leaf).toLowerCase(java.util.Locale.ROOT);
        if (lower.contains("getoutofwater") || lower.contains("escape")) return "Fugindo de perigo (água/lava)";
        if (lower.contains("cooking food") || lower.contains("smelting food")) return "Cozinhando alimentos na fornalha";
        if (lower.contains("collectfood") || lower.contains("collecting and cooking")) return "Buscando e cozinhando comida";
        if (lower.contains("food chain")) return "Alimentando-se";
        if (lower.contains("smelt") || lower.contains("furnace")) return "Fundindo minérios na fornalha";
        if (lower.contains("craft") && lower.contains("diamond")) return "Fabricando equipamento de diamante";
        if (lower.contains("craft") && lower.contains("pickaxe")) return "Fabricando picareta";
        if (lower.contains("craft") && lower.contains("table")) return "Fabricando na bancada";
        if (lower.contains("diamond kit")) return "Encantando peças de diamante";
        if (lower.contains("forceequipshieldarmor")) return "Equipando armadura/escudo";
        if (lower.contains("mob defense") || lower.contains("kill")) return "Defendendo-se / combatendo mob";
        if (lower.contains("tochas")) return "Repondo tochas";
        if (lower.contains("minério no caminho")) return "Coletando minério exposto no caminho";
        if (lower.contains("mine and collect")) return "Minerando recursos";
        return null;
    }

    void syncFromEngine() {
        if (!stopping && nilo.workingOn(this) && nilo.isAlive()) copyEngineToBag();
    }

    @Override
    public void tick(ServerPlayer actor) {
        if (stopping) return;
        if (nilo.isLeashed() || nilo.isPassenger()) {
            nilo.order(Order.STAY);
            return;
        }
        boolean canWork = actor == null ? autonomous() : nilo.canControl(actor);
        if (!canWork) {
            currentPermissions = null;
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
                nilo.trace.event(nilo, "suspenso por perda de controle");
            }
            return;
        }
        if (suspended || actor != owner) {
            if (suspended) nilo.trace.event(nilo, "controle recuperado");
            owner = actor;
            controller.setOwner(actor);
            suspended = false;
        }
        if (!started) {
            started = true;
            nilo.trace.start(nilo, rootTask == null ? "sem receita" : rootTask.getClass().getSimpleName(), age);
            if (autonomous() && autonomous.reached(bag, engineBag)) {
                end(WorkNote.COMPLETE);
                return;
            }
            if (rootTask == null) {
                end(WorkNote.NO_RECIPE);
                return;
            }
            nilo.recordHistory("Iniciou: " + rootTask.getClass().getSimpleName());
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
        nilo.getInteractionManager().update();
        if (!nilo.workingOn(this)) return;
        ore.owner(permissions);
        torchRestock.owner(permissions);
        controller.serverTick();
        if (stopping || !nilo.workingOn(this) || !nilo.isAlive()) return;
        var currentUserTask = controller.getUserTaskChain().getCurrentTask();
        boolean smelting = currentUserTask != null && currentUserTask.thisOrChildSatisfies(
                task -> task instanceof com.player2.playerengine.tasks.container.SmeltInFurnaceTask);
        lights.tick(permissions, engineBag, smelting);
        if (stopping || !nilo.workingOn(this) || !nilo.isAlive()) return;
        recordPhaseIfChanged();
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
        nilo.trace.event(nilo, "resultado", "resultado=" + result.name()
                + " cadeia=" + (lastChainName.isEmpty() ? "-" : lastChainName)
                + " ação=" + (lastAction.isEmpty() ? "-" : lastAction), nearestThreat());
        if (result == WorkNote.NEED_FOOD || result == WorkNote.TIMEOUT || result == WorkNote.NO_RECIPE) {
            nilo.trace.dump(nilo, "resultado=" + result.name());
        }
        ServerPlayer target = owner;
        if (autonomous() && result == WorkNote.NEED_FOOD) {
            nilo.pauseForNeedFood(this);
        } else {
            if (autonomous()) nilo.order(Order.STAY);
            else nilo.returnToOwner();
            nilo.orders.note = result;
            nilo.recordHistory("Encerrado: " + result.name());
        }
        if (target != null && target.isAlive()) {
            target.sendSystemMessage(Component.translatable(result.key()));
        }
    }

    @Override
    public void stop() {
        if (stopping) return;
        stopping = true;
        if (started && nilo.isAlive()) nilo.trace.event(nilo, "motor encerrado");
        try {
            controller.stop();
        } finally {
            var interaction = nilo.getInteractionManager();
            interaction.setBreakGuard(pos -> false);
            interaction.setPlaceGuard(pos -> false);
            interaction.setBreakPostHook(null);
            controller.setFurnaceAccessGuard(null);
            controller.setContainerAccessGuard(null);
            currentPermissions = null;
            if (autonomous()) {
                controller.getBaritoneSettings().allowDiggingDown.set(previousDiggingDown);
                controller.getBaritoneSettings().breakFromAbove.set(previousBreakFromAbove);
            }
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
        // O menu pode ter transferido itens desde o último tick, inclusive antes de cancelar ou morrer.
        if (nilo.backpackRevision() != lastSyncedRevision) {
            copyBagToEngine();
            return;
        }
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
