package com.trtr.cold;

import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * 膨胀阀：回路上节流的那一道，也是玩家唯一要调的东西。空手右键换挡——冷藏、制冰盐水、冷冻，
 * 挡位就是蒸发温度。调得越冷，同样的功出的冷越少，这是循环本身的事，不是罚分。
 */
public class ExpansionValveBlock extends ColdPartBlock {
    public static final EnumProperty<ValveSetting> SETTING = EnumProperty.create("setting", ValveSetting.class);

    public ExpansionValveBlock(Properties properties, VoxelShape shape) {
        super(properties, shape);
        registerDefaultState(defaultBlockState().setValue(SETTING, ValveSetting.CHILL));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        super.createBlockStateDefinition(builder);
        builder.add(SETTING);
    }

    public static ValveSetting setting(BlockState state) {
        return state.hasProperty(SETTING) ? state.getValue(SETTING) : ValveSetting.CHILL;
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        if (!player.getMainHandItem().isEmpty()) {
            return InteractionResult.PASS;
        }
        if (level.isClientSide()) {
            return InteractionResult.SUCCESS;
        }
        ValveSetting next = setting(state).next();
        level.setBlock(pos, state.setValue(SETTING, next), Block.UPDATE_ALL);
        player.displayClientMessage(Component.translatable("message.trtr.expansion_valve",
                Component.translatable("message.trtr.cold_setting." + next.key()), Math.round(next.evaporatingK())), true);
        return InteractionResult.CONSUME;
    }
}
