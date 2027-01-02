package com.trtr;

import java.util.UUID;

import com.mojang.authlib.GameProfile;
import com.trtr.block.CrucibleFurnaceBlock;
import com.trtr.block.DryingRackBlock;
import com.trtr.block.KilnBlock;
import com.trtr.block.entity.CrucibleFurnaceBlockEntity;
import com.trtr.block.entity.KilnBlockEntity;
import com.trtr.bronze.BronzeModule;
import com.trtr.chem.Heat;
import com.trtr.civ.CivModule;
import com.trtr.clay.BrickMoldItem;
import com.trtr.clay.ClayModule;
import com.trtr.clay.Clays;
import com.trtr.clay.Glazing;
import com.trtr.component.Compositions;
import com.trtr.crafting.KilnRecipes;
import com.trtr.fluid.FluidModule;
import com.trtr.fluid.VesselBlockItem;
import com.trtr.fluid.VesselKind;
import com.trtr.forge.ForgeModule;
import com.trtr.forge.TongsItem;
import com.trtr.handwork.ChoppingBlockBlock;
import com.trtr.handwork.HandWork;
import com.trtr.handwork.HandworkBlockEntity;
import com.trtr.handwork.HandworkModule;
import com.trtr.haulage.Carried;
import com.trtr.haulage.HaulageModule;
import com.trtr.haulage.PackContainer;
import com.trtr.haulage.ToolPouchItem;
import com.trtr.haulage.WornPack;
import com.trtr.heat.CharcoalKilnBlock;
import com.trtr.heat.CharcoalKilnBlockEntity;
import com.trtr.heat.HeatModule;
import com.trtr.item.CrucibleItem;
import com.trtr.knowledge.KnowledgeModule;
import com.trtr.knowledge.PyrometricConeItem;
import com.trtr.knowledge.PyrometricConeItem.ConeGrade;
import com.trtr.lime.LimeModule;
import com.trtr.process.CharcoalHeap;
import com.trtr.process.ClayBody;
import com.trtr.process.FurnaceFuel;
import com.trtr.process.Fusing;
import com.trtr.process.Ores;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** Step 2 Wave 1 接线测试：独立坩埚与陶窑炼铜、后续背包与工具袋、原地转向、劈柴墩、固定炭窑、连排砖模、测温锥梯度、裂器分流。 */
@GameTestHolder(TRTR.MODID)
@PrefixGameTestTemplate(false)
public class Wave1EarlyGameTests {
    private static final BlockPos ORIGIN = new BlockPos(2, 2, 2);

    private static FakePlayer player(GameTestHelper helper, BlockPos at) {
        FakePlayer player = new FakePlayer(helper.getLevel(), new GameProfile(UUID.randomUUID(), "wave1-test"));
        player.setGameMode(GameType.SURVIVAL);
        Vec3 pos = Vec3.atCenterOf(helper.absolutePos(at));
        player.setPos(pos.x, pos.y, pos.z);
        return player;
    }

    private static BlockHitResult hit(GameTestHelper helper, BlockPos rel, Direction face) {
        BlockPos abs = helper.absolutePos(rel);
        Vec3 center = Vec3.atCenterOf(abs).relative(face, 0.5);
        return new BlockHitResult(center, face, abs, false);
    }

    private static void step(com.trtr.multiblock.FurnaceBlockEntity furnace, int seconds) {
        for (int i = 0; i < seconds; i++) furnace.stepSecond();
    }

