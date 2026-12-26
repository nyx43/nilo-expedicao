package br.com.joaovt.nilo.world;

import static com.player2.playerengine.util.helpers.WorldHelper.supportsFeet;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Function;

import br.com.joaovt.nilo.core.CompanionBrain.Order;

import com.player2.playerengine.PlayerEngineController;
import com.player2.playerengine.automaton.api.IBaritone;
import com.player2.playerengine.automaton.api.entity.LivingEntityInventory;
import com.player2.playerengine.automaton.api.pathing.calc.IPath;
import com.player2.playerengine.automaton.api.utils.BetterBlockPos;
import com.player2.playerengine.chains.FoodChain;
import com.player2.playerengine.chains.MLGBucketFallChain;
import com.player2.playerengine.chains.MobDefenseChain;
import com.player2.playerengine.tasks.movement.RunAwayFromHostilesTask;
import com.player2.playerengine.chains.WorldSurvivalChain;
import com.player2.playerengine.player2api.Character;
import com.player2.playerengine.tasks.ResourceTask;
import com.player2.playerengine.tasks.base.Task;
import com.player2.playerengine.tasks.base.TaskChain;
import com.player2.playerengine.tasks.construction.DestroyBlockTask;
import com.player2.playerengine.tasks.container.SmeltInFurnaceTask;
import com.player2.playerengine.tasks.resources.MineAndCollectTask;
import com.player2.playerengine.util.EngineDiagnosticListener;

