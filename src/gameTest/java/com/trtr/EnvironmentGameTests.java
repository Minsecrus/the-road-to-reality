package com.trtr;

import java.util.UUID;

import com.mojang.authlib.GameProfile;
import com.trtr.chem.FluidSubstances;
import com.trtr.chem.Mixture;
import com.trtr.chem.Solution;
import com.trtr.chem.TRTRSubstances;
import com.trtr.component.Compositions;
import com.trtr.dressing.DressingModule;
import com.trtr.dressing.Grains;
import com.trtr.environment.EnvironmentEvents;
import com.trtr.environment.EnvironmentModule;
import com.trtr.environment.MercuryTaint;
import com.trtr.environment.Pollution;
import com.trtr.environment.PondBlockEntity;
import com.trtr.fluid.Atmosphere;
import com.trtr.fluid.FluidItems;
import com.trtr.fluid.FluidModule;
import com.trtr.fluid.VesselBlockEntity;
import com.trtr.fluid.VesselKind;
import com.trtr.measure.Measures;
import com.trtr.measure.Quantity;
import com.trtr.life.SoilEvents;
import com.trtr.life.Soils;
import com.trtr.process.DressingSubstances;
import com.trtr.process.GrainSize;
import com.trtr.process.PollutionRules;
import com.trtr.process.PollutionRules.Load;
import com.trtr.process.PollutionRules.Wind;
import com.trtr.process.SoilRules.BiomeClass;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.item.crafting.SingleRecipeInput;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CropBlock;
import net.minecraft.world.level.block.FarmBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/**
 * 污染与环境的接线测试（docs/018「污染与环境」、015「环境后果」）。数值规则由 PollutionRulesTest 覆盖。
 * 污染记在区块上，会被别的测试看见，所以每个测试独占一个批次，开头和结尾都把用到的区块清干净。
 */
@GameTestHolder(TRTR.MODID)
@PrefixGameTestTemplate(false)
public class EnvironmentGameTests {
    private static final int SPAN = 4;

    @GameTest(template = "empty")
    public static void cookedFishKeepsMercury(GameTestHelper helper) {
        var level = helper.getLevel();
        for (var fish : java.util.List.of(Items.COD, Items.SALMON)) {
            for (var type : java.util.List.of(RecipeType.CAMPFIRE_COOKING, RecipeType.SMELTING, RecipeType.SMOKING)) {
                for (int taint : new int[]{2, 0}) {
                    var input = new SingleRecipeInput(MercuryTaint.taint(new ItemStack(fish), taint));
                    var recipe = level.getRecipeManager().getRecipeFor(type, input, level).orElseThrow().value();
                    var result = recipe.assemble(input, level.registryAccess());
                    helper.assertTrue(result.is(fish == Items.COD ? Items.COOKED_COD : Items.COOKED_SALMON)
                            && result.getOrDefault(MercuryTaint.MERCURY.get(), 0) == taint, type + " must preserve mercury on " + fish);
                }
            }
        }
        helper.succeed();
    }

    /**
     * A position in the 4x4 corner of the test structure that lies wholly inside one chunk (dx, dz in 0..3).
     * Where the structure lands on the chunk grid depends on how many tests there are, so nothing here may assume it.
     */
    private static BlockPos p(GameTestHelper helper, int dx, int y, int dz) {
        BlockPos origin = helper.absolutePos(BlockPos.ZERO);
        int x = (origin.getX() & 15) <= 12 ? 0 : 16 - (origin.getX() & 15);
        int z = (origin.getZ() & 15) <= 12 ? 0 : 16 - (origin.getZ() & 15);
        return new BlockPos(x + dx, y, z + dz);
    }

    private static double ph(net.minecraft.world.level.Level level, BlockPos pos) {
        return Measures.truth(level, pos, Quantity.ACIDITY, null);
    }

    private static ChunkPos reset(GameTestHelper helper) {
        ChunkPos home = reset(helper, p(helper, 0, 1, 0));
        helper.assertTrue(new ChunkPos(helper.absolutePos(p(helper, 3, 1, 3))).equals(home), "The test corner lies in one chunk");
        return home;
    }

    private static FakePlayer player(GameTestHelper helper) {
        FakePlayer player = new FakePlayer(helper.getLevel(), new GameProfile(UUID.randomUUID(), "environment-test"));
        player.setGameMode(GameType.SURVIVAL);
        player.getInventory().selected = 8;
        Vec3 origin = Vec3.atCenterOf(helper.absolutePos(new BlockPos(4, 3, 4)));
        player.setPos(origin.x, origin.y, origin.z);
        return player;
    }

