package com.player2.playerengine.tasks.container;

import com.player2.playerengine.PlayerEngineController;
import com.player2.playerengine.automaton.api.entity.IInventoryProvider;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.RandomizableContainerBlockEntity;

final class ContainerWithdrawal {
   private ContainerWithdrawal() {
   }

   static int move(PlayerEngineController controller, RandomizableContainerBlockEntity container, int slot, ItemStack stack, int limit) {
      // A predicate or access hook may have replaced the source slot during selection.
      if (limit <= 0 || stack.isEmpty() || !ItemStack.matches(stack, container.getItem(slot))) return 0;
      var inventory = ((IInventoryProvider)controller.getEntity()).getLivingInventory();
      int requested = Math.min(stack.getCount(), limit);
      ItemStack remaining = stack.copyWithCount(requested);
      inventory.insertStack(remaining);
      int moved = requested - remaining.getCount();
      if (moved > 0) {
         container.setItem(slot, stack.copyWithCount(stack.getCount() - moved));
         container.setChanged();
         controller.getItemStorage().registerSlotAction();
      }
      return moved;
   }
}
