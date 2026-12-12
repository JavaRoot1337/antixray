package dev.javaroot.antixray.ore.list;

import com.github.retrooper.packetevents.PacketEvents;
import com.github.retrooper.packetevents.protocol.world.states.WrappedBlockState;
import com.github.retrooper.packetevents.util.Vector3i;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerBlockChange;
import dev.javaroot.antixray.cfg.Cfg;
import dev.javaroot.antixray.ore.cfg.OreCfg;
import dev.javaroot.antixray.plat.sched.Exec;
import dev.javaroot.antixray.plat.world.Pos;
import dev.javaroot.antixray.sess.Sess;
import dev.javaroot.antixray.sess.SessList;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.data.BlockData;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockExplodeEvent;
import org.bukkit.event.entity.EntityExplodeEvent;

import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Supplier;

public final class OreRevealList implements Listener {

    private final Supplier<Cfg> cfgSup;
    private final SessList sessList;
    private final Exec exec;
    private final Map<String, Map<Long, Long>> explodeCooldowns = new ConcurrentHashMap<>();

    public OreRevealList(Supplier<Cfg> cfgSup, SessList sessList, Exec exec) {
        this.cfgSup = cfgSup;
        this.sessList = sessList;
        this.exec = exec;
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onBreak(BlockBreakEvent e) {
        OreCfg cfg = cfgSup.get().ore();
        if (!cfg.enabled()) {
            return;
        }
        Block b = e.getBlock();
        World w = b.getWorld();
        if (!cfg.isWorldEnabled(w.getName())) {
            return;
        }
        int y = b.getY();
        if (y < cfg.minY() - 1 || y > cfg.maxY() + 1) {
            return;
        }
        revealNeighbors(w, b.getX(), y, b.getZ(), cfg);
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onEntityExplode(EntityExplodeEvent e) {
        OreCfg cfg = cfgSup.get().ore();
        World w = e.getLocation().getWorld();
        if (cfg.enabled() && w != null && cfg.isWorldEnabled(w.getName())) {
            revealExploded(w, e.blockList(), cfg);
        }
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onBlockExplode(BlockExplodeEvent e) {
        OreCfg cfg = cfgSup.get().ore();
        World w = e.getBlock().getWorld();
        if (cfg.enabled() && cfg.isWorldEnabled(w.getName())) {
            revealExploded(w, e.blockList(), cfg);
        }
    }

    private void revealExploded(World w, List<Block> blocks, OreCfg cfg) {
        if (blocks.isEmpty()) {
            return;
        }
        long cdMs = cfg.updateCooldownMs();
        long now = System.currentTimeMillis();
        String wName = w.getName();
        Map<Long, Long> wCooldowns = cdMs > 0
                ? explodeCooldowns.computeIfAbsent(wName, k -> new ConcurrentHashMap<>())
                : null;

        int wMin = w.getMinHeight();
        int wMax = w.getMaxHeight();
        Set<Long> seenChunks = new HashSet<>();
        Set<Long> targets = new HashSet<>();

        for (Block b : blocks) {
            int bx = b.getX();
            int by = b.getY();
            int bz = b.getZ();
            if (by < cfg.minY() - 1 || by > cfg.maxY() + 1) {
                continue;
            }
            if (wCooldowns != null) {
                long cKey = Pos.packChunk(bx >> 4, bz >> 4);
                if (seenChunks.add(cKey) && !tryAcquireCooldown(wCooldowns, cKey, now, cdMs)) {
                    continue;
                }
            }
            for (int[] off : Pos.DIRS) {
                int nx = bx + off[0];
                int ny = by + off[1];
                int nz = bz + off[2];
                if (ny < wMin || ny >= wMax || ny < cfg.minY() || ny > cfg.maxY()) {
                    continue;
                }
                if (targets.add(Pos.packBlock(nx, ny, nz))) {
                    revealSingle(w, nx, ny, nz, cfg);
                }
            }
        }
    }

    private void revealSingle(World w, int nx, int ny, int nz, OreCfg cfg) {
        exec.runRegionOwned(w, nx >> 4, nz >> 4, () -> {
            if (!w.isChunkLoaded(nx >> 4, nz >> 4)) {
                return;
            }
            Block nb = w.getBlockAt(nx, ny, nz);
            if (!needsReveal(nb.getType(), cfg)) {
                return;
            }
            sendRealBlock(w, nb, cfg.maxRadius());
        });
    }

    private static boolean tryAcquireCooldown(Map<Long, Long> map, long cKey, long now, long cdMs) {
        boolean[] acquired = {false};
        map.compute(cKey, (k, last) -> {
            if (last != null && now - last < cdMs) {
                return last;
            }
            acquired[0] = true;
            return now;
        });
        return acquired[0];
    }

    public static int[][] neighborOffsets() {
        return Pos.DIRS;
    }

    public static boolean needsReveal(Material mat, OreCfg cfg) {
        if (mat == null || mat.isAir()) {
            return false;
        }
        if (cfg.hiddenOres().contains(mat)) {
            return true;
        }
        return cfg.engineMode() == 2 && mat.isOccluding();
    }

    private void revealNeighbors(World w, int bx, int by, int bz, OreCfg cfg) {
        int wMin = w.getMinHeight();
        int wMax = w.getMaxHeight();
        boolean checkOresOnly = cfg.engineMode() != 2;
        if (checkOresOnly && Bukkit.isOwnedByCurrentRegion(w, bx >> 4, bz >> 4) && !hasAdjacentOre(w, bx, by, bz, cfg, wMin, wMax)) {
            return;
        }
        for (int[] off : Pos.DIRS) {
            int nx = bx + off[0];
            int ny = by + off[1];
            int nz = bz + off[2];
            if (ny < wMin || ny >= wMax || ny < cfg.minY() || ny > cfg.maxY()) {
                continue;
            }
            exec.runRegionOwned(w, nx >> 4, nz >> 4, () -> {
                if (!w.isChunkLoaded(nx >> 4, nz >> 4)) {
                    return;
                }
                Block nb = w.getBlockAt(nx, ny, nz);
                if (!needsReveal(nb.getType(), cfg)) {
                    return;
                }
                sendRealBlock(w, nb, cfg.maxRadius());
            });
        }
    }

    private static boolean hasAdjacentOre(World w, int bx, int by, int bz, OreCfg cfg, int wMin, int wMax) {
        for (int[] off : Pos.DIRS) {
            int nx = bx + off[0];
            int ny = by + off[1];
            int nz = bz + off[2];
            if (ny < wMin || ny >= wMax || ny < cfg.minY() || ny > cfg.maxY()) {
                continue;
            }
            if (!Bukkit.isOwnedByCurrentRegion(w, nx >> 4, nz >> 4)) {
                return true;
            }
            if (w.isChunkLoaded(nx >> 4, nz >> 4) && cfg.hiddenOres().contains(w.getBlockAt(nx, ny, nz).getType())) {
                return true;
            }
        }
        return false;
    }

    private void sendRealBlock(World w, Block nb, int maxRadius) {
        BlockData data = nb.getBlockData();
        Location loc = nb.getLocation();
        WrappedBlockState state = WrappedBlockState.getByString(data.getAsString());
        Vector3i vec = new Vector3i(nb.getX(), nb.getY(), nb.getZ());
        int ncx = nb.getX() >> 4;
        int ncz = nb.getZ() >> 4;
        String wName = w.getName();

        for (Sess s : sessList.all()) {
            if (!wName.equals(s.curWorld())) {
                continue;
            }
            Player p = Bukkit.getPlayer(s.uuid());
            if (p == null || !p.isOnline()) {
                continue;
            }
            exec.runEntity(p, () -> {
                if (!p.isOnline() || !p.getWorld().equals(w)) {
                    return;
                }
                if (Math.abs((p.getLocation().getBlockX() >> 4) - ncx) <= maxRadius
                        && Math.abs((p.getLocation().getBlockZ() >> 4) - ncz) <= maxRadius) {
                    if (state != null) {
                        PacketEvents.getAPI().getPlayerManager().sendPacket(p, new WrapperPlayServerBlockChange(vec, state.getGlobalId()));
                    } else {
                        p.sendBlockChange(loc, data);
                    }
                }
            });
        }
    }
}
