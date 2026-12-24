package br.com.joaovt.nilo.world;

import java.util.List;
import java.util.function.IntSupplier;

import br.com.joaovt.nilo.core.CompanionBrain.Order;
import br.com.joaovt.nilo.core.OrderQueue;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.item.Items;
import net.minecraft.tags.ItemTags;
import br.com.joaovt.nilo.world.BackpackCrafting.BasicRecipe;
import br.com.joaovt.nilo.world.ToolRecipe.Material;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.flag.FeatureFlags;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.inventory.DataSlot;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

/** O cliente envia somente o botão. Dono, alcance, materiais e resultado vêm do servidor. */
public final class NiloMenu extends AbstractContainerMenu {
    public static final MenuType<NiloMenu> TYPE = new MenuType<>(NiloMenu::new, FeatureFlags.VANILLA_SET);
    public static final int TOGGLE = 0;
    public static final int PLANKS = 1 + BasicRecipe.PLANKS.ordinal();
    public static final int STICKS = 1 + BasicRecipe.STICKS.ordinal();
    public static final int TABLE = 1 + BasicRecipe.TABLE.ordinal();
    // Atalhos históricos. O campo de quantidade é validado pelo comando no servidor.
    public static final List<Integer> LOG_GOALS = List.of(8, 16, 32, 64);
    public static final int SIZE = NiloEntity.BACKPACK_SIZE;
    private static final int PER_MATERIAL = ToolRecipe.values().length + 1;

    // Preservar o protocolo 0.3.x e impedir que novas opções invadam outra faixa.
    public static final int COLLECT = 1 + BasicRecipe.values().length;
    public static final int CANCEL = COLLECT + LOG_GOALS.size();
    public static final int TOOLS = Math.max(10, CANCEL + 1);
    private static final int END_TOOLS = TOOLS + Material.values().length * PER_MATERIAL;
    public static final int RESUME = Math.max(41, END_TOOLS);
    public static final int CALL = RESUME + 2;
    public static final int PAUSE = CALL + 1;
    public static final int DESTINATION = PAUSE + 1;
    public static final int SKIN = Math.max(64, DESTINATION + 1);

    static {
        if (SKIN + NiloSkin.values().length - 1 > Byte.MAX_VALUE) {
            throw new IllegalStateException("Ações excedem a faixa do pacote de botão do Minecraft");
        }
    }

    public static int toolAction(Material material, ToolRecipe recipe) {
        return TOOLS + material.ordinal() * PER_MATERIAL + recipe.ordinal();
    }

    public static int kitAction(Material material) {
        return TOOLS + (material.ordinal() + 1) * PER_MATERIAL - 1;
    }
    private final NiloEntity nilo;
    private final SimpleContainer bag;
    private static final List<String> ACTIVITIES = List.of("following", "waiting", "working_kit", "storing",
            "cutting_short", "exploring", "mining", "smelting", "planning", "building", "harvesting", "returning", "free_play");
    private final DataSlot activity;
    private final DataSlot health;
    private final DataSlot maxHealth;
    private final DataSlot following;
    private final DataSlot skin;
    private final DataSlot progress;
    private final DataSlot goal;
    private final DataSlot requested;
    private final DataSlot delivered;
    private final DataSlot gatheringForKit;
    private final DataSlot remote, note, lastCount, lastGoal, destination, depots, storing, stored;
    private final DataSlot[] queue = new DataSlot[OrderQueue.LIMIT];
    private final DataSlot xHigh, xLow, y, zHigh, zLow;
    private final DataSlot feedback = addDataSlot(DataSlot.standalone());

    public NiloMenu(int id, Inventory inventory) {
        this(id, inventory, null, new SimpleContainer(SIZE));
    }

