package com.trtr.process.geo;

import java.util.HashMap;
import java.util.Map;
import java.util.function.IntBinaryOperator;

import com.trtr.process.Ores;

/** 测试用的内存世界：地面以下全是可替换的围岩，矿石记在表里。 */
final class MapSink implements DepositGenerator.BlockSink {
    record Cell(int x, int y, int z) {}

    record Placed(String block, Ores.Grade grade) {}

    final Map<Cell, Placed> blocks = new HashMap<>();
    final Map<Cell, String> surface = new HashMap<>();
    private final IntBinaryOperator surfaceY;
    /** 已经被人挖掉的那几成。 */
    java.util.function.ToDoubleFunction<DepositInstance> worked = deposit -> 0;

    MapSink(IntBinaryOperator surfaceY) {
        this.surfaceY = surfaceY;
    }

    static MapSink flat(int surfaceY) {
        return new MapSink((x, z) -> surfaceY);
    }

    @Override
    public int minY() {
        return -63;
    }

    @Override
    public int surfaceY(int x, int z) {
        return surfaceY.applyAsInt(x, z);
    }

    @Override
    public double worked(DepositInstance deposit) {
        return worked.applyAsDouble(deposit);
    }

    @Override
    public boolean canReplace(int x, int y, int z, DepositType type) {
        return y < surfaceY(x, z) && !blocks.containsKey(new Cell(x, y, z));
    }

    @Override
    public void place(int x, int y, int z, String block, Ores.Grade grade) {
        blocks.put(new Cell(x, y, z), new Placed(block, grade));
    }

    @Override
    public boolean placeOnSurface(int x, int z, String block) {
        return surface.putIfAbsent(new Cell(x, surfaceY(x, z), z), block) == null;
    }

    long count(String block) {
        return blocks.values().stream().filter(placed -> placed.block().equals(block)).count();
    }
}
