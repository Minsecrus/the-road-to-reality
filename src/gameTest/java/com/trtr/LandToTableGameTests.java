package com.trtr;

import java.util.UUID;

import com.mojang.authlib.GameProfile;
import com.trtr.fluid.Atmosphere;
import com.trtr.fluid.FluidItems;
import com.trtr.life.Bolter;
import com.trtr.life.CoppiceStoolBlock;
import com.trtr.life.Greenhouses;
import com.trtr.life.HeatingPipe;
import com.trtr.life.LifeBlocks;
import com.trtr.life.LifeModule;
import com.trtr.life.LifeWorks;
import com.trtr.life.Woodland;
import com.trtr.process.Forestry;
import com.trtr.process.PlantMatter;
import com.trtr.process.Tapping;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.SaplingBlock;
import net.minecraft.world.level.block.TrapDoorBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** 地里长的东西到人手里（docs/020）：筛粉箱、割脂割胶、树桩、树苗、玻璃房。规则由 LandToTableTest 覆盖。 */
@GameTestHolder(TRTR.MODID)
@PrefixGameTestTemplate(false)
public class LandToTableGameTests {
    private static FakePlayer player(GameTestHelper helper) {
        FakePlayer player = new FakePlayer(helper.getLevel(), new GameProfile(UUID.randomUUID(), "land-test"));
        player.setGameMode(GameType.SURVIVAL);
        player.getInventory().selected = 8;
        Vec3 at = Vec3.atCenterOf(helper.absolutePos(new BlockPos(4, 2, 7)));
        player.setPos(at.x, at.y, at.z);
        return player;
    }

    private static BlockHitResult hit(GameTestHelper helper, BlockPos relative, Direction face) {
        BlockPos pos = helper.absolutePos(relative);
        return new BlockHitResult(Vec3.atCenterOf(pos), face, pos, false);
    }

    private static void use(GameTestHelper helper, FakePlayer player, ItemStack held, BlockPos relative) {
        player.setItemInHand(InteractionHand.MAIN_HAND, held);
        BlockState state = helper.getBlockState(relative);
        Item item = held.getItem();
        var result = state.useItemOn(held, helper.getLevel(), player, InteractionHand.MAIN_HAND, hit(helper, relative, Direction.NORTH));
        if (result == ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION) state.useWithoutItem(helper.getLevel(), player, hit(helper, relative, Direction.NORTH));
        player.getCooldowns().removeCooldown(item);
    }

    private static void click(GameTestHelper helper, FakePlayer player, ItemStack held, BlockPos relative) {
        player.setItemInHand(InteractionHand.MAIN_HAND, held);
        NeoForge.EVENT_BUS.post(new PlayerInteractEvent.RightClickBlock(player, InteractionHand.MAIN_HAND, helper.absolutePos(relative),
                hit(helper, relative, Direction.NORTH)));
        player.getCooldowns().removeCooldown(held.getItem());
    }

    /** 一棵树：根下是土，height 段木头，上两段四面挨着叶子，顶上一片。 */
    private static void tree(GameTestHelper helper, BlockPos root, Block log, Block leaves, int height) {
        helper.setBlock(root.below(), Blocks.DIRT);
        for (int y = 0; y < height; y++) helper.setBlock(root.above(y), log);
        BlockState leaf = leaves.defaultBlockState().setValue(LeavesBlock.DISTANCE, 1);
        for (int y = height - 2; y < height; y++) {
            for (Direction side : Direction.Plane.HORIZONTAL) helper.setBlock(root.above(y).relative(side), leaf);
        }
        helper.setBlock(root.above(height), leaf);
    }

