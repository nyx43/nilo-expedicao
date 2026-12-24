package com.player2.playerengine.tasks.container;

import com.player2.playerengine.util.Debug;
import com.player2.playerengine.TaskCatalogue;
import com.player2.playerengine.tasks.movement.GetToBlockTask;
import com.player2.playerengine.tasks.base.Task;
import com.player2.playerengine.util.ItemTarget;
import com.player2.playerengine.util.helpers.ItemHelper;
import com.player2.playerengine.automaton.api.entity.IInventoryProvider;
import com.player2.playerengine.automaton.api.entity.LivingEntityInventory;
import java.util.Arrays;
import java.util.Objects;
import java.util.stream.Stream;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Vec3i;
import net.minecraft.world.Container;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.RandomizableContainerBlockEntity;

public class StoreInContainerTask extends Task {
   public static final Block[] CONTAINER_BLOCKS = Stream.concat(
         Arrays.stream(new Block[]{Blocks.CHEST, Blocks.TRAPPED_CHEST, Blocks.BARREL}), Arrays.stream(ItemHelper.itemsToBlocks(ItemHelper.SHULKER_BOXES))
      )
      .toArray(Block[]::new);
   private final BlockPos containerPos;
   private final boolean getIfNotPresent;
   private final ItemTarget[] toStore;
   private int movedTotal;
   private boolean destinationFull;
   private boolean accessDenied;

   public StoreInContainerTask(BlockPos targetContainer, boolean getIfNotPresent, ItemTarget... toStore) {
      this.containerPos = targetContainer;
      this.getIfNotPresent = getIfNotPresent;
      this.toStore = toStore;
   }

   public int getMovedTotal() {
      return this.movedTotal;
   }

   public boolean isDestinationFull() {
      return this.destinationFull;
   }

   public boolean isAccessDenied() {
      return this.accessDenied;
   }

   @Override
   protected void onStart() {
      this.controller.getBehaviour().push();
      for (ItemTarget target : this.toStore) {
         this.controller.getBehaviour().addProtectedItems(target.getMatches());
      }
   }

   @Override
   protected Task onTick() {
      if (this.isFinished()) {
         return null;
      } else {
         if (this.getIfNotPresent) {
            for (ItemTarget target : this.toStore) {
               int needed = target.getTargetCount();
               if (this.controller.getItemStorage().getItemCount(target) < needed) {
                  this.setDebugState("Collecting " + target + " first.");
                  return TaskCatalogue.getItemTask(target);
               }
            }
         }

         if (!this.controller.getWorld().isLoaded(this.containerPos)
            || !this.containerPos
            .closerThan(
               new Vec3i(
                  (int)this.controller.getEntity().position().x, (int)this.controller.getEntity().position().y, (int)this.controller.getEntity().position().z
               ),
               4.5
            )) {
            this.setDebugState("Going to container");
            return new GetToBlockTask(this.containerPos);
         } else if (!this.controller.canAccessContainer(this.containerPos)) {
            this.accessDenied = true;
            this.setDebugState("Container access denied.");
            return null;
         } else if (!(this.controller.getWorld().getBlockEntity(this.containerPos) instanceof RandomizableContainerBlockEntity container)) {
            Debug.logWarning("Block at " + this.containerPos + " is not a lootable container. Stopping.");
            return null;
         } else {
            RandomizableContainerBlockEntity var19 = container;
            LivingEntityInventory var20 = ((IInventoryProvider)this.controller.getEntity()).getLivingInventory();
            this.controller.getItemStorage().containers.WritableCache(this.controller, this.containerPos);
            this.setDebugState("Storing items");
            boolean sawPending = false;

            for (ItemTarget targetx : this.toStore) {
               int currentInContainer = this.countItem(var19, targetx);
               if (currentInContainer < targetx.getTargetCount()) {
                  int neededInContainer = targetx.getTargetCount() - currentInContainer;

                  for (int i = 0; i < var20.getContainerSize(); i++) {
                     ItemStack playerStack = var20.getItem(i);
                     if (!playerStack.isEmpty() && targetx.matches(playerStack.getItem())) {
                        sawPending = true;
                        int toMove = Math.min(neededInContainer, playerStack.getCount());
                        if (toMove <= 0) {
                           continue;
                        }
                        ItemStack toInsert = playerStack.copy();
                        toInsert.setCount(toMove);
                        if (this.insertStack(var19, toInsert.copy(), true).getCount() != toInsert.getCount()) {
                           ItemStack remainder = this.insertStack(var19, toInsert, false);
                           int moved = toMove - remainder.getCount();
                           if (moved > 0) {
                              playerStack.shrink(moved);
                              var20.setItem(i, playerStack);
                              this.movedTotal += moved;
                              container.setChanged();
                              this.controller.getItemStorage().registerSlotAction();
                              return null;
                           }
                        }
                     }
                  }
               }
            }

            if (sawPending) {
               this.destinationFull = true;
               this.setDebugState("Destination container is full.");
            }
            return null;
         }
      }
   }

