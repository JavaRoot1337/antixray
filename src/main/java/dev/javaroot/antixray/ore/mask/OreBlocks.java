package dev.javaroot.antixray.ore.mask;

import org.bukkit.Material;

import java.util.Collections;
import java.util.EnumSet;
import java.util.Set;

public final class OreBlocks {

    private static final Set<Material> OVERWORLD = EnumSet.of(
            Material.COAL_ORE,
            Material.DEEPSLATE_COAL_ORE,
            Material.IRON_ORE,
            Material.DEEPSLATE_IRON_ORE,
            Material.COPPER_ORE,
            Material.DEEPSLATE_COPPER_ORE,
            Material.GOLD_ORE,
            Material.DEEPSLATE_GOLD_ORE,
            Material.REDSTONE_ORE,
            Material.DEEPSLATE_REDSTONE_ORE,
            Material.LAPIS_ORE,
            Material.DEEPSLATE_LAPIS_ORE,
            Material.DIAMOND_ORE,
            Material.DEEPSLATE_DIAMOND_ORE,
            Material.EMERALD_ORE,
            Material.DEEPSLATE_EMERALD_ORE
    );

    private static final Set<Material> NETHER = EnumSet.of(
            Material.NETHER_GOLD_ORE,
            Material.NETHER_QUARTZ_ORE,
            Material.ANCIENT_DEBRIS
    );

    private static final Set<Material> ALL = combineAll();

    private OreBlocks() {
    }

    public static Set<Material> overworld() {
        return Collections.unmodifiableSet(OVERWORLD);
    }

    public static Set<Material> nether() {
        return Collections.unmodifiableSet(NETHER);
    }

    public static Set<Material> defaults() {
        return ALL;
    }

    public static boolean isDefaultOre(Material mat) {
        return mat != null && ALL.contains(mat);
    }

    private static Set<Material> combineAll() {
        EnumSet<Material> set = EnumSet.copyOf(OVERWORLD);
        set.addAll(NETHER);
        return Collections.unmodifiableSet(set);
    }
}
