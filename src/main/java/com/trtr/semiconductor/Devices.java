package com.trtr.semiconductor;

import com.trtr.semiconductor.Wafer.Layer;

/**
 * 从一片晶圆算出做成的管子是什么参数：掺了多少、结多深、基区多薄、载流子活多久，都从片子上读，一个也不查表。
 * 公式是教科书上的（Sze, Physics of Semiconductor Devices，第 2、3 章）。
 */
public final class Devices {
    private static final double Q = Semiconductor.CHARGE;
    private static final double VT = Semiconductor.THERMAL_VOLTS;
    /** 放大倍数低于它就是废品。 */
    public static final double MIN_BETA = 5;

    /** 三个数，意思同 {@link com.trtr.circuit.Part} 的 a、b、c。 */
    public record Numbers(double a, double b, double c) {}

    /** 做不成的原因（译文键的末段）。 */
    public static final class Failure extends Exception {
        public final String reason;

        Failure(String reason) {
            super(reason, null, false, false);
            this.reason = reason;
        }
    }

    private static void sound(Wafer wafer, boolean needsSingle) throws Failure {
        if (!wafer.work().flaw().isEmpty()) throw new Failure(wafer.work().flaw());
        if (wafer.surface().damage() > 0) throw new Failure("rough");
        if (needsSingle && !wafer.single()) throw new Failure("polycrystal");
    }

    // —— 锗：点接触与合金结 ——

    /** 一片锗切几个管芯。 */
    public static final int GERMANIUM_DICE = 8;
    /** 点接触要的锗：n 型，几欧姆厘米以内（太纯了接触电阻大，太脏了不整流）。 */
    private static final double POINT_MAX_DOPING = 5e16;

    /**
     * 点接触二极管（1N34，1946）：一根弹簧针尖压在 n 型锗上。多晶也行。
     * 饱和电流 = q·A·ni²·Dp/(N·Lp)，针尖下面形成的 p 区半径取 50 µm；串联电阻是针尖的扩展电阻 ρ/(4a)。
     */
    public static Numbers pointDiode(Wafer wafer) throws Failure {
        sound(wafer, false);
        double n = nType(wafer, POINT_MAX_DOPING);
        double radius = 50e-4;
        double dp = wafer.material().diffusion(false, n);
        double length = Math.sqrt(dp * wafer.lifetime());
        double ni = wafer.material().intrinsic;
        double saturation = Q * Math.PI * radius * radius * ni * ni * dp / (n * length);
        return new Numbers(saturation, 1.3 * VT, wafer.material().resistivity(wafer.body()) / (4 * radius));
    }

    private static double nType(Wafer wafer, double most) throws Failure {
        double net = wafer.body().net();
        if (net <= wafer.material().intrinsic) throw new Failure(net < 0 ? "p_type" : "intrinsic");
        if (net > most) throw new Failure("too_much_dope");
        return net;
    }

    /**
     * 点接触晶体管（Bardeen, Brattain 1947）：两根针尖相距五十微米，发射极注入的空穴有一部分活着走到集电极，
     * 把集电极下面的势垒冲低，出来的电流比进去的还多（α 大于 1）。α 大于 1 的管子共射接法会自激，
     * 只能加电阻压着用，压稳了以后的放大倍数按 2～5 计——这个范围是为玩法取的，空穴活得越多越高。
     */
    public static Numbers pointTransistor(Wafer wafer) throws Failure {
        sound(wafer, true);
        double n = nType(wafer, POINT_MAX_DOPING);
        double dp = wafer.material().diffusion(false, n);
        double alive = Math.exp(-50e-4 / Math.sqrt(dp * wafer.lifetime()));
        double ni = wafer.material().intrinsic;
        double saturation = Q * Math.PI * 25e-4 * 25e-4 * ni * ni * dp / (n * 50e-4);
        return new Numbers(-(2 + 3 * alive), saturation, 0.1);
    }

    /** 铟珠在这个温度以下化不开锗，K。 */
    public static final double ALLOY_MIN_K = 700;

    /** 化开的铟里溶得下多少锗（摩尔分数）：Thurmond, Kowalchik 1960 的液相线，800 K 上下拟合。 */
    static double germaniumInIndium(double kelvin) {
        return Math.min(0.9, Math.exp(4.66 - 5177 / kelvin));
    }

    /** 每一面的铟往里化多深，µm：珠子越热，溶进去的锗越多。珠子的大小折成 225 µm 厚的一层铟。 */
    public static double alloyDepth(double kelvin) {
        double x = germaniumInIndium(kelvin);
        return kelvin < ALLOY_MIN_K ? 0 : 225 * x / (1 - x);
    }

    /** 两面化完以后中间剩下的基区，µm。 */
    public static double alloyBase(Wafer wafer) {
        return wafer.surface().micron() - 2 * alloyDepth(wafer.work().alloyK());
    }

