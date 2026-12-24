package com.player2.playerengine.commands;

import com.player2.playerengine.PlayerEngineController;
import com.player2.playerengine.util.Debug;
import com.player2.playerengine.eventbus.EventBus;
import com.player2.playerengine.eventbus.Subscription;
import com.player2.playerengine.eventbus.events.BlockPlaceEvent;
import com.player2.playerengine.automaton.utils.accessor.ServerChunkManagerAccessor;
import com.player2.playerengine.trackers.blacklisting.WorldLocateBlacklist;
import com.player2.playerengine.util.Dimension;
import com.player2.playerengine.util.helpers.BaritoneHelper;
import com.player2.playerengine.util.helpers.WorldHelper;
import com.player2.playerengine.util.time.TimerGame;
import java.util.ArrayDeque;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.LinkedList;
import java.util.List;
import java.util.Optional;
import java.util.PriorityQueue;
import java.util.Queue;
import java.util.Map.Entry;
import java.util.function.Predicate;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.phys.Vec3;

public class BlockScanner {
   private static final int RESCAN_TICK_DELAY = 80;
   private static final int CACHED_POSITIONS_PER_BLOCK = 40;
   private final PlayerEngineController mod;
   private final Subscription<BlockPlaceEvent> blockPlaceSub;
   private final TimerGame rescanTimer = new TimerGame(1.0);
   private final HashMap<Block, HashSet<BlockPos>> trackedBlocks = new HashMap<>();
   private final HashMap<Block, HashSet<BlockPos>> scannedBlocks = new HashMap<>();
   private final HashMap<ChunkPos, Long> scannedChunks = new HashMap<>();
   private final WorldLocateBlacklist blacklist = new WorldLocateBlacklist();
   private HashMap<Block, HashSet<BlockPos>> cachedScannedBlocks = new HashMap<>();
   private Dimension scanDimension = Dimension.OVERWORLD;
   private ServerLevel scanWorld = null;
   private final Object scanLock = new Object();
   private volatile boolean scanning = false;
   private volatile boolean forceStop = false;
   private volatile boolean disposed = false;
   private volatile boolean snapshotReady = false;

   public BlockScanner(PlayerEngineController mod) {
      this.mod = mod;
      this.blockPlaceSub = EventBus.subscribe(BlockPlaceEvent.class, evt -> this.addBlock(evt.blockState.getBlock(), evt.blockPos));
   }

   public void dispose() {
      this.disposed = true;
      this.forceStop = true;
      EventBus.unsubscribe(this.blockPlaceSub);
      synchronized (this.scanLock) {
         this.snapshotReady = false;
         this.trackedBlocks.clear();
         this.scannedBlocks.clear();
         this.cachedScannedBlocks.clear();
         this.scannedChunks.clear();
      }
   }

