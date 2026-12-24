package br.com.joaovt.nilo.world;

import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.item.crafting.SingleRecipeInput;
import net.minecraft.world.item.crafting.SmeltingRecipe;
import net.minecraft.world.level.Level;

record FurnaceRecipe(ItemStack result, int ticks) {
    static FurnaceRecipe iron(Level level) {
        if (level == null) {
            return null;
        }
        SingleRecipeInput input = new SingleRecipeInput(new ItemStack(Items.RAW_IRON));
        RecipeHolder<SmeltingRecipe> holder = level.getRecipeManager()
                .getRecipeFor(RecipeType.SMELTING, input, level)
                .orElse(null);
        if (holder == null) {
            return null;
        }
        SmeltingRecipe recipe = holder.value();
        ItemStack assembled = recipe.assemble(input, level.registryAccess());
        int ticks = recipe.getCookingTime();
        if (ticks <= 0 || !assembled.is(Items.IRON_INGOT) || !assembled.isItemEnabled(level.enabledFeatures())) {
            return null;
        }
        return new FurnaceRecipe(assembled.copy(), ticks);
    }
}
