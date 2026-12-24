package com.player2.playerengine.tasks.resources;

import com.player2.playerengine.PlayerEngineController;
import com.player2.playerengine.TaskCatalogue;
import com.player2.playerengine.multiversion.item.ItemVer;
import com.player2.playerengine.tasks.CraftInInventoryTask;
import com.player2.playerengine.tasks.container.CraftInTableTask;
import com.player2.playerengine.tasks.container.SmeltInFurnaceTask;
import com.player2.playerengine.tasks.movement.PickupDroppedItemTask;
import com.player2.playerengine.tasks.movement.TimeoutWanderTask;
import com.player2.playerengine.tasks.base.Task;
import com.player2.playerengine.util.CraftingRecipe;
import com.player2.playerengine.util.ItemTarget;
import com.player2.playerengine.util.MiningRequirement;
import com.player2.playerengine.util.RecipeTarget;
import com.player2.playerengine.util.SmeltTarget;
import com.player2.playerengine.util.helpers.StorageHelper;
import com.player2.playerengine.util.time.TimerGame;
import java.util.Arrays;
import java.util.Objects;
import java.util.Optional;
import java.util.function.Predicate;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.animal.Chicken;
import net.minecraft.world.entity.animal.Cow;
import net.minecraft.world.entity.animal.Pig;
import net.minecraft.world.entity.animal.Rabbit;
import net.minecraft.world.entity.animal.Sheep;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CropBlock;

public class CollectFoodTask extends Task {
   public static final CollectFoodTask.CookableFoodTarget[] COOKABLE_FOODS = new CollectFoodTask.CookableFoodTarget[]{
      new CollectFoodTask.CookableFoodTarget("beef", Cow.class),
      new CollectFoodTask.CookableFoodTarget("porkchop", Pig.class),
      new CollectFoodTask.CookableFoodTarget("chicken", Chicken.class),
      new CollectFoodTask.CookableFoodTarget("mutton", Sheep.class),
      new CollectFoodTask.CookableFoodTarget("rabbit", Rabbit.class)
   };
   public static final Item[] ITEMS_TO_PICK_UP = new Item[]{
      Items.ENCHANTED_GOLDEN_APPLE, Items.GOLDEN_APPLE, Items.GOLDEN_CARROT, Items.BREAD, Items.BAKED_POTATO,
      Items.COOKED_BEEF, Items.COOKED_PORKCHOP, Items.COOKED_MUTTON, Items.COOKED_CHICKEN, Items.COOKED_RABBIT,
      Items.COOKED_COD, Items.COOKED_SALMON, Items.APPLE
   };
   public static final CollectFoodTask.CropTarget[] CROPS = new CollectFoodTask.CropTarget[]{
      new CollectFoodTask.CropTarget(Items.WHEAT, Blocks.WHEAT), new CollectFoodTask.CropTarget(Items.CARROT, Blocks.CARROTS)
   };
   private final double unitsNeeded;
   private final TimerGame checkNewOptionsTimer = new TimerGame(10.0);
   private Task currentResourceTask = null;
   // Three normal furnace cycles without a load or withdrawal, counting only active cooking ticks.
   private static final int COOKING_IDLE_LIMIT = 600;
   private SmeltInFurnaceTask smeltTask;
   private int idleCookingTicks;
   private int lastTransfers;
   private boolean cookingStalled;

   public CollectFoodTask(double unitsNeeded) {
      this.unitsNeeded = unitsNeeded;
   }

   @Override
   protected void onStart() {
      this.controller.getBehaviour().push();
      this.controller.getBehaviour().addProtectedItems(ITEMS_TO_PICK_UP);
      this.controller.getBehaviour().addProtectedItems(
         Items.HAY_BLOCK, Items.SWEET_BERRIES, Items.CARROT, Items.POTATO,
         Items.BEEF, Items.PORKCHOP, Items.MUTTON, Items.CHICKEN, Items.RABBIT, Items.COD, Items.SALMON
      );
   }

