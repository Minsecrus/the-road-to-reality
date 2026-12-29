package com.trtr;

import static com.trtr.chem.FluidSubstances.*;
import static com.trtr.chem.SynthesisSubstances.*;
import static com.trtr.chem.TRTRSubstances.*;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import com.mojang.authlib.GameProfile;
import com.trtr.chem.AlloySteel;
import com.trtr.chem.Heat;
import com.trtr.chem.IronProperties;
import com.trtr.chem.Mixture;
import com.trtr.chem.Solution;
import com.trtr.chem.Substance;
import com.trtr.component.Compositions;
import com.trtr.fluid.FluidItems;
import com.trtr.fluid.FluidModule;
import com.trtr.fluid.GasHolderBlockEntity;
import com.trtr.fluid.VesselBlockEntity;
import com.trtr.fluid.VesselKind;
import com.trtr.geology.GeoOres;
import com.trtr.life.LifeModule;
import com.trtr.life.Soils;
import com.trtr.network.PowerSettlement;
import com.trtr.power.MachineBlock;
import com.trtr.process.AmmoniaLoop;
import com.trtr.process.Bayer;
import com.trtr.process.MaterialCompatibility;
import com.trtr.process.Ores;
import com.trtr.process.SoilRules;
import com.trtr.process.Solutions;
import com.trtr.process.SynGas;
import com.trtr.process.geo.OreType;
import com.trtr.synthesis.AmmoniaBurnerBlockEntity;
import com.trtr.synthesis.AmmoniaConverterBlockEntity;
import com.trtr.synthesis.CompressorBlockEntity;
import com.trtr.synthesis.DigesterBlockEntity;
import com.trtr.synthesis.GasProducerBlockEntity;
import com.trtr.synthesis.LadleBlockEntity;
import com.trtr.synthesis.LeadRetortBlockEntity;
import com.trtr.synthesis.RotaryKilnBlockEntity;
import com.trtr.synthesis.ScrubberBlockEntity;
import com.trtr.synthesis.ShiftConverterBlockEntity;
import com.trtr.synthesis.SynthesisBlock;
import com.trtr.synthesis.SynthesisEvents;
import com.trtr.synthesis.SynthesisModule;
import com.trtr.synthesis.ThermitePotBlockEntity;
import com.trtr.synthesis.TubeFurnaceBlockEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.item.crafting.ShapedRecipe;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/**
 * 合成模块的接线测试（docs/014 M4d）。数值规则由 SynthesisRulesTest 覆盖；这里每条产线走一遍，
 * 用 stepSecond() 推进，并核对物料守恒（不复制、不丢料）。
 */
@GameTestHolder(TRTR.MODID)
@PrefixGameTestTemplate(false)
public class SynthesisGameTests {
    private static final PowerSettlement.Result FULL_POWER = new PowerSettlement.Result(20_000, 15_000, 15_000, 0, 1.0);

    private static FakePlayer player(GameTestHelper helper) {
        FakePlayer player = new FakePlayer(helper.getLevel(), new GameProfile(UUID.randomUUID(), "synthesis-test"));
        player.setGameMode(GameType.SURVIVAL);
        player.getInventory().selected = 8;
        Vec3 origin = Vec3.atCenterOf(helper.absolutePos(new BlockPos(4, 4, 4)));
        player.setPos(origin.x, origin.y, origin.z);
        return player;
    }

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

    private static <T extends net.minecraft.world.level.block.entity.BlockEntity> T place(GameTestHelper helper, BlockPos pos, Block block, Direction facing) {
        BlockState state = block.defaultBlockState();
        if (state.hasProperty(BlockStateProperties.HORIZONTAL_FACING)) {
            state = state.setValue(BlockStateProperties.HORIZONTAL_FACING, facing);
        }
        helper.setBlock(pos, state);
        return helper.getBlockEntity(pos);
    }

    private static void near(GameTestHelper helper, double expected, double actual, double tolerance, String what) {
        helper.assertTrue(Math.abs(expected - actual) <= tolerance, what + ": expected " + expected + ", got " + actual);
    }

    private static Mixture mix(Object... pairs) {
        Mixture mixture = Mixture.empty(Heat.AMBIENT_K);
        for (int i = 0; i < pairs.length; i += 2) {
            mixture = mixture.plus((Substance) pairs[i], ((Number) pairs[i + 1]).doubleValue());
        }
        return mixture;
    }

    private static ItemStack solid(Object... pairs) {
        return Compositions.with(FluidModule.CRYSTALS.get(), mix(pairs));
    }

    private static List<ItemStack> dropped(GameTestHelper helper) {
        List<ItemStack> stacks = new ArrayList<>();
        for (ItemEntity entity : helper.getEntities(EntityType.ITEM)) {
            stacks.add(entity.getItem());
        }
        return stacks;
    }

