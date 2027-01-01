package com.trtr.process.geo;

import java.util.List;
import java.util.Locale;

import com.trtr.chem.Heat;
import com.trtr.chem.Mixture;
import com.trtr.process.Ores;

/**
 * 矿石方块按矿物组合登记（docs/015 矿石的数据表示）。每种组合给出中品位的成分（mol/块），
 * 贫、富两档按同一规则缩放：矿石矿物 ×0.6 / ×1.4，脉石 ×4/3 / ×2/3，伴生杂质不变。
 */
public enum OreType {
    MALACHITE("trtr:malachite_ore", true, ore("malachite", 5), minor("hematite", 0.4), gangue("silica", 12)),
    /**
     * 硫化铜矿带一点贵金属（docs/016 电化学：比铜惰性的 Ag、Au、Pt 落入阳极泥）：每块矿银百分之几 mol、金和铂千分之几 mol。
     * 真实矿石里少得多；这里取成分表记得住的最小量级（0.001 mol），重选、焙烧、熔炼、精炼一路都跟着铜走。
     */
    CHALCOCITE("minecraft:copper_ore", true, ore("chalcocite", 4), minor("troilite", 1.5),
            minor("silver", 0.03), minor("gold", 0.002), minor("platinum", 0.002), minor("copper_selenide", 0.02), gangue("silica", 10)),
    CHALCOPYRITE("trtr:chalcopyrite_ore", true, ore("chalcopyrite", 6), minor("pyrite", 3),
            minor("silver", 0.02), minor("gold", 0.003), minor("platinum", 0.002), minor("copper_selenide", 0.02), gangue("silica", 10)),
    CASSITERITE_QUARTZ("trtr:cassiterite_quartz_ore", true, ore("cassiterite", 2), minor("wolframite", 0.3), gangue("silica", 20)),
    /** 表里的 P 0.05 按 P4 记 0.0125。 */
    HEMATITE("minecraft:iron_ore", true, ore("hematite", 9), minor("phosphorus", 0.0125), gangue("silica", 6)),
    BOG_IRON("trtr:bog_iron", false, ore("goethite", 10), minor("phosphorus", 0.0375), gangue("silica", 5)),
    GOSSAN("trtr:gossan", false, ore("goethite", 7), ore("malachite", 0.3), minor("arsenic", 0.05), gangue("silica", 8)),
    MAGNETITE("trtr:magnetite_ore", true, ore("magnetite", 6), minor("chalcopyrite", 0.3), minor("coulsonite", 0.05), gangue("silica", 5)),
    BANDED_IRON("trtr:banded_iron", true, ore("hematite", 4.5), ore("magnetite", 1), gangue("silica", 14)),
    SIDERITE("trtr:siderite_ore", true, ore("siderite", 8), minor("pyrolusite", 0.3), gangue("silica", 5)),
    GALENA("trtr:galena_ore", true, ore("galena", 8), minor("sphalerite", 3), minor("silver", 0.02), gangue("calcium_carbonate", 6)),
    /** 闪锌矿的晶格里顶着锌的位置，藏着锗、铟、镓：真实的精矿里锗最多到千分之三，这里取这个上限，铟、镓按成分表记得住的最小量级。 */
    SPHALERITE("trtr:sphalerite_ore", true, ore("sphalerite", 7), minor("galena", 1), minor("germanium_sulfide", 0.02),
            minor("indium_sulfide", 0.004), minor("gallium_sulfide", 0.004), gangue("calcium_carbonate", 6)),
    SMITHSONITE("trtr:smithsonite_ore", true, ore("smithsonite", 6), minor("goethite", 1), gangue("calcium_carbonate", 6)),
    SILVER("trtr:silver_ore", true, ore("acanthite", 0.8), ore("silver", 0.4), minor("galena", 1), gangue("silica", 14)),
    GOLD_QUARTZ("minecraft:gold_ore", true, ore("gold", 0.05), minor("pyrite", 0.5), gangue("silica", 22)),
    PYROLUSITE("trtr:pyrolusite_ore", true, ore("pyrolusite", 7), minor("goethite", 2), gangue("silica", 8)),
    CHROMITE("trtr:chromite_ore", true, ore("chromite", 5), gangue("silica", 10)),
    CINNABAR("trtr:cinnabar_ore", true, ore("cinnabar", 4), gangue("silica", 12)),
    PYRITE("trtr:pyrite_ore", false, ore("pyrite", 8), gangue("silica", 8)),
    SULFUR("trtr:sulfur_ore", false, ore("sulfur", 10), minor("gypsum", 3), gangue("silica", 3)),
    FLUORITE("trtr:fluorite_ore", false, ore("fluorite", 8), gangue("calcium_carbonate", 6)),
    BARITE("trtr:barite_ore", false, ore("barite", 8), gangue("calcium_carbonate", 5)),
    SYLVITE("trtr:sylvite_ore", false, ore("sylvite", 12), minor("sodium_chloride", 12)),
    BAUXITE("trtr:bauxite", false, ore("gibbsite", 12), minor("hematite", 2), minor("kaolinite", 1), gangue("silica", 2)),
    PHOSPHORITE("trtr:phosphorite", false, ore("tricalcium_phosphate", 5), gangue("calcium_carbonate", 5), gangue("silica", 4)),
    GRAPHITE("trtr:graphite_ore", false, ore("graphite", 12), gangue("silica", 10)),
    // —— docs/015 化工矿物表里后补的几种——
    /** 硝土：溶洞地面、干旱区崖壁下的天然硝，量少；主要是硝酸钙，带一点现成的硝石。 */
    NITRE_EARTH("trtr:nitre_earth", false, ore("calcium_nitrate", 2), minor("potassium_nitrate", 0.5), gangue("silica", 12)),
    /** 明矾石：火山岩蚀变带；焙烧后水浸出明矾。 */
    ALUNITE("trtr:alunite_ore", false, ore("alunite", 4), gangue("silica", 10)),
    /** 冰晶石：花岗伟晶岩里极罕见的块体，几乎是纯的，可直接进铝电解槽。 */
    CRYOLITE("trtr:cryolite_ore", false, ore("cryolite", 12), gangue("silica", 2)),
    /** 白钨矿：矽卡岩。 */
    SCHEELITE("trtr:scheelite_ore", false, ore("scheelite", 3), minor("magnetite", 0.5), gangue("calcium_carbonate", 8), gangue("silica", 6)),
    /** 辉钼矿：斑岩铜矿深部的石英细脉里，铅灰色的软片，常带一点黄铜矿。 */
    MOLYBDENITE("trtr:molybdenite_ore", false, ore("molybdenite", 1.5), minor("chalcopyrite", 0.5), gangue("silica", 14)),
    /** 红土型镍矿（硅镁镍矿）：热带风化壳。 */
    GARNIERITE("trtr:garnierite_ore", false, ore("garnierite", 1.5), minor("goethite", 4), gangue("silica", 6)),
    /** 硫化型镍矿（镍黄铁矿）：辉长岩里，常伴黄铜矿。 */
    PENTLANDITE("trtr:pentlandite_ore", false, ore("pentlandite", 0.4), minor("troilite", 4), minor("chalcopyrite", 0.5), gangue("silica", 8)),
    /** 盐湖结壳，按湖而异：天然碱、硼砂、芒硝。 */
    NATRON("trtr:natron_crust", false, ore("sodium_carbonate", 10), minor("sodium_chloride", 3), gangue("silica", 2)),
    BORAX("trtr:borax_crust", false, ore("borax", 4), minor("sodium_chloride", 3), gangue("silica", 3)),
    MIRABILITE("trtr:mirabilite_crust", false, ore("sodium_sulfate", 10), minor("sodium_chloride", 2), gangue("silica", 2)),
    /**
     * 蓝铜矿（docs/015 铜脉氧化带）：和孔雀石同是碱式碳酸铜，含铜更高（每 mol 三个铜）、一块里带点孔雀石。
     * 窑里同样烧黑成氧化铜，坩埚里同样被炭还原。
     */
    AZURITE("trtr:azurite_ore", true, ore("azurite", 3.5), minor("malachite", 0.5), minor("hematite", 0.3), gangue("silica", 12)),
    /** 沥青铀矿：花岗岩里的热液脉，跟着黄铁矿、方铅矿（铅有一部分就是铀变的）。镭随钡留着，见 process.RadiationRules。 */
    PITCHBLENDE("trtr:pitchblende_ore", true, ore("pitchblende", 1.5), ore("radium_barite", 0.1), minor("pyrite", 1), minor("galena", 0.3), gangue("silica", 16)),
    /** 钾钒铀矿：砂岩里氧化带的黄粉，铀少，带着钒。 */
    CARNOTITE("trtr:carnotite_ore", true, ore("carnotite", 0.75), ore("radium_barite", 0.033), minor("goethite", 1), gangue("silica", 18));

