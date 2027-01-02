package com.trtr.process;

import com.trtr.chem.Heat;
import com.trtr.chem.Mixture;

/**
 * 蒸汽（docs/014 蒸汽、018 动力源）。纯数值。
 *
 * <pre>
 * 设备              压力（表压）  效率   功率     锅炉
 * 大气式（纽科门）  常压          1%     4 kW     铜锅炉
 * 分离冷凝（瓦特）  0.5 atm       4%     10 kW    铜锅炉
 * 高压              5 atm         8%     30 kW    熟铁或钢板铆接锅炉
 * 复胀              10 atm        12%    60 kW    钢锅炉、水管式
 * 汽轮机            15 atm        18%    150 kW   钢锅炉；只带发电机
 * </pre>
 *
 * 效率是烧掉的燃料里变成轴功的份额，锅炉的那一份损失算在里面：大气式要烧 400 kW，一块木炭 3.9 MJ 只够 10 秒。
 * 炉火的热有一部分进了锅里的水，其余随烟气从烟囱走（{@link BoilerTier#heatShare}）。水先烧开，再按汽化热变成汽，
 * 和蒸锅、甑用的是同一个数（{@link Solutions#VAPORISATION_J_PER_MB}）：大气式一分钟要喝六七升水，不接给水泵伺候不过来；
 * 带冷凝器的机器把九成送回来。
 * 锅炉：炉火的出力慢慢跟着用汽量走（每秒靠近 5%），汽包不满时另外补火；汽包存 10 秒的汽，
 * 压力 = 额定压力 × 存汽 ÷ 满存。
 * 负载突降时炉火还在烧：有安全阀就从 1.1 倍额定处放掉，没有就一路涨到 1.5 倍爆炸。
 */
public final class SteamRules {
    public enum BoilerTier {
        /** 草垛式锅炉一只大锅坐在火上，六成；兰开夏式有火管，七成；水管式八成（十九世纪各式锅炉的实测效率）。 */
        COPPER(0.5, 400_000, 0.6), WROUGHT_IRON(5, 400_000, 0.7), STEEL(15, 850_000, 0.8);

        private final double ratedGaugeAtm;
        private final double maxFireWatts;
        private final double heatShare;

        BoilerTier(double ratedGaugeAtm, double maxFireWatts, double heatShare) {
            this.ratedGaugeAtm = ratedGaugeAtm;
            this.maxFireWatts = maxFireWatts;
            this.heatShare = heatShare;
        }

        /** 炉火的热进了水里的那一份；其余跟着烟气走。 */
        public double heatShare() {
            return heatShare;
        }

        /** 额定表压，atm。 */
        public double ratedGaugeAtm() {
            return ratedGaugeAtm;
        }

        /** 炉排最大出力，W。 */
        public double maxFireWatts() {
            return maxFireWatts;
        }

        public String key() {
            return name().toLowerCase(java.util.Locale.ROOT);
        }
    }

    /** 水的汽化热除以气体常数，K：饱和温度随压力走的那条线。 */
    private static final double BOILS = 40_700 / 8.314;

    public enum Engine {
        ATMOSPHERIC(4_000, 0.01, 0, BoilerTier.COPPER, Packing.LEATHER, Torsion.SINGLE_ACTING, false, 0.0),
        WATT(10_000, 0.04, 0.5, BoilerTier.COPPER, Packing.HEMP, Torsion.DOUBLE_ACTING, true, 0.9),
        HIGH_PRESSURE(30_000, 0.08, 5, BoilerTier.WROUGHT_IRON, Packing.RINGS, Torsion.DOUBLE_ACTING, true, 0.0),
        COMPOUND(60_000, 0.12, 10, BoilerTier.STEEL, Packing.RINGS, Torsion.TWO_CRANKS, true, 0.9),
        TURBINE(150_000, 0.18, 15, BoilerTier.STEEL, null, Torsion.STEADY, false, 0.9);

        private final double watts;
        private final double efficiency;
        private final double gaugeAtm;
        private final BoilerTier boiler;
        private final Packing packing;
        private final double[] pulses;
        private final boolean needsFlywheel;
        private final double condensateReturn;

