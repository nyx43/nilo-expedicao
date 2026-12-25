package com.player2.playerengine.tasks.resources;

import com.player2.playerengine.PlayerEngineController;
import com.player2.playerengine.TaskCatalogue;
import com.player2.playerengine.util.Debug;
import com.player2.playerengine.automaton.pathing.movement.MovementHelper;
import com.player2.playerengine.multiversion.ToolMaterialVer;
import com.player2.playerengine.multiversion.blockpos.BlockPosVer;
import com.player2.playerengine.tasks.AbstractDoToClosestObjectTask;
import com.player2.playerengine.tasks.ResourceTask;
import com.player2.playerengine.tasks.construction.DestroyBlockTask;
import com.player2.playerengine.automaton.api.utils.input.Input;
import com.player2.playerengine.util.helpers.LookHelper;
import com.player2.playerengine.tasks.movement.GetWithinRangeOfBlockTask;
import com.player2.playerengine.tasks.movement.PickupDroppedItemTask;
import com.player2.playerengine.tasks.base.Task;
import com.player2.playerengine.util.ItemTarget;
import com.player2.playerengine.util.MiningRequirement;
import com.player2.playerengine.util.helpers.StorageHelper;
import com.player2.playerengine.util.helpers.WorldHelper;
import com.player2.playerengine.util.progresscheck.MiningProgressChecker;
import com.player2.playerengine.util.slots.CursorSlot;
import com.player2.playerengine.util.slots.PlayerSlot;
import com.player2.playerengine.util.time.TimerGame;
import java.util.ArrayList;
import java.util.ArrayDeque;
import java.util.HashSet;
import java.util.Comparator;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Optional;
import java.util.Map;
import java.util.function.Predicate;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.Tuple;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.DiggerItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.FallingBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

public class MineAndCollectTask extends ResourceTask {
   private final Block[] blocksToMine;
   private final MiningRequirement requirement;
   private final TimerGame cursorStackTimer = new TimerGame(3.0);
   private final MineAndCollectTask.MineOrCollectTask subtask;
   private Task spareTask;

   public MineAndCollectTask(ItemTarget[] itemTargets, Block[] blocksToMine, MiningRequirement requirement) {
      super(itemTargets);
      this.requirement = requirement;
      this.blocksToMine = blocksToMine;
      this.subtask = new MineAndCollectTask.MineOrCollectTask(this.blocksToMine, itemTargets);
   }

   public MineAndCollectTask(ItemTarget[] blocksToMine, MiningRequirement requirement) {
      this(blocksToMine, itemTargetToBlockList(blocksToMine), requirement);
   }

   public MineAndCollectTask(ItemTarget target, Block[] blocksToMine, MiningRequirement requirement) {
      this(new ItemTarget[]{target}, blocksToMine, requirement);
   }

   public MineAndCollectTask(Item item, int count, Block[] blocksToMine, MiningRequirement requirement) {
      this(new ItemTarget(item, count), blocksToMine, requirement);
   }

   public static Block[] itemTargetToBlockList(ItemTarget[] targets) {
      List<Block> result = new ArrayList<>(targets.length);

      for (ItemTarget target : targets) {
         for (Item item : target.getMatches()) {
            Block block = Block.byItem(item);
            if (block != null && !WorldHelper.isAir(block)) {
               result.add(block);
            }
         }
      }

      return result.toArray(Block[]::new);
   }

   @Override
   protected void onResourceStart(PlayerEngineController mod) {
      mod.getBehaviour().push();
      mod.getBehaviour().addProtectedItems(Items.WOODEN_PICKAXE, Items.STONE_PICKAXE, Items.IRON_PICKAXE, Items.DIAMOND_PICKAXE, Items.NETHERITE_PICKAXE);
      this.subtask.resetSearch();
   }

   @Override
   protected boolean shouldAvoidPickingUp(PlayerEngineController mod) {
      return true;
   }

