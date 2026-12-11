package dev.javaroot.antixray.ore.mask;

import com.github.retrooper.packetevents.protocol.world.chunk.BaseChunk;
import com.github.retrooper.packetevents.protocol.world.chunk.Column;
import com.github.retrooper.packetevents.protocol.world.chunk.impl.v_1_18.Chunk_v1_18;
import com.github.retrooper.packetevents.protocol.world.chunk.palette.DataPalette;
import dev.javaroot.antixray.ore.cfg.OreCfg;
import org.bukkit.World;

public final class OreMask {

    public record MaskRes(int hiddenOres, int modifiedBlocks) {
        public boolean changed() {
            return modifiedBlocks > 0;
        }
    }

    private OreMask() {
    }

    public static MaskRes maskChunk(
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
        int hidden = maskMode1(col, cfg, pal, env, worldMinY, worldMaxYExcl);
        return new MaskRes(hidden, hidden);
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
            if (isSkippable(sec, pal, false)) {
                continue;
            }
            BaseChunk belowSec = secIdx > 0 ? secs[secIdx - 1] : null;
            BaseChunk aboveSec = secIdx + 1 < secs.length ? secs[secIdx + 1] : null;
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
                        if (isBuriedFast(sec, belowSec, aboveSec, pal, lx, ly, lz)) {
                            sec.set(lx, ly, lz, repId);
                            hidden++;
                        }
                    }
                }
            }
        }
        return hidden;
    }

    public static MaskRes maskMode2(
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
            return new MaskRes(0, 0);
        }
        BaseChunk[] secs = col.getChunks();
        if (secs == null || secs.length == 0) {
            return new MaskRes(0, 0);
        }

        int minY = Math.max(worldMinY + 1, cfg.minY());
        int maxY = Math.min(worldMaxYExcl - 2, cfg.maxY());
        if (minY > maxY) {
            return new MaskRes(0, 0);
        }

        int baseX = col.getX() << 4;
        int baseZ = col.getZ() << 4;
        int hidden = 0;
        int modified = 0;
        int minSec = Math.max(0, (minY - worldMinY) >> 4);
        int maxSec = Math.min(secs.length - 1, (maxY - worldMinY) >> 4);

        for (int secIdx = minSec; secIdx <= maxSec; secIdx++) {
            BaseChunk sec = secs[secIdx];
            if (isSkippable(sec, pal, true)) {
                continue;
            }
            BaseChunk belowSec = secIdx > 0 ? secs[secIdx - 1] : null;
            BaseChunk aboveSec = secIdx + 1 < secs.length ? secs[secIdx + 1] : null;
            int secBaseY = worldMinY + (secIdx << 4);
            int yStart = Math.max(0, minY - secBaseY);
            int yEnd = Math.min(15, maxY - secBaseY);

            for (int ly = yStart; ly <= yEnd; ly++) {
                int y = secBaseY + ly;
                int repId = pal.replacementId(env, y);
                for (int lz = 1; lz < 15; lz++) {
                    for (int lx = 1; lx < 15; lx++) {
                        int id = sec.getBlockId(lx, ly, lz);
                        if (pal.isOpen(id) || !isBuriedFast(sec, belowSec, aboveSec, pal, lx, ly, lz)) {
                            continue;
                        }
                        int fakeId = fakePool.pickFake(worldSeed, env, baseX + lx, y, baseZ + lz);
                        if (fakeId > 0) {
                            sec.set(lx, ly, lz, fakeId);
                            modified++;
                            if (pal.isOre(id)) {
                                hidden++;
                            }
                        } else if (pal.isOre(id)) {
                            sec.set(lx, ly, lz, repId);
                            modified++;
                            hidden++;
                        }
                    }
                }
            }
        }
        return new MaskRes(hidden, modified);
    }

    private static boolean isBuriedFast(
            BaseChunk sec,
            BaseChunk belowSec,
            BaseChunk aboveSec,
            OrePal.Table pal,
            int lx,
            int ly,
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
                : (belowSec != null ? belowSec.getBlockId(lx, 15, lz) : 0);
        if (pal.isOpen(belowId)) {
            return false;
        }
        int aboveId = ly < 15
                ? sec.getBlockId(lx, ly + 1, lz)
                : (aboveSec != null ? aboveSec.getBlockId(lx, 0, lz) : 0);
        return !pal.isOpen(aboveId);
    }

    private static boolean isSkippable(BaseChunk sec, OrePal.Table pal, boolean mode2) {
        if (sec == null) {
            return true;
        }
        if (sec instanceof Chunk_v1_18 c) {
            DataPalette dp = c.getChunkData();
            if (dp != null && dp.storage == null && dp.palette != null) {
                int id = dp.palette.idToState(0);
                return pal.isOpen(id) || (!mode2 && !pal.isOre(id));
            }
            return false;
        }
        return sec.isEmpty();
    }
}
