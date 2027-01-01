package com.trtr.process;

import com.trtr.chem.Heat;
import com.trtr.chem.ReactionRegistry;
import com.trtr.multiblock.Cell;
import com.trtr.multiblock.MasonryScan;

/**
 * 通用炉窑模型的参数（docs/018 通用炉窑模型、docs/025）。不可变；用 {@link #builder()} 或三个工厂方法构造。
 * 设备 = 一组参数：陶窑和坩埚炉是固定参数，自由砌筑的炉子由扫描结果导出。
 */
public final class FurnaceParams {
    /** 充足空气：氧化气氛的窑（陶窑、石灰窑、玻璃窑）每步给炉料的 O2。 */
    public static final double EXCESS_AIR_MOL = 1.0e6;
    /** 烟气带走的热占散热的份额；其余经炉壁散失。砌两层壁只减少炉壁那一份的 30%。 */
    public static final double FLUE_LOSS_SHARE = 0.7;
    public static final double DOUBLE_WALL_FACTOR = 0.7;
    /** 第一个开口之外，每多一个开口多散 5% 的热。 */
    public static final double EXTRA_OPENING_LOSS = 0.05;
    /** 干砌漏风：抽风加成减半（docs/013 石灰）。 */
    public static final double DRY_DRAUGHT_FACTOR = 0.5;
    /** 炉衬贴着火的那一层有多少砖，mol（七公斤上下），吃光就塌。超温 40 K 可以撑 5 分钟；吃多快见 {@link Wear#brick}。 */
    public static final double LINING_CAPACITY = 120;
    /** 渣开始侵蚀炉衬的温度。 */
    public static final double SLAG_ATTACK_K = 1500;

    /** 风门关到这个风量以下，烟气里就没有剩下的氧：炉料泡在 CO 里。 */
    public static final double SMOTHER_BELOW = 0.5;
    /** 炉温随风量变得比燃料消耗慢得多：风量减到三分之一，净温升还剩八成。 */
    public static final double DAMPER_EXPONENT = 0.2;

    private final double damper;
    private final double draughtPerCellK;
    private final int stackCells;
    private final int maxDraughtCells;
    private final double draughtFactor;
    private final double lossFactor;
    private final boolean blastAllowed;
    private final double hardBlastK;
    private final double maxTargetK;
    private final double heatingRate;
    private final double coolingRate;
    private final double ratingK;
    private final Cell.Lining lining;
    private final double liningCapacity;
    private final double slagAttackK;
    private final double slagWearPerMol;
    private final double openAirMol;
    private final double closedAirMol;
    private final boolean sealed;
    private final ReactionRegistry reactions;
    private final int fuelCapacity;
    private final double contentsCapacityMol;
    private final double ambientK;

    private FurnaceParams(Builder b) {
        this.damper = b.damper;
        this.draughtPerCellK = b.draughtPerCellK;
        this.stackCells = b.stackCells;
        this.maxDraughtCells = b.maxDraughtCells;
        this.draughtFactor = b.draughtFactor;
        this.lossFactor = b.lossFactor;
        this.blastAllowed = b.blastAllowed;
        this.hardBlastK = b.hardBlastK;
        this.maxTargetK = b.maxTargetK;
        this.heatingRate = b.heatingRate;
        this.coolingRate = b.coolingRate;
        this.ratingK = b.ratingK;
        this.lining = b.lining;
        this.liningCapacity = b.liningCapacity;
        this.slagAttackK = b.slagAttackK;
        this.slagWearPerMol = b.slagWearPerMol;
        this.openAirMol = b.openAirMol;
        this.closedAirMol = b.closedAirMol;
        this.sealed = b.sealed;
        this.reactions = b.reactions;
        this.fuelCapacity = b.fuelCapacity;
        this.contentsCapacityMol = b.contentsCapacityMol;
        this.ambientK = b.ambientK;
    }

    public static Builder builder() {
        return new Builder();
    }

