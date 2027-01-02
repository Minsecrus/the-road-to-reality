package com.trtr.process;

import com.trtr.process.SteamRules.Boiler;
import com.trtr.process.SteamRules.Failure;

/** 锅炉的试算：把此刻的锅炉抄一份，机器照现在这样取汽，一秒一秒烧下去，看水、煤各还够多久，会不会出事。走的是 {@link Boiler#step}。 */
public final class BoilerTrial {
    /** 往前看这么远，秒。看得再远，玩家也早就来添过煤了。 */
    public static final int HORIZON = 3600;

    /**
     * 各项都是多少秒以后，看得到的这段时间里不会发生的是 −1。
     *
     * @param dry    锅里的水烧干（不是爆炸：烧干以后还有半分钟）
     * @param out    煤烧完、火灭
     * @param steam  有汽带得动机器；此刻就有是 0
     * @param burst  锅炉炸掉，failure 说为什么
     */
    public record Plan(int dry, int out, int steam, int burst, Failure failure) {}

    /**
     * @param fed     给水泵正在抽水，或者管子正往里送水：水不会少
     * @param loaded  机器照上一秒那样接着取汽；false 是假设机器忽然停了。风机不管哪样都照上一秒接着吹
     */
    public static Plan plan(Boiler now, double ambientK, boolean fed, boolean loaded) {
        Boiler boiler = now.copy();
        double joules = loaded ? now.drawnJoules() : 0, condensate = loaded ? now.returnedMb() : 0, water = now.waterMb();
        double draught = now.blownMol();
        int dry = -1, out = -1, steam = -1;
        for (int second = 0; second <= HORIZON; second++) {
            if (second == 0 && steams(boiler)) steam = 0;
            if (dry < 0 && boiler.waterMb() <= 1e-6) dry = second;
            if (!boiler.lit()) {
                out = now.lit() ? second : -1;
                break;
            }
            if (draught > 0) boiler.blow(draught);
            Failure failure = boiler.step(ambientK);
            if (failure != Failure.NONE) return new Plan(dry, out, steam, second + 1, failure);
            if (steam < 0 && steams(boiler)) steam = second + 1;
            boiler.drawAgain(joules, condensate);
            if (fed) boiler.addWater(water - boiler.waterMb(), !boiler.hardWater(), boiler.waterK());
        }
        return new Plan(dry, out, steam, -1, Failure.NONE);
    }

    /**
     * 再添几件燃料，火就不会比水先完；手里只有 most 件，不够就是全添。只有火、没有机器取汽时，是够把水烧开、守住汽压那么多。
     */
    public static int fuelFor(Boiler now, double ambientK, boolean fed, FurnaceFuel fuel, int most) {
        java.util.function.IntPredicate lasts = extra -> {
            Boiler boiler = now.copy();
            for (int i = 0; i < extra; i++) boiler.addFuel(fuel);
            if (!boiler.lit() && !boiler.ignite()) return false;
            Plan plan = plan(boiler, ambientK, fed, true);
            return plan.out < 0 || plan.dry >= 0 && plan.dry <= plan.out;
        };
        return most <= 1 || lasts.test(0) ? Math.min(1, most) : !lasts.test(most) ? most : FurnaceTrial.least(most, lasts);
    }

    /** 点火前：照此刻的水和煤点起来会怎样。 */
    public static Plan lit(Boiler now, double ambientK) {
        Boiler boiler = now.copy();
        return boiler.lit() || boiler.ignite() ? plan(boiler, ambientK, false, false) : plan(now, ambientK, false, false);
    }

    private static boolean steams(Boiler boiler) {
        return boiler.steamJoules() >= boiler.drumJoules() * SteamRules.MIN_STEAM_FRACTION;
    }

    private BoilerTrial() {}
}
