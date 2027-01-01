package com.trtr.process;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 庄稼、秸秆、种子和粪这些活的东西里有多少氮磷钾。键是物品 id，数是一件的。
 *
 * <p>一件多重：一格田是 1 m²，收一件小麦 0.27 kg 合每公顷 2.7 吨，是施足肥的旱地麦；三件磨成的面正好烤一个一公斤上下的面包。
 * 别的作物按一格田一季的掉落数和同样中上的单产倒推。成分取鲜重百分数：粮食、油料、豆类用国际植物营养研究所（IPNI）
 * 和俄亥俄、南达科他州立大学推广站的收获带走量表，蔬菜瓜果用美国农业部食物成分表（蛋白质 ÷ 6.25 得氮）。
 */
public final class PlantMatter {
    /** @param dry 干物质占鲜重的比例：牲口吃多少按干的算，一筐萝卜大半是水。 */
    public record Matter(double kg, double dry, Nutrients nutrients) {
        public double dryKg() {
            return kg * dry;
        }
    }

    private static final Map<String, Matter> TABLE = new ConcurrentHashMap<>();

    static {
        // 粮食
        put("minecraft:wheat", 0.27, 0.87, 1.9, 0.35, 0.4);
        put("trtr:threshed_grain", 0.27, 0.87, 1.9, 0.35, 0.4);
        put("trtr:barley", 0.17, 0.87, 1.7, 0.35, 0.5);
        put("trtr:millet", 0.17, 0.87, 1.8, 0.3, 0.35);
        put("trtr:rice", 0.12, 0.86, 1.2, 0.27, 0.3);
        // 磨出来的：全麦粉就是磨碎的麦粒；筛出的三段一件也是一件麦子那么重，成分按 Milling 的分配从麦粒算，加起来正好是一粒麦子。
        put(Milling.MEAL, 0.27, 0.87, 1.9, 0.35, 0.4);
        for (Milling.Fraction fraction : Milling.Fraction.values()) {
            put(fraction.item(), 0.27, 0.87, 1.9 * fraction.nTimes(), 0.35 * fraction.pTimes(), 0.4 * fraction.kTimes());
        }
        // 酿：两件大麦和一升水出两瓶酒、一份酒糟、一团酵母；氮磷钾大半留在酒糟里，酵母带走一份，酒里只有一点。
        brewed("trtr:ale", 0.5, 0.07, 2, 0.1, 0.2, 0.3);
        brewed("trtr:yeast", 0.05, 0.2, 1, 0.14, 0.1, 0.05);
        brewed("trtr:spent_grain", 0.3, 0.25, 1, 0.76, 0.7, 0.65);
        // 奶酪：四桶奶做一块，酪蛋白和脂肪进奶酪，乳糖和大半的钾随乳清走（干酪一成的出品率）。
        curdled("trtr:cheese", 0.4, 0.6, 0.75, 0.6, 0.15);
        curdled("trtr:whey", 3.6, 0.065, 0.25, 0.4, 0.85);
        // 豆和油料
        put("trtr:bean", 0.1, 0.87, 3.8, 0.45, 1.3);
        put("trtr:rapeseed", 0.08, 0.92, 3.3, 0.65, 0.8);
        put("trtr:sesame", 0.05, 0.95, 3.0, 0.6, 0.5);
        // 块根、蔬菜、瓜
        put("minecraft:carrot", 0.2, 0.12, 0.15, 0.035, 0.32);
        put("minecraft:potato", 0.25, 0.21, 0.32, 0.057, 0.42);
        put("minecraft:poisonous_potato", 0.25, 0.21, 0.32, 0.057, 0.42);
        put("minecraft:beetroot", 0.5, 0.13, 0.26, 0.04, 0.33);
        put("trtr:sugar_beet", 0.6, 0.23, 0.2, 0.04, 0.2);
        put("trtr:wild_root", 0.2, 0.2, 0.25, 0.04, 0.35);
        put("minecraft:pumpkin", 3, 0.08, 0.16, 0.044, 0.34);
        put("minecraft:melon_slice", 0.5, 0.09, 0.1, 0.011, 0.11);
        put("minecraft:melon", 4.5, 0.09, 0.1, 0.011, 0.11);
        put("trtr:gourd", 1.5, 0.05, 0.1, 0.013, 0.15);
        put("minecraft:sugar_cane", 0.8, 0.3, 0.08, 0.01, 0.12);
        // 种子
        put("minecraft:wheat_seeds", 0.02, 0.87, 1.9, 0.35, 0.4);
        put("minecraft:beetroot_seeds", 0.01, 0.9, 2, 0.4, 0.9);
        put("minecraft:pumpkin_seeds", 0.005, 0.95, 4.8, 1.2, 0.8);
        put("minecraft:melon_seeds", 0.005, 0.95, 4.5, 0.75, 0.65);
        put("trtr:gourd_seeds", 0.005, 0.95, 4.5, 0.9, 0.7);
        put("trtr:flax_seeds", 0.02, 0.93, 2.9, 0.64, 0.8);
        put("trtr:hemp_seeds", 0.02, 0.93, 3.8, 1.1, 0.9);
        put("trtr:cotton_seeds", 0.04, 0.92, 3.5, 0.6, 1.1);
        put("trtr:kok_saghyz_seeds", 0.003, 0.92, 3, 0.6, 0.8);
        // 秸秆、纤维、干草
        put("trtr:plant_fiber", 0.1, 0.87, 0.7, 0.08, 1.1);
        put("trtr:flax_fiber", 0.05, 0.9, 0.5, 0.06, 0.6);
        put("trtr:hemp_fiber", 0.1, 0.9, 0.6, 0.08, 0.8);
        put("trtr:cotton_fiber", 0.05, 0.93, 0.2, 0.03, 0.5);
        put("trtr:rubber_root", 0.1, 0.25, 0.4, 0.07, 0.6);
        put("minecraft:hay_block", 2.43, 0.87, 1.9, 0.35, 0.4); // 九件小麦捆成的
        put("trtr:hay_bale", 0.9, 0.87, 0.7, 0.08, 1.1); // 九件割来的草捆成的
        put("trtr:mouldy_hay", 0.9, 0.87, 0.7, 0.08, 1.1); // 霉掉的是牲口肯吃的那部分，养分还在
        // 粪土：粪在 DUNG，这里是别的
        put("trtr:compost", 0.5, 0.5, 1.4, 0.19, 1.2);
        put("trtr:guano", 0.15, 0.8, 9, 4, 1.5);
        put("trtr:river_mud", 2, 0.5, 0.15, 0.016, 0.02);
    }

