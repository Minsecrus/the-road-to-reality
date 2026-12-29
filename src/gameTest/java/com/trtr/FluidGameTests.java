package com.trtr;

import static com.trtr.chem.FluidSubstances.*;

import java.util.List;
import java.util.UUID;

import com.mojang.authlib.GameProfile;
import com.trtr.bronze.BronzeModule;
import com.trtr.bronze.JarItem;
import com.trtr.chem.BronzeSubstances;
import com.trtr.chem.Mixture;
import com.trtr.chem.Solution;
import com.trtr.chem.TRTRSubstances;
import com.trtr.component.Compositions;
import com.trtr.fluid.Atmosphere;
import com.trtr.fluid.FlueBlockEntity;
import com.trtr.fluid.FluidContent;
import com.trtr.fluid.FluidInteractions;
import com.trtr.fluid.FluidItems;
import com.trtr.fluid.FluidModule;
import com.trtr.fluid.GasHolderBlockEntity;
import com.trtr.fluid.PumpBlock;
import com.trtr.fluid.PumpBlockEntity;
import com.trtr.fluid.SensorBlock;
import com.trtr.fluid.ValveBlock;
import com.trtr.fluid.VesselBlockEntity;
import com.trtr.fluid.VesselBlockItem;
import com.trtr.fluid.VesselKind;
import com.trtr.process.Brines;
import com.trtr.process.Corrosion;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.item.ItemEntity;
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

/** 流体模块的接线测试（docs/018「流体」「气体」「自动化」）。数值规则由 JUnit 覆盖。 */
@GameTestHolder(TRTR.MODID)
@PrefixGameTestTemplate(false)
public class FluidGameTests {
    private static FakePlayer player(GameTestHelper helper) {
        FakePlayer player = new FakePlayer(helper.getLevel(), new GameProfile(UUID.randomUUID(), "fluid-test"));
        player.setGameMode(GameType.SURVIVAL);
        player.getInventory().selected = 8; // keep the hand apart from where picked-up items land
        Vec3 origin = Vec3.atCenterOf(helper.absolutePos(new BlockPos(4, 3, 4)));
        player.setPos(origin.x, origin.y, origin.z);
        return player;
    }

    /** Use the main-hand item (or an empty hand) on the block at pos; returns what is in the hand afterwards. */
    private static ItemStack use(GameTestHelper helper, FakePlayer player, ItemStack held, BlockPos pos) {
        player.setItemInHand(InteractionHand.MAIN_HAND, held);
        BlockPos absolute = helper.absolutePos(pos);
        BlockHitResult hit = new BlockHitResult(Vec3.atCenterOf(absolute), Direction.UP, absolute, false);
        BlockState state = helper.getBlockState(pos);
        var result = state.useItemOn(held, helper.getLevel(), player, InteractionHand.MAIN_HAND, hit);
        if (result == net.minecraft.world.ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION) {
            state.useWithoutItem(helper.getLevel(), player, hit);
        }
        return player.getMainHandItem();
    }

    private static ItemStack found(FakePlayer player, net.minecraft.world.item.Item item) {
        for (ItemStack stack : player.getInventory().items) {
            if (stack.is(item)) {
                ItemStack copy = stack.copy();
                stack.setCount(0);
                return copy;
            }
        }
        return ItemStack.EMPTY;
    }

    private static VesselBlockEntity vessel(GameTestHelper helper, BlockPos pos, VesselKind kind) {
        helper.setBlock(pos, FluidModule.block(kind));
        return helper.getBlockEntity(pos);
    }

    private static void run(VesselBlockEntity vessel, int seconds) {
        for (int i = 0; i < seconds; i++) vessel.stepSecond();
    }

    private static void near(GameTestHelper helper, double expected, double actual, double tolerance, String what) {
        helper.assertTrue(Math.abs(expected - actual) <= tolerance, what + ": expected " + expected + ", got " + actual);
    }

