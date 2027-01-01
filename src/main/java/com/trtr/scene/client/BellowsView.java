package com.trtr.scene.client;

import com.trtr.block.Bellows;
import com.trtr.block.BellowsBlock;
import com.trtr.scene.CrucibleScene.Blower;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.state.BlockState;
import org.jetbrains.annotations.Nullable;

/** 界面里的一只风箱：怎么压、皮囊此刻瘪了几成，都跟着世界里那只的方块状态走，谁在压都一样；每一步之间按它停留的时长补间。 */
final class BellowsView {
    private Bellows.Bag bag = Bellows.Bag.FULL;
    private long since;

    /**
     * 那一格此刻的风箱；位置是服务端发来的，方块可能还没同步到，也可能刚被人拆了，认不出是风箱就当没有。
     */
    @Nullable
    static BlockState at(@Nullable BlockGetter level, @Nullable BlockPos pos) {
        BlockState state = level == null || pos == null ? null : level.getBlockState(pos);
        return state != null && state.getBlock() instanceof Bellows ? state : null;
    }

    static Blower blower(@Nullable BlockState bellows) {
        return bellows == null ? Blower.NONE : !(bellows.getBlock() instanceof BellowsBlock) ? Blower.SHAFT
                : bellows.getValue(BellowsBlock.TREADLE) ? Blower.TREADLE : Blower.HAND;
    }

    double sunk(@Nullable BlockState bellows, long now) {
        if (bellows == null) return 0;
        Bellows.Bag at = bellows.getValue(Bellows.BAG);
        if (at != bag) {
            bag = at;
            since = now;
        }
        double through = Math.clamp((now - since) / (50.0 * Math.max(1, ((Bellows) bellows.getBlock()).beat(bellows, at))), 0, 1);
        return switch (at) {
            case FULL -> 0;
            case SINKING -> through;
            case FLAT -> 1;
            case FILLING -> 1 - through;
        };
    }
}
