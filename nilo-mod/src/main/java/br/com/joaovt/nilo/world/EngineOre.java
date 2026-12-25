package br.com.joaovt.nilo.world;

import com.player2.playerengine.PlayerEngineController;
import com.player2.playerengine.chains.SingleTaskChain;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.ItemStack;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.HitResult;

final class EngineOre extends SingleTaskChain {
    private final NiloEntity nilo;
    private final boolean excavation;
    private final Map<BlockPos, Integer> failedUntil = new HashMap<>();
    private ServerPlayer owner;
    private BlockPos currentOrePos;
    private int cooldown;
    private int detoursLeft = 12;
    private int detourUntil;
    private int nextRejectSummaryTick;
    private int rejBelowFeet;
    private int rejDistance;
    private int rejNoTool;
    private int rejNoSight;
    private int rejReserve;
    private int rejNoRoom;
    private int rejPermission;
    private int rejCheckFailed;
    private int rejCooldown;
    private int rejExhausted;
    private boolean sawAnyReject;

    EngineOre(PlayerEngineController controller, NiloEntity nilo, boolean excavation) {
        super(controller.getTaskRunner());
        this.nilo = nilo;
        this.excavation = excavation;
    }

    void owner(ServerPlayer owner) { this.owner = owner; }

    @Override public boolean isActive() { return true; }

    @Override public float getPriority() {
        if (excavation || !nilo.engineOre || owner == null || !nilo.canControl(owner)
                || !controller.getUserTaskChain().isActive() || nilo.getHealth() <= 10
                || nilo.getHungerManager().getFoodLevel() <= 12 || nilo.isInWaterOrBubble()
                || nilo.isInLava() || nilo.isOnFire() || nilo.isInWall()
                || controller.getEntityTracker().getHostiles().stream().anyMatch(mob -> mob.distanceToSqr(nilo) < 64)) {
            if (mainTask != null) onTaskFinish(controller);
            return Float.NEGATIVE_INFINITY;
        }
        if (mainTask != null && !mainTask.isFinished() && !mainTask.stopped() && nilo.tickCount < detourUntil) return 51;
        if (mainTask != null) onTaskFinish(controller);
        int tick = nilo.tickCount;
        var current = controller.getUserTaskChain().getCurrentTask();
        boolean smeltingNow = current != null && current.thisOrChildSatisfies(
                task -> task instanceof com.player2.playerengine.tasks.container.SmeltInFurnaceTask);
        if (detoursLeft == 0) {
            rejExhausted++;
            sawAnyReject = true;
            flushRejectSummary(tick);
            return Float.NEGATIVE_INFINITY;
        }
        if (tick < cooldown) {
            rejCooldown++;
            return Float.NEGATIVE_INFINITY;
        }
        if (smeltingNow || !nilo.onGround() || !(nilo.level() instanceof ServerLevel level)
                || !TreeFelling.allowed(level, owner)
                || !controller.getBaritone().getPathingBehavior().isSafeToCancel()) return Float.NEGATIVE_INFINITY;
        cooldown = tick + 20;
        failedUntil.values().removeIf(until -> tick >= until);
        var at = nilo.blockPosition();
        // Recolha só o que está visível, acessível (nunca abaixo dos pés) e perto o suficiente para recuperar os drops.
        for (var pos : BlockPos.withinManhattan(at, 2, 1, 2)) {
            if (failedUntil.containsKey(pos) || !level.isLoaded(pos) || pos.equals(at.below())) continue;
            var state = level.getBlockState(pos);
            Item drop = material(state);
            if (drop == null) continue;
            if (pos.getY() < at.getY()) {
                rejBelowFeet++;
                sawAnyReject = true;
                continue;
            }
            if (Vec3.atCenterOf(pos).distanceToSqr(nilo.position()) > 6.25) {
                rejDistance++;
                sawAnyReject = true;
                continue;
            }
            if (!level.mayInteract(owner, pos)) {
                rejPermission++;
                sawAnyReject = true;
                continue;
            }
            var inventory = nilo.getLivingInventory();
            var sample = drop.getDefaultInstance();
            int stock = controller.getItemStorage().getItemCountInventoryOnly(drop);
            boolean room = inventory.getEmptySlot() >= 0 || inventory.main.stream().anyMatch(
                    stack -> ItemStack.isSameItemSameComponents(stack, sample)
                            && stack.getCount() < stack.getMaxStackSize());
            if (!room) {
                rejNoRoom++;
                sawAnyReject = true;
                continue;
            }
            if (stock >= reserve(drop)) {
                rejReserve++;
                sawAnyReject = true;
                continue;
            }
            if (inventory.main.stream().noneMatch(stack -> stack.isCorrectToolForDrops(state))) {
                rejNoTool++;
                sawAnyReject = true;
                continue;
            }
            var hit = level.clip(new ClipContext(nilo.getEyePosition(), Vec3.atCenterOf(pos),
                    ClipContext.Block.COLLIDER, ClipContext.Fluid.ANY, nilo));
            if (hit.getType() != HitResult.Type.BLOCK || !hit.getBlockPos().equals(pos)) {
                rejNoSight++;
                sawAnyReject = true;
                continue;
            }
            if (!nilo.breakHooks.allowed(level, owner, pos, state)) {
                rejPermission++;
                sawAnyReject = true;
                continue;
            }
            var mine = new EngineDig(nilo, owner, pos, pos, true);
            if (mine.check() != WorkNote.COMPLETE) {
                rejCheckFailed++;
                sawAnyReject = true;
                continue;
            }
            currentOrePos = pos.immutable();
            setTask(mine);
            detoursLeft--;
            detourUntil = tick + 100;
            flushRejectSummary(tick);
            return 51;
        }
        flushRejectSummary(tick);
        return Float.NEGATIVE_INFINITY;
    }

