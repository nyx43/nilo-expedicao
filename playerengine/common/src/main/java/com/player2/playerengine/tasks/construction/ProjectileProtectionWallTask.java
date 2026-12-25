package com.player2.playerengine.tasks.construction;

import com.player2.playerengine.PlayerEngineController;
import com.player2.playerengine.tasks.base.ITaskRequiresGrounded;
import com.player2.playerengine.tasks.base.Task;
import com.player2.playerengine.util.EngineDiagnosticListener;
import com.player2.playerengine.util.helpers.WorldHelper;
import java.util.Optional;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

/**
 * Ergue cobertura física limitada (no máximo 2 blocos na linha de tiro) e confirma o resultado no servidor.
 * Se a construção for recusada, tardia ou inviável, aborta rapidamente para liberar fuga/esquiva.
 */
public class ProjectileProtectionWallTask extends Task implements ITaskRequiresGrounded {
   public static final int MAX_WALL_TICKS = 10;
   public static final int MAX_FAILED_ATTEMPTS = 2;

   private final PlayerEngineController mod;
   private int ageTicks;
   private int failedAttempts;
   private boolean confirmed;
   private boolean aborted;
   private String abortReason = "-";
   private BlockPos lastPlacedCoverPos;

   public ProjectileProtectionWallTask(PlayerEngineController mod) {
      this.mod = mod;
   }

   public boolean didAbort() {
      return this.aborted;
   }

   public boolean isConfirmed() {
      return this.confirmed;
   }

   public String getAbortReason() {
      return this.abortReason;
   }

   public BlockPos getLastPlacedCoverPos() {
      return this.lastPlacedCoverPos;
   }

   @Override
   protected void onStart() {
      this.ageTicks = 0;
      this.failedAttempts = 0;
      this.confirmed = false;
      this.aborted = false;
      this.abortReason = "-";
      this.lastPlacedCoverPos = null;
   }

   @Override
   protected Task onTick() {
      if (this.confirmed || this.aborted) {
         return null;
      }
      this.ageTicks++;
      if (this.ageTicks > MAX_WALL_TICKS) {
         this.abort("tempo_esgotado");
         return null;
      }

      Optional<ProjectileWallPlanner.ProjectileThreat> threatOpt = ProjectileWallPlanner.observeThreat(this.mod, true);
      if (threatOpt.isEmpty()) {
         this.confirmed = true;
         this.setDebugState("Ameaça encerrada.");
         return null;
      }

      ProjectileWallPlanner.ProjectileThreat threat = threatOpt.get();
      ProjectileWallPlanner.WallPlan plan = ProjectileWallPlanner.planWall(this.mod, threat);
      if (plan.alreadyCovered()) {
         this.confirmed = true;
         this.setDebugState("Cobertura confirmada.");
         return null;
      }
      if (!plan.viable()) {
         this.emitWallDiagnostic(
            plan.nextBlockPos(), null, "-", plan.materialId(), plan.hotbarSlot(),
            plan.hotbarSlot() >= 0 && plan.hotbarSlot() <= 8, Float.NaN, Float.NaN,
            plan.failReason(), "NONE"
         );
         this.abort(plan.failReason());
         return null;
      }

      this.setDebugState("Placing cover at " + plan.nextBlockPos().toShortString());
      PlacementOutcome outcome = this.placeChecked(plan.nextBlockPos(), InteractionHand.MAIN_HAND, plan.hotbarSlot());
      if (outcome == PlacementOutcome.CONFIRMED) {
         this.lastPlacedCoverPos = plan.nextBlockPos().immutable();
         if (ProjectileWallPlanner.isLineOfAttackCovered(this.mod.getWorld(), this.mod.getPlayer(), threat.origin())) {
            this.confirmed = true;
            this.setDebugState("Cobertura confirmada em " + this.lastPlacedCoverPos.toShortString());
         }
         return null;
      }
      if (outcome == PlacementOutcome.REFUSED) {
         this.abort("construcao_vetada");
         return null;
      }
      this.failedAttempts++;
      if (this.failedAttempts >= MAX_FAILED_ATTEMPTS || this.ageTicks >= MAX_WALL_TICKS) {
         this.abort(outcome == PlacementOutcome.NO_SUPPORT ? "sem_apoio" : "sem_efeito");
      }
      return null;
   }

