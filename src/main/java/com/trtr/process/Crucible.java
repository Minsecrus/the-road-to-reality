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
 * 坩埚内的熔炼（docs/012）。内容物、反应和进空气都在通用炉窑模型里（{@link FurnaceModel}），
 * 这里是坩埚怎么看它们：分相、液相线、倒铜、扒渣。
 * 内容物分三相：金属相（含未焙烧硫化物形成的锍）、炭、渣（其余一切固体）。
 */
public final class Crucible {
    public static final double CAPACITY_MOL = 160;
    public static final double AIR_PER_STEP_MOL = 0.15;
    public static final double ENTRAINMENT = 0.1;
    /** 铲出来的料一块最多这么多 mol：半锅，配上还原要的木炭也装得回去。 */
    public static final double LUMP_MOL = CAPACITY_MOL / 2;
    /** 试算还原要多少炭的温度：铜、锡、铅、镍的氧化物都还原得了。 */
    private static final double REDUCING_K = 1350;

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

    /** 倒得出来的那一相：金属和锍。 */
    public static boolean isMetalPhase(Substance substance) {
        return METAL_PHASE.contains(substance);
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

    private final FurnaceModel furnace;
    /** 见 {@link #onceMolten()}。 */
    private double fused;
    private int heats;
    private boolean hot;

    /**
     * docs/017 抗热震：夹砂坩埚受得住 20 次急冷急热。烧过 {@link #HOT_K} 再凉到 {@link #COLD_K} 以下算一次；
     * 一直不熄火就不磨损。第 20 次凉下来时开裂。
     */
    public static final int HEATS = 20;
    public static final double HOT_K = 1000;
    public static final double COLD_K = 450;

    /**
     * 一只坩埚自己的状态，和它坐在哪座炉子里无关：里面的料、余温、化过多少金属、受过几次冷热、这会儿是不是正热着。
     * 存盘、换炉、以后端着走，都只交接这一份。现在的炉窑模型里坩埚和炉膛同温，所以 {@link #restore} 不动炉温；
     * 搬到别的炉子里怎么与炉膛换热，由那座炉子拿 temperatureK 去算。
     */
    public record State(Mixture contents, double temperatureK, double onceMolten, int heats, boolean hot) {
        /** 一只新坩埚，放进这个温度的炉子里。 */
        public static State fresh(double temperatureK) {
            return new State(Mixture.empty(Heat.AMBIENT_K), temperatureK, 0, 0, temperatureK > HOT_K);
        }
    }

    public State state(double temperatureK) {
        return new State(contents(), temperatureK, onceMolten(), heats, hot);
    }

    public void restore(State state) {
        furnace.setContents(state.contents());
        fused = Math.max(0, state.onceMolten());
        heats = state.heats();
        hot = state.hot();
    }

    /** 裂了兜不住东西。 */
    public boolean cracked() {
        return heats >= HEATS;
    }

    /** 还能受几次冷热。 */
    public int heatsLeft() {
        return Math.max(0, HEATS - heats);
    }

    /** 在这个温度下又过了一秒：记下化开了多少、冷热了几次。正好这一秒裂开时返回 true。 */
    public boolean second(double temperatureK) {
        noteMelt(temperatureK);
        if (temperatureK > HOT_K) {
            hot = true;
        } else if (hot && temperatureK < COLD_K) {
            hot = false;
            return !cracked() && ++heats >= HEATS;
        }
        return false;
    }

    /** 坩埚炉里的坩埚：内容物就是炉子模型的内容物。 */
    public Crucible(FurnaceModel furnace) {
        this.furnace = furnace;
    }

    /** 单独一只坩埚（算例、配方查看器）。 */
    public Crucible() {
        this(new FurnaceModel());
    }

    public Mixture contents() {
        return furnace.contents();
    }

    public void setContents(Mixture contents) {
        furnace.setContents(contents);
        fused = onceMolten();
    }

    /**
     * 锅里的金属有多少化开过，mol。凝住以后靠它认出"化过又凝住"：这部分连成一整块，锅里其余的金属
     * （{@link #metal()} 减去它）是还没化过的颗粒。浇掉、扒走、烧蚀掉多少减多少，加新料不清零。
     */
    public double onceMolten() {
        return Math.min(fused, metal().totalMoles());
    }

    /** 化过又凝住：此刻没化开，锅里却留着一整块化开过的金属。 */
    public boolean frozen(double temperatureK) {
        return onceMolten() > 1e-9 && !molten(temperatureK);
    }

    /** 每秒记一次：化开了，锅里的金属就全在熔体里。炉子自己走步时由方块实体调用。 */
    public void noteMelt(double temperatureK) {
        fused = molten(temperatureK) ? metal().totalMoles() : onceMolten();
    }

    public boolean isEmpty() {
        return contents().isEmpty();
    }

    /**
     * 装不装得下。矿要给还原它的木炭留出位置，不然装满以后木炭进不去，整锅就废了。
     * 料还缺炭的时候木炭总进得去：孔雀石烧黑后一份变两份，按数算已经超了，其实是缩了。
     * 空坩埚总装得下一件：从前铲出来的整锅料是一整块，比一锅的数还多。
     */
    public boolean fits(Mixture charge) {
        if (isEmpty()) return true;
        if (charge.amountOf(TRTRSubstances.CARBON) >= charge.totalMoles() - 1e-9 && reductantRoom(contents()) > 0) return true;
        return fitsAlone(charge) && contents().totalMoles() + charge.totalMoles() + reductantRoom(contents().plusAll(charge)) <= CAPACITY_MOL + 1e-9;
    }

    /** 不算留给木炭的位置，装不装得下。装不下和"要先加炭"是两回事，得分开告诉玩家。 */
    public boolean fitsAlone(Mixture charge) {
        return furnace.fits(charge, FurnaceParams.crucibleFurnace());
    }

    public boolean add(Mixture charge) {
        if (!fits(charge)) return false;
        fused = onceMolten(); // 烧蚀掉的先扣掉，免得新加的金属被当成化过的
        furnace.setContents(contents().plusAll(charge));
        return true;
    }

    /** 这些料里的金属全还原出来还缺的木炭，按整块算，mol。铁不算：炼铜不要它还原。 */
    public static double reductantRoom(Mixture charge) {
        double held = charge.amountOf(TRTRSubstances.CARBON);
        double plenty = held + 10 * charge.totalMoles();
        Mixture hot = charge.filter(substance -> substance != TRTRSubstances.HEMATITE).atTemperature(REDUCING_K)
                .plus(TRTRSubstances.CARBON, plenty - held);
        double wanted = plenty - REACTIONS.settle(hot).amountOf(TRTRSubstances.CARBON) - held;
        double piece = CharcoalHeap.CHARCOAL_PIECE_MOL;
        return wanted <= 1e-6 ? 0 : Math.ceil(wanted / piece - 1e-6) * piece;
    }

    /** 铲出来的料分成几块。 */
    public static int lumps(Mixture removed) {
        return Math.max(1, (int) Math.ceil(removed.totalMoles() / LUMP_MOL - 1e-9));
    }

    /** 在给定温度下待一秒（炉子自己走步时由模型做同一件事）：开盖则进空气；反应求解到稳态；排走气体。 */
    public void step(double temperatureK, boolean lidOpen) {
        furnace.react(FurnaceParams.crucibleFurnace(), temperatureK, lidOpen);
        noteMelt(temperatureK);
    }

    public Mixture metal() {
        return contents().filter(METAL_PHASE::contains);
    }

    public Mixture slag() {
        return contents().filter(substance -> !METAL_PHASE.contains(substance) && substance != TRTRSubstances.CARBON);
    }

    public double carbon() {
        return contents().amountOf(TRTRSubstances.CARBON);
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
        fused = 0;
        return furnace.dump();
    }

    private void remove(Mixture part) {
        fused = Math.max(0, onceMolten() - part.filter(METAL_PHASE::contains).totalMoles());
        Mixture out = contents();
        for (var entry : part.asMap().entrySet()) {
            out = out.plus(entry.getKey(), -entry.getValue());
        }
        furnace.setContents(out);
    }
}