    /** S3 + S7：孔雀石矿块可直接装入独立坩埚，进带三节砖烟囱的陶窑熔铜，用火钳夹出浇铸，并能换炉、重载保留状态。 */
    @GameTest(template = "empty")
    public static void portableCrucibleSmeltsInKilnAndSwapsFurnace(GameTestHelper helper) {
        FakePlayer player = player(helper, ORIGIN.south(2));
        ItemStack chunk = Compositions.with(TRTRItems.MALACHITE_CHUNK.get(), Ores.malachite(Ores.Grade.RICH));
        helper.assertTrue(CrucibleFurnaceBlockEntity.chargeable(chunk), "Raw malachite chunk is directly chargeable (S7)");

        ItemStack pot = new ItemStack(TRTRItems.CRUCIBLE.get());
        for (int i = 0; i < 4; i++) {
            helper.assertTrue(CrucibleItem.charge(pot, chunk, helper.getLevel(), helper.absolutePos(ORIGIN)), "Charge chunk " + i);
        }
        for (int i = 0; i < 2; i++) {
            helper.assertTrue(CrucibleItem.charge(pot, new ItemStack(Items.CHARCOAL), helper.getLevel(), helper.absolutePos(ORIGIN)), "Charge charcoal");
        }
        helper.assertTrue(KilnRecipes.accepts(pot), "Kiln accepts charged crucible");

        // Pottery kiln with a 3-block brick chimney burning charcoal reaches > 1400 K and melts copper inside the crucible.
        helper.setBlock(ORIGIN, TRTRBlocks.KILN.get());
        for (int y = 1; y <= 3; y++) helper.setBlock(ORIGIN.above(y), Blocks.BRICKS);
        KilnBlockEntity kiln = helper.getBlockEntity(ORIGIN);
        helper.assertTrue(kiln.insert(pot) == 1, "Charged crucible inserted into kiln");
        for (int i = 0; i < 16; i++) kiln.addFuel(FurnaceFuel.CHARCOAL);
        helper.assertTrue(kiln.ignite(), "Kiln ignited");
        for (int sec = 0; sec < 240 && !CrucibleItem.isMolten(kiln.getItem(2), helper.getLevel().getGameTime(), kiln.ambientK()); sec++) {
            if (kiln.fuelCount() < 4) kiln.addFuel(FurnaceFuel.CHARCOAL);
            kiln.stepSecond();
        }
        ItemStack hotPot = kiln.getItem(2);
        helper.assertTrue(CrucibleItem.isMolten(hotPot, helper.getLevel().getGameTime(), kiln.ambientK()),
                "Crucible melts copper inside charcoal kiln with 3-block chimney (T=" + kiln.temperature() + " K)");

        // Lift hot crucible with tongs and pour directly into an ingot mold in the offhand.
        ItemStack tongs = new ItemStack(ForgeModule.IRON_TONGS.get());
        ItemStack mold = new ItemStack(TRTRItems.CastShape.INGOT.mold());
        player.setItemInHand(InteractionHand.MAIN_HAND, tongs);
        player.setItemInHand(InteractionHand.OFF_HAND, mold);
        helper.getBlockState(ORIGIN).useItemOn(tongs, helper.getLevel(), player, InteractionHand.MAIN_HAND, hit(helper, ORIGIN, Direction.NORTH));
        helper.assertTrue(TongsItem.held(tongs).is(TRTRItems.CRUCIBLE.get()), "Tongs lifted crucible from kiln");
        tongs.use(helper.getLevel(), player, InteractionHand.MAIN_HAND);
        boolean gotCopper = false;
        for (int i = 0; i < player.getInventory().getContainerSize(); i++) {
            ItemStack st = player.getInventory().getItem(i);
            if (st.is(Items.COPPER_INGOT) || st.is(TRTRItems.CRUDE_COPPER.get())) gotCopper = true;
        }
        helper.assertTrue(gotCopper, "Pouring molten crucible held in tongs into a mold yields copper");

        // Swap crucible between two crucible furnaces and verify state persistence across save/load.
        BlockPos f1Pos = ORIGIN.east(2), f2Pos = ORIGIN.east(3);
        helper.setBlock(f1Pos, TRTRBlocks.CRUCIBLE_FURNACE.get().defaultBlockState().setValue(CrucibleFurnaceBlock.OPEN, true));
        helper.setBlock(f2Pos, TRTRBlocks.CRUCIBLE_FURNACE.get().defaultBlockState().setValue(CrucibleFurnaceBlock.OPEN, true));
        CrucibleFurnaceBlockEntity f1 = helper.getBlockEntity(f1Pos);
        CrucibleFurnaceBlockEntity f2 = helper.getBlockEntity(f2Pos);
        f1.charge(chunk);
        f1.charge(new ItemStack(Items.CHARCOAL));
        double beforeMol = f1.crucible().contents().totalMoles();
        ItemStack lifted = f1.liftCrucible();
        helper.assertTrue(!f1.hasCrucible() && !CrucibleItem.isEmpty(lifted), "Lifting crucible empties furnace 1 and carries charge");
        var reg = helper.getLevel().registryAccess();
        f1.loadWithComponents(f1.saveWithoutMetadata(reg), reg);
        helper.assertTrue(!f1.hasCrucible(), "hasCrucible=false persists across NBT reload");
        f2.seatCrucible(lifted);
        helper.assertTrue(f2.hasCrucible() && Math.abs(f2.crucible().contents().totalMoles() - beforeMol) < 1e-6,
                "Seating crucible into furnace 2 preserves exact contents");
        helper.succeed();
    }