    public Builder toBuilder() {
        Builder b = new Builder();
        b.damper = damper;
        b.draughtPerCellK = draughtPerCellK;
        b.stackCells = stackCells;
        b.maxDraughtCells = maxDraughtCells;
        b.draughtFactor = draughtFactor;
        b.lossFactor = lossFactor;
        b.blastAllowed = blastAllowed;
        b.hardBlastK = hardBlastK;
        b.maxTargetK = maxTargetK;
        b.heatingRate = heatingRate;
        b.coolingRate = coolingRate;
        b.ratingK = ratingK;
        b.lining = lining;
        b.liningCapacity = liningCapacity;
        b.slagAttackK = slagAttackK;
        b.slagWearPerMol = slagWearPerMol;
        b.openAirMol = openAirMol;
        b.closedAirMol = closedAirMol;
        b.sealed = sealed;
        b.reactions = reactions;
        b.fuelCapacity = fuelCapacity;
        b.contentsCapacityMol = contentsCapacityMol;
        b.ambientK = ambientK;
        return b;
    }

    /** 同一座炉子搬到另一个气温下。设备每秒用当地气温问一次；试算界面可以填任意值。 */
    public FurnaceParams withAmbient(double kelvin) {
        return kelvin == ambientK ? this : toBuilder().ambient(kelvin).build();
    }

    /**
     * 陶窑（docs/012）：烟囱每节 +40 K、最多三节，不鼓风，充足空气，炉体不损耗。
     * 窑里装的是一件件物品，转变由 {@link KilnRules} 按件算，所以模型这里没有反应表。
     */
    public static FurnaceParams potteryKiln(int chimney) {
        return builder().stack(chimney, Heat.MAX_CHIMNEY).air(EXCESS_AIR_MOL, EXCESS_AIR_MOL).build();
    }

    /** 坩埚炉（docs/012）：无烟囱，可鼓风，开盖每步进 0.15 mol O2，容量 160 mol。 */
    public static FurnaceParams crucibleFurnace() {
        return builder().stack(0, 0).blast(true).air(Crucible.AIR_PER_STEP_MOL, 0)
                .reactions(Crucible.reactions()).contentsCapacity(Crucible.CAPACITY_MOL).build();
    }

    /** 锻炉（docs/013）：无烟囱，可鼓风；猛吹再加 {@link ForgeHeat#HARD_BLAST_BONUS_K}。工件按件升温，模型里没有炉料。 */
    public static FurnaceParams forgeHearth(boolean hardBlast) {
        return builder().stack(0, 0).blast(true).hardBlast(hardBlast ? ForgeHeat.HARD_BLAST_BONUS_K : 0).build();
    }

    /**
     * 自由砌筑的炉子：几何与壁材来自扫描结果。
     * 抽风 = 内膛高度（受燃料上限限制），干砌减半；散热 = 烟气 70% + 炉壁 30%，双层壁的炉壁份额减 30%，
     * 多余的开口每个 +5%；耐温与酸碱性取壁材。其余（鼓风、气氛、反应表、容量）由设备在返回的 Builder 上补。
     */
    public static Builder masonry(MasonryScan scan) {
        double wall = (1 - FLUE_LOSS_SHARE) * (scan.doubleWalled() ? DOUBLE_WALL_FACTOR : 1.0);
        double loss = (FLUE_LOSS_SHARE + wall) * (1 + EXTRA_OPENING_LOSS * Math.max(0, scan.totalOpenings() - 1));
        return builder().stack(scan.height(), Integer.MAX_VALUE)
                .draughtFactor(scan.mortared() ? 1.0 : DRY_DRAUGHT_FACTOR)
                .lossFactor(loss).lining(scan.minRatingK(), scan.lining());
    }

    /** 该燃料此刻能提供的抽风格数。 */
    public int draughtCells(FurnaceFuel fuel) {
        return Math.max(0, Math.min(stackCells, Math.min(maxDraughtCells, fuel.maxDraughtCells())));
    }

