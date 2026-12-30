package com.trtr.process;

import static com.trtr.process.SoilRules.Level.HIGH;
import static com.trtr.process.SoilRules.Level.LOW;
import static com.trtr.process.SoilRules.Level.MEDIUM;
import static com.trtr.process.SoilRules.Level.NEGATIVE;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import com.trtr.process.SoilRules.Needs;

/** 作物需求表（docs/020 第三节 作物）。键是作物方块的注册 id。后续迁移为数据（023 crop）。 */
public final class CropNeeds {
    /** 原版其余作物：中/中/中，pH 6～7。 */
    public static final Needs DEFAULT = SoilRules.needs(MEDIUM, MEDIUM, MEDIUM, 6, 7);

    /** 甘蔗按节结算：收一节带走的约是一茬麦子的三分之一；耗氮、耗钾。 */
    public static final Needs SUGAR_CANE = new Needs(50, 25, 40, 5, 2, 4, 5, 8);

    private static final Map<String, Needs> TABLE = new ConcurrentHashMap<>();

    static {
        register("minecraft:wheat", SoilRules.needs(MEDIUM, MEDIUM, LOW, 6, 7.5));
        register("trtr:barley", SoilRules.needs(LOW, LOW, LOW, 5.5, 8));
        register("trtr:bean", SoilRules.needs(NEGATIVE, MEDIUM, MEDIUM, 6, 7.5));
        register("trtr:flax", SoilRules.needs(MEDIUM, LOW, MEDIUM, 6, 7));
        register("trtr:hemp", SoilRules.needs(HIGH, MEDIUM, MEDIUM, 6, 7.5));
        register("trtr:gourd", SoilRules.needs(MEDIUM, MEDIUM, MEDIUM, 6, 7));
        register("trtr:cotton", SoilRules.needs(MEDIUM, MEDIUM, HIGH, 6, 8));
        register("trtr:rice", SoilRules.needs(MEDIUM, MEDIUM, MEDIUM, 5, 7));
        register("trtr:rapeseed", SoilRules.needs(HIGH, MEDIUM, LOW, 6, 7.5));
        register("minecraft:beetroots", SoilRules.needs(HIGH, MEDIUM, HIGH, 6.5, 8));
        register("trtr:gourd_vine", SoilRules.needs(MEDIUM, MEDIUM, MEDIUM, 6, 7));
        register("trtr:millet", SoilRules.needs(LOW, LOW, LOW, 5.5, 8));
        register("trtr:sesame", SoilRules.needs(HIGH, MEDIUM, LOW, 6, 7.5));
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
