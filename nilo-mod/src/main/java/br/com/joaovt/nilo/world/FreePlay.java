package br.com.joaovt.nilo.world;

import br.com.joaovt.nilo.core.AiBridge;
import br.com.joaovt.nilo.core.CompanionBrain.Order;
import br.com.joaovt.nilo.core.FreePlan;
import br.com.joaovt.nilo.fabric.NiloMod;
import com.mojang.logging.LogUtils;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;
import org.slf4j.Logger;

/** Uma sessão dentro do ciclo normal de tarefas. Nunca executa texto do modelo. */
final class FreePlay implements CompanionTask {
    private static final Logger LOGGER = LogUtils.getLogger();
    private final ServerPlayer owner;
    private final NiloEntity nilo;
    private final ServerLevel level;
    private final List<LivingEntity> enemies = new ArrayList<>();
    private final ArrayDeque<FreePlan.Step> steps = new ArrayDeque<>();
    private final BlockPos start;
    private final Order offline;
    private String message = "";
    private final String session = java.util.UUID.randomUUID().toString();

    boolean tell(String text) {
        if (!message.isEmpty() || text.length() > 180 || text.isBlank()
                || text.codePoints().anyMatch(Character::isISOControl)) return false;
        message = java.util.Base64.getEncoder().encodeToString(text.getBytes(java.nio.charset.StandardCharsets.UTF_8));
        return true;
    }
    private BlockPos origin;
    private Thread worker;
    private boolean pendingPlayerSpeech;
    private float health;
    private int age, turns, elapsed, ticks, slot;
    private String result = "INICIO";
    private BlockState mining;
    private ItemStack tool;
    private BlockPos target;

    FreePlay(ServerPlayer owner, NiloEntity nilo) {
        this.owner = owner;
        offline = nilo.order();
        this.nilo = nilo;
        level = owner.serverLevel();
        start = nilo.blockPosition();
        health = nilo.getHealth();
    }

    public String activity() { return "free_play"; }
    public int gathered() { return turns; }
    public int goal() { return 0; }

    private boolean active() {
        return nilo.workingOn(this) && nilo.canControl(owner) && owner.serverLevel() == level
                && owner.server.getPlayerList().getPlayer(owner.getUUID()) == owner
                && owner.gameMode.getGameModeForPlayer() == GameType.SURVIVAL
                && !nilo.isLeashed() && !nilo.isPassenger() && AiOrders.allowed(owner);
    }

    private void release() {
        if (mining != null) level.destroyBlockProgress(nilo.getId(), target, -1);
        mining = null;
        nilo.showAxe(ItemStack.EMPTY);
        nilo.getNavigation().stop();
        ticks = 0;
    }

    public void stop() {
        if (worker != null) {
            logTurn("CONSULTA_CANCELADA", pendingPlayerSpeech, false);
            worker.interrupt();
        }
        worker = null;
        discardSteps("CANCELADO");
        release();
    }

    void close(boolean failed) {
        if (!nilo.workingOn(this)) return;
        LOGGER.info("Nilo IA sessão={} retorno={} ordem={}", session, failed ? "FALHA" : "FIM", offline);
        nilo.order(offline);
        owner.sendSystemMessage(Component.translatable(failed ? "nilo.ai.fallback" : "nilo.ai.offline"));
    }

    private String delta(BlockPos pos) {
        return (pos.getX()-origin.getX()) + "," + (pos.getY()-origin.getY()) + "," + (pos.getZ()-origin.getZ());
    }

