package dev.javaroot.antixray.ore.mask;

import com.github.retrooper.packetevents.protocol.player.ClientVersion;
import dev.javaroot.antixray.ore.cfg.OreCfg;
import org.bukkit.Material;
import org.bukkit.World;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

public final class FakeGen {

    private final OrePal orePal;
    private volatile Map<Material, Integer> weights;
    private volatile long salt;
    private final Map<ClientVersion, WeightedPool> pools = new ConcurrentHashMap<>();

    public FakeGen(OreCfg cfg, OrePal orePal) {
        this.orePal = orePal;
        reload(cfg);
    }

    public void reload(OreCfg cfg) {
        this.weights = cfg.fakeWeights();
        this.salt = cfg.fakeSeedSalt();
        this.pools.clear();
    }

    public WeightedPool pool(ClientVersion ver) {
        ClientVersion key = ver != null ? ver : ClientVersion.getLatest();
        return pools.computeIfAbsent(key, this::buildPool);
    }

    private WeightedPool buildPool(ClientVersion ver) {
        OrePal.Table tbl = orePal.table(ver);
        List<Integer> overIds = new ArrayList<>();
        List<Integer> overW = new ArrayList<>();
        List<Integer> netherIds = new ArrayList<>();
        List<Integer> netherW = new ArrayList<>();

        for (Map.Entry<Material, Integer> entry : weights.entrySet()) {
            int w = entry.getValue();
            if (w <= 0) {
                continue;
            }
            Material mat = entry.getKey();
            int id = tbl.stateId(mat);
            if (isNetherMat(mat)) {
                netherIds.add(id);
                netherW.add(w);
            } else {
                overIds.add(id);
                overW.add(w);
            }
        }

        if (netherIds.isEmpty()) {
            netherIds.add(tbl.stateId(Material.NETHER_GOLD_ORE));
            netherW.add(50);
            netherIds.add(tbl.stateId(Material.NETHER_QUARTZ_ORE));
            netherW.add(45);
            netherIds.add(tbl.stateId(Material.ANCIENT_DEBRIS));
            netherW.add(5);
        }

        return new WeightedPool(
                salt,
                toCumulative(overIds, overW),
                toCumulative(netherIds, netherW)
        );
    }

    private static boolean isNetherMat(Material mat) {
        return mat == Material.NETHER_GOLD_ORE || mat == Material.NETHER_QUARTZ_ORE || mat == Material.ANCIENT_DEBRIS;
    }

    private static CumTable toCumulative(List<Integer> ids, List<Integer> weights) {
        if (ids.isEmpty()) {
            return new CumTable(new int[0], new int[0], 0);
        }
        int[] idArr = new int[ids.size()];
        int[] cum = new int[ids.size()];
        int sum = 0;
        for (int i = 0; i < ids.size(); i++) {
            idArr[i] = ids.get(i);
            sum += weights.get(i);
            cum[i] = sum;
        }
        return new CumTable(idArr, cum, sum);
    }

    public static long coordHash(long seed, int x, int y, int z) {
        long h = seed ^ (x * 0x9E3779B97F4A7C15L) ^ (y * 0xBF58476D1CE4E5B9L) ^ (z * 0x94D049BB133111EBL);
        h = (h ^ (h >>> 30)) * 0xBF58476D1CE4E5B9L;
        h = (h ^ (h >>> 27)) * 0x94D049BB133111EBL;
        return h ^ (h >>> 31);
    }

    private record CumTable(int[] ids, int[] cumWeights, int totalWeight) {
        int pick(long hash) {
            if (totalWeight <= 0) {
                return 0;
            }
            int roll = (int) Long.remainderUnsigned(hash, totalWeight);
            for (int i = 0; i < cumWeights.length; i++) {
                if (roll < cumWeights[i]) {
                    return ids[i];
                }
            }
            return ids[ids.length - 1];
        }
    }

    public static final class WeightedPool {

        private final long salt;
        private final CumTable overworld;
        private final CumTable nether;

        private WeightedPool(long salt, CumTable overworld, CumTable nether) {
            this.salt = salt;
            this.overworld = overworld;
            this.nether = nether;
        }

        public int pickFake(long worldSeed, World.Environment env, int x, int y, int z) {
            long h = coordHash(worldSeed ^ salt, x, y, z);
            if (((h >>> 8) & 3L) != 0L) {
                return 0;
            }
            CumTable tbl = env == World.Environment.NETHER ? nether : overworld;
            return tbl.pick(h >>> 16);
        }
    }
}
