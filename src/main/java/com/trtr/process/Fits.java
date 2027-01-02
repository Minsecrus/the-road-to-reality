package com.trtr.process;

/**
 * 两件东西配在一起有多松，和松紧带来的后果（docs/014 机床）。纯数值。直径、间隙用微米。
 *
 * <pre>
 * 轴和轴瓦   间隙 = 标准间隙 − 轴的余量 − 瓦的余量
 *            最紧的一处 = 间隙 − 形状误差 ÷ 2      到了零就转不动；很小时油膜薄，磨得烫，轴一胀就抱死
 *            最松的一处 = 间隙 + 形状误差 ÷ 2      大了就晃、就敲，越敲越松，直到瓦磨穿
 * 活塞和气缸 活塞是照着缸配的，尺寸差多少都能合上；缸不圆，填料跟不上的那一圈缝就漏
 * </pre>
 */
public final class Fits {
    /** 轴颈 75 mm，标准的转动间隙取轴颈的千分之一：铁路车轴、机床、蒸汽机的老规矩，至今还是滑动轴承的起点。 */
    public static final double JOURNAL_MM = 75, CLEARANCE = JOURNAL_MM;
    /** 手还转得动、油还挤得进去的最小间隙；锉配就锉到这里。 */
    public static final double EASY = 30;
    /** 锉一把去掉这么多；刮研一遍只有几个微米，这里一把是一小会儿的活。 */
    public static final double FILE_STROKE = 50;
    /** 间隙旷到这么大，瓦就算磨穿了，轴在里面跳。 */
    public static final double WORN_OUT = 1000;

    // ---- 轴和轴瓦

    /** 一副配好的轴和轴瓦：平均间隙，两件加起来的形状误差。 */
    public record Running(double gap, double form) {
        public double tight() {
            return gap - form / 2;
        }

        public double play() {
            return gap + form / 2;
        }

        /** 锉一把。本来就转得动的不再锉：料锉掉了补不回来。 */
        public Running filed() {
            return tight() >= EASY ? this : new Running(Math.min(EASY + form / 2, gap + FILE_STROKE), form);
        }
    }

    /** 余量 journal 的轴颈转在余量 seat 的瓦里，两件连同别的零件一共歪斜 form。 */
    public static Running running(double journal, double seat, double form) {
        return new Running(CLEARANCE - journal - seat, form);
    }

    /**
     * 照着余量 seat 的瓦现做一根轴，做成什么余量才转得起来：瓦孔小了轴就车细。这台机器从此只认这样的瓦，标准的换进去反而旷，
     * 所以要想以后换得上备件，一开始就得用合标准的。
     */
    public static double madeFor(double seat, double form) {
        return CLEARANCE - Math.max(CLEARANCE, EASY + form / 2) - seat;
    }

    /** 轴瓦散热，W/K：巴掌大的铸铁轴承座露在空气里，约 0.05 m² × 10 W/(m²·K)。 */
    private static final double COOLING = 0.5;
    /** 轴比轴承座先热、热得多，间隙每升 1 K 收掉这么多微米：75 mm × 12e-6/K，两边的温差约占四分之一。 */
    private static final double CLOSING = 0.225;
    /** 轴承热起来要多久，秒。真实的是一小时多，和昼夜一样压缩七十二倍。 */
    private static final double WARMING_SECONDS = 70;
    /** 抱死过的瓦拉出沟来，形状误差添这么多。 */
    private static final double SCORED = 50;
    /** 烫到闻得见油焦味、看得见冒烟。 */
    private static final double SMOKING_K = 360;

    /** 磨下来的里面有几成是轴上的：谁软谁磨得多，按硬度反着分。软铜瓦护着轴，瓦越硬，自己越耐磨，轴越吃亏。两个硬度用同一种单位。 */
    public static double fromJournal(double seat, double journal) {
        return seat / (seat + journal);
    }

    /** 装在机器里的这副轴和瓦，会热，会磨。 */
    public static final class Bearing {
        private double gap, form, hardness, kelvin;
        private final double journal;
        private boolean seized;
        /** 磨损有几成落在轴上，轴已经细了多少微米。没记着轴的机器全算在瓦上。 */
        private double share, thinned;

        /** 新装好的一副。 */
        public Bearing(Running fit, double journal, double hardness, double kelvin) {
            this(fit, journal, hardness, kelvin, false);
        }

        /**
         * @param journal  机器里那根轴颈的余量；换瓦的时候它不变
         * @param hardness 瓦比纯铜耐磨几倍（{@link Wear#pascals} 的比）
         */
        public Bearing(Running fit, double journal, double hardness, double kelvin, boolean seized) {
            this.journal = journal;
            gap = fit.gap();
            form = fit.form();
            this.hardness = Math.max(0.1, hardness);
            this.kelvin = kelvin;
            this.seized = seized;
        }

