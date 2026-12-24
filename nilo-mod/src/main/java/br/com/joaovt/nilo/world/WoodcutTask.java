package br.com.joaovt.nilo.world;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;

import br.com.joaovt.nilo.core.CompanionBrain.Order;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/** Uma única viagem. O raio é medido a partir de onde a ordem foi dada,
 * sem fazer a área de trabalho avançar de árvore em árvore. */
final class WoodcutTask implements CompanionTask {
    private final BlockBreakHooks hooks;
    static final int KIT_LIMIT = 8;
    static boolean withinRange(NiloEntity nilo, ServerPlayer player) {
        int max = nilo.settings.radius() + 16;
        return nilo.distanceToSqr(player) <= (double) max * max;
    }
    private static final int RADIUS = 16;
    private final int goal, maxTicks;
    private static final int MAX_APPROACH = 20 * 12;
    private static final int SCAN_PER_TICK = 480;
    private static final double REACH = 3.2;
    // O navegador pode parar até meio bloco antes do centro em cada eixo.
    private static final double APPROACH_REACH = REACH - Math.sqrt(0.5);
    private final boolean kit;
    private final ServerPlayer requester;
    private final ServerLevel level;
    private final NiloEntity nilo;
    private final SimpleContainer bag;
    private final BlockPos start;
    private final Iterator<BlockPos> scan;
    private final ForestSurvey survey;
    private final Travel approach = new Travel();
    private ForestTree distant;
    private final List<ForestTree> candidates = new ArrayList<>();
    private ForestTree tree;
    private TreeFelling cutting;
    private int age, walking, chopping, gathered;
    private int lastKitCheck;
    private boolean sawTree, denied, insufficientSpace;

    WoodcutTask(ServerPlayer requester, NiloEntity nilo, SimpleContainer bag, boolean kit, int goal,
                BlockBreakHooks hooks) {
        this.hooks = hooks;
        this.requester = requester;
        this.level = requester.serverLevel();
        this.nilo = nilo;
        this.bag = bag;
        this.kit = kit;
        lastKitCheck = nilo.backpackRevision();
        this.goal = goal;
        // Oito troncos mantêm os 100 s originais. Cada extra reserva 3 s à mão e 1 s de trajeto.
        maxTicks = 20 * (100 + 4 * Math.max(0, goal - 8) + 2 * (nilo.settings.radius() - RADIUS));
        start = !kit && nilo.orders.origin != null ? nilo.orders.origin : nilo.blockPosition();
        survey = new ForestSurvey(level, nilo, start);
        scan = BlockPos.withinManhattan(start, RADIUS, 6, RADIUS).iterator();
    }

    @Override
    public int goal() { return goal; }
    @Override
    public int gathered() { return gathered; }
    boolean forKit() { return kit; }

    @Override
    public void stop() {
        if (cutting != null) level.destroyBlockProgress(nilo.getId(), tree.base(), -1);
        nilo.showAxe(ItemStack.EMPTY);
        nilo.getNavigation().stop();
        cutting = null;
        tree = null;
        chopping = 0;
        walking = 0;
    }

    private boolean canWork(ServerPlayer owner) {
        return owner == requester && owner.isAlive() && !owner.isSpectator() && owner.level() == level
                && nilo.isAlive() && nilo.level() == level && !nilo.isPassenger()
                && !nilo.isLeashed() && withinRange(nilo, owner);
    }

    private void interrupt(ServerPlayer owner) {
        nilo.order(Order.STAY);
        nilo.orders.note = WorkNote.INTERRUPTED;
        if (owner == requester && owner.isAlive()) owner.sendSystemMessage(Component.translatable("nilo.interrupted"));
    }

    // A mochila pode receber materiais durante a viagem. Só simular receitas
    // de novo quando o conteúdo mudar, sem varrer a cada tick.
    private boolean finishKitIfReady(ServerPlayer owner) {
        if (!kit || lastKitCheck == nilo.backpackRevision()) return false;
        lastKitCheck = nilo.backpackRevision();
        var result = BackpackCrafting.woodenKit(level, bag);
        if (result == ActionResult.WOOD && gathered < goal) return false;
        boolean ready = result == ActionResult.DONE || result == ActionResult.COMPLETE;
        finish(owner, ready ? "nilo.kit_ready" : result.key);
        return true;
    }

