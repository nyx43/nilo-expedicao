package com.player2.playerengine.tasks.movement;

import com.player2.playerengine.PlayerEngineController;
import com.player2.playerengine.tasks.base.Task;
import com.player2.playerengine.automaton.api.pathing.goals.Goal;
import com.player2.playerengine.util.baritone.GoalRetreat;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.monster.Skeleton;
import net.minecraft.world.phys.Vec3;

public class RunAwayFromHostilesTask extends CustomBaritoneGoalTask {
   private final double distanceToRun;
   private final boolean includeSkeletons;
   private final Entity shooter;
   private int retreatStarted;
   private Vec3 retreatOrigin;

   public static RunAwayFromHostilesTask fromShooter(double distance, Entity shooter) {
      return new RunAwayFromHostilesTask(distance, true, shooter);
   }

   public RunAwayFromHostilesTask(double distance, boolean includeSkeletons) {
      this(distance, includeSkeletons, null);
   }

   private RunAwayFromHostilesTask(double distance, boolean includeSkeletons, Entity shooter) {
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
      if (shooter == null || threat != shooter || retreatOrigin == null || !isActive() || stopped()) return false;
      var player = controller.getPlayer();
      return player.tickCount - retreatStarted < 20
         && player.position().subtract(retreatOrigin).horizontalDistanceSqr() < 16.0;
   }

   @Override
   protected void onStart() {
      super.onStart();
      retreatStarted = controller.getPlayer().tickCount;
      retreatOrigin = controller.getPlayer().position();
      cachedGoal = null;
      // A fuga não pode abrir o piso ou uma parede na direção de um precipício.
      var behaviour = controller.getBehaviour();
      behaviour.push();
      behaviour.avoidBlockPlacing(pos -> true);
      behaviour.avoidBlockBreaking(pos -> true);
   }

   @Override
   protected void onStop(Task interruptTask) {
      try {
         super.onStop(interruptTask);
      } finally {
         retreatOrigin = null;
         controller.getBehaviour().pop();
      }
   }

   private boolean includes(Entity mob) {
      return mob.isAlive() && (includeSkeletons || !(mob instanceof Skeleton));
   }

   @Override
   protected Goal newGoal(PlayerEngineController mod) {
      return new GoalRetreat(mod.getPlayer().blockPosition(), distanceToRun,
         mod.getEntityTracker().getHostiles().stream().filter(this::includes).map(Entity::position).toList());
   }

   @Override
   public boolean isFinished() {
      return controller.getEntityTracker().getHostiles().stream()
         .noneMatch(mob -> includes(mob) && mob.distanceToSqr(controller.getPlayer()) < distanceToRun * distanceToRun);
   }

   @Override
   protected Task onTick() {
      if (cachedGoal != null && cachedGoal.isInGoal(controller.getPlayer().blockPosition())) {
         cachedGoal = null;
      }
      return super.onTick();
   }

   @Override
   protected boolean isEqual(Task other) {
      return other instanceof RunAwayFromHostilesTask task && task.shooter == shooter
         && task.includeSkeletons == includeSkeletons && Math.abs(task.distanceToRun - distanceToRun) < 1.0;
   }

   @Override
   protected String toDebugString() {
      return "NIGERUNDAYOO, SUMOOKEYY! distance=" + this.distanceToRun + ", skeletons=" + this.includeSkeletons;
   }
}