        public Running fit() {
            return new Running(gap, form);
        }

        public double journal() {
            return journal;
        }

        public double hardness() {
            return hardness;
        }

        /** 这副轴承里的轴也会磨：磨损的几成落在它身上，已经细了多少微米。 */
        public Bearing wearing(double share, double thinned) {
            this.share = share;
            this.thinned = thinned;
            return this;
        }

        /** 磨损有几成落在轴上。 */
        public double share() {
            return share;
        }

        /** 从装上这副瓦起，轴磨细了多少微米。 */
        public double thinned() {
            return thinned;
        }

        /** 抱死的时候轴上拉出来的沟，微米；另一半在瓦上。 */
        public double scored(double began) {
            return share > 0 ? Math.max(0, form - began) / 2 : 0;
        }

        public double kelvin() {
            return kelvin;
        }

        public boolean seized() {
            return seized;
        }

        /** 转不动：装得太紧，或者抱死了。 */
        public boolean stuck() {
            return seized || fit().tight() <= 0;
        }

        public boolean smoking() {
            return kelvin >= SMOKING_K;
        }

        /** 摩擦是配得正好时的几倍：紧了油膜薄，和间隙成反比；旷得厉害了轴在里面跳，也费力。 */
        public double friction() {
            return gap < CLEARANCE ? CLEARANCE / Math.max(5, gap) : 1 + Math.max(0, fit().play() - 2 * CLEARANCE) / 500;
        }

        /**
         * 转了一秒。dragTorque 是这副轴承这一秒的摩擦扭矩，N·m；rubbed 是配得正好的纯铜瓦这一秒磨掉多少微米，看载荷、转速和油
         * （{@link Oiling.State#rubbed}）。正好这一秒抱死了返回 true。
         */
        public boolean second(double speed, double dragTorque, double rubbed, double ambientK) {
            double settled = ambientK + dragTorque * speed / COOLING;
            kelvin = settled + (kelvin - settled) * Math.exp(-1 / WARMING_SECONDS);
            if (speed <= 0 || stuck()) return false;
            double tight = fit().tight();
            if (tight - CLOSING * (kelvin - ambientK) <= 0) {
                seized = true;
                form += SCORED;
                return true;
            }
            // Tight bearings bed in: the high spots go first. Loose ones knock, and hammer themselves looser.
            double gone = rubbed * (1 + fit().play() / CLEARANCE) / 2 * CLEARANCE / Math.clamp(tight, 5, CLEARANCE) / hardness;
            gap += gone;
            thinned += share * gone;
            return false;
        }

        /** 锉一把、刮一刮；用不着锉返回 false。抱死的拿撬棍别开，刮到转得动为止。 */
        public boolean file() {
            Running filed = fit().filed();
            boolean freed = seized && filed.tight() >= EASY;
            if (filed.equals(fit()) && !freed) return false;
            gap = filed.gap();
            if (freed) seized = false;
            return true;
        }
    }

    // ---- 活塞和气缸

    /** 缸径，mm。游戏里的气缸只有一种，蒸汽机、压缩机、内燃机共用。 */
    public static final double BORE_MM = 300;

    /**
     * 缸里的汽、气、水有几成没从活塞边上漏掉。
     *
     * @param form    缸不圆多少，微米
     * @param follows 填料跟得上多少，微米：皮圈上盖水能跟一厘米，麻丝浸牛油一两毫米，开口铁环零点一毫米
     * @param flux    缝里每平方米每秒漏过去多少，kg（或 mol，和 flow 一致）
     * @param flow    机器每秒正经用掉多少
     */
    public static double kept(double form, double follows, double flux, double flow) {
        double gap = Math.max(0, form - follows) / 2 * 1e-6;
        return 1 / (1 + flux * Math.PI * BORE_MM / 1000 * gap / flow);
    }

    /** 活塞环、填料压着缸壁的比压，Pa；活塞平均每秒走一米。 */
    private static final double RING_PASCALS = 0.15e6, PISTON_SPEED = 1;

    /** 一秒里缸壁磨得不圆了多少微米：上下两头汽压最高、走得最慢，油膜最薄，磨得最深，所以磨掉多少就不圆多少。hardness 是缸的硬度，级。 */
    public static double bore(double hardness, double kelvin) {
        return 1e6 * Wear.rubbed(Wear.GREASED, Wear.pascals(hardness), RING_PASCALS, PISTON_SPEED, kelvin);
    }

    /** 饱和蒸汽从缝里冲出去，kg/(s·m²)：Napier（1830 年代）量出来的老公式，每秒磅数 = 平方英寸 × 磅压 ÷ 70。 */
    public static double steamFlux(double gaugeAtm) {
        return (gaugeAtm + 1) * 101_325 / 686;
    }

    private Fits() {}
}