    /** 全麦粉进箱、蒙布、手摇：白面、次粉、麸皮都出来，重量不多出来；存档读回，箱里的还在。 */
    @GameTest(template = "empty")
    public static void theBoltingChestPartsFlourIntoWhiteMiddlingsAndBran(GameTestHelper helper) {
        FakePlayer player = player(helper);
        BlockPos at = new BlockPos(4, 2, 4);
        helper.setBlock(at, LifeWorks.BOLTER.get());
        ItemStack meal = new ItemStack(LifeModule.FLOUR.get(), 64);
        use(helper, player, meal, at);
        helper.assertTrue(meal.isEmpty(), "The chest takes the whole sack");
        use(helper, player, ItemStack.EMPTY, at);
        helper.assertTrue(player.getInventory().countItem(LifeWorks.WHITE_FLOUR.get()) == 0, "No cloth, nothing parts");
        use(helper, player, new ItemStack(LifeModule.CLOTH.get()), at);
        helper.assertBlockProperty(at, com.trtr.block.Looks.FITTED, true);
        for (int shake = 0; shake < 8; shake++) use(helper, player, ItemStack.EMPTY, at);
        // Half done: save the chest and read it back into a new one.
        Bolter.Box box = (Bolter.Box) helper.getBlockEntity(at);
        var saved = box.saveWithFullMetadata(helper.getLevel().registryAccess());
        helper.setBlock(at, Blocks.AIR);
        helper.setBlock(at, LifeWorks.BOLTER.get());
        ((Bolter.Box) helper.getBlockEntity(at)).loadWithComponents(saved, helper.getLevel().registryAccess());
        for (int shake = 0; shake < 8; shake++) use(helper, player, ItemStack.EMPTY, at);
        int white = player.getInventory().countItem(LifeWorks.WHITE_FLOUR.get()), middlings = player.getInventory().countItem(LifeWorks.MIDDLINGS.get()),
                bran = player.getInventory().countItem(LifeWorks.BRAN.get());
        helper.assertTrue(white > bran && bran > middlings && middlings > 0, "white " + white + ", middlings " + middlings + ", bran " + bran);
        double each = PlantMatter.of("trtr:flour").kg();
        double out = (white + middlings + bran) * each;
        helper.assertTrue(out <= 64 * each + 1e-9 && out > 61 * each, "What comes out weighs what went in, less the dust on the cloth: " + out);
        helper.succeed();
    }

    /** 割脂：天天割，割面发干，再割树就死了，叶子落光；割胶接得到胶乳。阔叶树砍了留树桩，七年砍一茬；树苗没到年头不长。 */
    @GameTest(template = "empty", timeoutTicks = 200)
    public static void anOverTappedTreeDiesAndAFelledOakSproutsAgain(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        FakePlayer player = player(helper);
        player.setShiftKeyDown(true);
        ItemStack knife = new ItemStack(TRTRItems.FLINT_KNIFE.get());
        long day = (long) Math.ceil(Tapping.DAY_TICKS);

        // A spruce tapped every day.
        BlockPos spruce = new BlockPos(1, 2, 1), face = spruce.above();
        tree(helper, spruce, Blocks.SPRUCE_LOG, Blocks.SPRUCE_LEAVES, 5);
        click(helper, player, knife, face);
        helper.assertBlockPresent(LifeModule.TAPPED_LOG.get(), face);
        player.setShiftKeyDown(false);
        for (int cut = 0; cut < 2000 && !helper.getBlockState(spruce.above(4).north()).isAir(); cut++) {
            Woodland.backdate(level, helper.absolutePos(face), day);
            Woodland.backdate(level, helper.absolutePos(spruce), day);
            use(helper, player, knife.copy(), face);
        }
        helper.assertBlockProperty(face, LifeBlocks.TappedLogBlock.DRY, true);
        helper.assertTrue(helper.getBlockState(spruce.above(4).north()).isAir(), "Cut to death, the spruce has shed its needles");
        helper.assertBlockPresent(Blocks.STRIPPED_SPRUCE_LOG, spruce.above(3));

        // A jungle tree tapped once: the latex runs into the cup and into a jar.
        BlockPos jungle = new BlockPos(7, 2, 1), panel = jungle.above();
        tree(helper, jungle, Blocks.JUNGLE_LOG, Blocks.JUNGLE_LEAVES, 4);
        player.setShiftKeyDown(true);
        click(helper, player, knife, panel);
        player.setShiftKeyDown(false);
        helper.assertBlockPresent(com.trtr.polymer.PolymerModule.TAPPED_JUNGLE_LOG.get(), panel);
        Woodland.backdate(level, helper.absolutePos(panel), day);
        helper.getBlockState(panel).tick(level, helper.absolutePos(panel), level.random);
        ItemStack jar = new ItemStack(com.trtr.bronze.BronzeModule.JAR.get());
        use(helper, player, jar, panel);
        helper.assertTrue(FluidItems.content(jar).volumeMb() >= Woodland.LATEX_UNIT_MB, "Latex in the jar: " + FluidItems.content(jar).volumeMb());

        // An oak felled at the root leaves a stool; seven years on it gives firewood and tan bark, and sprouts again.
        BlockPos oak = new BlockPos(4, 2, 4);
        tree(helper, oak, Blocks.OAK_LOG, Blocks.OAK_LEAVES, 4);
        player.gameMode.destroyBlock(helper.absolutePos(oak));
        // A sapling is years from being a tree: it is not hurried, and bone meal does not hurry it.
        BlockPos sapling = new BlockPos(7, 2, 7);
        helper.setBlock(sapling.below(), Blocks.DIRT);
        helper.setBlock(sapling, Blocks.BIRCH_SAPLING.defaultBlockState().setValue(SaplingBlock.STAGE, 1));
        ((SaplingBlock) Blocks.BIRCH_SAPLING).advanceTree(level, helper.absolutePos(sapling), helper.getBlockState(sapling), level.random);
        helper.assertBlockPresent(Blocks.BIRCH_SAPLING, sapling);
        helper.startSequence().thenExecuteAfter(2, () -> {
            helper.assertBlockPresent(LifeWorks.COPPICE_STOOL.get(), oak);
            helper.assertBlockProperty(oak, CoppiceStoolBlock.WOOD, CoppiceStoolBlock.Wood.OAK);
            Woodland.backdate(level, helper.absolutePos(oak), (long) (8 * Forestry.YEAR_TICKS));
            helper.getBlockState(oak).randomTick(level, helper.absolutePos(oak), level.random);
            helper.assertBlockProperty(oak, CoppiceStoolBlock.SHOOTS, 3);
            player.gameMode.destroyBlock(helper.absolutePos(oak));
            helper.assertBlockProperty(oak, CoppiceStoolBlock.SHOOTS, 0);
            helper.assertItemEntityPresent(TRTRItems.FIREWOOD.get(), oak, 2);
            helper.assertItemEntityPresent(LifeModule.BARK.get(), oak, 2);

            // Its years come: now it may grow (whether the tree finds room above the test is the tree's own business).
            Woodland.backdate(level, helper.absolutePos(sapling), (long) (Forestry.saplingYears("birch") * Forestry.YEAR_TICKS) + day);
            var grows = new net.neoforged.neoforge.event.level.BlockGrowFeatureEvent(level, level.random, helper.absolutePos(sapling), null);
            NeoForge.EVENT_BUS.post(grows);
            helper.assertFalse(grows.isCanceled(), "Eight years on, the birch may grow");
            helper.assertTrue(Woodland.ageYears(level, helper.absolutePos(sapling)) >= Forestry.saplingYears("birch"), "The tree is as old as the day it was planted");
        }).thenSucceed();
    }

