package com.trtr.vacuum;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.trtr.vacuum.VacuumRules.Getter;
import com.trtr.vacuum.VacuumRules.Grade;
import com.trtr.vacuum.VacuumRules.Load;
import com.trtr.vacuum.ValveRules.Anode;
import com.trtr.vacuum.ValveRules.Cathode;
import org.junit.jupiter.api.Test;

/** 算式抄错一个指数，游戏里看不出来：拿真的管子、真的玻璃、NIST 的表对一遍。 */
class VacuumRulesTest {
    /** 对照 1920 年代的 UV-201A：a = 6.3e-6 A/V^1.5，μ = 8，灯丝 1.25 W。尺寸相近，数也该相近。 */
    @Test
    void aReceivingTriodeComesOutLikeTheRealOne() {
        double mu = ValveRules.mu(Anode.NICKEL, 1, 2);
        double a = ValveRules.perveance(Cathode.THORIATED, 1, Anode.NICKEL, 1, 2);
        assertEquals(8, mu, 1);
        assertTrue(a > 6.3e-6 / 2 && a < 6.3e-6 * 2, "a = " + a);
        assertEquals(1.25, ValveRules.filamentWatts(Cathode.THORIATED, 1, Anode.NICKEL), 0.5);
        // The form the circuits use: Ia = a·(Va + μ·Vg)^1.5. 90 V and −4.5 V give a few milliamperes, −20 V cuts it off.
        assertEquals(2.5e-3, a * Math.pow(90 - 4.5 * mu, 1.5), 1.5e-3);
        assertTrue(90 - 20 * mu < 0);
    }

    private static Grade exhausted(double speed, double floor, int bake, int glow, Anode anode, Getter getter) {
        Load load = Load.of(1, anode.highVoltage ? VacuumRules.LARGE_METAL_GAS : VacuumRules.SMALL_METAL_GAS, false, false);
        for (int i = 0; i < 20; i++) load.step(speed, floor, 0, 0, 1);
        for (int i = 0; i < bake; i++) load.step(speed, floor, 1, 0, 1);
        for (int i = 0; i < glow; i++) load.step(speed, floor, 1, 1, 1);
        assertFalse(load.burnt, "The filament was lit in a vacuum");
        return VacuumRules.grade(load.sealedPa(getter, 1), anode, 1);
    }

    /** 两条路：普通油泵加消气剂，或者扩散泵加冷阱。大管子只有后一条。 */
    @Test
    void bakingAndGettersOrABetterPump() {
        double rotary = VacuumRules.ROTARY_L_PER_S, oil = VacuumRules.ROTARY_PA, jet = VacuumRules.DIFFUSION_L_PER_S;
        double bare = VacuumRules.diffusionPa(VacuumRules.WARM_K), cold = VacuumRules.diffusionPa(VacuumRules.LIQUID_AIR_K);
        assertEquals(Grade.HARD, exhausted(rotary, oil, 90, 60, Anode.NICKEL, Getter.MAGNESIUM));
        assertEquals(Grade.DEAD, exhausted(rotary, oil, 0, 5, Anode.NICKEL, Getter.MAGNESIUM), "The water on the glass comes out later");
        assertEquals(Grade.DEAD, exhausted(rotary, oil, 90, 60, Anode.NICKEL, Getter.NONE));
        assertEquals(Grade.HARD, exhausted(jet, cold, 150, 120, Anode.NICKEL, Getter.NONE));
        assertEquals(Grade.HARD, exhausted(jet, cold, 200, 150, Anode.MOLYBDENUM, Getter.NONE));
        assertEquals(Grade.DEAD, exhausted(jet, bare, 200, 150, Anode.MOLYBDENUM, Getter.NONE), "Mercury vapour streams back past an empty trap");
    }

    @Test
    void theLeadsMustExpandLikeTheGlass() {
        assertTrue(ValveRules.sealHolds("soda_lime", ValveRules.PLATINUM_EXPANSION, true));
        assertTrue(ValveRules.sealHolds("borosilicate", ValveRules.TUNGSTEN_EXPANSION, true));
        assertFalse(ValveRules.sealHolds("borosilicate", ValveRules.PLATINUM_EXPANSION, true));
        assertFalse(ValveRules.sealHolds("soda_lime", ValveRules.COPPER_EXPANSION, true));
        assertTrue(ValveRules.sealHolds("lead", ValveRules.sheathedExpansion(ValveRules.nickelIronExpansion(44)), true));
        assertFalse(ValveRules.sealHolds("lead", ValveRules.sheathedExpansion(ValveRules.nickelIronExpansion(54)), true), "What garnierite gives by itself");
    }

    /** 质量衰减系数，60 keV，cm²/g（NIST XCOM）。 */
    @Test
    void xRaysAreStoppedAsTheTablesSay() {
        double[][] table = {{26.982, 0.278}, {40.078, 0.658}, {55.845, 1.205}, {63.546, 1.593}, {183.84, 3.713}, {207.2, 5.021}};
        for (double[] row : table) assertEquals(row[1], XRayRules.attenuation(row[0], 60), 0.2 * row[1], "A = " + row[0]);
    }
}
