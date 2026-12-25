package com.player2.playerengine.util.helpers;

import com.player2.playerengine.PlayerEngineController;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.Items;

/** Helpers para erguer/baixar o escudo diretamente via LivingEntity.startUsingItem. */
public final class ShieldHelper {

   private ShieldHelper() {
   }

   public static boolean raiseShield(PlayerEngineController mod) {
      LivingEntity entity = mod.getEntity();
      if (entity == null || !entity.getOffhandItem().is(Items.SHIELD)) {
         return false;
      }

      if (mod.getFoodChain() != null && mod.getFoodChain().isTryingToEat()) {
         return false;
      }

      if (entity.isUsingItem()) {
         return entity.getUsedItemHand() == InteractionHand.OFF_HAND && entity.getUseItem().is(Items.SHIELD);
      }

      entity.startUsingItem(InteractionHand.OFF_HAND);
      return true;
   }

   public static void lowerShield(PlayerEngineController mod) {
      LivingEntity entity = mod.getEntity();
      if (entity != null && entity.isUsingItem() && entity.getUsedItemHand() == InteractionHand.OFF_HAND
         && entity.getUseItem().is(Items.SHIELD)) {
         entity.stopUsingItem();
      }
   }

   public static boolean isBlocking(PlayerEngineController mod) {
      LivingEntity entity = mod.getEntity();
      return entity != null && entity.isBlocking();
   }
}
