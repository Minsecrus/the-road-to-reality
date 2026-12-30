package com.trtr;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import com.mojang.authlib.GameProfile;
import com.trtr.chem.MineSubstances;
import com.trtr.chem.TRTRSubstances;
import com.trtr.fluid.Atmosphere;
import com.trtr.geology.GeologyModule;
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
import net.minecraft.tags.BlockTags;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LightBlock;
import net.minecraft.world.level.block.WallTorchBlock;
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

    @GameTest(template = "empty")
    public static void torchesBurnASealedHeadingOutOfAir(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        List<BlockPos> torches = torchLitHeading(helper);
        BlockPos inside = new BlockPos(4, 2, 3);
        MineAtmosphere.Space space = MineAtmosphere.spaceAt(level, helper.absolutePos(inside));
        helper.assertTrue(space != null, "A heading in solid rock is a mine space");
        helper.assertTrue(space.volume() == 30 && space.openings() == 0 && space.flames() == 4,
                "30 blocks, sealed, four torches: " + space.volume() + "/" + space.openings() + "/" + space.flames());
        helper.assertTrue(near(space.oxygenFraction(), MineAir.FRESH_OXYGEN, 0.002), "Fresh air to begin with");
        helper.assertTrue(space.exchangePerMinute() == 0, "A sealed heading changes no air");

        for (int i = 0; i < 180; i++) space.step();
        helper.assertTrue(space.oxygenFraction() < 0.185 && space.oxygenFraction() > MineAir.DIM_OXYGEN,
                "Three minutes of four torches: down to about 18%, got " + space.oxygenFraction());
        helper.assertTrue(torches.stream().allMatch(torch -> helper.getBlockState(torch).is(Blocks.TORCH)), "Still burning above 17%");
        helper.assertTrue(concentration(helper, inside, TRTRSubstances.CARBON_DIOXIDE) > 0, "The oxygen has gone into CO2");
        helper.assertTrue(Atmosphere.inSealedPocket(level, helper.absolutePos(inside)), "A sealed heading's gas sits in Atmosphere's pocket");

        int seconds = burnOutTheAir(helper, space, torches);
        helper.assertTrue(seconds > 0, "The torches go out in the end");
        helper.assertTrue(space.oxygenFraction() < MineAir.DIM_OXYGEN, "They went out for want of air: " + space.oxygenFraction());
        helper.assertTrue(torches.stream().allMatch(torch -> helper.getBlockState(torch).is(MineWorksModule.SPENT_TORCH.get())),
                "A torch that goes out leaves a spent torch");
        double deficit = space.oxygenDeficit();
        for (int i = 0; i < 30; i++) space.step();
        helper.assertTrue(space.flames() == 0 && near(space.oxygenDeficit(), deficit, 1e-9), "No flame left: the air stops getting worse");
        helper.assertTrue(!MineLighting.relight(level, helper.absolutePos(torches.get(0))), "Nothing will light in this air");
        helper.assertTrue(MineAtmosphere.oxygenAt(level, helper.absolutePos(new BlockPos(8, 4, 8))) == MineAir.FRESH_OXYGEN,
                "Outside any mine space the air is fresh");
        helper.succeed();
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

    @GameTest(template = "empty")
    public static void safetyLampAndCagedBirdWarnWithoutFiringTheGas(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        // a heading driven in coal: every exposed face gives off firedamp
        Block coal = GeologyModule.BITUMINOUS_COAL_SEAM.get();
        box(helper, new BlockPos(1, 0, 1), new BlockPos(5, 3, 3), coal);
        BlockPos lampPos = new BlockPos(2, 1, 2);
        BlockPos birdPos = new BlockPos(4, 1, 2);
        helper.setBlock(lampPos, MineWorksModule.SAFETY_LAMP.get());
        FakePlayer player = player(helper);
        ItemStack tallow = new ItemStack(LifeModule.TALLOW.get(), 2);
        use(helper, player, lampPos, tallow);
        helper.assertTrue(helper.getBlockState(lampPos).getValue(BlockStateProperties.LIT) && tallow.getCount() == 1
                && helper.getBlockState(lampPos).getLightEmission(level, helper.absolutePos(lampPos)) == 8, "Tallow lights the lamp: light 8");
        helper.setBlock(birdPos, MineWorksModule.CAGED_BIRD.get());
        BlockPos inside = new BlockPos(3, 2, 2);
        MineAtmosphere.Space space = MineAtmosphere.spaceAt(level, helper.absolutePos(inside));
        helper.assertTrue(space != null && space.volume() == 6 && space.flames() == 0, "A safety lamp is not a naked flame");
        helper.assertTrue(space.firedampFaces() == 22, "Every coal face counts: " + space.firedampFaces());
        for (int i = 0; i < 60; i++) space.step();
        double seeped = space.methaneFraction();
        helper.assertTrue(near(seeped, 22 * MineAir.FIREDAMP_PER_FACE_MINUTE / 240, 0.0005), "A minute of 22 faces: " + seeped);
        helper.assertTrue(helper.getBlockState(lampPos).getValue(MineBlocks.SafetyLampBlock.FLAME) == 0, "Under 1%: a normal flame");
        helper.assertTrue(helper.getBlockState(birdPos).getValue(MineBlocks.CagedBirdBlock.ALIVE), "The bird is fine");

        Atmosphere.release(level, helper.absolutePos(inside), MineSubstances.METHANE, 0.08 * 240);
        for (int i = 0; i < 5; i++) space.step();
        helper.assertTrue(space.explosions() == 0, "The gauze keeps the flame from the gas");
        helper.assertTrue(helper.getBlockState(lampPos).getValue(MineBlocks.SafetyLampBlock.FLAME) == 2, "The flame shows the gas is explosive");
        helper.assertTrue(helper.getBlockState(birdPos).getValue(MineBlocks.CagedBirdBlock.ALIVE), "Firedamp alone does not hurt the bird yet");

        // shot-firing fumes: carbon monoxide, which the bird feels before a miner would
        Atmosphere.take(level, helper.absolutePos(inside), MineSubstances.METHANE, Double.MAX_VALUE);
        helper.assertTrue(space.methaneFraction() < 1e-9, "Gas cleared for the next step");
        Atmosphere.release(level, helper.absolutePos(inside), TRTRSubstances.CARBON_MONOXIDE,
                GasRules.Hazard.CARBON_MONOXIDE.notice() * 0.6 * 6);
        space.step();
        helper.assertTrue(!helper.getBlockState(birdPos).getValue(MineBlocks.CagedBirdBlock.ALIVE),
                "The bird drops at a dose a miner would not notice");
        double before = concentration(helper, inside, TRTRSubstances.CARBON_MONOXIDE);
        MineAtmosphere.onExplosion(level, helper.absolutePos(inside), 2.0F);
        helper.assertTrue(concentration(helper, inside, TRTRSubstances.CARBON_MONOXIDE) > before + 0.5, "A shot fills the heading with fumes");
        helper.succeed();
    }

    @GameTest(template = "empty", skyAccess = true)
    public static void throughDraughtCarriesFiredampAway(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        Block coal = GeologyModule.BITUMINOUS_COAL_SEAM.get();
        box(helper, new BlockPos(1, 0, 1), new BlockPos(5, 3, 3), coal);
        BlockPos inside = new BlockPos(3, 2, 2);
        MineAtmosphere.Space space = MineAtmosphere.spaceAt(level, helper.absolutePos(inside));
        helper.assertTrue(space != null && space.openings() == 0, "Sealed coal heading");
        for (int i = 0; i < 600; i++) space.step();
        double sealed = space.methaneFraction();
        helper.assertTrue(near(sealed, 10 * 22 * MineAir.FIREDAMP_PER_FACE_MINUTE / 240, 0.003), "Ten minutes sealed: about 4.6%, got " + sealed);
        helper.setBlock(new BlockPos(1, 1, 2), Blocks.AIR);
        helper.setBlock(new BlockPos(5, 2, 2), Blocks.AIR);
        helper.assertTrue(space.rescan() && space.openings() == 2 && space.heightDifference() == 1, "Opened at both ends");
        // the two holes through the walls are part of the space now: the same gas in 8 blocks instead of 6
        helper.assertTrue(space.volume() == 8 && near(space.methaneFraction(), sealed * 6 / 8, 0.001),
                "The gas stays with the space when it is opened: " + sealed + " -> " + space.methaneFraction());
        for (int i = 0; i < 600; i++) space.step();
        helper.assertTrue(space.methaneFraction() < sealed * 0.5, "The draught keeps it down: " + sealed + " -> " + space.methaneFraction());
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

    @GameTest(template = "empty", skyAccess = true)
    public static void poweredFanChangesTheAirThroughOneOpening(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        box(helper, new BlockPos(0, 0, 3), new BlockPos(4, 3, 7), Blocks.STONE);
        helper.setBlock(new BlockPos(4, 2, 5), Blocks.AIR);
        List<BlockPos> water = wheel(helper, new BlockPos(1, 1, 1), 2, 8);
        BlockPos fanPos = new BlockPos(1, 1, 2);
        place(helper, fanPos, PowerModule.WOODEN_SHAFT.get().defaultBlockState().setValue(com.trtr.power.ShaftBlock.AXIS, Direction.Axis.Z));
        BlockPos inWall = new BlockPos(1, 1, 3);
        MineBlockEntities.FanBlockEntity fan = place(helper, inWall,
                MineWorksModule.MINE_FAN.get().defaultBlockState().setValue(MachineBlock.FACING, Direction.SOUTH));
        MineAtmosphere.Space space = MineAtmosphere.spaceAt(level, helper.absolutePos(new BlockPos(2, 1, 5)));
        helper.assertTrue(space != null && space.openings() == 1, "A chamber with one opening and a fan in its wall");
        PowerSettlement.Result result = settle(helper, inWall);
        helper.assertTrue(near(result.ratedDemand(), MineAir.FAN_WATTS, 1e-6) && result.ratio() == 1.0, "The fan takes 500 W: " + result.ratedDemand());
        helper.assertTrue(fan.blowing() == 1.0, "And blows at full speed");
        helper.assertTrue(near(space.exchangePerMinute(), 1 - 0.95 * 0.1, 1e-9), "90% a minute on top of the opening: " + space.exchangePerMinute());
        helper.setBlock(fanPos, Blocks.AIR);
        settle(helper, inWall);
        for (BlockPos pos : water) helper.setBlock(pos, Blocks.AIR);
        helper.assertTrue(fan.blowing() == 0 && near(space.exchangePerMinute(), MineAir.OPENING_EXCHANGE, 1e-9), "No power, no wind");
        helper.succeed();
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
    public static void chuteCarriesOreDownhillAndLosesNothing(GameTestHelper helper) {
        FakePlayer player = player(helper);
        BlockState chute = MineWorksModule.ORE_CHUTE.get().defaultBlockState().setValue(MineBlocks.ChuteBlock.FACING, Direction.EAST);
        List<BlockPos> run = List.of(new BlockPos(1, 4, 4), new BlockPos(2, 3, 4), new BlockPos(3, 2, 4), new BlockPos(4, 1, 4));
        for (BlockPos pos : run) helper.setBlock(pos, chute);
        helper.setBlock(new BlockPos(5, 1, 4), Blocks.CHEST);
        ChestBlockEntity chest = (ChestBlockEntity) helper.getBlockEntity(new BlockPos(5, 1, 4));
        ItemStack ore = new ItemStack(TRTRItems.CRUSHED_ORE.get(), 20);
        use(helper, player, run.get(0), ore);
        helper.assertTrue(ore.isEmpty(), "Ore goes into the head of the chute");
        helper.spawnItem(TRTRItems.LOOSE_STONE.get(), new Vec3(2.5, 3.6, 4.5));
        for (int i = 0; i < 16; i++) {
            for (BlockPos pos : run) ((MineBlockEntities.ChuteBlockEntity) helper.getBlockEntity(pos)).serverStep();
        }
        helper.assertTrue(chest.countItem(TRTRItems.CRUSHED_ORE.get()) == 20, "All twenty reach the chest at the foot: "
                + chest.countItem(TRTRItems.CRUSHED_ORE.get()));
        helper.assertTrue(chest.countItem(TRTRItems.LOOSE_STONE.get()) == 1, "A stone dropped onto the chute goes along");
        for (BlockPos pos : run) {
            helper.assertTrue(((MineBlockEntities.ChuteBlockEntity) helper.getBlockEntity(pos)).buffer().getStackInSlot(0).isEmpty(), "Chute empty");
        }
        // with nothing at the foot the ore is tipped out
        chest.clearContent();
        helper.setBlock(new BlockPos(5, 1, 4), Blocks.AIR);
        helper.setBlock(new BlockPos(5, 0, 4), Blocks.STONE);
        MineBlockEntities.ChuteBlockEntity foot = (MineBlockEntities.ChuteBlockEntity) helper.getBlockEntity(run.get(3));
        foot.buffer().insertItem(0, new ItemStack(TRTRItems.CRUSHED_ORE.get(), 2), false);
        foot.serverStep();
        helper.assertItemEntityCountIs(TRTRItems.CRUSHED_ORE.get(), new BlockPos(5, 1, 4), 1.0, 2);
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

    // ---- 照明

    @GameTest(template = "empty")
    public static void trackedTorchesBurnOutAndCanBeRelit(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        FakePlayer player = player(helper);
        helper.setBlock(new BlockPos(2, 0, 2), Blocks.STONE);
        helper.setBlock(new BlockPos(4, 0, 2), Blocks.STONE);
        helper.setBlock(new BlockPos(6, 1, 2), Blocks.STONE);
        BlockPos old = new BlockPos(2, 1, 2);
        BlockPos fresh = new BlockPos(4, 1, 2);
        BlockPos onWall = new BlockPos(6, 1, 3);
        helper.setBlock(old, Blocks.TORCH);
        helper.setBlock(fresh, Blocks.TORCH);
        helper.setBlock(onWall, Blocks.WALL_TORCH.defaultBlockState().setValue(WallTorchBlock.FACING, Direction.SOUTH));
        long now = level.getGameTime();
        MineLighting.track(level, helper.absolutePos(old), now - MineLighting.TORCH_TICKS);
        MineLighting.track(level, helper.absolutePos(onWall), now - MineLighting.TORCH_TICKS - 5);
        MineLighting.track(level, helper.absolutePos(fresh), now - 100);
        helper.assertTrue(MineLighting.burnOut(level, now) >= 2, "Two torches are past their twenty minutes");
        helper.assertTrue(helper.getBlockState(old).is(MineWorksModule.SPENT_TORCH.get()), "The old torch is spent");
        BlockState wall = helper.getBlockState(onWall);
        helper.assertTrue(wall.is(MineWorksModule.SPENT_WALL_TORCH.get()) && wall.getValue(WallTorchBlock.FACING) == Direction.SOUTH,
                "So is the one on the wall, still on its wall");
        helper.assertTrue(helper.getBlockState(fresh).is(Blocks.TORCH) && MineLighting.isTracked(level, helper.absolutePos(fresh)),
                "The new one burns on");
        helper.assertTrue(!MineLighting.isTracked(level, helper.absolutePos(old)), "Spent torches are forgotten");
        helper.assertTrue(wall.getLightEmission(level, helper.absolutePos(onWall)) == 0, "A spent torch gives no light");

        use(helper, player, old, new ItemStack(Items.STICK));
        helper.assertTrue(helper.getBlockState(old).is(MineWorksModule.SPENT_TORCH.get()), "A stick does not light it");
        ItemStack flint = new ItemStack(Items.FLINT_AND_STEEL);
        use(helper, player, old, flint);
        helper.assertTrue(helper.getBlockState(old).is(Blocks.TORCH), "Flint and steel does");
        use(helper, player, onWall, new ItemStack(Items.TORCH));
        BlockState relit = helper.getBlockState(onWall);
        helper.assertTrue(relit.is(Blocks.WALL_TORCH) && relit.getValue(WallTorchBlock.FACING) == Direction.SOUTH, "Or another torch");
        helper.setBlock(fresh, Blocks.AIR);
        MineLighting.burnOut(level, now);
        helper.assertTrue(!MineLighting.isTracked(level, helper.absolutePos(fresh)), "A torch that was taken down is forgotten too");
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void candleCapLightsTheWayAndBurnsDown(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        FakePlayer player = player(helper);
        ItemStack cap = new ItemStack(MineWorksModule.CANDLE_CAP.get());
        player.setItemSlot(EquipmentSlot.HEAD, cap);
        helper.assertTrue(MineLighting.candleLit(player), "Worn in good air the candle burns");
        MineLighting.carryLight(player);
        BlockPos head = BlockPos.containing(player.getEyePosition());
        BlockState light = level.getBlockState(head);
        helper.assertTrue(light.is(Blocks.LIGHT) && light.getValue(LightBlock.LEVEL) == MineLighting.CANDLE_LIGHT, "Light 8 at the miner's head");
        player.setPos(player.getX() - 2, player.getY(), player.getZ());
        MineLighting.carryLight(player);
        BlockPos moved = BlockPos.containing(player.getEyePosition());
        helper.assertTrue(level.getBlockState(head).isAir() && level.getBlockState(moved).is(Blocks.LIGHT), "The light follows and leaves nothing behind");

        MineLighting.burnCandle(player);
        helper.assertTrue(cap.getDamageValue() == 1, "A second of candle");
        cap.setDamageValue(cap.getMaxDamage() - 1);
        MineLighting.burnCandle(player);
        helper.assertTrue(player.getItemBySlot(EquipmentSlot.HEAD).is(LifeModule.STRAW_HAT.get()), "Burnt down: the hat is left");
        MineLighting.carryLight(player);
        helper.assertTrue(level.getBlockState(moved).isAir() && MineLighting.lightOf(player) == null, "And the light goes with the candle");
        helper.assertTrue(cap.getMaxDamage() == MineLighting.CANDLE_SECONDS, "Twenty minutes to a candle");
        helper.succeed();
    }

    // ---- 配方与登记

    private static ItemStack crafted(GameTestHelper helper, Item... items) {
        List<ItemStack> slots = new ArrayList<>();
        for (Item item : items) slots.add(item == null ? ItemStack.EMPTY : new ItemStack(item));
        while (slots.size() < 4) slots.add(ItemStack.EMPTY);
        CraftingInput input = CraftingInput.of(2, 2, slots);
        var matches = helper.getLevel().getRecipeManager().getAllRecipesFor(RecipeType.CRAFTING).stream()
                .filter(recipe -> recipe.value().matches(input, helper.getLevel())).toList();
        helper.assertTrue(matches.size() == 1, "Recipe must have exactly one match, got " + matches.stream().map(r -> r.id().toString()).toList());
        return matches.getFirst().value().assemble(input, helper.getLevel().registryAccess());
    }

    @GameTest(template = "empty")
    public static void mineWorksRecipesAreUniqueAndHandCraftable(GameTestHelper helper) {
        Item plank = Items.OAK_PLANKS, stick = Items.STICK, brick = Items.BRICK, stone = TRTRItems.LOOSE_STONE.get();
        helper.assertTrue(crafted(helper, brick, brick, brick, Items.CHARCOAL).is(MineWorksModule.VENTILATION_FURNACE.get().asItem()), "Ventilation furnace");
        helper.assertTrue(crafted(helper, PowerModule.WOODEN_GEAR.get(), plank, plank, plank).is(MineWorksModule.MINE_FAN.get().asItem()), "Mine fan");
        ItemStack brattice = crafted(helper, plank, stick, stick, plank);
        helper.assertTrue(brattice.is(MineWorksModule.BRATTICE.get().asItem()) && brattice.getCount() == 4, "Brattice");
        helper.assertTrue(crafted(helper, LifeModule.WICKER_BASKET_ITEM.get(), Items.EGG).is(MineWorksModule.CAGED_BIRD.get().asItem()), "Caged bird");
        helper.assertTrue(crafted(helper, Items.COPPER_INGOT, null, null, Items.COPPER_INGOT).is(MineWorksModule.COPPER_GAUZE.get()), "Copper gauze");
        helper.assertTrue(crafted(helper, LifeModule.OIL_LAMP_ITEM.get(), MineWorksModule.COPPER_GAUZE.get())
                .is(MineWorksModule.SAFETY_LAMP.get().asItem()), "Safety lamp");
        helper.assertTrue(crafted(helper, LifeModule.STRAW_HAT.get(), LifeModule.TALLOW_CANDLE_ITEM.get()).is(MineWorksModule.CANDLE_CAP.get()), "Candle cap");
        helper.assertTrue(crafted(helper, stick, null, plank, null).is(MineWorksModule.SUMP_GAUGE.get().asItem()), "Sump gauge");
        ItemStack rail = crafted(helper, stick, plank, stick, plank);
        helper.assertTrue(rail.is(MineWorksModule.WOODEN_RAIL.get().asItem()) && rail.getCount() == 8, "Wooden rail");
        helper.assertTrue(crafted(helper, Items.OAK_LOG, Items.OAK_LOG, stick, TRTRItems.ROPE.get()).is(MineWorksModule.WINDLASS.get().asItem()), "Windlass");
        ItemStack chute = crafted(helper, plank, plank, stick, null);
        helper.assertTrue(chute.is(MineWorksModule.ORE_CHUTE.get().asItem()) && chute.getCount() == 4, "Ore chute");
        helper.assertTrue(crafted(helper, plank, plank, PowerModule.WHEEL_SPOKE.get(), stick).is(MineWorksModule.WHEELBARROW_ITEM.get()), "Wheelbarrow");
        helper.assertTrue(crafted(helper, stone, stone, stone, Items.DIRT).is(MineWorksModule.WASTE_ROCK.get().asItem()), "Waste rock");

        BlockState rails = MineWorksModule.WOODEN_RAIL.get().defaultBlockState();
        helper.assertTrue(rails.is(BlockTags.RAILS), "Minecarts run on wooden rails");
        helper.setBlock(new BlockPos(4, 0, 4), Blocks.STONE);
        helper.setBlock(new BlockPos(4, 1, 4), rails);
        var cart = helper.spawn(net.minecraft.world.entity.EntityType.MINECART, new BlockPos(4, 1, 4));
        helper.assertTrue(MineWorksModule.WOODEN_RAIL.get().getRailMaxSpeed(rails, helper.getLevel(), helper.absolutePos(new BlockPos(4, 1, 4)), cart) == 0.2F,
                "At half the speed of iron rails");
        cart.discard();
        helper.succeed();
    }
}
