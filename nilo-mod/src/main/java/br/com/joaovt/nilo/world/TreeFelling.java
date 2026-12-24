package br.com.joaovt.nilo.world;

import java.util.ArrayList;
import java.util.List;
import java.util.function.BooleanSupplier;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.block.Block;

/** A animação leva o tempo da árvore inteira. Só no último golpe se volta a
 * verificar o mundo e a capacidade da mochila, antes de quebrar o primeiro bloco. */
final class TreeFelling {
    enum Result { SUCCESS, CHANGED, FULL, DENIED, NO_DROPS }

    private final ForestTree tree;
    private final int axeSlot;
    private final ItemStack original;
    private final int ticks;
    private int received;

    TreeFelling(ServerLevel level, ForestTree tree, SimpleContainer bag) {
        this.tree = tree;
        int slot = -1;
        float speed = 1;
        for (int i = 0; i < bag.getContainerSize(); i++) {
            var item = bag.getItem(i);
            if (!item.is(ItemTags.AXES) || item.has(net.minecraft.core.component.DataComponents.CUSTOM_NAME)) continue;
            float candidate = item.getDestroySpeed(tree.trunk());
            if (candidate > speed) {
                slot = i;
                speed = candidate;
            }
        }
        axeSlot = slot;
        original = slot < 0 ? ItemStack.EMPTY : bag.getItem(slot).copy();
        int uses = original.isDamageableItem() ? original.getMaxDamage() - original.getDamageValue() : tree.size();
        int withAxe = Math.clamp(uses, 0, tree.size());
        float handTicks = 30f * tree.trunk().getDestroySpeed(level, tree.base());
        ticks = Math.max(20, (int) Math.ceil(handTicks * (withAxe / speed + tree.size() - withAxe)));
    }

    static boolean allowed(ServerLevel level, ServerPlayer owner) {
        return owner.isAlive() && owner.level() == level && !owner.isSpectator() && owner.mayBuild()
                && level.getGameRules().getBoolean(GameRules.RULE_MOBGRIEFING)
                && level.getGameRules().getBoolean(GameRules.RULE_DOBLOCKDROPS);
    }

    int received() { return received; }
    int ticks() { return ticks; }
    ItemStack tool() { return original.copy(); }

    boolean hasTool(SimpleContainer bag) {
        return axeSlot < 0 || ItemStack.matches(original, bag.getItem(axeSlot));
    }

    Result fell(ServerLevel level, ServerPlayer owner, NiloEntity nilo, SimpleContainer bag,
                BlockBreakHooks hooks, BooleanSupplier canContinue) {
        if (!allowed(level, owner)) return Result.DENIED;
        if (!tree.equals(ForestTree.find(level, tree.base())) || !hasTool(bag)) return Result.CHANGED;
        for (int i = 0; i < tree.size(); i++) {
            if (!hooks.allowed(level, owner, tree.logs().get(i), tree.trunk())) return Result.DENIED;
            if (!canContinue.getAsBoolean()) return Result.CHANGED;
        }
        // Não confie no estado anterior às chamadas de outros mods.
        if (!tree.equals(ForestTree.find(level, tree.base())) || !hasTool(bag)) return Result.CHANGED;

        var preview = new SimpleContainer(bag.getContainerSize());
        for (int i = 0; i < bag.getContainerSize(); i++) preview.setItem(i, bag.getItem(i).copy());
        List<ItemStack> drops = new ArrayList<>();
        for (int i = 0; i < tree.size(); i++) {
            var tool = original.isDamageableItem() && i >= original.getMaxDamage() - original.getDamageValue()
                    ? ItemStack.EMPTY : original;
            var loot = Block.getDrops(tree.trunk(), level, fromTop(i), null, nilo, tool);
            // Só conte um tronco efetivamente recebido por bloco. Não invente
            // recursos quando um datapack substitui a tabela de saque.
            if (loot.size() != 1 || !loot.getFirst().is(tree.trunk().getBlock().asItem())
                    || loot.getFirst().getCount() != 1) return Result.NO_DROPS;
            ItemStack drop = loot.getFirst();
            if (!preview.addItem(drop.copy()).isEmpty()) return Result.FULL;
            drops.add(drop);
        }

        var axe = axeSlot < 0 ? ItemStack.EMPTY : bag.getItem(axeSlot);
        var expectedAxe = axe.copy();
        for (int i = 0; i < tree.size(); i++) {
            BlockPos pos = fromTop(i);
            if (!canContinue.getAsBoolean() || !allowed(level, owner)
                    || !level.mayInteract(owner, pos) || level.getBlockState(pos) != tree.trunk()
                    || !bag.canAddItem(drops.get(i))
                    || !ItemStack.matches(axe, expectedAxe)
                    || (!axe.isEmpty() && bag.getItem(axeSlot) != axe)
                    || !level.destroyBlock(pos, false, nilo)) return Result.CHANGED;
            ItemStack remainder = bag.addItem(drops.get(i));
            if (remainder.isEmpty()) received++;
            else Block.popResource(level, pos, remainder);
            if (!axe.isEmpty()) {
                axe.hurtAndBreak(1, level, null, item -> nilo.playSound(SoundEvents.ITEM_BREAK, 1, 1));
                bag.setChanged();
            }
            expectedAxe = axe.copy();
            hooks.broken(level, owner, pos, tree.trunk());
            if (!remainder.isEmpty()) return Result.FULL;
        }
        return Result.SUCCESS;
    }

    private BlockPos fromTop(int index) { return tree.logs().get(tree.size() - 1 - index); }
}
