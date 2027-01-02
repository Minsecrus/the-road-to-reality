package com.trtr.process;

import com.trtr.chem.Element;
import com.trtr.chem.Heat;
import com.trtr.chem.IronworksChemistry;
import com.trtr.chem.Mixture;
import com.trtr.chem.Oils;
import com.trtr.chem.Substance;
import com.trtr.chem.TRTRSubstances;

/**
 * 内燃机（docs/040）。纯数值：烧什么、出多少力、热往哪儿去、怎么起动。
 *
 * <pre>
 * 烧掉的油气的热
 *   → 轴（效率 × 负荷；空转也要吃一份油，见 idle）
 *   → 缸套里的水（jacket）：没有散热器就烧开蒸掉；水干了机身越来越烫，到 450 K 活塞咬死
 *   → 其余跟着废气走
 * </pre>
 *
 * 点火花的机器把油先蒸成气再吸进去，蒸不出来的重油点不着；柴油机靠压缩的热点火，轻油迟迟不着，一着就全着，敲缸。
 */
public final class EngineRules {
    /** 点火的办法。它决定吃什么。 */
    public enum Cycle {
        /**
         * 点火花的，压缩只是多使点劲，漏掉七成才点不着。柴油机的火是压出来的：压到十六分之一，空气升到 770 K 上下，
         * 漏掉一成，又冷了三十度，喷进去的油来不及着。
         */
        GAS(0.3, 5), SPARK(0.3, 8), DIESEL(0.9, 32);

        /** 缸壁每一下挨的压力折成一直顶着的大气压数：爆发的尖峰有两三倍，只一瞬间。 */
        public double pressureAtm() {
            return this == GAS ? 10 : this == SPARK ? 15 : 25;
        }

        /** 压缩冲程末了缸里至少要剩下几成的气，才着得了火。 */
        public final double compression;
        /** 环、缸都好的时候，盘着车量得到的缸压，大气压：煤气机压四倍，汽油机五六倍，柴油机十五倍，压得快还要热上去。 */
        public final double squeezedAtm;

        Cycle(double compression, double squeezedAtm) {
            this.compression = compression;
            this.squeezedAtm = squeezedAtm;
        }
    }

    /** 活塞环跟得上气缸不圆的这么多，微米。 */
    private static final double RINGS_FOLLOW = 50;
    /** 缸里一份新鲜空气，kg；压缩最后那一下约 0.1 s，十来个大气压的热空气每平方米每秒漏掉 2400 kg。 */
    private static final double CHARGE_KG = 0.033, SQUEEZE_SECONDS = 0.1, AIR_FLUX = 2400;

    /**
     * 气缸不圆 form 微米、活塞环磨掉了 worn 成，压缩完还剩几成的气。环薄了先由弹力补上，弹力也跟着没了，所以前一半看不出来，
     * 后一半越漏越快（和 {@link Packing.Duty#kept} 一样）。
     */
    public static double compression(double form, double worn) {
        return Fits.kept(form + worn * worn * RING_LIMIT * 1e6, RINGS_FOLLOW * (1 - worn), AIR_FLUX, CHARGE_KG / SQUEEZE_SECONDS);
    }

    /** 环磨到头的机器多烧几倍的机油：油从缸壁上窜进去，冒蓝烟。 */
    private static final double BURNS_OIL = 5;

    /**
     * watts 轴功率；efficiency 满负荷有效效率；idle 空转耗油占满负荷的比例；jacket 热量进缸套水的比例；
     * tankMb 油箱（煤气机是气囊，mol）；waterMb 水套；heatCapacity 气缸那一截铁的热容，J/K；crankJoules 盘过压缩冲程要的功，J。
     */
    public enum Model {
        /** 奥托 1876 年的四冲程，八十年代做到二十马力。有效效率 14～19%。 */
        GAS_ENGINE(Cycle.GAS, 15_000, 0.17, 0.20, 0.35, 20, 4000, 60e3, 400, true),
        /** 四缸，化油器加高压磁电机，一九〇〇年代。 */
        PETROL_ENGINE(Cycle.SPARK, 20_000, 0.20, 0.20, 0.30, 4000, 2000, 30e3, 300, false),
        /** 1897 年验收的头一台是 26%，二十年后的固定式柴油机 32～34%。 */
        DIESEL_ENGINE(Cycle.DIESEL, 60_000, 0.33, 0.10, 0.25, 8000, 8000, 120e3, 900, true),
        /** 三吨载货汽车，三十五马力上下。 */
        LORRY(Cycle.SPARK, 26_000, 0.20, 0.20, 0.30, 8000, 2000, 35e3, 300, false),
        /** 高速小柴油机，二十年代装上拖拉机。 */
        TRACTOR(Cycle.DIESEL, 22_000, 0.28, 0.12, 0.25, 8000, 2000, 35e3, 600, false),
        /** 矿山、窄轨上的小机车。 */
        LOCOMOTIVE(Cycle.DIESEL, 30_000, 0.28, 0.12, 0.25, 8000, 2000, 45e3, 700, false);

