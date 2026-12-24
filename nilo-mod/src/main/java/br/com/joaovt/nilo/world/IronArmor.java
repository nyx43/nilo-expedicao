package br.com.joaovt.nilo.world;

import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;

enum IronArmor {
    HELMET(Items.IRON_HELMET, "III" + "I I"),
    CHEST(Items.IRON_CHESTPLATE, "I I" + "III" + "III"),
    LEGS(Items.IRON_LEGGINGS, "III" + "I I" + "I I"),
    BOOTS(Items.IRON_BOOTS, "I I" + "I I");

    final Item item;
    final String pattern;
    final int width = 3;
    IronArmor(Item item, String pattern) { this.item = item; this.pattern = pattern; }
    int count(char ingredient) {
        return (int) pattern.chars().filter(c -> c == ingredient).count();
    }
}