    NiloMenu(int id, Inventory inventory, NiloEntity nilo, SimpleContainer bag) {
        super(TYPE, id);
        this.nilo = nilo;
        this.bag = bag;
        activity = observe(() -> ACTIVITIES.indexOf(nilo.activity()));
        health = observe(() -> (int) Math.ceil(nilo.getHealth()));
        maxHealth = observe(() -> (int) Math.ceil(nilo.getMaxHealth()));
        following = observe(() -> nilo.order() == Order.FOLLOW ? 1 : 0);
        skin = observe(() -> nilo.skin().ordinal());
        progress = observe(() -> nilo.collecting() ? nilo.gathered() + 1 : 0);
        goal = observe(() -> nilo.goal());
        requested = observe(() -> nilo.woodOrder() == null ? 0 : nilo.woodOrder().requested());
        delivered = observe(() -> nilo.woodOrder() == null ? 0 : nilo.woodOrder().gathered());
        gatheringForKit = observe(() -> nilo.gatheringForKit() ? 1 : 0);

        remote = observe(() -> bag.stillValid(inventory.player) ? 0 : 1);
        note = observe(() -> nilo.orders.note.ordinal());
        lastCount = observe(() -> nilo.orders.previous);
        lastGoal = observe(() -> nilo.orders.previousGoal);
        destination = observe(() -> nilo.orders.destination.ordinal());
        depots = observe(() -> nilo.settings.autoDeposit() && nilo.home.active(((ServerPlayer) inventory.player).serverLevel())
                ? nilo.home.size() : 0);
        storing = observe(() -> nilo.orders.unloading ? 1 : 0);
        stored = observe(() -> nilo.orders.stored);
        for (int i = 0; i < queue.length; i++) {
            int index = i;
            queue[i] = observe(() -> {
                var list = nilo.orders.queue;
                if (index >= list.size()) return 0;
                var value = list.get(index);
                return value.paused() ? -value.value() : value.value();
            });
        }
        // Os campos de menu chegam ao cliente como short com sinal.
        xHigh = observe(() -> nilo.getBlockX() >> 16);
        xLow = observe(() -> (short) nilo.getBlockX());
        y = observe(() -> nilo.getBlockY());
        zHigh = observe(() -> nilo.getBlockZ() >> 16);
        zLow = observe(() -> (short) nilo.getBlockZ());
        for (int i = 0; i < SIZE; i++) addSlot(new Slot(bag, i, 10 + i % 9 * 18, 47 + i / 9 * 18));
        for (int i = 0; i < 27; i++) addSlot(new Slot(inventory, 9 + i, 10 + i % 9 * 18, 137 + i / 9 * 18));
        for (int i = 0; i < 9; i++) addSlot(new Slot(inventory, i, 10 + i * 18, 196));
    }

    private DataSlot observe(IntSupplier supplier) {
        if (nilo == null) return addDataSlot(DataSlot.standalone());
        return addDataSlot(new DataSlot() {
            @Override public int get() { return supplier.getAsInt(); }
            @Override public void set(int ignored) {}
        });
    }

    public String activity() {
        int index = activity.get();
        return index >= 0 && index < ACTIVITIES.size() ? ACTIVITIES.get(index) : "following";
    }
    public boolean storing() { return storing.get() != 0; }
    public int stored() { return stored.get(); }
    public int depots() { return depots.get(); }
    public String destination() {
        return switch (destination.get()) {
            case 1 -> "player";
            case 2 -> "bag";
            default -> "base";
        };
    }
    public boolean remote() { return remote.get() != 0; }
    public int stock(OreKind ore) { return ore == null ? woodStock() : Smelting.count(bag, ore.drop()); }
    public int woodStock() { return OrderBook.stock(bag); }
    public int bread() { return bag.countItem(Items.BREAD); }
    public int lastCount() { return lastCount.get(); }
    public int lastGoal() { return lastGoal.get(); }
    public int queueSize() {
        int count = 0;
        while (count < queue.length && queue[count].get() != 0) count++;
        return count;
    }
    public int queued(int i) { return i >= 0 && i < queue.length ? queue[i].get() : 0; }
    public String location() {
        return (xHigh.get() << 16 | xLow.get() & 65535) + "  " + y.get() + "  "
                + (zHigh.get() << 16 | zLow.get() & 65535);
    }
    public WorkNote note() {
        int n = note.get();
        return n >= 0 && n < WorkNote.values().length ? WorkNote.values()[n] : WorkNote.IDLE;
    }
    public ItemStack axe() {
        for (int i = 0; i < SIZE; i++) if (bag.getItem(i).is(ItemTags.AXES)) return bag.getItem(i);
        return ItemStack.EMPTY;
    }

    public int health() { return health.get(); }
    public int maxHealth() { return maxHealth.get(); }
    public boolean following() { return following.get() != 0; }
    public SimpleContainer getContainer() { return bag; }

    public NiloSkin skin() { return NiloSkin.at(skin.get()); }
    public boolean collecting() { return progress.get() > 0; }
    public boolean gatheringForKit() { return gatheringForKit.get() != 0; }
    public int goal() { return goal.get(); }
    public int requested() { return requested.get(); }
    public int delivered() { return delivered.get(); }
    public boolean pausedRequest() { return requested() > 0 && !collecting(); }
    public int gathered() { return Math.max(progress.get() - 1, 0); }

    private static boolean toolButton(int action) {
        return action >= TOOLS && action < END_TOOLS;
    }

    private ToolPlan toolPlan(int action) {
        var material = Material.values()[(action - TOOLS) / PER_MATERIAL];
        int index = (action - TOOLS) % PER_MATERIAL;
        return index == PER_MATERIAL - 1 ? ToolPlan.kit(bag, material)
                : new ToolPlan(material, List.of(ToolRecipe.values()[index]));
    }

    public String feedbackKey() {
        int index = feedback.get();
        if (toolButton(-index)) return ActionResult.MATERIAL.key;
        return index >= 0 && index < ActionResult.values().length ? ActionResult.values()[index].key : ActionResult.READY.key;
    }

