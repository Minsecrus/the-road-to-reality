package com.trtr.process;

/**
 * 机床（docs/014 机床）。机床的误差原样传到零件上，所以零件有多准，要看床身、走刀、转速、刀、主轴和量具（{@link Setup}）。
 * 哪一样差得最多，就先改哪一样。
 */
public final class MachineTools {
    /** 每件的加工时间，秒。 */
    public static final double SECONDS = 8;
    /** 脚踏车床踩一下顶多少秒。 */
    public static final int TREADLE_HOLD_SECONDS = 2;

    /**
     * bed 床身和导轨自己不直、刚性不够带来的；hand 没装丝杠时手摇、手握走刀带来的；chatter 额定转速下刀具颤动带来的，都是微米。
     * 木床身的车床手握车刀，差零点二几毫米；威尔金森 1774 年的镗床把五十英寸的缸镗到差“一枚旧先令的厚度”，约一毫米；
     * 铸铁床身的车床百分之几毫米；磨床几微米（诺顿，1903）。
     */
    public enum Tool {
        TREADLE_LATHE(0, 60, 250, 20), BORING_MILL(600, 90, 800, 20), SCREW_LATHE(500, 12, 250, 12),
        PLANER(800, 20, 120, 15), GRINDER(500, 3, 10, 2);

        private final double watts, bed, hand, chatter;

        Tool(double watts, double bed, double hand, double chatter) {
            this.watts = watts;
            this.bed = bed;
            this.hand = hand;
            this.chatter = chatter;
        }

        public double watts() {
            return watts;
        }

        public boolean humanPowered() {
            return watts <= 0;
        }

        public String key() {
            return name().toLowerCase(java.util.Locale.ROOT);
        }
    }

    /** 装着丝杠走刀，丝杠的误差有这么多传到零件上：开合螺母抱住好几圈牙，一圈一圈的不匀互相抵掉大半。 */
    public static final double SCREW_COPIED = 0.3;
    /** 砂轮一次只咬掉几微米，丝杠只管送进，传过去的少得多。 */
    private static final double SCREW_COPIED_GRINDING = 0.1;

    /** 误差从哪里来。 */
    public enum Cause { BED, FEED, SPEED, SPINDLE, HOLD }

    /**
     * 刨床、镗床上的料要先找正再夹：划了线，拿眼睛对，歪这么多；挂着千分尺的一点一点敲正，歪得少，微米。车床、磨床两头顶着，没有这一步。
     */
    public static final double BY_EYE = 60, CLOCKED = 15;
    /** 划线、找正、夹紧，占加工时间的比例。有夹具的一搁一夹就是，不算时间。 */
    public static final double SETTING_UP = 0.5;

    public static boolean needsHolding(Tool tool) {
        return tool == Tool.PLANER || tool == Tool.BORING_MILL;
    }

    /** 照着样件做出来的夹具歪多少：定位只靠三个面上的六个点，样件面上的高低大半碰不到。 */
    public static double fixtureError(double sampleForm) {
        return Math.max(4, sampleForm / 4);
    }

    /** 拿什么量。卡钳和钢尺靠手感，差一两张纸；千分尺靠一根细丝杠（Palmer，1848）；量规不读数，只问过不过。 */
    public enum Measuring {
        CALLIPERS(150, 0), MICROMETER(5, 0.5), GAUGE(10, 0.1);

        private final double error, time;

        Measuring(double error, double time) {
            this.error = error;
            this.time = time;
        }

        /** 量一次差多少，微米。 */
        public double error() {
            return error;
        }

        /** 每件要多花的时间，占加工时间的比例：停车、擦净、量、读数；量规套一下就知道。 */
        public double time() {
            return time;
        }
    }

    /**
     * 一台机床此刻的样子。
     *
     * @param screw 走刀丝杠的误差，微米；没装是 NaN
     * @param speed 切削比这把刀合适的快几倍：轴转得快就大，刀好就小
     * @param play  主轴在轴承里最多晃多少，微米
     * @param hold  料夹歪了多少，微米；不用找正的机床是 0
     */
    public record Setup(Tool tool, double screw, double speed, double play, double hold) {
        public Setup(Tool tool, double screw, double speed, double play) {
            this(tool, screw, speed, play, 0);
        }

        /** 别的都不变，只把走刀丝杠的误差换成 screw：数控把量过的那些补掉以后剩下的。 */
        public Setup withScrew(double screw) {
            return new Setup(tool, screw, speed, play, hold);
        }

        private double error(Cause cause) {
            return switch (cause) {
                case BED -> tool.bed;
                case FEED -> Double.isNaN(screw) ? tool.hand : screw * (tool == Tool.GRINDER ? SCREW_COPIED_GRINDING : SCREW_COPIED);
                // The cutting force rises with the speed, and the tool springs away from it twice over.
                case SPEED -> tool.chatter * speed * speed;
                case SPINDLE -> Math.max(0, play - Fits.CLEARANCE) / 3;
                case HOLD -> hold;
            };
        }

