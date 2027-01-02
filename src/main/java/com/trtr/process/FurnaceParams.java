package com.trtr.process;

import com.trtr.chem.Heat;
import com.trtr.chem.ReactionRegistry;
import com.trtr.multiblock.Cell;
import com.trtr.multiblock.MasonryScan;

/**
 * 一座炉子是什么样的（docs/018 通用炉窑模型、docs/025）：炉排多大、抽风多高、散热多快、炉体多重。不可变；
 * 用 {@link #builder()} 或几个工厂方法构造。设备 = 一组参数：陶窑和坩埚炉是固定参数，自由砌筑的炉子由扫描结果导出。
 *
 * <p>炉温由热平衡定，不查表：燃料在进来的空气里烧掉，烟气带着炉温那么热的热量走掉，炉壁和炉口散掉一些，剩下的加热炉体和料。
 * 风越大，烧得越多，炉壁散的那一份摊得越薄，炉子越接近火焰自己的温度。
 */
public final class FurnaceParams {
    /** 充足空气：氧化气氛的窑（陶窑、石灰窑、玻璃窑）每步给炉料的 O2。 */
    public static final double EXCESS_AIR_MOL = 1.0e6;

    /**
     * 一格见方的炉排不砌烟囱时每秒抽进的空气，mol：约 50 L/s，烧木柴 120 kW。
     * 手烧的木柴炉排每平方米 100～300 kW，这里取低的一头。
     */
    public static final double HEARTH_AIR_MOL = 2.1;
    /** 炉膛自己顶几格烟囱。抽力正比于热烟柱的高度，风量正比于抽力的平方根，所以烟囱越砌越高，每一节添的风越少。 */
    public static final double HEARTH_DRAUGHT_CELLS = 3;
    /**
     * 一格大小的炉子每热 1 K 散掉多少瓦：炉壁传出去的，加上炉口、缝隙里照出去的。由早期炉子实际到得了的温度反推：
     * 烧木柴不砌烟囱的陶窑一千一百多 K，木炭坩埚炉一只风箱 1550 K。
     */
    public static final double HEARTH_LOSS_W_PER_K = 52;
    /** 一格大小的炉子要跟着热起来的那一层泥和石头，J/K：约 2.5 kg。 */
    public static final double HEARTH_BODY_J_PER_K = 2500;
    /** 砌筑的炉子，一块砖壁跟着热起来的份量，J/K：一格大小的炉子四面壁加一个底，合起来就是上面那个数。 */
    public static final double WALL_BODY_J_PER_K = HEARTH_BODY_J_PER_K / 5;

    /** 散热里炉口和缝隙的份额；其余经炉壁散失。砌两层壁只减少炉壁那一份的 30%。 */
    public static final double OPEN_LOSS_SHARE = 0.7;
    public static final double DOUBLE_WALL_FACTOR = 0.7;
    /** 封着顶的炉膛没有敞口，只从炉门和烟道口往外照，照出去的那一份少一半。 */
    public static final double CLOSED_MOUTH_FACTOR = 0.5;
    /** 第一个开口之外，每多一个开口多散 5% 的热。 */
    public static final double EXTRA_OPENING_LOSS = 0.05;
    /** 干砌的缝里漏进冷风，抽力减半（docs/013 石灰）。 */
    public static final double DRY_DRAUGHT_FACTOR = 0.5;
    /** 砌筑的炉子，炉排一格见方堆得下一整叠燃料：烧透一窑石灰岩要几十份，不能逼人守着一份份添。 */
    public static final int MASONRY_FUEL_PER_CELL = 64;
    /** 窑膛里火膛以上的每一层，一格见方的壁每热 1 K 另散多少瓦：四面砖墙传出去的。 */
    public static final double TIER_LOSS_W_PER_K = 6;
    /** 炉衬贴着火的那一层有多少砖，mol（七公斤上下），吃光就塌。超温 40 K 可以撑 5 分钟；吃多快见 {@link Wear#brick}。 */
    public static final double LINING_CAPACITY = 120;
    /** 含铁的河泥烧到一千一百八十度上下就玻化、发软（低温黏土的耐火度）；再热要用耐火砖砌。 */
    public static final double POTTERY_KILN_RATING_K = 1450;
    /** 渣开始侵蚀炉衬的温度。 */
    public static final double SLAG_ATTACK_K = 1500;

