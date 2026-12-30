package com.trtr;

import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.authlib.GameProfile;
import com.trtr.dressing.DressingModule;
import com.trtr.dressing.MagneticSeparatorBlock;
import com.trtr.dressing.SluiceBlock;
import com.trtr.mineworks.MineBlocks;
import com.trtr.mineworks.MineWorksModule;
import com.trtr.power.MachineBlock;
import com.trtr.power.OvershotWheelBlock;
import com.trtr.power.PowerModule;
import com.trtr.power.WheelBlock;
import com.trtr.power.WoodworkingBenchBlock;
import com.trtr.rockbreak.DrillHoleBlock;
import com.trtr.rockbreak.RockBreakModule;
import com.trtr.rockbreak.TimberSetBlock;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.EmptyBlockGetter;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.DirectionProperty;
import net.minecraft.world.level.block.state.properties.Property;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** 动力、选矿、井巷、破岩四个模块的朝向、外形和相连外观；以及方块状态文件与模型、贴图是否对得上。 */
@GameTestHolder(TRTR.MODID)
@PrefixGameTestTemplate(false)
public class MechModelGameTests {
    private static final BlockPos FLOOR = new BlockPos(4, 1, 4);

    private static FakePlayer player(GameTestHelper helper, Direction looking) {
        FakePlayer player = new FakePlayer(helper.getLevel(), new GameProfile(UUID.randomUUID(), "model-test"));
        player.setGameMode(GameType.SURVIVAL);
        Vec3 origin = Vec3.atCenterOf(helper.absolutePos(FLOOR.above().relative(looking, -2)));
        player.moveTo(origin.x, origin.y, origin.z, looking.toYRot(), 0);
        return player;
    }

    /** Places the block item on top of the floor block, through the game mode like a real player. */
    private static BlockState place(GameTestHelper helper, Block block, Direction looking) {
        BlockPos pos = FLOOR.above();
        helper.setBlock(FLOOR, Blocks.STONE);
        helper.setBlock(pos, Blocks.AIR);
        FakePlayer player = player(helper, looking);
        ItemStack stack = new ItemStack(block);
        player.setItemInHand(InteractionHand.MAIN_HAND, stack);
        BlockPos floor = helper.absolutePos(FLOOR);
        player.gameMode.useItemOn(player, helper.getLevel(), stack, InteractionHand.MAIN_HAND,
                new BlockHitResult(Vec3.atCenterOf(floor).add(0, 0.5, 0), Direction.UP, floor, false));
        BlockState state = helper.getBlockState(pos);
        helper.assertTrue(state.is(block), "Placed " + block + ", got " + state);
        return state;
    }

    @GameTest(template = "empty")
    public static void frontsTurnTowardsThePlayerWhenPlaced(GameTestHelper helper) {
        Map<Block, DirectionProperty> fronts = Map.of(
                MineWorksModule.VENTILATION_FURNACE.get(), MineBlocks.VentilationFurnaceBlock.FACING,
                MineWorksModule.WINDLASS.get(), MineBlocks.WindlassBlock.FACING,
                PowerModule.WOODWORKING_BENCH.get(), WoodworkingBenchBlock.FACING,
                DressingModule.MAGNETIC_SEPARATOR.get(), MagneticSeparatorBlock.FACING);
        for (Direction looking : Direction.Plane.HORIZONTAL) {
            fronts.forEach((block, facing) -> helper.assertTrue(place(helper, block, looking).getValue(facing) == looking.getOpposite(),
                    block + " looks back at a player facing " + looking));
            helper.assertTrue(place(helper, MineWorksModule.WHEELBARROW.get(), looking).getValue(MineBlocks.WheelbarrowBlock.FACING) == looking,
                    "The barrow's wheel points away from the player");
        }
        helper.setBlock(FLOOR.above(), Blocks.AIR);
        helper.succeed();
    }

