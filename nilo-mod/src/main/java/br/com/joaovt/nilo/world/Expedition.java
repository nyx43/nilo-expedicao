package br.com.joaovt.nilo.world;

import java.util.Collections;
import java.util.Iterator;

import br.com.joaovt.nilo.core.SearchRing;
import br.com.joaovt.nilo.core.CompanionBrain.Order;
import net.minecraft.core.BlockPos;
import net.minecraft.core.QuartPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.levelgen.Heightmap;

/** Destino por coordenadas ou aproximação pelo bioma do gerador, com confirmação na superfície. */
final class Expedition implements CompanionTask {
    private final NiloEntity nilo;
    private final ServerPlayer owner;
    private final BlockPos origin;
    private final ResourceKey<Biome> biome;
    private final Travel travel = new Travel();
    private final int radius, distance;
    private Iterator<SearchRing.Offset> sectors = Collections.emptyIterator();
    private int ring, ticks;
    private BlockPos target;
    private boolean skipped;

    private Expedition(NiloEntity nilo, ServerPlayer owner, BlockPos target, ResourceKey<Biome> biome) {
        this.nilo = nilo;
        this.owner = owner;
        this.target = target;
        this.biome = biome;
        origin = nilo.blockPosition();
        radius = nilo.settings.radius();
        distance = target == null ? radius : horizontal(target, origin);
    }

    static int start(ServerPlayer owner, Integer x, Integer z, ResourceLocation name) {
        var nilo = NiloBonds.companionOf(owner);
        if (nilo == null || !nilo.canControl(owner)) return fail(owner, "nilo.not_near");
        if (nilo.collecting() || nilo.woodOrder() != null) return fail(owner, "nilo.busy");
        ResourceKey<Biome> biome = null;
        BlockPos goal = null;
        if (name != null) {
            if (!owner.registryAccess().registryOrThrow(Registries.BIOME).containsKey(name)) return fail(owner, "nilo.unknown_biome");
            biome = ResourceKey.create(Registries.BIOME, name);
        } else {
            goal = new BlockPos(x, nilo.getBlockY(), z);
            if (!owner.serverLevel().getWorldBorder().isWithinBounds(goal)
                    || goal.distSqr(nilo.blockPosition()) > nilo.settings.radius() * nilo.settings.radius())
                return fail(owner, "nilo.outside_radius");
        }
        var expedition = new Expedition(nilo, owner, goal, biome);
        nilo.work(expedition);
        nilo.orders.note = WorkNote.IDLE;
        owner.sendSystemMessage(Component.translatable("nilo.explore_start", expedition.goal()));
        return 1;
    }

    private static int fail(ServerPlayer player, String key) {
        player.sendSystemMessage(Component.translatable(key));
        return 0;
    }

    private void blocked(WorkNote note) {
        if (origin.distSqr(nilo.blockPosition()) > 144) nilo.returnToOwner();
        else nilo.order(Order.STAY);
        nilo.orders.note = note;
        owner.sendSystemMessage(Component.translatable(note.key()));
    }

    private void search(ServerLevel level) {
        // Não pedir chunks inteiros ao gerador para procurar um bioma.
        for (int i = 0; i < 6; i++) {
            if (!sectors.hasNext()) {
                if (ring > (radius + 8) / 16) {
                    blocked(skipped ? WorkNote.REGION_LIMIT : WorkNote.NO_BIOME);
                    return;
                }
                sectors = SearchRing.offsets(ring++, radius).iterator();
                if (!sectors.hasNext()) continue;
            }
            var cell = sectors.next();
            var pos = origin.offset(cell.x() * 16, 0, cell.z() * 16);
            if (pos.distSqr(origin) > radius * radius || !level.getWorldBorder().isWithinBounds(pos)) continue;
            if (level.isLoaded(pos)) {
                var surface = level.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, pos);
                if (level.getBiome(surface).is(biome)) target = surface;
            } else if (nilo.settings.loadChunks()) {
                if (level.getUncachedNoiseBiome(QuartPos.fromBlock(pos.getX()), QuartPos.fromBlock(pos.getY()),
                        QuartPos.fromBlock(pos.getZ())).is(biome)) target = pos;
            } else skipped = true;
            if (target != null) return;
        }
    }

    public void tick(ServerPlayer player) {
        if (player != owner || !nilo.canControl(owner) || nilo.isPassenger() || nilo.isLeashed()) {
            nilo.order(Order.STAY);
            return;
        }
        if (++ticks > 24000) {
            blocked(WorkNote.TIMEOUT);
            return;
        }
        var level = player.serverLevel();
        if (target == null) {
            search(level);
            return;
        }
        if (level.isLoaded(target)) {
            target = level.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, target);
            if (biome != null && !level.getBiome(target).is(biome)) {
                travel.reset(nilo);
                target = null;
                return;
            }
        } else if (!nilo.settings.loadChunks()) {
            blocked(WorkNote.REGION_LIMIT);
            return;
        }
        // Coordenadas de exploração são X/Z. Um teto pode estar muito acima do piso acessível.
        var here = nilo.blockPosition();
        if (nilo.onGround() && target.atY(here.getY()).distSqr(here) <= 4
                && (biome == null || level.getBiome(here).is(biome))) target = here;
        switch (travel.toward(level, nilo, target, 2.5)) {
            case WALKING -> {}
            case BLOCKED -> blocked(WorkNote.NO_PATH);
            case ARRIVED -> {
                if (biome != null && !level.getBiome(here).is(biome)) {
                    target = null;
                    return;
                }
                var key = level.getBiome(here).unwrapKey().orElseThrow().location().toString();
                nilo.lastLocation = key + " • " + here.toShortString();
                player.sendSystemMessage(Component.translatable("nilo.found", nilo.lastLocation));
                nilo.returnToOwner();
                nilo.orders.note = WorkNote.FOUND;
            }
        }
    }

    public void stop() { travel.reset(nilo); }
    private static int horizontal(BlockPos a, BlockPos b) {
        return (int) Math.round(Math.hypot(a.getX() - b.getX(), a.getZ() - b.getZ()));
    }

    public int gathered() {
        var here = nilo.blockPosition();
        return biome == null ? Math.max(0, distance - horizontal(here, target))
                : Math.min(radius, horizontal(here, origin));
    }

    public int goal() { return distance; }
    public String activity() { return "exploring"; }
}
