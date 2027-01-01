package com.trtr;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import com.mojang.authlib.GameProfile;
import com.trtr.chem.MineSubstances;
import com.trtr.chem.TRTRSubstances;
import com.trtr.fluid.Atmosphere;
import com.trtr.life.LifeModule;
import com.trtr.mineworks.MineAtmosphere;
import com.trtr.mineworks.MineBlockEntities;
import com.trtr.mineworks.MineBlocks;
import com.trtr.mineworks.MineDrainage;
import com.trtr.mineworks.MineEvents;
import com.trtr.mineworks.MineLighting;
import com.trtr.mineworks.MineWorksModule;
import com.trtr.network.PowerSettlement;
import com.trtr.power.ChainPumpBlockEntity;
import com.trtr.power.MachineBlock;
import com.trtr.power.MechanicalBlockEntity;
import com.trtr.power.MechanicalNetwork;
import com.trtr.power.PowerModule;
import com.trtr.power.WheelBlock;
import com.trtr.power.WinchBlockEntity;
import com.trtr.process.GasRules;
import com.trtr.process.MineAir;
import com.trtr.rockbreak.RockBreakModule;
import com.trtr.rockbreak.RoofCollapse;
import com.trtr.rockbreak.RubbleBlock;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/**
 * 井巷模块接线测试（docs/019 二：通风、排水、提升与运输、照明）。数值规则由 MineWorksRulesTest 覆盖。
 * 井下空间用 MineAtmosphere.spaceAt 直接建立、Space.step 直接推进一秒，不等真实时间；
 * 服务器自己的每秒步进可能在测试中途多推一步，所以对累计量的断言都留了余地。
 */
@GameTestHolder(TRTR.MODID)
@PrefixGameTestTemplate(false)
public class MineWorksGameTests {
    private static FakePlayer player(GameTestHelper helper) {
        FakePlayer player = new FakePlayer(helper.getLevel(), new GameProfile(UUID.randomUUID(), "mineworks-test"));
        player.setGameMode(GameType.SURVIVAL);
        player.getInventory().selected = 8;
        Vec3 origin = Vec3.atCenterOf(helper.absolutePos(new BlockPos(4, 1, 7)));
        player.setPos(origin.x, origin.y, origin.z);
        return player;
    }

    private static void use(GameTestHelper helper, FakePlayer player, BlockPos relative, ItemStack held) {
        player.setItemInHand(InteractionHand.MAIN_HAND, held);
        BlockPos pos = helper.absolutePos(relative);
        BlockHitResult hit = new BlockHitResult(Vec3.atCenterOf(pos), Direction.UP, pos, false);
        BlockState state = helper.getBlockState(relative);
        var result = state.useItemOn(held, helper.getLevel(), player, InteractionHand.MAIN_HAND, hit);
        if (result == net.minecraft.world.ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION) {
            state.useWithoutItem(helper.getLevel(), player, hit);
        }
    }

    /** A hollow box of `wall`: the outer corners are inclusive, the inside is air. */
    private static void box(GameTestHelper helper, BlockPos from, BlockPos to, Block wall) {
        for (int x = from.getX(); x <= to.getX(); x++) {
            for (int y = from.getY(); y <= to.getY(); y++) {
                for (int z = from.getZ(); z <= to.getZ(); z++) {
                    boolean shell = x == from.getX() || x == to.getX() || y == from.getY() || y == to.getY()
                            || z == from.getZ() || z == to.getZ();
                    helper.setBlock(new BlockPos(x, y, z), shell ? wall : Blocks.AIR);
                }
            }
        }
    }

    private static void solid(GameTestHelper helper, BlockPos from, BlockPos to, Block block) {
        for (int x = from.getX(); x <= to.getX(); x++) {
            for (int y = from.getY(); y <= to.getY(); y++) {
                for (int z = from.getZ(); z <= to.getZ(); z++) helper.setBlock(new BlockPos(x, y, z), block);
            }
        }
    }

