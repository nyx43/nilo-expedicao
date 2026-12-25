package com.player2.playerengine.util.baritone;

import com.player2.playerengine.PlayerEngineController;
import com.player2.playerengine.automaton.api.pathing.goals.Goal;
import com.player2.playerengine.util.helpers.ProjectileHelper;
import java.util.List;
import java.util.function.Supplier;
import net.minecraft.world.phys.Vec3;

public class GoalDodgeProjectiles implements Goal {
   private final Supplier<List<CachedProjectile>> projectiles;
   private final double distanceHorizontal;
   private final double distanceVertical;

   public GoalDodgeProjectiles(PlayerEngineController mod, double distanceHorizontal, double distanceVertical) {
      this(() -> mod.getEntityTracker().getProjectiles(), distanceHorizontal, distanceVertical);
   }

   GoalDodgeProjectiles(Supplier<List<CachedProjectile>> projectiles, double distanceHorizontal, double distanceVertical) {
      this.projectiles = projectiles;
      this.distanceHorizontal = distanceHorizontal;
      this.distanceVertical = distanceVertical;
   }

   @Override
   public boolean isInGoal(int x, int y, int z) {
      return risk(new Vec3(x + 0.5, y, z + 0.5), true) == 0;
   }

   @Override
   public double heuristic(int x, int y, int z) {
      return risk(new Vec3(x + 0.5, y, z + 0.5), false);
   }

   private double risk(Vec3 feet, boolean stopAtFirst) {
      double cost = 0;
      for (CachedProjectile shot : projectiles.get()) {
         ProjectileHelper.Approach approach = ProjectileHelper.predictThreat(shot, feet, distanceHorizontal, distanceVertical);
         if (approach != null) {
            if (stopAtFirst) return 1;
            // Safe nodes cost zero. Moving away from a trajectory must reduce the penalty.
            cost += distanceHorizontal - Math.sqrt(approach.horizontalSq());
         }
      }
      return cost;
   }
}
