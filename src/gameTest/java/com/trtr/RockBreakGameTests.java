package com.trtr;

import java.util.UUID;

import com.mojang.authlib.GameProfile;
import com.trtr.block.FirewoodStackBlock;
import com.trtr.process.Blasting;
import com.trtr.process.FireSetting;
import com.trtr.process.RockDamage;
import com.trtr.rockbreak.ChiselRecipe;
import com.trtr.rockbreak.DrillHoleBlock;
import com.trtr.rockbreak.DrillHoleBlockEntity;
import com.trtr.rockbreak.RockBreak;
import com.trtr.rockbreak.RockBreakModule;
import com.trtr.rockbreak.RockData;
import com.trtr.rockbreak.RoofCollapse;
import com.trtr.rockbreak.RubbleBlock;
import com.trtr.rockbreak.TimberSetBlock;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.item.FallingBlockEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** 破岩模块的接线测试（docs/019 一、二顶板）。数值规则由 RockBreakRulesTest 覆盖。 */
@GameTestHolder(TRTR.MODID)
@PrefixGameTestTemplate(false)
public class RockBreakGameTests {
    private static final BlockPos POS = new BlockPos(4, 2, 4);

    private static FakePlayer player(GameTestHelper helper) {
        FakePlayer player = new FakePlayer(helper.getLevel(), new GameProfile(UUID.randomUUID(), "rockbreak-test"));
        player.setGameMode(GameType.SURVIVAL);
        player.getInventory().selected = 8; // keep the hand apart from where picked-up items land
        Vec3 origin = Vec3.atCenterOf(helper.absolutePos(POS.offset(0, 0, -3)));
        player.setPos(origin.x, origin.y, origin.z);
        return player;
    }

    /** Right-click a block the way a real player does: through the game mode, so the interaction events fire. */
    private static void use(GameTestHelper helper, FakePlayer player, ItemStack held, BlockPos pos, Direction face) {
        player.setItemInHand(InteractionHand.MAIN_HAND, held);
        player.getCooldowns().removeCooldown(held.getItem()); // a fake player never ticks its cooldowns down
        BlockPos target = helper.absolutePos(pos);
        player.gameMode.useItemOn(player, helper.getLevel(), held, InteractionHand.MAIN_HAND,
                new BlockHitResult(Vec3.atCenterOf(target), face, target, false));
    }

    private static void use(GameTestHelper helper, FakePlayer player, ItemStack held, BlockPos pos) {
        use(helper, player, held, pos, Direction.NORTH);
    }

    private static void floor(GameTestHelper helper, int y) {
        for (int x = 1; x <= 7; x++) {
            for (int z = 1; z <= 7; z++) helper.setBlock(new BlockPos(x, y, z), Blocks.COBBLESTONE);
        }
    }

    private static float damage(GameTestHelper helper, BlockPos pos) {
        return RockBreak.damageAt(helper.getLevel(), helper.absolutePos(pos));
    }

    private static boolean near(double value, double expected) {
        return Math.abs(value - expected) < 0.01;
    }

    private static void assertRubble(GameTestHelper helper, BlockPos pos, int layers, String message) {
        BlockState state = helper.getBlockState(pos);
        helper.assertTrue(state.is(RockBreakModule.RUBBLE.get()) && state.getValue(RubbleBlock.LAYERS) == layers,
                message + ", got " + state);
    }

    private static int count(FakePlayer player, Item item) {
        return player.getInventory().countItem(item);
    }

