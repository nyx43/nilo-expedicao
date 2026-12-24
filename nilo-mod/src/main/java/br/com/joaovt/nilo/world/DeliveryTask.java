package br.com.joaovt.nilo.world;

import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.SimpleContainer;

/** O destino só recebe a carga quando o Nilo chega e a autorização ainda vale. */
abstract class DeliveryTask implements CompanionTask {
    final ServerPlayer requester;
    final NiloEntity nilo;
    final SimpleContainer bag;
    private final List<BlockPos> destinations;
    private final Travel travel = new Travel();
    private int index, age;
    private boolean sawFull;

    DeliveryTask(ServerPlayer requester, NiloEntity nilo, SimpleContainer bag) {
        this.requester = requester;
        this.nilo = nilo;
        this.bag = bag;
        destinations = nilo.home.destinations(requester);
    }

    static boolean requested(ServerPlayer player, NiloEntity nilo) {
        return nilo.orders.destination == OrderBook.Destination.PLAYER
                || nilo.orders.destination == OrderBook.Destination.BASE
                && nilo.settings.autoDeposit() && nilo.home.active(player.serverLevel());
    }

    abstract boolean hasLoad();
    abstract boolean unload(Container storage);
    abstract void finish(WorkNote note);

    public String activity() { return "storing"; }
    public void stop() { travel.reset(nilo); }

    public void tick(ServerPlayer player) {
        if (player != requester || !nilo.canControl(player) || nilo.isPassenger() || nilo.isLeashed()) {
            nilo.order(br.com.joaovt.nilo.core.CompanionBrain.Order.STAY);
            return;
        }
        if (++age > 24000) {
            finish(WorkNote.TIMEOUT);
            return;
        }
        if (gathered() >= goal()) {
            finish(WorkNote.DELIVERED);
            return;
        }
        if (!hasLoad()) {
            finish(WorkNote.MISSING_LOAD);
            return;
        }
        boolean personal = nilo.orders.destination == OrderBook.Destination.PLAYER;
        if (!personal && (index >= destinations.size() || !nilo.settings.autoDeposit())) {
            finish(sawFull ? WorkNote.DEPOT_FULL : WorkNote.DEPOT_MISSING);
            return;
        }
        BlockPos target = personal ? player.blockPosition() : destinations.get(index);
        switch (travel.toward(player.serverLevel(), nilo, target, 2.8)) {
            case WALKING -> { return; }
            case BLOCKED -> {
                if (personal) finish(WorkNote.NO_PATH);
                else index++;
                return;
            }
            case ARRIVED -> {}
        }
        var storage = personal ? player.getInventory() : nilo.home.verified(player, target);
        if (storage != null) {
            boolean done = unload(storage);
            if (!nilo.workingOn(this)) return;
            if (done) {
                finish(WorkNote.DELIVERED);
                return;
            }
            sawFull = true;
        }
        if (personal) finish(WorkNote.PLAYER_FULL);
        else index++;
    }

    static final class Wood extends DeliveryTask {
        Wood(ServerPlayer owner, NiloEntity nilo, SimpleContainer bag) {
            super(owner, nilo, bag);
        }

        public int gathered() { return nilo.orders.stored; }
        public int goal() { return nilo.orders.deliveryTarget(); }
        boolean hasLoad() { return OrderBook.stock(bag) > 0; }

        boolean unload(Container storage) {
            int due = goal() - gathered();
            int moved = LogTransfer.move(bag, storage, due);
            if (nilo.workingOn(this)) nilo.orders.stored += moved;
            return moved == due;
        }

        void finish(WorkNote note) {
            if (note == WorkNote.DELIVERED) nilo.wood.afterDelivery(requester);
            else nilo.wood.haltDelivery(requester, note);
        }
    }
}
