package com.trtr.reactor;

import com.trtr.block.Looks;
import com.trtr.electric.ElectricBlock;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import org.jetbrains.annotations.Nullable;

/** 控制棒传动的方块。RAISED：棒提起来几分之几，露在上面看得见。 */
public class RodDriveBlock extends ElectricBlock implements Looks.Source {
    public static final IntegerProperty RAISED = IntegerProperty.create("raised", 0, 3);

    public RodDriveBlock(Properties properties) {
        super(properties, RodDriveBlockEntity.Kind.ROD_DRIVE, Block.box(2, 0, 2, 14, 16, 14), RodDriveBlockEntity::new);
        registerDefaultState(defaultBlockState().setValue(RAISED, 0));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        super.createBlockStateDefinition(builder);
        builder.add(RAISED);
    }

    @Override
    public BlockState look(BlockState state, BlockEntity entity) {
        return entity instanceof RodDriveBlockEntity drive ? state.setValue(RAISED, (int) Math.ceil(drive.withdrawn() * 3 - 1e-6)) : state;
    }

    /** 顶上和正面各有一只仪表线端子。 */
    @Override
    protected boolean contacts() {
        return true;
    }

    @Override
    public boolean port(BlockState state, Direction side) {
        return side == Direction.UP || side == state.getValue(FACING);
    }

    @Override
    public boolean canConnectRedstone(BlockState state, BlockGetter level, BlockPos pos, @Nullable Direction direction) {
        return direction != null;
    }
}
