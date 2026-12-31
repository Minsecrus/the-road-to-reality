package com.trtr.process;

import java.util.ArrayList;
import java.util.List;

/**
 * 锻打规则（docs/013 锻打·操作、密实化、成品表）：四种锤法对工件状态的作用、
 * 成品的目标状态、挤渣、冷锤硬化与开裂、石砧损耗。
 */
public final class Forging {
    /** 焊合温度下一锤挤出当前渣量的 30%。 */
    public static final double EXPEL_PER_STRIKE = 0.30;
    /** 水力锻锤一锤挤出 45%。 */
    public static final double EXPEL_PER_POWER_STRIKE = 0.45;
    /** 折叠锻打（焊合温度下弯折）渣量减半。 */
    public static final double FOLD_FACTOR = 0.5;
    /** 铁坯含渣 25%（质量）。 */
    public static final double BLOOM_SLAG_PERCENT = 25;
    /** 打到渣 < 2% 称为熟铁条。 */
    public static final double BAR_SLAG_PERCENT = 2;
    /** 一条熟铁条的金属量，与一锭相同。 */
    public static final double BAR_MOL = 10;
    public static final int COLD_WORK_LIMIT = com.trtr.chem.IronProperties.COLD_WORK_LIMIT;
    public static final int STATE_LIMIT = 4;
    public static final int MAX_STOCK = 6;
    /** 石砧每 50 锤检查一次，有一半概率开裂。 */
    public static final int STONE_ANVIL_CHECK_STRIKES = 50;
    public static final double STONE_ANVIL_CRACK_CHANCE = 0.5;
    /** 石锤锻铁耗损 3 倍。 */
    public static final int STONE_HAMMER_WEAR = 3;

    public enum Strike {
        /** 拔长：锤击砧面中部。长度 +1，截面 −1。 */
        DRAW,
        /** 镦粗：竖放锤击（锤击砧的侧面）。截面 +1，长度 −1。 */
        UPSET,
        /** 弯折：锤击砧角（砧面边缘）。弯曲 +1；焊合温度下是折叠锻打。 */
        BEND,
        /** 冲孔：垫冲子锤击（另一只手拿冲子）。孔 +1。 */
        PUNCH,
        /** 定形：蹲下轻敲。状态与某件成品吻合则成形。 */
        FINISH;

        public String key() {
            return name().toLowerCase(java.util.Locale.ROOT);
        }
    }

    /** 工件状态：（长度、截面、弯曲、孔）四个小整数，相对于坯料。 */
    public record State(int length, int section, int bend, int holes) {
        public static final State ZERO = new State(0, 0, 0, 0);

        public State {
            length = clamp(length, -STATE_LIMIT, STATE_LIMIT);
            section = clamp(section, -STATE_LIMIT, STATE_LIMIT);
            bend = clamp(bend, 0, STATE_LIMIT);
            holes = clamp(holes, 0, STATE_LIMIT);
        }

        /** 按成品表的写法给出状态：拔长、镦粗、弯折、冲孔各几次。 */
        public static State of(int draw, int upset, int bend, int punch) {
            return new State(draw - upset, upset - draw, bend, punch);
        }

        public State after(Strike strike) {
            return switch (strike) {
                case DRAW -> new State(length + 1, section - 1, bend, holes);
                case UPSET -> new State(length - 1, section + 1, bend, holes);
                case BEND -> new State(length, section, bend + 1, holes);
                case PUNCH -> new State(length, section, bend, holes + 1);
                case FINISH -> this;
            };
        }

        public boolean isZero() {
            return equals(ZERO);
        }

        private static int clamp(int value, int min, int max) {
            return Math.max(min, Math.min(max, value));
        }
    }

    public enum Stock { BAR, PLATE }

    /**
     * 成品（docs/013 成品表）。前九行出自表；锄、锯、锉、锤头、铁砧、兵器、甲片是表外补充。
     * 刀与凿同一目标状态：定形先得刀，再定形一次改成凿。
     */
    public enum Product {
        PICKAXE_HEAD(Stock.BAR, 3, State.of(2, 0, 1, 1), false, 1),
        AXE_HEAD(Stock.BAR, 3, State.of(1, 1, 0, 1), false, 1),
        SHOVEL_HEAD(Stock.BAR, 1, State.of(2, 1, 0, 0), false, 1),
        KNIFE_HEAD(Stock.BAR, 1, State.of(2, 0, 0, 0), false, 1),
        CHISEL_HEAD(Stock.BAR, 1, State.of(2, 0, 0, 0), false, 1),
        NAILS(Stock.BAR, 1, State.of(3, 0, 0, 0), false, 8),
        PLATE(Stock.BAR, 2, State.of(0, 3, 0, 0), false, 1),
        PIPE(Stock.PLATE, 1, State.of(0, 0, 2, 0), true, 1),
        CHAIN(Stock.BAR, 1, State.of(2, 0, 2, 0), true, 4),
        HOE_HEAD(Stock.BAR, 2, State.of(1, 0, 1, 0), false, 1),
        SAW_HEAD(Stock.BAR, 2, State.of(2, 0, 0, 0), false, 1),
        FILE_HEAD(Stock.BAR, 1, State.of(0, 1, 0, 0), false, 1),
        HAMMER_HEAD(Stock.BAR, 2, State.of(0, 1, 0, 1), false, 1),
        ANVIL(Stock.BAR, 6, State.of(0, 2, 0, 0), true, 1),
        /** 兵器（docs/047）：剑条拔到最长；矛头带一个卷出来的銎；弩弓臂又长又弯。 */
        SWORD_BLADE(Stock.BAR, 2, State.of(3, 0, 0, 0), false, 1),
        SPEAR_HEAD(Stock.BAR, 1, State.of(2, 0, 1, 0), false, 1),
        CROSSBOW_PROD(Stock.BAR, 2, State.of(3, 0, 1, 0), false, 1),
        /** 板甲的甲片，都从一块板敲起。 */
        HELMET_BOWL(Stock.PLATE, 1, State.of(1, 0, 1, 0), false, 1),
        BREASTPLATE(Stock.PLATE, 1, State.of(1, 0, 2, 0), false, 1),
        CUISSES(Stock.PLATE, 1, State.of(2, 0, 1, 0), false, 1),
        SABATONS(Stock.PLATE, 1, State.of(0, 1, 1, 0), false, 1);

