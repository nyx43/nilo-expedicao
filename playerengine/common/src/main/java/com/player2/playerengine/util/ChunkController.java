package com.player2.playerengine.util;

import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Set;
import java.util.UUID;

public class ChunkController
{
    public static ChunkController instance = new ChunkController();

    private record ChunkKey(ResourceKey<Level> dimension, long pos) {}

    private HashMap<ChunkKey, Set<UUID>> loaded = new HashMap<>();

    public ChunkController(){
        instance = this;
    }

    public void clear(){
        loaded = new HashMap<>();
    }

    public void unload(ServerLevel world, UUID id, int xChunk, int zChunk) {
        ChunkKey key = new ChunkKey(world.dimension(), ChunkPos.asLong(xChunk, zChunk));
        Set<UUID> set = loaded.get(key);
        if(set == null)
            return;
        set.remove(id);
        if(set.isEmpty()){
            world.setChunkForced(xChunk, zChunk, false);
            loaded.remove(key);
        }
    }

    public void load(ServerLevel world, UUID id, int xChunk, int zChunk) {
        ChunkKey key = new ChunkKey(world.dimension(), ChunkPos.asLong(xChunk, zChunk));
        Set<UUID> set = loaded.computeIfAbsent(key, ignored -> new HashSet<>());
        if(set.add(id) && set.size() == 1){
            world.setChunkForced(xChunk, zChunk, true);
        }
    }

    public int size() {
        return loaded.size();
    }
}
