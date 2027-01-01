package com.trtr;

import com.trtr.chem.FluidSubstances;
import com.trtr.chem.Heat;
import com.trtr.chem.IronworksChemistry;
import com.trtr.chem.Mixture;
import com.trtr.chem.Oils;
import com.trtr.chem.OrganicSubstances;
import com.trtr.chem.Solution;
import com.trtr.chem.TRTRSubstances;
import com.trtr.fluid.FluidModule;
import com.trtr.fluid.VesselBlockEntity;
import com.trtr.fluid.VesselKind;
import com.trtr.organic.MouldingPressBlockEntity;
import com.trtr.organic.OrganicModule;
import com.trtr.organic.WoodRetortBlockEntity;
import com.trtr.process.Coking;
import com.trtr.rockbreak.RockBreakModule;
import com.trtr.rockbreak.TimberRot;
import com.trtr.synthesis.SynthesisModule;
import com.trtr.synthesis.TubeFurnaceBlockEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/**
 * 煤焦油一章的接线测试（docs/038）。分馏的数值规则在 FractionationTest；这里验证两条产线走通：
 * 焦油在带柱的甑里切开、碱洗和结晶各出各的东西、染料做出来；木醇到甲醛到电木，杂酚油刷住支柱。
 */
@GameTestHolder(TRTR.MODID)
@PrefixGameTestTemplate(false)
public class OrganicGameTests {
    private static VesselBlockEntity vessel(GameTestHelper helper, BlockPos pos, VesselKind kind) {
        helper.setBlock(pos, FluidModule.block(kind));
        return helper.getBlockEntity(pos);
    }

    private static void run(VesselBlockEntity vessel, int seconds) {
        for (int i = 0; i < seconds; i++) vessel.stepSecond();
    }

    /** 顶出来的游离酚，不论浑在液里还是沉了底。 */
    private static double phenolFreed(VesselBlockEntity vessel) {
        return vessel.solution().suspended().amountOf(OrganicSubstances.PHENOL)
                + vessel.solution().solutes().amountOf(OrganicSubstances.PHENOL)
                + vessel.sediment().amountOf(OrganicSubstances.PHENOL);
    }

    /** 氧化出的苯胺紫，氧化后是悬浮的细晶，沉下去之前先计这一股。 */
    private static double mauveineMade(VesselBlockEntity vessel) {
        return vessel.solution().suspended().amountOf(OrganicSubstances.MAUVEINE)
                + vessel.sediment().amountOf(OrganicSubstances.MAUVEINE);
    }

