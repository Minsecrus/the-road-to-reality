package com.trtr.process;

import static com.trtr.process.SoilRules.Level.HIGH;
import static com.trtr.process.SoilRules.Level.LOW;
import static com.trtr.process.SoilRules.Level.MEDIUM;
import static com.trtr.process.SoilRules.Level.NEGATIVE;
import static com.trtr.process.SoilRules.needs;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import com.trtr.process.SoilRules.Needs;

/**
 * 作物需求表（docs/020 第三节 作物）。键是作物方块的注册 id。
 *
 * <p>耐盐（起减的电导率 dS/m、每超出 1 dS/m 减产百分之几）取粮农组织 61 号报告附件一（Tanji、Kielen 2002，
 * 沿用 Maas、Hoffman 1977）。那里只有评级没有数的：芝麻（敏感）、谷子（中等偏敏感）按同级的中间值估计；大麻、橡胶草没有列，
 * 是估计。豆取蚕豆，油菜取芜菁型，葫芦取西葫芦。
 *
 * <p>科：同一科接着种，根上的病越积越多（{@link SoilRules#blight}）。起始生长温度取农学上积温计算通用的下限：
 * 喜凉的 0～5 ℃，喜温的 10 ℃ 上下。
 */
public final class CropNeeds {
    private static final double COOL = 276, WARM = 283;

    /** 原版其余作物：中/中/中，pH 6～7。 */
    public static final Needs DEFAULT = needs(MEDIUM, MEDIUM, MEDIUM, 6, 7);

    /** 甘蔗按节收：耗氮、耗钾。多年生，不算连作。 */
    public static final Needs SUGAR_CANE = new Needs(0.5, 0.25, 0.4, false, 5, 8, 1.7, 5.9, "", WARM);

    private static final Map<String, Needs> TABLE = new ConcurrentHashMap<>();

    static {
        register("minecraft:wheat", needs(MEDIUM, MEDIUM, LOW, 6, 7.5).salt(6, 7.1).kin("cereal", COOL));
        register("trtr:barley", needs(LOW, LOW, LOW, 5.5, 8).salt(8, 5).kin("cereal", COOL - 2));
        register("trtr:millet", needs(LOW, LOW, LOW, 5.5, 8).salt(3, 10).kin("cereal", WARM));
        register("trtr:rice", needs(MEDIUM, MEDIUM, MEDIUM, 5, 7).salt(3, 12).kin("", WARM)); // a flooded paddy drowns the root diseases
        register("trtr:bean", needs(NEGATIVE, MEDIUM, MEDIUM, 6, 7.5).salt(1.6, 9.6).kin("legume", COOL));
        register("trtr:flax", needs(MEDIUM, LOW, MEDIUM, 6, 7).salt(1.7, 12).kin("flax", COOL));
        register("trtr:hemp", needs(HIGH, MEDIUM, MEDIUM, 6, 7.5).salt(3, 10).kin("hemp", COOL));
        register("trtr:cotton", needs(MEDIUM, MEDIUM, HIGH, 6, 8).salt(7.7, 5.2).kin("mallow", WARM));
        register("trtr:rapeseed", needs(HIGH, MEDIUM, LOW, 6, 7.5).salt(9.7, 14).kin("cabbage", COOL));
        register("trtr:sesame", needs(HIGH, MEDIUM, LOW, 6, 7.5).salt(1.5, 12).kin("sesame", WARM));
        register("minecraft:beetroots", needs(HIGH, MEDIUM, HIGH, 6.5, 8).salt(4, 9).kin("beet", COOL));
        register("minecraft:carrots", needs(MEDIUM, MEDIUM, MEDIUM, 6, 7).salt(1, 14).kin("carrot", COOL));
        register("minecraft:potatoes", needs(MEDIUM, MEDIUM, HIGH, 5, 6.8).salt(1.7, 12).kin("nightshade", COOL + 2));
        register("trtr:gourd_vine", needs(MEDIUM, MEDIUM, MEDIUM, 6, 7).salt(4.9, 10.5).kin("gourd", WARM));
        register("minecraft:pumpkin_stem", needs(MEDIUM, MEDIUM, MEDIUM, 6, 7).salt(3.2, 16).kin("gourd", WARM));
        register("minecraft:melon_stem", needs(MEDIUM, MEDIUM, MEDIUM, 6, 7).salt(1, 8.4).kin("gourd", WARM));
        register("trtr:sugar_beet", needs(HIGH, MEDIUM, HIGH, 6.5, 8).salt(7, 5.9).kin("beet", COOL));
    }

    /** 扩展点：别的模块登记自己的作物。 */
    public static void register(String blockId, Needs needs) {
        TABLE.put(blockId, needs);
    }

    public static Needs of(String blockId) {
        return TABLE.getOrDefault(blockId, DEFAULT);
    }

    private CropNeeds() {}
}
