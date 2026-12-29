package com.trtr;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import com.mojang.authlib.GameProfile;
import com.trtr.chem.IronProperties;
import com.trtr.chem.FluidSubstances;
import com.trtr.chem.Solution;
import com.trtr.fluid.FluidModule;
import com.trtr.fluid.VesselBlockEntity;
import com.trtr.fluid.VesselKind;
import com.trtr.ironworks.BoilerBlockEntity;
import com.trtr.ironworks.SteamEngineBlockEntity;
import com.trtr.power.MechanicalNetwork;
import com.trtr.power.PowerModule;
import com.trtr.power.ShaftBlock;
import com.trtr.process.Economy;
import com.trtr.process.EngineGoverning;
import com.trtr.process.IronworksFuels;
import com.trtr.process.SteamRules;
import com.trtr.settler.TraderGoods;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.CraftingRecipe;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.item.crafting.ShapedRecipe;
import com.trtr.chem.Mixture;
import com.trtr.chem.TRTRSubstances;
import com.trtr.component.Compositions;
import com.trtr.forge.ForgeModule;
import com.trtr.ironworks.ConverterBlockEntity;
import com.trtr.ironworks.DeviceBlock;
import com.trtr.ironworks.IronworksModule;
import com.trtr.ironworks.PistonBlowerBlockEntity;
import com.trtr.power.MachineBlock;
import com.trtr.power.MechanicalBlockEntity;
import com.trtr.process.ColdCharge;
import com.trtr.process.Steelmaking;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/**
 * 重工业补全的接线测试（docs/014 冷料重熔、调速器与自动给水、事故、煤的档次与洗选；docs/020 托马斯磷肥）。
 * 数值规则由 JUnit 覆盖（ColdChargeTest 等）。设备用 stepSecond / blow 直接推进，不等真实时间。
 */
@GameTestHolder(TRTR.MODID)
@PrefixGameTestTemplate(false)
public class HeavyIndustryGameTests {
    private static FakePlayer player(GameTestHelper helper) {
        FakePlayer player = new FakePlayer(helper.getLevel(), new GameProfile(UUID.randomUUID(), "heavy-industry-test"));
        player.setGameMode(GameType.SURVIVAL);
        player.getInventory().selected = 8;
        Vec3 origin = Vec3.atCenterOf(helper.absolutePos(new BlockPos(4, 1, 0)));
        player.setPos(origin.x, origin.y, origin.z);
        return player;
    }

    private static void use(GameTestHelper helper, FakePlayer player, ItemStack held, BlockPos relative) {
        player.setItemInHand(InteractionHand.MAIN_HAND, held);
        BlockPos pos = helper.absolutePos(relative);
        BlockHitResult hit = new BlockHitResult(Vec3.atCenterOf(pos), Direction.NORTH, pos, false);
        BlockState state = helper.getBlockState(relative);
        var result = state.useItemOn(held, helper.getLevel(), player, InteractionHand.MAIN_HAND, hit);
        if (result == net.minecraft.world.ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION) {
            state.useWithoutItem(helper.getLevel(), player, hit);
        }
    }

    private static List<ItemStack> dropped(GameTestHelper helper, Item item) {
        List<ItemStack> stacks = new ArrayList<>();
        AABB area = AABB.encapsulatingFullBlocks(helper.absolutePos(new BlockPos(-1, 0, -1)), helper.absolutePos(new BlockPos(9, 12, 9)));
        for (ItemEntity entity : helper.getLevel().getEntitiesOfClass(ItemEntity.class, area)) {
            if (entity.getItem().is(item)) stacks.add(entity.getItem());
        }
        return stacks;
    }

    private static int total(List<ItemStack> stacks) {
        return stacks.stream().mapToInt(ItemStack::getCount).sum();
    }

    private static void clearDrops(GameTestHelper helper) {
        AABB area = AABB.encapsulatingFullBlocks(helper.absolutePos(new BlockPos(-1, 0, -1)), helper.absolutePos(new BlockPos(9, 12, 9)));
        helper.getLevel().getEntitiesOfClass(ItemEntity.class, area).forEach(ItemEntity::discard);
    }

