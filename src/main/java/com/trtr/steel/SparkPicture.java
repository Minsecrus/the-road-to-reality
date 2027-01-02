package com.trtr.steel;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import java.util.Set;

import com.trtr.process.Residuals.Sign;
import com.trtr.process.Residuals.Stream;

/**
 * 砂轮上的火花画成什么样。纯 JDK，不开客户端也画得出来看（测试里的 SparkSheets）。长度单位是米（一格），
 * 火花从轮缘横着飞出去。
 *
 * <pre>
 * 熟铁、软钢   长长的草黄线，一路不分叉，末了粗一点
 * 中碳钢       长而白，每根末段开一两个叉
 * 高碳钢       白得晃眼，从半路起一团一团地炸开
 * 生铁         短，暗红，末了一团细黄星
 * </pre>
 */
public final class SparkPicture {
    /** 蹭一下，火花飞这么多刻：一秒半多，看得清分叉。 */
    public static final int TICKS = 34;

    /** 一颗亮点：往外 along，往上 up，往旁边 across；边长 size；晚 after 刻才亮，亮 lasts 刻。 */
    public record Dot(double along, double up, double across, double size, int color, int after, int lasts) {}

    private static final double STEP = 0.032, LINE = 0.03;

    /** 每刻迸出几根。钨钢稀稀拉拉。 */
    public static int perTick(Set<Sign> signs) {
        return signs.contains(Sign.TUNGSTEN) ? 1 : 2;
    }

    private static double reach(Stream stream, Set<Sign> signs) {
        double reach = switch (stream) {
            case SMOOTH -> 1.7;
            case FORKED -> 1.6;
            case BURSTING -> 1.25;
            case CAST -> 0.6;
            case NONE -> 0;
        };
        return reach * (signs.contains(Sign.TUNGSTEN) ? 0.55 : signs.contains(Sign.CHROMIUM) ? 0.65 : 1);
    }

    /** 一根火花上的全部亮点。 */
    public static List<Dot> streak(Stream stream, Set<Sign> signs, Random random) {
        List<Dot> dots = new ArrayList<>();
        double reach = reach(stream, signs) * (0.75 + 0.35 * random.nextDouble());
        if (reach <= 0) return dots;
        double rise = -0.22 + 0.5 * random.nextDouble(), side = -0.12 + 0.24 * random.nextDouble();
        int color = signs.contains(Sign.TUNGSTEN) ? 0xB03018 : signs.contains(Sign.CHROMIUM) ? 0xFFA040 : stream.color;
        boolean broken = signs.contains(Sign.TUNGSTEN);
        for (double at = 0.05; at < reach; at += STEP) {
            if (broken && ((int) (at / 0.12)) % 2 == 1) continue;
            boolean belly = stream == Stream.SMOOTH && at > 0.7 * reach && at < 0.9 * reach;
            dots.add(on(at, rise, side, belly ? 1.5 * LINE : LINE, color));
        }
        if (signs.contains(Sign.NICKEL)) dots.add(on((0.45 + 0.2 * random.nextDouble()) * reach, rise, side, 0.075, 0xFFFFFF));
        // Tungsten and silicon choke the carbon bursts; manganese opens them all into one fan at the end.
        boolean choked = broken || signs.contains(Sign.SILICON) || signs.contains(Sign.MANGANESE);
        if (!choked || stream == Stream.CAST) switch (stream) {
            case FORKED -> burst(dots, (0.72 + 0.2 * random.nextDouble()) * reach, rise, side, 3, 0.16, color, random);
            case BURSTING -> {
                for (double share = 0.42 + 0.1 * random.nextDouble(); share < 1.05; share += 0.24 + 0.1 * random.nextDouble()) burst(dots, share * reach, rise, side, 5, 0.1, color, random);
            }
            case CAST -> {
                for (int i = 0; i < 9; i++) {
                    dots.add(new Dot(reach * (0.85 + 0.35 * random.nextDouble()), height(reach, rise) + 0.14 * (random.nextDouble() - 0.5), side * reach + 0.14 * (random.nextDouble() - 0.5),
                            0.022, 0xFFD060, after(reach) + random.nextInt(2), 3));
                }
            }
            default -> {}
        }
        if (signs.contains(Sign.MANGANESE)) fan(dots, reach, rise, side, random);
        if (signs.contains(Sign.MOLYBDENUM)) { // a spearhead standing off from the end of the line
            for (int i = 0; i < 3; i++) dots.add(on(reach + 0.12 + 0.035 * i, rise, side, 0.06 - 0.016 * i, 0xFF8828));
        }
        if (signs.contains(Sign.SILICON)) dots.add(on(reach, rise, side, 0.09, 0xFFFFFF));
        return dots;
    }

    private static double height(double at, double rise) {
        return rise * at - 0.16 * at * at; // it flies fast, and drops a little all the same
    }

    private static int after(double at) {
        return (int) (at / 0.45);
    }

    private static Dot on(double at, double rise, double side, double size, int color) {
        return new Dot(at, height(at, rise), side * at, size, color, after(at), 4);
    }

    /** 碳烧成气，把火星撑炸：往前张开几根短刺。 */
    private static void burst(List<Dot> dots, double at, double rise, double side, int arms, double length, int color, Random random) {
        for (int arm = 0; arm < arms; arm++) {
            double angle = -1.3 + 2.6 * (arm + 0.8 * random.nextDouble()) / arms, turn = random.nextDouble() - 0.5;
            for (double out = STEP; out <= length; out += STEP) {
                dots.add(new Dot(at + out * Math.cos(angle), height(at, rise) + out * Math.sin(angle), side * at + out * turn, 0.75 * LINE, 0xFFFFFF, after(at) + 1, 3));
            }
        }
    }

    /** 锰：叉像扇子一样张开，特别亮。 */
    private static void fan(List<Dot> dots, double at, double rise, double side, Random random) {
        burst(dots, 0.8 * at, rise, side, 7, 0.26, 0xFFFFFF, random);
    }

    private SparkPicture() {}
}
