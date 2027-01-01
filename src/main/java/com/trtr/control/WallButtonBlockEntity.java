package com.trtr.control;

import com.trtr.signal.SignalLines;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.DyeItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;

/**
 * 按钮：按下去，屏后那条线上的触点就合上，线那头的接触器吸合、断路器跳闸。有两种：松手就弹回来的，和按一下锁住、再按一下才弹回来的；
 * 蹲下点它换一种。触点不用电。
 */
public class WallButtonBlockEntity extends WallPanelBlockEntity {
    /** 手按着的工夫，刻。 */
    private static final int HELD_TICKS = 20;

    private boolean locks;

    public WallButtonBlockEntity(BlockPos pos, BlockState state) {
        super(ControlModule.WALL_BUTTON_ENTITY.get(), pos, state);
    }

    @Override
    protected double watts() {
        return 0;
    }

    private boolean down() {
        return getBlockState().getValue(WallBlock.POWERED);
    }

    /** 换成锁得住的那一种（测试和展览用）。 */
    public void locking(boolean locks) {
        this.locks = locks;
        setChanged();
    }

    @Override
    protected void press(Player player, double u, double v) {
        if (player.isShiftKeyDown()) {
            locks = !locks;
            if (!locks && down()) move(false);
            setChanged();
            player.displayClientMessage(Component.translatable(locks ? "message.trtr.wall.button.locks" : "message.trtr.wall.button.springs"), true);
            return;
        }
        push();
    }

    /** 按一下。 */
    public void push() {
        if (locks && down()) {
            move(false);
            return;
        }
        move(true);
        if (!locks) level.scheduleTick(worldPosition, getBlockState().getBlock(), HELD_TICKS);
    }

    void springBack() {
        if (!locks && down()) move(false);
    }

    private void move(boolean in) {
        level.setBlock(worldPosition, getBlockState().setValue(WallBlock.POWERED, in), Block.UPDATE_ALL);
        level.playSound(null, worldPosition, in ? SoundEvents.STONE_BUTTON_CLICK_ON : SoundEvents.STONE_BUTTON_CLICK_OFF, SoundSource.BLOCKS, 0.5F, 1.2F);
        terminal();
        setChanged();
    }

    private void terminal() {
        if (level instanceof net.minecraft.server.level.ServerLevel server) SignalLines.get(server).set(worldPosition, facing().getOpposite(), SignalLines.Terminal.contact(down()));
    }

    @Override
    protected SignalLines.Terminal input(boolean powered) {
        return SignalLines.Terminal.contact(down());
    }

    @Override
    public void onLoad() {
        super.onLoad();
        if (level != null && !level.isClientSide()) terminal();
    }

    @Override
    public boolean wants(ItemStack held) {
        return held.getItem() instanceof DyeItem dye && WallBlock.Tint.of(dye.getDyeColor()) != null || super.wants(held);
    }

    @Override
    public void use(Player player, InteractionHand hand, ItemStack held) {
        if (!(held.getItem() instanceof DyeItem dye)) {
            super.use(player, hand, held);
            return;
        }
        WallBlock.Tint tint = WallBlock.Tint.of(dye.getDyeColor());
        if (tint == null || tint == getBlockState().getValue(WallBlock.TINT)) return;
        held.consume(1, player);
        level.setBlock(worldPosition, getBlockState().setValue(WallBlock.TINT, tint), Block.UPDATE_ALL);
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        tag.putBoolean("locks", locks);
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        if (!tag.getBoolean("seen")) locks = tag.getBoolean("locks");
    }
}
