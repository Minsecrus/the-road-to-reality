package com.trtr.process;

import com.trtr.chem.Heat;

/**
 * 火烧法（docs/019 一、docs/012 六）。岩石温度每秒一步：靠火升温，离火冷却；
 * 泼水得到一次热震，自然冷却只有三分之一。
 */
public final class FireSetting {
    /** 柴火能把岩面烧到的温度。 */
    public static final double FIRE_K = 900.0;
    public static final double HEAT_RATE = 0.04;
    /** 岩石导热慢，要崩下来的只是薄薄一层岩皮：一平方米不到一毫米厚，热 1 K 要的热，J。为玩取薄，一垛柴一分钟烤得热三面。 */
    public static final double SKIN_J_PER_K = 2_000;
    public static final double COOL_RATE = 0.01;
    /** 比周围只热这么多就当作凉透了，不再记录。 */
    public static final double SETTLED_ABOVE_K = 10;
    /**
     * 热震的门槛。温差太小岩石只是变凉，不裂；否则一直泡在水里的岩面每秒都能"淬"一次，
     * 比老老实实烧一分钟还快。
     */
    public static final double MIN_SHOCK_K = 500.0;
    /** 蒸汽烫人的温度与范围。 */
    public static final double STEAM_K = 373.0;
    public static final double STEAM_RADIUS = 2.0;
    /**
     * 一次热震最多加的损伤。热应力只裂到烧透的那一层，所以软岩也不会一次烧碎：
     * 寻常石头两次。
     */
    public static final double MAX_PULSE_DAMAGE = 50.0;

    /** 石灰岩的岩面烧到这个温度就成了生石灰（docs/019：火烧法对石灰岩无效且有害）。 */
    public static final double CALCINE_K = 800.0;
    /** 生石灰遇水爆沸的烫伤，比蒸汽（2）重一倍。 */
    public static final float SLAKING_SCALD = 4.0F;

    public static boolean calcines(double peakTemperature) {
        return peakTemperature >= CALCINE_K;
    }

    /** 贴着火的一秒：向 900 K 靠拢 4%。 */
    public static double heatStep(double temperature) {
        return temperature + (FIRE_K - temperature) * HEAT_RATE;
    }

    /** 贴着火的一秒要从火里拿多少热，J；火给不出这么多就热得慢。 */
    public static double heatWanted(double temperature) {
        return Math.max(0, heatStep(temperature) - temperature) * SKIN_J_PER_K;
    }

    /** 离火的一秒：向周围的气温冷却 1%。 */
    public static double coolStep(double temperature, double ambientK) {
        return temperature - (temperature - ambientK) * COOL_RATE;
    }

    public static double heatFor(double temperature, int seconds) {
        for (int i = 0; i < seconds; i++) temperature = heatStep(temperature);
        return temperature;
    }

    /** 泼水的作用强度：(T − 常温) ÷ 25；不到门槛温度为零。 */
    public static double quenchStrength(double temperature) {
        return temperature < MIN_SHOCK_K ? 0 : (temperature - Heat.AMBIENT_K) / 25.0;
    }

    /** 不泼水、自然冷却：按烧到过的最高温度算，只有三分之一。 */
    public static double airCooledStrength(double peakTemperature) {
        return quenchStrength(peakTemperature) / 3.0;
    }

    /** 一次热震加的损伤（已封顶）。 */
    public static double pulseDamage(double strength, double hardness) {
        return Math.min(MAX_PULSE_DAMAGE, RockDamage.increment(strength, hardness));
    }

    /** 石英多的岩石受热胀得多、又不匀，成片崩落：花岗岩、石英岩、砂岩。 */
    public static final double QUARTZ_SPALL = 1.3;
    /** 暗色矿物和云母多的韧，烧了不大崩：玄武岩、辉长岩、片岩、板岩、蛇纹岩。 */
    public static final double MAFIC_SPALL = 0.75;

    /** 每轮都烧到同一温度再泼水，几轮碎裂。spall 是岩性的系数，寻常岩石为 1。 */
    public static int quenchesToBreak(double temperature, double hardness, double spall) {
        double step = pulseDamage(quenchStrength(temperature) * spall, hardness);
        if (step <= 0) return Integer.MAX_VALUE;
        return (int) Math.ceil(RockDamage.BROKEN / step - 1e-9);
    }

    private FireSetting() {}
}
