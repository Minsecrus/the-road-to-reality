package com.trtr.process;

import java.util.ArrayList;
import java.util.List;

import com.trtr.chem.Heat;
import com.trtr.chem.IronProperties;
import com.trtr.chem.Mixture;
import com.trtr.chem.Substance;
import com.trtr.chem.TRTRSubstances;
import com.trtr.process.BlastFurnaceRules.Burden;
import com.trtr.process.BlastFurnaceRules.Result;
import com.trtr.process.BlastFurnaceRules.State;

/**
 * 高炉里的一切（docs/014 鼓风炉）：料柱、炉缸里的铁水和渣、炉缸有多热、烘没烘透、冻没冻住。每秒一步 {@link #second}，
 * 规则在 {@link BlastFurnaceRules}。方块实体每秒走的和试算（{@link BlastTrial}）往前推的是同一步。
 */
public final class BlastHearth {
    /** 每层内膛装的炉料，mol（约两块矿配上焦炭和石灰石）。料层从一份矿起头，够半层就另起一层。 */
    public static final double LAYER_MOL = 320;
    /** 炉缸存铁上限，mol 铁：两个出铁周期的产量。再多铁面升到风口。 */
    public static final double IRON_MOL = 400;
    /** 炉缸存渣上限，mol：满了风吹不进去。 */
    public static final double SLAG_MOL = 500;

    private final List<Burden> column = new ArrayList<>();
    private Mixture iron = Mixture.empty(Heat.AMBIENT_K);
    private Mixture slag = Mixture.empty(Heat.AMBIENT_K);
    private boolean lit;
    private boolean frozen;
    /** 炉缸热透过，开始出铁了。 */
    private boolean blown;
    private double hearthK = Heat.AMBIENT_K;
    private Result last = BlastFurnaceRules.solve(Burden.empty(), Heat.AMBIENT_K, BlastFurnaceRules.MIN_HEIGHT, 0);

    /**
     * 一秒里的事。
     *
     * @param topGas 炉顶出来的煤气，没有是 null
     * @param made   这一秒出了铁，是哪一份结果；没出是 null
     * @param froze  刚刚冻住，火灭了
     */
    public record Second(Mixture topGas, Result made, boolean froze) {
        private static final Second NOTHING = new Second(null, null, false), FROZE = new Second(null, null, true);
    }

    /** 抄一份，接着往下推不动真的。 */
    public BlastHearth copy() {
        BlastHearth out = new BlastHearth();
        out.restore(column, iron, slag, lit, frozen, blown, hearthK);
        out.last = last;
        return out;
    }

    public void restore(List<Burden> column, Mixture iron, Mixture slag, boolean lit, boolean frozen, boolean blown, double hearthK) {
        this.column.clear();
        this.column.addAll(column);
        this.iron = iron;
        this.slag = slag;
        this.lit = lit;
        this.frozen = frozen;
        this.blown = blown;
        this.hearthK = hearthK;
    }

    // ---- what is in it

    /** 料柱，从下往上。 */
    public List<Burden> column() {
        return List.copyOf(column);
    }

    public double columnMol() {
        double total = 0;
        for (Burden layer : column) total += layer.all().totalMoles();
        return total;
    }

    public Mixture iron() { return iron; }
    public Mixture slag() { return slag; }
    public boolean lit() { return lit; }
    public boolean frozen() { return frozen; }
    public boolean blown() { return blown; }
    public double hearthK() { return hearthK; }
    public Result last() { return last; }

    public double ironMol() {
        return IronProperties.ironMol(iron);
    }

    public void setIron(Mixture left) {
        iron = left;
    }

    public void setSlag(Mixture left) {
        slag = left;
    }

    public void clearColumn() {
        column.clear();
    }

