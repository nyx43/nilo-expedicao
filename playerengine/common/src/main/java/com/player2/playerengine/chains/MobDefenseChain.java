package com.player2.playerengine.chains;

import com.player2.playerengine.PlayerEngineController;
import com.player2.playerengine.automaton.api.IBaritone;
import com.player2.playerengine.automaton.api.utils.Rotation;
import com.player2.playerengine.automaton.api.utils.input.Input;
import com.player2.playerengine.automaton.behavior.PathingBehavior;
import com.player2.playerengine.control.KillAura;
import com.player2.playerengine.tasks.base.Task;
import com.player2.playerengine.tasks.base.TaskChain;
import com.player2.playerengine.tasks.base.TaskRunner;
import com.player2.playerengine.tasks.construction.ProjectileProtectionWallTask;
import com.player2.playerengine.tasks.construction.ProjectileWallPlanner;
import com.player2.playerengine.tasks.entity.KillEntitiesTask;
import com.player2.playerengine.tasks.movement.CustomBaritoneGoalTask;
import com.player2.playerengine.tasks.movement.DodgeProjectilesTask;
import com.player2.playerengine.tasks.movement.RunAwayFromCreepersTask;
import com.player2.playerengine.tasks.movement.RunAwayFromHostilesTask;
import com.player2.playerengine.tasks.speedrun.DragonBreathTracker;
import com.player2.playerengine.util.Debug;
import com.player2.playerengine.util.baritone.CachedProjectile;
import com.player2.playerengine.util.helpers.BaritoneHelper;
import com.player2.playerengine.util.helpers.EntityHelper;
import com.player2.playerengine.util.helpers.LookHelper;
import com.player2.playerengine.util.helpers.ProjectileHelper;
import com.player2.playerengine.util.helpers.ShieldHelper;
import com.player2.playerengine.util.helpers.StorageHelper;
import com.player2.playerengine.util.helpers.WorldHelper;
import com.player2.playerengine.util.slots.PlayerSlot;
import com.player2.playerengine.util.slots.Slot;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.ConcurrentModificationException;
import java.util.List;
import java.util.Optional;
import net.minecraft.core.BlockPos;
import net.minecraft.world.Difficulty;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.boss.wither.WitherBoss;
import net.minecraft.world.entity.monster.Blaze;
import net.minecraft.world.entity.monster.CaveSpider;
import net.minecraft.world.entity.monster.Creeper;
import net.minecraft.world.entity.monster.Drowned;
import net.minecraft.world.entity.monster.EnderMan;
import net.minecraft.world.entity.monster.Ghast;
import net.minecraft.world.entity.monster.MagmaCube;
import net.minecraft.world.entity.monster.Pillager;
import net.minecraft.world.entity.monster.Skeleton;
import net.minecraft.world.entity.monster.Slime;
import net.minecraft.world.entity.monster.Stray;
import net.minecraft.world.entity.monster.Vindicator;
import net.minecraft.world.entity.monster.Witch;
import net.minecraft.world.entity.monster.WitherSkeleton;
import net.minecraft.world.entity.monster.Zoglin;
import net.minecraft.world.entity.monster.hoglin.Hoglin;
import net.minecraft.world.entity.monster.piglin.Piglin;
import net.minecraft.world.entity.monster.piglin.PiglinBrute;
import net.minecraft.world.entity.monster.warden.Warden;
import net.minecraft.world.entity.projectile.LargeFireball;
import net.minecraft.world.entity.projectile.ThrownPotion;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.TieredItem;
import net.minecraft.world.level.block.BaseFireBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.phys.Vec3;

/**
 * Cadeia de defesa com separação local entre observar/propor (getPriority, sem comandos físicos)
 * e validar/executar/confirmar/atualizar estado (onTick / onTaskFinish / onInterrupt).
 */
public class MobDefenseChain extends SingleTaskChain {
   private static final double DANGER_KEEP_DISTANCE = 30.0;
   private static final double CREEPER_KEEP_DISTANCE = 10.0;
   private static final double SAFE_KEEP_DISTANCE = 8.0;
   private static final int WALL_ABORT_BACKOFF_TICKS = 30;
   private static final List<Class<? extends Entity>> ignoredMobs = List.of(
      Warden.class,
      WitherBoss.class,
      EnderMan.class,
      Blaze.class,
      WitherSkeleton.class,
      Hoglin.class,
      Zoglin.class,
      PiglinBrute.class,
      Vindicator.class,
      MagmaCube.class
   );

