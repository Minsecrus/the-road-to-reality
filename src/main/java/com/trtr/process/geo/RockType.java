package com.trtr.process.geo;

import java.util.Locale;

/** 岩石（docs/015 岩石表）。硬度是 003 的标尺；原版方块的硬度沿用 RockHardness 的既有规则，这里只作记录。 */
public enum RockType {
    SANDSTONE(RockClass.CLASTIC, "minecraft:sandstone", 2.6),
    RED_SANDSTONE(RockClass.CLASTIC, "minecraft:red_sandstone", 2.6),
    SHALE(RockClass.CLASTIC, "trtr:shale", 2.5),
    CONGLOMERATE(RockClass.CLASTIC, "trtr:conglomerate", 3.5),
    /** 由石灰模块登记，这里只按标签 trtr:rocks/limestone 引用；缺席时该岩性保持原版石头。 */
    LIMESTONE(RockClass.CHEMICAL, "trtr:limestone", 3.0),
    DOLOMITE(RockClass.CHEMICAL, "trtr:dolomite", 3.5),
    ROCK_SALT(RockClass.CHEMICAL, "trtr:rock_salt", 2.0),
    GYPSUM_ROCK(RockClass.CHEMICAL, "trtr:gypsum_rock", 2.0),
    GRANITE(RockClass.PLUTONIC, "minecraft:granite", 7.0),
    DIORITE(RockClass.PLUTONIC, "minecraft:diorite", 4.0),
    GABBRO(RockClass.PLUTONIC, "trtr:gabbro", 6.5),
    ANDESITE(RockClass.VOLCANIC, "minecraft:andesite", 4.0),
    BASALT(RockClass.VOLCANIC, "minecraft:basalt", 3.5),
    TUFF(RockClass.VOLCANIC, "minecraft:tuff", 4.0),
    SLATE(RockClass.METAMORPHIC, "trtr:slate", 3.5),
    SCHIST(RockClass.METAMORPHIC, "trtr:schist", 4.5),
    MARBLE(RockClass.METAMORPHIC, "trtr:marble", 3.5),
    QUARTZITE(RockClass.METAMORPHIC, "trtr:quartzite", 7.0),
    LATERITE(RockClass.WEATHERED, "trtr:laterite", 1.5),
    KAOLIN(RockClass.WEATHERED, "trtr:kaolin", 1.0),
    /**
     * 蛇纹岩（docs/015）：蚀变的超基性岩，铬铁矿和砂铂的围岩，石棉的矿点。成岩上是变质岩，
     * 在世界里以深成岩省的一种出现（块状，上下一种岩石），所以记在深成岩类。
     */
    SERPENTINITE(RockClass.PLUTONIC, "trtr:serpentinite", 4.0);

    public enum RockClass { CLASTIC, CHEMICAL, PLUTONIC, VOLCANIC, METAMORPHIC, WEATHERED }

    private final RockClass rockClass;
    private final String block;
    private final double hardness;

    RockType(RockClass rockClass, String block, double hardness) {
        this.rockClass = rockClass;
        this.block = block;
        this.hardness = hardness;
    }

    public String key() {
        return name().toLowerCase(Locale.ROOT);
    }

    public RockClass rockClass() {
        return rockClass;
    }

    public String block() {
        return block;
    }

    public double hardness() {
        return hardness;
    }

    /** 本模块新增的方块（表里带 * 的，石灰岩除外）。 */
    public boolean isNewBlock() {
        return block.startsWith("trtr:") && this != LIMESTONE;
    }

    public static RockType byKey(String key) {
        for (RockType type : values()) {
            if (type.key().equals(key)) return type;
        }
        return null;
    }
}