    private String observe() {
        var out = new StringBuilder(NiloMod.config().ai().model()).append(" LIVRE ");
        out.append(session).append(" ").append(message.isEmpty() ? "-" : message).append(" ");
        message = "";
        out.append("vida=").append((int)nilo.getHealth()).append(" tempo=").append(level.getDayTime()%24000)
                .append(" inicio_relativo=").append(delta(start)).append(" resultado=").append(result)
                .append(" mochila=");
        for (int i=0; i<36; i++) {
            var item = nilo.backpack().getItem(i);
            if (!item.isEmpty()) out.append(i).append(':').append(BuiltInRegistries.ITEM.getKey(item.getItem()).getPath())
                    .append(':').append(item.getCount()).append(' ');
        }
        enemies.clear();
        out.append(" inimigos=");
        for (var mob : level.getEntitiesOfClass(LivingEntity.class, nilo.getBoundingBox().inflate(10),
                e -> e instanceof Enemy && e.isAlive() && !e.isInvisible() && nilo.hasLineOfSight(e))) {
            out.append(enemies.size()).append(':').append(BuiltInRegistries.ENTITY_TYPE.getKey(mob.getType()).getPath())
                    .append(':').append(delta(mob.blockPosition())).append(' ');
            enemies.add(mob);
            if (enemies.size()==8) break;
        }
        out.append(" visao=");
        // Amostras do primeiro bloco atingido em cada direção, sem sondar o subsolo.
        var seen = new HashSet<BlockPos>();
        Vec3 eye = nilo.getEyePosition();
        for (int pitch : new int[]{0, 12, -12, 25, -28, 42, 65, 85, -55, -85}) {
            for (int yaw = 0; yaw < 360; yaw+=10) {
                var ray = eye.add(Vec3.directionFromRotation(pitch, yaw).scale(12));
                if (!level.hasChunkAt(BlockPos.containing(ray))) continue;
                var hit = level.clip(new ClipContext(eye, ray, ClipContext.Block.COLLIDER, ClipContext.Fluid.ANY, nilo));
                if (hit.getType()!=HitResult.Type.BLOCK || !seen.add(hit.getBlockPos())) continue;
                var pos = hit.getBlockPos();
                out.append(BuiltInRegistries.BLOCK.getKey(level.getBlockState(pos).getBlock()).getPath())
                        .append(':').append(delta(pos)).append(' ');
                if (out.length()>6500) return out.toString();
            }
        }
        return out.toString();
    }

    private void ask() {
        origin = nilo.blockPosition();
        long revision = nilo.decisionRevision();
        boolean hasMessage = !message.isEmpty();
        pendingPlayerSpeech = hasMessage;
        String scene = observe();
        long before = System.nanoTime();
        var server = owner.server;
        worker = Thread.ofVirtual().unstarted(() -> {
            FreePlan response;
            try {
                response = AiBridge.play(scene, before);
            } catch (Exception failure) {
                response = null;
            }
            Thread self = Thread.currentThread();
            FreePlan plan = response;
            server.execute(() -> {
                if (worker != self || !nilo.workingOn(this)) return;
                worker = null;
                if (plan == null) {
                    logTurn("SEM_RESPOSTA_DA_PONTE", hasMessage, false);
                    close(true);
                    return;
                }
                if (!active() || revision != nilo.decisionRevision()
                        || System.nanoTime() - before >= 60_000_000_000L) {
                    logTurn("RESPOSTA_DESCARTADA", hasMessage, false);
                    steps.addAll(plan.steps());
                    discardSteps("RESPOSTA_DESCARTADA");
                    close(true);
                    return;
                }
                boolean spoke = !plan.speech().isBlank();
                if (spoke) owner.sendSystemMessage(Component.literal("<Nilo> " + plan.speech()));
                logTurn("RESPOSTA_RECEBIDA", hasMessage, spoke);
                steps.addAll(plan.steps());
                if (!nilo.blockPosition().equals(origin)) {
                    result = "POSICAO_MUDOU";
                    discardSteps("POSICAO_MUDOU");
                    return;
                }
                elapsed = 0;
                result = "";
            });
        });
        turns++;
        logTurn("CONSULTA_INICIADA", hasMessage, false);
        worker.start();
    }

    private void logTurn(String event, boolean playerSpeech, boolean niloSpeech) {
        LOGGER.info("Nilo IA sessão={} turno={} evento={} fala_jogador={} fala_nilo={}",
                session, turns, event, playerSpeech, niloSpeech);
    }

    private void logStep(FreePlan.Step step, String outcome) {
        LOGGER.info("Nilo IA sessão={} turno={} ação={} x={} y={} z={} slot={} resultado={}",
                session, turns, step.kind(), step.x(), step.y(), step.z(), step.slot(), outcome);
    }