    /** 风门关到这个风量以下，烟气里就没有剩下的氧：炉料泡在 CO 里。 */
    public static final double SMOTHER_BELOW = 0.5;
    /** 碳里有多少烧成了一氧化碳：敞开烧的炉排百分之几；闷着烧三成上下。 */
    public static final double OPEN_FIRE_MONOXIDE = 0.05;
    public static final double SMOTHERED_MONOXIDE = 0.3;

    private final Builder b;

    private FurnaceParams(Builder b) {
        this.b = b;
    }

    public static Builder builder() {
        return new Builder();
    }

    public Builder toBuilder() {
        return b.copy();
    }

    /** 同一座炉子搬到另一个气温下。设备每秒用当地气温问一次；试算界面可以填任意值。 */
    public FurnaceParams withAmbient(double kelvin) {
        return kelvin == b.ambientK ? this : toBuilder().ambient(kelvin).build();
    }

    /**
     * 陶窑（docs/012）：砌几节烟囱算几节，不鼓风，充足空气。上下两层架子，下层挨着火。
     * 窑里装的是一件件物品，转变由 {@link KilnRules} 按件算，所以模型这里没有反应表。
     * 窑身是散石和河泥糊的，烧过 {@link #POTTERY_KILN_RATING_K} 就软，接着往下淌，最后塌掉。
     */
    public static FurnaceParams potteryKiln(int chimney) {
        return builder().stack(chimney).tiers(2).air(EXCESS_AIR_MOL, EXCESS_AIR_MOL).lining(POTTERY_KILN_RATING_K, Cell.Lining.NEUTRAL).build();
    }

    /** 坩埚炉（docs/012）：无烟囱，可鼓风，开盖每步进 0.15 mol O2，容量 160 mol。 */
    public static FurnaceParams crucibleFurnace() {
        return builder().blast(true).air(Crucible.AIR_PER_STEP_MOL, 0)
                .reactions(Crucible.reactions()).contentsCapacity(Crucible.CAPACITY_MOL).build();
    }

    /** 锻炉（docs/013）：无烟囱，可鼓风；风压得越勤火越热。工件按件升温，模型里没有炉料。 */
    public static FurnaceParams forgeHearth() {
        return builder().blast(true).build();
    }

    /**
     * 自由砌筑的炉子：几何与壁材来自扫描结果。炉排是内膛的横截面，抽风的高度是内膛的高度；
     * 散热按炉排大小算，炉口占 70%、炉壁 30%，双层壁的炉壁份额减 30%，多余的开口每个 +5%；
     * 炉体按砖壁的块数算；耐温与酸碱性取壁材。其余（鼓风、气氛、反应表、容量）由设备在返回的 Builder 上补。
     */
    public static Builder masonry(MasonryScan scan) {
        double wall = (1 - OPEN_LOSS_SHARE) * (scan.doubleWalled() ? DOUBLE_WALL_FACTOR : 1.0);
        double mouth = OPEN_LOSS_SHARE * (scan.totalOpenings() == 0 ? CLOSED_MOUTH_FACTOR : 1);
        double loss = (mouth + wall) * (1 + EXTRA_OPENING_LOSS * Math.max(0, scan.totalOpenings() - 1));
        int grate = Math.max(1, scan.crossSection());
        return builder().grate(grate).stack(scan.height()).tightness(scan.mortared() ? 1.0 : DRY_DRAUGHT_FACTOR)
                .loss(HEARTH_LOSS_W_PER_K * grate * loss).body(WALL_BODY_J_PER_K * Math.max(1, scan.wallCount()))
                .fuelCapacity(MASONRY_FUEL_PER_CELL * grate).lining(scan.minRatingK(), scan.lining());
    }

    /** 自然抽风每秒进来的空气，mol，风门算在内。 */
    public double draughtMol() {
        return HEARTH_AIR_MOL * b.grate * Math.sqrt(1 + b.stackCells * b.tightness / HEARTH_DRAUGHT_CELLS) * b.damper;
    }

    /**
     * 照这样一直烧下去，空炉子稳在几度。blast：再加一只风箱不紧不慢地压着。熄火（fuel == null）时为环境温度。
     */
    public double targetK(FurnaceFuel fuel, boolean blast) {
        return targetK(fuel, blast ? FurnaceModel.STROKE_MOL / FurnaceModel.BLAST_PER_PUMP : 0);
    }

    /** 同上，鼓风每秒送进 blastMol 的空气。 */
    public double targetK(FurnaceFuel fuel, double blastMol) {
        if (fuel == null) return b.ambientK;
        double blast = b.blastAllowed ? blastMol : 0, air = draughtMol() + blast;
        if (air <= 0) return b.ambientK;
        double slipped = blast * (1 - fuel.blastShare()), pieces = (air - slipped) / fuel.airMol();
        double gas = pieces * fuel.gasJoulesPerK() + slipped * Combustion.AIR_J_PER_K;
        double heat = pieces * burntJoules(fuel) + air * Combustion.AIR_J_PER_K * (airK() - b.ambientK);
        return Math.min(b.maxTargetK, b.ambientK + heat / (gas + b.lossWattsPerK));
    }