    @SuppressWarnings("unchecked")
    private static <T> T place(GameTestHelper helper, BlockPos pos, BlockState state) {
        helper.setBlock(pos, state);
        Object entity = helper.getBlockEntity(pos);
        if (entity instanceof MechanicalBlockEntity mechanical) {
            mechanical.ensureJoined();
        }
        return (T) entity;
    }

    private static BlockState facing(Block block, Direction facing) {
        return block.defaultBlockState().setValue(MachineBlock.FACING, facing);
    }

    private static ItemStack pigs(int count) {
        return IronworksModule.pigIngot(Steelmaking.standardPig(Steelmaking.INGOT_FE_MOL)).copyWithCount(count);
    }

    // ---- 1. cold pig iron in the converter

    @GameTest(template = "empty")
    public static void coldPigMeltsOnCokeAndTooMuchColdMetalChillsTheHeat(GameTestHelper helper) {
        clearDrops(helper);
        FakePlayer player = player(helper);

        // (a) an all-cold charge: twenty pigs and ten lumps of coke, melted by the blast before the blow proper
        BlockPos cupolaPos = new BlockPos(1, 1, 2);
        ConverterBlockEntity cupola = place(helper, cupolaPos, IronworksModule.ACID_CONVERTER.get().defaultBlockState());
        PistonBlowerBlockEntity blower = place(helper, cupolaPos.south(), facing(IronworksModule.PISTON_BLOWER.get(), Direction.NORTH));
        use(helper, player, pigs(20), cupolaPos);
        helper.assertTrue(player.getMainHandItem().isEmpty() && Math.abs(cupola.coldIronMol() - 200) < 1e-6 && !cupola.hasCharge(),
                "Twenty cold pigs lie in the vessel: " + cupola.coldIronMol());
        helper.assertTrue(blower.demandWatts() == 0, "Cold iron alone gives the blower nothing to do");
        cupola.blow(1);
        helper.assertTrue(cupola.meltSeconds() == 0 && cupola.blownSeconds() == 0 && !cupola.hasCharge(), "Blast on cold iron without fuel does nothing");
        use(helper, player, new ItemStack(IronworksModule.COKE.get(), 10), cupolaPos);
        helper.assertTrue(player.getMainHandItem().isEmpty() && Math.abs(cupola.cokeCarbonMol() - 100) < 1e-6, "Ten lumps of coke");
        helper.assertTrue(blower.demandWatts() == 2000 && cupola.wantsBlast(), "Now the blower has work");
        int seconds = 0;
        while (cupola.coldIronMol() > 1e-6 && seconds < 600) {
            cupola.blow(1);
            seconds++;
        }
        helper.assertTrue(seconds > 200 && seconds < 300, "Twenty pigs melt in about four minutes of blast: " + seconds);
        helper.assertTrue(cupola.meltSeconds() == seconds && cupola.blownSeconds() == 0, "Melting is not blowing");
        helper.assertTrue(helper.getBlockState(cupolaPos).getValue(DeviceBlock.LIT), "The vessel glows while it melts");
        double burnt = 100 - cupola.cokeCarbonMol();
        helper.assertTrue(Math.abs(burnt - 200 / ColdCharge.ironPerCarbon()) < 2, "Eight lumps of coke paid for the melting: " + burnt + " mol C");
        helper.assertTrue(Math.abs(Steelmaking.ironMol(cupola.bath()) - 200) < 1e-6 && cupola.hasCharge(), "All of it is hot metal now");
        helper.assertTrue(cupola.bath().amountOf(TRTRSubstances.TROILITE) > 0, "And it picked up the sulfur of the coke");
        helper.assertTrue(Math.abs(cupola.temperature() - Steelmaking.CHARGE_K) < 1 && cupola.chillK() == 0, "At charging heat: " + cupola.temperature());
        // the leftover coke goes on burning before the blow can start; then it blows like any heat
        int guard = 0;
        while (cupola.phase() != Steelmaking.Phase.END && guard++ < 400) cupola.blow(1);
        helper.assertTrue(cupola.phase() == Steelmaking.Phase.END && !cupola.frozen(), "Blown to the drop of the flame");
        int bars = cupola.pour();
        helper.assertTrue(bars >= 18 && bars <= 20, "Twenty pigs make nineteen or so bars of steel: " + bars);
        helper.assertTrue(total(dropped(helper, ForgeModule.WROUGHT_IRON_BAR.get())) == bars, "Poured in front");
        clearDrops(helper);

        // (b) hot metal with 5% cold pig: the blow pays for it
        BlockPos warmPos = new BlockPos(4, 1, 2);
        ConverterBlockEntity warm = place(helper, warmPos, IronworksModule.ACID_CONVERTER.get().defaultBlockState());
        helper.assertTrue(warm.accept(Steelmaking.standardPig(950)) == 950, "Ninety-five ingots of hot metal");
        use(helper, player, pigs(64), warmPos);
        helper.assertTrue(player.getMainHandItem().getCount() == 59 && Math.abs(warm.coldIronMol() - 50) < 1e-6,
                "The vessel holds a hundred: five cold pigs fit, the rest stay in hand");
        guard = 0;
        while (warm.phase() != Steelmaking.Phase.END && guard++ < 400) warm.blow(1);
        helper.assertTrue(!warm.frozen() && warm.coldIronMol() < 1e-6 && warm.phase() == Steelmaking.Phase.END, "The cold pigs melted in the blow");
        helper.assertTrue(warm.chillK() > 50 && warm.chillK() < 90, "They cost about 70 K: " + warm.chillK());
        helper.assertTrue(warm.temperature() > ColdCharge.freezingK(warm.bath()), "Still above freezing: " + warm.temperature());
        int warmBars = warm.pour();
        helper.assertTrue(warmBars >= 96 && warmBars <= 100, "A full heat of steel: " + warmBars);
        clearDrops(helper);

        // (c) 15% cold pig and no coke: the heat freezes
        BlockPos chilledPos = new BlockPos(7, 1, 2);
        ConverterBlockEntity chilled = place(helper, chilledPos, IronworksModule.ACID_CONVERTER.get().defaultBlockState());
        chilled.accept(Steelmaking.standardPig(850));
        use(helper, player, pigs(15), chilledPos);
        helper.assertTrue(Math.abs(chilled.coldIronMol() - 150) < 1e-6, "Fifteen cold pigs");
        guard = 0;
        while (!chilled.frozen() && guard++ < 400) chilled.blow(1);
        helper.assertTrue(chilled.frozen() && guard < 30, "Too much cold metal chills the heat within seconds: " + guard);
        int blown = chilled.blownSeconds();
        chilled.blow(1);
        helper.assertTrue(chilled.blownSeconds() == blown && !chilled.wantsBlast(), "A frozen heat cannot be blown");
        helper.assertTrue(chilled.pour() == 0 && chilled.accept(Steelmaking.standardPig(10)) == 0, "Nor poured, nor topped up");
        helper.assertTrue(!helper.getBlockState(chilledPos).getValue(DeviceBlock.LIT), "The vessel goes dark");
        use(helper, player, ItemStack.EMPTY, chilledPos);
        List<ItemStack> skull = dropped(helper, IronworksModule.PIG_IRON_ITEM.get());
        helper.assertTrue(total(skull) >= 98 && total(skull) <= 100, "The skull is dug out as pigs: " + total(skull));
        Mixture pig = Compositions.of(skull.getFirst());
        helper.assertTrue(Math.abs(IronProperties.ironMol(pig) - 10) < 1e-6 && IronProperties.carbonPercent(pig) > 3, "Still pig iron");
        helper.assertTrue(!chilled.frozen() && !chilled.hasCharge() && Math.abs(chilled.liningLeft() - 0.9) < 1e-6,
                "The vessel is free again, with a tenth of its lining gone: " + chilled.liningLeft());
        clearDrops(helper);
        for (BlockPos pos : List.of(cupolaPos, cupolaPos.south(), warmPos, chilledPos)) helper.setBlock(pos, Blocks.AIR);
        helper.succeed();
    }