   @Override
   protected Task onTick() {
      blackListChickenJockeys(this.controller);
      blacklistPillagerHayBales(this.controller);
      if (this.isCooking()) {
         if (this.lastTransfers != this.smeltTask.batchTransfers()) {
            this.lastTransfers = this.smeltTask.batchTransfers();
            this.idleCookingTicks = 0;
         } else if (++this.idleCookingTicks >= COOKING_IDLE_LIMIT) {
            this.cookingStalled = true;
            this.smeltTask = null;
            this.setDebugState("No progress cooking food in furnace.");
            return null;
         }
         this.setDebugState("Cooking food in furnace");
         return this.smeltTask;
      }
      this.smeltTask = null;
      SmeltTarget toSmelt = this.getBestSmeltTarget(this.controller);
      if (toSmelt != null) {
         boolean enoughPotential = calculateFoodPotential(this.controller) >= this.unitsNeeded;
         boolean noMoreNearbyAnimals = this.getBestAnimalToKill(this.controller) == null;
         int totalRaw = countCookableRawFood(this.controller);
         if (enoughPotential || totalRaw >= 3 || noMoreNearbyAnimals) {
            this.setDebugState("Cooking food in furnace");
            this.smeltTask = SmeltInFurnaceTask.cookingBatch(toSmelt);
            this.idleCookingTicks = 0;
            this.lastTransfers = 0;
            return this.smeltTask;
         }
      }
      {
         if (this.checkNewOptionsTimer.elapsed()) {
            this.checkNewOptionsTimer.reset();
            this.currentResourceTask = null;
         }

         if (this.currentResourceTask != null
            && this.currentResourceTask.isActive()
            && !this.currentResourceTask.isFinished()
            && !this.currentResourceTask.thisOrChildAreTimedOut()) {
            return this.currentResourceTask;
         } else {
            double potentialFood = StorageHelper.calculateInventoryFoodScore(this.controller);
            if (potentialFood >= this.unitsNeeded) {
               if (this.controller.getItemStorage().getItemCount(Items.HAY_BLOCK) >= 1) {
                  this.setDebugState("Crafting wheat from hay");
                  this.currentResourceTask = new CraftInInventoryTask(
                     new RecipeTarget(Items.WHEAT, 9, CraftingRecipe.newShapedRecipe("wheat", new ItemTarget[]{new ItemTarget(Items.HAY_BLOCK, 1)}, 9))
                  );
                  return this.currentResourceTask;
               }

               if (this.controller.getItemStorage().getItemCount(Items.WHEAT) >= 3) {
                  this.setDebugState("Crafting bread");
                  this.currentResourceTask = new CraftInTableTask(
                     new RecipeTarget(Items.BREAD, 1, CraftingRecipe.newShapedRecipe("bread", new ItemTarget[]{new ItemTarget(Items.WHEAT, 3)}, 1))
                  );
                  return this.currentResourceTask;
               }
            }

            for (Item item : ITEMS_TO_PICK_UP) {
               if (this.controller.getEntityTracker().itemDropped(item)) {
                  this.setDebugState("Picking up high-value food: " + item.getDescription().getString());
                  this.currentResourceTask = new PickupDroppedItemTask(new ItemTarget(item), true);
                  return this.currentResourceTask;
               }
            }

            for (CollectFoodTask.CookableFoodTarget cookable : COOKABLE_FOODS) {
               if (this.controller.getEntityTracker().itemDropped(cookable.getRaw(), cookable.getCooked())) {
                  this.setDebugState("Picking up dropped meat");
                  this.currentResourceTask = new PickupDroppedItemTask(new ItemTarget(cookable.getRaw(), cookable.getCooked()), true);
                  return this.currentResourceTask;
               }
            }

            if (this.controller.getBlockScanner().anyFound(Blocks.HAY_BLOCK)) {
               this.setDebugState("Collecting hay bales");
               this.currentResourceTask = new MineAndCollectTask(new ItemTarget(Items.HAY_BLOCK, 9999), new Block[]{Blocks.HAY_BLOCK}, MiningRequirement.HAND);
               return this.currentResourceTask;
            } else {
               for (CollectFoodTask.CropTarget crop : CROPS) {
                  if (this.controller.getBlockScanner().anyFound(pos -> isCropMature(this.controller, pos, crop.cropBlock), crop.cropBlock)) {
                     this.setDebugState("Harvesting " + crop.cropItem.getDescription().getString());
                     this.currentResourceTask = new CollectCropTask(new ItemTarget(crop.cropItem, 9999), new Block[]{crop.cropBlock}, crop.cropItem);
                     return this.currentResourceTask;
                  }
               }

               Entity bestEntityToKill = this.getBestAnimalToKill(this.controller);
               if (bestEntityToKill != null) {
                  this.setDebugState("Killing " + bestEntityToKill.getType().getDescription().getString());
                  Item rawFood = Arrays.stream(COOKABLE_FOODS).filter(c -> c.mobToKill == bestEntityToKill.getClass()).findFirst().get().getRaw();
                  int targetRaw = this.controller.getItemStorage().getItemCount(rawFood) + 1;
                  this.currentResourceTask = new KillAndLootTask(bestEntityToKill.getClass(), new ItemTarget(rawFood, targetRaw));
                  return this.currentResourceTask;
               } else if (this.controller.getBlockScanner().anyFound(Blocks.SWEET_BERRY_BUSH)) {
                  this.setDebugState("Collecting sweet berries");
                  this.currentResourceTask = new MineAndCollectTask(
                     new ItemTarget(Items.SWEET_BERRIES, 9999), new Block[]{Blocks.SWEET_BERRY_BUSH}, MiningRequirement.HAND
                  );
                  return this.currentResourceTask;
               } else {
                  this.setDebugState("Searching for food source...");
                  return new TimeoutWanderTask();
               }
            }
         }
      }
   }

