package com.player2.playerengine.chains;

import com.player2.playerengine.PlayerEngineController;
import com.player2.playerengine.PlayerEngineSettings;
import com.player2.playerengine.multiversion.FoodComponentWrapper;
import com.player2.playerengine.multiversion.item.ItemVer;
import com.player2.playerengine.tasks.resources.CollectFoodTask;
import com.player2.playerengine.tasks.speedrun.DragonBreathTracker;
import com.player2.playerengine.tasks.base.TaskRunner;
import com.player2.playerengine.util.ItemTarget;
import com.player2.playerengine.util.helpers.ConfigHelper;
import com.player2.playerengine.util.helpers.WorldHelper;
import com.player2.playerengine.automaton.api.utils.input.Input;
import java.util.Optional;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Tuple;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

public class FoodChain extends SingleTaskChain {
   private static FoodChain.FoodChainConfig config;
   private boolean hasFood;
   private final DragonBreathTracker dragonBreathTracker = new DragonBreathTracker();
   private boolean isTryingToEat = false;
   private boolean requestFillup = false;
   private boolean needsToCollectFood = false;
   private static final int MISSION_FOOD_TARGET = 20;
   private boolean missionSurvival;
   private int foodSearchUntil;
   private int nextFoodSearch;
   private BlockPos foodSearchStart;
   private int foodScoreAtSearchStart;
   private int emptyFoodSearches;
   private boolean foodExhausted;
   private Optional<Item> cachedPerfectFood = Optional.empty();
   private boolean shouldStop = false;

   public FoodChain(TaskRunner runner) {
      super(runner);
   }

   @Override
   protected void onTaskFinish(PlayerEngineController controller) {
   }

   private void startEat(PlayerEngineController controller, Item food) {
      controller.getSlotHandler().forceEquipItem(new ItemTarget(food), true);
      controller.getExtraBaritoneSettings().setInteractionPaused(true);
      this.isTryingToEat = true;
      this.requestFillup = true;
      LivingEntity entity = controller.getEntity();
      if (entity != null && entity.isUsingItem() && entity.getUsedItemHand() == InteractionHand.OFF_HAND) {
         entity.stopUsingItem();
      }
      if (entity != null && !entity.isUsingItem() && entity.getMainHandItem().is(food)) {
         entity.startUsingItem(InteractionHand.MAIN_HAND);
      }
   }

   private void stopEat(PlayerEngineController controller) {
      if (this.isTryingToEat) {
         controller.getExtraBaritoneSettings().setInteractionPaused(false);
         this.isTryingToEat = false;
         this.requestFillup = false;
         LivingEntity entity = controller.getEntity();
         if (entity != null && entity.isUsingItem() && entity.getUsedItemHand() == InteractionHand.MAIN_HAND) {
            entity.stopUsingItem();
         }
         if (controller.getItemStorage().hasItem(Items.SHIELD) && !controller.getItemStorage().hasItemInOffhand(controller, Items.SHIELD)) {
            controller.getSlotHandler().forceEquipItemToOffhand(Items.SHIELD);
         }
      }
   }

   public boolean isTryingToEat() {
      return this.isTryingToEat;
   }

   public void enableMissionSurvival() {
      this.missionSurvival = true;
   }

   public boolean missionSurvivalEnabled() {
      return this.missionSurvival;
   }

   public boolean missionFoodExhausted() {
      return this.foodExhausted;
   }

   private boolean searchMissionFood(int foodScore, int readyFoodScore, boolean rawFoodPresent) {
      var entity = this.controller.getEntity();
      int tick = entity.tickCount;
      int hunger = this.controller.getBaritone().getEntityContext().hungerManager().getFoodLevel();
      if ((readyFoodScore >= MISSION_FOOD_TARGET && !rawFoodPresent)
         || (hunger >= 15 && !rawFoodPresent && readyFoodScore >= 5)) {
         this.foodSearchStart = null;
         this.emptyFoodSearches = 0;
         this.foodExhausted = false;
         return false;
      }
      if (this.foodSearchStart != null) {
         if (tick < this.foodSearchUntil && this.foodSearchStart.closerThan(entity.blockPosition(), 80)) {
            return true;
         }
         this.foodSearchStart = null;
         if (foodScore > this.foodScoreAtSearchStart || readyFoodScore > 0) {
            this.emptyFoodSearches = 0;
            this.foodExhausted = false;
            this.nextFoodSearch = tick + 100;
         } else {
            this.emptyFoodSearches++;
            if (this.emptyFoodSearches >= 2) {
               this.foodExhausted = true;
               this.nextFoodSearch = tick + 600;
            } else {
               this.nextFoodSearch = tick + 100;
            }
         }
         return false;
      }
      boolean needReserve = readyFoodScore < 8 && (hunger <= 14 || entity.getHealth() <= 10.0F);
      boolean shouldCookRaw = rawFoodPresent && readyFoodScore < MISSION_FOOD_TARGET && hunger <= 16;
      if ((needReserve || shouldCookRaw) && tick >= this.nextFoodSearch) {
         this.foodSearchStart = entity.blockPosition();
         this.foodScoreAtSearchStart = foodScore;
         this.foodSearchUntil = tick + 1600;
         return true;
      }
      return false;
   }

