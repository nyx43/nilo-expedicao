package br.com.joaovt.nilo.client;

import java.util.ArrayList;
import java.util.List;

import br.com.joaovt.nilo.core.OrderQuantity;
import br.com.joaovt.nilo.world.NiloMenu;
import br.com.joaovt.nilo.world.OreKind;
import br.com.joaovt.nilo.world.NiloSkin;
import br.com.joaovt.nilo.world.ToolRecipe;
import br.com.joaovt.nilo.world.ToolRecipe.Material;
import br.com.joaovt.nilo.world.WorkNote;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.lwjgl.glfw.GLFW;

/** Uma mochila à esquerda, um painel de ações à direita. Cabe na resolução mínima de 320 × 240. */
final class NiloScreen extends AbstractContainerScreen<NiloMenu> {
    private enum Page { ORDERS, CRAFT, QUEUE, SETTINGS, TASKS, PROJECTS }
    private static final int LIGHT = 0xfff4f0df, MUTED = 0xffbccac1, GOLD = 0xffffcf81;
    private static final int MINT = 0xff90edbf, WARN = 0xffffa18a;
    private static final ItemStack LOG = new ItemStack(Items.OAK_LOG);
    private static final ItemStack BREAD = new ItemStack(Items.BREAD);
    private final List<PanelButton> recipes = new ArrayList<>();
    private final List<PanelButton> faces = new ArrayList<>();
    private Page page = Page.ORDERS;
    private Material material = Material.WOOD;
    private OreKind ore;
    private PanelButton destination, selector;
    private PanelButton toggle, submit, pause, cancel, moveUp, moveDown, remove, hold, prev, next, play;
    private EditBox quantity;
    private String draft = "8";
    private int index, parsed = 8;
    private int sendCooldown;
    private int currentEntry;

