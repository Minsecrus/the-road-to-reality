package com.trtr;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import com.mojang.authlib.GameProfile;
import com.trtr.chem.IronProperties;
import com.trtr.ironworks.CokeOvenBlockEntity;
import com.trtr.process.Coking;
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
import com.trtr.chem.Solution;
import com.trtr.ironworks.BoilerBlockEntity;
import com.trtr.process.SteamRules;
import com.trtr.chem.Mixture;
import com.trtr.component.Compositions;
import com.trtr.forge.ForgeModule;
import com.trtr.ironworks.ConverterBlockEntity;
import com.trtr.ironworks.DeviceBlock;
import com.trtr.ironworks.IronworksModule;
import com.trtr.power.MechanicalBlockEntity;
import com.trtr.process.FurnaceFuel;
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

    private static ItemStack pigs(int count) {
        return IronworksModule.pigIngot(Steelmaking.standardPig(Steelmaking.INGOT_FE_MOL)).copyWithCount(count);
    }

    // ---- 1. cold pig iron in the converter

    @GameTest(template = "empty")
    public static void aFrozenHeatIsDugOutOfTheConverterWithItsIron(GameTestHelper helper) {
        clearDrops(helper);
        FakePlayer player = player(helper);

        BlockPos chilledPos = new BlockPos(7, 1, 2);
        ConverterBlockEntity chilled = place(helper, chilledPos, IronworksModule.ACID_CONVERTER.get().defaultBlockState());
        chilled.accept(Steelmaking.standardPig(850));
        use(helper, player, pigs(15), chilledPos);
        helper.assertTrue(Math.abs(chilled.coldIronMol() - 150) < 1e-6, "Fifteen cold pigs");
        int guard = 0;
        while (!chilled.frozen() && guard++ < 400) chilled.blow(1);
        helper.assertTrue(chilled.frozen() && guard < 30, "Too much cold metal chills the heat within seconds: " + guard);
        int blown = chilled.blownSeconds();
        chilled.blow(1);
        helper.assertTrue(chilled.blownSeconds() == blown && !chilled.wantsBlast(), "A frozen heat cannot be blown");
        helper.assertTrue(chilled.pour() == 0 && chilled.accept(Steelmaking.standardPig(10)) == 0, "Nor poured, nor topped up");
        helper.assertTrue(!helper.getBlockState(chilledPos).getValue(DeviceBlock.LIT), "The vessel goes dark");
        player.setShiftKeyDown(true); // otherwise the screen opens
        use(helper, player, ItemStack.EMPTY, chilledPos);
        player.setShiftKeyDown(false);
        List<ItemStack> skull = dropped(helper, IronworksModule.PIG_IRON_ITEM.get());
        helper.assertTrue(total(skull) >= 98 && total(skull) <= 100, "The skull is dug out as pigs: " + total(skull));
        Mixture pig = Compositions.of(skull.getFirst());
        helper.assertTrue(IronProperties.ironMol(pig) >= 10 - 1e-6 && IronProperties.ironMol(pig) < 10.2 && IronProperties.carbonPercent(pig) > 3, "Still pig iron, the odd bit spread over them");
        helper.assertTrue(!chilled.frozen() && !chilled.hasCharge() && Math.abs(chilled.liningLeft() - 0.9) < 1e-6,
                "The vessel is free again, with a tenth of its lining gone: " + chilled.liningLeft());
        clearDrops(helper);
        helper.setBlock(chilledPos, Blocks.AIR);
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
        boiler.boiler().addWater(SteamRules.WATER_CAPACITY_MB, true);
        for (int i = 0; i < 100; i++) boiler.boiler().addFuel(FurnaceFuel.COAL);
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
        saved.addWater(Solution.water(4000));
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
        state.restore(SteamRules.WATER_CAPACITY_MB, 0, state.fuelJoules(), 0, SteamRules.SCALE_LIMIT - 5 * SteamRules.SCALE_PER_SECOND, false, true, true, 0);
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
        IronworksGameTests.bed(helper, player, BELL);
        for (int round = 0; round < 12; round++) {
            use(helper, player, GeoOres.chunk(OreType.HEMATITE, Ores.Grade.MEDIUM), BELL);
            use(helper, player, new ItemStack(IronworksModule.COKE.get(), 12), BELL);
            use(helper, player, new ItemStack(LimeModule.LIMESTONE_ITEM.get()), BELL);
        }
        use(helper, player, new ItemStack(Items.TORCH), CORE);
        IronworksGameTests.blowIn(furnace);
        blastFor(furnace, 120);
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
        IronworksGameTests.blowIn(furnace);
        blastFor(furnace, 60);
        helper.assertTrue(furnace.isLit() && furnace.hearthIronMol() < BlastFurnaceBlockEntity.HEARTH_IRON_MOL, "Half full and running");
        helper.assertBlockPresent(IronworksModule.BLAST_TUYERE.get(), TUYERE);
        // The blast stops, or everybody goes away: the hearth lives on its heat for a good while, then sets. Away or watched is the same.
        tag = furnace.saveWithoutMetadata(helper.getLevel().registryAccess());
        int banked = 0;
        while (!furnace.frozen() && banked < 20000) {
            furnace.stepSecond();
            banked++;
        }
        helper.assertTrue(banked > 400 && furnace.frozen() && !furnace.isLit(), "Off the blast it lasts a good many minutes, not for ever: " + banked + " s");
        tag.putLong("asleep", helper.getLevel().getGameTime() - 20L * (banked + 60));
        furnace.loadWithComponents(tag, helper.getLevel().registryAccess());
        furnace.catchUp();
        helper.assertTrue(furnace.frozen(), "Nobody there for as long: set just the same");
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

    // ---- 5. coal grades and coal washing

    /** A closed one-block brick chamber above the core. */
    private static void brickChamber(GameTestHelper helper, BlockPos core) {
        BlockPos cavity = core.above();
        for (Direction side : Direction.Plane.HORIZONTAL) helper.setBlock(cavity.relative(side), Blocks.BRICKS);
        helper.setBlock(cavity.above(), Blocks.BRICKS);
    }

    @GameTest(template = "empty")
    public static void washedAndRawCoalStayApartInTheOvenAndDropWhenItBreaks(GameTestHelper helper) {
        clearDrops(helper);
        FakePlayer player = player(helper);
        ItemStack washed = new ItemStack(IronworksModule.WASHED_COAL.get(), 12);
        // the oven: a charge is one kind of coal; washed coal comes out as coke apart from raw
        BlockPos ovenPos = new BlockPos(6, 1, 6);
        helper.setBlock(ovenPos, IronworksModule.BEEHIVE_OVEN.get());
        brickChamber(helper, ovenPos);
        CokeOvenBlockEntity oven = helper.getBlockEntity(ovenPos);
        for (int i = 0; i < 10; i++) use(helper, player, washed, ovenPos);
        helper.assertTrue(oven.coal() == 10 && oven.washedCharge() && washed.getCount() == 2, "Ten washed coal fill the oven");
        helper.assertTrue(!oven.chargeCoal(false), "Full");
        use(helper, player, new ItemStack(Items.TORCH), ovenPos);
        for (int second = 0; second < 5 * Coking.COKING_SECONDS && oven.coking(); second++) oven.stepSecond();
        helper.assertTrue(!oven.coking() && oven.coke() == 7 && oven.cleanCoke() == 7, "Seven coke from ten washed coal: " + oven.coke());
        // a second, raw charge on top of the clean coke still in the oven: the two cokes stay apart
        helper.assertTrue(oven.chargeCoal(false) && !oven.chargeCoal(true) && oven.chargeCoal(false), "Raw and washed coal do not mix in one charge");
        use(helper, player, ItemStack.EMPTY, ovenPos);
        ItemStack coke = ItemStack.EMPTY;
        for (int slot = 0; slot < player.getInventory().getContainerSize(); slot++) {
            if (player.getInventory().getItem(slot).is(IronworksModule.COKE.get())) coke = player.getInventory().getItem(slot);
        }
        helper.assertTrue(coke.getCount() == 7 && oven.coke() == 0 && IronworksModule.isCoke(coke), "Seven lumps of coke drawn");
        // breaking the oven gives the raw charge back
        helper.setBlock(ovenPos, Blocks.AIR);
        helper.assertTrue(total(dropped(helper, Items.COAL)) == 2, "The two raw coal of the second charge drop");
        for (BlockPos pos : BlockPos.betweenClosed(ovenPos.offset(-1, 1, -1), ovenPos.offset(1, 2, 1))) helper.setBlock(pos, Blocks.AIR);
        clearDrops(helper);
        helper.succeed();
    }
}
