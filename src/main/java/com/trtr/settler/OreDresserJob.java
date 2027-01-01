package com.trtr.settler;

import java.util.function.Predicate;

import com.trtr.TRTRItems;
import com.trtr.dressing.DressingEvents;
import com.trtr.dressing.DressingModule;
import com.trtr.dressing.Grains;
import com.trtr.dressing.SluiceBlockEntity;
import com.trtr.power.ProcessorBlockEntity;
import com.trtr.process.GrainSize;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;
import org.jetbrains.annotations.Nullable;

/**
 * 选矿工（docs/021 职业表；docs/019 选矿）：工位是一张分拣台或一条溜槽（槽头）。
 *
 * <ul>
 * <li>分拣台：从仓库取没选过的矿块，在台上一块块手选（工人的"手"点分拣台，废石照样每三块掉一块）；
 * 选过的矿块送进 {@value #REACH} 格内的捣矿机（有的话，出中碎），否则用锤子的规则砸成粗碎
 * （{@code Grains.crushed}）。旁边 {@value #REACH} 格内有水而没有溜槽时，再用筛子的规则把碎矿淘成精矿。</li>
 * <li>溜槽：有水流时把仓库里的碎矿投进槽头，一次不超过横档拦得住的份数，再多就全冲走了；料走完就清横档，精矿交货。
 * 没有水流不干活。</li>
 * </ul>
 * "带徒弟"的凭据：主人背包里有过精矿。
 */
public final class OreDresserJob extends Profession {
    public static final int REACH = 3;
    private static final Predicate<ItemStack> UNPICKED = stack -> Grains.isChunk(stack) && !Grains.handPicked(stack);
    private static final Predicate<ItemStack> PICKED = stack -> Grains.isChunk(stack) && Grains.handPicked(stack);
    private static final Predicate<ItemStack> CRUSHED = stack -> stack.is(TRTRItems.CRUSHED_ORE.get());
    private static final Predicate<ItemStack> FEED = stack -> stack.is(TRTRItems.CRUSHED_ORE.get());
    private static final int BATCH = 16;

    OreDresserJob() {
        super("ore_dresser", 2);
    }

    @Override
    public boolean isWorkstation(ServerLevel level, BlockPos pos, BlockState state) {
        return state.is(DressingModule.SORTING_TABLE.get()) || state.is(DressingModule.SLUICE.get());
    }

    @Override
    public boolean proof(ItemStack stack) {
        return stack.is(TRTRItems.ORE_CONCENTRATE.get());
    }

    @Override
    public Task plan(SettlerEntity worker, ServerLevel level, BlockPos station) {
        return level.getBlockState(station).is(DressingModule.SLUICE.get()) ? sluice(worker, level, station)
                : table(worker, level, station);
    }

    @Nullable
    private static ProcessorBlockEntity stamps(ServerLevel level, BlockPos table) {
        BlockPos pos = Work.nearest(level, table, REACH, 1, table, (at, state) -> level.getBlockEntity(at) instanceof ProcessorBlockEntity mill
                && mill.kind() == ProcessorBlockEntity.Kind.STAMP_MILL);
        return pos == null ? null : (ProcessorBlockEntity) level.getBlockEntity(pos);
    }

    private static boolean has(ServerLevel level, BlockPos table, java.util.function.BiPredicate<BlockPos, BlockState> what) {
        return Work.nearest(level, table, REACH, 1, table, what) != null;
    }

    @Nullable
    private Task table(SettlerEntity worker, ServerLevel level, BlockPos station) {
        ProcessorBlockEntity stamps = stamps(level, station);
        if (stamps != null && !stamps.output().isEmpty()) {
            return new Task(stamps.getBlockPos(), 10, () -> worker.carry(stamps.extractItem(1, 64, false)));
        }
        boolean sieve = has(level, station, (pos, state) -> state.getFluidState().is(FluidTags.WATER))
                && !has(level, station, (pos, state) -> state.is(DressingModule.SLUICE.get()));
        Predicate<ItemStack> inHand = UNPICKED.or(PICKED).or(sieve ? CRUSHED : stack -> false);
        if (worker.carried(inHand) == 0 && worker.carriedCount() > 0) {
            Task deposit = deposit(worker, level, stack -> false);
            if (deposit != null) return deposit;
        }
        if (worker.carried(UNPICKED) > 0) {
            return new Task(station, 10, () -> Hands.click(worker, level, station, UNPICKED));
        }
        if (worker.carried(PICKED) > 0) {
            if (stamps != null) {
                ItemStack chunk = worker.findCarried(PICKED);
                if (stamps.insertItem(0, chunk.copyWithCount(1), true).getCount() > 0) return null; // the stamps are busy
                return new Task(stamps.getBlockPos(), 10, () -> {
                    ItemStack next = worker.findCarried(PICKED);
                    if (!next.isEmpty()) next.shrink(stamps.insert(next));
                });
            }
            return new Task(station, 20, () -> {
                ItemStack chunk = worker.takeCarried(PICKED);
                if (!chunk.isEmpty()) worker.carry(Grains.crushed(chunk, GrainSize.COARSE));
            });
        }
        if (sieve && worker.carried(CRUSHED) > 0) {
            return new Task(station, 20, () -> {
                ItemStack crushed = worker.takeCarried(CRUSHED);
                ItemStack concentrate = crushed.isEmpty() ? ItemStack.EMPTY : DressingEvents.sieved(crushed);
                if (!concentrate.isEmpty()) worker.carry(concentrate);
                ItemStack tailings = crushed.isEmpty() ? ItemStack.EMPTY : DressingEvents.washedOut(crushed);
                if (!tailings.isEmpty()) worker.carry(tailings);
            });
        }
        return fetch(worker, level, UNPICKED, BATCH);
    }

    @Nullable
    private Task sluice(SettlerEntity worker, ServerLevel level, BlockPos station) {
        if (!(level.getBlockEntity(station) instanceof SluiceBlockEntity segment)) return null;
        SluiceBlockEntity head = segment.head();
        BlockPos at = head.getBlockPos();
        if (head.riffleLoad() > 0 && head.input().isEmpty()) {
            return new Task(at, 20, () -> Hands.with(worker, level, head::cleanOut));
        }
        if (worker.carried(FEED.negate()) > 0) {
            Task deposit = deposit(worker, level, FEED);
            if (deposit != null) return deposit;
        }
        if (!head.hasFlow()) return null;
        if (worker.carried(FEED) > 0) {
            ItemStack feed = worker.findCarried(FEED);
            int load = Math.min(feed.getCount(), room(head));
            if (load <= 0 || !head.insertItem(0, feed.copyWithCount(load), true).isEmpty()) return null; // washing the last lot
            return new Task(at, 10, () -> {
                ItemStack ore = worker.findCarried(FEED);
                if (ore.isEmpty()) return;
                ItemStack lot = ore.split(Math.min(ore.getCount(), room(head)));
                ItemStack rest = head.insertItem(0, lot, false);
                if (!rest.isEmpty()) worker.carry(rest);
            });
        }
        return head.input().isEmpty() ? fetch(worker, level, FEED, Math.min(BATCH, room(head))) : null;
    }

    /** 横档还拦得住几份：满了以后再过的矿一点也留不下。 */
    private static int room(SluiceBlockEntity head) {
        return SluiceBlockEntity.RIFFLE_CAPACITY * head.run().size() - head.riffleLoad() - head.input().getCount();
    }
}
