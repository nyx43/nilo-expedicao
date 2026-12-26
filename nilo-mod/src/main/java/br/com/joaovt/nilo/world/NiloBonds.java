package br.com.joaovt.nilo.world;

import java.util.Comparator;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

import br.com.joaovt.nilo.core.CompanionBrain.Order;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.level.TicketType;
import net.minecraft.util.datafix.DataFixTypes;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.saveddata.SavedData;

/** Índice único por mundo. Só a entidade guarda vida, mochila e ordem atual. */
public final class NiloBonds extends SavedData {
    private static final String FILE = "nilo_bonds";
    private static final Factory<NiloBonds> FACTORY = new Factory<>(NiloBonds::new,
            NiloBonds::load, DataFixTypes.SAVED_DATA_COMMAND_STORAGE);
    private static final TicketType<UUID> RECALL = TicketType.create("nilo_recall", Comparator.<UUID>naturalOrder(), 120);

    private record Bond(UUID entity, GlobalPos location) {}
    private static final int MAX_WAIT = 100;
    private static final int RETRY_INTERVAL = 20;
    private static final int RETRY_WINDOW = 20 * 30;
    private record Login(ServerPlayer player, EntityType<NiloEntity> type, int deadline, UUID known,
                         int nextTry, boolean retrying) {}
    private record Pending(ServerPlayer player, Bond bond, int deadline, EntityType<NiloEntity> type,
                           Login login) {}
    final CompanionMonitor monitor = new CompanionMonitor();
    private final Map<UUID, Login> logins = new HashMap<>();
    private final Map<UUID, Bond> owners = new HashMap<>();
    private final Map<UUID, Pending> pending = new HashMap<>();

    static NiloBonds of(MinecraftServer server) {
        return server.overworld().getDataStorage().computeIfAbsent(FACTORY, FILE);
    }

    private static NiloBonds load(CompoundTag tag, HolderLookup.Provider registries) {
        NiloBonds bonds = new NiloBonds();
        ListTag entries = tag.getList("Owners", Tag.TAG_COMPOUND);
        for (int i = 0; i < entries.size(); i++) {
            CompoundTag entry = entries.getCompound(i);
            ResourceLocation dimension = ResourceLocation.tryParse(entry.getString("Dimension"));
            if (dimension == null || !entry.hasUUID("Player") || !entry.hasUUID("Entity")) continue;
            GlobalPos position = GlobalPos.of(ResourceKey.create(Registries.DIMENSION, dimension),
                    BlockPos.of(entry.getLong("Pos")));
            bonds.owners.put(entry.getUUID("Player"), new Bond(entry.getUUID("Entity"), position));
        }
        return bonds;
    }

    @Override
    public CompoundTag save(CompoundTag tag, HolderLookup.Provider registries) {
        ListTag entries = new ListTag();
        owners.forEach((player, bond) -> {
            CompoundTag entry = new CompoundTag();
            entry.putUUID("Player", player);
            entry.putUUID("Entity", bond.entity());
            entry.putString("Dimension", bond.location().dimension().location().toString());
            entry.putLong("Pos", bond.location().pos().asLong());
            entries.add(entry);
        });
        tag.put("Owners", entries);
        return tag;
    }

    void track(UUID player, NiloEntity entity) {
        Bond old = owners.get(player);
        if (old != null && !old.entity().equals(entity.getUUID())) return;
        GlobalPos location = GlobalPos.of(entity.level().dimension(), entity.blockPosition());
        if (old != null && old.location().equals(location)) return;
        owners.put(player, new Bond(entity.getUUID(), location));
        setDirty();
    }

    void release(UUID player, UUID entity) {
        Bond old = owners.get(player);
        if (old != null && old.entity().equals(entity)) {
            owners.remove(player);
            setDirty();
        }
    }

    static GlobalPos lastPosition(ServerPlayer player) {
        var bond = of(player.server).owners.get(player.getUUID());
        return bond == null ? null : bond.location();
    }

    static UUID lastEntityId(ServerPlayer player) {
        var bond = of(player.server).owners.get(player.getUUID());
        return bond == null ? null : bond.entity();
    }

    static NiloEntity companionOf(ServerPlayer player) {
        Bond bond = of(player.server).owners.get(player.getUUID());
        return bond == null ? null : loaded(player, bond);
    }

    private static NiloEntity loaded(ServerPlayer player, Bond bond) {
        for (ServerLevel level : player.server.getAllLevels()) {
            if (level.getEntity(bond.entity()) instanceof NiloEntity nilo
                    && nilo.isAlive() && nilo.belongsTo(player)) return nilo;
        }
        return null;
    }

    /** JOIN pode chegar antes das entidades da região. O apito manual sempre tem prioridade. */
    public static void onJoin(ServerPlayer player, EntityType<NiloEntity> type) {
        if (player.isSpectator() || !player.isAlive()) return;
        var data = of(player.server);
        UUID id = player.getUUID();
        if (data.pending.containsKey(id)) return;
        Bond previous = data.owners.get(id);
        data.logins.put(id, new Login(player, type, player.server.getTickCount() + MAX_WAIT,
                previous == null ? null : previous.entity(), player.server.getTickCount(), false));
    }

    void useWhistle(ServerPlayer player, EntityType<NiloEntity> type) {
        cancelPending(player.server, player.getUUID());
        request(player, type, null);
    }

