package br.com.joaovt.nilo.world;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

class MissionTraceTest {
    private static MissionTrace.Snapshot snapshot(String pos, float health, int diamonds, int emptySlots, String threat) {
        return new MissionTrace.Snapshot(
                pos, health, 20, 0, "minecraft:air", "minecraft:diamond_pickaxe",
                diamonds, 0, 4, 2, emptySlots, "[]", threat);
    }

    @AfterEach
    void cleanup() {
        MissionTrace.clearDeathSnapshots();
    }

    @Test
    void capsHistoryAt96EventsCountsEvictionsAndExpiresAfterWindow() {
        var trace = new MissionTrace();
        trace.beginMission("EnchantDiamondKit", 0);
        for (int i = 0; i < 110; i++) {
            trace.recordEvent(100, "estado", "evento-" + i, snapshot("0, 64, 0", 20.0F, 14, 30, "-"));
        }
        var recent = trace.recent(100);
        assertEquals(MissionTrace.MAX_EVENTS, recent.size());
        assertEquals(14, trace.evictions());
        assertTrue(recent.getFirst().contains("evento-14 "));
        assertTrue(trace.recent(100 + MissionTrace.WINDOW).isEmpty());
    }

    @Test
    void deduplicatesIdenticalRoutineEventsWithSpanAndPreservesDistinctPhysicalEvents() {
        var trace = new MissionTrace();
        trace.beginMission("GetToBlockTask", 0);
        var state = snapshot("1, 64, 2", 20.0F, 0, 36, "-");
        trace.recordEvent(10, "estado", "mesma-acao", state);
        trace.recordEvent(30, "estado", "mesma-acao", state);
        trace.recordEvent(50, "estado", "mesma-acao", state);
        var recent = trace.recent(50);
        assertEquals(1, recent.size());
        assertEquals(2, trace.deduplicated());
        assertTrue(recent.getFirst().contains("rep=3"));
        assertTrue(recent.getFirst().contains("span=10..50"));

        // Fora da janela de deduplicação, cria nova entrada.
        trace.recordEvent(200, "estado", "mesma-acao", state);
        assertEquals(2, trace.recent(200).size());

        // Eventos físicos nunca são fundidos: colocar -> quebrar -> recolocar na mesma coordenada.
        trace.recordEvent(210, 10, 1, "iluminacao", "acao=colocacao pos=(1, 64, 2) resultado=confirmada", state);
        trace.recordEvent(212, 12, 2, "quebra", "resultado=concluida blocoPos=(1, 64, 2) bloco=minecraft:torch", state);
        trace.recordEvent(214, 14, 3, "iluminacao", "acao=colocacao pos=(1, 64, 2) resultado=confirmada", state);
        assertEquals(5, trace.recent(214).size());
        assertEquals(2, trace.deduplicated());
    }

    @Test
    void neverFusesDifferentAttemptsOrMotives() {
        var trace = new MissionTrace();
        trace.beginMission("EnchantDiamondKit", 0);
        var state = snapshot("-24, 41, -12", 20.0F, 0, 27, "-");
        trace.recordEvent(100, 10, 1, "quebra", "resultado=recusada motivo=apoio_proprio blocoPos=(-24, 40, -12)", state);
        trace.recordEvent(101, 11, 2, "quebra", "resultado=recusada motivo=break_hook blocoPos=(-24, 40, -12)", state);
        trace.recordEvent(102, 12, 3, "quebra", "resultado=recusada motivo=apoio_proprio blocoPos=(-24, 40, -12)", state);
        var recent = trace.recent(102);
        assertEquals(3, recent.size());
        assertTrue(recent.get(0).contains("op=1") && recent.get(0).contains("motivo=apoio_proprio"));
        assertTrue(recent.get(1).contains("op=2") && recent.get(1).contains("motivo=break_hook"));
        assertTrue(recent.get(2).contains("op=3") && recent.get(2).contains("motivo=apoio_proprio"));
    }