    /**
     * 从炉口下一份料：0 矿，1 焦，2 熔剂。最上面那层够半层了，来了矿就另起一层，跟着下的焦和熔剂归这一层；别的料要满出两倍才另起。
     * 装不下返回 false。
     */
    public boolean charge(Mixture mixture, int kind, double capacityMol) {
        double amount = mixture.totalMoles();
        if (kind < 0 || amount <= 0 || columnMol() + amount > capacityMol + 1e-6) return false;
        Mixture none = Mixture.empty(Heat.AMBIENT_K);
        Burden added = new Burden(kind == 0 ? mixture : none, kind == 1 ? mixture : none, kind == 2 ? mixture : none);
        double top = column.isEmpty() ? 0 : column.getLast().all().totalMoles();
        if (column.isEmpty() || kind == 0 && top >= LAYER_MOL / 2 || top + amount > 2 * LAYER_MOL) column.add(added);
        else column.set(column.size() - 1, column.getLast().plus(added));
        return true;
    }

    public boolean ignite() {
        if (lit || frozen || column.isEmpty()) return false;
        lit = true;
        blown = false;
        return true;
    }

    /** 停炉：火灭了，要重新烘炉。 */
    public void blowOut() {
        lit = false;
        blown = false;
    }

    /** 冻在里头的掏空了。 */
    public void dugOut() {
        frozen = false;
        iron = slag = Mixture.empty(Heat.AMBIENT_K);
    }

    // ---- a second

    /**
     * 走一秒。
     *
     * @param ratio  进来的风，1 是鼓风机满转；blastK 是风温
     * @param bodyJoulesPerK 整座炉体的热容，J/K：炉缸只占最下面那几圈砖
     */
    public Second second(double ratio, double blastK, int height, double bodyJoulesPerK, double ambientK) {
        Step step = new Step(ratio, blastK, height, bodyJoulesPerK * BlastFurnaceRules.HEARTH_COURSES / Math.max(1, height), ambientK);
        if (!lit) {
            // blown out: the tuyeres and the tap hole stand open, and a draught goes through
            step.heat(0, FurnaceParams.HEARTH_AIR_MOL * Combustion.AIR_J_PER_K, ambientK, BlastFurnaceRules.HEARTH_LOSS_W_PER_K);
            return Second.NOTHING;
        }
        if (!blown) {
            if (ratio > 0) return new Second(step.blowingIn(), null, false);
            step.idle();
            return Second.NOTHING;
        }
        if (hearthK < BlastFurnaceRules.FREEZE_K) return freeze();
        if (column.isEmpty() || ratio <= 0 || slag.totalMoles() >= SLAG_MOL) {
            // Off the blast, or slag up to the tuyeres that lets no blast in: it lives on the heat it has. Blown with
            // nothing to burn it is only cooled.
            last = BlastFurnaceRules.solve(Burden.empty(), blastK, height, 0);
            if (column.isEmpty() && ratio > 0) step.burnAtTuyere(0); else step.idle();
            return Second.NOTHING;
        }
        Result result = BlastFurnaceRules.solve(column.getFirst(), blastK, height, ratio);
        last = result;
        if (result.state() == State.FROZEN) return freeze();
        if (result.state() == State.IDLE || result.fraction() <= 0) return new Second(step.burnBlank(), null, false);
        // What runs through the hearth brings it to the heat the balance gives; a burden short of coke takes the rest out of it.
        double flow = result.hotMetal().heatCapacity() + result.slag().heatCapacity() + Combustion.gasJoulesPerK(result.topGas());
        step.heat(Math.min(0, result.heatKW()) * 1000, flow, result.hearthK(), 0);
        double fraction = Math.min(1, result.fraction()), scale = fraction / result.fraction();
        iron = iron.plusAll(result.hotMetal().scaled(scale));
        slag = slag.plusAll(result.slag().scaled(scale));
        consume(fraction);
        return new Second(result.topGas().scaled(scale), result, false);
    }

    private Second freeze() {
        frozen = true;
        blowOut();
        return Second.FROZE;
    }

    private void consume(double fraction) {
        if (fraction >= 1 - 1e-9) column.removeFirst(); else column.set(0, column.getFirst().scaled(1 - fraction));
    }

    /** 这一秒的风、炉体和气温。 */
    private final class Step {
        private final double ratio, blastK, courses, ambientK;

        Step(double ratio, double blastK, int height, double courses, double ambientK) {
            this.ratio = ratio;
            this.blastK = blastK;
            this.courses = courses;
            this.ambientK = ambientK;
        }

