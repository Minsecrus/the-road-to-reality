package com.trtr.process;

/**
 * 轴、齿轮、皮带和飞轮的数（docs/018 机械动力）。转速一律 rad/s，扭矩 N·m，转动惯量 kg·m²。
 *
 * <pre>
 * 作坊轴   30 r/min   水轮、风车、牲口、人力直接带的轴；锤、风箱、捣杆、磨、锯、泵按它做
 * 天轴    150 r/min   蒸汽机厂房的天轴；机床、轧机、压缩机、发电机按它做
 * </pre>
 *
 * 功率 = 扭矩 × 转速。同一台机器接在慢轴上，转得慢，吃的功率也少。
 */
public final class Shafting {
    /** 作坊轴：一两米的水轮，轮缘每秒走一两米，合每分钟二三十转；人摇曲柄也是这个快慢。 */
    public static final double MILL = rpm(30);
    /** 天轴：十九世纪机器厂的天轴每分钟 120～150 转，科利斯蒸汽机、早期的煤气机和柴油机也在这个范围。 */
    public static final double LINE = rpm(150);

    public static double rpm(double turnsPerMinute) {
        return turnsPerMinute * Math.PI / 30;
    }

    public static double toRpm(double speed) {
        return speed * 30 / Math.PI;
    }

    // ---- 轴承的摩擦扭矩 = 摩擦系数 × 重量 × 轴颈半径，转起来就有，和带不带活无关

    /** 一格橡木轴：粗 0.37 m，重约 77 kg；铁轴颈半径 2.5 cm，抹了油脂的木瓦、铜瓦 μ ≈ 0.08。 */
    public static final double WOODEN_SHAFT_DRAG = 1.5;
    /** 一格 75 mm 钢轴连法兰约 45 kg，巴氏合金瓦、隔一阵浇一次油 μ ≈ 0.05。 */
    public static final double IRON_SHAFT_DRAG = 0.8;
    /** 四只木齿轮和它们的短轴。 */
    public static final double GEARBOX_DRAG = 2;
    public static final double PULLEY_DRAG = 1;
    /** 约 0.9 t 的轮子架在两只好瓦上：8.8 kN × 0.03 × 4 cm。转着的飞轮靠它慢慢停下来。 */
    public static final double FLYWHEEL_DRAG = 10;
    /** 一台机器自己的轴承。 */
    public static final double MACHINE_DRAG = 1;

    /** 木齿轮啮合吃掉传过去的功的 3%；皮带每绕一只轮来回弯一次（1.5%），丢速另算。 */
    public static final double GEARBOX_LOSS = 0.03;
    public static final double PULLEY_LOSS = 0.015;

    // ---- 转动惯量

    /** 橡木轴 ½·m·r²。 */
    public static final double WOODEN_SHAFT_INERTIA = 1.4;
    public static final double IRON_SHAFT_INERTIA = 0.1;
    public static final double GEARBOX_INERTIA = 3;
    public static final double PULLEY_INERTIA = 5;
    /** 铸铁轮缘约 0.9 t，离轴心 0.42 m。天轴上（150 r/min）存 20 kJ，作坊轴上只有 0.8 kJ：飞轮要装在快轴上。 */
    public static final double FLYWHEEL_INERTIA = 160;
    /** 轮缘离轴心多远，m。 */
    private static final double FLYWHEEL_RIM = 0.42;
    /**
     * 转到这么快，铸铁轮缘自己把自己扯断，rad/s。轮缘里的拉应力 = 密度 × 线速度²，和轮子粗细无关：
     * 手册上铸铁只敢按 12000 psi（83 MPa）算，7200 kg/m³，线速度约 107 m/s。设计时只准到 100 英尺每秒（30 m/s），应力差着十来倍。
     */
    public static final double FLYWHEEL_BURSTS = Math.sqrt(83e6 / 7200) / FLYWHEEL_RIM;
    /** 应力到了强度的三成，轮子嗡嗡响，靠近的人听得出不对。 */
    public static final double FLYWHEEL_HUMS = FLYWHEEL_BURSTS * Math.sqrt(0.3);
    /** 一台机器里跟着转的部件。 */
    public static final double MACHINE_INERTIA = 4;

    // ---- 扭起来有多硬（Torsion）：一格轴扭过一弧度要多大劲 = 剪切模量 × π·d⁴/32 ÷ 一米，N·m

