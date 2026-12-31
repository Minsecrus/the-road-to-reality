package com.trtr;

import static com.trtr.SettlerGameTests.CENTER;
import static com.trtr.SettlerGameTests.assign;
import static com.trtr.SettlerGameTests.civ;
import static com.trtr.SettlerGameTests.finish;
import static com.trtr.SettlerGameTests.floor;
import static com.trtr.SettlerGameTests.player;
import static com.trtr.SettlerGameTests.settlement;
import static com.trtr.SettlerGameTests.settler;
import static com.trtr.SettlerGameTests.stock;
import static com.trtr.SettlerGameTests.stored;
import static com.trtr.SettlerGameTests.work;

import com.trtr.block.DryingRackBlock;
import com.trtr.chem.Heat;
import com.trtr.chem.Mixture;
import com.trtr.chem.Substance;
import com.trtr.chem.TRTRSubstances;
import com.trtr.component.Compositions;
import com.trtr.dressing.DressingModule;
import com.trtr.dressing.Grains;
import com.trtr.dressing.SluiceBlock;
import com.trtr.dressing.SluiceBlockEntity;
import com.trtr.ironworks.BoilerBlockEntity;
import com.trtr.ironworks.IronworksModule;
import com.trtr.ironworks.MachineToolBlockEntity;
import com.trtr.knowledge.Descriptor;
import com.trtr.knowledge.KnowledgeModule;
import com.trtr.life.LifeBlockEntities.VatBlockEntity;
import com.trtr.life.LifeBlocks;
import com.trtr.life.LifeItems;
import com.trtr.life.LifeModule;
import com.trtr.lime.AnnealingOvenBlockEntity;
import com.trtr.lime.GlassFurnaceBlockEntity;
import com.trtr.lime.Glassware;
import com.trtr.lime.KilnHearthBlockEntity;
import com.trtr.lime.LimeModule;
import com.trtr.multiblock.MasonryTags;
import com.trtr.network.PowerSettlement;
import com.trtr.process.DressingSubstances;
import com.trtr.process.GlassRules;
import com.trtr.process.GrainSize;
import com.trtr.process.MachineTools;
import com.trtr.process.TanningRules;
import com.trtr.settler.Mastery;
import com.trtr.settler.Professions;
import com.trtr.settler.Settlement;
import com.trtr.settler.SettlerEntity;
import com.trtr.settler.WorkOrderItem;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LiquidBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/**
 * 移民模块的各行工匠（docs/021 职业表）：每个职业在小场景里用 {@code workStep()} 跑通一轮，设备用各自的
 * {@code stepSecond()} 推进。场景、聚落、仓库的搭法和 {@link SettlerGameTests} 相同（借它的助手）。
 * 每个测试先验"带徒弟"的门槛：主人没亲手做成过就指派不了，做成过（背包里有凭据物，或文明等级到了）才行。
 */
@GameTestHolder(TRTR.MODID)
@PrefixGameTestTemplate(false)
public class SettlerTradesGameTests {
    private static final long DAY = TanningRules.TICKS_PER_DAY;

    private static Mixture mix(Object... parts) {
        Mixture mixture = Mixture.empty(Heat.AMBIENT_K);
        for (int i = 0; i < parts.length; i += 2) {
            mixture = mixture.plus((Substance) parts[i], ((Number) parts[i + 1]).doubleValue());
        }
        return mixture;
    }

    /** The owner comes to hold the proof of a trade, and the two-second inventory watch sees it. */
    private static void prove(GameTestHelper helper, FakePlayer owner, ItemStack proof) {
        owner.getInventory().add(proof);
        Mastery.scan(helper.getLevel(), owner);
        owner.getInventory().clearContent();
    }

    /** Refused before the owner has done it, accepted after. */
    private static void apprentice(GameTestHelper helper, FakePlayer owner, SettlerEntity settler, BlockPos station,
            ItemStack proof, com.trtr.settler.Profession profession) {
        helper.assertTrue(assign(helper, owner, settler, station) != null,
                "Nobody can be trained as " + profession.id() + " before the owner has done it");
        prove(helper, owner, proof);
        helper.assertTrue(assign(helper, owner, settler, station) == null && settler.profession() == profession,
                "With the proof in hand the owner can train a " + profession.id());
    }