    /** #04 + #05：皮革/帆布/金属框架背包容量逐级扩展；工具袋单快捷栏位切换且接入 Carried 供木工台等磨损耐久。 */
    @GameTest(template = "empty")
    public static void tieredPacksAndToolPouchWorkThroughCarried(GameTestHelper helper) {
        FakePlayer player = player(helper, ORIGIN);
        helper.assertTrue(HaulageModule.LEATHER_PACK.get().slots() == 108, "Leather pack has 108 slots");
        helper.assertTrue(HaulageModule.CANVAS_PACK.get().slots() == 144, "Canvas pack has 144 slots");
        helper.assertTrue(HaulageModule.FRAME_PACK.get().slots() == 180, "Frame pack has 180 slots");

        ItemStack framePack = new ItemStack(HaulageModule.FRAME_PACK.get());
        WornPack.wear(player, framePack);
        PackContainer worn = PackContainer.of(player);
        helper.assertTrue(worn.getContainerSize() == 180, "Worn frame pack exposes all 180 slots");
        worn.setItem(179, new ItemStack(Items.COPPER_INGOT, 5));

        ItemStack pouch = new ItemStack(HaulageModule.TOOL_POUCH.get());
        helper.assertTrue(!ToolPouchItem.accepts(new ItemStack(Items.DIRT)), "Tool pouch rejects dirt");
        helper.assertTrue(!ToolPouchItem.accepts(new ItemStack(HaulageModule.LEATHER_PACK.get())), "Tool pouch rejects packs");
        helper.assertTrue(!ToolPouchItem.accepts(new ItemStack(HaulageModule.TOOL_POUCH.get())), "Tool pouch rejects nested pouches");

        var items = ToolPouchItem.readItems(pouch);
        items.set(0, new ItemStack(TRTRItems.FLINT_AXE.get()));
        items.set(1, new ItemStack(TRTRItems.STONE_HAMMER.get()));
        items.set(2, new ItemStack(TRTRItems.FLINT_KNIFE.get()));
        ToolPouchItem.writeItems(pouch, items);
        helper.assertTrue(ToolPouchItem.handleModel(pouch) == 0.50F, "Active axe displays axe handle on pouch");

        // Place the loaded tool pouch inside the worn frame pack and verify Carried.of finds & wears tools inside it.
        worn.setItem(10, pouch);
        Container carried = Carried.of(player);
        ItemStack foundHammer = ItemStack.EMPTY;
        for (int s = 0; s < carried.getContainerSize(); s++) {
            ItemStack st = carried.getItem(s);
            if (st.is(TRTRItems.STONE_HAMMER.get())) {
                foundHammer = st;
                break;
            }
        }
        helper.assertTrue(!foundHammer.isEmpty(), "Carried.of finds hammer inside a tool pouch stored inside worn frame pack");
        foundHammer.setDamageValue(5);
        carried.setChanged();
        ItemStack reloadedPouch = PackContainer.of(player).getItem(10);
        helper.assertTrue(ToolPouchItem.readItems(reloadedPouch).get(1).getDamageValue() == 5,
                "Durability deducted through Carried persists back into tool pouch inside worn pack");

        // Single-hotbar-slot cycling: empty hand draws tool 0, cycling swaps tool 0 <-> tool 1 in place.
        player.getInventory().selected = 0;
        player.getInventory().setItem(0, ItemStack.EMPTY);
        helper.assertTrue(ToolPouchItem.cycle(player, 1), "First cycle draws active tool into hotbar slot 0");
        helper.assertTrue(player.getMainHandItem().is(TRTRItems.FLINT_AXE.get()), "Slot 0 holds flint axe");
        helper.assertTrue(ToolPouchItem.cycle(player, 1), "Second cycle swaps axe with hammer in place");
        helper.assertTrue(player.getMainHandItem().is(TRTRItems.STONE_HAMMER.get()), "Slot 0 now holds stone hammer");
        helper.succeed();
    }