    /** 玻璃房比外面暖、比外面潮；开了天窗干下来；散热管送进热来更暖。 */
    @GameTest(template = "empty")
    public static void aGlasshouseIsWarmerAndDamperThanTheAirOutside(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        for (int x = 1; x <= 5; x++) {
            for (int z = 1; z <= 5; z++) {
                helper.setBlock(new BlockPos(x, 1, z), Blocks.DIRT);
                helper.setBlock(new BlockPos(x, 4, z), Blocks.GLASS);
                boolean wall = x == 1 || x == 5 || z == 1 || z == 5;
                for (int y = 2; y <= 3; y++) helper.setBlock(new BlockPos(x, y, z), wall ? Blocks.GLASS : Blocks.AIR);
            }
        }
        BlockPos inside = helper.absolutePos(new BlockPos(3, 2, 3)), outside = helper.absolutePos(new BlockPos(7, 2, 7));
        Greenhouses.changed(level);
        helper.assertTrue(Greenhouses.inside(level, inside), "The glass room is a glasshouse");
        double warm = Atmosphere.dailyK(level, inside), damp = Atmosphere.dailyHumidity(level, inside);
        helper.assertTrue(warm > Atmosphere.dailyK(level, outside) + 0.5, "Warmer under glass: " + warm + " against " + Atmosphere.dailyK(level, outside));
        helper.assertTrue(damp > Atmosphere.dailyHumidity(level, outside), "Damper shut: " + damp);

        helper.setBlock(new BlockPos(3, 3, 1), Blocks.OAK_TRAPDOOR.defaultBlockState().setValue(TrapDoorBlock.OPEN, true));
        helper.setBlock(new BlockPos(3, 3, 5), Blocks.OAK_TRAPDOOR.defaultBlockState().setValue(TrapDoorBlock.OPEN, true));
        Greenhouses.changed(level);
        helper.assertTrue(Atmosphere.dailyHumidity(level, inside) < damp && Atmosphere.dailyK(level, inside) < warm, "The vents let the damp and the heat out");

        helper.setBlock(new BlockPos(1, 2, 3), LifeModule.HEATING_PIPE.get());
        double before = Atmosphere.dailyK(level, inside);
        ((HeatingPipe.Entity) helper.getBlockEntity(new BlockPos(1, 2, 3))).takeHeat(5000, 373);
        helper.assertTrue(Atmosphere.dailyK(level, inside) > before, "The pipe warms the room");
        helper.succeed();
    }
}