   @Override
   protected void onStop(Task interruptTask) {
      // Task.interrupt also invokes onStop. Keep the original target count and furnace on resume.
      this.controller.getBehaviour().pop();
   }

   public boolean isCooking() {
      return this.smeltTask != null && !this.smeltTask.stopped()
         && (this.smeltTask.controller == null || !this.smeltTask.isFinished());
   }

   public boolean cookingStalled() {
      return this.cookingStalled;
   }

   @Override
   public boolean isFinished() {
      return !this.isCooking() && calculateReadyFoodScore(this.controller) >= this.unitsNeeded && !hasCookableRawFood(this.controller);
   }

   @Override
   protected boolean isEqual(Task other) {
      return other instanceof CollectFoodTask task ? task.unitsNeeded == this.unitsNeeded : false;
   }

   @Override
   protected String toDebugString() {
      return "Collecting and cooking " + (int)this.unitsNeeded + " food units.";
   }

   public static boolean isRawMeatOrPotato(Item item) {
      return item == Items.BEEF
         || item == Items.PORKCHOP
         || item == Items.MUTTON
         || item == Items.CHICKEN
         || item == Items.RABBIT
         || item == Items.COD
         || item == Items.SALMON
         || item == Items.POTATO;
   }

   public static int countCookableRawFood(PlayerEngineController controller) {
      int total = 0;
      for (CollectFoodTask.CookableFoodTarget cookable : COOKABLE_FOODS) {
         total += controller.getItemStorage().getItemCount(cookable.getRaw());
      }
      total += controller.getItemStorage().getItemCount(Items.COD, Items.SALMON, Items.POTATO);
      return total;
   }

   public static boolean hasCookableRawFood(PlayerEngineController controller) {
      return countCookableRawFood(controller) > 0;
   }

   public static int calculateReadyFoodScore(PlayerEngineController controller) {
      int result = 0;
      for (ItemStack stack : controller.getItemStorage().getItemStacksPlayerInventory(true)) {
         if (ItemVer.isFood(stack)
            && !isRawMeatOrPotato(stack.getItem())
            && !stack.is(Items.ROTTEN_FLESH)
            && !stack.is(Items.SPIDER_EYE)
            && !stack.is(Items.PUFFERFISH)
            && !stack.is(Items.POISONOUS_POTATO)) {
            var comp = ItemVer.getFoodComponent(stack.getItem());
            if (comp != null) {
               result += comp.getHunger() * stack.getCount();
            }
         }
      }
      return result;
   }

   private SmeltTarget getBestSmeltTarget(PlayerEngineController controller) {
      for (CollectFoodTask.CookableFoodTarget cookable : COOKABLE_FOODS) {
         int rawCount = controller.getItemStorage().getItemCount(cookable.getRaw());
         if (rawCount > 0) {
            int cookedCount = controller.getItemStorage().getItemCount(cookable.getCooked());
            return new SmeltTarget(new ItemTarget(cookable.getCooked(), cookedCount + rawCount), new ItemTarget(cookable.getRaw(), rawCount));
         }
      }
      int cod = controller.getItemStorage().getItemCount(Items.COD);
      if (cod > 0) {
         int cooked = controller.getItemStorage().getItemCount(Items.COOKED_COD);
         return new SmeltTarget(new ItemTarget(Items.COOKED_COD, cooked + cod), new ItemTarget(Items.COD, cod));
      }
      int salmon = controller.getItemStorage().getItemCount(Items.SALMON);
      if (salmon > 0) {
         int cooked = controller.getItemStorage().getItemCount(Items.COOKED_SALMON);
         return new SmeltTarget(new ItemTarget(Items.COOKED_SALMON, cooked + salmon), new ItemTarget(Items.SALMON, salmon));
      }
      int potato = controller.getItemStorage().getItemCount(Items.POTATO);
      if (potato > 0) {
         int baked = controller.getItemStorage().getItemCount(Items.BAKED_POTATO);
         return new SmeltTarget(new ItemTarget(Items.BAKED_POTATO, baked + potato), new ItemTarget(Items.POTATO, potato));
      }

      return null;
   }

