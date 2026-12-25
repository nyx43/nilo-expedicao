package com.player2.playerengine.tasks.movement;

import com.player2.playerengine.PlayerEngineController;
import com.player2.playerengine.tasks.base.Task;
import com.player2.playerengine.util.baritone.GoalRunAwayFromEntities;
import com.player2.playerengine.util.helpers.BaritoneHelper;
import com.player2.playerengine.automaton.api.pathing.goals.Goal;
import com.player2.playerengine.util.baritone.GoalRetreat;
import java.util.List;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.monster.Skeleton;

public class RunAwayFromHostilesTask extends CustomBaritoneGoalTask {
   private final double distanceToRun;
   private final boolean includeSkeletons;
   private final Entity shooter;
   private final boolean wallFallback;
   private int retreatStarted;
   private net.minecraft.world.phys.Vec3 retreatOrigin;

   public static RunAwayFromHostilesTask fromShooter(double distance, Entity shooter, boolean wallFallback) {
      return new RunAwayFromHostilesTask(distance, true, shooter, wallFallback);
   }

   public RunAwayFromHostilesTask(double distance, boolean includeSkeletons) {
      this(distance, includeSkeletons, null, false);
   }

   private RunAwayFromHostilesTask(double distance, boolean includeSkeletons, Entity shooter, boolean wallFallback) {
      this.wallFallback = wallFallback;
      this.shooter = shooter;
      this.distanceToRun = distance;
      this.includeSkeletons = includeSkeletons;
   }

   public RunAwayFromHostilesTask(double distance) {
      this(distance, false);
   }

   public boolean retreatingFromShooter() {
      return shooter != null && shooter.isAlive() && isActive() && !stopped()
         && shooter.distanceToSqr(controller.getPlayer()) < distanceToRun * distanceToRun
         && controller.getEntityTracker().getHostiles().contains(shooter);
   }

   public boolean startingRetreatFrom(Entity threat) {
      if (!wallFallback || shooter == null || threat != shooter || retreatOrigin == null || !isActive() || stopped()) return false;
      var player = controller.getPlayer();
      return player.tickCount - retreatStarted < 20
         && player.position().subtract(retreatOrigin).horizontalDistanceSqr() < 16.0;
   }

   @Override
   protected void onStart() {
      super.onStart();
      if (shooter != null) {
         retreatStarted = controller.getPlayer().tickCount;
         retreatOrigin = controller.getPlayer().position();
         cachedGoal = null;
         var behaviour = controller.getBehaviour();
         behaviour.push();
         behaviour.avoidBlockPlacing(pos -> true);
         behaviour.avoidBlockBreaking(pos -> true);
      }
   }

   @Override
   protected void onStop(Task interruptTask) {
      try {
         super.onStop(interruptTask);
      } finally {
         if (shooter != null) {
            retreatOrigin = null;
            controller.getBehaviour().pop();
         }
      }
   }

   @Override
   protected Goal newGoal(PlayerEngineController mod) {
      if (shooter != null) {
         // O cálculo de rota recebe somente as posições capturadas no servidor.
         return new GoalRetreat(mod.getPlayer().blockPosition(), distanceToRun,
            mod.getEntityTracker().getHostiles().stream().filter(Entity::isAlive).map(Entity::position).toList());
      }
      return new RunAwayFromHostilesTask.GoalRunAwayFromHostiles(mod, this.distanceToRun);
   }

   @Override
   public boolean isFinished() {
      if (shooter == null) return super.isFinished();
      // O fim de um trecho não equivale ao fim da fuga.
      return controller.getEntityTracker().getHostiles().stream()
         .noneMatch(mob -> mob.isAlive() && mob.distanceToSqr(controller.getPlayer()) < distanceToRun * distanceToRun);
   }

   @Override
   protected Task onTick() {
      if (shooter != null && cachedGoal != null && cachedGoal.isInGoal(controller.getPlayer().blockPosition())) {
         cachedGoal = null;
      }
      return super.onTick();
   }

   @Override
   protected boolean isEqual(Task other) {
      return other instanceof RunAwayFromHostilesTask task && task.shooter == shooter && task.wallFallback == wallFallback
         && task.includeSkeletons == includeSkeletons && Math.abs(task.distanceToRun - distanceToRun) < 1.0;
   }

   @Override
   protected String toDebugString() {
      return "NIGERUNDAYOO, SUMOOKEYY! distance=" + this.distanceToRun + ", skeletons=" + this.includeSkeletons;
   }

   private class GoalRunAwayFromHostiles extends GoalRunAwayFromEntities {
      public GoalRunAwayFromHostiles(PlayerEngineController mod, double distance) {
         super(mod, distance, false, 0.8);
      }

      @Override
      protected List<Entity> getEntities(PlayerEngineController mod) {
         Stream<LivingEntity> stream = mod.getEntityTracker().getHostiles().stream();
         synchronized (BaritoneHelper.MINECRAFT_LOCK) {
            if (!RunAwayFromHostilesTask.this.includeSkeletons) {
               stream = stream.filter(hostile -> !(hostile instanceof Skeleton));
            }

            return stream.collect(Collectors.toList());
         }
      }
   }
}
