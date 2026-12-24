package br.com.joaovt.nilo.world;

import com.player2.playerengine.TaskCatalogue;
import com.player2.playerengine.tasks.base.Task;
import com.player2.playerengine.tasks.construction.PlaceBlockNearbyTask;
import com.player2.playerengine.tasks.movement.GetWithinRangeOfBlockTask;
import com.player2.playerengine.util.ItemTarget;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.tags.EnchantmentTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.EnchantingTableBlock;

final class EnchantDiamondKit extends Task {
    static final List<Item> PIECES = List.of(
            Items.DIAMOND_PICKAXE, Items.DIAMOND_SWORD, Items.DIAMOND_AXE, Items.DIAMOND_SHOVEL,
            Items.DIAMOND_HOE, Items.DIAMOND_HELMET, Items.DIAMOND_CHESTPLATE, Items.DIAMOND_LEGGINGS, Items.DIAMOND_BOOTS);
    static final int TABLE_DIAMONDS = 2;

    private final NiloEntity nilo;
    private final RandomSource offers = RandomSource.create();
    private long seed;
    private BlockPos table;
    private Task collectExperience;
    private Task collectLapis;
    private int targetXpLevel = 3;
    private int targetLapis = 1;
    private int nextEnchant;

    EnchantDiamondKit(NiloEntity nilo) {
        this.nilo = nilo;
        seed = nilo.getRandom().nextLong();
    }

    static int diamondCost(Item item) {
        if (item == Items.DIAMOND_PICKAXE || item == Items.DIAMOND_AXE) return 3;
        if (item == Items.DIAMOND_SWORD || item == Items.DIAMOND_HOE) return 2;
        if (item == Items.DIAMOND_SHOVEL) return 1;
        if (item == Items.DIAMOND_HELMET) return 5;
        if (item == Items.DIAMOND_CHESTPLATE) return 8;
        if (item == Items.DIAMOND_LEGGINGS) return 7;
        if (item == Items.DIAMOND_BOOTS) return 4;
        return 0;
    }

    static int remainingDiamondsNeeded(NiloEntity nilo, boolean hasTable) {
        int total = hasTable ? 0 : TABLE_DIAMONDS;
        for (Item item : PIECES) {
            if (find(nilo, item, false) == null) {
                total += diamondCost(item);
            }
        }
        return total;
    }

    static long completed(NiloEntity nilo) {
        return PIECES.stream().filter(item -> find(nilo, item, true) != null).count();
    }

    private static ItemStack find(NiloEntity nilo, Item item, boolean enchanted) {
        var inventory = nilo.getLivingInventory();
        for (var list : List.of(inventory.main, inventory.armor, inventory.offHand)) {
            for (ItemStack stack : list) {
                if (stack.is(item) && (!enchanted || stack.isEnchanted())) return stack;
            }
        }
        if (enchanted || !nilo.collecting()) {
            var bag = nilo.backpack();
            for (int slot = 0; slot < bag.getContainerSize(); slot++) {
                var stack = bag.getItem(slot);
                if (stack.is(item) && (!enchanted || stack.isEnchanted())) return stack;
            }
        }
        return null;
    }

    @Override protected void onStart() {}

