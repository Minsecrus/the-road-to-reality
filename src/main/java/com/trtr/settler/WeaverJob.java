package com.trtr.settler;

import java.util.function.Predicate;

import com.trtr.life.LifeBlocks.BatchBlock;
import com.trtr.life.LifeItems;
import com.trtr.life.LifeModule;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;

/**
 * 织工（docs/021 职业表；docs/020 纺织）：工位是一台手织机。从仓库取线上机，四根线一匹布；
 * 仓库里没有线就取纤维（亚麻纤维、羊毛）用纺锤的规则纺成线（{@code SpindleItem.spun}），再织。
 * 纺是手上的活，织是工人的"手"去点织机，和玩家同一段代码。
 * "带徒弟"的凭据：主人背包里有过布。
 */
public final class WeaverJob extends Profession {
    private static final Predicate<ItemStack> THREAD = stack -> stack.is(LifeModule.THREAD.get());
    private static final Predicate<ItemStack> FIBRE =
            stack -> !stack.is(LifeModule.THREAD.get()) && LifeItems.SpindleItem.spun(stack).is(LifeModule.THREAD.get());
    private static final int BATCH = 16;

    WeaverJob() {
        super("weaver", 2);
    }

    @Override
    public boolean isWorkstation(ServerLevel level, BlockPos pos, BlockState state) {
        return state.is(LifeModule.HAND_LOOM.get());
    }

    @Override
    public boolean proof(ItemStack stack) {
        return stack.is(LifeModule.CLOTH.get());
    }

    @Override
    public Task plan(SettlerEntity worker, ServerLevel level, BlockPos station) {
        BlockState loom = level.getBlockState(station);
        if (loom.getValue(BatchBlock.FILL) >= BatchBlock.BATCH) {
            return new Task(station, 20, () -> Hands.click(worker, level, station, null));
        }
        if (worker.carried(THREAD.or(FIBRE).negate()) > 0) {
            Task deposit = deposit(worker, level, THREAD.or(FIBRE));
            if (deposit != null) return deposit;
        }
        if (worker.carried(THREAD) > 0) {
            // One pass of the shuttle: the threads still missing from this cloth.
            return new Task(station, 20, () -> {
                int missing = BatchBlock.BATCH - level.getBlockState(station).getValue(BatchBlock.FILL);
                for (int i = 0; i < missing && worker.carried(THREAD) > 0; i++) {
                    if (!Hands.click(worker, level, station, THREAD)) break;
                }
            });
        }
        if (worker.carried(FIBRE) > 0) {
            return new Task(station, 10, () -> {
                ItemStack fibre = worker.takeCarried(FIBRE);
                if (!fibre.isEmpty()) worker.carry(LifeItems.SpindleItem.spun(fibre));
            });
        }
        Task thread = fetch(worker, level, THREAD, BATCH);
        return thread != null ? thread : fetch(worker, level, FIBRE, BATCH);
    }
}