        /** 炉缸的热容是最下面那几圈砖，加上存着的铁水和渣。铁水越多，停风越耐得住。 */
        void heat(double watts, double flow, double flowK, double lossWattsPerK) {
            hearthK = BlastFurnaceRules.hearthStep(hearthK, courses + iron.heatCapacity() + slag.heatCapacity(), watts, flow, flowK, lossWattsPerK, ambientK);
        }

        void idle() {
            heat(0, 0, 0, BlastFurnaceRules.HEARTH_LOSS_W_PER_K);
        }

        /** 风口前烧掉 carbon mol 的碳；没有碳可烧，风就只是把炉缸吹凉。 */
        void burnAtTuyere(double carbon) {
            if (carbon > 1e-9) {
                heat(carbon * BlastFurnaceRules.tuyereJoules(blastK), carbon * BlastFurnaceRules.tuyereGasJoulesPerK(), Heat.AMBIENT_K, BlastFurnaceRules.HEARTH_LOSS_W_PER_K);
            } else {
                heat(0, BlastFurnaceRules.blastOxygen(blastK, ratio) * BlastFurnaceRules.AIR_PER_O2 * BlastFurnaceRules.AIR_CP * 1000, blastK, BlastFurnaceRules.HEARTH_LOSS_W_PER_K);
            }
        }

        /**
         * 烘炉：烧的是炉底那几层焦，所以开炉要先垫底焦。这时炉料还没热，矿还原不了：焦先烧没了的那一层，剩下的矿落进上面几层，
         * 往后每一层的焦都摊薄了。
         */
        Mixture blowingIn() {
            double wanted = 2 * BlastFurnaceRules.blastOxygen(blastK, ratio), burnt = 0;
            while (burnt < wanted - 1e-9 && !column.isEmpty()) {
                Burden bottom = column.getFirst();
                double carbon = bottom.coke().amountOf(TRTRSubstances.CARBON), taken = Math.min(carbon, wanted - burnt);
                burnt += taken;
                Burden rest = new Burden(bottom.ore(), bottom.coke().plus(TRTRSubstances.CARBON, -taken), bottom.flux());
                if (taken < carbon - 1e-9) {
                    column.set(0, rest);
                    break;
                }
                column.removeFirst();
                for (int i = 0; i < column.size(); i++) column.set(i, column.get(i).plus(rest.scaled(1.0 / column.size())));
                if (column.isEmpty() && !rest.all().isEmpty()) {
                    column.add(rest);
                    break;
                }
            }
            burnAtTuyere(burnt);
            blown = hearthK >= BlastFurnaceRules.PIG_MELT_K;
            return burnt > 0 ? Mixture.of(BlastFurnaceRules.TOP_K, TRTRSubstances.CARBON_MONOXIDE, burnt) : null;
        }

        /** 炉底这一层没有矿（开炉垫底的焦炭）：只烧焦，灰分和熔剂成渣。 */
        Mixture burnBlank() {
            Burden bottom = column.getFirst();
            double carbon = bottom.coke().amountOf(TRTRSubstances.CARBON);
            if (carbon <= 1e-9) {
                // nothing that burns in front of the tuyeres: the hearth goes cold
                burnAtTuyere(0);
                if (BlastFurnaceRules.ironMol(bottom.all()) <= 1e-9) {
                    slag = slag.plusAll(bottom.all().filter(substance -> substance.phaseAt(2000) != Substance.Phase.GAS));
                    column.removeFirst();
                }
                return null;
            }
            double fraction = Math.min(1, 2 * BlastFurnaceRules.blastOxygen(blastK, ratio) / carbon);
            burnAtTuyere(carbon * fraction);
            Mixture rest = bottom.all().filter(substance -> substance != TRTRSubstances.CARBON).scaled(fraction);
            slag = slag.plusAll(rest.filter(IronProperties::isSlag));
            iron = iron.plus(TRTRSubstances.TROILITE, rest.amountOf(TRTRSubstances.TROILITE)); // the iron sulfide of the ash runs into the iron
            consume(fraction);
            return Mixture.of(BlastFurnaceRules.TOP_K, TRTRSubstances.CARBON_MONOXIDE, carbon * fraction);
        }
    }
}
