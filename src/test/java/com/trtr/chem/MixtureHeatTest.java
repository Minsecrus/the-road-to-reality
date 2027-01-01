package com.trtr.chem;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

/** 倒在一起的两份料，物质和热量都不多不少。 */
class MixtureHeatTest {
    @Test
    void pouringTogetherKeepsMatterAndHeat() {
        Mixture hot = Mixture.of(1400, TRTRSubstances.COPPER, 10);
        Mixture cold = Mixture.of(293, TRTRSubstances.CALCIUM_CARBONATE, 4);
        Mixture both = hot.mixedWith(cold);
        assertEquals(hot.totalMass() + cold.totalMass(), both.totalMass(), 1e-9);
        assertEquals(hot.heatCapacity() * 1400 + cold.heatCapacity() * 293, both.heatCapacity() * both.temperatureK(), 1e-6);
        assertEquals(both.temperatureK(), cold.mixedWith(hot).temperatureK(), 1e-9, "either way round");
        assertEquals(83.5, cold.heatCapacity() / 4, 1, "calcium carbonate as measured");
        assertEquals(293, hot.mixedWith(Mixture.empty(500)).warmed(-10 * 25.9 * (1400 - 293)).temperatureK(), 1e-6);
    }
}