        private final Stock stock;
        private final int bars;
        private final State target;
        private final boolean needsWeld;
        private final int count;

        Product(Stock stock, int bars, State target, boolean needsWeld, int count) {
            this.stock = stock;
            this.bars = bars;
            this.target = target;
            this.needsWeld = needsWeld;
            this.count = count;
        }

        public Stock stock() {
            return stock;
        }

        /** 用料：几条熟铁条锻合成的坯（或几块板）。 */
        public int bars() {
            return bars;
        }

        public State target() {
            return target;
        }

        /** 定形要在焊合温度下进行（管、链环、铁砧）。 */
        public boolean needsWeld() {
            return needsWeld;
        }

        public int count() {
            return count;
        }

        public String key() {
            return name().toLowerCase(java.util.Locale.ROOT);
        }

        public boolean matches(Stock stock, int bars, State state) {
            return this.stock == stock && this.bars == bars && target.equals(state);
        }

        /** 目标状态相同的另一件成品（刀 ↔ 凿）；没有则返回自己。 */
        public Product alternative() {
            List<Product> same = matching(stock, bars, target);
            return same.get((same.indexOf(this) + 1) % same.size());
        }
    }

    /** 与（坯料、状态）吻合的成品，按表中顺序。 */
    public static List<Product> matching(Stock stock, int bars, State state) {
        List<Product> result = new ArrayList<>();
        for (Product product : Product.values()) {
            if (product.matches(stock, bars, state)) {
                result.add(product);
            }
        }
        return result;
    }

    public enum Effect {
        /** 状态改变。 */
        SHAPED,
        /** 焊合温度下折叠：状态归零，渣减半，含碳均匀化。 */
        FOLDED,
        /** 过冷：硬化 +1，形状不变。 */
        HARDENED,
        /** 过冷且已到硬化上限：开裂。 */
        CRACKED,
        /** 过烧的工件一锤即碎。 */
        CRUMBLED
    }

    /** 一锤的结果。 */
    public record Outcome(Effect effect, State state, double slagPercent, int workHardening) {}

    /**
     * 一锤落在工件上（FINISH 不走这里）。
     * 过冷：只硬化，过限开裂。锻造温度：改变状态。焊合温度：改变状态并挤渣 30%；弯折则是折叠锻打。
     */
    public static Outcome strike(ForgeHeat.Zone zone, State state, double slagPercent, int workHardening, Strike strike) {
        return strike(zone, state, slagPercent, workHardening, strike, EXPEL_PER_STRIKE);
    }

    public static Outcome strike(ForgeHeat.Zone zone, State state, double slagPercent, int workHardening, Strike strike,
            double expelFraction) {
        switch (zone) {
            case COLD:
                return workHardening >= COLD_WORK_LIMIT
                        ? new Outcome(Effect.CRACKED, state, slagPercent, workHardening)
                        : new Outcome(Effect.HARDENED, state, slagPercent, workHardening + 1);
            case BURNING:
                return new Outcome(Effect.CRUMBLED, state, slagPercent, 0);
            case WELD:
                if (strike == Strike.BEND) {
                    return new Outcome(Effect.FOLDED, State.ZERO, slagPercent * FOLD_FACTOR, 0);
                }
                return new Outcome(Effect.SHAPED, state.after(strike), slagPercent * (1 - expelFraction), 0);
            default:
                return new Outcome(Effect.SHAPED, state.after(strike), slagPercent, 0);
        }
    }

    /** 手锤的力度记作 1；水力锻锤是 2（{@link MechanicalPower#TRIP_HAMMER_FORCE}）。 */
    public static final double POWER_STRIKE_FORCE = 2;

    /** 一锤挤出当前渣量的多少：手锤 30%，力度到手锤两倍的水力锻锤 45%。 */
    public static double expelFraction(double force) {
        return force >= POWER_STRIKE_FORCE - 1e-9 ? EXPEL_PER_POWER_STRIKE : EXPEL_PER_STRIKE;
    }

    /** 从给定渣量打到熟铁条级别（< 2%）要在焊合温度下锤几次。 */
    public static int strikesToBarGrade(double slagPercent) {
        return strikesToBarGrade(slagPercent, EXPEL_PER_STRIKE);
    }

    public static int strikesToBarGrade(double slagPercent, double expelFraction) {
        int strikes = 0;
        while (slagPercent >= BAR_SLAG_PERCENT) {
            slagPercent *= 1 - expelFraction;
            strikes++;
        }
        return strikes;
    }

    /** 一块铁坯出几条熟铁条：金属量 ÷ 10 mol，取整。 */
    public static int barsFrom(double ironMol) {
        return (int) Math.floor(ironMol / BAR_MOL + 1e-9);
    }

    /** 石砧：每满 50 锤掷一次，roll < 0.5 则开裂。 */
    public static boolean stoneAnvilCracks(int strikes, double roll) {
        return strikes > 0 && strikes % STONE_ANVIL_CHECK_STRIKES == 0 && roll < STONE_ANVIL_CRACK_CHANCE;
    }

    private Forging() {}
}
