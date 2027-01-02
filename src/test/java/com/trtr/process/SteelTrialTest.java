package com.trtr.process;

import static org.junit.jupiter.api.Assertions.*;

import com.trtr.chem.Heat;
import com.trtr.chem.Mixture;
import com.trtr.multiblock.Cell;
import com.trtr.process.LadleTrial.Caster;
import com.trtr.process.SteelTrial.Converter;
import com.trtr.process.SteelTrial.Moment;
import com.trtr.process.SteelTrial.Plan;
import com.trtr.process.SteelTrial.Stage;
import org.junit.jupiter.api.Test;

/** 炼钢的试算：说几秒到终点就是几秒，冷料加多了先说会凝；倒进钢包以后多久凝、连铸机拉不拉得完，照着真做都兑现。 */
class SteelTrialTest {
    private static final Mixture NONE = Mixture.empty(Heat.AMBIENT_K);

    private static ConverterBath charged(double hot, double cold) {
        ConverterBath vessel = new ConverterBath();
        vessel.accept(Steelmaking.standardPig(hot));
        vessel.chargeCold(Steelmaking.standardPig(cold));
        return vessel;
    }

    private static int first(Plan plan, Stage stage) {
        for (int i = 0; i < plan.moments().size(); i++) if (plan.at(i).stage() == stage) return i * plan.step();
        return -1;
    }

    @Test
    void theBlowEndsWhenItWasSaidTo() {
        ConverterBath vessel = charged(1000, 0);
        Plan plan = SteelTrial.plan(new Converter(vessel, 1, Cell.Lining.ACIDIC));
        int end = first(plan, Stage.DONE), ruined = first(plan, Stage.OVERBLOWN);
        assertTrue(end > 60 && end < 110 && ruined > end, end + " " + ruined);
        assertEquals(0, vessel.blown(), "asking does not blow it");
        for (int second = 0; second < end; second++) {
            assertNotEquals(Steelmaking.Phase.END, vessel.phase(Cell.Lining.ACIDIC));
            vessel.second(1, Cell.Lining.ACIDIC);
        }
        assertEquals(Steelmaking.Phase.END, vessel.phase(Cell.Lining.ACIDIC));
        Moment at = plan.at(end / plan.step());
        assertEquals(vessel.temperatureK(), at.kelvin(), 1e-6);
        assertEquals(Steelmaking.ironMol(vessel.steel()), at.ironMol(), 1e-6);

        // A little cold pig goes in with the iron; a great deal freezes the lot, and the trial says so while it is still in the hand.
        assertTrue(SteelTrial.plan(new Converter(charged(900, 50), 1, Cell.Lining.ACIDIC)).moments().stream().noneMatch(each -> each.stage() == Stage.FROZEN));
        Plan cold = SteelTrial.plan(new Converter(charged(500, 400), 1, Cell.Lining.ACIDIC));
        assertEquals(Stage.FROZEN, cold.moments().getLast().stage());
        ConverterBath stuck = charged(500, 400);
        int seconds = 0;
        for (; !stuck.frozen(); seconds++) stuck.second(1, Cell.Lining.ACIDIC);
        assertEquals(seconds, cold.seconds());
    }

    @Test
    void theLadleSetsAndTheCasterRunsDryWhenTheyWereSaidTo() {
        Mixture steel = Steelmaking.steel(Steelmaking.recarburise(Steelmaking.pig(1000, .2, 0, 0, 0), Steelmaking.spiegel().scaled(3)));
        LadleTrial.Plan still = LadleTrial.plan(steel, 1900, true, NONE, 293, false, null, 293);
        double kelvin = 1900;
        int seconds = 0;
        for (; Thermite.molten(steel, kelvin); seconds++) kelvin = Thermite.ladleSecond(kelvin, steel.totalMoles(), 293);
        assertEquals(seconds, still.runs());
        assertTrue(still.runs() > 20 && still.casts() < 0 && still.heads() > 0 && still.heads() < still.bars() / 3, still.toString());
        assertTrue(LadleTrial.plan(steel, 1900, true, NONE, 293, true, null, 293).heads() < still.heads(), "hot tops shorten the heads");
        assertEquals(0, LadleTrial.plan(steel, 1700, true, NONE, 293, false, null, 293).runs(), "below its melting point it sets as it runs in");
        assertEquals(steel.totalMoles(), LadleTrial.plan(steel, 1900, false, NONE, 293, false, null, 293).left(), 1e-9, "no ladle: on the floor");

        // Slow enough for two guides, a converter heat does not all come down; as fast as five can hold it does; a hair faster it breaks out.
        double top = SteelCasting.fastest(5, SteelCasting.superheat(steel, 1900), 1);
        LadleTrial.Plan slow = LadleTrial.plan(steel, 1900, true, NONE, 293, false, new Caster(2, .10, 1), 293), fast = LadleTrial.plan(steel, 1900, true, NONE, 293, false, new Caster(5, .99 * top, 1), 293);
        assertTrue(slow.stuck() > 50 && !slow.leaks() && slow.casts() < slow.runs(), slow.toString());
        assertTrue(fast.stuck() < 1e-6 && !fast.leaks() && fast.casts() < slow.casts(), fast.toString());
        assertTrue(LadleTrial.plan(steel, 1900, true, NONE, 293, false, new Caster(5, 1.02 * top, 1), 293).leaks());
        // Steel straight from the blow still boils in the mould.
        Mixture wild = Steelmaking.pig(1000, .1, 0, 0, 0).plus(com.trtr.chem.IronworksChemistry.WUSTITE, 12);
        assertEquals(SteelCasting.Strand.THIN, LadleTrial.plan(Steelmaking.steel(wild), 1900, true, NONE, 293, false, new Caster(2, .10, 1), 293).strand());
    }

