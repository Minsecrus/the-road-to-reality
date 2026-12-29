package com.trtr.process.geo;

/**
 * 确定性的散列与值噪声（docs/015 生成实现要点）。一切矿床与岩性都只是 (种子, 世界坐标) 的函数，
 * 所以跨区块天然一致，也能在不依赖 Minecraft 的单元测试里重放。
 */
public final class GeoNoise {
    public static long mix(long value) {
        value = (value ^ (value >>> 30)) * 0xBF58476D1CE4E5B9L;
        value = (value ^ (value >>> 27)) * 0x94D049BB133111EBL;
        return value ^ (value >>> 31);
    }

    public static long hash(long seed, long a, long b) {
        return mix(mix(seed + 0x9E3779B97F4A7C15L * a) + 0xC2B2AE3D27D4EB4FL * b);
    }

    public static long hash(long seed, long a, long b, long c) {
        return mix(hash(seed, a, b) + 0x165667B19E3779F9L * c);
    }

    /** [0, 1) */
    public static double unit(long hash) {
        return (hash >>> 11) * 0x1.0p-53;
    }

    public static double unit(long seed, long a, long b) {
        return unit(hash(seed, a, b));
    }

    public static double unit(long seed, long a, long b, long c) {
        return unit(hash(seed, a, b, c));
    }

    /** 二维值噪声，[-1, 1]，格点间用 smoothstep 插值。 */
    public static double value2(long seed, double x, double z) {
        int x0 = floor(x);
        int z0 = floor(z);
        double fx = smooth(x - x0);
        double fz = smooth(z - z0);
        double a = lerp(fx, corner(seed, x0, z0), corner(seed, x0 + 1, z0));
        double b = lerp(fx, corner(seed, x0, z0 + 1), corner(seed, x0 + 1, z0 + 1));
        return lerp(fz, a, b);
    }

    /** 两个倍频叠加，[-1, 1]。 */
    public static double fbm2(long seed, double x, double z) {
        return (value2(seed, x, z) + 0.5 * value2(seed + 1, x * 2.03 + 17.3, z * 2.03 - 9.1)) / 1.5;
    }

    public static double value3(long seed, double x, double y, double z) {
        int y0 = floor(y);
        double fy = smooth(y - y0);
        return lerp(fy, value2(seed + 31L * y0, x, z), value2(seed + 31L * (y0 + 1), x, z));
    }

    public static int floor(double value) {
        int truncated = (int) value;
        return value < truncated ? truncated - 1 : truncated;
    }

    public static double lerp(double t, double a, double b) {
        return a + t * (b - a);
    }

    private static double corner(long seed, int x, int z) {
        return unit(seed, x, z) * 2.0 - 1.0;
    }

    private static double smooth(double t) {
        return t * t * (3.0 - 2.0 * t);
    }

    private GeoNoise() {}
}
