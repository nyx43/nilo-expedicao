package com.player2.playerengine.commands;

import java.util.ArrayDeque;
import java.util.HashMap;
import java.util.HashSet;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.phys.Vec3;

/** Varredura incremental. Nenhum chunk ou seção é retido entre ticks do servidor. */
final class RegionalBlockScan {
   private static final int RADIUS = 6;
   private static final int PRIORITY_RADIUS = 2;
   private static final int SECTIONS_PER_TICK = 4;
   private static final int CHECKS_PER_TICK = 48;
   private final ArrayDeque<ChunkPos> chunks = new ArrayDeque<>();
   private final NearestBlocks best;
   private final ChunkPos center;
   private int nextSection;
   private boolean publishedNear;

   RegionalBlockScan(ChunkPos center, Vec3 origin) {
      this.center = center;
      this.best = new NearestBlocks(origin);
      for (int r = 0; r <= RADIUS; r++) {
         for (int x = -r; x <= r; x++) {
            int z = r - Math.abs(x);
            chunks.add(new ChunkPos(center.x + x, center.z + z));
            if (z != 0) chunks.add(new ChunkPos(center.x + x, center.z - z));
         }
      }
   }

   boolean finished() {
      return chunks.isEmpty();
   }

   boolean covers(ChunkPos current) {
      return distance(current) <= PRIORITY_RADIUS;
   }

   private int distance(ChunkPos pos) {
      return Math.abs(pos.x - center.x) + Math.abs(pos.z - center.z);
   }

   /** Sinaliza uma única publicação ao concluir a região prioritária ou a busca inteira. */
   boolean advance(ServerLevel world) {
      int budget = SECTIONS_PER_TICK;
      int checks = CHECKS_PER_TICK;
      while (!chunks.isEmpty() && budget > 0 && checks > 0) {
         ChunkPos pos = chunks.peek();
         if (!publishedNear && distance(pos) > PRIORITY_RADIUS) {
            publishedNear = true;
            return true;
         }
         var chunk = world.getChunkSource().getChunkNow(pos.x, pos.z);
         checks--;
         if (chunk != null) {
            var sections = chunk.getSections();
            while (nextSection < sections.length && budget > 0 && checks > 0) {
               int index = nextSection++;
               checks--;
               if (sections[index].hasOnlyAir()) continue;
               visit(sections[index], pos.getMinBlockX(), chunk.getMinBuildHeight() + 16 * index, pos.getMinBlockZ());
               budget--;
            }
            if (nextSection < sections.length) return false;
         }
         chunks.remove();
         nextSection = 0;
      }
      return finished();
   }

   private void visit(LevelChunkSection section, int x0, int y0, int z0) {
      for (int y = 0; y < 16; y++) {
         for (int z = 0; z < 16; z++) {
            for (int x = 0; x < 16; x++) {
               var state = section.getBlockState(x, y, z);
               if (!state.isAir()) best.offer(state.getBlock(), x0 + x, y0 + y, z0 + z);
            }
         }
      }
   }

   HashMap<Block, HashSet<BlockPos>> snapshot() {
      return best.snapshot();
   }
}