    /** 焦炭加蒸汽 → 水煤气 → 变换 → 洗涤得氢；鼓风气从炉顶收下来当氮源。 */
    @GameTest(template = "empty")
    public static void cokeAndSteamBecomeHydrogen(GameTestHelper helper) {
        BlockPos producerPos = new BlockPos(1, 3, 1);
        BlockPos shiftPos = new BlockPos(2, 3, 1);
        BlockPos scrubberPos = new BlockPos(3, 3, 1);
        GasProducerBlockEntity producer = place(helper, producerPos, SynthesisModule.GAS_PRODUCER.get(), Direction.EAST);
        helper.setBlock(producerPos.above(), FluidModule.GAS_HOLDER.get());
        GasHolderBlockEntity nitrogenHolder = helper.getBlockEntity(producerPos.above());
        helper.setBlock(shiftPos.below(), Blocks.CAMPFIRE);
        ShiftConverterBlockEntity shift = place(helper, shiftPos, SynthesisModule.SHIFT_CONVERTER.get(), Direction.EAST);
        ScrubberBlockEntity scrubber = place(helper, scrubberPos, SynthesisModule.GAS_SCRUBBER.get(), Direction.EAST);
        helper.setBlock(new BlockPos(4, 3, 1), FluidModule.GAS_HOLDER.get());
        GasHolderBlockEntity hydrogenHolder = helper.getBlockEntity(new BlockPos(4, 3, 1));

        FakePlayer player = player(helper);
        // charcoal stands in for coke: both are 10 mol of carbon a piece
        for (int i = 0; i < 30; i++) use(helper, player, new ItemStack(Items.CHARCOAL), producerPos);
        near(helper, 300, producer.carbonMol(), 1e-6, "Thirty pieces of charcoal");
        use(helper, player, new ItemStack(Items.WATER_BUCKET), producerPos);
        near(helper, 1000, producer.waterMb(), 1e-6, "A bucket of water for steam");
        helper.assertTrue(player.getMainHandItem().is(Items.BUCKET), "The bucket comes back empty");
        use(helper, player, new ItemStack(SynthesisModule.SHIFT_CATALYST.get()), shiftPos);
        use(helper, player, new ItemStack(Items.WATER_BUCKET), shiftPos);
        helper.assertTrue(shift.activity() == 1.0 && shift.waterMb() == 1000, "Catalyst and water in the shift converter");
        helper.assertTrue(scrubber.fill(Solution.of(3000, SODIUM_HYDROXIDE, 30)) > 3000, "Lye in the scrubber");

        // unlit: steam does nothing
        producer.stepSecond();
        helper.assertTrue(hydrogenHolder.gas().isEmpty() && producer.waterMb() == 1000, "A cold bed makes no gas");
        use(helper, player, new ItemStack(Items.FLINT_AND_STEEL), producerPos);
        helper.assertTrue(producer.temperatureK() >= SynGas.IGNITION_K, "Lit");
        // the campfire brings the shift converter into its window
        for (int i = 0; i < 300; i++) shift.stepSecond();
        helper.assertTrue(SynGas.shiftWindow(shift.temperatureK()), "Campfire holds the converter in the window: " + shift.temperatureK());

        // blow: the bed heats up, producer gas (nitrogen and carbon oxides, no hydrogen) leaves by the top
        int blown = 0;
        while (producer.temperatureK() < 1250 && blown < 200) {
            if (blown % 5 == 0) producer.pump();
            producer.stepSecond();
            shift.stepSecond();
            scrubber.stepSecond();
            blown++;
        }
        helper.assertTrue(producer.temperatureK() >= 1250, "Blowing heats the bed: " + producer.temperatureK());
        helper.assertTrue(nitrogenHolder.gas().amountOf(NITROGEN) > 20, "Producer gas is kept as the nitrogen source");
        helper.assertTrue(!nitrogenHolder.gas().contains(HYDROGEN) && hydrogenHolder.gas().isEmpty(), "No hydrogen from the blow");
        // let the last of the blast die away, then steam
        while (producer.blowing()) producer.stepSecond();
        double carbonBefore = producer.carbonMol();
        double waterBefore = producer.waterMb();
        int run = 0;
        while (producer.temperatureK() >= 1100 && run < 8) {
            producer.stepSecond();
            shift.stepSecond();
            scrubber.stepSecond();
            run++;
        }
        for (int i = 0; i < 6; i++) {
            shift.stepSecond();
            scrubber.stepSecond();
        }
        double gasified = carbonBefore - producer.carbonMol();
        helper.assertTrue(gasified > 10, "Steam gasifies the carbon: " + gasified);
        near(helper, gasified * Solution.WATER_MOLAR_MASS, waterBefore - producer.waterMb(), 1e-6, "One water per carbon");
        // C + H2O → CO + H2, then CO + H2O → CO2 + H2: two hydrogen per carbon, nothing made up and nothing lost
        near(helper, 2 * gasified, hydrogenHolder.gas().amountOf(HYDROGEN), 1e-6, "Two hydrogen per carbon");
        near(helper, 0, hydrogenHolder.gas().amountOf(CARBON_MONOXIDE), 1e-6, "The shift leaves no carbon monoxide");
        near(helper, 1000 - gasified * Solution.WATER_MOLAR_MASS, shift.waterMb(), 1e-6, "The shift uses one water per CO");
        // soda beyond what the liquor can hold crystallises in the sump
        double carbonate = scrubber.solution().solutes().amountOf(SODIUM_CARBONATE)
                + scrubber.solution().suspended().amountOf(SODIUM_CARBONATE) + scrubber.sediment().amountOf(SODIUM_CARBONATE);
        near(helper, gasified, carbonate + hydrogenHolder.gas().amountOf(CARBON_DIOXIDE), 1e-6, "All the carbon is accounted for");
        helper.assertTrue(carbonate > 0.85 * gasified, "Lye takes out nine tenths of the CO2: " + carbonate);
        helper.assertTrue(hydrogenHolder.gas().purityOf(HYDROGEN) > 0.9, "Washed gas is mostly hydrogen");
        helper.succeed();
    }

