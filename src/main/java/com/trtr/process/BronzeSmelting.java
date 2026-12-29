package com.trtr.process;

import java.util.ArrayList;
import java.util.List;

import com.trtr.chem.BronzeReactions;
import com.trtr.chem.BronzeSubstances;
import com.trtr.chem.Heat;
import com.trtr.chem.Mixture;
import com.trtr.chem.Reaction;
import com.trtr.chem.ReactionRegistry;
import com.trtr.chem.TRTRReactions;
import com.trtr.chem.TRTRSubstances;

/**
 * 锡与砷铜的工艺规则（docs/012 第六节）：砂锡的淘得率、物料成分、坩埚与陶窑的反应表。纯 Java。
 */
public final class BronzeSmelting {
    /** 筛子对河床沙砾淘洗，每次出一份砂锡的概率。 */
    public static final double PLACER_TIN_CHANCE = 0.04;
    /** 一份砂锡：淘净的锡石，不带脉石。两份配两块木炭正好一锭锡。 */
    public static final double TIN_CONCENTRATE_MOL = 5;
    /** 浇成锡锭要求的锡纯度。 */
    public static final double TIN_INGOT_GRADE_PERCENT = 98.0;
    /** 没有烟囱时毒烟伤人的距离（格）；烟囱够这个高度就把烟带走。 */
    public static final int FUME_RADIUS = 4;
    public static final int SAFE_CHIMNEY = 3;
    private static final double EXCESS_AIR_MOL = 1.0e6;

    private static final ReactionRegistry KILN = TRTRReactions.kilnRegistry().register(BronzeReactions.TENNANTITE_ROASTING);

    /** 扩展点（脚本）：矿石在陶窑里焙烧用的反应表（陶窑的表加砷黝铜矿焙烧）末尾加一条。 */
    public static synchronized void registerKilnReaction(com.trtr.chem.Reaction reaction) {
        KILN.register(reaction);
    }

    /** roll 取 [0, 1) 的均匀随机数。 */
    public static boolean placerFind(double roll) {
        return roll < PLACER_TIN_CHANCE;
    }

    public static Mixture tinConcentrate() {
        return Mixture.of(Heat.AMBIENT_K, BronzeSubstances.CASSITERITE, TIN_CONCENTRATE_MOL);
    }

    /** 砷黝铜矿块（mol/块）：砷黝铜矿与辉铜矿共生。焙烧、还原后铜里留约 3% 的砷。 */
    public static Mixture tennantiteOre() {
        return Mixture.of(Heat.AMBIENT_K, BronzeSubstances.TENNANTITE, 0.5)
                .plus(TRTRSubstances.CHALCOCITE, 1)
                .plus(TRTRSubstances.TROILITE, 1)
                .plus(TRTRSubstances.SILICA, 10);
    }

    public static boolean isArsenical(Mixture charge) {
        return charge.contains(BronzeSubstances.TENNANTITE);
    }

    /** 含砷矿料在窑温下、氧化气氛中的稳态成分（气体已排走）。 */
    public static Mixture roast(Mixture charge, double temperatureK) {
        Mixture hot = charge.atTemperature(temperatureK).plus(TRTRSubstances.OXYGEN, EXCESS_AIR_MOL);
        return KILN.settle(hot).filter(substance -> substance != TRTRSubstances.OXYGEN).withoutGases()
                .atTemperature(Heat.AMBIENT_K);
    }

    /** 这份矿料在该窑温下焙烧会放出的砒霜（mol）。大于零就是在冒毒烟。 */
    public static double arsenicFume(Mixture charge, double temperatureK) {
        if (!isArsenical(charge)) {
            return 0;
        }
        Mixture hot = charge.atTemperature(temperatureK).plus(TRTRSubstances.OXYGEN, EXCESS_AIR_MOL);
        return KILN.settle(hot).amountOf(BronzeSubstances.ARSENIC_TRIOXIDE);
    }

    /** 毒烟是否伤人：有烟，且烟囱不够高。 */
    public static boolean fumesReachPeople(double fumeMol, int chimneyHeight) {
        return fumeMol > 1e-9 && chimneyHeight < SAFE_CHIMNEY;
    }

    /**
     * 在已有的坩埚反应表里按热力学次序插入本模块的反应（016 求解规则 2）：
     * 夺炭 CuO → Cu2O → 砷酸铜 → SnO2 → Fe2O3；夺氧 C → 硫化物 → Fe → Sn → 砷 → Cu。
     */
    public static ReactionRegistry crucibleRegistry(ReactionRegistry base) {
        List<Reaction> order = new ArrayList<>(base.all());
        insertAfter(order, TRTRReactions.CUPROUS_REDUCTION, BronzeReactions.ARSENATE_REDUCTION, BronzeReactions.TIN_REDUCTION);
        insertAfter(order, TRTRReactions.CHALCOCITE_ROASTING, BronzeReactions.TENNANTITE_ROASTING);
        insertAfter(order, TRTRReactions.REFINING_IRON, BronzeReactions.TIN_OXIDATION, BronzeReactions.ARSENIDE_OXIDATION);
        ReactionRegistry registry = new ReactionRegistry();
        order.forEach(registry::register);
        return registry;
    }

    private static void insertAfter(List<Reaction> order, Reaction anchor, Reaction... added) {
        int index = order.indexOf(anchor);
        List<Reaction> fresh = new ArrayList<>();
        for (Reaction reaction : added) {
            if (!order.contains(reaction)) fresh.add(reaction);
        }
        order.addAll(index < 0 ? order.size() : index + 1, fresh);
    }

    private BronzeSmelting() {}
}
