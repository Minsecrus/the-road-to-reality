package com.trtr;

import static com.trtr.chem.FluidSubstances.*;

import java.util.List;
import java.util.UUID;

import com.mojang.authlib.GameProfile;
import com.trtr.bronze.BronzeModule;
import com.trtr.bronze.JarItem;
import com.trtr.chem.Mixture;
import com.trtr.chem.Solution;
import com.trtr.chem.TRTRSubstances;
import com.trtr.component.Compositions;
import com.trtr.fluid.Atmosphere;
import com.trtr.fluid.FluidContent;
import com.trtr.fluid.FluidInteractions;
import com.trtr.fluid.FluidItems;
import com.trtr.fluid.FluidModule;
import com.trtr.fluid.PumpBlock;
import com.trtr.fluid.PumpBlockEntity;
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
        double sent = vat.volumeMb();
        helper.assertTrue(sent > 200 && sent < 1900, "A short pipe with a small fall runs briskly: " + sent);
        near(helper, total, barrel.volumeMb() + vat.volumeMb(), 1e-6, "Nothing may be lost or duplicated in the pipe");
        near(helper, 0.6 * 2 * sent / total, vat.solution().solutes().amountOf(SODIUM_CHLORIDE), 1e-6, "The salt travels with the water");
        run(vat, 3);
        near(helper, sent, vat.volumeMb(), 1e-6, "Liquid must not run back uphill");

        // a trough is open on top: it cannot climb, nor stand higher than the water that feeds it
        VesselBlockEntity bucket = vessel(helper, new BlockPos(2, 2, 6), VesselKind.WOODEN_BUCKET);
        helper.setBlock(new BlockPos(3, 2, 6), FluidModule.WOODEN_TROUGH.get());
        VesselBlockEntity low = vessel(helper, new BlockPos(3, 1, 6), VesselKind.WOODEN_BUCKET);
        bucket.fill(Solution.water(1000));
        run(bucket, 2);
        helper.assertTrue(low.volumeMb() > 100, "A wooden trough leads it down: " + low.volumeMb());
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
        helper.assertTrue(far.volumeMb() == 0, "nor can a pipe lift it into a trough");
        for (int x = 3; x <= 4; x++) helper.setBlock(new BlockPos(x, 3, 6), FluidModule.CERAMIC_PIPE.get());
        bucket.setSolution(Solution.water(1000));
        run(bucket, 2);
        helper.assertTrue(far.volumeMb() > 50, "Closed all the way over the rim it is a siphon: " + far.volumeMb());
        helper.succeed();
    }

    /** The wooden bucket does what an iron one would, and a pump lives off vanilla water. */
    @GameTest(template = "empty", timeoutTicks = 800)
    public static void woodenPailsCarryWaterAndMilkAndPumpsDrawSourceBlocks(GameTestHelper helper) {
        // A still pool holds what it holds: three blocks give three buckets, a lone one gives one.
        for (boolean pond : new boolean[] {true, false}) {
            int z = pond ? 2 : 6;
            for (int x = 1; x <= 3; x++) {
                for (int dz = -2; dz <= 2; dz++) helper.setBlock(new BlockPos(x, 1, z + dz), Blocks.STONE);
            }
            BlockPos intake = new BlockPos(3, 2, z);
            // The pond: sources north and south of the intake, where vanilla would refill it for ever. The other intake stands alone.
            BlockState beside = pond ? Blocks.WATER.defaultBlockState() : Blocks.STONE.defaultBlockState();
            helper.setBlock(intake.west(), Blocks.STONE);
            for (Direction side : new Direction[] {Direction.NORTH, Direction.SOUTH}) {
                BlockPos next = intake.relative(side);
                helper.setBlock(next, beside);
                for (Direction rim : new Direction[] {Direction.EAST, Direction.WEST, side}) helper.setBlock(next.relative(rim), Blocks.STONE);
            }
            helper.setBlock(intake, Blocks.WATER);
            helper.setBlock(intake.east(), FluidModule.PUMP.get().defaultBlockState().setValue(PumpBlock.FACING, Direction.EAST));
            vessel(helper, intake.east(2), VesselKind.LARGE_BARREL);
        }
        helper.onEachTick(() -> {
            if (helper.getTick() % 20 != 0) return;
            for (int z : new int[] {2, 6}) {
                PumpBlockEntity pump = helper.getBlockEntity(new BlockPos(4, 2, z));
                pump.turn(1);
            }
        });
        // Milk by the wooden pail; lava stays where it is.
        FakePlayer player = player(helper);
        ItemStack pail = com.trtr.fluid.WaterPails.emptyWooden();
        var cow = helper.spawnWithNoFreeWill(EntityType.COW, new BlockPos(7, 2, 4));
        player.setItemInHand(InteractionHand.MAIN_HAND, pail);
        player.interactOn(cow, InteractionHand.MAIN_HAND);
        ItemStack milk = player.getMainHandItem();
        helper.assertTrue(com.trtr.life.MilkPails.isMilk(milk) && !milk.is(Items.MILK_BUCKET), "A wooden pail of milk: " + milk);
        helper.assertTrue(milk.getItem().finishUsingItem(milk, helper.getLevel(), player).is(com.trtr.fluid.WaterPails.emptyWooden().getItem()), "Drunk up, the wooden pail is left");
        helper.assertTrue(!com.trtr.fluid.WaterPails.full(new ItemStack(Items.LAVA_BUCKET)) && FluidItems.capacity(new ItemStack(Items.LAVA_BUCKET)) == 0,
                "Lava is no water");
        helper.runAtTickTime(700, () -> {
            VesselBlockEntity fed = helper.getBlockEntity(new BlockPos(5, 2, 2));
            VesselBlockEntity once = helper.getBlockEntity(new BlockPos(5, 2, 6));
            near(helper, 3000, fed.volumeMb(), 1, "A pond of three gives three buckets and is dry");
            helper.assertBlockPresent(Blocks.AIR, new BlockPos(3, 2, 1));
            near(helper, 1000, once.volumeMb(), 1, "A lone source gives one bucket");
            helper.assertBlockPresent(Blocks.AIR, new BlockPos(3, 2, 6));
            helper.succeed();
        });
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
        double left = upper.volumeMb();
        helper.assertTrue(left < full && left > 0, "One second's flow is lost: " + left);
        helper.setBlock(pipePos, FluidModule.CERAMIC_PIPE.get());
        run(upper, 1);
        helper.assertTrue(lower.volumeMb() > 100, "A ceramic pipe carries the acid: " + lower.volumeMb());
        near(helper, left, upper.volumeMb() + lower.volumeMb(), 1e-6, "all of it");

        // a wooden bucket does not belong on a fire
        helper.setBlock(new BlockPos(2, 1, 6), Blocks.CAMPFIRE);
        VesselBlockEntity scorched = vessel(helper, new BlockPos(2, 2, 6), VesselKind.WOODEN_BUCKET);
        scorched.fill(Solution.water(500));
        run(scorched, 10);
        helper.assertTrue(scorched.integrity() < Corrosion.FULL_INTEGRITY, "Boiling water is hotter than wood can stand");
        helper.succeed();
    }

    /** A fall too deep for ceramic, damp chlorine in iron, a plume in the wind, and hot liquor in the hand. */
    @GameTest(template = "empty", skyAccess = true)
    public static void pipesBurstDampChlorineEatsIronGasDriftsAndLiquorCools(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        // Twelve blocks down: ceramic gives way at the bottom, cast iron takes it.
        BlockPos top = new BlockPos(2, 14, 2);
        for (boolean iron : new boolean[] {false, true}) {
            helper.setBlock(top, FluidModule.block(VesselKind.IRON_TANK));
            helper.setBlock(new BlockPos(2, 1, 2), FluidModule.block(VesselKind.IRON_TANK));
            for (int y = 2; y <= 13; y++) helper.setBlock(new BlockPos(2, y, 2), iron ? FluidModule.CAST_IRON_PIPE.get() : FluidModule.CERAMIC_PIPE.get());
            VesselBlockEntity high = helper.getBlockEntity(top);
            VesselBlockEntity low = helper.getBlockEntity(new BlockPos(2, 1, 2));
            high.fill(Solution.water(4000));
            com.trtr.fluid.FluidTransport.push(high);
            helper.assertTrue(helper.getBlockState(new BlockPos(2, 2, 2)).isAir() == !iron && (low.volumeMb() > 0) == iron
                    && high.volumeMb() < 4000, (iron ? "Cast iron holds: " : "Ceramic bursts at the foot: ") + low.volumeMb());
            for (int y = 1; y <= 14; y++) helper.setBlock(new BlockPos(2, y, 2), Blocks.AIR);
        }

        // Damp chlorine rusts an iron pipe through in the end; dried over strong acid, or in brick flue, it never does.
        Mixture damp = com.trtr.fluid.WetChlorine.moist(Mixture.of(293, CHLORINE, 0.001));
        Mixture dried = com.trtr.process.Absorption.pass(damp, Solution.of(20, SULFURIC_ACID, 10), 3, com.trtr.chem.FluidReactions.AQUEOUS).exhaust();
        helper.assertTrue(com.trtr.fluid.WetChlorine.classify(damp) == com.trtr.process.MaterialCompatibility.Content.WET_CHLORINE
                && com.trtr.fluid.WetChlorine.classify(dried) == com.trtr.process.MaterialCompatibility.Content.DRY_CHLORINE, "Dried: " + dried.asMap());
        BlockPos wetPipe = new BlockPos(5, 2, 2), dryPipe = new BlockPos(5, 2, 5), flue = new BlockPos(2, 2, 5);
        helper.setBlock(wetPipe, FluidModule.GAS_PIPE.get());
        helper.setBlock(dryPipe, FluidModule.GAS_PIPE.get());
        helper.setBlock(flue, FluidModule.FLUE.get());
        for (int second = 0; second < 6000; second++) {
            if (!helper.getBlockState(wetPipe).isAir()) Atmosphere.release(level, helper.absolutePos(wetPipe), damp);
            Atmosphere.release(level, helper.absolutePos(dryPipe), dried);
            Atmosphere.release(level, helper.absolutePos(flue), damp);
            if (second % 100 == 0) for (int i = 0; i < 20; i++) Atmosphere.step(level);
        }
        helper.assertTrue(helper.getBlockState(wetPipe).isAir() && !helper.getBlockState(dryPipe).isAir()
                && !helper.getBlockState(flue).isAir(), "Only the iron pipe with damp chlorine is gone");
        for (int i = 0; i < 40; i++) Atmosphere.step(level);

        // Downwind there is gas where upwind there is none.
        BlockPos vent = helper.absolutePos(new BlockPos(4, 20, 4));
        Atmosphere.release(level, vent, TRTRSubstances.CARBON_MONOXIDE, 10);
        for (int i = 0; i < 4; i++) Atmosphere.step(level);
        var wind = com.trtr.environment.Pollution.wind(level);
        helper.assertTrue(Atmosphere.concentration(level, vent.offset(4 * wind.dx, 0, 4 * wind.dz), TRTRSubstances.CARBON_MONOXIDE) > 0
                && Atmosphere.concentration(level, vent.offset(-2 * wind.dx, 0, -2 * wind.dz), TRTRSubstances.CARBON_MONOXIDE) < 1e-9, "The plume goes with the wind");

        // Saltpetre liquor saturated hot: five minutes in the hand and most of it is crystals adrift, none of it lost.
        ItemStack jar = new ItemStack(FluidModule.item(VesselKind.GLAZED_JAR));
        FluidItems.setContent(jar, Solution.of(100, Mixture.of(293, TRTRSubstances.byId("potassium_nitrate"), 1), Mixture.empty(293), 370));
        for (int i = 0; i < 300; i++) FluidItems.cool(jar, 5, com.trtr.chem.Heat.AMBIENT_K);
        Solution cold = FluidItems.content(jar);
        double afloat = cold.suspended().totalMoles();
        helper.assertTrue(cold.temperatureK() < 294 && afloat > 0.5 && Math.abs(afloat + cold.solutes().totalMoles() - 1) < 0.01,
                "Cold liquor: " + cold.temperatureK() + " K, " + afloat + " mol of crystals");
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
    public static void jarsAndBucketsKeepTheirContentsWhenPlacedAndBroken(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        FakePlayer player = player(helper);
        BlockPos jarPos = new BlockPos(3, 2, 3);
        helper.setBlock(jarPos.below(), Blocks.STONE);

        // the bronze module's water jar, put down as a block
        ItemStack jars = new ItemStack(BronzeModule.JAR.get(), 1);
        JarItem.setWater(jars, 250);
        helper.assertTrue(FluidInteractions.placeJar(level, helper.absolutePos(jarPos), player, jars, VesselKind.EARTHEN_JAR), "A jar must be placeable");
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
        helper.assertTrue(!com.trtr.water.Waters.salty(level, helper.absolutePos(vatPos)),
                "Water away from the sea is fresh");

        // the glazed jar is an ash-glazed jar fired hot
        ItemStack unfired = new ItemStack(FluidModule.UNFIRED_GLAZED_JAR.get(), 2);
        helper.assertTrue(com.trtr.crafting.KilnRecipes.accepts(unfired), "The kiln must take the glazed blank");
        helper.assertTrue(com.trtr.crafting.KilnRecipes.result(unfired, 1300) == null, "The ash glaze does not melt at earthenware heat");
        ItemStack fired = com.trtr.crafting.KilnRecipes.result(unfired, 1500);
        helper.assertTrue(fired != null && fired.is(FluidModule.item(VesselKind.GLAZED_JAR)) && fired.getCount() == 2,
                "At the heat of an ash glaze it becomes a glazed jar");
        helper.assertTrue(FluidItems.capacity(fired) == 250, "which holds 250 mB");
        helper.succeed();
    }
}
