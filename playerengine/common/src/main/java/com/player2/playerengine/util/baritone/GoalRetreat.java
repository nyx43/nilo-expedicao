package com.player2.playerengine.util.baritone;

import com.player2.playerengine.automaton.api.pathing.goals.Goal;
import com.player2.playerengine.automaton.api.pathing.goals.GoalXZ;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.Vec3;

/** Um trecho de fuga horizontal. A navegação continua responsável pela segurança de cada passo. */
public final class GoalRetreat implements Goal {
   private static final double STEP = 4.0;
   private final List<Vec3> threats;
   private final double required;
   private final double costPerBlock;

   public GoalRetreat(BlockPos start, double distance, List<Vec3> threats) {
      this.threats = List.copyOf(threats);
      this.required = Math.min(distance, nearest(start.getX(), start.getZ()) + STEP);
      this.costPerBlock = GoalXZ.calculate(1, 0);
   }

   private double nearest(int x, int z) {
      double best = Double.POSITIVE_INFINITY;
      for (Vec3 pos : threats) {
         double dx = x + 0.5 - pos.x;
         double dz = z + 0.5 - pos.z;
         best = Math.min(best, dx * dx + dz * dz);
      }
      return Math.sqrt(best);
   }

   @Override
   public boolean isInGoal(int x, int y, int z) {
      return nearest(x, z) >= required;
   }

   @Override
   public double heuristic(int x, int y, int z) {
      return Math.max(0, required - nearest(x, z)) * costPerBlock;
   }
}