        Engine(double watts, double efficiency, double gaugeAtm, BoilerTier boiler, Packing packing, double[] pulses, boolean needsFlywheel,
                double condensateReturn) {
            this.watts = watts;
            this.efficiency = efficiency;
            this.gaugeAtm = gaugeAtm;
            this.boiler = boiler;
            this.packing = packing;
            this.pulses = pulses;
            this.needsFlywheel = needsFlywheel;
            this.condensateReturn = condensateReturn;
        }

        public double watts() {
            return watts;
        }

        public double efficiency() {
            return efficiency;
        }

        /** 工作压力（表压），atm。 */
        public double gaugeAtm() {
            return gaugeAtm;
        }

        /** 至少要哪一档锅炉。 */
        public BoilerTier boiler() {
            return boiler;
        }

        /**
         * 活塞的填料一代比一代硬：纽科门机在皮圈上盖一层水，缸差一厘米也封得住，只是汽压不能高过大气；瓦特机的缸要保持滚烫，不能放水，
         * 用麻丝浸牛油；高压的汽把麻丝烤焦，换成开口的铁环。汽轮机没有活塞，返回 null。
         */
        public Packing.Duty piston() {
            if (packing == null) return null;
            // Newcomen's cylinder is chilled by the jet at every stroke, and there is water on the leather.
            double kelvin = this == ATMOSPHERIC ? 340 : 1 / (1 / 373.15 - Math.log(gaugeAtm + 1) / BOILS);
            return new Packing.Duty(Fits.steamFlux(gaugeAtm), steamWatts() / (1000 * Solutions.VAPORISATION_J_PER_MB), kelvin, this == ATMOSPHERIC ? 12_000 : 0, packing);
        }

        /** 气缸不圆 form 微米、填料还新，还剩几成的汽在做功，其余从活塞边上漏掉。 */
        public double kept(double form) {
            return packing == null ? 1 : piston().kept(form, packing, 0);
        }

        /** 一转推几下：单作用一下，双作用两下，两只曲柄错开九十度的四下，汽轮机匀着转。 */
        public double[] pulses() {
            return pulses;
        }

        public boolean needsFlywheel() {
            return needsFlywheel;
        }

        /** 冷凝水回锅炉的比例。 */
        public double condensateReturn() {
            return condensateReturn;
        }

        /** 每秒从锅炉取的汽，按热算，W。 */
        public double steamWatts() {
            return watts / efficiency * boiler.heatShare();
        }

        /** 做完功的汽凉到几度：有冷凝器的凉到六十度，高压机直接排进空气，一百度。 */
        public double exhaustK() {
            return this == HIGH_PRESSURE ? Solutions.BOILING_K : CONDENSATE_K;
        }

        /** 进来的汽只有 atm（绝对压力）时，同样开着汽门，进得来额定的几成。 */
        public double admits(double atm) {
            return Math.max(0, Math.min(1, atm / (1 + gaugeAtm)));
        }

        /** 同样一份汽，进来时 atm、出去时 exhaustK，做得出额定功的几成。汽压低了、排汽热了，机器都没劲；冷凝器比额定的六十度还凉，真空更高，就不止一成。 */
        public double worth(double atm, double exhaustK) {
            return (Steam.work(Steam.saturationK(Math.min(atm, 1 + gaugeAtm)), exhaustK) / Steam.work(Steam.saturationK(1 + gaugeAtm), exhaustK()));
        }

        /** 汽轮机只带发电机。 */
        public boolean generatorOnly() {
            return this == TURBINE;
        }

        public String key() {
            return name().toLowerCase(java.util.Locale.ROOT);
        }
    }

    /** 汽轮机的动叶和汽封离机壳只有这么远，微米：轴瓦旷过了它，叶片就擦到壳上。 */
    public static final double TURBINE_RUBS = 400;