    /** Worlds saved before these properties existed: the missing ones read as their defaults. */
    @GameTest(template = "empty")
    public static void statesSavedWithoutTheNewPropertiesStillLoad(GameTestHelper helper) {
        for (Block block : List.of(MineWorksModule.VENTILATION_FURNACE.get(), MineWorksModule.WINDLASS.get(),
                MineWorksModule.WHEELBARROW.get(), PowerModule.WOODWORKING_BENCH.get(), DressingModule.MAGNETIC_SEPARATOR.get(),
                RockBreakModule.DRILL_HOLE.get(), RockBreakModule.TIMBER_SET.get(), PowerModule.OVERSHOT_WHEEL.get())) {
            CompoundTag saved = new CompoundTag();
            saved.putString("Name", BuiltInRegistries.BLOCK.getKey(block).toString());
            BlockState loaded = NbtUtils.readBlockState(BuiltInRegistries.BLOCK.asLookup(), saved);
            helper.assertTrue(loaded == block.defaultBlockState(), block + " loads as its default state, got " + loaded);
            for (Property<?> property : loaded.getProperties()) {
                if (property instanceof DirectionProperty facing) {
                    helper.assertTrue(loaded.getValue(facing) == Direction.NORTH, block + " faces north by default");
                }
            }
        }
        helper.succeed();
    }

    private static VoxelShape shape(BlockState state) {
        return state.getShape(EmptyBlockGetter.INSTANCE, BlockPos.ZERO);
    }

    /** Is there anything solid at this point (in sixteenths)? */
    private static boolean solid(BlockState state, double x, double y, double z) {
        return shape(state).toAabbs().stream().anyMatch(box -> box.contains(x / 16, y / 16, z / 16));
    }