    @Test
    void computesP50P95P99AndMaxSafely() {
        var trace = new MissionTrace();
        assertEquals("sem amostras", trace.timing());
        for (int i = 1; i <= 50; i++) {
            trace.measure(i * 1_000_000L);
        }
        String small = trace.timing();
        assertTrue(small.contains("n=50"), small);
        assertTrue(small.contains("p50=25.000ms"), small);
        assertFalse(small.contains("p99="), small);

        var big = new MissionTrace();
        for (int i = 1; i <= 100; i++) {
            big.measure(i * 1_000_000L);
        }
        String full = big.timing();
        assertTrue(full.contains("n=100"), full);
        assertTrue(full.contains("p50=50.000ms"), full);
        assertTrue(full.contains("p95=95.000ms"), full);
        assertTrue(full.contains("p99=99.000ms"), full);
        assertTrue(full.contains("máx=100.000ms"), full);
    }

    @Test
    void truncatesLongModNamesPreservingEssentialFieldsAndCountingTruncations() {
        var trace = new MissionTrace();
        trace.beginMission("MissaoLonga".repeat(20), 0);
        String modItem = "mod_muito_longo:" + "x".repeat(900);
        trace.recordEvent(1, 5, 7, "estado", "bloco=" + modItem,
                snapshot("10, 64, -20", 12.0F, 14, 0, "minecraft:witch@8m"));
        var line = trace.recent(1).getFirst();
        assertTrue(line.length() <= MissionTrace.MAX_LINE_CHARS, "len=" + line.length());
        assertTrue(trace.truncatedCount() == 1);
        assertTrue(line.contains("[trunc]"));
        assertTrue(line.contains("op=7"));
        assertTrue(line.contains("livres=0"));
        assertTrue(line.contains("ameaca=minecraft:witch@8m"));
        String summary = trace.shortSummary(1);
        assertTrue(summary.length() <= MissionTrace.MAX_SHORT_SUMMARY_CHARS, "len=" + summary.length());
        assertTrue(summary.contains("trunc=1"));

        // Dois eventos truncados com prefixo idêntico e sufixo diferente não são fundidos.
        trace.recordEvent(2, 6, 0, "estado", "bloco=" + modItem + "-A",
                snapshot("10, 64, -20", 12.0F, 14, 0, "minecraft:witch@8m"));
        trace.recordEvent(3, 7, 0, "estado", "bloco=" + modItem + "-B",
                snapshot("10, 64, -20", 12.0F, 14, 0, "minecraft:witch@8m"));
        assertEquals(3, trace.recent(3).size());
        assertEquals(0, trace.deduplicated());
    }

    @Test
    void milestonesSurviveShortWindowAreCappedAndCopiedToDeathSnapshot() {
        UUID owner = UUID.randomUUID();
        var trace = new MissionTrace();
        trace.beginMission("EnchantDiamondKit", 0);
        trace.recordMilestone(10, 1, "inicio", "EnchantDiamondKit");
        trace.recordEvent(10, "estado", "evento-inicial", snapshot("0, 64, 0", 20.0F, 0, 36, "-"));
        for (int i = 0; i < 40; i++) {
            trace.recordMilestone(20 + i, 2 + i, "etapa", "marco-" + i);
        }
        assertEquals(MissionTrace.MAX_MILESTONES, trace.milestones().size());
        assertEquals(9, trace.milestoneEvictions());
        // Após expirar a janela recente de 1.200 ticks, os marcos permanecem.
        assertTrue(trace.recent(10 + MissionTrace.WINDOW + 50).isEmpty());
        assertEquals(MissionTrace.MAX_MILESTONES, trace.milestones().size());

        // Retomada preserva marcos e sequência; morte copia marcos + inventário final.
        int seq = trace.sequence();
        trace.beginMission("EnchantDiamondKit", 1500);
        assertEquals(seq, trace.sequence());
        assertEquals(MissionTrace.MAX_MILESTONES, trace.milestones().size());

        trace.recordDeath(owner, 7, UUID.randomUUID(), 1505, "arrow origem=entity.minecraft.skeleton",
                "fonte=motor mao=cobblestone diam=0");
        var death = MissionTrace.lastDeath(owner);
        assertNotNull(death);
        assertEquals(MissionTrace.MAX_MILESTONES, death.milestones().size());
        assertEquals(9, death.milestoneEvictions());
        assertEquals("fonte=motor mao=cobblestone diam=0", death.inventoryAtDeath());

        // Nova missão limpa os marcos antigos.
        trace.beginMission("GetToBlockTask", 0);
        assertEquals(seq + 1, trace.sequence());
        assertEquals(0, trace.milestones().size());
        assertEquals(0, trace.milestoneEvictions());
    }