    /** 锅里装得下二十桶水：大气式机器满负荷三分多钟，够人来回提水，也看得出不接水管是不行的（为玩而定）。 */
    public static final double WATER_CAPACITY_MB = 20_000;
    /** 冷凝器里凝回来的水约六十度。 */
    public static final double CONDENSATE_K = 333;
    /** 真空再高，抽气泵抽不过漏进来的空气：约二十九度，二十五分之一个大气压。 */
    public static final double COLDEST_CONDENSER_K = 302;
    /** 烧锅炉送的空气比理论量多四成；碳里有百分之三没烧透，成一氧化碳。 */
    private static final double EXCESS_AIR = 1.4, MONOXIDE = 0.03;
    /** 汽包存多少秒的汽。 */
    public static final double DRUM_SECONDS = 10;
    public static final double DAMPER_RATE = 0.05;
    public static final double SAFETY_VALVE_FACTOR = 1.1;
    public static final double BURST_FACTOR = 1.5;
    /** 蒸汽机要汽包里至少存有这么多（满存的比例）才转。 */
    public static final double MIN_STEAM_FRACTION = 0.2;
    /** 烧干多少秒后爆炸。 */
    public static final int DRY_SECONDS = 30;
    /**
     * 硬水结垢：拿一般的河水（{@link WaterQuality#usualHardness}）满火烧，每小时效率降 2%，到 50% 局部过热爆炸。
     * 水里的钙有多少结多少，所以水越硬、汽用得越多，结得越快；冷凝水回锅的几乎不结。
     */
    public static final double SCALE_PER_SECOND = 0.02 / 3600;
    /** 水开了以后，锅里的钙每秒析出来这么多份。 */
    private static final double SCALES_OUT = 1 / 60.0;
    /** 每升不到这么多摩尔就算软水：0.1 毫摩尔，老式锅炉给水的要求。 */
    private static final double SOFT = 1e-4;
    public static final double SCALE_LIMIT = 0.5;

    public enum Failure { NONE, OVERPRESSURE, DRY, SCALE }

    /** 一块燃料够一台机器跑多少秒。 */
    public static double fuelSeconds(Engine engine, double fuelJoules) {
        return fuelJoules * engine.efficiency() / engine.watts();
    }

    public static boolean boilerServes(BoilerTier tier, Engine engine) {
        return tier.ordinal() >= engine.boiler().ordinal();
    }

    /**
     * 锅炉的状态。step 走一秒：先烧火产汽，再交给蒸汽机取用（{@link #draw}）。
     */
    public static final class Boiler {
        private final BoilerTier tier;
        private double waterMb;
        private double waterK = Heat.AMBIENT_K;
        private double steamJoules;
        /** 炉排上还没烧的燃料，按成分记；烧出什么烟由它定。 */
        private Mixture grate = Mixture.empty(Heat.AMBIENT_K);
        /** 送进炉膛的煤气、油气还没用完的热；它们的烟气由送气的那条管线算。 */
        private double gasJoules;
        private Mixture flueGas = Mixture.empty(Heat.AMBIENT_K);
        private double fireWatts;
        private double followWatts;
        private double lastDraw;
        private double scale;
        /** 锅里的水溶着多少要结垢的钙，mol。 */
        private double calcium, feedHardness;
        private boolean safetyValve;
        /** 压着安全阀的弹簧撑得住几成；压的是重锤就是 1。 */
        private double valveHolds = 1;
        private boolean lit;
        private int drySeconds;
        private double vented;
        private boolean heated;
        /** 上一整秒里机器取走的汽，和送回来的冷凝水。 */
        private double drawnJoules, returnedMb, returning;

        public Boiler(BoilerTier tier) {
            this.tier = tier;
        }

        /** 原样抄一份：试算（{@link BoilerTrial}）从此刻接着往下推，不动真的那座。 */
        public Boiler copy() {
            Boiler out = new Boiler(tier);
            out.restore(waterMb, steamJoules, gasJoules, fireWatts, scale, false, safetyValve, lit, drySeconds);
            out.valveHolds = valveHolds;
            out.recall(calcium);
            out.feedHardness = feedHardness;
            out.recall(grate, waterK);
            out.followWatts = followWatts;
            out.lastDraw = lastDraw;
            out.heated = heated;
            out.drawnJoules = drawnJoules;
            out.returnedMb = returnedMb;
            out.blown = blown;
            return out;
        }

