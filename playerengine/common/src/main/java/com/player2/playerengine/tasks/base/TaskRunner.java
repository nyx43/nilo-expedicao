package com.player2.playerengine.tasks.base;

import com.player2.playerengine.PlayerEngineController;
import com.player2.playerengine.util.Debug;
import java.util.ArrayList;

public class TaskRunner {
   private final ArrayList<TaskChain> chains = new ArrayList<>();
   private final PlayerEngineController mod;
   private boolean active;
   private TaskChain cachedCurrentTaskChain = null;
   public String statusReport = " (no chain running) ";

   public TaskRunner(PlayerEngineController mod) {
      this.mod = mod;
      this.active = false;
   }

   public void tick() {
      if (this.active && PlayerEngineController.inGame()) {
         TaskChain maxChain = null;
         float maxPriority = Float.NEGATIVE_INFINITY;

         com.player2.playerengine.util.EngineDiagnosticListener diag = this.mod.getDiagnosticListener();
         com.player2.playerengine.chains.MobDefenseChain defense = null;
         float defensePriority = Float.NEGATIVE_INFINITY;
         for (TaskChain chain : this.chains) {
            if (diag != null && chain instanceof com.player2.playerengine.chains.SingleTaskChain single) {
               single.resetDiagnosticTick();
            }
            if (chain.isActive()) {
               float priority = chain.getPriority();
               if (diag != null && chain instanceof com.player2.playerengine.chains.MobDefenseChain candidate
                     && priority > 0 && !"-".equals(candidate.getLastProposedTask())) {
                  defense = candidate;
                  defensePriority = priority;
               }
               if (priority > maxPriority) {
                  maxPriority = priority;
                  maxChain = chain;
               }
            }
         }

         // Record the proposal before interruption can change it. Never evaluate priority twice.
         if (defense != null && defense != maxChain && diag == this.mod.getDiagnosticListener()) {
            Task retained = defense.getCurrentTask();
            diag.onTaskSelection(defense.getName(), defensePriority, "nao_selecionada",
               defense.getLastProposedTask(), retained == null ? "-" : retained.getClass().getSimpleName(),
               "-", false, defense.getLastDefenseTrigger(), defense.getLastProjectileInfo());
         }
         if (this.cachedCurrentTaskChain != null && maxChain != this.cachedCurrentTaskChain) {
            this.cachedCurrentTaskChain.onInterrupt(maxChain);
         }

         this.cachedCurrentTaskChain = maxChain;
         if (maxChain != null) {
            this.statusReport = "Chain: " + maxChain.getName() + ", priority: " + maxPriority;
            maxChain.tick();
            com.player2.playerengine.util.EngineDiagnosticListener postDiag = this.mod.getDiagnosticListener();
            if (postDiag != null && maxChain instanceof com.player2.playerengine.chains.SingleTaskChain single) {
               var tasks = maxChain.getTasks();
               String installed = single.getCurrentTask() == null ? "-" : single.getCurrentTask().getClass().getSimpleName();
               String executed = tasks.isEmpty() ? "-" : tasks.getLast().getClass().getSimpleName();
               String trigger = "-";
               String projectile = "-";
               if (maxChain instanceof com.player2.playerengine.chains.MobDefenseChain mobDefense) {
                  trigger = mobDefense.getLastDefenseTrigger();
                  projectile = mobDefense.getLastProjectileInfo();
               }
               postDiag.onTaskSelection(
                  maxChain.getName(),
                  maxPriority,
                  single.getLastSelectionOutcome(),
                  single.getLastProposedTask(),
                  installed,
                  executed,
                  single.didFinishWithoutReplacement(),
                  trigger,
                  projectile
               );
            }
         } else {
            this.statusReport = " (no chain running) ";
         }
      } else {
         this.statusReport = " (no chain running) ";
      }
   }

   public void addTaskChain(TaskChain chain) {
      this.chains.add(chain);
   }

   public void enable() {
      if (!this.active) {
         this.mod.getBehaviour().push();
         this.mod.getBehaviour().setPauseOnLostFocus(false);
      }

      this.active = true;
   }

   public void disable() {
      if (this.active) {
         this.mod.getBehaviour().pop();
      }

      for (TaskChain chain : this.chains) {
         chain.stop();
      }

      this.active = false;
      Debug.logMessage("Stopped");
   }

   public boolean isActive() {
      return this.active;
   }

   public TaskChain getCurrentTaskChain() {
      return this.cachedCurrentTaskChain;
   }

   public PlayerEngineController getMod() {
      return this.mod;
   }
}