    /**
     * 合金结晶体管（Saby 1951）：n 型锗片两面各化进一粒铟，冷下来重新长出来的那一层满是铟，是 p 型；中间剩的就是基区。
     * 1/β = 注入损失 + 基区里走到一半就复合的 + 发射极边上表面复合掉的。
     */
    public static Numbers alloyTransistor(Wafer wafer) throws Failure {
        sound(wafer, true);
        if (wafer.work().bead() < 2) throw new Failure("not_alloyed");
        double n = nType(wafer, 1e17);
        double width = alloyBase(wafer) * 1e-4;
        if (width <= 0) throw new Failure("alloyed_through");
        double emitterArea = 0.008; // a bead one millimetre across
        double dp = wafer.material().diffusion(false, n);
        double dn = wafer.material().diffusion(true, 4e18);
        // Regrown germanium holds indium up to its solid solubility, 4e18 (Trumbore 1960); the electron it lets back in dies within 10 µm.
        double injection = dn * n * width / (dp * 4e18 * 10e-4);
        double transport = width * width / (2 * dp * wafer.lifetime());
        double surface = SURFACE_VELOCITY * width * 0.3 / dp;
        double beta = 1 / (injection + transport + surface);
        if (beta < MIN_BETA) throw new Failure(transport > surface ? "short_life" : "thick_base");
        double ni = wafer.material().intrinsic;
        double saturation = Q * emitterArea * ni * ni * dp / (n * width);
        return new Numbers(-beta, saturation, dissipation(Semiconductor.GERMANIUM, 400));
    }

    /** 腐蚀过、没有氧化层护着的表面，每秒吃掉多深的载流子，cm/s。 */
    private static final double SURFACE_VELOCITY = 500;

    /** 最大耗散 = （结允许的最高温度 − 25 ℃）÷ 热阻。锗到 85 ℃ 就漏得关不住，硅能到 200 ℃。 */
    static double dissipation(Semiconductor material, double kelvinPerWatt) {
        return ((material == Semiconductor.GERMANIUM ? 85 : 200) - 25) / kelvinPerWatt;
    }

    // —— 硅：平面晶体管 ——

    /** 三块版：基区窗、发射区窗、引线。 */
    public static final int MASKS = 3;
    /** 一片上切六十四个晶体管管芯（真有四百来个，取整数个好数）。 */
    public static final int SILICON_DICE = 64;
    /** 单个晶体管的管芯，cm²。 */
    public static final double DIE_AREA = 0.01;
    /** 落下的灰里十成有一成正好毁掉一处图形。 */
    private static final double KILLING = 0.1;

    /** 扩散做成的两个结：从表面到发射结、到集电结的深度，cm；没有返回 null。 */
    public static double[] junctions(Wafer wafer) {
        if (wafer.layers().size() < 2) return null;
        Layer base = wafer.layers().get(0);
        Layer emitter = wafer.layers().get(1);
        double body = Math.abs(wafer.body().net());
        double step = 1e-6; // 0.01 µm
        double first = -1;
        for (double x = 0; x < 40e-4; x += step) {
            if (first < 0 && base.at(x) >= emitter.at(x)) first = x;
            if (base.at(x) <= body) return new double[] {first < 0 ? x : first, x};
        }
        return null;
    }

    /** 单层扩散（二极管、太阳电池）的结深，cm。 */
    public static double junction(Wafer wafer) {
        if (wafer.layers().isEmpty()) return 0;
        Layer layer = wafer.layers().get(0);
        double body = Math.abs(wafer.body().net());
        return layer.surface() <= body ? 0 : 2 * Math.sqrt(layer.dt() * Math.log(layer.surface() / body));
    }

    /**
     * 平面晶体管（Hoerni 1959）。基区和发射区里的杂质沿深度积分（Gummel 数）：
     * 放大倍数 ≈ 发射区的总量 ÷ 基区的总量，再打重掺杂让禁带变窄的折扣；饱和电流 = q·A·ni²·D ÷ 基区的总量。
     */
    public static Numbers planarTransistor(Wafer wafer) throws Failure {
        sound(wafer, true);
        if (wafer.layers().size() < 2) throw new Failure("no_emitter");
        Layer base = wafer.layers().get(0);
        Layer emitter = wafer.layers().get(1);
        int type = wafer.body().net() >= 0 ? 1 : -1;
        if (base.dopant().charge() != -type || emitter.dopant().charge() != type || wafer.layers().size() > 2) throw new Failure("wrong_order");
        if (wafer.work().masks() < MASKS || !wafer.work().metal()) throw new Failure("no_contacts");
        double[] depth = junctions(wafer);
        if (depth == null || depth[1] - depth[0] < 0.05e-4) throw new Failure("punched_through");
        double body = Math.abs(wafer.body().net());
        double inBase = 0;
        double inEmitter = 0;
        double step = (depth[1]) / 400;
        for (double x = step / 2; x < depth[1]; x += step) {
            double net = emitter.at(x) - base.at(x);
            if (x < depth[0]) inEmitter += Math.max(0, net) * step;
            else inBase += Math.max(0, -net - body) * step;
        }
        if (inBase <= 1e10) throw new Failure("punched_through");
        boolean electrons = type > 0; // carriers crossing the base of an NPN
        double width = depth[1] - depth[0];
        double baseDope = inBase / width;
        double through = wafer.material().diffusion(electrons, baseDope);
        double back = wafer.material().diffusion(!electrons, inEmitter / Math.max(1e-6, depth[0]));
        // Heavy doping narrows the gap by about a tenth of a volt, and lets fifty times as many carriers back (Slotboom 1976).
        double injection = 50 * back * inBase / (through * Math.max(1, inEmitter));
        double transport = width * width / (2 * through * wafer.lifetime());
        double beta = 1 / (injection + transport + 0.004); // the oxide keeps all but a last trickle of surface recombination away
        if (beta < MIN_BETA) throw new Failure(transport > injection ? "short_life" : "thick_base");
        double ni = wafer.material().intrinsic;
        double saturation = Q * 1e-3 * ni * ni * through / inBase; // emitter 0.3 mm across
        return new Numbers(type * beta, saturation, dissipation(Semiconductor.SILICON, 500));
    }