    @Test
    void firesAndArcsAreCarriedForwardToo() {
        // A puddling furnace with a tall stack: so much coal and it comes to nature, one piece less and it does not.
        FurnaceParams tall = FurnaceParams.builder().grate(1).stack(11).fuelCapacity(64).loss(FurnaceParams.HEARTH_LOSS_W_PER_K * .5).body(6 * FurnaceParams.WALL_BODY_J_PER_K)
                .air(FurnaceParams.EXCESS_AIR_MOL, FurnaceParams.EXCESS_AIR_MOL).build();
        PuddleBath basin = new PuddleBath();
        basin.charge(Steelmaking.standardPig(20));
        FurnaceModel furnace = new FurnaceModel();
        furnace.startAt(293);
        SteelTrial.Puddling puddling = new SteelTrial.Puddling(basin, furnace, tall);
        int coal = SteelTrial.missing(puddling, FurnaceFuel.COAL, .06);
        assertTrue(coal > 1, "coal " + coal);
        furnace.setFuel(FurnaceFuel.COAL, coal);
        Plan plan = SteelTrial.plan(puddling);
        assertEquals(Stage.DONE, plan.moments().getLast().stage());
        assertTrue(plan.seconds() > 2 * Steelmaking.PUDDLE_SECONDS_PER_INGOT, plan.seconds() + " s of stirring and heating");
        assertEquals(0, SteelTrial.missing(puddling, FurnaceFuel.COAL, .06));
        furnace.setFuel(FurnaceFuel.COAL, coal - 1);
        assertEquals(1, SteelTrial.missing(puddling, FurnaceFuel.COAL, .06));
        furnace.setFuel(FurnaceFuel.COAL, coal / 2);
        assertNotEquals(Stage.DONE, SteelTrial.plan(puddling).moments().getLast().stage());

        // Ore thrown into the open hearth takes the carbon down at once.
        FurnaceParams hearth = tall.toBuilder().airAt(1350).maxTarget(Steelmaking.OPEN_HEARTH_ROOF_K).build();
        OpenHearthBath bath = new OpenHearthBath(), ore = new OpenHearthBath();
        bath.setBath(Steelmaking.pig(100, 2, .5, .3, 0).atTemperature(293));
        ore.setBath(bath.bath().plus(com.trtr.chem.TRTRSubstances.HEMATITE, 4));
        FurnaceModel coke = new FurnaceModel();
        coke.startAt(1950);
        coke.setFuel(FurnaceFuel.COKE, 64);
        Plan slow = SteelTrial.plan(new SteelTrial.OpenHearth(bath, coke, hearth, Cell.Lining.ACIDIC)), quick = SteelTrial.plan(new SteelTrial.OpenHearth(ore, coke, hearth, Cell.Lining.ACIDIC));
        assertTrue(slow.settles() && quick.settles() && quick.seconds() < .8 * slow.seconds(), slow.seconds() + " " + quick.seconds());

        // The arc: half the current takes longer, and a stub of electrode does not last.
        FurnaceModel pot = new FurnaceModel();
        pot.startAt(293);
        pot.charge(Steelmaking.pig(100, 1, 0, 0, 0), ElectricHeat.ARC);
        Plan full = arc(pot, ElectricHeat.ARC, 1, 600), half = arc(pot, ElectricHeat.ARC, .5, 600);
        assertTrue(first(full, Stage.DONE) > 10 && first(half, Stage.DONE) > 1.5 * first(full, Stage.DONE), first(full, Stage.DONE) + " " + first(half, Stage.DONE));
        assertEquals(-1, first(arc(pot, ElectricHeat.ARC, 1, 20), Stage.DONE));
        // Three rods melt it faster than one, lagging spares some of it, and so does a flue alongside.
        assertTrue(first(arc(pot, ElectricHeat.ARC, 1, 1800), Stage.DONE) < .6 * first(full, Stage.DONE));
        FurnaceParams lagged = ElectricHeat.ARC.toBuilder().loss(.1 * ElectricHeat.ARC_LOSS_W_PER_K).build();
        assertTrue(first(arc(pot, lagged, .3, 600), Stage.DONE) < first(arc(pot, ElectricHeat.ARC, .3, 600), Stage.DONE));
        Plan beside = SteelTrial.plan(new SteelTrial.Arc(pot, ElectricHeat.ARC, 2000, .3, 600, java.util.List.of(new ArcBath.Warm(20_000, 1200)), Mixture.empty(300)));
        assertTrue(first(beside, Stage.DONE) < first(arc(pot, ElectricHeat.ARC, .3, 600), Stage.DONE));
    }