    /** 压缩机与合成塔循环出氨。 */
    @GameTest(template = "empty")
    public static void compressorAndConverterMakeAmmonia(GameTestHelper helper) {
        BlockPos compressorPos = new BlockPos(1, 3, 1);
        BlockPos converterPos = new BlockPos(2, 3, 1);
        helper.setBlock(compressorPos, SynthesisModule.GAS_COMPRESSOR.get().defaultBlockState().setValue(MachineBlock.FACING, Direction.EAST));
        CompressorBlockEntity compressor = helper.getBlockEntity(compressorPos);
        helper.setBlock(converterPos.below(), Blocks.CAMPFIRE);
        AmmoniaConverterBlockEntity converter = place(helper, converterPos, SynthesisModule.AMMONIA_CONVERTER.get(), Direction.EAST);
        helper.setBlock(new BlockPos(3, 3, 1), SynthesisModule.AMMONIA_CONDENSER.get());
        ScrubberBlockEntity absorber = place(helper, new BlockPos(4, 3, 1), SynthesisModule.LEAD_SCRUBBER.get(), Direction.EAST);
        absorber.fill(Solution.water(1500));

        FakePlayer player = player(helper);
        use(helper, player, new ItemStack(SynthesisModule.IRON_CATALYST.get()), converterPos);
        use(helper, player, new ItemStack(SynthesisModule.SOFT_IRON_LINER.get()), converterPos);
        helper.assertTrue(converter.activity() == 1.0 && converter.shell() == AmmoniaLoop.Shell.LINED, "Catalyst and liner fitted");
        helper.assertTrue(compressor.demandWatts() == 0, "Nothing to compress: no load");
        for (int i = 0; i < 300; i++) converter.stepSecond();
        helper.assertTrue(converter.temperatureK() > 650 && converter.temperatureK() < 800, "Campfire start-up: " + converter.temperatureK());

        Mixture feed = mix(NITROGEN, 7.5, HYDROGEN, 22.5);
        double fed = 0;
        for (int second = 0; second < 600; second++) {
            if (compressor.intake().totalMoles() < 5) {
                helper.assertTrue(compressor.receiveGas(feed).isEmpty(), "The compressor takes the fresh gas");
                fed += feed.totalMoles();
            }
            if (second == 0) {
                helper.assertTrue(compressor.demandWatts() == AmmoniaLoop.COMPRESSOR_WATTS, "15 kW while compressing");
            }
            compressor.settled(FULL_POWER);
            converter.stepSecond();
            absorber.stepSecond();
            helper.assertTrue(converter.pressureAtm() <= AmmoniaLoop.MAX_ATM + 1e-6, "Never above 200 atm");
        }
        near(helper, fed - compressor.intake().totalMoles(), compressor.delivered(), 1e-6, "Delivered = taken in");
        helper.assertTrue(compressor.delivered() <= 600 * AmmoniaLoop.compressorMol(1) + 1e-6, "0.75 mol a second at most");
        helper.assertTrue(converter.ammoniaMade() > 50, "The loop makes ammonia: " + converter.ammoniaMade());
        // nitrogen balance: what went in is in the loop or left as ammonia
        double nitrogenIn = compressor.delivered() / 4;
        near(helper, nitrogenIn, converter.loop().amountOf(NITROGEN) + converter.ammoniaMade() / 2, 1e-6, "Nitrogen balance");
        near(helper, 3 * nitrogenIn, converter.loop().amountOf(HYDROGEN) + 1.5 * converter.ammoniaMade(), 1e-6, "Hydrogen balance");
        near(helper, 0, converter.loop().amountOf(AMMONIA), 1e-6, "The condenser strips the loop");
        helper.assertTrue(absorber.solution().solutes().amountOf(AMMONIA) > 10, "Ammonia water in the absorber");
        helper.assertTrue(converter.attackedSeconds() == 0, "A lined shell does not suffer");
        // without power nothing moves
        double delivered = compressor.delivered();
        compressor.settled(PowerSettlement.Result.IDLE);
        near(helper, delivered, compressor.delivered(), 1e-9, "No power, no gas");
        // purge
        player.setShiftKeyDown(true);
        use(helper, player, ItemStack.EMPTY, converterPos);
        helper.assertTrue(converter.loop().isEmpty() && converter.pressureAtm() == 0, "Sneak-click purges the loop");
        helper.succeed();
    }

    /** 普通碳钢壳体到时爆裂；含铬钢内筒不会；CO 让触媒暂时失活，硫是永久的。 */
    @GameTest(template = "empty")
    public static void plainSteelShellBurstsFromHydrogenAttack(GameTestHelper helper) {
        BlockPos plainPos = new BlockPos(2, 3, 2);
        // a blast-proof box so that the burst harms nothing else
        for (BlockPos around : BlockPos.betweenClosed(plainPos.offset(-1, -1, -1), plainPos.offset(1, 1, 1))) {
            helper.setBlock(around.immutable(), Blocks.BEDROCK);
        }
        AmmoniaConverterBlockEntity plain = place(helper, plainPos, SynthesisModule.AMMONIA_CONVERTER.get(), Direction.EAST);
        BlockPos chromePos = new BlockPos(5, 4, 5);
        AmmoniaConverterBlockEntity chrome = place(helper, chromePos, SynthesisModule.AMMONIA_CONVERTER.get(), Direction.EAST);
        FakePlayer player = player(helper);
        Mixture chromeSteel = IronProperties.withCarbonPercent(mix(IRON, 9.8, CHROMIUM, 0.2), 0.3);
        use(helper, player, Compositions.with(SynthesisModule.ALLOY_STEEL_INGOT.get(), chromeSteel), chromePos);
        helper.assertTrue(chrome.shell() == AmmoniaLoop.Shell.CHROME_STEEL, "A chrome steel ingot lines the shell");
        use(helper, player, Compositions.with(SynthesisModule.ALLOY_STEEL_INGOT.get(), mix(IRON, 10)), plainPos);
        helper.assertTrue(plain.shell() == AmmoniaLoop.Shell.CARBON_STEEL, "Plain steel is no liner");

        Mixture charge = mix(NITROGEN, 37, HYDROGEN, 111);
        for (AmmoniaConverterBlockEntity converter : List.of(plain, chrome)) {
            converter.setTemperatureK(700);
            helper.assertTrue(converter.inject(charge).isEmpty(), "Charged");
            helper.assertTrue(converter.pressureAtm() > 150, "Above 150 atm: " + converter.pressureAtm());
        }
        for (int second = 0; second < AmmoniaLoop.SHELL_LIFE_SECONDS - 1; second++) {
            plain.setTemperatureK(700);
            chrome.setTemperatureK(700);
            plain.stepSecond();
            chrome.stepSecond();
        }
        helper.assertTrue(helper.getBlockState(plainPos).is(SynthesisModule.AMMONIA_CONVERTER.get()), "Still whole a second before");
        helper.assertTrue(plain.attackedSeconds() == AmmoniaLoop.SHELL_LIFE_SECONDS - 1 && chrome.attackedSeconds() == 0, "Only the plain shell is attacked");
        plain.setTemperatureK(700);
        plain.stepSecond();
        chrome.stepSecond();
        helper.assertTrue(helper.getBlockState(plainPos).isAir(), "The carbon steel shell bursts after twenty minutes");
        helper.assertTrue(helper.getBlockState(chromePos).is(SynthesisModule.AMMONIA_CONVERTER.get()), "The chrome steel one stands");

        // poisons, on the surviving converter
        chrome.setTemperatureK(700);
        use(helper, player, new ItemStack(SynthesisModule.IRON_CATALYST.get()), chromePos);
        chrome.stepSecond();
        double made = chrome.loop().amountOf(AMMONIA);
        helper.assertTrue(made > 1, "With a catalyst the loop reacts: " + made);
        chrome.stepSecond();
        near(helper, made, chrome.loop().amountOf(AMMONIA), 1e-6, "No condenser: the loop stops at 15% ammonia");
        player.setShiftKeyDown(true);
        use(helper, player, ItemStack.EMPTY, chromePos);
        player.setShiftKeyDown(false);
        helper.assertTrue(chrome.loop().isEmpty(), "Purged");
        ItemStack catalyst = player.getInventory().items.stream().filter(stack -> stack.is(SynthesisModule.IRON_CATALYST.get()))
                .findFirst().orElse(ItemStack.EMPTY);
        helper.assertTrue(!catalyst.isEmpty(), "Purging hands the catalyst back");
        use(helper, player, catalyst, chromePos);
        chrome.setTemperatureK(700);
        chrome.inject(charge.plus(CARBON_MONOXIDE, 4));
        chrome.stepSecond();
        near(helper, 0, chrome.loop().amountOf(AMMONIA), 1e-9, "2% CO stops the catalyst");
        near(helper, 1.0, chrome.activity(), 1e-9, "but does not ruin it");
        chrome.purge();
        chrome.inject(charge.plus(SULFUR_DIOXIDE, 3));
        near(helper, 0.7, chrome.activity(), 1e-6, "Sulfur costs 10% a mol, for good");
        helper.succeed();
    }

