package com.trtr.process;

import com.trtr.chem.Heat;
import com.trtr.chem.Mixture;

/**
 * 出钢以后会怎样：这一炉倒进钢包，和包里原有的混到几度，几秒后凝住；包底下接着连铸机，照它现在的拉速来不来得及拉完，
 * 会不会漏。钢包和连铸机的一秒就是它们自己的那一步（{@link Thermite#ladleSecond}、{@link SteelCasting#pull}）。
 */
public final class LadleTrial {
    /** 包底下那台连铸机：几段夹辊，拉速 m/s，冷却水给得出几成。 */
    public record Caster(int guides, double speed, double water) {}

    /**
     * @param poured  进了包的，mol；left 是包装不下、洒在外面浇成钢条的
     * @param melt    包里一共多少，mol
     * @param kelvin  混好以后几度
     * @param runs    多少秒以后凝在包里（不去动它）；0 是一进包就凝
     * @param casts   连铸机几秒拉完（或者水口冻住）；没有连铸机是 −1
     * @param stuck   水口冻住时还剩在包里的，mol
     * @param strand  坯壳兜不兜得住；没有连铸机是 null
     * @param bars    不连铸，全浇成钢条是几根；heads 是里头几根是空头
     */
    public record Plan(double poured, double left, double melt, double kelvin, int runs, int casts, double stuck, SteelCasting.Strand strand, int bars, int heads) {
        public boolean leaks() {
            return strand == SteelCasting.Strand.THIN || strand == SteelCasting.Strand.LIQUID;
        }
    }

    /** caster 没有就给 null；hasLadle 为假是没放钢包，全浇成钢条。hotTops 是包边搁着保温帽，在包里浇锭锭头就短。 */
    public static Plan plan(Mixture steel, double kelvin, boolean hasLadle, Mixture held, double heldK, boolean hotTops, Caster caster, double ambientK) {
        double total = steel.totalMoles(), poured = hasLadle ? Math.min(total, Math.max(0, Thermite.LADLE_CAPACITY_MOL - held.totalMoles())) : 0;
        int bars = (int) Math.floor(Steelmaking.ironMol(steel) / Steelmaking.INGOT_FE_MOL + 1e-9), heads = SteelCasting.heads(steel, bars, hasLadle && hotTops);
        if (poured <= 0) return new Plan(0, total, hasLadle ? held.totalMoles() : 0, kelvin, 0, -1, 0, null, bars, heads);
        Mixture added = steel.scaled(poured / total), melt = held.plusAll(added);
        double mixed = Thermite.merged(held, heldK, added, kelvin);
        int runs = 0;
        for (double now = mixed; Thermite.molten(melt, now); runs++) now = Thermite.ladleSecond(now, melt.totalMoles(), ambientK);
        int casts = -1;
        double stuck = 0;
        SteelCasting.Strand strand = null;
        if (caster != null) {
            Mixture left = melt;
            double now = mixed;
            strand = SteelCasting.Strand.SOUND;
            for (casts = 0; SteelCasting.feeds(left, now) && caster.speed > 0; casts++) {
                SteelCasting.Pull pull = SteelCasting.pull(left, now, caster.guides, caster.speed, caster.water);
                if (pull.strand().ordinal() > strand.ordinal()) strand = pull.strand();
                if (pull.broke()) break;
                double iron = Steelmaking.ironMol(left);
                left = pull.iron() >= iron - 1e-6 ? Mixture.empty(Heat.AMBIENT_K) : left.scaled(1 - pull.iron() / iron);
                now = Thermite.ladleSecond(now, left.totalMoles(), ambientK);
            }
            stuck = left.totalMoles();
        }
        return new Plan(poured, total - poured, melt.totalMoles(), mixed, runs, casts, stuck, strand, bars, heads);
    }

    private LadleTrial() {}
}
