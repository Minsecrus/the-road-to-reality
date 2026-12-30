package com.trtr;

import java.util.List;
import java.util.UUID;

import com.mojang.authlib.GameProfile;
import com.trtr.block.Looks;
import com.trtr.block.Reconnecting;
import com.trtr.block.RunningState;
import com.trtr.chem.FluidSubstances;
import com.trtr.chem.LeadSilverSubstances;
import com.trtr.chem.Mixture;
import com.trtr.chem.Solution;
import com.trtr.chem.TRTRSubstances;
import com.trtr.chemworks.ChemWorksModule;
import com.trtr.chemworks.ContactConverterBlockEntity;
import com.trtr.chemworks.NitreBedBlockEntity;
import com.trtr.component.Compositions;
import com.trtr.dressing.DressingModule;
import com.trtr.dressing.MagneticSeparatorBlockEntity;
import com.trtr.electric.ConductorBlock;
import com.trtr.electric.ElectricModule;
import com.trtr.environment.EnvironmentModule;
import com.trtr.environment.PondBlockEntity;
import com.trtr.fluid.FluidModule;
import com.trtr.fluid.GasHolderBlockEntity;
import com.trtr.fluid.PumpBlock;
import com.trtr.fluid.VesselBlockEntity;
import com.trtr.fluid.VesselKind;
import com.trtr.ironworks.BoilerBlockEntity;
import com.trtr.ironworks.IronworksModule;
import com.trtr.ironworks.LookBlocks;
import com.trtr.ironworks.SandBedBlockEntity;
import com.trtr.leadsilver.CupellationHearthBlockEntity;
import com.trtr.leadsilver.LeadPanBlockEntity;
import com.trtr.leadsilver.LeadSilverModule;
import com.trtr.leadsilver.WeatheringBedBlockEntity;
import com.trtr.life.LifeBlockEntities.VatBlockEntity;
import com.trtr.life.LifeBlocks;
import com.trtr.life.LifeModule;
import com.trtr.lime.LimeModule;
import com.trtr.lime.SlakingPitBlockEntity;
import com.trtr.process.CastIron;
import com.trtr.process.geo.OreType;
import com.trtr.geology.GeoOres;
import com.trtr.process.Ores;
import com.trtr.synthesis.AmmoniaConverterBlockEntity;
import com.trtr.synthesis.ShiftConverterBlockEntity;
import com.trtr.synthesis.SynthesisModule;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.Property;
import net.minecraft.world.level.chunk.LevelChunk;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.event.level.ChunkEvent;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/**
 * 外观属性（docs/033）：方块状态跟着方块实体的内容变，旧存档里没有这些属性的状态照样读得进来。
 * 每个测试只动方块实体，然后看方块状态。
 */
@GameTestHolder(TRTR.MODID)
@PrefixGameTestTemplate(false)
public class LooksGameTests {
    private static final BlockPos A = new BlockPos(1, 1, 1);
    private static final BlockPos B = new BlockPos(3, 1, 1);
    private static final BlockPos C = new BlockPos(5, 1, 1);
    private static final BlockPos D = new BlockPos(1, 1, 4);
    private static final BlockPos E = new BlockPos(3, 1, 4);
    private static final BlockPos F = new BlockPos(5, 1, 4);

    private static FakePlayer player(GameTestHelper helper) {
        FakePlayer player = new FakePlayer(helper.getLevel(), new GameProfile(UUID.randomUUID(), "looks-test"));
        player.setGameMode(GameType.SURVIVAL);
        return player;
    }

    private static <T extends Comparable<T>> void shows(GameTestHelper helper, BlockPos pos, Property<T> property, T value, String what) {
        BlockState state = helper.getBlockState(pos);
        helper.assertTrue(state.hasProperty(property), what + ": " + state + " has no " + property.getName());
        helper.assertTrue(state.getValue(property).equals(value), what + ": expected " + property.getName() + "=" + value + ", got " + state);
    }

    private static <T extends net.minecraft.world.level.block.entity.BlockEntity> T put(GameTestHelper helper, BlockPos pos, Block block) {
        helper.setBlock(pos, block);
        return helper.getBlockEntity(pos);
    }

