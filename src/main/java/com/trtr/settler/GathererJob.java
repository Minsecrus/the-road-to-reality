package com.trtr.settler;

import com.trtr.TRTRItems;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;

/**
 * 采集者（docs/021 职业表）：在采集旗周围 24 格内捡散石、割草、采黏土，满了送回仓库。
 * 割草得植物纤维：玩家是每株 75% 的机会，工人不靠运气，按同样的期望每四株出三份。
 */
public final class GathererJob extends Profession {
    public static final double FIBRE_PER_PLANT = 0.75;
    private static final String FIBRE = "fibre";
    private static final int HEIGHT = 3;

    GathererJob() {
        super("gatherer", 1);
    }

    @Override
    public boolean isWorkstation(ServerLevel level, BlockPos pos, BlockState state) {
        return state.is(SettlerModule.GATHER_FLAG.get());
    }

    @Override
    public int defaultRadius() {
        return 24;
    }

    @Override
    public Task plan(SettlerEntity worker, ServerLevel level, BlockPos station) {
        if (worker.carriedCount() >= CARRY_LIMIT) {
            return deposit(worker, level, stack -> false);
        }
        BlockPos target = Work.nearest(level, station, worker.workRadius(), HEIGHT, worker.blockPosition(),
                (pos, state) -> state.is(SettlerModule.GATHERABLE) || state.is(SettlerModule.FIBRE_PLANTS));
        if (target == null) {
            return deposit(worker, level, stack -> false);
        }
        return new Task(target, 20, () -> gather(worker, level, target));
    }

    private static void gather(SettlerEntity worker, ServerLevel level, BlockPos pos) {
        BlockState state = level.getBlockState(pos);
        if (state.is(SettlerModule.FIBRE_PLANTS)) {
            level.destroyBlock(pos, false, worker);
            double fibre = worker.jobData().getDouble(FIBRE) + FIBRE_PER_PLANT;
            int whole = (int) Math.floor(fibre + 1e-9);
            if (whole > 0) worker.carry(new ItemStack(TRTRItems.PLANT_FIBER.get(), whole));
            worker.jobData().putDouble(FIBRE, fibre - whole);
        } else if (state.is(SettlerModule.GATHERABLE)) {
            Work.harvest(worker, level, pos);
        }
    }
}
