package com.trtr.process;

import static org.junit.jupiter.api.Assertions.*;

import com.trtr.chem.Mixture;
import com.trtr.chem.TRTRSubstances;
import org.junit.jupiter.api.Test;

/** 坩埚炉试算说的，照着真烧一遍都兑现：缺几块炭、缺几块燃料、要不要鼓风、能浇多少。 */
class CrucibleTrialTest {
    private static final FurnaceParams PARAMS = FurnaceParams.crucibleFurnace();

    private static FurnaceModel cold(int ore, int charcoal) {
        FurnaceModel model = new FurnaceModel();
        Mixture charge = Mixture.of(293, TRTRSubstances.CARBON, charcoal * 10.0);
        for (int i = 0; i < ore; i++) charge = charge.plusAll(Ores.malachite(Ores.Grade.MEDIUM));
        model.setContents(charge);
        return model;
    }

    /** 真烧：合着盖，风一直不断，烧到火灭。返回化开过几秒，和化开时能倒多少。 */
    private static double[] burn(FurnaceModel model, int fuel, boolean blast) {
        model.setFuel(FurnaceFuel.CHARCOAL, fuel);
        model.ignite();
        Crucible pot = new Crucible(model);
        double molten = 0, pourable = 0;
        while (model.isLit()) {
            if (blast && model.blastSeconds() < 5) model.pump();
            model.step(PARAMS, false);
            if (pot.molten(model.temperature())) {
                molten++;
                pourable = pot.pourable();
            }
        }
        return new double[] {molten, pourable};
    }

    @Test
    void whatTheTrialPromisesTheFurnaceDelivers() {
        long start = System.nanoTime();
        CrucibleTrial.Plan raw = CrucibleTrial.plan(cold(4, 0), PARAMS);
        System.out.printf("trial %.1f ms %s%n", (System.nanoTime() - start) / 1e6, raw);
        assertEquals(2, raw.charcoal(), "the ore wants two pieces in the pot");
        assertTrue(raw.blast() && raw.fuelShort() > 0 && raw.stillK() < raw.needK() && raw.needK() < raw.blownK(), raw.toString());
        assertEquals(0, CrucibleTrial.pour(cold(4, 0)).most(), "no charcoal, no copper");

        FurnaceModel charged = cold(4, 2);
        CrucibleTrial.Plan plan = CrucibleTrial.plan(charged, PARAMS);
        PourEstimate pour = CrucibleTrial.pour(charged);
        assertEquals(0, plan.charcoal());
        assertEquals(raw.fuelShort(), plan.fuelShort());
        assertTrue(burn(cold(4, 2), plan.fuelShort() - 1, true)[0] < CrucibleTrial.POURING_SECONDS, "one piece less does not do");
        assertEquals(0, burn(cold(4, 2), 16, false)[0], "nor does any amount without the blast");
        double[] real = burn(cold(4, 2), plan.fuelShort(), true);
        assertTrue(real[0] >= CrucibleTrial.POURING_SECONDS, "what it asked for melts the charge");
        assertTrue(!pour.exact() && pour.sure() <= real[1] && real[1] <= pour.most(), pour + " brackets " + real[1]);
        // A charge half a per cent richer looks the same, so it is given the same bounds.
        FurnaceModel richer = cold(4, 2);
        richer.setContents(richer.contents().plus(TRTRSubstances.COPPER, 0.1));
        assertEquals(pour, CrucibleTrial.pour(richer));
    }

    /** 坩埚自己的那份状态搬到另一座炉子里，接着炼出来的和没搬一样：料、化过多少、受过几次冷热都跟着走。 */
    @Test
    void aCrucibleCarriesItsOwnStateToAnotherFurnace() {
        FurnaceModel stayed = cold(4, 2);
        Crucible pot = new Crucible(stayed);
        for (int heat = 0; heat < 3; heat++) {
            pot.second(Crucible.HOT_K + 1);
            pot.second(Crucible.COLD_K - 1);
        }
        pot.step(1500, false); // melted, then let go solid
        FurnaceModel elsewhere = new FurnaceModel();
        Crucible moved = new Crucible(elsewhere);
        moved.restore(pot.state(700));
        assertTrue(moved.frozen(700) && moved.onceMolten() == pot.onceMolten() && moved.heatsLeft() == Crucible.HEATS - 3, "what it has been through goes with it");
        for (Crucible each : new Crucible[] {pot, moved}) each.step(1500, true);
        assertEquals(pot.contents().asMap(), moved.contents().asMap());
        assertEquals(pot.pourable(), moved.pourable());

    }
}
