package com.trtr.vacuum;

/**
 * 抽真空：泵、管路、玻壁里的水、金属里的气、消气剂。不依赖 Minecraft。压力用 Pa，气量用 Pa·L。
 *
 * <p>抽到底的不是泵，是壁上不停放出来的气。所以要一边抽一边烤：玻璃上的水不烤不走，封了口才慢慢出来，管子就软了。
 */
public final class VacuumRules {
    public static final double AIR_PA = 101_325;
    /** 1 mol 气体在室温下的 p·V，Pa·L。 */
    public static final double PA_L_PER_MOL = 8.314 * 293 * 1000;

    // —— 泵。极限压力是各种泵的实际水平；抽速照小台泵。
    /** 旋片油泵（Gaede 1907）：油蒸气和油里溶的空气把它挡在 1 Pa。 */
    public static final double ROTARY_PA = 1, ROTARY_L_PER_S = 1;
    /** 汞柱泵（Sprengel 1865）：抽得干净，慢。 */
    public static final double SPRENGEL_PA = 0.1, SPRENGEL_L_PER_S = 0.05;
    /** 扩散泵（Gaede 1915，Langmuir 1916）：前面的压力低于这么多，汞蒸气才顶得住。 */
    public static final double DIFFUSION_FORE_PA = 20, DIFFUSION_L_PER_S = 15;
    public static final double DIFFUSION_WATTS = 300;
    /** 冷阱：没有、冰、液态空气，K。 */
    public static final double WARM_K = 293, ICE_K = 273, LIQUID_AIR_K = 85;

    /** 汞的饱和蒸气压，Pa：20 ℃ 时 0.17，汽化热 61.4 kJ/mol。扩散泵抽不过自己的汞蒸气，除非冷阱把它冻住。 */
    public static double mercuryPa(double kelvin) {
        return 0.17 * Math.exp(-61_400 / 8.314 * (1 / kelvin - 1 / 293.0));
    }

    /** 扩散泵本身能到的，Pa。 */
    private static final double DIFFUSION_PA = 1e-4;

    public static double diffusionPa(double trapK) {
        return DIFFUSION_PA + mercuryPa(trapK);
    }

    /** 排气细管的流导，L/s：内径 6 mm、长 10 cm，12.1·d³/L。再大的泵也只能从这根管里抽。 */
    public static final double TUBE_L_PER_S = 12.1 * 0.216 / 10;
    /** 压力高的时候气体成股流，细管不碍事。 */
    private static final double VISCOUS_PA = 100;

    /** 每只管子有自己的排气细管，泵是公用的。 */
    public static double speed(double pumpLitresPerSecond, double pa, int bulbs) {
        double tube = bulbs * (pa > VISCOUS_PA ? 100 * TUBE_L_PER_S : TUBE_L_PER_S);
        return pumpLitresPerSecond <= 0 ? 0 : 1 / (1 / pumpLitresPerSecond + 1 / tube);
    }

    /** 玻壳容积、连着的管路，L。 */
    public static final double BULB_L = 0.12, MANIFOLD_L = 0.4;
    /** 玻壳内壁吸着的水：200 cm²，约 50 个分子层，1.7e-5 mol。 */
    public static final double WALL_WATER = 1.7e-5 * PA_L_PER_MOL;
    /** 碳酸钡涂层 5 mg，分解时放的二氧化碳。 */
    public static final double COATING_GAS = 0.005 / 197.3 * PA_L_PER_MOL;
    /** 电极里的气：收信管的镍片约半克；大管的钼、钨重得多。每克的含气量是 Dushman 书里的数量级。 */
    public static final double SMALL_METAL_GAS = 5, LARGE_METAL_GAS = 20;

    public static final double OVEN_K = 650;
    public static final double OVEN_WATTS = 1500, GLOW_WATTS = 200;
    /** 电极通电烧红的温度。 */
    public static final double GLOW_K = 1200;
    /** 烤到温度后水放出来的快慢，1/s。真实要一刻钟到一小时，这里按玩法缩成几分钟。 */
    private static final double BAKE_RATE = 1 / 20.0, METAL_RATE = 1 / 9.0, COATING_RATE = 1 / 8.0;
    /** 水从玻璃上脱开的活化能 ÷ R，K（约 80 kJ/mol）。 */
    private static final double WATER_ACTIVATION = 80_000 / 8.314;
    /** 灯丝在这个压力以上点亮就烧断，Pa。涂层分解冒的二氧化碳到不了这么高。 */
    public static final double BURN_OUT_PA = 100;
    /** 封接裂了，气一直漏进来：压力停在这附近下不去，Pa·L/s。 */
    private static final double LEAK = 60;

    /** 消气剂：蒸散在玻壁上的一层活泼金属，把剩下的气化合掉。氩不理它。 */
    public enum Getter {
        NONE(0),
        /** 镁 2 mg：只在蒸散的那一下起作用，2% 的原子碰得上气。 */
        MAGNESIUM(0.002 / 24.3 * 0.02 * PA_L_PER_MOL),
        /** 钡 10 mg：膜一直活着，用得上两成。 */
        BARIUM(0.010 / 137.3 * 0.2 * PA_L_PER_MOL);

