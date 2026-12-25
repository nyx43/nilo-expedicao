package com.player2.playerengine.commands;

import com.player2.playerengine.PlayerEngineController;
import com.player2.playerengine.util.Debug;
import com.player2.playerengine.eventbus.EventBus;
import com.player2.playerengine.eventbus.Subscription;
import com.player2.playerengine.eventbus.events.BlockPlaceEvent;
import com.player2.playerengine.trackers.blacklisting.WorldLocateBlacklist;
import com.player2.playerengine.util.Dimension;
import com.player2.playerengine.util.helpers.BaritoneHelper;
import com.player2.playerengine.util.helpers.WorldHelper;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedList;
import java.util.List;
import java.util.Optional;
import java.util.function.Predicate;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.phys.Vec3;

public class BlockScanner {
   private static final int RESCAN_TICK_DELAY = 80;
   private final PlayerEngineController mod;
   private final Subscription<BlockPlaceEvent> blockPlaceSub;
   private final HashMap<Block, HashSet<BlockPos>> recentPlacements = new HashMap<>();
   private final HashMap<Block, HashSet<BlockPos>> trackedBlocks = new HashMap<>();
   private final WorldLocateBlacklist blacklist = new WorldLocateBlacklist();
   private HashMap<Block, HashSet<BlockPos>> cachedScannedBlocks = new HashMap<>();
   private Dimension scanDimension = Dimension.OVERWORLD;
   private ServerLevel scanWorld = null;
   private RegionalBlockScan scan;
   private long nextScan;
   private long nextCloseScan;
   private BlockPos lastCenter;
   private boolean disposed;

   public BlockScanner(PlayerEngineController mod) {
      this.mod = mod;
      this.blockPlaceSub = EventBus.subscribe(BlockPlaceEvent.class, evt -> this.addBlock(evt.blockState.getBlock(), evt.blockPos));
   }

   public void dispose() {
      this.disposed = true;
      EventBus.unsubscribe(this.blockPlaceSub);
      this.reset();
   }

   public void addBlock(Block block, BlockPos pos) {
      if (disposed) return;
      if (!this.isBlockAtPosition(pos, block)) {
         Debug.logInternal("INVALID SET: " + block + " " + pos);
      } else {
         var placed = pos.immutable();
         recentPlacements.computeIfAbsent(block, ignored -> new HashSet<>()).add(placed);
         trackedBlocks.computeIfAbsent(block, ignored -> new HashSet<>()).add(placed);
      }
   }

   public void requestBlockUnreachable(BlockPos pos, int allowedFailures) {
      synchronized (this.blacklist) {
         this.blacklist.blackListItem(this.mod, pos.immutable(), allowedFailures);
      }
   }

   public void requestBlockUnreachable(BlockPos pos) {
      this.requestBlockUnreachable(pos, 4);
   }

   public boolean isUnreachable(BlockPos pos) {
      synchronized (this.blacklist) {
         return this.blacklist.unreachable(pos);
      }
   }

   public List<BlockPos> getKnownLocationsIncludeUnreachable(Block... blocks) {
      List<BlockPos> locations = new LinkedList<>();

      for (Block block : blocks) {
         if (this.trackedBlocks.containsKey(block)) {
            for (BlockPos pos : this.trackedBlocks.get(block)) {
               if (this.matchesLoadedBlock(pos, block)) locations.add(pos);
            }
         }
      }

      return locations;
   }

   public List<BlockPos> getKnownLocations(Block... blocks) {
      List<BlockPos> locations = this.getKnownLocationsIncludeUnreachable(blocks);
      locations.removeIf(this::isUnreachable);
      return locations;
   }

   public Optional<BlockPos> getNearestWithinRange(Vec3 pos, double range, Block... blocks) {
      if (range <= 0.0) return Optional.empty();
      double rangeSquared = range * range;
      return this.getKnownLocations(blocks).stream()
         .filter(candidate -> candidate.distToCenterSqr(pos) < rangeSquared)
         .min(Comparator.comparingDouble(candidate -> candidate.distToCenterSqr(pos)));
   }

