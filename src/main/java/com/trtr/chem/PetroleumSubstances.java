package com.trtr.chem;

/**
 * 石油模块的物质（docs/039）。原油按七段计：油田气（甲烷到丁烷）、汽油段（辛烷，{@link Oils#OCTANE}）、
 * 煤油段（十二烷）、柴油段（十六烷）、润滑油段（二十烷）、蜡（二十五烷）、沥青；硫以苯并噻吩计，
 * 它的沸点（494 K）紧挨着十二烷（489 K），所以煤油段的硫靠蒸馏分不走，这正是加氢脱硫存在的理由。
 * 熔点、沸点、密度、低热值为 NIST / CRC 手册值；沥青是拟组分，只定分子量和密度。
 */
public final class PetroleumSubstances {
    private static final double NA = Double.NaN;

    // —— 油田气。低热值 kJ/mol（NIST 标准燃烧焓，水按蒸汽）：乙烷 1428.6、丙烷 2043.1、正丁烷 2657.3。
    public static final Substance METHANE = TRTRSubstances.defineIfAbsent("methane", "CH4", 91, 112, 0xd0d8e0, NA);
    public static final Substance ETHANE = TRTRSubstances.defineIfAbsent("ethane", "C2H6", 90, 185, 0xd4dce4, NA);
    public static final Substance PROPANE = TRTRSubstances.defineIfAbsent("propane", "C3H8", 86, 231, 0xccd6e0, NA);
    public static final Substance BUTANE = TRTRSubstances.defineIfAbsent("butane", "C4H10", 135, 273, 0xc4d0dc, NA);
    public static final double ETHANE_JOULES = 1.4286e6;
    public static final double PROPANE_JOULES = 2.0431e6;
    public static final double BUTANE_JOULES = 2.6573e6;

    // —— 裂化气里的烯烃和丁二烯：聚合物工人的原料。乙烯 1323.0、丙烯 1925.7、丁二烯 2409.8 kJ/mol。
    public static final Substance ETHYLENE = TRTRSubstances.defineIfAbsent("ethylene", "C2H4", 104, 169, 0xd8e4d8, NA);
    public static final Substance PROPYLENE = TRTRSubstances.defineIfAbsent("propylene", "C3H6", 88, 226, 0xd0e0d0, NA);
    public static final Substance BUTADIENE = TRTRSubstances.defineIfAbsent("butadiene", "C4H6", 164, 269, 0xc8dcc8, NA);
    public static final double ETHYLENE_JOULES = 1.3230e6;
    public static final double PROPYLENE_JOULES = 1.9257e6;
    public static final double BUTADIENE_JOULES = 2.4098e6;

    // —— 重馏分。二十烷（润滑油段）沸 617 K；二十五烷（蜡）熔 327 K，沸点取外推值。
    /**
     * 润滑油段。LHV 按每个 CH2 约 650 kJ/mol 计 12.44 MJ/mol。别的段都取直链烷烃作代表，这一段只借它的沸点和热值：直链的二十烷 310 K 就凝，
     * 那是蜡；润滑油恰恰是脱掉蜡以后剩下的支链烃和环烷烃，倾点在零下十度上下，所以熔点记 263 K，油壶、管子、油底壳里才是液体。
     */
    public static final Substance ICOSANE = Oils.register(
            TRTRSubstances.defineIfAbsent("icosane", "C20H42", 263, 617, 0xd8c890, 0.789), 12.44e6);
    /** 蜡段：常温下是固体，沉在罐底，刮出来就是石蜡。 */
    public static final Substance PENTACOSANE = Oils.register(
            TRTRSubstances.defineIfAbsent("pentacosane", "C25H52", 327, 674, 0xe8e0c8, 0.801), 15.5e6);
    /** 沥青：拟组分 C50H62（H/C 1.24，约 662 g/mol），不挥发，比水重，软化点当熔点用。 */
    public static final Substance BITUMEN = Oils.register(
            TRTRSubstances.defineIfAbsent("bitumen", "C50H62", 320, NA, 0x14120e, 1.03), 0);

    // —— 硫。苯并噻吩熔 305 K 沸 494 K；加氢后成乙苯（沸 409 K，进汽油段）放出硫化氢。
    public static final Substance BENZOTHIOPHENE = Oils.register(
            TRTRSubstances.defineIfAbsent("benzothiophene", "C8H6S", 305, 494, 0x8a7a4a, 1.15), 0);
    public static final Substance ETHYLBENZENE = Oils.register(
            TRTRSubstances.defineIfAbsent("ethylbenzene", "C8H10", 178, 409, 0xf0e8c0, 0.867), 4.345e6);
    public static final Substance HYDROGEN_SULFIDE =
            TRTRSubstances.defineIfAbsent("hydrogen_sulfide", "H2S", 187, 213, 0xd8dca0, NA);
    /** 硫化氢烧成二氧化硫和水汽：518 kJ/mol。 */
    public static final double HYDROGEN_SULFIDE_JOULES = 0.518e6;

    public static void bootstrap() {}

    private PetroleumSubstances() {}
}