   @Override
   protected Task onResourceTick(PlayerEngineController mod) {
      if (!StorageHelper.miningRequirementMet(mod, this.requirement)) {
         return new SatisfyMiningRequirementTask(this.requirement);
      } else {
         if (this.spareTask != null && (this.spareTask.controller == null
               || !this.spareTask.isFinished() && !this.spareTask.stopped())) return this.spareTask;
         this.spareTask = null;
         boolean breaking = mod.getEntity() instanceof com.player2.playerengine.automaton.api.entity.IInteractionManagerProvider provider
               && provider.getInteractionManager().getActiveMiningPos() != null;
         if (!breaking && mod.getBaritone().getPathingBehavior().isSafeToCancel()) {
            this.spareTask = this.planSpare(mod);
            if (this.spareTask != null) return this.spareTask;
         }
         if (this.subtask.isMining()) {
            this.makeSureToolIsEquipped(mod);
         }

         return (Task)(this.subtask.wasWandering() && this.isInWrongDimension(mod) && !mod.getBlockScanner().anyFound(this.blocksToMine)
            ? this.getToCorrectDimensionTask(mod)
            : this.subtask);
      }
   }

   private Task planSpare(PlayerEngineController mod) {
      if (!mod.getFoodChain().missionSurvivalEnabled() || this.requirement == MiningRequirement.HAND
         || this.requirement == MiningRequirement.DIAMOND || this.blocksToMine.length == 0) return null;
      int remaining = 0;
      for (var target : this.getItemTargets()) {
         remaining += Math.max(0, target.getTargetCount() - mod.getItemStorage().getItemCount(target));
      }
      if (remaining < 1) return null;
      boolean economy = mod.getExtraBaritoneSettings().isPickaxeEconomy();
      var storage = mod.getItemStorage();
      Item pickaxe = this.requirement.getMinimumPickaxe();
      if (!economy && this.requirement != MiningRequirement.IRON && storage.getItemCount(Items.IRON_INGOT) >= 3
         && (storage.getItemCount(Items.IRON_PICKAXE) > 0 || remaining >= 4)) {
         pickaxe = Items.IRON_PICKAXE;
      }
      BlockState sample = this.blocksToMine[0].defaultBlockState();
      int targetTier = com.player2.playerengine.automaton.utils.ToolSet.toolTierRank(pickaxe.getDefaultInstance());
      int uses = 0;
      for (ItemStack stack : storage.getItemStacksPlayerInventory(true)) {
         if (!stack.is(net.minecraft.tags.ItemTags.PICKAXES) || !stack.isCorrectToolForDrops(sample)) continue;
         if (economy && com.player2.playerengine.automaton.utils.ToolSet.toolTierRank(stack) > targetTier) continue;
         uses += Math.max(0, stack.getMaxDamage() - stack.getDamageValue());
      }
      int projectedUses = remaining * 3 + 12;
      if (remaining < 2 && uses > 3) return null;
      if (uses >= projectedUses) return null;
      int count = storage.getItemCount(pickaxe);
      int stickUnits = storage.getItemCount(Items.STICK);
      int plankUnits = storage.getItemStacksPlayerInventory(true).stream()
         .filter(stack -> stack.is(net.minecraft.tags.ItemTags.PLANKS)).mapToInt(ItemStack::getCount).sum();
      int maxBySticks = (stickUnits + (plankUnits / 2) * 4) / 2;
      int headUnits = switch (pickaxe == Items.IRON_PICKAXE ? MiningRequirement.IRON : this.requirement) {
         case WOOD -> plankUnits;
         case STONE -> storage.getItemCount(Items.COBBLESTONE, Items.COBBLED_DEEPSLATE, Items.BLACKSTONE);
         case IRON -> storage.getItemCount(Items.IRON_INGOT);
         default -> 0;
      };
      int maxByHeads = headUnits / 3;
      int freeSlots = 0;
      for (ItemStack stack : mod.getInventory().main) {
         if (stack.isEmpty()) freeSlots++;
      }
      int usesPerPick = Math.max(1, pickaxe.getDefaultInstance().getMaxDamage() - 4);
      int needed = (int) Math.ceil((double) (projectedUses - uses) / usesPerPick);
      int sparesToCraft = Math.min(Math.min(4, needed), Math.min(Math.min(maxByHeads, maxBySticks), freeSlots));
      if (sparesToCraft <= 0) return null;
      return TaskCatalogue.getItemTask(pickaxe, count + sparesToCraft);
   }

