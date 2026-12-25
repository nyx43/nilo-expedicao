package com.player2.playerengine.tasks.container;

import com.player2.playerengine.PlayerEngineController;
import com.player2.playerengine.util.Debug;
import com.player2.playerengine.TaskCatalogue;
import com.player2.playerengine.mixins.MixinAbstractFurnaceBlockEntity;
import com.player2.playerengine.tasks.ResourceTask;
import com.player2.playerengine.tasks.construction.PlaceBlockNearbyTask;
import com.player2.playerengine.tasks.movement.GetWithinRangeOfBlockTask;
import com.player2.playerengine.tasks.movement.TimeoutWanderTask;
import com.player2.playerengine.tasks.resources.CollectFuelTask;
import com.player2.playerengine.tasks.base.Task;
import com.player2.playerengine.util.ItemTarget;
import com.player2.playerengine.util.SmeltTarget;
import com.player2.playerengine.util.helpers.ItemHelper;
import com.player2.playerengine.util.helpers.StorageHelper;
import com.player2.playerengine.automaton.api.entity.IInventoryProvider;
import com.player2.playerengine.automaton.api.entity.LivingEntityInventory;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Vec3i;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.AbstractFurnaceBlockEntity;

public class SmeltInFurnaceTask extends ResourceTask {
   private final SmeltTarget[] targets;
   private BlockPos furnacePos = null;
   private Task fetchingSupply;
   private boolean cooking;
   private boolean batchLoaded;
   private int batchTransfers;

   public static SmeltInFurnaceTask cookingBatch(SmeltTarget recipe) {
      var task = new SmeltInFurnaceTask(recipe);
      task.cooking = true;
      return task;
   }

   public BlockPos getFurnacePos() {
      return this.furnacePos;
   }

   public int batchTransfers() {
      return this.batchTransfers;
   }

   public SmeltInFurnaceTask(SmeltTarget... targets) {
      super(extractItemTargets(targets));
      this.targets = targets;
   }

   public SmeltInFurnaceTask(SmeltTarget target) {
      this(new SmeltTarget[]{target});
   }

   private static ItemTarget[] extractItemTargets(SmeltTarget[] recipeTargets) {
      List<ItemTarget> result = new ArrayList<>(recipeTargets.length);

      for (SmeltTarget target : recipeTargets) {
         result.add(target.getItem());
      }

      return result.toArray(ItemTarget[]::new);
   }

   @Override
   protected boolean shouldAvoidPickingUp(PlayerEngineController controller) {
      return this.cooking && this.batchLoaded;
   }

   @Override
   protected void onResourceStart(PlayerEngineController controller) {
      controller.getBehaviour().push();
      controller.getBehaviour().addProtectedItems(Items.FURNACE);

      for (SmeltTarget target : this.targets) {
         controller.getBehaviour().addProtectedItems(target.getMaterial().getMatches());
      }
   }

   private static Optional<BlockPos> nearbyFurnace(PlayerEngineController controller, SmeltTarget target) {
      BlockPos origin = controller.getEntity().blockPosition();
      for (BlockPos pos : BlockPos.withinManhattan(origin, 4, 3, 4)) {
         if (pos.closerThan(origin, 4.5) && compatibleFurnace(controller, pos, target)) {
            return Optional.of(pos.immutable());
         }
      }
      return Optional.empty();
   }

   private static boolean compatibleFurnace(PlayerEngineController controller, BlockPos pos, SmeltTarget target) {
      if (!controller.getWorld().isLoaded(pos)
         || !controller.canAccessFurnace(pos)
         || !(controller.getWorld().getBlockEntity(pos) instanceof AbstractFurnaceBlockEntity furnace)
         || !controller.getWorld().getBlockState(pos).is(Blocks.FURNACE)) {
         return false;
      }
      ItemStack input = furnace.getItem(0);
      ItemStack output = furnace.getItem(2);
      return (input.isEmpty() || stackMatches(input, target.getMaterial().getMatches()))
         && (output.isEmpty() || stackMatches(output, target.getItem().getMatches()));
   }

   private static boolean stackMatches(ItemStack stack, Item[] matches) {
      if (stack.isEmpty()) {
         return false;
      }

      Item item = stack.getItem();
      for (Item match : matches) {
         if (item == match) {
            return true;
         }
      }

      return false;
   }