    /** 同上，火膛往上第 tier 层（0 是火膛那一层）。 */
    public double targetK(FurnaceFuel fuel, double blastMol, int tier) {
        double hearth = targetK(fuel, blastMol);
        if (tier <= 0 || fuel == null) return hearth;
        double blast = b.blastAllowed ? blastMol : 0, slipped = blast * (1 - fuel.blastShare());
        double gas = (draughtMol() + blast - slipped) / fuel.airMol() * fuel.gasJoulesPerK() + slipped * Combustion.AIR_J_PER_K;
        return b.ambientK + (hearth - b.ambientK) * Math.pow(gas / (gas + tierLossWattsPerK()), Math.min(tier, b.tiers - 1));
    }

    /** 看着火的炉子（{@link Builder#maxTarget}）到了温度，自然抽风只留这么大一份，正好顶住散热；没到、没人看着的是 1。 */
    double draughtKept(FurnaceFuel fuel, double temperature) {
        if (temperature < b.maxTargetK - 1 || fuel == null || draughtMol() <= 0) return 1;
        double perMol = (burntJoules(fuel) - fuel.gasJoulesPerK() * (b.maxTargetK - b.ambientK)) / fuel.airMol()
                + Combustion.AIR_J_PER_K * (airK() - b.ambientK);
        return perMol <= 0 ? 1 : Math.min(1, b.lossWattsPerK * (b.maxTargetK - b.ambientK) / perMol / draughtMol());
    }

    /** 一件燃料在这座炉子里实际放出的热：烧成一氧化碳的那一份碳，热没放完。 */
    double burntJoules(FurnaceFuel fuel) {
        return fuel.joules() - monoxide() * fuel.carbonMol() * Combustion.joules(com.trtr.chem.Mixture.of(Heat.AMBIENT_K,
                com.trtr.chem.TRTRSubstances.CARBON_MONOXIDE, 1));
    }

    /** 此刻碳里有多少烧成一氧化碳。 */
    public double monoxide() {
        return smothered() ? SMOTHERED_MONOXIDE : OPEN_FIRE_MONOXIDE;
    }

    /** 每步到达炉料的 O2：open 表示炉盖或炉门开着；闷着烧的炉子里没有。 */
    public double chargeOxygenMol(boolean open) {
        return smothered() ? 0 : open ? b.openAirMol : b.closedAirMol;
    }

    /** 风门关得太小，火闷着烧。 */
    public boolean smothered() {
        return b.damper < SMOTHER_BELOW;
    }

    /** 进炉的空气几度：换热器、蓄热室预热过的就比周围热。 */
    public double airK() {
        return Double.isNaN(b.airK) ? b.ambientK : b.airK;
    }

    public double damper() { return b.damper; }
    public double grate() { return b.grate; }
    public double tightness() { return b.tightness; }
    /** 炉门（炉盖）开着、关着时每步进到料上的 O2，mol。 */
    public double openAirMol() { return b.openAirMol; }
    public double closedAirMol() { return b.closedAirMol; }
    public int stackCells() { return b.stackCells; }
    /** 窑膛分几层，火膛那一层算一层。 */
    public int tiers() { return b.tiers; }
    /** 每一层的炉体，J/K。 */
    public double tierBodyJoulesPerK() { return b.bodyJoulesPerK / b.tiers; }
    /** 火膛以上的每一层每热 1 K 散多少瓦。 */
    public double tierLossWattsPerK() { return TIER_LOSS_W_PER_K * Math.max(1, b.grate); }
    public double lossWattsPerK() { return b.lossWattsPerK; }
    public double bodyJoulesPerK() { return b.bodyJoulesPerK; }
    public boolean blastAllowed() { return b.blastAllowed; }
    public double maxTargetK() { return b.maxTargetK; }
    public double ratingK() { return b.ratingK; }
    public Cell.Lining lining() { return b.lining; }
    public double liningCapacity() { return b.liningCapacity; }
    public double slagAttackK() { return b.slagAttackK; }
    public double slagWearPerMol() { return b.slagWearPerMol; }
    public boolean sealed() { return b.sealed; }
    public ReactionRegistry reactions() { return b.reactions; }
    public int fuelCapacity() { return b.fuelCapacity; }
    public double contentsCapacityMol() { return b.contentsCapacityMol; }
    /** 炉子周围的气温；熄火后炉温趋向它。 */
    public double ambientK() { return b.ambientK; }

