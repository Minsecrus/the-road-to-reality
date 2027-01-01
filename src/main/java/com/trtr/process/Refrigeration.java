package com.trtr.process;

import com.trtr.chem.Heat;

/**
 * 压缩式制冷（docs/051）。纯规则：功率、温度进，冷量、温度、冰出，一步一秒。
 *
 * <p>制冷量不是定值，而是"投进去的功 × 性能系数"，性能系数由蒸发温度和冷凝温度两头定：
 * 卡诺循环的制冷系数 COP = T冷 /(T热 − T冷)，实际机组只能做到它的一部分。抬升的温差越大，同样的功出的冷越少——
 * 这就是为什么冷库比冷藏柜费电，制冰比冷藏费电，而夏天空冷的机器比水冷的差。
 *
 * <p>真实依据见 docs/051；这里只放常数和公式。
 */
public final class Refrigeration {
    /** 一冷吨 = 3.517 kW：24 小时冻结一短吨 0 ℃ 的水所需的制冷量，制冷业沿用至今的单位。 */
    public static final double TON_OF_REFRIGERATION_W = 3517;

    /**
     * 制冷剂。效率是"实际 COP ÷ 卡诺 COP"，单级活塞机的实测区间是 0.4～0.6。
     * 临界温度以上气体压不成液体，循环断掉：二氧化碳的临界温度只有 304.1 K，这是它被氨挤掉的真正原因。
     */
    public enum Refrigerant {
        /** 氨，林德 1876。效率最高，工业冷冻厂的标准冷媒；漏出来又毒又呛。 */
        AMMONIA("ammonia", 0.55, 405.4),
        /** 二氧化硫，特利耶／皮克泰 1874。压力低、机器小，家用机器一直用到 1930 年代；漏出来最呛人。 */
        SULFUR_DIOXIDE("sulfur_dioxide", 0.45, 430.6),
        /** 二氧化碳，温德豪森 1886。不毒不燃，船上冷藏专用；压力高，冷凝端一过 31 ℃ 就不凝了。 */
        CARBON_DIOXIDE("carbon_dioxide", 0.40, 304.1);

        private final String substanceId;
        private final double carnotFraction;
        private final double criticalK;

        Refrigerant(String substanceId, double carnotFraction, double criticalK) {
            this.substanceId = substanceId;
            this.carnotFraction = carnotFraction;
            this.criticalK = criticalK;
        }

        public String substanceId() {
            return substanceId;
        }

        public double carnotFraction() {
            return carnotFraction;
        }

        public double criticalK() {
            return criticalK;
        }

        public String key() {
            return name().toLowerCase(java.util.Locale.ROOT);
        }

        /** 按物质 id 找冷媒；不是冷媒返回 null。 */
        public static Refrigerant byId(String id) {
            for (Refrigerant each : values()) {
                if (each.substanceId.equals(id)) return each;
            }
            return null;
        }
    }

    /** 膨胀阀的三挡，值是蒸发温度 K。冷库实践里的三个工况：冷藏 −5 ℃、制冰盐水 −10 ℃、冷冻 −28 ℃。 */
    public enum Setting {
        CHILL(268), BRINE(263), FREEZE(245);

        private final double evaporatingK;

        Setting(double evaporatingK) {
            this.evaporatingK = evaporatingK;
        }

        public double evaporatingK() {
            return evaporatingK;
        }

        public String key() {
            return name().toLowerCase(java.util.Locale.ROOT);
        }
    }

    /** 20 ℃ 的天气里的冷凝温度：贴着水 30 ℃，靠空气 45 ℃，关在不通风的屋里热排不掉，60 ℃。 */
    public static final double WATER_COOLED_K = 303;
    public static final double AIR_COOLED_K = 318;
    public static final double SEALED_K = 333;

    /** 压缩机的额定轴功率 W（为玩而定：与模组里别的压缩机、空分机同级，15 kW 的三分之二）。 */
    public static final double COMPRESSOR_WATTS = 10_000;
    /** 机组里的冷媒装量 mol：少于它循环跑不满，按比例出力。 */
    public static final double CHARGE_MOL = 40;
    /** 纯度：进来的气体里冷媒少于这个比例就不收（回路里混了不凝气就压不下去）。 */
    public static final double CHARGE_PURITY = 0.9;

    /** 当地的冷凝温度：冷凝器要比带走热的水或空气热出一截才排得掉热，这一截不随天气变。 */
    public static double condensingK(double mildK, double coolantK) {
        return mildK + coolantK - Heat.AMBIENT_K;
    }

    /** 卡诺制冷系数。热端不比冷端高就没有抬升可言，取一个大数封顶。 */
    public static double carnotCop(double coldK, double hotK) {
        double lift = hotK - coldK;
        return lift <= 1 ? coldK : coldK / lift;
    }

    /** 实际制冷系数：卡诺的一部分。冷凝温度到了临界温度以上，循环断掉，为 0。 */
    public static double cop(Refrigerant refrigerant, double coldK, double hotK) {
        if (refrigerant == null || hotK >= refrigerant.criticalK()) {
            return 0;
        }
        return refrigerant.carnotFraction() * carnotCop(coldK, hotK);
    }

    /** 这一秒这台机组能搬走的热，J：轴上得到的功 × 制冷系数 × 冷媒装满的比例。 */
    public static double dutyJoules(Refrigerant refrigerant, double shaftWatts, double coldK, double hotK, double chargeMol) {
        double filled = Math.max(0, Math.min(1, chargeMol / CHARGE_MOL));
        return Math.max(0, shaftWatts) * cop(refrigerant, coldK, hotK) * filled;
    }

