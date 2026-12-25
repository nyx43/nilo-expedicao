package br.com.joaovt.nilo.world;

import com.player2.playerengine.PlayerEngineController;
import com.player2.playerengine.chains.SingleTaskChain;
import com.player2.playerengine.tasks.base.TaskChain;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

final class EngineOre extends SingleTaskChain {
    private static final int MAX_ATTEMPT_TICKS = 100;
    private static final int SCAN_COOLDOWN_TICKS = 20;
    private static final int ATTEMPT_COOLDOWN_TICKS = 200;
    private static final int FAIL_BLACKLIST_TICKS = 1200;

    private final NiloEntity nilo;
    private final boolean excavation;
    private final Map<BlockPos, Integer> failedUntil = new HashMap<>();
    private ServerPlayer owner;

    // Proposta pura gerada durante getPriority(); nunca instala tarefa nem cobra orçamento.
    private BlockPos proposedPos;
    private Item proposedDrop;
    private ResourceKey<Level> proposedDim;

    // Estado da tentativa efetivamente instalada após vencer a disputa em onTick().
    private BlockPos activePos;
    private Item activeDrop;
    private ResourceKey<Level> activeDim;
    private int activeStockBefore;
    private boolean activeCharged;
    private int activeTicksSpent;
    private boolean interruptedAttempt;

    // Cooldowns separados: busca vazia vs. espera após tentativa real.
    private int scanCooldown;
    private int attemptCooldown;
    private int detoursLeft = 12;

    private int nextRejectSummaryTick;
    private String rejectionSample;
    private boolean sampledIron;
    private int rejBelowFeet;
    private int rejDistance;
    private int rejNoTool;
    private int rejNoSight;
    private int rejReserve;
    private int rejNoRoom;
    private int rejPermission;
    private int rejCheckFailed;
    private int rejCooldown;
    private int rejExhausted;
    private boolean sawAnyReject;

    EngineOre(PlayerEngineController controller, NiloEntity nilo, boolean excavation) {
        super(controller.getTaskRunner());
        this.nilo = nilo;
        this.excavation = excavation;
    }

    // Executado antes da disputa, inclusive quando outra cadeia vence. Um alvo obsoleto
    // não voltaria a receber onTick() para liberar a tentativa.
    void prepareTick(ServerPlayer owner) {
        this.owner = owner;
        if (!(mainTask instanceof EngineDig dig)) return;
        if (!(nilo.level() instanceof ServerLevel level) || activePos == null
                || !level.dimension().equals(activeDim) || !level.isLoaded(activePos)) {
            abandonAttempt("alvo_indisponivel");
        } else if (material(level.getBlockState(activePos)) != activeDrop) {
            if (!interruptedAttempt && dig.result() == WorkNote.COMPLETE) {
                finalizeAttempt(controller, false, "fim_execucao");
            } else {
                abandonAttempt("alvo_alterado");
            }
        }
    }

    private void abandonAttempt(String reason) {
        nilo.trace.event(nilo, "oportunidade",
                "origem=EngineOre acao=fim resultado=" + reason + " alvo=" + activePos
                        + " detoursRestantes=" + detoursLeft, "-");
        clearActiveState();
    }

    @Override public boolean isActive() { return true; }

    private boolean canRunGeneralConditions() {
        return !excavation && nilo.engineOre && owner != null && nilo.canControl(owner)
                && controller.getUserTaskChain().isActive() && nilo.getHealth() > 10
                && nilo.getHungerManager().getFoodLevel() > 12 && !nilo.isInWaterOrBubble()
                && !nilo.isInLava() && !nilo.isOnFire() && !nilo.isInWall()
                && controller.getEntityTracker().getHostiles().stream()
                .noneMatch(mob -> mob.distanceToSqr(nilo) < 64);
    }

    private boolean isSmeltingNow() {
        var current = controller.getUserTaskChain().getCurrentTask();
        return current != null && current.thisOrChildSatisfies(
                task -> task instanceof com.player2.playerengine.tasks.container.SmeltInFurnaceTask);
    }

    private boolean isBlacklisted(BlockPos pos, int tick) {
        Integer until = failedUntil.get(pos);
        return until != null && tick < until;
    }