    @Override
    public void tick(ServerPlayer owner) {
        if (!canWork(owner)) {
            interrupt(owner);
            return;
        }
        if (!TreeFelling.allowed(level, owner)) {
            finish(owner, "nilo.denied");
            return;
        }
        if (finishKitIfReady(owner)) return;
        if (++age > maxTicks) {
            finish(owner, "nilo.timeout");
            return;
        }
        if (scan.hasNext()) {
            scanBatch();
            return;
        }
        if (distant != null) {
            var state = approach.toward(level, nilo, distant.base(), 10);
            if (state == Travel.Result.WALKING) return;
            if (state == Travel.Result.ARRIVED) candidates.add(distant);
            approach.reset(nilo);
            distant = null;
            return;
        }
        if (tree == null) {
            chooseTree(owner);
            return;
        }
        if (level.getBlockState(tree.base()) != tree.trunk()) {
            stop();
            return;
        }
        if (!inReach()) {
            if (cutting != null || ++walking > MAX_APPROACH || nilo.getNavigation().isDone()) stop();
            return;
        }
        nilo.getNavigation().stop();
        if (cutting == null) {
            cutting = new TreeFelling(level, tree, bag);
            nilo.showAxe(cutting.tool());
        }
        if (!cutting.hasTool(bag)) {
            finish(owner, "nilo.tool_changed");
            return;
        }
        nilo.getLookControl().setLookAt(Vec3.atCenterOf(tree.base()).add(0, 0.5, 0));
        if (chopping % 10 == 0) {
            nilo.swing(InteractionHand.MAIN_HAND, true);
            nilo.playSound(tree.trunk().getSoundType().getHitSound(), 0.55f, 1f);
        }
        int stage = chopping * 10 / cutting.ticks();
        if (chopping == 0 || stage != (chopping - 1) * 10 / cutting.ticks()) {
            level.destroyBlockProgress(nilo.getId(), tree.base(), stage);
        }
        if (++chopping < cutting.ticks()) return;
        var attempt = cutting;
        var request = nilo.woodOrder();
        var result = attempt.fell(level, owner, nilo, bag, hooks,
                () -> nilo.workingOn(this) && canWork(owner) && inReach()
                        && (!kit || attempt.received() > 0 || lastKitCheck == nilo.backpackRevision()));
        // Um evento de quebra pode pausar o trabalho depois de um depósito.
        if (attempt.received() > 0) nilo.wood.recordCut(request, attempt.received());
        if (!nilo.workingOn(this)) return;
        gathered += attempt.received();
        if (!canWork(owner)) {
            interrupt(owner);
            return;
        }
        stop();
        if (result == TreeFelling.Result.CHANGED && finishKitIfReady(owner)) return;
        switch (result) {
            case DENIED -> denied = true;
            case FULL -> finish(owner, "nilo.full");
            case CHANGED -> finish(owner, "nilo.tree_changed");
            case NO_DROPS -> finish(owner, "nilo.no_drops");
            case SUCCESS -> {
                nilo.playSound(SoundEvents.ITEM_PICKUP, 0.65f, 1.2f);
                if (finishKitIfReady(owner)) return;
                if (gathered >= goal) finish(owner, "nilo.collected", gathered);
            }
        }
    }

    private void scanBatch() {
        for (int i = 0; i < SCAN_PER_TICK && scan.hasNext(); i++) {
            var pos = scan.next();
            int dx = pos.getX() - start.getX(), dz = pos.getZ() - start.getZ();
            if (dx * dx + dz * dz > RADIUS * RADIUS) continue;
            var candidate = ForestTree.find(level, pos);
            if (candidate != null) candidates.add(candidate);
        }
    }

