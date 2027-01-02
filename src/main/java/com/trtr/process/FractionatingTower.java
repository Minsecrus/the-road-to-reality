package com.trtr.process;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import com.trtr.chem.Mixture;
import com.trtr.chem.Solution;
import com.trtr.chem.Substance;
import com.trtr.chem.TRTRSubstances;

/**
 * 连续分馏塔的规则（docs/039）：对任何按沸点可分的混合物都成立，不限于石油——煤焦油的苯、甲苯、酚、萘
 * 一样走这里。塔是一只烧着的釜（再沸器）加若干层塔板：釜底最热，塔顶最冷，中间按高度线性递减——真实塔的
 * 温度剖面由各板上的组成自己定，这里反过来用高度定剖面，玩家加板就把一刀切成几刀，看得见摸得着。
 *
 * <p>一步的分配：釜液烧到哪，沸点不高于釜液温度的成分就汽化上行；蒸气在第一块比它沸点冷的板上冷凝，
 * 从那块板的侧口抽出。比塔顶还轻的（沸点低于顶温）从塔顶跑出去成气，比釜温重的留在釜底。
 * 所以第 i 块板收的是沸点落在 [T(i), T(i-1)) 里的那一段——一座塔一次出几个馏分，这正是它比甑强的地方。
 *
 * <p>剖面跟着火温走，不跟着釜液的即时温度：釜还在升温时蒸出来的轻组分也直接落在它稳态该去的那块板上。
 * 不然冷塔的头几分钟什么都凝在底板，升温途中轻油在每块抽料板上各洒一点，馏分全串了味。
 */
public final class FractionatingTower {
    /** 塔顶温度：风冷的塔顶，比常温略热。 */
    public static final double TOP_K = 310;
    /** 一座塔最多数到这么多层板；再高蒸气顶不上去。 */
    public static final int MAX_TRAYS = 8;
    /** 再沸器接火的本事，W/K：一整块釜底坐在火上，比锅底大。 */
    public static final double REBOILER_W_PER_K = 250;

    /** 第 index 块板（1 起数，releaseK 自下而上递减）的温度。 */
    public static double trayK(double bottomK, int trays, int index) {
        double top = Math.min(TOP_K, bottomK);
        return bottomK - (bottomK - top) * index / (trays + 1.0);
    }

    /**
     * 一步的去向。
     *
     * @param trays    每块板上冷凝下来的馏分，自下而上
     * @param overhead 塔顶跑出去的气（沸点低于顶温的成分和被赶出来的溶解气）
     * @param bottoms  留在釜里的液
     */
    public record Split(List<Mixture> trays, Mixture overhead, Solution bottoms) {}

    /**
     * 过一秒。joules 是再沸器从火里得到的热，vessel 是它自己的热容。沸点低的先走，走一样付一样的汽化热；
     * 走完了，余下的热把釜液热到下一个沸点。蒸出的水按水的沸点算进哪块板，和别的成分一个规矩。
     */
    public static Split step(Solution pot, double fireK, int trays, double joules, double vessel) {
        double next = pot.temperatureK();
        double profile = fireK; // 板温按火温的稳态剖面算，见类注释
        List<Mixture> condensed = new ArrayList<>();
        for (int i = 0; i < trays; i++) condensed.add(Mixture.empty(next));
        Mixture overhead = Mixture.empty(next);
        Solution bottoms = pot.atTemperature(next);
        double left = joules;
        while (left > 1e-6) {
            Substance lightest = null;
            double lightestBoil = Double.NaN;
            for (Map.Entry<Substance, Double> entry : bottoms.solutes().asMap().entrySet()) {
                double boil = Distillation.boilingPoint(entry.getKey());
                if (Double.isNaN(boil) || boil > fireK || entry.getValue() <= 1e-9) continue;
                if (lightest == null || boil < lightestBoil) {
                    lightest = entry.getKey();
                    lightestBoil = boil;
                }
            }
            double waterBoil = Distillation.boilingPoint(TRTRSubstances.WATER);
            boolean water = bottoms.waterMb() > 1e-6 && waterBoil <= fireK
                    && (lightest == null || waterBoil < lightestBoil);
            if (water) {
                lightest = TRTRSubstances.WATER;
                lightestBoil = waterBoil;
            }
            double capacity = Solutions.heatCapacity(bottoms) + vessel;
            double to = lightest == null ? fireK : lightestBoil;
            if (to > next) {
                double warmed = Math.min(to, next + left / capacity);
                left -= (warmed - next) * capacity;
                next = warmed;
            }
            if (lightest == null || next < to - 1e-9) break;
            double available = water ? bottoms.waterMb() / Solution.WATER_MOLAR_MASS : bottoms.solutes().amountOf(lightest);
            double moles = Math.min(left / Distillation.vaporisationJoules(lightest), available);
            left -= moles * Distillation.vaporisationJoules(lightest);
            if (water) {
                bottoms = bottoms.withWater(bottoms.waterMb() - moles * Solution.WATER_MOLAR_MASS);
            } else {
                bottoms = bottoms.plusSolute(lightest, -moles);
            }
            // 凝在哪块板看真实沸点：溶解的气体（330 K 才赶得出来）沸点仍远低于塔顶，从塔顶走。
            int tray = trayFor(lightest.boilK(), profile, trays);
            if (tray < 0) {
                overhead = overhead.plus(lightest, moles);
            } else {
                condensed.set(tray, condensed.get(tray).plus(lightest, moles));
            }
        }
        return new Split(condensed, overhead, bottoms.atTemperature(next));
    }

    /** 沸点 boil 的蒸气凝在哪块板（0 起数，自下而上）：上行到第一块比它沸点冷的板。比塔顶还轻返回 -1。 */
    public static int trayFor(double boil, double bottomK, int trays) {
        for (int index = 1; index <= trays; index++) {
            if (trayK(bottomK, trays, index) <= boil) return index - 1;
        }
        return -1;
    }

    private FractionatingTower() {}
}