    @GameTest(template = "empty")
    public static void vesselsShowLevelLiquidClothAndBell(GameTestHelper helper) {
        VesselBlockEntity vat = put(helper, A, FluidModule.block(VesselKind.STONEWARE_VAT));
        shows(helper, A, Looks.FILL, 0, "A new vat is empty");
        vat.fill(Solution.water(1000));
        shows(helper, A, Looks.FILL, 1, "A quarter full");
        shows(helper, A, Looks.LIQUID, Looks.Liquid.WATER, "Water");
        vat.fill(Solution.water(2500));
        shows(helper, A, Looks.FILL, 2, "Nearly full");
        vat.setSolution(Solution.of(3000, FluidSubstances.SULFURIC_ACID, 6));
        shows(helper, A, Looks.LIQUID, Looks.Liquid.ACID, "Two molar sulfuric acid");
        vat.setSolution(Solution.of(3000, FluidSubstances.SODIUM_HYDROXIDE, 6));
        shows(helper, A, Looks.LIQUID, Looks.Liquid.LYE, "Caustic lye");
        vat.setSolution(Solution.of(3000, FluidSubstances.SODIUM_CHLORIDE, 9));
        shows(helper, A, Looks.LIQUID, Looks.Liquid.BRINE, "Brine");
        BlockState before = helper.getBlockState(A);
        vat.stepSecond();
        helper.assertTrue(helper.getBlockState(A) == before, "A second in which nothing changes writes no new state");
        vat.drain(4000);
        shows(helper, A, Looks.FILL, 0, "Drained");
        shows(helper, A, Looks.LIQUID, Looks.Liquid.WATER, "An empty vessel has no leftover liquid class");

        VesselBlockEntity rack = put(helper, B, FluidModule.block(VesselKind.FILTER_RACK));
        shows(helper, B, Looks.FITTED, false, "A bare rack");
        helper.assertTrue(rack.installCloth(), "Cloth goes on");
        shows(helper, B, Looks.FITTED, true, "Cloth on the rack");

        GasHolderBlockEntity holder = put(helper, C, FluidModule.GAS_HOLDER.get());
        shows(helper, C, Looks.FILL, 0, "Bell down");
        holder.accept(Mixture.of(293, TRTRSubstances.CARBON_DIOXIDE, 15));
        shows(helper, C, Looks.FILL, 1, "Bell half up");
        holder.accept(Mixture.of(293, TRTRSubstances.CARBON_DIOXIDE, 40));
        shows(helper, C, Looks.FILL, 2, "Bell up");

        helper.setBlock(D, FluidModule.PUMP.get().defaultBlockState().setValue(PumpBlock.FACING, Direction.NORTH));
        shows(helper, D, RunningState.RUNNING, false, "Pump at rest");
        helper.setBlock(D.above(), Blocks.REDSTONE_BLOCK);
        shows(helper, D, RunningState.RUNNING, true, "Pump driven by a redstone signal");
        helper.setBlock(D.above(), Blocks.AIR);
        shows(helper, D, RunningState.RUNNING, false, "Signal gone");
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void lifeVatsShowTheirContents(GameTestHelper helper) {
        VatBlockEntity pit = put(helper, A, LifeModule.TANNING_PIT.get());
        shows(helper, A, LifeBlocks.TanningPitBlock.LIQUOR, LifeBlocks.TanningPitBlock.Bath.NONE, "Dry pit");
        pit.setMode("BARK");
        shows(helper, A, LifeBlocks.TanningPitBlock.LIQUOR, LifeBlocks.TanningPitBlock.Bath.BARK, "Bark liquor");
        pit.items().set(0, new ItemStack(TRTRItems.SCRAPED_HIDE.get()));
        pit.setStart(helper.getLevel().getGameTime());
        shows(helper, A, LifeBlocks.TanningPitBlock.HIDES, true, "Hides soaking");
        pit.clear();
        shows(helper, A, LifeBlocks.TanningPitBlock.HIDES, false, "Hides taken out");

        VatBlockEntity pot = put(helper, B, LifeModule.CLAY_POT.get());
        shows(helper, B, LifeBlocks.PotBlock.CONTENTS, 0, "Empty pot");
        pot.setA(1);
        shows(helper, B, LifeBlocks.PotBlock.CONTENTS, 1, "Water in the pot");
        pot.setB(1);
        shows(helper, B, LifeBlocks.PotBlock.STEAMER, true, "Steamer on the pot");
        pot.add(new ItemStack(LifeModule.FLOUR.get()));
        shows(helper, B, LifeBlocks.PotBlock.CONTENTS, 2, "Food in the pot");

        VatBlockEntity pen = put(helper, C, LifeModule.MANURE_PEN.get());
        shows(helper, C, Looks.FILL, 0, "Clean trough");
        helper.spawnWithNoFreeWill(EntityType.COW, C.east());
        helper.spawnWithNoFreeWill(EntityType.COW, C.south());
        pen.advance(4L * LifeBlocks.PenBlock.TICKS_PER_DAY);
        shows(helper, C, Looks.FILL, 1, "Two cows, four days: half a trough");
        pen.advance(4L * LifeBlocks.PenBlock.TICKS_PER_DAY);
        shows(helper, C, Looks.FILL, 2, "Eight days: full");
        helper.killAllEntitiesOfClass(net.minecraft.world.entity.animal.Cow.class);
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void pitsPansBedsAndHearthsShowTheirCharge(GameTestHelper helper) {
        PondBlockEntity pond = put(helper, A, EnvironmentModule.NEUTRALIZATION_POND.get());
        shows(helper, A, Looks.FILL, 0, "No lime in the pond");
        helper.assertTrue(pond.addLime(), "Lime goes in");
        shows(helper, A, Looks.FILL, 1, "One charge of lime");
        while (pond.addLime()) { }
        shows(helper, A, Looks.FILL, 2, "Pond full of lime");

        SlakingPitBlockEntity slaking = put(helper, B, LimeModule.SLAKING_PIT.get());
        shows(helper, B, Looks.FILL, 0, "Dry slaking pit");
        helper.assertTrue(slaking.addBucket(), "A bucket of water");
        shows(helper, B, Looks.FILL, 1, "One bucket of four");
        while (slaking.addBucket()) { }
        shows(helper, B, Looks.FILL, 2, "Pit full of water");

        LeadPanBlockEntity pan = put(helper, C, LeadSilverModule.LEAD_PAN.get());
        shows(helper, C, Looks.FILL, 0, "Empty pan");
        helper.assertTrue(pan.charge(Compositions.with(LeadSilverModule.CRUDE_LEAD.get(), Mixture.of(293, LeadSilverSubstances.LEAD, 10))), "Lead in the pan");
        shows(helper, C, Looks.FILL, 1, "Ten of eighty mol");
        shows(helper, C, Looks.MOLTEN, false, "Cold lead");
        helper.setBlock(C.below(), Blocks.FIRE);
        for (int i = 0; i < 600 && !pan.molten(); i++) pan.stepSecond();
        helper.assertTrue(pan.molten(), "Lead melts over a fire");
        shows(helper, C, Looks.MOLTEN, true, "Molten lead");
        helper.setBlock(C.below(), Blocks.STONE);

        WeatheringBedBlockEntity bed = put(helper, D, LeadSilverModule.WEATHERING_BED.get());
        shows(helper, D, Looks.FILL, 0, "Empty bed");
        ItemStack ore = GeoOres.chunk(OreType.CHALCOPYRITE, Ores.Grade.MEDIUM);
        helper.assertTrue(WeatheringBedBlockEntity.accepts(ore) && bed.pile(ore), "Sulfide ore on the bed");
        shows(helper, D, Looks.FILL, 1, "One piece of sixteen");
        while (bed.pile(ore)) { }
        shows(helper, D, Looks.FILL, 2, "Bed piled full");

        CupellationHearthBlockEntity hearth = put(helper, E, LeadSilverModule.CUPELLATION_HEARTH.get());
        shows(helper, E, Looks.FITTED, false, "No cupel");
        FakePlayer player = player(helper);
        ItemStack cupel = new ItemStack(LeadSilverModule.CUPEL.get());
        player.setItemInHand(InteractionHand.MAIN_HAND, cupel);
        helper.assertTrue(hearth.useItem(cupel, player, InteractionHand.MAIN_HAND) && hearth.hasCupel(), "The cupel is set");
        shows(helper, E, Looks.FITTED, true, "Cupel in the hearth");
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void ironworksShowWaterMouldAndCharge(GameTestHelper helper) {
        BoilerBlockEntity boiler = put(helper, A, IronworksModule.IRON_BOILER.get());
        shows(helper, A, Looks.FILL, 0, "Dry boiler");
        boiler.addWater(Solution.water(500));
        helper.assertTrue(helper.getBlockState(A).getValue(Looks.FILL) > 0, "Water in the gauge glass: " + boiler.boiler().waterFraction());
        while (boiler.addWater(Solution.water(1000)) > 0) { }
        shows(helper, A, Looks.FILL, 2, "Boiler full");

        SandBedBlockEntity sand = put(helper, B, IronworksModule.SAND_BED.get());
        shows(helper, B, Looks.FITTED, false, "Smooth sand");
        helper.assertTrue(sand.setMold(CastIron.Casting.POT), "A mould is pressed");
        shows(helper, B, Looks.FITTED, true, "Mould in the sand");

        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void convertersBedsAndSeparatorsShowTheirState(GameTestHelper helper) {
        FakePlayer player = player(helper);
        ContactConverterBlockEntity contact = put(helper, A, ChemWorksModule.CONTACT_CONVERTER.get());
        shows(helper, A, Looks.FITTED, false, "No catalyst");
        helper.assertTrue(contact.useItem(new ItemStack(ChemWorksModule.VANADIUM_CATALYST.get()), player, InteractionHand.MAIN_HAND), "Catalyst fitted");
        shows(helper, A, Looks.FITTED, true, "Catalyst in the converter");

        ShiftConverterBlockEntity shift = put(helper, B, SynthesisModule.SHIFT_CONVERTER.get());
        helper.assertTrue(shift.install(new ItemStack(SynthesisModule.SHIFT_CATALYST.get())), "Shift catalyst fitted");
        shows(helper, B, Looks.FITTED, true, "Catalyst in the shift converter");

        AmmoniaConverterBlockEntity ammonia = put(helper, C, SynthesisModule.AMMONIA_CONVERTER.get());
        shows(helper, C, Looks.FITTED, false, "Empty synthesis converter");
        helper.assertTrue(ammonia.installCatalyst(new ItemStack(SynthesisModule.IRON_CATALYST.get())), "Iron catalyst fitted");
        shows(helper, C, Looks.FITTED, true, "Catalyst in the synthesis converter");

        NitreBedBlockEntity nitre = put(helper, D, ChemWorksModule.NITRE_BED.get());
        shows(helper, D, Looks.FILL, 0, "Bare bed");
        helper.assertTrue(nitre.useItem(new ItemStack(LifeModule.MANURE.get()), player, InteractionHand.MAIN_HAND), "Manure on the bed");
        shows(helper, D, Looks.FILL, 1, "Bed being charged");
        for (int i = 0; i < 8; i++) {
            nitre.useItem(new ItemStack(LifeModule.MANURE.get()), player, InteractionHand.MAIN_HAND);
            nitre.useItem(new ItemStack(LifeModule.AGRICULTURAL_LIME.get()), player, InteractionHand.MAIN_HAND);
            nitre.useItem(new ItemStack(LimeModule.WOOD_ASH.get()), player, InteractionHand.MAIN_HAND);
        }
        shows(helper, D, Looks.FILL, 2, "Bed charged and ripening");

        MagneticSeparatorBlockEntity separator = put(helper, E, DressingModule.MAGNETIC_SEPARATOR.get());
        separator.stepSecond();
        shows(helper, E, RunningState.RUNNING, false, "Magnet off");
        helper.setBlock(E.above(), Blocks.REDSTONE_BLOCK);
        separator.stepSecond();
        shows(helper, E, RunningState.RUNNING, true, "Magnet on");
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void wiresReachOnlyForWhatTheyLinkTo(GameTestHelper helper) {
        helper.setBlock(A, ElectricModule.OVERHEAD_WIRE.get());
        helper.setBlock(A.north(), Blocks.STONE);
        BlockState alone = helper.getBlockState(A);
        helper.assertTrue(ConductorBlock.SIDES.values().stream().noneMatch(alone::getValue), "A wire beside stone reaches nowhere: " + alone);
        helper.setBlock(A.east(), ElectricModule.BUSBAR.get());
        shows(helper, A, ConductorBlock.SIDES.get(Direction.EAST), true, "Wire reaches for the bus bar");
        shows(helper, A.east(), ConductorBlock.SIDES.get(Direction.WEST), true, "Bus bar reaches for the wire");
        shows(helper, A, ConductorBlock.SIDES.get(Direction.NORTH), false, "Still nothing towards the stone");
        helper.setBlock(A.above(), ElectricModule.INCANDESCENT_LAMP.get());
        shows(helper, A, ConductorBlock.SIDES.get(Direction.UP), true, "Wire reaches for the lamp");
        helper.setBlock(A.east(), Blocks.AIR);
        shows(helper, A, ConductorBlock.SIDES.get(Direction.EAST), false, "Bus bar gone");
        helper.succeed();
    }

    /** 旧存档里的管道和导线没算过连接：区块载入时排一刻，自己补上（docs/033 缺陷）。 */
    @GameTest(template = "empty")
    public static void connectionsFromOldSavesAreRepairedWhenTheChunkLoads(GameTestHelper helper) {
        int silent = Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE; // as read from disk: no shape updates
        List<Block> blocks = List.of(FluidModule.CERAMIC_PIPE.get(), FluidModule.GAS_PIPE.get(), ElectricModule.OVERHEAD_WIRE.get());
        for (int i = 0; i < blocks.size(); i++) {
            BlockPos pos = helper.absolutePos(new BlockPos(1, 1, 1 + 2 * i));
            helper.getLevel().setBlock(pos, blocks.get(i).defaultBlockState(), silent);
            helper.getLevel().setBlock(pos.east(), blocks.get(i).defaultBlockState(), silent);
            helper.assertTrue(((Reconnecting) blocks.get(i)).unconnected(helper.getLevel().getBlockState(pos)), "Placed like an old save: unconnected");
        }
        LevelChunk chunk = helper.getLevel().getChunkAt(helper.absolutePos(new BlockPos(1, 1, 1)));
        LevelChunk other = helper.getLevel().getChunkAt(helper.absolutePos(new BlockPos(2, 1, 5)));
        Reconnecting.OnChunkLoad.onLoad(new ChunkEvent.Load(chunk, false));
        if (other != chunk) Reconnecting.OnChunkLoad.onLoad(new ChunkEvent.Load(other, false));
        helper.runAfterDelay(4, () -> {
            for (int i = 0; i < blocks.size(); i++) {
                BlockPos pos = new BlockPos(1, 1, 1 + 2 * i);
                shows(helper, pos, net.minecraft.world.level.block.PipeBlock.EAST, true, "Repaired after load: " + blocks.get(i));
                shows(helper, pos.east(), net.minecraft.world.level.block.PipeBlock.WEST, true, "And its neighbour");
            }
            helper.succeed();
        });
    }

    /** 没有新属性的旧方块状态读进来取默认值；方块实体第一次变动时补上真实的外观。 */
    @GameTest(template = "empty")
    public static void oldSavedStatesStillLoad(GameTestHelper helper) {
        record Old(Block block, String properties, Property<?> added, Object expected) { }
        List<Old> olds = List.of(
                new Old(FluidModule.block(VesselKind.STONEWARE_VAT), "", Looks.FILL, 0),
                new Old(FluidModule.block(VesselKind.RETORT), "facing=east", Looks.LIQUID, Looks.Liquid.WATER),
                new Old(FluidModule.block(VesselKind.FILTER_RACK), "", Looks.FITTED, false),
                new Old(FluidModule.GAS_HOLDER.get(), "", Looks.FILL, 0),
                new Old(FluidModule.PUMP.get(), "facing=up", RunningState.RUNNING, false),
                new Old(LifeModule.TANNING_PIT.get(), "", LifeBlocks.TanningPitBlock.HIDES, false),
                new Old(LifeModule.CLAY_POT.get(), "", LifeBlocks.PotBlock.CONTENTS, 0),
                new Old(LifeModule.MANURE_PEN.get(), "", Looks.FILL, 0),
                new Old(EnvironmentModule.TAILINGS_POND.get(), "", Looks.FILL, 0),
                new Old(LimeModule.SLAKING_PIT.get(), "", Looks.FILL, 0),
                new Old(LeadSilverModule.LEAD_PAN.get(), "", Looks.MOLTEN, false),
                new Old(LeadSilverModule.WEATHERING_BED.get(), "", Looks.FILL, 0),
                new Old(LeadSilverModule.CUPELLATION_HEARTH.get(), "facing=south,lit=true,flash=false", Looks.FITTED, false),
                new Old(IronworksModule.STEEL_BOILER.get(), "facing=west,lit=true", Looks.FILL, 0),
                new Old(IronworksModule.SAND_BED.get(), "facing=west,lit=false", Looks.FITTED, false),
                new Old(IronworksModule.BYPRODUCT_OVEN.get(), "facing=west,lit=true", LookBlocks.CokeOven.CHARGE, 0),
                new Old(IronworksModule.WATT_ENGINE.get(), "facing=east", RunningState.RUNNING, false),
                new Old(com.trtr.power.PowerModule.WOODEN_SHAFT.get(), "axis=x", RunningState.RUNNING, false),
                new Old(com.trtr.power.PowerModule.OVERSHOT_WHEEL.get(), "axis=z,up=true,down=false", RunningState.RUNNING, false),
                new Old(com.trtr.power.PowerModule.GEARBOX.get(), "", RunningState.RUNNING, false),
                new Old(com.trtr.power.PowerModule.STAMP_MILL.get(), "facing=south", RunningState.RUNNING, false),
                new Old(ElectricModule.OVERHEAD_WIRE.get(), "facing=south", ConductorBlock.SIDES.get(Direction.UP), false),
                new Old(ElectricModule.DYNAMO.get(), "facing=south", RunningState.RUNNING, false),
                new Old(ChemWorksModule.CONTACT_CONVERTER.get(), "facing=south", Looks.FITTED, false),
                new Old(ChemWorksModule.NITRE_BED.get(), "", Looks.FILL, 0),
                new Old(ChemWorksModule.CEMENT_KILN.get(), "facing=south", RunningState.RUNNING, false),
                new Old(SynthesisModule.AMMONIA_CONVERTER.get(), "facing=south", Looks.FITTED, false),
                new Old(DressingModule.MAGNETIC_SEPARATOR.get(), "facing=south", RunningState.RUNNING, false));
        for (Old old : olds) {
            CompoundTag saved = new CompoundTag();
            saved.putString("Name", BuiltInRegistries.BLOCK.getKey(old.block()).toString());
            CompoundTag properties = new CompoundTag();
            for (String pair : old.properties().split(",")) {
                if (!pair.isEmpty()) properties.putString(pair.split("=")[0], pair.split("=")[1]);
            }
            if (!properties.isEmpty()) saved.put("Properties", properties);
            BlockState loaded = NbtUtils.readBlockState(BuiltInRegistries.BLOCK.asLookup(), saved);
            helper.assertTrue(loaded.is(old.block()), "Old state of " + old.block() + " loads as " + loaded);
            helper.assertTrue(loaded.getValue(old.added()).equals(old.expected()), "Missing property takes its default: " + loaded);
            for (String pair : old.properties().split(",")) {
                if (!pair.isEmpty()) {
                    helper.assertTrue(loaded.toString().contains(pair), "Old property kept (" + pair + "): " + loaded);
                }
            }
        }
        // A vat saved full before the property existed: state says empty until the entity next changes.
        BlockPos pos = helper.absolutePos(A);
        helper.getLevel().setBlock(pos, FluidModule.block(VesselKind.STONEWARE_VAT).defaultBlockState(), Block.UPDATE_CLIENTS);
        VesselBlockEntity vat = helper.getBlockEntity(A);
        CompoundTag tag = vat.saveWithoutMetadata(helper.getLevel().registryAccess());
        VesselBlockEntity full = new VesselBlockEntity(pos, vat.getBlockState());
        full.fill(Solution.water(4000));
        vat.loadWithComponents(full.saveWithoutMetadata(helper.getLevel().registryAccess()), helper.getLevel().registryAccess());
        helper.assertTrue(tag != null && helper.getBlockState(A).getValue(Looks.FILL) == 0, "Loaded from disk: nothing written yet");
        vat.stepSecond();
        shows(helper, A, Looks.FILL, 2, "Caught up on the first step");
        helper.succeed();
    }

    /** 有 running 属性的方块，转和停必须画得不一样：除 running 外相同的两个状态，指向的模型文件不同，内容也不同。 */
    @GameTest(template = "empty")
    public static void runningNeverLooksLikeIdle(GameTestHelper helper) {
        int blocks = 0;
        for (Block block : BuiltInRegistries.BLOCK) {
            var id = BuiltInRegistries.BLOCK.getKey(block);
            if (!id.getNamespace().equals(TRTR.MODID) || !block.defaultBlockState().hasProperty(RunningState.RUNNING)) continue;
            blocks++;
            var states = resource(helper, "blockstates/" + id.getPath());
            for (BlockState idle : block.getStateDefinition().getPossibleStates()) {
                if (idle.getValue(RunningState.RUNNING)) continue;
                BlockState running = idle.setValue(RunningState.RUNNING, true);
                List<String> still = shownModels(states, idle);
                List<String> moving = shownModels(states, running);
                helper.assertTrue(!still.isEmpty() && !moving.isEmpty(), "Both states of " + idle + " show a model");
                helper.assertTrue(!still.equals(moving), running + " shows the same models as at rest: " + still);
                helper.assertTrue(!still.stream().map(model -> resource(helper, "models/" + model)).toList()
                        .equals(moving.stream().map(model -> resource(helper, "models/" + model)).toList()),
                        running + ": the files " + still + " and " + moving + " hold the same model");
            }
        }
        helper.assertTrue(blocks >= 55, "Every machine with a running state was looked at, got " + blocks);
        helper.succeed();
    }

    private static com.google.gson.JsonObject resource(GameTestHelper helper, String path) {
        try (var in = TRTR.class.getResourceAsStream("/assets/trtr/" + path + ".json")) {
            helper.assertTrue(in != null, "Missing resource " + path);
            return com.google.gson.JsonParser.parseReader(new java.io.InputStreamReader(in, java.nio.charset.StandardCharsets.UTF_8)).getAsJsonObject();
        } catch (java.io.IOException e) {
            throw new java.io.UncheckedIOException(path, e);
        }
    }

    /** 方块状态文件为这个状态画出的模型（变体一个，多部件若干个），去掉命名空间。 */
    private static List<String> shownModels(com.google.gson.JsonObject file, BlockState state) {
        java.util.stream.Stream<com.google.gson.JsonElement> shown;
        if (file.has("variants")) {
            shown = file.getAsJsonObject("variants").entrySet().stream()
                    .filter(variant -> java.util.Arrays.stream(variant.getKey().split(",")).filter(part -> !part.isEmpty())
                            .allMatch(part -> has(state, part.split("=")[0], part.split("=")[1])))
                    .map(java.util.Map.Entry::getValue);
        } else {
            shown = file.getAsJsonArray("multipart").asList().stream().map(com.google.gson.JsonElement::getAsJsonObject)
                    .filter(part -> !part.has("when") || part.getAsJsonObject("when").entrySet().stream()
                            .allMatch(wanted -> has(state, wanted.getKey(), wanted.getValue().getAsString())))
                    .map(part -> part.get("apply"));
        }
        return shown.map(apply -> apply.getAsJsonObject().get("model").getAsString()).map(model -> model.substring(model.indexOf(':') + 1)).toList();
    }

    private static boolean has(BlockState state, String name, String values) {
        Property<?> property = state.getBlock().getStateDefinition().getProperty(name);
        return property != null && List.of(values.split("\\|")).contains(valueName(state, property));
    }

    private static <T extends Comparable<T>> String valueName(BlockState state, Property<T> property) {
        return property.getName(state.getValue(property));
    }

    /** docs/033 缺陷：消化坑和鞣池曾共用 message.trtr.pit_water，消化坑显示的是鞣池的话。 */
    @GameTest(template = "empty")
    public static void slakingPitAndTanningPitSpeakForThemselves(GameTestHelper helper) throws java.io.IOException {
        SlakingPitBlockEntity pit = put(helper, A, LimeModule.SLAKING_PIT.get());
        pit.addBucket();
        var status = (net.minecraft.network.chat.contents.TranslatableContents) pit.status(helper.getLevel().getGameTime()).getContents();
        helper.assertTrue(status.getKey().equals("message.trtr.pit_water") && status.getArgs().length == 1, "The slaking pit reports its water");
        for (String locale : List.of("en_us", "zh_cn")) {
            try (var in = TRTR.class.getResourceAsStream("/assets/trtr/lang/" + locale + ".json")) {
                var lang = com.google.gson.JsonParser.parseReader(new java.io.InputStreamReader(in, java.nio.charset.StandardCharsets.UTF_8)).getAsJsonObject();
                helper.assertTrue(lang.get("message.trtr.pit_water").getAsString().contains("%s"), locale + ": the slaking pit's line names the amount of water");
                for (LifeBlocks.TanningPitBlock.Bath bath : LifeBlocks.TanningPitBlock.Bath.values()) {
                    String key = "message.trtr.tanning_pit_" + bath.getSerializedName();
                    helper.assertTrue(lang.has(key) && !lang.get(key).getAsString().contains("%s"), locale + ": " + key);
                }
            }
        }
        helper.succeed();
    }

    /**
     * docs/033 缺陷：模型不是实心立方体、碰撞箱却是整块的方块，按整块给邻面压环境光暗影（截图里齿轮箱、滤布架周围那一圈）。
     * 名单是客户端自检查出来的（open_model_lit_as_full_cube，docs/032）；这里守住它们不再按整块遮蔽，也不遮挡邻面。
     */
    @GameTest(template = "empty")
    public static void openModelsDoNotShadeTheirNeighboursLikeFullCubes(GameTestHelper helper) {
        List<String> ids = List.of(
                "absorption_tower", "ammonia_burner", "ammonia_condenser", "ammonia_converter", "arc_furnace", "barrel", "bayer_digester",
                "bloomery_door", "brick_oven", "copper_refining_cell", "diaphragm_cell", "downs_cell", "dynamo", "electric_motor",
                "filter_rack", "firewood_stack", "gas_compressor", "gas_holder", "gas_producer", "gas_scrubber", "gearbox",
                "hall_heroult_cell", "iron_tank", "large_barrel", "lead_acid_battery", "lead_chamber", "lead_retort", "lead_scrubber",
                "lead_tank", "magnesium_cell", "mercury_cell", "plating_bath", "pump", "resistance_furnace", "rotary_kiln",
                "rubble", "shift_converter", "steel_ladle", "stoneware_scrubber", "thermite_pot", "tube_furnace", "water_electrolyser",
                "water_turbine", "zinc_electrowinning_cell",
                "nitre_bed");
        BlockPos pos = helper.absolutePos(A);
        for (String id : ids) {
            Block block = BuiltInRegistries.BLOCK.get(net.minecraft.resources.ResourceLocation.fromNamespaceAndPath(TRTR.MODID, id));
            helper.assertTrue(block != Blocks.AIR, id + " is registered");
            for (BlockState state : block.getStateDefinition().getPossibleStates()) {
                helper.assertTrue(state.getShadeBrightness(helper.getLevel(), pos) == 1.0F, state + " shades its neighbours like a full cube");
                helper.assertTrue(!state.isSolidRender(helper.getLevel(), pos), state + " would hide its neighbours' faces");
            }
        }
        helper.succeed();
    }
}