    /**
     * Avaliação pura de prioridade: nunca chama setTask, nunca altera detoursLeft,
     * nunca arma cooldown de tentativa e nunca escreve em failedUntil.
     */
    @Override public float getPriority() {
        if (!canRunGeneralConditions() || !(nilo.level() instanceof ServerLevel level)) {
            proposedPos = null;
            proposedDrop = null;
            proposedDim = null;
            return Float.NEGATIVE_INFINITY;
        }
        int tick = nilo.tickCount;

        // Continuação/retomada de tentativa já instalada.
        if (mainTask instanceof EngineDig dig && activePos != null) {
            boolean usable = activeTicksSpent < MAX_ATTEMPT_TICKS
                    && !dig.isFinished()
                    && (interruptedAttempt || !dig.stopped())
                    && level.dimension().equals(activeDim)
                    && level.isLoaded(activePos)
                    && material(level.getBlockState(activePos)) == activeDrop
                    && !isBlacklisted(activePos, tick);
            if (usable) {
                setLastProposedTask(EngineDig.class.getSimpleName());
                return 51;
            }
            proposedPos = null;
            proposedDrop = null;
            proposedDim = null;
            return Float.NEGATIVE_INFINITY;
        }

        if (detoursLeft == 0) {
            rejExhausted++;
            sawAnyReject = true;
            proposedPos = null;
            flushRejectSummary(tick);
            return Float.NEGATIVE_INFINITY;
        }
        if (tick < attemptCooldown) {
            rejCooldown++;
            proposedPos = null;
            flushRejectSummary(tick);
            return Float.NEGATIVE_INFINITY;
        }
        if (isSmeltingNow() || !nilo.onGround() || !TreeFelling.allowed(level, owner)
                || !controller.getBaritone().getPathingBehavior().isSafeToCancel()) {
            proposedPos = null;
            return Float.NEGATIVE_INFINITY;
        }

        // Revalida proposta anterior imediatamente para não perder oportunidade após derrota para prio > 51.
        if (proposedPos != null) {
            if (level.dimension().equals(proposedDim)
                    && validateCandidate(level, proposedPos, tick, true) == proposedDrop) {
                setLastProposedTask(EngineDig.class.getSimpleName());
                return 51;
            }
            proposedPos = null;
            proposedDrop = null;
            proposedDim = null;
        }

        if (tick < scanCooldown) {
            rejCooldown++;
            return Float.NEGATIVE_INFINITY;
        }

        var at = nilo.blockPosition();
        // Recolha só o que está visível, acessível (nunca abaixo dos pés) e perto o suficiente para recuperar os drops.
        for (var pos : BlockPos.withinManhattan(at, 2, 1, 2)) {
            Item drop = validateCandidate(level, pos, tick, false);
            if (drop != null) {
                proposedPos = pos.immutable();
                proposedDrop = drop;
                proposedDim = level.dimension();
                setLastProposedTask(EngineDig.class.getSimpleName());
                return 51;
            }
        }
        scanCooldown = tick + SCAN_COOLDOWN_TICKS;
        flushRejectSummary(tick);
        return Float.NEGATIVE_INFINITY;
    }

    private Item validateCandidate(ServerLevel level, BlockPos pos, int tick, boolean quiet) {
        var at = nilo.blockPosition();
        if (isBlacklisted(pos, tick) || !level.isLoaded(pos) || pos.equals(at.below())) return null;
        var state = level.getBlockState(pos);
        Item drop = material(state);
        if (drop == null) return null;
        if (pos.getY() < at.getY()) {
            if (!quiet) { rejBelowFeet++; sampleRejection(pos, drop, "altura_abaixo"); }
            return null;
        }
        if (Vec3.atCenterOf(pos).distanceToSqr(nilo.position()) > 6.25) {
            if (!quiet) { rejDistance++; sampleRejection(pos, drop, "distancia"); }
            return null;
        }
        if (!level.mayInteract(owner, pos)) {
            if (!quiet) { rejPermission++; sampleRejection(pos, drop, "permissao"); }
            return null;
        }
        var inventory = nilo.getLivingInventory();
        var sample = drop.getDefaultInstance();
        int stock = controller.getItemStorage().getItemCountInventoryOnly(drop);
        boolean room = inventory.getEmptySlot() >= 0 || inventory.main.stream().anyMatch(
                stack -> ItemStack.isSameItemSameComponents(stack, sample)
                        && stack.getCount() < stack.getMaxStackSize());
        if (!room) {
            if (!quiet) { rejNoRoom++; sampleRejection(pos, drop, "sem_espaco"); }
            return null;
        }
        if (stock >= reserve(drop)) {
            if (!quiet) { rejReserve++; sampleRejection(pos, drop, "reserva_cheia"); }
            return null;
        }
        if (inventory.main.stream().noneMatch(stack -> stack.isCorrectToolForDrops(state))) {
            if (!quiet) { rejNoTool++; sampleRejection(pos, drop, "sem_ferramenta"); }
            return null;
        }
        var hit = level.clip(new ClipContext(nilo.getEyePosition(), Vec3.atCenterOf(pos),
                ClipContext.Block.COLLIDER, ClipContext.Fluid.ANY, nilo));
        if (hit.getType() != HitResult.Type.BLOCK || !hit.getBlockPos().equals(pos)) {
            if (!quiet) { rejNoSight++; sampleRejection(pos, drop, "sem_visao"); }
            return null;
        }
        if (!nilo.breakHooks.allowed(level, owner, pos, state)) {
            if (!quiet) { rejPermission++; sampleRejection(pos, drop, "permissao"); }
            return null;
        }
        return drop;
    }

