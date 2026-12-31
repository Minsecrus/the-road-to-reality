package com.trtr.vacuum;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.Level;
import org.jetbrains.annotations.Nullable;

/**
 * 真空管路：排气台、扩散泵、油泵、真空计一台挨一台就通着，不另拉管子——高真空的管子本来就要又短又粗。
 * 每次现找，不存。
 */
public final class VacuumLine {
    private static final int MAX_PARTS = 24;

    private final List<VacuumPart> parts = new ArrayList<>();

    public static VacuumLine at(Level level, BlockPos start) {
        VacuumLine line = new VacuumLine();
        Set<BlockPos> seen = new HashSet<>(Set.of(start));
        ArrayDeque<BlockPos> open = new ArrayDeque<>(seen);
        while (!open.isEmpty() && line.parts.size() < MAX_PARTS) {
            BlockPos pos = open.poll();
            if (!level.isLoaded(pos) || !(level.getBlockEntity(pos) instanceof VacuumPart part)) continue;
            line.parts.add(part);
            for (Direction side : Direction.values()) if (seen.add(pos.relative(side))) open.add(pos.relative(side));
        }
        return line;
    }

    public boolean pumping() {
        return parts.stream().anyMatch(VacuumPart::pumping);
    }

    public boolean gauged() {
        return parts.stream().anyMatch(VacuumPart::gauge);
    }

    /** 排气台口上的抽速和抽得到的底。几台排气台分一套泵。 */
    public record Pull(double litresPerSecond, double pa) {}

    public Pull pull() {
        double fore = 0, forePa = VacuumRules.AIR_PA, booster = 0, boosterPa = VacuumRules.AIR_PA;
        int benches = 0;
        for (VacuumPart part : parts) {
            if (part.pumping()) benches++;
            if (part.foreSpeed() > 0) {
                fore += part.foreSpeed();
                forePa = Math.min(forePa, part.forePa());
            }
            if (part.boiling()) {
                booster += VacuumRules.DIFFUSION_L_PER_S;
                boosterPa = Math.min(boosterPa, part.boosterPa());
            }
        }
        // Mercury vapour cannot push gas against a fore line that is not already half empty.
        boolean backed = fore > 0 && forePa <= VacuumRules.DIFFUSION_FORE_PA;
        double speed = booster > 0 && backed ? booster : fore;
        return new Pull(speed / Math.max(1, benches), booster > 0 && backed ? boosterPa : forePa);
    }

    /** 正在抽的那台排气台里的压力；没有在抽的返回 NaN。 */
    public double pressure() {
        for (VacuumPart part : parts) if (part instanceof ExhaustBenchBlockEntity bench && bench.pumping()) return bench.gas().pa;
        return Double.NaN;
    }

    @Nullable
    public ExhaustBenchBlockEntity bench() {
        for (VacuumPart part : parts) if (part instanceof ExhaustBenchBlockEntity bench) return bench;
        return null;
    }

    private VacuumLine() {}
}
