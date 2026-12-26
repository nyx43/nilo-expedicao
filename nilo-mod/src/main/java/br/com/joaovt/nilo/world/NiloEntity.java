package br.com.joaovt.nilo.world;

import br.com.joaovt.nilo.core.CompanionBrain;
import br.com.joaovt.nilo.core.WorkSettings;
import br.com.joaovt.nilo.core.WoodOrder;
import br.com.joaovt.nilo.core.CompanionBrain.Order;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;

import com.player2.playerengine.util.helpers.FoodHelper;
import com.player2.playerengine.PlayerEngineController;
import com.player2.playerengine.automaton.api.entity.IAutomatone;
import com.player2.playerengine.automaton.api.entity.IHungerManagerProvider;
import com.player2.playerengine.automaton.api.entity.IInteractionManagerProvider;
import com.player2.playerengine.automaton.api.entity.IInventoryProvider;
import com.player2.playerengine.automaton.api.entity.LivingEntityHungerManager;
import com.player2.playerengine.automaton.api.entity.LivingEntityInteractionManager;
import com.player2.playerengine.automaton.api.entity.LivingEntityInventory;
import com.player2.playerengine.tasks.base.Task;

import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.NonNullList;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundLevelParticlesPacket;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.world.ContainerHelper;
import net.minecraft.world.Containers;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.animal.Chicken;
import net.minecraft.world.entity.animal.Cow;
import net.minecraft.world.entity.animal.Pig;
import net.minecraft.world.entity.animal.Rabbit;
import net.minecraft.world.entity.animal.Sheep;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.phys.AABB;
import org.joml.Vector3f;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.control.JumpControl;
import net.minecraft.world.entity.ai.control.LookControl;
import net.minecraft.world.entity.ai.control.MoveControl;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.food.FoodProperties;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.PotionItem;
import net.minecraft.world.item.ThrowablePotionItem;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.pathfinder.PathType;
import net.minecraft.world.phys.Vec3;