    @Override protected void onTick() {
        int tick = nilo.tickCount;
        failedUntil.values().removeIf(until -> tick >= until);
        flushRejectSummary(tick);

        if (!(nilo.level() instanceof ServerLevel level)) {
            clearProposal();
            return;
        }

        if (mainTask == null) {
            BlockPos target = proposedPos;
            Item expectedDrop = proposedDrop;
            ResourceKey<Level> expectedDim = proposedDim;
            clearProposal();
            if (target == null || expectedDrop == null || !level.dimension().equals(expectedDim)) {
                return;
            }
            if (validateCandidate(level, target, tick, false) != expectedDrop) {
                return;
            }
            var mine = new EngineDig(nilo, owner, target, target, true);
            if (mine.check() != WorkNote.COMPLETE) {
                rejCheckFailed++;
                sampleRejection(target, expectedDrop, "seguranca");
                scanCooldown = tick + SCAN_COOLDOWN_TICKS;
                return;
            }
            activePos = target.immutable();
            activeDrop = expectedDrop;
            activeDim = expectedDim;
            activeStockBefore = controller.getItemStorage().getItemCountInventoryOnly(expectedDrop);
            activeCharged = false;
            activeTicksSpent = 0;
            interruptedAttempt = false;
            setTask(mine);
        } else if (interruptedAttempt) {
            if (activePos == null || !level.dimension().equals(activeDim)
                    || !canRunGeneralConditions() || !TreeFelling.allowed(level, owner)
                    || validateCandidate(level, activePos, tick, true) != activeDrop
                    || ((EngineDig) mainTask).check() != WorkNote.COMPLETE) {
                abandonAttempt("retomada_invalida");
                return;
            }
            interruptedAttempt = false;
        }

        super.onTick();

        if (mainTask instanceof EngineDig dig) {
            if (dig.didStart() && !activeCharged) {
                activeCharged = true;
                detoursLeft = Math.max(0, detoursLeft - 1);
                nilo.trace.event(nilo, "oportunidade",
                        "origem=EngineOre acao=inicio alvo=(" + (activePos == null ? "-" : activePos.toShortString())
                                + ") item=" + (activeDrop == null ? "-" : activeDrop)
                                + " detoursRestantes=" + detoursLeft,
                        "-");
            }
            if (activeCharged) {
                activeTicksSpent++;
            }
            if (dig.isFinished() || activeTicksSpent >= MAX_ATTEMPT_TICKS) {
                boolean timedOut = activeTicksSpent >= MAX_ATTEMPT_TICKS && !dig.isFinished();
                finalizeAttempt(controller, timedOut, timedOut ? "tempo_esgotado" : "fim_execucao");
            }
        }
    }

    @Override public void onInterrupt(TaskChain other) {
        super.onInterrupt(other);
        clearProposal();
        boolean permanentlyDisabled = excavation || !nilo.engineOre || owner == null
                || !nilo.canControl(owner) || !controller.getUserTaskChain().isActive();
        if (permanentlyDisabled) {
            clearActiveState();
            return;
        }
        if (mainTask != null && activeCharged && activeTicksSpent < MAX_ATTEMPT_TICKS) {
            interruptedAttempt = true;
        } else if (mainTask != null) {
            clearActiveState();
        }
    }

    @Override protected void onStop() {
        clearProposal();
        clearActiveState();
        super.onStop();
    }

