package com.trtr.semiconductor;

import java.util.ArrayList;
import java.util.List;

import com.trtr.chem.Heat;
import com.trtr.chem.Mixture;

/**
 * 一根锗条、硅棒或拉出来的单晶：沿长度分成若干段，每段记着自己的杂质（第 0 段是头）。
 *
 * @param single       整根是不是一个晶粒
 * @param dislocations 每平方厘米的位错数；多晶的晶界按很多位错算
 * @param tested       用探针量过没有：量过的才在提示里写数
 */
public record Crystal(Semiconductor material, List<Trace> cells, boolean single, double dislocations, boolean tested) {
    /** 一根整棒的段数。 */
    public static final int LENGTH = 16;
    /** 一段多少 mol：锗条 1 mol（73 g），硅棒 5 mol（140 g）。 */
    public static final double GERMANIUM_CELL_MOL = 1.0 / LENGTH;
    public static final double SILICON_CELL_MOL = 5.0 / LENGTH;
    /** 多晶：晶界到处都是，等效每平方厘米一千万条位错。 */
    public static final double POLY = 1e7;
    /** 区熔走得慢，晶粒长得大。 */
    public static final double COARSE = 1e5;

    public Crystal {
        cells = List.copyOf(cells);
        dislocations = Trace.rounded(dislocations);
    }

    public static Crystal even(Semiconductor material, Trace trace, int cells) {
        List<Trace> all = new ArrayList<>();
        for (int i = 0; i < cells; i++) all.add(trace);
        return new Crystal(material, all, false, POLY, false);
    }

    public int length() {
        return cells.size();
    }

    public static double cellMol(Semiconductor material) {
        return material == Semiconductor.GERMANIUM ? GERMANIUM_CELL_MOL : SILICON_CELL_MOL;
    }

    /** 一段的体积，cm³。 */
    public static double cellVolume(Semiconductor material) {
        return material.volume(cellMol(material));
    }

    public Trace mean() {
        double[] sum = new double[Dopant.values().length];
        for (Trace cell : cells) for (Dopant dopant : Dopant.values()) sum[dopant.ordinal()] += cell.of(dopant) / cells.size();
        return Trace.of(sum);
    }

    /** 从 from 到 to（不含）的一截。 */
    public Crystal part(int from, int to) {
        return new Crystal(material, cells.subList(from, to), single, dislocations, tested);
    }

    public Crystal asTested() {
        return new Crystal(material, cells, single, dislocations, true);
    }

    /** 哪一头更脏：尾端返回 true。 */
    public boolean dirtierAtTail() {
        double head = dirt(cells.getFirst());
        double tail = dirt(cells.getLast());
        return tail >= head;
    }

    private static double dirt(Trace trace) {
        return trace.donors() + trace.acceptors() + trace.of(Dopant.METAL);
    }

    /** 冶金硅（电弧炉出的）里的杂质：硼十几 ppm、磷几十 ppm、铁铝千分之几（Ceccaroli, Lohne, Handbook of Photovoltaic Science）。 */
    static final Trace METALLURGICAL = Trace.of(Dopant.BORON, 6e17, Dopant.PHOSPHORUS, 1.5e18, Dopant.METAL, 1e20);
    /** 没有蒸馏过、直接还原的粗锗：砷跟着锗一路走来。 */
    static final Trace CRUDE_GERMANIUM = Trace.of(Dopant.ARSENIC, 2e18, Dopant.BORON, 1e14, Dopant.METAL, 5e17);

    public Mixture mixture() {
        return Mixture.of(Heat.AMBIENT_K, material.substance(), length() * cellMol(material));
    }
}
