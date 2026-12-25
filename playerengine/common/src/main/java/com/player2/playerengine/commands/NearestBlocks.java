package com.player2.playerengine.commands;

import com.player2.playerengine.util.helpers.BaritoneHelper;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.PriorityQueue;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.phys.Vec3;

/** Conserva os melhores candidatos durante a busca, incluindo antes da publicação parcial. */
final class NearestBlocks {
   private static final int PER_BLOCK = 40;
   private final HashMap<Block, PriorityQueue<Candidate>> best = new HashMap<>();
   private final Vec3 origin;

   NearestBlocks(Vec3 origin) {
      this.origin = origin;
   }

   private record Candidate(BlockPos pos, double cost) {}
   private static final Comparator<Candidate> FARTHEST = Comparator.comparingDouble(Candidate::cost).reversed();

   void offer(Block block, int x, int y, int z) {
      var queue = best.computeIfAbsent(block, ignored -> new PriorityQueue<>(PER_BLOCK, FARTHEST));
      double cost = BaritoneHelper.calculateGenericHeuristic(origin.x, origin.y, origin.z, x + 0.5, y + 0.5, z + 0.5);
      if (queue.size() == PER_BLOCK) {
         if (cost >= queue.peek().cost()) return;
         queue.poll();
      }
      queue.add(new Candidate(new BlockPos(x, y, z), cost));
   }

   HashMap<Block, HashSet<BlockPos>> snapshot() {
      var copy = new HashMap<Block, HashSet<BlockPos>>(best.size());
      best.forEach((block, queue) -> {
         var positions = new HashSet<BlockPos>(queue.size() * 2);
         for (var candidate : queue) positions.add(candidate.pos());
         copy.put(block, positions);
      });
      return copy;
   }
}
