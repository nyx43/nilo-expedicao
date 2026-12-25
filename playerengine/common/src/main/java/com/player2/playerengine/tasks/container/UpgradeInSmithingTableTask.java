package com.player2.playerengine.tasks.container;

import com.player2.playerengine.PlayerEngineController;
import com.player2.playerengine.TaskCatalogue;
import com.player2.playerengine.tasks.ResourceTask;
import com.player2.playerengine.tasks.construction.PlaceBlockNearbyTask;
import com.player2.playerengine.tasks.misc.EquipArmorTask;
import com.player2.playerengine.tasks.movement.GetToBlockTask;
import com.player2.playerengine.tasks.squashed.CataloguedResourceTask;
import com.player2.playerengine.tasks.base.Task;
import com.player2.playerengine.util.ItemTarget;
import com.player2.playerengine.util.helpers.StorageHelper;
import com.player2.playerengine.automaton.api.entity.IInventoryProvider;
import com.player2.playerengine.automaton.api.entity.LivingEntityInventory;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.stream.IntStream;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.item.crafting.SmithingRecipeInput;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.item.ArmorItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;

public class UpgradeInSmithingTableTask extends ResourceTask {
   private final ItemTarget tool;
   private final ItemTarget template;
   private final ItemTarget material;
   private final ItemTarget output;
   private BlockPos tablePos;
   private ServerLevel tableLevel;

   public UpgradeInSmithingTableTask(ItemTarget tool, ItemTarget material, ItemTarget output) {
      super(output);
      this.tool = new ItemTarget(tool, output.getTargetCount());
      this.material = new ItemTarget(material, output.getTargetCount());
      this.template = new ItemTarget(Items.NETHERITE_UPGRADE_SMITHING_TEMPLATE, output.getTargetCount());
      this.output = output;
   }

   @Override
   protected boolean shouldAvoidPickingUp(PlayerEngineController controller) {
      return false;
   }

   @Override
   protected void onResourceStart(PlayerEngineController controller) {
      controller.getBehaviour().addProtectedItems(this.tool.getMatches());
      controller.getBehaviour().addProtectedItems(this.material.getMatches());
      controller.getBehaviour().addProtectedItems(this.template.getMatches());
      controller.getBehaviour().addProtectedItems(Items.SMITHING_TABLE);
   }

   @Override
   protected Task onResourceTick(PlayerEngineController controller) {
      int needed = this.output.getTargetCount() - controller.getItemStorage().getItemCount(this.output);
      if (needed <= 0) {
         return null;
      }
      if (controller.getItemStorage().getItemCount(this.tool) < needed
         || controller.getItemStorage().getItemCount(this.material) < needed
         || controller.getItemStorage().getItemCount(this.template) < needed) {
         this.setDebugState("Getting materials for upgrade");
         return new CataloguedResourceTask(new ItemTarget(this.tool, needed), new ItemTarget(this.material, needed), new ItemTarget(this.template, needed));
      }

      ServerLevel level = controller.getWorld();
      if (!level.getServer().isSameThread() || controller.getEntity().level() != level) {
         return null;
      }
      if (this.tableLevel != level || !isTable(level, this.tablePos)) {
         this.tableLevel = level;
         this.tablePos = null;
         Optional<BlockPos> nearestTable = controller.getBlockScanner().getNearestBlock(pos -> isTable(level, pos), Blocks.SMITHING_TABLE);
         if (nearestTable.isEmpty()) {
            if (controller.getItemStorage().hasItem(Items.SMITHING_TABLE)) {
               this.setDebugState("Placing smithing table.");
               return new PlaceBlockNearbyTask(Blocks.SMITHING_TABLE);
            }
            this.setDebugState("Obtaining smithing table.");
            return TaskCatalogue.getItemTask(Items.SMITHING_TABLE, 1);
         }
         this.tablePos = nearestTable.get();
      }

      Vec3 eyes = controller.getEntity().getEyePosition();
      Vec3 center = Vec3.atCenterOf(this.tablePos);
      if (eyes.distanceToSqr(center) > 4.5 * 4.5) {
         this.setDebugState("Going to smithing table.");
         return new GetToBlockTask(this.tablePos);
      }
      var hit = level.clip(new ClipContext(eyes, center, ClipContext.Block.OUTLINE, ClipContext.Fluid.NONE, controller.getEntity()));
      if (hit.getType() != HitResult.Type.BLOCK || !this.tablePos.equals(hit.getBlockPos())) {
         this.setDebugState("Smithing table is obstructed.");
         return new GetToBlockTask(this.tablePos);
      }
      if (!controller.canAccessSmithingTable(this.tablePos, hit)) {
         this.setDebugState("Smithing table access denied.");
         return null;
      }
      if (this.isActive() && controller.getEntity().isAlive() && controller.getEntity().level() == level
         && isTable(level, this.tablePos) && controller.getEntity() instanceof IInventoryProvider provider) {
         this.upgrade(controller, level, provider.getLivingInventory());
      }
      return null;
   }

   private static boolean isTable(ServerLevel level, BlockPos pos) {
      return pos != null && level.isLoaded(pos) && level.getBlockState(pos).is(Blocks.SMITHING_TABLE);
   }