    NiloScreen(NiloMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title);
        imageWidth = 316;
        imageHeight = 222;
    }

    private static Component text(String key, Object... args) {
        if (key.equals("ore.tip")) return Component.translatable("nilo.ore.tip", OreKind.HORIZONTAL, OreKind.VERTICAL);
        return Component.translatable("nilo." + key, args);
    }

    private PanelButton button(int x, int y, int w, int h, Component label, Runnable onPress) {
        return addRenderableWidget(new PanelButton(leftPos + x, topPos + y, w, h, label, onPress));
    }

    private PanelButton action(int x, int y, int w, String key, int id) {
        var b = button(x, y, w, 19, text(key), () -> send(id));
        b.setTooltip(Tooltip.create(text(key + ".tip")));
        return b;
    }

    private void send(int action) {
        if (minecraft.gameMode != null) minecraft.gameMode.handleInventoryButtonClick(menu.containerId, action);
    }

    private void command(String command) {
        if (minecraft.player != null && minecraft.player.containerMenu == menu) {
            minecraft.player.connection.sendCommand("nilo " + command);
        }
    }

    private void tab(int x, int w, String name, Page target, ItemStack icon) {
        var b = button(x, 7, w, 22, text(name), () -> {
            if (page == target) return;
            page = target;
            rebuildWidgets();
        });
        b.setTooltip(Tooltip.create(text(name)));
        b.selected = page == target;
        b.icon = icon;
    }

    @Override
    protected void init() {
        super.init();
        quantity = null;
        recipes.clear();
        faces.clear();
        toggle = action(121, 8, 50, "toggle", NiloMenu.TOGGLE);
        tab(184, 45, "commands", Page.ORDERS, ItemStack.EMPTY);
        tab(230, 33, "craft", Page.CRAFT, ItemStack.EMPTY);
        tab(264, 21, "queue", Page.QUEUE, new ItemStack(Items.WRITABLE_BOOK));
        tab(286, 21, "settings", Page.SETTINGS, new ItemStack(Items.COMPARATOR));
        switch (page) {
            case ORDERS -> orders();
            case TASKS -> tasks();
            case PROJECTS -> projects();
            case CRAFT -> crafting();
            case QUEUE -> queued();
            case SETTINGS -> settings();
        }
        refresh();
    }

    private void field(int y, String value) {
        quantity = addRenderableWidget(new EditBox(font, leftPos + 185, topPos + y, 61, 18, text("quantity")));
        quantity.setMaxLength(18);
        quantity.setTooltip(Tooltip.create(text(page == Page.ORDERS && ore != null ? "ore.tip" : "quantity.tip")));
        quantity.setResponder(input -> {
            if (page == Page.ORDERS) draft = input;
            try {
                parsed = OrderQuantity.parse(input);
            } catch (IllegalArgumentException invalid) {
                parsed = -1;
            }
            quantity.setTextColor(parsed > 0 ? LIGHT : WARN);
        });
        quantity.setValue(value);
    }

    private void show(Page target) {
        page = target;
        rebuildWidgets();
    }

    private void choice(int i, OreKind kind) {
        var label = kind == null ? text("material.wood") : Component.translatable(kind.key());
        var b = button(184 + i % 2 * 63, 49 + i / 2 * 21, i % 2 == 0 ? 61 : 60, 19, label, () -> {
            ore = kind;
            show(Page.ORDERS);
        });
        b.selected = ore == kind;
        b.setTooltip(Tooltip.create(text(kind == null ? "quantity.tip" : "ore.tip")));
    }

    private void shortcut(int y, String key, String input, boolean exit) {
        var b = button(184, y, 123, 19, text(key), () -> {
            command(input);
            if (exit) onClose();
            else show(Page.ORDERS);
        });
        b.setTooltip(Tooltip.create(Component.literal("/nilo " + input)));
        recipes.add(b);
    }

    private void tasks() {
        choice(0, null);
        for (var kind : OreKind.values()) choice(kind.ordinal() + 1, kind);
        shortcut(116, "iron_all", "kit ferro completo", false);
        shortcut(137, "dark_forest", "bioma minecraft:dark_forest", false);
        shortcut(158, "find_bell", "aldeia", true);
        button(184, 179, 123, 19, text("projects"), () -> show(Page.PROJECTS));
    }

    private void projects() {
        shortcut(49, "path", "obra caminho", true);
        shortcut(70, "lights", "obra luzes", true);
        shortcut(91, "plot", "obra horta", true);
        shortcut(112, "harvest", "colher", false);
        button(184, 190, 123, 19, text("back"), () -> show(Page.TASKS));
    }

    private void orders() {
        selector = button(184, 34, 123, 20, text("pick_task"), () -> show(Page.TASKS));
        selector.icon = ore == null ? LOG : new ItemStack(ore.drop());
        selector.setTooltip(Tooltip.create(text("pick_task")));
        field(57, draft);
        submit = button(249, 56, 58, 20, text("submit"), this::submit);
        submit.accent = true;
        submit.setTooltip(Tooltip.create(text(ore == null ? "submit.tip" : "ore.tip")));
        pause = button(184, 133, 61, 19, text("pause"),
                () -> send(menu.collecting() ? NiloMenu.PAUSE : NiloMenu.RESUME));
        cancel = action(247, 133, 60, "cancel", NiloMenu.CANCEL);
        cancel.danger = true;
        action(184, 156, 61, "call", NiloMenu.CALL);
        play = button(247, 156, 60, 19, text("queue"), () -> {
            page = Page.QUEUE;
            rebuildWidgets();
        });
    }

    private void submit() {
        if (parsed < 1 || !submit.active || sendCooldown > 0) return;
        if (page == Page.ORDERS) command((ore == null ? "madeira " : "minerar " + ore.command() + " ") + parsed);
        else if (page == Page.QUEUE) edit("editar " + parsed);
        sendCooldown = 6;
        setFocused(null);
        quantity.setFocused(false);
        refresh();
    }

    private void edit(String action) {
        if (menu.queued(index) != 0) command("fila " + (index + 1) + " " + action);
    }

    private void queued() {
        prev = button(184, 37, 20, 19, Component.literal("<"), () -> select(index - 1));
        next = button(287, 37, 20, 19, Component.literal(">"), () -> select(index + 1));
        field(80, "");
        submit = button(249, 79, 58, 20, text("save"), this::submit);
        submit.accent = true;
        moveUp = button(184, 104, 61, 19, text("up"), () -> edit("subir"));
        moveDown = button(247, 104, 60, 19, text("down"), () -> edit("descer"));
        hold = button(184, 126, 61, 19, text("pause"), () -> edit("pausar"));
        remove = button(247, 126, 60, 19, text("remove"), () -> edit("remover"));
        remove.danger = true;
        play = action(184, 151, 123, "continue", NiloMenu.RESUME);
        select(index);
    }

    private void select(int selected) {
        index = Math.clamp(selected, 0, Math.max(0, menu.queueSize() - 1));
        currentEntry = menu.queued(index);
        quantity.setValue(currentEntry == 0 ? "" : String.valueOf(Math.abs(currentEntry)));
        refresh();
    }

    private void crafting() {
        recipes.add(action(184, 51, 61, "planks", NiloMenu.PLANKS));
        recipes.add(action(247, 51, 60, "sticks", NiloMenu.STICKS));
        recipes.add(action(184, 72, 123, "table", NiloMenu.TABLE));
        button(184, 111, 20, 19, Component.literal("<"), () -> cycle(-1)).setTooltip(Tooltip.create(text("prev")));
        button(287, 111, 20, 19, Component.literal(">"), () -> cycle(1)).setTooltip(Tooltip.create(text("next")));
        for (var recipe : ToolRecipe.values()) {
            var icon = new ItemStack(material.item(recipe));
            var b = button(184 + 25 * recipe.ordinal(), 134, 23, 23, icon.getHoverName(),
                    () -> send(NiloMenu.toolAction(material, recipe)));
            b.icon = icon;
            b.setTooltip(Tooltip.create(text("tool.tip", icon.getHoverName())));
            recipes.add(b);
        }
        var kit = action(184, 161, 123, material == Material.WOOD ? "kit_auto" : "kit", NiloMenu.kitAction(material));
        kit.accent = true;
        recipes.add(kit);
        if (material != Material.WOOD && material != Material.GOLD) {
            var auto = button(184, 183, 123, 18, text("seek_kit"), () -> {
                command("kit " + switch (material) {
                    case STONE -> "pedra";
                    case IRON -> "ferro";
                    case DIAMOND -> "diamante";
                    default -> "madeira";
                });
                page = Page.ORDERS;
                rebuildWidgets();
            });
            auto.setTooltip(Tooltip.create(text("seek_kit.tip")));
            recipes.add(auto);
        }
    }

    private void cycle(int step) {
        var options = Material.values();
        material = options[Math.floorMod(material.ordinal() + step, options.length)];
        rebuildWidgets();
    }

    private void settings() {
        destination = action(184, 192, 123, "destination", NiloMenu.DESTINATION);
        for (var skin : NiloSkin.values()) {
            var b = button(194 + (skin.ordinal() % 3) * 35, 55 + (skin.ordinal() / 3) * 31,
                    32, 29, text("skin." + skin.key()), () -> send(NiloMenu.SKIN + skin.ordinal()));
            b.face = skin;
            b.setTooltip(Tooltip.create(b.getMessage()));
            faces.add(b);
        }
    }

    private void refresh() {
        toggle.setMessage(text(menu.following() ? "stop" : "resume"));
        boolean busy = menu.collecting() || menu.pausedRequest();
        toggle.active = !menu.collecting();
        switch (page) {
            case ORDERS -> {
                var name = ore == null ? text("material.wood") : Component.translatable(ore.key());
                selector.setMessage(name.copy().append("  ").append(text("in_bag", menu.stock(ore))));
                submit.active = parsed > 0 && sendCooldown == 0 && (ore == null || !busy);
                submit.setMessage(text(ore != null ? "mine" : busy ? "enqueue" : "submit"));
                pause.active = menu.requested() > 0 || !busy && menu.queueSize() > 0;
                pause.setMessage(text(menu.collecting() ? "pause" : "continue"));
                cancel.active = busy;
                play.setMessage(text("queue_count", menu.queueSize()));
            }
            case QUEUE -> {
                if (currentEntry != menu.queued(index) || (index > 0 && index >= menu.queueSize())) {
                    select(index);
                    return;
                }
                boolean has = currentEntry != 0;
                prev.active = moveUp.active = index > 0;
                next.active = moveDown.active = index + 1 < menu.queueSize();
                submit.active = has && parsed > 0 && sendCooldown == 0;
                hold.active = remove.active = has;
                quantity.setEditable(has);
                hold.setMessage(text(currentEntry < 0 ? "enable" : "pause"));
                play.active = !menu.collecting() && (menu.pausedRequest() || has);
            }
            case TASKS, PROJECTS -> recipes.forEach(b -> b.active = !busy);
            case CRAFT -> recipes.forEach(b -> b.active = !busy && !menu.remote());
            case SETTINGS -> {
                faces.forEach(b -> b.selected = b.face == menu.skin());
                destination.setMessage(text("destination." + menu.destination()));
                destination.active = !busy;
            }
        }
    }

    @Override
    protected void containerTick() {
        super.containerTick();
        if (sendCooldown > 0) sendCooldown--;
        refresh();
    }

    @Override
    public boolean keyPressed(int key, int scanCode, int modifiers) {
        if (quantity != null && quantity.isFocused() && key != GLFW.GLFW_KEY_ESCAPE) {
            if (key == GLFW.GLFW_KEY_ENTER || key == GLFW.GLFW_KEY_KP_ENTER) submit();
            else if (key == GLFW.GLFW_KEY_TAB) return super.keyPressed(key, scanCode, modifiers);
            else quantity.keyPressed(key, scanCode, modifiers);
            return true;
        }
        return super.keyPressed(key, scanCode, modifiers);
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float delta) {
        super.render(g, mouseX, mouseY, delta);
        renderTooltip(g, mouseX, mouseY);
        if (page == Page.ORDERS && isHovering(244, 177, 62, 18, mouseX, mouseY) && !menu.axe().isEmpty()) {
            g.renderTooltip(font, menu.axe(), mouseX, mouseY);
        }
    }

    @Override
    protected void renderBg(GuiGraphics g, float delta, int mouseX, int mouseY) {
        int x = leftPos, y = topPos;
        g.pose().pushPose();
        g.pose().translate(x, y, 0);
        g.fill(2, 3, imageWidth + 2, imageHeight + 3, 0x90000000);
        g.fill(0, 0, imageWidth, imageHeight, 0xff101918);
        g.fill(1, 1, 315, 221, 0xff62716a);
        g.fill(2, 2, 314, 220, 0xff263635);
        g.fill(3, 3, 313, 32, 0xff193f36);
        g.fill(3, 32, 313, 33, 0xff609078);
        g.fill(3, 34, 177, 120, 0xff314644);
        g.fill(177, 4, 178, 218, 0xff152624);
        g.fill(178, 4, 179, 218, 0xff455852);
        g.fill(8, 6, 31, 29, 0xffad8b59);
        PanelButton.portrait(g, menu.skin(), 9, 7, 21);
        for (int i = 0; i < menu.slots.size(); i++) {
            var slot = menu.getSlot(i);
            int sx = slot.x, sy = slot.y;
            g.fill(sx - 1, sy - 1, sx + 17, sy + 17, 0xff586662);
            g.fill(sx - 1, sy - 1, sx + 16, sy + 16, 0xff101d1d);
            g.fill(sx, sy, sx + 16, sy + 16,
                    i < NiloMenu.SIZE ? 0xff203332 : i < NiloMenu.SIZE + 27 ? 0xff303d40 : 0xff414741);
        }
        if (page == Page.ORDERS) {
            g.fill(184, 94, 307, 130, 0xff1b2b2b);
            g.fill(184, 94, 186, 130, menu.pausedRequest() ? WARN : 0xff70c79e);
            g.fill(184, 197, 307, 198, 0xff415652);
            if (menu.requested() > 0) {
                g.fill(191, 122, 300, 125, 0xff3e5251);
                int progress = Math.min(menu.delivered(), menu.requested()) * 109 / menu.requested();
                g.fill(191, 122, 191 + progress, 125, MINT);
            }
        }
        g.pose().popPose();
    }

    private void right(GuiGraphics g, Component label, int x, int y, int color) {
        g.drawString(font, label, x - font.width(label), y, color);
    }

    private void center(GuiGraphics g, Component label, int y, int color) {
        g.drawCenteredString(font, font.plainSubstrByWidth(label.getString(), 123), 245, y, color);
    }

    private void lines(GuiGraphics g, Component label, int y, int color, int max) {
        int i = 0;
        for (var line : font.split(label, 121)) {
            if (i++ >= max) break;
            g.drawCenteredString(font, line, 245, y, color);
            y += 10;
        }
    }

    @Override
    protected void renderLabels(GuiGraphics g, int mouseX, int mouseY) {
        g.drawString(font, font.plainSubstrByWidth(title.getString(), 30), 36, 8, GOLD);
        right(g, Component.literal("♥ " + menu.health() + "/" + menu.maxHealth()), 116, 8, 0xffffa28a);
        var state = text(menu.activity());
        float scale = Math.min(1f, 82f / Math.max(1, font.width(state)));
        g.pose().pushPose();
        g.pose().translate(36, 19, 0);
        g.pose().scale(scale, scale, 1);
        g.drawString(font, state, 0, 0, MINT);
        g.pose().popPose();
        g.drawString(font, text("backpack"), 10, 36, LIGHT);
        int occupied = 0;
        for (int i = 0; i < NiloMenu.SIZE; i++) if (menu.getSlot(i).hasItem()) occupied++;
        right(g, Component.literal(occupied + "/" + NiloMenu.SIZE), 170, 36, MUTED);
        g.drawString(font, playerInventoryTitle, 10, 124, LIGHT);
        right(g, text(menu.remote() ? "remote" : "near"), 170, 124, menu.remote() ? GOLD : MINT);
        switch (page) {
            case ORDERS -> orderLabels(g);
            case TASKS -> {
                center(g, text("pick_task"), 36, GOLD);
                center(g, text("choose_amount"), 203, MUTED);
            }
            case PROJECTS -> {
                center(g, text("projects"), 36, GOLD);
                lines(g, text("projects.tip"), 141, MUTED, 4);
            }
            case CRAFT -> {
                center(g, text("parts"), 39, GOLD);
                center(g, text("tools"), 99, GOLD);
                center(g, Component.translatable(material.key()), 116, MINT);
                if (material != Material.WOOD && material != Material.GOLD) {
                    if (menu.remote()) center(g, text("read_only"), 205, GOLD);
                    else if (!menu.feedbackKey().equals("nilo.backpack")) center(g, menu.feedbackMessage(), 205, MUTED);
                    else center(g, text("craft_short"), 205, MUTED);
                }
                else if (menu.remote()) lines(g, text("remote.tip"), 187, GOLD, 3);
                else if (menu.collecting() || menu.pausedRequest()) lines(g, text("busy"), 187, GOLD, 3);
                else if (!menu.feedbackKey().equals("nilo.backpack")) lines(g, menu.feedbackMessage(), 187, LIGHT, 3);
                else lines(g, text("craft.tip"), 187, MUTED, 3);
            }
            case QUEUE -> {
                center(g, currentEntry == 0 ? text("queue") :
                        Component.literal((index + 1) + " / " + menu.queueSize()), 42, GOLD);
                center(g, currentEntry == 0 ? text("empty_queue") :
                        text(currentEntry < 0 ? "held_order" : "ready_order", Math.abs(currentEntry)), 64,
                        currentEntry < 0 ? GOLD : MINT);
                lines(g, text("queue.tip"), 178, MUTED, 4);
            }
            case SETTINGS -> {
                center(g, text("skin"), 40, GOLD);
                center(g, text("skin." + menu.skin().key()), 154, MINT);
                center(g, text("depots", menu.depots()), 178, MUTED);
            }
        }
    }

    private void orderLabels(GuiGraphics g) {
        var preview = parsed <= 0 ? text("range") : menu.collecting() || menu.pausedRequest()
                ? (ore == null ? text("next_order", parsed) : text("wait_order"))
                : text("equivalent", parsed, Math.max(0, parsed - menu.stock(ore)));
        center(g, preview, 81, parsed < 1 ? WARN : MUTED);
        if (menu.requested() > 0) {
            g.drawString(font, text("amount", menu.delivered(), menu.requested()), 191, 99, LIGHT);
            var detail = !menu.collecting() ? Component.translatable(menu.note().key()) :
                    menu.storing() ? text("storing_count", menu.stored())
                            : text("remaining", Math.max(0, menu.requested() - menu.delivered()));
            g.drawString(font, font.plainSubstrByWidth(detail.getString(), 112), 191, 111, menu.collecting() ? MINT : GOLD);
        } else if (menu.collecting()) {
            center(g, text(menu.activity()), 101, GOLD);
            center(g, menu.gatheringForKit() ? text("stock_short", menu.woodStock())
                    : text("units", menu.gathered(), menu.goal()), 114, MINT);
        } else {
            center(g, Component.translatable(menu.note().key()), 101, menu.note() == WorkNote.IDLE ? MINT : GOLD);
            boolean previous = menu.lastGoal() > 0 && (menu.note() == WorkNote.COMPLETE || menu.note() == WorkNote.DELIVERED
                    || menu.note() == WorkNote.STOCK || menu.note() == WorkNote.CANCELLED);
            center(g, previous ? text("amount", menu.lastCount(), menu.lastGoal()) :
                    text(menu.remote() ? "read_only" : ore == null ? "example" : "exposed"), 114, MUTED);
        }
        g.renderItem(BREAD, 185, 178);
        g.drawString(font, String.valueOf(menu.bread()), 204, 183, LIGHT);
        var axe = menu.axe();
        if (axe.isEmpty()) right(g, text("by_hand"), 306, 183, MUTED);
        else {
            g.renderItem(axe, 245, 178);
            right(g, Component.literal(String.valueOf(axe.getMaxDamage() - axe.getDamageValue())), 305, 183, LIGHT);
        }
        center(g, Component.literal(menu.location()), 203, MUTED);
    }
}
