package br.com.joaovt.nilo.world;

import java.util.ArrayList;
import java.util.List;
import br.com.joaovt.nilo.core.CompanionBrain.Order;
import br.com.joaovt.nilo.core.VillagePlans.Model;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CropBlock;
import net.minecraft.world.phys.shapes.CollisionContext;

/** Execução por etapas. Um novo obstáculo interrompe o serviço sem derrubar nada para abrir espaço. */
final class ProjectTask implements CompanionTask {
    private final ServerPlayer owner;
    private final NiloEntity nilo;
    private final SimpleContainer bag;
    private final Site site;
    private final List<BlockPos> crops;
    private final Travel travel = new Travel();
    private int done, ticks;

    ProjectTask(ServerPlayer owner, NiloEntity nilo, SimpleContainer bag, Site site, boolean harvest) {
        this.owner = owner;
        this.nilo = nilo;
        this.bag = bag;
        this.site = site;
        crops = harvest ? new ArrayList<>() : null;
        if (harvest) {
            for (var step : site.steps()) {
                var pos = site.position(step);
                if (mature(pos)) crops.add(pos);
            }
        }
    }

    public void stop() { travel.reset(nilo); }
    public int goal() { return crops == null ? site.steps().size() : crops.size(); }
    public int gathered() { return done; }
    public String activity() { return crops == null ? "building" : "harvesting"; }

    private void finish(WorkNote reason) {
        if (!nilo.workingOn(this)) return;
        nilo.returnToOwner();
        nilo.orders.note = reason;
        owner.sendSystemMessage(Component.translatable(reason.key()));
    }

    public void tick(ServerPlayer player) {
        if (player != owner || !nilo.canControl(owner) || site.level() != owner.level() || nilo.isPassenger()
                || nilo.isLeashed() || !TreeFelling.allowed(site.level(), owner)) {
            nilo.order(Order.STAY);
            return;
        }
        if (++ticks > 3000) { finish(WorkNote.TIMEOUT); return; }
        if (done >= goal()) {
            if (crops == null && site.model() == Model.GARDEN) nilo.garden = Site.garden(site.level(), site.center());
            finish(crops == null ? WorkNote.BUILT : done == 0 ? WorkNote.NOT_RIPE : WorkNote.HARVESTED);
            return;
        }
        var pos = crops == null ? site.position(site.steps().get(done)) : crops.get(done);
        switch (travel.toward(site.level(), nilo, pos, 2.95)) {
            case WALKING -> { return; }
            case BLOCKED -> { finish(WorkNote.NO_PATH); return; }
            case ARRIVED -> {}
        }
        if (ticks % 6 != 0) return;
        if (!site.level().mayInteract(owner, pos) || !site.level().getWorldBorder().isWithinBounds(pos)) {
            finish(WorkNote.DENIED);
            return;
        }
        var result = crops == null ? place(pos) : harvest(pos);
        if (result != WorkNote.IDLE) { finish(result); return; }
        nilo.swing(InteractionHand.MAIN_HAND, true);
        done++;
    }

    private WorkNote place(BlockPos pos) {
        var level = site.level();
        var part = site.steps().get(done).part();
        var state = Site.state(part);
        if (!site.canPlace(owner, pos) || !state.canSurvive(level, pos)
                || !level.isUnobstructed(state, pos, CollisionContext.empty())) return WorkNote.OBSTACLE;
        for (int i = 0; i < bag.getContainerSize(); i++) {
            var item = bag.getItem(i);
            if (!item.is(Site.item(part)) || !BackpackCrafting.plain(item)) continue;
            if (!owner.mayUseItemAt(pos, Direction.UP, item) || !nilo.workingOn(this)) return WorkNote.DENIED;
            if (!level.setBlockAndUpdate(pos, state)) return WorkNote.OBSTACLE;
            bag.removeItem(i, 1);
            return WorkNote.IDLE;
        }
        return WorkNote.NEED_MATERIAL;
    }

    private boolean mature(BlockPos pos) {
        if (!site.level().isLoaded(pos)) return false;
        var state = site.level().getBlockState(pos);
        return state.is(Blocks.WHEAT) && ((CropBlock) Blocks.WHEAT).isMaxAge(state);
    }

    private WorkNote harvest(BlockPos pos) {
        var level = site.level();
        if (!mature(pos)) return WorkNote.IDLE;
        var wheat = level.getBlockState(pos);
        if (!nilo.breakHooks.allowed(level, owner, pos, wheat) || !nilo.workingOn(this)
                || !nilo.canControl(owner) || !TreeFelling.allowed(level, owner)
                || !level.mayInteract(owner, pos) || !mature(pos) || pos.distToCenterSqr(nilo.position()) > 9
                || !Blocks.WHEAT.defaultBlockState().canSurvive(level, pos)) return WorkNote.DENIED;
        var copy = new SimpleContainer(bag.getContainerSize());
        for (int i = 0; i < bag.getContainerSize(); ++i) copy.setItem(i, bag.getItem(i).copy());
        var drops = Block.getDrops(wheat, level, pos, null, nilo, ItemStack.EMPTY);
        boolean reserved = false;
        for (var drop : drops) {
            if (!reserved && drop.is(Items.WHEAT_SEEDS) && BackpackCrafting.plain(drop)) {
                drop.shrink(1);
                reserved = true;
            }
            if (!drop.isEmpty() && !copy.addItem(drop.copy()).isEmpty()) return WorkNote.FULL;
        }
        if (!reserved) {
            for (int i = 0; i < copy.getContainerSize(); ++i) {
                var seed = copy.getItem(i);
                if (seed.is(Items.WHEAT_SEEDS) && BackpackCrafting.plain(seed)) {
                    copy.removeItem(i, 1);
                    reserved = true;
                    break;
                }
            }
        }
        if (!reserved) return WorkNote.NEED_MATERIAL;
        if (!level.setBlockAndUpdate(pos, Blocks.WHEAT.defaultBlockState())) return WorkNote.OBSTACLE;
        for (int i = 0; i < copy.getContainerSize(); ++i) bag.setItem(i, copy.getItem(i));
        nilo.breakHooks.broken(level, owner, pos, wheat);
        return WorkNote.IDLE;
    }
}