    // ---- shared checks for what this pass added

    /** Every crafting recipe of this pass matches nothing but itself. */
    private static void assertUnique(GameTestHelper helper, List<String> recipes) {
        var manager = helper.getLevel().getRecipeManager();
        List<RecipeHolder<CraftingRecipe>> all = manager.getAllRecipesFor(RecipeType.CRAFTING);
        int checked = 0;
        for (RecipeHolder<CraftingRecipe> holder : all) {
            if (!holder.id().getNamespace().equals(TRTR.MODID) || !recipes.contains(holder.id().getPath())) continue;
            List<ItemStack> slots = new ArrayList<>();
            int width;
            int height;
            if (holder.value() instanceof ShapedRecipe shaped) {
                width = shaped.getWidth();
                height = shaped.getHeight();
            } else {
                width = holder.value().getIngredients().size();
                height = 1;
            }
            for (Ingredient ingredient : holder.value().getIngredients()) {
                slots.add(ingredient.isEmpty() ? ItemStack.EMPTY : ingredient.getItems()[0].copy());
            }
            CraftingInput input = CraftingInput.of(width, height, slots);
            List<String> matches = all.stream().filter(recipe -> recipe.value().matches(input, helper.getLevel()))
                    .map(recipe -> recipe.id().toString()).toList();
            helper.assertTrue(matches.equals(List.of(holder.id().toString())), holder.id() + " must be the only match, got " + matches);
            checked++;
        }
        helper.assertTrue(checked == recipes.size(), "All of " + recipes + " are loaded, found " + checked);
    }

