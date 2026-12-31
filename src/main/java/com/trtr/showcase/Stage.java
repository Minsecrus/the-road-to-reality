package com.trtr.showcase;

import java.util.List;
import java.util.UUID;

import com.mojang.authlib.GameProfile;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.FloatTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.nbt.StringTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.decoration.ItemFrame;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.common.util.FakePlayerFactory;

/**
 * One hall's plot and the tools to furnish it: blocks, labels (text displays that turn towards the viewer), state
 * samples (block displays: they show a state without the block changing it back), item frames and supply chests.
 * Every entity made here carries the tags {@link #TAG} and {@code TAG_<hall>}, so a hall can be rebuilt without
 * touching anything the owner put there by other means.
 *
 * Local coordinates: u runs along the street (0..width), v away from it (0..depth), y up from the floor's top.
 * Halls on the north side of the street count v northwards, so the gallery is next to the street on both sides.
 */
public class Stage {
    public static final String TAG = "trtr_showcase";
    /** No neighbour updates and no shape updates: an exhibit stays as it was put down. */
    public static final int QUIET = Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE;
    private static final GameProfile PROFILE = new GameProfile(UUID.fromString("5e771e12-7a1d-4c0f-9d3b-0a5e771e1201"), "[trtr-showcase]");

    public final ServerLevel level;
    public final Hall hall;
    /** The corner of the plot nearest the street head, at the first layer above the floor. */
    public final BlockPos corner;
    public final int width;
    public final int depth;
    /** +1: v runs south (+z); -1: north. */
    public final int side;

    Stage(ServerLevel level, Hall hall, BlockPos corner, int width, int depth, int side) {
        this.level = level;
        this.hall = hall;
        this.corner = corner;
        this.width = width;
        this.depth = depth;
        this.side = side;
    }

    public String hallTag() {
        return TAG + "_" + hall.key();
    }

    public BlockPos at(int u, int y, int v) {
        return corner.offset(u, y, side * v);
    }

    /** The world corner with the smallest x and z of a u×v rectangle, for things built by translation only. */
    public BlockPos region(int u, int v, int deep) {
        return side > 0 ? at(u, 0, v) : at(u, 0, v + deep - 1);
    }

    public AABB bounds() {
        BlockPos a = at(0, -4, 0), b = at(width - 1, Showcase.HEIGHT, depth - 1);
        return AABB.encapsulatingFullBlocks(a, b);
    }

    public FakePlayer player() {
        FakePlayer player = FakePlayerFactory.get(level, PROFILE);
        player.setGameMode(GameType.SURVIVAL);
        player.setShiftKeyDown(false);
        return player;
    }

    // ---- entities

    private void tag(CompoundTag nbt) {
        ListTag tags = new ListTag();
        tags.add(StringTag.valueOf(TAG));
        tags.add(StringTag.valueOf(hallTag()));
        nbt.put("Tags", tags);
    }

    private static CompoundTag transformation(float scale, float dx, float dy, float dz) {
        CompoundTag tag = new CompoundTag();
        tag.put("translation", floats(dx, dy, dz));
        tag.put("left_rotation", floats(0, 0, 0, 1));
        tag.put("scale", floats(scale, scale, scale));
        tag.put("right_rotation", floats(0, 0, 0, 1));
        return tag;
    }

    private static ListTag floats(float... values) {
        ListTag list = new ListTag();
        for (float value : values) list.add(FloatTag.valueOf(value));
        return list;
    }

    private void spawn(CompoundTag nbt, double x, double y, double z) {
        tag(nbt);
        Entity entity = EntityType.loadEntityRecursive(nbt, level, made -> {
            made.moveTo(x, y, z, 0, 0);
            return made;
        });
        if (entity != null) level.addFreshEntity(entity);
    }

    /** A label that turns to face whoever looks at it. The position is the bottom centre of the text. */
    public void label(double x, double y, double z, float scale, int background, Component text) {
        label(x, y, z, scale, background, text, 220, "center");
    }

    /** width in pixels of the font: a line of Chinese is nine to a sign. */
    public void label(double x, double y, double z, float scale, int background, Component text, int width, String alignment) {
        CompoundTag nbt = new CompoundTag();
        nbt.putString("id", "minecraft:text_display");
        nbt.putString("text", Component.Serializer.toJson(text, level.registryAccess()));
        nbt.putString("billboard", "vertical");
        nbt.putInt("line_width", width);
        nbt.putString("alignment", alignment);
        nbt.putInt("background", background);
        nbt.putFloat("view_range", scale >= 1 ? 1.5F : 0.45F);
        nbt.put("transformation", transformation(scale, 0, 0, 0));
        spawn(nbt, x, y, z);
    }

    /** A block state shown at reduced size, standing on the given block position. */
    public void sample(BlockPos pos, BlockState state, float scale) {
        CompoundTag nbt = new CompoundTag();
        nbt.putString("id", "minecraft:block_display");
        nbt.put("block_state", NbtUtils.writeBlockState(state));
        nbt.put("transformation", transformation(scale, -scale / 2, 0, -scale / 2));
        nbt.putFloat("view_range", 0.8F);
        spawn(nbt, pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5);
    }

    /** An item standing in the air at reduced size (the steps of a process laid out in a row). */
    public void item(double x, double y, double z, ItemStack stack, float scale) {
        CompoundTag nbt = new CompoundTag();
        nbt.putString("id", "minecraft:item_display");
        nbt.put("item", stack.save(level.registryAccess()));
        nbt.putString("item_display", "fixed");
        nbt.putString("billboard", "vertical");
        nbt.put("transformation", transformation(scale, 0, 0, 0));
        nbt.putFloat("view_range", 0.8F);
        spawn(nbt, x, y, z);
    }

    /** A fixed item frame in the air block {@code pos}, hanging on the block behind it. */
    public void frame(BlockPos pos, Direction facing, ItemStack stack) {
        ItemFrame frame = new ItemFrame(level, pos, facing);
        frame.setItem(stack, false);
        CompoundTag nbt = frame.saveWithoutId(new CompoundTag());
        nbt.putBoolean("Fixed", true);
        tag(nbt);
        frame.load(nbt);
        level.addFreshEntity(frame);
    }

    /** Name of an exhibit, with its registry id on the second line. */
    public static MutableComponent named(String descriptionId, String id) {
        return Component.translatable(descriptionId).append("\n").append(Component.literal(id).withColor(0xFFE08A));
    }

    // ---- blocks

    public void set(BlockPos pos, BlockState state) {
        level.setBlock(pos, state, QUIET);
    }

    public void chest(BlockPos pos, List<ItemStack> stacks) {
        level.setBlock(pos, Blocks.CHEST.defaultBlockState(), Block.UPDATE_ALL);
        if (level.getBlockEntity(pos) instanceof ChestBlockEntity chest) {
            int slot = 0;
            for (ItemStack stack : stacks) {
                if (slot >= chest.getContainerSize()) break;
                if (!stack.isEmpty()) chest.setItem(slot++, stack.copy());
            }
        }
    }
}