        public final Cycle cycle;
        public final double watts, efficiency, idle, jacket, tankMb, waterMb, heatCapacity, crankJoules;
        /** 单缸机四个冲程只有一个出力，轴上没有飞轮转不匀。 */
        public final boolean needsFlywheel;

        Model(Cycle cycle, double watts, double efficiency, double idle, double jacket, double tankMb, double waterMb, double heatCapacity,
                double crankJoules, boolean needsFlywheel) {
            this.cycle = cycle;
            this.watts = watts;
            this.efficiency = efficiency;
            this.idle = idle;
            this.jacket = jacket;
            this.tankMb = tankMb;
            this.waterMb = waterMb;
            this.heatCapacity = heatCapacity;
            this.crankJoules = crankJoules;
            this.needsFlywheel = needsFlywheel;
        }

        public String key() {
            return name().toLowerCase(java.util.Locale.ROOT);
        }

        /** 这么大负荷时每秒烧掉的热，W。耗油对负荷近似一条直线（Willans 线），截距是空转。 */
        public double heatWatts(double load) {
            return watts / efficiency * (idle + (1 - idle) * clamp(load));
        }

        /** 起动电动机转一次用的电，J：汽油机 200 A × 10 V × 5 s，越难盘的用得越多。 */
        public double starterJoules() {
            return 10_000 * crankJoules / 300;
        }
    }

    // ---- 油和气

    /** 化油器蒸得出来的上限，K：汽油的终馏点在 205 ℃ 上下。 */
    public static final double VOLATILE_K = 478;
    /** 沸点过了它、常温又不冻的油当润滑油，K：机油从 340 ℃ 往上才馏出。 */
    public static final double LUBRICANT_K = 613;
    /** 混进这么多不对的油还不碍事；再多就敲缸，过了 REFUSED 干脆点不着。按热值算。 */
    public static final double TOLERATED = 0.1;
    public static final double REFUSED = 0.4;

    /** 是燃料油，不是润滑油。 */
    public static boolean isFuel(Substance oil) {
        return Oils.joules(Mixture.of(Heat.AMBIENT_K, oil, 1)) > 0 && !isLubricant(oil);
    }

    public static boolean isLubricant(Substance oil) {
        return Oils.isOil(oil) && oil.boilK() >= LUBRICANT_K && oil.phaseAt(Heat.AMBIENT_K) == Substance.Phase.LIQUID;
    }

    /** 油里不合这种机器的那一部分占多少（按热值）：点火花的嫌重，压燃的嫌轻。 */
    public static double unsuited(Cycle cycle, Mixture oil) {
        double total = Oils.joules(oil);
        if (cycle == Cycle.GAS || total <= 0) return 0;
        double light = Oils.joules(oil.filter(substance -> substance.boilK() <= VOLATILE_K));
        return cycle == Cycle.SPARK ? 1 - light / total : light / total;
    }

    /** 能点着的下限和满功率的基准，J/mol 混合气。煤气配好空气约 3.2 MJ/m³，高炉煤气 2 出头。 */
    public static final double LEANEST_CHARGE = 30_000;
    public static final double FULL_CHARGE = 70_000;

