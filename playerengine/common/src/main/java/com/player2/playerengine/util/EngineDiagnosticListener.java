package com.player2.playerengine.util;

import net.minecraft.core.BlockPos;

/** Observador opcional e estritamente passivo para diagnóstico da integração. */
public interface EngineDiagnosticListener {
   default void onTaskSelection(
      String chainName,
      float priority,
      String outcome,
      String requestedTask,
      String installedTask,
      String executedTask,
      boolean installedFinished,
      String trigger,
      String projectile
   ) {}

   default void onBlockBreak(
      BlockPos pos,
      String blockId,
      String stage,
      String reason,
      String toolId,
      float progress,
      boolean canHarvest,
      String brokenToolId
   ) {}

   default void onBuildAttempt(
      String category,
      BlockPos targetPos,
      BlockPos supportPos,
      String face,
      String materialId,
      int slot,
      boolean inHotbar,
      double distance,
      float curYaw,
      float curPitch,
      float wantYaw,
      float wantPitch,
      String stage,
      String interactionResult,
      String blockAfterId
   ) {}

   default void onMiningTarget(BlockPos pos, String blockId, String sourceTask, String parentTask) {}

   default void onTargetRejected(BlockPos pos, String blockId, String reason, int stalledTicks) {}

   default void onRouteEvent(String state, String goalSummary, BlockPos dest) {}

   default void onToolEconomySelection(
      String selectedItem,
      String bestAvailableItem,
      int selectedDamage,
      int bestDamage,
      String blockId
   ) {}
}