    public enum Role { ORE, MINOR, GANGUE }

    public record Component(String substance, double mol, Role role) {}

    private static final double[] ORE_FACTOR = {0.6, 1.0, 1.4};
    private static final double[] GANGUE_FACTOR = {4.0 / 3.0, 1.0, 2.0 / 3.0};

    private final String block;
    private final boolean graded;
    private final List<Component> components;

    OreType(String block, boolean graded, Component... components) {
        this.block = block;
        this.graded = graded;
        this.components = List.of(components);
    }

    public String key() {
        return name().toLowerCase(Locale.ROOT);
    }

    /** 承载这种组合的方块 id（三种复用原版矿石方块）。 */
    public String block() {
        return block;
    }

    /** 方块是否带贫、中、富三档品位状态。 */
    public boolean graded() {
        return graded;
    }

    public List<Component> components() {
        return components;
    }

    /** 敲样时报出的矿物：成分表里的第一种矿石矿物。 */
    public String mineral() {
        return components.getFirst().substance();
    }

    public double mediumMol(String substance) {
        return components.stream().filter(c -> c.substance().equals(substance)).mapToDouble(Component::mol).sum();
    }

    /** 一块矿石掉落的矿块成分。不分品位的组合忽略 grade。 */
    public Mixture composition(Ores.Grade grade) {
        return sample(graded ? grade : Ores.Grade.MEDIUM);
    }