   private enum DefenseAction {
      NONE,
      SHIELD_CREEPER,
      SHIELD_PROJECTILE,
      WALL_PROJECTILE,
      DODGE_PROJECTILE,
      RUN_AWAY_CREEPER,
      RUN_AWAY_HOSTILES,
      RETREAT_FROM_SHOOTER,
      KILL_HOSTILE,
      PUT_OUT_FIRE,
      FORCE_FIELD_ONLY
   }

   private record DefenseProposal(
      DefenseAction action,
      float priority,
      String trigger,
      String projectileInfo,
      String proposedTaskName,
      Vec3 lookTarget,
      BlockPos fireBlock,
      Entity targetEntity,
      boolean runAwayIncludeSkeletons,
      boolean funky,
      boolean allowForceField
   ) {
      static DefenseProposal none() {
         return new DefenseProposal(DefenseAction.NONE, Float.NEGATIVE_INFINITY, "-", "-", "-", null, null, null, true, false, false);
      }
   }

   private boolean shielding = false;
   private final DragonBreathTracker dragonBreathTracker = new DragonBreathTracker();
   private final KillAura killAura = new KillAura();
   private Entity targetEntity;
   private boolean doingFunkyStuff = false;
   private boolean wasPuttingOutFire = false;
   private CustomBaritoneGoalTask runAwayTask;
   private float prevHealth = 20.0F;
   private boolean needsChangeOnAttack = false;
   private Entity lockedOnEntity = null;
   private float cachedLastPriority;
   private String lastDefenseTrigger = "-";
   private String lastProjectileInfo = "-";
   private DefenseProposal pendingProposal = DefenseProposal.none();
   private int wallBackoffUntilTick = -1;
   private BlockPos wallBackoffPos = null;
   private String lastWallAbortReason = "-";

   public String getLastDefenseTrigger() {
      return this.lastDefenseTrigger;
   }

   public String getLastProjectileInfo() {
      return this.lastProjectileInfo;
   }

   public String getLastWallAbortReason() {
      return this.lastWallAbortReason;
   }

   public MobDefenseChain(TaskRunner runner) {
      super(runner);
   }

   public static double getCreeperSafety(Vec3 pos, Creeper creeper) {
      double distance = creeper.distanceToSqr(pos);
      float fuse = creeper.getSwelling(1.0F);
      return fuse <= 0.001F ? distance : distance * 0.2;
   }

   private void startShielding(PlayerEngineController mod) {
      if (!ShieldHelper.raiseShield(mod)) {
         return;
      }
      this.shielding = true;
      ((PathingBehavior)mod.getBaritone().getPathingBehavior()).requestPause();
      mod.getExtraBaritoneSettings().setInteractionPaused(this, true);
   }

   private static int getDangerousnessScore(List<LivingEntity> toDealWithList) {
      int numberOfProblematicEntities = toDealWithList.size();

      for (LivingEntity toDealWith : toDealWithList) {
         if (toDealWith instanceof EnderMan || toDealWith instanceof Slime || toDealWith instanceof Blaze) {
            numberOfProblematicEntities++;
         } else if (toDealWith instanceof Drowned && (toDealWith.getMainHandItem().is(Items.TRIDENT) || toDealWith.getOffhandItem().is(Items.TRIDENT))) {
            numberOfProblematicEntities += 5;
         }
      }

      return numberOfProblematicEntities;
   }

   /**
    * Fase 1 e 2 (Observar -> Propor): avaliação pura de prioridade, sem executar comandos físicos,
    * sem gastar itens e sem substituir ou encerrar prematuramente a tarefa atual antes da escolha do TaskRunner.
    */
   @Override
   public float getPriority() {
      this.pendingProposal = DefenseProposal.none();
      this.lastDefenseTrigger = "-";
      this.lastProjectileInfo = "-";
      if (!this.controller.getShouldDefendFromHostiles() || !PlayerEngineController.inGame()) {
         return Float.NEGATIVE_INFINITY;
      }
      PlayerEngineController mod = this.controller;
      if (!mod.getModSettings().isMobDefense() || mod.getWorld().getDifficulty() == Difficulty.PEACEFUL) {
         return Float.NEGATIVE_INFINITY;
      }

      DefenseProposal proposal = this.observeAndPropose(mod);
      this.pendingProposal = proposal;
      this.lastDefenseTrigger = proposal.trigger();
      this.lastProjectileInfo = proposal.projectileInfo();
      this.setLastProposedTask(proposal.proposedTaskName());
      this.cachedLastPriority = proposal.action() == DefenseAction.NONE ? Float.NEGATIVE_INFINITY : proposal.priority();
      return this.cachedLastPriority;
   }

