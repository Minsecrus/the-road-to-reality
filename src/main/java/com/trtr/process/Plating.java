package com.trtr.process;

import static com.trtr.chem.ElectricSubstances.*;

import com.trtr.chem.ElectricReactions;
import com.trtr.chem.FluidSubstances;
import com.trtr.chem.Heat;
import com.trtr.chem.Mixture;
import com.trtr.chem.Reaction;
import com.trtr.chem.Solution;
import com.trtr.chem.Substance;
import com.trtr.chem.TRTRSubstances;
import com.trtr.process.MaterialCompatibility.Content;

/**
 * 电镀与阳极泥（docs/014 M4c）。电镀是电解槽的小规模应用：惰性阳极，金属从镀液里来，
 * 镀层够厚了就给工件加上耐蚀属性（docs/017）。阳极泥是电解铜的副产，金、银、铂从它里面回收。
 */
public final class Plating {
    /** 一件工件镀满要的金属，mol。 */
    public static final double COAT_MOL = 0.5;
    /** 镀液里金属盐的最低浓度，mol/L。 */
    public static final double MIN_BATH = 0.05;

    /** 能镀的五种金属：镀液里的盐、沉积反应、方程式转移的电子数。 */
    public enum Metal {
        COPPER("copper", TRTRSubstances.COPPER, FluidSubstances.COPPER_SULFATE, ElectricReactions.COPPER_PLATING, 4, 2),
        NICKEL("nickel", nickel(), NICKEL_SULFATE, ElectricReactions.NICKEL_PLATING, 4, 2),
        SILVER("silver", silver(), SILVER_NITRATE, ElectricReactions.SILVER_PLATING, 4, 4),
        GOLD("gold", gold(), CHLOROAURIC_ACID, ElectricReactions.GOLD_PLATING, 6, 2),
        ZINC("zinc", zinc(), ZINC_SULFATE, ElectricReactions.ZINC_ELECTROWINNING, 4, 2);

        private final String id;
        private final Substance metal;
        private final Substance salt;
        private final Reaction reaction;
        private final int electrons;
        private final int coefficient;

        Metal(String id, Substance metal, Substance salt, Reaction reaction, int electrons, int coefficient) {
            this.id = id;
            this.metal = metal;
            this.salt = salt;
            this.reaction = reaction;
            this.electrons = electrons;
            this.coefficient = coefficient;
        }

        /** 写进 trtr:plating 组件的名字。 */
        public String id() { return id; }
        public Substance metal() { return metal; }
        public Substance salt() { return salt; }
        public Reaction reaction() { return reaction; }
        public int electrons() { return electrons; }

        /** 每 mol 镀层金属要的电子 mol 数。 */
        public double electronsPerMol() {
            return (double) electrons / coefficient;
        }

        public static Metal byId(String id) {
            for (Metal metal : values()) if (metal.id.equals(id)) return metal;
            return null;
        }

        /**
         * 镀层挡得住什么（docs/017）：锌保护铁不生锈（水、盐水）；镍耐碱；铜只是打底；
         * 银耐碱和盐酸；金什么都不怕，除了王水（这里没有这一列）。
         */
        public boolean resists(Content content) {
            return switch (this) {
                case ZINC -> content == Content.WATER || content == Content.BRINE;
                case NICKEL -> content == Content.WATER || content == Content.BRINE || content == Content.CAUSTIC
                        || content == Content.AMMONIA_WATER;
                case COPPER -> content == Content.WATER;
                case SILVER -> content == Content.WATER || content == Content.BRINE || content == Content.CAUSTIC
                        || content == Content.HYDROCHLORIC;
                case GOLD -> true;
            };
        }
    }

    private static Substance nickel() { return com.trtr.chem.ElectricSubstances.NICKEL; }
    private static Substance silver() { return com.trtr.chem.ElectricSubstances.SILVER; }
    private static Substance gold() { return com.trtr.chem.ElectricSubstances.GOLD; }
    private static Substance zinc() { return com.trtr.chem.ElectricSubstances.ZINC; }

    /** 这缸镀液能镀什么：浓度最高、且够浓的那种盐。没有返回 null。 */
    public static Metal bathMetal(Solution bath) {
        Metal best = null;
        double most = MIN_BATH;
        for (Metal metal : Metal.values()) {
            double concentration = bath.concentration(metal.salt());
            if (concentration >= most) {
                most = concentration;
                best = metal;
            }
        }
        return best;
    }

    /** 通电一步：返回的 deposit 就是镀到工件上的金属。 */
    public static Electrolysis.Aqueous step(Metal metal, Solution bath, double electronMol) {
        return Electrolysis.aqueous(metal.reaction(), metal.electrons(), bath, electronMol);
    }

    // ---- anode slime

    /** 处理阳极泥时银、金、铂的回收率；其余的烧掉或进渣。 */
    public static final double SILVER_RECOVERY = 0.95;
    public static final double GOLD_RECOVERY = 0.98;
    public static final double PLATINUM_RECOVERY = 0.90;
    /** 处理阳极泥要的炉温，K。 */
    public static final double SLIME_ROAST_K = 1300;

    /** 阳极泥处理的产物。 */
    public record Parted(double silver, double gold, double platinum, Mixture residue) {}

    /** 同一次焙烧里硒烧成二氧化硒升华：residue 是烧过的渣，gas 是跑出来的硒。 */
    public record Roasted(Mixture residue, Mixture gas) {}

    public static Roasted burnSelenium(Mixture residue, double temperatureK) {
        double selenide = residue.amountOf(com.trtr.chem.RareMetals.COPPER_SELENIDE);
        if (selenide <= 1e-9) return new Roasted(residue, Mixture.empty(Heat.AMBIENT_K));
        Mixture burnt = com.trtr.chem.RareMetals.SELENIDE_ROASTING
                .solve(residue.plus(com.trtr.chem.TRTRSubstances.OXYGEN, 2 * selenide).atTemperature(temperatureK)).output();
        return new Roasted(burnt.filter(s -> !s.equals(com.trtr.chem.RareMetals.SELENIUM_DIOXIDE)).atTemperature(Heat.AMBIENT_K),
                burnt.filter(com.trtr.chem.RareMetals.SELENIUM_DIOXIDE::equals).atTemperature(Heat.AMBIENT_K));
    }

    /** 焙烧、熔炼、分金：从阳极泥里收回银和金，铂是稀有的副产。贱金属和夹杂成渣。 */
    public static Parted partSlime(Mixture slime) {
        double silver = slime.amountOf(SILVER) * SILVER_RECOVERY;
        double gold = slime.amountOf(GOLD) * GOLD_RECOVERY;
        double platinum = slime.amountOf(PLATINUM) * PLATINUM_RECOVERY;
        Mixture residue = slime.atTemperature(Heat.AMBIENT_K)
                .plus(SILVER, -silver).plus(GOLD, -gold).plus(PLATINUM, -platinum);
        return new Parted(silver, gold, platinum, residue);
    }

    private Plating() {}
}
