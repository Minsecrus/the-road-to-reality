package com.trtr.ordnance;

import java.util.ArrayDeque;
import java.util.LinkedHashSet;
import java.util.Set;

import com.mojang.serialization.MapCodec;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.entity.vehicle.AbstractMinecart;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.RailBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.RailShape;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.entity.player.Player;

/** 铝热焊接的长轨（docs/014 铝热法）：接缝熔成一体，矿车在直道上能跑铁轨的两倍快；弯道照旧。 */
public class WeldedRailBlock extends RailBlock {
    public static final MapCodec<WeldedRailBlock> CODEC = simpleCodec(WeldedRailBlock::new);
    /** 焊一道缝用的铁水，mol。 */
    public static final double IRON_PER_JOINT = 5;

    public WeldedRailBlock(Properties properties) {
        super(properties);
    }

    @Override
    public MapCodec<RailBlock> codec() {
        return RailBlock.CODEC;
    }

    private static boolean curved(RailShape shape) {
        return shape == RailShape.SOUTH_EAST || shape == RailShape.SOUTH_WEST || shape == RailShape.NORTH_WEST || shape == RailShape.NORTH_EAST;
    }

    @Override
    public float getRailMaxSpeed(BlockState state, Level level, BlockPos pos, AbstractMinecart cart) {
        return cart.isInWater() ? 0.2F : curved(state.getValue(SHAPE)) ? 0.4F : 0.8F;
    }

    @Override
    public ItemStack getCloneItemStack(BlockState state, HitResult target, LevelReader level, BlockPos pos, Player player) {
        return new ItemStack(Items.RAIL);
    }

    private static Direction[] ends(RailShape shape) {
        return switch (shape) {
            case EAST_WEST, ASCENDING_EAST, ASCENDING_WEST -> new Direction[] {Direction.EAST, Direction.WEST};
            case NORTH_SOUTH, ASCENDING_NORTH, ASCENDING_SOUTH -> new Direction[] {Direction.NORTH, Direction.SOUTH};
            case SOUTH_EAST -> new Direction[] {Direction.SOUTH, Direction.EAST};
            case SOUTH_WEST -> new Direction[] {Direction.SOUTH, Direction.WEST};
            case NORTH_WEST -> new Direction[] {Direction.NORTH, Direction.WEST};
            case NORTH_EAST -> new Direction[] {Direction.NORTH, Direction.EAST};
        };
    }

    /**
     * 铁水从这一格的轨缝流下去，把相接的铁轨往两头依次焊成长轨，一道缝 5 mol 铁。已经焊好的跳过，接着往外找。
     *
     * @return 焊上的铁轨格数；start 不是铁轨或两边没有轨可接返回 0
     */
    public static int weld(Level level, BlockPos start, double ironMol) {
        int joints = (int) Math.floor(ironMol / IRON_PER_JOINT + 1e-9);
        Set<BlockPos> run = new LinkedHashSet<>();
        ArrayDeque<BlockPos> next = new ArrayDeque<>();
        next.add(start);
        int fresh = 0;
        while (!next.isEmpty() && run.size() < 256 && fresh < joints + 1) {
            BlockPos pos = next.poll();
            BlockState state = level.getBlockState(pos);
            boolean plain = state.is(Blocks.RAIL);
            if (!plain && !(state.getBlock() instanceof WeldedRailBlock) || !run.add(pos)) continue;
            if (plain) fresh++;
            for (Direction end : ends(state.getValue(SHAPE))) {
                for (int rise = 1; rise >= -1; rise--) {
                    BlockPos beside = pos.relative(end).above(rise);
                    if (level.isLoaded(beside) && level.getBlockState(beside).getBlock() instanceof RailBlock) {
                        next.add(beside);
                        break;
                    }
                }
            }
        }
        if (run.size() < 2 || joints < 1) return 0;
        int welded = 0;
        for (BlockPos pos : run) {
            BlockState old = level.getBlockState(pos);
            if (!old.is(Blocks.RAIL)) continue;
            level.setBlock(pos, OrdnanceModule.WELDED_RAIL.get().defaultBlockState().setValue(SHAPE, old.getValue(SHAPE)).setValue(WATERLOGGED, old.getValue(WATERLOGGED)),
                    Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
            welded++;
        }
        return welded;
    }
}