    /** 75 mm 的铁轴，剪切模量 79 GPa。 */
    public static final double IRON_SHAFT_STIFFNESS = 79e9 * Math.PI * Math.pow(0.075, 4) / 32;
    /** 37 cm 的橡木轴，顺纹的剪切模量约 0.8 GPa：料软，可是粗，比铁轴还硬五倍。 */
    public static final double WOODEN_SHAFT_STIFFNESS = 0.8e9 * Math.PI * Math.pow(0.37, 4) / 32;
    /** 来回扭一次变成热的那一份（损耗因子）：铁轴连着螺栓法兰、键槽一分上下，木头四分，皮带一成半，橡胶和皮圈两成。 */
    public static final double IRON_LOSS = 0.01, WOOD_LOSS = 0.04, BELT_LOSS = 0.15, BUSH_LOSS = 0.2;

    /** 两层牛皮、18 cm 宽、1 cm 厚，拉伸模量约 250 MPa；上下两股都在拉。跨得越远越软。扭过一弧度，在半径 radius 的轮上要多大劲，N·m。 */
    public static double beltStiffness(double span, double radius) {
        return 2 * 250e6 * 0.18 * 0.01 / span * radius * radius;
    }

    /**
     * 法兰眼里给螺栓套上一圈软的（弹性套柱销联轴器，1900 年代起给电动机、水泵用）：八个眼，一圈 1 cm 厚，
     * 压在螺栓直径 2 cm、长 5 cm 的那一面上。皮圈压缩模量约 60 MPa，橡胶约 6 MPa。橡胶夹在眼里没处挤，平时只敢用到两三兆帕，
     * 瞬时压到十兆帕才碎，合四五千牛米：75 mm 轴的柱销联轴器，样本上准的最大扭矩也是这个数。
     *
     * @param modulus 压缩模量，Pa
     * @param crush   压烂它的压力，Pa
     */
    public enum Bush {
        LEATHER(60e6, 20e6), RUBBER(6e6, 10e6);

        private static final double FACE = 0.02 * 0.05, THICK = 0.01;
        public final double stiffness, torque;

        Bush(double modulus, double crush) {
            stiffness = modulus * FACE / THICK * PIN_HOLES * PIN_ARM * PIN_ARM;
            torque = crush * FACE * PIN_HOLES * PIN_ARM;
        }
    }

    /** 大机器的转子：额定转速时存着 seconds 秒的额定功（电力行业说的惯性常数；蒸汽机、水轮机约半秒，小电动机约两成）。 */
    public static double rotor(double ratedWatts, double ratedSpeed, double seconds) {
        return 2 * seconds * ratedWatts / (ratedSpeed * ratedSpeed);
    }

    // ---- 起动

    /** 停着的机器要比转着时多费这些劲才动得起来：轴承里的油挤干了，料压着刀和磨盘。 */
    public static final double BREAKAWAY = 1.3;

    /** 机器造的时候留的余量。轴比这还快，料来不及喂、锤来不及落、刀刃发红，活不再变快。 */
    public static final double USEFUL_OVERSPEED = 1.25;

    // ---- 皮带

    /** 弹性滑动：拉紧的一边比松的一边长，满载时从动轮总要慢 2% 上下。再慢就是打滑。 */
    public static final double CREEP = 0.02;
    /**
     * 两层牛皮、18 cm 宽的带拉得动多少，N。Machinery's Handbook 一类手册的老规矩：单层皮带一英寸宽、每分钟走 800 英尺传一马力，
     * 合每厘米 72 N，双层约 1.6 倍。
     */
    public static final double LEATHER_BELT_PULL = 2070;
    // ---- 拧得断的地方

    /**
     * 75 mm 的熟铁轴，剪应力过了 150 MPa 就拧过去不再弹回来：τ·π·d³ ÷ 16。一台机器直接带不到这么大，
     * 几级减速叠起来、后面又卡住的时候才会。
     */
    public static final double IRON_SHAFT_TORQUE = 150e6 * Math.PI * Math.pow(0.075, 3) / 16;
    /** 硬木轮齿根部能受约 20 kN（齿距 7.5 cm、齿宽 12 cm 的角木，弯到一百兆帕上下打个四五折算冲击），大轮的节圆半径 0.45 m。 */
    public static final double GEARBOX_TORQUE = 20_000 * 0.45;
    /** 法兰联轴器一圈八个眼，眼心离轴心 6 cm，两片法兰合厚 10 cm。 */
    public static final int PIN_HOLES = 8;
    private static final double PIN_ARM = 0.06, PIN_CM = 10;

    /**
     * 一根钉子穿过法兰当剪切销，传得了多大的扭矩：粗细由它的分量定，抗剪取抗拉的六成。拧过这么多它先断，轴和齿轮都没事。
     */
    public static double pinTorque(com.trtr.chem.Mixture nail) {
        double squareCm = com.trtr.chem.MaterialProperties.volumeCm3(nail) / PIN_CM;
        return 0.6 * com.trtr.chem.MaterialProperties.tensileMPa(nail, false) * 100 * squareCm * PIN_ARM;
    }

