package br.com.joaovt.nilo.world;

import com.player2.playerengine.TaskCatalogue;
import com.player2.playerengine.automaton.api.entity.LivingEntityInventory;
import com.player2.playerengine.tasks.base.Task;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;

/** Meta independente do jogador. A rota é recalculada a partir do inventário ao carregar. */
record AutonomousGather(Item item, int amount, boolean enchantDiamondKit, NiloEntity companion) {
    AutonomousGather(Item item, int amount) { this(item, amount, false, null); }

    static AutonomousGather enchantedKit(NiloEntity nilo) {
        return new AutonomousGather(Items.AIR, 1, true, nilo);
    }
    static final int MAX_AMOUNT = 640;

    Task createTask(NiloEntity nilo) {
        if (enchantDiamondKit) return new EnchantDiamondKit(nilo);
        return TaskCatalogue.getItemTask(item, amount);
    }

    boolean reached(SimpleContainer backpack, LivingEntityInventory equipment) {
        if (enchantDiamondKit) return EnchantDiamondKit.completed(companion) == EnchantDiamondKit.PIECES.size();
        int count = backpack.countItem(item);
        for (var stack : equipment.armor) {
            if (stack.is(item)) count += stack.getCount();
        }
        for (var stack : equipment.offHand) {
            if (stack.is(item)) count += stack.getCount();
        }
        return count >= amount;
    }

    CompoundTag save(int activeTicks) {
        CompoundTag tag = new CompoundTag();
        if (enchantDiamondKit) tag.putBoolean("EnchantDiamondKit", true);
        tag.putString("Item", BuiltInRegistries.ITEM.getKey(item).toString());
        tag.putInt("Amount", amount);
        tag.putInt("ActiveTicks", activeTicks);
        return tag;
    }

    static AutonomousGather load(CompoundTag tag, NiloEntity nilo) {
        if (tag.getBoolean("EnchantDiamondKit")) return enchantedKit(nilo);
        var id = ResourceLocation.tryParse(tag.getString("Item"));
        int amount = tag.getInt("Amount");
        if (id == null || amount < 1 || amount > MAX_AMOUNT) return null;
        var item = BuiltInRegistries.ITEM.getOptional(id).orElse(Items.AIR);
        return item == Items.AIR ? null : new AutonomousGather(item, amount);
    }
}
