package com.trtr.process;

/**
 * 兵器和盔甲的数（docs/047）。纯函数。攻击力、护甲都是为玩法选的，不是换算来的：材料越硬、热处理越对，数越大。
 * 护甲、韧性、减速按头、胸、腿、脚的次序给，加起来是一整套。
 */
public final class ArmsRules {
    /** 剑的攻击力 = H² ÷ 5：青铜 5.5 得 6，紫回火的钢 7.1 得 10，弹簧钢 7.4 得 11，高速钢 8.6 得 15，硬质合金 9.5 得 18。 */
    private static final double DAMAGE_DIVISOR = 5;

    /** 同一硬度下各样兵器相对剑的攻击力。攻速写在物品上：剑、矛 1.6，斧 0.9，刀 2.2。 */
    public enum Weapon {
        SWORD(1.0, 6), AXE(1.3, 9), SPEAR(0.9, 5.5), KNIFE(0.6, 5);

        private final double share;
        private final double least;

        Weapon(double share, double least) {
            this.share = share;
            this.least = least;
        }

        /** 软金属的下限：熟铁和没锻的铜按硬度算还不如石器，换代不该越换越弱。铜比铁再低半点。 */
        public double least(boolean copper) {
            return copper ? least - 0.5 : least;
        }

        /** 取到 0.5：提示框里好读，回火差一档仍看得出。 */
        public double damage(double hardness) {
            return Math.round(2 * share * hardness * hardness / DAMAGE_DIVISOR) / 2.0;
        }
    }

    /** 矛比剑够得远这么多格。 */
    public static final double SPEAR_REACH = 1.5;

    // ---- 弩。原版的箭离弦 3.15 格/刻，伤害 = 速度 × 箭的底子，再随机加零到一半：底子乘速度取 11，平均 14。
    /** 钢弩臂的基准硬度：0.8% 碳钢回火到紫。弹力储的能随屈服强度的平方走，箭速就随硬度的一次方走。 */
    public static final double PROD_HARDNESS = 7.06;
    public static final double STEEL_BOLT = 11;
    public static final double STEEL_SPAN_SECONDS = 1.8;
    /** 带滑轮的复合弩：平均 21～22；滑轮省力，上弦和原版的弩一样快。 */
    public static final double COMPOUND_BOLT = 17;
    public static final float COMPOUND_VELOCITY = 4.5F;
    public static final double COMPOUND_SPAN_SECONDS = 1.25;

    /** 这样硬的弓臂射出的箭，伤害的底子（速度 × 箭）。没淬火的弓臂一拉就弯，力气小。 */
    public static double bolt(double hardness) {
        return STEEL_BOLT * Math.min(1.15, hardness / PROD_HARDNESS);
    }

    // ---- 硬质合金
    public static final double CARBIDE_HARDNESS = 9.5;
    public static final double CARBIDE_SPEED = 12;
    public static final int CARBIDE_LIFE = 8000;

    // ---- 盔甲

    /** 护甲、韧性、减速（千分数）、耐久。耐久一列乘 11、16、15、13（原版的四件比例）；现代的直接给四件的数。 */
    public enum Suit {
        /** 絮棉衲布的软甲。 */
        QUILTED(new double[] {1, 3, 3, 1}, new double[4], 0, 0, 8),
        BRONZE(new double[] {2, 5, 4, 2}, new double[4], 40, 5.5, 14),
        MAIL(new double[] {2, 6, 5, 2}, new double[] {0.25, 0.25, 0.25, 0.25}, 30, 5.0, 20),
        PLATE(new double[] {3, 8, 6, 2}, new double[] {1.5, 1.5, 1.5, 1.5}, 80, 7.0, 33),
        /** 高锰钢盔、碳化硅插板背心、芳纶护腿、衬芳纶的靴子。 */
        COMPOSITE(new double[] {3, 8, 6, 3}, new double[] {3, 6, 4, 3}, 30, 0, 0) {
            @Override public int life(int piece) { return new int[] {1300, 1800, 1700, 1500}[piece]; }
        },
        /** 十来层尼龙布的防破片背心，只有上身。 */
        NYLON(new double[] {0, 6, 0, 0}, new double[] {0, 2, 0, 0}, 0, 0, 0) {
            @Override public int life(int piece) { return 1000; }
        };