   private DefenseProposal observeAndPropose(PlayerEngineController mod) {
      LivingEntity player = mod.getPlayer();
      if (player == null) {
         return DefenseProposal.none();
      }
      BlockPos fireBlock = this.isInsideFireAndOnFire(mod);

      Optional<Entity> universallyDangerous = this.getUniversallyDangerousMob(mod);
      boolean retreat = player.getHealth() <= 10.0F
         && (universallyDangerous.isPresent() || (mod.getFoodChain().missionSurvivalEnabled()
            && mod.getEntityTracker().getHostiles().stream().anyMatch(mob ->
               mob.isAlive() && mob.distanceToSqr(mod.getEntity()) < 64
                  && LookHelper.seesPlayer(mob, player, 8))));
      if (retreat) {
         return new DefenseProposal(
            DefenseAction.RUN_AWAY_HOSTILES, 70.0F, "retreat_low_hp", "-",
            RunAwayFromHostilesTask.class.getSimpleName(), null, fireBlock, null, true, false, false
         );
      }

      Creeper blowingUp = this.getClosestFusingCreeper(mod);
      if (blowingUp != null && blowingUp.distanceTo(mod.getEntity()) <= 16.0F) {
         boolean shouldRunFromCreeper = mod.getFoodChain().needsToEat() && !(player.getHealth() < 9.0F)
            || !hasShield(mod)
            || mod.getEntityTracker().entityFound(ThrownPotion.class)
            || !mod.getBaritone().getPathingBehavior().isSafeToCancel()
            || !(blowingUp.getSwelling(blowingUp.getSwellDir()) > 0.5);
         if (shouldRunFromCreeper) {
            return new DefenseProposal(
               DefenseAction.RUN_AWAY_CREEPER, 50.0F + blowingUp.getSwelling(1.0F) * 50.0F, "creeper_run", "-",
               RunAwayFromCreepersTask.class.getSimpleName(), null, fireBlock, null, true, true, false
            );
         }
         return new DefenseProposal(
            DefenseAction.SHIELD_CREEPER, 65.0F, "creeper_shield", "-",
            "-", blowingUp.getEyePosition(), fireBlock, null, true, false, false
         );
      }

      Optional<ProjectileWallPlanner.ProjectileThreat> projThreatOpt = ProjectileWallPlanner.observeThreat(mod, this.mainTask instanceof ProjectileProtectionWallTask);
      boolean hasGhastBall = this.hasCloseGhastFireball(mod);
      if (projThreatOpt.isPresent()) {
         ProjectileWallPlanner.ProjectileThreat threat = projThreatOpt.get();
         if (mod.getModSettings().isDodgeProjectiles()
            && hasShield(mod)
            && mod.getBaritone().getPathingBehavior().isSafeToCancel()
            && !mod.getEntityTracker().entityFound(ThrownPotion.class)) {
            Vec3 aimAt = threat.projectileInFlight() ? threat.origin().add(0.0, 0.3, 0.0) : threat.origin();
            return new DefenseProposal(
               DefenseAction.SHIELD_PROJECTILE, 60.0F, "shield_projectile", threat.label(),
               "-", aimAt, fireBlock, null, true, false, false
            );
         }
      }

      if (mod.getFoodChain().needsToEat()
         || mod.getMLGBucketChain().isFalling(mod)
         || !mod.getMLGBucketChain().doneMLG()
         || mod.getMLGBucketChain().isChorusFruiting()) {
         if (fireBlock != null) {
            return new DefenseProposal(DefenseAction.PUT_OUT_FIRE, 60.0F, "put_out_fire", "-", "-", null, fireBlock, null, true, false, false);
         }
         return DefenseProposal.none();
      }

      if (projThreatOpt.isPresent() && player.getHealth() <= 10.0F && !hasShield(mod)) {
         ProjectileWallPlanner.ProjectileThreat threat = projThreatOpt.get();
         if (mod.getModSettings().isDodgeProjectiles()) {
            // Ao dar o primeiro passo, a posição anterior pode virar um apoio de parede.
            // Não interromper a saída por isso. Um tiro em voo continua tendo prioridade.
            if (!threat.projectileInFlight() && this.mainTask instanceof RunAwayFromHostilesTask retreatTask
                  && retreatTask.startingRetreatFrom(threat.sourceEntity())) {
               return new DefenseProposal(
                  DefenseAction.RETREAT_FROM_SHOOTER, 70.0F, "continue_shooter_retreat", threat.label(),
                  RunAwayFromHostilesTask.class.getSimpleName(), null, fireBlock, threat.sourceEntity(), true, false, false
               );
            }
            boolean wallInBackoff = this.isWallInBackoff(player);
            ProjectileWallPlanner.WallPlan wallPlan = wallInBackoff
               ? ProjectileWallPlanner.WallPlan.infeasible("backoff_" + this.lastWallAbortReason)
               : ProjectileWallPlanner.planWall(mod, threat);

            if (wallPlan.alreadyCovered()) {
               // Já está coberto por bloco sólido na linha de tiro; não cria nova parede.
            } else if (wallPlan.viable()) {
               return new DefenseProposal(
                  DefenseAction.WALL_PROJECTILE, 65.0F, "wall_projectile", threat.label(),
                  ProjectileProtectionWallTask.class.getSimpleName(), null, fireBlock, null, true, true, false
               );
            } else if (threat.projectileInFlight()) {
               return new DefenseProposal(
                  DefenseAction.DODGE_PROJECTILE, 65.0F, "wall_fallback_dodge_" + wallPlan.failReason(), threat.label(),
                  DodgeProjectilesTask.class.getSimpleName(), null, fireBlock, null, true, true, false
               );
            } else {
               return new DefenseProposal(
                  DefenseAction.RETREAT_FROM_SHOOTER, 70.0F, "wall_fallback_flee_" + wallPlan.failReason(), threat.label(),
                  RunAwayFromHostilesTask.class.getSimpleName(), null, fireBlock, threat.sourceEntity(), true, false, false
               );
            }
         }
      }

      if (this.isInDanger(mod)
         && !this.escapeDragonBreath(mod)
         && !mod.getFoodChain().isShouldStop()
         && (this.targetEntity == null || WorldHelper.isSurroundedByHostiles(mod))) {
         return new DefenseProposal(
            DefenseAction.RUN_AWAY_HOSTILES, 70.0F, "in_danger_run_away", "-",
            RunAwayFromHostilesTask.class.getSimpleName(), null, fireBlock, null, true, false, true
         );
      }

      if (mod.getModSettings().shouldDealWithAnnoyingHostiles()) {
         List<LivingEntity> toDealWithList = this.findAnnoyingHostiles(mod);
         if (!toDealWithList.isEmpty()) {
            TieredItem bestWeapon = getBestWeapon(mod);
            int armor = player.getArmorValue();
            float damage = bestWeapon == null ? 0.0F : bestWeapon.getTier().getAttackDamageBonus() + 1.0F;
            int shield = hasShield(mod) && bestWeapon != null ? 3 : 0;
            int canDealWith = (int)Math.ceil(armor * 3.6 / 20.0 + damage * 0.8 + shield);
            if (canDealWith < getDangerousnessScore(toDealWithList) && !this.needsChangeOnAttack) {
               return new DefenseProposal(
                  DefenseAction.RUN_AWAY_HOSTILES, 80.0F, "run_away_annoying", "-",
                  RunAwayFromHostilesTask.class.getSimpleName(), null, fireBlock, null, true, false, true
               );
            }
            Entity toKill = toDealWithList.get(0);
            return new DefenseProposal(
               DefenseAction.KILL_HOSTILE, 65.0F, "kill_annoying", "-",
               KillEntitiesTask.class.getSimpleName(), null, fireBlock, toKill, true, false, true
            );
         }
      }

      if (this.runAwayTask != null && this.runAwayTask.controller == mod && !this.runAwayTask.isFinished() && !this.runAwayTask.stopped()) {
         float keepPriority = this.cachedLastPriority > 0.0F ? this.cachedLastPriority : 70.0F;
         return new DefenseProposal(
            DefenseAction.RUN_AWAY_HOSTILES, keepPriority, "continue_run_away", "-",
            this.runAwayTask.getClass().getSimpleName(), null, fireBlock, null, true, false, true
         );
      }

      if (this.needsChangeOnAttack && this.lockedOnEntity != null && this.lockedOnEntity.isAlive()) {
         return new DefenseProposal(
            DefenseAction.KILL_HOSTILE, 65.0F, "continue_kill", "-",
            KillEntitiesTask.class.getSimpleName(), null, fireBlock, this.lockedOnEntity, true, false, true
         );
      }

      if (fireBlock != null) {
         return new DefenseProposal(DefenseAction.PUT_OUT_FIRE, 60.0F, "put_out_fire", "-", "-", null, fireBlock, null, true, false, false);
      }
      if (hasGhastBall) {
         return new DefenseProposal(DefenseAction.FORCE_FIELD_ONLY, 65.0F, "deflect_fireball", "LargeFireball", "-", null, null, null, true, false, true);
      }

      return DefenseProposal.none();
   }

