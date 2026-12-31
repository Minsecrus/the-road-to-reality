package com.trtr.compat.recipes;

import static org.junit.jupiter.api.Assertions.*;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.stream.Stream;

import com.trtr.chem.Notation;
import com.trtr.chem.Reaction;
import com.trtr.process.Crucible;
import org.junit.jupiter.api.Test;

/**
 * docs/028 配方查看器的描述层里不依赖 Minecraft 的部分：条目 id 可用、反应列全。
 * 要用物品注册表的类别（陶窑、浇铸、锻打等）由游戏测试 CompatViewerGameTests 覆盖。
 */
class ProcessDescriptionTest {
    @Test
    void entryIdsAreUniqueAndUsableInResourceLocations() {
        Set<String> seen = new HashSet<>();
        for (ProcessEntry entry : PureProcesses.all()) {
            assertTrue(entry.id().matches("[a-z0-9_./-]+"), "Bad id " + entry.id());
            assertTrue(seen.add(entry.category() + "/" + entry.id()), "Duplicate id " + entry.id());
            assertFalse(entry.conditions().isEmpty(), entry.id() + " needs a conditions line");
        }
    }

    /** 设备会做的反应都查得到，方程式写全，温度下限与规则一致。 */
    @Test
    void everyRegisteredReactionIsListedWithItsWindow() {
        Map<String, ProcessEntry> entries = new HashMap<>();
        for (ProcessEntry entry : PureProcesses.all()) {
            if (entry.category() == ProcessCategory.REACTION) entries.put(entry.id(), entry);
        }
        Set<String> listed = new HashSet<>();
        for (Reaction reaction : PureProcesses.allReactions()) {
            if (!listed.add(reaction.id())) continue; // two modules may define one reaction; the first is listed
            ProcessEntry entry = entries.get(reaction.id());
            assertNotNull(entry, reaction.id());
            String equation = ((Arg.Equation) entry.conditions().get(1).args().get(0)).text();
            Stream.concat(reaction.reactants().keySet().stream(), reaction.products().keySet().stream()).forEach(substance ->
                    assertTrue(equation.contains(Notation.formula(substance.formula())), equation));
            if (reaction.condition().minTempK() > 0) {
                assertEquals(reaction.condition().minTempK(), entry.temperatureK(), 1e-9, reaction.id());
            }
        }
        for (Reaction reaction : Crucible.reactions().all()) assertTrue(listed.contains(reaction.id()), reaction.id());
        assertEquals(listed.size(), entries.size());
    }
}
