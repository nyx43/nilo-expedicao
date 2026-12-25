package com.player2.playerengine.tasks.container;

import com.player2.playerengine.util.Debug;
import com.player2.playerengine.tasks.movement.GetToBlockTask;
import com.player2.playerengine.tasks.base.Task;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.function.Predicate;
import net.minecraft.core.BlockPos;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.RandomizableContainerBlockEntity;

public class LootContainerTask extends Task {
   private final BlockPos containerPos;
   private final List<Item> targets;
   private final Predicate<ItemStack> check;
   private boolean finished = false;

   public LootContainerTask(BlockPos chestPos, List<Item> items, Predicate<ItemStack> pred) {
      this.containerPos = chestPos;
      this.targets = items;
      this.check = pred;
   }

   public LootContainerTask(BlockPos chestPos, List<Item> items) {
      this(chestPos, items, itemStack -> true);
   }

   @Override
   protected void onStart() {
      this.controller.getBehaviour().push();
      this.controller.getBehaviour().addProtectedItems(this.targets.toArray(new Item[0]));
   }

   @Override
   protected Task onTick() {
      if (this.finished) {
         return null;
      } else if (!this.controller.canAccessContainer(this.containerPos)) {
         this.setDebugState("Container access denied.");
         this.finished = true;
         return null;
      } else if (!this.containerPos.closerToCenterThan(this.controller.getEntity().position(), 4.5)) {
         this.setDebugState("Going to container");
         return new GetToBlockTask(this.containerPos);
      } else if (this.controller.getWorld().getBlockEntity(this.containerPos) instanceof RandomizableContainerBlockEntity container) {
         this.setDebugState("Looting items: " + this.targets);
         for (int slot = 0; slot < container.getContainerSize(); slot++) {
            ItemStack stack = container.getItem(slot).copy();
            if (!stack.isEmpty() && this.targets.contains(stack.getItem()) && this.check.test(stack.copy())) {
               if (!this.controller.canAccessContainer(this.containerPos)
                  || this.controller.getWorld().getBlockEntity(this.containerPos) != container) {
                  this.setDebugState("Container access denied.");
                  this.finished = true;
                  return null;
               }

               int moved = ContainerWithdrawal.move(this.controller, container, slot, stack, stack.getCount());
               if (moved > 0) {
                  this.controller.getItemStorage().containers.WritableCache(this.controller, this.containerPos);
                  return null;
               }
            }
         }

         this.controller.getItemStorage().containers.WritableCache(this.controller, this.containerPos);
         this.setDebugState("No requested items fit or remain in the container.");
         this.finished = true;
         return null;
      } else {
         Debug.logWarning("Block at " + this.containerPos + " is not a lootable container. Stopping.");
         this.finished = true;
         return null;
      }
   }

   @Override
   public boolean isFinished() {
      return this.finished
         || this.controller != null && !this.controller.getChunkTracker().isChunkLoaded(this.containerPos);
   }

   @Override
   protected void onStop(Task interruptTask) {
      this.controller.getBehaviour().pop();
   }

   @Override
   protected boolean isEqual(Task other) {
      return !(other instanceof LootContainerTask task)
         ? false
         : Objects.equals(task.containerPos, this.containerPos) && new ArrayList<>(task.targets).equals(new ArrayList<>(this.targets));
   }

   @Override
   protected String toDebugString() {
      return "Looting container at " + this.containerPos.toShortString();
   }
}
