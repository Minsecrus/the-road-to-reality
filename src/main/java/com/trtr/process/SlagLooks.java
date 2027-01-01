package com.trtr.process;

import java.util.EnumSet;
import java.util.Map;
import java.util.Set;

import com.trtr.chem.Element;
import com.trtr.chem.Mixture;
import com.trtr.chem.Substance;
import com.trtr.chem.TRTRSubstances;

/**
 * 从炉里扒出来的料（trtr:slag）看上去是什么：化成一块的渣，还是没化开的散料，里面有没有金属粒。
 * 坩埚没化开时铲出来的整锅料和真正的渣是同一件物品，差别只在成分里，所以按成分认，旧存档里的也认得出。
 */
public final class SlagLooks {
    /** 顺序与物品模型属性 trtr:slag 的取值一致（序号 / 4）。 */
    public enum Kind {
        /** 干净的渣：一整块玻璃质。 */
        CLEAN,
        /** 渣里裹着金属粒：可以回炉。 */
        PRILLS,
        /** 金属已经还原出来，但没化开、没汇成液：散料里满是亮粒。缺的是火。 */
        UNMELTED,
        /** 矿还没还原：一堆发黑（还没烧到分解的仍是矿的颜色）的散料。缺的是炭。 */
        UNREDUCED
    }

    /** body 染渣体或料粒，specks 染金属粒或脉石粒，都是 0xRRGGBB。 */
    public record Look(Kind kind, int body, int specks) {}

    /** 裹渣最多这么多倍于扒渣的夹带量；比这还多，就不是倒剩的，是没化开的。 */
    private static final double MORE_THAN_ENTRAINED = 2 * Crucible.ENTRAINMENT;
    /** 奥地利 Prigglitz 青铜时代晚期的板状渣平均含铜 0.59%（Haubner 2023）。炼得干净的渣在这以下；2% 是我们选的界线，没有查到通用的范围。 */
    private static final double PRILLS_MASS = 0.02;
    /** 溶在渣里的一点金属氧化物看不出来。 */
    private static final double DISSOLVED_MASS = 0.05;
    /** 渣里总有几成铁的氧化物；占到一半以上，这一炉就是没炼的铁矿。 */
    private static final double IRON_ORE_MASS = 0.5;

    /** 木炭在炉里还原得了、炼铜炼锡炼铅时要的就是它的金属。铁另算。 */
    private static final Set<Element> SMELTED = EnumSet.of(Element.CU, Element.SN, Element.PB, Element.ZN, Element.NI, Element.CO,
            Element.AG, Element.AS);

    /** 渣的本色：硅酸铁的玻璃，近黑。 */
    private static final int GLASS = 0x4e4c52;
    private static final Look UNKNOWN = new Look(Kind.CLEAN, GLASS, 0xffffff);

    public static Look of(Mixture dug) {
        if (dug.isEmpty()) return UNKNOWN;
        Mixture metal = dug.filter(Crucible::isMetalPhase);
        Mixture rest = dug.filter(substance -> !Crucible.isMetalPhase(substance) && substance != TRTRSubstances.CARBON);
        Mixture ore = rest.filter(SlagLooks::unreduced);
        Mixture iron = rest.filter(SlagLooks::ironOxide);
        boolean raw = ore.totalMoles() >= metal.totalMoles() && ore.totalMass() > DISSOLVED_MASS * rest.totalMass();
        if (raw || iron.totalMass() > IRON_ORE_MASS * rest.totalMass()) {
            Mixture black = raw ? ore : iron;
            return new Look(Kind.UNREDUCED, ProductForm.tintOfLoose(black), gangue(rest.filter(substance -> !black.contains(substance)), black));
        }
        boolean loose = metal.totalMoles() > MORE_THAN_ENTRAINED * rest.totalMoles();
        if (!loose && dug.amountOf(TRTRSubstances.CARBON) > DISSOLVED_MASS * dug.totalMoles()) { // 炭还在，没化开过
            return new Look(Kind.UNREDUCED, ProductForm.bright(TRTRSubstances.CARBON.colorTint()), gangue(rest, rest));
        }
        int body = ProductForm.blend(rest.isEmpty() ? GLASS : ProductForm.tintOfLoose(rest), GLASS, 0.7);
        if (!loose && metal.totalMass() <= PRILLS_MASS * dug.totalMass()) return new Look(Kind.CLEAN, body, 0xffffff);
        return new Look(loose ? Kind.UNMELTED : Kind.PRILLS, body, ProductForm.bright(ProductForm.tintOfMetal(metal)));
    }

    /** 熏黑了的脉石粒；没有脉石就和料粒一个颜色。 */
    private static int gangue(Mixture gangue, Mixture otherwise) {
        return ProductForm.blend(ProductForm.tintOfLoose(gangue.isEmpty() ? otherwise : gangue), GLASS, 0.4);
    }

    private static boolean unreduced(Substance substance) {
        Map<Element, Integer> atoms = substance.formula().atoms();
        return atoms.keySet().stream().anyMatch(SMELTED::contains);
    }

    private static boolean ironOxide(Substance substance) {
        return substance.formula().atoms().keySet().equals(Set.of(Element.FE, Element.O));
    }

    private SlagLooks() {}
}