    /** 焦油入甑：柱上分馏，萘冷却结晶，酚碱洗再用二氧化碳顶出，苯一路硝化、还原、氧化成苯胺紫。 */
    @GameTest(template = "empty", timeoutTicks = 400)
    public static void tarIsCutApartAndEachPieceGetsAName(GameTestHelper helper) {
        // 甑 + 三节柱 + 柱顶旁的冷凝器 + 冷凝器下的接收桶
        BlockPos stillPos = new BlockPos(2, 3, 2);
        helper.setBlock(stillPos.below(), Blocks.CAMPFIRE);
        VesselBlockEntity still = vessel(helper, stillPos, VesselKind.RETORT);
        for (int y = 1; y <= 3; y++) helper.setBlock(stillPos.above(y), OrganicModule.FRACTIONATING_COLUMN.get());
        helper.setBlock(stillPos.above(3).east(), FluidModule.CONDENSER.get());
        VesselBlockEntity receiver = vessel(helper, stillPos.above(2).east(), VesselKind.LARGE_BARREL);

        Mixture tar = Coking.tarPerCoal().scaled(40); // 四十块煤的焦油，约 800 mB
        still.fill(Oils.of(tar));
        helper.assertTrue(still.columnSections() == 3, "The still must count its column: " + still.columnSections());
        run(still, 900);
        run(receiver, 10);

        // 沥青不挥发，留在釜里；萘过了柱、在接收桶里冷却结晶成有名字的饼。
        double pitchLeft = still.solution().solutes().amountOf(IronworksChemistry.COAL_TAR)
                + still.sediment().amountOf(IronworksChemistry.COAL_TAR);
        helper.assertTrue(Math.abs(pitchLeft - tar.amountOf(IronworksChemistry.COAL_TAR)) < 1e-6,
                "Pitch stays in the pot: " + pitchLeft);
        helper.assertTrue(receiver.solution().solutes().amountOf(IronworksChemistry.COAL_TAR) < 1e-9,
                "No pitch may reach the receiver");
        helper.assertTrue(receiver.sediment().amountOf(OrganicSubstances.NAPHTHALENE) > 0.5,
                "Naphthalene crystallises on cooling: " + receiver.sediment());
        ItemStack flakes = receiver.scrape();
        helper.assertTrue(flakes.is(OrganicModule.NAPHTHALENE.get()), "The flakes have a name: " + flakes);

        // 碱洗：中油里的酚进碱液成酚钠；通二氧化碳把酚顶出来，析出石炭酸。
        VesselBlockEntity vat = vessel(helper, new BlockPos(5, 2, 2), VesselKind.STONEWARE_VAT);
        vat.fill(Oils.of(Mixture.of(320, OrganicSubstances.CREOSOTE, 5).plus(OrganicSubstances.PHENOL, 3)));
        // Enough caustic liquor that the three moles of phenolate stay in the water layer (docs/038: the water
        // layer is what goes to the tower); a cold quarter-bucket would saturate and drop some back as a solid.
        vat.fill(Solution.of(600, Mixture.of(Heat.AMBIENT_K, FluidSubstances.SODIUM_HYDROXIDE, 4), Heat.AMBIENT_K));
        run(vat, 30);
        helper.assertTrue(vat.solution().solutes().amountOf(OrganicSubstances.SODIUM_PHENOLATE) > 2.5,
                "Caustic pulls the phenol out of the oil: " + vat.solution().solutes().asMap());
        VesselBlockEntity tower = vessel(helper, new BlockPos(7, 2, 2), VesselKind.ABSORPTION_TOWER);
        tower.fill(com.trtr.chem.Oils.aqueous(vat.drain(2000)));
        for (int i = 0; i < 200 && phenolFreed(tower) < 1.5; i++) {
            tower.acceptGas(Mixture.of(Heat.AMBIENT_K, TRTRSubstances.CARBON_DIOXIDE, 1));
            tower.stepSecond();
        }
        helper.assertTrue(phenolFreed(tower) > 1.4,
                "Carbon dioxide springs the phenol: " + tower.solution().suspended() + " / " + tower.sediment());
        // 顶出来的酚是浑浊的晶粒：放到沉降池里落底，刮出有名字的石炭酸。
        VesselBlockEntity settler = vessel(helper, new BlockPos(7, 2, 4), VesselKind.SETTLING_TANK);
        settler.fill(tower.drain(800));
        run(settler, 60);
        helper.assertTrue(settler.sediment().amountOf(OrganicSubstances.PHENOL) > 0.5,
                "The sprung phenol settles: " + settler.sediment());
        helper.assertTrue(settler.scrape().is(OrganicModule.CARBOLIC_ACID.get()), "Carbolic acid by name");

        // 染料：苯在同一口缸里硝化、加铁屑还原、冷了用铬酸盐氧化成苯胺紫。
        VesselBlockEntity dye = vessel(helper, new BlockPos(5, 2, 5), VesselKind.STONEWARE_VAT);
        dye.fill(Solution.of(300, Mixture.of(Heat.AMBIENT_K, OrganicSubstances.BENZENE, 12)
                .plus(FluidSubstances.NITRIC_ACID, 12).plus(FluidSubstances.SULFURIC_ACID, 21), Heat.AMBIENT_K));
        run(dye, 3);
        helper.assertTrue(dye.solution().solutes().amountOf(OrganicSubstances.NITROBENZENE) > 11,
                "Mixed acid nitrates the benzene: " + dye.solution().solutes().asMap());
        helper.setBlock(new BlockPos(5, 1, 5), Blocks.CAMPFIRE);
        // Just enough iron to kill the spent mixed acid (to copperas) and reduce every nitrobenzene, with none to
        // spare: leftover iron would attack the oxidation's acid and heat the liquor back out of the cold window.
        dye.addSolids(Mixture.of(Heat.AMBIENT_K, TRTRSubstances.IRON, 48));
        dye.fill(Solution.of(50, Mixture.of(Heat.AMBIENT_K, FluidSubstances.HYDROCHLORIC_ACID, 1), Heat.AMBIENT_K));
        for (int i = 0; i < 300 && dye.solution().solutes().amountOf(OrganicSubstances.ANILINE) < 11; i++) dye.stepSecond();
        helper.assertTrue(dye.solution().solutes().amountOf(OrganicSubstances.ANILINE) > 11,
                "Iron filings reduce it to aniline at the boil: " + dye.solution().solutes().asMap());
        // The nitration's acid went into the copperas, so the oxidation gets its own. Off the fire the liquor cools
        // through the cold window (278-310 K) — concentrated acid warms it as it dilutes — and Perkin's purple drops.
        helper.setBlock(new BlockPos(5, 1, 5), Blocks.AIR);
        dye.fill(Solution.of(80, Mixture.of(Heat.AMBIENT_K, FluidSubstances.SULFURIC_ACID, 24), Heat.AMBIENT_K));
        dye.addSolids(Mixture.of(Heat.AMBIENT_K, OrganicSubstances.SODIUM_CHROMATE, 8));
        for (int i = 0; i < 400 && mauveineMade(dye) < 2.5; i++) dye.stepSecond();
        helper.assertTrue(mauveineMade(dye) > 2, "Perkin's oxidation drops the purple: " + mauveineMade(dye)
                + " [susp=" + dye.solution().suspended().asMap() + " sed=" + dye.sediment().asMap() + "]");
        // The purple comes down as a fine precipitate; like the carbolic acid it goes to a settling tank and is scraped.
        VesselBlockEntity dyeTank = vessel(helper, new BlockPos(7, 2, 6), VesselKind.SETTLING_TANK);
        dyeTank.fill(dye.drain(3000));
        for (int i = 0; i < 160 && dyeTank.sediment().amountOf(OrganicSubstances.MAUVEINE) < 2; i++) dyeTank.stepSecond();
        helper.assertTrue(dyeTank.sediment().amountOf(OrganicSubstances.MAUVEINE) > 2, "The purple settles: " + dyeTank.sediment());
        helper.assertTrue(dyeTank.scrape().is(OrganicModule.MAUVEINE.get()), "Mauveine by name");
        helper.succeed();
    }