    @GameTest(template = "empty")
    public static void tannerDriesHidesOnTheRackAndRunsThePitThroughLimeWaterAndBark(GameTestHelper helper) {
        floor(helper, Blocks.DIRT);
        FakePlayer owner = player(helper, "tanner-owner");
        Settlement settlement = settlement(helper, owner);
        civ(helper, 1);
        BlockPos rack = CENTER;
        BlockPos pit = new BlockPos(6, 2, 4);
        helper.setBlock(rack, TRTRBlocks.DRYING_RACK.get());
        helper.setBlock(pit, LifeModule.TANNING_PIT.get());
        SettlerEntity dryer = settler(helper, settlement);
        apprentice(helper, owner, dryer, rack, new ItemStack(Items.LEATHER), Professions.TANNER);

        stock(helper, new ItemStack(TRTRItems.HIDE.get(), 2));
        work(helper, dryer);
        helper.assertBlockProperty(rack, DryingRackBlock.STAGE, 1);
        helper.assertTrue(stored(helper, TRTRItems.HIDE.get()) == 1 && dryer.carriedCount() == 0,
                "One hide was scraped and hung; the other waits in the store");
        helper.setBlock(rack, helper.getBlockState(rack).setValue(DryingRackBlock.STAGE, 3));
        work(helper, dryer);
        helper.assertTrue(stored(helper, Items.LEATHER) == 1, "The dried leather is delivered");
        helper.assertBlockProperty(rack, DryingRackBlock.STAGE, 1); // and the second hide is up
        helper.assertTrue(stored(helper, TRTRItems.HIDE.get()) == 0, "Both hides are used");

        // The pit: scraped hides -> lime (3 days) -> water -> bark liquor (10 days).
        SettlerEntity tanner = settler(helper, settlement);
        helper.assertTrue(assign(helper, owner, tanner, pit) == null, "The same trade, the other workstation");
        ItemStack skin = new ItemStack(LifeModule.WATER_SKIN.get());
        LifeItems.WaterVesselItem.setWater(skin, 1000);
        stock(helper, new ItemStack(TRTRItems.SCRAPED_HIDE.get(), 2), new ItemStack(LifeModule.AGRICULTURAL_LIME.get(), 1),
                new ItemStack(LifeModule.BARK.get(), 4), skin);
        VatBlockEntity vat = (VatBlockEntity) helper.getBlockEntity(pit);
        work(helper, tanner);
        helper.assertTrue(LifeBlocks.TanningPitBlock.liquor(vat) == TanningRules.Liquor.LIME && vat.items().get(0).getCount() == 2
                && vat.items().get(0).is(TRTRItems.SCRAPED_HIDE.get()), "Water, lime, then both hides: " + vat.mode());
        helper.assertTrue(stored(helper, LifeModule.AGRICULTURAL_LIME.get()) == 0, "One measure of lime per bath");
        vat.advance(3 * DAY - 10);
        helper.assertTrue(!tanner.workStep(), "He does not pull the hides early");
        vat.advance(10);
        work(helper, tanner);
        helper.assertTrue(LifeBlocks.TanningPitBlock.liquor(vat) == TanningRules.Liquor.BARK
                && vat.items().get(0).is(LifeModule.DELIMED_HIDE.get()) && vat.items().get(0).getCount() == 2,
                "Limed, rinsed in fresh water and into the bark: " + vat.mode() + " " + vat.items().get(0));
        helper.assertTrue(stored(helper, LifeModule.BARK.get()) == 0, "Four measures of bark per bath");
        vat.advance(10 * DAY);
        work(helper, tanner);
        helper.assertTrue(stored(helper, LifeModule.TANNED_LEATHER.get()) == 2 && tanner.carried(stack -> stack.is(LifeModule.TANNED_LEATHER.get())) == 0,
                "Two hides in, two tanned leathers in the store: " + stored(helper, LifeModule.TANNED_LEATHER.get()));
        finish(helper, settlement);
    }

