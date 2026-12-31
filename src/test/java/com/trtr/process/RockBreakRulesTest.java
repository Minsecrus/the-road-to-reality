package com.trtr.process;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.trtr.process.RoofStability.RockClass;
import org.junit.jupiter.api.Test;

/** 矿柱把顶板跨度打断（docs/019 二）。 */
class RockBreakRulesTest {
    @Test
    void aPropInTheMiddleBreaksUpTheSpan() {
        boolean[][] roof = new boolean[3][3];
        for (boolean[] row : roof) java.util.Arrays.fill(row, true);
        assertEquals(3, RoofStability.run(roof, 0, 0, true));
        assertTrue(RoofStability.unstable(RockClass.WEAK, roof, 1, 1));
        assertTrue(RoofStability.unstable(RockClass.WEAK, roof, 0, 2));
        // 木支柱撑住正上方和四邻，只剩四个角
        roof[1][1] = roof[0][1] = roof[2][1] = roof[1][0] = roof[1][2] = false;
        for (int x = 0; x < 3; x++) {
            for (int z = 0; z < 3; z++) assertFalse(RoofStability.unstable(RockClass.WEAK, roof, x, z));
        }
        assertEquals(1, RoofStability.run(roof, 0, 0, true));
        assertEquals(0, RoofStability.run(roof, 1, 1, true));
    }
}