    @GameTest(template = "empty")
    public static void fireSettingAndQuenchBreakStoneInTwoCyclesAndDeepslateInThree(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        floor(helper, 1);
        BlockPos fire = POS, stone = POS.west(), deepslate = POS.east(), granite = POS.north();
        helper.setBlock(granite, Blocks.GRANITE);
        helper.setBlock(stone, Blocks.STONE);
        helper.setBlock(deepslate, Blocks.DEEPSLATE);
        helper.setBlock(fire, TRTRBlocks.FIREWOOD_STACK.get());
        FirewoodStackBlock.ignite(level, helper.absolutePos(fire), helper.getBlockState(fire));
        helper.assertTrue(near(RockBreak.temperatureAt(level, helper.absolutePos(stone)), FireSetting.AMBIENT_K), "Cold to begin with");

        for (int second = 0; second < 60; second++) RockBreak.stepSecond(level);
        double hot = RockBreak.temperatureAt(level, helper.absolutePos(stone));
        helper.assertTrue(hot > 700 && hot <= FireSetting.FIRE_K, "A minute of fire takes the face past 700 K, got " + hot);
        helper.assertTrue(damage(helper, stone) == 0, "Heat alone does nothing yet");

        // First quench, through the public entry point the water jar will use.
        helper.assertTrue(RockBreak.quench(level, helper.absolutePos(stone)), "Quench acts on hot rock");
        helper.assertTrue(RockBreak.quench(level, helper.absolutePos(deepslate)), "Quench acts on hot deepslate");
        helper.assertTrue(RockBreak.quench(level, helper.absolutePos(granite)), "Quench acts on hot granite");
        helper.assertFalse(RockBreak.quench(level, helper.absolutePos(stone)), "A cold rock has nothing to give");
        helper.assertTrue(near(damage(helper, stone), FireSetting.MAX_PULSE_DAMAGE), "Stone is half broken, got " + damage(helper, stone));
        helper.assertTrue(RockDamage.stage(damage(helper, stone)) == 2, "Visible cracks");
        helper.assertTrue(near(RockBreak.temperatureAt(level, helper.absolutePos(stone)), FireSetting.AMBIENT_K), "Back to ambient");
        float deepslateOnce = damage(helper, deepslate);
        helper.assertTrue(deepslateOnce > 40 && deepslateOnce < 50, "Deepslate takes under half, got " + deepslateOnce);
        helper.assertBlockPresent(Blocks.STONE, stone);

        // Second cycle: this time let real water reach the rock.
        for (int second = 0; second < 60; second++) RockBreak.stepSecond(level);
        helper.setBlock(stone.above(), Blocks.WATER);
        helper.setBlock(stone.above(), Blocks.AIR);
        helper.assertTrue(RockBreak.quench(level, helper.absolutePos(granite)), "Second granite quench");
        assertRubble(helper, granite, 8, "Granite is as hard as deepslate, but its quartz spalls: two");
        assertRubble(helper, stone, 8, "Stone breaks into rubble on the second quench");
        helper.assertTrue(damage(helper, stone) == 0, "Record is gone with the rock");

        helper.assertTrue(RockBreak.quench(level, helper.absolutePos(deepslate)), "Second deepslate quench");
        helper.assertBlockPresent(Blocks.DEEPSLATE, deepslate);
        helper.assertTrue(RockDamage.stage(damage(helper, deepslate)) == 3, "Deepslate is badly cracked after two");
        for (int second = 0; second < 60; second++) RockBreak.stepSecond(level);
        helper.assertTrue(RockBreak.quench(level, helper.absolutePos(deepslate)), "Third deepslate quench");
        assertRubble(helper, deepslate, 8, "Deepslate breaks on the third quench");
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void rockKeptWetNextToFireNeverCracksAndAirCoolingGivesAThird(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        floor(helper, 1);
        BlockPos fire = POS, dry = POS.west(), wet = POS.east();
        helper.setBlock(dry, Blocks.DEEPSLATE);
        helper.setBlock(wet, Blocks.STONE);
        // A pocket of water on top of the wet rock, walled in so nothing flows during the test.
        for (BlockPos wall : new BlockPos[] {wet.above().north(), wet.above().south(), wet.above().east(), wet.above().west(),
                wet.above(2)}) {
            helper.setBlock(wall, Blocks.COBBLESTONE);
        }
        helper.setBlock(wet.above(), Blocks.WATER);
        helper.setBlock(fire, Blocks.CAMPFIRE);   // a lit campfire heats just like a firewood stack
        for (int second = 0; second < 60; second++) RockBreak.stepSecond(level);
        helper.assertTrue(RockBreak.temperatureAt(level, helper.absolutePos(dry)) > 700, "Campfire heats the rock");
        helper.assertTrue(damage(helper, wet) == 0, "Constant wetting keeps the rock too cool to shock, got " + damage(helper, wet));
        helper.assertTrue(RockBreak.temperatureAt(level, helper.absolutePos(wet)) < FireSetting.MIN_SHOCK_K, "Wet rock stays cool");
        helper.assertBlockPresent(Blocks.STONE, wet);
        helper.setBlock(fire, Blocks.AIR);
        // 600 s of cooling at 1% a second brings it home; only a third of the strength is credited.
        for (int second = 0; second < 600; second++) RockBreak.stepSecond(level);
        float cooled = damage(helper, dry);
        helper.assertTrue(cooled > 13 && cooled < 17, "Air cooling credits a third of a quench, got " + cooled);
        helper.assertTrue(near(RockBreak.temperatureAt(level, helper.absolutePos(dry)), FireSetting.AMBIENT_K), "Cooled off");
        helper.setBlock(wet.above(), Blocks.AIR);
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void hammerDamageAccumulatesShowsCracksAndSpeedsMining(GameTestHelper helper) {
        floor(helper, 1);
        helper.setBlock(POS, Blocks.STONE);
        FakePlayer player = player(helper);
        ItemStack hammer = new ItemStack(TRTRItems.STONE_HAMMER.get());
        player.setItemInHand(InteractionHand.MAIN_HAND, hammer);
        BlockPos target = helper.absolutePos(POS);
        float intact = player.getDigSpeed(Blocks.STONE.defaultBlockState(), target);

        use(helper, player, hammer, POS);
        helper.assertTrue(near(damage(helper, POS), 3.125), "One strike on stone is 0.5 / 16 x 100, got " + damage(helper, POS));
        for (int strike = 1; strike < 8; strike++) use(helper, player, hammer, POS);
        helper.assertTrue(near(damage(helper, POS), 25), "Eight strikes reach the first stage, got " + damage(helper, POS));
        helper.assertTrue(RockDamage.stage(damage(helper, POS)) == 1, "Fine cracks");
        helper.assertTrue(hammer.getDamageValue() == 8, "Each strike wears the hammer");
        float cracked = player.getDigSpeed(Blocks.STONE.defaultBlockState(), target);
        helper.assertTrue(Math.abs(cracked / intact - 1.5F) < 1e-3, "D = 25 mines 1.5 times as fast, got " + cracked / intact);

        // Stored in the chunk attachment, and it survives a save and load.
        RockData data = helper.getLevel().getChunkAt(target).getExistingDataOrNull(RockBreakModule.ROCK_DATA.get());
        helper.assertTrue(data != null && data.get(target.asLong()) != null, "Damage lives in the chunk attachment");
        CompoundTag saved = RockData.SERIALIZER.write(data, helper.getLevel().registryAccess());
        RockData loaded = RockData.SERIALIZER.read(null, saved, helper.getLevel().registryAccess());
        helper.assertTrue(loaded.size() == data.size() && near(loaded.get(target.asLong()).damage, 25), "Round trip");

        // A struck hammer does not also crush the ore in the other hand, and the other way round.
        player.setItemInHand(InteractionHand.OFF_HAND, new ItemStack(TRTRItems.MALACHITE_CHUNK.get()));
        use(helper, player, hammer, POS);
        helper.assertTrue(near(damage(helper, POS), 25), "With ore in the other hand the hammer crushes ore instead");
        player.setItemInHand(InteractionHand.OFF_HAND, ItemStack.EMPTY);

        for (int strike = 8; strike < 32; strike++) use(helper, player, hammer, POS);
        assertRubble(helper, POS, 8, "Thirty-two strikes break stone into rubble");
        helper.assertTrue(damage(helper, POS) == 0, "No record left behind");

        // Mining a cracked block clears its record too.
        helper.setBlock(POS.east(), Blocks.STONE);
        for (int strike = 0; strike < 8; strike++) use(helper, player, hammer, POS.east());
        helper.assertTrue(near(damage(helper, POS.east()), 25), "Second block cracked");
        player.gameMode.destroyBlock(helper.absolutePos(POS.east()));
        helper.assertTrue(damage(helper, POS.east()) == 0, "Mined block leaves no damage behind");
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void woodenWedgeAndWaterSplitLayeredRockIntoAStoneBlank(GameTestHelper helper) {
        floor(helper, 1);
        helper.setBlock(POS, Blocks.SANDSTONE);
        helper.setBlock(POS.east(), Blocks.STONE);
        FakePlayer player = player(helper);
        ItemStack hammer = new ItemStack(TRTRItems.STONE_HAMMER.get());
        ItemStack wedges = new ItemStack(RockBreakModule.WOODEN_WEDGE.get(), 4);

        use(helper, player, wedges, POS);
        helper.assertTrue(wedges.getCount() == 4 && !RockBreak.isWedged(helper.getLevel(), helper.absolutePos(POS)),
                "A wedge needs a crack to go into");
        for (int strike = 0; strike < 4; strike++) use(helper, player, hammer, POS);
        helper.assertTrue(damage(helper, POS) >= RockDamage.WEDGE_MIN_DAMAGE, "Sandstone cracks after four strikes");
        use(helper, player, wedges, POS);
        helper.assertTrue(wedges.getCount() == 3 && RockBreak.isWedged(helper.getLevel(), helper.absolutePos(POS)), "Wedge driven in");
        use(helper, player, wedges, POS);
        helper.assertTrue(wedges.getCount() == 3, "One wedge per crack");
        helper.assertBlockPresent(Blocks.SANDSTONE, POS);

        // Water from a bottle swells the wedge.
        ItemStack bottle = net.minecraft.world.item.alchemy.PotionContents.createItemStack(Items.POTION,
                net.minecraft.world.item.alchemy.Potions.WATER);
        use(helper, player, bottle, POS);
        helper.assertBlockPresent(Blocks.AIR, POS);
        var drops = helper.getEntities(EntityType.ITEM, POS, 1.5);
        helper.assertTrue(drops.size() == 1 && drops.getFirst().getItem().is(RockBreakModule.STONE_BLANK.get()),
                "The split leaves one stone blank, got " + drops.stream().map(drop -> drop.getItem().toString()).toList());
        helper.assertTrue(player.getMainHandItem().is(Items.GLASS_BOTTLE), "The bottle is emptied");

        // Massive rock has no bedding to follow.
        for (int strike = 0; strike < 8; strike++) use(helper, player, hammer, POS.east());
        use(helper, player, wedges, POS.east());
        helper.assertTrue(wedges.getCount() == 3 && !RockBreak.isWedged(helper.getLevel(), helper.absolutePos(POS.east())),
                "Wedges do nothing on stone");

        var recipes = helper.getLevel().getRecipeManager();
        for (String id : new String[] {"squared_stone", "cut_stone_slab", "millstone_wheel"}) {
            var recipe = recipes.byKey(ResourceLocation.fromNamespaceAndPath(TRTR.MODID, id));
            helper.assertTrue(recipe.isPresent() && recipe.get().value() instanceof ChiselRecipe, "Chisel recipe " + id + " is loaded");
        }
        helper.succeed();
    }

    private static DrillHoleBlockEntity drillAndCharge(GameTestHelper helper, FakePlayer player, BlockPos pos, int powder,
            boolean tamp) {
        use(helper, player, new ItemStack(RockBreakModule.CREATIVE_ROCK_DRILL.get()), pos);
        helper.assertBlockPresent(RockBreakModule.DRILL_HOLE.get(), pos);
        ItemStack charge = new ItemStack(RockBreakModule.BLACK_POWDER.get(), powder);
        for (int i = 0; i < powder; i++) use(helper, player, charge, pos);
        helper.assertTrue(charge.isEmpty(), "Powder goes into the hole");
        if (tamp) use(helper, player, new ItemStack(Items.CLAY_BALL), pos);
        use(helper, player, new ItemStack(RockBreakModule.FUSE.get()), pos);
        DrillHoleBlockEntity hole = (DrillHoleBlockEntity) helper.getBlockEntity(pos);
        helper.assertTrue(hole.charge() == powder && hole.fuse() == 1 && hole.tamped() == tamp, "Hole is charged");
        helper.assertTrue(helper.getBlockState(pos).getValue(DrillHoleBlock.TAMPED) == tamp, "Tamping shows on the block");
        return hole;
    }

    /** Blasts reach six blocks, so these run in a batch of their own, away from the other tests' rocks. */
    @GameTest(template = "empty", batch = "rockbreak_blast")
    public static void blastStrengthFallsOffWithDistanceAndSurfaceChargesAreWeak(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        floor(helper, 1);
        FakePlayer player = player(helper);
        for (int x = 4; x <= 8; x++) helper.setBlock(new BlockPos(x, 2, 4), Blocks.STONE);
        DrillHoleBlockEntity hole = drillAndCharge(helper, player, POS, 1, true);
        helper.assertTrue(hole.original().is(Blocks.STONE), "The hole remembers its rock");
        use(helper, player, new ItemStack(Items.TORCH), POS);
        helper.assertTrue(helper.getBlockState(POS).getValue(DrillHoleBlock.LIT), "Fuse is burning");
        hole.detonate(level, 0.5);

        // 120 / (1 + d^2) against stone (R = 16): 60 and 24 shatter, 12 leaves D = 75, 7.06 leaves 44.1.
        assertRubble(helper, POS, 8, "The charged rock itself");
        assertRubble(helper, POS.east(1), 8, "One block away");
        assertRubble(helper, POS.east(2), 8, "Two blocks away");
        helper.assertBlockPresent(Blocks.STONE, POS.east(3));
        helper.assertTrue(near(damage(helper, POS.east(3)), 75), "Three away: D = 75, got " + damage(helper, POS.east(3)));
        helper.assertBlockPresent(Blocks.STONE, POS.east(4));
        helper.assertTrue(near(damage(helper, POS.east(4)), Blasting.strength(1, 4, true) / 16 * 100),
                "Four away: D = 44, got " + damage(helper, POS.east(4)));

        // Untamped powder is a surface charge: a fifth of the work. Granite (R = 49) survives it.
        BlockPos granite = new BlockPos(2, 2, 2);
        helper.setBlock(granite, Blocks.GRANITE);
        DrillHoleBlockEntity open = drillAndCharge(helper, player, granite, 1, false);
        open.detonate(level, 0.5);
        helper.assertBlockPresent(RockBreakModule.DRILL_HOLE.get(), granite);
        helper.assertTrue(near(damage(helper, granite), 24.0 / 49 * 100), "Surface charge on granite, got " + damage(helper, granite));
        helper.assertTrue(open.charge() == 0, "The powder is spent");

        // Misfire: one in ten. The dud stays live for thirty seconds; touching it sets it off.
        BlockPos dudPos = new BlockPos(2, 2, 6);
        helper.setBlock(dudPos, Blocks.STONE);
        DrillHoleBlockEntity dud = drillAndCharge(helper, player, dudPos, 1, true);
        use(helper, player, new ItemStack(Items.TORCH), dudPos);
        dud.detonate(level, 0.05);
        helper.assertBlockPresent(RockBreakModule.DRILL_HOLE.get(), dudPos);
        helper.assertTrue(dud.isDud() && dud.dudIsLive(level) && dud.charge() == 1, "A dud keeps its charge");
        helper.assertFalse(helper.getBlockState(dudPos).getValue(DrillHoleBlock.LIT), "The fuse went out");
        use(helper, player, new ItemStack(RockBreakModule.FUSE.get()), dudPos);
        assertRubble(helper, dudPos, 8, "Re-fusing a fresh dud sets it off");

        // Water ruins a charge for good.
        BlockPos wetPos = new BlockPos(6, 2, 6);
        helper.setBlock(wetPos, Blocks.STONE);
        DrillHoleBlockEntity wet = drillAndCharge(helper, player, wetPos, 2, true);
        helper.assertTrue(RockBreak.quench(level, helper.absolutePos(wetPos)), "Water reaches the charge");
        helper.assertTrue(wet.charge() == 0 && wet.fuse() == 0 && !wet.tamped(), "Soaked powder is written off");
        use(helper, player, new ItemStack(Items.TORCH), wetPos);
        helper.assertFalse(helper.getBlockState(wetPos).getValue(DrillHoleBlock.LIT), "Nothing left to light");
        helper.succeed();
    }

    private static void shaleRoof(GameTestHelper helper) {
        floor(helper, 1);
        for (int x = 3; x <= 5; x++) {
            for (int z = 3; z <= 5; z++) helper.setBlock(new BlockPos(x, 4, z), TRTRBlocks.SOFT_ROCK.get());
        }
    }

    private static void dig(GameTestHelper helper, FakePlayer player) {
        BlockPos spot = new BlockPos(1, 2, 1);
        helper.setBlock(spot, Blocks.DIRT);
        helper.assertTrue(player.gameMode.destroyBlock(helper.absolutePos(spot)), "Player digs nearby");
    }

    private static int watched(GameTestHelper helper) {
        int count = 0;
        for (int x = 3; x <= 5; x++) {
            for (int z = 3; z <= 5; z++) {
                if (RoofCollapse.isWatched(helper.getLevel(), helper.absolutePos(new BlockPos(x, 4, z)))) count++;
            }
        }
        return count;
    }

    private static int roofLeft(GameTestHelper helper) {
        int count = 0;
        for (int x = 3; x <= 5; x++) {
            for (int z = 3; z <= 5; z++) {
                if (helper.getBlockState(new BlockPos(x, 4, z)).is(TRTRBlocks.SOFT_ROCK.get())) count++;
            }
        }
        return count;
    }

    @GameTest(template = "empty", batch = "rockbreak_roof")
    public static void unsupportedShaleRoofCollapsesIntoRubble(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        level.getGameRules().getRule(RockBreakModule.roofCollapseRule()).set(true, level.getServer());
        shaleRoof(helper);
        dig(helper, player(helper));
        helper.runAfterDelay(2, () -> {
            helper.assertTrue(watched(helper) == 9, "A 3 x 3 shale roof is past its span of 2: all nine watched, got " + watched(helper));
            helper.assertTrue(RoofCollapse.rollMinute(level, () -> 0.5) == 0 && roofLeft(helper) == 9, "A lucky minute: nothing falls");
            helper.assertTrue(RoofCollapse.rollMinute(level, () -> 0.11) == 9, "Under 12%: the roof starts to go");
            helper.assertTrue(roofLeft(helper) == 9, "Ten seconds of warning first");
            helper.assertTrue(RoofCollapse.collapseWarned(level) == 9, "Then it comes down");
            helper.assertTrue(roofLeft(helper) == 0, "No roof left");
            helper.assertTrue(helper.getEntities(EntityType.FALLING_BLOCK, new BlockPos(4, 3, 4), 3.0).size() == 9, "Nine falling piles");
        });
        helper.runAfterDelay(40, () -> {
            for (int x = 3; x <= 5; x++) {
                for (int z = 3; z <= 5; z++) {
                    // the heap slumps at its edges to the angle of repose (docs/007): 6 to 8 layers are left where the roof fell
                    BlockState fallen = helper.getBlockState(new BlockPos(x, 2, z));
                    helper.assertTrue(fallen.is(RockBreakModule.RUBBLE.get()) && fallen.getValue(RubbleBlock.LAYERS) >= 6,
                            "Rubble on the floor, got " + fallen);
                }
            }
            helper.succeed();
        });
    }

    @GameTest(template = "empty", batch = "rockbreak_roof_off")
    public static void roofStaysUpWhenTheGameruleIsOff(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        var rule = level.getGameRules().getRule(RockBreakModule.roofCollapseRule());
        helper.assertTrue(rule.get(), "trtrRoofCollapse defaults to true");
        rule.set(false, level.getServer());
        shaleRoof(helper);
        dig(helper, player(helper));
        helper.runAfterDelay(2, () -> {
            try {
                helper.assertTrue(watched(helper) == 0, "Nothing is watched with the rule off");
                helper.assertTrue(RoofCollapse.scan(level, helper.absolutePos(POS)) == 0, "Scan is a no-op");
                helper.assertTrue(RoofCollapse.rollMinute(level, () -> 0.0) == 0 && RoofCollapse.collapseWarned(level) == 0,
                        "Nothing to roll");
                helper.assertTrue(roofLeft(helper) == 9, "The roof stays up");
            } finally {
                rule.set(true, level.getServer());
            }
            helper.succeed();
        });
    }

    @GameTest(template = "empty", batch = "rockbreak_roof_supports")
    public static void timberPropTimberSetAndMasonryArchHoldTheRoof(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        level.getGameRules().getRule(RockBreakModule.roofCollapseRule()).set(true, level.getServer());
        shaleRoof(helper);
        FakePlayer player = player(helper);
        BlockPos centre = new BlockPos(4, 4, 4);
        helper.assertTrue(RoofCollapse.isUnstable(level, helper.absolutePos(centre)), "Unsupported to begin with");

        // One prop under the middle: it carries the block above and its four neighbours, the corners span 1.
        helper.setBlock(new BlockPos(4, 2, 4), RockBreakModule.TIMBER_PROP.get());
        helper.setBlock(new BlockPos(4, 3, 4), RockBreakModule.TIMBER_PROP.get());
        dig(helper, player);
        helper.runAfterDelay(2, () -> {
            helper.assertTrue(watched(helper) == 0, "A prop in the middle holds a 3 x 3 roof, watched " + watched(helper));
            helper.assertTrue(RoofCollapse.rollMinute(level, () -> 0.0) == 0 && roofLeft(helper) == 9, "Nothing falls");
            // A prop standing on nothing carries nothing.
            helper.setBlock(new BlockPos(4, 1, 4), Blocks.AIR);
            helper.setBlock(new BlockPos(4, 2, 4), Blocks.AIR);
            helper.assertTrue(RoofCollapse.isUnstable(level, helper.absolutePos(centre)), "A hanging prop is no support");
            helper.setBlock(new BlockPos(4, 3, 4), Blocks.AIR);
            helper.setBlock(new BlockPos(4, 1, 4), Blocks.COBBLESTONE);

            // Timber set: a three-block beam on two props carries its own row and one row either side.
            BlockState beam = RockBreakModule.TIMBER_SET.get().defaultBlockState().setValue(TimberSetBlock.AXIS, Direction.Axis.X);
            for (int x = 3; x <= 5; x++) helper.setBlock(new BlockPos(x, 3, 4), beam);
            helper.assertTrue(RoofCollapse.isUnstable(level, helper.absolutePos(centre)), "A beam with nothing under its ends");
            helper.setBlock(new BlockPos(3, 2, 4), RockBreakModule.TIMBER_PROP.get());
            helper.setBlock(new BlockPos(5, 2, 4), RockBreakModule.TIMBER_PROP.get());
            for (int x = 3; x <= 5; x++) {
                for (int z = 3; z <= 5; z++) {
                    helper.assertTrue(RoofCollapse.supported(level, helper.absolutePos(new BlockPos(x, 4, z))),
                            "Timber set carries " + x + "," + z);
                }
            }
            for (int x = 3; x <= 5; x++) helper.setBlock(new BlockPos(x, 3, 4), Blocks.AIR);
            helper.setBlock(new BlockPos(3, 2, 4), Blocks.AIR);
            helper.setBlock(new BlockPos(5, 2, 4), Blocks.AIR);

            // Masonry arch: springs from wall to wall and carries what is directly above it.
            for (int x = 3; x <= 5; x++) helper.setBlock(new BlockPos(x, 3, 4), RockBreakModule.MASONRY_ARCH.get());
            helper.assertFalse(RoofCollapse.supported(level, helper.absolutePos(centre)), "An arch needs abutments");
            helper.setBlock(new BlockPos(2, 3, 4), Blocks.COBBLESTONE);
            helper.setBlock(new BlockPos(6, 3, 4), Blocks.COBBLESTONE);
            helper.assertTrue(RoofCollapse.supported(level, helper.absolutePos(centre)), "Arch between two walls");
            for (int x = 3; x <= 5; x++) {
                for (int z = 3; z <= 5; z++) {
                    helper.assertFalse(RoofCollapse.isUnstable(level, helper.absolutePos(new BlockPos(x, 4, z))), "Arched roof holds");
                }
            }
            for (int x = 3; x <= 5; x++) helper.setBlock(new BlockPos(x, 3, 4), Blocks.AIR);

            // A block the player put there is never part of a collapse.
            helper.assertTrue(RoofCollapse.isUnstable(level, helper.absolutePos(centre)), "Bare again");
            helper.setBlock(centre, Blocks.AIR);
            use(helper, player, new ItemStack(TRTRItems.SOFT_ROCK.get()), new BlockPos(4, 4, 3), Direction.SOUTH);
            helper.assertBlockPresent(TRTRBlocks.SOFT_ROCK.get(), centre);
            helper.assertTrue(RockBreak.isPlayerPlaced(level, helper.absolutePos(centre)), "Placement is remembered");
            helper.assertFalse(RoofCollapse.isUnstable(level, helper.absolutePos(centre)), "Player-placed rock does not fall");
            helper.assertFalse(RoofCollapse.isUnstable(level, helper.absolutePos(new BlockPos(3, 4, 4))),
                    "and it breaks up the span of its neighbours");
            helper.succeed();
        });
    }

    @GameTest(template = "empty")
    public static void rubbleIsShovelledOneLayerAtATimeAndPilesMerge(GameTestHelper helper) {
        floor(helper, 1);
        RubbleBlock rubble = RockBreakModule.RUBBLE.get();
        helper.setBlock(POS, rubble.withLayers(8));
        FakePlayer player = player(helper);
        ItemStack shovel = new ItemStack(TRTRItems.FLINT_SHOVEL.get());
        Item stone = TRTRItems.LOOSE_STONE.get();

        use(helper, player, shovel, POS, Direction.UP);
        assertRubble(helper, POS, 7, "One layer per shovelful");
        helper.assertTrue(count(player, stone) == 1 && shovel.getDamageValue() == 1, "One loose stone, one point of wear");
        for (int i = 0; i < 7; i++) use(helper, player, shovel, POS, Direction.UP);
        helper.assertBlockPresent(Blocks.AIR, POS);
        helper.assertTrue(count(player, stone) == 8, "A full pile is eight loose stones, no more, got " + count(player, stone));

        // Digging it is no shortcut: one layer comes off.
        helper.setBlock(POS, rubble.withLayers(3));
        player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
        player.gameMode.destroyBlock(helper.absolutePos(POS));
        assertRubble(helper, POS, 2, "Digging takes one layer");
        var dropped = helper.getEntities(EntityType.ITEM, POS, 1.5);
        helper.assertTrue(dropped.size() == 1 && dropped.getFirst().getItem().is(stone) && dropped.getFirst().getItem().getCount() == 1,
                "and drops one loose stone");

        // A pile falling onto a pile merges with it.
        BlockPos pile = POS.east(2);
        helper.setBlock(pile, rubble.withLayers(4));
        FallingBlockEntity.fall(helper.getLevel(), helper.absolutePos(pile.above(2)), rubble.withLayers(3));
        // Rubble has gravity of its own.
        helper.setBlock(POS.west(2).above(2), rubble.withLayers(5));
        helper.runAfterDelay(40, () -> {
            // seven layers stand more than six above the bare floor beside them: one slides off (docs/007 angle of repose)
            assertRubble(helper, pile, 6, "Four layers and three falling on them make seven, of which one slumps off");
            assertRubble(helper, POS.west(2), 5, "An unsupported pile falls to the floor");
            helper.assertBlockPresent(Blocks.AIR, POS.west(2).above(2));
            helper.succeed();
        });
    }
}