   /**
    * Fases 4, 5, 6 e 7 (Validar -> Executar -> Confirmar -> Atualizar estado):
    * só roda quando MobDefenseChain efetivamente vence o TaskRunner.
    */
   @Override
   protected void onTick() {
      PlayerEngineController mod = this.controller;
      if (mod == null || mod.getPlayer() == null) {
         return;
      }
      if (this.needsChangeOnAttack && (mod.getPlayer().getHealth() < this.prevHealth || this.killAura.attackedLastTick)) {
         this.needsChangeOnAttack = false;
      }

      DefenseProposal proposal = this.pendingProposal;
      if (proposal == null || proposal.action() == DefenseAction.NONE) {
         this.releaseFireControl(mod);
         this.releaseShields(mod);
         this.prevHealth = mod.getPlayer().getHealth();
         return;
      }

      // Só a cadeia escolhida pode encerrar a espera após um veto de construção.
      if (this.wallBackoffPos != null && !this.isWallInBackoff(mod.getPlayer())) {
         this.wallBackoffUntilTick = -1;
         this.wallBackoffPos = null;
      }

      // Se a tarefa anteriormente instalada já terminou ou parou, limpa antes de aplicar a nova proposta.
      if (this.mainTask != null && (this.mainTask.stopped() || (this.mainTask.controller != null && this.mainTask.isFinished()))) {
         this.onTaskFinish(mod);
      }

      if (proposal.fireBlock() != null) {
         this.putOutFire(mod, proposal.fireBlock());
         this.wasPuttingOutFire = true;
      } else {
         this.releaseFireControl(mod);
      }

      if (proposal.action() == DefenseAction.SHIELD_CREEPER || proposal.action() == DefenseAction.SHIELD_PROJECTILE) {
         this.doingFunkyStuff = false;
         this.killAura.stopShielding(mod);
         if (this.mainTask != null) {
            this.setTask(null);
         }
         if (proposal.lookTarget() != null) {
            LookHelper.lookAt(mod, proposal.lookTarget());
         }
         ItemStack shieldSlot = StorageHelper.getItemStackInSlot(PlayerSlot.getOffhandSlot(mod.getInventory()));
         if (shieldSlot.getItem() != Items.SHIELD) {
            mod.getSlotHandler().forceEquipItemToOffhand(Items.SHIELD);
         } else {
            this.startShielding(mod);
         }
         this.prevHealth = mod.getPlayer().getHealth();
         return;
      }

      this.stopShielding(mod);

      if (proposal.allowForceField()) {
         this.doForceField(mod);
      } else {
         this.killAura.stopShielding(mod);
      }

      this.doingFunkyStuff = proposal.funky();
      switch (proposal.action()) {
         case WALL_PROJECTILE -> {
            this.runAwayTask = null;
            this.setTask(new ProjectileProtectionWallTask(mod));
         }
         case DODGE_PROJECTILE -> {
            DodgeProjectilesTask dodge = new DodgeProjectilesTask(ProjectileHelper.DODGE_RADIUS, ProjectileHelper.DODGE_HEIGHT);
            dodge.controller = mod;
            this.setTask(dodge);
            this.runAwayTask = this.mainTask instanceof CustomBaritoneGoalTask active ? active : null;
         }
         case RUN_AWAY_CREEPER -> {
            RunAwayFromCreepersTask runCreeper = new RunAwayFromCreepersTask(CREEPER_KEEP_DISTANCE);
            runCreeper.controller = mod;
            this.setTask(runCreeper);
            this.runAwayTask = this.mainTask instanceof CustomBaritoneGoalTask active ? active : null;
         }
         case RUN_AWAY_HOSTILES, RETREAT_FROM_SHOOTER -> {
            // Sair do raio de planejamento da parede muda o gatilho, mas ainda é a mesma fuga.
            if (proposal.action() == DefenseAction.RUN_AWAY_HOSTILES && proposal.runAwayIncludeSkeletons()
                  && this.mainTask instanceof RunAwayFromHostilesTask active && active.retreatingFromShooter()) {
               this.setTask(active);
            } else if ("continue_run_away".equals(proposal.trigger()) && this.runAwayTask != null && !this.runAwayTask.isFinished()) {
               this.setTask(this.runAwayTask);
            } else {
               boolean wallFallback = proposal.action() == DefenseAction.RETREAT_FROM_SHOOTER;
               // A defesa pode ordenar fuga antes que o esqueleto comece a puxar o arco.
               // Nesse caso a rota é horizontal, mas a primeira avaliação de parede continua livre.
               Entity archer = wallFallback ? proposal.targetEntity() : null;
               if (!wallFallback && proposal.runAwayIncludeSkeletons() && mod.getPlayer().getHealth() <= 10.0F) {
                  archer = mod.getEntityTracker().getHostiles().stream()
                     .filter(mob -> mob instanceof Skeleton && mob.isAlive() && mob.isHolding(Items.BOW)
                        && mob.closerThan(mod.getPlayer(), DANGER_KEEP_DISTANCE))
                     .min(Comparator.comparingDouble(mob -> mob.distanceToSqr(mod.getPlayer()))).orElse(null);
               }
               RunAwayFromHostilesTask runHostiles = archer != null
                  ? RunAwayFromHostilesTask.fromShooter(DANGER_KEEP_DISTANCE, archer, wallFallback)
                  : new RunAwayFromHostilesTask(DANGER_KEEP_DISTANCE, proposal.runAwayIncludeSkeletons());
               runHostiles.controller = mod;
               this.setTask(runHostiles);
            }
            this.runAwayTask = this.mainTask instanceof CustomBaritoneGoalTask active ? active : null;
         }
         case KILL_HOSTILE -> {
            if (!(this.mainTask instanceof KillEntitiesTask)) {
               this.needsChangeOnAttack = true;
            }
            this.runAwayTask = null;
            this.lockedOnEntity = proposal.targetEntity();
            if (this.lockedOnEntity != null) {
               this.setTask(new KillEntitiesTask(this.lockedOnEntity.getClass()));
            }
         }
         case PUT_OUT_FIRE, FORCE_FIELD_ONLY, NONE -> {
            // Ação direta concluída acima; não instala nova tarefa se não houver.
         }
         default -> {
         }
      }

      super.onTick();

      // Registra imediatamente o backoff se a parede abortou neste tick, sem limpar mainTask antes do TaskRunner ler o diagnóstico.
      if (this.mainTask instanceof ProjectileProtectionWallTask wall && wall.didAbort()) {
         this.recordWallAbort(mod, wall);
      }
      this.prevHealth = mod.getPlayer().getHealth();
   }

