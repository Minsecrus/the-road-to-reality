package com.trtr;

import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.authlib.GameProfile;
import com.trtr.dressing.DressingModule;
import com.trtr.mineworks.MineWorksModule;
import com.trtr.power.MachineBlock;
import com.trtr.power.PowerModule;
import com.trtr.rockbreak.RockBreakModule;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.world.level.EmptyBlockGetter;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.DirectionProperty;
import net.minecraft.world.level.block.state.properties.Property;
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