   public Optional<BlockPos> getNearestWithinRange(BlockPos pos, double range, Block... blocks) {
      return this.getNearestWithinRange(new Vec3(pos.getX(), pos.getY(), pos.getZ()), range, blocks);
   }

   public boolean anyFound(Block... blocks) {
      return this.anyFound(block -> true, blocks);
   }

   public boolean anyFound(Predicate<BlockPos> isValidTest, Block... blocks) {
      for (Block block : blocks) {
         if (this.trackedBlocks.containsKey(block)) {
            for (BlockPos pos : this.trackedBlocks.get(block)) {
               if (this.matchesLoadedBlock(pos, block) && !this.isUnreachable(pos) && isValidTest.test(pos)) {
                  return true;
               }
            }
         }
      }

      return false;
   }

   public Optional<BlockPos> getNearestBlock(Block... blocks) {
      return this.getNearestBlock(this.mod.getPlayer().position().add(0.0, 0.6F, 0.0), blocks);
   }

   public Optional<BlockPos> getNearestBlock(Vec3 pos, Block... blocks) {
      return this.getNearestBlock(pos, p -> true, blocks);
   }

   public Optional<BlockPos> getNearestBlock(Predicate<BlockPos> isValidTest, Block... blocks) {
      return this.getNearestBlock(this.mod.getPlayer().position().add(0.0, 0.6F, 0.0), isValidTest, blocks);
   }

   public Optional<BlockPos> getNearestBlock(Vec3 pos, Predicate<BlockPos> isValidTest, Block... blocks) {
      Optional<BlockPos> closest = Optional.empty();

      for (Block block : blocks) {
         Optional<BlockPos> p = this.getNearestBlock(block, isValidTest, pos);
         if (p.isPresent()) {
            if (closest.isEmpty()) {
               closest = p;
            } else if (BaritoneHelper.calculateGenericHeuristic(pos, WorldHelper.toVec3d(closest.get()))
               > BaritoneHelper.calculateGenericHeuristic(pos, WorldHelper.toVec3d(p.get()))) {
               closest = p;
            }
         }
      }

      return closest;
   }

   public Optional<BlockPos> getNearestBlock(Block block, Vec3 fromPos) {
      return this.getNearestBlock(block, pos -> true, fromPos);
   }

   public Optional<BlockPos> getNearestBlock(Block block, Predicate<BlockPos> isValidTest, Vec3 fromPos) {
      BlockPos pos = null;
      double nearest = Double.POSITIVE_INFINITY;
      if (!this.trackedBlocks.containsKey(block)) {
         return Optional.empty();
      } else {
         for (BlockPos p : this.trackedBlocks.get(block)) {
            if (this.matchesLoadedBlock(p, block) && !this.isUnreachable(p) && isValidTest.test(p)) {
               double dist = BaritoneHelper.calculateGenericHeuristic(fromPos, WorldHelper.toVec3d(p));
               if (dist < nearest) {
                  nearest = dist;
                  pos = p;
               }
            }
         }

         return pos != null ? Optional.of(pos) : Optional.empty();
      }
   }

   public boolean anyFoundWithinDistance(double distance, Block... blocks) {
      return this.anyFoundWithinDistance(this.mod.getPlayer().position().add(0.0, 0.6F, 0.0), distance, blocks);
   }

   public boolean anyFoundWithinDistance(Vec3 pos, double distance, Block... blocks) {
      return this.getNearestWithinRange(pos, distance, blocks).isPresent();
   }

   public double distanceToClosest(Block... blocks) {
      return this.distanceToClosest(this.mod.getPlayer().position().add(0.0, 0.6F, 0.0), blocks);
   }

   public double distanceToClosest(Vec3 pos, Block... blocks) {
      return Math.sqrt(this.getKnownLocations(blocks).stream()
         .mapToDouble(candidate -> candidate.distToCenterSqr(pos))
         .min().orElse(Double.POSITIVE_INFINITY));
   }

   private boolean matchesLoadedBlock(BlockPos pos, Block block) {
      BlockState state = this.loadedBlockState(pos);
      return state != null && state.is(block);
   }