    private void request(ServerPlayer player, EntityType<NiloEntity> type, Login login) {
        boolean automatic = login != null;
        UUID owner = player.getUUID();
        Bond bond = owners.get(owner);
        boolean toggle = !automatic && player.isShiftKeyDown();
        if (bond == null) {
            if (toggle) player.sendSystemMessage(Component.translatable("nilo.first_call"));
            else arrive(player, null, type, login);
            return;
        }
        NiloEntity companion = loaded(player, bond);
        if (toggle) {
            if (companion != null) companion.toggle(player);
            else player.sendSystemMessage(Component.translatable("nilo.too_far"));
        } else if (!automatic && companion != null && companion.canControl(player)) {
            companion.openControls(player);
        } else if (companion != null) {
            arrive(player, companion, type, login);
        } else {
            // Recarregue só a região conhecida. Não substitua um companheiro que
            // ainda pode estar no disco, mesmo se a espera acabar.
            ServerLevel origin = player.server.getLevel(bond.location().dimension());
            if (origin == null) {
                player.sendSystemMessage(Component.translatable("nilo.unavailable"));
                return;
            }
            origin.getChunkSource().addRegionTicket(RECALL, new ChunkPos(bond.location().pos()), 2, owner);
            pending.put(owner, new Pending(player, bond, player.server.getTickCount() + MAX_WAIT, type, login));
            player.sendSystemMessage(Component.translatable("nilo.searching"));
        }
    }

    private void arrive(ServerPlayer player, NiloEntity companion, EntityType<NiloEntity> type, Login login) {
        if (login != null && companion != null) {
            if (companion.resumeOnLogin(player)) return;
            if (companion.order() == Order.STAY) {
                player.sendSystemMessage(Component.translatable("nilo.still_waiting"));
                return;
            }
            if (companion.collecting() || companion.isPassenger() || companion.isVehicle() || companion.isLeashed()) return;
            if (companion.level() == player.level() && companion.distanceToSqr(player) <= 16
                    && player.hasLineOfSight(companion)) return;
        }
        var result = CompanionArrival.call(player, companion, type);
        if (result == CompanionArrival.Result.ARRIVED) return;
        int now = player.server.getTickCount();
        if (login != null && result == CompanionArrival.Result.NO_ROOM) {
            int deadline = login.retrying() ? login.deadline() : now + RETRY_WINDOW;
            if (now < deadline) {
                UUID known = companion == null ? null : companion.getUUID();
                logins.put(player.getUUID(), new Login(player, type, deadline, known, now + RETRY_INTERVAL, true));
                if (!login.retrying()) player.sendSystemMessage(Component.translatable("nilo.retry_room"));
                return;
            }
        }
        player.sendSystemMessage(Component.translatable(result == CompanionArrival.Result.NO_ROOM
                ? "nilo.no_room" : "nilo.unavailable"));
    }

    private void cancelPending(MinecraftServer server, UUID owner) {
        logins.remove(owner);
        Pending request = pending.remove(owner);
        if (request == null) return;
        ServerLevel origin = server.getLevel(request.bond().location().dimension());
        if (origin != null) origin.getChunkSource().removeRegionTicket(RECALL, new ChunkPos(request.bond().location().pos()), 2, owner);
    }

    /** Cancele antes de a região ficar inativa. O trabalho não passa para outra conexão. */
    public static void stopPlayerTasks(ServerPlayer player) {
        AiOrders.cancel(player);
        var server = player.server;
        var data = server.overworld().getDataStorage().get(FACTORY, FILE);
        if (data == null) return;
        var id = player.getUUID();
        // Um evento tardio da conexão anterior não pode cancelar a nova.
        var current = server.getPlayerList().getPlayer(id);
        if (current != null && current != player) return;
        data.monitor.stop(id);
        data.cancelPending(server, id);
        var bond = data.owners.get(id);
        if (bond == null) return;
        var nilo = loaded(player, bond);
        if (nilo != null) nilo.leaveWorld(player);
    }

    private void processLogins(MinecraftServer server) {
        for (var entry : Map.copyOf(logins).entrySet()) {
            UUID id = entry.getKey();
            Login login = entry.getValue();
            ServerPlayer player = login.player();
            Bond bond = owners.get(id);
            if (player != server.getPlayerList().getPlayer(id) || !player.isAlive() || player.isSpectator()
                    || (login.known() != null && (bond == null || !login.known().equals(bond.entity())))) {
                logins.remove(id);
                continue;
            }
            int now = server.getTickCount();
            if (now < login.nextTry()) continue;
            var level = player.serverLevel();
            if (level.isLoaded(player.blockPosition()) && level.areEntitiesLoaded(player.chunkPosition().toLong())) {
                logins.remove(id);
                request(player, login.type(), login);
            } else if (server.getTickCount() >= login.deadline()) {
                logins.remove(id);
                player.sendSystemMessage(Component.translatable("nilo.unavailable"));
            }
        }
    }

    public static void tick(MinecraftServer server) {
        NiloBonds data = server.overworld().getDataStorage().get(FACTORY, FILE);
        if (data == null) return;
        data.monitor.tick(server);
        if (!data.logins.isEmpty()) data.processLogins(server);
        if (data.pending.isEmpty()) return;
        for (var entry : Map.copyOf(data.pending).entrySet()) {
            UUID owner = entry.getKey();
            ServerPlayer player = server.getPlayerList().getPlayer(owner);
            Bond bond = data.owners.get(owner);
            Pending request = entry.getValue();
            if (player != request.player() || !player.isAlive() || player.isSpectator()
                    || bond == null || !bond.entity().equals(request.bond().entity())) {
                data.cancelPending(server, owner);
                continue;
            }
            NiloEntity companion = loaded(player, bond);
            if (companion != null) {
                data.cancelPending(server, owner);
                data.arrive(player, companion, request.type(), request.login());
            } else if (server.getTickCount() >= request.deadline()) {
                data.cancelPending(server, owner);
                BlockPos pos = bond.location().pos();
                player.sendSystemMessage(Component.translatable("nilo.missing", bond.location().dimension().location().toString(),
                        pos.getX(), pos.getY(), pos.getZ()));
            }
        }
    }
}