   private Entity getBestAnimalToKill(PlayerEngineController controller) {
      double bestScore = -1.0;
      Entity bestEntity = null;
      Predicate<Entity> notBaby = entity -> entity instanceof LivingEntity && !((LivingEntity)entity).isBaby();

      for (CollectFoodTask.CookableFoodTarget cookable : COOKABLE_FOODS) {
         if (controller.getEntityTracker().entityFound(cookable.mobToKill)) {
            Optional<Entity> nearest = controller.getEntityTracker().getClosestEntity(controller.getEntity().position(), notBaby, cookable.mobToKill);
            if (nearest.isPresent()) {
               double distanceSq = nearest.get().position().distanceToSqr(controller.getEntity().position());
               double verticalDiff = Math.abs(nearest.get().getY() - controller.getEntity().getY());
               if (distanceSq > 0.0 && distanceSq <= 64.0 * 64.0 && verticalDiff <= 40.0) {
                  double score = cookable.getCookedUnits() / distanceSq;
                  if (score > bestScore) {
                     bestScore = score;
                     bestEntity = nearest.get();
                  }
               }
            }
         }
      }

      return bestEntity;
   }

   public static void blackListChickenJockeys(PlayerEngineController controller) {
      for (Chicken chicken : controller.getEntityTracker().getTrackedEntities(Chicken.class)) {
         if (chicken.isVehicle()) {
            controller.getEntityTracker().requestEntityUnreachable(chicken);
         }
      }
   }

   private static void blacklistPillagerHayBales(PlayerEngineController controller) {
      for (BlockPos pos : controller.getBlockScanner().getKnownLocations(Blocks.HAY_BLOCK)) {
         if (controller.getWorld().getBlockState(pos.above()).is(Blocks.CARVED_PUMPKIN)) {
            controller.getBlockScanner().requestBlockUnreachable(pos, 0);
         }
      }
   }

   private static boolean isCropMature(PlayerEngineController controller, BlockPos pos, Block block) {
      if (!controller.getChunkTracker().isChunkLoaded(pos)) {
         return false;
      } else {
         return controller.getWorld().getBlockState(pos).getBlock() instanceof CropBlock crop ? crop.isMaxAge(controller.getWorld().getBlockState(pos)) : true;
      }
   }

   public static double calculateFoodPotential(PlayerEngineController mod) {
      double potentialFood = 0.0;

      for (ItemStack food : mod.getItemStorage().getItemStacksPlayerInventory(true)) {
         potentialFood += CollectMeatTask.getFoodPotential(food);
      }

      int potentialBread = mod.getItemStorage().getItemCount(Items.WHEAT) / 3 + mod.getItemStorage().getItemCount(Items.HAY_BLOCK) * 3;
      return potentialFood + Objects.requireNonNull(ItemVer.getFoodComponent(Items.BREAD)).getHunger() * potentialBread;
   }

   public static class CookableFoodTarget {
      public final String rawFood;
      public final String cookedFood;
      public final Class<? extends Entity> mobToKill;

      public CookableFoodTarget(String rawFood, Class<? extends Entity> mobToKill) {
         this(rawFood, "cooked_" + rawFood, mobToKill);
      }

      public CookableFoodTarget(String rawFood, String cookedFood, Class<? extends Entity> mobToKill) {
         this.rawFood = rawFood;
         this.cookedFood = cookedFood;
         this.mobToKill = mobToKill;
      }

      public Item getRaw() {
         return TaskCatalogue.getItemMatches(this.rawFood)[0];
      }

      public Item getCooked() {
         return TaskCatalogue.getItemMatches(this.cookedFood)[0];
      }

      public int getCookedUnits() {
         return ItemVer.getFoodComponent(this.getCooked()).getHunger();
      }
   }

   public static class CropTarget {
      public final Item cropItem;
      public final Block cropBlock;

      public CropTarget(Item cropItem, Block cropBlock) {
         this.cropItem = cropItem;
         this.cropBlock = cropBlock;
      }
   }
}
