package com.trtr.showcase;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ItemLike;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.util.FakePlayer;

/**
 * A working installation being assembled: its own corner (smallest x and z), and the moves a player makes — put a
 * block down, right-click it with something. Coordinates are relative to the corner, y from the floor's top.
 * Blocks put down through a rig are remembered in the world's showcase data, for the audit.
 */
public final class Rig {
    /** How a rig is laid out and charged. */
    public interface Recipe {
        void build(Rig rig) throws Exception;
    }

    /** name: translation key suffix; width (x) and deep (z) of the footprint; fenced: a hazard behind a fence. */
    public record Spec(String name, int width, int deep, boolean fenced, Recipe recipe) {}

    public final Stage stage;
    public final Spec spec;
    public final BlockPos origin;
    public final FakePlayer player;
    final List<ShowcaseData.RigBlock> blocks = new ArrayList<>();
    final List<ItemStack> supplies = new ArrayList<>();

    Rig(Stage stage, Spec spec, BlockPos origin) {
        this.stage = stage;
        this.spec = spec;
        this.origin = origin;
        this.player = stage.player();
        Vec3 stand = Vec3.atBottomCenterOf(origin.offset(spec.width() / 2, 0, -1));
        player.setPos(stand.x, stand.y, stand.z);
        player.getInventory().clearContent();
    }

    public BlockPos p(int x, int y, int z) {
        return origin.offset(x, y, z);
    }

    public void set(int x, int y, int z, BlockState state) {
        BlockPos pos = p(x, y, z);
        stage.level.setBlock(pos, state, Block.UPDATE_ALL);
        long key = pos.asLong();
        blocks.removeIf(block -> block.pos() == key);
        blocks.add(new ShowcaseData.RigBlock(key, BuiltInRegistries.BLOCK.getKey(state.getBlock()).toString(), spec.name()));
    }

    /** A block that is meant to change by itself (a burning heap, setting concrete, a crop): placed, not audited. */
    public void loose(int x, int y, int z, BlockState state) {
        long key = p(x, y, z).asLong();
        blocks.removeIf(block -> block.pos() == key);
        stage.level.setBlock(p(x, y, z), state, Block.UPDATE_ALL);
    }

    public void set(int x, int y, int z, Block block) {
        set(x, y, z, block.defaultBlockState());
    }

    public void fill(int x0, int y0, int z0, int x1, int y1, int z1, BlockState state) {
        for (BlockPos pos : BlockPos.betweenClosed(x0, y0, z0, x1, y1, z1)) set(pos.getX(), pos.getY(), pos.getZ(), state);
    }

    /** The walls, floor and (if asked) roof of a box; the inside is left alone. */
    public void shell(int x0, int y0, int z0, int x1, int y1, int z1, BlockState state, boolean roof) {
        for (BlockPos pos : BlockPos.betweenClosed(x0, y0, z0, x1, y1, z1)) {
            boolean wall = pos.getX() == x0 || pos.getX() == x1 || pos.getZ() == z0 || pos.getZ() == z1;
            if (wall || pos.getY() == y0 || (roof && pos.getY() == y1)) set(pos.getX(), pos.getY(), pos.getZ(), state);
        }
    }

    public BlockState state(int x, int y, int z) {
        return stage.level.getBlockState(p(x, y, z));
    }

    @SuppressWarnings("unchecked")
    public <T extends BlockEntity> T be(int x, int y, int z) {
        BlockEntity entity = stage.level.getBlockEntity(p(x, y, z));
        if (entity == null) throw new IllegalStateException("no block entity at " + x + "," + y + "," + z + " of rig " + spec.name());
        return (T) entity;
    }

    private BlockHitResult hit(BlockPos pos, Direction face) {
        return new BlockHitResult(Vec3.atCenterOf(pos), face, pos, false);
    }

    /**
     * Right-click a face with a stack (or an empty hand) exactly as a player's click is handled: the interaction event,
     * then the block, then the item. Returns what is left in the hand.
     */
    public ItemStack use(int x, int y, int z, ItemStack held, Direction face) {
        BlockPos pos = p(x, y, z);
        player.setItemInHand(InteractionHand.MAIN_HAND, held);
        player.gameMode.useItemOn(player, stage.level, held, InteractionHand.MAIN_HAND, hit(pos, face));
        if (!held.isEmpty()) player.getCooldowns().removeCooldown(held.getItem());
        ItemStack left = player.getMainHandItem();
        player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
        return left;
    }

    /** The same with the sneak key held. */
    public ItemStack sneakUse(int x, int y, int z, ItemStack held, Direction face) {
        player.setShiftKeyDown(true);
        try {
            return use(x, y, z, held, face);
        } finally {
            player.setShiftKeyDown(false);
        }
    }

    public ItemStack use(int x, int y, int z, ItemStack held) {
        return use(x, y, z, held, Direction.UP);
    }

    public ItemStack use(int x, int y, int z, ItemLike item, int count, Direction face) {
        return use(x, y, z, new ItemStack(item, count), face);
    }

    /** The same stack used several times, one click each. */
    public void useTimes(int times, int x, int y, int z, ItemLike item, Direction face) {
        for (int i = 0; i < times; i++) use(x, y, z, new ItemStack(item), face);
    }

    /** A rig that is not what it should be is reported, with the reason, and marked on its board. */
    public void check(boolean condition, String what) {
        if (!condition) throw new IllegalStateException(what);
    }

