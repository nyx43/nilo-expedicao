package com.player2.playerengine.tasks.container;

import com.player2.playerengine.PlayerEngineController;
import com.player2.playerengine.util.Debug;
import com.player2.playerengine.TaskCatalogue;
import com.player2.playerengine.tasks.ResourceTask;
import com.player2.playerengine.tasks.construction.PlaceBlockNearbyTask;
import com.player2.playerengine.tasks.movement.GetWithinRangeOfBlockTask;
import com.player2.playerengine.tasks.resources.CollectRecipeCataloguedResourcesTask;
import com.player2.playerengine.tasks.base.Task;
import com.player2.playerengine.util.ItemTarget;
import com.player2.playerengine.util.RecipeTarget;
import com.player2.playerengine.util.helpers.StorageHelper;
import com.player2.playerengine.util.time.TimerGame;
import com.player2.playerengine.automaton.api.entity.IInventoryProvider;
import com.player2.playerengine.automaton.api.entity.LivingEntityInventory;
import java.util.Arrays;
import java.util.Optional;
import net.minecraft.core.BlockPos;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;

public class CraftInTableTask extends ResourceTask {
   private final RecipeTarget[] targets;
   private BlockPos craftingTablePos = null;
   private PlaceBlockNearbyTask placeTableTask = null;
   private final TimerGame craftTimer = new TimerGame(2.0);
   private boolean isCrafting = false;

   public CraftInTableTask(RecipeTarget[] targets) {
      super(extractItemTargets(targets));
      this.targets = targets;
   }

   public CraftInTableTask(RecipeTarget target) {
      this(new RecipeTarget[]{target});
   }

   private static ItemTarget[] extractItemTargets(RecipeTarget[] recipeTargets) {
      return Arrays.stream(recipeTargets).map(t -> new ItemTarget(t.getOutputItem(), t.getTargetCount())).toArray(ItemTarget[]::new);
   }

   @Override
   protected boolean shouldAvoidPickingUp(PlayerEngineController controller) {
      return false;
   }

   @Override
   protected void onResourceStart(PlayerEngineController controller) {
      controller.getBehaviour().push();

      for (RecipeTarget target : this.targets) {
         for (ItemTarget ingredient : target.getRecipe().getSlots()) {
            if (ingredient != null && !ingredient.isEmpty()) {
               controller.getBehaviour().addProtectedItems(ingredient.getMatches());
            }
         }
      }
   }