   private void recordWallAbort(PlayerEngineController mod, ProjectileProtectionWallTask wall) {
      this.lastWallAbortReason = wall.getAbortReason();
      if (mod != null && mod.getPlayer() != null) {
         this.wallBackoffUntilTick = mod.getPlayer().tickCount + WALL_ABORT_BACKOFF_TICKS;
         this.wallBackoffPos = mod.getPlayer().blockPosition().immutable();
      }
   }

   private boolean isWallInBackoff(LivingEntity player) {
      return player != null && player.tickCount < this.wallBackoffUntilTick
         && this.wallBackoffPos != null && player.blockPosition().distSqr(this.wallBackoffPos) < 9.0;
   }

   private boolean hasCloseGhastFireball(PlayerEngineController mod) {
      LivingEntity player = mod.getPlayer();
      if (player == null) {
         return false;
      }
      for (CachedProjectile projectile : mod.getEntityTracker().getProjectiles()) {
         if (projectile != null && projectile.projectileType == LargeFireball.class
            && projectile.position.distanceToSqr(player.position()) < 150.0) {
            return true;
         }
      }
      return false;
   }

   private List<LivingEntity> findAnnoyingHostiles(PlayerEngineController mod) {
      List<LivingEntity> hostiles = mod.getEntityTracker().getHostiles();
      List<LivingEntity> toDealWithList = new ArrayList<>();
      LivingEntity player = mod.getPlayer();
      synchronized (BaritoneHelper.MINECRAFT_LOCK) {
         for (LivingEntity hostile : hostiles) {
            if (hostile == null || hostile == mod.getEntity() || !hostile.isAlive()) {
               continue;
            }
            boolean isRangedOrPoisonous = hostile instanceof Skeleton
               || hostile instanceof Witch
               || hostile instanceof Pillager
               || hostile instanceof Piglin
               || hostile instanceof Stray
               || hostile instanceof CaveSpider;
            int annoyingRange = 10;
            if (isRangedOrPoisonous) {
               annoyingRange = hasShield(mod) ? 20 : 35;
            }
            if (hostile.closerThan(player, annoyingRange) && LookHelper.seesPlayer(hostile, player, annoyingRange)) {
               boolean isIgnored = false;
               for (Class<? extends Entity> ignored : ignoredMobs) {
                  if (ignored.isInstance(hostile)) {
                     isIgnored = true;
                     break;
                  }
               }
               if (!isIgnored || player.getHealth() <= 10.0F) {
                  toDealWithList.add(hostile);
               }
            }
         }
      }
      toDealWithList.sort(Comparator.comparingDouble(entity -> player.distanceTo(entity)));
      return toDealWithList;
   }

