package com.trtr.block;

import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BooleanProperty;

/**
 * "正在运转"的方块状态，只管外观和发光：炉门后的火光、熔盐、钢包里的钢水。
 * 不用原版的 lit：别的设备把 lit 的方块当成火源（VesselBlockEntity.heatSourceK、SynthesisBlockEntity.fireBelowK），
 * 换个样子不该让上面的容器烧开。
 */
public final class RunningState {
    public static final BooleanProperty RUNNING = BooleanProperty.create("running");

    /** 方块属性用的亮度：运转时 light，否则 0。 */
    public static int light(BlockState state, int light) {
        return state.getValue(RUNNING) ? light : 0;
    }

    /** 把方块状态对上设备此刻的情形；只在变化时写，只通知客户端。没有这个属性的方块不管。 */
    public static void show(BlockEntity entity, boolean running) {
        Level level = entity.getLevel();
        BlockState state = entity.getBlockState();
        if (level != null && !level.isClientSide() && !entity.isRemoved() && state.hasProperty(RUNNING) && state.getValue(RUNNING) != running) {
            level.setBlock(entity.getBlockPos(), state.setValue(RUNNING, running), Block.UPDATE_CLIENTS);
        }
    }

    private RunningState() {}
}