    /** 木干馏出甲醇，银网上成甲醛，和酚缩成树脂，热压成不再熔的电木；杂酚油刷住支柱；酚钠过窗成水杨酸。 */
    @GameTest(template = "empty", timeoutTicks = 400)
    public static void woodAlcoholBecomesBakeliteAndCreosoteHoldsTheMine(GameTestHelper helper) {
        // 干馏釜 + 冷凝器 + 接收缸
        BlockPos retortPos = new BlockPos(2, 3, 2);
        helper.setBlock(retortPos.below(), Blocks.CAMPFIRE);
        helper.setBlock(retortPos, OrganicModule.WOOD_RETORT.get());
        WoodRetortBlockEntity retort = helper.getBlockEntity(retortPos);
        helper.setBlock(retortPos.east(), FluidModule.CONDENSER.get());
        VesselBlockEntity liquorVat = vessel(helper, retortPos.east().below(), VesselKind.STONEWARE_VAT);
        retort.use(TestPlayers.mock(helper), null, new ItemStack(Blocks.OAK_LOG, WoodRetortBlockEntity.CAPACITY_LOGS));
        for (int i = 0; i <= WoodRetortBlockEntity.SECONDS; i++) retort.stepSecond();
        helper.assertTrue(retort.charcoal() == WoodRetortBlockEntity.CAPACITY_LOGS * com.trtr.process.CharcoalHeap.CHARCOAL_PER_LOG, "Charcoal stays in the retort");
        double methanol = liquorVat.solution().solutes().amountOf(OrganicSubstances.METHANOL);
        helper.assertTrue(methanol > 3, "Wood spirit condenses with the liquor: " + methanol);

        // 管式炉装银网，甲醇蒸气带氧过去成甲醛，正面的吸收塔收成福尔马林。
        BlockPos tubePos = new BlockPos(5, 2, 2);
        helper.setBlock(tubePos, SynthesisModule.TUBE_FURNACE.get());
        helper.getLevel().setBlock(helper.absolutePos(tubePos),
                helper.getLevel().getBlockState(helper.absolutePos(tubePos)).setValue(BlockStateProperties.HORIZONTAL_FACING, Direction.EAST), 3);
        TubeFurnaceBlockEntity tube = helper.getBlockEntity(tubePos);
        helper.setBlock(tubePos.below(), Blocks.CAMPFIRE);
        VesselBlockEntity formalin = vessel(helper, tubePos.east(), VesselKind.ABSORPTION_TOWER);
        formalin.fill(Solution.water(500));
        tube.add(Mixture.of(Heat.AMBIENT_K, com.trtr.chem.ElectricSubstances.SILVER, 1));
        for (int i = 0; i < 120 && formalin.solution().solutes().amountOf(OrganicSubstances.FORMALDEHYDE) < 3; i++) {
            tube.receiveGas(Mixture.of(Heat.AMBIENT_K, OrganicSubstances.METHANOL, 0.1).plus(TRTRSubstances.OXYGEN, 0.05));
            tube.stepSecond();
            formalin.stepSecond();
        }
        helper.assertTrue(formalin.solution().solutes().amountOf(OrganicSubstances.FORMALDEHYDE) > 3,
                "Formaldehyde washes into the water: " + formalin.solution().solutes().asMap());

        // 酚 + 福尔马林在火上缩合成树脂；热压模里固化成电木板。
        VesselBlockEntity resinVat = vessel(helper, new BlockPos(5, 2, 5), VesselKind.STONEWARE_VAT);
        helper.setBlock(new BlockPos(5, 1, 5), Blocks.CAMPFIRE);
        resinVat.fill(formalin.drain(2000)); // all the formalin, so formaldehyde is not short of the phenol
        resinVat.addSolids(Mixture.of(Heat.AMBIENT_K, OrganicSubstances.PHENOL, 3));
        resinVat.fill(Solution.of(20, Mixture.of(Heat.AMBIENT_K, FluidSubstances.HYDROCHLORIC_ACID, 0.5), Heat.AMBIENT_K));
        // Hot and acid, phenol and formaldehyde condense to resin, a dense oil while the vat is on the fire.
        for (int i = 0; i < 300 && resinVat.solution().solutes().amountOf(OrganicSubstances.PHENOLIC_RESIN) < 2; i++) resinVat.stepSecond();
        helper.assertTrue(resinVat.solution().solutes().amountOf(OrganicSubstances.PHENOLIC_RESIN) > 2,
                "Resin condenses: " + resinVat.solution().solutes().asMap());
        // Off the fire it sets: below its melting point the resin settles out to be scraped as lumps.
        helper.setBlock(new BlockPos(5, 1, 5), Blocks.AIR);
        for (int i = 0; i < 400 && resinVat.sediment().amountOf(OrganicSubstances.PHENOLIC_RESIN) < 2; i++) resinVat.stepSecond();
        helper.assertTrue(resinVat.sediment().amountOf(OrganicSubstances.PHENOLIC_RESIN) > 2,
                "and settles on cooling: " + resinVat.sediment());
        ItemStack resin = resinVat.scrape();
        helper.assertTrue(resin.is(OrganicModule.BAKELITE_RESIN.get()) && resin.getCount() >= 2, "Resin lumps: " + resin);

        BlockPos pressPos = new BlockPos(7, 2, 5);
        helper.setBlock(pressPos, OrganicModule.MOULDING_PRESS.get());
        helper.setBlock(pressPos.below(), Blocks.CAMPFIRE);
        MouldingPressBlockEntity press = helper.getBlockEntity(pressPos);
        press.use(TestPlayers.mock(helper), null, resin);
        for (int i = 0; i < 300 && press.sheets() == 0; i++) press.stepSecond();
        helper.assertTrue(press.sheets() >= 1, "The press cures a sheet that will not melt again");

        // 水杨酸：酚钠在管式炉里烧热再退火，过 390~440 K 的窗时吃下二氧化碳成水杨酸钠。
        tube.useEmpty(TestPlayers.mock(helper));
        tube.add(Mixture.of(Heat.AMBIENT_K, OrganicSubstances.SODIUM_PHENOLATE, 2));
        for (int i = 0; i < 200 && tube.temperatureK() < 500; i++) tube.stepSecond();
        helper.setBlock(tubePos.below(), Blocks.AIR);
        for (int i = 0; i < 400 && tube.charge().amountOf(OrganicSubstances.SODIUM_SALICYLATE) < 1.9; i++) {
            tube.receiveGas(Mixture.of(Heat.AMBIENT_K, TRTRSubstances.CARBON_DIOXIDE, 0.2));
            tube.stepSecond();
        }
        helper.assertTrue(tube.charge().amountOf(OrganicSubstances.SODIUM_SALICYLATE) > 1.9,
                "Kolbe-Schmitt on the way down through the window: " + tube.charge().asMap());

        // 杂酚油刷支柱：一罐杂酚油点在柱子上，从此不腐。
        BlockPos propPos = new BlockPos(2, 2, 6);
        helper.setBlock(propPos, RockBreakModule.TIMBER_PROP.get());
        ItemStack jar = new ItemStack(FluidModule.block(VesselKind.GLAZED_JAR).asItem());
        com.trtr.fluid.FluidItems.setContent(jar, Oils.of(Mixture.of(Heat.AMBIENT_K, OrganicSubstances.CREOSOTE, 1)));
        TimberRot.tar(jar, helper.getBlockState(propPos), helper.getLevel(), helper.absolutePos(propPos),
                TestPlayers.mock(helper));
        helper.assertTrue(helper.getBlockState(propPos).getValue(TimberRot.TARRED), "The prop is creosoted");
        helper.assertTrue(com.trtr.fluid.FluidItems.content(jar).solutes().amountOf(OrganicSubstances.CREOSOTE) < 1,
                "The jar gave up a draught of creosote");
        helper.succeed();
    }
}