        /** 上一秒机器从这里取走多少汽，J。 */
        public double drawnJoules() { return drawnJoules; }

        /** 再取一遍上一秒那么多的汽，冷凝水照样回锅：试算里机器还照现在这样转着。 */
        void drawAgain(double joules, double condensateMb) {
            double taken = Math.min(joules, steamJoules);
            steamJoules -= taken;
            lastDraw += taken;
            if (joules > 0) takeIn(condensateMb * taken / joules, 0, CONDENSATE_K);
        }

        /** 上一秒送回来多少冷凝水，mB。 */
        public double returnedMb() { return returnedMb; }

        /** 界面里读回来的那一份：机器上一秒取了多少汽、还了多少水，存档里没有这两项。 */
        public void recallDraw(double joules, double condensateMb) {
            drawnJoules = joules;
            returnedMb = condensateMb;
        }

        public BoilerTier tier() { return tier; }
        public double waterMb() { return waterMb; }
        public double steamJoules() { return steamJoules; }
        public double fuelJoules() { return Combustion.joules(grate) + gasJoules; }
        public Mixture grate() { return grate; }
        /** 上一步从烟囱走的烟气，温度是带着没进水里的那份热的温度。 */
        public Mixture flueGas() { return flueGas; }
        public double fireWatts() { return fireWatts; }
        public double scale() { return scale; }
        public boolean hardWater() { return calcium > SOFT * waterMb / 1000; }
        public double calcium() { return calcium; }
        public boolean safetyValve() { return safetyValve; }
        public boolean lit() { return lit; }
        public int drySeconds() { return drySeconds; }
        /** 机力通风这一秒送进炉排下面的空气，mol；烧一秒就用掉。blown 是上一秒用掉的。 */
        private double draught, blown;

        /** 有没有风机在吹。 */
        public boolean blown() {
            return lit && blown > 0;
        }

        /** 上一秒吹进来多少，mol：试算里风机照这样接着吹。 */
        public double blownMol() {
            return lit ? blown : 0;
        }

        /** 界面上那一份：上一秒的风量照服务端说的记。 */
        public void recallDraught(double mol) {
            blown = mol;
        }

        /** 风机往炉排下面送风。烟囱自己抽得进来的那些不算在内。 */
        public void blow(double mol) {
            draught += Math.max(0, mol);
        }

        /**
         * 炉火这一秒最大烧得到多少，W。{@link BoilerTier#maxFireWatts} 是靠烟囱抽风时的；风机多送一份空气，就多烧一份煤：
         * 一摩尔氧烧得出约 394 kJ（C + O₂），过剩空气照样要留。
         */
        public double maxFireWatts() {
            return tier.maxFireWatts() + draught * Combustion.OXYGEN_IN_AIR / EXCESS_AIR * JOULES_PER_OXYGEN;
        }

        /** 烧得比额定猛，火焰掠过炉管太快，来不及把热交给水：机车试验里炉排上多烧一倍煤，一斤煤蒸出的水少一成半上下（戈斯，普渡大学）。 */
        private double heatShare() {
            return tier.heatShare() * Math.pow(Math.min(1, tier.maxFireWatts() / Math.max(1, fireWatts)), 0.25);
        }

        private static final double JOULES_PER_OXYGEN = 394_000;

        /** 上一步从安全阀放掉的汽，J。 */
        public double vented() { return vented; }

        /** 汽包满存，J：最大出力的 10 秒。 */
        public double drumJoules() {
            return tier.maxFireWatts() * tier.heatShare() * DRUM_SECONDS;
        }

        /** 表压，atm。 */
        public double gaugeAtm() {
            return tier.ratedGaugeAtm() * steamJoules / drumJoules();
        }

        public double waterFraction() {
            return waterMb / WATER_CAPACITY_MB;
        }