    /** 一个管芯没让灰毁掉的机会：面积越大越难（泊松）。 */
    public static double yield(Wafer wafer, double area) {
        return Math.exp(-area * wafer.surface().defects() * KILLING);
    }

    /** 一片切得出多少块集成电路的管芯，至多 {@link #SILICON_DICE}。 */
    public static int chips(ChipDesign design) {
        return (int) Math.min(SILICON_DICE, Math.floor(0.8 * Wafer.area(Semiconductor.SILICON) / design.area()));
    }

    // —— 功率二极管 ——

    /** 一片硅切几个大管芯。 */
    public static final int POWER_DICE = 4;

    /** 做成的整流二极管：参数，和它顶得住的反向电压。 */
    public record Rectifier(Numbers part, double reverseVolts) {}

    /** 硅整流管（1954 年起）：n 型片一面扩散硼，整片做成几个大结。反向耐压由片子的掺杂定，位错会让它提前漏电。 */
    public static Rectifier powerDiode(Wafer wafer) throws Failure {
        sound(wafer, true);
        if (wafer.layers().size() != 1) throw new Failure("no_junction");
        double n = Math.abs(wafer.body().net());
        if (wafer.layers().get(0).dopant().charge() * wafer.body().net() >= 0) throw new Failure("no_junction");
        double deep = junction(wafer);
        if (deep < 2e-4) throw new Failure("shallow_junction");
        double area = Wafer.area(Semiconductor.SILICON) / POWER_DICE;
        boolean holes = wafer.body().net() > 0;
        double d = wafer.material().diffusion(!holes, n);
        double ni = wafer.material().intrinsic;
        double saturation = Q * area * ni * ni * d / (n * Math.sqrt(d * wafer.lifetime()));
        // Flooded with carriers in the forward direction the body conducts some fifty times better than at rest.
        double series = wafer.material().resistivity(wafer.body()) * wafer.surface().micron() * 1e-4 / area / 50;
        double volts = wafer.material().breakdownVolts(n) / (1 + wafer.dislocations() / 1e4);
        return new Rectifier(new Numbers(saturation, 1.2 * VT, series), volts);
    }

    // —— 太阳电池 ——

    /** 晴天正午的阳光，W/cm²（AM1）；硅吸收得了的部分全变成电流是 40 mA/cm²。 */
    public static final double SUN = 0.1;
    private static final double FULL_CURRENT = 0.040;

    /**
     * 太阳电池的效率（Chapin, Fuller, Pearson 1954 做到 6%，六十年代 14%）。
     * 光生的载流子要在寿命里走到结上才算数；结太深，蓝光全死在表面那一层；七十到一百一十纳米的氧化层正好减反射。
     */
    public static double solarEfficiency(Wafer wafer) throws Failure {
        sound(wafer, false);
        if (wafer.layers().size() != 1 || wafer.layers().get(0).dopant().charge() * wafer.body().net() >= 0) throw new Failure("no_junction");
        double n = Math.abs(wafer.body().net());
        boolean electrons = wafer.body().net() < 0;
        double d = wafer.material().diffusion(electrons, n);
        double length = Math.sqrt(d * wafer.lifetime());
        double collected = length / (length + 50e-4) * Math.exp(-junction(wafer) / 3e-4);
        double oxide = wafer.surface().oxide();
        double admitted = oxide >= 70 && oxide <= 110 ? 0.9 : oxide < 20 ? 0.65 : 0.75;
        double current = FULL_CURRENT * collected * admitted;
        double ni = wafer.material().intrinsic;
        double saturation = Q * ni * ni * d / (n * length);
        double volts = VT * Math.log(current / saturation + 1);
        double reduced = volts / VT;
        double fill = 0.9 * (reduced - Math.log(reduced + 0.72)) / (reduced + 1);
        return current * volts * fill / SUN;
    }

    private Devices() {}
}