        /** 吃得下的气，Pa·L。 */
        public final double capacity;

        Getter(double capacity) {
            this.capacity = capacity;
        }

        public String key() {
            return name().toLowerCase(java.util.Locale.ROOT);
        }
    }

    private static final double ARGON_IN_AIR = 0.0093;

    /** 架在排气台上的一批管子里外的气。可变；一步一秒。 */
    public static final class Load {
        public double pa = AIR_PA;
        /** 还没放出来的：壁上的水、电极里的气、阴极涂层里的二氧化碳，Pa·L。 */
        public double water, metal, coating;
        public double ovenK = 293, glowK = 293;
        public boolean leaking;
        /** 空气里点了灯丝。 */
        public boolean burnt;

        public static Load of(int bulbs, double metalGas, boolean coated, boolean leaking) {
            Load load = new Load();
            load.water = WALL_WATER * bulbs;
            load.metal = metalGas * bulbs;
            load.coating = coated ? COATING_GAS * bulbs : 0;
            load.leaking = leaking;
            return load;
        }

        /** oven、glow：通了几成电，0 就是没开。 */
        public void step(double pumpLitresPerSecond, double pumpPa, double oven, double glow, int bulbs) {
            ovenK += (293 + (OVEN_K - 293) * Math.sqrt(oven) - ovenK) / 12;
            double glowTarget = Math.max(ovenK, glow <= 0 ? 0 : GLOW_K * Math.pow(glow, 0.25));
            glowK += (glowTarget - glowK) / 4;
            if (glow > 0 && pa > BURN_OUT_PA) burnt = true;
            double fromWall = water * (1 - Math.exp(-BAKE_RATE * Math.exp(-WATER_ACTIVATION * (1 / ovenK - 1 / OVEN_K))));
            double hot = Math.max(0, Math.min(1, (glowK - 800) / (GLOW_K - 800)));
            double fromMetal = metal * (1 - Math.exp(-METAL_RATE * hot)), fromCoating = coating * (1 - Math.exp(-COATING_RATE * hot));
            water -= fromWall;
            metal -= fromMetal;
            coating -= fromCoating;
            double gas = fromWall + fromMetal + fromCoating + (leaking ? LEAK : 0);
            double volume = MANIFOLD_L + BULB_L * bulbs;
            double speed = speed(pumpLitresPerSecond, pa, bulbs);
            if (speed <= 0) {
                pa = Math.min(AIR_PA, pa + gas / volume);
                return;
            }
            double settled = pumpPa + gas / speed;
            pa = settled + (pa - settled) * Math.exp(-speed / volume);
        }

        /** 封口以后一只管子里最后剩的压力，Pa：没放完的迟早都要放出来，消气剂吃到饱为止。 */
        public double sealedPa(Getter getter, int bulbs) {
            double free = Math.max(0, pa) * BULB_L;
            double argon = free * ARGON_IN_AIR;
            double active = free - argon + (water + metal + coating) / bulbs;
            return (argon + Math.max(0, active - getter.capacity)) / BULB_L;
        }
    }

    /** 一个电子路过一厘米、一帕的残气，撞出多少个离子（空气，百来伏的电子；von Engel）。 */
    private static final double IONS_PER_CM_PA = 0.075;
    /** 离子多到这个比例：看得见蓝光，阴极很快被打坏。 */
    public static final double GLOW_RATIO = 0.01;
    /** 低于它才算“硬”管。 */
    public static final double HARD_RATIO = 0.001;
    /** 高压管要的真空，Pa：Coolidge（1913）的管子抽到百分之几微米汞柱。 */
    public static final double HIGH_VOLTAGE_PA = 4e-3;

    /** 好管、将就用的软管、废管。 */
    public enum Grade { HARD, SOFT, DEAD }

    public static Grade grade(double pa, ValveRules.Anode anode, int gap) {
        if (anode.highVoltage) return pa <= HIGH_VOLTAGE_PA ? Grade.HARD : pa <= 10 * HIGH_VOLTAGE_PA ? Grade.SOFT : Grade.DEAD;
        double ions = IONS_PER_CM_PA * pa * ValveRules.anodeRadiusMm(anode, gap) / 10;
        return ions <= HARD_RATIO ? Grade.HARD : ions < GLOW_RATIO ? Grade.SOFT : Grade.DEAD;
    }

    /** 软管的阴极还剩几成发射：钨不怕，敷钍和氧化物被毒掉大半。 */
    public static double emissionLeft(Grade grade, ValveRules.Cathode cathode) {
        return grade == Grade.HARD ? 1 : grade == Grade.DEAD ? 0 : cathode.delicate ? 0.2 : 0.8;
    }

    /** 真空计的红石读数：大气 0，每降一个数量级多两档，1e-3 Pa 以下 15。 */
    public static int signal(double pa) {
        return (int) Math.max(0, Math.min(15, Math.round(2 * (4.5 - Math.log10(Math.max(1e-9, pa))))));
    }

    private VacuumRules() {}
}
