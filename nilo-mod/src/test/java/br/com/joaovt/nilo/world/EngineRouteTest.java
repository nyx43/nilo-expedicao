package br.com.joaovt.nilo.world;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.List;
import java.util.stream.IntStream;
import net.minecraft.core.BlockPos;
import org.junit.jupiter.api.Test;

class EngineRouteTest {
    @Test
    void drawsTheNextNodesFromTheCurrentMovementWithoutJumpingToDestination() {
        var path = IntStream.range(0, 90).mapToObj(x -> new BlockPos(x, 64, 0)).toList();

        assertEquals(path.subList(44, 72), EngineTask.visibleRoute(path, 44));
        assertEquals(path.subList(84, 90), EngineTask.visibleRoute(path, 84));
        assertEquals(List.of(), EngineTask.visibleRoute(List.of(), 0));
    }
}