   private void abort(String reason) {
      this.aborted = true;
      this.abortReason = reason == null ? "inviavel" : reason;
      this.setDebugState("Parede abortada: " + this.abortReason);
   }

   @Override
   protected void onStop(Task interruptTask) {
   }

   @Override
   public boolean isFinished() {
      if (this.confirmed || this.aborted) {
         return true;
      }
      if (this.mod.getWorld() == null || this.mod.getPlayer() == null) {
         return true;
      }
      return ProjectileWallPlanner.observeThreat(this.mod, true).isEmpty();
   }

   @Override
   protected boolean isEqual(Task other) {
      return other instanceof ProjectileProtectionWallTask;
   }

   @Override
   protected String toDebugString() {
      return "Placing blocks to block projectiles";
   }

   public Direction getPlaceSide(BlockPos blockPos) {
      if (this.mod.getPlayer() == null) {
         return null;
      }
      return ProjectileWallPlanner.findReachablePlaceSide(this.mod, this.mod.getPlayer().getEyePosition(), blockPos);
   }

   private enum PlacementOutcome {
      CONFIRMED,
      REFUSED,
      NO_SUPPORT,
      OFF_HOTBAR,
      NOT_ATTEMPTED,
      NO_EFFECT
   }

   public boolean place(BlockPos blockPos, InteractionHand hand, int slot) {
      return this.placeChecked(blockPos, hand, slot) == PlacementOutcome.CONFIRMED;
   }

   private PlacementOutcome placeChecked(BlockPos blockPos, InteractionHand hand, int slot) {
      if (slot < 0 || slot > 8) {
         String matId = this.materialIdAt(slot);
         this.emitWallDiagnostic(blockPos, null, "-", matId, slot, false, Float.NaN, Float.NaN, "material_fora_barra", "NONE");
         return PlacementOutcome.OFF_HOTBAR;
      }
      if (!this.canPlace(blockPos)) {
         String matId = this.materialIdAt(slot);
         this.emitWallDiagnostic(blockPos, null, "-", matId, slot, true, Float.NaN, Float.NaN, "nao_tentada", "CAN_PLACE_FALSE");
         return PlacementOutcome.NOT_ATTEMPTED;
      }
      Direction side = this.getPlaceSide(blockPos);
      if (side == null) {
         String matId = this.materialIdAt(slot);
         this.emitWallDiagnostic(blockPos, null, "-", matId, slot, true, Float.NaN, Float.NaN, "sem_apoio", "NONE");
         return PlacementOutcome.NO_SUPPORT;
      }
      BlockPos neighbour = blockPos.relative(side);
      Vec3 hitPos = ProjectileWallPlanner.hitPointOnFace(blockPos, side);
      BlockHitResult bhr = new BlockHitResult(hitPos, side.getOpposite(), neighbour, false);
      float curYaw = this.mod.getPlayer().getYRot();
      float curPitch = this.mod.getPlayer().getXRot();
      float wantYaw = (float)this.getYaw(hitPos);
      float wantPitch = (float)this.getPitch(hitPos);
      String matId = this.materialIdAt(slot);
      this.mod.getPlayer().setYRot(wantYaw);
      this.mod.getPlayer().setXRot(wantPitch);
      this.swap(slot);
      InteractionResult result = this.interactWithResult(bhr, hand);
      boolean solid = WorldHelper.isSolidBlock(this.mod, blockPos);
      EngineDiagnosticListener listener = this.mod.getDiagnosticListener();
      if (listener != null) {
         String blockAfter = this.blockIdAt(blockPos);
         double dist = Math.sqrt(this.mod.getPlayer().position().distanceToSqr(Vec3.atCenterOf(blockPos)));
         listener.onBuildAttempt(
            "parede", blockPos, neighbour, side.getOpposite().getName(), matId, slot, true, dist,
            curYaw, curPitch, wantYaw, wantPitch,
            solid ? "confirmada" : (result == InteractionResult.FAIL ? "recusada" : "sem_efeito"), result.name(), blockAfter
         );
      }
      if (solid) {
         return PlacementOutcome.CONFIRMED;
      }
      return result == InteractionResult.FAIL ? PlacementOutcome.REFUSED : PlacementOutcome.NO_EFFECT;
   }