        /** 加常温的水。 */
        public double addWater(double mb, boolean soft) {
            return addWater(mb, soft, Heat.AMBIENT_K);
        }

        /** 加 kelvin 度的水；soft 表示这批水软化过，不然按一般的河水算。返回收下的量。预热过的水省煤。 */
        public double addWater(double mb, boolean soft, double kelvin) {
            return addWater(mb, soft ? 0 : WaterQuality.usualHardness(), kelvin);
        }

        /** 加一批给水，hardness 是它的硬度，mol/L。 */
        public double addWater(double mb, double hardness, double kelvin) {
            if (mb > 0) feedHardness = hardness;
            return takeIn(mb, hardness, kelvin);
        }

        /** 最近加的给水有多硬，mol/L：试算里接着这样加。 */
        public double feedHardness() { return feedHardness; }

        private double takeIn(double mb, double hardness, double kelvin) {
            double taken = Math.max(0, Math.min(mb, WATER_CAPACITY_MB - waterMb));
            if (taken > 0) {
                waterK = (waterMb * waterK + taken * kelvin) / (waterMb + taken);
                calcium += hardness * taken / 1000;
                waterMb += taken;
            }
            return taken;
        }

        /** 往锅里加纯碱：钙镁沉成泥，不结在管子上，水变软。 */
        public void soften() {
            calcium = 0;
        }

        /** 水在开：溶着的钙结到锅壁上。 */
        private void scaleUp() {
            double out = calcium * SCALES_OUT, litres = tier.maxFireWatts() * tier.heatShare() / Solutions.VAPORISATION_J_PER_MB / 1000;
            calcium -= out;
            scale = Math.min(SCALE_LIMIT, scale + SCALE_PER_SECOND * out / (WaterQuality.usualHardness() * litres));
        }

        /** 稀盐酸洗炉。 */
        public void descale() {
            scale = 0;
        }

        /** 往炉排上加一件燃料。 */
        public void addFuel(FurnaceFuel fuel) {
            grate = grate.plusAll(fuel.made());
        }

        /** 送进炉膛的煤气、油气，按热算；它们的烟气不归锅炉排。 */
        public void addFuel(double joules) {
            gasJoules += joules;
        }

        public void setSafetyValve(boolean present) {
            safetyValve = present;
        }

        /** 弹簧压的安全阀：弹簧塌了几成，就提早几成放汽（{@link SteelUse#spring}）。 */
        public void springValve(double holds) {
            valveHolds = Math.clamp(holds, 0, 1);
        }

        public boolean ignite() {
            if (lit || fuelJoules() <= 0) return false;
            lit = true;
            return true;
        }

        public void extinguish() {
            lit = false;
            fireWatts = 0;
            followWatts = 0;
        }

        /** 从外面送进来的热（反应堆的冷却气），不经炉火直接成汽。锅里没水、汽满了就不收。返回收下的，J。 */
        public double heat(double joules) {
            double room = Math.max(0, drumJoules() - steamJoules) + toBoil();
            if (joules <= 0 || room <= 0 || waterMb <= 1e-6) return 0;
            double made = Math.min(Math.min(joules * (1 - scale), room), toBoil() + waterMb * Solutions.VAPORISATION_J_PER_MB);
            absorb(made);
            heated = true;
            if (made > 0) scaleUp();
            return made / (1 - scale);
        }

        /** 锅里水的温度，K：烧开以后跟着汽压走，有了半鼓汽就到额定表压下的沸点。 */
        public double waterK() {
            double boiling = tier == BoilerTier.STEEL ? 474 : tier == BoilerTier.WROUGHT_IRON ? 432 : 385;
            return waterK + (boiling - Solutions.BOILING_K) * Math.min(1, 2 * steamJoules / drumJoules());
        }

        /** 把锅里的水烧开还要多少热，J。 */
        private double toBoil() {
            return Math.max(0, Solutions.BOILING_K - waterK) * waterMb * Solutions.SPECIFIC_HEAT;
        }

