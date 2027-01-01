package com.trtr.process;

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
 * 蒸汽机每秒从锅炉取 功率 ÷ 效率 的热；燃料按 014 的热值折算。大气式 400 kW，一块木炭 3.9 MJ 只够 10 秒。
 * 锅炉：炉火的出力慢慢跟着用汽量走（每秒靠近 5%），汽包不满时另外补火；汽包存 10 秒的汽，
 * 压力 = 额定压力 × 存汽 ÷ 满存。
 * 负载突降时炉火还在烧：有安全阀就从 1.1 倍额定处放掉，没有就一路涨到 1.5 倍爆炸。
 */
public final class SteamRules {
    public enum BoilerTier {
        COPPER(0.5, 400_000), WROUGHT_IRON(5, 400_000), STEEL(15, 850_000);

        private final double ratedGaugeAtm;
        private final double maxFireWatts;

        BoilerTier(double ratedGaugeAtm, double maxFireWatts) {
            this.ratedGaugeAtm = ratedGaugeAtm;
            this.maxFireWatts = maxFireWatts;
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

    public enum Engine {
        ATMOSPHERIC(4_000, 0.01, 0, BoilerTier.COPPER, 12_000, false, 0.0),
        WATT(10_000, 0.04, 0.5, BoilerTier.COPPER, 1_500, true, 0.9),
        HIGH_PRESSURE(30_000, 0.08, 5, BoilerTier.WROUGHT_IRON, 100, true, 0.0),
        COMPOUND(60_000, 0.12, 10, BoilerTier.STEEL, 100, true, 0.9),
        TURBINE(150_000, 0.18, 15, BoilerTier.STEEL, 0, false, 0.9);

        private final double watts;
        private final double efficiency;
        private final double gaugeAtm;
        private final BoilerTier boiler;
        private final double packing;
        private final boolean needsFlywheel;
        private final double condensateReturn;

        Engine(double watts, double efficiency, double gaugeAtm, BoilerTier boiler, double packing, boolean needsFlywheel,
                double condensateReturn) {
            this.watts = watts;
            this.efficiency = efficiency;
            this.gaugeAtm = gaugeAtm;
            this.boiler = boiler;
            this.packing = packing;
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
         * 气缸不圆 form 微米，还剩几成的汽在做功，其余从活塞边上漏掉。活塞的填料一代比一代硬：纽科门机在皮圈上盖一层水，
         * 缸差一厘米也封得住，只是汽压不能高过大气；瓦特机的缸要保持滚烫，不能放水，用麻丝浸牛油，跟得上一毫米半；
         * 高压的汽把麻丝烤焦，换成开口的铁环（Ramsbottom，1854），只跟得上零点一毫米。汽轮机没有活塞。
         */
        public double kept(double form) {
            return this == TURBINE ? 1 : Fits.kept(form, packing, Fits.steamFlux(gaugeAtm), steamWatts() / STEAM_J_PER_KG);
        }

        public boolean needsFlywheel() {
            return needsFlywheel;
        }

        /** 冷凝水回锅炉的比例。 */
        public double condensateReturn() {
            return condensateReturn;
        }

        /** 每秒从锅炉取的热，W。 */
        public double steamWatts() {
            return watts / efficiency;
        }

        /** 汽轮机只带发电机。 */
        public boolean generatorOnly() {
            return this == TURBINE;
        }

        public String key() {
            return name().toLowerCase(java.util.Locale.ROOT);
        }
    }

    /** 一公斤汽从给水烧起来带多少热，J。 */
    private static final double STEAM_J_PER_KG = 2.7e6;
    /** 汽轮机的动叶和汽封离机壳只有这么远，微米：轴瓦旷过了它，叶片就擦到壳上。 */
    public static final double TURBINE_RUBS = 400;

    public static final double WATER_CAPACITY_MB = 4000;
    /** 每兆焦蒸汽耗水 2 mB（游戏比例）；冷凝式机器把九成送回来。 */
    public static final double WATER_MB_PER_MJ = 2;
    /** 汽包存多少秒的汽。 */
    public static final double DRUM_SECONDS = 10;
    public static final double DAMPER_RATE = 0.05;
    public static final double SAFETY_VALVE_FACTOR = 1.1;
    public static final double BURST_FACTOR = 1.5;
    /** 蒸汽机要汽包里至少存有这么多（满存的比例）才转。 */
    public static final double MIN_STEAM_FRACTION = 0.2;
    /** 烧干多少秒后爆炸。 */
    public static final int DRY_SECONDS = 30;
    /** 硬水结垢：每小时效率降 2%，到 50% 局部过热爆炸。 */
    public static final double SCALE_PER_SECOND = 0.02 / 3600;
    public static final double SCALE_LIMIT = 0.5;
    /** 给水里每桶至少这么多纯碱才算软化，mol。 */
    public static final double SODA_MOL_PER_BUCKET = 0.05;

    public enum Failure { NONE, OVERPRESSURE, DRY, SCALE }

    /** 一块燃料够一台机器跑多少秒。 */
    public static double fuelSeconds(Engine engine, double fuelJoules) {
        return fuelJoules / engine.steamWatts();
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
        private double steamJoules;
        private double fuelJoules;
        private double fireWatts;
        private double followWatts;
        private double lastDraw;
        private double scale;
        private boolean hardWater = true;
        private boolean safetyValve;
        private boolean lit;
        private int drySeconds;
        private double vented;
        private boolean heated;

        public Boiler(BoilerTier tier) {
            this.tier = tier;
        }

        public BoilerTier tier() { return tier; }
        public double waterMb() { return waterMb; }
        public double steamJoules() { return steamJoules; }
        public double fuelJoules() { return fuelJoules; }
        public double fireWatts() { return fireWatts; }
        public double scale() { return scale; }
        public boolean hardWater() { return hardWater; }
        public boolean safetyValve() { return safetyValve; }
        public boolean lit() { return lit; }
        public int drySeconds() { return drySeconds; }
        /** 上一步从安全阀放掉的汽，J。 */
        public double vented() { return vented; }

        /** 汽包满存，J：最大出力的 10 秒。 */
        public double drumJoules() {
            return tier.maxFireWatts() * DRUM_SECONDS;
        }

        /** 表压，atm。 */
        public double gaugeAtm() {
            return tier.ratedGaugeAtm() * steamJoules / drumJoules();
        }

        public double waterFraction() {
            return waterMb / WATER_CAPACITY_MB;
        }

        /** 加水；soft 表示这批水软化过。混进硬水整锅都算硬水。返回收下的量。 */
        public double addWater(double mb, boolean soft) {
            double taken = Math.max(0, Math.min(mb, WATER_CAPACITY_MB - waterMb));
            if (taken > 0) {
                hardWater = waterMb > 1e-6 ? hardWater || !soft : !soft;
                waterMb += taken;
            }
            return taken;
        }

        /** 往锅里加纯碱：钙镁沉淀，水变软。 */
        public void soften() {
            hardWater = false;
        }

        /** 稀盐酸洗炉。 */
        public void descale() {
            scale = 0;
        }

        public void addFuel(double joules) {
            fuelJoules += joules;
        }

        public void setSafetyValve(boolean present) {
            safetyValve = present;
        }

        public boolean ignite() {
            if (lit || fuelJoules <= 0) return false;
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
            double room = drumJoules() - steamJoules;
            if (joules <= 0 || room <= 0 || waterMb <= 1e-6) return 0;
            double made = Math.min(Math.min(joules * (1 - scale), room), waterMb * 1e6 / WATER_MB_PER_MJ);
            waterMb = Math.max(0, waterMb - made / 1e6 * WATER_MB_PER_MJ);
            steamJoules += made;
            heated = true;
            if (hardWater) scale = Math.min(SCALE_LIMIT, scale + SCALE_PER_SECOND);
            return made / (1 - scale);
        }

        /** 锅里水的温度，K：有了半鼓汽就到额定表压下的沸点。 */
        public double waterK() {
            double boiling = tier == BoilerTier.STEEL ? 474 : tier == BoilerTier.WROUGHT_IRON ? 432 : 385;
            return 293 + (boiling - 293) * Math.min(1, 2 * steamJoules / drumJoules());
        }

        /** 烧一秒。返回这一步是否出事。 */
        public Failure step() {
            vented = 0;
            if (lit && fuelJoules <= 0) {
                extinguish();
            }
            if (!lit) {
                fireWatts = 0;
                followWatts = 0;
                lastDraw = 0;
                if (!heated) steamJoules *= 0.98; // 熄火后汽慢慢凉下去
                heated = false;
                drySeconds = 0;
                return Failure.NONE;
            }
            // The fire follows what the engine took, slowly (thermal inertia); a quick trim keeps the drum topped up.
            double wanted = Math.min(tier.maxFireWatts(), lastDraw / Math.max(0.5, 1 - scale));
            followWatts += (wanted - followWatts) * DAMPER_RATE;
            double trim = Math.max(0, Math.min(tier.maxFireWatts() - followWatts, (drumJoules() - steamJoules) / DRUM_SECONDS));
            fireWatts = followWatts + trim;
            double burnt = Math.min(fuelJoules, fireWatts);
            fuelJoules -= burnt;
            lastDraw = 0;
            if (waterMb <= 1e-6) {
                if (++drySeconds >= DRY_SECONDS) return Failure.DRY;
                return Failure.NONE;
            }
            drySeconds = 0;
            double made = burnt * (1 - scale);
            double water = made / 1e6 * WATER_MB_PER_MJ;
            if (water > waterMb) {
                made *= waterMb / water;
                water = waterMb;
            }
            waterMb -= water;
            steamJoules += made;
            if (hardWater && made > 0) {
                scale += SCALE_PER_SECOND;
                if (scale >= SCALE_LIMIT) return Failure.SCALE;
            }
            double valveAt = drumJoules() * SAFETY_VALVE_FACTOR;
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

        /** 蒸汽机取一秒的汽（load 是 0～1 的负荷）；冷凝水按比例回锅。返回取到的比例。 */
        public double draw(Engine engine, double load) {
            double wanted = engine.steamWatts() * Math.max(0, Math.min(1, load));
            if (wanted <= 0 || !canDrive(engine)) return 0;
            double taken = Math.min(wanted, steamJoules);
            steamJoules -= taken;
            lastDraw += taken;
            waterMb = Math.min(WATER_CAPACITY_MB, waterMb + taken / 1e6 * WATER_MB_PER_MJ * engine.condensateReturn());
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
            waterMb -= taken;
            return taken;
        }

        /** 爆炸威力（原版爆炸半径）：随压力和水量。 */
        public float explosionPower() {
            return (float) Math.min(8, 2 + gaugeAtm() / 3 + waterMb / WATER_CAPACITY_MB * 2);
        }

        public void restore(double waterMb, double steamJoules, double fuelJoules, double fireWatts, double scale,
                boolean hardWater, boolean safetyValve, boolean lit, int drySeconds) {
            this.waterMb = waterMb;
            this.steamJoules = steamJoules;
            this.fuelJoules = fuelJoules;
            this.fireWatts = fireWatts;
            this.followWatts = fireWatts;
            this.scale = scale;
            this.hardWater = hardWater;
            this.safetyValve = safetyValve;
            this.lit = lit;
            this.drySeconds = drySeconds;
        }
    }

    private SteamRules() {}
}
