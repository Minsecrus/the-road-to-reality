package com.trtr.process;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import com.trtr.chem.Heat;
import com.trtr.chem.LimeChemistry;
import com.trtr.chem.Mixture;
import com.trtr.chem.Substance;
import com.trtr.chem.TRTRSubstances;
import com.trtr.process.GlassRules.GlassColor;
import com.trtr.process.GlassRules.GlassType;
import com.trtr.process.GlassRules.Wall;
import org.junit.jupiter.api.Test;

/** 玻璃（docs/013 玻璃）：配方表、熔制温度、颜色、吹制、退火。 */
class GlassRulesTest {
    private static final double EPS = 1e-9;

    @Test
    void batchesFollowTheSixOneOneRecipe() {
        // docs/013: 钾玻璃 SiO2 6 + K2CO3 1 + CaCO3 1；钠钙玻璃 SiO2 6 + Na2CO3 1 + CaCO3 1。
        Mixture potash = GlassRules.potashBatch(false);
        assertEquals(6, potash.amountOf(TRTRSubstances.SILICA) / potash.amountOf(LimeChemistry.POTASSIUM_CARBONATE), EPS);
        assertEquals(1, potash.amountOf(TRTRSubstances.CALCIUM_CARBONATE) / potash.amountOf(LimeChemistry.POTASSIUM_CARBONATE), EPS);
        Mixture soda = GlassRules.sodaBatch(false);
        assertEquals(6, soda.amountOf(TRTRSubstances.SILICA) / soda.amountOf(LimeChemistry.SODIUM_CARBONATE), EPS);
        assertEquals(1, soda.amountOf(TRTRSubstances.CALCIUM_CARBONATE) / soda.amountOf(LimeChemistry.SODIUM_CARBONATE), EPS);
        assertTrue(GlassRules.chargeable(potash));
        assertTrue(GlassRules.chargeable(soda));
        assertFalse(GlassRules.chargeable(Mixture.of(Heat.AMBIENT_K, TRTRSubstances.COPPER, 10)));
        assertFalse(GlassRules.chargeable(Mixture.empty(Heat.AMBIENT_K)));
    }

    @Test
    void meltingTemperaturesFollowTheTable() {
        assertEquals(1500, GlassType.POTASH_LIME.meltingK());
        assertEquals(1550, GlassType.SODA_LIME.meltingK());
        assertEquals(1350, GlassType.LEAD.meltingK());
        assertFalse(GlassType.UNMELTED.workable());
        assertFalse(GlassType.DEVITRIFIED.workable());
        assertTrue(GlassType.WATER_GLASS.workable());
        assertTrue(GlassType.WATER_GLASS.waterSoluble());
        assertFalse(GlassType.POTASH_LIME.waterSoluble());
    }

    @Test
    void potashBatchMeltsToPotashLimeGlass() {
        Mixture batch = GlassRules.potashBatch(false);
        assertEquals(GlassType.POTASH_LIME, GlassRules.type(batch));
        assertFalse(GlassRules.reacted(batch));
        // Below 1100 K nothing happens; by 1400 K everything has reacted, but the glass is not workable until 1500 K.
        assertFalse(GlassRules.reacted(GlassRules.melt(batch, 1000)));
        assertFalse(GlassRules.reacted(GlassRules.melt(batch, 1300)));
        Mixture glass = GlassRules.melt(batch, 1400);
        assertTrue(GlassRules.reacted(glass));
        assertEquals(0.9, glass.amountOf(LimeChemistry.POTASSIUM_SILICATE), EPS);
        assertEquals(0.9, glass.amountOf(TRTRSubstances.CALCIUM_SILICATE), EPS);
        assertEquals(3.6, glass.amountOf(TRTRSubstances.SILICA), EPS);
        assertEquals(GlassType.POTASH_LIME, GlassRules.type(glass));
        assertFalse(GlassRules.fining(glass, 1499));
        assertTrue(GlassRules.fining(glass, 1500));
        assertFalse(GlassRules.fining(batch, 1600));
        // docs/016 普通玻璃：碱硅酸盐 1、CaSiO3 1、SiO2 4。One batch melts to one gather.
        assertEquals(4, glass.amountOf(TRTRSubstances.SILICA) / glass.amountOf(TRTRSubstances.CALCIUM_SILICATE), EPS);
        assertEquals(GlassRules.GATHER_MOL, glass.totalMoles() - glass.amountOf(TRTRSubstances.HEMATITE), EPS);
        assertEquals(30, GlassRules.FINING_SECONDS);
    }

