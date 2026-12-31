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
 * 开垦、播种（种子取自仓库）、收割，收成送回仓库；地瘦了用仓库里的肥料上肥。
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
        // 施肥（docs/021 职业表"用仓库里的肥料"；docs/020 土壤）：哪块耕地的氮磷钾有一项低于一半，就施一份补得上那一项的肥；
        // 缺氮的地撒骨粉没有用，仓库里只有骨粉就放着。
        // 肥料是生活模块登记的那些（Soils.fertilizerOf），施法也是同一个入口（Soils.fertilize）。
        BlockPos poor = Work.nearest(level, station, radius, 1, worker.blockPosition(), (pos, state) -> state.is(Blocks.FARMLAND)
                && hungry(level, pos) && available(worker, level, new Need(fertilizerFor(level, pos), 1)));
        if (poor != null) {
            Predicate<ItemStack> wanted = fertilizerFor(level, poor);
            if (worker.carried(wanted) > 0) {
                return new Task(poor, 10, () -> {
                    ItemStack dose = worker.takeCarried(wanted);
                    var kind = com.trtr.life.Soils.fertilizerOf(dose);
                    if (kind != null) com.trtr.life.Soils.fertilize(level, poor, kind);
                });
            }
            Task fertilizer = fetch(worker, level, wanted, 8);
            if (fertilizer != null) return fertilizer;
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

    /** 仓库里的肥料：粪肥、草木灰、河泥、骨粉……石灰和石膏是改良酸碱的，他不乱撒。 */
    private static final Predicate<ItemStack> FERTILIZER = stack -> com.trtr.life.Soils.fertilizerOf(stack) != null
            && !stack.is(com.trtr.life.LifeModule.AGRICULTURAL_LIME.get()) && !stack.is(com.trtr.life.LifeModule.GYPSUM_POWDER.get());
    /** 补得上这块地缺的养分的肥料。 */
    private static Predicate<ItemStack> fertilizerFor(ServerLevel level, BlockPos farmland) {
        var soil = com.trtr.life.Soils.get(level, farmland);
        return FERTILIZER.and(stack -> {
            var kind = com.trtr.life.Soils.fertilizerOf(stack);
            return soil.n() < HUNGRY_SOIL && kind.n > 0 || soil.p() < HUNGRY_SOIL && kind.p > 0 || soil.k() < HUNGRY_SOIL && kind.k > 0;
        });
    }

    /** 肥力低到要施肥的线：满分 100 的一半。 */
    public static final double HUNGRY_SOIL = 50;

    private static boolean hungry(ServerLevel level, BlockPos farmland) {
        if (!com.trtr.life.Soils.hasRecord(level, farmland)) return false; // never cropped: still as the land made it
        var soil = com.trtr.life.Soils.get(level, farmland);
        return Math.min(soil.n(), Math.min(soil.p(), soil.k())) < HUNGRY_SOIL;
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