    /** 一条皮带最多跨的格数。 */
    public static final int BELT_SPAN = 8;
    /** 塔轮三档的半径，米。两头的塔轮大小相对，带在哪一档都一样长，不用换带。 */
    private static final double[] CONE = {0.44, 0.33, 0.22};
    public static final int CONE_STEPS = CONE.length;
    public static final int MIDDLE_STEP = 1;

    public static double coneRadius(int step) {
        return CONE[step];
    }

    /** 皮带在这头的第几档，在那头就是对着的那一档。 */
    public static int facingStep(int step) {
        return CONE_STEPS - 1 - step;
    }

    /**
     * 皮带在光滑的铁轮上蹭掉多少，m³ 每焦：砂纸上的磨耗（DIN 53516，约 200 mm³ 一道、240 焦）的千分之一，合牛皮带正常用几年。
     */
    private static final double BELT_RUBS_OFF = 1e-12;

    /** 皮带过一秒磨薄几成：滑着磨出来多少热，就磨掉多少皮。正常的弹性滑动几年才磨薄一半，打滑的几天。 */
    public static double beltWorn(double heatWatts, double span) {
        return BELT_RUBS_OFF * Math.max(0, heatWatts) * Wear.CLOCK / ((2 * span + 2) * 0.18 * 0.01);
    }

    /** 绕在轮上发热的那段带和轮缘，J/K；散到空气里的，W/K。 */
    public static final double BELT_HEAT_CAPACITY = 6000, BELT_COOLING = 50;
    /** 冒烟；皮和橡胶焦了，带断。 */
    public static final double BELT_SMOKES_K = 370, BELT_BURNS_K = 470;

    /** 皮带过一秒：打滑磨出 heatWatts 的热。 */
    public static double beltTemperature(double kelvin, double heatWatts, double ambientK) {
        double settled = ambientK + heatWatts / BELT_COOLING;
        return settled + (kelvin - settled) * Math.exp(-BELT_COOLING / BELT_HEAT_CAPACITY);
    }

    // ---- 齿轮箱

    /** 大轮的节圆半径、齿宽、齿厚，米。 */
    private static final double WHEEL_RADIUS = 0.45, TOOTH_WIDTH = 0.12, TOOTH_THICK = 0.0375;
    /** 两只齿碰着的那一条有多宽，米；齿面一边滚一边滑，滑的那一份是节圆线速度的一成半。 */
    private static final double CONTACT = 0.01, SLIDES = 0.15;
    /** 鹅耳枥、苹果木端面的压痕硬度，约 40 MPa。 */
    private static final double COG_PASCALS = 40e6;

    /**
     * 齿轮箱转一秒，小轮的齿磨薄几成。一样的线速度，小轮的每只齿十二分之一的时间在咬着，先磨坏的总是它。齿面上的牛油每转一圈抹匀一回，
     * 油膜算撑得开的；轴承干了，齿也是干的，可木头不像金属那样咬住，干磨也只快一百倍。
     *
     * @param twist 传着的扭矩，sway 是来回扭的那一份，N·m：来回的比传着的还大，齿就一开一合地敲，一下一下地崩
     * @param speed 大轮的转速，rad/s
     */
    public static double teethWorn(double twist, double sway, double speed, double dryness) {
        double force = (twist + sway) / WHEEL_RADIUS, pressed = force / (TOOTH_WIDTH * CONTACT);
        double hammered = twist <= 0 ? 1 : Math.pow(Math.max(1, sway / twist), 2);
        return hammered * Wear.rubbed(Wear.FLOODED * Math.pow(100, dryness), COG_PASCALS, pressed, SLIDES * WHEEL_RADIUS * speed, 300) / PINION_TEETH / TOOTH_THICK;
    }

    /** 齿磨薄了 worn 成，还扛得住多大的扭矩：弯曲强度跟着厚度的平方走。 */
    public static double teethHold(double worn) {
        return GEARBOX_TORQUE * (1 - worn) * (1 - worn);
    }

    /** 小齿轮的齿数，和大齿轮可选的齿数：六倍以内一级就做得出，再多要两只箱子串起来。 */
    public static final int PINION_TEETH = 12;
    public static final int MAX_GEAR = 6;

    /** 鼠笼小轮、平轴大轮的一级木齿轮，每级最多约六倍，是齿太少就咬不住。 */
    public static int gearTeeth(int ratio) {
        return PINION_TEETH * ratio;
    }

    private Shafting() {}
}