    /**
     * 目标温度 = 环境 + 净热功率 ÷ 散热系数（docs/018）。环境是 {@link #ambientK}。净热功率以"参考散热下的温升"计量：
     * 燃料火温 − 环境 + 抽风 + 鼓风。熄火（fuel == null）时为环境温度。上限为燃料的冷风极限和设备上限；
     * 猛吹的那一截加在上限之后。风门改的是净热功率。
     */
    public double targetK(FurnaceFuel fuel, boolean blast) {
        if (fuel == null) {
            return ambientK;
        }
        double net = fuel.flameK() - ambientK + draughtPerCellK * draughtCells(fuel) * draughtFactor
                + (blast && blastAllowed ? fuel.blastBonusK() : 0);
        double air = air(blast);
        if (air != 1) {
            net *= Math.pow(air, DAMPER_EXPONENT);
        }
        return Math.min(ambientK + net / lossFactor, Math.min(fuel.ceilingK(), maxTargetK))
                + (blast && blastAllowed ? hardBlastK : 0);
    }

    /** 每步到达炉料的 O2：open 表示炉盖或炉门开着；闷着烧的炉子里没有。 */
    public double chargeOxygenMol(boolean open) {
        return smothered() ? 0 : open ? openAirMol : closedAirMol;
    }

    /** 供燃烧的风量，以没装风门时为 1。鼓着风的时候风从风箱来，风门不起作用。 */
    public double air(boolean blast) {
        return blast && blastAllowed ? 1 : damper;
    }

    /** 风门关得太小，火闷着烧。 */
    public boolean smothered() {
        return damper < SMOTHER_BELOW;
    }

    public double draughtPerCellK() { return draughtPerCellK; }
    public int stackCells() { return stackCells; }
    public int maxDraughtCells() { return maxDraughtCells; }
    public double draughtFactor() { return draughtFactor; }
    public double lossFactor() { return lossFactor; }
    public boolean blastAllowed() { return blastAllowed; }
    public double maxTargetK() { return maxTargetK; }
    public double heatingRate() { return heatingRate; }
    public double coolingRate() { return coolingRate; }
    public double ratingK() { return ratingK; }
    public Cell.Lining lining() { return lining; }
    public double liningCapacity() { return liningCapacity; }
    public double slagAttackK() { return slagAttackK; }
    public double slagWearPerMol() { return slagWearPerMol; }
    public boolean sealed() { return sealed; }
    public ReactionRegistry reactions() { return reactions; }
    public int fuelCapacity() { return fuelCapacity; }
    public double contentsCapacityMol() { return contentsCapacityMol; }
    /** 炉子周围的气温；熄火后炉温趋向它。 */
    public double ambientK() { return ambientK; }

    public static final class Builder {
        private double damper = 1;
        private double draughtPerCellK = Heat.CHIMNEY_BONUS_K;
        private int stackCells;
        private int maxDraughtCells = Integer.MAX_VALUE;
        private double draughtFactor = 1.0;
        private double lossFactor = 1.0;
        private boolean blastAllowed;
        private double hardBlastK;
        private double maxTargetK = Double.POSITIVE_INFINITY;
        private double heatingRate = Heat.HEATING_RATE;
        private double coolingRate = Heat.COOLING_RATE;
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

        /** 风门放进来的风量：1 是没装风门。 */
        public Builder damper(double air) {
            this.damper = air;
            return this;
        }

        /** 烟囱（或竖窑内膛）高度，以及设备允许计入的最大格数。 */
        public Builder stack(int cells, int maxCells) {
            this.stackCells = cells;
            this.maxDraughtCells = maxCells;
            return this;
        }

        public Builder draughtPerCell(double kelvin) {
            this.draughtPerCellK = kelvin;
            return this;
        }

        public Builder draughtFactor(double factor) {
            this.draughtFactor = factor;
            return this;
        }

        public Builder lossFactor(double factor) {
            this.lossFactor = factor;
            return this;
        }

        public Builder blast(boolean allowed) {
            this.blastAllowed = allowed;
            return this;
        }

        /** 猛吹时在鼓风之上再加的温度。 */
        public Builder hardBlast(double extraK) {
            this.hardBlastK = extraK;
            return this;
        }

        public Builder maxTarget(double kelvin) {
            this.maxTargetK = kelvin;
            return this;
        }

        public Builder rates(double heating, double cooling) {
            this.heatingRate = heating;
            this.coolingRate = cooling;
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
            return new FurnaceParams(this);
        }
    }
}