   @Override
   public boolean isFinished() {
      if (this.destinationFull || this.accessDenied) {
         return true;
      }
      if (!this.controller.getWorld().isLoaded(this.containerPos)) {
         return false;
      }
      return this.controller.getWorld().getBlockEntity(this.containerPos) instanceof Container containerInv
         ? Arrays.stream(this.toStore).allMatch(target -> this.countItem(containerInv, target) >= target.getTargetCount())
         : Arrays.stream(this.toStore).allMatch(target -> this.controller.getItemStorage().getItemCount(target) == 0);
   }

   @Override
   protected void onStop(Task interruptTask) {
      this.controller.getBehaviour().pop();
   }

   @Override
   protected boolean isEqual(Task other) {
      return !(other instanceof StoreInContainerTask task)
         ? false
         : Objects.equals(task.containerPos, this.containerPos)
            && task.getIfNotPresent == this.getIfNotPresent
            && Arrays.equals((Object[])task.toStore, (Object[])this.toStore);
   }

   @Override
   protected String toDebugString() {
      return "Storing in container[" + this.containerPos.toShortString() + "] " + Arrays.toString((Object[])this.toStore);
   }

   private int countItem(Container inventory, ItemTarget target) {
      int count = 0;

      for (int i = 0; i < inventory.getContainerSize(); i++) {
         ItemStack stack = inventory.getItem(i);
         if (target.matches(stack.getItem())) {
            count += stack.getCount();
         }
      }

      return count;
   }

   private ItemStack insertStack(Container inventory, ItemStack stack, boolean simulate) {
      if (simulate) {
         stack = stack.copy();
      }
      int maxPerSlot = Math.min(stack.getMaxStackSize(), inventory.getMaxStackSize());

      for (int i = 0; i < inventory.getContainerSize() && !stack.isEmpty(); i++) {
         ItemStack slotStack = inventory.getItem(i);
         if (!slotStack.isEmpty() && inventory.canPlaceItem(i, stack) && ItemStack.isSameItemSameComponents(stack, slotStack)) {
            int space = maxPerSlot - slotStack.getCount();
            int toTransfer = Math.min(stack.getCount(), space);
            if (toTransfer > 0) {
               stack.shrink(toTransfer);
               if (!simulate) {
                  slotStack.grow(toTransfer);
                  inventory.setItem(i, slotStack);
               }
            }
         }
      }

      for (int ix = 0; ix < inventory.getContainerSize() && !stack.isEmpty(); ix++) {
         if (inventory.getItem(ix).isEmpty() && inventory.canPlaceItem(ix, stack)) {
            int toTransfer = Math.min(stack.getCount(), maxPerSlot);
            if (toTransfer > 0) {
               if (!simulate) {
                  ItemStack placed = stack.copy();
                  placed.setCount(toTransfer);
                  inventory.setItem(ix, placed);
               }
               stack.shrink(toTransfer);
            }
         }
      }

      return stack;
   }
}
