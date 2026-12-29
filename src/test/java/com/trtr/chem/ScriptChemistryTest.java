package com.trtr.chem;

import static org.junit.jupiter.api.Assertions.*;

import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

/** 脚本入口（docs/029 KubeJS）：用字符串和数值定义物质、反应、混合物。 */
class ScriptChemistryTest {

    @Test
    void substancesAreDefinedOnceAndFoundWithOrWithoutNamespace() {
        Substance zinc = ScriptChemistry.substance("trtr:unit_zinc", "Zn", 693, 1180, 0xb8c0c8, 7.14);
        assertSame(zinc, TRTRSubstances.byId("unit_zinc"));
        assertSame(zinc, ScriptChemistry.substance("unit_zinc", "Zn", 1, 2, 0, 1), "defining again returns the first");
        assertSame(zinc, ScriptChemistry.require("trtr:unit_zinc"));
        assertEquals(65.38, zinc.molarMass(), 1e-6);
        assertSame(TRTRSubstances.COPPER, ScriptChemistry.require("copper"));
        assertThrows(IllegalArgumentException.class, () -> ScriptChemistry.require("unit_no_such_thing"));
        assertThrows(IllegalArgumentException.class, () -> ScriptChemistry.key(" "));
    }

    @Test
    void aScriptedReactionSolvesLikeABuiltInOne() {
        ScriptChemistry.substance("unit_zn", "Zn", 693, 1180, 0xb8c0c8, 7.14);
        ScriptChemistry.substance("unit_zno", "ZnO", 2247, Double.NaN, 0xf4f4f0, 5.61);
        Reaction reduction = ScriptChemistry.reaction("unit_zinc_oxide_reduction",
                Map.of("unit_zno", 1.0, "trtr:carbon", 1.0), Map.of("unit_zn", 1.0, "carbon_monoxide", 1.0), 1220, 0, null);
        assertTrue(ScriptChemistry.reactions().contains(reduction));
        assertEquals(Double.MAX_VALUE, reduction.condition().maxTempK(), "0 means no upper limit");

        Mixture charge = ScriptChemistry.mixture(Map.of("unit_zno", 2.0, "carbon", 5.0));
        assertEquals(Heat.AMBIENT_K, charge.temperatureK());
        assertFalse(reduction.applicableTo(charge), "nothing happens cold");
        Mixture hot = reduction.solve(charge.atTemperature(1300)).output();
        assertEquals(2.0, hot.amountOf(ScriptChemistry.require("unit_zn")), 1e-9);
        assertEquals(3.0, hot.amountOf(TRTRSubstances.CARBON), 1e-9);
        assertEquals(0.0, hot.amountOf(ScriptChemistry.require("unit_zno")), 1e-9);
    }

    @Test
    void unbalancedOrMalformedReactionsAreRefused() {
        ScriptChemistry.substance("unit_zn2", "Zn", 693, 1180, 0, 7.14);
        ScriptChemistry.substance("unit_zno2", "ZnO", 2247, Double.NaN, 0, 5.61);
        int before = ScriptChemistry.reactions().size();
        assertThrows(IllegalArgumentException.class, () -> ScriptChemistry.reaction("unit_alchemy",
                Map.of("unit_zno2", 1), Map.of("unit_zn2", 1), 300, 0, null), "oxygen cannot vanish");
        assertThrows(IllegalArgumentException.class, () -> ScriptChemistry.reaction("unit_half",
                Map.of("unit_zno2", 0.5, "carbon", 0.5), Map.of("unit_zn2", 0.5, "carbon_monoxide", 0.5), 300, 0, null));
        assertThrows(IllegalArgumentException.class, () -> ScriptChemistry.reaction("unit_unknown",
                Map.of("unit_nothing", 1), Map.of("unit_zn2", 1), 300, 0, null));
        assertEquals(before, ScriptChemistry.reactions().size(), "a refused reaction is not registered");

        ScriptChemistry.reaction("unit_twice", Map.of("unit_zno2", 1, "carbon", 1), Map.of("unit_zn2", 1, "carbon_monoxide", 1), 300, 0, null);
        assertThrows(IllegalArgumentException.class, () -> ScriptChemistry.reaction("unit_twice",
                Map.of("unit_zno2", 1, "carbon", 1), Map.of("unit_zn2", 1, "carbon_monoxide", 1), 300, 0, null));
    }

    @Test
    void catalystsAndTemperatureWindowsAreKept() {
        Reaction reaction = ScriptChemistry.reaction("unit_catalysed_combustion",
                Map.of("carbon_monoxide", 2, "oxygen", 1), Map.of("carbon_dioxide", 2), 400, 900, "copper_oxide");
        assertEquals(400, reaction.condition().minTempK());
        assertEquals(900, reaction.condition().maxTempK());
        assertSame(TRTRSubstances.COPPER_OXIDE, reaction.condition().catalyst());
    }

    @Test
    void appendedReactionsComeAfterTheExistingOnes() {
        ReactionRegistry base = TRTRReactions.crucibleRegistry();
        Reaction extra = ScriptChemistry.reaction("unit_appended", Map.of("carbon", 1, "oxygen", 1), Map.of("carbon_dioxide", 1), 5000, 0, null);
        ReactionRegistry appended = ScriptChemistry.appended(base, List.of(extra));
        assertEquals(base.all().size() + 1, appended.all().size());
        assertEquals(base.all(), appended.all().subList(0, base.all().size()));
        assertSame(extra, appended.all().get(base.all().size()));
        assertEquals(TRTRReactions.crucibleRegistry().all().size(), base.all().size(), "the base table is not modified");
    }
}