   @Override
   protected void onResourceStop(PlayerEngineController mod, Task interruptTask) {
      this.spareTask = null;
      mod.getBehaviour().pop();
   }

   @Override
   protected boolean isEqualResource(ResourceTask other) {
      return other instanceof MineAndCollectTask task ? Arrays.equals((Object[])task.blocksToMine, (Object[])this.blocksToMine) : false;
   }

   @Override
   protected String toDebugStringName() {
      return "Mine And Collect";
   }

   private void makeSureToolIsEquipped(PlayerEngineController mod) {
      if (this.cursorStackTimer.elapsed() && !mod.getFoodChain().needsToEat()) {
         assert this.controller.getPlayer() != null;

         ItemStack cursorStack = StorageHelper.getItemStackInCursorSlot(this.controller);
         if (cursorStack != null && !cursorStack.isEmpty()) {
            Item item = cursorStack.getItem();
            if (item.isCorrectToolForDrops(cursorStack, mod.getWorld().getBlockState(this.subtask.miningPos()))) {
               Item currentlyEquipped = StorageHelper.getItemStackInSlot(PlayerSlot.getEquipSlot(mod.getInventory())).getItem();
               if (item instanceof DiggerItem) {
                  if (currentlyEquipped instanceof DiggerItem currentPick) {
                     DiggerItem swapPick = (DiggerItem)item;
                     if (ToolMaterialVer.getMiningLevel(swapPick) > ToolMaterialVer.getMiningLevel(currentPick)) {
                        mod.getSlotHandler().forceEquipSlot(this.controller, CursorSlot.SLOT);
                     }
                  } else {
                     mod.getSlotHandler().forceEquipSlot(this.controller, CursorSlot.SLOT);
                  }
               }
            }
         }

         this.cursorStackTimer.reset();
      }
   }

   private static final class LateralStep extends Task {
      private final BlockPos feet;

      private LateralStep(BlockPos feet) {
         this.feet = feet;
      }

      @Override
      protected void onStart() {
         this.controller.getBaritone().getPathingBehavior().forceCancel();
      }

      @Override
      protected Task onTick() {
         var player = this.controller.getPlayer();
         Vec3 center = Vec3.atCenterOf(this.feet);
         LookHelper.lookAt(this.controller, new Vec3(center.x, player.getEyeY(), center.z), false);
         this.controller.getInputControls().hold(Input.SNEAK);
         this.controller.getInputControls().hold(Input.MOVE_FORWARD);
         return null;
      }

      @Override
      protected void onStop(Task interruptTask) {
         this.controller.getInputControls().release(Input.MOVE_FORWARD);
         this.controller.getInputControls().release(Input.SNEAK);
      }

      @Override protected boolean isEqual(Task other) { return other instanceof LateralStep step && this.feet.equals(step.feet); }
      @Override protected String toDebugString() { return "Moving to lateral support " + this.feet.toShortString(); }
   }

   private static final class LateralBreak extends Task {
      private final BlockPos target;
      private boolean startedBreaking;

      private LateralBreak(BlockPos target) {
         this.target = target;
      }

      @Override
      protected void onStart() {
         this.startedBreaking = false;
         this.controller.getBaritone().getPathingBehavior().forceCancel();
      }