    @GameTest(template = "empty")
    public static void weaverSpinsFibreAndWeavesClothOnTheLoom(GameTestHelper helper) {
        floor(helper, Blocks.DIRT);
        FakePlayer owner = player(helper, "weaver-owner");
        Settlement settlement = settlement(helper, owner);
        helper.setBlock(CENTER, LifeModule.HAND_LOOM.get());
        SettlerEntity weaver = settler(helper, settlement);
        civ(helper, 1);
        prove(helper, owner, new ItemStack(LifeModule.CLOTH.get()));
        helper.assertTrue(assign(helper, owner, weaver, CENTER) != null, "Weaving waits for civilisation level 2");
        civ(helper, 2);
        helper.assertTrue(assign(helper, owner, weaver, CENTER) == null && weaver.profession() == Professions.WEAVER, "A weaver");

        stock(helper, new ItemStack(LifeModule.FLAX_FIBER.get(), 6), new ItemStack(LifeModule.THREAD.get(), 3));
        work(helper, weaver);
        helper.assertTrue(stored(helper, LifeModule.CLOTH.get()) == 2, "Nine threads' worth weave two cloths: "
                + stored(helper, LifeModule.CLOTH.get()));
        helper.assertBlockProperty(CENTER, LifeBlocks.BatchBlock.FILL, 1); // the ninth thread waits on the loom
        helper.assertTrue(stored(helper, LifeModule.FLAX_FIBER.get()) == 0 && weaver.carriedCount() == 0, "Nothing lost, nothing kept");
        finish(helper, settlement);
    }

    private static ItemStack chunk() {
        return Compositions.with(TRTRItems.MALACHITE_CHUNK.get(), mix(DressingSubstances.CHALCOPYRITE, 6, TRTRSubstances.SILICA, 14));
    }

    @GameTest(template = "empty")
    public static void oreDresserPicksCrushesAndWashesOnTheSluice(GameTestHelper helper) {
        floor(helper, Blocks.DIRT);
        FakePlayer owner = player(helper, "dresser-owner");
        Settlement settlement = settlement(helper, owner);
        civ(helper, 2);
        BlockPos table = CENTER;
        helper.setBlock(table, DressingModule.SORTING_TABLE.get());
        SettlerEntity picker = settler(helper, settlement);
        apprentice(helper, owner, picker, table, new ItemStack(TRTRItems.ORE_CONCENTRATE.get()), Professions.ORE_DRESSER);

        ItemStack chunks = chunk();
        double rawCopper = Compositions.of(chunks).amountOf(DressingSubstances.CHALCOPYRITE);
        chunks.setCount(3);
        stock(helper, chunks);
        work(helper, picker);
        helper.assertTrue(stored(helper, TRTRItems.CRUSHED_ORE.get()) == 3 && stored(helper, TRTRItems.MALACHITE_CHUNK.get()) == 0,
                "Three chunks picked over and hammered: " + stored(helper, TRTRItems.CRUSHED_ORE.get()));
        ItemStack crushed = ItemStack.EMPTY;
        var chest = SettlerGameTests.chest(helper);
        for (int slot = 0; slot < chest.getContainerSize(); slot++) {
            if (chest.getItem(slot).is(TRTRItems.CRUSHED_ORE.get())) crushed = chest.getItem(slot);
        }
        Mixture picked = Compositions.of(crushed);
        helper.assertTrue(Grains.of(crushed) == GrainSize.COARSE && picked.totalMoles() < 20 - 1e-6
                && picked.amountOf(DressingSubstances.CHALCOPYRITE) > 0.9 * rawCopper,
                "Hand-picking threw out waste rock and kept the ore: " + picked.totalMoles());
        helper.assertBlockProperty(table, com.trtr.dressing.SortingTableBlock.WASTE, 0); // the third pick tipped the waste out

        // The sluice: three boxes under running water.
        BlockPos head = new BlockPos(7, 2, 2);
        for (int i = 0; i < 3; i++) {
            helper.setBlock(head.south(i), DressingModule.SLUICE.get().defaultBlockState().setValue(SluiceBlock.FACING, Direction.SOUTH));
        }
        SluiceBlockEntity sluice = (SluiceBlockEntity) helper.getBlockEntity(head);
        SettlerEntity washer = settler(helper, settlement);
        helper.assertTrue(assign(helper, owner, washer, head) == null, "The same trade at the sluice");
        helper.assertTrue(!washer.workStep(), "No water, no washing");
        helper.setBlock(head.above(), Blocks.WATER.defaultBlockState().setValue(LiquidBlock.LEVEL, 2));
        helper.assertTrue(sluice.hasFlow(), "Water runs down the sluice");
        work(helper, washer);
        helper.assertTrue(sluice.input().getCount() == 3 && stored(helper, TRTRItems.CRUSHED_ORE.get()) == 0, "The crushed ore is in the head box");
        for (int second = 0; second < 8; second++) sluice.stepSecond();
        helper.assertTrue(sluice.riffleLoad() > 0 && sluice.input().isEmpty(), "The riffles hold concentrate");
        work(helper, washer);
        helper.setBlock(head.above(), Blocks.AIR);
        int concentrate = stored(helper, TRTRItems.ORE_CONCENTRATE.get());
        helper.assertTrue(concentrate > 0 && sluice.riffleLoad() == 0 && washer.carriedCount() == 0,
                "The riffles are cleaned out into the store: " + concentrate);
        finish(helper, settlement);
    }

