package br.com.joaovt.nilo.world;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.entity.AbstractFurnaceBlockEntity;

/** Fornalha transportada na mochila. A receita e o combustível são os registrados no servidor. */
final class Smelting {
    enum Result { WORKING, DONE, RAW, FURNACE, FUEL, FULL, INVALID }
    private int progress;
    private FurnaceRecipe current;

    static int count(SimpleContainer bag, Item item) {
        int n = 0;
        for (var stack : bag.getItems()) if (stack.is(item) && BackpackCrafting.plain(stack)) n += stack.getCount();
        return n;
    }

    private static int slot(SimpleContainer bag, Item item) {
        for (int i = 0; i < bag.getContainerSize(); i++) {
            var stack = bag.getItem(i);
            if (stack.is(item) && BackpackCrafting.plain(stack)) return i;
        }
        return -1;
    }

    int progress() { return progress; }
    int duration() { return current == null ? 0 : current.ticks(); }

    Result tick(ServerLevel level, NiloEntity nilo, SimpleContainer bag) {
        if (count(bag, Items.FURNACE) == 0) return Result.FURNACE;
        int raw = slot(bag, Items.RAW_IRON);
        if (raw < 0) return Result.RAW;
        if (current == null) current = FurnaceRecipe.iron(level);
        if (current == null) return Result.INVALID;
        if (nilo.heat == 0) {
            int slot = slot(bag, Items.COAL);
            if (slot < 0) slot = slot(bag, Items.CHARCOAL);
            if (slot < 0) return Result.FUEL;
            int ticks = AbstractFurnaceBlockEntity.getFuel().getOrDefault(bag.getItem(slot).getItem(), 0);
            if (ticks <= 0) return Result.INVALID;
            bag.removeItem(slot, 1);
            nilo.heat = ticks;
        }
        nilo.heat--;
        if (++progress < current.ticks()) return Result.WORKING;
        var updated = FurnaceRecipe.iron(level);
        if (updated == null || updated.ticks() != current.ticks() || !ItemStack.matches(updated.result(), current.result()))
            return Result.INVALID;
        var staging = new SimpleContainer(bag.getContainerSize());
        for (int i = 0; i < bag.getContainerSize(); i++) staging.setItem(i, bag.getItem(i).copy());
        staging.removeItem(raw, 1);
        if (!staging.addItem(current.result().copy()).isEmpty()) return Result.FULL;
        for (int i = 0; i < bag.getContainerSize(); i++) bag.setItem(i, staging.getItem(i));
        return Result.DONE;
    }
}
