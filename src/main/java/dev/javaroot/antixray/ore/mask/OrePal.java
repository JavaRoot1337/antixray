package dev.javaroot.antixray.ore.mask;

import com.github.retrooper.packetevents.protocol.player.ClientVersion;
import com.github.retrooper.packetevents.protocol.world.states.WrappedBlockState;
import com.github.retrooper.packetevents.protocol.world.states.type.StateType;
import com.github.retrooper.packetevents.protocol.world.states.type.StateTypes;
import dev.javaroot.antixray.ore.cfg.OreCfg;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.World;

import java.util.HashSet;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

public final class OrePal {

    private volatile Set<StateType> oreTypes;
    private volatile Set<StateType> occTypes;
    private volatile boolean[] matOreFlags = new boolean[Material.values().length];
    private volatile boolean[] matOccFlags = new boolean[Material.values().length];
    private final Map<ClientVersion, Table> tables = new ConcurrentHashMap<>();

    public OrePal(OreCfg cfg) {
        reload(cfg);
    }

    public void reload(OreCfg cfg) {
        this.oreTypes = resolveTypes(cfg.hiddenOres());
        this.occTypes = collectOcc();
        Material[] vals = Material.values();
        boolean[] ores = new boolean[vals.length];
        boolean[] occ = new boolean[vals.length];
        boolean hasServer = Bukkit.getServer() != null;
        for (Material mat : vals) {
            int idx = mat.ordinal();
            ores[idx] = cfg.hiddenOres().contains(mat);
            occ[idx] = !mat.isLegacy() && (!hasServer || (mat.isBlock() && mat.isOccluding()));
        }
        this.matOreFlags = ores;
        this.matOccFlags = occ;
        this.tables.clear();
    }

    public boolean isOreMat(Material mat) {
        return mat != null && matOreFlags[mat.ordinal()];
    }

    public boolean isOccMat(Material mat) {
        return mat != null && matOccFlags[mat.ordinal()];
    }

    public Table table(ClientVersion ver) {
        ClientVersion key = ver != null ? ver : ClientVersion.getLatest();
        return tables.computeIfAbsent(key, v -> buildTable(v, oreTypes, occTypes));
    }

    public static StateType resolveType(Material mat) {
        if (mat == null) {
            return null;
        }
        String lower = mat.name().toLowerCase(Locale.ROOT);
        StateType byKey = StateTypes.getByName("minecraft:" + lower);
        return byKey != null ? byKey : StateTypes.getByName(lower);
    }

    private static Set<StateType> resolveTypes(Set<Material> mats) {
        if (mats == null || mats.isEmpty()) {
            return Set.of();
        }
        Set<StateType> out = new HashSet<>();
        for (Material mat : mats) {
            StateType type = resolveType(mat);
            if (type != null) {
                out.add(type);
            }
        }
        return Set.copyOf(out);
    }

    private static Set<StateType> collectOcc() {
        Set<StateType> set = new HashSet<>();
        if (Bukkit.getServer() != null) {
            for (Material mat : Material.values()) {
                if (mat.isLegacy() || !mat.isBlock() || !mat.isOccluding()) {
                    continue;
                }
                StateType type = resolveType(mat);
                if (type != null) {
                    set.add(type);
                }
            }
        } else {
            for (StateType type : StateTypes.values()) {
                if (!type.isAir() && type.isSolid() && type.isBlocking() && !type.exceedsCube()) {
                    set.add(type);
                }
            }
        }
        return Set.copyOf(set);
    }

    private static Table buildTable(ClientVersion ver, Set<StateType> ores, Set<StateType> occSet) {
        int maxId = 0;
        int airStreak = 0;
        for (int id = 1; id < 65536; id++) {
            if (WrappedBlockState.getByGlobalId(ver, id, false).getType() == StateTypes.AIR) {
                airStreak++;
                if (id > 1024 && airStreak >= 512) {
                    break;
                }
            } else {
                airStreak = 0;
                maxId = id;
            }
        }

        boolean[] oreIds = new boolean[maxId + 1];
        boolean[] occIds = new boolean[maxId + 1];
        boolean[] fluidOrAirIds = new boolean[maxId + 1];
        fluidOrAirIds[0] = true;
        for (int id = 1; id <= maxId; id++) {
            StateType type = WrappedBlockState.getByGlobalId(ver, id, false).getType();
            if (type == StateTypes.AIR || type == StateTypes.CAVE_AIR || type == StateTypes.VOID_AIR
                    || type == StateTypes.WATER || type == StateTypes.LAVA) {
                fluidOrAirIds[id] = true;
                continue;
            }
            oreIds[id] = ores.contains(type);
            occIds[id] = occSet.contains(type);
            if (!occIds[id]) {
                fluidOrAirIds[id] = true;
            }
        }

        int stoneId = defaultId(ver, StateTypes.STONE);
        int deepslateId = defaultId(ver, StateTypes.DEEPSLATE);
        int netherId = defaultId(ver, StateTypes.NETHERRACK);
        int endId = defaultId(ver, StateTypes.END_STONE);
        return new Table(ver, oreIds, occIds, fluidOrAirIds, stoneId, deepslateId, netherId, endId);
    }

    private static int defaultId(ClientVersion ver, StateType type) {
        return WrappedBlockState.getDefaultState(ver, type, false).getGlobalId();
    }

    public static final class Table {

        private final ClientVersion ver;
        private final boolean[] oreIds;
        private final boolean[] occIds;
        private final boolean[] openIds;
        private final int stoneId;
        private final int deepslateId;
        private final int netherrackId;
        private final int endStoneId;

        private Table(
                ClientVersion ver,
                boolean[] oreIds,
                boolean[] occIds,
                boolean[] openIds,
                int stoneId,
                int deepslateId,
                int netherrackId,
                int endStoneId
        ) {
            this.ver = ver;
            this.oreIds = oreIds;
            this.occIds = occIds;
            this.openIds = openIds;
            this.stoneId = stoneId;
            this.deepslateId = deepslateId;
            this.netherrackId = netherrackId;
            this.endStoneId = endStoneId;
        }

        public ClientVersion version() {
            return ver;
        }

        public boolean isOre(int id) {
            return id > 0 && id < oreIds.length && oreIds[id];
        }

        public boolean isOcc(int id) {
            return id > 0 && id < occIds.length && occIds[id];
        }

        public boolean isOpen(int id) {
            return id <= 0 || id >= openIds.length || openIds[id];
        }

        public int stoneId() {
            return stoneId;
        }

        public int deepslateId() {
            return deepslateId;
        }

        public int netherrackId() {
            return netherrackId;
        }

        public int endStoneId() {
            return endStoneId;
        }

        public int replacementId(int y) {
            return y >= 0 ? stoneId : deepslateId;
        }

        public int replacementId(World.Environment env, int y) {
            if (env == World.Environment.NETHER) {
                return netherrackId;
            }
            if (env == World.Environment.THE_END) {
                return endStoneId;
            }
            return replacementId(y);
        }

        public int stateId(Material mat) {
            StateType type = resolveType(mat);
            return type == null ? stoneId : defaultId(ver, type);
        }
    }
}
