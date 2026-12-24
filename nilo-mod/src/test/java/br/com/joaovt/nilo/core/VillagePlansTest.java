package br.com.joaovt.nilo.core;

import br.com.joaovt.nilo.core.VillagePlans.Model;
import br.com.joaovt.nilo.core.VillagePlans.Part;
import br.com.joaovt.nilo.core.VillagePlans.Step;
import java.util.List;
import java.util.stream.IntStream;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class VillagePlansTest {
    @Test
    void path() {
        var s = VillagePlans.steps(Model.PATH, 0);
        assertEquals(7, s.size());
        assertTrue(s.stream().allMatch(p -> p.part() == Part.OAK_SLAB && p.x() == 0 && p.y() == 0));
        assertEquals(IntStream.rangeClosed(-3, 3).boxed().toList(), s.stream().map(Step::z).toList());
        assertEquals(7, s.stream().map(p -> p.x() + "," + p.y() + "," + p.z()).distinct().count());
    }

    @Test
    void lights() {
        var s = VillagePlans.steps(Model.LIGHTS, 0);
        assertEquals(12, s.size());
        assertEquals(8, s.stream().filter(p -> p.part() == Part.FENCE).count());
        assertEquals(4, s.stream().filter(p -> p.part() == Part.TORCH).count());
        assertEquals(List.of(0, 0, 0, 0, 1, 1, 1, 1, 2, 2, 2, 2), s.stream().map(Step::y).toList());
        assertTrue(s.stream().allMatch(p -> Math.abs(p.x()) == 2 && Math.abs(p.z()) == 2));
        assertTrue(s.stream().filter(p -> p.part() == Part.TORCH).allMatch(p -> p.y() == 2));
        assertEquals(12, s.stream().map(p -> p.x() + "," + p.y() + "," + p.z()).distinct().count());
    }

    @Test
    void garden() {
        var s = VillagePlans.steps(Model.GARDEN, 0);
        assertEquals(24, s.size());
        assertTrue(s.stream().allMatch(p -> p.part() == Part.WHEAT_SEEDS && p.y() == 0
                && Math.abs(p.x()) <= 2 && Math.abs(p.z()) <= 2));
        assertTrue(s.stream().noneMatch(p -> p.x() == 0 && p.z() == 0));
        assertEquals(new Step(-2, 0, -2, Part.WHEAT_SEEDS), s.get(0));
        assertEquals(new Step(2, 0, 2, Part.WHEAT_SEEDS), s.get(23));
        assertEquals(24, s.stream().map(p -> p.x() + "," + p.y() + "," + p.z()).distinct().count());
    }

    @Test
    void rotations() {
        assertEquals(VillagePlans.steps(Model.PATH, 0), VillagePlans.steps(Model.PATH, 4));
        assertEquals(new Step(3, 0, 0, Part.OAK_SLAB), VillagePlans.steps(Model.PATH, 1).get(0));
        assertEquals(new Step(-3, 0, 0, Part.OAK_SLAB), VillagePlans.steps(Model.PATH, 1).get(6));
        assertEquals(new Step(3, 0, 0, Part.OAK_SLAB), VillagePlans.steps(Model.PATH, -3).get(0));
        for (Model m : Model.values()) {
            assertEquals(VillagePlans.steps(m, 1), VillagePlans.steps(m, -3));
            assertEquals(VillagePlans.steps(m, -1), VillagePlans.steps(m, 3));
            assertEquals(VillagePlans.steps(m, 2), VillagePlans.steps(m, -2));
            assertTrue(VillagePlans.steps(m, -1).stream().allMatch(p -> p.y() >= 0));
        }
        assertTrue(VillagePlans.steps(Model.GARDEN, 1).stream().noneMatch(p -> p.x() == 0 && p.z() == 0));
    }

    @Test
    void immutable() {
        var s = VillagePlans.steps(Model.PATH, 0);
        assertThrows(UnsupportedOperationException.class, () -> s.add(s.get(0)));
    }
}