    /** 一摩尔煤气配上刚好的空气以后，每摩尔混合气有多少热。气缸就那么大，气越瘦力气越小。 */
    public static double chargeJoules(Mixture gas) {
        double moles = gas.totalMoles();
        if (moles <= 0) return 0;
        double oxygen = 0.5 * gas.amountOf(TRTRSubstances.CARBON_MONOXIDE) + 0.5 * gas.amountOf(TRTRSubstances.HYDROGEN)
                + 2 * gas.amountOf(IronworksChemistry.METHANE);
        return Combustion.joules(gas) / (moles + oxygen / 0.21);
    }

    // ---- 废气

    /** 烧成一氧化碳而不是二氧化碳的碳。化油器的混合气偏浓，尾气里 CO 有百分之四五；柴油机空气总是富余。 */
    public static double monoxideShare(Cycle cycle) {
        return switch (cycle) {
            case GAS -> 0.03;
            case SPARK -> 0.25;
            case DIESEL -> 0.01;
        };
    }

    /** 这份油气烧过以后的废气（水汽不计）。 */
    public static Mixture exhaust(Cycle cycle, Mixture burnt) {
        double monoxide = monoxideShare(cycle);
        if (cycle == Cycle.GAS) return Combustion.burnGas(burnt, 1 - monoxide);
        double carbon = 0, sulfur = 0;
        for (var entry : burnt.asMap().entrySet()) {
            var atoms = entry.getKey().formula().atoms();
            carbon += entry.getValue() * atoms.getOrDefault(Element.C, 0);
            sulfur += entry.getValue() * atoms.getOrDefault(Element.S, 0);
        }
        Mixture gas = Mixture.empty(Heat.AMBIENT_K).plus(TRTRSubstances.CARBON_DIOXIDE, carbon * (1 - monoxide))
                .plus(TRTRSubstances.CARBON_MONOXIDE, carbon * monoxide);
        return sulfur > 0 ? gas.plus(TRTRSubstances.SULFUR_DIOXIDE, sulfur) : gas;
    }

    // ---- 水、机油、电瓶

    public static final double BOIL_K = 373;
    /** 机油结焦、活塞胀死的机身温度，K。 */
    public static final double SEIZE_K = 450;
    private static final double WATER_J_PER_MB_K = Solutions.SPECIFIC_HEAT;
    private static final double STEAM_J_PER_MB = Solutions.VAPORISATION_J_PER_MB;
    /** 散热器按满负荷时水温 90 ℃ 配，留三成余量。 */
    private static final double RADIATOR_MARGIN = 1.3;
    private static final double RADIATOR_DROP_K = 70;
    /** 光靠机身散掉的只有水套热的这么一点。 */
    private static final double BARE_SHARE = 0.03;
    /** 水少于这么多，水泵打空，散热器不管用。 */
    private static final double RADIATOR_MIN_WATER = 0.3;

    public static final double SUMP_MB = 1000;
    /** 早期机器的机油烧一路漏一路：每千瓦时约 5 g。 */
    private static final double OIL_MB_PER_JOULE = 5 / 0.9 / 3.6e6;
    /**
     * 活塞环在缸里来回蹭：平均每秒三米，燃气把环往缸壁上顶，合 0.3 MPa。环径向磨去三分之一毫米就漏气、拉缸，
     * 大修换环正是这个数。磨多快由 {@link Wear} 算：有油的跑两百天，缺油的一两分钟。
     */
    private static final double RING_SPEED = 3, RING_PASCALS = 0.3e6, RING_LIMIT = 0.3e-3;
    /** 敲到底（{@link #REFUSED}）的爆震把油膜打穿这么多。 */
    private static final double KNOCK_BREAKS_FILM = 0.8;

    /** 起动用的小铅酸电池：一锭铅做成正负极板，5 mol 极板放两个电子，用得上三成，2.05 V。 */
    public static final double BATTERY_JOULES = 5 * 2 * 96485 * 0.3 * ElectricSources.LEAD_ACID_VOLTS;
    /** 发动机带的小发电机。 */
    private static final double DYNAMO_WATTS = 300;

    private static double clamp(double value) {
        return Math.max(0, Math.min(1, value));
    }

    /** 存档用的一份快照。charge 小于 0 是没装电瓶。 */
    public record State(Mixture fuel, double water, double kelvin, double oil, double wear, double charge, boolean running,
            boolean radiator, boolean starter, String stopped) {}