    private static ItemStack use(GameTestHelper helper, FakePlayer player, ItemStack held, BlockPos pos) {
        player.setItemInHand(InteractionHand.MAIN_HAND, held);
        BlockPos absolute = helper.absolutePos(pos);
        BlockHitResult hit = new BlockHitResult(Vec3.atCenterOf(absolute), Direction.UP, absolute, false);
        BlockState state = helper.getBlockState(pos);
        if (state.useItemOn(held, helper.getLevel(), player, InteractionHand.MAIN_HAND, hit)
                == ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION) {
            state.useWithoutItem(helper.getLevel(), player, hit);
        }
        return player.getMainHandItem();
    }

    private static void near(GameTestHelper helper, double expected, double actual, double tolerance, String what) {
        helper.assertTrue(Math.abs(expected - actual) <= tolerance, what + ": expected " + expected + ", got " + actual);
    }

    /** Load and wipe every chunk within SPAN of the test, so nothing left by another test is counted. */
    private static ChunkPos reset(GameTestHelper helper, BlockPos relative) {
        ServerLevel level = helper.getLevel();
        ChunkPos centre = new ChunkPos(helper.absolutePos(relative));
        for (int dx = -SPAN; dx <= SPAN; dx++) {
            for (int dz = -SPAN; dz <= SPAN; dz++) {
                level.getChunk(centre.x + dx, centre.z + dz);
                Pollution.clear(level, new ChunkPos(centre.x + dx, centre.z + dz));
            }
        }
        Atmosphere.clear(level);
        return centre;
    }

    private static Load total(ServerLevel level, ChunkPos centre) {
        double[] sum = new double[7];
        for (int dx = -SPAN; dx <= SPAN; dx++) {
            for (int dz = -SPAN; dz <= SPAN; dz++) {
                Load load = Pollution.stored(level, new ChunkPos(centre.x + dx, centre.z + dz));
                sum[0] += load.acidGas();
                sum[1] += load.dust();
                sum[2] += load.wastewater();
                sum[3] += load.solidWaste();
                sum[4] += load.lead();
                sum[5] += load.arsenic();
                sum[6] += load.nutrients();
            }
        }
        return new Load(sum[0], sum[1], sum[2], sum[3], sum[4], sum[5], sum[6]);
    }

    /** A ripe wheat plant on fertile, watered-by-nobody farmland; returns the crop position (relative). */
    private static BlockPos field(GameTestHelper helper) {
        BlockPos field = p(helper, 0, 1, 0);
        helper.setBlock(field, Blocks.FARMLAND);
        Soils.set(helper.getLevel(), helper.absolutePos(field), BiomeClass.FERTILE.initial());
        helper.setBlock(field.above(), Blocks.WHEAT.defaultBlockState().setValue(CropBlock.AGE, 7));
        return field.above();
    }

    private static ItemStack tailings(int count) {
        ItemStack stack = Grains.tailings(Mixture.of(293, DressingSubstances.CHALCOPYRITE, 1).plus(TRTRSubstances.SILICA, 12),
                GrainSize.MEDIUM);
        stack.setCount(count);
        return stack;
    }