    /** 氨 → 硝酸；硝铵、硫铵成为生活模块认的化肥。 */
    @GameTest(template = "empty")
    public static void ammoniaBurnsToNitricAcidAndFertilizer(GameTestHelper helper) {
        BlockPos burnerPos = new BlockPos(1, 3, 1);
        AmmoniaBurnerBlockEntity burner = place(helper, burnerPos, SynthesisModule.AMMONIA_BURNER.get(), Direction.EAST);
        ScrubberBlockEntity tower = place(helper, new BlockPos(2, 3, 1), SynthesisModule.STONEWARE_SCRUBBER.get(), Direction.EAST);
        tower.fill(Solution.water(1000));
        FakePlayer player = player(helper);

        // not lit: ammonia goes straight through and simply dissolves
        burner.receiveGas(mix(AMMONIA, 1));
        burner.stepSecond();
        tower.stepSecond();
        near(helper, 0.9, tower.solution().solutes().amountOf(AMMONIA), 1e-6, "Unlit: ammonia passes unburnt");
        tower.drain(5000);
        tower.fill(Solution.water(1000));

        use(helper, player, new ItemStack(Items.FLINT_AND_STEEL), burnerPos);
        helper.assertTrue(!burner.isLit(), "No gauze, no flame");
        use(helper, player, new ItemStack(SynthesisModule.PLATINUM_GAUZE.get()), burnerPos);
        use(helper, player, new ItemStack(Items.FLINT_AND_STEEL), burnerPos);
        helper.assertTrue(burner.isLit() && burner.gauzeOk(), "Gauze fitted and lit");
        burner.receiveGas(mix(AMMONIA, 10));
        for (int i = 0; i < 14; i++) {
            burner.stepSecond();
            tower.stepSecond();
        }
        double acid = tower.solution().solutes().amountOf(NITRIC_ACID);
        helper.assertTrue(acid > 8.5 && acid <= 10 + 1e-6, "Ten ammonia give about nine nitric acid: " + acid);
        near(helper, 0, tower.solution().solutes().amountOf(AMMONIA), 1e-6, "No ammonia slips through a good gauze");
        helper.assertTrue(burner.gauzeLeft() < 1.0 && burner.gauzeLeft() > 0.99999, "The gauze wears, slowly");
        helper.assertTrue(tower.rating() == MaterialCompatibility.Rating.OK, "Stoneware stands nitric acid");
        for (int i = 0; i < 12; i++) burner.stepSecond();
        helper.assertTrue(!burner.isLit(), "Without ammonia the gauze goes cold");

        // ammonia into the acid: ammonium nitrate; boiled down, packed, and the soil takes it
        tower.receiveGas(mix(AMMONIA, 4));
        tower.stepSecond();
        double nitrate = tower.solution().solutes().amountOf(AMMONIUM_NITRATE);
        near(helper, 3.6, nitrate, 1e-3, "Ammonium nitrate");
        near(helper, acid - nitrate, tower.solution().solutes().amountOf(NITRIC_ACID), 1e-3, "One acid per ammonia");
        Mixture salts = mix(AMMONIUM_NITRATE, nitrate);
        ItemStack packed = SynthesisEvents.pack(FluidItems.crystals(salts));
        helper.assertTrue(packed.is(SynthesisModule.AMMONIUM_NITRATE.get()) && packed.getCount() == 3, "3.6 mol packs into three bags");
        helper.assertTrue(Soils.fertilizerOf(packed) == SoilRules.Fertilizer.SYNTHETIC_NITROGEN, "The farm takes it as synthetic nitrogen");

        // ammonium sulfate from ammonia and dilute sulfuric acid in the lead-lined scrubber
        ScrubberBlockEntity saturator = place(helper, new BlockPos(1, 3, 3), SynthesisModule.LEAD_SCRUBBER.get(), Direction.EAST);
        saturator.fill(Solution.of(1000, SULFURIC_ACID, 3));
        saturator.receiveGas(mix(AMMONIA, 5));
        saturator.stepSecond();
        near(helper, 2.25, saturator.solution().solutes().amountOf(AMMONIUM_SULFATE), 1e-6, "Two ammonia per sulfate");
        Solutions.Evaporation dried = Solutions.evaporate(saturator.solution().atTemperature(373), 1e9, true);
        near(helper, 2.25, dried.crystals().amountOf(AMMONIUM_SULFATE), 1e-6, "Boiled down, the sulfate crystallises; the spare acid stays liquid");
        ItemStack clean = SynthesisEvents.pack(FluidItems.crystals(dried.crystals()));
        helper.assertTrue(clean.is(LifeModule.AMMONIUM_SULFATE.get()) && clean.getCount() == 2, "The crystals pack into the life module's item");
        helper.assertTrue(SynthesisEvents.pack(FluidItems.crystals(mix(AMMONIUM_SULFATE, 2, SODIUM_SULFATE, 1))).isEmpty(),
                "Crystals a third salt cake are not fertilizer");
        helper.assertTrue(Soils.fertilizerOf(clean) == SoilRules.Fertilizer.AMMONIUM_SULFATE, "and the soil knows it");
        helper.assertTrue(SynthesisEvents.pack(FluidItems.crystals(mix(SODIUM_CHLORIDE, 5))).isEmpty(), "Salt is not fertilizer");
        helper.succeed();
    }