    private static boolean near(double actual, double expected, double tolerance) {
        return Math.abs(actual - expected) <= tolerance;
    }

    private static double concentration(GameTestHelper helper, BlockPos relative, com.trtr.chem.Substance substance) {
        return Atmosphere.concentration(helper.getLevel(), helper.absolutePos(relative), substance);
    }

    /** A heading 5 x 2 x 3 inside solid stone with four torches on the floor; returns the torch positions. */
    private static List<BlockPos> torchLitHeading(GameTestHelper helper) {
        box(helper, new BlockPos(1, 0, 1), new BlockPos(7, 3, 5), Blocks.STONE);
        List<BlockPos> torches = List.of(new BlockPos(2, 1, 2), new BlockPos(6, 1, 2), new BlockPos(2, 1, 4), new BlockPos(6, 1, 4));
        for (BlockPos torch : torches) helper.setBlock(torch, Blocks.TORCH);
        return torches;
    }

    /** Step until every torch has gone out for want of air; returns the seconds it took. */
    private static int burnOutTheAir(GameTestHelper helper, MineAtmosphere.Space space, List<BlockPos> torches) {
        for (int second = 1; second <= 4000; second++) {
            space.step();
            // below 17% a torch first burns dim (docs/019), which is still a flame: it is out when it is no torch at all
            if (torches.stream().noneMatch(torch -> MineLighting.isTorch(helper.getBlockState(torch)))) return second;
        }
        return -1;
    }