   @Override
   public float getPriority() {
      if (this.controller == null) {
         return Float.NEGATIVE_INFINITY;
      } else if (WorldHelper.isInNetherPortal(this.controller)) {
         this.stopEat(this.controller);
         return Float.NEGATIVE_INFINITY;
      } else if (this.controller.getMobDefenseChain().isShielding()) {
         this.stopEat(this.controller);
         return Float.NEGATIVE_INFINITY;
      } else {
         this.dragonBreathTracker.updateBreath(this.controller);

         for (BlockPos playerIn : WorldHelper.getBlocksTouchingPlayer(this.controller.getEntity())) {
            if (this.dragonBreathTracker.isTouchingDragonBreath(playerIn)) {
               this.stopEat(this.controller);
               return Float.NEGATIVE_INFINITY;
            }
         }

         if (this.controller.getModSettings().isAutoEat() && !this.controller.getEntity().isInLava() && !this.shouldStop) {
            if (this.controller.getMLGBucketChain().doneMLG() && !this.controller.getMLGBucketChain().isFalling(this.controller)) {
               Tuple<Integer, Optional<Item>> calculation = this.calculateFood(this.controller);
               int foodScore = (Integer)calculation.getA();
               this.cachedPerfectFood = (Optional<Item>)calculation.getB();
               hasFood = foodScore > 0;
               if (this.requestFillup && this.controller.getBaritone().getEntityContext().hungerManager().getFoodLevel() >= 20) {
                  this.requestFillup = false;
               }

               if (!hasFood) {
                  this.requestFillup = false;
               }

               int readyFoodScore = CollectFoodTask.calculateReadyFoodScore(this.controller);
               boolean rawFoodPresent = CollectFoodTask.hasCookableRawFood(this.controller);
               if (this.missionSurvival && this.mainTask instanceof CollectFoodTask food && food.cookingStalled()) {
                  this.setTask(null);
                  this.foodSearchStart = null;
                  this.nextFoodSearch = this.controller.getEntity().tickCount + 600;
                  this.foodExhausted = true;
               }
               boolean cookingBatch = this.mainTask instanceof CollectFoodTask collectTask && collectTask.isCooking();
               boolean searchingFood = this.missionSurvival && (cookingBatch || this.searchMissionFood(foodScore, readyFoodScore, rawFoodPresent));
               int currentHunger = this.controller.getBaritone().getEntityContext().hungerManager().getFoodLevel();
               boolean emergencyRaw = currentHunger <= 4 || this.controller.getEntity().getHealth() <= 4.0F;
               boolean holdForCooking = (cookingBatch && !emergencyRaw)
                  || (searchingFood
                     && this.cachedPerfectFood.isPresent()
                     && CollectFoodTask.isRawMeatOrPotato(this.cachedPerfectFood.get())
                     && !emergencyRaw);

               if (hasFood && !holdForCooking && (this.needsToEat() || this.requestFillup) && this.cachedPerfectFood.isPresent()) {
                  this.startEat(this.controller, this.cachedPerfectFood.get());
               } else {
                  this.stopEat(this.controller);
               }

               if (this.missionSurvival) {
                  if (searchingFood) {
                     if (!(this.mainTask instanceof CollectFoodTask)) {
                        this.setTask(new CollectFoodTask(MISSION_FOOD_TARGET));
                     }
                     return 55.0F;
                  }
                  this.setTask(null);
                  return this.isTryingToEat ? 55.0F : Float.NEGATIVE_INFINITY;
               }

               PlayerEngineSettings settings = this.controller.getModSettings();
               if (this.needsToCollectFood || foodScore < settings.getMinimumFoodAllowed()) {
                  this.needsToCollectFood = foodScore < settings.getFoodUnitsToCollect();
                  if (this.needsToCollectFood) {
                     this.setTask(new CollectFoodTask(settings.getFoodUnitsToCollect()));
                     return 55.0F;
                  }
               }

               this.setTask(null);
               return Float.NEGATIVE_INFINITY;
            } else {
               this.stopEat(this.controller);
               return Float.NEGATIVE_INFINITY;
            }
         } else {
            this.stopEat(this.controller);
            return Float.NEGATIVE_INFINITY;
         }
      }
   }

