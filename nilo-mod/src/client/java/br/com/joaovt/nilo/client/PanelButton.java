package br.com.joaovt.nilo.client;

import br.com.joaovt.nilo.world.NiloSkin;
import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;

/** Botão com moldura de um pixel e as mesmas ações de foco e narração do jogo. */
final class PanelButton extends Button {
    NiloSkin face;
    ItemStack icon = ItemStack.EMPTY;
    boolean accent, danger, selected;

    PanelButton(int x, int y, int w, int h, Component message, Runnable onPress) {
        super(x, y, w, h, message, ignored -> onPress.run(), DEFAULT_NARRATION);
    }

    static void portrait(GuiGraphics g, NiloSkin skin, int x, int y, int size) {
        var texture = NiloClient.texture(skin);
        RenderSystem.enableBlend();
        g.blit(texture, x, y, size, size, 8, 8, 8, 8, 64, 64);
        g.blit(texture, x, y, size, size, 40, 8, 8, 8, 64, 64);
        RenderSystem.disableBlend();
    }

    @Override
    protected void renderWidget(GuiGraphics g, int mouseX, int mouseY, float delta) {
        int x = getX(), y = getY(), w = getWidth(), h = getHeight();
        boolean focus = active && isHoveredOrFocused();
        int color = !active ? 0xff3b4546 : selected ? 0xffdca55d : danger ? 0xff904941
                : accent ? 0xff247861 : 0xff435858;
        g.fill(x, y, x + w, y + h, 0xff101919);
        g.fill(x + 1, y + 1, x + w - 1, y + h - 2, color);
        g.fill(x + 1, y + 1, x + w - 1, y + 2, 0x45ffffff);
        g.fill(x + 1, y + h - 2, x + w - 1, y + h - 1, 0xff253532);
        if (focus) {
            g.fill(x + 1, y + 1, x + w - 1, y + h - 2, 0x24ffffff);
            g.renderOutline(x, y, w, h, 0xfffff3cb);
        }
        if (face != null) {
            portrait(g, face, x + (w - 20) / 2, y + (h - 20) / 2 - 1, 20);
        } else if (!icon.isEmpty()) {
            if (w < 60) g.renderItem(icon, x + (w - 16) / 2, y + (h - 16) / 2 - 1);
            else {
                var font = Minecraft.getInstance().font;
                g.renderItem(icon, x + 4, y + (h - 16) / 2 - 1);
                g.drawString(font, font.plainSubstrByWidth(getMessage().getString(), w - 38), x + 24, y + 6, 0xffffcf81);
                g.drawString(font, ">", x + w - 11, y + 6, 0xff90edbf);
            }
        } else {
            var font = Minecraft.getInstance().font;
            String message = font.plainSubstrByWidth(getMessage().getString(), w - 4);
            g.drawString(font, message, x + (w - font.width(message)) / 2, y + (h - 9) / 2,
                    selected ? 0xff281e13 : active ? 0xfffff8de : 0xff9aaba6, !selected);
        }
    }
}