   private BlockState loadedBlockState(BlockPos pos) {
      ServerLevel world = this.mod.getWorld();
      if (disposed || world == null || !world.getServer().isSameThread() || world.isOutsideBuildHeight(pos)) return null;
      var source = world.getChunkSource();
      int chunkX = pos.getX() >> 4;
      int chunkZ = pos.getZ() >> 4;
      LevelChunk chunk = source.getChunkNow(chunkX, chunkZ);
      return chunk == null ? null : chunk.getBlockState(pos);
   }

   public boolean isBlockAtPosition(BlockPos pos, Block... blocks) {
      if (this.isUnreachable(pos)) return false;
      BlockState state = this.loadedBlockState(pos);
      if (state == null) return false;
      for (Block block : blocks) {
         if (state.is(block) || (state.isAir() && WorldHelper.isAir(block))) return true;
      }
      return false;
   }

   public void reset() {
      scan = null;
      scanWorld = null;
      lastCenter = null;
      nextScan = Long.MIN_VALUE;
      nextCloseScan = Long.MIN_VALUE;
      trackedBlocks.clear();
      recentPlacements.clear();
      cachedScannedBlocks.clear();
      synchronized (blacklist) {
         blacklist.clear();
      }
   }

   public void tick() {
      if (disposed || mod.getPlayer() == null) return;
      ServerLevel world = mod.getWorld();
      if (world == null || !world.getServer().isSameThread()) return;
      Dimension dimension = WorldHelper.getCurrentDimension(mod);
      if (world != scanWorld || dimension != scanDimension) {
         reset();
         scanWorld = world;
         scanDimension = dimension;
      }
      var center = mod.getPlayer().chunkPosition();
      long now = world.getGameTime();
      if (scan != null && !scan.covers(center) || lastCenter != null && !lastCenter.closerThan(mod.getPlayer().blockPosition(), 48)) {
         cachedScannedBlocks.clear();
         scan = null;
         nextScan = now;
      }
      if (scan == null && now >= nextScan) {
         scan = new RegionalBlockScan(center, mod.getPlayer().position());
         nextScan = now + RESCAN_TICK_DELAY;
      }
      boolean published = scan != null && scan.advance(world);
      if (published) {
         cachedScannedBlocks = scan.snapshot();
         if (scan.finished()) scan = null;
      }
      BlockPos feet = mod.getPlayer().blockPosition();
      if (published || !feet.equals(lastCenter) || now >= nextCloseScan) {
         refreshNearby(feet);
         lastCenter = feet.immutable();
         nextCloseScan = now + 4;
      }
   }

   // Camada local separada da busca regional. As consultas revalidam cada posição no mundo.
   private void refreshNearby(BlockPos pos) {
      trackedBlocks.clear();
      var nearby = new NearestBlocks(mod.getPlayer().position());
      var cursor = new BlockPos.MutableBlockPos();
      for (int x = pos.getX() - 8; x <= pos.getX() + 8; x++) {
         for (int z = pos.getZ() - 8; z <= pos.getZ() + 8; z++) {
            LevelChunk chunk = scanWorld.getChunkSource().getChunkNow(x >> 4, z >> 4);
            if (chunk == null) continue;
            for (int y = pos.getY() - 8; y < pos.getY() + 8; y++) {
               BlockState state = chunk.getBlockState(cursor.set(x, y, z));
               if (!state.isAir()) nearby.offer(state.getBlock(), x, y, z);
            }
         }
      }
      trackedBlocks.putAll(nearby.snapshot());
      cachedScannedBlocks.forEach((block, positions) -> trackedBlocks.computeIfAbsent(block, ignored -> new HashSet<>()).addAll(positions));
      recentPlacements.forEach((block, positions) -> {
         positions.removeIf(p -> !matchesLoadedBlock(p, block) || !p.closerThan(pos, 112));
         if (!positions.isEmpty()) trackedBlocks.computeIfAbsent(block, ignored -> new HashSet<>()).addAll(positions);
      });
      recentPlacements.values().removeIf(HashSet::isEmpty);
   }
}