    /** 环磨掉这么多，烟里就看得出蓝来。 */
    private static final double BLUE = 0.35;

    /** 一台机器此刻的状态。固定的、车上的共用。 */
    public static final class Motor {
        public final Model model;
        private Mixture fuel = Mixture.empty(Heat.AMBIENT_K);
        private double water, kelvin = Heat.AMBIENT_K, oil, wear, charge = -1, spin;
        private boolean running, radiator, starter;
        private String stopped = "cold";
        /** 气缸不圆多少微米：装机的时候就定了，不随状态存。车上的当作圆的。 */
        private double bore;

        public Motor(Model model) {
            this.model = model;
        }

        public State state() {
            return new State(fuel, water, kelvin, oil, wear, charge, running, radiator, starter, stopped);
        }

        public void restore(State state) {
            fuel = state.fuel();
            water = state.water();
            kelvin = Math.max(200, state.kelvin());
            oil = state.oil();
            wear = state.wear();
            charge = state.charge();
            running = state.running();
            radiator = state.radiator();
            starter = state.starter();
            stopped = state.stopped();
        }

        public Mixture fuel() { return fuel; }
        public double water() { return water; }
        public double kelvin() { return kelvin; }
        public double oil() { return oil; }
        public double wear() { return wear; }
        public boolean running() { return running; }
        public boolean radiator() { return radiator; }
        public boolean starter() { return starter; }
        public boolean hasBattery() { return charge >= 0; }
        public double charge() { return Math.max(0, charge); }
        /** 停着的原因（语言键后缀）。 */
        public String stopped() { return stopped; }

        /** 油箱（气囊）里有几成。 */
        public double fuelFraction() {
            return clamp((model.cycle == Cycle.GAS ? fuel.totalMoles() : Oils.volumeMb(fuel)) / model.tankMb);
        }

        public double freeFuelMb() {
            return model.cycle == Cycle.GAS ? 0 : Math.max(0, model.tankMb - Oils.volumeMb(fuel));
        }

        public double freeWaterMb() { return Math.max(0, model.waterMb - water); }
        public double freeOilMb() { return Math.max(0, SUMP_MB - oil); }

        /** 加油：全收下，量由调用者先按 {@link #freeFuelMb} 切好。 */
        public void addFuel(Mixture more) {
            fuel = fuel.plusAll(more);
        }

        /** 气囊吸气，返回吸不下的。 */
        public Mixture takeGas(Mixture gas) {
            double total = gas.totalMoles();
            double room = model.tankMb - fuel.totalMoles();
            if (model.cycle != Cycle.GAS || total <= 0 || room <= 1e-9) return gas;
            double part = Math.min(1, room / total);
            fuel = fuel.plusAll(gas.scaled(part));
            return gas.scaled(1 - part);
        }

        /** 清掉气囊里点不着的死气，返回放出来的；换油时倒空油箱也用它。 */
        public Mixture drainFuel() {
            Mixture out = fuel;
            fuel = Mixture.empty(Heat.AMBIENT_K);
            return out;
        }

        public void addWater(double mb) { water = Math.min(model.waterMb, water + mb); }
        public void addOil(double mb) { oil = Math.min(SUMP_MB, oil + mb); }
        public void setRadiator(boolean fitted) { radiator = fitted; }
        public void setStarter(boolean fitted) { starter = fitted; }
        /** 装上电瓶（剩多少电）；负数是拆下来。 */
        public void setCharge(double joules) { charge = joules < 0 ? -1 : Math.min(BATTERY_JOULES, joules); }

        public void setBore(double form) { bore = form; }
        /** 压缩完还剩几成的气：看缸圆不圆、环还剩多少。 */
        public double compression() { return EngineRules.compression(bore, wear); }
        /** 机油窜上去烧着，烟是蓝的。 */
        public boolean smokesBlue() { return running && oil > 0 && wear > BLUE; }

        /** 换活塞环、重浇轴瓦。 */
        public void repair() {
            wear = 0;
            if (stopped.equals("seized")) stopped = "cold";
        }

        private double joules() {
            return model.cycle == Cycle.GAS ? Combustion.joules(fuel) : Oils.joules(fuel);
        }