    @GameTest(template = "empty", skyAccess = true)
    public static void aSecondOpeningAtAnotherHeightBringsTheAirBack(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        List<BlockPos> torches = torchLitHeading(helper);
        BlockPos inside = new BlockPos(4, 2, 3);
        MineAtmosphere.Space space = MineAtmosphere.spaceAt(level, helper.absolutePos(inside));
        helper.assertTrue(space != null && burnOutTheAir(helper, space, torches) > 0, "First burn the air out");
        double foul = space.oxygenFraction();

        // one opening: a slow exchange
        helper.setBlock(new BlockPos(1, 1, 3), Blocks.AIR);
        helper.assertTrue(space.rescan() && space.openings() == 1, "One hole in the wall is one opening");
        helper.assertTrue(near(space.exchangePerMinute(), MineAir.OPENING_EXCHANGE, 1e-9), "One opening changes 5% a minute");
        for (int i = 0; i < 120; i++) space.step();
        double oneOpening = space.oxygenFraction();
        helper.assertTrue(oneOpening > foul && oneOpening < 0.19, "Two minutes on one opening barely help: " + foul + " -> " + oneOpening);
        helper.assertTrue(concentration(helper, inside, TRTRSubstances.CARBON_DIOXIDE) > 0, "The CO2 stays with the opened space");

        // a second opening one block higher on the far side: a natural draught
        helper.setBlock(new BlockPos(7, 2, 3), Blocks.AIR);
        helper.assertTrue(space.rescan() && space.openings() == 2 && space.heightDifference() == 1,
                "Two openings at different heights: " + space.openings() + " / " + space.heightDifference());
        helper.assertTrue(space.swept() > 0.9, "The draught sweeps the whole heading: " + space.swept());
        double draught = space.exchangePerMinute();
        helper.assertTrue(draught > 0.2, "Draught on top of diffusion: " + draught);
        for (int i = 0; i < 600; i++) space.step();
        helper.assertTrue(space.oxygenFraction() > 0.20, "Ten minutes of through draught: fresh again, got " + space.oxygenFraction());
        helper.assertTrue(MineLighting.relight(level, helper.absolutePos(torches.get(0)))
                && helper.getBlockState(torches.get(0)).is(Blocks.TORCH), "Now the torch lights again");

        // a ventilation furnace draws harder still
        BlockPos furnacePos = new BlockPos(4, 0, 3);
        FakePlayer player = player(helper);
        helper.setBlock(furnacePos, MineWorksModule.VENTILATION_FURNACE.get());
        ItemStack charcoal = new ItemStack(Items.CHARCOAL, 2);
        use(helper, player, furnacePos, charcoal);
        helper.assertTrue(helper.getBlockState(furnacePos).getValue(BlockStateProperties.LIT) && charcoal.getCount() == 1,
                "A piece of charcoal lights the furnace");
        helper.assertTrue(space.rescan() && space.exchangePerMinute() > draught + 0.2, "A lit furnace pulls 60%: " + space.exchangePerMinute());
        helper.setBlock(new BlockPos(4, 0, 3), MineWorksModule.VENTILATION_FURNACE.get());
        helper.assertTrue(space.rescan() && near(space.exchangePerMinute(), draught, 1e-9), "An unlit one does nothing");

        // a brattice across the heading cuts the far half off: connected is not the same as ventilated
        for (int y = 1; y <= 2; y++) {
            for (int z = 2; z <= 4; z++) helper.setBlock(new BlockPos(4, y, z), MineWorksModule.BRATTICE.get());
        }
        boolean split = space.rescan();
        // twelve blocks of heading on either side, plus the hole through the wall
        helper.assertTrue(split && space.openings() == 1 && space.volume() == 13,
                "Each side of the brattice is its own space: " + split + " / " + space.openings() + " / " + space.volume());
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void firedampExplodesOnlyInsideItsLimits(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        // two sealed headings, 3 x 2 x 1 = 6 blocks = 240 mol of air each
        box(helper, new BlockPos(1, 0, 1), new BlockPos(5, 3, 3), Blocks.STONE);
        box(helper, new BlockPos(1, 0, 5), new BlockPos(5, 3, 7), Blocks.STONE);
        BlockPos first = new BlockPos(3, 2, 2);
        BlockPos second = new BlockPos(3, 2, 6);
        helper.setBlock(new BlockPos(2, 1, 2), Blocks.TORCH);
        helper.setBlock(new BlockPos(2, 1, 6), Blocks.TORCH);

        MineAtmosphere.Space space = MineAtmosphere.spaceAt(level, helper.absolutePos(first));
        helper.assertTrue(space != null && space.volume() == 6 && space.flames() == 1, "First heading with its torch");
        Atmosphere.release(level, helper.absolutePos(first), MineSubstances.METHANE, 0.02 * 240);
        helper.assertTrue(near(space.methaneFraction(), 0.02, 1e-6), "2% firedamp");
        for (int i = 0; i < 3; i++) space.step();
        helper.assertTrue(space.explosions() == 0, "Below 5% a flame does not fire it");
        Atmosphere.release(level, helper.absolutePos(first), MineSubstances.METHANE, 0.08 * 240);
        helper.assertTrue(MineAir.explosive(space.methaneFraction()), "10% is inside the limits");
        space.step();
        helper.assertTrue(space.explosions() == 1, "A naked flame fires it");
        helper.assertTrue(space.methaneFraction() < 0.001, "The gas is burnt: " + space.methaneFraction());
        helper.assertTrue(concentration(helper, first, TRTRSubstances.CARBON_MONOXIDE) >= GasRules.Hazard.CARBON_MONOXIDE.harm(),
                "Afterdamp: a deadly dose of CO is left behind");
        helper.assertTrue(space.oxygenFraction() < MineAir.OUT_OXYGEN, "And hardly any oxygen: " + space.oxygenFraction());
        helper.assertTrue(helper.getBlockState(new BlockPos(1, 1, 2)).is(Blocks.STONE), "The blast spares the rock");
        space.step();
        helper.assertTrue(space.explosions() == 1, "Nothing left to explode twice");

        MineAtmosphere.Space rich = MineAtmosphere.spaceAt(level, helper.absolutePos(second));
        Atmosphere.release(level, helper.absolutePos(second), MineSubstances.METHANE, 0.20 * 240);
        helper.assertTrue(rich != null && near(rich.methaneFraction(), 0.20, 1e-6), "20% firedamp");
        for (int i = 0; i < 3; i++) rich.step();
        helper.assertTrue(rich.explosions() == 0, "Above 15% it is too rich to explode");
        helper.assertTrue(MineAir.flameHeight(rich.methaneFraction()) == 3 && rich.oxygenFraction() < MineAir.DIM_OXYGEN,
                "It smothers instead: a long blue flame, " + rich.oxygenFraction());
        helper.succeed();
    }

    // ---- 风机

    private static List<BlockPos> wheel(GameTestHelper helper, BlockPos base, int head, int sources) {
        for (int i = 0; i < head; i++) {
            place(helper, base.above(i), PowerModule.OVERSHOT_WHEEL.get().defaultBlockState().setValue(WheelBlock.AXIS, Direction.Axis.Z));
        }
        List<BlockPos> water = new ArrayList<>();
        for (int i = 0; i < sources; i++) {
            BlockPos pos = base.above(head).east(i);
            helper.setBlock(pos, Blocks.WATER);
            water.add(pos);
        }
        com.trtr.water.Waters.openSpring(helper.getLevel(), helper.absolutePos(water.getFirst()), 400_000);
        return water;
    }

    @SuppressWarnings("unchecked")
    private static <T> T place(GameTestHelper helper, BlockPos pos, BlockState state) {
        helper.setBlock(pos, state);
        Object entity = helper.getBlockEntity(pos);
        if (entity instanceof MechanicalBlockEntity mechanical) {
            helper.assertTrue(mechanical.ensureJoined(), "Node joins its network at " + pos);
        }
        return (T) entity;
    }

    private static PowerSettlement.Result settle(GameTestHelper helper, BlockPos pos) {
        return MechanicalNetwork.settle(helper.getLevel(), helper.absolutePos(pos));
    }

    // ---- 排水

    @GameTest(template = "empty", skyAccess = true)
    public static void workingsBelowTheWaterTableFloodAndAnAditDrainsThem(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        // solid rock with a pocket of ground water in it and a level heading driven nearby
        solid(helper, new BlockPos(1, 0, 0), new BlockPos(7, 2, 8), Blocks.STONE);
        solid(helper, new BlockPos(4, 1, 5), new BlockPos(6, 1, 7), Blocks.WATER);
        List<BlockPos> heading = List.of(new BlockPos(2, 1, 2), new BlockPos(3, 1, 2), new BlockPos(4, 1, 2), new BlockPos(5, 1, 2));
        BlockPos center = helper.absolutePos(new BlockPos(3, 1, 2));
        for (BlockPos cell : heading) MineDrainage.forget(level, helper.absolutePos(cell));
        helper.assertTrue(MineDrainage.inflowPerMinute(level, center) == 0, "Solid rock makes no water");
        for (BlockPos cell : heading) {
            helper.setBlock(cell, Blocks.AIR);
            helper.assertTrue(MineDrainage.registerWorking(level, helper.absolutePos(cell)), "Below sea level or beside water: below the water table");
        }
        // two end cells with five rock faces, two middle ones with four: 18 faces at 10 mB a minute, more with depth
        int depth = Math.max(0, level.getSeaLevel() - center.getY());
        double expected = com.trtr.process.MineWater.limited(com.trtr.process.MineWater.seepPerMinute(18, depth));
        helper.assertTrue(near(MineDrainage.inflowPerMinute(level, center), expected, 1e-6),
                "Inflow: " + MineDrainage.inflowPerMinute(level, center) + ", expected " + expected);
        MineDrainage.Reading reading = MineDrainage.reading(level, center);
        helper.assertTrue(!reading.drained() && reading.head() == 2 && reading.pumpWatts() > 0,
                "The gauge reads the lift and the pumping power: " + reading);

        int placed = 0;
        for (int minute = 0; minute < 40 && placed < 4; minute++) {
            if (MineDrainage.seep(level, center, 60) != null) placed++;
        }
        helper.assertTrue(placed == 4 && heading.stream().allMatch(cell -> helper.getBlockState(cell).getFluidState().isSource()),
                "Unpumped, the heading floods to the roof: " + placed);
        for (int minute = 0; minute < 12; minute++) {
            helper.assertTrue(MineDrainage.seep(level, center, 60) == null, "A flooded heading takes no more");
        }
        // a chain pump over a shaft reaches the water
        helper.setBlock(new BlockPos(3, 2, 2), Blocks.AIR);
        ChainPumpBlockEntity pump = place(helper, new BlockPos(3, 3, 2),
                PowerModule.CHAIN_PUMP.get().defaultBlockState().setValue(MachineBlock.FACING, Direction.NORTH));
        helper.assertTrue(pump.head() == 2 && helper.absolutePos(new BlockPos(3, 1, 2)).equals(pump.intake()), "The chain pump lifts the seepage");
        helper.setBlock(new BlockPos(3, 3, 2), Blocks.AIR);
        helper.setBlock(new BlockPos(3, 2, 2), Blocks.STONE);

        // bail it out and drive an adit from the hillside at floor level: the water runs off by itself
        for (BlockPos cell : heading) helper.setBlock(cell, Blocks.AIR);
        helper.setBlock(new BlockPos(1, 1, 2), Blocks.AIR);
        MineDrainage.clearCache(level);
        for (int minute = 0; minute < 20; minute++) {
            helper.assertTrue(MineDrainage.seep(level, center, 60) == null, "With an adit nothing collects");
        }
        helper.assertTrue(heading.stream().allMatch(cell -> helper.getBlockState(cell).isAir()), "The heading stays dry");
        helper.assertTrue(MineDrainage.reading(level, center).drained(), "The gauge says so");

        // backfilled workings neither seep nor let the roof down
        helper.setBlock(new BlockPos(1, 1, 2), Blocks.STONE);
        for (BlockPos cell : heading) helper.setBlock(cell, MineWorksModule.WASTE_ROCK.get());
        helper.assertTrue(MineDrainage.inflowPerMinute(level, center) == 0
                && !MineDrainage.isWorking(level, helper.absolutePos(heading.get(0))), "Backfill stops the seepage");
        helper.assertTrue(RoofCollapse.supported(level, helper.absolutePos(new BlockPos(3, 2, 2))), "And carries the roof");
        solid(helper, new BlockPos(4, 1, 5), new BlockPos(6, 1, 7), Blocks.STONE);
        helper.succeed();
    }

    // ---- 提升与运输

    private static int count(MineBlockEntities.WheelbarrowBlockEntity barrow, Item item) {
        return barrow.container().countItem(item);
    }

    @GameTest(template = "empty")
    public static void poweredWinchHoistsFromAWheelbarrowIntoAChute(GameTestHelper helper) {
        List<BlockPos> water = wheel(helper, new BlockPos(1, 3, 1), 1, 8);
        BlockPos winchPos = new BlockPos(1, 3, 2);
        WinchBlockEntity winch = place(helper, winchPos, PowerModule.WINCH.get().defaultBlockState().setValue(MachineBlock.FACING, Direction.SOUTH));
        BlockPos barrowPos = new BlockPos(1, 0, 2);
        helper.setBlock(barrowPos, MineWorksModule.WHEELBARROW.get());
        MineBlockEntities.WheelbarrowBlockEntity barrow = (MineBlockEntities.WheelbarrowBlockEntity) helper.getBlockEntity(barrowPos);
        barrow.container().setItem(3, new ItemStack(TRTRItems.CRUSHED_ORE.get(), 3));
        // two lengths of chute step down from the winch to a chest
        BlockState chute = MineWorksModule.ORE_CHUTE.get().defaultBlockState().setValue(MineBlocks.ChuteBlock.FACING, Direction.SOUTH);
        helper.setBlock(new BlockPos(1, 3, 3), chute);
        helper.setBlock(new BlockPos(1, 2, 4), chute);
        helper.setBlock(new BlockPos(1, 1, 5), Blocks.CHEST);
        MineBlockEntities.ChuteBlockEntity upper = (MineBlockEntities.ChuteBlockEntity) helper.getBlockEntity(new BlockPos(1, 3, 3));
        MineBlockEntities.ChuteBlockEntity lower = (MineBlockEntities.ChuteBlockEntity) helper.getBlockEntity(new BlockPos(1, 2, 4));
        ChestBlockEntity chest = (ChestBlockEntity) helper.getBlockEntity(new BlockPos(1, 1, 5));

        helper.assertTrue(winch.height() == 3, "The winch finds the wheelbarrow at the shaft bottom");
        PowerSettlement.Result result = settle(helper, winchPos);
        helper.assertTrue(near(result.ratedDemand(), 300, 1e-6) && result.ratio() == 1.0, "A powered hoist: 300 W from the wheel");
        for (int i = 0; i < 12; i++) {
            settle(helper, winchPos);
            upper.serverStep();
            lower.serverStep();
        }
        for (BlockPos pos : water) helper.setBlock(pos, Blocks.AIR);
        helper.assertTrue(winch.lifted() == 3 && count(barrow, TRTRItems.CRUSHED_ORE.get()) == 0, "Everything is hoisted: " + winch.lifted());
        helper.assertTrue(chest.countItem(TRTRItems.CRUSHED_ORE.get()) == 3, "And slides down the chute into the chest: "
                + chest.countItem(TRTRItems.CRUSHED_ORE.get()));
        helper.assertTrue(upper.buffer().getStackInSlot(0).isEmpty() && lower.buffer().getStackInSlot(0).isEmpty(), "Nothing left on the way");
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void rubbleIsShovelledStraightIntoAWheelbarrowAndTheWindlassWindsItUp(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        FakePlayer player = player(helper);
        BlockPos rubblePos = new BlockPos(3, 1, 3);
        BlockPos barrowPos = new BlockPos(4, 1, 3);
        helper.setBlock(new BlockPos(3, 0, 3), Blocks.STONE);
        helper.setBlock(rubblePos, RockBreakModule.RUBBLE.get().withLayers(3));
        ItemStack shovel = new ItemStack(Items.IRON_SHOVEL);
        player.setItemInHand(InteractionHand.MAIN_HAND, shovel);
        BlockPos absolute = helper.absolutePos(rubblePos);
        BlockHitResult hit = new BlockHitResult(Vec3.atCenterOf(absolute), Direction.UP, absolute, false);
        var alone = new PlayerInteractEvent.RightClickBlock(player, InteractionHand.MAIN_HAND, absolute, hit);
        MineEvents.onRightClickBlock(alone);
        helper.assertTrue(!alone.isCanceled(), "Nothing beside the pile: the shovel works as before");

        helper.setBlock(barrowPos, MineWorksModule.WHEELBARROW.get());
        MineBlockEntities.WheelbarrowBlockEntity barrow = (MineBlockEntities.WheelbarrowBlockEntity) helper.getBlockEntity(barrowPos);
        var loading = new PlayerInteractEvent.RightClickBlock(player, InteractionHand.MAIN_HAND, absolute, hit);
        MineEvents.onRightClickBlock(loading);
        helper.assertTrue(loading.isCanceled(), "A wheelbarrow beside the pile takes the load");
        helper.assertTrue(helper.getBlockState(rubblePos).getValue(RubbleBlock.LAYERS) == 2 && count(barrow, TRTRItems.LOOSE_STONE.get()) == 1,
                "One layer off the pile, one stone in the barrow");
        helper.assertTrue(player.getInventory().countItem(TRTRItems.LOOSE_STONE.get()) == 0 && shovel.getDamageValue() == 1,
                "Not into the hand, and the shovel wears");
        MineEvents.onRightClickBlock(new PlayerInteractEvent.RightClickBlock(player, InteractionHand.MAIN_HAND, absolute, hit));
        MineEvents.onRightClickBlock(new PlayerInteractEvent.RightClickBlock(player, InteractionHand.MAIN_HAND, absolute, hit));
        helper.assertTrue(helper.getBlockState(rubblePos).isAir() && count(barrow, TRTRItems.LOOSE_STONE.get()) == 3, "The whole pile is loaded");

        // a wicker basket beside the pile does as well
        helper.setBlock(rubblePos, RockBreakModule.RUBBLE.get().withLayers(1));
        helper.setBlock(new BlockPos(3, 1, 4), LifeModule.WICKER_BASKET.get());
        var basket = (net.minecraft.world.Container) helper.getBlockEntity(new BlockPos(3, 1, 4));
        barrow.container().clearContent();
        for (int slot = 0; slot < barrow.container().getContainerSize(); slot++) {
            barrow.container().setItem(slot, new ItemStack(Items.DIRT, 64));
        }
        MineEvents.onRightClickBlock(new PlayerInteractEvent.RightClickBlock(player, InteractionHand.MAIN_HAND, absolute, hit));
        helper.assertTrue(helper.getBlockState(rubblePos).isAir() && basket.countItem(TRTRItems.LOOSE_STONE.get()) == 1,
                "A full barrow is passed over; the basket takes the stone");
        barrow.container().clearContent();
        barrow.container().setItem(0, new ItemStack(TRTRItems.LOOSE_STONE.get(), 3));

        // a loaded wheelbarrow is carried off with its load
        ItemStack carried = new ItemStack(MineWorksModule.WHEELBARROW_ITEM.get());
        barrow.saveToItem(carried, level.registryAccess());
        helper.setBlock(barrowPos, Blocks.AIR);
        BlockPos shaftBottom = new BlockPos(6, 0, 6);
        helper.setBlock(shaftBottom, MineWorksModule.WHEELBARROW.get());
        MineBlockEntities.WheelbarrowBlockEntity moved = (MineBlockEntities.WheelbarrowBlockEntity) helper.getBlockEntity(shaftBottom);
        moved.applyComponentsFromItemStack(carried);
        helper.assertTrue(count(moved, TRTRItems.LOOSE_STONE.get()) == 3, "Set down again with the three stones still in it");

        // a windlass over the shaft winds the load up by hand, four at a time
        moved.container().setItem(5, new ItemStack(TRTRItems.CRUSHED_ORE.get(), 3));
        BlockPos windlassPos = new BlockPos(6, 4, 6);
        helper.setBlock(windlassPos, MineWorksModule.WINDLASS.get());
        helper.assertTrue(helper.absolutePos(shaftBottom).equals(MineBlocks.WindlassBlock.containerBelow(level, helper.absolutePos(windlassPos))),
                "The windlass finds the wheelbarrow four blocks down");
        use(helper, player, windlassPos, ItemStack.EMPTY);
        int first = player.getInventory().countItem(TRTRItems.LOOSE_STONE.get()) + player.getInventory().countItem(TRTRItems.CRUSHED_ORE.get());
        helper.assertTrue(first == 4, "Four pieces a turn: " + first);
        player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
        use(helper, player, windlassPos, ItemStack.EMPTY);
        int total = player.getInventory().countItem(TRTRItems.LOOSE_STONE.get()) + player.getInventory().countItem(TRTRItems.CRUSHED_ORE.get());
        helper.assertTrue(total == 6 && moved.container().isEmpty(), "Everything comes up, nothing is doubled: " + total);

        // and bails water with a bucket
        helper.setBlock(shaftBottom, Blocks.AIR);
        for (Direction side : Direction.Plane.HORIZONTAL) helper.setBlock(shaftBottom.relative(side), Blocks.STONE);
        helper.setBlock(shaftBottom, Blocks.WATER);
        use(helper, player, windlassPos, new ItemStack(Items.BUCKET));
        helper.assertTrue(player.getMainHandItem().is(Items.WATER_BUCKET) && helper.getBlockState(shaftBottom).isAir(),
                "A bucketful is wound up and the sump is a block drier");
        helper.succeed();
    }
}
