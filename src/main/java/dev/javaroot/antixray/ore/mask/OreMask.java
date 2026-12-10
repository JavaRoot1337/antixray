package dev.javaroot.antixray.ore.mask;

import com.github.retrooper.packetevents.protocol.world.chunk.BaseChunk;
import com.github.retrooper.packetevents.protocol.world.chunk.Column;
import dev.javaroot.antixray.ore.cfg.OreCfg;
import org.bukkit.World;

public final class OreMask {

    private OreMask() {
    }

    public static int maskChunk(
            Column col,
            OreCfg cfg,
            OrePal.Table pal,
            FakeGen.WeightedPool fakePool,
            World.Environment env,
            long worldSeed,
            int worldMinY,
            int worldMaxYExcl
    ) {
        if (cfg.engineMode() == 2 && fakePool != null) {
            return maskMode2(col, cfg, pal, fakePool, env, worldSeed, worldMinY, worldMaxYExcl);
        }
        return maskMode1(col, cfg, pal, env, worldMinY, worldMaxYExcl);
    }

    public static int maskMode1(
            Column col,
            OreCfg cfg,
            OrePal.Table pal,
            World.Environment env,
            int worldMinY,
            int worldMaxYExcl
    ) {
        if (col == null || !col.isFullChunk()) {
            return 0;
        }
        BaseChunk[] secs = col.getChunks();
        if (secs == null || secs.length == 0) {
            return 0;
        }

        int minY = Math.max(worldMinY + 1, cfg.minY());
        int maxY = Math.min(worldMaxYExcl - 2, cfg.maxY());
        if (minY > maxY) {
            return 0;
        }

        int hidden = 0;
        int minSec = Math.max(0, (minY - worldMinY) >> 4);
        int maxSec = Math.min(secs.length - 1, (maxY - worldMinY) >> 4);

        for (int secIdx = minSec; secIdx <= maxSec; secIdx++) {
            BaseChunk sec = secs[secIdx];
            if (sec == null || sec.isEmpty()) {
                continue;
            }
            int secBaseY = worldMinY + (secIdx << 4);
            int yStart = Math.max(0, minY - secBaseY);
            int yEnd = Math.min(15, maxY - secBaseY);

            for (int ly = yStart; ly <= yEnd; ly++) {
                int y = secBaseY + ly;
                int repId = pal.replacementId(env, y);
                for (int lz = 1; lz < 15; lz++) {
                    for (int lx = 1; lx < 15; lx++) {
                        int id = sec.getBlockId(lx, ly, lz);
                        if (!pal.isOre(id)) {
                            continue;
                        }
                        if (isBuried(secs, sec, pal, worldMinY, secIdx, lx, ly, y, lz)) {
                            sec.set(lx, ly, lz, repId);
                            hidden++;
                        }
                    }
                }
            }
        }
        return hidden;
    }

    public static int maskMode2(
            Column col,
            OreCfg cfg,
            OrePal.Table pal,
            FakeGen.WeightedPool fakePool,
            World.Environment env,
            long worldSeed,
            int worldMinY,
            int worldMaxYExcl
    ) {
        if (col == null || !col.isFullChunk()) {
            return 0;
        }
        BaseChunk[] secs = col.getChunks();
        if (secs == null || secs.length == 0) {
            return 0;
        }

        int minY = Math.max(worldMinY + 1, cfg.minY());
        int maxY = Math.min(worldMaxYExcl - 2, cfg.maxY());
        if (minY > maxY) {
            return 0;
        }

        int baseX = col.getX() << 4;
        int baseZ = col.getZ() << 4;
        int hidden = 0;
        int minSec = Math.max(0, (minY - worldMinY) >> 4);
        int maxSec = Math.min(secs.length - 1, (maxY - worldMinY) >> 4);

        for (int secIdx = minSec; secIdx <= maxSec; secIdx++) {
            BaseChunk sec = secs[secIdx];
            if (sec == null || sec.isEmpty()) {
                continue;
            }
            int secBaseY = worldMinY + (secIdx << 4);
            int yStart = Math.max(0, minY - secBaseY);
            int yEnd = Math.min(15, maxY - secBaseY);

            for (int ly = yStart; ly <= yEnd; ly++) {
                int y = secBaseY + ly;
                int repId = pal.replacementId(env, y);
                for (int lz = 1; lz < 15; lz++) {
                    for (int lx = 1; lx < 15; lx++) {
                        int id = sec.getBlockId(lx, ly, lz);
                        if (pal.isOpen(id)) {
                            continue;
                        }
                        if (!isBuried(secs, sec, pal, worldMinY, secIdx, lx, ly, y, lz)) {
                            continue;
                        }
                        int fakeId = fakePool.pickFake(worldSeed, env, baseX + lx, y, baseZ + lz);
                        if (fakeId > 0) {
                            sec.set(lx, ly, lz, fakeId);
                            if (pal.isOre(id)) {
                                hidden++;
                            }
                        } else if (pal.isOre(id)) {
                            sec.set(lx, ly, lz, repId);
                            hidden++;
                        }
                    }
                }
            }
        }
        return hidden;
    }

    private static boolean isBuried(
            BaseChunk[] secs,
            BaseChunk sec,
            OrePal.Table pal,
            int worldMinY,
            int secIdx,
            int lx,
            int ly,
            int y,
            int lz
    ) {
        if (pal.isOpen(sec.getBlockId(lx - 1, ly, lz))
                || pal.isOpen(sec.getBlockId(lx + 1, ly, lz))
                || pal.isOpen(sec.getBlockId(lx, ly, lz - 1))
                || pal.isOpen(sec.getBlockId(lx, ly, lz + 1))) {
            return false;
        }
        int belowId = ly > 0
                ? sec.getBlockId(lx, ly - 1, lz)
                : blockAt(secs, secIdx - 1, lx, 15, lz);
        if (pal.isOpen(belowId)) {
            return false;
        }
        int aboveId = ly < 15
                ? sec.getBlockId(lx, ly + 1, lz)
                : blockAt(secs, secIdx + 1, lx, 0, lz);
        return !pal.isOpen(aboveId);
    }

    private static int blockAt(BaseChunk[] secs, int secIdx, int lx, int ly, int lz) {
        if (secIdx < 0 || secIdx >= secs.length) {
            return 0;
        }
        BaseChunk chunk = secs[secIdx];
        return chunk == null ? 0 : chunk.getBlockId(lx, ly, lz);
    }
}
