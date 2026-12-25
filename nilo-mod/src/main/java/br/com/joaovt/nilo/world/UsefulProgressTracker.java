package br.com.joaovt.nilo.world;

import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.Map;

import net.minecraft.core.BlockPos;

/**
 * Indicador paralelo de progresso útil por etapa (Fase 1.1C / C5).
 * Observa avanço real (novas células fora de laços, aproximação sustentada do alvo,
 * avanço de quebra, espera legítima de fornalha ou alteração relevante de estoque),
 * pausando o relógio durante interrupções obrigatórias. Não cancela ordens sozinho.
 */
final class UsefulProgressTracker {
    static final int STALL_WINDOW_TICKS = MissionTrace.WINDOW;
    private static final int MAX_RECENT_CELLS = 24;

    enum Status {
        OK,
        PAUSED_INTERRUPTION,
        LEGITIMATE_WAIT,
        STALLED,
        RECOVERED
    }

    record Sample(
            int age,
            BlockPos pos,
            boolean interrupted,
            BlockPos logicalTarget,
            boolean furnaceActivelySmelting,
            BlockPos activeMiningPos,
            int miningProgressPct,
            Map<Integer, Integer> targetStock
    ) {}

    record Observation(Status status, int stalledTicks, String reason) {}

    private final LinkedHashMap<BlockPos, Integer> bestBreak = new LinkedHashMap<>();
    private final LinkedHashSet<BlockPos> recentCells = new LinkedHashSet<>();

    private boolean initialized;
    private int lastAge;
    private BlockPos lastPos;
    private BlockPos lastTarget;
    private double bestTargetDistSq = Double.POSITIVE_INFINITY;
    private Map<Integer, Integer> lastStock = Map.of();
    private int stalledTicks;
    private boolean reportedStall;

    Observation observe(Sample sample) {
        BlockPos pos = sample.pos().immutable();
        if (!initialized) {
            initialized = true;
            lastAge = sample.age();
            lastPos = pos;
            lastTarget = sample.logicalTarget() == null ? null : sample.logicalTarget().immutable();
            bestTargetDistSq = lastTarget == null ? Double.POSITIVE_INFINITY : pos.distSqr(lastTarget);
            recordBreak(sample);
            lastStock = sample.targetStock();
            rememberCell(pos);
            return new Observation(Status.OK, 0, "inicio");
        }

        int delta = Math.max(0, sample.age() - lastAge);
        lastAge = sample.age();

        // Interrupções obrigatórias pausam o relógio de estagnação da missão principal.
        if (sample.interrupted()) {
            return new Observation(Status.PAUSED_INTERRUPTION, stalledTicks, "interrupcao");
        }

        // Espera legítima de fornalha realmente acesa / com entrada + combustível não é stall.
        if (sample.furnaceActivelySmelting()) {
            stalledTicks = 0;
            lastPos = pos;
            return new Observation(Status.LEGITIMATE_WAIT, 0, "fornalha_ativa");
        }

        boolean targetChanged = sample.logicalTarget() != null
                ? !sample.logicalTarget().equals(lastTarget)
                : lastTarget != null;
        if (targetChanged) {
            lastTarget = sample.logicalTarget() == null ? null : sample.logicalTarget().immutable();
            bestTargetDistSq = lastTarget == null ? Double.POSITIVE_INFINITY : pos.distSqr(lastTarget);
        }

        String progressReason = null;

        if (recordBreak(sample)) progressReason = "avanco_quebra";
        // Só um ganho de um alvo já observado conta. Mudar de etapa ou mover pilhas não basta.
        if (progressReason == null) {
            for (var entry : sample.targetStock().entrySet()) {
                Integer before = lastStock.get(entry.getKey());
                if (before != null && entry.getValue() > before) {
                    progressReason = "estoque_relevante";
                    break;
                }
            }
        }
        lastStock = sample.targetStock();

        // Progresso espacial real (anti-zigue-zague e pró-caminho-em-U).
        boolean visitedBefore = recentCells.contains(pos);
        if (!visitedBefore && !pos.equals(lastPos)) {
            if (progressReason == null) {
                progressReason = "nova_celula";
            }
        } else if (lastTarget != null) {
            double distSq = pos.distSqr(lastTarget);
            if (distSq + 4.0 <= bestTargetDistSq) {
                bestTargetDistSq = distSq;
                if (progressReason == null) {
                    progressReason = "aproximou_alvo";
                }
            }
        }
        if (progressReason != null) {
            int previousStall = stalledTicks;
            stalledTicks = 0;
            lastPos = pos;
            rememberCell(pos);
            if (reportedStall) {
                reportedStall = false;
                return new Observation(Status.RECOVERED, previousStall, progressReason);
            }
            return new Observation(Status.OK, 0, progressReason);
        }

        lastPos = pos;
        rememberCell(pos);
        stalledTicks += delta;
        if (!reportedStall && stalledTicks >= STALL_WINDOW_TICKS) {
            reportedStall = true;
            return new Observation(Status.STALLED, stalledTicks, "sem_avanco_util");
        }
        return new Observation(Status.OK, stalledTicks, "aguardando");
    }

    int stalledTicks() {
        return stalledTicks;
    }

    boolean isStalled() {
        return reportedStall;
    }

    private void rememberCell(BlockPos pos) {
        recentCells.remove(pos);
        recentCells.add(pos);
        while (recentCells.size() > MAX_RECENT_CELLS) {
            var it = recentCells.iterator();
            it.next();
            it.remove();
        }
    }

    // Uma pausa ou a troca momentânea do alvo não apaga a melhor marca já atingida.
    private boolean recordBreak(Sample sample) {
        BlockPos block = sample.activeMiningPos();
        int pct = sample.miningProgressPct();
        if (block == null || pct <= bestBreak.getOrDefault(block, 0)) return false;
        bestBreak.remove(block);
        bestBreak.put(block.immutable(), pct);
        if (bestBreak.size() > MAX_RECENT_CELLS) bestBreak.pollFirstEntry();
        return true;
    }
}
