package com.player2.playerengine.trackers;

import com.player2.playerengine.PlayerEngineController;
import com.player2.playerengine.util.ChunkController;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ChunkPos;

import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

public class ChunkLoadingTracker {
    private Set<ChunkPos> chunks = new LinkedHashSet<>();
    private int ticks = 20;
    private long playerLastSeen = -1;
    private ServerLevel lastLevel;
    private final LivingEntity entity;

    public ChunkLoadingTracker(PlayerEngineController controller) {
        this.entity = controller.getEntity();
    }

    public boolean tick() {
        ticks--;
        if(ticks > 0)
            return false;
        ticks = 20;

        if (!(entity.level() instanceof ServerLevel currentLevel)) {
            return false;
        }
        if (lastLevel != null && lastLevel != currentLevel) {
            reset();
        }
        lastLevel = currentLevel;

        List players = currentLevel.getEntitiesOfClass(Player.class, entity.getBoundingBox().inflate(48, 48, 48));
        if(!players.isEmpty())
            playerLastSeen = System.currentTimeMillis();

        double x = entity.getX() / 16;
        double z = entity.getZ() / 16;

        Set<ChunkPos> next = new LinkedHashSet<>();
        next.add(new ChunkPos(Mth.floor(x), Mth.floor(z)));
        next.add(new ChunkPos(Mth.ceil(x), Mth.ceil(z)));
        next.add(new ChunkPos(Mth.floor(x), Mth.ceil(z)));
        next.add(new ChunkPos(Mth.ceil(x), Mth.floor(z)));

        for(ChunkPos chunk : next){
            if(!chunks.contains(chunk)){
                ChunkController.instance.load(currentLevel, entity.getUUID(), chunk.x, chunk.z);
            }
            chunks.remove(chunk);
        }

        for(ChunkPos chunk : chunks){
            ChunkController.instance.unload(currentLevel, entity.getUUID(), chunk.x, chunk.z);
        }

        this.chunks = next;
        return false;
    }

    public void reset() {
        ServerLevel target = lastLevel != null ? lastLevel
                : (entity.level() instanceof ServerLevel sl ? sl : null);
        if (target != null && !this.chunks.isEmpty()) {
            for (ChunkPos chunk : this.chunks) {
                ChunkController.instance.unload(target, entity.getUUID(), chunk.x, chunk.z);
            }
        }
        this.chunks.clear();
        this.lastLevel = null;
        this.playerLastSeen = 0;
    }
}