    /**
     * An overshot wheel of the given head at (x, 0..head-1, z), axle along Z, under a walled trough of eight water
     * sources running east from its top: 400 W per block of head.
     */
    public void wheel(int x, int z, int head) {
        BlockState plank = net.minecraft.world.level.block.Blocks.SPRUCE_PLANKS.defaultBlockState();
        for (int dx = -1; dx <= 8; dx++) {
            set(x + dx, head, z - 1, plank);
            set(x + dx, head, z + 1, plank);
            if (dx >= 1 && dx <= 7) set(x + dx, head - 1, z, plank);
        }
        set(x - 1, head, z, plank);
        set(x + 8, head, z, plank);
        for (int y = 0; y < head - 1; y++) set(x + 7, y, z, net.minecraft.world.level.block.Blocks.SPRUCE_FENCE.defaultBlockState());
        for (int y = 0; y < head; y++) set(x, y, z, s("overshot_wheel[axis=z]"));
        for (int dx = 0; dx <= 7; dx++) water(x + dx, head, z);
    }

    /** A tub of water standing on a wet dressing machine. */
    public void tub(int x, int y, int z) {
        set(x, y, z, s("large_barrel"));
        if (stage.level.getBlockEntity(p(x, y, z)) instanceof com.trtr.fluid.VesselBlockEntity vessel) {
            vessel.fill(com.trtr.chem.Solution.water(4000));
        }
    }

    // ---- by name: "kiln[facing=north]" is trtr:kiln, "minecraft:bricks" is vanilla

    private static net.minecraft.resources.ResourceLocation id(String name) {
        return name.contains(":") ? net.minecraft.resources.ResourceLocation.parse(name)
                : net.minecraft.resources.ResourceLocation.fromNamespaceAndPath(com.trtr.TRTR.MODID, name);
    }

    public BlockState s(String text) {
        String full = text.contains(":") ? text : com.trtr.TRTR.MODID + ":" + text;
        try {
            return net.minecraft.commands.arguments.blocks.BlockStateParser.parseForBlock(
                    stage.level.holderLookup(net.minecraft.core.registries.Registries.BLOCK), full, false).blockState();
        } catch (com.mojang.brigadier.exceptions.CommandSyntaxException error) {
            throw new IllegalArgumentException("no such block state: " + full + " (" + error.getMessage() + ")");
        }
    }

    public net.minecraft.world.item.Item i(String name) {
        var item = BuiltInRegistries.ITEM.getOptional(id(name));
        if (item.isEmpty()) throw new IllegalArgumentException("no such item: " + name);
        return item.get();
    }

    public ItemStack stack(String name, int count) {
        return new ItemStack(i(name), count);
    }

    public ItemStack stack(String name) {
        return stack(name, 1);
    }

    public void set(int x, int y, int z, String state) {
        set(x, y, z, s(state));
    }

    public void loose(int x, int y, int z, String state) {
        loose(x, y, z, s(state));
    }

    public void fill(int x0, int y0, int z0, int x1, int y1, int z1, String state) {
        fill(x0, y0, z0, x1, y1, z1, s(state));
    }

    /** One click per piece, the way most devices take their charge. */
    public void use(int times, int x, int y, int z, String item, Direction face) {
        for (int n = 0; n < times; n++) use(x, y, z, stack(item), face);
    }

    public void supply(String item, int count) {
        supplies.add(stack(item, count));
    }

    /** Water held in a basin sunk into the floor (or standing in a walled trough): a source that stays where it is. */
    public void water(int x, int y, int z) {
        stage.level.setBlock(p(x, y, z), net.minecraft.world.level.block.Blocks.WATER.defaultBlockState(), Block.UPDATE_ALL);
    }

    /** A lit campfire. */
    public void campfire(int x, int y, int z) {
        set(x, y, z, net.minecraft.world.level.block.Blocks.CAMPFIRE.defaultBlockState());
    }

    /**
     * A free-standing masonry shaft: a ring of wall round the column above (x, y, z), from y+1 up to y+height.
     * The core block itself goes at (x, y, z) and is put down by the caller.
     */
    public void ring(int x, int y, int z, int height, BlockState wall) {
        for (int dy = 1; dy <= height; dy++) {
            for (int dx = -1; dx <= 1; dx++) {
                for (int dz = -1; dz <= 1; dz++) {
                    if (dx != 0 || dz != 0) set(x + dx, y + dy, z + dz, wall);
                }
            }
        }
    }

    /** The stages of a process as items in a row, left to right, each with its name. */
    public void chain(int x, int z, ItemStack... steps) {
        for (int index = 0; index < steps.length; index++) {
            BlockPos at = p(x + index, 0, z);
            stage.set(at, net.minecraft.world.level.block.Blocks.SMOOTH_STONE_SLAB.defaultBlockState());
            stage.item(at.getX() + 0.5, at.getY() + 0.85, at.getZ() + 0.5, steps[index], 0.6F);
            stage.label(at.getX() + 0.5, at.getY() + (index % 2 == 0 ? 1.25 : 1.6), at.getZ() + 0.5, 0.3F, 0x90101418,
                    net.minecraft.network.chat.Component.literal((index + 1) + " ").append(steps[index].getHoverName()));
        }
    }

    public void chain(int x, int z, String... items) {
        ItemStack[] steps = new ItemStack[items.length];
        for (int index = 0; index < items.length; index++) steps[index] = stack(items[index]);
        chain(x, z, steps);
    }

    /** What goes into the supply chest beside the rig. */
    public void supply(ItemStack... stacks) {
        supplies.addAll(Arrays.asList(stacks));
    }

    public void supply(ItemLike item, int count) {
        supplies.add(new ItemStack(item, count));
    }
}
