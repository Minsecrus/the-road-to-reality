package com.trtr.yard;

import com.trtr.process.HaulageRules;
import com.trtr.settler.Profession;
import com.trtr.settler.SettlerEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;

/**
 * 装卸工（docs/021 职业表）：守着一块货场牌，把货位上的货扛上车，或者从车上扛下来。扛多快只看多重（{@link HaulageRules#handlingTicks}），
 * 装满的周转箱也得照重量一点一点倒腾，所以重箱子该用吊车。几个人守一块牌子，就快几倍。
 *
 * <p>他是真的来回走：空手到这头，扛上，走到那头放下。货在放下的那一刻才换地方，半路上被叫走了也不会少一件。
 */
public final class StevedoreJob extends Profession {
    /** 一趟这么重：一辆手推的老虎车，码头上装三袋。 */
    private static final double LOAD_KG = 150;
    private static final String CARRYING = "carrying";
    /** 走路一刻几格：手里的工夫里扣掉走路的，近处来回不比 {@link HaulageRules#handlingTicks} 慢，远了才慢。 */
    private static final double BLOCKS_PER_TICK = 0.1;
    private static final int LEAST_TICKS = 10;

    StevedoreJob() {
        super("stevedore");
    }

    @Override
    public boolean isWorkstation(ServerLevel level, BlockPos pos, BlockState state) {
        return state.is(YardModule.BOARD.get());
    }

    /** 谁都扛得动东西，不用主人先会。 */
    @Override
    public boolean mastered(ServerLevel level, com.trtr.settler.Settlement settlement) {
        return true;
    }

    @Override
    public int pause() {
        return 40;
    }

    @Override
    public Task plan(SettlerEntity worker, ServerLevel level, BlockPos station) {
        if (!(level.getBlockEntity(station) instanceof YardBoardBlockEntity board)) return null;
        YardBoardBlockEntity.Load load = board.next(LOAD_KG);
        var data = worker.jobData();
        if (load == null) {
            data.remove(CARRYING);
            return null;
        }
        int ticks = (int) Math.max(LEAST_TICKS, HaulageRules.handlingTicks(load.kg()) / 2.0 - Math.sqrt(load.from().distSqr(load.to())) / BLOCKS_PER_TICK);
        if (!data.contains(CARRYING)) {
            return new Task(load.from(), ticks, () -> data.put(CARRYING, load.sample().save(level.registryAccess())));
        }
        return new Task(load.to(), ticks, () -> {
            board.move(LOAD_KG, false);
            data.remove(CARRYING);
        });
    }

    @Override
    protected ItemStack inHand(SettlerEntity worker) {
        return ItemStack.parseOptional(worker.registryAccess(), worker.jobData().getCompound(CARRYING));
    }
}