    /** 铝土矿 → 氧化铝，有赤泥并回收碱液。 */
    @GameTest(template = "empty")
    public static void bauxiteBecomesAluminaLeavingRedMudAndTheLyeComesBack(GameTestHelper helper) {
        BlockPos digesterPos = new BlockPos(1, 4, 1);
        BlockPos rackPos = new BlockPos(2, 4, 1);
        BlockPos vatPos = new BlockPos(2, 3, 1);
        helper.setBlock(digesterPos.below(), Blocks.CAMPFIRE);
        DigesterBlockEntity digester = place(helper, digesterPos, SynthesisModule.BAYER_DIGESTER.get(), Direction.EAST);
        helper.setBlock(rackPos, FluidModule.block(VesselKind.FILTER_RACK));
        VesselBlockEntity rack = helper.getBlockEntity(rackPos);
        helper.setBlock(vatPos, FluidModule.block(VesselKind.STONEWARE_VAT));
        VesselBlockEntity vat = helper.getBlockEntity(vatPos);
        FakePlayer player = player(helper);
        use(helper, player, new ItemStack(FluidModule.FILTER_CLOTH.get()), rackPos);

        double caustic = 20;
        helper.assertTrue(digester.fill(Solution.of(1500, SODIUM_HYDROXIDE, caustic)) > 1500, "Strong lye in the digester");
        ItemStack ore = GeoOres.chunk(OreType.BAUXITE, Ores.Grade.MEDIUM);
        Mixture one = Compositions.of(ore);
        double hydroxide = one.amountOf(GIBBSITE);
        double iron = one.amountOf(HEMATITE);
        helper.assertTrue(hydroxide > 0 && iron > 0 && hydroxide < caustic, "Bauxite carries aluminium hydroxide and iron oxide");
        use(helper, player, ore.copy(), digesterPos);
        near(helper, hydroxide, digester.solids().amountOf(GIBBSITE), 1e-6, "A chunk of bauxite charged");

        digester.stepSecond();
        near(helper, 0, digester.solution().solutes().amountOf(SODIUM_ALUMINATE), 1e-9, "Cold lye dissolves nothing");
        for (int i = 0; i < 90; i++) digester.stepSecond();
        helper.assertTrue(digester.solution().temperatureK() >= 420 && digester.solution().temperatureK() <= Bayer.DIGESTER_MAX_K,
                "Under pressure the lye passes the boiling point: " + digester.solution().temperatureK());
        near(helper, hydroxide, digester.solution().solutes().amountOf(SODIUM_ALUMINATE), 1e-6, "All the hydroxide is in solution");
        near(helper, caustic - hydroxide, digester.solution().solutes().amountOf(SODIUM_HYDROXIDE), 1e-6, "One caustic each");
        near(helper, iron, digester.solution().suspended().amountOf(HEMATITE), 1e-6, "Iron stays behind as red mud");
        helper.assertTrue(digester.solids().isEmpty(), "Nothing left on the bottom");

        // a redstone signal blows the slurry down onto the filter; the cloth keeps the mud
        helper.setBlock(digesterPos.above(), Blocks.REDSTONE_BLOCK);
        for (int i = 0; i < 60; i++) {
            digester.stepSecond();
            rack.stepSecond();
            vat.stepSecond();
        }
        helper.assertTrue(digester.solution().isEmpty() && rack.solution().volumeMb() < 1, "Everything has run through: "
                + digester.solution() + " / " + rack.solution() + " cloth " + rack.cloth());
        near(helper, iron, rack.sediment().amountOf(HEMATITE), 1e-3, "Red mud on the cloth");
        helper.assertTrue(!vat.solution().suspended().contains(HEMATITE), "No red mud in the liquor below");
        near(helper, hydroxide, vat.solution().solutes().amountOf(SODIUM_ALUMINATE), 1e-3, "The aluminate went through");

        // cooled but unseeded it stays in solution; a pinch of seed brings the hydroxide down and frees the caustic
        for (int i = 0; i < 200; i++) vat.stepSecond();
        helper.assertTrue(vat.solution().temperatureK() < 340, "Cooled: " + vat.solution().temperatureK());
        near(helper, hydroxide, vat.solution().solutes().amountOf(SODIUM_ALUMINATE), 1e-3, "No seed, no precipitate");
        use(helper, player, solid(GIBBSITE, 0.5), vatPos);
        vat.stepSecond();
        near(helper, 0, vat.solution().solutes().amountOf(SODIUM_ALUMINATE), 1e-6, "Seeded: the aluminate is gone");
        near(helper, caustic, vat.solution().solutes().amountOf(SODIUM_HYDROXIDE), 1e-3, "All the caustic soda is back for the next batch");
        double precipitated = vat.solution().suspended().amountOf(GIBBSITE) + vat.sediment().amountOf(GIBBSITE);
        near(helper, hydroxide + 0.5, precipitated, 1e-3, "Aluminium hydroxide, seed included");

        // rotary kiln: needs fuel, power and 1300 K
        BlockPos kilnPos = new BlockPos(5, 3, 5);
        helper.setBlock(kilnPos, SynthesisModule.ROTARY_KILN.get());
        RotaryKilnBlockEntity kiln = helper.getBlockEntity(kilnPos);
        use(helper, player, solid(GIBBSITE, precipitated), kilnPos);
        helper.assertTrue(kiln.demandWatts() == 0, "No fuel: the kiln asks for nothing");
        use(helper, player, new ItemStack(Items.CHARCOAL, 4), kilnPos);
        use(helper, player, player.getMainHandItem(), kilnPos);
        near(helper, 2 * Bayer.FUEL_PIECE_KJ, kiln.fuelKJ(), 1e-6, "Two pieces of charcoal");
        helper.assertTrue(kiln.demandWatts() == Bayer.KILN_WATTS, "1 kW to turn it");
        kiln.settled(PowerSettlement.Result.IDLE);
        helper.assertTrue(kiln.temperatureK() == Heat.AMBIENT_K && kiln.fuelKJ() == 2 * Bayer.FUEL_PIECE_KJ, "Standing still it does not burn");
        PowerSettlement.Result turning = new PowerSettlement.Result(1000, 1000, 1000, 0, 1.0);
        for (int i = 0; i < 100; i++) kiln.settled(turning);
        helper.assertTrue(kiln.product().isEmpty(), "Not hot enough yet: " + kiln.temperatureK());
        for (int i = 0; i < 400 && kiln.charge().contains(GIBBSITE); i++) {
            if (kiln.fuelKJ() < Bayer.KILN_FUEL_KW) kiln.addFuel(mix(CARBON, 10));
            kiln.settled(turning);
        }
        helper.assertTrue(kiln.temperatureK() >= 1300, "Kiln at heat: " + kiln.temperatureK());
        near(helper, precipitated / 2, kiln.product().amountOf(ALUMINA), 1e-6, "2 Al(OH)3 → Al2O3: nothing lost, nothing made up");
        use(helper, player, ItemStack.EMPTY, kilnPos);
        ItemStack alumina = player.getInventory().items.stream().filter(stack -> stack.is(FluidModule.CRYSTALS.get()))
                .findFirst().orElse(ItemStack.EMPTY);
        near(helper, precipitated / 2, Compositions.of(alumina).amountOf(ALUMINA), 1e-3, "An item whose composition holds the alumina");
        helper.succeed();
    }

