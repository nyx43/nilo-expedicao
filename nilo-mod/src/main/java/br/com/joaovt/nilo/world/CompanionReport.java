package br.com.joaovt.nilo.world;

import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;

/** Consultas sob demanda. Nunca força a sincronização, não abre um menu e não escolhe tarefas. */
final class CompanionReport {
    private CompanionReport() {}

    static MutableComponent summary(NiloEntity n) {
        var line = Component.literal("Nilo • ").withStyle(ChatFormatting.GOLD);
        var state = n.hasPausedAutonomous() ? Component.literal("Pausa por fome")
                : Component.translatable("nilo." + n.activity());
        var sample = n.engineObservation();
        if (sample != null) {
            String action = sample.suspended() ? "Motor suspenso"
                    : sample.action().isBlank() || sample.action().equals("-") ? "Preparando"
                    : MissionTrace.truncate(sample.action(), 32);
            state = Component.literal(action);
        }
        line.append(state.withStyle(ChatFormatting.WHITE));
        var wood = n.woodOrder();
        if (wood != null) line.append(" • " + wood.gathered() + "/" + wood.requested() + " troncos");
        else if (n.goal() > 0) line.append(" • " + n.gathered() + "/" + n.goal());
        return line.append(Component.literal(" • Vida " + (int)Math.ceil(n.getHealth())
                + " • Fome " + n.getHungerManager().getFoodLevel()).withStyle(ChatFormatting.GREEN));
    }

    static int details(ServerPlayer player, NiloEntity n) {
        player.sendSystemMessage(summary(n));
        player.sendSystemMessage(Component.literal("Entidade " + n.getId() + " • " + n.blockPosition().toShortString()
                + " • " + Math.round(n.distanceTo(player)) + " m • Proteção " + n.getArmorValue()));
        player.sendSystemMessage(Component.literal("Defesa " + on(n.defend) + " • Luzes " + on(n.engineLights)
                + " • Minério " + on(n.engineOre) + " • Economia " + on(n.enginePickaxeEconomy)));
        if (n.orders.note != WorkNote.IDLE) {
            player.sendSystemMessage(Component.literal("Aviso • ").append(Component.translatable(n.orders.note.key())));
        }
        var sample = n.engineObservation();
        if (sample != null && sample.tick() >= 0) {
            player.sendSystemMessage(Component.literal("Amostra t=" + sample.tick() + " • Ameaça " + sample.threat()
                    + " • Decisão do kit " + sample.decision()));
        }
        String status = n.engineStatus();
        if (status != null) player.sendSystemMessage(Component.literal(status));
        String last = n.trace.lastObservation(n.level().getGameTime());
        if (last != null) player.sendSystemMessage(Component.literal(last).withStyle(ChatFormatting.GRAY));
        return 1;
    }

    private static String on(boolean value) { return value ? "sim" : "não"; }

    private static Component item(ItemStack stack) {
        if (stack.isEmpty()) return Component.literal("—");
        return Component.translatable(stack.getDescriptionId()).append(" ×" + stack.getCount())
                .append(stack.isDamageableItem() ? " (" + (stack.getMaxDamage() - stack.getDamageValue())
                        + "/" + stack.getMaxDamage() + ")" : "");
    }

    static int bag(ServerPlayer player, NiloEntity n, int page) {
        var bag = n.backpack();
        int index = (page - 1) * 9;
        player.sendSystemMessage(Component.literal("Mochila • espaços " + (index + 1) + "–" + (index + 9))
                .withStyle(ChatFormatting.GOLD));
        boolean empty = true;
        for (int i = index; i < index + 9; i++) {
            var stack = bag.getItem(i);
            if (stack.isEmpty()) continue;
            empty = false;
            player.sendSystemMessage(Component.literal((i + 1) + "  ").append(item(stack)));
        }
        if (empty) player.sendSystemMessage(Component.literal("Página vazia."));
        var pages = Component.empty();
        for (int p = 1; p <= NiloEntity.BACKPACK_SIZE / 9; p++) {
            pages.append(new ChatMenu.Link("" + p, "mochila " + p, true).component()).append(" ");
        }
        player.sendSystemMessage(pages.append(new ChatMenu.Link("Painel", "painel", true).component()));
        return 1;
    }

    static int equipment(ServerPlayer player, NiloEntity n) {
        player.sendSystemMessage(Component.literal("Equipamento • proteção " + n.getArmorValue())
                .withStyle(ChatFormatting.GOLD));
        var names = List.of("Cabeça", "Peito", "Pernas", "Pés", "Mão secundária");
        int i = 0;
        for (var slot : List.of(EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS,
                EquipmentSlot.FEET, EquipmentSlot.OFFHAND)) {
            player.sendSystemMessage(Component.literal(names.get(i++) + " • ").append(item(n.getItemBySlot(slot))));
        }
        return 1;
    }

    static int queue(ServerPlayer player, NiloEntity n) {
        var list = n.orders.queue.entries();
        player.sendSystemMessage(Component.literal("Próximos pedidos de madeira • " + list.size())
                .withStyle(ChatFormatting.GOLD));
        for (int i = 0; i < list.size(); i++) {
            var e = list.get(i);
            var prefix = "fila " + (i + 1) + " ";
            player.sendSystemMessage(Component.literal((i + 1) + " • " + e.value() + " troncos  ")
                    .append(new ChatMenu.Link(e.paused() ? "Retomar" : "Pausar", prefix + "pausar", false).component())
                    .append(" ").append(new ChatMenu.Link("Editar", prefix + "editar " + e.value(), false).component()));
        }
        return 1;
    }
}
