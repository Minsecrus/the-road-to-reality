package com.trtr.process;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.trtr.chem.Heat;
import com.trtr.chem.IronworksChemistry;
import com.trtr.chem.Mixture;
import com.trtr.chem.Oils;
import com.trtr.chem.Substance;
import com.trtr.chem.TRTRSubstances;
import com.trtr.process.EngineRules.Cycle;
import com.trtr.process.EngineRules.Model;
import com.trtr.process.EngineRules.Motor;
import org.junit.jupiter.api.Test;

/** 内燃机：碳不多不少、热量对得上账、冷却真的管用、什么油配什么机器。 */
class EngineRulesTest {
    private static Mixture oil(Substance substance, double mol) {
        return Mixture.of(Heat.AMBIENT_K, substance, mol);
    }

    private static Motor motor(Model model, Mixture fuel) {
        Motor motor = new Motor(model);
        motor.addFuel(fuel);
        motor.addOil(EngineRules.SUMP_MB);
        motor.addWater(model.waterMb);
        return motor;
    }

    @Test
    void theFuelIsAccountedForInHeatAndInCarbon() {
        Motor motor = motor(Model.PETROL_ENGINE, oil(Oils.OCTANE, 20));
        assertTrue(motor.crank(1000), motor.stopped());
        Mixture exhaust = Mixture.empty(Heat.AMBIENT_K);
        for (int second = 0; second < 300; second++) exhaust = exhaust.plusAll(motor.step(0.5, Heat.AMBIENT_K));
        double burnt = 20 - motor.fuel().amountOf(Oils.OCTANE);
        assertEquals(300 * Model.PETROL_ENGINE.heatWatts(0.5), Oils.joules(oil(Oils.OCTANE, burnt)), 1);
        assertEquals(8 * burnt, exhaust.amountOf(TRTRSubstances.CARBON_DIOXIDE) + exhaust.amountOf(TRTRSubstances.CARBON_MONOXIDE), 1e-6);
        assertTrue(exhaust.amountOf(TRTRSubstances.CARBON_MONOXIDE) > 0.1 * burnt, "a petrol engine poisons the air");
    }

    @Test
    void waterKeepsItAliveAndDrynessKillsIt() {
        for (Model model : Model.values()) {
            if (model.cycle == Cycle.GAS) continue;
            Motor cooled = motor(model, oil(model.cycle == Cycle.SPARK ? Oils.OCTANE : Oils.HEXADECANE, 1000));
            cooled.setRadiator(true);
            cooled.crank(1000);
            for (int second = 0; second < 3600; second++) cooled.step(1, Heat.AMBIENT_K);
            assertTrue(cooled.running() && cooled.kelvin() < EngineRules.BOIL_K && cooled.freeWaterMb() < 1, model + " with a radiator: " + cooled.kelvin() + " K");

            Motor dry = motor(model, oil(model.cycle == Cycle.SPARK ? Oils.OCTANE : Oils.HEXADECANE, 1000));
            dry.crank(1000);
            int seconds = 0;
            while (dry.running() && seconds < 3600) {
                dry.step(1, Heat.AMBIENT_K);
                seconds++;
            }
            assertEquals("seized", dry.stopped(), model + " boiled dry");
            assertTrue(seconds > 60, model + " gives time to notice: " + seconds + " s");
            assertFalse(dry.crank(1000));
            dry.repair();
            dry.addWater(1000);
            assertTrue(dry.crank(1000), "a new piston puts it right");
        }
    }

    @Test
    void everyEngineWantsItsOwnFuel() {
        assertNull(motor(Model.PETROL_ENGINE, oil(Oils.OCTANE, 10)).trouble());
        assertEquals("heavy_fuel", motor(Model.PETROL_ENGINE, oil(Oils.HEXADECANE, 10)).trouble());
        assertNull(motor(Model.DIESEL_ENGINE, oil(Oils.DODECANE, 10)).trouble());
        assertEquals("light_fuel", motor(Model.DIESEL_ENGINE, oil(Oils.OCTANE, 10)).trouble());
        Motor mixed = motor(Model.DIESEL_ENGINE, oil(Oils.HEXADECANE, 100).plus(Oils.OCTANE, 40));
        mixed.setRadiator(true);
        assertTrue(mixed.crank(1000) && mixed.knocking());

        Mixture coalGas = oil(TRTRSubstances.HYDROGEN, 5).plus(IronworksChemistry.METHANE, 3).plus(TRTRSubstances.CARBON_MONOXIDE, 1);
        Mixture topGas = oil(TRTRSubstances.CARBON_MONOXIDE, 5).plus(TRTRSubstances.CARBON_DIOXIDE, 4).plus(TRTRSubstances.byId("nitrogen"), 11);
        Motor strong = new Motor(Model.GAS_ENGINE), weak = new Motor(Model.GAS_ENGINE);
        strong.takeGas(coalGas);
        weak.takeGas(topGas);
        assertTrue(strong.crank(1000) && weak.crank(1000) && weak.strength() < strong.strength(), "lean gas, less power");
        weak.drainFuel();
        weak.takeGas(oil(TRTRSubstances.CARBON_DIOXIDE, 10).plus(TRTRSubstances.CARBON_MONOXIDE, 1));
        weak.stop("cold");
        assertFalse(weak.crank(1000));
        assertEquals("lean_gas", weak.stopped());
    }
}