    /** 萤石 → 氢氟酸 → 冰晶石；玻璃质的容器失效；灼伤延迟发作。 */
    @GameTest(template = "empty")
    public static void fluoriteBecomesHydrofluoricAcidAndCryolite(GameTestHelper helper) {
        BlockPos retortPos = new BlockPos(1, 4, 1);
        BlockPos scrubberPos = new BlockPos(2, 4, 1);
        helper.setBlock(retortPos.below(), Blocks.CAMPFIRE);
        LeadRetortBlockEntity retort = place(helper, retortPos, SynthesisModule.LEAD_RETORT.get(), Direction.EAST);
        ScrubberBlockEntity scrubber = place(helper, scrubberPos, SynthesisModule.LEAD_SCRUBBER.get(), Direction.EAST);
        scrubber.fill(Solution.water(1000));
        FakePlayer player = player(helper);

        Solution acid = Solution.of(500, SULFURIC_ACID, 8);
        helper.assertTrue(!acid.isConcentratedSulfuric(), "Chamber acid, under 78%");
        retort.fill(acid);
        use(helper, player, solid(FLUORITE, 4), retortPos);
        retort.stepSecond();
        near(helper, 0, retort.made(), 1e-9, "Cold: no gas");
        for (int i = 0; i < 60; i++) {
            retort.stepSecond();
            scrubber.stepSecond();
        }
        near(helper, 8, retort.made(), 1e-6, "CaF2 + H2SO4 → CaSO4 + 2HF");
        near(helper, 4, retort.solution().solutes().amountOf(SULFURIC_ACID), 1e-6, "Half the acid is left");
        near(helper, 4, retort.solids().amountOf(ANHYDRITE), 1e-6, "Calcium sulfate stays in the retort");
        double fluoride = scrubber.solution().solutes().amountOf(HYDROFLUORIC_ACID);
        near(helper, 7.2, fluoride, 1e-6, "The scrubber catches nine tenths");
        retort.corrodeMinute();
        scrubber.corrodeMinute();
        helper.assertTrue(retort.integrity() == 100 && scrubber.integrity() == 100, "Lead stands both acids");

        // the same acid in a glazed jar (a glassy silicate surface): eaten through, and the acid runs out
        BlockPos jarPos = new BlockPos(4, 3, 4);
        helper.setBlock(jarPos, FluidModule.block(VesselKind.GLAZED_JAR));
        VesselBlockEntity jar = helper.getBlockEntity(jarPos);
        Solution sample = scrubber.drain(200);
        double sampled = sample.solutes().amountOf(HYDROFLUORIC_ACID);
        jar.fill(sample);
        helper.assertTrue(jar.rating() == MaterialCompatibility.Rating.FAIL, "Hydrofluoric acid and silicate do not go together");
        for (int i = 0; i < 5; i++) jar.corrodeMinute();
        helper.assertTrue(jar.integrity() == 0, "Five minutes and the jar is through");
        for (int i = 0; i < 8; i++) jar.stepSecond();
        helper.assertTrue(jar.solution().isEmpty(), "The acid has leaked away");
        ScrubberBlockEntity iron = place(helper, new BlockPos(5, 3, 1), SynthesisModule.GAS_SCRUBBER.get(), Direction.EAST);
        iron.fill(Solution.of(500, HYDROFLUORIC_ACID, 1));
        for (int i = 0; i < 5; i++) iron.corrodeMinute();
        helper.assertTrue(iron.integrity() == 0, "An iron scrubber fails as well");

        // carried in the hand: nothing is felt at first, the burn comes a minute later
        ItemStack carried = new ItemStack(FluidModule.item(VesselKind.GLAZED_JAR));
        FluidItems.setContent(carried, Solution.of(200, HYDROFLUORIC_ACID, 1));
        player.setItemInHand(InteractionHand.MAIN_HAND, carried);
        long now = helper.getLevel().getGameTime();
        helper.assertTrue(SynthesisEvents.tickHf(player, now) == 0 && SynthesisEvents.pendingHfDose(player) == 1, "Exposed, unfelt");
        helper.assertTrue(SynthesisEvents.tickHf(player, now + 20) == 0, "Still nothing");
        player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
        helper.assertTrue(SynthesisEvents.tickHf(player, now + SynthesisEvents.HF_DELAY_TICKS - 1) == 0, "Not yet");
        near(helper, 2 * SynthesisEvents.HF_DAMAGE_PER_DOSE, SynthesisEvents.tickHf(player, now + SynthesisEvents.HF_DELAY_TICKS), 1e-6,
                "A minute later the burn arrives");
        helper.assertTrue(SynthesisEvents.pendingHfDose(player) == 0, "and the dose is spent");

        // cryolite: caustic soda and aluminium hydroxide into the acid, in the lead-lined sump
        fluoride -= sampled;
        scrubber.fill(Solution.of(400, SODIUM_HYDROXIDE, fluoride / 2));
        use(helper, player, solid(GIBBSITE, fluoride / 6), scrubberPos);
        for (int i = 0; i < 120; i++) scrubber.stepSecond();
        near(helper, 0, scrubber.solution().solutes().amountOf(HYDROFLUORIC_ACID), 1e-6, "The acid is used up");
        near(helper, fluoride / 6, scrubber.sediment().amountOf(CRYOLITE), 1e-2, "Na3AlF6 settles out: six fluorine each");
        use(helper, player, ItemStack.EMPTY, scrubberPos);
        ItemStack cryolite = player.getInventory().items.stream().filter(stack -> stack.is(FluidModule.CRYSTALS.get())
                && Compositions.of(stack).contains(CRYOLITE)).findFirst().orElse(ItemStack.EMPTY);
        helper.assertTrue(!cryolite.isEmpty() && Compositions.of(cryolite).purityOf(CRYOLITE) > 0.95, "An item whose composition is cryolite");
        helper.succeed();
    }