    @GameTest(template = "empty", skyAccess = true, batch = "environment_acid_gas")
    public static void sulfurDioxideInTheOpenWithersCropsDownwindAndAScrubbedStackPreventsIt(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        BlockPos crop = helper.absolutePos(field(helper));
        BlockPos soil = crop.below();
        ChunkPos home = reset(helper);
        Wind wind = Pollution.wind(level);
        double[] shares = PollutionRules.windShares(level.isRaining());
        double clean = SoilEvents.yieldFactor(level, crop);
        near(helper, 1.0, clean, 1e-9, "Fertile ground under a clean sky yields in full");

        // one chunk upwind, high above everything: certainly the open air
        BlockPos stack = new BlockPos(home.getMiddleBlockX() - 16 * wind.dx, crop.getY() + 40, home.getMiddleBlockZ() - 16 * wind.dz);
        Atmosphere.release(level, stack, TRTRSubstances.SULFUR_DIOXIDE, 1000);
        ChunkPos source = new ChunkPos(stack);
        for (int i = 0; i <= 3; i++) {
            near(helper, 1000 * shares[i], Pollution.stored(level, new ChunkPos(source.x + wind.dx * i, source.z + wind.dz * i)).acidGas(),
                    1e-6, "Share of the gas " + i + " chunks downwind");
        }
        near(helper, 0, Pollution.stored(level, new ChunkPos(source.x + wind.dx * 4, source.z + wind.dz * 4)).acidGas(), 1e-9,
                "The wind carries it three chunks and no further");
        near(helper, 0, Pollution.stored(level, new ChunkPos(source.x - wind.dx, source.z - wind.dz)).acidGas(), 1e-9,
                "Nothing goes upwind");
        near(helper, 1000, total(level, home).acidGas(), 1e-6, "The gas is neither lost nor multiplied");
        Load downwind = Pollution.at(level, crop);
        near(helper, 1000 * shares[1], downwind.acidGas(), 1e-6, "The field is one chunk downwind");
        double fumed = SoilEvents.yieldFactor(level, crop);
        helper.assertTrue(fumed < 0.85 * clean, "Acid gas must cut the harvest downwind, got " + fumed);
        helper.assertTrue(PollutionRules.foliageStage(downwind) >= 1 && Pollution.rustFactor(level, crop) > 1,
                "Leaves yellow and bare iron rusts faster there");
        helper.assertTrue(EnvironmentModule.soilPh(level, soil) < Soils.get(level, soil).ph()
                && ph(level, soil) < 6.8, "Litmus on the soil shows the acid rain");
        helper.assertFalse(Pollution.smokeless(level, crop), "Not a smokeless city");

        // the same works beside the field, 200 mol at a time
        reset(helper);
        Atmosphere.release(level, crop.above(2), TRTRSubstances.SULFUR_DIOXIDE, 200);
        double openAir = total(level, home).acidGas();
        near(helper, 200, openAir, 1e-6, "Vented at ground level all of it reaches the air");
        helper.assertTrue(SoilEvents.yieldFactor(level, crop) < clean, "and the field beside the vent suffers");

        reset(helper);
        VesselBlockEntity bottom = tower(helper, p(helper, 3, 1, 3));
        tower(helper, p(helper, 3, 2, 3));
        tower(helper, p(helper, 3, 3, 3));
        helper.setBlock(p(helper, 3, 4, 3), FluidModule.CHIMNEY.get());
        helper.setBlock(p(helper, 3, 5, 3), FluidModule.CHIMNEY.get());
        helper.setBlock(p(helper, 2, 1, 3), FluidModule.GAS_PIPE.get());
        Atmosphere.release(level, helper.absolutePos(p(helper, 1, 1, 3)), TRTRSubstances.SULFUR_DIOXIDE, 200);
        near(helper, 200, bottom.gas().amountOf(TRTRSubstances.SULFUR_DIOXIDE), 1e-9, "The pipe leads the gas into the tower");
        near(helper, 0, total(level, home).acidGas(), 1e-9, "Gas inside the plant is not pollution");
        for (int i = 0; i < 60 && !bottom.gas().isEmpty(); i++) {
            bottom.setSolution(Solution.water(1000)); // fresh spray every second
            bottom.stepSecond();
        }
        helper.assertTrue(bottom.gas().isEmpty(), "The tower has passed the whole batch");
        double scrubbed = total(level, home).acidGas();
        helper.assertTrue(scrubbed > 0 && scrubbed <= 200 * 0.85 * 0.85 + 1e-6,
                "Only tail gas leaves, thinned 15% by each chimney block: " + scrubbed);
        helper.assertTrue(Pollution.at(level, crop).acidGas() < PollutionRules.ACID_ONSET && scrubbed < 0.6 * openAir,
                "Tower and chimney keep the field below the onset, got " + Pollution.at(level, crop).acidGas());
        near(helper, clean, SoilEvents.yieldFactor(level, crop), 1e-9, "so the harvest is whole");
        reset(helper);
        helper.succeed();
    }

    private static VesselBlockEntity tower(GameTestHelper helper, BlockPos pos) {
        helper.setBlock(pos, FluidModule.block(VesselKind.ABSORPTION_TOWER));
        return helper.getBlockEntity(pos);
    }