    @Test
    void sodaBatchNeedsAHotterFurnace() {
        Mixture glass = GlassRules.melt(GlassRules.sodaBatch(false), 1500);
        assertEquals(GlassType.SODA_LIME, GlassRules.type(glass));
        assertEquals(0.9, glass.amountOf(LimeChemistry.SODIUM_SILICATE), EPS);
        assertFalse(GlassRules.fining(glass, 1500));
        assertTrue(GlassRules.fining(glass, 1550));
    }

    @Test
    void wrongRecipesDoNotFailLoudly() {
        // 不加石灰：水玻璃，照样能熔能吹，但溶于水。
        Mixture waterGlass = GlassRules.melt(GlassRules.limelessBatch(), 1500);
        assertEquals(GlassType.WATER_GLASS, GlassRules.type(waterGlass));
        assertTrue(GlassRules.fining(waterGlass, 1500));
        assertTrue(GlassRules.type(waterGlass).waterSoluble());
        // 只有沙：熔不动。
        Mixture sandOnly = Mixture.of(Heat.AMBIENT_K, TRTRSubstances.SILICA, 6);
        assertEquals(GlassType.UNMELTED, GlassRules.type(sandOnly));
        assertFalse(GlassRules.fining(GlassRules.melt(sandOnly, 1700), 1700));
        // 石灰太多：失透。
        Mixture limy = GlassRules.potashBatch(false).plus(TRTRSubstances.CALCIUM_CARBONATE, 2);
        assertEquals(GlassType.DEVITRIFIED, GlassRules.type(GlassRules.melt(limy, 1500)));
        // 碱太多：也是水玻璃。
        Mixture alkaline = GlassRules.potashBatch(false).plus(LimeChemistry.POTASSIUM_CARBONATE, 2);
        assertEquals(GlassType.WATER_GLASS, GlassRules.type(GlassRules.melt(alkaline, 1500)));
        // 一块石灰岩配一份沙：石灰远远过量。
        assertEquals(GlassType.DEVITRIFIED, GlassRules.type(GlassRules.potashBatch(false).plusAll(LimeRules.limestone())));
    }

    @Test
    void leadGlassMeltsLow() {
        // docs/013: 铅玻璃 SiO2 6 + K2CO3 1 + PbO 1.5，1350 K。
        Substance litharge = TRTRSubstances.defineIfAbsent("litharge", "PbO", 1161, 1750, 0xd8a030, 9.53);
        Mixture batch = Mixture.of(Heat.AMBIENT_K, TRTRSubstances.SILICA, 6)
                .plus(LimeChemistry.POTASSIUM_CARBONATE, 1).plus(litharge, 1.5);
        assertTrue(GlassRules.chargeable(batch));
        Mixture glass = GlassRules.melt(batch, 1350);
        assertEquals(GlassType.LEAD, GlassRules.type(glass));
        assertEquals(1.5, glass.amountOf(litharge), EPS);
        assertTrue(GlassRules.fining(glass, 1350));
        assertFalse(GlassRules.fining(glass, 1349));
    }

    @Test
    void ironDecidesTheColour() {
        // docs/013: Fe2O3 > 0.5% 绿，> 0.1% 淡绿。
        Mixture base = Mixture.of(Heat.AMBIENT_K, TRTRSubstances.SILICA, 1000);
        assertEquals(GlassColor.CLEAR, GlassRules.color(base));
        assertEquals(GlassColor.CLEAR, GlassRules.color(base.plus(TRTRSubstances.HEMATITE, 0.9)));
        assertEquals(GlassColor.PALE_GREEN, GlassRules.color(base.plus(TRTRSubstances.HEMATITE, 1.2)));
        assertEquals(GlassColor.PALE_GREEN, GlassRules.color(base.plus(TRTRSubstances.HEMATITE, 4.9)));
        assertEquals(GlassColor.GREEN, GlassRules.color(base.plus(TRTRSubstances.HEMATITE, 5.2)));
        // 沙熔的森林玻璃是绿的，石英熔的无色，各一份掺起来淡绿。
        Mixture sandGlass = GlassRules.melt(GlassRules.potashBatch(false), 1500);
        Mixture quartzGlass = GlassRules.melt(GlassRules.potashBatch(true), 1500);
        assertEquals(GlassColor.GREEN, GlassRules.color(sandGlass));
        assertEquals(GlassColor.CLEAR, GlassRules.color(quartzGlass));
        assertEquals(GlassColor.PALE_GREEN, GlassRules.color(sandGlass.plusAll(quartzGlass)));
        // Colour survives taking a gather: it is a ratio.
        assertEquals(GlassColor.GREEN, GlassRules.color(sandGlass.scaled(0.3)));
    }

