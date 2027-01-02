package com.trtr.steel;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Predicate;

import com.trtr.component.Weights;
import com.trtr.dressing.DressingModule;
import com.trtr.settler.Hands;
import com.trtr.settler.Profession;
import com.trtr.settler.SettlerEntity;
import com.trtr.settler.Store;
import com.trtr.steel.Scrap.Pile;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.items.IItemHandler;
import net.neoforged.neoforge.items.ItemHandlerHelper;
import org.jetbrains.annotations.Nullable;

/**
 * 分拣工（docs/014 废钢）：守着一台砂轮，把仓库里的废金属领来，磁铁碰一碰，砂轮上蹭一蹭，看着一样的归到一只箱子里。
 * 用的是玩家那两下（{@link Scrap#touch}、{@link Scrap#spark}），所以也只分得出玩家分得出的：含铜的钢混在净铁里，他一样看不出。
 *
 * <p>砂轮三格以内的箱子装分好的，别处的是还没分的；箱子里先有了哪一类，就一直收哪一类，空箱子谁先来归谁。
 */
public final class ScrapSorterJob extends Profession {
    public static final String ID = "scrap_sorter";
    public static final int REACH = 3;
    /** 一趟搬这么重，比一个人扛一袋的分量轻些：弯腰拣、起身蹭，一天到晚都是它。 */
    private static final double LOAD_KG = 20;
    private static final Predicate<ItemStack> MAGNET = stack -> stack.is(DressingModule.HAND_LODESTONE.get());
    private static final String TESTED = "scrap_tested";

    ScrapSorterJob() {
        super(ID);
    }

    /** 工位是原版的砂轮；磨床归机工。 */
    @Override
    public boolean isWorkstation(ServerLevel level, BlockPos pos, BlockState state) {
        return state.is(Blocks.GRINDSTONE);
    }

    @Override
    public int pause() {
        return 60;
    }

    private static boolean near(BlockPos station, BlockPos box) {
        return Math.abs(box.getX() - station.getX()) <= REACH && Math.abs(box.getZ() - station.getZ()) <= REACH && Math.abs(box.getY() - station.getY()) <= 1;
    }

    /** 收这一类的箱子：已经装着这一类、还放得下的；没有就用空的。 */
    @Nullable
    private static BlockPos box(ServerLevel level, BlockPos station, ItemStack piece) {
        Pile pile = Scrap.pile(piece);
        BlockPos empty = null;
        List<BlockPos> cells = new ArrayList<>();
        BlockPos.betweenClosed(station.offset(-REACH, -1, -REACH), station.offset(REACH, 1, REACH)).forEach(cell -> cells.add(cell.immutable()));
        cells.sort(java.util.Comparator.comparingDouble(cell -> cell.distSqr(station)));
        for (BlockPos cell : cells) {
            IItemHandler items = items(level, cell);
            if (items == null || ItemHandlerHelper.insertItemStacked(items, piece.copy(), true).getCount() >= piece.getCount()) continue;
            ItemStack first = first(items);
            if (first.isEmpty()) empty = empty == null ? cell : empty;
            else if (Scrap.pile(first) == pile) return cell;
        }
        return empty;
    }

    @Nullable
    private static IItemHandler items(ServerLevel level, BlockPos pos) {
        var entity = level.isLoaded(pos) ? level.getBlockEntity(pos) : null;
        return entity == null ? null : Store.storage(level, pos, entity);
    }

    private static ItemStack first(IItemHandler items) {
        for (int slot = 0; slot < items.getSlots(); slot++) if (!items.getStackInSlot(slot).isEmpty()) return items.getStackInSlot(slot);
        return ItemStack.EMPTY;
    }

    @Override
    @Nullable
    public Task plan(SettlerEntity worker, ServerLevel level, BlockPos station) {
        ItemStack piece = worker.findCarried(Scrap::isRefuse);
        if (piece.isEmpty()) {
            Store.Free found = null;
            Store from = null;
            for (Store store : worker.stores()) {
                for (Store.Free free : store.shelves()) {
                    if (near(station, free.pos()) || !Scrap.isRefuse(free.stack())) continue;
                    found = free;
                    from = store;
                    break;
                }
                if (found != null) break;
            }
            if (found == null) { // the magnet goes back on its hook
                settled(worker);
                return deposit(worker, level, stack -> false);
            }
            if (worker.carried(MAGNET) == 0) {
                Task fetch = fetch(worker, level, MAGNET, 1);
                if (fetch == null) report(worker, level, "message.trtr.scrap_sorter.needs_magnet");
                return fetch;
            }
            ItemStack wanted = found.stack().copy();
            BlockPos shelf = found.pos();
            int count = Math.clamp((int) (LOAD_KG / Math.max(0.01, Weights.kgEach(wanted))), 1, found.count());
            Store store = from;
            return new Task(store.flag(), 20, () -> store.shelves().stream().filter(free -> free.pos().equals(shelf) && ItemStack.isSameItemSameComponents(free.stack(), wanted)).findFirst()
                    .ifPresent(free -> worker.carry(free.chest().extractItem(free.slot(), Math.min(count, free.count()), false))));
        }
        if (!worker.jobData().getBoolean(TESTED)) {
            return new Task(station, 60, () -> {
                ItemStack one = worker.findCarried(Scrap::isRefuse);
                Hands.with(worker, level, hand -> {
                    hand.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(DressingModule.HAND_LODESTONE.get()));
                    hand.setItemInHand(InteractionHand.OFF_HAND, one.copyWithCount(1));
                    hand.getMainHandItem().use(level, hand, InteractionHand.MAIN_HAND);
                    hand.getInventory().clearContent(); // both were only held up to look at
                });
                Hands.click(worker, level, station, Direction.UP, Scrap::isRefuse, true);
                worker.jobData().putBoolean(TESTED, true);
            });
        }
        BlockPos box = box(level, station, piece);
        if (box == null) { // never back into the store: he would only fetch it out again
            report(worker, level, "message.trtr.scrap_sorter.needs_box");
            return null;
        }
        settled(worker);
        return new Task(box, 20, () -> {
            ItemStack load = worker.takeCarried(Scrap::isRefuse, Integer.MAX_VALUE);
            BlockPos into = load.isEmpty() ? null : box(level, station, load);
            IItemHandler items = into == null ? null : items(level, into);
            ItemStack rest = items == null ? load : ItemHandlerHelper.insertItemStacked(items, load, false);
            if (!rest.isEmpty()) worker.carry(rest);
            worker.jobData().remove(TESTED);
        });
    }

    @Override
    public void release(SettlerEntity worker) {
        worker.jobData().remove(TESTED);
    }
}
