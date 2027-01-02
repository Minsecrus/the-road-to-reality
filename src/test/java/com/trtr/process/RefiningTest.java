package com.trtr.process;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.trtr.chem.AlloySteel;
import com.trtr.chem.ElectricSubstances;
import com.trtr.chem.Element;
import com.trtr.chem.IronProperties;
import com.trtr.chem.IronProperties.Quench;
import com.trtr.chem.IronProperties.Treatment;
import com.trtr.chem.IronworksChemistry;
import com.trtr.chem.Mixture;
import com.trtr.chem.TRTRSubstances;
import com.trtr.vacuum.VacuumChemistry;
import org.junit.jupiter.api.Test;

/** 一炉钢从化平到做成零件：先氧化、扒渣、再还原，合金最后加；同一条淬火回火的曲线，各样用处各取一段。 */
class RefiningTest {
    private static double atoms(Mixture mixture, Element element) {
        return mixture.asMap().entrySet().stream().mapToDouble(entry -> entry.getValue() * entry.getKey().formula().atoms().getOrDefault(element, 0)).sum();
    }

    /** 走这么多秒，每秒吹进这么多氧、氩；顺带核对一样元素也不多不少。 */
    private static Mixture run(Mixture bath, double kelvin, int seconds, double oxygen, double argon) {
        Mixture blown = Mixture.of(300, TRTRSubstances.OXYGEN, oxygen).plus(VacuumChemistry.ARGON, argon), in = bath, out = Mixture.empty(300);
        for (int second = 0; second < seconds; second++) {
            Refining.Second after = Refining.second(bath, kelvin, blown);
            bath = after.bath();
            out = out.plusAll(after.gas());
            in = in.plusAll(blown);
        }
        Mixture all = bath.plusAll(out);
        for (Element element : Element.values()) assertEquals(atoms(in, element), atoms(all, element), 1e-6, "no " + element + " made or lost");
        for (var entry : bath.asMap().entrySet()) assertTrue(entry.getValue() >= -1e-9, "never less than nothing: " + entry);
        return bath;
    }

    private static Mixture raked(Mixture bath) {
        return IronProperties.metalPart(bath);
    }

    @Test
    void theOrderOfAHeatDecidesWhatIsLost() {
        Mixture scrap = Steelmaking.pig(300, 0.9, 0.4, 0.6, 0.12).plus(TRTRSubstances.TROILITE, 300 * 55.85 * 0.0008 / 32.06).plus(TRTRSubstances.COPPER, 1);
        assertTrue(Refining.isSteel(scrap, 1850) && !Refining.isSteel(scrap, 1600) && !Refining.isSteel(scrap.plus(ElectricSubstances.CHROMITE, 20), 1850), "ore in it, or not yet melted: that is smelting");

        // Lime in, oxygen on: carbon and phosphorus go, sulfur hardly.
        Mixture oxidised = run(run(scrap.plus(TRTRSubstances.CALCIUM_OXIDE, 20), 1850, 30, 0.2, 0), 1850, 60, 0, 0);
        Refining.Reading after = Refining.read(oxidised, 1850);
        assertTrue(after.carbon() < 0.6 && after.silicon() < 0.01 && after.phosphorus() < 0.04, "oxidised: " + after);
        // Hotter, the phosphorus comes back; and it all comes back if the slag is left on for the reducing.
        assertTrue(Refining.read(run(oxidised, 2050, 120, 0, 0), 2050).phosphorus() > after.phosphorus(), "a hot heat gives phosphorus back");
        // Healy's partition (1970), lg (P)/[P] = 22350/T - 16 + 0.08 (CaO) + 2.5 lg (Fe): what steel with no carbon to eat up the oxide comes to, left standing under its slag.
        // (CaO) is what an analysis finds, the lime bound to the phosphorus with it.
        for (double kelvin : new double[] {1850, 1950}) {
            Mixture stood = run(Steelmaking.pig(300, 0, 0, 0, 0.1).plus(TRTRSubstances.CALCIUM_OXIDE, 20).plus(IronworksChemistry.WUSTITE, 15), kelvin, 900, 0, 0), slag = stood.filter(IronProperties::isSlag);
            double lime = 100 * (slag.amountOf(TRTRSubstances.CALCIUM_OXIDE) + 3 * slag.amountOf(IronworksChemistry.TRICALCIUM_PHOSPHATE)) * 56.08 / slag.totalMass(), iron = 100 * slag.amountOf(IronworksChemistry.WUSTITE) * 55.85 / slag.totalMass();
            assertTrue(lime > 30 && lime < 65, "a slag in which all the lime is melted: " + lime);
            double held = 100 * 2 * slag.amountOf(IronworksChemistry.TRICALCIUM_PHOSPHATE) * 30.97 / slag.totalMass();
            assertEquals(22350 / kelvin - 16 + 0.08 * lime + 2.5 * Math.log10(iron), Math.log10(held / Refining.read(stood, kelvin).phosphorus()), 0.01, "at " + kelvin + " K");
        }
        Mixture reducing = Mixture.of(300, IronworksChemistry.SILICON, 4).plus(ElectricSubstances.ALUMINUM, 1);
        Mixture careless = run(oxidised.plusAll(reducing), 1900, 180, 0, 0);
        assertTrue(Refining.read(careless, 1900).phosphorus() > 0.1, "the black slag left on: " + Refining.read(careless, 1900));
        // Raked off and limed afresh, the white slag takes the sulfur, and the steel comes out killed.
        Mixture clean = run(raked(oxidised).plus(TRTRSubstances.CALCIUM_OXIDE, 12).plusAll(reducing), 1900, 180, 0, 0);
        Refining.Reading white = Refining.read(clean, 1900);
        assertTrue(white.slag() == Refining.SlagColour.WHITE && white.sulfur() < 0.01 && white.phosphorus() < 0.04, "under a white slag: " + white);
        assertEquals(0, SteelCasting.boil(Refining.steel(clean, 1900)), "no oxygen left to boil with");
        assertEquals(1, clean.amountOf(TRTRSubstances.COPPER), 1e-9, "copper minds none of it");

        // Ferrochrome before the blow is burnt; after it, it stays. Stainless scrap keeps its chromium if the bath is hot, or the oxygen thinned with argon.
        Mixture early = run(oxidised.plus(ElectricSubstances.CHROMIUM, 10), 1850, 60, 0.15, 0), late = run(clean.plus(ElectricSubstances.CHROMIUM, 10), 1900, 60, 0, 0);
        assertTrue(early.amountOf(ElectricSubstances.CHROMIUM) < 8 && late.amountOf(ElectricSubstances.CHROMIUM) > 9.9, "chromium left: " + early.amountOf(ElectricSubstances.CHROMIUM) + ", " + late.amountOf(ElectricSubstances.CHROMIUM));
        Mixture stainless = Steelmaking.pig(200, 0.6, 0.3, 0.8, 0).plus(ElectricSubstances.CHROMIUM, 50).plus(ElectricSubstances.NICKEL, 22);
        Refining.Reading cold = Refining.read(run(stainless, 1850, 60, 0.1, 0), 1850), hot = Refining.read(run(stainless, 2250, 60, 0.1, 0), 2250), thinned = Refining.read(run(stainless, 1950, 60, 0.1, 0.4), 1950);
        assertTrue(cold.carbon() > 0.4 && hot.carbon() < 0.15 && thinned.carbon() < 0.2 && hot.chromium() > cold.chromium() && thinned.chromium() > cold.chromium(), "stainless: " + cold + hot + thinned);
    }