   @Override
   public boolean isActive() {
      return true;
   }

   @Override
   public String getName() {
      return "Food chain";
   }

   @Override
   protected void onStop() {
      super.onStop();
      if (this.controller != null) {
         this.stopEat(this.controller);
      }
   }

   public boolean needsToEat() {
      if (hasFood && !this.shouldStop) {
         LivingEntity player = this.controller.getEntity();
         int foodLevel = this.controller.getBaritone().getEntityContext().hungerManager().getFoodLevel();
         float health = player.getHealth();
         if (foodLevel >= 20) {
            return false;
         } else if (health <= 10.0F) {
            return true;
         } else if (player.isOnFire() || player.hasEffect(MobEffects.WITHER) || health < config.alwaysEatWhenWitherOrFireAndHealthBelow) {
            return true;
         } else if (foodLevel <= (this.missionSurvival ? 12 : config.alwaysEatWhenBelowHunger)) {
            return true;
         } else if (health < config.alwaysEatWhenBelowHealth) {
            return true;
         } else if (foodLevel < config.alwaysEatWhenBelowHungerAndPerfectFit && this.cachedPerfectFood.isPresent()) {
            int need = 20 - foodLevel;
            Item best = this.cachedPerfectFood.get();
            int fills = Optional.ofNullable(ItemVer.getFoodComponent(best)).map(FoodComponentWrapper::getHunger).orElse(-1);
            return fills > 0 && fills <= need;
         } else {
            return false;
         }
      } else {
         return false;
      }
   }

   private Tuple<Integer, Optional<Item>> calculateFood(PlayerEngineController controller) {
      Item bestFood = null;
      double bestFoodScore = Double.NEGATIVE_INFINITY;
      int foodTotal = 0;
      LivingEntity player = controller.getEntity();
      float health = player.getHealth();
      float hunger = controller.getBaritone().getEntityContext().hungerManager().getFoodLevel();
      float saturation = controller.getBaritone().getEntityContext().hungerManager().getSaturationLevel();

      for (ItemStack stack : controller.getItemStorage().getItemStacksPlayerInventory(true)) {
         if (ItemVer.isFood(stack) && !stack.is(Items.SPIDER_EYE)) {
            FoodComponentWrapper food = ItemVer.getFoodComponent(stack.getItem());
            if (food != null) {
               float hungerIfEaten = Math.min(hunger + food.getHunger(), 20.0F);
               float saturationIfEaten = Math.min(hungerIfEaten, saturation + food.getSaturationModifier());
               float gainedSaturation = saturationIfEaten - saturation;
               float gainedHunger = hungerIfEaten - hunger;
               float hungerWasted = food.getHunger() - gainedHunger;
               float score = gainedSaturation * 2.0F - hungerWasted;
               if (stack.is(Items.ROTTEN_FLESH)) {
                  score -= 100.0F;
               } else if (stack.is(Items.CHICKEN)) {
                  score -= 200.0F;
               } else if (CollectFoodTask.isRawMeatOrPotato(stack.getItem())) {
                  score -= 40.0F;
               }

               if (score > bestFoodScore) {
                  bestFoodScore = score;
                  bestFood = stack.getItem();
               }

               foodTotal += food.getHunger() * stack.getCount();
            }
         }
      }

      return new Tuple(foodTotal, Optional.ofNullable(bestFood));
   }

   public boolean hasFood() {
      return hasFood;
   }

   public void shouldStop(boolean shouldStopInput) {
      this.shouldStop = shouldStopInput;
   }

   public boolean isShouldStop() {
      return this.shouldStop;
   }

   static {
      ConfigHelper.loadConfig(
         "configs/food_chain_settings.json", FoodChain.FoodChainConfig::new, FoodChain.FoodChainConfig.class, newConfig -> config = newConfig
      );
   }

   static class FoodChainConfig {
      public int alwaysEatWhenWitherOrFireAndHealthBelow = 6;
      public int alwaysEatWhenBelowHunger = 10;
      public int alwaysEatWhenBelowHealth = 14;
      public int alwaysEatWhenBelowHungerAndPerfectFit = 15;
   }
}
