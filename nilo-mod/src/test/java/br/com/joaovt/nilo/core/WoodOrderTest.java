package br.com.joaovt.nilo.core;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class WoodOrderTest {
    @Test void tenStacksCountActualLogsAcrossTrips() {
        var order = new WoodOrder(640, 0);
        for (int trip = 0; trip < 10; trip++) {
            assertEquals(64, order.nextGoal());
            for (int tree = 0; tree < 16; tree++) order = order.afterCut(4);
        }
        assertEquals(640, order.gathered());
        assertEquals(0, order.remaining());
        assertEquals(0, order.nextGoal());
    }

    @Test void secondTripBalanceAfterFirstTripPasses64() {
        var order = new WoodOrder(100, 63);
        order = order.afterCut(7);
        assertEquals(70, order.gathered());
        assertEquals(30, order.remaining());
        assertEquals(30, order.nextGoal());
        order = order.afterCut(4);
        assertEquals(74, order.gathered());
        assertEquals(26, order.remaining());
        assertEquals(26, order.nextGoal());
    }

    @Test void sevenLogTreeFinishesWhenOneIsMissingAndRejectsLaterCut() {
        var order = new WoodOrder(100, 99);
        assertEquals(1, order.remaining());
        var done = order.afterCut(7);
        assertEquals(106, done.gathered());
        assertEquals(0, done.remaining());
        assertEquals(0, done.nextGoal());
        assertThrows(IllegalArgumentException.class, () -> done.afterCut(4));
    }

    @Test void enforcesRequestedAndGatheredLimits() {
        assertThrows(IllegalArgumentException.class, () -> new WoodOrder(0, 0));
        assertThrows(IllegalArgumentException.class, () -> new WoodOrder(641, 0));
        assertThrows(IllegalArgumentException.class, () -> new WoodOrder(10, -1));
        assertThrows(IllegalArgumentException.class, () -> new WoodOrder(10, 10 + WoodOrder.MAX_TREE_LOGS));
        assertEquals(1, new WoodOrder(1, 0).remaining());
        var max = new WoodOrder(640, 646);
        assertEquals(640, max.requested());
        assertEquals(0, max.remaining());
        assertEquals(0, new WoodOrder(10, 16).remaining());
    }

    @Test void acceptsPartialCutsAndRejectsInvalidCounts() {
        var order = new WoodOrder(100, 0);
        assertThrows(IllegalArgumentException.class, () -> order.afterCut(0));
        assertThrows(IllegalArgumentException.class, () -> order.afterCut(WoodOrder.MAX_TREE_LOGS + 1));
        assertEquals(1, order.afterCut(1).gathered());
        assertEquals(0, new WoodOrder(640, 639).afterCut(WoodOrder.MAX_TREE_LOGS).remaining());
        assertEquals(7, order.afterCut(7).gathered());
        assertEquals(4, order.afterCut(4).gathered());
    }
}