    /** #35：未点火的陶窑与坩埚炉可原地转向且保留已装料与燃料；点火后禁止转向。 */
    @GameTest(template = "empty")
    public static void unlitKilnAndCrucibleFurnaceRotateInPlacePreservingContents(GameTestHelper helper) {
        FakePlayer player = player(helper, ORIGIN.south(2));
        player.setShiftKeyDown(true);

        // Pottery kiln
        helper.setBlock(ORIGIN, TRTRBlocks.KILN.get().defaultBlockState().setValue(KilnBlock.FACING, Direction.NORTH));
        KilnBlockEntity kiln = helper.getBlockEntity(ORIGIN);
        kiln.insert(new ItemStack(Items.CLAY_BALL, 6));
        kiln.addFuel(FurnaceFuel.FIREWOOD);
        helper.getBlockState(ORIGIN).useWithoutItem(helper.getLevel(), player, hit(helper, ORIGIN, Direction.EAST));
        helper.assertTrue(helper.getBlockState(ORIGIN).getValue(KilnBlock.FACING) == Direction.EAST, "Unlit kiln rotated clockwise");
        helper.assertTrue(kiln.getItem(2).getCount() == 6 && kiln.fuelCount() == 1, "Kiln kept loaded clay and firewood after rotation");
        kiln.ignite();
        helper.getBlockState(ORIGIN).useWithoutItem(helper.getLevel(), player, hit(helper, ORIGIN, Direction.SOUTH));
        helper.assertTrue(helper.getBlockState(ORIGIN).getValue(KilnBlock.FACING) == Direction.EAST, "Lit kiln refuses rotation");

        // Crucible furnace
        BlockPos fPos = ORIGIN.east(2);
        helper.setBlock(fPos, TRTRBlocks.CRUCIBLE_FURNACE.get().defaultBlockState().setValue(CrucibleFurnaceBlock.FACING, Direction.NORTH));
        CrucibleFurnaceBlockEntity furnace = helper.getBlockEntity(fPos);
        furnace.charge(new ItemStack(Items.COPPER_INGOT));
        furnace.addFuel(FurnaceFuel.CHARCOAL);
        helper.getBlockState(fPos).useWithoutItem(helper.getLevel(), player, hit(helper, fPos, Direction.EAST));
        helper.assertTrue(helper.getBlockState(fPos).getValue(CrucibleFurnaceBlock.FACING) == Direction.EAST, "Unlit crucible furnace rotated clockwise");
        helper.assertTrue(!furnace.crucible().isEmpty() && furnace.fuelCount() == 1, "Crucible furnace kept charge and fuel after rotation");
        furnace.ignite();
        helper.getBlockState(fPos).useWithoutItem(helper.getLevel(), player, hit(helper, fPos, Direction.EAST));
        helper.assertTrue(helper.getBlockState(fPos).getValue(CrucibleFurnaceBlock.FACING) == Direction.EAST, "Lit crucible furnace refuses rotation");
        helper.succeed();
    }