      @Override
      protected Task onTick() {
         var reach = LookHelper.getReach(this.controller, this.target, Direction.UP);
         if (reach.isEmpty()) reach = LookHelper.getReach(this.controller, this.target);
         if (reach.isEmpty() || !WorldHelper.canBreak(this.controller, this.target)) {
            return null;
         }
         var player = this.controller.getPlayer();
         var context = this.controller.getBaritone().getEntityContext();
         var interaction = context.playerController();
         LookHelper.lookAt(this.controller, reach.get());
         if (!this.startedBreaking) {
            var state = this.controller.getWorld().getBlockState(this.target);
            StorageHelper.getBestToolSlot(this.controller, state).ifPresent(
               slot -> this.controller.getSlotHandler().forceEquipSlot(this.controller, slot));
            this.startedBreaking = interaction.clickBlock(this.target, Direction.UP);
         } else {
            this.startedBreaking = interaction.onPlayerDamageBlock(this.target, Direction.UP);
         }
         if (this.startedBreaking) {
            player.swing(net.minecraft.world.InteractionHand.MAIN_HAND);
         }
         return null;
      }

      @Override
      protected void onStop(Task interruptTask) {
         this.controller.getBaritone().getEntityContext().playerController().resetBlockRemoving();
      }

      @Override protected boolean isEqual(Task other) { return other instanceof LateralBreak dig && this.target.equals(dig.target); }
      @Override protected String toDebugString() { return "Mining from lateral support at " + this.target.toShortString(); }
   }

   public static class MineOrCollectTask extends AbstractDoToClosestObjectTask<Object> {
      private final Block[] blocks;
      private final ItemTarget[] targets;
      private static final int STALLED_TARGET_COOLDOWN_TICKS = 1200;
      private static final Direction[] LATERAL_DIRECTIONS = { Direction.NORTH, Direction.EAST, Direction.SOUTH, Direction.WEST };
      private final Map<BlockPos, Integer> stalledUntil = new HashMap<>();
      private final MiningProgressChecker progressChecker = new MiningProgressChecker();
      private final Task pickupTask;
      private DestroyBlockTask activeDestroyTask;
      private BlockPos lateralFeet;
      private BlockPos miningPos;

      public MineOrCollectTask(Block[] blocks, ItemTarget[] targets) {
         this.blocks = blocks;
         this.targets = targets;
         this.pickupTask = new PickupDroppedItemTask(targets, true);
      }

      @Override
      protected Vec3 getPos(PlayerEngineController mod, Object obj) {
         if (obj instanceof BlockPos b) {
            return WorldHelper.toVec3d(b);
         } else if (obj instanceof ItemEntity item) {
            return item.position();
         } else {
            throw new UnsupportedOperationException(
               "Shouldn't try to get the position of object " + obj + " of type " + (obj != null ? obj.getClass().toString() : "(null object)")
            );
         }
      }

      @Override
      protected Optional<Object> getClosestTo(PlayerEngineController mod, Vec3 pos) {
         Tuple<Double, Optional<ItemEntity>> closestDrop = getClosestItemDrop(mod, pos, this.targets);
         if (mod.getExtraBaritoneSettings().isInteractionPaused()) {
            return closestDrop.getB().map(Object.class::cast);
         }

         // A nearby drop that completes the order takes priority over breaking another block.
         // Count only items already collected plus this actual, reachable stack.
         if (closestDrop.getB().isPresent()) {
            ItemEntity drop = closestDrop.getB().get();
            if (drop.isAlive() && drop.distanceToSqr(pos) <= 36 && Arrays.stream(this.targets).anyMatch(target ->
                  target.matches(drop.getItem().getItem())
                  && mod.getItemStorage().getItemCount(target) + drop.getItem().getCount() >= target.getTargetCount())) {
               return Optional.of(drop);
            }
         }
         if (this.miningPos == null && !mod.getBaritoneSettings().allowDiggingDown.get()) {
            BlockPos underfoot = mod.getPlayer().blockPosition().below();
            if (this.isValid(mod, underfoot)) {
               return Optional.of(underfoot);
            }
         }

         // Reconsidering neighbouring blocks every tick could restart both the route and its timeout.
         Tuple<Double, Optional<BlockPos>> closestBlock = this.miningPos != null
            ? new Tuple<>(BlockPosVer.getSquaredDistance(this.miningPos, pos), Optional.of(this.miningPos))
            : this.selectBlock(mod, pos);
         return closestDrop.getA() <= closestBlock.getA()
            ? closestDrop.getB().map(Object.class::cast)
            : closestBlock.getB().map(Object.class::cast);
      }