        /** 出来的零件形状误差多大：几样各不相干，按平方和算。 */
        public double form() {
            double sum = 0;
            for (Cause cause : Cause.values()) sum += error(cause) * error(cause);
            return Math.sqrt(sum);
        }

        /** 哪一样占得最多：先改它才有用。 */
        public Cause worst() {
            Cause worst = Cause.BED;
            for (Cause cause : Cause.values()) if (error(cause) > error(worst)) worst = cause;
            return worst;
        }
    }

    /** 量规的通端和止端差这么多，微米：75 mm 的轴按八级公差（ISO 286 的 IT8 是 46）。 */
    public static final double TOLERANCE = 50;

    /** 量规管不管得住这样的误差。量规自己的误差要从公差里扣掉：做量规的老规矩是比零件准十倍。 */
    public static boolean passes(double form, double gaugeForm) {
        return form + gaugeForm <= TOLERANCE;
    }

    /**
     * 切一件出来是什么尺寸。切过头补不回来，所以操作的人总往有料的一边留：量得越糙，留得越多，配的时候就要锉得越多。
     *
     * @param left  毛坯上还剩多少料可切，微米；光坯是正无穷，已经车过的是它的余量
     * @param gauge 量规自己的误差，微米；没用量规是 NaN
     * @param luck  标准正态分布里抽的一个数
     */
    public static Size cut(Setup setup, Measuring measuring, double left, double gauge, double luck) {
        return cut(setup, measuring, left, gauge, luck, 0);
    }

    /**
     * 同上，量具自己不准。bias 是照它切出来的件多留多少料，微米：量规大了，轴就粗、孔就大；千分尺的零点偏了，读的数就件件偏。
     * 一家厂里用的是同一副，轴和孔一起偏，照样配得上；拿到别家去就未必。
     */
    public static Size cut(Setup setup, Measuring measuring, double left, double gauge, double luck, double bias) {
        double form = setup.form();
        // Every piece that goes the gauge is taken for the same piece; what does not go is cut again until it does.
        if (measuring == Measuring.GAUGE && passes(form, gauge) && left >= form / 2) return Size.of(Math.min(bias, left - form / 2), form);
        double spread = Math.hypot(measuring.error, form / 3);
        double step = com.trtr.measure.Gauges.nice(spread / 2); // finer than he can measure, sizes are not told apart
        double aim = Math.max(0, 2 * spread - TOLERANCE / 2);
        double spare = Math.round((aim + spread * Math.clamp(luck, -2, 2)) / step) * step + bias;
        return Size.of(Math.min(spare, left - form / 2), form); // at least the high spots have to come off
    }

    /** 比这更硬的钢，车刀、刨刀啃不动，只有砂轮磨得下来：淬完回到蓝灰的中碳钢还车得动（布氏三百多）。 */
    public static final double CUTTABLE = 5.9;

    /**
     * 切完以后零件占毛坯的重量，其余成切屑，一克不少。车轴只光一刀外圆，丝杠要车出牙槽，轴套从实心锭里车成一圈，
     * 铸好孔的气缸和机架只刮掉表皮，炮管从实心铸件里镗出膛来，齿槽占去齿坯的一小半圆周，轴承是一段轴切开磨出来的。
     */
    public static final double SHAFT_KEPT = 0.85, SCREW_KEPT = 0.7, BUSHING_KEPT = 0.5, CYLINDER_KEPT = 0.9, FRAME_KEPT = 0.93,
            BARREL_KEPT = 0.75, GEAR_KEPT = 0.8, BEARING_KEPT = 0.6, VALVE_KEPT = 0.7, DIE_KEPT = 0.8, SPRING_KEPT = 0.95; // a spring is wound on the lathe, and only its two ends are faced
    /** 车过的零件再磨一刀、镗过的缸再镗一刀、钝了的刀磨快，只去掉一层皮。 */
    public static final double FINISHING_KEPT = 0.98;
    /** 车一件轴套夹上这么多 mol 的铜料，大块的先锯下这一截。 */
    public static final double BUSHING_MOL = 10;

    /** 做轴套的料：铜、青铜、黄铜。铜要占六成以上；脆得一夹就裂的不行。 */
    public static boolean bushingStock(com.trtr.chem.Mixture metal) {
        return metal.totalMoles() >= BUSHING_MOL - 1e-6 && metal.weightPercent(com.trtr.chem.Element.CU) >= 60
                && com.trtr.chem.CopperAlloy.toughness(metal) >= 0.5;
    }

    /** 丝杠准到这个程度才叫精密丝杠，微米：千分尺、拉晶炉、对准机都要它。 */
    public static final double PRECISE_SCREW = 35;
    /** 丝杠和螺母：牙面上受着 2 MPa，车一刀慢慢走，每秒两厘米。牙磨松了多少，丝杠就多不准多少。 */
    public static final double SCREW_PASCALS = 2e6, SCREW_SPEED = 0.02;

    private MachineTools() {}
}