    /** #41：劈柴墩放原木、斧头连续劈成湿木柴、斧头磨损并可一次抱走柴捆。 */
    @GameTest(template = "empty")
    public static void choppingBlockSplitsLogsWithAxeWear(GameTestHelper helper) {
        FakePlayer player = player(helper, ORIGIN.south(1));
        helper.setBlock(ORIGIN, HandworkModule.CHOPPING_BLOCK.get());
        HandworkBlockEntity bench = helper.getBlockEntity(ORIGIN);

        player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.OAK_LOG, 2));
        bench.use(player, InteractionHand.MAIN_HAND, Vec3.ZERO);
        helper.assertTrue(helper.getBlockState(ORIGIN).getValue(ChoppingBlockBlock.LOG) == 1
                && helper.getBlockState(ORIGIN).getValue(ChoppingBlockBlock.WAITING), "Stump holds stacked logs");

        ItemStack axe = new ItemStack(TRTRItems.FLINT_AXE.get());
        player.setItemInHand(InteractionHand.MAIN_HAND, axe);
        for (int i = 0; i < HandWork.PARTS * 2; i++) {
            player.getCooldowns().removeCooldown(axe.getItem());
            bench.use(player, InteractionHand.MAIN_HAND, Vec3.ZERO);
        }
        helper.assertTrue(axe.getDamageValue() == 2, "Axe took 1 wear per split log: " + axe.getDamageValue());
        helper.assertTrue(helper.getBlockState(ORIGIN).getValue(ChoppingBlockBlock.SPLIT), "Split firewood bundle visible on stump");

        // Wait past HandworkBlockEntity.HOLD_TICKS (6 ticks) before picking up the bundle, as a player releases the button.
        helper.runAfterDelay(8, () -> {
            player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
            bench.use(player, InteractionHand.MAIN_HAND, Vec3.ZERO);
            int green = 0;
            for (int s = 0; s < player.getInventory().getContainerSize(); s++) {
                ItemStack st = player.getInventory().getItem(s);
                if (st.is(HeatModule.GREEN_FIREWOOD.get())) green += st.getCount();
            }
            helper.assertTrue(green == 8, "Two split logs yield 8 green firewood, got " + green);
            helper.succeed();
        });
    }

    /** #47：固定砖炭窑免封土可反复烧炭并收集木焦油，敞门烧则漏风少产炭。 */
    @GameTest(template = "empty")
    public static void brickCharcoalKilnIsReusableAndCatchesTar(GameTestHelper helper) {
        FakePlayer player = player(helper, ORIGIN.south(1));
        BlockPos sealedPos = ORIGIN, openPos = ORIGIN.east(2);
        helper.setBlock(sealedPos, HeatModule.CHARCOAL_KILN.get().defaultBlockState().setValue(CharcoalKilnBlock.OPEN, false));
        helper.setBlock(openPos, HeatModule.CHARCOAL_KILN.get().defaultBlockState().setValue(CharcoalKilnBlock.OPEN, true));
        CharcoalKilnBlockEntity sealed = helper.getBlockEntity(sealedPos);
        CharcoalKilnBlockEntity open = helper.getBlockEntity(openPos);

        for (int i = 0; i < 4; i++) {
            sealed.loadWood(new ItemStack(TRTRItems.FIREWOOD_STACK.get()), player);
            sealed.loadJar(new ItemStack(BronzeModule.JAR.get()), player);
            open.loadWood(new ItemStack(TRTRItems.FIREWOOD_STACK.get()), player);
        }
        helper.assertTrue(sealed.ignite() && open.ignite(), "Both charcoal kilns ignited");
        for (int step = 0; step < CharcoalHeap.STEPS; step++) {
            sealed.burnStep(false);
            open.burnStep(true);
        }
        helper.assertTrue(sealed.charcoal() == 4 * CharcoalHeap.CHARCOAL_PER_LOG && sealed.tar() == 4,
                "Sealed 4-batch brick charcoal kiln yields 12 charcoal and 4 wood tar: " + sealed.charcoal() + "/" + sealed.tar());
        helper.assertTrue(open.charcoal() < sealed.charcoal(), "Open brick door yields less charcoal: " + open.charcoal());
        helper.assertTrue(helper.getBlockState(sealedPos).is(HeatModule.CHARCOAL_KILN.get()), "Kiln structure remains intact for reuse");
        helper.assertTrue(sealed.unloadProducts(player) && sealed.loadWood(new ItemStack(TRTRItems.FIREWOOD_STACK.get()), player) == 4,
                "Kiln unloads products and reloads immediately");
        helper.succeed();
    }

    /** #49：连排砖模（4连/6连）按模具尺寸取泥压坯并整板脱模到晾架，保留泥料，晾干可入窑烧砖。 */
    @GameTest(template = "empty")
    public static void gangBrickMoldPressesBatchAndDriesOnRack(GameTestHelper helper) {
        FakePlayer player = player(helper, ORIGIN.south(1));
        BlockPos rack1 = ORIGIN, rack2 = ORIGIN.east(2);
        helper.setBlock(rack1, TRTRBlocks.DRYING_RACK.get());
        helper.setBlock(rack2, TRTRBlocks.DRYING_RACK.get());

        // 4-cavity mold with standard tempered clay
        ItemStack mold4 = new ItemStack(ClayModule.BRICK_MOLD.get());
        player.getInventory().setItem(1, new ItemStack(TRTRItems.TEMPERED_CLAY.get(), 4));
        player.setItemInHand(InteractionHand.MAIN_HAND, mold4);
        mold4.use(helper.getLevel(), player, InteractionHand.MAIN_HAND);
        helper.assertTrue(BrickMoldItem.isFilled(mold4) && BrickMoldItem.loaded(mold4) == 4, "4-cavity mold filled");
        mold4.useOn(new net.minecraft.world.item.context.UseOnContext(player, InteractionHand.MAIN_HAND, hit(helper, rack1, Direction.NORTH)));
        helper.assertTrue(!BrickMoldItem.isFilled(mold4) && helper.getBlockState(rack1).getValue(DryingRackBlock.BRICKS) == 1
                && helper.getBlockState(rack1).getValue(DryingRackBlock.STAGE) == 1, "4 bricks demolded onto rack 1");

        // 6-cavity mold with custom fireclay-grog body
        ClayBody fireBody = new ClayBody(ClayBody.Clay.FIRE, ClayBody.Temper.GROG, 30, ClayBody.Wall.COILED);
        ItemStack fireClay = Clays.with(new ItemStack(TRTRItems.TEMPERED_CLAY.get(), 6), fireBody);
        ItemStack mold6 = new ItemStack(ClayModule.LARGE_BRICK_MOLD.get());
        player.getInventory().setItem(2, fireClay);
        player.setItemInHand(InteractionHand.MAIN_HAND, mold6);
        mold6.use(helper.getLevel(), player, InteractionHand.MAIN_HAND);
        mold6.useOn(new net.minecraft.world.item.context.UseOnContext(player, InteractionHand.MAIN_HAND, hit(helper, rack2, Direction.NORTH)));
        helper.assertTrue(helper.getBlockState(rack2).getValue(DryingRackBlock.BRICKS) == 2, "6 bricks demolded onto rack 2");

        // Dry rack 2 to stage 3 and collect dry raw bricks preserving ClayBody
        helper.setBlock(rack2, helper.getBlockState(rack2).setValue(DryingRackBlock.STAGE, 3));
        if (helper.getBlockEntity(rack2) instanceof com.trtr.block.entity.DryingRackBlockEntity be) {
            be.setBrickBody(fireBody);
        }
        player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
        helper.getBlockState(rack2).useWithoutItem(helper.getLevel(), player, hit(helper, rack2, Direction.NORTH));
        ItemStack collected = ItemStack.EMPTY;
        for (int s = 0; s < player.getInventory().getContainerSize(); s++) {
            ItemStack st = player.getInventory().getItem(s);
            if (st.is(ClayModule.RAW_BRICK.get())) collected = st;
        }
        helper.assertTrue(collected.getCount() == 6 && Clays.body(collected).equals(fireBody) && !collected.has(ClayModule.DRYING.get()),
                "Collected 6 bone-dry fireclay raw bricks with preserved ClayBody");
        ItemStack fired = KilnRecipes.result(collected, 1200);
        helper.assertTrue(fired != null && fired.is(Items.BRICK) && fired.getCount() == 6, "Raw bricks fire into 6 bricks");
        helper.succeed();
    }

    /** #53：多号数测温锥在陶窑上下两层烧后呈现不同弯曲程度与最高温读数。 */
    @GameTest(template = "empty")
    public static void pyrometricConeSeriesShowsTierBendingDifference(GameTestHelper helper) {
        helper.setBlock(ORIGIN, TRTRBlocks.KILN.get());
        KilnBlockEntity kiln = helper.getBlockEntity(ORIGIN);

        ItemStack lowCone = new ItemStack(KnowledgeModule.PYROMETRIC_CONE.get());
        PyrometricConeItem.setGrade(lowCone, ConeGrade.CONE_06);
        ItemStack midCone = new ItemStack(KnowledgeModule.PYROMETRIC_CONE.get());
        PyrometricConeItem.setGrade(midCone, ConeGrade.CONE_1);
        ItemStack highCone = new ItemStack(KnowledgeModule.PYROMETRIC_CONE.get());
        PyrometricConeItem.setGrade(highCone, ConeGrade.CONE_10);

        // Place Cone 06 in slot 2 (lower tier), Cone 10 in slot 3 (lower tier), Cone 1 in slot 0 (upper tier).
        kiln.insert(2, lowCone, 1);
        kiln.insert(3, highCone, 1);
        kiln.insert(0, midCone, 1);
        for (int i = 0; i < 6; i++) kiln.addFuel(FurnaceFuel.FIREWOOD);
        kiln.ignite();
        step(kiln, 160);

        ItemStack lower06 = kiln.getItem(2);
        ItemStack lower10 = kiln.getItem(3);
        ItemStack upper1 = kiln.getItem(0);
        helper.assertTrue(PyrometricConeItem.peak(lower06) > PyrometricConeItem.peak(upper1),
                "Lower tier cone records hotter peak than upper tier cone: " + PyrometricConeItem.peak(lower06) + " vs " + PyrometricConeItem.peak(upper1));
        helper.assertTrue(PyrometricConeItem.bendStage(lower06) >= 2 && PyrometricConeItem.bendStage(lower10) == 0,
                "Cone 06 bends in firewood kiln while Cone 10 remains upright: stages " + PyrometricConeItem.bendStage(lower06) + " / " + PyrometricConeItem.bendStage(lower10));
        helper.succeed();
    }

    /** #54：开片漏水釉陶罐仍可装生石灰等干散料防潮；碎陶片可垫窑使烧裂减半并保留在存档中。 */
    @GameTest(template = "empty")
    public static void crackedWareReusesLeakingJarAndPotsherdSetters(GameTestHelper helper) {
        FakePlayer player = player(helper, ORIGIN.south(1));
        // Fireclay + 10% sand with ash glaze mismatches expansion -> CRAZED/FLAKED leaking jar
        ClayBody mismatch = new ClayBody(ClayBody.Clay.FIRE, ClayBody.Temper.SAND, 10, ClayBody.Wall.COILED);
        ItemStack crazedJar = Clays.with(new ItemStack(FluidModule.item(VesselKind.GLAZED_JAR)), mismatch);
        helper.assertTrue(Glazing.fit(crazedJar) != Fusing.Fit.SOUND, "Test glazed jar has mismatched cracked glaze");

        player.getInventory().setItem(1, new ItemStack(LimeModule.QUICKLIME.get(), 10));
        int packed = VesselBlockItem.packDry(player, crazedJar, ItemStack.EMPTY);
        helper.assertTrue(packed == 10 && VesselBlockItem.dryContents(crazedJar).getCount() == 10 && crazedJar.getMaxStackSize() == 1,
                "Leaking glazed jar packs 10 quicklime dry goods safely");

        // Potsherd setters in pottery kiln
        helper.setBlock(ORIGIN, TRTRBlocks.KILN.get());
        KilnBlockEntity kiln = helper.getBlockEntity(ORIGIN);
        ItemStack sherds = new ItemStack(CivModule.POTSHERD.get(), 4);
        player.setItemInHand(InteractionHand.MAIN_HAND, sherds);
        for (int i = 0; i < 4; i++) {
            helper.getBlockState(ORIGIN).useItemOn(sherds, helper.getLevel(), player, InteractionHand.MAIN_HAND, hit(helper, ORIGIN, Direction.NORTH));
        }
        helper.assertTrue(kiln.setters() == 4 && Math.abs(kiln.setterFactor() - 0.5) < 1e-9,
                "4 potsherd setters halve firing crack risk");
        var reg = helper.getLevel().registryAccess();
        kiln.loadWithComponents(kiln.saveWithoutMetadata(reg), reg);
        helper.assertTrue(kiln.setters() == 4, "Kiln setters persist across NBT reload");
        helper.succeed();
    }
}
