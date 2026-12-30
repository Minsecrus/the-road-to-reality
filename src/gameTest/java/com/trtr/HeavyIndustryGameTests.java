package com.trtr;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import com.mojang.authlib.GameProfile;
import com.trtr.chem.IronProperties;
import com.trtr.dressing.DressingMachineBlockEntity;
import com.trtr.dressing.DressingModule;
import com.trtr.geology.GeologyModule;
import com.trtr.ironworks.CokeOvenBlockEntity;
import com.trtr.ironworks.CrucibleSteelBlockEntity;
import com.trtr.multiblock.FurnaceBlockEntity;
import com.trtr.network.PowerSettlement;
import com.trtr.process.CoalGrades;
import com.trtr.process.CoalWashing;
import com.trtr.process.Coking;
import com.trtr.process.FurnaceFuel;
import com.trtr.chem.IronworksChemistry;
import com.trtr.life.LifeModule;
import com.trtr.life.SoilEvents;
import com.trtr.life.Soils;
import com.trtr.process.SoilRules;
import com.trtr.process.SoilRules.Soil;
import com.trtr.process.ThomasSlag;
import net.minecraft.world.level.block.CropBlock;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import com.trtr.geology.GeoOres;
import com.trtr.ironworks.BlastFurnaceBlockEntity;
import com.trtr.ironworks.FurnacePartBlock;
import com.trtr.lime.LimeModule;
import com.trtr.multiblock.Cell;
import com.trtr.multiblock.MasonryTags;
import com.trtr.process.BlastFurnaceRules;
import com.trtr.process.Ores;
import com.trtr.process.geo.OreType;
import net.minecraft.nbt.CompoundTag;
import com.trtr.component.MixtureNbt;
import net.minecraft.world.item.Items;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.level.ExplosionEvent;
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

    // ---- 3. the accidents: boiler explosion, tuyere burn-out, lining break-out

    private static final List<Vec3> EXPLOSIONS = new java.util.concurrent.CopyOnWriteArrayList<>();
    private static boolean listening;

    private static synchronized void listenForExplosions() {
        if (!listening) {
            listening = true;
            NeoForge.EVENT_BUS.addListener(ExplosionEvent.Detonate.class, event -> EXPLOSIONS.add(event.getExplosion().center()));
        }
    }

    private static boolean explodedAt(GameTestHelper helper, BlockPos relative) {
        Vec3 centre = Vec3.atCenterOf(helper.absolutePos(relative));
        return EXPLOSIONS.removeIf(where -> where.distanceToSqr(centre) < 0.01);
    }

    private static final BlockPos BOILER = new BlockPos(4, 2, 4);

    /** A fired boiler in the middle of a closed obsidian shell, so that what it does to its surroundings stays in the test. */
    private static BoilerBlockEntity shelledBoiler(GameTestHelper helper, Block block, boolean valve) {
        for (BlockPos pos : BlockPos.betweenClosed(BOILER.offset(-1, -1, -1), BOILER.offset(1, 1, 1))) {
            helper.setBlock(pos, pos.equals(BOILER) ? Blocks.AIR : Blocks.OBSIDIAN);
        }
        helper.setBlock(BOILER, block);
        BoilerBlockEntity boiler = helper.getBlockEntity(BOILER);
        boiler.boiler().addWater(2000, true);
        boiler.boiler().addFuel(100 * IronworksFuels.COAL_JOULES);
        boiler.boiler().setSafetyValve(valve);
        boiler.boiler().ignite();
        return boiler;
    }

    private static boolean shellWhole(GameTestHelper helper) {
        for (BlockPos pos : BlockPos.betweenClosed(BOILER.offset(-1, -1, -1), BOILER.offset(1, 1, 1))) {
            if (!pos.equals(BOILER) && !helper.getBlockState(pos).is(Blocks.OBSIDIAN)) return false;
        }
        return true;
    }

    /** A minute at full load, then the load is thrown off; returns the seconds the boiler lasted after that (-1: it held). */
    private static int throwOffTheLoad(GameTestHelper helper, BoilerBlockEntity boiler, int watch) {
        for (int second = 0; second < 60; second++) {
            boiler.stepSecond();
            boiler.boiler().draw(SteamRules.Engine.ATMOSPHERIC, 1);
        }
        helper.assertTrue(boiler.boiler().fireWatts() > 300_000, "The fire has come up to the load: " + boiler.boiler().fireWatts());
        for (int second = 1; second <= watch; second++) {
            boiler.stepSecond();
            if (!(helper.getLevel().getBlockEntity(helper.absolutePos(BOILER)) instanceof BoilerBlockEntity)) return second;
        }
        return -1;
    }

    @GameTest(template = "empty")
    public static void boilersExplodeOnOverpressureDryFiringAndScale(GameTestHelper helper) {
        listenForExplosions();
        clearDrops(helper);

        // with a safety valve the thrown-off load blows off through the valve
        BoilerBlockEntity safe = shelledBoiler(helper, IronworksModule.COPPER_BOILER.get(), true);
        helper.assertTrue(throwOffTheLoad(helper, safe, 60) == -1, "A safety valve holds the boiler");
        helper.assertTrue(safe.boiler().gaugeAtm() <= SteamRules.BoilerTier.COPPER.ratedGaugeAtm() * SteamRules.SAFETY_VALVE_FACTOR + 1e-9,
                "Pressure never passes 1.1 of rated: " + safe.boiler().gaugeAtm());
        helper.assertTrue(!explodedAt(helper, BOILER), "No explosion");
        safe.boiler().extinguish();

        // without one the fire keeps making steam nobody takes: 1.5 times rated, and it bursts
        BoilerBlockEntity unsafe = shelledBoiler(helper, IronworksModule.COPPER_BOILER.get(), false);
        int lasted = throwOffTheLoad(helper, unsafe, 60);
        helper.assertTrue(lasted > 2 && lasted < 30, "No safety valve: the boiler bursts seconds after the load is thrown off, " + lasted);
        helper.assertTrue(helper.getBlockState(BOILER).isAir() && explodedAt(helper, BOILER), "A real explosion where the boiler stood");
        helper.assertTrue(shellWhole(helper), "Obsidian holds it");

        // fired dry: thirty seconds, valve or no valve
        BoilerBlockEntity dry = shelledBoiler(helper, IronworksModule.IRON_BOILER.get(), true);
        var state = dry.boiler();
        state.restore(0, state.steamJoules(), state.fuelJoules(), state.fireWatts(), 0, false, true, true, 0);
        int seconds = 0;
        while (helper.getLevel().getBlockEntity(helper.absolutePos(BOILER)) instanceof BoilerBlockEntity && seconds < 100) {
            dry.stepSecond();
            seconds++;
        }
        helper.assertTrue(seconds == SteamRules.DRY_SECONDS, "Thirty seconds of fire under a dry boiler: " + seconds);
        helper.assertTrue(helper.getBlockState(BOILER).isAir() && explodedAt(helper, BOILER), "It explodes");

        // a dry boiler that gets water in time is saved
        BoilerBlockEntity saved = shelledBoiler(helper, IronworksModule.IRON_BOILER.get(), true);
        state = saved.boiler();
        state.restore(0, state.steamJoules(), state.fuelJoules(), state.fireWatts(), 0, false, true, true, 0);
        for (int second = 0; second < SteamRules.DRY_SECONDS - 5; second++) saved.stepSecond();
        saved.addWater(Solution.water(1000));
        for (int second = 0; second < 60; second++) saved.stepSecond();
        helper.assertBlockPresent(IronworksModule.IRON_BOILER.get(), BOILER);
        saved.boiler().extinguish();

        // scale: hard water furs the tubes up; at half the heating surface gone the plates overheat
        BoilerBlockEntity scaled = shelledBoiler(helper, IronworksModule.STEEL_BOILER.get(), true);
        state = scaled.boiler();
        state.restore(2000, 0, state.fuelJoules(), 0, SteamRules.SCALE_LIMIT - 5 * SteamRules.SCALE_PER_SECOND, true, true, true, 0);
        seconds = 0;
        while (helper.getLevel().getBlockEntity(helper.absolutePos(BOILER)) instanceof BoilerBlockEntity && seconds < 100) {
            scaled.stepSecond();
            seconds++;
        }
        helper.assertTrue(seconds >= 4 && seconds <= 7, "Hard water takes the scale over the limit: " + seconds);
        helper.assertTrue(helper.getBlockState(BOILER).isAir() && explodedAt(helper, BOILER), "And the boiler goes");
        // the same boiler on soft water does not scale
        BoilerBlockEntity soft = shelledBoiler(helper, IronworksModule.STEEL_BOILER.get(), true);
        state = soft.boiler();
        state.restore(2000, 0, state.fuelJoules(), 0, SteamRules.SCALE_LIMIT - 5 * SteamRules.SCALE_PER_SECOND, false, true, true, 0);
        for (int second = 0; second < 60; second++) soft.stepSecond();
        helper.assertBlockPresent(IronworksModule.STEEL_BOILER.get(), BOILER);
        soft.boiler().extinguish();
        helper.assertTrue(shellWhole(helper) && EXPLOSIONS.stream().noneMatch(
                where -> where.distanceToSqr(Vec3.atCenterOf(helper.absolutePos(BOILER))) < 0.01), "Three explosions, no more");
        for (BlockPos pos : BlockPos.betweenClosed(BOILER.offset(-1, -1, -1), BOILER.offset(1, 1, 1))) helper.setBlock(pos, Blocks.AIR);
        clearDrops(helper);
        helper.succeed();
    }

    private static final BlockPos CORE = new BlockPos(4, 1, 4);
    private static final BlockPos TUYERE = CORE.offset(2, 1, 0);
    private static final BlockPos TAP = CORE.offset(0, 1, -2);
    private static final BlockPos NOTCH = CORE.offset(-2, 1, 0);
    private static final int SHAFT = 7;
    private static final BlockPos BELL = CORE.above(SHAFT + 1);

    private static void clearAbove(GameTestHelper helper) {
        for (BlockPos pos : BlockPos.betweenClosed(new BlockPos(0, 5, 0), new BlockPos(8, 15, 8))) {
            if (!helper.getBlockState(pos).isAir()) helper.setBlock(pos, Blocks.AIR);
        }
    }

    /** The 3x3 shaft seven high of IronworksGameTests: firebrick, one tuyere, tap hole, slag notch, bell. */
    private static BlastFurnaceBlockEntity blastFurnace(GameTestHelper helper) {
        BlockState brick = LimeModule.MORTARED_REFRACTORY_BRICKS.get().defaultBlockState().setValue(MasonryTags.CURED, true);
        for (int dx = -1; dx <= 1; dx++) {
            for (int dz = -1; dz <= 1; dz++) helper.setBlock(CORE.offset(dx, 0, dz), brick);
        }
        helper.setBlock(CORE, IronworksModule.BLAST_FURNACE_HEARTH.get());
        for (int y = 1; y <= SHAFT; y++) {
            for (int a = -1; a <= 1; a++) {
                helper.setBlock(CORE.offset(a, y, -2), brick);
                helper.setBlock(CORE.offset(a, y, 2), brick);
                helper.setBlock(CORE.offset(-2, y, a), brick);
                helper.setBlock(CORE.offset(2, y, a), brick);
            }
        }
        helper.setBlock(TUYERE, IronworksModule.BLAST_TUYERE.get().defaultBlockState().setValue(FurnacePartBlock.FACING, Direction.EAST));
        helper.setBlock(TAP, IronworksModule.IRON_TAP_HOLE.get().defaultBlockState().setValue(FurnacePartBlock.FACING, Direction.NORTH));
        helper.setBlock(NOTCH, IronworksModule.SLAG_NOTCH.get().defaultBlockState().setValue(FurnacePartBlock.FACING, Direction.WEST));
        helper.setBlock(BELL, IronworksModule.CHARGING_BELL.get());
        return helper.getBlockEntity(CORE);
    }

    private static void blastFor(BlastFurnaceBlockEntity furnace, int seconds) {
        for (int second = 0; second < seconds; second++) {
            furnace.blast(1, 293);
            furnace.stepSecond();
        }
    }

    @GameTest(template = "empty", timeoutTicks = 600)
    public static void untappedIronBurnsOutTheTuyere(GameTestHelper helper) {
        clearAbove(helper);
        clearDrops(helper);
        BlastFurnaceBlockEntity furnace = blastFurnace(helper);
        helper.assertTrue(furnace.ready() && furnace.tuyereCount() == 1, "A small furnace with one tuyere: " + furnace.scan().failure());
        FakePlayer player = player(helper);
        for (int round = 0; round < 12; round++) {
            use(helper, player, GeoOres.chunk(OreType.HEMATITE, Ores.Grade.MEDIUM), BELL);
            use(helper, player, new ItemStack(IronworksModule.COKE.get(), 12), BELL);
            use(helper, player, new ItemStack(LimeModule.LIMESTONE_ITEM.get()), BELL);
        }
        use(helper, player, new ItemStack(Items.TORCH), CORE);
        blastFor(furnace, BlastFurnaceRules.BLOW_IN_SECONDS + 120);
        helper.assertTrue(furnace.stateKey().equals("running") && furnace.hearthIronMol() > 20, "Making iron: " + furnace.stateKey());
        helper.assertBlockPresent(IronworksModule.BLAST_TUYERE.get(), TUYERE);

        // nobody taps: the hearth fills to just under its forty ingots (the days of smelting in between are skipped)
        CompoundTag tag = furnace.saveWithoutMetadata(helper.getLevel().registryAccess());
        Mixture nearlyFull = furnace.hearthIron().scaled((BlastFurnaceBlockEntity.HEARTH_IRON_MOL - 1) / furnace.hearthIronMol());
        tag.put("iron", MixtureNbt.write(nearlyFull));
        furnace.loadWithComponents(tag, helper.getLevel().registryAccess());
        helper.assertTrue(Math.abs(furnace.hearthIronMol() - 399) < 1e-6 && furnace.isLit(), "Thirty-nine ingots and nine tenths in the hearth");
        blastFor(furnace, 1);
        helper.assertBlockPresent(IronworksModule.BLAST_TUYERE.get(), TUYERE);
        int seconds = 1;
        while (helper.getBlockState(TUYERE).is(IronworksModule.BLAST_TUYERE.get()) && seconds < 60) {
            blastFor(furnace, 1);
            seconds++;
        }
        helper.assertTrue(helper.getBlockState(TUYERE).isAir(), "The iron rises to the tuyere and burns it out after " + seconds + " s");
        helper.assertTrue(furnace.hearthIronMol() > BlastFurnaceBlockEntity.HEARTH_IRON_MOL, "Over forty ingots: " + furnace.hearthIronMol());
        helper.assertTrue(total(dropped(helper, IronworksModule.BLAST_TUYERE.get().asItem())) == 0, "The tuyere is gone, not dropped");
        // the hole in the wall stops the furnace: it blows out and has to be repaired and blown in again
        double held = furnace.hearthIronMol();
        blastFor(furnace, 5);
        helper.assertTrue(!furnace.ready() && !furnace.isLit() && furnace.tuyereCount() == 0, "The furnace is out: " + furnace.stateKey());
        helper.assertTrue(Math.abs(furnace.hearthIronMol() - held) < 1e-9, "No more iron is made");
        helper.setBlock(TUYERE, IronworksModule.BLAST_TUYERE.get().defaultBlockState().setValue(FurnacePartBlock.FACING, Direction.EAST));
        helper.assertTrue(furnace.ready() && furnace.tuyereCount() == 1 && !furnace.blownIn(), "A new tuyere makes it whole, but cold");

        // tapped in time, the same furnace keeps its tuyere
        tag = furnace.saveWithoutMetadata(helper.getLevel().registryAccess());
        tag.put("iron", MixtureNbt.write(nearlyFull.scaled(0.5)));
        furnace.loadWithComponents(tag, helper.getLevel().registryAccess());
        use(helper, player, new ItemStack(Items.TORCH), CORE);
        blastFor(furnace, BlastFurnaceRules.BLOW_IN_SECONDS + 60);
        helper.assertTrue(furnace.isLit() && furnace.hearthIronMol() < BlastFurnaceBlockEntity.HEARTH_IRON_MOL, "Half full and running");
        helper.assertBlockPresent(IronworksModule.BLAST_TUYERE.get(), TUYERE);
        furnace.blowOut();
        for (BlockPos pos : BlockPos.betweenClosed(new BlockPos(1, 1, 1), new BlockPos(7, 4, 7))) helper.setBlock(pos, Blocks.AIR);
        clearAbove(helper);
        clearDrops(helper);
        helper.succeed();
    }

    /** Blows heats of standard pig until the vessel is gone; returns how many it poured. */
    private static int heatsUntilBreakOut(GameTestHelper helper, BlockPos pos, ConverterBlockEntity converter, double lime, int limit) {
        int poured = 0;
        double before = 1;
        while (poured < limit) {
            if (lime > 0) converter.use(player(helper), InteractionHand.MAIN_HAND, new ItemStack(LimeModule.QUICKLIME.get(), (int) lime));
            converter.accept(Steelmaking.standardPig(1000));
            int guard = 0;
            while (converter.phase() != Steelmaking.Phase.END && guard++ < 300) {
                converter.blow(1);
                if (!(helper.getLevel().getBlockEntity(helper.absolutePos(pos)) instanceof ConverterBlockEntity)) return poured;
            }
            helper.assertTrue(converter.liningLeft() < before, "Every heat eats lining: " + converter.liningLeft());
            before = converter.liningLeft();
            converter.pour();
            clearDrops(helper);
            poured++;
        }
        return poured;
    }

    @GameTest(template = "empty")
    public static void wrongSlagEatsThroughTheConverterLining(GameTestHelper helper) {
        clearDrops(helper);
        // a basic (dolomite) lining blown without lime: the silica of every heat goes into the lining
        BlockPos basicPos = new BlockPos(2, 1, 2);
        ConverterBlockEntity basic = place(helper, basicPos, IronworksModule.BASIC_CONVERTER.get().defaultBlockState());
        helper.assertTrue(basic.lining() == Cell.Lining.BASIC && basic.liningLeft() == 1, "A new dolomite lining");
        int heats = heatsUntilBreakOut(helper, basicPos, basic, 0, 40);
        helper.assertTrue(heats >= 15 && heats <= 22, "About nineteen unlimed heats and the lining is through: " + heats);
        helper.assertTrue(helper.getBlockState(basicPos).isAir(), "The vessel is lost");
        helper.assertTrue(total(dropped(helper, ForgeModule.WROUGHT_IRON_BAR.get())) == 0
                && total(dropped(helper, IronworksModule.BASIC_CONVERTER.get().asItem())) == 0, "And the heat with it: nothing to pick up");

        // an acid (silica) lining with lime thrown in: the lime eats it, faster
        BlockPos acidPos = new BlockPos(6, 1, 2);
        ConverterBlockEntity acid = place(helper, acidPos, IronworksModule.ACID_CONVERTER.get().defaultBlockState());
        int limed = heatsUntilBreakOut(helper, acidPos, acid, 16, 40);
        helper.assertTrue(limed >= 1 && limed <= 6, "A basic charge of lime in a silica-lined vessel: through after " + limed + " heats");
        helper.assertTrue(helper.getBlockState(acidPos).isAir(), "That vessel is lost too");

        // the right slag for the lining costs nothing
        BlockPos rightPos = new BlockPos(6, 1, 6);
        ConverterBlockEntity right = place(helper, rightPos, IronworksModule.ACID_CONVERTER.get().defaultBlockState());
        for (int heat = 0; heat < 5; heat++) {
            right.accept(Steelmaking.standardPig(1000));
            int guard = 0;
            while (right.phase() != Steelmaking.Phase.END && guard++ < 300) right.blow(1);
            right.pour();
            clearDrops(helper);
        }
        helper.assertTrue(right.liningLeft() == 1, "Acid heats in an acid vessel: lining untouched");
        helper.setBlock(rightPos, Blocks.AIR);
        clearDrops(helper);
        helper.succeed();
    }

    // ---- 4. Thomas phosphate: from the phosphorus of the pig to the field

    @GameTest(template = "empty")
    public static void basicSlagOfHighPhosphorusIronFeedsTheField(GameTestHelper helper) {
        clearDrops(helper);
        assertPricedAndTraded(helper, "trtr:thomas_phosphate", 6);
        FakePlayer player = player(helper);
        Mixture pig = Steelmaking.pig(1000, 3.8, 0.6, 1.0, 1.8);
        double phosphorus = 4 * pig.amountOf(IronworksChemistry.PHOSPHORUS);

        // a basic converter, limed, blown through the afterblow
        BlockPos converterPos = new BlockPos(2, 1, 2);
        ConverterBlockEntity converter = place(helper, converterPos, IronworksModule.BASIC_CONVERTER.get().defaultBlockState());
        converter.accept(pig);
        helper.assertTrue(converter.status().getString().contains("0") && ThomasSlag.limeNeeded(converter.bath()) > 50,
                "The vessel says how much lime the phosphorus wants: " + ThomasSlag.limeNeeded(converter.bath()));
        use(helper, player, new ItemStack(LimeModule.QUICKLIME.get(), 8), converterPos);
        helper.assertTrue(converter.bath().amountOf(TRTRSubstances.CALCIUM_OXIDE) >= ThomasSlag.limeNeeded(converter.bath()), "Eight lumps of quicklime are enough");
        int guard = 0;
        while (converter.phase() != Steelmaking.Phase.END && guard++ < 400) converter.blow(1);
        helper.assertTrue(converter.bath().amountOf(IronworksChemistry.PHOSPHORUS) < 1e-6, "The afterblow cleared the phosphorus");
        converter.pour();
        List<ItemStack> phosphate = dropped(helper, LifeModule.THOMAS_PHOSPHATE.get());
        int pieces = total(phosphate);
        helper.assertTrue(pieces == 17 && pieces == (int) Math.floor(ThomasSlag.phosphateFrom(pig)), "Seventeen pieces of Thomas phosphate: " + pieces);
        helper.assertTrue(Math.abs(ThomasSlag.phosphorusIn(pieces) - phosphorus) < 2.0,
                "They hold the phosphorus the pig brought: " + ThomasSlag.phosphorusIn(pieces) + " of " + phosphorus + " mol");
        ItemStack bar = dropped(helper, ForgeModule.WROUGHT_IRON_BAR.get()).getFirst();
        helper.assertTrue(com.trtr.process.CastIron.massPercent(Compositions.of(bar), com.trtr.chem.Element.P) < 0.01, "And the steel is free of it");

        // too little lime: fewer pieces, phosphorus left in the steel
        clearDrops(helper);
        converter.accept(pig);
        use(helper, player, new ItemStack(LimeModule.QUICKLIME.get(), 2), converterPos);
        double lime = converter.bath().amountOf(TRTRSubstances.CALCIUM_OXIDE);
        guard = 0;
        while (converter.phase() != Steelmaking.Phase.END && converter.phase() != Steelmaking.Phase.OVERBLOWN && guard++ < 400) converter.blow(1);
        converter.pour();
        int fewer = total(dropped(helper, LifeModule.THOMAS_PHOSPHATE.get()));
        helper.assertTrue(fewer < pieces && fewer == (int) Math.floor(ThomasSlag.phosphateFrom(pig, lime) + 1e-9), "Short of lime, short of phosphate: " + fewer);
        ItemStack coldShort = dropped(helper, ForgeModule.WROUGHT_IRON_BAR.get()).getFirst();
        helper.assertTrue(com.trtr.process.CastIron.massPercent(Compositions.of(coldShort), com.trtr.chem.Element.P) > 0.3, "The rest is in the steel");
        clearDrops(helper);

        // on the field, through the life module's fertiliser system: a phosphorus-starved field recovers
        BlockPos fieldPos = new BlockPos(6, 1, 6);
        BlockPos field = helper.absolutePos(fieldPos);
        helper.setBlock(fieldPos, Blocks.FARMLAND);
        helper.assertTrue(Soils.fertilizerOf(phosphate.getFirst()) == SoilRules.Fertilizer.THOMAS_PHOSPHATE, "The life module knows the slag as a fertiliser");
        Soils.set(helper.getLevel(), field, new Soil(70, 5, 70, 6.0, 1, false, SoilRules.NOT_FALLOW));
        helper.setBlock(fieldPos.above(), Blocks.WHEAT.defaultBlockState().setValue(CropBlock.AGE, 7));
        double starved = SoilEvents.yieldFactor(helper.getLevel(), helper.absolutePos(fieldPos.above()));
        helper.assertTrue(starved < 0.5, "Wheat on a field without phosphorus yields poorly: " + starved);
        ItemStack held = phosphate.getFirst().copyWithCount(2);
        player.setItemInHand(InteractionHand.MAIN_HAND, held);
        BlockPos crop = helper.absolutePos(fieldPos.above());
        var event = new PlayerInteractEvent.RightClickBlock(player, InteractionHand.MAIN_HAND, crop,
                new BlockHitResult(Vec3.atCenterOf(crop), Direction.UP, crop, false));
        NeoForge.EVENT_BUS.post(event);
        Soil fed = Soils.get(helper.getLevel(), field);
        helper.assertTrue(event.isCanceled() && held.getCount() == 1, "One piece is spread on the crop");
        helper.assertTrue(Math.abs(fed.p() - 40) < 1e-9 && Math.abs(fed.ph() - 6.3) < 1e-9 && fed.n() == 70, "P +35, pH +0.3: " + fed);
        double better = SoilEvents.yieldFactor(helper.getLevel(), crop);
        helper.assertTrue(better > starved + 0.3, "The wheat does better at once: " + starved + " -> " + better);
        NeoForge.EVENT_BUS.post(new PlayerInteractEvent.RightClickBlock(player, InteractionHand.MAIN_HAND, crop,
                new BlockHitResult(Vec3.atCenterOf(crop), Direction.UP, crop, false)));
        double restored = SoilEvents.yieldFactor(helper.getLevel(), crop);
        helper.assertTrue(held.isEmpty() && restored == 1.0, "A second piece and it yields in full: " + restored);
        helper.setBlock(fieldPos.above(), Blocks.AIR);
        helper.setBlock(fieldPos, Blocks.AIR);
        helper.setBlock(converterPos, Blocks.AIR);
        clearDrops(helper);
        helper.succeed();
    }

    // ---- 5. coal grades and coal washing

    private static final PowerSettlement.Result FULL = new PowerSettlement.Result(10_000, 300, 300, 0, 1);

    @GameTest(template = "empty")
    public static void ligniteAndAnthraciteBurnAsTheirGradeAndOnlyCakingCoalCokes(GameTestHelper helper) {
        clearAbove(helper);
        clearDrops(helper);
        assertPricedAndTraded(helper, "trtr:lignite", 4);
        assertPricedAndTraded(helper, "trtr:anthracite", 6);
        FakePlayer player = player(helper);
        ItemStack lignite = new ItemStack(GeologyModule.LIGNITE.get());
        ItemStack anthracite = new ItemStack(GeologyModule.ANTHRACITE.get());
        helper.assertTrue(FurnaceBlockEntity.fuelOf(lignite) == CoalGrades.LIGNITE && FurnaceBlockEntity.fuelOf(anthracite) == CoalGrades.ANTHRACITE
                && FurnaceBlockEntity.fuelOf(new ItemStack(Items.COAL)) == IronworksFuels.COAL, "The seam drops are fuels of their own grade");
        helper.assertTrue(CoalGrades.moisture(Compositions.of(lignite)) > 0.25 && CoalGrades.moisture(Compositions.of(anthracite)) == 0,
                "Lignite is a third water");

        // the boiler: heat by the grade; anthracite only onto a fire that is already burning
        BlockPos boilerPos = new BlockPos(1, 1, 1);
        BoilerBlockEntity boiler = place(helper, boilerPos, IronworksModule.COPPER_BOILER.get().defaultBlockState());
        use(helper, player, anthracite.copyWithCount(3), boilerPos);
        helper.assertTrue(player.getMainHandItem().getCount() == 3 && boiler.boiler().fuelJoules() == 0, "Anthracite does not go on a cold grate");
        use(helper, player, lignite.copyWithCount(2), boilerPos);
        helper.assertTrue(player.getMainHandItem().getCount() == 1 && Math.abs(boiler.boiler().fuelJoules() - 2.08e6) < 0.03e6,
                "A lump of lignite is 2.1 MJ, less than a piece of firewood: " + boiler.boiler().fuelJoules());
        boiler.boiler().addWater(2000, true);
        boiler.boiler().setSafetyValve(true);
        use(helper, player, new ItemStack(Items.TORCH), boilerPos);
        helper.assertTrue(boiler.boiler().lit(), "Lignite lights from a torch");
        double before = boiler.boiler().fuelJoules();
        use(helper, player, anthracite.copyWithCount(3), boilerPos);
        helper.assertTrue(player.getMainHandItem().getCount() == 2 && Math.abs(boiler.boiler().fuelJoules() - before - 3.81e6) < 0.03e6,
                "On the burning fire anthracite goes in at 3.8 MJ a lump");
        boiler.boiler().extinguish();
        helper.setBlock(boilerPos, Blocks.AIR);

        // a furnace: a bed of anthracite will not light from a torch; kindling on top heats the hearth and it takes over
        BlockPos furnacePos = new BlockPos(4, 1, 4);
        helper.setBlock(furnacePos, IronworksModule.CRUCIBLE_STEEL_FURNACE.get());
        for (int i = 1; i <= 6; i++) helper.setBlock(furnacePos.above(i), LimeModule.REFRACTORY_BRICKS.get());
        CrucibleSteelBlockEntity furnace = helper.getBlockEntity(furnacePos);
        for (int i = 0; i < 4; i++) use(helper, player, anthracite.copy(), furnacePos);
        helper.assertTrue(furnace.fuelCount() == 4, "Anthracite is fuel in any furnace");
        use(helper, player, new ItemStack(Items.TORCH), furnacePos);
        helper.assertTrue(!furnace.isLit(), "A torch will not light a bed of anthracite");
        for (int i = 0; i < 2; i++) use(helper, player, new ItemStack(TRTRItems.FIREWOOD.get()), furnacePos);
        use(helper, player, new ItemStack(Items.TORCH), furnacePos);
        helper.assertTrue(furnace.isLit(), "With firewood on top it lights");
        furnace.stepSecond();
        helper.assertTrue(furnace.furnace().burning() == FurnaceFuel.FIREWOOD, "The wood burns first");
        int seconds = 0;
        while (furnace.furnace().burning() != CoalGrades.ANTHRACITE && seconds++ < 600) furnace.stepSecond();
        helper.assertTrue(furnace.furnace().burning() == CoalGrades.ANTHRACITE && furnace.temperature() >= CoalGrades.ANTHRACITE_KINDLING_K,
                "Once the hearth is past 700 K the anthracite catches: " + furnace.temperature());
        for (int second = 0; second < 200; second++) furnace.stepSecond();
        double hard = furnace.temperature();
        helper.assertTrue(furnace.isLit() && hard > 1300, "A hard, hot fire: " + hard);
        furnace.furnace().extinguish();
        helper.setBlock(furnacePos, Blocks.AIR);
        clearAbove(helper);

        // the coke oven takes caking coal only
        BlockPos ovenPos = new BlockPos(6, 1, 6);
        helper.setBlock(ovenPos, IronworksModule.BEEHIVE_OVEN.get());
        brickChamber(helper, ovenPos);
        CokeOvenBlockEntity oven = helper.getBlockEntity(ovenPos);
        helper.assertTrue(oven.structureValid() && oven.capacity() == 10, "A one-block beehive oven: " + oven.scan().failure());
        use(helper, player, lignite.copyWithCount(4), ovenPos);
        helper.assertTrue(player.getMainHandItem().getCount() == 4 && oven.coal() == 0, "Lignite does not cake: the oven will not take it");
        use(helper, player, anthracite.copyWithCount(4), ovenPos);
        helper.assertTrue(player.getMainHandItem().getCount() == 4 && oven.coal() == 0, "Nor anthracite");
        use(helper, player, new ItemStack(Items.COAL, 4), ovenPos);
        helper.assertTrue(player.getMainHandItem().getCount() == 3 && oven.coal() == 1, "Bituminous coal it takes");
        helper.setBlock(ovenPos, Blocks.AIR);
        for (BlockPos pos : BlockPos.betweenClosed(ovenPos.offset(-1, 1, -1), ovenPos.offset(1, 2, 1))) helper.setBlock(pos, Blocks.AIR);
        clearDrops(helper);
        helper.succeed();
    }

    /** A closed one-block brick chamber above the core. */
    private static void brickChamber(GameTestHelper helper, BlockPos core) {
        BlockPos cavity = core.above();
        for (Direction side : Direction.Plane.HORIZONTAL) helper.setBlock(cavity.relative(side), Blocks.BRICKS);
        helper.setBlock(cavity.above(), Blocks.BRICKS);
    }

    @GameTest(template = "empty")
    public static void washedCoalMakesLowSulfurCoke(GameTestHelper helper) {
        clearAbove(helper);
        clearDrops(helper);
        assertPricedAndTraded(helper, "trtr:washed_coal", 6);
        helper.assertTrue(Double.isFinite(Economy.global().baseValue("trtr:coal_refuse", 6))
                && Double.isFinite(Economy.global().baseValue("trtr:coke", 6)), "Refuse and coke have a price too");
        helper.assertTrue(Economy.global().baseValue("trtr:washed_coal", 6) > Economy.global().baseValue("minecraft:coal", 6), "Washing adds to the price");
        FakePlayer player = player(helper);

        // the jig: coal floats, pyrite and shale sink
        BlockPos jigPos = new BlockPos(2, 1, 2);
        DressingMachineBlockEntity jig = place(helper, jigPos, facing(DressingModule.JIG.get(), Direction.NORTH));
        helper.assertTrue(jig.wants(new ItemStack(Items.COAL)) && !jig.wants(new ItemStack(GeologyModule.LIGNITE.get())), "The jig takes bituminous coal");
        use(helper, player, new ItemStack(Items.COAL, 12), jigPos);
        helper.assertTrue(player.getMainHandItem().isEmpty() && jig.input().getCount() == 12, "Twelve coal in the jig");
        helper.assertTrue(!jig.hasWater() && jig.demandWatts() == 0, "No water, no washing");
        helper.setBlock(jigPos.above(), FluidModule.block(VesselKind.LARGE_BARREL));
        VesselBlockEntity tub = helper.getBlockEntity(jigPos.above());
        tub.setSolution(Solution.water(4000));
        helper.assertTrue(jig.hasWater() && jig.demandWatts() == 300, "With water it asks for its 300 W");
        for (int second = 0; second < 24; second++) jig.settled(FULL);
        helper.assertTrue(jig.input().isEmpty() && jig.output().is(IronworksModule.WASHED_COAL.get()) && jig.output().getCount() == 12
                && jig.tailings().is(IronworksModule.COAL_REFUSE.get()) && jig.tailings().getCount() == 12,
                "Twelve washed coal and twelve lots of refuse: " + jig.output() + ", " + jig.tailings());
        helper.assertTrue(Math.abs(4000 - tub.solution().waterMb() - 12 * DressingMachineBlockEntity.WET_WATER_MB) < 1, "Fifty mB of water a lump");
        Mixture raw = Compositions.of(new ItemStack(Items.COAL));
        Mixture clean = Compositions.of(jig.output());
        Mixture refuse = Compositions.of(jig.tailings());
        helper.assertTrue(Math.abs(Coking.sulfurMol(clean) - 0.4 * Coking.sulfurMol(raw)) < 1e-9, "Six tenths of the sulfur are out: " + Coking.sulfurMol(clean));
        helper.assertTrue(clean.amountOf(TRTRSubstances.SILICA) < 0.51 * raw.amountOf(TRTRSubstances.SILICA), "And half the ash");
        helper.assertTrue(Math.abs(clean.amountOf(TRTRSubstances.CARBON) + refuse.amountOf(TRTRSubstances.CARBON) - raw.amountOf(TRTRSubstances.CARBON)) < 1e-9
                && Math.abs(Coking.sulfurMol(clean) + Coking.sulfurMol(refuse) - Coking.sulfurMol(raw)) < 1e-9, "Nothing made, nothing lost");
        helper.assertTrue(jig.tailings().is(net.minecraft.tags.ItemTags.create(net.minecraft.resources.ResourceLocation.fromNamespaceAndPath(TRTR.MODID, "waste/fouls_water"))),
                "The refuse is waste that fouls water");
        helper.assertTrue(FurnaceBlockEntity.fuelOf(jig.output()) == CoalGrades.WASHED_COAL, "Washed coal still burns");
        use(helper, player, ItemStack.EMPTY, jigPos);
        ItemStack washed = ItemStack.EMPTY;
        for (int slot = 0; slot < player.getInventory().getContainerSize(); slot++) {
            if (player.getInventory().getItem(slot).is(IronworksModule.WASHED_COAL.get())) washed = player.getInventory().getItem(slot);
        }
        helper.assertTrue(washed.getCount() == 12, "Taken out by hand");

        // the oven: a charge is one kind of coal; washed coal comes out as coke with its own, cleaner composition
        BlockPos ovenPos = new BlockPos(6, 1, 6);
        helper.setBlock(ovenPos, IronworksModule.BEEHIVE_OVEN.get());
        brickChamber(helper, ovenPos);
        CokeOvenBlockEntity oven = helper.getBlockEntity(ovenPos);
        for (int i = 0; i < 10; i++) use(helper, player, washed, ovenPos);
        helper.assertTrue(oven.coal() == 10 && oven.washedCharge() && washed.getCount() == 2, "Ten washed coal fill the oven");
        helper.assertTrue(!oven.chargeCoal(false), "Full");
        use(helper, player, new ItemStack(Items.TORCH), ovenPos);
        for (int second = 0; second < Coking.COKING_SECONDS; second++) oven.stepSecond();
        helper.assertTrue(!oven.coking() && oven.coke() == 7 && oven.cleanCoke() == 7, "Seven coke from ten washed coal: " + oven.coke());
        // a second, raw charge on top of the clean coke still in the oven: the two cokes stay apart
        helper.assertTrue(oven.chargeCoal(false) && !oven.chargeCoal(true) && oven.chargeCoal(false), "Raw and washed coal do not mix in one charge");
        use(helper, player, ItemStack.EMPTY, ovenPos);
        ItemStack coke = ItemStack.EMPTY;
        for (int slot = 0; slot < player.getInventory().getContainerSize(); slot++) {
            if (player.getInventory().getItem(slot).is(IronworksModule.COKE.get())) coke = player.getInventory().getItem(slot);
        }
        helper.assertTrue(coke.getCount() == 7 && oven.coke() == 0 && IronworksModule.isCoke(coke), "Seven lumps of coke drawn");
        Mixture plainCoke = Compositions.of(new ItemStack(IronworksModule.COKE.get()));
        Mixture cleanCoke = Compositions.of(coke);
        helper.assertTrue(Math.abs(cleanCoke.amountOf(TRTRSubstances.CARBON) - 10) < 1e-9, "The same ten mol of carbon a lump");
        helper.assertTrue(Math.abs(cleanCoke.amountOf(TRTRSubstances.TROILITE) / plainCoke.amountOf(TRTRSubstances.TROILITE) - 0.4) < 0.02,
                "Four tenths of the sulfur of ordinary coke: " + cleanCoke.amountOf(TRTRSubstances.TROILITE));
        helper.assertTrue(cleanCoke.amountOf(TRTRSubstances.SILICA) < 0.51 * plainCoke.amountOf(TRTRSubstances.SILICA), "Half the ash");

        // and in the blast furnace less sulfur reaches the iron
        Mixture ore = Compositions.of(GeoOres.chunk(OreType.HEMATITE, Ores.Grade.MEDIUM));
        Mixture flux = Compositions.of(new ItemStack(LimeModule.LIMESTONE_ITEM.get()));
        var dirty = BlastFurnaceRules.solve(new BlastFurnaceRules.Burden(ore, plainCoke.scaled(12), flux), 293, 7, 1);
        // less ash in the coke wants less limestone: with the old flux the slag would be too limy and the hearth would freeze
        var limy = BlastFurnaceRules.solve(new BlastFurnaceRules.Burden(ore, cleanCoke.scaled(12), flux), 293, 7, 1);
        helper.assertTrue(limy.basicity() > dirty.basicity(), "Cleaner coke, more basic slag on the same flux: " + limy.basicity());
        var cleaner = BlastFurnaceRules.solve(new BlastFurnaceRules.Burden(ore, cleanCoke.scaled(12), flux.scaled(0.8)), 293, 7, 1);
        helper.assertTrue(IronProperties.ironMol(cleaner.hotMetal()) > 0 && IronProperties.ironMol(dirty.hotMetal()) > 0,
                "Both burdens make iron: " + dirty.state() + ", " + cleaner.state() + " at basicity " + cleaner.basicity());
        double dirtySulfur = dirty.hotMetal().amountOf(TRTRSubstances.TROILITE) / IronProperties.ironMol(dirty.hotMetal());
        double cleanSulfur = cleaner.hotMetal().amountOf(TRTRSubstances.TROILITE) / IronProperties.ironMol(cleaner.hotMetal());
        helper.assertTrue(dirtySulfur > 0 && cleanSulfur < 0.6 * dirtySulfur, "Pig iron from washed-coal coke carries less sulfur: " + cleanSulfur + " against " + dirtySulfur);

        // breaking the oven gives the raw charge back
        helper.setBlock(ovenPos, Blocks.AIR);
        helper.assertTrue(total(dropped(helper, Items.COAL)) == 2, "The two raw coal of the second charge drop");
        for (BlockPos pos : BlockPos.betweenClosed(ovenPos.offset(-1, 1, -1), ovenPos.offset(1, 2, 1))) helper.setBlock(pos, Blocks.AIR);
        helper.setBlock(jigPos, Blocks.AIR);
        helper.setBlock(jigPos.above(), Blocks.AIR);
        clearDrops(helper);
        helper.succeed();
    }
}
