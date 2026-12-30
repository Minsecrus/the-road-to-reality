package com.trtr;

import java.util.List;
import java.util.UUID;

import com.mojang.authlib.GameProfile;
import com.trtr.block.Looks;
import com.trtr.block.Reconnecting;
import com.trtr.block.RunningState;
import com.trtr.chem.Solution;
import com.trtr.chemworks.ChemWorksModule;
import com.trtr.dressing.DressingModule;
import com.trtr.electric.ConductorBlock;
import com.trtr.electric.ElectricModule;
import com.trtr.environment.EnvironmentModule;
import com.trtr.fluid.FluidModule;
import com.trtr.fluid.VesselBlockEntity;
import com.trtr.fluid.VesselKind;
import com.trtr.ironworks.IronworksModule;
import com.trtr.ironworks.LookBlocks;
import com.trtr.leadsilver.LeadSilverModule;
import com.trtr.life.LifeBlocks;
import com.trtr.life.LifeModule;
import com.trtr.lime.LimeModule;
import com.trtr.synthesis.SynthesisModule;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Block;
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

    private static com.google.gson.JsonObject resource(GameTestHelper helper, String path) {
        try (var in = TRTR.class.getResourceAsStream("/assets/trtr/" + path + ".json")) {
            helper.assertTrue(in != null, "Missing resource " + path);
            return com.google.gson.JsonParser.parseReader(new java.io.InputStreamReader(in, java.nio.charset.StandardCharsets.UTF_8)).getAsJsonObject();
        } catch (java.io.IOException e) {
            throw new java.io.UncheckedIOException(path, e);
        }
    }

    private static boolean has(BlockState state, String name, String values) {
        Property<?> property = state.getBlock().getStateDefinition().getProperty(name);
        return property != null && List.of(values.split("\\|")).contains(valueName(state, property));
    }

    private static <T extends Comparable<T>> String valueName(BlockState state, Property<T> property) {
        return property.getName(state.getValue(property));
    }
}