   @Override
   protected Task onResourceTick(PlayerEngineController controller) {
      boolean allDone = Arrays.stream(this.targets)
         .allMatch(targetx -> controller.getItemStorage().getItemCount(targetx.getOutputItem()) >= targetx.getTargetCount());
      if (allDone) {
         return null;
      } else if (!StorageHelper.hasRecipeMaterialsOrTarget(controller, this.targets)) {
         this.setDebugState("Collecting ingredients");
         return new CollectRecipeCataloguedResourcesTask(false, this.targets);
      } else {
         if (this.placeTableTask != null && this.placeTableTask.getPlaced() != null
            && controller.getWorld().isLoaded(this.placeTableTask.getPlaced())
            && controller.getWorld().getBlockState(this.placeTableTask.getPlaced()).is(Blocks.CRAFTING_TABLE)) {
            this.craftingTablePos = this.placeTableTask.getPlaced().immutable();
            this.placeTableTask = null;
         }
         if (this.craftingTablePos != null
            && (!controller.getWorld().isLoaded(this.craftingTablePos)
               || !controller.getWorld().getBlockState(this.craftingTablePos).is(Blocks.CRAFTING_TABLE))) {
            this.craftingTablePos = null;
         }
         if (this.craftingTablePos != null
            && this.craftingTablePos.distSqr(controller.getEntity().blockPosition()) > 144) {
            Optional<BlockPos> close = nearbyTable(controller);
            if (close.isPresent()) {
               this.craftingTablePos = close.get();
            } else if (controller.getFoodChain().missionSurvivalEnabled() && localTableMaterials(controller)) {
               this.craftingTablePos = null;
            }
         }
         if (this.craftingTablePos == null) {
            Optional<BlockPos> nearestTable = nearbyTable(controller);
            if (nearestTable.isEmpty()) {
               nearestTable = controller.getBlockScanner().getNearestBlock(Blocks.CRAFTING_TABLE);
            }
            if (nearestTable.isPresent()) {
               BlockPos found = nearestTable.get();
               if (found.distSqr(controller.getEntity().blockPosition()) > 144
                  && controller.getFoodChain().missionSurvivalEnabled()
                  && localTableMaterials(controller)) {
                  this.craftingTablePos = null;
               } else {
                  this.craftingTablePos = found;
                  this.setDebugState("Found crafting table: " + this.craftingTablePos.toShortString());
               }
            } else {
               this.craftingTablePos = null;
               this.setDebugState("Crafting table not found.");
            }
         }

         if (this.craftingTablePos == null) {
            if (controller.getItemStorage().hasItem(Items.CRAFTING_TABLE)) {
               this.setDebugState("Placing crafting table.");
               if (this.placeTableTask == null || this.placeTableTask.stopped() || this.placeTableTask.isFinished()) {
                  this.placeTableTask = PlaceBlockNearbyTask.workstation(controller, Blocks.CRAFTING_TABLE);
               }
               return this.placeTableTask;
            } else {
               this.setDebugState("Obtaining crafting table.");
               return TaskCatalogue.getItemTask(Items.CRAFTING_TABLE, 1);
            }
         } else if (this.craftingTablePos.distSqr(controller.getEntity().blockPosition()) > 9) {
            this.setDebugState("Going to crafting table at: " + this.craftingTablePos.toShortString());
            return new GetWithinRangeOfBlockTask(this.craftingTablePos, 3);
         } else {
            this.setDebugState("Crafting...");
            if (!this.isCrafting) {
               this.craftTimer.reset();
               this.isCrafting = true;
            }

            if (!this.craftTimer.elapsed()) {
               return null;
            } else {
               for (RecipeTarget target : this.targets) {
                  int currentAmount = controller.getItemStorage().getItemCount(target.getOutputItem());
                  if (currentAmount < target.getTargetCount()) {
                     int craftsNeeded = (int)Math.ceil((double)(target.getTargetCount() - currentAmount) / target.getRecipe().outputCount());

                     for (int i = 0; i < craftsNeeded; i++) {
                        if (!StorageHelper.hasRecipeMaterialsOrTarget(
                           controller, new RecipeTarget(target.getOutputItem(), target.getRecipe().outputCount(), target.getRecipe())
                        )) {
                           Debug.logWarning("Not enough ingredients to craft, even though the check passed. Aborting.");
                           return new CollectRecipeCataloguedResourcesTask(false, this.targets);
                        }

                        LivingEntityInventory inventory = ((IInventoryProvider)controller.getEntity()).getLivingInventory();

                        for (ItemTarget ingredient : target.getRecipe().getSlots()) {
                           if (ingredient != null && !ingredient.isEmpty()) {
                              inventory.remove(stack -> ingredient.matches(stack.getItem()), ingredient.getTargetCount(), inventory);
                           }
                        }

                        ItemStack result = new ItemStack(target.getOutputItem(), target.getRecipe().outputCount());
                        if (!inventory.insertStack(result) && !result.isEmpty()) {
                           controller.getEntity().spawnAtLocation(result.copy());
                           result.setCount(0);
                           controller.getItemStorage().registerSlotAction();
                           break;
                        }
                        controller.getItemStorage().registerSlotAction();
                     }
                  }
               }

               controller.getEntity().swing(InteractionHand.MAIN_HAND);
               return null;
            }
         }
      }
   }

   private static boolean localTableMaterials(PlayerEngineController controller) {
      int planks = 0;
      for (ItemStack stack : controller.getItemStorage().getItemStacksPlayerInventory(true)) {
         if (stack.is(Items.CRAFTING_TABLE) || stack.is(ItemTags.LOGS_THAT_BURN)) return true;
         if (stack.is(ItemTags.PLANKS)) planks += stack.getCount();
      }
      return planks >= 4;
   }

   private static Optional<BlockPos> nearbyTable(PlayerEngineController controller) {
      BlockPos origin = controller.getEntity().blockPosition();
      for (BlockPos pos : BlockPos.withinManhattan(origin, 4, 3, 4)) {
         if (pos.distSqr(origin) <= 16 && controller.getWorld().isLoaded(pos)
            && controller.getWorld().getBlockState(pos).is(Blocks.CRAFTING_TABLE)) {
            return Optional.of(pos.immutable());
         }
      }
      return Optional.empty();
   }

   @Override
   protected void onResourceStop(PlayerEngineController controller, Task interruptTask) {
      controller.getBehaviour().pop();
   }

   @Override
   protected boolean isEqualResource(ResourceTask other) {
      return other instanceof CraftInTableTask task ? Arrays.equals((Object[])task.targets, (Object[])this.targets) : false;
   }

   @Override
   protected String toDebugStringName() {
      return "Craft on table: " + Arrays.toString(Arrays.stream(this.targets).map(t -> t.getOutputItem().getDescription().getString()).toArray());
   }

   public RecipeTarget[] getRecipeTargets() {
      return this.targets;
   }
}