    @GameTest(template = "empty")
    public static void liquidRunsDownhillThroughAPipeOnceTheValveIsOpen(GameTestHelper helper) {
        BlockPos high = new BlockPos(2, 3, 2);
        BlockPos valvePos = new BlockPos(4, 3, 2);
        VesselBlockEntity barrel = vessel(helper, high, VesselKind.LARGE_BARREL);
        helper.setBlock(new BlockPos(3, 3, 2), FluidModule.CERAMIC_PIPE.get());
        helper.setBlock(valvePos, FluidModule.VALVE.get());
        helper.setBlock(new BlockPos(5, 3, 2), FluidModule.CERAMIC_PIPE.get());
        VesselBlockEntity vat = vessel(helper, new BlockPos(5, 2, 2), VesselKind.STONEWARE_VAT);
        barrel.fill(Brines.seaWater(2000));
        double total = barrel.volumeMb();

        run(barrel, 3);
        helper.assertTrue(vat.volumeMb() == 0, "A closed valve must hold the liquid back");
        FakePlayer player = player(helper);
        use(helper, player, ItemStack.EMPTY, valvePos);
        helper.assertTrue(helper.getBlockState(valvePos).getValue(ValveBlock.OPEN), "Right-clicking the valve must open it");
        run(barrel, 3);
        near(helper, 300, vat.volumeMb(), 1e-6, "A ceramic pipe carries 100 mB a second");
        near(helper, total, barrel.volumeMb() + vat.volumeMb(), 1e-6, "Nothing may be lost or duplicated in the pipe");
        near(helper, 0.6 * 2 * 300 / total, vat.solution().solutes().amountOf(SODIUM_CHLORIDE), 1e-6, "The salt travels with the water");
        run(vat, 3);
        near(helper, 300, vat.volumeMb(), 1e-6, "Liquid must not run back uphill");

        // a level trough carries less, and a trough cannot climb
        VesselBlockEntity bucket = vessel(helper, new BlockPos(2, 2, 6), VesselKind.WOODEN_BUCKET);
        helper.setBlock(new BlockPos(3, 2, 6), FluidModule.WOODEN_TROUGH.get());
        VesselBlockEntity low = vessel(helper, new BlockPos(3, 1, 6), VesselKind.WOODEN_BUCKET);
        bucket.fill(Solution.water(1000));
        run(bucket, 2);
        near(helper, 100, low.volumeMb(), 1e-6, "A wooden trough carries 50 mB a second");
        helper.setBlock(new BlockPos(3, 2, 6), Blocks.AIR);
        VesselBlockEntity far = vessel(helper, new BlockPos(4, 1, 6), VesselKind.WOODEN_BUCKET);
        helper.setBlock(new BlockPos(2, 3, 6), FluidModule.WOODEN_TROUGH.get());
        helper.setBlock(new BlockPos(3, 3, 6), FluidModule.WOODEN_TROUGH.get());
        helper.setBlock(new BlockPos(4, 3, 6), FluidModule.WOODEN_TROUGH.get());
        helper.setBlock(new BlockPos(4, 2, 6), FluidModule.WOODEN_TROUGH.get());
        run(bucket, 2);
        helper.assertTrue(far.volumeMb() == 0, "A trough cannot carry liquid upwards out of a vessel");
        helper.setBlock(new BlockPos(2, 3, 6), FluidModule.CERAMIC_PIPE.get());
        run(bucket, 2);
        near(helper, 100, far.volumeMb(), 1e-6, "A closed pipe can siphon over the rim; the troughs beyond limit it to 50 mB a second");
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void pumpLiftsLiquidWhenPoweredAndAsksForMechanicalPower(GameTestHelper helper) {
        VesselBlockEntity low = vessel(helper, new BlockPos(2, 1, 2), VesselKind.WOODEN_BUCKET);
        BlockPos pumpPos = new BlockPos(2, 2, 2);
        helper.setBlock(pumpPos, FluidModule.PUMP.get().defaultBlockState().setValue(PumpBlock.FACING, Direction.UP));
        VesselBlockEntity high = vessel(helper, new BlockPos(2, 3, 2), VesselKind.STONEWARE_VAT);
        PumpBlockEntity pump = helper.getBlockEntity(pumpPos);
        low.fill(Solution.water(1000));

        run(low, 2);
        helper.assertTrue(high.volumeMb() == 0, "An idle pump must not pass liquid");
        pump.supplied(0.5);
        run(low, 1);
        near(helper, 50, high.volumeMb(), 1e-6, "At half power the pump moves half its 100 mB a second");
        pump.supplied(0.2);
        run(low, 1);
        near(helper, 50, high.volumeMb(), 1e-6, "Below 30% the pump stalls");
        near(helper, 200, pump.requestedWatts(), 1e-9, "200 W for each 8 blocks of head");
        near(helper, 600, PumpBlockEntity.wattsFor(20), 1e-9, "20 blocks of head is three stages");
        helper.setBlock(new BlockPos(3, 2, 2), Blocks.REDSTONE_BLOCK);
        run(low, 2);
        near(helper, 250, high.volumeMb(), 1e-6, "A redstone signal drives the pump at full speed");
        near(helper, 1000, low.volumeMb() + high.volumeMb(), 1e-6, "The pump must conserve the liquid");
        run(high, 2);
        near(helper, 250, high.volumeMb(), 1e-6, "A pump only works in the direction it faces");
        helper.succeed();
    }

    @GameTest(template = "empty", skyAccess = true)
    public static void seaWaterDriesInTheSunToGypsumThenSaltLeavingBittern(GameTestHelper helper) {
        BlockPos pos = new BlockPos(4, 2, 4);
        VesselBlockEntity pan = vessel(helper, pos, VesselKind.EVAPORATING_PAN);
        helper.setDayTime(6000);
        helper.getLevel().updateSkyBrightness();
        helper.assertTrue(pan.sunlit(), "An open pan at noon must be in the sun");
        pan.fill(Brines.seaWater(900));
        FakePlayer player = player(helper);

        run(pan, 200);
        near(helper, 500, pan.solution().waterMb(), 1.0, "The sun takes 2 mB a second");
        run(pan, 200); // down to a ninth: nearly all the gypsum is out, the salt is about to start
        use(helper, player, ItemStack.EMPTY, pos);
        Mixture first = Compositions.of(found(player, FluidModule.CRYSTALS.get()));
        helper.assertTrue(first.amountOf(GYPSUM) > 0 && first.amountOf(SODIUM_CHLORIDE) == 0, "Gypsum comes out before the salt: " + first.asMap());

        run(pan, 400);
        use(helper, player, ItemStack.EMPTY, pos);
        ItemStack crystals = found(player, FluidModule.CRYSTALS.get());
        Mixture salt = Compositions.of(crystals);
        near(helper, 0.491, salt.amountOf(SODIUM_CHLORIDE), 0.006, "About nine tenths of the salt crystallises");
        helper.assertTrue(salt.purityOf(SODIUM_CHLORIDE) > 0.99, "The salt crop must be nearly pure: " + salt.asMap());
        helper.assertTrue(salt.amountOf(MAGNESIUM_CHLORIDE) == 0, "Magnesium must stay in the bittern");
        near(helper, 0.045, pan.solution().solutes().amountOf(MAGNESIUM_CHLORIDE), 1e-6, "The bittern keeps the magnesium chloride");
        double bittern = pan.solution().waterMb();
        helper.assertTrue(bittern > 5 && bittern < 12, "A few mB of bittern must be left, got " + bittern);
        run(pan, 30);
        near(helper, bittern, pan.solution().waterMb(), 1e-6, "Bittern does not dry in the sun");
        near(helper, 0.54, salt.amountOf(SODIUM_CHLORIDE) + pan.solution().solutes().amountOf(SODIUM_CHLORIDE), 0.002, "Salt is conserved");
        helper.assertTrue(pan.sediment().isEmpty(), "Scraping must empty the pan floor");
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void woodAshIsLeachedAndBoiledDownToPotash(GameTestHelper helper) {
        BlockPos tankPos = new BlockPos(2, 2, 2);
        BlockPos panPos = new BlockPos(5, 2, 5);
        VesselBlockEntity tank = vessel(helper, tankPos, VesselKind.LEACHING_TANK);
        helper.setBlock(panPos.below(), Blocks.CAMPFIRE);
        VesselBlockEntity pan = vessel(helper, panPos, VesselKind.EVAPORATING_PAN);
        FakePlayer player = player(helper);

        ItemStack emptied = use(helper, player, new ItemStack(Items.WATER_BUCKET), tankPos);
        helper.assertTrue(emptied.is(Items.BUCKET), "Pouring a water bucket in must hand back the bucket");
        near(helper, 1000, tank.volumeMb(), 1e-6, "A bucket is 1000 mB");
        ItemStack ash = new ItemStack(FluidModule.HEARTH_ASH.get(), 4);
        for (int i = 0; i < 4; i++) ash = use(helper, player, ash, tankPos);
        helper.assertTrue(ash.isEmpty(), "Each use must throw in one portion of ash");
        run(tank, 1);
        near(helper, 1.2, tank.solution().solutes().amountOf(POTASSIUM_CARBONATE), 1e-6, "Four portions of ash hold 1.2 mol of potash");
        near(helper, 4.8, tank.sediment().amountOf(TRTRSubstances.CALCIUM_CARBONATE), 1e-6, "The chalk stays behind");
        helper.assertTrue(tank.sediment().amountOf(POTASSIUM_CARBONATE) == 0, "All the potash must be in the liquor");

        ItemStack bucket = use(helper, player, new ItemStack(FluidModule.item(VesselKind.WOODEN_BUCKET)), tankPos);
        double carried = FluidItems.content(bucket).solutes().amountOf(POTASSIUM_CARBONATE);
        near(helper, 1000, FluidItems.content(bucket).volumeMb(), 0.1, "The bucket takes 1000 mB");
        near(helper, 1.2, carried + tank.solution().solutes().amountOf(POTASSIUM_CARBONATE), 0.002, "Scooping must not create or lose potash");
        bucket = use(helper, player, bucket, panPos);
        helper.assertTrue(FluidItems.content(bucket).isEmpty(), "The bucket must be empty after pouring");
        helper.assertTrue(!bucket.has(FluidModule.FLUID.get()), "An emptied bucket must lose its fluid component");

        run(pan, 120);
        helper.assertTrue(pan.solution().isEmpty(), "A pan over a fire boils dry, left " + pan.solution());
        use(helper, player, ItemStack.EMPTY, panPos);
        Mixture potash = Compositions.of(found(player, FluidModule.CRYSTALS.get()));
        near(helper, carried, potash.amountOf(POTASSIUM_CARBONATE), 0.002, "All the potash in the pan must crystallise");
        near(helper, 1.0, potash.purityOf(POTASSIUM_CARBONATE), 1e-9, "Leached potash is free of chalk and sand");
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void saltpetreIsPurifiedByRecrystallisation(GameTestHelper helper) {
        BlockPos vatPos = new BlockPos(3, 2, 3);
        BlockPos pondPos = new BlockPos(4, 1, 3);
        helper.setBlock(vatPos.below(), Blocks.CAMPFIRE);
        VesselBlockEntity vat = vessel(helper, vatPos, VesselKind.STONEWARE_VAT);
        BlockPos valvePos = new BlockPos(4, 2, 3);
        helper.setBlock(valvePos, FluidModule.VALVE.get());
        VesselBlockEntity pond = vessel(helper, pondPos, VesselKind.CRYSTALLISING_POND);
        FakePlayer player = player(helper);

        vat.fill(Solution.water(420));
        run(vat, 10);
        near(helper, 373, vat.solution().temperatureK(), 1e-6, "Water over a fire heats to the boil");
        Mixture crude = Mixture.of(293, POTASSIUM_NITRATE, 10).plus(SODIUM_CHLORIDE, 1).plus(TRTRSubstances.SILICA, 0.5);
        use(helper, player, FluidItems.crystals(crude), vatPos);
        run(vat, 1);
        near(helper, 10, vat.solution().solutes().amountOf(POTASSIUM_NITRATE), 1e-6, "Hot water takes all the nitre");
        near(helper, 0.5, vat.sediment().amountOf(TRTRSubstances.SILICA), 1e-6, "Grit stays on the bottom");

        use(helper, player, ItemStack.EMPTY, valvePos);
        use(helper, player, ItemStack.EMPTY, vatPos); // rakes the grit out
        found(player, FluidModule.CRYSTALS.get());
        run(vat, 40);
        helper.assertTrue(vat.solution().isEmpty(), "The hot liquor must all run down into the pond");
        near(helper, 10, pond.solution().solutes().amountOf(POTASSIUM_NITRATE), 1e-6, "The pond receives all the nitre");
        helper.assertTrue(pond.sediment().isEmpty(), "Nothing crystallises while the liquor is hot");

        run(pond, 150);
        helper.assertTrue(pond.solution().temperatureK() <= 293.001, "The pond must have cooled");
        use(helper, player, ItemStack.EMPTY, pondPos);
        Mixture crystals = Compositions.of(found(player, FluidModule.CRYSTALS.get()));
        near(helper, 8.5, crystals.amountOf(POTASSIUM_NITRATE), 0.002, "One recrystallisation keeps 85% of the product");
        near(helper, 0.2, crystals.amountOf(SODIUM_CHLORIDE), 0.002, "and 20% of the soluble impurity");
        helper.assertTrue(crystals.purityOf(POTASSIUM_NITRATE) > 0.97 && crude.purityOf(POTASSIUM_NITRATE) < 0.88,
                "Purity must rise from 87% to 97.7%");
        near(helper, 1.5, pond.solution().solutes().amountOf(POTASSIUM_NITRATE), 1e-6, "The mother liquor keeps the other 15%");
        run(pond, 30);
        helper.assertTrue(pond.sediment().isEmpty(), "One batch gives one crop");
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void acidEatsAnIronTankButNotAGlazedVat(GameTestHelper helper) {
        VesselBlockEntity iron = vessel(helper, new BlockPos(2, 2, 2), VesselKind.IRON_TANK);
        VesselBlockEntity glazed = vessel(helper, new BlockPos(5, 2, 5), VesselKind.STONEWARE_VAT);
        Solution acid = Solution.of(2000, SULFURIC_ACID, 2);
        iron.fill(acid);
        glazed.fill(acid);

        run(iron, 60);
        run(glazed, 60);
        helper.assertTrue(iron.integrity() == Corrosion.FULL_INTEGRITY - 20, "A minute of acid must cost the iron tank 20 points, has " + iron.integrity());
        near(helper, 1.0, iron.solution().solutes().amountOf(FERROUS_SULFATE), 1e-6, "The acid must pick up green vitriol from the wall");
        near(helper, 1.0, iron.solution().solutes().amountOf(SULFURIC_ACID), 1e-6, "and lose the acid that dissolved it");
        helper.assertTrue(glazed.integrity() == Corrosion.FULL_INTEGRITY, "Glazed stoneware must not corrode");
        helper.assertTrue(glazed.solution().solutes().amountOf(FERROUS_SULFATE) == 0, "Acid kept in stoneware stays clean");
        near(helper, 2.0, glazed.solution().solutes().amountOf(SULFURIC_ACID), 1e-6, "and keeps its strength");

        for (int i = 0; i < 4; i++) {
            iron.setSolution(acid); // fresh acid each minute: the old charge is spent on the wall
            iron.corrodeMinute();
        }
        helper.assertTrue(iron.integrity() == 0, "Five minutes eat the tank through");
        double before = iron.volumeMb();
        run(iron, 1);
        near(helper, before - VesselBlockEntity.LEAK_MB, iron.volumeMb(), 1e-6, "A pierced tank leaks");
        helper.assertTrue(iron.fill(Solution.water(100)) == 0, "A pierced tank holds nothing new");

        // concentrated acid is the other way round: iron holds it; and water must not be poured into it
        VesselBlockEntity second = vessel(helper, new BlockPos(2, 2, 5), VesselKind.IRON_TANK);
        second.fill(Solution.of(0, SULFURIC_ACID, 10));
        second.corrodeMinute();
        helper.assertTrue(second.integrity() == Corrosion.FULL_INTEGRITY, "Iron holds concentrated sulfuric acid");
        second.fill(Solution.water(100));
        helper.assertTrue(second.solution().temperatureK() > 303, "Water into concentrated acid must heat up");

        // the same goes for pipes: dilute acid eats through cast iron, stoneware carries it
        BlockPos pipePos = new BlockPos(6, 3, 2);
        VesselBlockEntity upper = vessel(helper, new BlockPos(5, 3, 2), VesselKind.STONEWARE_VAT);
        VesselBlockEntity lower = vessel(helper, new BlockPos(6, 2, 2), VesselKind.STONEWARE_VAT);
        helper.setBlock(pipePos, FluidModule.CAST_IRON_PIPE.get());
        upper.fill(acid);
        double full = upper.volumeMb();
        run(upper, 1);
        helper.assertTrue(helper.getBlockState(pipePos).isAir(), "Dilute sulfuric acid must burst a cast iron pipe");
        helper.assertTrue(lower.volumeMb() == 0, "What was in the pipe is spilt, not delivered");
        near(helper, full - 300, upper.volumeMb(), 1e-6, "One second's flow is lost");
        helper.setBlock(pipePos, FluidModule.CERAMIC_PIPE.get());
        run(upper, 1);
        near(helper, 100, lower.volumeMb(), 1e-6, "A ceramic pipe carries the acid");

        // a wooden bucket does not belong on a fire
        helper.setBlock(new BlockPos(2, 1, 6), Blocks.CAMPFIRE);
        VesselBlockEntity scorched = vessel(helper, new BlockPos(2, 2, 6), VesselKind.WOODEN_BUCKET);
        scorched.fill(Solution.water(500));
        run(scorched, 10);
        helper.assertTrue(scorched.integrity() < Corrosion.FULL_INTEGRITY, "Boiling water is hotter than wood can stand");
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void stillSeparatesByBoilingPoint(GameTestHelper helper) {
        BlockPos retortPos = new BlockPos(3, 2, 3);
        helper.setBlock(retortPos.below(), Blocks.CAMPFIRE);
        VesselBlockEntity retort = vessel(helper, retortPos, VesselKind.RETORT);
        helper.setBlock(new BlockPos(4, 2, 3), FluidModule.CONDENSER.get());
        VesselBlockEntity receiver = vessel(helper, new BlockPos(4, 1, 3), VesselKind.STONEWARE_VAT);
        retort.fill(Solution.of(180, NITRIC_ACID, 1).plusSolute(SULFURIC_ACID, 1).plusSolute(SODIUM_CHLORIDE, 0.2));

        int guard = 0;
        while (retort.solution().solutes().amountOf(NITRIC_ACID) > 0 && guard++ < 50) retort.stepSecond();
        near(helper, 1, receiver.solution().solutes().amountOf(NITRIC_ACID), 1e-6, "Nitric acid boils lowest and comes over first");
        helper.assertTrue(receiver.solution().waterMb() < 1e-6, "No water comes over before the nitric acid is gone");
        near(helper, 180, retort.solution().waterMb(), 1e-6, "The water is still in the retort");

        while (retort.solution().waterMb() > 0 && guard++ < 100) retort.stepSecond();
        near(helper, 180, receiver.solution().waterMb(), 1e-6, "Then the water");
        helper.assertTrue(receiver.solution().solutes().amountOf(SULFURIC_ACID) == 0, "Sulfuric acid has not come over yet");
        near(helper, 1, retort.solution().solutes().amountOf(SULFURIC_ACID), 1e-6, "Oil of vitriol stays in the retort");
        helper.assertTrue(retort.solution().isConcentratedSulfuric(), "and is now concentrated");
        near(helper, 0.2, retort.solution().solutes().amountOf(SODIUM_CHLORIDE) + retort.sediment().amountOf(SODIUM_CHLORIDE), 1e-6,
                "Salt never distils");

        // without a condenser the vapour is simply lost
        helper.setBlock(new BlockPos(4, 2, 3), Blocks.AIR);
        double collected = receiver.volumeMb();
        run(retort, 10);
        near(helper, collected, receiver.volumeMb(), 1e-6, "No condenser, no distillate");
        helper.assertTrue(retort.solution().solutes().amountOf(SULFURIC_ACID) < 1, "A campfire is hot enough to boil the acid away");
        helper.succeed();
    }

    @GameTest(template = "empty", skyAccess = true)
    public static void gasStaysInASealedRoomAndDispersesInOpenAir(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        for (int x = 1; x <= 5; x++) {
            for (int y = 1; y <= 4; y++) {
                for (int z = 1; z <= 5; z++) {
                    boolean wall = x == 1 || x == 5 || y == 1 || y == 4 || z == 1 || z == 5;
                    helper.setBlock(new BlockPos(x, y, z), wall ? Blocks.STONE : Blocks.AIR);
                }
            }
        }
        BlockPos floor = helper.absolutePos(new BlockPos(3, 2, 3));
        BlockPos head = floor.above();
        BlockPos outside = helper.absolutePos(new BlockPos(7, 4, 7));
        helper.assertTrue(Atmosphere.isEnclosed(level, floor), "A stone box is a sealed room");
        helper.assertTrue(!Atmosphere.isEnclosed(level, outside), "Under the open sky is not");

        Atmosphere.release(level, floor, TRTRSubstances.CARBON_MONOXIDE, 1.8);
        near(helper, 0.1, Atmosphere.concentration(level, floor, TRTRSubstances.CARBON_MONOXIDE), 1e-9, "1.8 mol in 18 blocks of room");
        near(helper, 0.1, Atmosphere.concentration(level, head, TRTRSubstances.CARBON_MONOXIDE), 1e-9, "A light gas spreads evenly");
        FakePlayer victim = player(helper);
        victim.setPos(floor.getX() + 0.5, floor.getY(), floor.getZ() + 0.5);
        helper.assertTrue(Atmosphere.afflict(level, victim) == 2, "0.1 mol of CO a block is past the harmful level");
        helper.assertTrue(victim.hasEffect(net.minecraft.world.effect.MobEffects.DARKNESS), "Carbon monoxide dims the sight, with no other warning");
        victim.setPos(outside.getX() + 0.5, outside.getY(), outside.getZ() + 0.5);
        helper.assertTrue(Atmosphere.afflict(level, victim) == 0, "Outside the room the air is clean");
        Atmosphere.release(level, head, CHLORINE, 1.8);
        double low = Atmosphere.concentration(level, floor, CHLORINE);
        double high = Atmosphere.concentration(level, head, CHLORINE);
        near(helper, 2 * high, low, 1e-9, "Chlorine settles: twice as much at the floor");
        near(helper, 1.8, 9 * (low + high), 1e-9, "The chlorine in the room is conserved");
        near(helper, 0, Atmosphere.concentration(level, outside, CHLORINE), 1e-12, "Nothing leaks through the walls");

        Atmosphere.release(level, outside, TRTRSubstances.CARBON_MONOXIDE, 2.0);
        double plume = Atmosphere.concentration(level, outside, TRTRSubstances.CARBON_MONOXIDE);
        helper.assertTrue(plume > 0 && plume < 0.1 / 10, "Open air dilutes the same gas far more: " + plume);
        near(helper, 0, Atmosphere.concentration(level, outside.offset(0, 6, 0), TRTRSubstances.CARBON_MONOXIDE), 1e-12,
                "A plume reaches only four blocks");
        for (int i = 0; i < 40; i++) Atmosphere.step(level);
        near(helper, 0, Atmosphere.concentration(level, outside, TRTRSubstances.CARBON_MONOXIDE), 1e-12, "The plume blows away");
        near(helper, 0.1, Atmosphere.concentration(level, floor, TRTRSubstances.CARBON_MONOXIDE), 1e-9, "The sealed room keeps its gas");

        // knock a hole in the roof: the room is open now and the gas escapes
        helper.setBlock(new BlockPos(3, 4, 3), Blocks.AIR);
        Atmosphere.rescan(level);
        helper.assertTrue(!Atmosphere.inSealedPocket(level, floor), "A room with a hole is no longer sealed");
        for (int i = 0; i < 40; i++) Atmosphere.step(level);
        near(helper, 0, Atmosphere.concentration(level, floor, TRTRSubstances.CARBON_MONOXIDE), 1e-12, "The gas must have escaped");
        helper.assertTrue(level.getGameRules().getBoolean(FluidModule.RULE_GAS_HAZARDS), "trtrGasHazards defaults to true");
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void absorptionTowerTakesFortyPercentPerSegment(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        VesselBlockEntity bottom = vessel(helper, new BlockPos(3, 1, 3), VesselKind.ABSORPTION_TOWER);
        VesselBlockEntity middle = vessel(helper, new BlockPos(3, 2, 3), VesselKind.ABSORPTION_TOWER);
        VesselBlockEntity top = vessel(helper, new BlockPos(3, 3, 3), VesselKind.ABSORPTION_TOWER);
        helper.setBlock(new BlockPos(4, 1, 3), FluidModule.GAS_PIPE.get());
        helper.setBlock(new BlockPos(5, 1, 3), FluidModule.GAS_PIPE.get());
        helper.assertTrue(bottom.towerHeight() == 3, "Three segments stacked");

        // spray poured in at the top trickles down
        top.fill(Solution.water(200));
        run(top, 2);
        run(middle, 2);
        near(helper, 200, bottom.volumeMb(), 1e-6, "The spray must reach the bottom segment");
        bottom.fill(Solution.water(800));

        BlockPos source = helper.absolutePos(new BlockPos(6, 1, 3));
        Atmosphere.release(level, source, Mixture.of(293, HYDROCHLORIC_ACID, 1).plus(NITROGEN, 2));
        near(helper, 1, bottom.gas().amountOf(HYDROCHLORIC_ACID), 1e-9, "Gas released at the pipe's end must arrive in the tower");
        run(bottom, 1);
        near(helper, 1 - 0.6 * 0.6 * 0.6, bottom.solution().solutes().amountOf(HYDROCHLORIC_ACID), 1e-9, "Three segments absorb 78.4%");
        helper.assertTrue(bottom.gas().isEmpty(), "The batch has passed through");
        helper.assertTrue(bottom.solution().pH() < 1, "The spray is hydrochloric acid now");
        BlockPos above = helper.absolutePos(new BlockPos(3, 4, 3));
        double room = Atmosphere.concentration(level, above, HYDROCHLORIC_ACID);
        helper.assertTrue(room > 0, "The unabsorbed tail gas leaves at the top of the tower");
        near(helper, 2 * room / 0.216, Atmosphere.concentration(level, above, NITROGEN), 1e-9, "Nitrogen passes through untouched");

        // a dry tower absorbs nothing
        VesselBlockEntity dry = vessel(helper, new BlockPos(6, 2, 6), VesselKind.ABSORPTION_TOWER);
        dry.acceptGas(Mixture.of(293, HYDROCHLORIC_ACID, 1));
        run(dry, 1);
        helper.assertTrue(dry.solution().isEmpty() && dry.gas().isEmpty(), "Without spray the gas goes straight through");
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void fluesCatchSublimatesHoldersStoreGasChimneysCarryTheRestUp(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        BlockPos first = new BlockPos(3, 1, 6);
        BlockPos second = new BlockPos(4, 1, 6);
        BlockPos holderPos = new BlockPos(4, 1, 7);
        helper.setBlock(first, FluidModule.FLUE.get());
        helper.setBlock(second, FluidModule.FLUE.get());
        helper.setBlock(holderPos, FluidModule.GAS_HOLDER.get());
        helper.setBlock(new BlockPos(4, 2, 6), FluidModule.CHIMNEY.get());
        helper.setBlock(new BlockPos(4, 3, 6), FluidModule.CHIMNEY.get());
        BlockPos sensorPos = new BlockPos(4, 2, 7);
        helper.setBlock(sensorPos, FluidModule.PRESSURE_SWITCH.get().defaultBlockState().setValue(SensorBlock.FACING, Direction.DOWN));
        FlueBlockEntity flue1 = helper.getBlockEntity(first);
        FlueBlockEntity flue2 = helper.getBlockEntity(second);
        GasHolderBlockEntity holder = helper.getBlockEntity(holderPos);

        Mixture smoke = Mixture.of(293, BronzeSubstances.ARSENIC_TRIOXIDE, 1).plus(TRTRSubstances.SULFUR_DIOXIDE, 50);
        Atmosphere.release(level, helper.absolutePos(new BlockPos(2, 1, 6)), smoke);
        near(helper, 0.25, flue1.deposit().amountOf(BronzeSubstances.ARSENIC_TRIOXIDE), 1e-9, "Each flue block catches a quarter of the fume");
        near(helper, 0.1875, flue2.deposit().amountOf(BronzeSubstances.ARSENIC_TRIOXIDE), 1e-9, "and a quarter of what is left");
        helper.assertTrue(flue1.deposit().amountOf(TRTRSubstances.SULFUR_DIOXIDE) == 0, "Gas does not settle in a flue");
        near(helper, 40, holder.gas().totalMoles(), 1e-9, "A gas holder block takes 40 mol at one atmosphere");
        near(helper, 1.0, holder.contents().pressureAtm(), 1e-9, "and is then at one atmosphere");
        BlockPos chimneyTop = helper.absolutePos(new BlockPos(4, 4, 6));
        helper.assertTrue(Atmosphere.concentration(level, chimneyTop, TRTRSubstances.SULFUR_DIOXIDE) > 0, "The rest leaves by the chimney");

        SensorBlock sensor = FluidModule.PRESSURE_SWITCH.get();
        BlockState state = helper.getBlockState(sensorPos);
        helper.assertTrue(sensor.read(level, helper.absolutePos(sensorPos), state) == 15, "A full holder reads 15 on the pressure switch");
        helper.assertTrue(SensorBlock.pressureSignal(0.5) == 8 && SensorBlock.pressureSignal(0) == 0, "Pressure maps linearly to signal");

        FakePlayer player = player(helper);
        use(helper, player, ItemStack.EMPTY, first);
        Mixture dust = Compositions.of(found(player, FluidModule.CRYSTALS.get()));
        near(helper, 0.25, dust.amountOf(BronzeSubstances.ARSENIC_TRIOXIDE), 1e-3, "Sweeping the flue recovers the white arsenic");
        helper.assertTrue(flue1.deposit().isEmpty(), "A swept flue is empty");

        helper.setBlock(new BlockPos(5, 1, 7), Blocks.REDSTONE_BLOCK);
        holder.stepSecond();
        near(helper, 38, holder.gas().totalMoles(), 1e-9, "A powered holder lets out 2 mol a second");
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void floatAndHydrometerSwitchesDriveARedstoneValve(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        BlockPos vatPos = new BlockPos(3, 2, 3);
        VesselBlockEntity vat = vessel(helper, vatPos, VesselKind.STONEWARE_VAT);
        BlockPos floatPos = new BlockPos(4, 2, 3);
        BlockPos valvePos = new BlockPos(5, 2, 3);
        BlockPos hydroPos = new BlockPos(3, 2, 4);
        helper.setBlock(floatPos, FluidModule.FLOAT_SWITCH.get().defaultBlockState().setValue(SensorBlock.FACING, Direction.WEST));
        helper.setBlock(hydroPos, FluidModule.HYDROMETER_SWITCH.get().defaultBlockState().setValue(SensorBlock.FACING, Direction.NORTH));
        helper.setBlock(valvePos, FluidModule.REDSTONE_VALVE.get());
        helper.assertTrue(!helper.getBlockState(valvePos).getValue(ValveBlock.OPEN), "A redstone valve is shut without a signal");

        vat.fill(Solution.water(2000));
        helper.getBlockState(floatPos).tick(level, helper.absolutePos(floatPos), level.getRandom());
        helper.getBlockState(hydroPos).tick(level, helper.absolutePos(hydroPos), level.getRandom());
        helper.assertTrue(helper.getBlockState(floatPos).getValue(SensorBlock.POWER) == 8, "Half full reads 8, got "
                + helper.getBlockState(floatPos).getValue(SensorBlock.POWER));
        helper.assertTrue(helper.getBlockState(hydroPos).getValue(SensorBlock.POWER) == 0, "Plain water reads 0 on the hydrometer");
        helper.assertTrue(helper.getBlockState(valvePos).getValue(ValveBlock.OPEN), "The float switch must open the valve");

        vat.drain(1e9);
        helper.getBlockState(floatPos).tick(level, helper.absolutePos(floatPos), level.getRandom());
        helper.assertTrue(helper.getBlockState(floatPos).getValue(SensorBlock.POWER) == 0, "Empty reads 0");
        helper.assertTrue(!helper.getBlockState(valvePos).getValue(ValveBlock.OPEN), "and the valve shuts again");

        vat.fill(Solution.of(0, SULFURIC_ACID, 5));
        helper.getBlockState(hydroPos).tick(level, helper.absolutePos(hydroPos), level.getRandom());
        helper.assertTrue(helper.getBlockState(hydroPos).getValue(SensorBlock.POWER) == 12, "Oil of vitriol (1.83) reads 12");
        helper.assertTrue(SensorBlock.densitySignal(1.165) == 2 && SensorBlock.levelSignal(1, 4000) == 1, "Brine reads 2; any liquid at least 1");
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void jarsAndBucketsKeepTheirContentsWhenPlacedAndBroken(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        FakePlayer player = player(helper);
        BlockPos jarPos = new BlockPos(3, 2, 3);
        helper.setBlock(jarPos.below(), Blocks.STONE);

        // the bronze module's water jar, put down as a block
        ItemStack jars = new ItemStack(BronzeModule.JAR.get(), 1);
        JarItem.setWater(jars, 250);
        helper.assertTrue(FluidInteractions.placeJar(level, helper.absolutePos(jarPos), player, jars), "A jar must be placeable");
        helper.assertTrue(jars.isEmpty(), "Placing takes the jar from the hand");
        VesselBlockEntity jar = helper.getBlockEntity(jarPos);
        near(helper, 250, jar.volumeMb(), 1e-6, "The water goes down with the jar");
        jar.corrodeMinute();
        near(helper, 247.5, jar.volumeMb(), 1e-6, "Unglazed earthenware seeps 1% a minute");
        helper.assertTrue(jar.integrity() == Corrosion.FULL_INTEGRITY, "Seeping does not wear the jar");
        jar.setSolution(Brines.seaWater(250));
        level.destroyBlock(helper.absolutePos(jarPos), true);
        List<ItemEntity> drops = helper.findEntities(EntityType.ITEM, jarPos.getX(), jarPos.getY(), jarPos.getZ(), 2.0);
        helper.assertTrue(drops.size() == 1 && drops.getFirst().getItem().is(BronzeModule.JAR.get()), "The jar block breaks back into the jar item");
        ItemStack dropped = drops.getFirst().getItem();
        near(helper, 0.15, FluidItems.content(dropped).solutes().amountOf(SODIUM_CHLORIDE), 1e-3, "with the brine still in it");
        helper.assertTrue(JarItem.water(dropped) == 0, "Brine is not plain jar water");
        drops.getFirst().discard();

        // a wooden bucket: place it full, break it, get the same liquid back, once
        BlockPos bucketPos = new BlockPos(5, 2, 5);
        ItemStack full = new ItemStack(FluidModule.item(VesselKind.WOODEN_BUCKET));
        FluidItems.setContent(full, Solution.of(900, POTASSIUM_CARBONATE, 1));
        helper.assertTrue(full.getMaxStackSize() == 1, "A filled bucket does not stack");
        VesselBlockEntity bucket = vessel(helper, bucketPos, VesselKind.WOODEN_BUCKET);
        bucket.applyComponentsFromItemStack(full);
        near(helper, 1, bucket.solution().solutes().amountOf(POTASSIUM_CARBONATE), 1e-3, "Placing a full bucket carries the liquid into the block");
        level.destroyBlock(helper.absolutePos(bucketPos), true);
        drops = helper.findEntities(EntityType.ITEM, bucketPos.getX(), bucketPos.getY(), bucketPos.getZ(), 2.0);
        helper.assertTrue(drops.size() == 1, "Exactly one bucket drops");
        FluidContent content = drops.getFirst().getItem().get(FluidModule.FLUID.get());
        helper.assertTrue(content != null && Math.abs(content.toSolution().solutes().amountOf(POTASSIUM_CARBONATE) - 1) < 1e-3,
                "The bucket keeps its liquid when broken");
        drops.getFirst().discard();

        // pouring from a jar into a vessel and scooping back with it
        BlockPos vatPos = new BlockPos(2, 2, 5);
        VesselBlockEntity vat = vessel(helper, vatPos, VesselKind.STONEWARE_VAT);
        ItemStack waterJar = JarItem.filled();
        waterJar = use(helper, player, waterJar, vatPos);
        near(helper, 250, vat.volumeMb(), 1e-6, "A jar pours its 250 mB");
        helper.assertTrue(JarItem.water(waterJar) == 0, "and is empty afterwards");
        waterJar = use(helper, player, waterJar, vatPos);
        helper.assertTrue(JarItem.water(waterJar) == 250 && vat.volumeMb() < 1e-6, "Scooping plain water back makes an ordinary water jar");
        helper.assertTrue(VesselBlockItem.naturalWater(level, helper.absolutePos(vatPos), 1000).solutes().isEmpty(),
                "Water away from the sea is fresh");

        // the glazed jar is an ash-glazed jar fired hot
        ItemStack unfired = new ItemStack(FluidModule.UNFIRED_GLAZED_JAR.get(), 2);
        helper.assertTrue(com.trtr.crafting.KilnRecipes.accepts(unfired), "The kiln must take the glazed blank");
        helper.assertTrue(com.trtr.crafting.KilnRecipes.result(unfired, 1100) == null, "The glaze does not melt at earthenware heat");
        ItemStack fired = com.trtr.crafting.KilnRecipes.result(unfired, 1300);
        helper.assertTrue(fired != null && fired.is(FluidModule.item(VesselKind.GLAZED_JAR)) && fired.getCount() == 2,
                "At 1250 K and above it becomes a glazed jar");
        helper.assertTrue(FluidItems.capacity(fired) == 250, "which holds 250 mB");
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void causticLyeIsFilteredClearThroughClothAndMudSettles(GameTestHelper helper) {
        FakePlayer player = player(helper);
        BlockPos vatPos = new BlockPos(2, 3, 2);
        BlockPos rackPos = new BlockPos(3, 2, 2);
        VesselBlockEntity vat = vessel(helper, vatPos, VesselKind.STONEWARE_VAT);
        helper.setBlock(new BlockPos(3, 3, 2), FluidModule.CERAMIC_PIPE.get());
        VesselBlockEntity rack = vessel(helper, rackPos, VesselKind.FILTER_RACK);
        VesselBlockEntity receiver = vessel(helper, rackPos.below(), VesselKind.STONEWARE_VAT);

        vat.fill(Solution.of(500, POTASSIUM_CARBONATE, 1));
        use(helper, player, FluidItems.crystals(Mixture.of(293, TRTRSubstances.CALCIUM_HYDROXIDE, 1)), vatPos);
        vat.stepSecond();
        helper.assertTrue(vat.solution().solutes().amountOf(POTASSIUM_HYDROXIDE) + rack.solution().solutes().amountOf(POTASSIUM_HYDROXIDE) > 1.99,
                "Slaked lime must causticise the potash");
        run(vat, 10);
        helper.assertTrue(vat.solution().isEmpty(), "The lye runs down to the filter rack");
        near(helper, 1, rack.solution().suspended().amountOf(TRTRSubstances.CALCIUM_CARBONATE), 1e-6, "carrying the chalk mud with it");

        run(rack, 5);
        helper.assertTrue(receiver.volumeMb() == 0, "Without a cloth nothing passes the rack");
        ItemStack cloth = use(helper, player, new ItemStack(FluidModule.FILTER_CLOTH.get()), rackPos);
        helper.assertTrue(cloth.isEmpty() && rack.cloth() == VesselBlockEntity.CLOTH_USES, "The cloth is laid on the rack");
        run(rack, 20);
        helper.assertTrue(rack.solution().isEmpty(), "All the liquor filters through");
        near(helper, 2, receiver.solution().solutes().amountOf(POTASSIUM_HYDROXIDE), 1e-6, "The filtrate holds all the caustic potash");
        helper.assertTrue(receiver.solution().suspended().isEmpty(), "and is clear");
        near(helper, 1, rack.sediment().amountOf(TRTRSubstances.CALCIUM_CARBONATE), 1e-6, "The mud is left on the cloth");
        helper.assertTrue(rack.cloth() == VesselBlockEntity.CLOTH_USES - 1, "Filtering wears the cloth");

        // a settling tank does the same slowly, without cloth
        VesselBlockEntity settler = vessel(helper, new BlockPos(6, 2, 6), VesselKind.SETTLING_TANK);
        settler.setSolution(Solution.water(1000).withSuspended(Mixture.of(293, TRTRSubstances.CALCIUM_CARBONATE, 1)));
        run(settler, 1);
        near(helper, 0.9, settler.solution().suspended().amountOf(TRTRSubstances.CALCIUM_CARBONATE), 1e-9, "A tenth settles each second");
        run(settler, 200);
        near(helper, 1, settler.sediment().amountOf(TRTRSubstances.CALCIUM_CARBONATE), 1e-6, "In the end all of it lies on the bottom");
        helper.succeed();
    }

    /** The state the block takes when a player standing south of pos and looking north puts it there. */
    private static BlockState placed(GameTestHelper helper, Block block, BlockPos pos) {
        FakePlayer player = player(helper);
        player.setYRot(180);
        BlockPos absolute = helper.absolutePos(pos);
        ItemStack stack = new ItemStack(block);
        player.setItemInHand(InteractionHand.MAIN_HAND, stack);
        BlockHitResult hit = new BlockHitResult(Vec3.atCenterOf(absolute), Direction.UP, absolute, false);
        return block.getStateForPlacement(new net.minecraft.world.item.context.BlockPlaceContext(
                helper.getLevel(), player, InteractionHand.MAIN_HAND, stack, hit));
    }

    private static boolean joined(GameTestHelper helper, BlockPos pos, Direction side) {
        return helper.getBlockState(pos).getValue(net.minecraft.world.level.block.PipeBlock.PROPERTY_BY_DIRECTION.get(side));
    }

    @GameTest(template = "empty")
    public static void pipesReachOutToWhatTheyConnect(GameTestHelper helper) {
        BlockPos pipe = new BlockPos(4, 2, 4);
        helper.setBlock(pipe, FluidModule.CERAMIC_PIPE.get());
        double alone = helper.getBlockState(pipe).getShape(helper.getLevel(), helper.absolutePos(pipe)).max(Direction.Axis.X);
        helper.setBlock(pipe.east(), FluidModule.block(VesselKind.LARGE_BARREL));
        helper.setBlock(pipe.west(), FluidModule.VALVE.get());
        helper.setBlock(pipe.above(), Blocks.STONE);
        helper.assertTrue(joined(helper, pipe, Direction.EAST) && joined(helper, pipe, Direction.WEST), "vessel and valve not joined");
        helper.assertFalse(joined(helper, pipe, Direction.UP), "joined to plain stone");
        double reaching = helper.getBlockState(pipe).getShape(helper.getLevel(), helper.absolutePos(pipe)).max(Direction.Axis.X);
        helper.assertTrue(alone < 1 && reaching == 1, "the outline does not follow the arms: " + alone + " " + reaching);

        // a pump only takes pipes at its two ends
        BlockState pump = FluidModule.PUMP.get().defaultBlockState();
        helper.setBlock(pipe.north(), pump.setValue(PumpBlock.FACING, Direction.EAST));
        helper.assertFalse(joined(helper, pipe, Direction.NORTH), "joined to the side of a pump");
        helper.setBlock(pipe.north(), pump.setValue(PumpBlock.FACING, Direction.SOUTH));
        helper.assertTrue(joined(helper, pipe, Direction.NORTH), "not joined to the pump's outlet");

        helper.setBlock(pipe.east(), Blocks.AIR);
        helper.assertFalse(joined(helper, pipe, Direction.EAST), "still reaching for a vessel that is gone");
        helper.assertTrue(placed(helper, FluidModule.LEAD_PIPE.get(), pipe.south())
                .getValue(net.minecraft.world.level.block.PipeBlock.NORTH), "a pipe put down does not join its neighbour");
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void gasPipesReachOutToGasDevices(GameTestHelper helper) {
        BlockPos pipe = new BlockPos(4, 2, 4);
        helper.setBlock(pipe, FluidModule.GAS_PIPE.get());
        helper.setBlock(pipe.north(), FluidModule.GAS_HOLDER.get());
        helper.setBlock(pipe.east(), FluidModule.FLUE.get());
        helper.setBlock(pipe.above(), FluidModule.CHIMNEY.get());
        helper.setBlock(pipe.south(), FluidModule.CHIMNEY.get());
        helper.setBlock(pipe.west(), FluidModule.CERAMIC_PIPE.get());
        helper.assertTrue(joined(helper, pipe, Direction.NORTH), "gas holder");
        helper.assertTrue(joined(helper, pipe, Direction.EAST), "flue");
        helper.assertTrue(joined(helper, pipe, Direction.UP), "chimney above");
        helper.assertFalse(joined(helper, pipe, Direction.SOUTH), "a chimney only takes gas from below");
        helper.assertFalse(joined(helper, pipe, Direction.WEST), "a liquid pipe carries no gas");
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void theRetortTurnsItsBeakToTheCondenser(GameTestHelper helper) {
        BlockPos pos = new BlockPos(4, 2, 4);
        BlockState still = placed(helper, FluidModule.block(VesselKind.RETORT), pos);
        helper.assertTrue(still.getValue(com.trtr.fluid.RetortBlock.FACING) == Direction.SOUTH, "beak not towards the player");
        helper.setBlock(pos, still);
        helper.setBlock(pos.west(), FluidModule.CONDENSER.get());
        helper.assertTrue(helper.getBlockState(pos).getValue(com.trtr.fluid.RetortBlock.FACING) == Direction.WEST, "beak not at the condenser");
        helper.setBlock(pos.east(), FluidModule.CONDENSER.get());
        helper.assertTrue(helper.getBlockState(pos).getValue(com.trtr.fluid.RetortBlock.FACING) == Direction.WEST, "left a condenser it already had");
        helper.assertTrue(helper.getBlockEntity(pos) instanceof VesselBlockEntity, "turning lost the vessel");
        helper.assertTrue(placed(helper, FluidModule.FLUE.get(), pos.above()).getValue(com.trtr.fluid.FlueBlock.FACING) == Direction.SOUTH,
                "soot door not towards the player");
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void outlinesFollowTheModels(GameTestHelper helper) {
        BlockPos pos = new BlockPos(4, 2, 4);
        for (var entry : java.util.Map.of(VesselKind.EVAPORATING_PAN, 5, VesselKind.CRYSTALLISING_POND, 8, VesselKind.GLAZED_JAR, 10,
                VesselKind.WOODEN_BUCKET, 12, VesselKind.LARGE_BARREL, 16).entrySet()) {
            helper.setBlock(pos, FluidModule.block(entry.getKey()));
            near(helper, entry.getValue() / 16.0, helper.getBlockState(pos).getShape(helper.getLevel(), helper.absolutePos(pos))
                    .max(Direction.Axis.Y), 1e-6, entry.getKey().id());
        }
        BlockState gauge = FluidModule.PRESSURE_SWITCH.get().defaultBlockState();
        for (Direction side : Direction.values()) {
            var bounds = gauge.setValue(SensorBlock.FACING, side).getShape(helper.getLevel(), helper.absolutePos(pos)).bounds();
            Vec3 middle = bounds.getCenter().subtract(0.5, 0.5, 0.5);
            helper.assertTrue(Direction.getNearest(middle.x, middle.y, middle.z) == side, "the switch does not sit on the " + side + " side");
        }
        helper.succeed();
    }
}
