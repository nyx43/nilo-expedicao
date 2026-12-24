package com.player2.playerengine.util;

import net.minecraft.core.component.DataComponents;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.Enchantments;

public class EnchantmentUtils {
    public static int getEnchantmentLevel(ItemStack stack, ResourceKey<Enchantment> enchantment) {
        try {
            if (!stack.has(DataComponents.ENCHANTMENTS)) {
                return 0;
            }
            return stack.get(DataComponents.ENCHANTMENTS).entrySet().stream()
                .filter(e -> e.getKey().unwrapKey().map(enchantment::equals).orElse(false))
                .mapToInt(e -> e.getIntValue())
                .findFirst()
                .orElse(0);
        } catch (Exception e) {
            return 0;
        }
    }
}