public final class NiloEntity extends PathfinderMob
        implements IAutomatone, IInventoryProvider, IInteractionManagerProvider, IHungerManagerProvider {
    private static final EntityDataAccessor<Integer> SKIN =
            SynchedEntityData.defineId(NiloEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<ItemStack> WORK_TOOL =
            SynchedEntityData.defineId(NiloEntity.class, EntityDataSerializers.ITEM_STACK);
    private static final int MAX_HISTORY = 16;
    private static final DustParticleOptions ROUTE_STEP_PARTICLE = new DustParticleOptions(new Vector3f(0.15F, 0.85F, 1.0F), 0.75F);
    private static final DustParticleOptions ROUTE_DEST_PARTICLE = new DustParticleOptions(new Vector3f(1.0F, 0.82F, 0.2F), 1.15F);
    final BlockBreakHooks breakHooks;
    final WoodOrders wood;
    private CompanionTask task;
    private CompoundTag pendingAutonomous;
    private CompoundTag pausedAutonomous;
    final MissionTrace trace = new MissionTrace();
    private final Deque<String> engineHistory = new ArrayDeque<>();
    private final Set<UUID> routeViewers = new HashSet<>();
    String lastLocation = "";
    private final WorkChunks workChunks = new WorkChunks();
    private final Travel journeyHome = new Travel();
    private boolean returning, rejoining;
    private final Defense defense = new Defense();
    private final LivingEntityInventory engineInventory = new LivingEntityInventory(this);
    private final LivingEntityInteractionManager engineInteraction = new LivingEntityInteractionManager(this);
    private final LivingEntityHungerManager engineHunger = new LivingEntityHungerManager();
    private int experiencePoints;
    private int experiencePickupDelay;
    boolean defend = true;
    boolean engineLights, engineOre;
    boolean enginePickaxeEconomy = true;
    Site preview, garden;
    SimpleContainer backpack() { return backpack; }
    final HomeBase home = new HomeBase();
    final WorkSettings settings;
    final OrderBook orders = new OrderBook();
    private final CompanionBrain brain = new CompanionBrain();
    private UUID owner;
    int heat;
    private int nextMeal;
    private Vec3 lastExhaustionPos;
    private boolean wasOnGroundForExhaustion;
    private long decisionRevision;
    private DamageSource pendingHurtSource;
    private float pendingHurtBefore;
    private float pendingHurtAmount;
    private boolean pendingHurtLogged;
    void invalidateDecision() { decisionRevision++; }
    long decisionRevision() { return decisionRevision; }
    boolean onReturn() { return rejoining || returning; }
    private int backpackRevision;
    int backpackRevision() { return backpackRevision; }
    static final int BACKPACK_SIZE = 36;
    private final SimpleContainer backpack = new SimpleContainer(BACKPACK_SIZE) {
        @Override
        public boolean stillValid(Player player) {
            return isAlive() && belongsTo(player) && level() == player.level()
                    && !player.isSpectator() && distanceToSqr(player) <= 64.0;
        }
    };

    public NiloEntity(EntityType<? extends NiloEntity> type, Level level,
                      NiloSkin initialSkin, BlockBreakHooks breakHooks, WorkSettings settings) {
        super(type, level);
        this.breakHooks = breakHooks;
        this.settings = settings;
        engineInteraction.setBreakGuard(pos -> false);
        engineInteraction.setPlaceGuard(pos -> false);
        wood = new WoodOrders(this, backpack);
        backpack.addListener(container -> { backpackRevision++; invalidateDecision(); });
        skin(initialSkin);
        setPersistenceRequired();
        getNavigation().setCanFloat(true);
        setPathfindingMalus(PathType.WATER, 1);
        setPathfindingMalus(PathType.DAMAGE_FIRE, -1);
        setPathfindingMalus(PathType.DAMAGE_OTHER, -1);
        setPathfindingMalus(PathType.POWDER_SNOW, -1);
        this.moveControl = new MoveControl(this) {
            @Override public void tick() { if (!(task instanceof EngineTask)) super.tick(); }
        };
        this.jumpControl = new JumpControl(this) {
            @Override public void tick() { if (!(task instanceof EngineTask)) super.tick(); }
        };
        this.lookControl = new LookControl(this) {
            @Override public void tick() { if (!(task instanceof EngineTask)) super.tick(); }
        };
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(SKIN, NiloSkin.ORIGINAL.ordinal());
        builder.define(WORK_TOOL, ItemStack.EMPTY);
    }

    public NiloSkin skin() {
        return NiloSkin.at(entityData.get(SKIN));
    }

    void skin(NiloSkin skin) {
        entityData.set(SKIN, skin.ordinal());
    }

    @Override
    public LivingEntityInventory getLivingInventory() { return engineInventory; }

    @Override
    public LivingEntityInteractionManager getInteractionManager() { return engineInteraction; }

    @Override
    public LivingEntityHungerManager getHungerManager() { return engineHunger; }

    public static AttributeSupplier.Builder attributes() {
        return Mob.createMobAttributes()
                .add(Attributes.MAX_HEALTH, 20)
                .add(Attributes.ATTACK_DAMAGE, 4)
                .add(Attributes.ATTACK_SPEED, 4.0)
                .add(Attributes.MOVEMENT_SPEED, 0.29)
                .add(Attributes.FOLLOW_RANGE, 40)
                .add(Attributes.STEP_HEIGHT, 1);
    }

    @Override
    protected void registerGoals() {
        goalSelector.addGoal(0, new FloatGoal(this));
        goalSelector.addGoal(1, new LookAtPlayerGoal(this, Player.class, 6f, 0.08f) {
            @Override public boolean canUse() { return !collecting() && super.canUse(); }
            @Override public boolean canContinueToUse() { return !collecting() && super.canContinueToUse(); }
        });
    }

    void bind(Player player) {
        owner = player.getUUID();
        MissionTrace.clearDeathSnapshot(owner);
        setCustomName(Component.translatable("entity.nilo.companion"));
        setCustomNameVisible(true);
        order(Order.FOLLOW);
    }

    boolean belongsTo(Player player) {
        return player.getUUID().equals(owner);
    }

    public Order order() {
        return brain.order();
    }

    public boolean collecting() { return task != null || pendingAutonomous != null; }
    boolean tell(String text) { return task instanceof FreePlay free && free.tell(text); }
    void disconnectBrain() { if (task instanceof FreePlay free) free.close(false); }
    boolean freePlaying() { return task instanceof FreePlay; }
    boolean workingOn(CompanionTask expected) {
        return task == expected || task instanceof ResourceTask plan && plan.owns(expected);
    }

    boolean finishComponent(CompanionTask part, String result) {
        if (!(task instanceof ResourceTask plan) || !plan.owns(part)) return false;
        plan.woodFinished(result);
        return true;
    }

    boolean plan(ServerPlayer player, ToolRecipe.Material material, ResourceTask.Product product, OreKind ore, int amount) {
        if (!canControl(player) || collecting() || orders.active != null || amount < 1 || amount > 640
                || isPassenger() || isLeashed()) return false;
        work(new ResourceTask(player, this, backpack, material, product, ore, amount));
        orders.note = WorkNote.IDLE;
        player.sendSystemMessage(Component.translatable("nilo.plan_start", OreKind.HORIZONTAL, OreKind.VERTICAL));
        return true;
    }

    boolean runEngine(ServerPlayer player, WorkNote doneNote, Function<PlayerEngineController, Task> factory) {
        return runEngine(player, ignored -> doneNote, factory);
    }

    boolean runEngine(ServerPlayer player, Function<ServerPlayer, WorkNote> completion,
                      Function<PlayerEngineController, Task> factory) {
        if (!canControl(player) || collecting() || orders.active != null || isPassenger() || isLeashed()) return false;
        work(new EngineTask(player, this, backpack, completion, factory));
        orders.note = WorkNote.IDLE;
        return true;
    }

    boolean runAutonomous(ServerPlayer player, AutonomousGather mission) {
        if (!canControl(player) || collecting() || orders.active != null || isPassenger() || isLeashed()) return false;
        work(new EngineTask(this, backpack, mission, 0));
        return true;
    }

    void setEngineDefend(boolean enabled) {
        if (task instanceof EngineTask engineTask) engineTask.setDefend(enabled);
    }

    EngineTask.Observation engineObservation() {
        return task instanceof EngineTask engine ? engine.observation() : null;
    }

    public String engineStatus() {
        return task instanceof EngineTask engineTask ? engineTask.statusSummary() : null;
    }

    public boolean hasPausedAutonomous() {
        return pausedAutonomous != null;
    }

    public List<String> engineHistory() {
        return List.copyOf(engineHistory);
    }

    public List<String> engineNextSteps() {
        if (task instanceof EngineTask engineTask) {
            return engineTask.nextSteps();
        }
        if (pausedAutonomous != null) {
            List<String> steps = new ArrayList<>();
            steps.add("Aguardando comida ou animais próximos para retomar (" + orders.note.name() + ")");
            var mission = AutonomousGather.load(pausedAutonomous, this);
            if (mission != null && mission.enchantDiamondKit()) {
                steps.addAll(new EnchantDiamondKit(this).plannedNextSteps());
            }
            return steps;
        }
        return List.of();
    }

    public String engineRouteSummary() {
        return task instanceof EngineTask engineTask ? engineTask.routeSummary() : "sem rota";
    }

    public List<BlockPos> engineRouteNodes() {
        return task instanceof EngineTask engineTask ? engineTask.routeNodes() : List.of();
    }

    void recordHistory(String event) {
        if (event == null || event.isBlank()) return;
        if (!engineHistory.isEmpty() && engineHistory.peekLast().endsWith("] " + event)) return;
        int sec = Math.max(0, tickCount / 20);
        String stamp = String.format("[%02d:%02d] %s", sec / 60, sec % 60, event);
        engineHistory.addLast(stamp);
        while (engineHistory.size() > MAX_HISTORY) engineHistory.removeFirst();
    }

    public boolean toggleRouteViewer(ServerPlayer viewer, Boolean enabled) {
        UUID id = viewer.getUUID();
        boolean next = enabled == null ? !routeViewers.contains(id) : enabled;
        if (next) routeViewers.add(id);
        else routeViewers.remove(id);
        return next;
    }

    public void sendTelemetryChat(ServerPlayer viewer) {
        int hp = (int) Math.ceil(getHealth());
        int maxHp = (int) Math.ceil(getMaxHealth());
        int food = engineHunger.getFoodLevel();
        int airPct = getMaxAirSupply() <= 0 ? 100 : Math.clamp((getAirSupply() * 100) / getMaxAirSupply(), 0, 100);
        viewer.sendSystemMessage(Component.literal("══ Nilo • Painel ao vivo ══").withStyle(ChatFormatting.GOLD));
        viewer.sendSystemMessage(Component.literal(
                "Vida: " + hp + "/" + maxHp
                        + "  |  Fome: " + food + "/20"
                        + "  |  Armadura: " + getArmorValue()
                        + "  |  Ar: " + airPct + "%"
                        + "  |  XP: nv " + experienceLevel())
                .withStyle(ChatFormatting.YELLOW));
        viewer.sendSystemMessage(Component.literal("Posição: " + blockPosition().toShortString()
                + "  |  Rota: " + engineRouteSummary()
                + "  |  Rota 3D: " + (routeViewers.contains(viewer.getUUID()) ? "ligada" : "desligada"))
                .withStyle(ChatFormatting.AQUA));
        var hist = engineHistory();
        viewer.sendSystemMessage(Component.literal("Histórico recente (" + hist.size() + "):").withStyle(ChatFormatting.GREEN));
        if (hist.isEmpty()) {
            viewer.sendSystemMessage(Component.literal("  (sem marcos registrados ainda)").withStyle(ChatFormatting.GRAY));
        } else {
            int from = Math.max(0, hist.size() - 8);
            for (int i = from; i < hist.size(); i++) {
                viewer.sendSystemMessage(Component.literal("  • " + hist.get(i)).withStyle(ChatFormatting.GRAY));
            }
        }
        var next = engineNextSteps();
        viewer.sendSystemMessage(Component.literal("Próximos passos:").withStyle(ChatFormatting.LIGHT_PURPLE));
        if (next.isEmpty()) {
            viewer.sendSystemMessage(Component.literal("  (nenhum objetivo pendente)").withStyle(ChatFormatting.GRAY));
        } else {
            int limit = Math.min(next.size(), 5);
            for (int i = 0; i < limit; i++) {
                viewer.sendSystemMessage(Component.literal("  " + (i + 1) + ". " + next.get(i)).withStyle(ChatFormatting.WHITE));
            }
        }
    }

    void pauseForNeedFood(EngineTask engine) {
        trace.event(this, "pausa por comida");
        pausedAutonomous = engine.saveAutonomous();
        stopWork();
        brain.order(Order.STAY);
        orders.note = WorkNote.NEED_FOOD;
        recordHistory("Pausado: sem comida (aguardando comida/animais para retomar)");
    }

    private boolean hasRecoverableFood(ServerLevel level) {
        if (engineHunger.getFoodLevel() >= 14 && getHealth() > 8.0F) return true;
        for (int i = 0; i < backpack.getContainerSize(); i++) {
            if (FoodHelper.canRecoverWith(backpack.getItem(i))) return true;
        }
        AABB itemBox = new AABB(blockPosition()).inflate(24.0);
        for (ItemEntity item : level.getEntitiesOfClass(ItemEntity.class, itemBox, Entity::isAlive)) {
            if (FoodHelper.canRecoverWith(item.getItem())) return true;
        }
        AABB animalBox = new AABB(blockPosition()).inflate(32.0);
        return !level.getEntitiesOfClass(net.minecraft.world.entity.LivingEntity.class, animalBox, entity ->
                entity.isAlive() && !entity.isBaby()
                        && (entity instanceof Cow || entity instanceof Pig || entity instanceof Sheep
                        || entity instanceof Chicken || entity instanceof Rabbit)).isEmpty();
    }

    private void sendRouteParticles(ServerLevel level) {
        if (routeViewers.isEmpty() || !(task instanceof EngineTask engine)) return;
        List<BlockPos> nodes = engine.routeNodes();
        if (nodes.isEmpty()) return;
        var server = level.getServer();
        BlockPos destination = engine.routeDestination();
        routeViewers.removeIf(uuid -> {
            ServerPlayer viewer = server.getPlayerList().getPlayer(uuid);
            if (viewer == null || !viewer.isAlive()) return true;
            if (viewer.level() != level) return false;
            for (BlockPos p : nodes) {
                var particle = p.equals(destination) ? ROUTE_DEST_PARTICLE : ROUTE_STEP_PARTICLE;
                viewer.connection.send(new ClientboundLevelParticlesPacket(
                        particle, false,
                        p.getX() + 0.5, p.getY() + 0.25, p.getZ() + 0.5,
                        0.0F, 0.0F, 0.0F, 0.0F, 1));
            }
            return false;
        });
    }
    int gathered() { return task == null ? 0 : task.gathered(); }
    int goal() { return task == null ? 0 : task.goal(); }
    public boolean hasWorkTicket() { return workChunks.active(); }
    String activity() {
        if (rejoining) return "returning";
        if (task == null) return order() == Order.FOLLOW ? "following" : "waiting";
        if (gatheringForKit()) return "working_kit";
        if (orders.unloading) return "storing";
        return task.activity();
    }

    boolean gatheringForKit() { return task instanceof WoodcutTask cut && cut.forKit(); }

    // A cópia só existe para desenhar a ferramenta. A pilha real fica na mochila.
    void showAxe(ItemStack stack) {
        entityData.set(WORK_TOOL, stack);
    }

    @Override
    public ItemStack getItemBySlot(EquipmentSlot slot) {
        if (level().isClientSide) {
            if (slot == EquipmentSlot.MAINHAND) {
                var tool = entityData.get(WORK_TOOL);
                if (!tool.isEmpty()) return tool;
            }
            return super.getItemBySlot(slot);
        }
        if (slot == EquipmentSlot.OFFHAND) {
            return engineInventory.offHand.get(0);
        }
        if (slot.getType() == EquipmentSlot.Type.HUMANOID_ARMOR) {
            return engineInventory.armor.get(slot.getIndex());
        }
        if (slot == EquipmentSlot.MAINHAND && task instanceof EngineTask) {
            return engineInventory.getMainHandStack();
        }
        return super.getItemBySlot(slot);
    }

    @Override
    public void setItemSlot(EquipmentSlot slot, ItemStack stack) {
        if (level().isClientSide) {
            super.setItemSlot(slot, stack);
            return;
        }
        ItemStack safe = stack == null ? ItemStack.EMPTY : stack;
        if (slot == EquipmentSlot.OFFHAND) {
            engineInventory.offHand.set(0, safe);
            engineInventory.setChanged();
            return;
        }
        if (slot.getType() == EquipmentSlot.Type.HUMANOID_ARMOR) {
            engineInventory.armor.set(slot.getIndex(), safe);
            engineInventory.setChanged();
            return;
        }
        if (slot == EquipmentSlot.MAINHAND && task instanceof EngineTask) {
            engineInventory.main.set(engineInventory.selectedSlot, safe);
            engineInventory.setChanged();
            return;
        }
        super.setItemSlot(slot, safe);
    }

    @Override
    public ItemStack eat(Level level, ItemStack food, FoodProperties foodProperties) {
        if (!level.isClientSide && foodProperties != null) {
            engineHunger.eat(foodProperties);
            playSound(SoundEvents.PLAYER_BURP, 0.5F, level.random.nextFloat() * 0.1F + 0.9F);
        }
        return super.eat(level, food, foodProperties);
    }

    @Override
    protected void completeUsingItem() {
        InteractionHand hand = getUsedItemHand();
        ItemStack before = getUseItem();
        boolean drinkablePotion = before.getItem() instanceof PotionItem
                && !(before.getItem() instanceof ThrowablePotionItem);
        super.completeUsingItem();
        if (!level().isClientSide && drinkablePotion && before == getItemInHand(hand) && !before.isEmpty()) {
            before.shrink(1);
            ItemStack bottle = new ItemStack(Items.GLASS_BOTTLE);
            if (before.isEmpty()) {
                setItemInHand(hand, bottle);
            } else if (!engineInventory.insertStack(bottle)) {
                spawnAtLocation(bottle);
            }
            if (task instanceof EngineTask activeEngine) {
                activeEngine.syncFromEngine();
            }
        }
    }

    @Override
    public void hurtCurrentlyUsedShield(float damage) {
        if (damage < 3.0F || !this.useItem.is(Items.SHIELD)) return;
        InteractionHand hand = getUsedItemHand();
        EquipmentSlot slot = hand == InteractionHand.MAIN_HAND ? EquipmentSlot.MAINHAND : EquipmentSlot.OFFHAND;
        this.useItem.hurtAndBreak(1 + Mth.floor(damage), this, slot);
        if (this.useItem.isEmpty()) {
            setItemInHand(hand, ItemStack.EMPTY);
            stopUsingItem();
            playSound(SoundEvents.SHIELD_BREAK, 0.8F, 0.8F + level().random.nextFloat() * 0.4F);
        }
    }

    @Override
    public void hurtArmor(DamageSource source, float damage) {
        if (!level().isClientSide) {
            engineInventory.damageArmor(source, damage, LivingEntityInventory.ARMOR_SLOTS);
        }
    }

    @Override
    public boolean hurt(DamageSource source, float amount) {
        float before = getHealth();
        boolean track = !level().isClientSide && task instanceof EngineTask;
        DamageSource prevSource = pendingHurtSource;
        float prevBefore = pendingHurtBefore;
        float prevAmount = pendingHurtAmount;
        boolean prevLogged = pendingHurtLogged;
        if (track) {
            pendingHurtSource = source;
            pendingHurtBefore = before;
            pendingHurtAmount = amount;
            pendingHurtLogged = false;
        }
        try {
            boolean hit = super.hurt(source, amount);
            if (hit && track && !pendingHurtLogged) {
                trace.damage(this, source, before, amount, isDeadOrDying());
                pendingHurtLogged = true;
                engineHunger.addExhaustion(0.1F);
            }
            return hit;
        } finally {
            pendingHurtSource = prevSource;
            pendingHurtBefore = prevBefore;
            pendingHurtAmount = prevAmount;
            pendingHurtLogged = prevLogged;
        }
    }

    @Override
    public boolean doHurtTarget(Entity target) {
        boolean hit = super.doHurtTarget(target);
        if (hit && !level().isClientSide && task instanceof EngineTask) {
            attackStrengthTicker = 0;
            engineHunger.addExhaustion(0.1F);
            ItemStack weapon = getMainHandItem();
            if (!weapon.isEmpty() && weapon.isDamageableItem()) {
                weapon.hurtAndBreak(1, this, EquipmentSlot.MAINHAND);
            }
        }
        return hit;
    }

    private void tickEngineExhaustion() {
        Vec3 now = position();
        if (lastExhaustionPos != null) {
            double dx = now.x - lastExhaustionPos.x;
            double dy = now.y - lastExhaustionPos.y;
            double dz = now.z - lastExhaustionPos.z;
            int cm = Math.round(Mth.sqrt((float) (dx * dx + dy * dy + dz * dz)) * 100.0F);
            if (cm > 0) {
                if (isSwimming() || isUnderWater() || isInWater()) {
                    engineHunger.addExhaustion(0.01F * cm * 0.01F);
                } else if (onGround() && isSprinting()) {
                    engineHunger.addExhaustion(0.1F * cm * 0.01F);
                }
            }
        }
        lastExhaustionPos = now;
        boolean ground = onGround();
        if (wasOnGroundForExhaustion && !ground && getDeltaMovement().y > 0.0) {
            engineHunger.addExhaustion(isSprinting() ? 0.2F : 0.05F);
        }
        wasOnGroundForExhaustion = ground;
    }

    WoodOrder woodOrder() { return orders.active; }

    ServerPlayer engineOwner(ServerLevel level) {
        if (level.getPlayerByUUID(owner) instanceof ServerPlayer actor && !actor.isRemoved()) return actor;
        var actor = level.getServer().getPlayerList().getPlayer(owner);
        return actor != null && !actor.isRemoved() ? actor : null;
    }

    ServerPlayer offlinePermissionContext(ServerLevel level) {
        var profile = new com.mojang.authlib.GameProfile(owner, "NiloOffline");
        var fake = net.fabricmc.fabric.api.entity.FakePlayer.get(level, profile);
        fake.setPos(getX(), getY(), getZ());
        return fake;
    }

    boolean canControl(Player player) {
        return isAlive() && !isRemoved() && player.isAlive() && !player.isSpectator()
                && belongsTo(player) && level() == player.level();
    }

    boolean openControls(Player player) {
        if (!canControl(player)) return false;
        return player.openMenu(new SimpleMenuProvider((id, inventory, user) ->
                new NiloMenu(id, inventory, this, backpack), getDisplayName())).isPresent();
    }

    void cancelOrder(Player player) {
        if (!canControl(player)) return;
        preview = null;
        order(Order.STAY);
        orders.finish(WorkNote.CANCELLED);
        player.sendSystemMessage(Component.translatable("nilo.cancelled"));
    }

    void work(CompanionTask next) {
        clearWork();
        pausedAutonomous = null;
        orders.resumeOnLogin = false;
        brain.order(Order.FOLLOW);
        preview = null;
        orders.note = WorkNote.IDLE;
        task = next;
    }

    void leaveWorld(ServerPlayer player) {
        invalidateDecision();
        if (pendingAutonomous != null || task instanceof EngineTask engine && engine.autonomous()) return;
        if (returning) {
            stopWork();
            return;
        }
        if (!collecting()) return;
        boolean resume = player.level() == level() && orders.active != null && collecting() && player.server.isSingleplayerOwner(player.getGameProfile());
        order(Order.STAY);
        orders.resumeOnLogin = resume;
    }

    boolean resumeOnLogin(ServerPlayer player) {
        if (!orders.resumeOnLogin || !player.server.isSingleplayerOwner(player.getGameProfile())) return false;
        orders.resumeOnLogin = false;
        var result = wood.resumeWood(player);
        if (result != ActionResult.STARTED) player.sendSystemMessage(Component.translatable(result.key));
        return true;
    }

    private void stopWork() {
        workChunks.release();
        clearWork();
    }

    private void clearWork() {
        invalidateDecision();
        pendingAutonomous = null;
        rejoining = false;
        if (returning) journeyHome.reset(this);
        returning = false;
        if (task != null) {
            task.stop();
            task = null;
            engineInteraction.setDiagnosticListener(null);
        }
        getNavigation().stop();
        setSprinting(false);
    }

    void order(Order next) {
        if (collecting()) orders.note = WorkNote.PAUSED;
        pausedAutonomous = null;
        orders.resumeOnLogin = false;
        stopWork();
        brain.order(next);
    }

    void returnToOwner() {
        // Manter a região ativa entre a tarefa e o primeiro passo do retorno remoto.
        var player = owner == null ? null : level().getPlayerByUUID(owner);
        if (player != null && distanceToSqr(player) > 144) clearWork();
        else stopWork();
        brain.returnToOwner();
        returning = true;
        rejoining = player != null && distanceToSqr(player) > 9;
    }

    void toggle(Player player) {
        if (!belongsTo(player)) return;
        order(order() == Order.FOLLOW ? Order.STAY : Order.FOLLOW);
        player.sendSystemMessage(Component.translatable(order() == Order.FOLLOW ? "nilo.follow" : "nilo.stay"));
        playSound(SoundEvents.ALLAY_ITEM_GIVEN, 0.5f, order() == Order.FOLLOW ? 1.2f : 0.8f);
    }

    @Override
    public void tick() {
        if (!level().isClientSide && isAlive() && pendingAutonomous != null) {
            var saved = pendingAutonomous;
            pendingAutonomous = null;
            var mission = AutonomousGather.load(saved, this);
            if (owner != null && mission != null) {
                work(new EngineTask(this, backpack, mission, saved.getInt("ActiveTicks")));
            }
        }
        if (!level().isClientSide && isAlive() && !isDeadOrDying() && !collecting() && owner != null
                && pausedAutonomous != null && orders.note == WorkNote.NEED_FOOD && tickCount % 40 == 0
                && level() instanceof ServerLevel serverLevel && hasRecoverableFood(serverLevel)) {
            var saved = pausedAutonomous;
            pausedAutonomous = null;
            var mission = AutonomousGather.load(saved, this);
            if (mission != null) {
                recordHistory("Comida/animais disponíveis — retomando missão");
                work(new EngineTask(this, backpack, mission, saved.getInt("ActiveTicks")));
            }
        }
        if (!level().isClientSide && isAlive() && !isDeadOrDying() && owner != null && level() instanceof ServerLevel serverLevel
                && task instanceof EngineTask engineTask) {
            engineInventory.updateItems();
            attackStrengthTicker++;
            if (tickCount % 10 == 0) NiloBonds.of(serverLevel.getServer()).track(owner, this);
            workChunks.follow(serverLevel, this);
            long tickStart = System.nanoTime();
            engineTask.tick(engineOwner(serverLevel));
            trace.measure(System.nanoTime() - tickStart);
            if (tickCount % 10 == 0) sendRouteParticles(serverLevel);
            if (task instanceof EngineTask activeEngine) {
                if (activeEngine.suspended()) {
                    setSpeed(0.0F);
                    this.zza = 0.0F;
                    this.xxa = 0.0F;
                } else {
                    float forward = this.zza;
                    setSpeed((float) getAttributeValue(Attributes.MOVEMENT_SPEED));
                    this.zza = forward;
                }
            }
        }
        if (!level().isClientSide && level() instanceof ServerLevel serverLevel) {
            NiloAmbientSpawns.tick(serverLevel, this);
        }
        super.tick();
        if (!level().isClientSide) {
            if (isAlive() && !isDeadOrDying() && task instanceof EngineTask activeEngine) {
                tickEngineExhaustion();
                engineHunger.update(this);
                activeEngine.syncFromEngine();
            } else {
                lastExhaustionPos = null;
                wasOnGroundForExhaustion = onGround();
            }
        }
        // A navegação local assume a 12 blocos. A indicação fica até o reencontro.
        if (rejoining) {
            var ownerPlayer = level().getPlayerByUUID(owner);
            if (ownerPlayer == null || !ownerPlayer.isAlive() || ownerPlayer.isSpectator()
                    || isPassenger() || distanceToSqr(ownerPlayer) <= 9) rejoining = false;
        }
    }

    @Override
    public void aiStep() {
        super.aiStep();
        if (task instanceof EngineTask engineTask) {
            this.yHeadRot = this.getYRot();
            if (!level().isClientSide && isAlive() && !isDeadOrDying()) {
                pickupEngineItems(engineTask);
                pickupExperience();
            }
        }
    }

    int experienceLevel() {
        int points = experiencePoints;
        int level = 0;
        while (points >= experienceForNextLevel(level)) {
            points -= experienceForNextLevel(level++);
        }
        return level;
    }

    private static int experienceForNextLevel(int level) {
        return level >= 30 ? 112 + (level - 30) * 9 : level >= 15 ? 37 + (level - 15) * 5 : 7 + level * 2;
    }

    boolean spendExperienceLevels(int levels) {
        int current = experienceLevel();
        if (levels <= 0 || current < levels) return false;
        int target = current - levels;
        int intoLevel = experiencePoints;
        for (int i = 0; i < current; i++) intoLevel -= experienceForNextLevel(i);
        int targetPoints = 0;
        for (int i = 0; i < target; i++) targetPoints += experienceForNextLevel(i);
        experiencePoints = targetPoints + intoLevel * experienceForNextLevel(target) / experienceForNextLevel(current);
        return true;
    }

    private void pickupExperience() {
        if (experiencePickupDelay > 0) {
            experiencePickupDelay--;
            return;
        }
        for (var orb : level().getEntitiesOfClass(net.minecraft.world.entity.ExperienceOrb.class,
                getBoundingBox().inflate(1.0, 1.0, 1.0), net.minecraft.world.entity.Entity::isAlive)) {
            var access = (br.com.joaovt.nilo.mixin.ExperienceOrbAccess) orb;
            int count = access.nilo$getCount();
            if (count <= 0) continue;
            if (count == 1) orb.discard();
            else access.nilo$setCount(count - 1);
            experiencePoints = (int) Math.min(1_000_000, (long) experiencePoints + orb.getValue());
            experiencePickupDelay = 2;
            playSound(SoundEvents.EXPERIENCE_ORB_PICKUP, 0.15F, 1.0F);
            break;
        }
    }

    private void pickupEngineItems(EngineTask engineTask) {
        if (!level().getGameRules().getBoolean(net.minecraft.world.level.GameRules.RULE_MOBGRIEFING)) return;
        // A coleta passiva também roda enquanto o motor está suspenso.
        engineTask.syncToEngine();
        boolean full = engineInventory.getEmptySlot() < 0;
        boolean picked = false;
        for (var item : level().getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class,
                getBoundingBox().inflate(2.0, 1.0, 2.0))) {
            if (item.isRemoved() || item.getItem().isEmpty() || item.hasPickUpDelay()) continue;
            ItemStack stack = item.getItem();
            if (full && !canMergeIntoEngineBag(stack)) continue;
            int count = stack.getCount();
            var pickedItem = stack.getItem();
            boolean inserted = engineInventory.insertStack(stack);
            int taken = count - stack.getCount();
            if (taken > 0) {
                take(item, taken);
                String itemId = net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(pickedItem).toString();
                int after = 0;
                for (ItemStack held : engineInventory.main) {
                    if (!held.isEmpty() && held.is(pickedItem)) after += held.getCount();
                }
                trace.event(this, "coleta",
                        "item=" + itemId + " qtd=+" + taken
                                + " pos=(" + item.blockPosition().toShortString() + ")"
                                + " saldoDepois=" + after,
                        "-");
            }
            if (stack.isEmpty()) item.discard();
            if (inserted || taken > 0) {
                picked = true;
            }
        }
        if (picked) {
            engineTask.syncFromEngine();
        }
    }

    private boolean canMergeIntoEngineBag(ItemStack stack) {
        for (ItemStack held : engineInventory.main) {
            if (!held.isEmpty() && held.getCount() < held.getMaxStackSize()
                    && ItemStack.isSameItemSameComponents(held, stack)) {
                return true;
            }
        }
        return false;
    }

    @Override
    protected void customServerAiStep() {
        super.customServerAiStep();
        if (owner == null || !(level() instanceof ServerLevel level)) return;
        if (task instanceof EngineTask) return;
        if (nextMeal > 0) nextMeal--;
        if (tickCount % 10 == 0) {
            NiloBonds.of(level.getServer()).track(owner, this);
            if (nextMeal == 0 && pausedAutonomous == null
                    && CompanionBrain.needsMeal(getHealth(), getMaxHealth())) eatBread();
        }
        if (task != null) {
            workChunks.follow(level, this);
            task.tick(level.getPlayerByUUID(owner) instanceof ServerPlayer actor ? actor : null);
            return;
        }
        if (!returning && tickCount % 10 != 0) return;
        Player player = level.getPlayerByUUID(owner);
        boolean available = player != null && player.isAlive() && !player.isSpectator() && !isPassenger();
        double distance = available ? distanceToSqr(player) : 0;
        if (returning) {
            if (available && distance > 12 * 12) {
                workChunks.follow(level, this);
                var state = journeyHome.toward(level, this, player.blockPosition(), 3);
                if (state == Travel.Result.WALKING) return;
                if (state == Travel.Result.BLOCKED) {
                    WorkNote completedNote = orders.note;
                    order(Order.STAY);
                    if (completedNote == WorkNote.IDLE || completedNote == WorkNote.PAUSED || completedNote == WorkNote.BLOCKED) {
                        orders.note = WorkNote.BLOCKED;
                    } else {
                        orders.note = completedNote;
                    }
                    player.sendSystemMessage(Component.translatable("nilo.blocked"));
                    return;
                }
            }
            returning = false;
            journeyHome.reset(this);
            workChunks.release();
        }
        if (available && order() == Order.FOLLOW && orders.active == null && player instanceof ServerPlayer owner) {
            var result = wood.nextQueued(owner);
            if (result == ActionResult.STARTED || result == ActionResult.STOCK) return;
            if (result != ActionResult.NO_ORDER) owner.sendSystemMessage(Component.translatable(result.key));
        }
        if (available && defend && order() == Order.FOLLOW && player instanceof ServerPlayer owner
                && defense.act(this, owner)) return;
        var action = brain.step(available, distance, getX(), getY(), getZ());
        setSprinting(action == CompanionBrain.Action.RUN);
        switch (action) {
            case WAIT -> getNavigation().stop();
            case BLOCKED -> {
                rejoining = false;
                getNavigation().stop();
                if (orders.note == WorkNote.IDLE || orders.note == WorkNote.PAUSED) {
                    player.sendSystemMessage(Component.translatable("nilo.blocked"));
                    orders.note = WorkNote.BLOCKED;
                }
            }
            case WALK, RUN -> {
                if (!getNavigation().moveTo(player, 1.0)) getNavigation().stop();
            }
        }
    }

    // Só o pão deixado na mochila pode ser consumido. Nunca vasculhe baús ou o jogador.
    private void eatBread() {
        for (int i = 0; i < backpack.getContainerSize(); ++i) {
            ItemStack food = backpack.getItem(i);
            if (food.getItem() != Items.BREAD || !food.getComponentsPatch().isEmpty()) continue;
            backpack.removeItem(i, 1);
            heal(4f);
            nextMeal = 200;
            playSound(SoundEvents.GENERIC_EAT, 0.7f, 1f);
            return;
        }
    }

    @Override
    protected InteractionResult mobInteract(Player player, InteractionHand hand) {
        if (!player.getItemInHand(hand).isEmpty()) return InteractionResult.PASS;
        if (level().isClientSide) return InteractionResult.SUCCESS;
        if (!belongsTo(player) || player.isSpectator()) {
            player.displayClientMessage(Component.translatable("nilo.not_owner"), true);
            return InteractionResult.FAIL;
        }
        if (player.isShiftKeyDown()) {
            toggle(player);
        } else {
            openControls(player);
        }
        return InteractionResult.SUCCESS;
    }

    @Override
    public void die(DamageSource source) {
        if (!level().isClientSide) {
            if (pendingHurtSource == source && !pendingHurtLogged && task instanceof EngineTask) {
                trace.damage(this, source, pendingHurtBefore, pendingHurtAmount, true);
                pendingHurtLogged = true;
                engineHunger.addExhaustion(0.1F);
            }
            if (task instanceof EngineTask || pausedAutonomous != null
                    || !trace.recent(level().getGameTime()).isEmpty()) {
                String origin = source.getEntity() == null
                        ? "-" : source.getEntity().getType().getDescriptionId();
                String cause = source.getMsgId() + " origem=" + origin;
                String inventoryFinal = MissionTrace.inventorySummary(this, task instanceof EngineTask);
                trace.event(this, "morte", "morte=" + cause, origin);
                trace.recordMilestone(level().getGameTime(), trace.activeTick(), "morte", cause);
                trace.recordDeath(owner, getId(), getUUID(), level().getGameTime(), cause, inventoryFinal);
                trace.dump(this, "morte");
            }
            pausedAutonomous = null;
            stopWork();
        }
        super.die(source);
    }

    @Override
    protected void dropEquipment() {
        Containers.dropContents(level(), this, backpack);
        backpack.clearContent();
        for (ItemStack stack : engineInventory.armor) {
            if (!stack.isEmpty()) Containers.dropItemStack(level(), getX(), getY(), getZ(), stack.copy());
        }
        for (ItemStack stack : engineInventory.offHand) {
            if (!stack.isEmpty()) Containers.dropItemStack(level(), getX(), getY(), getZ(), stack.copy());
        }
        engineInventory.main.replaceAll(ignored -> ItemStack.EMPTY);
        engineInventory.armor.replaceAll(ignored -> ItemStack.EMPTY);
        engineInventory.offHand.replaceAll(ignored -> ItemStack.EMPTY);
        engineInventory.setChanged();
        if (experiencePoints > 0 && level() instanceof ServerLevel serverLevel) {
            net.minecraft.world.entity.ExperienceOrb.award(serverLevel, position(), experiencePoints);
            experiencePoints = 0;
        }
    }

    // ENTITY_UNLOAD pode ser emitido antes de getRemovalReason() ficar disponível.
    // A ordem serializada e o vínculo persistem conforme as regras da entidade.
    public void onServerUnload(ServerLevel level) {
        if (task != null || returning) order(Order.STAY);
        engineInteraction.setDiagnosticListener(null);
        updateBond(level);
    }

    public void updateBond(ServerLevel level) {
        if (owner == null) return;
        if (getRemovalReason() != null && (task != null || returning)) order(Order.STAY);
        if (getRemovalReason() != null) engineInteraction.setDiagnosticListener(null);
        NiloBonds bonds = NiloBonds.of(level.getServer());
        if (getRemovalReason() != null && getRemovalReason().shouldDestroy()) {
            bonds.release(owner, getUUID());
        } else if (getRemovalReason() != RemovalReason.CHANGED_DIMENSION) {
            bonds.track(owner, this);
        }
    }

    @Override
    public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        if (owner != null) tag.putUUID("NiloOwner", owner);
        tag.putString("NiloSkin", skin().key());
        tag.putString("NiloOrder", (collecting() ? Order.STAY : order()).name());
        tag.putInt("NiloFuel", heat);
        tag.putInt("NiloMealCooldown", nextMeal);
        tag.putBoolean("NiloDefend", defend);
        tag.putBoolean("NiloEngineLights", engineLights);
        tag.putBoolean("NiloEngineOre", engineOre);
        tag.putBoolean("NiloEnginePickaxeEconomy", enginePickaxeEconomy);
        if (task instanceof EngineTask engine && engine.autonomous()) {
            tag.put("NiloAutonomous", engine.saveAutonomous());
        } else if (pendingAutonomous != null) {
            tag.put("NiloAutonomous", pendingAutonomous.copy());
        }
        if (pausedAutonomous != null) {
            tag.put("NiloPausedAutonomous", pausedAutonomous.copy());
        }
        if (garden != null && garden.level() == level()) {
            tag.putLong("NiloGarden", garden.center().asLong());
            tag.putString("NiloGardenWorld", level().dimension().location().toString());
        }
        tag.putString("NiloLastLocation", lastLocation);
        home.save(tag);
        orders.save(tag, collecting() && level() instanceof ServerLevel serverLevel
                && serverLevel.getServer().isSingleplayer());
        tag.put("NiloBackpack", ContainerHelper.saveAllItems(new CompoundTag(), backpack.getItems(), registryAccess()));
        tag.put("NiloArmor", ContainerHelper.saveAllItems(new CompoundTag(), engineInventory.armor, registryAccess()));
        tag.put("NiloOffhand", ContainerHelper.saveAllItems(new CompoundTag(), engineInventory.offHand, registryAccess()));
        CompoundTag hungerTag = new CompoundTag();
        engineHunger.writeNbt(hungerTag);
        tag.put("NiloHunger", hungerTag);
        tag.putInt("NiloExperience", experiencePoints);
    }

    @Override
    public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        owner = tag.hasUUID("NiloOwner") ? tag.getUUID("NiloOwner") : null;
        skin(NiloSkin.read(tag.getString("NiloSkin")));
        order(Order.read(tag.getString("NiloOrder")));
        preview = garden = null;
        if (level() instanceof ServerLevel current && tag.contains("NiloGarden", net.minecraft.nbt.Tag.TAG_LONG)
                && current.dimension().location().toString().equals(tag.getString("NiloGardenWorld"))) {
            garden = Site.garden(current, net.minecraft.core.BlockPos.of(tag.getLong("NiloGarden")));
        }
        defend = !tag.contains("NiloDefend") || tag.getBoolean("NiloDefend");
        engineLights = tag.getBoolean("NiloEngineLights");
        engineOre = tag.getBoolean("NiloEngineOre");
        enginePickaxeEconomy = !tag.contains("NiloEnginePickaxeEconomy") || tag.getBoolean("NiloEnginePickaxeEconomy");
        lastLocation = tag.getString("NiloLastLocation");
        home.load(tag);
        orders.load(tag);
        var mission = tag.getCompound("NiloAutonomous");
        if (owner != null && AutonomousGather.load(mission, this) != null) pendingAutonomous = mission.copy();
        var pausedMission = tag.getCompound("NiloPausedAutonomous");
        if (owner != null && AutonomousGather.load(pausedMission, this) != null) pausedAutonomous = pausedMission.copy();
        heat = Math.clamp(tag.getInt("NiloFuel"), 0, 32000);
        nextMeal = Math.clamp(tag.getInt("NiloMealCooldown"), 0, 200);
        backpack.clearContent();
        ContainerHelper.loadAllItems(tag.getCompound("NiloBackpack"), backpack.getItems(), registryAccess());
        engineInventory.armor.replaceAll(ignored -> ItemStack.EMPTY);
        engineInventory.offHand.replaceAll(ignored -> ItemStack.EMPTY);
        if (tag.contains("NiloArmor")) {
            ContainerHelper.loadAllItems(tag.getCompound("NiloArmor"), engineInventory.armor, registryAccess());
        }
        if (tag.contains("NiloOffhand")) {
            ContainerHelper.loadAllItems(tag.getCompound("NiloOffhand"), engineInventory.offHand, registryAccess());
        }
        experiencePoints = Math.clamp(tag.getInt("NiloExperience"), 0, 1_000_000);
        if (tag.contains("NiloHunger")) {
            engineHunger.readNbt(tag.getCompound("NiloHunger"));
        }
    }
}
