package com.trtr.process;

import java.util.Set;

import com.trtr.chem.Heat;
import com.trtr.chem.MaterialProperties;
import com.trtr.chem.Mixture;
import com.trtr.chem.ReactionRegistry;
import com.trtr.chem.Substance;
import com.trtr.chem.TRTRReactions;
import com.trtr.chem.TRTRSubstances;

/**
 * 坩埚内的熔炼（docs/012）。可变的工艺状态；方块实体只负责保存它并每秒调用 step。
 * 内容物分三相：金属相（含未焙烧硫化物形成的锍）、炭、渣（其余一切固体）。
 */
public final class Crucible {
    public static final double CAPACITY_MOL = 160;
    public static final double AIR_PER_STEP_MOL = 0.15;
    public static final double ENTRAINMENT = 0.1;

    private static volatile ReactionRegistry REACTIONS = TRTRReactions.crucibleRegistry();
    private static final Set<Substance> METAL_PHASE = java.util.concurrent.ConcurrentHashMap.newKeySet();

    static {
        METAL_PHASE.addAll(Set.of(TRTRSubstances.COPPER, TRTRSubstances.IRON, TRTRSubstances.TIN,
                TRTRSubstances.CHALCOCITE, TRTRSubstances.TROILITE));
    }

    /** 扩展点：模块登记属于金属相（可倒出）的物质。 */
    public static void registerMetalPhase(Substance substance) {
        METAL_PHASE.add(substance);
    }

    /** 扩展点：模块替换坩埚的反应表（优先级即顺序）。通常是在 TRTRReactions.crucibleRegistry() 基础上插入。 */
    public static void setReactions(ReactionRegistry registry) {
        REACTIONS = registry;
    }

    public static ReactionRegistry reactions() {
        return REACTIONS;
    }

    private static volatile java.util.function.ToDoubleFunction<Mixture> LIQUIDUS = MaterialProperties::copperLiquidus;

    /** 扩展点：模块替换金属相的液相线公式（默认是铜的）。新公式对纯铜、含铁铜应给出相同结果。 */
    public static void setLiquidus(java.util.function.ToDoubleFunction<Mixture> model) {
        LIQUIDUS = model;
    }

    private Mixture contents = Mixture.empty(Heat.AMBIENT_K);

    public Mixture contents() {
        return contents;
    }

    public void setContents(Mixture contents) {
        this.contents = contents;
    }

    public boolean isEmpty() {
        return contents.isEmpty();
    }

    public boolean fits(Mixture charge) {
        return contents.totalMoles() + charge.totalMoles() <= CAPACITY_MOL + 1e-9;
    }

    public boolean add(Mixture charge) {
        if (!fits(charge)) {
            return false;
        }
        contents = contents.plusAll(charge);
        return true;
    }

    /** 一步（1 秒）：开盖则进空气；反应求解到稳态；排走气体。 */
    public void step(double temperatureK, boolean lidOpen) {
        Mixture hot = contents.atTemperature(temperatureK);
        if (lidOpen && !hot.isEmpty()) {
            hot = hot.plus(TRTRSubstances.OXYGEN, AIR_PER_STEP_MOL);
        }
        contents = REACTIONS.settle(hot).filter(substance -> substance != TRTRSubstances.OXYGEN).withoutGases();
    }

    public Mixture metal() {
        return contents.filter(METAL_PHASE::contains);
    }

    public Mixture slag() {
        return contents.filter(substance -> !METAL_PHASE.contains(substance) && substance != TRTRSubstances.CARBON);
    }

    public double carbon() {
        return contents.amountOf(TRTRSubstances.CARBON);
    }

    /** 被渣裹住、倒不出来的金属：每 1 mol 渣 0.1 mol。 */
    public double trapped() {
        return Math.min(metal().totalMoles(), ENTRAINMENT * slag().totalMoles());
    }

    public double pourable() {
        return metal().totalMoles() - trapped();
    }

    public double liquidus() {
        return LIQUIDUS.applyAsDouble(metal());
    }

    public boolean molten(double temperatureK) {
        return metal().totalMoles() > 1e-9 && temperatureK >= liquidus();
    }

    public boolean canPour(double temperatureK, double mol) {
        return molten(temperatureK) && pourable() + 1e-9 >= mol;
    }

    /** 倒出指定量的金属相，成分按比例。调用前先用 canPour 判断。 */
    public Mixture pour(double mol) {
        Mixture metal = metal();
        Mixture poured = metal.scaled(mol / metal.totalMoles()).atTemperature(Heat.AMBIENT_K);
        remove(poured);
        return poured;
    }

    /** 扒渣：带走全部渣和被它裹住的金属。 */
    public Mixture skim() {
        Mixture metal = metal();
        double trapped = trapped();
        Mixture removed = slag();
        if (trapped > 1e-9) {
            removed = removed.plusAll(metal.scaled(trapped / metal.totalMoles()));
        }
        remove(removed);
        return removed.atTemperature(Heat.AMBIENT_K);
    }

    /** 清空坩埚，返回全部内容物。 */
    public Mixture dump() {
        Mixture all = contents.atTemperature(Heat.AMBIENT_K);
        contents = Mixture.empty(Heat.AMBIENT_K);
        return all;
    }

    private void remove(Mixture part) {
        Mixture out = contents;
        for (var entry : part.asMap().entrySet()) {
            out = out.plus(entry.getKey(), -entry.getValue());
        }
        contents = out;
    }
}