    private void discardSteps(String outcome) {
        while (!steps.isEmpty()) logStep(steps.remove(), outcome);
    }

    public void tick(ServerPlayer actor) {
        if (actor != owner || !active() || ++age > 24000 || nilo.getHealth() < health) {
            close(false);
            return;
        }
        health = nilo.getHealth();
        if (worker != null) return;
        if (steps.isEmpty()) {
            if (turns >= 32) close(false);
            else ask();
            return;
        }
        if (++elapsed > 200) {
            finish("TEMPO", false);
            return;
        }
        var step = steps.peek();
        if (++ticks == 1) target = origin.offset(step.x(), step.y(), step.z());
        switch (step.kind()) {
            case FIM -> {
                logStep(steps.remove(), "OK");
                close(false);
            }
            case ESPERAR -> { if (ticks >= step.x()) finish("OK", true); }
            case PULAR -> { nilo.getJumpControl().jump(); finish("OK", true); }
            case OLHAR -> {
                nilo.getLookControl().setLookAt(Vec3.atCenterOf(target));
                if (ticks >= 5) finish("OK", true);
            }
            case ANDAR -> {
                if (!level.isLoaded(target) || !level.getWorldBorder().isWithinBounds(target)) finish("LIMITE", false);
                else if (nilo.position().distanceToSqr(Vec3.atBottomCenterOf(target)) <= 1.3) finish("OK", true);
                else if (ticks == 1) {
                    if (!nilo.getNavigation().moveTo(target.getX()+0.5, target.getY(), target.getZ()+0.5, 1))
                        finish("SEM_CAMINHO", false);
                } else if (nilo.getNavigation().isDone() || ticks > 100) finish("BLOQUEADO", false);
            }
            case QUEBRAR -> mine();
            case COLOCAR -> finish(place(step.slot()) ? "OK" : "RECUSADO", true);
            case FABRICAR -> {
                var recipe = new ToolPlan(ToolRecipe.Material.values()[step.x()], List.of(ToolRecipe.values()[step.y()]));
                var status = BackpackCrafting.craftTools(level, nilo.backpack(), recipe);
                finish(status.name(), status == ActionResult.DONE);
            }
            case ATACAR -> {
                if (step.x() >= enemies.size()) { finish("SEM_ALVO", false); return; }
                var mob = enemies.get(step.x());
                if (!mob.isAlive() || mob.level()!=level || mob.isInvisible() || !nilo.hasLineOfSight(mob)
                        || nilo.distanceToSqr(mob)>6.25) { finish("FORA_DE_ALCANCE", false); return; }
                nilo.getLookControl().setLookAt(mob, 90, 90);
                if (ticks >= 20) {
                    nilo.swing(InteractionHand.MAIN_HAND, true);
                    finish(nilo.doHurtTarget(mob) ? "OK" : "FALHOU", true);
                }
            }
        }
    }

    private void finish(String outcome, boolean next) {
        if (!nilo.workingOn(this) || steps.isEmpty()) return;
        var step = steps.remove();
        logStep(step, outcome);
        result += step.kind().name() + ":" + outcome + " ";
        if (!next) discardSteps("NAO_EXECUTADO");
        release();
    }

    private boolean accessible(boolean air) {
        if (!active() || !TreeFelling.allowed(level, owner) || !level.isLoaded(target)
                || !level.getWorldBorder().isWithinBounds(target) || !level.mayInteract(owner, target)
                || level.isOutsideBuildHeight(target)) return false;
        var point = Vec3.atCenterOf(target);
        var eye = nilo.getEyePosition();
        if (eye.distanceToSqr(point) > 3.65*3.65) return false;
        var hit = level.clip(new ClipContext(eye, point, ClipContext.Block.COLLIDER, ClipContext.Fluid.ANY, nilo));
        return air ? hit.getType() == HitResult.Type.MISS && level.getBlockState(target).isAir()
                : hit.getType() == HitResult.Type.BLOCK && hit.getBlockPos().equals(target);
    }

