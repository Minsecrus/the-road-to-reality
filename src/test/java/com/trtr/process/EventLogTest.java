package com.trtr.process;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

/** 事件记录：谁先动的、前后各多久、看过之前不许盖掉。 */
class EventLogTest {
    @Test
    void theFirstOneIsKeptUntilSomebodyHasSeenIt() {
        EventLog<String> log = new EventLog<>();
        long tick = 0;
        for (int second = 0; second < 400; second++) log.second(tick += 20, Map.of("volts", (byte) 70, "pump", (byte) 0));
        assertFalse(log.triggered());
        assertTrue(log.alarm("pump", tick + 3, true), "The pump's breaker goes first");
        assertFalse(log.alarm("lamp", tick + 3, true), "Of two in the same instant only one is called first,");
        assertFalse(log.alarm("volts", tick + 11, true));
        assertEquals(List.of("pump", "lamp", "volts"), log.lanes().stream().map(Map.Entry::getKey).toList(), "in the order they went");
        assertEquals(List.of(1, 1, 2), log.lanes().stream().map(lane -> lane.getValue().order()).toList(), "though they share the place");
        long went = tick;
        log.alarm("pump", tick + 30, false);
        for (int second = 0; second < 1000; second++) log.second(tick += 20, Map.of("volts", (byte) 20, "pump", (byte) 0, "lamp", (byte) 0));
        assertTrue(log.held(), "Two minutes on it has stopped");
        assertFalse(log.alarm("volts", tick, true), "and nothing more is written over it");
        byte[] volts = log.curve(log.lanes().get(2).getValue());
        assertEquals(70, volts[0], "what it was before is there,");
        assertEquals(20, volts[EventLog.LENGTH - 1], "and what came after");
        assertEquals(went, log.wroteAt() - 20L * EventLog.AFTER);
        assertEquals("pump", log.first());
        assertEquals(List.of(new EventLog.Mark(went + 3, true), new EventLog.Mark(went + 30, false)), log.lanes().getFirst().getValue().marks());

        log.acknowledge();
        log.second(tick += 20, Map.of("volts", (byte) 50));
        assertEquals(1, log.lanes().size(), "What has been taken off the wall is off the record");
        byte[] resumed = log.curve(log.lanes().getFirst().getValue());
        assertEquals(50, resumed[EventLog.LENGTH - 1]);
        assertEquals(EventLog.BLANK, resumed[EventLog.LENGTH - 2], "the time it stood still is left white");
        assertTrue(log.alarm("volts", tick, true), "and the next trouble has a first of its own");
    }
}