    /** 这种矿贫、中、富各该是什么样，不分品位的也给：看一块矿算哪一档时拿来比（{@link com.trtr.process.OreLooks}）。 */
    public Mixture sample(Ores.Grade grade) {
        if (this == MALACHITE) {
            return Ores.malachite(grade); // 与 M2 的既有数值保持同一来源
        }
        int index = grade.ordinal();
        Mixture mixture = Mixture.empty(Heat.AMBIENT_K);
        for (Component component : components) {
            double factor = switch (component.role()) {
                case ORE -> ORE_FACTOR[index];
                case GANGUE -> GANGUE_FACTOR[index];
                case MINOR -> 1.0;
            };
            mixture = mixture.plus(GeoSubstances.get(component.substance()), component.mol() * factor);
        }
        return mixture;
    }

    public static OreType ofBlock(String blockId) {
        String id = blockId.replace("minecraft:deepslate_", "minecraft:");
        for (OreType type : values()) {
            if (type.block.equals(id)) return type;
        }
        return null;
    }

    public static OreType byKey(String key) {
        for (OreType type : values()) {
            if (type.key().equals(key)) return type;
        }
        return null;
    }

    private static Component ore(String substance, double mol) {
        return new Component(substance, mol, Role.ORE);
    }

    private static Component minor(String substance, double mol) {
        return new Component(substance, mol, Role.MINOR);
    }

    private static Component gangue(String substance, double mol) {
        return new Component(substance, mol, Role.GANGUE);
    }
}