   private static int countMatching(ItemStack stack, Item[] matches) {
      return stackMatches(stack, matches) ? stack.getCount() : 0;
   }

   private static int countInInventory(LivingEntityInventory inventory, Item[] matches) {
      int total = 0;

      for (int i = 0; i < inventory.getContainerSize(); i++) {
         ItemStack stack = inventory.getItem(i);
         if (stackMatches(stack, matches)) {
            total += stack.getCount();
         }
      }

      return total;
   }

   private static double fuelCapacity(PlayerEngineController controller, ItemStack stack) {
      if (stack.isEmpty() || !controller.getModSettings().isSupportedFuel(stack.getItem())) {
         return 0.0;
      }

      return ItemHelper.getFuelAmount(stack.getItem()) * stack.getCount();
   }

   private static int findItemSlot(LivingEntityInventory inventory, Item item) {
      for (int i = 0; i < inventory.getContainerSize(); i++) {
         ItemStack stack = inventory.getItem(i);
         if (!stack.isEmpty() && stack.getItem() == item) {
            return i;
         }
      }

      return -1;
   }

   private static int findMatchingStackSlot(LivingEntityInventory inventory, ItemStack template) {
      for (int i = 0; i < inventory.getContainerSize(); i++) {
         ItemStack stack = inventory.getItem(i);
         if (!stack.isEmpty() && ItemStack.isSameItemSameComponents(stack, template)) {
            return i;
         }
      }

      return -1;
   }

   private static int takeMatchingStacks(LivingEntityInventory inventory, ItemStack template, int amount) {
      int moved = 0;

      while (moved < amount) {
         int slot = findMatchingStackSlot(inventory, template);
         if (slot == -1) {
            break;
         }

         ItemStack found = inventory.getItem(slot);
         int take = Math.min(amount - moved, found.getCount());
         ItemStack removed = inventory.removeItem(slot, take);
         int removedCount = removed.getCount();
         if (removedCount <= 0) {
            break;
         }

         moved += removedCount;
      }

      return moved;
   }

