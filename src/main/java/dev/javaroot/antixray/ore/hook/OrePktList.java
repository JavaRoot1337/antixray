package dev.javaroot.antixray.ore.hook;

import com.github.retrooper.packetevents.event.PacketListenerAbstract;
import com.github.retrooper.packetevents.event.PacketListenerPriority;
import com.github.retrooper.packetevents.event.PacketSendEvent;
import com.github.retrooper.packetevents.protocol.packettype.PacketType;
import com.github.retrooper.packetevents.protocol.world.chunk.Column;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerChunkData;
import dev.javaroot.antixray.cfg.Cfg;
import dev.javaroot.antixray.det.list.BreakList;
import dev.javaroot.antixray.ore.cfg.OreCfg;
import dev.javaroot.antixray.ore.mask.FakeGen;
import dev.javaroot.antixray.ore.mask.OreMask;
import dev.javaroot.antixray.ore.mask.OrePal;
import dev.javaroot.antixray.sess.Sess;
import dev.javaroot.antixray.sess.SessList;
import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.World;
import org.bukkit.entity.Player;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Supplier;

public final class OrePktList extends PacketListenerAbstract {

    public record WorldMeta(String name, World.Environment env, int minY, int maxY, long seed) {
    }

    private final Supplier<Cfg> cfgSup;
    private final SessList sessList;
    private final OrePal orePal;
    private final FakeGen fakeGen;
    private final Map<String, WorldMeta> worldMeta = new ConcurrentHashMap<>();

    public OrePktList(Supplier<Cfg> cfgSup, SessList sessList, OrePal orePal, FakeGen fakeGen) {
        super(PacketListenerPriority.NORMAL);
        this.cfgSup = cfgSup;
        this.sessList = sessList;
        this.orePal = orePal;
        this.fakeGen = fakeGen;
        for (World w : Bukkit.getWorlds()) {
            cacheWorld(w);
        }
    }

    public void cacheWorld(World w) {
        if (w != null) {
            worldMeta.put(w.getName(), new WorldMeta(w.getName(), w.getEnvironment(), w.getMinHeight(), w.getMaxHeight(), w.getSeed()));
        }
    }

    @Override
    public void onPacketSend(PacketSendEvent e) {
        if (e.getPacketType() != PacketType.Play.Server.CHUNK_DATA || !(e.getPlayer() instanceof Player p)) {
            return;
        }
        Cfg full = cfgSup.get();
        OreCfg cfg = full.ore();
        if (!cfg.enabled()) {
            return;
        }
        if (full.gen().bypassPerm() && p.hasPermission(BreakList.PERM_BYPASS)) {
            return;
        }
        Sess sess = sessList.get(p.getUniqueId());
        GameMode gm = sess != null ? sess.gameMode() : p.getGameMode();
        if (full.gen().ignoreCreative() && gm == GameMode.CREATIVE) {
            return;
        }
        if (cfg.ignoreSpectator() && gm == GameMode.SPECTATOR) {
            return;
        }

        WorldMeta meta = resolveWorld(p, sess);
        if (meta == null || !cfg.isWorldEnabled(meta.name())) {
            return;
        }

        WrapperPlayServerChunkData pkt = new WrapperPlayServerChunkData(e);
        Column col = pkt.getColumn();
        if (col == null || !col.isFullChunk()) {
            return;
        }

        var ver = e.getUser().getClientVersion();
        OrePal.Table pal = orePal.table(ver);
        FakeGen.WeightedPool fakePool = cfg.engineMode() == 2 ? fakeGen.pool(ver) : null;
        OreMask.MaskRes res = OreMask.maskChunk(col, cfg, pal, fakePool, meta.env(), meta.seed(), meta.minY(), meta.maxY());
        if (res.changed()) {
            pkt.setColumn(col);
            e.markForReEncode(true);
        }
    }

    private WorldMeta resolveWorld(Player p, Sess sess) {
        World w = p.getWorld();
        if (w != null) {
            return worldMeta.computeIfAbsent(
                    w.getName(),
                    k -> new WorldMeta(w.getName(), w.getEnvironment(), w.getMinHeight(), w.getMaxHeight(), w.getSeed())
            );
        }
        String wName = sess != null ? sess.curWorld() : null;
        return wName != null ? worldMeta.get(wName) : null;
    }
}