    @Test
    void blowingTimeDecidesWallThicknessAndThicknessOnlyUses() {
        assertEquals(Wall.THICK, GlassRules.wall(0));
        assertEquals(Wall.THICK, GlassRules.wall(14));
        assertEquals(Wall.EVEN, GlassRules.wall(15));
        assertEquals(Wall.EVEN, GlassRules.wall(40));
        assertEquals(Wall.THIN, GlassRules.wall(41));
        assertEquals(Wall.THIN, GlassRules.wall(72000));
        assertEquals(16, Wall.THICK.uses());
        assertEquals(32, Wall.EVEN.uses());
        assertEquals(8, Wall.THIN.uses());
    }

    @Test
    void annealingNeeds800KForAMinute() {
        assertFalse(GlassRules.annealing(799));
        assertTrue(GlassRules.annealing(800));
        assertEquals(60, GlassRules.ANNEAL_SECONDS);
        // The annealing oven's fixed parameters hold it at 900 K: hot enough, well below any melting temperature.
        FurnaceParams oven = FurnaceParams.builder().stack(0, 0).maxTarget(900).build();
        FurnaceModel model = new FurnaceModel();
        model.addFuel(FurnaceFuel.FIREWOOD, oven);
        model.addFuel(FurnaceFuel.FIREWOOD, oven);
        model.addFuel(FurnaceFuel.FIREWOOD, oven);
        model.ignite();
        int hot = 0;
        for (int second = 0; second < 120; second++) {
            model.step(oven, true);
            if (GlassRules.annealing(model.temperature())) hot++;
        }
        assertTrue(hot >= GlassRules.ANNEAL_SECONDS, "Three pieces of firewood anneal a load: " + hot);
        assertTrue(model.temperature() <= 900);
    }

    @Test
    void aGlassFurnaceOfRefractoryBrickReachesWorkingHeatOnlyWithBellows() {
        // 三格高的窑室：木炭自然通风 1420 K，不够；鼓风 1670 K，够钾玻璃和钠钙玻璃。
        var scan = new com.trtr.multiblock.MasonryScan(com.trtr.multiblock.MasonryScan.Failure.NONE, null,
                new com.trtr.multiblock.MasonryScan.Pos(0, 0, 0), 3, 3, 1, 1, 1, java.util.List.of(), 0, 0, 14, 14, 1850,
                com.trtr.multiblock.Cell.Lining.ACIDIC, true, false, new com.trtr.multiblock.MasonryScan.Pos(0, 0, 0),
                new com.trtr.multiblock.MasonryScan.Pos(0, 0, 0), java.util.List.of(), java.util.List.of());
        FurnaceParams params = FurnaceParams.masonry(scan).blast(true).build();
        assertTrue(params.targetK(FurnaceFuel.CHARCOAL, false) < GlassType.POTASH_LIME.meltingK());
        assertTrue(params.targetK(FurnaceFuel.CHARCOAL, true) > GlassType.SODA_LIME.meltingK());
        assertTrue(params.targetK(FurnaceFuel.CHARCOAL, true) < params.ratingK());
        // 木柴怎么鼓风也到不了。
        assertTrue(params.targetK(FurnaceFuel.FIREWOOD, true) < GlassType.POTASH_LIME.meltingK());
    }

    private static double amount(String json, String substance) {
        Matcher matcher = Pattern.compile('"' + substance + "\":\\s*([0-9.]+)").matcher(json);
        return matcher.find() ? Double.parseDouble(matcher.group(1)) : 0;
    }

    private static void assertRecipeMatches(String recipe, Mixture expected) throws IOException {
        String json = Files.readString(Path.of("src/main/resources/data/trtr/recipe", recipe + ".json"));
        for (Substance substance : expected.components()) {
            assertEquals(expected.amountOf(substance), amount(json, substance.id()), EPS, recipe + " " + substance);
        }
        assertEquals(expected.components().size(), json.split("trtr:composition")[1].split("}")[0].split(":").length - 2,
                recipe + " lists exactly the batch's components");
    }

    @Test
    void generatedBatchRecipesCarryTheSameCompositions() throws IOException {
        assertRecipeMatches("glass_batch_potash", GlassRules.potashBatch(false));
        assertRecipeMatches("glass_batch_potash_quartz", GlassRules.potashBatch(true));
        assertRecipeMatches("glass_batch_limeless", GlassRules.limelessBatch());
    }
}