   public void addBlock(Block block, BlockPos pos) {
      if (!this.isBlockAtPosition(pos, block)) {
         Debug.logInternal("INVALID SET: " + block + " " + pos);
      } else {
         if (this.trackedBlocks.containsKey(block)) {
            this.trackedBlocks.get(block).add(pos.immutable());
         } else {
            HashSet<BlockPos> set = new HashSet<>();
            set.add(pos.immutable());
            this.trackedBlocks.put(block, set);
         }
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
      if (world == null || world.isOutsideBuildHeight(pos)) return null;
      var source = world.getChunkSource();
      int chunkX = pos.getX() >> 4;
      int chunkZ = pos.getZ() >> 4;
      LevelChunk chunk = world.getServer().isSameThread() ? source.getChunkNow(chunkX, chunkZ)
         : ((ServerChunkManagerAccessor) source).automatone$getChunkNow(chunkX, chunkZ);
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
      this.forceStop = true;
      synchronized (this.scanLock) {
         this.snapshotReady = false;
         this.trackedBlocks.clear();
         this.scannedBlocks.clear();
         this.cachedScannedBlocks.clear();
         this.scannedChunks.clear();
      }
      this.rescanTimer.forceElapse();
      synchronized (this.blacklist) {
         this.blacklist.clear();
      }
   }

   private void publishSnapshot() {
      HashMap<Block, HashSet<BlockPos>> nextCache;
      synchronized (this.scanLock) {
         nextCache = new HashMap<>(this.scannedBlocks.size());
         for (Entry<Block, HashSet<BlockPos>> entry : this.scannedBlocks.entrySet()) {
            if (entry.getValue() != null) {
               nextCache.put(entry.getKey(), (HashSet<BlockPos>)entry.getValue().clone());
            }
         }
         this.snapshotReady = false;
      }
      this.cachedScannedBlocks = nextCache;
   }

   public void tick() {
      if (!this.disposed && this.mod.getWorld() != null && this.mod.getPlayer() != null) {
         ServerLevel world = this.mod.getWorld();
         Dimension dimension = WorldHelper.getCurrentDimension(this.mod);
         if (world != this.scanWorld || dimension != this.scanDimension) {
            this.reset();
            this.scanWorld = world;
            this.scanDimension = dimension;
         }
         if (this.snapshotReady) {
            this.publishSnapshot();
         }
         this.scanCloseBlocks();
         if (this.rescanTimer.elapsed() && !this.scanning) {
            this.publishSnapshot();
            ChunkPos playerChunk = this.mod.getPlayer().chunkPosition();
            Vec3 playerPos = this.mod.getPlayer().position();
            long gameTime = world.getGameTime();
            this.scanning = true;
            this.forceStop = false;
            this.rescanTimer.reset();
            Thread thread = new Thread(() -> {
               try {
                  this.rescan(world, playerChunk, playerPos, gameTime, 6);
               } catch (Exception failure) {
                  if (!this.disposed && !this.forceStop) failure.printStackTrace();
               } finally {
                  this.scanning = false;
               }
            }, "PlayerEngine block scan");
            thread.setDaemon(true);
            thread.start();
         }
      }
   }

   private void scanCloseBlocks() {
      for (Entry<Block, HashSet<BlockPos>> entry : this.cachedScannedBlocks.entrySet()) {
         if (!this.trackedBlocks.containsKey(entry.getKey())) {
            this.trackedBlocks.put(entry.getKey(), new HashSet<>());
         }

         this.trackedBlocks.get(entry.getKey()).clear();
         this.trackedBlocks.get(entry.getKey()).addAll(entry.getValue());
      }

      HashMap<Block, HashSet<BlockPos>> map = new HashMap<>();
      BlockPos pos = this.mod.getPlayer().blockPosition();

      for (int x = pos.getX() - 8; x <= pos.getX() + 8; x++) {
         for (int y = pos.getY() - 8; y < pos.getY() + 8; y++) {
            for (int z = pos.getZ() - 8; z <= pos.getZ() + 8; z++) {
               BlockPos p = new BlockPos(x, y, z);
               BlockState state = this.loadedBlockState(p);
               if (state != null && !state.isAir()) {
                  Block block = state.getBlock();
                  if (map.containsKey(block)) {
                     map.get(block).add(p);
                  } else {
                     HashSet<BlockPos> set = new HashSet<>();
                     set.add(p);
                     map.put(block, set);
                  }
               }
            }
         }
      }

      for (Entry<Block, HashSet<BlockPos>> entry : map.entrySet()) {
         this.getFirstFewPositions(entry.getValue(), this.mod.getPlayer().position());
         if (!this.trackedBlocks.containsKey(entry.getKey())) {
            this.trackedBlocks.put(entry.getKey(), new HashSet<>());
         }

         this.trackedBlocks.get(entry.getKey()).addAll(entry.getValue());
      }
   }

   private void rescan(ServerLevel world, ChunkPos playerChunkPos, Vec3 playerPos, long gameTime, int cutOffRadius) {
      ServerChunkManagerAccessor chunks = (ServerChunkManagerAccessor) world.getChunkSource();
      HashSet<ChunkPos> queued = new HashSet<>();
      Queue<BlockScanner.Node> queue = new ArrayDeque<>();
      queue.add(new BlockScanner.Node(playerChunkPos, 0));
      queued.add(playerChunkPos);
      boolean publishedPriority = false;

      while (!queue.isEmpty() && !this.forceStop && !this.disposed) {
         BlockScanner.Node node = queue.poll();
         if (!publishedPriority && node.distance > 2) {
            synchronized (this.scanLock) {
               if (this.forceStop || this.disposed) return;
               this.snapshotReady = true;
            }
            publishedPriority = true;
         }
         LevelChunk chunk = chunks.automatone$getChunkNow(node.pos.x, node.pos.z);
         if (chunk != null) {
            boolean isPriorityChunk = this.getChunkDist(node.pos, playerChunkPos) <= 2;
            Long lastScan;
            synchronized (this.scanLock) {
               lastScan = this.scannedChunks.get(node.pos);
            }
            if (isPriorityChunk || lastScan == null || gameTime - lastScan >= RESCAN_TICK_DELAY) {
               this.scanChunk(chunk, isPriorityChunk, gameTime);
            }
            ChunkPos[] neighbors = new ChunkPos[]{
               new ChunkPos(node.pos.x + 1, node.pos.z),
               new ChunkPos(node.pos.x - 1, node.pos.z),
               new ChunkPos(node.pos.x, node.pos.z + 1),
               new ChunkPos(node.pos.x, node.pos.z - 1)
            };
            for (ChunkPos neighbor : neighbors) {
               if (node.distance + 1 <= cutOffRadius && queued.add(neighbor)) {
                  queue.add(new BlockScanner.Node(neighbor, node.distance + 1));
               }
            }
         }
      }

      synchronized (this.scanLock) {
         if (this.disposed || this.forceStop) return;
         Iterator<ChunkPos> iterator = this.scannedChunks.keySet().iterator();

         while (iterator.hasNext()) {
            ChunkPos pos = iterator.next();
            int distance = this.getChunkDist(pos, playerChunkPos);
            if (distance > cutOffRadius) {
               iterator.remove();
            }
         }

         for (HashSet<BlockPos> set : this.scannedBlocks.values()) {
            if (set != null && set.size() >= CACHED_POSITIONS_PER_BLOCK) {
               this.getFirstFewPositions(set, playerPos);
            }
         }
         this.snapshotReady = true;
      }
   }

   private int getChunkDist(ChunkPos pos1, ChunkPos pos2) {
      return Math.abs(pos1.x - pos2.x) + Math.abs(pos1.z - pos2.z);
   }

   private void getFirstFewPositions(HashSet<BlockPos> set, Vec3 playerPos) {
      Queue<BlockPos> queue = new PriorityQueue<>(
         Comparator.comparingDouble(posx -> -BaritoneHelper.calculateGenericHeuristic(playerPos, WorldHelper.toVec3d(posx)))
      );

      for (BlockPos pos : set) {
         queue.add(pos);
         if (queue.size() > CACHED_POSITIONS_PER_BLOCK) {
            queue.poll();
         }
      }

      set.clear();

      for (int i = 0; i < CACHED_POSITIONS_PER_BLOCK && !queue.isEmpty(); i++) {
         set.add(queue.poll());
      }
   }

   private void scanChunk(LevelChunk chunk, boolean isPriorityChunk, long gameTime) {
      ChunkPos chunkPos = chunk.getPos();
      HashMap<Block, HashSet<BlockPos>> local = new HashMap<>();

      for (int x = chunkPos.getMinBlockX(); x <= chunkPos.getMaxBlockX(); x++) {
         for (int y = chunk.getMinBuildHeight(); y < chunk.getMaxBuildHeight(); y++) {
            for (int z = chunkPos.getMinBlockZ(); z <= chunkPos.getMaxBlockZ(); z++) {
               if (this.forceStop || this.disposed) {
                  return;
               }
               BlockPos p = new BlockPos(x, y, z);
               if (!this.isUnreachable(p)) {
                  BlockState state = chunk.getBlockState(p);
                  if (!state.isAir()) {
                     local.computeIfAbsent(state.getBlock(), ignored -> new HashSet<>()).add(p);
                  }
               }
            }
         }
      }

      synchronized (this.scanLock) {
         if (this.forceStop || this.disposed) {
            return;
         }
         this.scannedChunks.put(chunkPos, gameTime);
         for (Entry<Block, HashSet<BlockPos>> entry : local.entrySet()) {
            HashSet<BlockPos> set = this.scannedBlocks.get(entry.getKey());
            if (set != null) {
               if (set.size() <= 30000 || isPriorityChunk) {
                  set.addAll(entry.getValue());
               }
            } else {
               this.scannedBlocks.put(entry.getKey(), entry.getValue());
            }
         }
      }
   }

   private record Node(ChunkPos pos, int distance) {
   }
}