   @Override
   protected Task onResourceTick(PlayerEngineController controller) {
      LivingEntityInventory playerInv = ((IInventoryProvider)controller.getEntity()).getLivingInventory();
      boolean allDone = Arrays.stream(this.targets)
         .allMatch(target -> countInInventory(playerInv, target.getItem().getMatches()) >= target.getItem().getTargetCount());
      if (allDone) {
         this.fetchingSupply = null;
         this.setDebugState("Done smelting.");
         return null;
      }

      SmeltTarget currentTarget = null;
      for (SmeltTarget target : this.targets) {
         if (countInInventory(playerInv, target.getItem().getMatches()) < target.getItem().getTargetCount()) {
            currentTarget = target;
            break;
         }
      }

      if (currentTarget == null) {
         Debug.logWarning("Smelting task is running, but all targets are met. This should not happen.");
         return null;
      }


      // Finish fetching before returning, even after leaving the furnace's
      // interaction radius. Reassess the recipe as soon as the supply arrives.
      if (this.fetchingSupply != null) {
         if (this.fetchingSupply.controller == null
            || (!this.fetchingSupply.stopped() && !this.fetchingSupply.isFinished())) {
            return this.fetchingSupply;
         }
         this.fetchingSupply = null;
      }

      if (this.furnacePos == null || !compatibleFurnace(controller, this.furnacePos, currentTarget)) {
         if (this.cooking && this.batchLoaded) {
            // A missing or locked workstation does not turn a loaded batch into a new shopping list.
            this.setDebugState("Waiting for access to the loaded furnace.");
            return null;
         }
         Optional<BlockPos> nearestFurnace = nearbyFurnace(controller, currentTarget);
         if (nearestFurnace.isEmpty()) {
            SmeltTarget recipe = currentTarget;
            nearestFurnace = controller.getBlockScanner().getNearestBlock(
               pos -> compatibleFurnace(controller, pos, recipe), Blocks.FURNACE);
         }
         if (nearestFurnace.isPresent()
            && !nearestFurnace.get()
               .closerThan(
                  new Vec3i((int)controller.getEntity().position().x, (int)controller.getEntity().position().y, (int)controller.getEntity().position().z),
                  100.0
               )) {
            nearestFurnace = Optional.empty();
         }

         if (nearestFurnace.isEmpty()) {
            int remaining = currentTarget.getItem().getTargetCount()
               - countInInventory(playerInv, currentTarget.getItem().getMatches());
            Item[] inputs = currentTarget.getMaterial().getMatches();
            int missing = remaining - countInInventory(playerInv, inputs);
            if (missing > 0) {
               this.setDebugState("Collecting materials before placing a furnace.");
               this.fetchingSupply = TaskCatalogue.getItemTask(inputs[0],
                  countInInventory(playerInv, new Item[]{inputs[0]}) + missing);
               return this.fetchingSupply;
            }
            if (StorageHelper.calculateInventoryFuelCount(controller) + 1.0E-6 < remaining) {
               this.setDebugState("Collecting fuel before placing a furnace.");
               this.fetchingSupply = new CollectFuelTask(remaining);
               return this.fetchingSupply;
            }
            if (controller.getItemStorage().hasItem(Items.FURNACE)) {
               this.setDebugState("Placing furnace.");
               return PlaceBlockNearbyTask.workstation(controller, Blocks.FURNACE);
            }

            this.setDebugState("Obtaining furnace.");
            return TaskCatalogue.getItemTask(Items.FURNACE, 1);
         }

         this.furnacePos = nearestFurnace.get();
      }

      if (this.furnacePos.distSqr(controller.getEntity().blockPosition()) > 16) {
         if (controller.getWorld().isLoaded(this.furnacePos)
            && controller.canAccessFurnace(this.furnacePos)
            && controller.getWorld().getBlockEntity(this.furnacePos) instanceof AbstractFurnaceBlockEntity remoteFurnace) {
            int outputGoal = currentTarget.getItem().getTargetCount();
            Item[] outputMatches = currentTarget.getItem().getMatches();
            Item[] materialMatches = currentTarget.getMaterial().getMatches();
            int outputInFurnace = countMatching(remoteFurnace.getItem(2), outputMatches);
            if (outputInFurnace == 0) {
               int collectedOutput = countInInventory(playerInv, outputMatches);
               int remainingOutput = Math.max(0, outputGoal - collectedOutput);
               ItemStack inputStack = remoteFurnace.getItem(0);
               int inputInFurnace = countMatching(inputStack, materialMatches);
               int materialInInventory = countInInventory(playerInv, materialMatches);
               int materialDeficit = Math.max(0, remainingOutput - inputInFurnace - materialInInventory);
               if (materialDeficit > 0) {
                  this.setDebugState("Collecting materials for smelting: " + currentTarget.getMaterial());
                  this.fetchingSupply = TaskCatalogue.getItemTask(materialMatches[0],
                     countInInventory(playerInv, new Item[]{materialMatches[0]}) + materialDeficit);
                  return this.fetchingSupply;
               }
               var remoteProps = ((MixinAbstractFurnaceBlockEntity)remoteFurnace).getPropertyDelegate();
               int litTime = Math.max(0, remoteProps.get(0));
               int cookProgress = 0;
               if (litTime > 0 && inputInFurnace > 0) {
                  int totalCookTime = remoteProps.get(3);
                  int maxProgress = totalCookTime > 0 ? totalCookTime : 200;
                  cookProgress = Math.max(0, Math.min(remoteProps.get(2), maxProgress));
               }
               double loadedFuel = litTime / 200.0 + fuelCapacity(controller, remoteFurnace.getItem(1)) + cookProgress / 200.0;
               double fuelDeficit = Math.max(0.0, (double)remainingOutput - loadedFuel);
               if (fuelDeficit > 1.0E-6
                  && StorageHelper.calculateInventoryFuelCount(controller) < fuelDeficit - 1.0E-6) {
                  this.setDebugState("Collecting fuel.");
                  this.fetchingSupply = new CollectFuelTask(fuelDeficit);
                  return this.fetchingSupply;
               }
            }
         }
         this.setDebugState("Going to furnace.");
         return new GetWithinRangeOfBlockTask(this.furnacePos, 4);
      }

      if (!controller.canAccessFurnace(this.furnacePos)) {
         this.setDebugState("Furnace access denied. Resetting.");
         if (!this.batchLoaded) this.furnacePos = null;
         return null;
      }

      if (!(controller.getWorld().getBlockEntity(this.furnacePos) instanceof AbstractFurnaceBlockEntity furnace)) {
         Debug.logWarning("Block at furnace position is not a furnace BE. Resetting.");
         if (this.batchLoaded) return null;
         this.furnacePos = null;
         return new TimeoutWanderTask(1.0F);
      }

      var furnaceProperties = ((MixinAbstractFurnaceBlockEntity)furnace).getPropertyDelegate();

      ItemStack outputStack = furnace.getItem(2);
      if (stackMatches(outputStack, currentTarget.getItem().getMatches())) {
         this.setDebugState("Taking smelted items.");
         ItemStack remainder = outputStack.copy();
         playerInv.insertStack(remainder);
         if (remainder.getCount() < outputStack.getCount()) this.batchTransfers++;
         furnace.setItem(2, remainder);
         furnace.setChanged();
         if (!remainder.isEmpty()) {
            this.setDebugState("Inventory is full, cannot take smelted items.");
            return null;
         }
      }

      int outputGoal = currentTarget.getItem().getTargetCount();
      Item[] outputMatches = currentTarget.getItem().getMatches();
      Item[] materialMatches = currentTarget.getMaterial().getMatches();
      int collectedOutput = countInInventory(playerInv, outputMatches);
      if (collectedOutput >= outputGoal) {
         return null;
      }

      int outputInFurnace = countMatching(furnace.getItem(2), outputMatches);
      int remainingOutput = Math.max(0, outputGoal - collectedOutput - outputInFurnace);
      if (remainingOutput == 0) {
         return null;
      }

      ItemStack inputStack = furnace.getItem(0);
      if ((!inputStack.isEmpty() && !stackMatches(inputStack, materialMatches))
         || (!furnace.getItem(2).isEmpty() && !stackMatches(furnace.getItem(2), outputMatches))) {
         this.setDebugState("Furnace is occupied by another recipe.");
         return null;
      }
      int inputInFurnace = countMatching(inputStack, materialMatches);
      int materialInInventory = countInInventory(playerInv, materialMatches);
      int materialDeficit = Math.max(0, remainingOutput - inputInFurnace - materialInInventory);
      if (materialDeficit > 0) {
         this.setDebugState("Collecting materials for smelting: " + currentTarget.getMaterial());
         this.fetchingSupply = TaskCatalogue.getItemTask(materialMatches[0],
            countInInventory(playerInv, new Item[]{materialMatches[0]}) + materialDeficit);
         return this.fetchingSupply;
      }

      int litTime = Math.max(0, furnaceProperties.get(0));
      int cookProgress = 0;
      if (litTime > 0 && inputInFurnace > 0) {
         int totalCookTime = furnaceProperties.get(3);
         int maxProgress = totalCookTime > 0 ? totalCookTime : 200;
         cookProgress = Math.max(0, Math.min(furnaceProperties.get(2), maxProgress));
      }

      double loadedFuel = litTime / 200.0 + fuelCapacity(controller, furnace.getItem(1)) + cookProgress / 200.0;
      double fuelDeficit = Math.max(0.0, (double)remainingOutput - loadedFuel);
      if (fuelDeficit > 1.0E-6
         && StorageHelper.calculateInventoryFuelCount(controller) < fuelDeficit - 1.0E-6) {
         this.setDebugState("Collecting fuel.");
         this.fetchingSupply = new CollectFuelTask(fuelDeficit);
         return this.fetchingSupply;
      }

      int inputNeeded = Math.max(0, remainingOutput - inputInFurnace);
      if (inputNeeded > 0) {
         boolean canAddToInput = !inputStack.isEmpty() && stackMatches(inputStack, materialMatches);
         ItemStack materialBase = null;
         if (canAddToInput) {
            materialBase = inputStack.copy();
         } else if (inputStack.isEmpty()) {
            for (int i = 0; i < playerInv.getContainerSize(); i++) {
               ItemStack stack = playerInv.getItem(i);
               if (stackMatches(stack, materialMatches)) {
                  materialBase = stack.copy();
                  break;
               }
            }
         }

         if (materialBase != null) {
            int stackLimit = Math.min(64, materialBase.getMaxStackSize());
            int room = stackLimit - (canAddToInput ? inputStack.getCount() : 0);
            int wanted = Math.min(inputNeeded, room);
            int moved = wanted > 0 ? takeMatchingStacks(playerInv, materialBase, wanted) : 0;
            if (moved > 0) {
               if (canAddToInput) {
                  inputStack.grow(moved);
                  furnace.setItem(0, inputStack);
               } else {
                  ItemStack insertedMaterial = materialBase.copy();
                  insertedMaterial.setCount(moved);
                  furnace.setItem(0, insertedMaterial);
               }

               furnace.setChanged();
               this.batchLoaded = this.cooking;
               this.batchTransfers++;
            }
         }
      }

      if (fuelDeficit > 1.0E-6) {
         ItemStack fuelSlotStack = furnace.getItem(1);
         boolean canAddToFuel = !fuelSlotStack.isEmpty()
            && controller.getModSettings().isSupportedFuel(fuelSlotStack.getItem())
            && ItemHelper.getFuelAmount(fuelSlotStack.getItem()) > 0.0;
         ItemStack fuelBase = null;
         if (canAddToFuel) {
            fuelBase = fuelSlotStack.copy();
         } else if (fuelSlotStack.isEmpty()) {
            for (Item supported : controller.getModSettings().getSupportedFuelItems()) {
               if (ItemHelper.getFuelAmount(supported) <= 0.0) {
                  continue;
               }

               int slot = findItemSlot(playerInv, supported);
               if (slot != -1) {
                  fuelBase = playerInv.getItem(slot).copy();
                  break;
               }
            }

            if (fuelBase == null) {
               for (int i = 0; i < playerInv.getContainerSize(); i++) {
                  ItemStack stack = playerInv.getItem(i);
                  if (!stack.isEmpty()
                     && controller.getModSettings().isSupportedFuel(stack.getItem())
                     && ItemHelper.getFuelAmount(stack.getItem()) > 0.0) {
                     fuelBase = stack.copy();
                     break;
                  }
               }
            }
         }

         if (fuelBase != null && ItemHelper.getFuelAmount(fuelBase.getItem()) > 0.0) {
            double fuelPerItem = ItemHelper.getFuelAmount(fuelBase.getItem());
            int itemsNeeded = (int)Math.ceil((fuelDeficit - 1.0E-9) / fuelPerItem);
            if (itemsNeeded > 0) {
               int stackLimit = Math.min(64, fuelBase.getMaxStackSize());
               int room = stackLimit - (canAddToFuel ? fuelSlotStack.getCount() : 0);
               int wanted = Math.min(itemsNeeded, room);
               int moved = wanted > 0 ? takeMatchingStacks(playerInv, fuelBase, wanted) : 0;
               if (moved > 0) {
                  if (canAddToFuel) {
                     fuelSlotStack.grow(moved);
                     furnace.setItem(1, fuelSlotStack);
                  } else {
                     ItemStack insertedFuel = fuelBase.copy();
                     insertedFuel.setCount(moved);
                     furnace.setItem(1, insertedFuel);
                  }

                  furnace.setChanged();
               }
            }
         }
      }

      ItemStack finalInput = furnace.getItem(0);
      if (!stackMatches(finalInput, materialMatches) || finalInput.isEmpty()) {
         this.setDebugState("Furnace input is not available for smelting.");
         return null;
      }

      if (litTime <= 0 && fuelCapacity(controller, furnace.getItem(1)) <= 0.0) {
         if (fuelDeficit > 1.0E-6) {
            this.setDebugState("Collecting fuel.");
            this.fetchingSupply = new CollectFuelTask(fuelDeficit);
            return this.fetchingSupply;
         }

         this.setDebugState("Furnace is out of fuel.");
         return null;
      }


      this.setDebugState("Waiting for items to smelt...");
      return null;
   }

   @Override
   protected void onResourceStop(PlayerEngineController controller, Task interruptTask) {
      controller.getBehaviour().pop();
   }

   @Override
   protected boolean isEqualResource(ResourceTask other) {
      return other instanceof SmeltInFurnaceTask task ? Arrays.equals((Object[])task.targets, (Object[])this.targets) : false;
   }

   @Override
   protected String toDebugStringName() {
      return "Smelting in Furnace";
   }
}