      private Tuple<Double, Optional<BlockPos>> selectBlock(PlayerEngineController mod, Vec3 origin) {
         if (!mod.getFoodChain().missionSurvivalEnabled() || !Arrays.stream(this.blocks)
               .anyMatch(block -> block.builtInRegistryHolder().is(net.minecraft.tags.BlockTags.COAL_ORES)
                     || block.builtInRegistryHolder().is(net.minecraft.tags.BlockTags.IRON_ORES)
                     || block.builtInRegistryHolder().is(net.minecraft.tags.BlockTags.DIAMOND_ORES)
                     || block.builtInRegistryHolder().is(net.minecraft.tags.BlockTags.LAPIS_ORES)
                     || block.builtInRegistryHolder().is(net.minecraft.tags.BlockTags.GOLD_ORES)
                     || block.builtInRegistryHolder().is(net.minecraft.tags.BlockTags.REDSTONE_ORES))) {
            return getClosestBlock(mod, origin, pos -> !this.stalledUntil.containsKey(pos), this.blocks);
         }
         var known = new HashSet<>(mod.getBlockScanner().getKnownLocations(this.blocks));
         // Newly exposed ore can be available before the scanner publishes its next snapshot.
         for (BlockPos candidate : BlockPos.withinManhattan(mod.getPlayer().blockPosition(), 5, 3, 5)) {
            if (isLoaded(mod, candidate)
               && Arrays.asList(this.blocks).contains(mod.getWorld().getBlockState(candidate).getBlock())) {
               known.add(candidate.immutable());
            }
         }
         // Após um veto, tentar outra frente antes de testar o veio inteiro pela mesma entrada.
         // Manter os vizinhos como alternativa se não existir rota independente.
         var candidates = known.stream()
            .filter(pos -> !this.stalledUntil.containsKey(pos))
            .sorted(Comparator.<BlockPos, Boolean>comparing(this::nearRejectedTarget)
               .thenComparingDouble(pos ->
                  com.player2.playerengine.util.helpers.BaritoneHelper.calculateGenericHeuristic(origin, Vec3.atCenterOf(pos)))
               .thenComparingLong(BlockPos::asLong))
            .filter(pos -> this.isValid(mod, pos)).limit(12).toList();
         BlockPos best = null;
         double score = Double.POSITIVE_INFINITY;
         for (BlockPos pos : candidates) {
            if (best != null && this.nearRejectedTarget(pos) && !this.nearRejectedTarget(best)) break;
            int ore = this.veinSize(mod, pos);
            double approach = com.player2.playerengine.util.helpers.BaritoneHelper.calculateGenericHeuristic(origin, Vec3.atCenterOf(pos));
            double perOre = (12 + approach) / Math.sqrt(ore);
            if (perOre < score) {
               score = perOre;
               best = pos;
            }
         }
         return best == null ? new Tuple<>(Double.POSITIVE_INFINITY, Optional.empty())
            : new Tuple<>(BlockPosVer.getSquaredDistance(best, origin), Optional.of(best));
      }

      private boolean nearRejectedTarget(BlockPos pos) {
         if (this.stalledUntil.isEmpty()) return false;
         for (Direction direction : Direction.values()) {
            if (this.stalledUntil.containsKey(pos.relative(direction))) return true;
         }
         return false;
      }

      private int veinSize(PlayerEngineController mod, BlockPos start) {
         var queue = new ArrayDeque<BlockPos>();
         var seen = new HashSet<BlockPos>();
         queue.add(start);
         seen.add(start);
         int count = 0;
         while (!queue.isEmpty() && count < 16) {
            BlockPos pos = queue.remove();
            count++;
            for (Direction face : Direction.values()) {
               BlockPos next = pos.relative(face);
               if (seen.add(next) && next.distManhattan(start) <= 6 && isLoaded(mod, next)
                  && !this.stalledUntil.containsKey(next) && !mod.getBlockScanner().isUnreachable(next)
                  && Arrays.asList(this.blocks).contains(mod.getWorld().getBlockState(next).getBlock())
                  && !mod.getExtraBaritoneSettings().shouldAvoidBreaking(next)) {
                  queue.add(next);
               }
            }
         }
         return count;
      }

