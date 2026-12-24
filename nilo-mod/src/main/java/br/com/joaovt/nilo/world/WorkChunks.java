package br.com.joaovt.nilo.world;

import java.util.Comparator;
import java.util.UUID;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.TicketType;
import net.minecraft.world.level.ChunkPos;

/** Um único ticket móvel por companheiro. Expira sozinho caso o ciclo de vida seja interrompido. */
final class WorkChunks {
    private static final TicketType<UUID> TICKET = TicketType.create("nilo_work", Comparator.<UUID>naturalOrder(), 80);
    // Dois chunks com entidades ativas em torno do centro. A próxima borda já pode receber o Nilo.
    private static final int RADIUS = 4;
    private ServerLevel level;
    private ChunkPos center;
    private UUID id;
    private long refresh;

    void follow(ServerLevel current, NiloEntity nilo) {
        if (!nilo.settings.loadChunks()) return;
        ChunkPos next = nilo.chunkPosition();
        if (current != level || !next.equals(center)) {
            // Adquirir a nova região antes de soltar a anterior evita uma janela de descarga.
            current.getChunkSource().addRegionTicket(TICKET, next, RADIUS, nilo.getUUID());
            release();
            center = next;
            level = current;
            id = nilo.getUUID();
        } else {
            if (current.getGameTime() < refresh) return;
            current.getChunkSource().addRegionTicket(TICKET, center, RADIUS, id);
        }
        refresh = current.getGameTime() + 30;
    }

    boolean active() { return center != null; }

    void release() {
        if (center != null) level.getChunkSource().removeRegionTicket(TICKET, center, RADIUS, id);
        center = null;
        level = null;
        id = null;
        refresh = 0;
    }
}