    private void chooseTree(ServerPlayer owner) {
        if (candidates.isEmpty()) {
            if (!insufficientSpace && survey.advance(candidates)) return;
            if (insufficientSpace) finish(owner, "nilo.full");
            else if (denied) finish(owner, "nilo.denied");
            else if (gathered > 0) finish(owner, "nilo.partial", gathered, goal);
            else if (survey.limited()) finish(owner, "nilo.region_limit");
            else if (sawTree || survey.blocked()) finish(owner, "nilo.no_path");
            else finish(owner, "nilo.no_tree", nilo.settings.radius());
            return;
        }
        // No máximo uma nova rota por tick. Reavalie a distância após cada corte.
        var target = candidates.stream().min(Comparator.comparingDouble(t ->
                t.base().distSqr(nilo.blockPosition()))).orElseThrow();
        candidates.remove(target);
        sawTree = true;
        if (target.base().distSqr(nilo.blockPosition()) > 20 * 20) {
            distant = target;
            return;
        }
        if (!target.equals(ForestTree.find(level, target.base()))) return;
        if (!level.mayInteract(owner, target.base())) {
            denied = true;
            return;
        }
        var space = new SimpleContainer(bag.getContainerSize());
        for (int i = 0; i < bag.getContainerSize(); i++) space.setItem(i, bag.getItem(i).copy());
        if (!space.addItem(new ItemStack(target.trunk().getBlock(), target.size())).isEmpty()) {
            // Uma espécie diferente ainda pode caber numa pilha da mochila.
            insufficientSpace = true;
            return;
        }
        tree = target;
        if (inReach()) return;
        // Mirar direto no tronco manda o navegador procurar o topo da copa.
        // Ofereça posições de trabalho livres, com apoio e visão do pé da árvore.
        var stands = new HashSet<BlockPos>();
        for (var pos : BlockPos.betweenClosed(tree.base().offset(-2, -1, -2), tree.base().offset(2, 1, 2))) {
            if (!level.isLoaded(pos)) continue;
            var below = pos.below();
            var ground = level.getBlockState(below);
            if (!ground.isFaceSturdy(level, below, Direction.UP) || ground.is(Blocks.MAGMA_BLOCK)
                    || !ground.getFluidState().isEmpty()) continue;
            if (!level.getBlockState(pos).getCollisionShape(level, pos).isEmpty()
                    || !level.getBlockState(pos.above()).getCollisionShape(level, pos.above()).isEmpty()
                    || !level.getFluidState(pos).isEmpty() || !level.getFluidState(pos.above()).isEmpty()) continue;
            var eyes = Vec3.atBottomCenterOf(pos).add(0, nilo.getEyeHeight(), 0);
            if (inReachFrom(eyes, APPROACH_REACH)) stands.add(pos.immutable());
        }
        var path = stands.isEmpty() ? null : nilo.getNavigation().createPath(stands, 0);
        if (path == null || !path.canReach() || !nilo.getNavigation().moveTo(path, 1.0)) stop();
    }

    private boolean inReach() {
        return inReachFrom(nilo.getEyePosition(), REACH);
    }

    private boolean inReachFrom(Vec3 eyes, double reach) {
        Vec3 target = Vec3.atCenterOf(tree.base());
        if (target.distanceToSqr(eyes) > reach * reach) return false;
        var hit = level.clip(new ClipContext(eyes, target,
                ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, nilo));
        return hit.getType() == HitResult.Type.BLOCK && hit.getBlockPos().equals(tree.base());
    }

    private void finish(ServerPlayer owner, String key, Object... args) {
        if (nilo.finishComponent(this, key)) return;
        nilo.returnToOwner();
        if (nilo.wood.reportDelivery(owner, key)) return;
        if (!kit && gathered > 0 && gathered < goal && !key.equals("nilo.partial")) {
            owner.sendSystemMessage(Component.translatable("nilo.partial_reason", gathered, goal,
                    Component.translatable(key, args)));
        } else {
            owner.sendSystemMessage(Component.translatable(key, args));
        }
    }
}