    /** 两件大麦里有几份落在这样东西上，一缸出 count 件。 */
    private static void brewed(String item, double kg, double dry, int count, double n, double p, double k) {
        TABLE.put(item, new Matter(kg, dry, TABLE.get("trtr:barley").nutrients().times(2).scaled(n, p, k).times(1.0 / count)));
    }

    /** 四桶奶（{@link Grazing#MILK}）里有几份落在这样东西上，一缸一件。 */
    private static void curdled(String item, double kg, double dry, double n, double p, double k) {
        TABLE.put(item, new Matter(kg, dry, Grazing.MILK.times(4).scaled(n, p, k)));
    }

    private static void put(String item, double kg, double dry, double n, double p, double k) {
        TABLE.put(item, new Matter(kg, dry, Nutrients.ofMass(kg, n, p, k)));
    }

    /** 扩展点：别的模块登记自己的作物和饲料。百分数都按鲜重。 */
    public static void register(String item, double kg, double dry, double nPercent, double pPercent, double kPercent) {
        put(item, kg, dry, nPercent, pPercent, kPercent);
    }

    /** 没有登记的返回 null。 */
    public static Matter of(String item) {
        return TABLE.get(item);
    }

    // ---- 粪

    /** 一件粪里的氮，mol：硝田两件粪沤出两份 Ca(NO3)2 共 4 mol 氮，合五公斤上下的鲜粪（含氮 0.5%）。 */
    public static final double DUNG_N = 2;
    /** 没有记录的粪（旧存档的、买来的、垃圾堆里捡的）：吃草料的牛的鲜粪，氮、磷、钾的重量比 5 : 1 : 5。 */
    public static final Nutrients DUNG = new Nutrients(DUNG_N, 0.18, 0.7);
    /** 磷、钾按这么细分档，喂法不变的圈一直出同一种粪，叠得起来；不够一档的零头留在槽里。 */
    public static final double DUNG_P_STEP = 0.02;
    public static final double DUNG_K_STEP = 0.1;
    public static final double DUNG_KG = 5.6;

    /** 攒下的这些够起几件粪。 */
    public static int dungItems(Nutrients pool) {
        return (int) Math.floor(pool.n() / DUNG_N + 1e-9);
    }

    /** 这会儿起出来的每一件里有什么；磷、钾随吃进去的料变。 */
    public static Nutrients dungEach(Nutrients pool) {
        double items = pool.n() / DUNG_N;
        return items <= 0 ? NONE : new Nutrients(DUNG_N, step(pool.p() / items, DUNG_P_STEP), step(pool.k() / items, DUNG_K_STEP));
    }

    private static final Nutrients NONE = Nutrients.NONE;

    private static double step(double amount, double size) {
        return Math.round(Math.floor(amount / size + 1e-9) * size * 1000) / 1000.0;
    }

    // ---- 牲口吃多少

    /**
     * 一头牛一个游戏日吃多少干料，kg。真牛一天吃十来公斤；一天只有二十分钟，按比例压到 2 kg，正好一捆干草喂一头牛一天
     * （为玩而定）。
     */
    public static final double COW_FEED_KG = 2;
    /** 牛的身量，m³（0.9 × 0.9 × 1.4）。 */
    private static final double COW_VOLUME = 0.9 * 0.9 * 1.4;

    /** 身量这么大的牲口一天吃多少干料，kg：吃多少跟体重的 3/4 次方走（Kleiber 1932），所以鸡不顶一头牛。 */
    public static double feedPerDay(double volume) {
        return COW_FEED_KG * Math.pow(volume / COW_VOLUME, 0.75);
    }

    private PlantMatter() {}
}
