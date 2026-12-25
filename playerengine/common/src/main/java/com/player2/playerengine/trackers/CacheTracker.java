package com.player2.playerengine.trackers;

import com.player2.playerengine.PlayerEngineController;
import com.player2.playerengine.automaton.api.cache.IWorldData;

public class CacheTracker {
    PlayerEngineController mod;
    private long lastProcTime = 0;
    private final long updateTime = 1_000_000_000L; // 1 sec

    public CacheTracker(PlayerEngineController mod) {
        this.mod = mod;
    }

    private void addCurrentPosToCache() {
        IWorldData worldData = mod.getBaritone().getWorldProvider().getCurrentWorld();
        var pos = mod.getPlayer().blockPosition();
        worldData.addBlockPosToCache(pos.getX(), pos.getZ());
    }

    public void tick() {
        long curTime = System.nanoTime();
        if (curTime < lastProcTime + updateTime) {
            return;
        }
        lastProcTime = System.nanoTime();
        addCurrentPosToCache();
    }

}