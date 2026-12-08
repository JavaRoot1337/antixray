package dev.javaroot.antixray.ore.cfg;

import dev.javaroot.antixray.cfg.MatParse;
import org.bukkit.Material;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.FileConfiguration;

import java.util.Collections;
import java.util.EnumMap;
import java.util.HashSet;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.logging.Logger;

public record OreCfg(
        boolean enabled,
        int engineMode,
        int maxRadius,
        long updateCooldownMs,
        int minY,
        int maxY,
        boolean ignoreSpectator,
        long fakeSeedSalt,
        WorldMode worldMode,
        Set<String> worlds,
        Set<Material> hiddenOres,
        Map<Material, Integer> fakeWeights
) {
    public enum WorldMode {
        WHITELIST,
        BLACKLIST
    }

    public boolean isWorldEnabled(String wName) {
        if (wName == null || wName.isBlank()) {
            return false;
        }
        boolean listed = worlds.contains(wName.trim().toLowerCase(Locale.ROOT));
        return worldMode == WorldMode.WHITELIST ? listed : !listed;
    }

    public static OreCfg load(FileConfiguration raw, Logger log) {
        if (raw == null) {
            return defaults();
        }
        ConfigurationSection sec = raw.getConfigurationSection("ore-hide");
        if (sec == null) {
            if (log != null) {
                log.warning("Секция ore-hide отсутствует в config.yml, применены значения по умолчанию");
            }
            return defaults();
        }
        boolean enabled = sec.getBoolean("enabled", true);
        int mode = sec.getInt("engine-mode", 1);
        if (mode != 1 && mode != 2) {
            if (log != null) {
                log.warning("Некорректный ore-hide.engine-mode=" + mode + ", используется режим 1");
            }
            mode = 1;
        }
        int radius = sec.getInt("max-radius", 8);
        if (radius < 1 || radius > 32) {
            if (log != null) {
                log.warning("Некорректный ore-hide.max-radius=" + radius + ", ограничено в пределах 1..32");
            }
            radius = Math.max(1, Math.min(32, radius));
        }
        long cooldown = sec.getLong("update-cooldown-ms", 120L);
        if (cooldown < 0L) {
            if (log != null) {
                log.warning("Отрицательный ore-hide.update-cooldown-ms=" + cooldown + ", сброшено на 0");
            }
            cooldown = 0L;
        }
        int minY = sec.getInt("min-y", -64);
        int maxY = sec.getInt("max-y", 319);
        if (minY >= maxY) {
            if (log != null) {
                log.warning("Некорректный диапазон высоты ore-hide: min-y=" + minY + " >= max-y=" + maxY);
            }
            maxY = minY + 1;
        }
        boolean ignoreSpec = sec.getBoolean("ignore-spectator", false);
        long salt = sec.getLong("fake-seed-salt", 0x9E3779B97F4A7C15L);
        WorldMode wMode = parseWorldMode(sec.getString("world-mode", "WHITELIST"), log);

        Set<String> worldSet = new HashSet<>();
        for (String w : sec.getStringList("worlds")) {
            if (w != null && !w.isBlank()) {
                worldSet.add(w.trim().toLowerCase(Locale.ROOT));
            }
        }

        Set<Material> ores = sec.contains("hidden-ores")
                ? MatParse.parsePatterns(sec.getStringList("hidden-ores"), "ore-hide.hidden-ores", log)
                : defaultOres();
        if (ores.isEmpty()) {
            if (log != null) {
                log.warning("Список ore-hide.hidden-ores пуст, скрытие руд не найдёт целей");
            }
        }

        Map<Material, Integer> weights = parseWeights(sec.getConfigurationSection("fake-ores"), log);

        return new OreCfg(
                enabled,
                mode,
                radius,
                cooldown,
                minY,
                maxY,
                ignoreSpec,
                salt,
                wMode,
                Collections.unmodifiableSet(worldSet),
                ores,
                weights
        );
    }

    public static OreCfg defaults() {
        return new OreCfg(
                true,
                1,
                8,
                120L,
                -64,
                319,
                false,
                0x9E3779B97F4A7C15L,
                WorldMode.WHITELIST,
                Set.of("world", "world_nether"),
                defaultOres(),
                defaultWeights()
        );
    }

    private static WorldMode parseWorldMode(String raw, Logger log) {
        if (raw == null || raw.isBlank()) {
            return WorldMode.WHITELIST;
        }
        try {
            return WorldMode.valueOf(raw.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException ex) {
            if (log != null) {
                log.warning("Неизвестный ore-hide.world-mode '" + raw + "', используется WHITELIST");
            }
            return WorldMode.WHITELIST;
        }
    }

    private static Map<Material, Integer> parseWeights(ConfigurationSection sec, Logger log) {
        if (sec == null) {
            return defaultWeights();
        }
        EnumMap<Material, Integer> map = new EnumMap<>(Material.class);
        for (String key : sec.getKeys(false)) {
            Material mat = MatParse.matchBlock(key, null, "ore-hide.fake-ores." + key, log);
            int w = sec.getInt(key, 0);
            if (mat != null && w > 0) {
                map.put(mat, w);
            } else if (mat != null && w <= 0 && log != null) {
                log.warning("Некорректный вес фейковой руды '" + key + "': " + w);
            }
        }
        return map.isEmpty() ? defaultWeights() : Collections.unmodifiableMap(map);
    }

    private static Set<Material> defaultOres() {
        return Set.of(
                Material.COAL_ORE, Material.DEEPSLATE_COAL_ORE,
                Material.IRON_ORE, Material.DEEPSLATE_IRON_ORE,
                Material.COPPER_ORE, Material.DEEPSLATE_COPPER_ORE,
                Material.GOLD_ORE, Material.DEEPSLATE_GOLD_ORE,
                Material.REDSTONE_ORE, Material.DEEPSLATE_REDSTONE_ORE,
                Material.LAPIS_ORE, Material.DEEPSLATE_LAPIS_ORE,
                Material.DIAMOND_ORE, Material.DEEPSLATE_DIAMOND_ORE,
                Material.EMERALD_ORE, Material.DEEPSLATE_EMERALD_ORE,
                Material.NETHER_GOLD_ORE, Material.NETHER_QUARTZ_ORE,
                Material.ANCIENT_DEBRIS
        );
    }

    private static Map<Material, Integer> defaultWeights() {
        return Map.of(
                Material.COAL_ORE, 30,
                Material.IRON_ORE, 25,
                Material.GOLD_ORE, 12,
                Material.REDSTONE_ORE, 15,
                Material.LAPIS_ORE, 8,
                Material.DIAMOND_ORE, 7,
                Material.EMERALD_ORE, 3
        );
    }
}