      public static Tuple<Double, Optional<ItemEntity>> getClosestItemDrop(PlayerEngineController mod, Vec3 pos, ItemTarget... items) {
         Optional<ItemEntity> closestDrop = Optional.empty();
         if (mod.getEntityTracker().itemDropped(items)) {
            closestDrop = mod.getEntityTracker().getClosestItemDrop(pos, items);
         }

         return new Tuple(closestDrop.<Double>map(itemEntity -> itemEntity.distanceToSqr(pos) + 10.0).orElse(Double.POSITIVE_INFINITY), closestDrop);
      }

      public static Tuple<Double, Optional<BlockPos>> getClosestBlock(PlayerEngineController mod, Vec3 pos, Block... blocks) {
         return getClosestBlock(mod, pos, check -> true, blocks);
      }

      private static Tuple<Double, Optional<BlockPos>> getClosestBlock(
         PlayerEngineController mod, Vec3 pos, Predicate<BlockPos> eligible, Block... blocks
      ) {
         Optional<BlockPos> closestBlock = mod.getBlockScanner()
            .getNearestBlock(pos, check -> eligible.test(check) && !mod.getBlockScanner().isUnreachable(check) && canTarget(mod, check), blocks);
         return new Tuple(closestBlock.<Double>map(blockPos -> BlockPosVer.getSquaredDistance(blockPos, pos)).orElse(Double.POSITIVE_INFINITY), closestBlock);
      }

      private static boolean canTarget(PlayerEngineController mod, BlockPos pos) {
         return isLoaded(mod, pos) && WorldHelper.canBreak(mod, pos);
      }



      private static boolean isLoaded(PlayerEngineController mod, BlockPos pos) {
         return mod.getChunkTracker().isChunkLoaded(pos);
      }

      private static Optional<BlockPos> findSafeLateralStandingPosition(PlayerEngineController mod, BlockPos target) {
         if (!isLoaded(mod, target)) {
            return Optional.empty();
         }

         for (Direction direction : LATERAL_DIRECTIONS) {
            BlockPos support = target.relative(direction);
            BlockPos feet = support.above();
            if (!support.equals(target) && isSafeStandingPosition(mod, feet)) {
               return Optional.of(feet);
            }
         }

         // Let pathfinding clear a doorway, never the floor. Recheck the standing space on arrival.
         for (Direction direction : LATERAL_DIRECTIONS) {
            BlockPos feet = target.relative(direction).above();
            if (isSafeStandingPosition(mod, feet, true)) return Optional.of(feet);
         }
         return Optional.empty();
      }

      private static boolean isSafeStandingPosition(PlayerEngineController mod, BlockPos feet) {
         return isSafeStandingPosition(mod, feet, false);
      }

      private static boolean isSafeStandingPosition(PlayerEngineController mod, BlockPos feet, boolean allowClearing) {
         BlockPos support = feet.below();
         BlockPos head = feet.above();
         if (!isLoaded(mod, support) || !isLoaded(mod, feet) || !isLoaded(mod, head)) {
            return false;
         }

         var world = mod.getWorld();
         // Uma passagem aberta sob areia, cascalho ou líquido deixa de ser segura ao retirar o teto.
         if (allowClearing && !isClearStandingSpace(mod, head)) {
            if (!isLoaded(mod, head.above())) return false;
            var ceiling = world.getBlockState(head.above());
            if (ceiling.getBlock() instanceof FallingBlock || isLiquidOrHazard(ceiling)) return false;
         }
         BlockState supportState = world.getBlockState(support);
         if (isLiquidOrHazard(supportState) || supportState.getBlock() instanceof FallingBlock
            || !supportState.isFaceSturdy(world, support, Direction.UP)) {
            return false;
         }
         for (BlockPos pos : List.of(feet, head)) {
            if (isClearStandingSpace(mod, pos)) continue;
            var state = world.getBlockState(pos);
            if (!allowClearing || state.hasBlockEntity() || isLiquidOrHazard(state)
                  || state.getBlock() instanceof FallingBlock || !WorldHelper.canBreak(mod, pos)) return false;
         }

         for (Direction direction : LATERAL_DIRECTIONS) {
            if (!isLoaded(mod, feet.relative(direction))
               || isLiquidOrHazard(mod.getWorld().getBlockState(feet.relative(direction)))
               || isLiquidOrHazard(mod.getWorld().getBlockState(head.relative(direction)))) {
               return false;
            }
         }

         return true;
      }