    /** 铝热反应出铁；铬钢体现合金硬度项；钨粉。 */
    @GameTest(template = "empty")
    public static void thermiteMakesIronAndChromeSteelIsHarder(GameTestHelper helper) {
        BlockPos potPos = new BlockPos(2, 4, 2);
        BlockPos ladlePos = new BlockPos(2, 3, 2);
        ThermitePotBlockEntity pot = place(helper, potPos, SynthesisModule.THERMITE_POT.get(), Direction.EAST);
        LadleBlockEntity ladle = place(helper, ladlePos, SynthesisModule.STEEL_LADLE.get(), Direction.EAST);
        FakePlayer player = player(helper);

        use(helper, player, solid(HEMATITE, 20), potPos);
        use(helper, player, solid(MAGNESIUM, 0.1), potPos);
        helper.assertTrue(ladle.melt().isEmpty() && pot.charge().amountOf(HEMATITE) == 20, "Oxide alone does not light");
        use(helper, player, solid(ALUMINUM, 40), potPos);
        ItemStack ribbon = use(helper, player, solid(MAGNESIUM, 0.1), potPos);
        helper.assertTrue(ribbon.isEmpty() && pot.charge().isEmpty(), "Magnesium sets it off");
        near(helper, 40, ladle.melt().amountOf(IRON), 1e-6, "Fe2O3 + 2Al → 2Fe: forty mol of iron in the ladle");
        helper.assertTrue(ladle.molten() && ladle.temperatureK() > 2000, "White hot");
        helper.assertTrue(dropped(helper).stream().anyMatch(stack -> Math.abs(Compositions.of(stack).amountOf(ALUMINA) - 20) < 1e-3),
                "The alumina slag is thrown out");
        near(helper, 0, IronProperties.carbonPercent(ladle.melt()), 1e-9, "Carbon-free");

        // carbon, then chromium made by the same process straight into the ladle
        use(helper, player, solid(CARBON, 1.5), ladlePos);
        double carbon = IronProperties.carbonPercent(ladle.melt());
        helper.assertTrue(carbon > 0.7 && carbon < 0.9, "Recarburised to tool steel: " + carbon);
        Mixture plain = ladle.melt();
        use(helper, player, solid(CHROMIA, 1), potPos);
        use(helper, player, solid(ALUMINUM, 2), potPos);
        use(helper, player, solid(MAGNESIUM, 0.1), potPos);
        near(helper, 2, ladle.melt().amountOf(CHROMIUM), 1e-6, "Cr2O3 + 2Al → 2Cr");
        helper.assertTrue(ladle.molten(), "Still liquid");
        double total = ladle.melt().totalMoles();
        player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
        use(helper, player, ItemStack.EMPTY, ladlePos);
        helper.assertTrue(ladle.melt().isEmpty(), "Cast");
        double cast = 0;
        ItemStack ingot = ItemStack.EMPTY;
        for (ItemStack stack : player.getInventory().items) {
            if (stack.is(SynthesisModule.ALLOY_STEEL_INGOT.get())) {
                cast += Compositions.of(stack).totalMoles() * stack.getCount();
                if (stack.getCount() > 1 || ingot.isEmpty()) ingot = stack;
            }
        }
        near(helper, total, cast, 1e-2, "The ingots hold exactly what the ladle held");
        Mixture steel = Compositions.of(ingot);
        helper.assertTrue(AlloySteel.chromium(steel) >= 1, "More than 1% chromium: " + AlloySteel.chromium(steel));
        near(helper, IronProperties.hardness(IronProperties.carbonPercent(plain), IronProperties.Treatment.NONE, 0) + AlloySteel.CR_HARDNESS,
                AlloySteel.hardness(steel, IronProperties.Treatment.NONE, 0), 0.02, "Chromium adds 0.3 to the hardness");
        IronProperties.Treatment oil = new IronProperties.Treatment(IronProperties.Quench.OIL, 0);
        helper.assertTrue(AlloySteel.hardness(steel, oil, 0) > IronProperties.hardness(IronProperties.carbonPercent(steel), oil, 0) + 0.3,
                "and lets oil harden it fully");
        helper.assertTrue(AlloySteel.resistsHydrogen(steel) && !AlloySteel.isStainless(steel), "Good for a converter shell, not yet stainless");

        // a frozen ladle takes no more
        ladle.pour(mix(IRON, 10), 1900);
        for (int i = 0; i < 60; i++) ladle.stepSecond();
        helper.assertTrue(!ladle.molten(), "Left standing it freezes");
        ItemStack refused = use(helper, player, solid(NICKEL, 1), ladlePos);
        helper.assertTrue(!refused.isEmpty() && !ladle.melt().contains(NICKEL), "Nothing dissolves in a frozen ladle");

        // no ladle below: the metal drops as a regulus
        BlockPos lonePos = new BlockPos(5, 3, 5);
        place(helper, lonePos, SynthesisModule.THERMITE_POT.get(), Direction.EAST);
        use(helper, player, solid(PYROLUSITE, 3), lonePos);
        use(helper, player, solid(ALUMINUM, 4), lonePos);
        use(helper, player, solid(MAGNESIUM, 0.1), lonePos);
        helper.assertTrue(dropped(helper).stream().anyMatch(stack -> stack.is(SynthesisModule.THERMITE_REGULUS.get())
                && Math.abs(Compositions.of(stack).amountOf(MANGANESE) - 3) < 1e-3), "Carbon-free manganese");

        // tungsten powder: WO3 in a tube furnace over a lit furnace, in hydrogen
        BlockPos tubePos = new BlockPos(5, 4, 1);
        helper.setBlock(tubePos.below(), Blocks.FURNACE.defaultBlockState().setValue(BlockStateProperties.LIT, true));
        TubeFurnaceBlockEntity tube = place(helper, tubePos, SynthesisModule.TUBE_FURNACE.get(), Direction.EAST);
        use(helper, player, solid(TUNGSTEN_TRIOXIDE, 2), tubePos);
        tube.receiveGas(mix(HYDROGEN, 6));
        tube.stepSecond();
        near(helper, 2, tube.charge().amountOf(TUNGSTEN_TRIOXIDE), 1e-9, "Cold: the hydrogen passes over it");
        for (int i = 0; i < 200; i++) tube.stepSecond();
        helper.assertTrue(tube.temperatureK() >= 1100, "At heat: " + tube.temperatureK());
        tube.receiveGas(mix(HYDROGEN, 9));
        for (int i = 0; i < 3; i++) tube.stepSecond();
        near(helper, 2, tube.charge().amountOf(TUNGSTEN), 1e-6, "WO3 + 3H2 → W");
        helper.assertTrue(!tube.charge().contains(TUNGSTEN_TRIOXIDE), "All reduced");
        Mixture highSpeed = mix(IRON, 82, TUNGSTEN, 18);
        near(helper, 3, AlloySteel.cuttingSpeedFactor(highSpeed), 1e-9, "18% tungsten: lathes cut three times as fast");
        helper.succeed();
    }

