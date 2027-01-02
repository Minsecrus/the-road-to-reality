package com.trtr.process;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.trtr.chem.Heat;
import com.trtr.process.Refrigeration.Refrigerant;
import com.trtr.process.Refrigeration.Setting;
import org.junit.jupiter.api.Test;

/**
 * 制冷的数（docs/051）。只测会不声不响错掉的几条：制冷量跟着温差走而不是定值，
 * 冷库的热平衡收敛到该收敛的地方，保质期标尺和冰窖对得上。
 */
class RefrigerationRulesTest {
    @Test
    void theColdFollowsTheLiftNotAFlatNumber() {
        double chill = Refrigeration.cop(Refrigerant.AMMONIA, Setting.CHILL.evaporatingK(), Refrigeration.WATER_COOLED_K);
        double freeze = Refrigeration.cop(Refrigerant.AMMONIA, Setting.FREEZE.evaporatingK(), Refrigeration.WATER_COOLED_K);
        double warmHead = Refrigeration.cop(Refrigerant.AMMONIA, Setting.CHILL.evaporatingK(), Refrigeration.AIR_COOLED_K);
        assertTrue(chill > freeze, "A smaller lift buys more cold: " + chill + " vs " + freeze);
        assertTrue(chill > warmHead, "A cooler head buys more cold: " + chill + " vs " + warmHead);
        // Single-stage plants of this kind reach four to five times their work at chilling duty, under three at freezing.
        assertTrue(chill > 3.5 && chill < 5.5, "chill COP " + chill);
        assertTrue(freeze > 1.8 && freeze < 3.2, "freeze COP " + freeze);
        // The work asked of the shaft is the duty divided by that, and the two are each other's inverse.
        double watts = Refrigeration.workWatts(Refrigerant.AMMONIA, 20_000, Setting.CHILL.evaporatingK(), Refrigeration.WATER_COOLED_K);
        assertEquals(20_000, watts * chill, 1e-6);
    }

    @Test
    void carbonDioxideDiesAboveItsCriticalPoint() {
        double cold = Setting.CHILL.evaporatingK();
        assertTrue(Refrigeration.cop(Refrigerant.CARBON_DIOXIDE, cold, Refrigeration.WATER_COOLED_K) > 0, "water-cooled it works");
        assertEquals(0, Refrigeration.cop(Refrigerant.CARBON_DIOXIDE, cold, Refrigeration.AIR_COOLED_K),
                "45 °C is above 31 °C: the vapour will not liquefy at all");
        assertTrue(Refrigeration.cop(Refrigerant.AMMONIA, cold, Refrigeration.AIR_COOLED_K) > 0, "ammonia does not care");
        assertTrue(Refrigeration.dutyJoules(Refrigerant.AMMONIA, 10_000, cold, Refrigeration.WATER_COOLED_K, 0) == 0,
                "an empty machine makes no cold");
    }

    @Test
    void aRoomSettlesWhereTheColdMeetsTheLeak() {
        // Ten cells, every face insulated: pull down from the ambient and the room stops at the coil's reach.
        double floor = Setting.CHILL.evaporatingK() + Refrigeration.APPROACH_K;
        double inside = Heat.AMBIENT_K;
        for (int second = 0; second < 2000; second++) {
            double leak = Refrigeration.leakWatts(30, 0, inside, Heat.AMBIENT_K);
            double duty = inside > floor + 0.5 ? 10 * Refrigeration.PULLDOWN_WATTS_PER_CELL + leak : leak;
            inside = Refrigeration.roomStep(inside, duty, leak, 10, floor);
        }
        assertEquals(floor, inside, 0.5, "the room reaches the coil and stops there");
        // Switch the machine off and the same room creeps back to the ambient; a plain-walled one far faster.
        double insulated = inside;
        double plain = inside;
        for (int second = 0; second < 600; second++) {
            insulated = Refrigeration.roomStep(insulated, 0, Refrigeration.leakWatts(30, 0, insulated, Heat.AMBIENT_K), 10, floor);
            plain = Refrigeration.roomStep(plain, 0, Refrigeration.leakWatts(0, 30, plain, Heat.AMBIENT_K), 10, floor);
        }
        // Newton: what is left of the cold dies away exponentially, at a pace that goes as the walls leak.
        double leaks = Refrigeration.leakWatts(0, 30, 280, 290) / Refrigeration.leakWatts(30, 0, 280, 290);
        double faster = Math.log((Heat.AMBIENT_K - inside) / (Heat.AMBIENT_K - plain)) / Math.log((Heat.AMBIENT_K - inside) / (Heat.AMBIENT_K - insulated));
        assertEquals(leaks, faster, 0.02 * leaks, "the uninsulated store warms up first: " + plain + " vs " + insulated);
        assertTrue(insulated < Heat.AMBIENT_K, "but neither is back to the ambient yet");
    }

    @Test
    void theSpoilageScaleRunsFromTheIceCellarToTheFreezer() {
        assertEquals(1, Refrigeration.spoilageFactor(Heat.AMBIENT_K), 1e-9, "the ambient is the unit");
        assertTrue(Refrigeration.spoilageFactor(300) < 1, "hotter than the ambient does not keep food longer");
        // The ice cellar has always kept food ten times as long; that is this scale's value at 272 K.
        assertEquals(10, Math.round(Refrigeration.spoilageFactor(Refrigeration.ICE_CELLAR_K)));
        assertTrue(Refrigeration.spoilageFactor(277) > 5 && Refrigeration.spoilageFactor(277) < 7,
                "a chilled store at +4 °C: " + Refrigeration.spoilageFactor(277));
        // Below −18 °C microbial growth stops, so the scale stops with it.
        assertEquals(Refrigeration.spoilageFactor(255), Refrigeration.spoilageFactor(200), 1e-9);
        assertTrue(Refrigeration.spoilageFactor(255) > 40, "frozen meat keeps months, not days");
    }

    @Test
    void anIceCanTakesTheHeatOfItsWaterAndItsFreezing() {
        double fromAmbient = Refrigeration.iceCanJoules(Heat.AMBIENT_K);
        double fromFreezing = Refrigeration.iceCanJoules(273);
        assertEquals(Refrigeration.ICE_CAN_KG * Refrigeration.FUSION_KJ_PER_KG * 1000, fromFreezing, 1e-6,
                "water already at 0 °C only has to give up its latent heat");
        assertTrue(fromAmbient > fromFreezing, "warm water costs more");
        // What the plant draws from the shaft per tonne, for comparison with the 50-80 kWh/t of a real block-ice plant.
        double work = fromAmbient / Refrigeration.cop(Refrigerant.AMMONIA, Setting.BRINE.evaporatingK(), Refrigeration.WATER_COOLED_K);
        double kwhPerTonne = work / 3.6e6 * (1000 / Refrigeration.ICE_CAN_KG);
        assertTrue(kwhPerTonne > 20 && kwhPerTonne < 60, "kWh a tonne: " + kwhPerTonne);
    }
}
