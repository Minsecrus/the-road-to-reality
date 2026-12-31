package com.trtr.cold;

import com.trtr.block.RunningState;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;

/** 制冷模块里自己走时间的设备。一步 = 一秒（{@link #stepSecond}，游戏测试直接调用）；规则在 {@code process.Refrigeration}。 */
public abstract class ColdBlockEntity extends BlockEntity {
    public static final int STEP_TICKS = 20;

    protected ColdBlockEntity(BlockEntityType<?> type, BlockPos pos, BlockState state) {
        super(type, pos, state);
    }

    static void serverTick(Level level, BlockPos pos, ColdBlockEntity entity) {
        if (Math.floorMod(level.getGameTime() + pos.hashCode(), STEP_TICKS) == 0) {
            entity.stepSecond();
            entity.setChanged();
            RunningState.show(entity, entity.showsRunning());
        }
    }

    /** 走一秒。 */
    public abstract void stepSecond();

    /** 一行状态，空手右键显示。 */
    public abstract Component status();

    /** 外观上算不算在工作。 */
    protected boolean showsRunning() {
        return false;
    }

    public boolean wants(ItemStack held) {
        return false;
    }

    public void use(Player player, InteractionHand hand, ItemStack held) {
    }

    public void dropContents() {
    }
}
