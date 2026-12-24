package com.player2.playerengine.chains;

import com.player2.playerengine.PlayerEngineController;
import com.player2.playerengine.eventbus.EventBus;
import com.player2.playerengine.eventbus.Subscription;
import com.player2.playerengine.eventbus.events.EntitySwungEvent;
import com.player2.playerengine.eventbus.events.PlayerDamageEvent;
import com.player2.playerengine.tasks.entity.KillPlayerTask;
import com.player2.playerengine.tasks.base.TaskRunner;
import com.player2.playerengine.util.helpers.LookHelper;
import com.player2.playerengine.util.time.TimerGame;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;

public class PlayerDefenseChain extends SingleTaskChain {
   private Map<String, PlayerDefenseChain.DamageTarget> damageTargets = new HashMap<>();
   private Map<Integer, TimerGame> recentlySwung = new HashMap<>();
   private TimerGame recentlyDamagedUnknown = new TimerGame(0.3);
   private String currentlyAttackingPlayer = null;
   private static int HITS_BEFORE_RETALIATION = 2;
   private static int HITS_BEFORE_RETALIATION_LOW_HEALTH = 1;
   private static int LOW_HEALTH_THRESHOLD = 14;
   private static double SWING_TIMEOUT = 0.4;
   private PlayerEngineController mod;
   private final Subscription<PlayerDamageEvent> damageSub;
   private final Subscription<EntitySwungEvent> swingSub;

   public PlayerDefenseChain(TaskRunner runner) {
      super(runner);
      this.mod = runner.getMod();
      this.damageSub = EventBus.subscribe(PlayerDamageEvent.class, evt -> {
         if (this.controller.getPlayer() == evt.target) {
            this.onPlayerDamage(evt.source.getEntity());
         }
      });
      this.swingSub = EventBus.subscribe(EntitySwungEvent.class, evt -> this.onEntitySwung(evt.entity));
   }

   public void dispose() {
      EventBus.unsubscribe(this.damageSub);
      EventBus.unsubscribe(this.swingSub);
      this.damageTargets.clear();
      this.recentlySwung.clear();
      this.currentlyAttackingPlayer = null;
   }

   private void processMaybeDamaged() {
      if (this.recentlyDamagedUnknown != null && !this.recentlyDamagedUnknown.elapsed()) {
         this.recentlyDamagedUnknown = null;
         LivingEntity player = this.mod.getPlayer();

         for (Entity entity : this.mod.getWorld().getAllEntities()) {
            if (entity != this.mod.getOwner()) {
               if (entity != null && (!this.recentlySwung.containsKey(entity.getId()) || !this.recentlySwung.get(entity.getId()).elapsed())) {
                  if (!(entity.distanceTo(player) > 5.0F)) {
                     Vec3 playerCenter = player.position().add(new Vec3(0.0, player.getEyeHeight(), 0.0));
                     if (entity.isAlive() && LookHelper.isLookingAt(entity, playerCenter, 60.0)) {
                        this.recentlySwung.remove(entity.getId());
                        this.onPlayerDamage(entity);
                        return;
                     }
                  }
               } else {
                  this.recentlySwung.remove(entity.getId());
               }
            }
         }
      } else {
         this.recentlyDamagedUnknown = null;
      }
   }

   private void onEntitySwung(Entity entity) {
      int id = entity.getId();
      TimerGame timeout = new TimerGame(SWING_TIMEOUT);
      timeout.reset();
      this.recentlySwung.put(id, timeout);
      this.processMaybeDamaged();
   }

   private void onPlayerDamage(Entity damagedBy) {
      if (!this.mod.getShouldDefendFromHostiles()) {
         return;
      }
      if (damagedBy != null) {
         if (damagedBy == this.mod.getOwner() || (damagedBy instanceof Player attacker && this.mod.isOwner(attacker.getUUID()))) {
            return;
         }
         LivingEntity clientPlayer = this.mod.getPlayer();
         this.recentlyDamagedUnknown = null;
         if (damagedBy instanceof Player player) {
            String offendingName = player.getName().getString();
            if (!this.damageTargets.containsKey(offendingName)) {
               this.damageTargets.put(offendingName, new PlayerDefenseChain.DamageTarget());
            }

            PlayerDefenseChain.DamageTarget target = this.damageTargets.get(offendingName);
            if (target.forgetInstigationTimer.elapsed()) {
               target.timesHit = 0;
            }

            if (target.forgetAttackTimer.elapsed()) {
               target.attacking = false;
            }

            target.forgetInstigationTimer.reset();
            if (!target.attacking) {
               target.timesHit++;
               int hitsBeforeRetaliation = clientPlayer.getHealth() < LOW_HEALTH_THRESHOLD ? HITS_BEFORE_RETALIATION_LOW_HEALTH : HITS_BEFORE_RETALIATION;
               if (target.timesHit >= hitsBeforeRetaliation) {
                  target.attacking = true;
                  target.forgetAttackTimer.reset();
                  target.timesHit = 0;
                  this.currentlyAttackingPlayer = offendingName;
               }
            } else {
               target.forgetAttackTimer.reset();
            }
         }
      } else {
         if (this.recentlyDamagedUnknown == null || this.recentlyDamagedUnknown.elapsed()) {
            this.recentlyDamagedUnknown = new TimerGame(0.3);
            this.recentlyDamagedUnknown.reset();
         }

         this.processMaybeDamaged();
      }
   }

   @Override
   public float getPriority() {
      if (!this.controller.getShouldDefendFromHostiles()) {
         this.currentlyAttackingPlayer = null;
         this.damageTargets.clear();
         return Float.NEGATIVE_INFINITY;
      }
      if (this.currentlyAttackingPlayer != null) {
         Optional<Player> currentPlayerEntity = this.controller.getEntityTracker().getPlayerEntity(this.currentlyAttackingPlayer);
         if (!currentPlayerEntity.isPresent() || !currentPlayerEntity.get().isAlive()) {
            this.currentlyAttackingPlayer = null;
         }
      }

      String[] playerNames = this.damageTargets.keySet().toArray(String[]::new);

      for (String potentialAttacker : playerNames) {
         if (potentialAttacker == null) {
            this.damageTargets.remove(potentialAttacker);
         } else {
            LivingEntity potentialPlayer = (LivingEntity)this.controller.getEntityTracker().getPlayerEntity(potentialAttacker).orElse(null);
            if (potentialPlayer == null || !potentialPlayer.isAlive() || this.damageTargets.get(potentialAttacker).forgetAttackTimer.elapsed()) {
               this.damageTargets.remove(potentialAttacker);
               if (potentialAttacker.equals(this.currentlyAttackingPlayer)) {
                  this.currentlyAttackingPlayer = null;
               }
            }
         }
      }

      if (this.currentlyAttackingPlayer != null) {
         this.setTask(new KillPlayerTask(this.currentlyAttackingPlayer));
         return 55.0F;
      } else {
         return Float.NEGATIVE_INFINITY;
      }
   }

   @Override
   public boolean isActive() {
      return true;
   }

   @Override
   protected void onTaskFinish(PlayerEngineController mod) {
   }

   @Override
   public String getName() {
      return "Player Defense";
   }

   static class DamageTarget {
      public TimerGame forgetInstigationTimer = new TimerGame(6.0);
      public TimerGame forgetAttackTimer = new TimerGame(30.0);
      public int timesHit = 0;
      public boolean attacking = false;

      public DamageTarget() {
         this.forgetInstigationTimer.reset();
         this.forgetAttackTimer.reset();
      }
   }
}