    /** 每条合成模块的配方都只对应自己的成品（与别的模块不同形）。 */
    @GameTest(template = "empty")
    public static void synthesisRecipesAreUnique(GameTestHelper helper) {
        String[] names = {"gas_producer", "shift_converter", "gas_scrubber", "stoneware_scrubber", "lead_scrubber", "gas_compressor",
                "ammonia_converter", "ammonia_condenser", "ammonia_burner", "bayer_digester", "rotary_kiln", "lead_retort",
                "thermite_pot", "steel_ladle", "tube_furnace", "soft_iron_liner", "shift_catalyst", "raw_iron_catalyst",
                "green_anode"};
        var manager = helper.getLevel().getRecipeManager();
        int checked = 0;
        for (String name : names) {
            ResourceLocation id = ResourceLocation.fromNamespaceAndPath(TRTR.MODID, name);
            var holder = manager.byKey(id).orElse(null);
            helper.assertTrue(holder != null && holder.value() instanceof ShapedRecipe, "Recipe " + name + " loads");
            ShapedRecipe recipe = (ShapedRecipe) holder.value();
            helper.assertTrue(recipe.getWidth() == 3, name + " needs a crafting table");
            List<ItemStack> grid = new ArrayList<>();
            boolean resolvable = true;
            for (Ingredient ingredient : recipe.getIngredients()) {
                if (ingredient.isEmpty()) {
                    grid.add(ItemStack.EMPTY);
                } else if (ingredient.getItems().length == 0) {
                    resolvable = false; // a material tag another module has yet to fill
                } else {
                    grid.add(ingredient.getItems()[0].copy());
                }
            }
            if (!resolvable) continue;
            var match = manager.getRecipeFor(RecipeType.CRAFTING, CraftingInput.of(recipe.getWidth(), recipe.getHeight(), grid), helper.getLevel());
            helper.assertTrue(match.isPresent() && match.get().id().equals(id), name + " is shadowed by " + match.map(found -> found.id().toString()).orElse("nothing"));
            checked++;
        }
        helper.assertTrue(checked >= 15, "Most recipes could be laid out: " + checked);
        // the kiln finishes the catalyst and the anode
        ItemStack fired = com.trtr.crafting.KilnRecipes.result(new ItemStack(SynthesisModule.RAW_IRON_CATALYST.get()), 1300);
        helper.assertTrue(fired != null && fired.is(SynthesisModule.IRON_CATALYST.get()), "Raw catalyst fires to iron catalyst");
        helper.assertTrue(com.trtr.crafting.KilnRecipes.result(new ItemStack(SynthesisModule.GREEN_ANODE.get()), 1200) == null, "Under-baked anode");
        ItemStack anode = com.trtr.crafting.KilnRecipes.result(new ItemStack(SynthesisModule.GREEN_ANODE.get()), 1300);
        helper.assertTrue(anode != null && anode.is(SynthesisModule.CARBON_ANODE.get())
                && Compositions.of(anode).amountOf(CARBON) == SynthesisModule.ANODE_CARBON_MOL, "Baked anode: 75 mol of carbon");
        helper.assertTrue(new ItemStack(com.trtr.ironworks.IronworksModule.COKE.get()).is(SynthesisModule.COKE)
                && new ItemStack(com.trtr.ironworks.IronworksModule.COAL_TAR_PITCH.get()).is(SynthesisModule.PITCH),
                "The ironworks coke and pitch fill the material tags");
        helper.succeed();
    }
}
