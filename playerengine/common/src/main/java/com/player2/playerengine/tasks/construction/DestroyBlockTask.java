package com.player2.playerengine.tasks.construction;

import com.player2.playerengine.tasks.base.ITaskRequiresGrounded;
import com.player2.playerengine.tasks.base.Task;
import com.player2.playerengine.automaton.api.process.IBuilderProcess;
import com.player2.playerengine.automaton.behavior.PathingBehavior;
import java.util.Objects;
import net.minecraft.core.BlockPos;

public class DestroyBlockTask extends Task implements ITaskRequiresGrounded {
   private static final int MAX_CALC_FAILURES = 3;
   private final BlockPos pos;
   private boolean isClear;
   private boolean failed;
   private int calcFailures;

   public DestroyBlockTask(BlockPos pos) {
      this.pos = pos;
   }

   public BlockPos getPos() {
      return this.pos;
   }

   public boolean hasFailed() {
      return this.failed;
   }

   @Override
   protected void onStart() {
      this.isClear = false;
      this.failed = false;
      this.calcFailures = 0;
      IBuilderProcess builder = this.controller.getBaritone().getBuilderProcess();
      builder.clearArea(this.pos, this.pos);
   }

   @Override
   protected Task onTick() {
      IBuilderProcess builder = this.controller.getBaritone().getBuilderProcess();
      if (!builder.isActive()) {
         this.isClear = true;
         return null;
      } else if (builder.isPaused()) {
         this.failed = true;
         this.emitRejected("builder_pausado");
         builder.onLostControl();
         return null;
      } else {
         var pathing = this.controller.getBaritone().getPathingBehavior();
         if (pathing.isPathing()) {
            this.calcFailures = 0;
         } else if (pathing instanceof PathingBehavior pb && pb.calcFailedLastTick() && pathing.getInProgress().isEmpty()) {
            this.calcFailures++;
            if (this.calcFailures >= MAX_CALC_FAILURES) {
               this.failed = true;
               this.emitRejected("calc_falhou_" + this.calcFailures);
               builder.onLostControl();
               return null;
            }
         }
         this.setDebugState("Automatone is breaking the block.");
         return null;
      }
   }

   private void emitRejected(String reason) {
      com.player2.playerengine.util.EngineDiagnosticListener listener = this.controller.getDiagnosticListener();
      if (listener == null) return;
      String blockId = this.controller.getWorld() != null && this.controller.getWorld().isLoaded(this.pos)
         ? net.minecraft.core.registries.BuiltInRegistries.BLOCK.getKey(this.controller.getWorld().getBlockState(this.pos).getBlock()).toString()
         : "desconhecido";
      listener.onTargetRejected(this.pos, blockId, reason, 0);
   }

   @Override
   protected void onStop(Task interruptTask) {
      IBuilderProcess builder = this.controller.getBaritone().getBuilderProcess();
      if (builder.isActive()) {
         builder.onLostControl();
      }
   }

   @Override
   public boolean isFinished() {
      return this.isClear || this.controller.getWorld().isEmptyBlock(this.pos);
   }

   @Override
   protected boolean isEqual(Task other) {
      return other instanceof DestroyBlockTask task ? Objects.equals(task.pos, this.pos) : false;
   }

   @Override
   protected String toDebugString() {
      return "Destroying block at " + this.pos.toShortString();
   }
}