    private static Plan arc(FurnaceModel pot, FurnaceParams params, double ratio, double electrode) {
        return SteelTrial.plan(new SteelTrial.Arc(pot, params, 2000, ratio, electrode, java.util.List.of(), Mixture.empty(300)));
    }

    /** 精炼的顺序错了白烧什么，推得出来：铬铁趁吹氧投下去要烧掉，黑渣不扒就还原，磷全回来。 */
    @Test
    void theOrderOfAHeatShowsBeforehand() {
        Mixture scrap = Steelmaking.pig(300, 0.9, 0.4, 0.6, 0.12).plus(com.trtr.chem.TRTRSubstances.TROILITE, 0.5).plus(com.trtr.chem.TRTRSubstances.CALCIUM_OXIDE, 20);
        Mixture oxygen = Mixture.of(300, com.trtr.chem.TRTRSubstances.OXYGEN, .2);
        Plan blow = SteelTrial.plan(molten(scrap, 1900, oxygen));
        int boiled = first(blow, Stage.OVERBLOWN);
        assertTrue(first(blow, Stage.SILICON) == 0 && first(blow, Stage.CARBON) > 0 && boiled > first(blow, Stage.CARBON) && blow.seconds() > boiled, "silicon, carbon, then iron: " + boiled + " of " + blow.seconds());
        assertEquals(Refining.SlagColour.BLACK, blow.moments().getLast().reading().slag());

        SteelTrial.Arc bath = molten(scrap, 1900, oxygen);
        for (int second = 0; second < boiled - 5; second++) bath.second();
        bath = arc(bath.furnace(), 1850, NONE);
        for (int second = 0; second < 60; second++) bath.second();
        FurnaceModel black = bath.furnace();
        assertTrue(bath.now().phosphorus() < .03, "into the lime: " + bath.now().reading());
        Mixture killing = Mixture.of(300, com.trtr.chem.IronworksChemistry.SILICON, 4).plus(com.trtr.chem.ElectricSubstances.ALUMINUM, 1).plus(com.trtr.chem.TRTRSubstances.CALCIUM_OXIDE, 12), chromium = Mixture.of(300, com.trtr.chem.ElectricSubstances.CHROMIUM, 10);
        FurnaceModel left = with(black, killing), raked = black.copy();
        assertFalse(ArcBath.rake(raked).isEmpty());
        FurnaceModel white = with(raked, killing);
        double back = SteelTrial.plan(arc(left, 1900, NONE)).moments().getLast().phosphorus(), kept = SteelTrial.plan(arc(white, 1900, NONE)).moments().getLast().phosphorus();
        assertTrue(back > .08 && kept < .04, "phosphorus: " + back + " with the slag left on, " + kept + " raked");
        Moment early = SteelTrial.plan(arc(with(black, chromium), 1900, oxygen)).moments().getLast();
        SteelTrial.Arc reduced = arc(white, 1900, NONE);
        for (int second = 0; second < 180; second++) reduced.second();
        Moment late = SteelTrial.plan(arc(with(reduced.furnace(), chromium), 1900, NONE)).moments().getLast();
        assertTrue(early.kept() < .8 && late.kept() > .95 && late.reading().slag() == Refining.SlagColour.WHITE, "chromium kept: " + early.kept() + " early, " + late.kept() + " late under " + late.reading());
    }

    private static FurnaceModel with(FurnaceModel furnace, Mixture more) {
        FurnaceModel out = furnace.copy();
        assertTrue(out.charge(more, ElectricHeat.ARC_STEEL));
        return out;
    }

    private static SteelTrial.Arc arc(FurnaceModel furnace, double setK, Mixture blown) {
        return new SteelTrial.Arc(furnace, ElectricHeat.ARC, setK, 1, 1800, java.util.List.of(), blown);
    }

    private static SteelTrial.Arc molten(Mixture charge, double kelvin, Mixture blown) {
        FurnaceModel furnace = new FurnaceModel();
        assertTrue(furnace.charge(charge, ElectricHeat.ARC));
        SteelTrial.Arc arc = arc(furnace, kelvin, NONE);
        for (int second = 0; second < 1500 && (!ArcBath.steel(furnace) || furnace.temperature() < kelvin - 20); second++) {
            furnace.heat(ArcBath.wantedWatts(furnace, ElectricHeat.ARC, ArcBath.ratedWatts(1800), kelvin));
            furnace.step(ElectricHeat.ARC_STEEL, false);
        }
        return arc(arc.furnace(), kelvin, blown);
    }
}
