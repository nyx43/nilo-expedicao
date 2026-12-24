package br.com.joaovt.nilo.world;

import br.com.joaovt.nilo.core.OrderQueue;
import br.com.joaovt.nilo.core.WoodOrder;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/** A mochila é creditada uma vez no início. Descarregar nunca soma os itens pela segunda vez. */
final class OrderBook {
    final OrderQueue<Integer> queue = new OrderQueue<>();
    enum Destination { BASE, PLAYER, BAG }
    Destination destination = Destination.BASE;
    WoodOrder active;
    int stored;
    boolean unloading, continueAfterDrop;
    net.minecraft.core.BlockPos origin;

    int deliveryTarget() {
        if (active == null) return 0;
        return destination == Destination.PLAYER ? Math.min(active.gathered(), active.requested()) : active.gathered();
    }

    boolean resumeOnLogin;
    WorkNote note = WorkNote.IDLE;
    int previous;
    int previousGoal;

    static boolean ordinaryLog(ItemStack stack) {
        return !stack.isEmpty() && stack.getComponentsPatch().isEmpty()
                && (stack.is(Items.OAK_LOG) || stack.is(Items.BIRCH_LOG) || stack.is(Items.SPRUCE_LOG)
                || stack.is(Items.ACACIA_LOG) || stack.is(Items.DARK_OAK_LOG) || stack.is(Items.JUNGLE_LOG)
                || stack.is(Items.CHERRY_LOG) || stack.is(Items.MANGROVE_LOG));
    }

    static int stock(SimpleContainer bag) {
        int logs = 0;
        for (int i = 0; i < bag.getContainerSize(); ++i) {
            var stack = bag.getItem(i);
            if (ordinaryLog(stack)) logs += stack.getCount();
        }
        return logs;
    }

    void finish(WorkNote reason) {
        previous = active == null ? 0 : active.gathered();
        previousGoal = active == null ? 0 : active.requested();
        active = null;
        stored = 0;
        unloading = continueAfterDrop = false;
        origin = null;
        resumeOnLogin = false;
        note = reason;
    }

    void save(CompoundTag tag, boolean solo) {
        tag.putString("NiloDestination", destination.name());
        if (active != null && (active.remaining() > 0 || unloading)) {
            if (origin != null) tag.putLong("NiloOrigin", origin.asLong());
            tag.putInt("NiloStored", stored);
            tag.putBoolean("NiloUnloading", unloading);
            tag.putBoolean("NiloContinueAfterDrop", continueAfterDrop);
            tag.putInt("NiloWoodRequested", active.requested());
            tag.putInt("NiloWoodGathered", active.gathered());
            tag.putBoolean("NiloResumeWood", solo || resumeOnLogin);
        }
        tag.putString("NiloNote", note.name());
        tag.putInt("NiloLastCount", previous);
        tag.putInt("NiloLastGoal", previousGoal);
        tag.putIntArray("NiloQueue", queue.entries().stream()
                .mapToInt(entry -> entry.paused() ? -entry.value() : entry.value()).toArray());
    }

    void load(CompoundTag tag) {
        int requested = tag.getInt("NiloWoodRequested");
        int gathered = tag.getInt("NiloWoodGathered");
        destination = switch (tag.getString("NiloDestination")) {
            case "PLAYER" -> Destination.PLAYER;
            case "BAG" -> Destination.BAG;
            default -> Destination.BASE;
        };
        boolean pending = tag.getBoolean("NiloUnloading");
        active = requested > 0 && requested <= WoodOrder.MAX_LOGS && gathered >= 0
                && (gathered < requested || pending && gathered < requested + WoodOrder.MAX_TREE_LOGS)
                ? new WoodOrder(requested, gathered) : null;
        stored = active == null ? 0 : Math.clamp(tag.getInt("NiloStored"), 0, deliveryTarget());
        unloading = active != null && pending;
        continueAfterDrop = unloading && tag.getBoolean("NiloContinueAfterDrop");
        origin = active != null && tag.contains("NiloOrigin") ? net.minecraft.core.BlockPos.of(tag.getLong("NiloOrigin")) : null;
        resumeOnLogin = active != null && tag.getBoolean("NiloResumeWood");
        note = WorkNote.read(tag.getString("NiloNote"));
        previous = Math.clamp(tag.getInt("NiloLastCount"), 0, WoodOrder.MAX_LOGS + WoodOrder.MAX_TREE_LOGS);
        previousGoal = Math.clamp(tag.getInt("NiloLastGoal"), 0, WoodOrder.MAX_LOGS);
        queue.clear();
        for (int encoded : tag.getIntArray("NiloQueue")) {
            if (encoded != 0 && encoded >= -WoodOrder.MAX_LOGS && encoded <= WoodOrder.MAX_LOGS
                    && !queue.add(Math.abs(encoded), encoded < 0)) break;
        }
    }
}
