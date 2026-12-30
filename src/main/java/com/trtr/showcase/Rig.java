package com.trtr.showcase;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.ItemLike;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;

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
        blocks.add(new ShowcaseData.RigBlock(pos.asLong(), BuiltInRegistries.BLOCK.getKey(state.getBlock()).toString(), spec.name()));
    }

    /** A block that is meant to change by itself (a burning heap, setting concrete, a crop): placed, not audited. */
    public void loose(int x, int y, int z, BlockState state) {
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

    /** Right-click a face with a stack (or an empty hand), as a player does. Returns what is left in the hand. */
    public ItemStack use(int x, int y, int z, ItemStack held, Direction face) {
        BlockPos pos = p(x, y, z);
        player.setItemInHand(InteractionHand.MAIN_HAND, held);
        BlockState state = stage.level.getBlockState(pos);
        BlockHitResult hit = hit(pos, face);
        ItemInteractionResult result = state.useItemOn(held, stage.level, player, InteractionHand.MAIN_HAND, hit);
        if (result == ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION
                && state.useWithoutItem(stage.level, player, hit) == InteractionResult.PASS && !held.isEmpty()) {
            held.useOn(new UseOnContext(player, InteractionHand.MAIN_HAND, hit));
        }
        if (!held.isEmpty()) player.getCooldowns().removeCooldown(held.getItem());
        ItemStack left = player.getMainHandItem();
        player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
        return left;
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

    /** A right click that goes through the event bus (interactions implemented as event handlers). */
    public boolean click(int x, int y, int z, ItemStack held, Direction face) {
        BlockPos pos = p(x, y, z);
        player.setItemInHand(InteractionHand.MAIN_HAND, held);
        var event = new PlayerInteractEvent.RightClickBlock(player, InteractionHand.MAIN_HAND, pos, hit(pos, face));
        NeoForge.EVENT_BUS.post(event);
        player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
        return event.isCanceled();
    }

    /** What goes into the supply chest beside the rig. */
    public void supply(ItemStack... stacks) {
        supplies.addAll(Arrays.asList(stacks));
    }

    public void supply(ItemLike item, int count) {
        supplies.add(new ItemStack(item, count));
    }
}