    private void flushRejectSummary(int tick) {
        if (!sawAnyReject || tick < nextRejectSummaryTick) return;
        nextRejectSummaryTick = tick + 200;
        StringBuilder sb = new StringBuilder("origem=EngineOre");
        if (rejBelowFeet > 0) sb.append(" altura_abaixo=").append(rejBelowFeet);
        if (rejDistance > 0) sb.append(" distancia=").append(rejDistance);
        if (rejNoTool > 0) sb.append(" sem_ferramenta=").append(rejNoTool);
        if (rejNoSight > 0) sb.append(" sem_visao=").append(rejNoSight);
        if (rejReserve > 0) sb.append(" reserva_cheia=").append(rejReserve);
        if (rejNoRoom > 0) sb.append(" sem_espaco=").append(rejNoRoom);
        if (rejPermission > 0) sb.append(" permissao=").append(rejPermission);
        if (rejCheckFailed > 0) sb.append(" check=").append(rejCheckFailed);
        if (rejCooldown > 0) sb.append(" cooldown=").append(rejCooldown);
        if (rejExhausted > 0) sb.append(" detours_esgotados=").append(rejExhausted);
        nilo.trace.event(nilo, "oportunidade_resumo", sb.toString(), "-");
        rejBelowFeet = rejDistance = rejNoTool = rejNoSight = rejReserve = rejNoRoom = 0;
        rejPermission = rejCheckFailed = rejCooldown = rejExhausted = 0;
        sawAnyReject = false;
    }

    private static Item material(BlockState state) {
        if (state.is(BlockTags.COAL_ORES)) return Items.COAL;
        if (state.is(BlockTags.IRON_ORES)) return Items.RAW_IRON;
        if (state.is(BlockTags.DIAMOND_ORES)) return Items.DIAMOND;
        if (state.is(BlockTags.GOLD_ORES)) return Items.RAW_GOLD;
        if (state.is(BlockTags.LAPIS_ORES)) return Items.LAPIS_LAZULI;
        if (state.is(BlockTags.REDSTONE_ORES)) return Items.REDSTONE;
        return null;
    }

    private static int reserve(Item item) {
        if (item == Items.DIAMOND || item == Items.RAW_GOLD) return 4;
        if (item == Items.COAL) return 8;
        return 12;
    }

    @Override protected void onTaskFinish(PlayerEngineController ignored) {
        if (mainTask instanceof EngineDig dig && currentOrePos != null && dig.result() != WorkNote.COMPLETE) {
            failedUntil.put(currentOrePos, nilo.tickCount + 1200);
        }
        currentOrePos = null;
        setTask(null);
        cooldown = nilo.tickCount + 200;
    }

    @Override public String getName() { return "Minério no caminho"; }
}
