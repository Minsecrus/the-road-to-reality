package com.trtr.process;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import com.trtr.chem.Heat;
import com.trtr.chem.Mixture;
import com.trtr.chem.TRTRSubstances;
import com.trtr.process.geo.GeoMaterials;

/**
 * 一种燃料，全模组只有这一份定义（docs/057 热）：一件的成分、烧的时候要多送几成空气。热值、火焰温度、一件烧多久、
 * 烧出什么气都由这两样算出来（{@link Combustion}）。坩埚炉里和锅炉里烧的是同一块木炭。
 *
 * <p>空气系数是手烧炉排、自然抽风的实际数（1 是刚好够）：木柴和褐煤挥发分多、水多，火苗长，要多送六七成才烧得净；
 * 木炭四成；焦炭块大孔多、烧得透，两成。多送的空气也要加热，所以系数越大火越不热。
 */
public final class FurnaceFuel {
    private static final Map<String, FurnaceFuel> BY_ID = new ConcurrentHashMap<>();

    /**
     * 劈柴块大、缝宽，风嘴吹进去的风有三成没碰着炭就穿过去，反倒把火吹凉。木炭、焦炭碎而密，吹进去的都烧掉。
     * 所以压着风箱烧木柴也化不开铜。
     */
    private static final double WOOD_BLAST_SHARE = 0.7;

    /** 一份木柴 = 2 mol 纤维素当量 = 12 mol C（docs/012 计量约定）。 */
    public static final FurnaceFuel FIREWOOD = register(new FurnaceFuel("firewood", of(TRTRSubstances.CELLULOSE, 2), 1.58, WOOD_BLAST_SHARE));
    /** 刚劈开的湿木柴：同样的木头，另带着水。 */
    public static final FurnaceFuel GREEN_FIREWOOD = register(new FurnaceFuel("green_firewood",
            of(TRTRSubstances.CELLULOSE, 2).plus(TRTRSubstances.WATER, WoodDrying.WATER_MOL), 1.58, WOOD_BLAST_SHARE));
    public static final FurnaceFuel CHARCOAL = register(new FurnaceFuel("charcoal", of(TRTRSubstances.CARBON, CharcoalHeap.CHARCOAL_PIECE_MOL), 1.37));
    /** 焦炭火最硬，撑得住高料柱。 */
    public static final FurnaceFuel COKE = register(new FurnaceFuel("coke", of(TRTRSubstances.CARBON, 10), 1.18));
    /** 烟煤烟大火软。 */
    public static final FurnaceFuel COAL = register(new FurnaceFuel("bituminous_coal", GeoMaterials.bituminous(), 1.35));

    private final String id;
    private final Mixture made;
    private final double excessAir;
    private final double blastShare;
    private final double joules;
    private final double airMol;
    private final Mixture flueGas;
    private final double gasJoulesPerK;

    /** @param made 一件的成分；excessAir 实际送的空气是理论量的几倍 */
    public FurnaceFuel(String id, Mixture made, double excessAir) {
        this(id, made, excessAir, 1);
    }

    /** @param blastShare 风箱吹进来的风里用得上的那一份，其余从缝里穿过去 */
    public FurnaceFuel(String id, Mixture made, double excessAir, double blastShare) {
        this.blastShare = blastShare;
        this.id = id;
        this.made = made;
        this.excessAir = excessAir;
        this.joules = Combustion.joules(made);
        this.airMol = Combustion.oxygenMol(made) / Combustion.OXYGEN_IN_AIR * excessAir;
        this.flueGas = Combustion.flueGas(made, airMol, 0);
        this.gasJoulesPerK = Combustion.gasJoulesPerK(flueGas);
    }

    private static Mixture of(com.trtr.chem.Substance substance, double mol) {
        return Mixture.of(Heat.AMBIENT_K, substance, mol);
    }

    /** 扩展点：登记一种新燃料。id 全局唯一。 */
    public static FurnaceFuel register(FurnaceFuel fuel) {
        if (BY_ID.putIfAbsent(fuel.id(), fuel) != null) {
            throw new IllegalStateException("重复的燃料 id: " + fuel.id());
        }
        return fuel;
    }

    static {
        BY_ID.put("regenerative_gas", COKE); // open hearths saved before their air was preheated for real
    }

    private static final Map<String, Double> KINDLING_K = new ConcurrentHashMap<>();

    /** 扩展点：难着火的燃料（无烟煤）。炉膛不到这个温度，它接不上火；没登记的燃料一点就着。 */
    public static void registerKindling(FurnaceFuel fuel, double hearthK) {
        KINDLING_K.put(fuel.id(), hearthK);
    }

    /** 这种燃料要炉膛多热才接得上火；一点就着的返回 0。 */
    public static double kindlingK(FurnaceFuel fuel) {
        return fuel == null ? 0 : KINDLING_K.getOrDefault(fuel.id(), 0.0);
    }

    public static FurnaceFuel byId(String id) {
        return BY_ID.get(id);
    }

    public String id() {
        return id;
    }

    /** 木头，湿的干的都算：烧完剩草木灰。 */
    public boolean wood() {
        return made.contains(TRTRSubstances.CELLULOSE);
    }

    /** 带着水，烧起来冒白汽。 */
    public boolean wet() {
        return made.amountOf(TRTRSubstances.WATER) > 1;
    }

    /** 一件的成分。 */
    public Mixture made() {
        return made;
    }

    public double excessAir() {
        return excessAir;
    }

    /** 风箱吹进来的风里用得上的那一份。 */
    public double blastShare() {
        return blastShare;
    }

    /** 一件烧尽放的热，J。 */
    public double joules() {
        return joules;
    }

    /** 烧尽一件实际要送多少空气，mol。 */
    public double airMol() {
        return airMol;
    }

    /** 一件烧尽以后的烟气。 */
    public Mixture flueGas() {
        return flueGas;
    }

    /** 一件的烟气升高 1 K 的热，J。 */
    public double gasJoulesPerK() {
        return gasJoulesPerK;
    }

    /** 20 ℃ 的空气里火焰有多热，K：放出的热全用来加热自己的烟气。炉子还要散热，烧不到这么热。 */
    public double flameK() {
        return gasJoulesPerK <= 0 ? 0 : Heat.AMBIENT_K + joules / gasJoulesPerK;
    }

    /** 没有烟囱的小炉子里一件烧多少秒。 */
    public int burnSeconds() {
        return airMol <= 0 ? 1 : (int) Math.round(airMol / FurnaceParams.HEARTH_AIR_MOL);
    }

    /** 一件里的碳，mol。 */
    public double carbonMol() {
        return flueGas.amountOf(TRTRSubstances.CARBON_DIOXIDE);
    }

    @Override
    public String toString() {
        return id;
    }
}
