package br.com.joaovt.nilo.world;

import java.util.List;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.item.Item;

/** Cada receita pede uma peça de cada tipo. Só retirar depois de localizar todas as vagas. */
final class KitDelivery extends DeliveryTask {
    private final List<Item> pieces;
    private final int[] sources;

    KitDelivery(ServerPlayer owner, NiloEntity nilo, SimpleContainer bag, List<Item> pieces) {
        super(owner, nilo, bag);
        this.pieces = List.copyOf(pieces);
        sources = new int[pieces.size()];
    }

    public int gathered() { return 0; }
    public int goal() { return pieces.size(); }

    boolean hasLoad() {
        for (int i = 0; i < goal(); i++) {
            int slot = -1;
            for (int j = 0; j < bag.getContainerSize(); j++) {
                var stack = bag.getItem(j);
                if (!stack.is(pieces.get(i))) continue;
                slot = j;
                if (BackpackCrafting.plain(stack)) break;
            }
            if (slot < 0) return false;
            sources[i] = slot;
        }
        return true;
    }

    boolean unload(Container storage) {
        // Usar somente as 36 vagas comuns do jogador, sem equipar nem tocar na mão secundária.
        int size = Math.min(36, storage.getContainerSize());
        int[] slots = new int[goal()];
        int found = 0;
        for (int i = 0; i < size && found < goal(); i++) {
            if (storage.getItem(i).isEmpty() && storage.canPlaceItem(i, bag.getItem(sources[found]))) {
                slots[found++] = i;
            }
        }
        if (found < goal()) return false;
        for (int i = 0; i < goal(); i++) {
            storage.setItem(slots[i], bag.removeItem(sources[i], 1));
        }
        storage.setChanged();
        return true;
    }

    void finish(WorkNote note) {
        nilo.returnToOwner();
        nilo.orders.note = note;
        requester.sendSystemMessage(Component.translatable(note.key()));
    }
}