import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.block.GameMasterBlock;
import net.minecraft.world.level.block.entity.AbstractFurnaceBlockEntity;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;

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
    private String sampledThreat = "-";
    private long sampledAt = -1;
    private final UsefulProgressTracker progressTracker = new UsefulProgressTracker();
    private int nextSample;
    private BlockPos lastBreakDenyPos;
    private String lastBreakDenyReason = "-";
    private BlockPos lastPlaceDenyPos;
    private String lastPlaceDenyReason = "-";
    private BlockPos activeMiningTarget;
    private String lastDefenseSignature = "";
    private String lastDefenseCandidateSignature = "";
    private String lastRouteState = "";
    private String lastRouteEvent = "-";
    private String lastEconomySignature = "";
    private String lastToolId = "";
    private int activeBreakAttemptId;
    private BlockPos activeBreakPos;
    private int repeatRejectCount;
    private BlockPos lastRejectedPos;
    private int repeatDenyCount;
    private BlockPos lastDeniedBuildOrBreakPos;
    private final ArrayDeque<String> recentTargetWindow = new ArrayDeque<>();
    private final EngineDiagnosticListener diagnosticListener = new DiagnosticBridge();
    private boolean lowHpMilestoneRecorded;
    private boolean firstThreatMilestoneRecorded;
    private String lastRecordedMilestoneTool = "";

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
        interaction.setDiagnosticListener(this.diagnosticListener);
        controller.setDiagnosticListener(this.diagnosticListener);
        controller.setFurnaceAccessGuard(this::canEngineFurnace);
        controller.setSmithingTableAccessGuard(this::canUseSmithingTable);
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
        return checkEngineBreak(pos) == null;
    }

    private String checkEngineBreak(BlockPos pos) {
        ServerPlayer actor = currentPermissions;
        if (actor == null || !(nilo.level() instanceof ServerLevel level)) {
            return recordBreakDeny(pos, "sem_permissao");
        }
        String modReason = checkModifyForDrops(level, actor, pos);
        if (modReason != null) {
            return recordBreakDeny(pos, modReason);
        }
        var state = level.getBlockState(pos);
        if (state.isAir()) return recordBreakDeny(pos, "ar");
        if (state.hasBlockEntity()) return recordBreakDeny(pos, "block_entity");
        if (state.getBlock() instanceof GameMasterBlock || state.getDestroySpeed(level, pos) < 0.0F) {
            return recordBreakDeny(pos, "indestrutivel");
        }
        // O planejador pode conservar uma rota de outra tarefa. A última guarda pertence ao servidor.
        if (controller.getTaskRunner().getCurrentTaskChain() instanceof MobDefenseChain defense
                && defense.getCurrentTask() instanceof RunAwayFromHostilesTask) {
            return recordBreakDeny(pos, "fuga_sem_escavacao");
        }
        String supportReason = checkRemoveSupport(level, pos);
        if (supportReason != null) return recordBreakDeny(pos, supportReason);
        if (!nilo.breakHooks.allowed(level, actor, pos, state)) return recordBreakDeny(pos, "break_hook");
        if (actor != currentPermissions) return recordBreakDeny(pos, "sem_permissao");
        String recheckMod = checkModifyForDrops(level, actor, pos);
        if (recheckMod != null) return recordBreakDeny(pos, recheckMod);
        if (level.getBlockState(pos) != state) return recordBreakDeny(pos, "estado_alterado");
        String recheckSupport = checkRemoveSupport(level, pos);
        if (recheckSupport != null) return recordBreakDeny(pos, recheckSupport);
        return null;
    }

    private String recordBreakDeny(BlockPos pos, String reason) {
        lastBreakDenyPos = pos.immutable();
        lastBreakDenyReason = reason;
        return reason;
    }

    private String checkModifyForDrops(ServerLevel level, ServerPlayer actor, BlockPos pos) {
        String modReason = checkModify(level, actor, pos);
        if (modReason != null) return modReason;
        return level.getGameRules().getBoolean(GameRules.RULE_DOBLOCKDROPS) ? null : "regra_drops";
    }

    private String checkModify(ServerLevel level, ServerPlayer actor, BlockPos pos) {
        if (stopping) return "parando";
        if (!level.getServer().isSameThread()) return "thread";
        if (level.isOutsideBuildHeight(pos)) return "altura";
        if (!nilo.canControl(actor)) return "controle";
        return HomeBase.canPlace(level, actor, pos) ? null : "protecao_base";
    }

    private String checkRemoveSupport(ServerLevel level, BlockPos pos) {
        if (autonomous() && supportsFeet(nilo, pos)) return "apoio_proprio";
        for (var player : level.players()) {
            if (player.isAlive() && !player.isSpectator() && supportsFeet(player, pos)) return "apoio_jogador";
        }
        return null;
    }

    private void afterEngineBreak(BlockPos pos, net.minecraft.world.level.block.state.BlockState state) {
        if (currentPermissions != null && nilo.level() instanceof ServerLevel level) {
            nilo.breakHooks.broken(level, currentPermissions, pos, state);
        }
    }

    private boolean canEnginePlace(BlockPos pos) {
        return checkEnginePlace(pos) == null;
    }

    private String checkEnginePlace(BlockPos pos) {
        if (currentPermissions == null || !(nilo.level() instanceof ServerLevel level)) {
            lastPlaceDenyPos = pos.immutable();
            lastPlaceDenyReason = "sem_permissao";
            return "sem_permissao";
        }
        String reason = checkModify(level, currentPermissions, pos);
        if (reason != null) {
            lastPlaceDenyPos = pos.immutable();
            lastPlaceDenyReason = reason;
        }
        return reason;
    }

    private boolean canUseSmithingTable(BlockPos pos, net.minecraft.world.phys.BlockHitResult hit) {
        var actor = currentPermissions;
        if (actor == null || !(nilo.level() instanceof ServerLevel level)
                || !validSmithingTable(level, actor, pos)) return false;
        var result = net.fabricmc.fabric.api.event.player.UseBlockCallback.EVENT.invoker()
                .interact(actor, level, net.minecraft.world.InteractionHand.MAIN_HAND, hit);
        return result == net.minecraft.world.InteractionResult.PASS && validSmithingTable(level, actor, pos);
    }

    private boolean validSmithingTable(ServerLevel level, ServerPlayer actor, BlockPos pos) {
        return currentPermissions == actor && nilo.level() == level && actor.level() == level
                && checkModify(level, actor, pos) == null && level.isLoaded(pos)
                && level.getBlockState(pos).is(net.minecraft.world.level.block.Blocks.SMITHING_TABLE);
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

    // A consulta reutiliza a última observação do motor, sem procurar inimigos ou recalcular a rota.
    record Observation(long tick, String action, String decision, String threat, boolean suspended) {}

    Observation observation() {
        return new Observation(sampledAt, lastAction, lastDecision, sampledThreat, suspended);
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
        String parent = tasks.size() >= 2 ? tasks.get(tasks.size() - 2).getClass().getSimpleName() : "-";
        BlockPos logicalTarget = findLogicalTarget(tasks);
        String logicalStr = logicalTarget == null ? "-" : "(" + logicalTarget.toShortString() + ")";
        var pathing = controller.getBaritone().getPathingBehavior();
        String routeState = pathing instanceof com.player2.playerengine.automaton.behavior.PathingBehavior pb
                ? pb.getDiagnosticRouteState() : (pathing.isPathing() ? "ativa" : "sem_solicitacao");
        String routeEvent = pathing instanceof com.player2.playerengine.automaton.behavior.PathingBehavior pb
                ? pb.consumeLastDiagnosticEvent() : "-";
        boolean routeStateChanged = !routeState.equals(lastRouteState);
        boolean meaningfulRouteEvent = !"-".equals(routeEvent)
                && !("CANCELED".equals(routeEvent) && !routeStateChanged && "sem_solicitacao".equals(routeState));
        if (routeStateChanged || meaningfulRouteEvent) {
            lastRouteState = routeState;
            lastRouteEvent = routeEvent;
            var dest = pathing.getPath().map(IPath::getDest).orElse(null);
            String destStr = dest == null ? "-" : "(" + dest.toShortString() + ")";
            String goalStr = pathing.getGoal() == null ? "-" : MissionTrace.truncate(pathing.getGoal().toString(), 96);
            nilo.trace.event(nilo, "rota",
                    "estado=" + routeState + " evento=" + routeEvent
                            + " destino=" + destStr + " meta=" + goalStr,
                    "-");
        }
        var interaction = nilo.getInteractionManager();
        BlockPos breakingPos = interaction.getActiveMiningPos();
        String breakingStr = breakingPos == null ? "-"
                : "(" + breakingPos.toShortString() + ")/" + Math.round(interaction.getMiningProgress(breakingPos) * 100.0F) + "%";
        String decision = rootTask instanceof EnchantDiamondKit kit ? kit.decision() : "-";
        String chain = controller.getTaskRunner().statusReport;
        boolean chainChanged = !chainName.equals(lastChainName);
        boolean detailed = nilo.trace.isDetailed(nilo.level().getGameTime());
        boolean stateChanged = !chain.equals(lastChain) || !action.equals(lastAction) || !decision.equals(lastDecision)
                || age >= nextSample || detailed;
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
            var path = pathing.getPath();
            String route = path.isPresent() ? "(" + path.get().getDest().toShortString() + ")" : "-";
            nilo.trace.event(nilo, type,
                    "de=" + lastChainName + "/" + lastAction
                            + " para=" + chainName + "/" + action
                            + " pai=" + parent
                            + " alvo=" + logicalStr
                            + " rota=" + routeState
                            + " " + chain
                            + " kit=" + decision
                            + " destino=" + route,
                    threat);
        }
        if (stateChanged) {
            if (threat == null) threat = nearestThreat();
            lastChain = chain;
            lastChainName = chainName;
            lastAction = action;
            lastDecision = decision;
            sampledThreat = threat;
            sampledAt = nilo.level().getGameTime();
            nextSample = age + 40;
            var path = pathing.getPath();
            String route = path.isPresent() ? "(" + path.get().getDest().toShortString() + ")" : "-";
            nilo.trace.event(nilo, "estado",
                    chain + " ação=" + action + " pai=" + parent
                            + " alvo=" + logicalStr
                            + " rota=" + routeState
                            + " quebra=" + breakingStr
                            + " kit=" + decision
                            + " destino=" + route,
                    threat);
        }
        recordToolChangeIfNeeded();
        if (!firstThreatMilestoneRecorded && threat != null && !"-".equals(threat)) {
            firstThreatMilestoneRecorded = true;
            nilo.trace.recordMilestone(nilo.level().getGameTime(), age, "ameaca", threat);
        }
        if (!lowHpMilestoneRecorded && nilo.getHealth() <= 10.0F) {
            lowHpMilestoneRecorded = true;
            nilo.trace.recordMilestone(nilo.level().getGameTime(), age, "vida_baixa",
                    String.format(Locale.ROOT, "vida=%.1f ameaça=%s", nilo.getHealth(), threat == null ? "-" : threat));
        }
        if (rootTask instanceof EnchantDiamondKit kit && kit.controller != null && age % 20 == 0) {
            kit.observeProgress(age);
        }
        observeGenericProgress(activeChain, action, decision, threat, routeState, logicalTarget);
        String leaf = tasks.isEmpty() ? chainName : summarizeTask(tasks.getLast());
        String phase = describeMilestone(chainName, leaf);
        if (phase != null && !phase.equals(lastRecordedPhase)) {
            lastRecordedPhase = phase;
            nilo.recordHistory(phase);
        }
    }

    private void recordToolChangeIfNeeded() {
        var hand = nilo.getMainHandItem();
        String toolId = hand.isEmpty() ? "minecraft:air" : BuiltInRegistries.ITEM.getKey(hand.getItem()).toString();
        if (toolId.equals(lastToolId)) return;
        lastToolId = toolId;
        if (hand.getItem() instanceof net.minecraft.world.item.TieredItem) {
            String toolsShort = MissionTrace.toolsSummary(nilo);
            nilo.trace.event(nilo, "ferramenta",
                    "acao=troca_mao mao=" + toolId + " desgaste=" + hand.getDamageValue() + " " + toolsShort,
                    "-");
            if (!toolId.equals(lastRecordedMilestoneTool) && toolId.contains("pickaxe")) {
                lastRecordedMilestoneTool = toolId;
                nilo.trace.recordMilestone(nilo.level().getGameTime(), age, "ferramenta", "mao=" + toolId);
            }
        }
    }

    private BlockPos findLogicalTarget(List<Task> tasks) {
        for (int i = tasks.size() - 1; i >= 0; i--) {
            Task t = tasks.get(i);
            if (t instanceof DestroyBlockTask destroy) return destroy.getPos();
            if (t instanceof MineAndCollectTask.MineOrCollectTask mine && mine.miningPos() != null) return mine.miningPos();
        }
        return activeMiningTarget;
    }

    private void observeGenericProgress(TaskChain activeChain, String action, String decision, String threat,
                                        String routeState, BlockPos logicalTarget) {
        if (age % 20 != 0) return;
        BlockPos pos = nilo.blockPosition();
        String chainName = activeChain.getName();
        boolean smeltingActive = isFurnaceActivelySmelting();
        var interaction = nilo.getInteractionManager();
        BlockPos breakingPos = interaction.getActiveMiningPos();
        int breakingPct = breakingPos == null ? 0 : Math.round(interaction.getMiningProgress(breakingPos) * 100.0F);
        var obs = progressTracker.observe(new UsefulProgressTracker.Sample(
                age, pos, mandatoryInterruption(activeChain), logicalTarget,
                smeltingActive, breakingPos, breakingPct, targetStock(activeChain.getTasks(), engineBag.main)));

        if (obs.status() == UsefulProgressTracker.Status.RECOVERED) {
            nilo.trace.event(nilo, "progresso_recuperado",
                    "aposTicks=" + obs.stalledTicks() + " cadeia=" + chainName + " ação=" + action
                            + " motivo=" + obs.reason() + " indicador=progresso_util",
                    threat == null ? "-" : threat);
            return;
        }
        if (obs.status() == UsefulProgressTracker.Status.STALLED) {
            String actualThreat = threat != null ? threat : nearestThreat();
            String category = classifyStall(action, decision, routeState);
            String criterion = describeStallCriterion(category, routeState, logicalTarget);
            nilo.trace.event(nilo, "sem_progresso",
                    "categoria=" + category + " criterio=" + criterion
                            + " indicador=progresso_util"
                            + " ticksSemAvanco=" + obs.stalledTicks()
                            + " cadeia=" + chainName + " ação=" + action
                            + " alvo=" + (logicalTarget == null ? "-" : "(" + logicalTarget.toShortString() + ")")
                            + " rota=" + routeState + " decisão=" + decision,
                    actualThreat);
            nilo.trace.dump(nilo, "sem progresso por " + UsefulProgressTracker.STALL_WINDOW_TICKS + " ticks (" + category + ")");
        }
    }

    static boolean mandatoryInterruption(TaskChain chain) {
        return chain instanceof MobDefenseChain || chain instanceof FoodChain
                || chain instanceof MLGBucketFallChain || chain instanceof WorldSurvivalChain;
    }

    // Amostra por tipo, incluindo zero quando o produto ainda não está na mochila.
    static Map<Integer, Integer> targetStock(List<Task> tasks, List<ItemStack> inventory) {
        Map<Integer, Integer> counts = null;
        for (Task task : tasks) {
            if (!(task instanceof ResourceTask resource)) continue;
            if (counts == null) counts = new HashMap<>();
            for (var target : resource.getItemTargets()) {
                if (target == null) continue;
                for (var item : target.getMatches()) {
                    if (item != null) counts.put(BuiltInRegistries.ITEM.getId(item), 0);
                }
            }
        }
        if (counts == null || counts.isEmpty()) return Map.of();
        for (ItemStack stack : inventory) {
            if (stack.isEmpty()) continue;
            int id = BuiltInRegistries.ITEM.getId(stack.getItem());
            Integer count = counts.get(id);
            if (count != null) counts.put(id, count + stack.getCount());
        }
        return counts;
    }

    private String classifyStall(String action, String decision, String routeState) {
        if (isFurnaceActivelySmelting()) return "espera_legitima";
        if (repeatDenyCount >= 2) return "bloqueio_confirmado";
        if (repeatRejectCount >= 2 || hasOscillationABA()) return "repeticao_sem_ganho";
        if ("calculando".equals(routeState) || "espera".equals(routeState) || "falha".equals(routeState)) return "rota_pendente";
        if (decision.startsWith("repor ") || decision.startsWith("obter ") || decision.startsWith("fabricar ")) {
            return "trabalho_prerequisito";
        }
        return "sem_progresso_generico";
    }

    private String describeStallCriterion(String category, String routeState, BlockPos target) {
        return switch (category) {
            case "espera_legitima" -> "fornalha_ativa";
            case "bloqueio_confirmado" -> "recusas_repetidas=" + repeatDenyCount;
            case "repeticao_sem_ganho" -> hasOscillationABA() ? "oscilacao_ABA" : "rejeicoes=" + repeatRejectCount;
            case "rota_pendente" -> "rota_" + routeState;
            case "trabalho_prerequisito" -> "pre_requisito";
            default -> "pos_e_itens_fixos_1200t";
        };
    }

    private boolean isFurnaceActivelySmelting() {
        var current = controller.getUserTaskChain().getCurrentTask();
        if (current == null || !(nilo.level() instanceof ServerLevel level)) return false;
        BlockPos[] furnaceRef = {null};
        current.thisOrChildSatisfies(t -> {
            if (t instanceof SmeltInFurnaceTask smelt && smelt.getFurnacePos() != null) {
                furnaceRef[0] = smelt.getFurnacePos();
                return true;
            }
            return false;
        });
        BlockPos fpos = furnaceRef[0];
        if (fpos == null || !level.isLoaded(fpos)) return false;
        var state = level.getBlockState(fpos);
        if (state.hasProperty(BlockStateProperties.LIT) && state.getValue(BlockStateProperties.LIT)) return true;
        if (level.getBlockEntity(fpos) instanceof AbstractFurnaceBlockEntity furnace) {
            return !furnace.getItem(0).isEmpty() && !furnace.getItem(1).isEmpty();
        }
        return false;
    }

    private boolean hasOscillationABA() {
        if (recentTargetWindow.size() < 3) return false;
        var arr = recentTargetWindow.toArray(new String[0]);
        int n = arr.length;
        return arr[n - 1].equals(arr[n - 3]) && !arr[n - 1].equals(arr[n - 2]);
    }

    private String resolvePurpose(BlockPos pos, List<Task> tasks) {
        var chain = controller.getTaskRunner().getCurrentTaskChain();
        if (chain != null && "Mob Defense".equals(chain.getName())) return "desobstrucao_fuga";
        if (rootTask instanceof EngineDig) return "escavacao";
        if (chain != null && "Minério no caminho".equals(chain.getName())) return "coleta";
        BlockPos logical = findLogicalTarget(tasks);
        if (logical != null) return logical.equals(pos) ? "coleta" : "abertura_passagem";
        return controller.getBaritone().getPathingBehavior().isPathing() ? "abertura_passagem" : "desconhecido";
    }

    private final class DiagnosticBridge implements EngineDiagnosticListener {
        @Override
        public void onTaskSelection(String chainName, float priority, String outcome, String requestedTask,
                                    String installedTask, String executedTask, boolean installedFinished,
                                    String trigger, String projectile) {
            if (!"Mob Defense".equals(chainName)) {
                lastDefenseSignature = "";
                return;
            }
            boolean rejected = "nao_selecionada".equals(outcome);
            String sig = priority + "|" + outcome + "|" + requestedTask + "|" + installedTask + "|" + executedTask
                    + "|" + installedFinished + "|" + trigger + "|" + projectile;
            boolean changed;
            if (rejected) {
                changed = !sig.equals(lastDefenseCandidateSignature);
                lastDefenseCandidateSignature = sig;
            } else {
                lastDefenseCandidateSignature = "";
                changed = !sig.equals(lastDefenseSignature);
                lastDefenseSignature = sig;
            }
            if (!changed && !nilo.trace.isDetailed(nilo.level().getGameTime())) return;
            nilo.trace.event(nilo, "defesa_selecao",
                    "prio=" + priority
                            + " selecao=" + (installedFinished ? "terminada_sem_substituicao" : outcome)
                            + " gatilho=" + trigger
                            + " proj=" + projectile
                            + " proposta=" + requestedTask
                            + " instalada=" + installedTask
                            + " executada=" + executedTask,
                    nearestThreat());
        }

        @Override
        public void onBlockBreak(BlockPos pos, String blockId, String stage, String reason, String toolId,
                                 float progress, boolean canHarvest, String brokenToolId) {
            String finalReason = reason;
            if ("guarda".equals(reason) && pos.equals(lastBreakDenyPos)) {
                finalReason = lastBreakDenyReason;
                lastBreakDenyPos = null;
            }
            if ("recusada".equals(stage)) {
                if (pos.equals(lastDeniedBuildOrBreakPos)) repeatDenyCount++;
                else {
                    lastDeniedBuildOrBreakPos = pos.immutable();
                    repeatDenyCount = 1;
                }
            }
            int op;
            if ("iniciada".equals(stage) || activeBreakPos == null || !activeBreakPos.equals(pos)) {
                op = nilo.trace.nextAttemptId();
                activeBreakAttemptId = op;
                activeBreakPos = pos.immutable();
            } else {
                op = activeBreakAttemptId;
            }
            if ("concluida".equals(stage) || "abandonada".equals(stage) || "recusada".equals(stage)) {
                activeBreakPos = null;
            }
            var chain = controller.getTaskRunner().getCurrentTaskChain();
            var tasks = chain == null ? List.<Task>of() : chain.getTasks();
            String parent = tasks.size() >= 2 ? tasks.get(tasks.size() - 2).getClass().getSimpleName() : "-";
            String taskName = tasks.isEmpty() ? "-" : tasks.getLast().getClass().getSimpleName();
            BlockPos logical = findLogicalTarget(tasks);
            String purpose = resolvePurpose(pos, tasks);
            BlockPos supportPos = nilo.blockPosition().below();
            nilo.trace.event(nilo, "quebra", op,
                    "resultado=" + stage
                            + " motivo=" + finalReason
                            + " proposito=" + purpose
                            + " bloco=" + blockId
                            + " blocoPos=(" + pos.toShortString() + ")"
                            + " ferramenta=" + toolId
                            + " colhe=" + (canHarvest ? "sim" : "nao")
                            + " prog=" + Math.round(progress * 100.0F) + "%"
                            + " alvoLogico=" + (logical == null ? "-" : "(" + logical.toShortString() + ")")
                            + " apoio=(" + supportPos.toShortString() + ")"
                            + " tarefa=" + taskName + " pai=" + parent,
                    "-");
            if (brokenToolId != null) {
                nilo.trace.event(nilo, "inventario", op,
                        "acao=quebra_ferramenta item=" + brokenToolId + " motivo=durabilidade_zero", "-");
                nilo.trace.recordMilestone(nilo.level().getGameTime(), age, "quebra_ferramenta", brokenToolId);
            }
        }

        @Override
        public void onBuildAttempt(String category, BlockPos targetPos, BlockPos supportPos, String face,
                                   String materialId, int slot, boolean inHotbar, double distance,
                                   float curYaw, float curPitch, float wantYaw, float wantPitch,
                                   String stage, String interactionResult, String blockAfterId) {
            int op = nilo.trace.nextAttemptId();
            String finalCat = category;
            if ("interacao".equals(category)) {
                var chain = controller.getTaskRunner().getCurrentTaskChain();
                if (chain != null && chain.getTasks().stream().anyMatch(t -> t.getClass().getSimpleName().contains("Pillar"))) {
                    finalCat = "apoio_navegacao";
                }
            }
            if ("recusada".equals(stage) && targetPos != null) {
                if (targetPos.equals(lastDeniedBuildOrBreakPos)) repeatDenyCount++;
                else {
                    lastDeniedBuildOrBreakPos = targetPos.immutable();
                    repeatDenyCount = 1;
                }
            }
            String motivo = "-";
            if ("recusada".equals(stage) && ((targetPos != null && targetPos.equals(lastPlaceDenyPos))
                    || (supportPos != null && supportPos.equals(lastPlaceDenyPos)))) {
                motivo = lastPlaceDenyReason;
                lastPlaceDenyPos = null;
            }
            String targetStr = targetPos == null ? "-" : "(" + targetPos.toShortString() + ")";
            String supStr = supportPos == null ? "-" : "(" + supportPos.toShortString() + ")";
            String rotStr = Float.isNaN(wantYaw)
                    ? String.format(Locale.ROOT, "rot=%.0f/%.0f", curYaw, curPitch)
                    : String.format(Locale.ROOT, "rot=%.0f/%.0f->%.0f/%.0f", curYaw, curPitch, wantYaw, wantPitch);
            nilo.trace.event(nilo, "construcao", op,
                    "cat=" + finalCat + " resultado=" + stage + " inter=" + interactionResult
                            + " motivo=" + motivo + " blocoDepois=" + blockAfterId
                            + " mat=" + materialId + " slot=" + slot + " barra=" + (inHotbar ? "sim" : "nao")
                            + " pos=" + targetStr + " apoio=" + supStr + " face=" + face
                            + " dist=" + String.format(Locale.ROOT, "%.1f", distance)
                            + " " + rotStr,
                    "-");
        }

        @Override
        public void onMiningTarget(BlockPos pos, String blockId, String sourceTask, String parentTask) {
            activeMiningTarget = pos.immutable();
            String key = pos.toShortString();
            recentTargetWindow.addLast(key);
            while (recentTargetWindow.size() > 8) recentTargetWindow.removeFirst();
            nilo.trace.event(nilo, "rota",
                    "acao=novo_alvo_mineracao alvo=(" + key + ") bloco=" + blockId + " origem=" + sourceTask,
                    "-");
        }

        @Override
        public void onTargetRejected(BlockPos pos, String blockId, String reason, int stalledTicks) {
            if (pos.equals(lastRejectedPos)) repeatRejectCount++;
            else {
                lastRejectedPos = pos.immutable();
                repeatRejectCount = 1;
            }
            nilo.trace.event(nilo, "alvo_rejeitado",
                    "alvo=(" + pos.toShortString() + ") bloco=" + blockId
                            + " motivo=" + reason + " ticksSemAvanco=" + stalledTicks,
                    "-");
        }

        @Override
        public void onToolEconomySelection(String selectedItem, String bestAvailableItem,
                                           int selectedDamage, int bestDamage, String blockId) {
            String sig = selectedItem + "|" + bestAvailableItem + "|" + blockId;
            if (sig.equals(lastEconomySignature)) return;
            lastEconomySignature = sig;
            nilo.trace.event(nilo, "ferramenta",
                    "acao=economia_picareta escolhida=" + selectedItem + ":" + selectedDamage
                            + " melhorDisponivel=" + bestAvailableItem + ":" + bestDamage
                            + " bloco=" + blockId + " motivo=economia_picareta",
                    "-");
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

    void syncToEngine() {
        if (nilo.backpackRevision() != lastSyncedRevision) copyBagToEngine();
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
                controller.getMobDefenseChain().releaseShields(controller);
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
            nilo.getInteractionManager().setDiagnosticListener(this.diagnosticListener);
            controller.setDiagnosticListener(this.diagnosticListener);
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
        nilo.trace.setActiveTick(age);
        syncToEngine();
        controller.setShouldDefendFromHostiles(nilo.defend);
        controller.getExtraBaritoneSettings().setPickaxeEconomy(nilo.enginePickaxeEconomy);
        nilo.showAxe(ItemStack.EMPTY);
        ServerPlayer permissions = refreshPermissions(actor);
        nilo.getInteractionManager().update();
        if (!nilo.workingOn(this)) return;
        ore.prepareTick(permissions);
        torchRestock.prepareTick(permissions);
        controller.serverTick();
        if (stopping || !nilo.workingOn(this) || !nilo.isAlive()) return;
        var path = controller.getBaritone().getPathingBehavior().getCurrent();
        lights.tick(permissions, engineBag, path instanceof com.player2.playerengine.automaton.pathing.path.PathExecutor executor
                ? executor.toPlace() : java.util.Set.of());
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
        nilo.trace.recordMilestone(nilo.level().getGameTime(), age, "resultado", result.name());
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
            interaction.setDiagnosticListener(null);
            controller.setDiagnosticListener(null);
            controller.setFurnaceAccessGuard(null);
            controller.setSmithingTableAccessGuard(null);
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
