package dev.javaroot.antixray.ore.mask;

import dev.javaroot.antixray.plat.world.Pos;

import java.util.Iterator;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

public final class OreCache {

    public record ChunkEntry(int hiddenOres, long maskedAtMs) {
    }

    private record WorldChunk(String world, long chunkKey) {
    }

    private final Map<String, Map<Long, ChunkEntry>> worldChunks = new ConcurrentHashMap<>();
    private final Map<UUID, Set<WorldChunk>> playerChunks = new ConcurrentHashMap<>();

    public void markProcessed(UUID plrId, String wName, int cx, int cz, int hiddenOres) {
        if (plrId == null || wName == null) {
            return;
        }
        long cKey = Pos.packChunk(cx, cz);
        worldChunks.computeIfAbsent(wName, w -> new ConcurrentHashMap<>())
                .put(cKey, new ChunkEntry(hiddenOres, System.currentTimeMillis()));
        playerChunks.computeIfAbsent(plrId, k -> ConcurrentHashMap.newKeySet())
                .add(new WorldChunk(wName, cKey));
    }

    public boolean isProcessed(String wName, int cx, int cz) {
        if (wName == null) {
            return false;
        }
        Map<Long, ChunkEntry> wMap = worldChunks.get(wName);
        return wMap != null && wMap.containsKey(Pos.packChunk(cx, cz));
    }

    public int cachedChunkCount() {
        int sum = 0;
        for (Map<Long, ChunkEntry> wMap : worldChunks.values()) {
            sum += wMap.size();
        }
        return sum;
    }

    public void unloadChunk(String wName, int cx, int cz) {
        if (wName == null) {
            return;
        }
        long cKey = Pos.packChunk(cx, cz);
        Map<Long, ChunkEntry> wMap = worldChunks.get(wName);
        if (wMap != null) {
            wMap.remove(cKey);
            if (wMap.isEmpty()) {
                worldChunks.remove(wName, wMap);
            }
        }
    }

    public void unloadPlayerChunk(UUID plrId, String wName, int cx, int cz) {
        if (plrId == null || wName == null) {
            return;
        }
        long cKey = Pos.packChunk(cx, cz);
        Set<WorldChunk> set = playerChunks.get(plrId);
        if (set != null) {
            set.remove(new WorldChunk(wName, cKey));
        }
    }

    public void clearWorld(UUID plrId, String wName) {
        if (plrId == null || wName == null) {
            return;
        }
        Set<WorldChunk> set = playerChunks.get(plrId);
        if (set == null || set.isEmpty()) {
            return;
        }
        Iterator<WorldChunk> it = set.iterator();
        while (it.hasNext()) {
            if (it.next().world().equals(wName)) {
                it.remove();
            }
        }
    }

    public void clearPlayer(UUID plrId) {
        if (plrId != null) {
            playerChunks.remove(plrId);
        }
    }

    public void clearAll() {
        worldChunks.clear();
        playerChunks.clear();
    }
}