        private static final int[] VANILLA_LIFE = {11, 16, 15, 13};
        /** 重量摊到四件上：上身近一半，头和脚各一份。 */
        private static final double[] WEIGHT = {0.15, 0.45, 0.25, 0.15};

        private final double[] armour;
        private final double[] toughness;
        private final double slowing;
        private final double referenceHardness;
        private final int life;

        Suit(double[] armour, double[] toughness, double slowingPerMille, double referenceHardness, int life) {
            this.armour = armour;
            this.toughness = toughness;
            this.slowing = slowingPerMille / 1000;
            this.referenceHardness = referenceHardness;
            this.life = life;
        }

        public String key() {
            return name().toLowerCase(java.util.Locale.ROOT);
        }

        /** 护甲、韧性看不看材料的硬度。 */
        public boolean metal() {
            return referenceHardness > 0;
        }

        /** 材料够硬得满分，软的按比例减；再硬也不加，只是更经用。 */
        private double quality(double hardness) {
            return metal() ? Math.min(1, hardness / referenceHardness) : 1;
        }

        public double armour(int piece, double hardness) {
            return Math.round(2 * armour[piece] * quality(hardness)) / 2.0;
        }

        public double toughness(int piece, double hardness) {
            return Math.round(4 * toughness[piece] * quality(hardness)) / 4.0;
        }

        /** 这一件拖慢多少，0～1。 */
        public double slowing(int piece) {
            return slowing * WEIGHT[piece];
        }

        /** 材料正合适时的耐久；金属甲另乘材料的倍数。 */
        public int life(int piece) {
            return life * VANILLA_LIFE[piece];
        }
    }

    /** 金属甲的耐久倍数：这种材料的工具耐久 ÷ 基准（紫回火的碳钢 595），合金钢最多顶两倍——再多就越过现代的甲了。 */
    public static final double STEEL_LIFE = 595;

    public static double metalLife(int toolDurability, double reference) {
        return Math.min(2, toolDurability / reference);
    }

    // ---- 现代的甲在护甲值以外再挡掉的份额：物理伤害 35%，箭和爆炸 60%，摊到四件上。
    private static final double[] SHARE = {0.20, 0.40, 0.25, 0.15};
    public static final double PHYSICAL = 0.35;
    public static final double BLAST = 0.60;
    /** 尼龙背心：只对箭和破片，四成。 */
    public static final double NYLON_BLAST = 0.40;

    /** 穿着的四件（头、胸、腿、脚，null 是空着）挡掉伤害的几成。blast：箭、爆炸，否则是刀剑、拳脚、撞击。混穿不超过整套。 */
    public static double absorbed(Suit[] worn, boolean blast) {
        double sum = 0;
        for (int piece = 0; piece < worn.length; piece++) {
            if (worn[piece] == Suit.COMPOSITE) sum += SHARE[piece] * (blast ? BLAST : PHYSICAL);
            if (worn[piece] == Suit.NYLON && blast) sum += NYLON_BLAST;
        }
        return Math.min(blast ? BLAST : PHYSICAL, sum);
    }

    // ---- 油锯
    /** 油箱，mB。 */
    public static final double SAW_TANK_MB = 500;
    /**
     * 锯断一段原木烧的汽油，mB。真实 3 kW 的油锯一小时烧一升半，锯断一米粗的树干约二十来秒，合 10 mB。
     */
    public static final double SAW_MB_PER_LOG = 10;
    public static final float SAW_SPEED = 14;
    public static final int SAW_LIFE = 5000;

    private ArmsRules() {}
}
