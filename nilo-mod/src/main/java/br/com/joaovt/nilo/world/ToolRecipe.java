package br.com.joaovt.nilo.world;

import java.util.function.Predicate;

import net.minecraft.tags.ItemTags;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/** Grade das receitas. M é o material escolhido, S é graveto e espaço é vazio. */
public enum ToolRecipe {
    AXE(2, "MM" + "MS" + " S"),
    PICKAXE(3, "MMM" + " S " + " S "),
    SHOVEL(1, "MSS"),
    HOE(2, "MM" + " S" + " S"),
    SWORD(1, "MMS");

    public enum Material {
        WOOD(stack -> stack.is(ItemTags.PLANKS),
                Items.WOODEN_AXE, Items.WOODEN_PICKAXE, Items.WOODEN_SHOVEL, Items.WOODEN_HOE, Items.WOODEN_SWORD),
        STONE(stack -> stack.is(ItemTags.STONE_TOOL_MATERIALS),
                Items.STONE_AXE, Items.STONE_PICKAXE, Items.STONE_SHOVEL, Items.STONE_HOE, Items.STONE_SWORD),
        IRON(stack -> stack.is(Items.IRON_INGOT),
                Items.IRON_AXE, Items.IRON_PICKAXE, Items.IRON_SHOVEL, Items.IRON_HOE, Items.IRON_SWORD),
        GOLD(stack -> stack.is(Items.GOLD_INGOT),
                Items.GOLDEN_AXE, Items.GOLDEN_PICKAXE, Items.GOLDEN_SHOVEL, Items.GOLDEN_HOE, Items.GOLDEN_SWORD),
        DIAMOND(stack -> stack.is(Items.DIAMOND),
                Items.DIAMOND_AXE, Items.DIAMOND_PICKAXE, Items.DIAMOND_SHOVEL, Items.DIAMOND_HOE, Items.DIAMOND_SWORD);

        final Predicate<ItemStack> ingredient;
        private final Item[] outputs;

        Material(Predicate<ItemStack> ingredient, Item... outputs) {
            this.ingredient = ingredient;
            this.outputs = outputs;
        }

        public Item item(ToolRecipe tool) { return outputs[tool.ordinal()]; }
        public String key() { return "nilo.material." + name().toLowerCase(java.util.Locale.ROOT); }
    }

    final int width;
    final String pattern;

    ToolRecipe(int width, String pattern) {
        this.width = width;
        this.pattern = pattern;
    }

    int count(char ingredient) {
        return (int) pattern.chars().filter(c -> c == ingredient).count();
    }
}