   private String materialIdAt(int slot) {
      if (slot < 0) return "-";
      var main = this.mod.getInventory().main;
      if (slot >= main.size()) return "-";
      var stack = main.get(slot);
      return stack.isEmpty() ? "minecraft:air" : BuiltInRegistries.ITEM.getKey(stack.getItem()).toString();
   }

   private String blockIdAt(BlockPos pos) {
      var world = this.mod.getWorld();
      if (world == null || pos == null || !world.isLoaded(pos)) return "desconhecido";
      return BuiltInRegistries.BLOCK.getKey(world.getBlockState(pos).getBlock()).toString();
   }

   private void emitWallDiagnostic(
      BlockPos target, BlockPos support, String face, String materialId, int slot, boolean inHotbar,
      float wantYaw, float wantPitch, String stage, String interactionResult
   ) {
      EngineDiagnosticListener listener = this.mod.getDiagnosticListener();
      if (listener == null) return;
      double dist = target == null ? 0.0 : Math.sqrt(this.mod.getPlayer().position().distanceToSqr(Vec3.atCenterOf(target)));
      listener.onBuildAttempt(
         "parede", target, support, face, materialId, slot, inHotbar, dist,
         this.mod.getPlayer().getYRot(), this.mod.getPlayer().getXRot(), wantYaw, wantPitch,
         stage, interactionResult, this.blockIdAt(target)
      );
   }

   public static boolean isClickable(Block block) {
      return ProjectileWallPlanner.isClickable(block);
   }

   public void interact(BlockHitResult blockHitResult, InteractionHand hand) {
      this.interactWithResult(blockHitResult, hand);
   }

   private InteractionResult interactWithResult(BlockHitResult blockHitResult, InteractionHand hand) {
      boolean wasSneaking = this.mod.getPlayer().isShiftKeyDown();
      this.mod.getPlayer().setShiftKeyDown(false);
      com.player2.playerengine.automaton.api.entity.LivingEntityInteractionManager mgr =
         this.mod.getPlayer() instanceof com.player2.playerengine.automaton.api.entity.IInteractionManagerProvider p
            ? p.getInteractionManager() : null;
      if (mgr != null) mgr.setSuppressBuildDiagnostic(true);
      InteractionResult result;
      try {
         result = this.mod
            .getBaritone()
            .getEntityContext()
            .playerController()
            .processRightClickBlock(this.mod.getPlayer(), this.mod.getWorld(), hand, blockHitResult);
      } finally {
         if (mgr != null) mgr.setSuppressBuildDiagnostic(false);
      }
      if (result.shouldSwing()) {
         this.mod.getPlayer().swing(hand);
      }

      this.mod.getPlayer().setShiftKeyDown(wasSneaking);
      return result;
   }

   public boolean canPlace(BlockPos blockPos, boolean checkEntities) {
      return ProjectileWallPlanner.canPlace(this.mod, blockPos, checkEntities);
   }

   public boolean canPlace(BlockPos blockPos) {
      return this.canPlace(blockPos, true);
   }

   public boolean swap(int slot) {
      if (slot == this.mod.getBaritone().getEntityContext().inventory().selectedSlot) {
         return true;
      } else if (slot >= 0 && slot <= 8) {
         this.mod.getBaritone().getEntityContext().inventory().selectedSlot = slot;
         return true;
      } else {
         return false;
      }
   }

   public double getYaw(Vec3 pos) {
      double targetYaw = ProjectileWallPlanner.computeTargetYaw(
         this.mod.getPlayer().getX(), this.mod.getPlayer().getZ(), pos.x(), pos.z()
      );
      return this.mod.getPlayer().getYRot() + Mth.wrapDegrees((float)targetYaw - this.mod.getPlayer().getYRot());
   }

   public double getPitch(Vec3 pos) {
      double eyeY = this.mod.getPlayer().getY() + this.mod.getPlayer().getEyeHeight(this.mod.getPlayer().getPose());
      double targetPitch = ProjectileWallPlanner.computeTargetPitch(
         this.mod.getPlayer().getX(), eyeY, this.mod.getPlayer().getZ(), pos.x(), pos.y(), pos.z()
      );
      return this.mod.getPlayer().getXRot() + Mth.wrapDegrees((float)targetPitch - this.mod.getPlayer().getXRot());
   }
}
