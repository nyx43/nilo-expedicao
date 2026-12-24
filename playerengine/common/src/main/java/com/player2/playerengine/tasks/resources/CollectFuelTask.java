package com.player2.playerengine.tasks.resources;

import com.player2.playerengine.TaskCatalogue;
import com.player2.playerengine.tasks.movement.DefaultGoToDimensionTask;
import com.player2.playerengine.tasks.movement.PickupDroppedItemTask;
import com.player2.playerengine.tasks.base.Task;
import com.player2.playerengine.util.Dimension;
import com.player2.playerengine.util.helpers.StorageHelper;
import com.player2.playerengine.util.helpers.WorldHelper;
import net.minecraft.world.item.Items;

public class CollectFuelTask extends Task {
   private final double targetFuel;

   public CollectFuelTask(double targetFuel) {
      this.targetFuel = targetFuel;
   }

   @Override
   protected void onStart() {
   }

   @Override
   protected Task onTick() {
      switch (WorldHelper.getCurrentDimension(this.controller)) {
         case OVERWORLD:
            this.setDebugState("Collecting coal.");
            double inventoryFuel = StorageHelper.calculateInventoryFuelCount(this.controller);
            double remainingFuel = this.targetFuel - inventoryFuel;
            if (remainingFuel <= 1.0E-6) {
               return null;
            }
            int coalNeeded = (int)Math.ceil((remainingFuel - 1.0E-6) / 8.0);
            int existingCoal = this.controller.getItemStorage().getItemCount(Items.COAL);
            int coalTarget = existingCoal + coalNeeded;
            var player = this.controller.getPlayer();
            if (this.controller.getEntityTracker().getClosestItemDrop(player.position(),
               drop -> drop.distanceToSqr(player) <= 144, Items.COAL).isPresent()) {
               return new PickupDroppedItemTask(Items.COAL, coalTarget, false);
            }
            return TaskCatalogue.getItemTask(Items.COAL, coalTarget);
         case END:
            this.setDebugState("Going to overworld, since, well, no more fuel can be found here.");
            return new DefaultGoToDimensionTask(Dimension.OVERWORLD);
         case NETHER:
            this.setDebugState("Going to overworld, since we COULD use wood but wood confuses the bot. A bug at the moment.");
            return new DefaultGoToDimensionTask(Dimension.OVERWORLD);
         default:
            this.setDebugState("INVALID DIMENSION: " + WorldHelper.getCurrentDimension(this.controller));
            return null;
      }
   }

   @Override
   protected void onStop(Task interruptTask) {
   }

   @Override
   protected boolean isEqual(Task other) {
      return other instanceof CollectFuelTask task ? Math.abs(task.targetFuel - this.targetFuel) < 0.01 : false;
   }

   @Override
   public boolean isFinished() {
      return StorageHelper.calculateInventoryFuelCount(this.controller) >= this.targetFuel - 1.0E-6;
   }

   @Override
   protected String toDebugString() {
      return "Collect Fuel: x" + this.targetFuel;
   }
}