    private boolean place(int index) {
        var item = nilo.backpack().getItem(index);
        if (!accessible(true) || !BackpackCrafting.plain(item) || !(item.getItem() instanceof BlockItem block)
                || !owner.mayUseItemAt(target, Direction.UP, item)) return false;
        var state = block.getBlock().defaultBlockState();
        if (!(state.is(Blocks.COBBLESTONE) || state.is(Blocks.DIRT) || state.is(BlockTags.PLANKS)
                || state.is(BlockTags.LOGS)) || state.hasBlockEntity()
                || !state.canSurvive(level, target) || !level.isUnobstructed(state, target, CollisionContext.empty()))
            return false;
        for (var direction : Direction.values()) {
            var neighbor = target.relative(direction);
            if (level.getBlockState(neighbor).isFaceSturdy(level, neighbor, direction.getOpposite())
                    && level.setBlockAndUpdate(target, state)) {
                nilo.backpack().removeItem(index, 1);
                nilo.swing(InteractionHand.MAIN_HAND, true);
                return true;
            }
        }
        return false;
    }

    private void mine() {
        if (!accessible(false) || target.equals(nilo.blockPosition().below())
                || level.players().stream().anyMatch(p -> target.equals(p.blockPosition().below()))) {
            finish("INACESSIVEL", false);
            return;
        }
        var state = level.getBlockState(target);
        var bag = nilo.backpack();
        if (ticks == 1) {
            if (state.hasBlockEntity() || !state.getFluidState().isEmpty() || state.getDestroySpeed(level, target)<0
                    || !(state.is(BlockTags.LOGS) || state.is(BlockTags.PLANKS) || state.is(BlockTags.DIRT)
                    || state.is(Blocks.COBBLESTONE) || state.is(Blocks.STONE) || state.is(Blocks.DEEPSLATE)
                    || state.is(Blocks.END_STONE) || state.is(Blocks.NETHERRACK) || state.is(BlockTags.LEAVES)
                    || java.util.Arrays.stream(OreKind.values()).anyMatch(o -> o.matches(state)))) {
                finish("PROTEGIDO", false);
                return;
            }
            mining = state;
            slot = -1;
            tool = ItemStack.EMPTY;
            for (int i=0; i<36; i++) {
                var choice = bag.getItem(i);
                if (choice.isEmpty() || !choice.isDamageableItem() || choice.has(net.minecraft.core.component.DataComponents.CUSTOM_NAME)
                        || (state.requiresCorrectToolForDrops() && !choice.isCorrectToolForDrops(state))) continue;
                if (choice.getDestroySpeed(state)>tool.getDestroySpeed(state)) {
                    slot = i;
                    tool = choice.copy();
                }
            }
            if (state.requiresCorrectToolForDrops() && slot < 0) { finish("PRECISA_FERRAMENTA", false); return; }
            nilo.showAxe(tool.copy());
        }
        var held = slot<0 ? ItemStack.EMPTY : bag.getItem(slot);
        if (state != mining || !ItemStack.matches(held, tool)) { finish("MUDOU", false); return; }
        int need = Math.max(6, (int)Math.ceil(30*state.getDestroySpeed(level, target)/tool.getDestroySpeed(state)));
        nilo.getLookControl().setLookAt(Vec3.atCenterOf(target));
        if (ticks%6==1) nilo.swing(InteractionHand.MAIN_HAND, true);
        level.destroyBlockProgress(nilo.getId(), target, Math.min(9, ticks*10/need));
        if (ticks < need) return;
        if (!nilo.breakHooks.allowed(level, owner, target, state) || !accessible(false)
                || level.getBlockState(target)!=state || !ItemStack.matches(slot<0 ? ItemStack.EMPTY : bag.getItem(slot), tool)) {
            finish("RECUSADO", false);
            return;
        }
        var drops = Block.getDrops(state, level, target, null, nilo, held);
        if (!level.destroyBlock(target, false, nilo)) { finish("FALHOU", false); return; }
        for (var drop : drops) {
            var rest = bag.addItem(drop);
            if (!rest.isEmpty()) Block.popResource(level, target, rest);
        }
        if (slot >= 0) {
            held.hurtAndBreak(1, level, null, ignored -> {});
            bag.setChanged();
        }
        nilo.breakHooks.broken(level, owner, target, state);
        finish("OK", true);
    }
}
