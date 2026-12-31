package com.trtr.process;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Map;

import org.junit.jupiter.api.Test;

/** docs/021 一（文明等级表）、六（范围）。 */
class CivLedgerTest {
    private static final String SERVER = CivLedger.SERVER;

    @Test
    void serverScopeSharesOneLevelAndTeamScopeKeepsThemApart() {
        CivLedger ledger = new CivLedger();
        assertTrue(ledger.raise("red", 3, true));
        assertTrue(ledger.raise("blue", 1, true));
        assertEquals(3, ledger.level("red", true));
        assertEquals(1, ledger.level("blue", true));
        assertEquals(0, ledger.level(SERVER, true), "players without a team have their own record");
        assertEquals(3, ledger.worldLevel(), "world content follows the most advanced team");
        // 改回全服共享：人人都是最高值
        assertEquals(3, ledger.level("blue", false));
        assertEquals(3, ledger.level(SERVER, false));
        assertFalse(ledger.raise(SERVER, 3, false));
        assertTrue(ledger.raise(SERVER, 4, false));
        assertEquals(1, ledger.level("blue", true), "team records are untouched by a server-wide milestone");
    }

    @Test
    void adminCanLowerTheLevel() {
        CivLedger ledger = new CivLedger();
        ledger.raise("red", 5, true);
        ledger.raise(SERVER, 2, true);
        assertEquals(5, ledger.set(SERVER, 1, false), "returns the level before the change");
        assertEquals(1, ledger.worldLevel(), "a server-wide set caps every record");
        assertEquals(1, ledger.level("red", true));
        ledger.set("red", 6, true);
        assertEquals(6, ledger.worldLevel());
        assertEquals(1, ledger.level(SERVER, true), "a team set leaves the others alone");
        ledger.set("red", 0, true);
        assertEquals(Map.of(SERVER, 1), ledger.snapshot());
    }

    @Test
    void snapshotRoundTripsAndDropsZeroes() {
        CivLedger ledger = new CivLedger();
        ledger.raise(SERVER, 2, true);
        ledger.raise("red", 4, true);
        CivLedger loaded = new CivLedger(ledger.snapshot());
        assertEquals(2, loaded.level(SERVER, true));
        assertEquals(4, loaded.level("red", true));
        assertEquals(ledger.snapshot(), loaded.snapshot());
        assertTrue(new CivLedger(Map.of(SERVER, 0, "blue", 0)).snapshot().isEmpty());
        assertEquals(CivLedger.MAX_LEVEL, new CivLedger(Map.of(SERVER, 42)).worldLevel(), "bad saved values are clamped");
    }
}