   private void stopShielding(PlayerEngineController mod) {
      if (this.shielding) {
         ShieldHelper.lowerShield(mod);
         mod.getExtraBaritoneSettings().setInteractionPaused(this, false);
         this.shielding = false;
      }
   }

   private void releaseFireControl(PlayerEngineController mod) {
      if (this.wasPuttingOutFire && mod != null) {
         mod.getBaritone().getInputOverrideHandler().setInputForceState(Input.CLICK_LEFT, false);
         this.wasPuttingOutFire = false;
      }
   }

   public void releaseShields(PlayerEngineController mod) {
      this.killAura.stopShielding(mod);
      this.stopShielding(mod);
   }

   public boolean isShielding() {
      return this.shielding || this.killAura.isShielding();
   }

   private boolean escapeDragonBreath(PlayerEngineController mod) {
      this.dragonBreathTracker.updateBreath(mod);
      for (BlockPos playerIn : WorldHelper.getBlocksTouchingPlayer(mod.getPlayer())) {
         if (this.dragonBreathTracker.isTouchingDragonBreath(playerIn)) {
            return true;
         }
      }
      return false;
   }

   private static boolean hasShield(PlayerEngineController mod) {
      return mod.getItemStorage().hasItem(Items.SHIELD) || mod.getItemStorage().hasItemInOffhand(mod, Items.SHIELD);
   }