    @Override protected Task onTick() {
        var world = controller.getWorld();
        var storage = controller.getItemStorage();
        if (table != null && (!world.isLoaded(table) || !world.getBlockState(table).is(Blocks.ENCHANTING_TABLE))) table = null;
        if (table == null) {
            for (BlockPos pos : BlockPos.withinManhattan(nilo.blockPosition(), 4, 2, 4)) {
                if (world.isLoaded(pos) && world.getBlockState(pos).is(Blocks.ENCHANTING_TABLE)) {
                    table = pos.immutable();
                    break;
                }
            }
            if (table == null) table = controller.getBlockScanner().getNearestBlock(Blocks.ENCHANTING_TABLE).orElse(null);
        }

        boolean hasTable = table != null || storage.getItemCount(Items.ENCHANTING_TABLE) > 0;
        var missing = PIECES.stream().filter(item -> find(nilo, item, false) == null)
                .map(item -> new ItemTarget(item, 1)).toArray(ItemTarget[]::new);
        if (missing.length > 0 || !hasTable) {
            int totalDiamonds = remainingDiamondsNeeded(nilo, hasTable);
            if (storage.getItemCount(Items.DIAMOND) < totalDiamonds) {
                return TaskCatalogue.getItemTask(Items.DIAMOND, totalDiamonds);
            }
        }
        if (table == null) {
            if (storage.getItemCount(Items.ENCHANTING_TABLE) == 0) {
                if (find(nilo, Items.DIAMOND_PICKAXE, false) == null) {
                    return TaskCatalogue.getItemTask(Items.DIAMOND_PICKAXE, 1);
                }
                return TaskCatalogue.getItemTask(Items.ENCHANTING_TABLE, 1);
            }
            return PlaceBlockNearbyTask.workstation(controller, Blocks.ENCHANTING_TABLE);
        }
        if (missing.length > 0) return TaskCatalogue.getSquashedItemTask(missing);

        int lapis = storage.getItemCountInventoryOnly(Items.LAPIS_LAZULI);
        int level = nilo.experienceLevel();
        if (collectExperience != null && (level >= targetXpLevel
                || (collectExperience.controller != null && (collectExperience.isFinished() || collectExperience.stopped())))) {
            collectExperience = null;
        }
        if (collectLapis != null && (lapis >= targetLapis
                || (collectLapis.controller != null && (collectLapis.isFinished() || collectLapis.stopped())))) {
            collectLapis = null;
        }

        // Conclua a busca de XP e lápis antes de retornar ao raio da mesa.
        if (collectExperience != null) return collectExperience;
        if (collectLapis != null) return collectLapis;
        if (level < targetXpLevel) {
            collectExperience = TaskCatalogue.getItemTask(Items.COAL, storage.getItemCount(Items.COAL) + 8);
            return collectExperience;
        }
        if (lapis < targetLapis) {
            collectLapis = TaskCatalogue.getItemTask(Items.LAPIS_LAZULI, targetLapis);
            return collectLapis;
        }
        if (table.distSqr(nilo.blockPosition()) > 9) return new GetWithinRangeOfBlockTask(table, 3);
        if (nilo.tickCount < nextEnchant) return null;

        var item = PIECES.stream().filter(piece -> find(nilo, piece, true) == null)
                .findFirst().orElse(null);
        if (item == null) return null;
        var stack = find(nilo, item, false);
        if (stack == null) return null;
        int power = (int) EnchantingTableBlock.BOOKSHELF_OFFSETS.stream()
                .filter(offset -> EnchantingTableBlock.isValidBookShelf(world, table, offset)).count();
        var registry = world.registryAccess().registryOrThrow(Registries.ENCHANTMENT);
        var allowed = registry.getTag(EnchantmentTags.IN_ENCHANTING_TABLE);
        offers.setSeed(seed);
        int lowestCost = Integer.MAX_VALUE;
        int neededLapisForLowest = 3;
        for (int slot = 0; slot < 3; slot++) {
            int cost = EnchantmentHelper.getEnchantmentCost(offers, slot, power, stack);
            if (cost < slot + 1) continue;
            var roll = RandomSource.create(seed + slot);
            var result = EnchantmentHelper.selectEnchantment(roll, stack, cost,
                    allowed.stream().flatMap(set -> set.stream()));
            if (result.isEmpty()) continue;
            if (cost < lowestCost) {
                lowestCost = cost;
                neededLapisForLowest = slot + 1;
            }
            if (cost > level || slot + 1 > lapis) continue;
            if (!nilo.spendExperienceLevels(slot + 1)) return null;
            var inventory = nilo.getLivingInventory();
            inventory.remove(s -> s.is(Items.LAPIS_LAZULI), slot + 1, inventory);
            result.forEach(enchant -> stack.enchant(enchant.enchantment, enchant.level));
            inventory.setChanged();
            seed = nilo.getRandom().nextLong();
            collectExperience = null;
            collectLapis = null;
            targetXpLevel = 3;
            targetLapis = 1;
            nextEnchant = nilo.tickCount + 20;
            nilo.swing(net.minecraft.world.InteractionHand.MAIN_HAND);
            return null;
        }
        // Com estantes, a oferta utilizável mais barata pode exigir mais lápis ou nível de XP.
        int nextXpGoal = lowestCost == Integer.MAX_VALUE ? Math.max(level + 1, 3) : Math.max(level + 1, lowestCost);
        if (level < nextXpGoal) {
            targetXpLevel = Math.max(targetXpLevel, nextXpGoal);
        }
        if (lapis < neededLapisForLowest) {
            targetLapis = Math.max(targetLapis, neededLapisForLowest);
            collectLapis = TaskCatalogue.getItemTask(Items.LAPIS_LAZULI, targetLapis);
            return collectLapis;
        }
        targetXpLevel = Math.max(targetXpLevel, nextXpGoal);
        collectExperience = TaskCatalogue.getItemTask(Items.COAL, storage.getItemCount(Items.COAL) + 8);
        return collectExperience;
    }

    @Override protected void onStop(Task interruptTask) {}
    @Override public boolean isFinished() { return completed(nilo) == PIECES.size(); }
    @Override protected boolean isEqual(Task other) { return this == other; }
    @Override protected String toDebugString() { return "Diamond kit: " + completed(nilo) + "/9 enchanted, XP " + nilo.experienceLevel(); }
}