    private void finalizeAttempt(PlayerEngineController mod, boolean timedOut, String reason) {
        if (mainTask instanceof EngineDig dig && activeCharged && activePos != null) {
            boolean blockBroken = dig.result() == WorkNote.COMPLETE;
            int gained = activeDrop == null ? 0
                    : mod.getItemStorage().getItemCountInventoryOnly(activeDrop) - activeStockBefore;
            String outcome;
            if (blockBroken) {
                outcome = gained > 0 ? "bloco_quebrado_coletado" : "bloco_quebrado_drop_pendente";
            } else {
                failedUntil.put(activePos, nilo.tickCount + FAIL_BLACKLIST_TICKS);
                outcome = timedOut ? "tempo_esgotado" : reason;
            }
            nilo.trace.event(nilo, "oportunidade",
                    "origem=EngineOre acao=fim resultado=" + outcome
                            + " alvo=(" + activePos.toShortString() + ")"
                            + " ganho=" + gained + " detoursRestantes=" + detoursLeft,
                    "-");
            attemptCooldown = nilo.tickCount + ATTEMPT_COOLDOWN_TICKS;
        }
        clearActiveState();
    }

    private void clearProposal() {
        proposedPos = null;
        proposedDrop = null;
        proposedDim = null;
    }

    private void clearActiveState() {
        activePos = null;
        activeDrop = null;
        activeDim = null;
        activeStockBefore = 0;
        activeCharged = false;
        activeTicksSpent = 0;
        interruptedAttempt = false;
        if (mainTask != null) {
            setTask(null);
        }
    }

    // Uma amostra por janela, priorizando o ferro. O iterador da busca reutiliza a posição.
    private void sampleRejection(BlockPos pos, Item drop, String reason) {
        sawAnyReject = true;
        if (rejectionSample != null && (sampledIron || drop != Items.RAW_IRON)) return;
        sampledIron = drop == Items.RAW_IRON;
        rejectionSample = " exemplo=(" + pos.toShortString() + ") item="
                + net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(drop) + " motivo=" + reason;
    }

    private void flushRejectSummary(int tick) {
        if (!sawAnyReject || tick < nextRejectSummaryTick) return;
        nextRejectSummaryTick = tick + 200;
        StringBuilder sb = new StringBuilder("origem=EngineOre");
        if (rejectionSample != null) sb.append(rejectionSample);
        rejectionSample = null;
        sampledIron = false;
        if (rejBelowFeet > 0) sb.append(" altura_abaixo=").append(rejBelowFeet);
        if (rejDistance > 0) sb.append(" distancia=").append(rejDistance);
        if (rejNoTool > 0) sb.append(" sem_ferramenta=").append(rejNoTool);
        if (rejNoSight > 0) sb.append(" sem_visao=").append(rejNoSight);
        if (rejReserve > 0) sb.append(" reserva_cheia=").append(rejReserve);
        if (rejNoRoom > 0) sb.append(" sem_espaco=").append(rejNoRoom);
        if (rejPermission > 0) sb.append(" permissao=").append(rejPermission);
        if (rejCheckFailed > 0) sb.append(" check=").append(rejCheckFailed);
        if (rejCooldown > 0) sb.append(" cooldown=").append(rejCooldown);
        if (rejExhausted > 0) sb.append(" detours_esgotados=").append(rejExhausted);
        nilo.trace.event(nilo, "oportunidade_resumo", sb.toString(), "-");
        rejBelowFeet = rejDistance = rejNoTool = rejNoSight = rejReserve = rejNoRoom = 0;
        rejPermission = rejCheckFailed = rejCooldown = rejExhausted = 0;
        sawAnyReject = false;
    }

    private static Item material(BlockState state) {
        if (state.is(BlockTags.COAL_ORES)) return Items.COAL;
        if (state.is(BlockTags.IRON_ORES)) return Items.RAW_IRON;
        if (state.is(BlockTags.DIAMOND_ORES)) return Items.DIAMOND;
        if (state.is(BlockTags.GOLD_ORES)) return Items.RAW_GOLD;
        if (state.is(BlockTags.LAPIS_ORES)) return Items.LAPIS_LAZULI;
        if (state.is(BlockTags.REDSTONE_ORES)) return Items.REDSTONE;
        return null;
    }

    private static int reserve(Item item) {
        if (item == Items.DIAMOND || item == Items.RAW_GOLD) return 4;
        if (item == Items.COAL) return 8;
        return 12;
    }

    @Override protected void onTaskFinish(PlayerEngineController mod) {
        finalizeAttempt(mod, false, "falha_alvo");
    }

    @Override public String getName() { return "Minério no caminho"; }
}