   public static TieredItem getBestWeapon(PlayerEngineController mod) {
      Item[] WEAPONS = new Item[]{
         Items.NETHERITE_SWORD,
         Items.NETHERITE_AXE,
         Items.DIAMOND_SWORD,
         Items.DIAMOND_AXE,
         Items.IRON_SWORD,
         Items.IRON_AXE,
         Items.GOLDEN_SWORD,
         Items.GOLDEN_AXE,
         Items.STONE_SWORD,
         Items.STONE_AXE,
         Items.WOODEN_SWORD,
         Items.WOODEN_AXE
      };
      for (Item item : WEAPONS) {
         if (mod.getItemStorage().hasItem(item)) {
            return (TieredItem)item;
         }
      }
      return null;
   }

   private BlockPos isInsideFireAndOnFire(PlayerEngineController mod) {
      if (!mod.getPlayer().isOnFire()) {
         return null;
      }
      BlockPos p = mod.getPlayer().blockPosition();
      BlockPos[] toCheck = new BlockPos[]{
         p, p.offset(1, 0, 0), p.offset(1, 0, -1), p.offset(0, 0, -1),
         p.offset(-1, 0, -1), p.offset(-1, 0, 0), p.offset(-1, 0, 1), p.offset(0, 0, 1), p.offset(1, 0, 1)
      };
      for (BlockPos check : toCheck) {
         Block b = mod.getWorld().getBlockState(check).getBlock();
         if (b instanceof BaseFireBlock) {
            return check;
         }
      }
      return null;
   }

   private void putOutFire(PlayerEngineController mod, BlockPos pos) {
      Optional<Rotation> reach = LookHelper.getReach(mod, pos);
      if (reach.isPresent()) {
         IBaritone b = mod.getBaritone();
         if (LookHelper.isLookingAt(mod, pos)) {
            ((PathingBehavior)b.getPathingBehavior()).requestPause();
            b.getInputOverrideHandler().setInputForceState(Input.CLICK_LEFT, true);
            return;
         }
         LookHelper.lookAt(this.controller, reach.get());
      }
   }

   private void doForceField(PlayerEngineController mod) {
      this.killAura.tickStart();
      List<Entity> entities = mod.getEntityTracker().getCloseEntities();
      try {
         for (Entity entity : entities) {
            if (entity != mod.getPlayer() && !mod.getBehaviour().shouldExcludeFromForcefield(entity)) {
               boolean shouldForce = false;
               if (entity instanceof Mob) {
                  if (EntityHelper.isProbablyHostileToPlayer(mod, entity) && LookHelper.seesPlayer(entity, mod.getPlayer(), 10.0)) {
                     shouldForce = true;
                  }
               } else if (entity instanceof LargeFireball) {
                  shouldForce = true;
               }
               if (shouldForce) {
                  this.killAura.applyAura(entity);
               }
            }
         }
      } catch (Exception var6) {
         var6.printStackTrace();
      }
      this.killAura.tickEnd(mod);
   }

   private Creeper getClosestFusingCreeper(PlayerEngineController mod) {
      double worstSafety = Double.POSITIVE_INFINITY;
      Creeper target = null;
      try {
         for (Creeper creeper : mod.getEntityTracker().getTrackedEntities(Creeper.class)) {
            if (creeper != null && !(creeper.getSwelling(1.0F) < 0.04)) {
               double safety = getCreeperSafety(mod.getPlayer().position(), creeper);
               if (safety < worstSafety) {
                  worstSafety = safety;
                  target = creeper;
               }
            }
         }
         return target;
      } catch (ArrayIndexOutOfBoundsException | NullPointerException | ConcurrentModificationException var10) {
         Debug.logWarning("Weird Exception caught and ignored while scanning for creepers: " + var10.getMessage());
         return target;
      }
   }