      private static boolean isLiquidOrHazard(BlockState state) {
         return !state.getFluidState().isEmpty()
            || MovementHelper.isWater(state)
            || MovementHelper.isLava(state)
            || MovementHelper.avoidWalkingInto(state);
      }

      private static boolean isClearStandingSpace(PlayerEngineController mod, BlockPos pos) {
         BlockState state = mod.getWorld().getBlockState(pos);
         return state.getFluidState().isEmpty()
            && !MovementHelper.isWater(state)
            && !MovementHelper.isLava(state)
            && !MovementHelper.avoidWalkingInto(state)
            && state.getCollisionShape(mod.getWorld(), pos).isEmpty();
      }

      @Override
      protected Vec3 getOriginPos(PlayerEngineController mod) {
         return mod.getPlayer().position();
      }

      @Override
      protected Task onTick() {
         PlayerEngineController mod = this.controller;
         int tick = mod.getWorld().getServer().getTickCount();
         this.stalledUntil.values().removeIf(until -> tick - until >= 0);

         if (this.miningPos != null && !this.isValid(mod, this.miningPos)) {
            this.miningPos = null;
            this.activeDestroyTask = null;
         }

         if (this.miningPos != null
            && this.activeDestroyTask != null
            && this.miningPos.equals(this.activeDestroyTask.getPos())
            && this.activeDestroyTask.hasFailed()) {
            this.rejectTarget(mod, this.miningPos, "Path failed to");
         } else if (this.miningPos != null && !this.progressChecker.check(mod)) {
            this.rejectTarget(mod, this.miningPos, "Mining stalled at");
         }

         return super.onTick();
      }

      private void rejectTarget(PlayerEngineController mod, BlockPos target, String reason) {
         int stalledTicks = this.progressChecker.ticksSinceProgress(mod);
         com.player2.playerengine.util.EngineDiagnosticListener listener = mod.getDiagnosticListener();
         if (listener != null) {
            String blockId = mod.getWorld() != null && mod.getWorld().isLoaded(target)
               ? net.minecraft.core.registries.BuiltInRegistries.BLOCK.getKey(mod.getWorld().getBlockState(target).getBlock()).toString()
               : "desconhecido";
            listener.onTargetRejected(target, blockId, reason, stalledTicks);
         }
         int tick = mod.getWorld().getServer().getTickCount();
         this.stalledUntil.put(target, tick + STALLED_TARGET_COOLDOWN_TICKS);
         mod.getBlockScanner().requestBlockUnreachable(target, 1);
         var builder = mod.getBaritone().getBuilderProcess();
         if (builder.isActive()) {
            builder.onLostControl();
         }
         mod.getBaritone().getPathingBehavior().forceCancel();
         Debug.logMessage(reason + " " + target.toShortString() + "; looking for another target.");
         this.resetSearch();
         this.activeDestroyTask = null;
         this.miningPos = null;
         this.lateralFeet = null;
         this.progressChecker.reset();
      }

