package dev.javaroot.antixray.ore.mask;

import com.github.retrooper.packetevents.protocol.world.chunk.BaseChunk;
import com.github.retrooper.packetevents.protocol.world.chunk.Column;
import dev.javaroot.antixray.ore.cfg.OreCfg;
import org.bukkit.World;

public final class OreMask {

    private OreMask() {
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
                        if (isAllSixOccluding(secs, pal, worldMinY, lx, y, lz)) {
                            sec.set(lx, ly, lz, repId);
                            hidden++;
                        }
                    }
                }
            }
        }
        return hidden;
    }

    private static boolean isAllSixOccluding(
            BaseChunk[] secs,
            OrePal.Table pal,
            int worldMinY,
            int lx,
            int y,
            int lz
    ) {
        return pal.isOcc(blockAt(secs, worldMinY, lx - 1, y, lz))
                && pal.isOcc(blockAt(secs, worldMinY, lx + 1, y, lz))
                && pal.isOcc(blockAt(secs, worldMinY, lx, y, lz - 1))
                && pal.isOcc(blockAt(secs, worldMinY, lx, y, lz + 1))
                && pal.isOcc(blockAt(secs, worldMinY, lx, y - 1, lz))
                && pal.isOcc(blockAt(secs, worldMinY, lx, y + 1, lz));
    }

    private static int blockAt(BaseChunk[] secs, int worldMinY, int lx, int y, int lz) {
        int secIdx = (y - worldMinY) >> 4;
        if (secIdx < 0 || secIdx >= secs.length) {
            return 0;
        }
        BaseChunk chunk = secs[secIdx];
        return chunk == null ? 0 : chunk.getBlockId(lx, y & 15, lz);
    }
}
