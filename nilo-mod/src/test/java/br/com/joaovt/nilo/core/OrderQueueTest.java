package br.com.joaovt.nilo.core;

import br.com.joaovt.nilo.core.OrderQueue.Entry;
import java.util.List;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class OrderQueueTest {
    private final OrderQueue<String> queue = new OrderQueue<>();

    @Test void startsEmptyAndPreservesNullAndIndexGuards() {
        assertNull(queue.poll());
        queue.add("a");
        assertFalse(queue.add(null));
        assertFalse(queue.replace(0, null));
        for (int index : new int[]{-1, 1, Integer.MAX_VALUE}) {
            assertFalse(queue.replace(index, "b"));
            assertFalse(queue.toggle(index));
            assertFalse(queue.remove(index));
            assertFalse(queue.move(index, 0));
            assertFalse(queue.move(0, index));
        }
        assertEquals(List.of(new Entry<>("a", false)), queue.entries());
    }

    @Test void respectsCapacityAndReusesSpace() {
        for (int i = 0; i < OrderQueue.LIMIT; i++) assertTrue(queue.add("v" + i, i % 2 == 0));
        var full = queue.entries();
        assertFalse(queue.add("extra"));
        assertFalse(queue.add("extra", true));
        assertEquals(full, queue.entries());
        assertTrue(queue.remove(0));
        assertTrue(queue.add("extra"));
        queue.clear();
        queue.clear();
        assertEquals(0, queue.size());
        assertTrue(queue.add("new"));
    }

    @Test void equalValuesAreKeptAsIndependentEntries() {
        queue.add("a", true);
        queue.add("a");
        var before = queue.entries();
        assertEquals("a", queue.poll());
        assertNull(queue.poll());
        assertEquals(List.of(new Entry<>("a", true)), queue.entries());
        assertEquals(2, before.size());
        assertThrows(UnsupportedOperationException.class, before::clear);
        queue.toggle(0);
        assertEquals("a", queue.poll());
        assertNull(queue.poll());
    }

    @Test void fullLifecyclePreservesOrderAndPauseStates() {
        queue.add("a");
        queue.add("b", true);
        queue.add("c");
        queue.add("d", true);
        assertEquals("a", queue.poll());
        assertTrue(queue.move(1, 2));
        assertEquals(List.of(new Entry<>("b", true), new Entry<>("d", true), new Entry<>("c", false)),
                queue.entries());
        assertTrue(queue.replace(0, "B"));
        assertTrue(queue.toggle(1));
        assertEquals("d", queue.poll());
        assertTrue(queue.move(1, 0));
        assertTrue(queue.move(0, 0));
        assertEquals("c", queue.poll());
        assertEquals(new Entry<>("B", true), queue.get(0));
        assertNull(queue.poll());
        assertTrue(queue.remove(0));
        assertTrue(queue.entries().isEmpty());
    }
}