    /** A product of this pass has a price from the given level on, and the trader carries it. */
    private static void assertPricedAndTraded(GameTestHelper helper, String item, int level) {
        double value = Economy.global().baseValue(item, level);
        helper.assertTrue(Double.isFinite(value) && value > 0, item + " has a price at level " + level + ": " + value);
        helper.assertTrue(TraderGoods.stock(level).stream().anyMatch(good -> good.item().equals(item)), "The trader carries " + item);
    }

    // ---- 2. governor and boiler feed

    private static double burn(BoilerBlockEntity boiler, GameTestHelper helper, BlockPos enginePos, int seconds) {
        double before = boiler.boiler().fuelJoules();
        for (int second = 0; second < seconds; second++) {
            boiler.stepSecond();
            MechanicalNetwork.settle(helper.getLevel(), helper.absolutePos(enginePos));
        }
        return before - boiler.boiler().fuelJoules();
    }

    @GameTest(template = "empty")
    public static void governorHoldsTheSpeedUnderAVaryingLoad(GameTestHelper helper) {
        clearDrops(helper);
        assertUnique(helper, List.of("centrifugal_governor", "boiler_feed_pump"));
        assertPricedAndTraded(helper, "trtr:centrifugal_governor", 6);
        assertPricedAndTraded(helper, "trtr:boiler_feed_pump", 6);
        // boiler - Watt engine - flywheel - blower -> converter; a second blower and converter north of the engine come later
        BlockPos boilerPos = new BlockPos(1, 1, 4);
        BlockPos enginePos = boilerPos.east();
        BlockPos flywheelPos = enginePos.east();
        BlockPos blowerPos = flywheelPos.east();
        BlockPos converterPos = blowerPos.east();
        BoilerBlockEntity boiler = place(helper, boilerPos, IronworksModule.COPPER_BOILER.get().defaultBlockState());
        SteamEngineBlockEntity engine = place(helper, enginePos, facing(IronworksModule.WATT_ENGINE.get(), Direction.NORTH));
        place(helper, flywheelPos, PowerModule.FLYWHEEL.get().defaultBlockState().setValue(ShaftBlock.AXIS, Direction.Axis.X));
        place(helper, blowerPos, facing(IronworksModule.PISTON_BLOWER.get(), Direction.EAST));
        ConverterBlockEntity converter = place(helper, converterPos, IronworksModule.ACID_CONVERTER.get().defaultBlockState());
        converter.accept(Steelmaking.standardPig(1000));
        FakePlayer player = player(helper);
        boiler.boiler().addWater(3000, true);
        boiler.boiler().addFuel(400 * IronworksFuels.COAL_JOULES);
        boiler.boiler().setSafetyValve(true);
        boiler.boiler().ignite();
        for (int second = 0; second < 15; second++) boiler.stepSecond();

        // (a) no governor, throttle wide open, a 2 kW blower on a 10 kW engine: it races and eats steam
        helper.assertTrue(!engine.hasGovernor() && !engine.governed() && engine.throttle() == 1.0, "A new engine has a hand throttle, wide open");
        double openBurn = burn(boiler, helper, enginePos, 30);
        helper.assertTrue(engine.output() == 10_000 && engine.stopped().equals("running"), "10 kW offered: " + engine.stopped());
        helper.assertTrue(engine.speed().racing() && engine.speed().speed() > 1.6, "A fifth of the load: it races, speed " + engine.speed().speed());
        helper.assertTrue(openBurn > 6e6, "Full steam whatever the load: about 250 kW of fire, burnt " + openBurn);
        boolean tripped = false;
        for (int second = 0; second < 60 && !tripped; second++) {
            boiler.stepSecond();
            MechanicalNetwork.settle(helper.getLevel(), helper.absolutePos(enginePos));
            tripped = engine.speed().tripped();
        }
        MechanicalNetwork.settle(helper.getLevel(), helper.absolutePos(enginePos));
        helper.assertTrue(tripped && engine.output() == 0 && engine.stopped().equals("tripped"), "A minute of racing trips it: " + engine.stopped());
        for (int second = 0; second < 20; second++) MechanicalNetwork.settle(helper.getLevel(), helper.absolutePos(enginePos));
        int blown = converter.blownSeconds();
        for (int second = 0; second < 3; second++) MechanicalNetwork.settle(helper.getLevel(), helper.absolutePos(enginePos));
        helper.assertTrue(converter.blownSeconds() == blown, "And once the flywheel has run down the blower stands");

        // (b) reset by hand, throttle down to the load: no racing, a quarter of the steam; but a second blower overloads it
        use(helper, player, ItemStack.EMPTY, enginePos);
        helper.assertTrue(!engine.speed().tripped(), "Reset by hand");
        player.setShiftKeyDown(true);
        for (int click = 0; click < 3; click++) use(helper, player, ItemStack.EMPTY, enginePos);
        player.setShiftKeyDown(false);
        helper.assertTrue(engine.throttle() == 0.25, "Three sneak-clicks: a quarter open, got " + engine.throttle());
        burn(boiler, helper, enginePos, 20);
        double quarterBurn = burn(boiler, helper, enginePos, 30);
        helper.assertTrue(engine.output() == 2500 && engine.lastResult().ratio() == 1, "2.5 kW carries the one blower: " + engine.output());
        helper.assertTrue(!engine.speed().racing() && engine.speed().speed() > 1.0, "No racing at a matched throttle: " + engine.speed().speed());
        helper.assertTrue(quarterBurn < openBurn * 0.45, "A quarter of the steam: " + quarterBurn + " against " + openBurn);
        BlockPos secondBlower = enginePos.north();
        place(helper, secondBlower, facing(IronworksModule.PISTON_BLOWER.get(), Direction.NORTH));
        ConverterBlockEntity secondConverter = place(helper, secondBlower.north(), IronworksModule.ACID_CONVERTER.get().defaultBlockState());
        secondConverter.accept(Steelmaking.standardPig(1000));
        burn(boiler, helper, enginePos, 40); // the flywheel carries the extra load for a few seconds first
        helper.assertTrue(engine.lastResult().ratio() < 0.7 && engine.lastResult().ratio() > 0.5,
                "The load doubled and the hand throttle did not follow: the blowers slow to " + engine.lastResult().ratio());
        helper.assertTrue(engine.speed().speed() < 0.7, "The engine labours: " + engine.speed().speed());

        // (c) the governor: full power on offer, steam by the load, speed within 4% whatever the load does
        use(helper, player, new ItemStack(IronworksModule.CENTRIFUGAL_GOVERNOR.get()), enginePos);
        helper.assertTrue(engine.hasGovernor() && engine.governed() && player.getMainHandItem().isEmpty(), "Governor fitted");
        use(helper, player, new ItemStack(IronworksModule.CENTRIFUGAL_GOVERNOR.get()), enginePos);
        helper.assertTrue(player.getMainHandItem().getCount() == 1, "One governor to an engine");
        burn(boiler, helper, enginePos, 20);
        double governedBurn = burn(boiler, helper, enginePos, 30);
        helper.assertTrue(engine.output() == 10_000 && engine.lastResult().ratio() == 1, "Both blowers at full speed");
        helper.assertTrue(engine.speed().speed() >= 1.0 && engine.speed().speed() <= 1.04 + 1e-9, "Speed held: " + engine.speed().speed());
        helper.assertTrue(governedBurn < openBurn * 0.6 && governedBurn > quarterBurn, "Steam by the load (4 of 10 kW): " + governedBurn);
        helper.setBlock(secondBlower, Blocks.AIR);
        helper.setBlock(secondBlower.north(), Blocks.AIR);
        helper.setBlock(blowerPos, Blocks.AIR);
        for (int second = 0; second < 90; second++) {
            boiler.stepSecond();
            MechanicalNetwork.settle(helper.getLevel(), helper.absolutePos(enginePos));
            helper.assertTrue(!engine.speed().tripped() && engine.speed().speed() <= 1.04 + 1e-9, "No load at all and it still does not race");
        }
        double idleBurn = burn(boiler, helper, enginePos, 30);
        helper.assertTrue(idleBurn < governedBurn * 0.5, "Idling takes next to no steam: " + idleBurn);

        // the atmospheric engine has no throttle to govern
        SteamEngineBlockEntity newcomen = place(helper, new BlockPos(1, 1, 7), facing(IronworksModule.ATMOSPHERIC_ENGINE.get(), Direction.NORTH));
        helper.assertTrue(newcomen.governed() && !newcomen.wants(new ItemStack(IronworksModule.CENTRIFUGAL_GOVERNOR.get())), "Self-acting");
        // taking the engine down gives the governor back
        boiler.boiler().extinguish();
        helper.setBlock(enginePos, Blocks.AIR);
        helper.assertTrue(total(dropped(helper, IronworksModule.CENTRIFUGAL_GOVERNOR.get())) == 1, "The governor drops with the engine");
        clearDrops(helper);
        for (BlockPos pos : List.of(boilerPos, flywheelPos, converterPos, new BlockPos(1, 1, 7))) helper.setBlock(pos, Blocks.AIR);
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void feedPumpKeepsTheBoilerWaterWithoutHandFilling(GameTestHelper helper) {
        clearDrops(helper);
        BlockPos boilerPos = new BlockPos(2, 1, 2);
        BlockPos enginePos = boilerPos.east();
        BlockPos blowerPos = enginePos.east();
        BlockPos tankPos = boilerPos.north();
        BoilerBlockEntity boiler = place(helper, boilerPos, IronworksModule.COPPER_BOILER.get().defaultBlockState());
        place(helper, enginePos, facing(IronworksModule.ATMOSPHERIC_ENGINE.get(), Direction.NORTH));
        place(helper, blowerPos, facing(IronworksModule.PISTON_BLOWER.get(), Direction.EAST));
        ConverterBlockEntity converter = place(helper, blowerPos.east(), IronworksModule.ACID_CONVERTER.get().defaultBlockState());
        converter.accept(Steelmaking.standardPig(1000));
        helper.setBlock(tankPos, FluidModule.block(VesselKind.LARGE_BARREL));
        VesselBlockEntity tank = helper.getBlockEntity(tankPos);
        double tankFull = tank.capacityMb();
        tank.setSolution(Solution.of(tankFull, FluidSubstances.SODIUM_CARBONATE, SteamRules.SODA_MOL_PER_BUCKET * tankFull / 1000 * 2));
        FakePlayer player = player(helper);
        use(helper, player, new ItemStack(IronworksModule.BOILER_FEED_PUMP.get()), boilerPos);
        helper.assertTrue(boiler.hasFeedPump() && player.getMainHandItem().isEmpty(), "Feed pump fitted");

        // cold: no steam to work the pump, the first filling is by hand
        boiler.stepSecond();
        helper.assertTrue(boiler.boiler().waterMb() == 0 && boiler.fedMb() == 0, "A cold boiler does not feed itself");
        boiler.boiler().addWater(1000, true);
        boiler.boiler().addFuel(600 * IronworksFuels.COAL_JOULES);
        boiler.boiler().setSafetyValve(true);
        boiler.boiler().ignite();
        // steam comes up; the float is below half, so the pump runs until nine tenths
        int seconds = 0;
        while (boiler.boiler().waterFraction() < EngineGoverning.FEED_OFF_FRACTION - 1e-6 && seconds++ < 600) {
            boiler.stepSecond();
            MechanicalNetwork.settle(helper.getLevel(), helper.absolutePos(enginePos));
        }
        helper.assertTrue(boiler.boiler().waterFraction() >= EngineGoverning.FEED_OFF_FRACTION - 1e-3, "Pumped up to the stop mark in " + seconds + " s");
        boiler.stepSecond();
        helper.assertTrue(!boiler.pumping(), "The float stops the pump");
        helper.assertTrue(boiler.fedMb() > 2500 && Math.abs(tankFull - tank.solution().waterMb() - boiler.fedMb()) < 1,
                "Every drop came out of the tank: fed " + boiler.fedMb());
        helper.assertTrue(!boiler.boiler().hardWater(), "Soda in the tank: soft feed");

        // an hour of work at 4 kW (1% engine: 400 kW of steam at full load, here about half, 0.4 mB a second),
        // starting just above the half mark: the level never leaves the band
        var drum = boiler.boiler();
        drum.restore(2100, drum.steamJoules(), drum.fuelJoules(), drum.fireWatts(), drum.scale(), false, true, true, 0);
        double fedBefore = boiler.fedMb();
        double low = 1;
        for (int second = 0; second < 3600; second++) {
            boiler.stepSecond();
            MechanicalNetwork.settle(helper.getLevel(), helper.absolutePos(enginePos));
            low = Math.min(low, boiler.boiler().waterFraction());
            if (converter.blownSeconds() > 60) {
                // keep the load on: a fresh heat for the blower
                converter.pour();
                clearDrops(helper);
                converter.accept(Steelmaking.standardPig(1000));
            }
        }
        helper.assertBlockPresent(IronworksModule.COPPER_BOILER.get(), boilerPos);
        helper.assertTrue(low > 0.45, "The water never fell far below the half mark: " + low);
        helper.assertTrue(boiler.fedMb() - fedBefore > 1000, "The pump made up what boiled away: " + (boiler.fedMb() - fedBefore));
        helper.assertTrue(boiler.boiler().waterFraction() > 0.5, "And an hour on there is more water than at the start");
        helper.assertTrue(boiler.boiler().scale() == 0, "Soft water leaves no scale");

        // an empty tank: the pump finds nothing, the level falls; a water block beside it feeds again, but hard
        tank.setSolution(Solution.EMPTY);
        var state = boiler.boiler();
        state.restore(1500, state.steamJoules(), state.fuelJoules(), state.fireWatts(), state.scale(), false, true, true, 0);
        double fed = boiler.fedMb();
        for (int second = 0; second < 20; second++) boiler.stepSecond();
        helper.assertTrue(boiler.pumping() && boiler.fedMb() == fed, "Below half the pump runs, but there is nothing to pump");
        helper.setBlock(boilerPos.south(), Blocks.WATER);
        for (int second = 0; second < 20; second++) boiler.stepSecond();
        helper.assertTrue(boiler.fedMb() > fed + 100 && boiler.boiler().hardWater(), "River water feeds it, and scales it");
        boiler.boiler().extinguish();
        helper.setBlock(boilerPos, Blocks.AIR);
        helper.assertTrue(total(dropped(helper, IronworksModule.BOILER_FEED_PUMP.get())) == 1, "The pump drops with the boiler");
        clearDrops(helper);
        for (BlockPos pos : List.of(boilerPos.south(), enginePos, blowerPos, blowerPos.east(), tankPos)) helper.setBlock(pos, Blocks.AIR);
        helper.succeed();
    }
}