    @Test
    void anArcFurnaceTakesTheChromiumBeforeTheSilica() {
        Mixture charge = Mixture.of(1800, ElectricSubstances.CHROMITE, 8).plus(TRTRSubstances.SILICA, 8).plus(TRTRSubstances.CARBON, 32);
        Mixture made = com.trtr.chem.ElectricReactions.arcFurnace().settle(charge);
        assertTrue(made.amountOf(ElectricSubstances.CHROMIUM) > 15.9 && made.amountOf(TRTRSubstances.SILICA) > 7.9, "ferrochrome, and the sand of the ore in the slag: " + made);
    }

    @Test
    void oneCurveServesSpringsAndEdgesAndShafts() {
        // Between the colours the curve runs on; at the colours it is what it always was.
        Treatment purple = new Treatment(Quench.WATER, 550), between = new Treatment(Quench.WATER, 560), blue = new Treatment(Quench.WATER, 570);
        double p = IronProperties.hardness(0.9, purple, 0), m = IronProperties.hardness(0.9, between, 0), b = IronProperties.hardness(0.9, blue, 0);
        assertTrue(p > m && m > b && Math.abs(p - 7.08) < 0.01, p + " " + m + " " + b);
        record Piece(double skin, double core, Treatment treatment) {
            boolean suits(SteelUse use) {
                double surface = IronProperties.hardness(skin, treatment, 0), inside = IronProperties.hardness(core, treatment, 0);
                return use.suits(surface, inside, IronProperties.toughness(treatment, 0, 0, 0, 0.5, core, false, false), treatment.hardened(), (skin + core) / 2);
            }
        }
        Piece tool = new Piece(1, 1, new Treatment(Quench.WATER, 520)), spring = new Piece(0.65, 0.65, blue), shaft = new Piece(0.45, 0.45, new Treatment(Quench.OIL, 700)),
                gear = new Piece(0.9, 0.12, new Treatment(Quench.OIL, 480)), rail = new Piece(0.7, 0.7, Treatment.NONE), glass = new Piece(1, 1, new Treatment(Quench.WATER, 0)), burnt = new Piece(0.45, 0.45, Treatment.OVERHEATED);
        assertTrue(tool.suits(SteelUse.EDGE) && !tool.suits(SteelUse.SPRING) && !tool.suits(SteelUse.SHAFT), "a tool");
        assertTrue(spring.suits(SteelUse.SPRING) && !spring.suits(SteelUse.EDGE), "a spring");
        assertTrue(shaft.suits(SteelUse.SHAFT) && !shaft.suits(SteelUse.EDGE), "a shaft");
        assertTrue(gear.suits(SteelUse.GEAR) && gear.suits(SteelUse.ARMOUR) && !gear.suits(SteelUse.SPRING), "a cased gear");
        assertTrue(rail.suits(SteelUse.RAIL) && !shaft.suits(SteelUse.RAIL), "a rail");
        for (SteelUse use : SteelUse.values()) assertFalse(glass.suits(use) || burnt.suits(use), use + " of glass-hard or overheated steel");
        assertTrue(SteelUse.edge(5.5, 1) < 0.15 && SteelUse.edge(7.1, 0.85) == 1, "a soft edge is gone in no time");
        assertFalse(AlloySteel.isAlloySteel(Steelmaking.pig(10, 0.7, 0.3, 0.8, 0)), "the manganese and silicon of any killed steel do not make it an alloy");
    }
}
