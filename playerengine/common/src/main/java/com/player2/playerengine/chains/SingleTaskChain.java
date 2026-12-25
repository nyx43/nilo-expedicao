package com.player2.playerengine.chains;

import com.player2.playerengine.PlayerEngineController;
import com.player2.playerengine.util.Debug;
import com.player2.playerengine.tasks.base.Task;
import com.player2.playerengine.tasks.base.TaskChain;
import com.player2.playerengine.tasks.base.TaskRunner;

public abstract class SingleTaskChain extends TaskChain {
   protected Task mainTask = null;
   private boolean interrupted = false;
   private final PlayerEngineController mod;
   private String lastProposedTask = "-";
   private String lastSelectionOutcome = "nenhuma";
   private boolean lastFinishedWithoutReplacement = false;

   public SingleTaskChain(TaskRunner runner) {
      super(runner);
      this.mod = runner.getMod();
   }

   public void resetDiagnosticTick() {
      this.lastProposedTask = "-";
      this.lastSelectionOutcome = "nenhuma";
      this.lastFinishedWithoutReplacement = false;
   }

   protected void setLastProposedTask(String taskName) {
      this.lastProposedTask = taskName == null ? "-" : taskName;
   }

   public String getLastProposedTask() {
      return this.lastProposedTask;
   }

   public String getLastSelectionOutcome() {
      return this.lastSelectionOutcome;
   }

   public boolean didFinishWithoutReplacement() {
      return this.lastFinishedWithoutReplacement;
   }

   @Override
   protected void onTick() {
      if (this.isActive()) {
         if (this.interrupted) {
            this.interrupted = false;
            if (this.mainTask != null) {
               this.mainTask.reset();
            }
         }

         if (this.mainTask != null) {
            if (this.mainTask.controller == null) {
               this.mainTask.controller = this.controller;
            }

            if (!this.mainTask.isFinished() && !this.mainTask.stopped()) {
               this.mainTask.tick(this);
            } else {
               Task finishedTask = this.mainTask;
               this.onTaskFinish(this.mod);
               if (this.mainTask != null && this.mainTask == finishedTask) {
                  this.lastFinishedWithoutReplacement = true;
               }
            }
         }
      }
   }

   @Override
   protected void onStop() {
      if (this.isActive() && this.mainTask != null) {
         this.mainTask.stop();
         this.mainTask = null;
      }
   }

   public void setTask(Task task) {
      this.lastProposedTask = task == null ? "null" : task.getClass().getSimpleName();
      if (this.mainTask == null || !this.mainTask.equals(task)) {
         if (this.mainTask == null && task == null) {
            this.lastSelectionOutcome = "nenhuma";
         } else {
            this.lastSelectionOutcome = task == null ? "limpa" : "instalada";
         }
         if (this.mainTask != null) {
            this.mainTask.stop(task);
         }

         this.mainTask = task;
         if (task != null) {
            task.reset();
         }
      } else {
         this.lastSelectionOutcome = (task != null && this.mainTask.getClass() == task.getClass())
            ? "mantida_mesma_classe"
            : "mantida_por_igualdade";
      }
   }

   @Override
   public boolean isActive() {
      return this.mainTask != null;
   }

   protected abstract void onTaskFinish(PlayerEngineController var1);

   @Override
   public void onInterrupt(TaskChain other) {
      if (other != null) {
         Debug.logInternal("Chain Interrupted: " + this + " by " + other);
      }

      this.interrupted = true;
      if (this.mainTask != null && this.mainTask.isActive()) {
         this.mainTask.interrupt(null);
      }
   }

   protected boolean isCurrentlyRunning(PlayerEngineController mod) {
      return !this.interrupted && this.mainTask.isActive() && !this.mainTask.isFinished();
   }

   public Task getCurrentTask() {
      return this.mainTask;
   }
}
