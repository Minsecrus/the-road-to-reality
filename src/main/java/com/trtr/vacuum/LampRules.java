package com.trtr.vacuum;

/** 电灯：光效和寿命。不依赖 Minecraft。光效、寿命取各代灯泡的实际水平。 */
public final class LampRules {
    public enum Lamp {
        /** 碳丝：碳蒸发快，只敢烧到 2100 K。 */
        CARBON(60, 3.2, 600),
        /** 钨丝真空灯（1911）：同样亮，电不到一半。 */
        TUNGSTEN(25, 9, 1000),
        /** 充氩的螺旋丝灯（Langmuir 1913）：气体压住钨的蒸发，丝能更热。 */
        GAS_FILLED(200, 14, 1000),
        /** 日光灯（1938）：汞的紫外线打在荧光粉上。 */
        FLUORESCENT(40, 55, 2500);

        public final double watts, lumensPerWatt, hours;

        Lamp(double watts, double lumensPerWatt, double hours) {
            this.watts = watts;
            this.lumensPerWatt = lumensPerWatt;
            this.hours = hours;
        }

        public double lumens() {
            return watts * lumensPerWatt;
        }
    }

    /** 世界里的一小时是 50 秒：一天二十分钟。寿命按世界的钟算。 */
    public static final double SECONDS_PER_HOUR = 50;

    /** 这一秒耗掉寿命的几分之几。电压低一成，寿命长好几倍（约十三次方）；ratio 是功率比，电压是它的平方根。 */
    public static double wear(Lamp lamp, double ratio) {
        return ratio <= 0 ? 0 : Math.pow(ratio, 6.5) / (lamp.hours * SECONDS_PER_HOUR);
    }

    /** 方块光最多 15 级，碳丝灯已经到顶；流明更多的灯照得更远：在这么多格外再亮几处。 */
    public static int reach(Lamp lamp) {
        // A carbon lamp's 190 lm fills its own 15 blocks. Light thins with the square of the distance.
        double times = Math.sqrt(lamp.lumens() / Lamp.CARBON.lumens());
        return times < 2 ? 0 : (int) Math.min(12, Math.round(3 * times));
    }

    /** 灯泡没烤干：水汽把钨从灯丝搬到玻壁，很快发黑（Langmuir 的水循环）。返回寿命剩几成。 */
    public static double lifeLeft(double waterPerBulb) {
        return waterPerBulb <= 0.06 * VacuumRules.WALL_WATER ? 1 : 0.25;
    }

    private LampRules() {}
}