      @Override
      protected Task getGoalTask(Object obj) {
         if (!(obj instanceof BlockPos newPos)) {
            if (obj instanceof ItemEntity) {
               this.activeDestroyTask = null;
               this.miningPos = null;
               this.lateralFeet = null;
               return this.pickupTask;
            } else {
               throw new UnsupportedOperationException(
                  "Shouldn't try to get the goal from object " + obj + " of type " + (obj != null ? obj.getClass().toString() : "(null object)")
               );
            }
         }

         if (!newPos.equals(this.miningPos)) {
            this.progressChecker.reset();
            this.lateralFeet = null;
            this.activeDestroyTask = null;
            com.player2.playerengine.util.EngineDiagnosticListener listener = this.controller.getDiagnosticListener();
            if (listener != null) {
               String blockId = this.controller.getWorld() != null && this.controller.getWorld().isLoaded(newPos)
                  ? net.minecraft.core.registries.BuiltInRegistries.BLOCK.getKey(this.controller.getWorld().getBlockState(newPos).getBlock()).toString()
                  : "desconhecido";
               listener.onMiningTarget(newPos, blockId, "MineOrCollectTask", "-");
            }
         }

         this.miningPos = newPos;
         PlayerEngineController mod = this.controller;
         BlockPos feet = mod.getPlayer().blockPosition();
         boolean underfoot = !mod.getBaritoneSettings().allowDiggingDown.get() && WorldHelper.supportsFeet(mod.getPlayer(), newPos);
         if (!underfoot && this.lateralFeet == null) {
            if (this.activeDestroyTask == null || !newPos.equals(this.activeDestroyTask.getPos())) {
               this.activeDestroyTask = new DestroyBlockTask(newPos);
            }
            return this.activeDestroyTask;
         }

         this.activeDestroyTask = null;

         if (this.lateralFeet == null || !isSafeStandingPosition(mod, this.lateralFeet, true)) {
            this.lateralFeet = findSafeLateralStandingPosition(mod, newPos).orElse(null);
         }
         if (this.lateralFeet == null || !this.lateralFeet.closerThan(feet, 2)) {
            this.rejectTarget(mod, newPos, "No safe lateral support for");
            return null;
         }
         if (!isSafeStandingPosition(mod, this.lateralFeet)) {
            this.setDebugState("Clearing path to lateral support");
            return new GetWithinRangeOfBlockTask(this.lateralFeet, 0);
         }
         var box = mod.getPlayer().getBoundingBox();
         if (feet.equals(this.lateralFeet) && mod.getPlayer().onGround()
               && (box.maxX <= newPos.getX() || box.minX >= newPos.getX() + 1
                   || box.maxZ <= newPos.getZ() || box.minZ >= newPos.getZ() + 1)) {
            return new LateralBreak(newPos);
         }
         this.setDebugState("Moving to safe lateral support");
         return new LateralStep(this.lateralFeet);
      }

      @Override
      protected boolean isValid(PlayerEngineController mod, Object obj) {
         if (obj instanceof BlockPos b) {
            return !this.stalledUntil.containsKey(b) && !mod.getBlockScanner().isUnreachable(b)
               && mod.getBlockScanner().isBlockAtPosition(b, this.blocks) && canTarget(mod, b);
         } else if (!(obj instanceof ItemEntity drop) || !drop.isAlive()) {
            return false;
         } else {
            Item item = drop.getItem().getItem();
            if (this.targets != null) {
               for (ItemTarget target : this.targets) {
                  if (target.matches(item)) {
                     return true;
                  }
               }
            }

            return false;
         }
      }

      @Override
      protected void onStart() {
         this.resetSearch();
         this.stalledUntil.clear();
         this.progressChecker.reset();
         this.activeDestroyTask = null;
         this.miningPos = null;
         this.lateralFeet = null;
      }

      @Override
      protected void onStop(Task interruptTask) {
      }

      @Override
      protected boolean isEqual(Task other) {
         return !(other instanceof MineAndCollectTask.MineOrCollectTask task)
            ? false
            : Arrays.equals((Object[])task.blocks, (Object[])this.blocks) && Arrays.equals((Object[])task.targets, (Object[])this.targets);
      }

      @Override
      protected String toDebugString() {
         return "Mining or Collecting";
      }

      public boolean isMining() {
         return this.miningPos != null;
      }

      public BlockPos miningPos() {
         return this.miningPos;
      }
   }
}
