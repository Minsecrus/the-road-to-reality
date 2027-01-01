package com.trtr.yard;

import com.trtr.process.HaulageRules;
import com.trtr.settler.Profession;
import com.trtr.settler.SettlerEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.state.BlockState;

/**
 * 装卸工（docs/021 职业表）：守着一块货场牌，把货位上的货扛上车，或者从车上扛下来。扛多快只看多重（{@link HaulageRules#handlingTicks}），
 * 装满的周转箱也得照重量一点一点倒腾，所以重箱子该用吊车。几个人守一块牌子，就快几倍。
 */
public final class StevedoreJob extends Profession {
    /** 一口气搬这么重：半吨，二十来秒。 */
    private static final double SPELL_KG = 500;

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
        double kg = board.move(SPELL_KG, true);
        return kg <= 0 ? null : new Task(board.workplace(), HaulageRules.handlingTicks(kg), () -> board.move(SPELL_KG, false));
    }
}
