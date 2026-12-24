package br.com.joaovt.nilo.world;

import br.com.joaovt.nilo.core.CompanionBrain.Order;
import br.com.joaovt.nilo.core.WoodOrder;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.player.Player;

/** Não deixar a entidade misturar decisões de estoque, fila e viagens com o ciclo de vida do Minecraft. */
final class WoodOrders {
    private final NiloEntity nilo;
    private final SimpleContainer backpack;
    private final OrderBook orders;

    WoodOrders(NiloEntity nilo, SimpleContainer backpack) {
        this.nilo = nilo;
        this.backpack = backpack;
        orders = nilo.orders;
    }

    ActionResult collect(Player player, boolean kit, int goal) {
        if (!nilo.canControl(player)) return ActionResult.DENIED;
        if (nilo.collecting()) return ActionResult.BUSY;
        if (orders.active != null) return ActionResult.PENDING;
        if (goal <= 0 || goal > WoodOrder.MAX_LOGS) return ActionResult.INVALID_AMOUNT;
        if (kit) return startTrip(player, true, goal);
        var request = new WoodOrder(goal, Math.min(goal, OrderBook.stock(backpack)));
        if (request.remaining() == 0) {
            orders.active = request;
            if (player instanceof ServerPlayer owner && DeliveryTask.requested(owner, nilo)) {
                startDelivery(owner, false);
                return ActionResult.STARTED;
            }
            orders.finish(WorkNote.STOCK);
            player.sendSystemMessage(Component.translatable("nilo.stock", goal));
            return ActionResult.STOCK;
        }
        ActionResult result = startTrip(player, false, request.nextGoal());
        if (result == ActionResult.STARTED) {
            orders.active = request;
            orders.origin = nilo.blockPosition().immutable();
        }
        return result;
    }

    ActionResult requestWood(ServerPlayer owner, int quantity) {
        if (!nilo.canControl(owner)) return ActionResult.DENIED;
        if (quantity < 1 || quantity > WoodOrder.MAX_LOGS) return ActionResult.INVALID_AMOUNT;
        if (!nilo.collecting() && orders.active == null) return collect(owner, false, quantity);
        if (!orders.queue.add(quantity)) return ActionResult.QUEUE_FULL;
        owner.sendSystemMessage(Component.translatable("nilo.queued", quantity, orders.queue.size()));
        return ActionResult.QUEUED;
    }

    ActionResult resumeWood(ServerPlayer owner) {
        if (!nilo.canControl(owner)) return ActionResult.DENIED;
        if (nilo.collecting()) return ActionResult.BUSY;
        if (orders.active == null) return nextQueued(owner);
        if (orders.unloading) {
            startDelivery(owner, orders.continueAfterDrop);
            return ActionResult.STARTED;
        }
        return startTrip(owner, false, orders.active.nextGoal());
    }

    ActionResult nextQueued(ServerPlayer owner) {
        if (nilo.collecting() || orders.active != null) return ActionResult.BUSY;
        var entries = orders.queue;
        for (int i = 0; i < entries.size(); i++) {
            if (entries.get(i).paused()) continue;
            var result = collect(owner, false, entries.get(i).value());
            if (result == ActionResult.STARTED || result == ActionResult.STOCK) orders.queue.remove(i);
            else orders.queue.toggle(i);
            return result;
        }
        return ActionResult.NO_ORDER;
    }

    void recordCut(WoodOrder expected, int count) {
        if (expected == null || orders.active != expected) return;
        orders.active = expected.afterCut(count);
        if (!nilo.collecting() && orders.active.remaining() == 0) orders.finish(WorkNote.COMPLETE);
    }

    private void startDelivery(ServerPlayer player, boolean nextTrip) {
        orders.unloading = true;
        orders.continueAfterDrop = nextTrip;
        orders.note = WorkNote.IDLE;
        nilo.work(new DeliveryTask.Wood(player, nilo, backpack));
    }

    void haltDelivery(ServerPlayer player, WorkNote reason) {
        nilo.order(Order.STAY);
        orders.note = reason;
        player.sendSystemMessage(Component.translatable(reason.key()));
    }

    void afterDelivery(ServerPlayer player) {
        boolean next = orders.continueAfterDrop;
        nilo.returnToOwner();
        orders.unloading = orders.continueAfterDrop = false;
        if (orders.active.remaining() == 0) {
            player.sendSystemMessage(Component.translatable("nilo.delivered", orders.stored));
            orders.finish(WorkNote.DELIVERED);
        } else if (next) {
            var result = resumeWood(player);
            if (result != ActionResult.STARTED) player.sendSystemMessage(Component.translatable(result.key));
        } else {
            orders.note = WorkNote.NO_TREE;
            player.sendSystemMessage(Component.translatable("nilo.partial_deposit", orders.stored, orders.active.remaining()));
        }
    }

    boolean reportDelivery(ServerPlayer player, String key) {
        orders.note = WorkNote.fromResult(key);
        if (orders.active == null) return false;
        boolean finishedTrip = key.equals("nilo.collected");
        if (DeliveryTask.requested(player, nilo) && orders.deliveryTarget() > orders.stored
                && (finishedTrip || key.equals("nilo.partial") || key.equals("nilo.full"))) {
            startDelivery(player, finishedTrip || key.equals("nilo.full"));
            return true;
        }
        if (orders.active.remaining() != 0) {
            if (finishedTrip && nilo.settings.radius() > 16) {
                var result = resumeWood(player);
                if (result == ActionResult.STARTED) return true;
                player.sendSystemMessage(Component.translatable(result.key));
            }
            return false;
        }
        orders.finish(WorkNote.COMPLETE);
        player.sendSystemMessage(Component.translatable("nilo.order_done", orders.previous, orders.previousGoal));
        return true;
    }

    private ActionResult startTrip(Player player, boolean kit, int goal) {
        if (nilo.collecting()) return ActionResult.BUSY;
        if (!(player instanceof ServerPlayer owner) || !nilo.canControl(owner)
                || nilo.isPassenger() || nilo.isLeashed() || !TreeFelling.allowed(owner.serverLevel(), owner)) {
            return ActionResult.DENIED;
        }
        if (!WoodcutTask.withinRange(nilo, owner)) return ActionResult.TOO_FAR;
        orders.note = WorkNote.IDLE;
        nilo.work(new WoodcutTask(owner, nilo, backpack, kit, goal, nilo.breakHooks));
        if (kit) player.sendSystemMessage(Component.translatable("nilo.kit_start"));
        else if (orders.active == null) player.sendSystemMessage(Component.translatable("nilo.start", goal));
        return ActionResult.STARTED;
    }

}