        /** 水吃进这么多热：先烧开，余下的按汽化热变成汽。返回吃下的。 */
        private double absorb(double joules) {
            if (waterMb <= 1e-6) return 0;
            double warming = Math.min(joules, toBoil());
            waterK += warming / (waterMb * Solutions.SPECIFIC_HEAT);
            double boiled = Math.min(waterMb, (joules - warming) / Solutions.VAPORISATION_J_PER_MB);
            waterMb -= boiled;
            steamJoules += boiled * Solutions.VAPORISATION_J_PER_MB;
            return warming + boiled * Solutions.VAPORISATION_J_PER_MB;
        }

        /** 烧掉 joules 的燃料，煤气先烧；烟气记下来，带着没进水里的 wasted。 */
        private void burn(double joules, double wasted, double ambientK) {
            double gas = Math.min(gasJoules, joules), held = Combustion.joules(grate);
            gasJoules -= gas;
            double share = held <= 0 ? 0 : Math.min(1, (joules - gas) / held);
            Mixture burnt = grate.scaled(share);
            grate = share >= 1 ? Mixture.empty(Heat.AMBIENT_K) : grate.scaled(1 - share);
            Mixture smoke = Combustion.flueGas(burnt, Combustion.oxygenMol(burnt) / Combustion.OXYGEN_IN_AIR * EXCESS_AIR, MONOXIDE);
            double capacity = Combustion.gasJoulesPerK(smoke);
            flueGas = capacity <= 0 ? smoke : smoke.atTemperature(ambientK + wasted * (joules - gas) / joules / capacity);
        }

        /** 在温带的天气里烧一秒。 */
        public Failure step() {
            return step(Heat.AMBIENT_K);
        }

        /** 烧一秒。返回这一步是否出事。 */
        public Failure step(double ambientK) {
            vented = 0;
            drawnJoules = lastDraw;
            returnedMb = returning;
            returning = 0;
            flueGas = Mixture.empty(ambientK);
            if (lit && fuelJoules() <= 0) {
                extinguish();
            }
            if (!lit) {
                fireWatts = 0;
                followWatts = 0;
                draught = blown = 0;
                lastDraw = 0;
                if (!heated) { // 熄火后汽慢慢凉下去，水跟着凉
                    double condensed = steamJoules * 0.02;
                    steamJoules -= condensed;
                    waterMb = Math.min(WATER_CAPACITY_MB, waterMb + condensed / Solutions.VAPORISATION_J_PER_MB);
                    waterK += (ambientK - waterK) * 0.001;
                }
                heated = false;
                drySeconds = 0;
                return Failure.NONE;
            }
            // The fire follows what the engine took, slowly (thermal inertia); a quick trim keeps the drum topped up.
            double wanted = Math.min(maxFireWatts(), lastDraw / (tier.heatShare() * Math.max(0.5, 1 - scale)));
            followWatts += (wanted - followWatts) * DAMPER_RATE;
            double trim = Math.max(0, Math.min(maxFireWatts() - followWatts, (drumJoules() - steamJoules + toBoil()) / tier.heatShare() / DRUM_SECONDS * maxFireWatts() / tier.maxFireWatts()));
            followWatts = Math.min(followWatts, maxFireWatts()); // the fan has stopped: what it was feeding goes out
            fireWatts = followWatts + trim;
            double burnt = Math.min(fuelJoules(), fireWatts);
            double taken = absorb(burnt * heatShare() * (1 - scale));
            blown = draught;
            draught = 0;
            if (burnt > 0) burn(burnt, burnt - taken, ambientK);
            lastDraw = 0;
            if (waterMb <= 1e-6) {
                if (++drySeconds >= DRY_SECONDS) return Failure.DRY;
                return Failure.NONE;
            }
            drySeconds = 0;
            if (calcium > 0 && taken > 0) {
                scaleUp();
                if (scale >= SCALE_LIMIT) return Failure.SCALE;
            }
            double valveAt = drumJoules() * SAFETY_VALVE_FACTOR * valveHolds;
            if (safetyValve && steamJoules > valveAt) {
                vented = steamJoules - valveAt;
                steamJoules = valveAt;
            }
            if (steamJoules > drumJoules() * BURST_FACTOR) {
                return Failure.OVERPRESSURE;
            }
            return Failure.NONE;
        }

