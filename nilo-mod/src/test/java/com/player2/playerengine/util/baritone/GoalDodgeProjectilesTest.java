package com.player2.playerengine.util.baritone;

import static org.junit.jupiter.api.Assertions.*;

import com.player2.playerengine.util.helpers.ProjectileHelper;
import java.util.List;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.Test;

class GoalDodgeProjectilesTest {
    private static final Vec3 FEET = new Vec3(0, 65, 0);

    private static CachedProjectile arrow(Vec3 origin, Vec3 velocity) {
        var shot = new CachedProjectile();
        shot.position = origin;
        shot.velocity = velocity;
        shot.gravity = 0.05F;
        return shot;
    }

    private static GoalDodgeProjectiles goal(CachedProjectile shot) {
        return new GoalDodgeProjectiles(() -> List.of(shot), 2, 10);
    }

    @Test
    void pathsAndHeuristicsNeverReuseAnotherDestinationsHit() {
        for (int x : new int[]{4, 10}) {
            var goal = goal(arrow(FEET, new Vec3(2, 0, 0)));
            int other = 14 - x;
            assertFalse(goal.isInGoal(x, 65, 0));
            assertTrue(goal.isInGoal(other, 65, 3));
            assertFalse(goal.isInGoal(other, 65, 0));
            assertTrue(goal.heuristic(x, 65, 0) > goal.heuristic(x, 65, 1));
            assertEquals(0, goal.heuristic(x, 65, 3));
            assertFalse(goal.isInGoal(other, 65, 0));
        }
    }

    @Test
    void appliesVelocityBeforeDragAndGravity() {
        for (double vy : new double[]{1, -1}) {
            var shot = arrow(FEET, new Vec3(2, vy, 0));
            var hit = ProjectileHelper.calculateArrowClosestApproach(shot, FEET.add(2 + 2 * (double) 0.99F, 0, 0));
            assertEquals(65 + vy + vy * 0.99F - shot.gravity, hit.y, 1e-7);
        }
    }

    @Test
    void detectsTheSegmentCrossingThePlayerBetweenTicks() {
        var fast = arrow(new Vec3(-1, 66, 0), new Vec3(3, 0, 0));
        assertEquals(1.0 / 3, ProjectileHelper.predictThreat(fast, FEET, 2, 10).ticks(), 1e-7);
        assertFalse(goal(fast).isInGoal(0, 65, 0));
        assertFalse(goal(arrow(new Vec3(-6, 72, 0), new Vec3(1, -1, 0))).isInGoal(0, 65, 0));
    }

    @Test
    void verticalAndNearlyVerticalFallsAreFiniteAndLocalized() {
        for (double vx : new double[]{0, 1e-10, -1e-8}) {
            var shot = arrow(new Vec3(0, 70, 0), new Vec3(vx, -1, 0));
            var prediction = ProjectileHelper.predictThreat(shot, FEET, 2, 10);
            assertNotNull(prediction);
            assertTrue(Double.isFinite(prediction.point().lengthSqr()));
            assertTrue(Double.isFinite(prediction.ticks()) && prediction.ticks() > 0);
            assertFalse(goal(shot).isInGoal(0, 65, 0));
            assertTrue(goal(shot).isInGoal(5, 65, 0));
            assertEquals(0, goal(shot).heuristic(5, 65, 0));
        }
    }

    @Test
    void ignoresPastCrossingsAndHighOrLateralMisses() {
        assertTrue(goal(arrow(new Vec3(5, 66, 0), new Vec3(1, 0, 0))).isInGoal(0, 65, 0));
        assertTrue(goal(arrow(new Vec3(-4, 66, 3), new Vec3(2, 0, 0))).isInGoal(0, 65, 0));
        assertTrue(goal(arrow(new Vec3(-4, 73, 0), new Vec3(2, 0, 0))).isInGoal(0, 65, 0));
        assertTrue(goal(arrow(new Vec3(0, 63, 0), new Vec3(0, -1, 0))).isInGoal(0, 65, 0));
    }

    @Test
    void usesBlockCenterConsistentlyInPositiveAndNegativeCoordinates() {
        // Bloco (0, 65, 0) tem centro em (0.5, 65, 0.5). Flecha em z=2.1 está a 1.6 < 2.0 do corpo
        // (mas estaria a 2.1 >= 2.0 se avaliada pelo canto (0, 65, 0)).
        var nearPositive = goal(arrow(new Vec3(-4, 66, 2.1), new Vec3(2, 0, 0)));
        assertFalse(nearPositive.isInGoal(0, 65, 0));
        assertEquals(0.4, nearPositive.heuristic(0, 65, 0), 1e-6);

        // Em (-1, 65, -1), o centro é (-0.5, 65, -0.5); flechas simétricas em z=-2.1 e z=1.1 devem ter mesmo custo.
        var negSide = goal(arrow(new Vec3(-4, 66, -2.1), new Vec3(2, 0, 0)));
        var posSide = goal(arrow(new Vec3(-4, 66, 1.1), new Vec3(2, 0, 0)));
        assertFalse(negSide.isInGoal(-1, 65, -1));
        assertFalse(posSide.isInGoal(-1, 65, -1));
        assertEquals(negSide.heuristic(-1, 65, -1), posSide.heuristic(-1, 65, -1), 1e-6);
        assertEquals(0.4, negSide.heuristic(-1, 65, -1), 1e-6);
    }
}
