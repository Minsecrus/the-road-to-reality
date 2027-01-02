package com.trtr.process;

/**
 * 冷却塔（docs/059 冷却）。纯数值，不依赖 Minecraft。
 *
 * <p>水淋在一格格木板条上，空气从下往上穿过去。水面上贴着一层饱和的湿空气，热和水汽一起从那里跑进干一些的空气，
 * 推着它们走的是两边的焓差（Merkel 1925）。所以水最多凉到湿球温度，不是气温；带走的热大半是水自己蒸发掉的那一点。
 */
public final class Evaporative {
    /** 一格高、一格见方的木板条填料，Merkel 数乘水量：每秒约一公斤半（木格栅填料的手册值，淋水密度中等）。 */
    private static final double FILL = 1.5;
    /** 一格高的塔，自己抽得起来的风，kg/(s·m²)：热的湿空气轻一点，往上飘，约每秒七十厘米；塔越高抽得越快，跟高度的平方根走。 */
    private static final double DRAUGHT = 0.8;
    /** 空气、水汽的比热，水的汽化热，kJ。 */
    private static final double AIR_CP = 1.006, VAPOUR_CP = 1.86, LATENT = 2501;
    private static final double ATMOSPHERE_PA = 101_325;

    /** 一座塔：几格见方，几格高，底下四周进得来风的面有几个。 */
    public record Tower(double plan, double height, double inlets) {
        /** 每秒抽上来多少空气，kg。 */
        double air() {
            return DRAUGHT * Math.sqrt(Math.max(0, height)) * Math.min(plan, inlets);
        }

        /** 空气出去的时候，离贴着水面的那层饱和空气还差多少：1 是已经一样了。 */
        private double reached() {
            double air = air();
            return air <= 0 ? 0 : 1 - Math.exp(-FILL * plan * height / air);
        }
    }

    /** kelvin 度的饱和湿空气，一千克干空气连同它带着的水汽有多少焓，kJ。接近沸点时水汽比空气还多，在九成处封住。 */
    static double saturated(double kelvin) {
        double pressure = Math.min(0.9 * ATMOSPHERE_PA, AirTemperature.saturationPa(kelvin)), celsius = kelvin - 273.15;
        double vapour = 0.622 * pressure / (ATMOSPHERE_PA - pressure);
        return AIR_CP * celsius + vapour * (LATENT + VAPOUR_CP * celsius);
    }

    /** 这座塔里的水有 kelvin 度时，一秒最多带得走多少焦耳。湿球温度以下一点也带不走。 */
    public static double most(Tower tower, double kelvin, double wetBulbK) {
        return kelvin <= wetBulbK ? 0 : 1000 * tower.air() * tower.reached() * (saturated(kelvin) - saturated(wetBulbK));
    }

    /** 没有水淋着，只剩风：带得走的热只看比气温高多少。 */
    public static double dry(Tower tower, double kelvin, double airK) {
        return 1000 * tower.air() * tower.reached() * AIR_CP * Math.max(0, kelvin - airK);
    }

    /** 带走 joules 的热蒸发了多少水，mB。水比空气热，有一部分是空气直接焐热了带走的；水比空气凉，空气反倒送热进来，蒸发得更多。 */
    public static double evaporated(Tower tower, double joules, double kelvin, double wetBulbK, double airK) {
        double most = most(tower, kelvin, wetBulbK);
        if (most <= 0 || joules <= 0) return 0;
        double sensible = 1000 * tower.air() * tower.reached() * AIR_CP * (kelvin - airK) * Math.min(1, joules / most);
        return Math.max(0, joules - sensible) / Solutions.VAPORISATION_J_PER_MB;
    }

    private Evaporative() {}
}
