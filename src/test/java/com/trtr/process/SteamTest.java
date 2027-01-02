package com.trtr.process;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import org.junit.jupiter.api.Test;

/** 蒸汽表上的数，和一张汽网：近处的先暖，细长的管子送不远，不够分的时候压力掉下来，谁也不多给、不多拿。 */
class SteamTest {
    @Test
    void steamTablesAndTheMain() {
        assertEquals(373, Steam.saturationK(1), 1);
        assertEquals(474.6, Steam.saturationK(16), 1.5);
        assertEquals(6, Steam.saturationAtm(Steam.saturationK(6)), 1e-6);
        // Isentropic drops off the tables: 16 atm to a 60 °C condenser about 690 kJ/kg, to 1.5 atm about 410.
        assertEquals(690, Steam.work(Steam.saturationK(16), 333), 40);
        assertEquals(410, Steam.work(Steam.saturationK(16), Steam.saturationK(1.5)), 25);

        PipeFlow.Bore wide = new PipeFlow.Bore(0.1, 100), thin = new PipeFlow.Bore(0.05, 100);
        Steam.Load near = new Steam.Load(1, 0, 1e9, 1500, 290), far = new Steam.Load(2, 0, 1e9, 1500, 290);
        for (PipeFlow.Bore bore : List.of(wide, thin)) {
            List<Steam.Pipe> pipes = List.of(new Steam.Pipe(0, 1, bore.resistance(20)), new Steam.Pipe(1, 2, bore.resistance(200)));
            Steam.Flow rich = Steam.solve(3, pipes, List.of(new Steam.Feed(0, 1.5, 1e6)), List.of(near, far));
            assertEquals(rich.fed()[0], rich.taken()[0] + rich.taken()[1], 1, "what goes in comes out");
            assertTrue(rich.atm()[0] > rich.atm()[1] && rich.atm()[1] > rich.atm()[2]);
            if (bore == wide) assertTrue(rich.taken()[1] > 0.9 * rich.taken()[0], "a wide main heats the far end as well");
            else assertTrue(rich.taken()[1] < 0.9 * rich.taken()[0], "a thin one does not: " + rich.taken()[1] + " of " + rich.taken()[0]);
            Steam.Flow poor = Steam.solve(3, pipes, List.of(new Steam.Feed(0, 1.5, 1e5)), List.of(near, far));
            assertTrue(poor.fed()[0] <= 1e5 && poor.fed()[0] > 0.9e5 && poor.atm()[0] < 1, "short of steam the pressure falls until what is given will do: " + poor.fed()[0] + " W at " + poor.atm()[0]);
        }
        // The turbine's leavings first, the reducing valve only for what is wanting; a shut valve cuts the far end off.
        List<Steam.Feed> two = List.of(new Steam.Feed(0, 1.5, 1e5), new Steam.Feed(0, 1.3, 1e6));
        Steam.Flow both = Steam.solve(2, List.of(new Steam.Pipe(0, 1, wide.resistance(20))), two, List.of(near));
        assertTrue(both.fed()[0] > 0.9e5 && both.fed()[1] > 1e4 && both.atm()[0] < 1.31);
        Steam.Flow shut = Steam.solve(2, List.of(new Steam.Pipe(0, 1, Double.POSITIVE_INFINITY)), two, List.of(near));
        assertEquals(0, shut.taken()[0], 1e-6);
        assertEquals(0, shut.atm()[1], 1e-6);
    }
}