        /** 这台机器现在能不能从这口锅炉取汽：档次够、锅里有水、汽包里有汽。烧干的锅炉带不动机器。 */
        public boolean canDrive(Engine engine) {
            return boilerServes(tier, engine) && waterMb > 1e-6 && steamJoules >= drumJoules() * MIN_STEAM_FRACTION
                    && steamJoules >= engine.steamWatts();
        }

        /** 汽包里还能送出去的汽，J：留着一点，机器才不会一下子熄。 */
        public double spareSteam() {
            return waterMb <= 1e-6 ? 0 : Math.max(0, steamJoules - drumJoules() * MIN_STEAM_FRACTION);
        }

        /** 从主汽阀送进汽管 joules 的汽。它凝成的水不归锅炉管：想要回来，得有人装疏水器、接回水管。 */
        public void send(double joules) {
            double taken = Math.max(0, Math.min(joules, steamJoules));
            steamJoules -= taken;
            lastDraw += taken;
        }

        /** 蒸汽机取一秒的汽（load 是 0～1 的负荷）；冷凝水按比例回锅。返回取到的比例。 */
        public double draw(Engine engine, double load) {
            return draw(engine, load, 0);
        }

        /** 同上，其中 elsewhere 焦耳的汽做完功进了乏汽管，冷凝器没有它的水可回。 */
        public double draw(Engine engine, double load, double elsewhere) {
            double wanted = engine.steamWatts() * Math.max(0, Math.min(1, load));
            if (wanted <= 0 || !canDrive(engine)) return 0;
            double taken = Math.min(wanted, steamJoules);
            steamJoules -= taken;
            lastDraw += taken;
            returning += takeIn(Math.max(0, taken - elsewhere) / Solutions.VAPORISATION_J_PER_MB * engine.condensateReturn(), 0, CONDENSATE_K);
            return taken / wanted;
        }

        /** 不经蒸汽机直接用掉一些汽（给水泵）。返回用掉的量，J。 */
        public double bleed(double joules) {
            double taken = Math.max(0, Math.min(joules, steamJoules));
            steamJoules -= taken;
            return taken;
        }

        /** 直接从锅里取走热水（弗拉施井的过热水）。返回取到的量，mB。 */
        public double takeWater(double mb) {
            double taken = Math.max(0, Math.min(mb, waterMb));
            if (taken > 0) calcium *= 1 - taken / waterMb;
            waterMb -= taken;
            return taken;
        }

        /** 爆炸威力（原版爆炸半径）：随压力和水量。 */
        public float explosionPower() {
            return (float) Math.min(8, 2 + gaugeAtm() / 3 + waterMb / WATER_CAPACITY_MB * 2);
        }

        /** 存档里记着的钙；在 {@link #restore} 之后调用，旧存档只记着硬不硬。 */
        public void recall(double calcium) {
            this.calcium = calcium;
        }

        /** 存档里记着成分的燃料和水温；在 {@link #restore} 之后调用，那里的 fuelJoules 只留煤气那一份。 */
        public void recall(Mixture grate, double waterK) {
            this.grate = grate;
            this.waterK = waterK;
        }

        /** 锅里水的本底温度，存档用。 */
        public double storedWaterK() { return waterK; }
        public double gasJoules() { return gasJoules; }

        public void restore(double waterMb, double steamJoules, double fuelJoules, double fireWatts, double scale,
                boolean hardWater, boolean safetyValve, boolean lit, int drySeconds) {
            this.waterMb = waterMb;
            this.steamJoules = steamJoules;
            this.gasJoules = fuelJoules;
            this.fireWatts = fireWatts;
            this.followWatts = fireWatts;
            this.scale = scale;
            this.calcium = hardWater ? WaterQuality.usualHardness() * waterMb / 1000 : 0;
            this.safetyValve = safetyValve;
            this.lit = lit;
            this.drySeconds = drySeconds;
        }
    }

    private SteamRules() {}
}