   private void upgrade(PlayerEngineController controller, ServerLevel level, LivingEntityInventory inventory) {
      List<ItemStack> original = IntStream.range(0, inventory.getContainerSize())
         .mapToObj(slot -> inventory.getItem(slot).copy())
         .toList();
      int[] templates = matchingSlots(original, this.template);
      int[] bases = matchingBaseSlots(original, this.tool);
      int[] materials = matchingSlots(original, this.material);
      boolean matchedRecipe = false;
      for (int templateSlot : templates) {
         for (int baseSlot : bases) {
            for (int materialSlot : materials) {
               if (templateSlot == baseSlot || templateSlot == materialSlot || baseSlot == materialSlot) {
                  continue;
               }
               var input = new SmithingRecipeInput(original.get(templateSlot).copy(),
                  original.get(baseSlot).copy(), original.get(materialSlot).copy());
               // SmithingMenu chooses the first match from this ordered list.
               var recipes = level.getRecipeManager().getRecipesFor(RecipeType.SMITHING, input, level);
               if (recipes.isEmpty()) {
                  continue;
               }
               ItemStack result = recipes.getFirst().value().assemble(input, level.registryAccess());
               if (result.isEmpty() || !this.output.matches(result.getItem()) || !result.isItemEnabled(level.enabledFeatures())) {
                  continue;
               }
               matchedRecipe = true;
               if (this.tryStoreResult(controller, inventory, original, result, baseSlot, templateSlot, baseSlot, materialSlot)) {
                  this.setDebugState("Upgraded item.");
                  return;
               }
            }
         }
      }
      this.setDebugState(matchedRecipe ? "No room for smithing result." : "No matching smithing recipe.");
   }

   private static int[] matchingSlots(List<ItemStack> inventory, ItemTarget target) {
      return IntStream.range(0, inventory.size())
         .filter(slot -> slot < LivingEntityInventory.MAIN_SIZE || slot == LivingEntityInventory.OFF_HAND_SLOT)
         .filter(slot -> !inventory.get(slot).isEmpty() && target.matches(inventory.get(slot).getItem()))
         .toArray();
   }

   private static int[] matchingBaseSlots(List<ItemStack> inventory, ItemTarget target) {
      return IntStream.range(0, inventory.size())
         .filter(slot -> !inventory.get(slot).isEmpty() && target.matches(inventory.get(slot).getItem()))
         .toArray();
   }

   private boolean tryStoreResult(PlayerEngineController controller, LivingEntityInventory inventory,
                                  List<ItemStack> original, ItemStack result, int baseSlot, int... consumedSlots) {
      List<ItemStack> updated = new ArrayList<>(original);
      for (int slot : consumedSlots) {
         ItemStack stack = original.get(slot);
         updated.set(slot, stack.copyWithCount(stack.getCount() - 1));
      }
      int remaining = result.getCount();
      if (baseSlot >= LivingEntityInventory.MAIN_SIZE && baseSlot < LivingEntityInventory.OFF_HAND_SLOT
         && remaining == 1 && updated.get(baseSlot).isEmpty()
         && result.getItem() instanceof ArmorItem armor
         && baseSlot == LivingEntityInventory.MAIN_SIZE + armor.getType().getSlot().getIndex()) {
         updated.set(baseSlot, result.copy());
         remaining = 0;
      }
      int limit = Math.min(inventory.getMaxStackSize(), result.getMaxStackSize());
      for (int slot : matchingSlots(updated, this.output)) {
         if (remaining <= 0) break;
         ItemStack stack = updated.get(slot);
         if (ItemStack.isSameItemSameComponents(stack, result)) {
            int added = Math.min(remaining, Math.max(0, limit - stack.getCount()));
            updated.set(slot, stack.copyWithCount(stack.getCount() + added));
            remaining -= added;
         }
      }
      for (int slot = 0; remaining > 0 && slot < LivingEntityInventory.MAIN_SIZE; slot++) {
         if (updated.get(slot).isEmpty()) {
            int added = Math.min(remaining, limit);
            updated.set(slot, result.copyWithCount(added));
            remaining -= added;
         }
      }
      if (remaining > 0) {
         return false;
      }

      for (int slot = 0; slot < original.size(); slot++) {
         if (!ItemStack.matches(original.get(slot), inventory.getItem(slot))) {
            return false;
         }
      }
      for (int slot = 0; slot < updated.size(); slot++) {
         if (!ItemStack.matches(original.get(slot), updated.get(slot))) {
            inventory.setItem(slot, updated.get(slot));
         }
      }
      controller.getItemStorage().registerSlotAction();
      return true;
   }

   @Override
   protected void onResourceStop(PlayerEngineController controller, Task interruptTask) {
   }

   @Override
   protected boolean isEqualResource(ResourceTask other) {
      return !(other instanceof UpgradeInSmithingTableTask task)
         ? false
         : task.tool.equals(this.tool) && task.output.equals(this.output) && task.material.equals(this.material);
   }

   @Override
   protected String toDebugStringName() {
      return "Upgrading in Smithing Table";
   }

   public ItemTarget getMaterials() {
      return this.material;
   }

   public ItemTarget getTools() {
      return this.tool;
   }

   public ItemTarget getTemplate() {
      return this.template;
   }
}
