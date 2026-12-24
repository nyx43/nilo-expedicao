package br.com.joaovt.nilo.client;

import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.fabric.api.client.screen.v1.Screens;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.network.chat.Component;

/** Atalho no inventário de sobrevivência, apenas para servidores que oferecem o painel. */
final class NiloShortcut {
    private static final int BUTTON_WIDTH = 44;
    private static final int BUTTON_HEIGHT = 18;
    private static final int MARGIN = 4;
    private static boolean registered;

    private NiloShortcut() {}

    static void register() {
        if (registered) {
            return;
        }
        registered = true;
        ScreenEvents.AFTER_INIT.register((client, screen, scaledWidth, scaledHeight) -> {
            if (!(screen instanceof InventoryScreen) || !canOpenPanel(client)) {
                return;
            }
            var buttons = Screens.getButtons(screen);
            var label = Component.literal("Nilo");
            if (buttons.stream().anyMatch(widget -> label.equals(widget.getMessage()))) {
                return;
            }
            buttons.add(Button.builder(label, button -> {
                if (client.screen != screen || !canOpenPanel(client)) {
                    return;
                }
                var connection = client.player.connection;
                client.setScreen(null);
                connection.sendCommand("nilo painel");
            })
                .bounds(MARGIN, MARGIN, BUTTON_WIDTH, BUTTON_HEIGHT)
                .tooltip(Tooltip.create(Component.translatable("nilo.shortcut")))
                .build());
        });
    }

    private static boolean canOpenPanel(Minecraft client) {
        var player = client.player;
        if (player == null || player.isSpectator() || player.connection == null) {
            return false;
        }
        var nilo = player.connection.getCommands().getRoot().getChild("nilo");
        return nilo != null && nilo.getChild("painel") != null;
    }
}
