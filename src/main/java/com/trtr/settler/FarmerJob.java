package com.trtr.settler;

import java.util.function.Predicate;

import com.trtr.TRTRItems;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CropBlock;
import net.minecraft.world.level.block.state.BlockState;
import org.jetbrains.annotations.Nullable;

/**
 * 农夫（docs/021 职业表）：田旗周围（默认 4 格，即 9×9 的一块田，田面与旗同高）
 * 开垦、播种（种子取自仓库）、收割，收成送回仓库。施肥等土壤肥力系统出来后再接。
 */
public final class FarmerJob extends Profession {
    private static final int SEEDS_PER_TRIP = 16;
    /** 种子：放下去是作物方块的物品（小麦种子、甜菜种子、胡萝卜、马铃薯）。 */
    public static final Predicate<ItemStack> SEED =
            stack -> stack.getItem() instanceof BlockItem item && item.getBlock() instanceof CropBlock;

    FarmerJob() {
        super("farmer", 1);
    }

    @Override
    public boolean isWorkstation(ServerLevel level, BlockPos pos, BlockState state) {
        return state.is(SettlerModule.FIELD_FLAG.get());
    }

    @Override
    public int defaultRadius() {
        return 4;
    }

    @Override
    public Task plan(SettlerEntity worker, ServerLevel level, BlockPos station) {
        if (worker.carried(SEED.negate()) >= CARRY_LIMIT) {
            return deposit(worker, level, SEED);
        }
        int radius = worker.workRadius();
        BlockPos ripe = Work.nearest(level, station, radius, 0, worker.blockPosition(),
                (pos, state) -> state.getBlock() instanceof CropBlock crop && crop.isMaxAge(state));
        if (ripe != null) {
            return new Task(ripe, 10, () -> reap(worker, level, ripe));
        }
        BlockPos bed = Work.nearest(level, station, radius, 0, worker.blockPosition(),
                (pos, state) -> state.isAir() && level.getBlockState(pos.below()).is(Blocks.FARMLAND));
        BlockPos sod = Work.nearest(level, station, radius, 0, worker.blockPosition(),
                (pos, state) -> state.isAir() && tillable(level.getBlockState(pos.below())));
        if (bed != null || sod != null) {
            if (worker.carried(SEED) > 0) {
                return bed != null ? new Task(bed, 10, () -> sow(worker, level, bed))
                        : new Task(sod, 20, () -> till(level, sod.below()));
            }
            Task seeds = fetch(worker, level, SEED, SEEDS_PER_TRIP);
            if (seeds != null) return seeds;
        }
        // Nothing to do in the field: bring everything in, seeds included.
        return deposit(worker, level, stack -> false);
    }

    private static boolean tillable(BlockState soil) {
        return soil.is(Blocks.DIRT) || soil.is(Blocks.GRASS_BLOCK);
    }

    private static void till(ServerLevel level, BlockPos soil) {
        if (tillable(level.getBlockState(soil))) {
            level.setBlock(soil, Blocks.FARMLAND.defaultBlockState(), 3);
        }
    }

    private static void sow(SettlerEntity worker, ServerLevel level, BlockPos pos) {
        if (!level.getBlockState(pos).isAir() || !level.getBlockState(pos.below()).is(Blocks.FARMLAND)) return;
        ItemStack seed = worker.takeCarried(SEED);
        CropBlock crop = cropOf(seed);
        if (crop != null) {
            level.setBlock(pos, crop.defaultBlockState(), 3);
        }
    }

    @Nullable
    private static CropBlock cropOf(ItemStack seed) {
        return seed.getItem() instanceof BlockItem item && item.getBlock() instanceof CropBlock crop ? crop : null;
    }

    private static void reap(SettlerEntity worker, ServerLevel level, BlockPos pos) {
        boolean wheat = level.getBlockState(pos).is(Blocks.WHEAT);
        Work.harvest(worker, level, pos);
        if (wheat) {
            // Straw: the same two fibres a player gets from ripe wheat.
            worker.carry(new ItemStack(TRTRItems.PLANT_FIBER.get(), 2));
        }
    }
}