    public static final class Builder implements Cloneable {
        private double damper = 1;
        private double grate = 1;
        private int stackCells;
        private int tiers = 1;
        private double tightness = 1.0;
        private double lossWattsPerK = HEARTH_LOSS_W_PER_K;
        private double bodyJoulesPerK = HEARTH_BODY_J_PER_K;
        private double airK = Double.NaN;
        private boolean blastAllowed;
        private double maxTargetK = Double.POSITIVE_INFINITY;
        private double ratingK = Double.POSITIVE_INFINITY;
        private Cell.Lining lining = Cell.Lining.NEUTRAL;
        private double liningCapacity = LINING_CAPACITY;
        private double slagAttackK = SLAG_ATTACK_K;
        private double slagWearPerMol = 1.0;
        private double openAirMol;
        private double closedAirMol;
        private boolean sealed;
        private ReactionRegistry reactions;
        private int fuelCapacity = 16;
        private double contentsCapacityMol = Double.POSITIVE_INFINITY;
        private double ambientK = Heat.AMBIENT_K;

        private Builder copy() {
            try {
                return (Builder) clone();
            } catch (CloneNotSupportedException impossible) {
                throw new AssertionError(impossible);
            }
        }

        /** 风门放进来的风量：1 是没装风门。 */
        public Builder damper(double air) {
            this.damper = air;
            return this;
        }

        /** 炉排几格见方（一格 1 m²）。 */
        public Builder grate(double cells) {
            this.grate = cells;
            return this;
        }

        /** 烟囱（或竖窑内膛）几格高。 */
        public Builder stack(int cells) {
            this.stackCells = cells;
            return this;
        }

        /** 装东西的窑膛分几层：烟气逐层往上走，越高越凉。只有一只锅、一堆料的炉子是一层。 */
        public Builder tiers(int count) {
            this.tiers = Math.max(1, count);
            return this;
        }

        /** 烟道严不严实：漏进冷风，抽力就打折。 */
        public Builder tightness(double share) {
            this.tightness = share;
            return this;
        }

        /** 每热 1 K 散掉多少瓦。 */
        public Builder loss(double wattsPerK) {
            this.lossWattsPerK = wattsPerK;
            return this;
        }

        /** 跟着热起来的炉体，J/K。 */
        public Builder body(double joulesPerK) {
            this.bodyJoulesPerK = joulesPerK;
            return this;
        }

        /** 预热过的进风几度。 */
        public Builder airAt(double kelvin) {
            this.airK = kelvin;
            return this;
        }

        public Builder blast(boolean allowed) {
            this.blastAllowed = allowed;
            return this;
        }

        /** 烧到这么热就把风收小，只烧够保住这个温度的燃料：退火窑、水泥窑、平炉都有人看着火。 */
        public Builder maxTarget(double kelvin) {
            this.maxTargetK = kelvin;
            return this;
        }

        public Builder lining(double ratingK, Cell.Lining lining) {
            this.ratingK = ratingK;
            this.lining = lining;
            return this;
        }

        public Builder liningCapacity(double brickMol) {
            this.liningCapacity = brickMol;
            return this;
        }

        public Builder slagAttack(double fromK, double wearPerMol) {
            this.slagAttackK = fromK;
            this.slagWearPerMol = wearPerMol;
            return this;
        }

        /** 每步到达炉料的 O2：炉门（盖）开着时、关着时。 */
        public Builder air(double openMol, double closedMol) {
            this.openAirMol = openMol;
            this.closedAirMol = closedMol;
            return this;
        }

        /** 密闭设备：气体留在炉内，不排走。 */
        public Builder sealed(boolean sealed) {
            this.sealed = sealed;
            return this;
        }

        public Builder reactions(ReactionRegistry reactions) {
            this.reactions = reactions;
            return this;
        }

        public Builder fuelCapacity(int pieces) {
            this.fuelCapacity = pieces;
            return this;
        }

        public Builder contentsCapacity(double mol) {
            this.contentsCapacityMol = mol;
            return this;
        }

        /** 炉子周围的气温；不给就是温带晴天的 {@link Heat#AMBIENT_K}。 */
        public Builder ambient(double kelvin) {
            this.ambientK = kelvin;
            return this;
        }

        public FurnaceParams build() {
            return new FurnaceParams(copy());
        }
    }
}