    @GameTest(template = "empty")
    public static void oreDresserFeedsTheStampMillAndSievesAtWater(GameTestHelper helper) {
        floor(helper, Blocks.DIRT);
        FakePlayer owner = player(helper, "stamp-owner");
        Settlement settlement = settlement(helper, owner);
        civ(helper, 2);
        Mastery.grant(helper.getLevel(), owner.getUUID(), Professions.ORE_DRESSER.id());
        // A sorting table with a stamp mill beside it: picked chunks go under the stamps and come out medium-fine.
        BlockPos table = new BlockPos(3, 2, 3);
        BlockPos millPos = new BlockPos(4, 2, 3);
        helper.setBlock(table, DressingModule.SORTING_TABLE.get());
        helper.setBlock(millPos, com.trtr.power.PowerModule.STAMP_MILL.get());
        var mill = (com.trtr.power.ProcessorBlockEntity) helper.getBlockEntity(millPos);
        SettlerEntity dresser = settler(helper, settlement);
        helper.assertTrue(assign(helper, owner, dresser, table) == null, "An ore dresser at the table");
        ItemStack chunks = chunk();
        chunks.setCount(2);
        stock(helper, chunks);
        work(helper, dresser);
        helper.assertTrue(mill.input().getCount() == 2 && Grains.handPicked(mill.input()) && dresser.carriedCount() == 0
                && stored(helper, TRTRItems.MALACHITE_CHUNK.get()) == 0, "Both chunks, picked over, lie under the stamps - and only those two: "
                + mill.input());
        PowerSettlement.Result turning = new PowerSettlement.Result(1000, 400, 400, 0, 1);
        for (int second = 0; second < 40 && !mill.input().isEmpty(); second++) mill.settled(turning);
        helper.assertTrue(mill.output().getCount() == 2 && Grains.of(mill.output()) == GrainSize.MEDIUM, "Stamped to a medium grain: " + mill.output());
        work(helper, dresser);
        helper.assertTrue(stored(helper, stack -> stack.is(TRTRItems.CRUSHED_ORE.get()) && Grains.of(stack) == GrainSize.MEDIUM) == 2
                && mill.output().isEmpty(), "He clears the stamps into the store");

        // A table by open water and no sluice: he washes the hammered ore in a sieve.
        BlockPos byWater = new BlockPos(6, 2, 7);
        helper.setBlock(byWater, DressingModule.SORTING_TABLE.get());
        helper.setBlock(new BlockPos(7, 0, 7), Blocks.DIRT);
        helper.setBlock(new BlockPos(7, 1, 7), Blocks.WATER);
        SettlerEntity washer = settler(helper, settlement);
        helper.assertTrue(assign(helper, owner, washer, byWater) == null, "Another at the table by the water");
        ItemStack more = chunk();
        more.setCount(4);
        stock(helper, more);
        work(helper, washer);
        helper.setBlock(new BlockPos(7, 1, 7), Blocks.DIRT);
        int concentrate = stored(helper, TRTRItems.ORE_CONCENTRATE.get());
        helper.assertTrue(concentrate > 0 && concentrate <= 4 && stored(helper, TRTRItems.MALACHITE_CHUNK.get()) == 0
                && stored(helper, stack -> stack.is(TRTRItems.CRUSHED_ORE.get()) && Grains.of(stack) == GrainSize.COARSE) == 0,
                "Four chunks picked, hammered and sieved to concentrate: " + concentrate);
        finish(helper, settlement);
    }

