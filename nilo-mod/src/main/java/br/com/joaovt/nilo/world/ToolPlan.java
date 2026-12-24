package br.com.joaovt.nilo.world;

import java.util.Arrays;
import java.util.List;

import br.com.joaovt.nilo.world.ToolRecipe.Material;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.item.ItemStack;

/** O pedido de uma ferramenta é explícito. Um kit só completa as peças que faltam. */
record ToolPlan(Material material, List<ToolRecipe> tools) {
    ToolPlan {
        tools = List.copyOf(tools);
    }

    static ToolPlan kit(SimpleContainer bag, Material material) {
        var missing = Arrays.stream(ToolRecipe.values())
                .filter(tool -> !bag.hasAnyMatching(stack -> stack.is(material.item(tool))))
                .toList();
        return new ToolPlan(material, missing);
    }

    // Os cabos e as peças de madeira dependem do rendimento das receitas do mundo.
    // Para os demais materiais, cada posição M da grade custa uma unidade.
    int missingMaterial(SimpleContainer bag) {
        if (material == Material.WOOD) return 0;
        int units = tools.stream().mapToInt(tool -> tool.count('M')).sum();
        for (ItemStack stack : bag.getItems()) {
            if (BackpackCrafting.plain(stack) && material.ingredient.test(stack)) units -= stack.getCount();
        }
        return Math.max(0, units);
    }
}
