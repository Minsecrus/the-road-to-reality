package com.trtr.process;

import com.trtr.chem.Element;
import com.trtr.chem.IronProperties;
import com.trtr.chem.Mixture;

/**
 * 废钢带进炉里的杂质（docs/014 废钢）。纯数值，只读成分。
 *
 * <pre>
 * 去得掉   硅、锰、铝、铬、钒    比铁更抢氧，烧成氧化物进渣：合金废钢进平炉，值钱的铬白白烧掉
 *          锌                    1180 K 就沸腾，变成白烟跑了
 *          磷、碳                碱性渣、氧
 * 去不掉   铜、锡、镍、钼、钨    不如铁抢氧，留在钢里；下一炉的废钢里有它，再下一炉还有，越积越多，只能拿干净的生铁冲淡
 * </pre>
 *
 * 铜和锡的害处在烧红的时候：铁先生锈剥掉，留下的铜挤在皮底下，过一千一百摄氏度就化了，钻进晶界，一锤、一轧就裂，叫红脆。
 * 锡让铜更容易化，顶好几倍的铜；镍让铜重新溶回铁里，压得住。冷着用、浇成铸件用，铜不碍事。
 */
public final class Residuals {
    /** 铜到这么多（重量 %）还轧得好；锡一份顶六份铜；镍一份抵一份铜。都是钢厂常用的“铜当量”限度。 */
    private static final double TOLERATED = 0.35, TIN_AS_COPPER = 6;
    /** 每超出 1%，热着挨一下裂的机会。 */
    private static final double CRACKS = 0.8;

    /** 铜当量超出了多少，重量 %；不超返回 0。 */
    public static double copperExcess(Mixture steel) {
        return Math.max(0, IronProperties.metalWeightPercent(steel, Element.CU) + TIN_AS_COPPER * IronProperties.metalWeightPercent(steel, Element.SN)
                - TOLERATED - IronProperties.metalWeightPercent(steel, Element.NI));
    }

    /** 烧红了每挨一锤、每轧一道裂开的机会：硫化铁的一份（锰管得住），铜锡的一份（镍管得住）。 */
    public static double redShort(Mixture steel) {
        return Math.min(1, IronProperties.hotShortness(IronProperties.metalWeightPercent(steel, Element.S), IronProperties.metalWeightPercent(steel, Element.MN))
                + CRACKS * copperExcess(steel));
    }

    // ---- 磁铁

    public enum Pull {
        NONE, WEAK, STRONG;

        public String key() {
            return name().toLowerCase(java.util.Locale.ROOT);
        }
    }

    /**
     * 磁铁吸不吸。铁和钢吸得牢；锰过一成、铬镍都多的是奥氏体，一点不吸；镍吸；铜、锡、铅、铝不吸。
     * 铁里裹着别的金属（带铜套的、镀厚了的），吸力看铁占几成。
     */
    public static Pull pull(Mixture metal) {
        Mixture solid = IronProperties.metalPart(metal);
        double iron = solid.weightPercent(Element.FE), nickel = solid.weightPercent(Element.NI), chromium = solid.weightPercent(Element.CR);
        boolean austenite = solid.weightPercent(Element.MN) >= 10 || nickel >= 8 && chromium >= 13 || nickel >= 25 && iron >= 50;
        double magnetic = austenite ? 0 : iron + (iron < 50 && nickel >= 50 ? nickel : 0);
        return magnetic >= 70 ? Pull.STRONG : magnetic >= 20 ? Pull.WEAK : Pull.NONE;
    }

    // ---- 火花

    /** 主火花长什么样：碳烧起来爆成分叉，碳越多分叉越密。 */
    public enum Stream {
        /** 没有火花：铜、铅、铝。 */
        NONE(0),
        /** 长、草黄，几乎不分叉：熟铁、很软的钢。 */
        SMOOTH(0xFFD88A),
        /** 长而白，疏疏几个分叉。 */
        FORKED(0xFFF0C0),
        /** 分叉又多又密，满把星。 */
        BURSTING(0xFFFFE8),
        /** 短、暗红，末了一团细星：生铁。 */
        CAST(0xE06028);

        public final int color;

        Stream(int color) {
            this.color = color;
        }

        public String key() {
            return name().toLowerCase(java.util.Locale.ROOT);
        }
    }

    /** 合金元素各有各的记号（打火花手册）；最后那个数是看得出来的最少重量 %。铜、锡、磷在火花里看不出。 */
    public enum Sign {
        /** 暗红、断断续续，火花少得多。 */
        TUNGSTEN(Element.W, 2),
        /** 短，橙黄。 */
        CHROMIUM(Element.CR, 1),
        /** 线上有白亮的小方块。 */
        NICKEL(Element.NI, 1),
        /** 分叉像扇子张开，特别亮。 */
        MANGANESE(Element.MN, 1.5),
        /** 线尾断开一个橙色的箭头。 */
        MOLYBDENUM(Element.MO, 0.2),
        /** 线尾一闪就没，没有分叉。 */
        SILICON(Element.SI, 1.5);

        private final Element element;
        private final double least;

        Sign(Element element, double least) {
            this.element = element;
            this.least = least;
        }

        public boolean in(Mixture metal) {
            return IronProperties.metalWeightPercent(metal, element) >= least - 1e-9;
        }

        public String key() {
            return name().toLowerCase(java.util.Locale.ROOT);
        }
    }

    public static Stream stream(Mixture metal) {
        if (IronProperties.metalWeightPercent(metal, Element.FE) < 50) return Stream.NONE;
        double carbon = IronProperties.carbonPercent(metal);
        return carbon >= 2 ? Stream.CAST : carbon >= 0.45 ? Stream.BURSTING : carbon >= 0.12 ? Stream.FORKED : Stream.SMOOTH;
    }

    private Residuals() {}
}