        /** 现在转不起来的原因；转得起来返回 null。 */
        public String trouble() {
            if (wear >= 1) return "seized";
            if (compression() < model.cycle.compression) return "no_compression";
            if (model.cycle == Cycle.GAS) {
                if (fuel.totalMoles() < 0.05 * model.tankMb) return "no_gas";
                if (chargeJoules(fuel) < LEANEST_CHARGE) return "lean_gas";
                return null;
            }
            if (joules() < model.heatWatts(0)) return "no_fuel";
            if (unsuited(model.cycle, fuel) > REFUSED) return model.cycle == Cycle.SPARK ? "heavy_fuel" : "light_fuel";
            return null;
        }

        /** 油不大对，正在敲缸。 */
        public boolean knocking() {
            return running && unsuited(model.cycle, fuel) > TOLERATED;
        }

        /** 此刻的力气占额定的比例：气瘦、油不对都打折扣。 */
        public double strength() {
            if (!running) return 0;
            return compression() * (model.cycle == Cycle.GAS ? clamp(chargeJoules(fuel) / FULL_CHARGE) : 1 - unsuited(model.cycle, fuel));
        }

        /** 盘一把车。转得够快就试着点火，返回着了没有；没着看 {@link #stopped}。 */
        public boolean crank(double joules) {
            if (running) return true;
            spin += joules;
            return spin >= model.crankJoules && fire();
        }

        /** 电动机盘车。没装齐或电不够返回 false。 */
        public boolean electricStart() {
            if (running) return true;
            if (!canStartItself()) return false;
            charge -= model.starterJoules();
            return fire();
        }

        public boolean canStartItself() {
            return starter && charge >= model.starterJoules();
        }

        private boolean fire() {
            spin = 0;
            String trouble = trouble();
            running = trouble == null;
            stopped = running ? "running" : trouble;
            return running;
        }

        public void stop(String why) {
            running = false;
            spin = 0;
            stopped = why;
        }

        /** 一秒磨掉活塞环的几成。dryness 是油膜断了几成；断了的地方蹭出来的热水套带不走。 */
        private double ringWear(double dryness) {
            double rubs = Wear.friction(true, dryness), local = kelvin + dryness * Wear.warming(rubs, RING_PASCALS, RING_SPEED);
            return Wear.rubbed(Wear.coefficient(true, dryness), Wear.pascals(CastIron.HARDNESS), RING_PASCALS, RING_SPEED, local) / RING_LIMIT;
        }

        /** 过一秒。load 是轴上的负荷占额定的几成；返回这一秒的废气。 */
        public Mixture step(double load, double ambientK) {
            spin *= 0.75;
            Mixture gas = Mixture.empty(Heat.AMBIENT_K);
            double heat = 0;
            if (running) {
                String trouble = trouble();
                if (trouble != null) {
                    stop(trouble);
                } else {
                    double share = Math.min(1, model.heatWatts(load) / joules());
                    heat = joules() * share;
                    gas = exhaust(model.cycle, fuel.scaled(share));
                    fuel = fuel.scaled(1 - share);
                    oil = Math.max(0, oil - OIL_MB_PER_JOULE * model.watts * Math.max(model.idle, clamp(load)) * (1 + BURNS_OIL * wear * wear));
                    double wrong = unsuited(model.cycle, fuel);
                    wear += ringWear(oil <= 0 ? 1 : KNOCK_BREAKS_FILM * clamp((wrong - TOLERATED) / (REFUSED - TOLERATED)));
                    if (charge >= 0) charge = Math.min(BATTERY_JOULES, charge + DYNAMO_WATTS);
                }
            }
            cool(heat * model.jacket, ambientK);
            if (running && kelvin >= SEIZE_K) wear = 1;
            if (running && wear >= 1) {
                wear = 1;
                stop("seized");
            }
            return gas;
        }

        /** 缸套里的热被旁边的水箱接走了这么多。 */
        public void cooledBy(double joules) {
            kelvin -= joules / (model.heatCapacity + WATER_J_PER_MB_K * water);
        }