    @GameTest(template = "empty")
    public static void outlinesFollowTheModels(GameTestHelper helper) {
        BlockState pump = PowerModule.CHAIN_PUMP.get().defaultBlockState();
        helper.assertTrue(solid(pump.setValue(MachineBlock.FACING, Direction.NORTH), 8, 4, 1), "The spout sticks out to the north");
        helper.assertTrue(solid(pump.setValue(MachineBlock.FACING, Direction.EAST), 15, 4, 8), "Turned east, it sticks out to the east");

        BlockState hammer = PowerModule.TRIP_HAMMER.get().defaultBlockState();
        for (Direction facing : Direction.Plane.HORIZONTAL) {
            helper.assertTrue(!solid(hammer.setValue(MachineBlock.FACING, facing), 8, 2, 8), "Room for the work under the hammer");
            helper.assertTrue(solid(hammer.setValue(MachineBlock.FACING, facing), 8, 12, 8), "The head hangs over the middle");
        }
        helper.assertTrue(solid(hammer.setValue(MachineBlock.FACING, Direction.NORTH), 2, 5, 3.5)
                && !solid(hammer.setValue(MachineBlock.FACING, Direction.SOUTH), 2, 5, 3.5), "The posts stand behind the head");
        // The feed box and head motion of the shaking table: its north side looks back at the player.
        BlockState table = DressingModule.SHAKING_TABLE.get().defaultBlockState();
        helper.assertTrue(solid(table.setValue(MachineBlock.FACING, Direction.NORTH), 15, 10, 8), "Head motion on the east, facing north");
        helper.assertTrue(solid(table.setValue(MachineBlock.FACING, Direction.SOUTH), 1, 10, 8), "Head motion on the west, facing south");

        BlockState sluice = DressingModule.SLUICE.get().defaultBlockState();
        helper.assertTrue(!solid(sluice, 8, 5, 8) && solid(sluice, 1, 5, 8), "The sluice is an open trough");
        BlockState across = sluice.setValue(SluiceBlock.FACING, Direction.EAST);
        helper.assertTrue(solid(across, 8, 5, 1) && !solid(across, 1, 5, 8), "whose sides turn with it");
        helper.assertTrue(!solid(DressingModule.MORTAR.get().defaultBlockState(), 8, 8, 8), "The mortar is hollow");

        BlockState chute = MineWorksModule.ORE_CHUTE.get().defaultBlockState();
        helper.assertTrue(solid(chute, 8, 14, 14) && !solid(chute, 8, 6, 2), "The chute falls towards the north");
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void stackedOvershotWheelsDrawAsOneLoop(GameTestHelper helper) {
        OvershotWheelBlock block = (OvershotWheelBlock) PowerModule.OVERSHOT_WHEEL.get();
        BlockState wheel = block.defaultBlockState().setValue(WheelBlock.AXIS, Direction.Axis.Z);
        BlockPos base = new BlockPos(4, 2, 4);
        for (int i = 0; i < 3; i++) helper.setBlock(base.above(i), wheel);
        // One lying across is a different wheel.
        helper.setBlock(base.above(3), wheel.setValue(WheelBlock.AXIS, Direction.Axis.X));
        assertLinks(helper, base, true, false);
        assertLinks(helper, base.above(), true, true);
        assertLinks(helper, base.above(2), false, true);
        assertLinks(helper, base.above(3), false, false);

        // A player's wheel links up at once.
        BlockState placed = place(helper, block, Direction.NORTH);
        helper.assertTrue(placed.getValue(WheelBlock.AXIS) == Direction.Axis.Z, "Axle along the player's view");
        assertLinks(helper, FLOOR.above(), true, false);
        assertLinks(helper, FLOOR.above(2), true, true);

        helper.setBlock(FLOOR.above(2), Blocks.AIR);
        assertLinks(helper, FLOOR.above(), false, false);
        for (int i = 0; i < 4; i++) helper.setBlock(base.above(i), Blocks.AIR);
        helper.succeed();
    }

    private static void assertLinks(GameTestHelper helper, BlockPos pos, boolean up, boolean down) {
        BlockState state = helper.getBlockState(pos);
        helper.assertTrue(state.getValue(OvershotWheelBlock.UP) == up && state.getValue(OvershotWheelBlock.DOWN) == down,
                "Wheel at " + pos + " up=" + up + " down=" + down + ", got " + state);
    }

    @GameTest(template = "empty")
    public static void theBoreOpensOnTheFaceThatWasDrilled(GameTestHelper helper) {
        BlockPos rock = new BlockPos(4, 2, 4);
        BlockPos target = helper.absolutePos(rock);
        for (Direction face : Direction.values()) {
            helper.setBlock(rock, Blocks.STONE);
            FakePlayer player = player(helper, Direction.NORTH);
            ItemStack drill = new ItemStack(RockBreakModule.CREATIVE_ROCK_DRILL.get());
            player.setItemInHand(InteractionHand.MAIN_HAND, drill);
            player.gameMode.useItemOn(player, helper.getLevel(), drill, InteractionHand.MAIN_HAND,
                    new BlockHitResult(Vec3.atCenterOf(target), face, target, false));
            helper.assertBlockPresent(RockBreakModule.DRILL_HOLE.get(), rock);
            helper.assertTrue(helper.getBlockState(rock).getValue(DrillHoleBlock.FACING) == face, "Bored from " + face);
        }
        helper.setBlock(rock, Blocks.AIR);
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void beamsAreBlockedUpWherePropsStandUnderThem(GameTestHelper helper) {
        BlockPos beam = new BlockPos(4, 3, 4);
        helper.setBlock(beam, RockBreakModule.TIMBER_SET.get());
        helper.assertTrue(!helper.getBlockState(beam).getValue(TimberSetBlock.PROPPED), "Nothing under the beam");
        helper.setBlock(beam.below(), RockBreakModule.TIMBER_PROP.get());
        helper.assertTrue(helper.getBlockState(beam).getValue(TimberSetBlock.PROPPED), "A crib closes the gap to the prop");
        helper.setBlock(beam.below(), Blocks.AIR);
        helper.assertTrue(!helper.getBlockState(beam).getValue(TimberSetBlock.PROPPED), "and goes with it");
        helper.setBlock(beam, Blocks.AIR);
        helper.succeed();
    }

    // ---- 资源引用

    private static JsonObject json(String path) {
        try (InputStream in = TRTR.class.getResourceAsStream("/assets/trtr/" + path)) {
            return in == null ? null : JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject();
        } catch (IOException e) {
            throw new IllegalStateException(path, e);
        }
    }

    private static List<Block> blocks() {
        List<Block> blocks = new ArrayList<>();
        BuiltInRegistries.BLOCK.forEach(block -> {
            String owner = block.getClass().getPackageName();
            String id = BuiltInRegistries.BLOCK.getKey(block).getPath();
            boolean plain = id.equals("brattice") || id.equals("waste_rock") || id.equals("masonry_arch") || id.equals("mine_fan");
            if (BuiltInRegistries.BLOCK.getKey(block).getNamespace().equals(TRTR.MODID) && (plain || !id.equals("cement_kiln")
                    && (block.getClass() != MachineBlock.class || List.of("powered_bellows", "trip_hammer", "chain_pump", "winch").contains(id))
                    && (owner.equals("com.trtr.power") || owner.equals("com.trtr.dressing") || owner.equals("com.trtr.mineworks")
                            || owner.equals("com.trtr.rockbreak")))) {
                blocks.add(block);
            }
        });
        return blocks;
    }

    /** Every state picks exactly one variant, every variant's model exists, and so does every texture it names. */
    @GameTest(template = "empty")
    public static void everyStateHasAModelAndEveryModelItsTextures(GameTestHelper helper) {
        List<Block> blocks = blocks();
        helper.assertTrue(blocks.size() == 51, "All blocks of the four modules, got " + blocks.size());
        for (Block block : blocks) {
            String id = BuiltInRegistries.BLOCK.getKey(block).getPath();
            JsonObject file = json("blockstates/" + id + ".json");
            helper.assertTrue(file != null && file.has("variants"), "Blockstate file of " + id);
            Map<Map<String, String>, String> variants = new HashMap<>();
            file.getAsJsonObject("variants").entrySet().forEach(entry -> {
                Map<String, String> wanted = new HashMap<>();
                for (String part : entry.getKey().split(",")) {
                    if (!part.isEmpty()) wanted.put(part.substring(0, part.indexOf('=')), part.substring(part.indexOf('=') + 1));
                }
                variants.put(wanted, entry.getValue().getAsJsonObject().get("model").getAsString());
            });
            for (BlockState state : block.getStateDefinition().getPossibleStates()) {
                Map<String, String> actual = new HashMap<>();
                state.getValues().forEach((property, value) -> actual.put(property.getName(), name(property, value)));
                long matches = variants.keySet().stream().filter(wanted -> actual.entrySet().containsAll(wanted.entrySet())).count();
                helper.assertTrue(matches == 1, state + " matches " + matches + " variants");
            }
            for (String model : variants.values()) assertModel(helper, model.substring("trtr:".length()));
            if (block.asItem() != Items.AIR) assertModel(helper, "item/" + BuiltInRegistries.ITEM.getKey(block.asItem()).getPath());
        }
        helper.succeed();
    }

    @SuppressWarnings("unchecked")
    private static <T extends Comparable<T>> String name(Property<?> property, Comparable<?> value) {
        return ((Property<T>) property).getName((T) value);
    }

    private static void assertModel(GameTestHelper helper, String path) {
        JsonObject model = json("models/" + path + ".json");
        helper.assertTrue(model != null, "Model " + path);
        String parent = model.get("parent").getAsString();
        if (parent.startsWith("trtr:")) assertModel(helper, parent.substring("trtr:".length()));
        JsonObject textures = model.has("textures") ? model.getAsJsonObject("textures") : new JsonObject();
        for (Map.Entry<String, JsonElement> entry : textures.entrySet()) {
            String texture = entry.getValue().getAsString();
            if (texture.startsWith("#")) {
                helper.assertTrue(textures.has(texture.substring(1)), path + ": " + texture);
            } else if (texture.startsWith("trtr:")) {
                helper.assertTrue(TRTR.class.getResource("/assets/trtr/textures/" + texture.substring("trtr:".length()) + ".png") != null,
                        path + " names " + texture);
            }
        }
        if (model.has("children")) { // one child per render layer: the after-images of a running machine are translucent
            model.getAsJsonObject("children").entrySet().forEach(child -> assertFaces(helper, path + "/" + child.getKey(), child.getValue().getAsJsonObject()));
        }
        assertFaces(helper, path, model);
    }

    private static void assertFaces(GameTestHelper helper, String path, JsonObject model) {
        if (!model.has("elements")) return;
        JsonObject textures = model.getAsJsonObject("textures");
        for (JsonElement element : model.getAsJsonArray("elements")) {
            element.getAsJsonObject().getAsJsonObject("faces").entrySet().forEach(face -> {
                String texture = face.getValue().getAsJsonObject().get("texture").getAsString();
                helper.assertTrue(texture.startsWith("#") && textures.has(texture.substring(1)), path + ": face texture " + texture);
                helper.assertTrue(face.getValue().getAsJsonObject().has("uv"), path + ": a face without UV");
            });
        }
    }
}