    @GameTest(template = "empty", skyAccess = true, batch = "environment_acid_drainage")
    public static void wetPyriteFoulsTheWaterAndALimePondRestoresIt(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        Block pyrite = BuiltInRegistries.BLOCK.get(ResourceLocation.fromNamespaceAndPath(TRTR.MODID, "pyrite_ore"));
        helper.assertTrue(pyrite.defaultBlockState().is(Pollution.ACID_GENERATING), "Pyrite ore is tagged as acid-generating");
        BlockPos rock = p(helper, 2, 1, 2);
        BlockPos pondPos = p(helper, 0, 1, 3);
        ChunkPos home = reset(helper);
        helper.setBlock(rock, pyrite);
        Pollution.Survey dry = Pollution.survey(level, home, 6000);
        near(helper, 0, total(level, home).wastewater(), 1e-9, "Dry pyrite under a clear sky drains nothing");

        // a puddle on top of it, walled in so that it stays put
        for (Direction side : Direction.Plane.HORIZONTAL) helper.setBlock(rock.above().relative(side), Blocks.GLASS);
        helper.setBlock(rock.above(), Blocks.WATER);
        BlockPos water = helper.absolutePos(rock.above());
        near(helper, 7, ph(level, water), 1e-9, "Clean water is neutral");
        Pollution.Survey wet = Pollution.survey(level, home, 6000); // five game days
        helper.assertTrue(wet.wetAcidRock() == dry.wetAcidRock() + 1, "The wet block is found: " + wet + " after " + dry);
        double drained = PollutionRules.drainage(wet.wetAcidRock(), 6000);
        near(helper, drained, total(level, home).wastewater(), 1e-6, "Five days of acid mine water");
        double fouled = Pollution.stored(level, home).wastewater();
        helper.assertTrue(fouled > PollutionRules.WATER_ONSET && ph(level, water) < 7,
                "Litmus in the water turns: pH " + ph(level, water));
        helper.assertTrue(Pollution.fishFactor(level, water) < 1 && PollutionRules.waterTint(Pollution.at(level, water)) == 1,
                "Fewer fish, orange water");

        // irrigating with it costs yield
        BlockPos crop = helper.absolutePos(field(helper));
        BlockPos soil = crop.below();
        double rainFed = SoilEvents.yieldFactor(level, crop);
        helper.assertFalse(Pollution.irrigated(level, soil), "Dry farmland is not irrigated");
        helper.setBlock(p(helper, 0, 1, 0), Blocks.FARMLAND.defaultBlockState().setValue(FarmBlock.MOISTURE, 7));
        helper.assertTrue(Pollution.irrigated(level, soil) && SoilEvents.yieldFactor(level, crop) < rainFed,
                "Watering the field from the fouled puddle cuts the harvest");

        // the pond does nothing until it is charged with lime
        helper.setBlock(pondPos, EnvironmentModule.NEUTRALIZATION_POND.get());
        PondBlockEntity pond = helper.getBlockEntity(pondPos);
        pond.stepSecond();
        near(helper, fouled, Pollution.stored(level, home).wastewater(), 1e-9, "An empty pond neutralises nothing");
        FakePlayer player = player(helper);
        ItemStack lime = new ItemStack(com.trtr.lime.LimeModule.QUICKLIME.get(), 3);
        int charges = (int) Math.ceil(fouled / PollutionRules.LIME_UNITS);
        for (int i = 0; i < charges; i++) lime = use(helper, player, lime, pondPos);
        near(helper, charges * PollutionRules.LIME_UNITS, pond.lime(), 1e-9, "One charge per piece of quicklime");
        helper.assertTrue(lime.getCount() == 3 - charges, "The lime is used up, left " + lime);
        pond.stepSecond();
        near(helper, fouled - PollutionRules.POND_RATE, Pollution.stored(level, home).wastewater(), 1e-6, "One unit a second");
        for (int i = 0; i < 200; i++) pond.stepSecond();
        near(helper, 0, Pollution.stored(level, home).wastewater(), 1e-6, "The pond works through the lot");
        near(helper, fouled, pond.treated(), 1e-6, "and has neutralised exactly what was there");
        near(helper, charges * PollutionRules.LIME_UNITS - fouled, pond.lime(), 1e-6, "Lime is spent one for one");
        near(helper, 7, ph(level, water), 1e-9, "The water is neutral again");
        near(helper, 1, Pollution.fishFactor(level, water), 1e-9, "and the fish come back");
        near(helper, rainFed, SoilEvents.yieldFactor(level, crop), 1e-9, "Irrigation is safe again");

        // waste liquor poured straight into the pond never reaches the ground
        ItemStack jar = new ItemStack(FluidModule.item(VesselKind.GLAZED_JAR));
        FluidItems.setContent(jar, Solution.of(200, FluidSubstances.SULFURIC_ACID, 2));
        double limeBefore = pond.lime();
        helper.assertTrue(limeBefore >= 4, "Enough lime left for four equivalents: " + limeBefore);
        jar = use(helper, player, jar, pondPos);
        helper.assertTrue(FluidItems.content(jar).isEmpty(), "The jar is emptied into the pond");
        near(helper, limeBefore - 4, pond.lime(), 1e-3, "Two mol of sulfuric acid take four equivalents of lime");
        near(helper, 0, Pollution.stored(level, home).wastewater(), 1e-6, "Nothing overflows");
        helper.setBlock(rock.above(), Blocks.AIR);
        reset(helper);
        // A charged pond keeps neutralising after the test: remove it so it cannot clean up a later test nearby.
        helper.setBlock(pondPos, Blocks.AIR);
        helper.succeed();
    }

