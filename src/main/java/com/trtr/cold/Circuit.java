package com.trtr.cold;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;

/**
 * 顺着制冷管把回路走一遍：压缩机 → 冷凝器 → 膨胀阀 → 蒸发器 → 回到压缩机。
 *
 * <p>每个部件的 FACING 是它的出口，背面是进口。从一个部件的出口格出发，沿制冷管洪泛，
 * 进口格落在这一段管子上（或者就是上一个部件的出口格）的部件，就是它的下家。
 * 四样缺一不可，而且必须首尾相接——这是"一个循环"的全部含义，次序错了也走不通。
 */
public final class Circuit {
    /** 一段管子最多走这么多格。 */
    public static final int MAX_RUN = 96;

    /** 回路哪里不对。 */
    public enum Fault {
        NONE, NO_CONDENSER, NO_VALVE, NO_EVAPORATOR, NOT_CLOSED;

        public String key() {
            return name().toLowerCase(java.util.Locale.ROOT);
        }
    }

    /** 走出来的回路。 */
    public record Trace(Fault fault, BlockPos condenser, BlockPos valve, List<BlockPos> evaporators) {
        public boolean ok() {
            return fault == Fault.NONE;
        }
    }

    private static final Trace NO_CONDENSER = new Trace(Fault.NO_CONDENSER, null, null, List.of());

    public static Direction facing(BlockState state) {
        return state.hasProperty(BlockStateProperties.HORIZONTAL_FACING) ? state.getValue(BlockStateProperties.HORIZONTAL_FACING) : null;
    }

    private static boolean isPart(BlockState state) {
        return state.is(ColdModule.AMMONIA_COMPRESSOR.get()) || state.is(ColdModule.REFRIGERANT_CONDENSER.get())
                || state.is(ColdModule.EXPANSION_VALVE.get()) || state.is(ColdModule.EVAPORATOR_COIL.get());
    }

    /** 从 start 起连成一片的制冷管；start 不是管子就是空的。 */
    private static Set<BlockPos> run(Level level, BlockPos start) {
        Set<BlockPos> cells = new LinkedHashSet<>();
        Block line = ColdModule.REFRIGERANT_LINE.get();
        if (!level.isLoaded(start) || !level.getBlockState(start).is(line)) {
            return cells;
        }
        ArrayDeque<BlockPos> queue = new ArrayDeque<>();
        cells.add(start.immutable());
        queue.add(start.immutable());
        while (!queue.isEmpty() && cells.size() < MAX_RUN) {
            BlockPos cell = queue.poll();
            for (Direction side : Direction.values()) {
                BlockPos next = cell.relative(side);
                if (cells.contains(next) || !level.isLoaded(next) || !level.getBlockState(next).is(line)) {
                    continue;
                }
                cells.add(next.immutable());
                queue.add(next.immutable());
            }
        }
        return cells;
    }

    /** from 这个部件的出口接着哪些部件。 */
    public static List<BlockPos> successors(Level level, BlockPos from) {
        Direction out = facing(level.getBlockState(from));
        if (out == null) {
            return List.of();
        }
        BlockPos mouth = from.relative(out);
        // 走得通的只有管子；出口格本身只是起点，空着就什么也接不上（这正是拆掉一段管子就断路的地方）。
        Set<Long> lines = new java.util.HashSet<>();
        Set<BlockPos> scan = new LinkedHashSet<>();
        scan.add(mouth);
        for (BlockPos cell : run(level, mouth)) {
            lines.add(cell.asLong());
            scan.add(cell);
        }
        List<BlockPos> found = new ArrayList<>();
        for (BlockPos cell : List.copyOf(scan)) {
            consider(level, cell, lines, from, found);
            for (Direction side : Direction.values()) {
                consider(level, cell.relative(side), lines, from, found);
            }
        }
        return found;
    }

    private static void consider(Level level, BlockPos at, Set<Long> lines, BlockPos from, List<BlockPos> found) {
        if (at.equals(from) || found.contains(at) || !level.isLoaded(at)) {
            return;
        }
        BlockState state = level.getBlockState(at);
        Direction facing = facing(state);
        if (facing == null || !isPart(state)) {
            return;
        }
        BlockPos inlet = at.relative(facing.getOpposite());
        if (lines.contains(inlet.asLong()) || inlet.equals(from)) {
            found.add(at.immutable());
        }
    }

    private static BlockPos first(Level level, List<BlockPos> candidates, Block wanted) {
        for (BlockPos pos : candidates) {
            if (level.getBlockState(pos).is(wanted)) return pos;
        }
        return null;
    }

    /** 从压缩机出发走一圈。 */
    public static Trace trace(Level level, BlockPos compressor) {
        BlockPos condenser = first(level, successors(level, compressor), ColdModule.REFRIGERANT_CONDENSER.get());
        if (condenser == null) {
            return NO_CONDENSER;
        }
        BlockPos valve = first(level, successors(level, condenser), ColdModule.EXPANSION_VALVE.get());
        if (valve == null) {
            return new Trace(Fault.NO_VALVE, condenser, null, List.of());
        }
        List<BlockPos> coils = new ArrayList<>();
        for (BlockPos pos : successors(level, valve)) {
            if (level.getBlockState(pos).is(ColdModule.EVAPORATOR_COIL.get())) coils.add(pos);
        }
        if (coils.isEmpty()) {
            return new Trace(Fault.NO_EVAPORATOR, condenser, valve, List.of());
        }
        for (BlockPos coil : coils) {
            if (!successors(level, coil).contains(compressor)) {
                return new Trace(Fault.NOT_CLOSED, condenser, valve, coils);
            }
        }
        return new Trace(Fault.NONE, condenser, valve, List.copyOf(coils));
    }

    private Circuit() {}
}
