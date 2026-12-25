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
    void deduplicatesIdenticalConsecutiveEventsInsideWindow() {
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

        // Fora da janela de deduplicação, cria nova entrada.
        trace.recordEvent(200, "estado", "mesma-acao", state);
        assertEquals(2, trace.recent(200).size());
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
    void truncatesLongLinesAndShortSummaryWithinSafeBounds() {
        var trace = new MissionTrace();
        trace.beginMission("MissaoLonga".repeat(20), 0);
        trace.recordEvent(1, "estado", "x".repeat(900), snapshot("10, 64, -20", 12.0F, 14, 0, "minecraft:witch@8m"));
        var line = trace.recent(1).getFirst();
        assertTrue(line.length() <= MissionTrace.MAX_LINE_CHARS, "len=" + line.length());
        String summary = trace.shortSummary(1);
        assertTrue(summary.length() <= MissionTrace.MAX_SHORT_SUMMARY_CHARS, "len=" + summary.length());
        assertTrue(line.contains("livres=0"));
        assertTrue(line.contains("ameaca=minecraft:witch@8m"));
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