    @GameTest(template = "empty", skyAccess = true, batch = "environment_tailings", timeoutTicks = 200)
    public static void tailingsThrownInWaterFoulItButAPondKeepsThemForRedressing(GameTestHelper helper) {
        // Rain washes waste water downstream; the world is fresh each run, so pin the weather.
        helper.getLevel().setWeatherParameters(24000, 0, false, false);
        ServerLevel level = helper.getLevel();
        BlockPos pool = p(helper, 1, 2, 1);
        BlockPos pondPos = p(helper, 3, 1, 3);
        ChunkPos home = reset(helper);
        helper.setBlock(pool.below(), Blocks.GLASS);
        for (Direction side : Direction.Plane.HORIZONTAL) helper.setBlock(pool.relative(side), Blocks.GLASS);
        helper.setBlock(pool, Blocks.WATER);
        helper.setBlock(pondPos, EnvironmentModule.TAILINGS_POND.get());
        PondBlockEntity pond = helper.getBlockEntity(pondPos);
        FakePlayer player = player(helper);

        // into the pond: nothing reaches the water
        ItemStack rest = use(helper, player, tailings(4), pondPos);
        helper.assertTrue(rest.isEmpty() && pond.tailingsCount() == 4, "The pond takes the tailings");
        near(helper, 0, total(level, home).wastewater(), 1e-9, "Tailings in a pond foul nothing");
        use(helper, player, ItemStack.EMPTY, pondPos);
        helper.assertTrue(pond.tailingsCount() == 4 && player.getInventory().isEmpty(), "They have to settle first");
        for (int i = 0; i < PollutionRules.TAILINGS_SETTLE_SECONDS; i++) pond.stepSecond();
        helper.assertTrue(pond.settled(), "Two minutes to settle");
        use(helper, player, ItemStack.EMPTY, pondPos);
        ItemStack back = ItemStack.EMPTY;
        for (ItemStack stack : player.getInventory().items) {
            if (stack.is(DressingModule.TAILINGS.get())) back = stack;
        }
        helper.assertTrue(back.getCount() == 4 && pond.tailingsCount() == 0, "Four in, four out: " + back);
        near(helper, 1, Compositions.of(back).amountOf(DressingSubstances.CHALCOPYRITE), 1e-6, "The mineral is still in them");
        helper.assertTrue(Grains.feed(back).tailings() && Grains.isMaterial(back), "and they can go through the dressing plant again");
        helper.assertTrue(pond.addTailings(tailings(64)) == 64 && pond.addTailings(tailings(1)) == 0, "A pond holds 64");
        pond.takeTailings(true);

        // into the river: washed away, and the water pays for it
        ItemStack thrown = tailings(4);
        double expected = EnvironmentEvents.tailingsUnits(thrown);
        near(helper, 4 * (0.1 * 10 * 1 + 0.1 * 13), expected, 1e-3, "A tenth of the copper leaches, the rest is mud");
        BlockPos water = helper.absolutePos(pool);
        ItemEntity entity = new ItemEntity(level, water.getX() + 0.5, water.getY() + 0.5, water.getZ() + 0.5, thrown);
        entity.setDeltaMovement(Vec3.ZERO);
        level.addFreshEntity(entity);
        // The pond stands in this chunk and steps by itself whenever gameTime % 20 == 0. The tailings are washed away when
        // the item's own tickCount reaches 20, and block entities tick after entities in the same server tick: if the test
        // happens to throw them in on a tick with gameTime % 20 == 0, the pond has already taken its 0.2 by the time the
        // check below runs (the old intermittent "expected 9.2, got 9.0"). Count what the pond took in the meantime.
        double treatedBefore = pond.treated();
        // The checks below have side effects (the pond steps, the pool is removed), so they must run exactly once:
        // if one fails, report that failure instead of retrying against a changed world.
        RuntimeException[] first = new RuntimeException[1];
        helper.succeedWhen(() -> {
            helper.assertTrue(entity.isRemoved(), "Tailings lying in water are washed away");
            if (first[0] != null) throw first[0];
            try {
            near(helper, expected, total(level, home).wastewater() + pond.treated() - treatedBefore, 1e-6, "and count as waste water");
            helper.assertTrue(Pollution.stored(level, new ChunkPos(water)).wastewater() > PollutionRules.WATER_ONSET
                    && ph(level, water) < 7, "Four portions are enough to foul this chunk");
            // a settling pond clears it slowly, without lime
            ChunkPos pondChunk = new ChunkPos(helper.absolutePos(pondPos));
            double present = Pollution.stored(level, pondChunk).wastewater();
            pond.stepSecond();
            near(helper, present - PollutionRules.settled(present), Pollution.stored(level, pondChunk).wastewater(), 1e-6,
                    "A settling pond takes 0.2 a second");
            helper.setBlock(pool, Blocks.AIR);
            reset(helper);
            } catch (RuntimeException failure) {
                first[0] = failure;
                throw failure;
            }
        });
    }

