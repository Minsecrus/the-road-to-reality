package com.trtr.process;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import com.trtr.chem.Element;
import com.trtr.chem.FluidSubstances;
import com.trtr.chem.IronworksChemistry;
import com.trtr.chem.Mixture;
import com.trtr.chem.Substance;
import com.trtr.chem.TRTRSubstances;

/**
 * 燃烧：一份料烧尽放多少热、要多少空气、变成什么气（docs/057 热）。炉窑、锅炉、燃气、内燃机都从这一张表取热值。
 * 热值是低热值，J/mol：水按蒸汽走，标准燃烧焓取自 NIST。
 */
public final class Combustion {
    /** 空气里氧占 21%，其余当氮。 */
    public static final double OXYGEN_IN_AIR = 0.21;
    /** 1 mol 空气升高 1 K 的热，J：常温到一千多度的平均值。 */
    public static final double AIR_J_PER_K = 31.8;

    private static final Map<Substance, Double> JOULES = new ConcurrentHashMap<>();

    static {
        register(TRTRSubstances.CARBON, 393.5e3);
        register(TRTRSubstances.HYDROGEN, 241.8e3);
        register(TRTRSubstances.CARBON_MONOXIDE, 283.0e3);
        register(IronworksChemistry.METHANE, 802.3e3);
        // 纤维素单元 C6H10O5：高热值 2.83 MJ，扣掉生成的 5 mol 水的汽化热。
        register(TRTRSubstances.CELLULOSE, 2.61e6);
        // 料里的水分不烧，还要吃热变成汽（25 ℃ 的汽化热）。
        register(TRTRSubstances.WATER, -44.0e3);
    }

    /** 扩展点：别的模块登记一种可烧的东西（油田气、烯烃、油雾）。碳按化学式变 CO₂，硫变 SO₂，氢成水汽。 */
    public static void register(Substance fuel, double joulesPerMol) {
        JOULES.put(fuel, joulesPerMol);
    }

    /** 一份料烧尽放的热，J。烧不了的成分不算。 */
    public static double joules(Mixture fuel) {
        double total = 0;
        for (var entry : fuel.asMap().entrySet()) total += entry.getValue() * JOULES.getOrDefault(entry.getKey(), 0.0);
        return total;
    }

    /** 这种成分烧得着。 */
    public static boolean burns(Substance substance) {
        return JOULES.getOrDefault(substance, 0.0) > 0;
    }

    private static int atoms(Substance substance, Element element) {
        return substance.formula().atoms().getOrDefault(element, 0);
    }

    /** 烧尽要多少氧，mol。黄铁矿这类硫化物在炉排上也把硫烧掉。 */
    public static double oxygenMol(Mixture fuel) {
        double oxygen = 0;
        for (var entry : fuel.asMap().entrySet()) {
            Substance part = entry.getKey();
            double each = burns(part) ? atoms(part, Element.C) + atoms(part, Element.H) / 4.0 - atoms(part, Element.O) / 2.0 : 0;
            oxygen += entry.getValue() * (each + sulfurAtoms(part));
        }
        return Math.max(0, oxygen);
    }

    private static int sulfurAtoms(Substance part) {
        return atoms(part, Element.O) > 0 ? 0 : atoms(part, Element.S);
    }

    /**
     * 一份料在这么多空气里烧尽以后的烟气，氮和剩下的氧都算在内。monoxide 是碳里烧成一氧化碳的那一份：风不够、火闷着时多。
     */
    public static Mixture flueGas(Mixture fuel, double airMol, double monoxide) {
        double carbon = 0, water = 0, sulfur = 0;
        for (var entry : fuel.asMap().entrySet()) {
            Substance part = entry.getKey();
            sulfur += entry.getValue() * sulfurAtoms(part);
            if (burns(part)) {
                carbon += entry.getValue() * atoms(part, Element.C);
                water += entry.getValue() * atoms(part, Element.H) / 2.0;
            } else if (part.equals(TRTRSubstances.WATER)) {
                water += entry.getValue();
            }
        }
        double oxygen = airMol * OXYGEN_IN_AIR - oxygenMol(fuel) + carbon * monoxide / 2;
        return Mixture.of(fuel.temperatureK(), TRTRSubstances.CARBON_DIOXIDE, carbon * (1 - monoxide))
                .plus(TRTRSubstances.CARBON_MONOXIDE, carbon * monoxide).plus(TRTRSubstances.WATER, water)
                .plus(TRTRSubstances.SULFUR_DIOXIDE, sulfur).plus(FluidSubstances.NITROGEN, airMol * (1 - OXYGEN_IN_AIR))
                .plus(TRTRSubstances.OXYGEN, Math.max(0, oxygen));
    }

    /** 这份烟气升高 1 K 的热，J。炉温下的气体比常温时热容大，用常温到 1500 K 的平均值（NIST）。 */
    public static double gasJoulesPerK(Mixture gas) {
        double total = 0;
        for (var entry : gas.asMap().entrySet()) {
            String id = entry.getKey().id();
            total += entry.getValue() * (id.equals("carbon_dioxide") || id.equals("sulfur_dioxide") ? 49.0 : id.equals("water") ? 38.5
                    : id.equals("oxygen") ? 33.0 : id.equals("nitrogen") || id.equals("carbon_monoxide") ? 31.5 : entry.getKey().heatCapacity(1000));
        }
        return total;
    }

    /** 可燃气里能烧的烧掉 fraction：碳变成二氧化碳，硫变成二氧化硫，氢变成水汽散去，别的气体原样留下。 */
    public static Mixture burnGas(Mixture gas, double fraction) {
        Mixture left = gas;
        double carbon = 0, sulfur = 0;
        for (var entry : gas.asMap().entrySet()) {
            Substance fuel = entry.getKey();
            double burnt = burns(fuel) ? entry.getValue() * fraction : 0;
            if (burnt <= 0) continue;
            left = left.plus(fuel, -burnt);
            carbon += burnt * atoms(fuel, Element.C);
            sulfur += burnt * atoms(fuel, Element.S);
        }
        return left.plus(TRTRSubstances.CARBON_DIOXIDE, carbon).plus(TRTRSubstances.SULFUR_DIOXIDE, sulfur);
    }

    private Combustion() {}
}
