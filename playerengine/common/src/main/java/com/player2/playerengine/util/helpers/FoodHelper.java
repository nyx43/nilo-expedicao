package com.player2.playerengine.util.helpers;

import com.player2.playerengine.PlayerEngineController;
import com.player2.playerengine.tasks.entity.GiveItemToPlayerTask;
import java.util.Objects;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.effect.MobEffectCategory;
import net.minecraft.world.food.FoodProperties;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

public final class FoodHelper {
   private FoodHelper() {
   }

   public static FoodProperties foodForEating(ItemStack stack, boolean emergency) {
      if (stack.isEmpty() || stack.is(Items.PUFFERFISH) || stack.is(Items.POISONOUS_POTATO) || stack.is(Items.SPIDER_EYE)) {
         return null;
      }
      FoodProperties food = stack.get(DataComponents.FOOD);
      if (food == null || food.nutrition() <= 0) return null;
      if (emergency && (isVanillaChicken(stack) || (stack.is(Items.ROTTEN_FLESH) && hasDefaultFood(stack)))) {
         return food;
      }
      return food.effects().stream().anyMatch(effect ->
         effect.probability() > 0 && effect.effect().getEffect().value().getCategory() == MobEffectCategory.HARMFUL) ? null : food;
   }

   public static boolean canRecoverWith(ItemStack stack) {
      return foodForEating(stack, false) != null || isVanillaChicken(stack);
   }

   public static boolean isReservedForDelivery(PlayerEngineController controller, ItemStack stack) {
      var task = controller.getUserTaskChain().getCurrentTask();
      return task != null && task.thisOrChildSatisfies(child ->
         child instanceof GiveItemToPlayerTask delivery && delivery.reserves(stack.getItem()));
   }

   private static boolean hasDefaultFood(ItemStack stack) {
      return Objects.equals(stack.get(DataComponents.FOOD), stack.getItem().components().get(DataComponents.FOOD));
   }

   private static boolean isVanillaChicken(ItemStack stack) {
      // A galinha crua é recuperável para cozinhar. Só serve diretamente em emergência.
      return stack.is(Items.CHICKEN) && hasDefaultFood(stack);
   }
}
