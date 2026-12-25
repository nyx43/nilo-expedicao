package com.player2.playerengine.util.progresscheck;

import com.player2.playerengine.PlayerEngineController;
import com.player2.playerengine.automaton.api.entity.IInteractionManagerProvider;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import net.minecraft.core.BlockPos;

public final class MiningProgressChecker {
   private static final int MOVEMENT_TIMEOUT_TICKS = 120;
   private static final int BREAKING_TIMEOUT_TICKS = 200;
   private static final float MIN_BREAK_PROGRESS = 0.001F;

   private final Set<BlockPos> visitedPositions = new HashSet<>();
   private final Map<BlockPos, Float> bestBreakProgress = new HashMap<>();
   private long lastProgressTick;

   public boolean check(PlayerEngineController mod) {
      long tick = mod.getWorld().getGameTime();
      if (mod.getExtraBaritoneSettings().isInteractionPaused() || mod.getFoodChain().needsToEat()) {
         this.bestBreakProgress.clear();
         this.lastProgressTick = tick;
         return true;
      }

      // A detour is progress when it reaches new ground. Pacing between the same blocks is not.
      if (this.visitedPositions.add(mod.getPlayer().blockPosition().immutable())) {
         this.lastProgressTick = tick;
      }

      if (mod.getEntity() instanceof IInteractionManagerProvider provider) {
         var interaction = provider.getInteractionManager();
         BlockPos breaking = interaction.getActiveMiningPos();
         if (breaking != null) {
            float progress = interaction.getMiningProgress(breaking);
            if (progress >= 0.0F) {
               float best = this.bestBreakProgress.getOrDefault(breaking, 0.0F);
               // Repeatedly starting the same break only counts when it passes the previous best.
               if (progress - best >= MIN_BREAK_PROGRESS) {
                  this.bestBreakProgress.put(breaking, progress);
                  this.lastProgressTick = tick;
               }
               return tick - this.lastProgressTick < BREAKING_TIMEOUT_TICKS;
            }
         }
      }

      return tick - this.lastProgressTick < MOVEMENT_TIMEOUT_TICKS;
   }

   public int ticksSinceProgress(PlayerEngineController mod) {
      long tick = mod.getWorld().getGameTime();
      return this.lastProgressTick == 0L ? 0 : (int) Math.max(0L, tick - this.lastProgressTick);
   }

   public void reset() {
      this.visitedPositions.clear();
      this.bestBreakProgress.clear();
   }
}