    @Test
    void detailedModeExpiresAfterConfiguredDuration() {
        var trace = new MissionTrace();
        assertFalse(trace.isDetailed(100));
        trace.enableDetailed(100);
        assertTrue(trace.isDetailed(100));
        assertTrue(trace.isDetailed(100 + MissionTrace.DETAILED_DURATION_TICKS - 1));
        assertFalse(trace.isDetailed(100 + MissionTrace.DETAILED_DURATION_TICKS));
        trace.enableDetailed(500);
        trace.disableDetailed();
        assertFalse(trace.isDetailed(501));
    }

    @Test
    void isolatesDeathSnapshotsByOwnerAndCapsStaticMap() {
        UUID firstOwner = UUID.randomUUID();
        UUID secondOwner = UUID.randomUUID();
        var trace1 = new MissionTrace();
        trace1.beginMission("EnchantDiamondKit", 0);
        trace1.recordEvent(50, "dano", "dano=magic", snapshot("1, 79, 2", 8.0F, 14, 12, "minecraft:witch@6m"));
        trace1.recordDeath(firstOwner, 42, UUID.randomUUID(), 55, "magic origem=entity.minecraft.witch");

        var trace2 = new MissionTrace();
        trace2.beginMission("GetToBlockTask", 0);
        trace2.recordDeath(secondOwner, 99, UUID.randomUUID(), 60, "fall origem=-");

        var d1 = MissionTrace.lastDeath(firstOwner);
        var d2 = MissionTrace.lastDeath(secondOwner);
        assertNotNull(d1);
        assertNotNull(d2);
        assertEquals(42, d1.entityId());
        assertEquals(99, d2.entityId());
        assertEquals(1, d1.events().size());
        assertTrue(d1.events().getFirst().contains("dano=magic"));
        assertTrue(MissionTrace.dumpDeath(firstOwner, 60, d1));
        assertFalse(MissionTrace.dumpDeath(firstOwner, 100, d1));
        assertTrue(MissionTrace.dumpDeath(firstOwner, 160, d1));

        for (int i = 0; i < 45; i++) {
            trace2.recordDeath(UUID.randomUUID(), i, UUID.randomUUID(), 200 + i, "generic");
        }
        assertEquals(MissionTrace.MAX_DEATH_SNAPSHOTS, MissionTrace.deathSnapshotCount());
        MissionTrace.clearDeathSnapshots();
        assertNull(MissionTrace.lastDeath(firstOwner));
        assertEquals(0, MissionTrace.deathSnapshotCount());
    }

    @Test
    void incrementsSequenceOnNewMissionAndPreservesOnResume() {
        var trace = new MissionTrace();
        trace.beginMission("EnchantDiamondKit", 0);
        int seq1 = trace.sequence();
        trace.recordEvent(10, "estado", "antes", snapshot("0, 64, 0", 20.0F, 14, 20, "-"));

        trace.beginMission("EnchantDiamondKit", 50);
        assertEquals(seq1, trace.sequence());
        assertEquals(1, trace.recent(10).size());

        trace.beginMission("GetToBlockTask", 0);
        assertEquals(seq1 + 1, trace.sequence());
        assertTrue(trace.recent(10).isEmpty());
    }
}