    /** 赤泥：坝挡着不动；坝太薄先渗后垮，泥一层不少地淌出来，盖掉田。 */
    @GameTest(template = "empty", batch = "env_red_mud", timeoutTicks = 600)
    public static void redMudSeepsThenBreaksItsDamAndDrownsTheField(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        var mud = EnvironmentModule.RED_MUD.get();
        for (BlockPos pos : BlockPos.betweenClosed(0, 1, 0, 8, 5, 8)) {
            boolean rim = pos.getX() == 0 || pos.getX() == 8 || pos.getZ() == 0 || pos.getZ() == 8 || pos.getY() == 1;
            helper.setBlock(pos, rim ? Blocks.OBSIDIAN : Blocks.AIR);
        }
        // A pond two wide and three deep in the corner, behind a wall of earth one block thick.
        for (int y = 2; y <= 4; y++) {
            for (int x = 1; x <= 3; x++) {
                for (int z = 1; z <= 3; z++) {
                    helper.setBlock(new BlockPos(x, y, z), x == 3 || z == 3 ? Blocks.DIRT.defaultBlockState()
                            : mud.defaultBlockState().setValue(com.trtr.environment.RedMudBlock.LAYERS, 4));
                }
            }
        }
        BlockPos field = new BlockPos(5, 1, 2);
        helper.setBlock(field, Blocks.FARMLAND);
        helper.setBlock(field.above(), Blocks.WHEAT);
        BlockPos bottom = helper.absolutePos(new BlockPos(2, 2, 1));
        helper.runAtTickTime(40, () -> {
            helper.assertTrue(helper.getBlockState(new BlockPos(1, 4, 1)).is(mud) && helper.getBlockState(field.above()).is(Blocks.WHEAT), "The dam holds");
            helper.assertTrue(com.trtr.environment.RedMudBlock.inspect(level, bottom) > 0, "but earth one block thick seeps under three blocks of mud");
            for (int look = 0; look < 4 && com.trtr.environment.RedMudBlock.inspect(level, bottom) > 0; look++) { }
            helper.assertTrue(helper.getBlockState(new BlockPos(3, 2, 1)).isAir(), "Left alone, it breaks");
        });
        helper.runAtTickTime(500, () -> {
            int layers = 0;
            for (BlockPos pos : BlockPos.betweenClosed(0, 1, 0, 8, 8, 8)) {
                BlockState state = helper.getBlockState(pos);
                if (state.is(mud)) layers += state.getValue(com.trtr.environment.RedMudBlock.LAYERS);
            }
            helper.assertTrue(layers == 48, "Every layer is still there: " + layers);
            helper.assertTrue(helper.getBlockState(field.above()).is(mud) && helper.getBlockState(field).is(Blocks.DIRT), "The field is under the mud");
            helper.succeed();
        });
    }
}