    /** 要搬走这么多热，轴上得花多少功。制冷系数为 0 时花多少都没用，返回 0。 */
    public static double workWatts(Refrigerant refrigerant, double dutyWatts, double coldK, double hotK) {
        double cop = cop(refrigerant, coldK, hotK);
        return cop <= 0 ? 0 : Math.max(0, dutyWatts) / cop;
    }

    // ---- 冷库的热平衡

    /** 没有保温的砖墙、木墙的传热系数 W/(m²·K)：砌体实测 2～3。 */
    public static final double U_PLAIN = 2.0;
    /** 保温墙：当年的做法（软木板、矿渣棉、夹层填木炭）折合 0.2～0.35，取 0.25。 */
    public static final double U_INSULATED = 0.25;
    /** 一格的墙面就是 1 m²。 */
    public static final double FACE_AREA = 1.0;
    /** 库内一格的热容 J/K（为玩而定：空气加上货物、墙体的蓄热。一格空气只有 1.2 kJ/K，光算空气库温会瞬间到位，看不出降温）。 */
    public static final double ROOM_HEAT_CAPACITY = 8_000;
    /** 蒸发器比库温低这么多才传得进热：盘管与空气的温差，冷库设计常取 5～10 K。 */
    public static final double APPROACH_K = 6;

    /** 盘管贴着液体时的温差：夹套比空气传得好，3 K。 */
    public static final double JACKET_APPROACH_K = 3;
    /** 各种用冷设备的设计冷量 W。制冰机按一桶冰七分多钟冻透定（真实制冰池一桶要几小时，这里按游戏的节奏压短），冷藏柜按 1920 年代家用机组（1/4 马力，约 0.6 kW 冷量），夹套按 2000 L 容器的盘管。 */
    public static final double ICE_PLANT_WATTS = 12_000;
    public static final double CABINET_WATTS = 600;
    public static final double JACKET_WATTS = 1_500;
    /** 已经冷到位的设备只要这一成的冷量压着（为玩而定：稳态的漏热本来就小，不逐台算）。 */
    public static final double HOLDING_SHARE = 0.1;
    /** 冷库还没降到位时，每格除了抵消漏热以外多要的那一份（为玩而定：机器跟得上时，降 19 K 要一百秒上下）。 */
    public static final double PULLDOWN_WATTS_PER_CELL = 1_500;

    /** 从围护结构漏进来的热，W；库里比外面热时是负的，热往外漏。保温的和没保温的分别算。 */
    public static double leakWatts(double insulatedFaces, double plainFaces, double insideK, double outsideK) {
        return (insulatedFaces * U_INSULATED + plainFaces * U_PLAIN) * FACE_AREA * (outsideK - insideK);
    }

    /**
     * 库温走一秒。dutyJoules 是机器这一秒搬走的热，leakWatts 是漏进来的，cells 是库的容积（格），
     * floorK 是机器降得到的最低温度（盘管温度加上传热温差）。机器降到地板就停；停了机，库温只跟着漏热走。
     */
    public static double roomStep(double insideK, double dutyJoules, double leakWatts, int cells, double floorK) {
        return chilledStep(insideK, dutyJoules, leakWatts, Math.max(1, cells) * ROOM_HEAT_CAPACITY, floorK);
    }

    /** 同上，热容直接给（冷藏柜）。 */
    public static double chilledStep(double insideK, double dutyJoules, double leakWatts, double heatCapacity, double floorK) {
        double drifted = insideK + leakWatts / heatCapacity;
        return dutyJoules <= 0 ? drifted : Math.max(drifted - dutyJoules / heatCapacity, Math.min(drifted, floorK));
    }

    // ---- 制冰

    /** 冰的熔化潜热 kJ/kg。 */
    public static final double FUSION_KJ_PER_KG = 333.55;
    /** 水的比热 kJ/(kg·K)。 */
    public static final double WATER_HEAT_KJ = WaterScale.HEAT_J_PER_MB_K;
    /** 一块冰 = 一只 12.5 kg 的冰桶（25 磅，小厂的标准桶；大厂用 25～150 kg 的）。 */
    public static final double ICE_CAN_KG = 12.5;
    /** 制冰机一桶装多少水 mB（1 mB = 1 mL，水按 1 g/mL）。 */
    public static final double ICE_CAN_MB = ICE_CAN_KG * 1000;
    /** 盐水槽里放得下两只桶：一只在冻，一只在灌。 */
    public static final double ICE_TANK_MB = 2 * ICE_CAN_MB;

    /** 把一桶 fromK 的水冻成 273 K 的冰要搬走多少热，J。 */
    public static double iceCanJoules(double fromK) {
        double sensible = Math.max(0, fromK - 273) * WATER_HEAT_KJ;
        return ICE_CAN_KG * (FUSION_KJ_PER_KG + sensible) * 1000;
    }

    // ---- 保质期

    /** 冰窖：冰水共存，略低于 0 ℃。保质期在这里正好是常温的十倍。 */
    public static final double ICE_CELLAR_K = 272;

    /** 这个温度下保质期是常温的几倍，{@link Freshness#rate} 的倒数；比常温热就不到 1。 */
    public static double spoilageFactor(double temperatureK) {
        return 1 / Freshness.rate(temperatureK);
    }

    /**
     * 停了机的冷库、冷藏柜搁了 seconds 秒以后几度：漏进来的热把它往外面的温度拉，越近越慢。
     * 和一秒一秒走 {@link #chilledStep} 算出来的一样。
     */
    public static double warmedK(double insideK, double outsideK, double insulatedFaces, double plainFaces, double heatCapacity, double seconds) {
        double wattsPerK = leakWatts(insulatedFaces, plainFaces, 0, 1);
        return outsideK + (insideK - outsideK) * Math.exp(-wattsPerK * seconds / heatCapacity);
    }

    private Refrigeration() {}
}
