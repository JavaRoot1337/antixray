package dev.javaroot.antixray.ore.mask;

public final class FakeGen {

    private FakeGen() {
    }

    public static long coordHash(long seed, int x, int y, int z) {
        long h = seed ^ (x * 0x9E3779B97F4A7C15L) ^ (y * 0xBF58476D1CE4E5B9L) ^ (z * 0x94D049BB133111EBL);
        h = (h ^ (h >>> 30)) * 0xBF58476D1CE4E5B9L;
        h = (h ^ (h >>> 27)) * 0x94D049BB133111EBL;
        return h ^ (h >>> 31);
    }

    public static int pickUniform(long seed, int x, int y, int z, int[] paletteIds) {
        if (paletteIds == null || paletteIds.length == 0) {
            return 0;
        }
        long h = coordHash(seed, x, y, z);
        int idx = (int) Long.remainderUnsigned(h, paletteIds.length);
        return paletteIds[idx];
    }
}