    public Component feedbackMessage() {
        int action = -feedback.get();
        if (!toolButton(action)) return Component.translatable(feedbackKey());
        var plan = toolPlan(action);
        int missing = plan.missingMaterial(bag);
        if (missing == 0) return Component.translatable(ActionResult.READY.key);
        return Component.translatable(missing == 1 ? "nilo.missing_one" : "nilo.missing_many",
                Component.translatable(plan.material().key()), missing);
    }

    @Override
    public boolean stillValid(Player player) {
        return player.isAlive() && !player.isSpectator() && (nilo == null || nilo.canControl(player));
    }

    @Override
    public boolean clickMenuButton(Player player, int action) {
        if (nilo == null || player.containerMenu != this || !stillValid(player)) return false;
        ActionResult result = ActionResult.READY;
        if (action == CALL && player instanceof ServerPlayer owner) {
            var arrival = CompanionArrival.call(owner, nilo, nilo.getType());
            if (arrival == CompanionArrival.Result.ARRIVED) {
                owner.closeContainer();
                return true;
            }
            owner.sendSystemMessage(Component.translatable(arrival == CompanionArrival.Result.NO_ROOM
                    ? "nilo.no_room" : "nilo.unavailable"));
            return false;
        } else if (action == DESTINATION) {
            if (nilo.collecting() || nilo.woodOrder() != null) return false;
            var destinations = OrderBook.Destination.values();
            nilo.invalidateDecision();
            nilo.orders.destination = destinations[(nilo.orders.destination.ordinal() + 1) % destinations.length];
        } else if (action == PAUSE && collecting() && requested() > 0) {
            nilo.order(Order.STAY);
        } else if (action == CANCEL) {
            if (!collecting() && !pausedRequest()) return false;
            nilo.cancelOrder(player);
        } else if (action == RESUME) {
            if ((!pausedRequest() && queueSize() == 0) || collecting() || !(player instanceof ServerPlayer owner)) return false;
            result = nilo.wood.resumeWood(owner);
        } else if (action == TOGGLE) {
            nilo.toggle(player);
        } else if (action >= SKIN && action < SKIN + NiloSkin.values().length) {
            nilo.skin(NiloSkin.at(action - SKIN));
            nilo.playSound(SoundEvents.ALLAY_ITEM_GIVEN, 0.4f, 1.4f);
        } else if (action >= COLLECT && action < COLLECT + LOG_GOALS.size()) {
            result = nilo.wood.collect(player, false, LOG_GOALS.get(action - COLLECT));
        } else if (remote()) {
            return false;
        } else if (action > TOGGLE && action < COLLECT) {
            var recipe = BasicRecipe.values()[action - 1];
            result = collecting() || pausedRequest() ? ActionResult.BUSY : BackpackCrafting.craft(player.level(), bag, recipe);
        } else if (toolButton(action)) {
            var plan = toolPlan(action);
            if (collecting() || pausedRequest()) result = ActionResult.BUSY;
            else if (action == kitAction(Material.WOOD)) {
                result = BackpackCrafting.woodenKit(player.level(), bag);
                if (result == ActionResult.WOOD) result = nilo.wood.collect(player, true, WoodcutTask.KIT_LIMIT);
            } else {
                result = BackpackCrafting.craftTools(player.level(), bag, plan);
                if (result == ActionResult.MATERIAL) {
                    player.sendSystemMessage(Component.translatable("nilo.shortage",
                            Component.translatable(plan.material().key()), plan.missingMaterial(bag)));
                }
            }
        } else return false;
        // O mesmo campo de rede guarda o resultado ou o botão negado. Assim a
        // falta de material acompanha a mochila sem transmitir textos livres.
        feedback.set(result == ActionResult.MATERIAL ? -action : result.ordinal());
        if (result == ActionResult.DONE) nilo.playSound(SoundEvents.WOOD_PLACE, 0.6f, 1.3f);
        broadcastChanges();
        return true;
    }

    @Override
    public void clicked(int slot, int button, ClickType mode, Player player) {
        if (player.containerMenu != this || !stillValid(player) || remote()) {
            resetQuickCraft();
            if (player instanceof ServerPlayer) broadcastFullState();
            return;
        }
        super.clicked(slot, button, mode, player);
    }

    @Override
    public ItemStack quickMoveStack(Player player, int index) {
        if (remote() || index < 0 || index >= slots.size() || player.containerMenu != this || !stillValid(player)) return ItemStack.EMPTY;
        Slot slot = getSlot(index);
        ItemStack stack = slot.getItem();
        if (stack.isEmpty()) return ItemStack.EMPTY;
        ItemStack original = stack.copy();
        boolean moved = index < SIZE ? moveItemStackTo(stack, SIZE, slots.size(), true)
                                    : moveItemStackTo(stack, 0, SIZE, false);
        if (!moved) return ItemStack.EMPTY;
        if (stack.isEmpty()) slot.setByPlayer(ItemStack.EMPTY);
        else slot.setChanged();
        slot.onTake(player, stack);
        return original;
    }
}