        private void cool(double heat, double ambientK) {
            double full = model.heatWatts(1) * model.jacket;
            boolean circulating = radiator && water >= RADIATOR_MIN_WATER * model.waterMb;
            double conductance = full / RADIATOR_DROP_K * (circulating ? RADIATOR_MARGIN : BARE_SHARE);
            kelvin += (heat - conductance * (kelvin - ambientK)) / (model.heatCapacity + WATER_J_PER_MB_K * water);
            if (kelvin > BOIL_K && water > 0) {
                double boiled = Math.min(water, (kelvin - BOIL_K) * (model.heatCapacity + WATER_J_PER_MB_K * water) / STEAM_J_PER_MB);
                kelvin -= boiled * STEAM_J_PER_MB / (model.heatCapacity + WATER_J_PER_MB_K * water);
                water -= boiled;
            }
        }
    }

    // ---- 车

    /** 传动系吃掉一成半。 */
    public static final double TRANSMISSION = 0.85;
    private static final double GRAVITY = 9.81;
    /** 抓得住的牵引力占全车重量的比例：载货汽车的后轮压着一半多，附着系数六成；拖拉机的后轮压着四分之三，铁轮上还有抓地齿。 */
    public static final double LORRY_GRIP = 0.55 * 0.6;
    public static final double TRACTOR_GRIP = 0.75 * 0.75;
    /** 踩刹车、松油门滑行，m/s²。 */
    public static final double BRAKE = 5;
    public static final double COAST = 0.6;

    public static final double LORRY_TONNES = 2.5;
    /** 这辆车照着多重的货造的（同年代的三吨卡车）。超了也能装，胎磨得快、爬得慢。 */
    public static final double LORRY_RATED_TONNES = 3;
    public static final double TRACTOR_TONNES = 2.8;
    /** 犁：三格宽、耕深 15 cm。 */
    public static final double PLOUGH_NEWTONS = 3 * 0.15 * SoilRules.PLOUGHING_PASCALS;
    /** 收割机由动力输出轴带着，牵引力只要拖得动它自己。 */
    public static final double REAPER_NEWTONS = 3000;

    /** 滚动阻力占重量的比例（Wong, Theory of Ground Vehicles：混凝土 0.013，碎石 0.02，土路 0.05，田野 0.1 起）。 */
    public static double rolling(RoadRules.Surface surface) {
        return switch (surface) {
            case NONE -> 0.10;
            case EARTH -> 0.05;
            case GRAVEL -> 0.02;
            case PAVED -> 0.013;
        };
    }

    /** 路面颠得只敢开这么快，m/s。 */
    public static double roadLimit(RoadRules.Surface surface) {
        return switch (surface) {
            case NONE -> 4;
            case EARTH -> 7;
            case GRAVEL -> 10;
            case PAVED -> 16;
        };
    }

    /**
     * 车的加速度，m/s²，沿前进方向。
     *
     * @param pedal 1 踩油门往前，-1 往后，0 松开
     * @param speed 现在的速度，m/s
     * @param watts 发动机此刻给得出的轴功率
     * @param drag  除重量以外的拖拽，N（犁）
     * @param grip  {@link #LORRY_GRIP}、{@link #TRACTOR_GRIP}
     */
    public static double acceleration(double pedal, double speed, double watts, double tonnes, double rolling, double drag, double grip) {
        double mass = tonnes * 1000;
        double resisting = mass * GRAVITY * rolling + drag;
        double way = Math.signum(Math.abs(speed) > 0.02 ? speed : pedal);
        if (pedal * speed < -0.02) return -way * BRAKE;
        double pull = pedal == 0 || watts <= 0 ? 0 : Math.min(mass * GRAVITY * grip, watts * TRANSMISSION / Math.max(0.8, Math.abs(speed)));
        if (pull == 0) return Math.abs(speed) > 0.02 ? -way * Math.max(COAST, resisting / mass) : 0;
        return Math.abs(speed) <= 0.02 && pull <= resisting ? 0 : way * (pull - resisting) / mass;
    }

    /** 匀速拖着这么多阻力走，要发动机出多少力，W。 */
    public static double cruisingWatts(double speed, double tonnes, double rolling, double drag) {
        return (tonnes * 1000 * GRAVITY * rolling + drag) * Math.abs(speed) / TRANSMISSION;
    }

    private EngineRules() {}
}
