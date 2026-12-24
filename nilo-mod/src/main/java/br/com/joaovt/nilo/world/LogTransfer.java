package br.com.joaovt.nilo.world;

import net.minecraft.world.Container;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.item.ItemStack;

/** Uma transferência local em pilhas comuns. O jogador nunca recebe itens em slots de armadura. */
final class LogTransfer {
    private LogTransfer() {}

    static boolean hasLogs(Container target) {
        if (target == null) return false;
        for (int i = 0; i < target.getContainerSize(); i++) if (OrderBook.ordinaryLog(target.getItem(i))) return true;
        return false;
    }

    static int move(SimpleContainer bag, Container destination, int limit) {
        int moved = 0;
        int size = Math.min(36, destination.getContainerSize());
        for (int i = 0; i < bag.getContainerSize() && moved < limit; i++) {
            ItemStack log = bag.getItem(i);
            if (!OrderBook.ordinaryLog(log)) continue;
            for (int pass = 0; pass < 2 && !log.isEmpty() && moved < limit; pass++) {
                for (int j = 0; j < size && !log.isEmpty() && moved < limit; j++) {
                    var stack = destination.getItem(j);
                    if (stack.isEmpty() != (pass == 1) || !destination.canPlaceItem(j, log)
                            || !stack.isEmpty() && !ItemStack.isSameItemSameComponents(log, stack)) continue;
                    int capacity = Math.min(log.getMaxStackSize(), destination.getMaxStackSize()) - stack.getCount();
                    int amount = Math.min(limit - moved, Math.min(log.getCount(), capacity));
                    if (amount <= 0) continue;
                    var combined = log.copyWithCount(stack.getCount() + amount);
                    bag.removeItem(i, amount);
                    destination.setItem(j, combined);
                    moved += amount;
                    log = bag.getItem(i);
                }
            }
        }
        if (moved > 0) destination.setChanged();
        return moved;
    }
}
