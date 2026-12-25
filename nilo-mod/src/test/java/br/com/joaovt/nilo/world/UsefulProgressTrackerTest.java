package br.com.joaovt.nilo.world;

import static org.junit.jupiter.api.Assertions.*;

import br.com.joaovt.nilo.world.UsefulProgressTracker.Sample;
import br.com.joaovt.nilo.world.UsefulProgressTracker.Status;
import net.minecraft.core.BlockPos;
import org.junit.jupiter.api.Test;
import java.util.Map;

class UsefulProgressTrackerTest {

    private static Sample moveSample(int age, BlockPos pos, BlockPos target) {
        return new Sample(age, pos, false, target, false, null, 0, Map.of());
    }

    @Test
    void zigZagAcrossMultiplePhasesStillDetectsStall() {
        BlockPos target = new BlockPos(50, 64, 0);
        for (int period : new int[]{20, 30, 40}) {
            var tracker = new UsefulProgressTracker();
            BlockPos a = new BlockPos(0, 64, 0);
            BlockPos b = new BlockPos(2, 64, 0);
            boolean stalled = false;
            for (int age = 0; age <= 1400; age += 20) {
                BlockPos pos = ((age / period) % 2 == 0) ? a : b;
                var obs = tracker.observe(moveSample(age, pos, target));
                if (obs.status() == Status.STALLED) {
                    stalled = true;
                }
            }
            assertTrue(stalled, "Zigue-zague com período " + period + " ticks precisa detectar stall");
        }
    }

    @Test
    void irrelevantStockChangeDuringMovementDoesNotMaskOrRecoverStall() {
        var tracker = new UsefulProgressTracker();
        BlockPos stuck = new BlockPos(5, 64, 5);
        BlockPos target = new BlockPos(20, 64, 5);
        boolean stalled = false;
        for (int age = 0; age <= 1300; age += 20) {
            // Sem alvos de estoque em deslocamento puro (simula inserção de pedregulho/consumo de pão irrelevante).
            var obs = tracker.observe(moveSample(age, stuck, target));
            if (obs.status() == Status.STALLED) stalled = true;
            assertNotEquals(Status.RECOVERED, obs.status(), "Alteração irrelevante não pode recuperar stall");
        }
        assertTrue(stalled);
        assertTrue(tracker.isStalled());
    }

    @Test
    void sameTotalCountSwapToTargetResourceCountsAsUsefulProgress() {
        var tracker = new UsefulProgressTracker();
        BlockPos pos = new BlockPos(5, 64, 5);
        BlockPos target = new BlockPos(5, 64, 5);
        tracker.observe(new Sample(0, pos, false, target, false, null, 0, Map.of(10, 1, 20, 0)));
        var obs = tracker.observe(new Sample(1220, pos, false, target, false, null, 0, Map.of(10, 0, 20, 1)));
        assertEquals(Status.OK, obs.status());
        assertEquals(0, obs.stalledTicks());
    }

    @Test
    void uShapedDetourVisitingNewCellsAvoidsFalseStall() {
        var tracker = new UsefulProgressTracker();
        BlockPos target = new BlockPos(0, 64, 10);
        // Afasta-se temporariamente do alvo (para contornar parede em U), mas sempre em células novas.
        for (int step = 0; step < 70; step++) {
            BlockPos pos = new BlockPos(step, 64, 0);
            var obs = tracker.observe(moveSample(step * 20, pos, target));
            assertNotEquals(Status.STALLED, obs.status(), "Caminho em U com células novas não deve dar stall no passo " + step);
        }
        assertFalse(tracker.isStalled());
    }

    @Test
    void activeFurnaceWaitsLegitimatelyWhileUnfueledFurnaceStalls() {
        var activeTracker = new UsefulProgressTracker();
        BlockPos pos = new BlockPos(5, 64, 5);
        for (int age = 0; age <= 1400; age += 20) {
            var obs = activeTracker.observe(new Sample(age, pos, false, pos, true, null, 0, Map.of()));
            assertNotEquals(Status.STALLED, obs.status());
        }
        assertFalse(activeTracker.isStalled());

        var unfueledTracker = new UsefulProgressTracker();
        boolean stalled = false;
        for (int age = 0; age <= 1400; age += 20) {
            var obs = unfueledTracker.observe(new Sample(age, pos, false, pos, false, null, 0, Map.of()));
            if (obs.status() == Status.STALLED) stalled = true;
        }
        assertTrue(stalled, "Fornalha sem combustível não pode mascarar estagnação");
    }

    @Test
    void combatInterruptionPausesMainMissionStallClock() {
        var tracker = new UsefulProgressTracker();
        BlockPos pos = new BlockPos(5, 64, 5);
        BlockPos target = new BlockPos(20, 64, 5);
        tracker.observe(moveSample(0, pos, target));
        for (int age = 20; age <= 1600; age += 20) {
            var obs = tracker.observe(new Sample(age, pos, true, target, false, null, 0, Map.of()));
            assertEquals(Status.PAUSED_INTERRUPTION, obs.status());
            assertEquals(0, obs.stalledTicks());
        }
        assertFalse(tracker.isStalled());
    }

    @Test
    void restartingSameBreakOnlyCountsBeyondPreviousBest() {
        var tracker = new UsefulProgressTracker();
        BlockPos block = new BlockPos(3, 1, 1);
        for (int age = 0; age <= 2400; age += 20) {
            BlockPos current = age % 40 == 0 ? block : null;
            tracker.observe(new Sample(age, BlockPos.ZERO, false, block, false,
                    current, current == null ? 0 : 25, Map.of()));
        }
        assertTrue(tracker.isStalled());
        var progress = tracker.observe(new Sample(2420, BlockPos.ZERO, false, block, false, block, 26, Map.of()));
        assertEquals(Status.RECOVERED, progress.status());
    }

    @Test
    void losingItemsOrChangingTargetsDoesNotRecover() {
        var tracker = new UsefulProgressTracker();
        tracker.observe(new Sample(0, BlockPos.ZERO, false, null, false, null, 0, Map.of(10, 2)));
        tracker.observe(new Sample(1200, BlockPos.ZERO, false, null, false, null, 0, Map.of(10, 1)));
        assertTrue(tracker.isStalled());
        tracker.observe(new Sample(1220, BlockPos.ZERO, false, null, false, null, 0, Map.of(20, 4)));
        assertTrue(tracker.isStalled());
    }
}