    /** The hearth sits in the floor, the three-high shaft on top of it. */
    private static final BlockPos CORE = CENTER.below();

    private static void shaft(GameTestHelper helper, BlockState wall) {
        for (int y = 1; y <= 3; y++) {
            for (int dx = -1; dx <= 1; dx++) {
                for (int dz = -1; dz <= 1; dz++) {
                    if (dx != 0 || dz != 0) helper.setBlock(CORE.offset(dx, y, dz), wall);
                }
            }
        }
    }

    @GameTest(template = "empty")
    public static void limeBurnerChargesFiresAndDrawsTheKiln(GameTestHelper helper) {
        // No floor here: on a full floor the sealed test chamber itself would pass for the furnace cavity.
        FakePlayer owner = player(helper, "lime-owner");
        Settlement settlement = settlement(helper, owner);
        helper.setBlock(CORE, LimeModule.KILN_HEARTH.get());
        shaft(helper, Blocks.BRICKS.defaultBlockState());
        KilnHearthBlockEntity kiln = (KilnHearthBlockEntity) helper.getBlockEntity(CORE);
        helper.assertTrue(kiln.structureValid(), "A sound shaft: " + kiln.scan().failure());
        SettlerEntity burner = settler(helper, settlement);
        civ(helper, 4);
        apprentice(helper, owner, burner, CORE, new ItemStack(LimeModule.QUICKLIME.get()), Professions.LIME_BURNER);

        stock(helper, new ItemStack(LimeModule.LIMESTONE_ITEM.get(), 4), new ItemStack(Items.CHARCOAL, 6));
        work(helper, burner);
        helper.assertTrue(kiln.isLit() && stored(helper, LimeModule.LIMESTONE_ITEM.get()) == 0 && stored(helper, Items.CHARCOAL) == 2,
                "Charged with the stone, four pieces of fuel, lit");
        for (int second = 0; second < 900 && kiln.isLit(); second++) kiln.stepSecond();
        helper.assertTrue(!kiln.isLit(), "The fire burns out");
        // The kiln is drawn by hand: bare hands wait for 330 K, leather gloves manage 600 K (the life module's table).
        helper.assertTrue(kiln.temperature() > 600 && !burner.workStep(), "Too hot to draw: " + kiln.temperature());
        for (int second = 0; second < 5000 && kiln.temperature() >= 600; second++) kiln.stepSecond();
        helper.assertTrue(kiln.temperature() < 600 && kiln.temperature() > 330 && !burner.workStep(),
                "Cool enough for gloves, not for bare hands: " + kiln.temperature());
        owner.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, new ItemStack(com.trtr.life.LifeModule.LEATHER_GLOVES.get()));
        burner.interact(owner, net.minecraft.world.InteractionHand.MAIN_HAND);
        helper.assertTrue(burner.gear().contains(com.trtr.process.ProtectionRules.Gear.GLOVES), "He pulls on the gloves");
        work(helper, burner);
        helper.assertTrue(kiln.isEmpty() && stored(helper, LimeModule.QUICKLIME.get()) == 4,
                "Four limestone, four quicklime: " + stored(helper, LimeModule.QUICKLIME.get()));
        helper.assertTrue(burner.carriedCount() == 0, "Everything delivered");
        finish(helper, settlement);
    }

    @GameTest(template = "empty")
    public static void glassmakerMeltsBlowsToOrderAndAnneals(GameTestHelper helper) {
        // No floor here: on a full floor the sealed test chamber itself would pass for the furnace cavity.
        FakePlayer owner = player(helper, "glass-owner");
        Settlement settlement = settlement(helper, owner);
        helper.setBlock(CORE, LimeModule.GLASS_FURNACE.get());
        shaft(helper, LimeModule.MORTARED_REFRACTORY_BRICKS.get().defaultBlockState().setValue(MasonryTags.CURED, true));
        BlockPos ovenPos = new BlockPos(7, 2, 7);
        helper.setBlock(ovenPos, LimeModule.ANNEALING_OVEN.get());
        GlassFurnaceBlockEntity furnace = (GlassFurnaceBlockEntity) helper.getBlockEntity(CORE);
        AnnealingOvenBlockEntity oven = (AnnealingOvenBlockEntity) helper.getBlockEntity(ovenPos);
        SettlerEntity glassmaker = settler(helper, settlement);
        civ(helper, 4);
        Mixture glass = GlassRules.melt(GlassRules.potashBatch(false), 1500);
        apprentice(helper, owner, glassmaker, CORE,
                Glassware.annealed(Glassware.blown(Glassware.Shape.BOTTLE, glass, GlassRules.Wall.EVEN)), Professions.GLASSMAKER);
        glassmaker.giveSheet(WorkOrderItem.of("glass/flask"));
        glassmaker.setWorkDays(com.trtr.process.SettlerRules.SKILL_FULL_DAYS); // an old hand does not spoil a piece

        ItemStack batch = Compositions.with(LimeModule.GLASS_BATCH.get(), GlassRules.potashBatch(false));
        batch.setCount(3);
        stock(helper, batch, new ItemStack(Items.CHARCOAL, 24));
        work(helper, glassmaker);
        helper.assertTrue(furnace.isLit() && stored(helper, LimeModule.GLASS_BATCH.get()) == 0, "Three batches charged and the fire lit");
        // He tends the bellows while it melts; the potash-lime batch does not melt without them.
        int strokes = 0;
        for (int second = 0; second < 600 && !furnace.ready(); second++) {
            furnace.stepSecond();
            if (glassmaker.workStep()) strokes++;
        }
        helper.assertTrue(furnace.ready() && strokes > 5, "Melted and fined under his bellows: " + furnace.temperature() + " K, " + strokes);
        while (furnace.ready()) helper.assertTrue(glassmaker.workStep(), "He gathers while there is glass");
        int flasks = glassmaker.carried(stack -> stack.is(LimeModule.GLASS_FLASK.get()) && Glassware.unannealed(stack));
        helper.assertTrue(flasks >= 2, "Flasks to order, still hot: " + flasks);
        // Into the annealing oven.
        for (int i = 0; i < 6 && !oven.isLit(); i++) glassmaker.workStep();
        helper.assertTrue(oven.isLit() && glassmaker.carried(Glassware::unannealed) == 0, "The ware is in the oven and the oven lit");
        for (int second = 0; second < 900 && oven.isLit(); second++) {
            oven.stepSecond();
            furnace.stepSecond();
        }
        for (int second = 0; second < 900 && furnace.isLit(); second++) furnace.stepSecond();
        work(helper, glassmaker);
        helper.assertTrue(stored(helper, stack -> stack.is(LimeModule.GLASS_FLASK.get()) && !Glassware.unannealed(stack)) == flasks,
                "Every flask comes out annealed: " + stored(helper, LimeModule.GLASS_FLASK.get()));
        finish(helper, settlement);
    }

    @GameTest(template = "empty")
    public static void assayerWritesSlipsForTheStoreSoTooltipsShowNumbers(GameTestHelper helper) {
        floor(helper, Blocks.DIRT);
        FakePlayer owner = player(helper, "assay-owner");
        Settlement settlement = settlement(helper, owner);
        helper.setBlock(CENTER, KnowledgeModule.ASSAY_BENCH.get());
        SettlerEntity assayer = settler(helper, settlement);
        civ(helper, 5);
        apprentice(helper, owner, assayer, CENTER, new ItemStack(KnowledgeModule.ASSAY_SLIP.get()), Professions.ASSAYER);

        ItemStack ore = Compositions.with(TRTRItems.CRUSHED_ORE.get(), mix(DressingSubstances.CHALCOPYRITE, 6, TRTRSubstances.SILICA, 14));
        ore.setCount(5);
        ItemStack concentrate = Compositions.with(TRTRItems.ORE_CONCENTRATE.get(), mix(DressingSubstances.CHALCOPYRITE, 6));
        stock(helper, ore, concentrate, new ItemStack(Items.BREAD, 3));
        helper.assertTrue(!assayer.workStep(), "No reagent, no assay");
        stock(helper, new ItemStack(KnowledgeModule.ASSAY_REAGENT.get(), 1));
        work(helper, assayer);
        helper.assertTrue(stored(helper, stack -> stack.is(TRTRItems.CRUSHED_ORE.get()) && Descriptor.assayed(stack)) == 5,
                "The whole stack of ore is marked for one dose");
        helper.assertTrue(stored(helper, stack -> stack.is(TRTRItems.ORE_CONCENTRATE.get()) && Descriptor.assayed(stack)) == 0
                && stored(helper, KnowledgeModule.ASSAY_REAGENT.get()) == 0, "One dose, one stack");
        ItemStack slip = ItemStack.EMPTY;
        var chest = SettlerGameTests.chest(helper);
        for (int slot = 0; slot < chest.getContainerSize(); slot++) {
            if (chest.getItem(slot).is(KnowledgeModule.ASSAY_SLIP.get())) slip = chest.getItem(slot);
        }
        var report = slip.get(KnowledgeModule.ASSAY_REPORT.get());
        helper.assertTrue(report != null && Math.abs(report.composition().toMixture().amountOf(DressingSubstances.CHALCOPYRITE) - 6) < 1e-6,
                "The slip carries the composition");
        helper.assertTrue(stored(helper, Items.BREAD) == 3 && assayer.carriedCount() == 0, "Bread is not a sample");
        finish(helper, settlement);
    }

    @GameTest(template = "empty")
    public static void stokerWatersFuelsAndLightsTheBoilerButNeverDry(GameTestHelper helper) {
        floor(helper, Blocks.DIRT);
        FakePlayer owner = player(helper, "stoker-owner");
        Settlement settlement = settlement(helper, owner);
        helper.setBlock(CENTER, IronworksModule.COPPER_BOILER.get());
        BoilerBlockEntity boiler = (BoilerBlockEntity) helper.getBlockEntity(CENTER);
        SettlerEntity stoker = settler(helper, settlement);
        civ(helper, 5);
        helper.assertTrue(assign(helper, owner, stoker, CENTER) != null, "No steam engine has run yet: no stokers");
        civ(helper, 6);
        helper.assertTrue(assign(helper, owner, stoker, CENTER) == null && stoker.profession() == Professions.STOKER, "A stoker");

        stock(helper, new ItemStack(Items.CHARCOAL, 12), new ItemStack(IronworksModule.WATER_GAUGE.get()), new ItemStack(IronworksModule.SAFETY_VALVE.get()));
        work(helper, stoker);
        helper.assertTrue(boiler.hasWaterGauge() && boiler.boiler().safetyValve(), "He fits the gauge and the valve the store has");
        helper.assertTrue(boiler.boiler().fuelJoules() > 0 && !boiler.boiler().lit(), "Fuel on the grate, but he will not light a dry boiler");
        ItemStack[] buckets = {new ItemStack(Items.WATER_BUCKET), new ItemStack(Items.WATER_BUCKET), new ItemStack(Items.WATER_BUCKET)};
        stock(helper, buckets);
        work(helper, stoker);
        helper.assertTrue(boiler.boiler().waterFraction() >= 0.5 && boiler.boiler().lit(),
                "Water to the mark, then the fire: " + boiler.boiler().waterMb());
        helper.assertTrue(stored(helper, Items.BUCKET) == 2 && stored(helper, Items.WATER_BUCKET) == 1,
                "Two buckets were enough; the empties are back in the store");
        helper.assertTrue(stoker.carried(stack -> !stack.isEmpty()) == stoker.carried(stack -> stack.is(Items.CHARCOAL)),
                "He keeps only fuel on him");
        boiler.boiler().extinguish();
        finish(helper, settlement);
    }

    @GameTest(template = "empty")
    public static void machinistLoadsTreadlesAndCollectsOnlyWhatIsOrdered(GameTestHelper helper) {
        floor(helper, Blocks.DIRT);
        FakePlayer owner = player(helper, "machinist-owner");
        Settlement settlement = settlement(helper, owner);
        helper.setBlock(CENTER, IronworksModule.TREADLE_LATHE.get());
        MachineToolBlockEntity lathe = (MachineToolBlockEntity) helper.getBlockEntity(CENTER);
        SettlerEntity machinist = settler(helper, settlement);
        civ(helper, 6);
        apprentice(helper, owner, machinist, CENTER, new ItemStack(IronworksModule.TURNED_BUSHING.get()), Professions.MACHINIST);

        stock(helper, new ItemStack(Items.COPPER_INGOT, 2), new ItemStack(Items.BREAD));
        machinist.giveSheet(WorkOrderItem.of("machine/crude_lead_screw"));
        helper.assertTrue(!machinist.workStep() && lathe.input().isEmpty(), "The order is for screws: copper is left alone");
        machinist.giveSheet(WorkOrderItem.of("machine/turned_bushing"));
        work(helper, machinist);
        helper.assertTrue(lathe.input().getCount() == 2 && stored(helper, Items.COPPER_INGOT) == 0, "Both ingots on the lathe");
        PowerSettlement.Result idle = new PowerSettlement.Result(0, 0, 0, 0, 0);
        for (int round = 0; round < 2; round++) {
            for (int second = 0; second < (int) MachineTools.SECONDS; second++) lathe.settled(idle);
            helper.assertTrue(lathe.output().is(IronworksModule.TURNED_BUSHING.get()), "His foot on the treadle turns a bushing");
            work(helper, machinist);
        }
        helper.assertTrue(stored(helper, IronworksModule.TURNED_BUSHING.get()) == 2 && lathe.input().isEmpty() && machinist.carriedCount() == 0,
                "Two bushings in the store: " + stored(helper, IronworksModule.TURNED_BUSHING.get()));
        helper.assertTrue(stored(helper, Items.BREAD) == 1, "Bread is not a blank");

        // A screw lathe with the wrong screw in it: he changes the lead screw for the one the order needs.
        helper.setBlock(CENTER, IronworksModule.SCREW_LATHE.get());
        MachineToolBlockEntity screwLathe = (MachineToolBlockEntity) helper.getBlockEntity(CENTER);
        screwLathe.installScrew(new ItemStack(IronworksModule.LEAD_SCREW.get()));
        machinist.giveSheet(WorkOrderItem.of("machine/lead_screw"));
        stock(helper, new ItemStack(IronworksModule.CRUDE_LEAD_SCREW.get()), new ItemStack(com.trtr.forge.ForgeModule.WROUGHT_IRON_BAR.get()));
        work(helper, machinist);
        helper.assertTrue(screwLathe.screwPrecision() == 1 && !screwLathe.input().isEmpty() && stored(helper, IronworksModule.LEAD_SCREW.get()) == 1,
                "The crude screw is in, the better one in the store, and a bar on the lathe");
        finish(helper, settlement);
    }
}