   private Optional<Entity> getUniversallyDangerousMob(PlayerEngineController mod) {
      Class<?>[] dangerousMobs = new Class[]{
         Warden.class, WitherBoss.class, WitherSkeleton.class, Hoglin.class, Zoglin.class, PiglinBrute.class, Vindicator.class
      };
      double range = 6.0;
      for (Class<?> dangerous : dangerousMobs) {
         Optional<Entity> entity = mod.getEntityTracker().getClosestEntity(dangerous);
         if (entity.isPresent() && entity.get().distanceToSqr(mod.getPlayer()) < range * range && EntityHelper.isAngryAtPlayer(mod, entity.get())) {
            return entity;
         }
      }
      return Optional.empty();
   }

   private boolean isInDanger(PlayerEngineController mod) {
      boolean witchNearby = mod.getEntityTracker().entityFound(Witch.class);
      double safeKeepDistance = 8.0;
      float health = mod.getPlayer().getHealth();
      if (health <= 10.0F && witchNearby) {
         safeKeepDistance = 30.0;
      }
      if (mod.getPlayer().hasEffect(MobEffects.WITHER) || mod.getPlayer().hasEffect(MobEffects.POISON) && witchNearby) {
         safeKeepDistance = 30.0;
      }
      if (WorldHelper.isVulnerable(mod.getPlayer())) {
         try {
            LivingEntity player = mod.getPlayer();
            List<LivingEntity> hostiles = mod.getEntityTracker().getHostiles();
            synchronized (BaritoneHelper.MINECRAFT_LOCK) {
               for (Entity entity : hostiles) {
                  if (entity.closerThan(player, safeKeepDistance)
                     && !mod.getBehaviour().shouldExcludeFromForcefield(entity)
                     && EntityHelper.isAngryAtPlayer(mod, entity)
                     && entity != mod.getPlayer()) {
                     return true;
                  }
               }
            }
         } catch (Exception var13) {
            Debug.logWarning("Weird multithread exception. Will fix later. " + var13.getMessage());
         }
      }
      return false;
   }

   public void setTargetEntity(Entity entity) {
      this.targetEntity = entity;
   }

   public void resetTargetEntity() {
      this.targetEntity = null;
   }

   public void setForceFieldRange(double range) {
      this.killAura.setRange(range);
   }

   public void resetForceField() {
      this.killAura.setRange(Double.POSITIVE_INFINITY);
   }

   public boolean isDoingAcrobatics() {
      return this.doingFunkyStuff;
   }

   public boolean isPuttingOutFire() {
      return this.wasPuttingOutFire;
   }

   @Override
   public boolean isActive() {
      return true;
   }

   @Override
   public void onInterrupt(TaskChain other) {
      if (this.controller != null) {
         this.releaseFireControl(this.controller);
         this.releaseShields(this.controller);
         if (this.mainTask != null && (this.mainTask.stopped() || (this.mainTask.controller != null && this.mainTask.isFinished()))) {
            this.onTaskFinish(this.controller);
         }
      }
      this.doingFunkyStuff = false;
      this.pendingProposal = DefenseProposal.none();
      super.onInterrupt(other);
   }

   @Override
   protected void onStop() {
      if (this.controller != null) {
         this.releaseFireControl(this.controller);
         this.releaseShields(this.controller);
      }
      this.doingFunkyStuff = false;
      this.runAwayTask = null;
      this.lockedOnEntity = null;
      this.needsChangeOnAttack = false;
      this.pendingProposal = DefenseProposal.none();
      this.wallBackoffUntilTick = -1;
      this.wallBackoffPos = null;
      this.lastWallAbortReason = "-";
      super.onStop();
   }

   @Override
   protected void onTaskFinish(PlayerEngineController mod) {
      if (this.mainTask instanceof ProjectileProtectionWallTask wall && wall.didAbort()) {
         this.recordWallAbort(mod, wall);
      }
      if (this.mainTask == this.runAwayTask) {
         this.runAwayTask = null;
      }
      if (this.mainTask instanceof KillEntitiesTask) {
         this.needsChangeOnAttack = false;
         this.lockedOnEntity = null;
      }
      this.doingFunkyStuff = false;
      this.setTask(null);
   }

   @Override
   public String getName() {
      return "Mob Defense";
   }
}
