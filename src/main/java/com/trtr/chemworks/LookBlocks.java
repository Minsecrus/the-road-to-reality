package com.trtr.chemworks;

import java.util.function.Supplier;

import com.trtr.block.Looks;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.phys.shapes.VoxelShape;

/** 本模块里多带一个外观属性的方块（docs/033）：硝田堆了多少、转化器里有没有触媒。 */
public final class LookBlocks {
    /** 硝田：0 空，1 在装料，2 料齐了在沤（或已经熟了）。 */
    public static final class NitreBed extends DeviceBlock implements Looks.Source {
        public NitreBed(Properties properties, Supplier<? extends BlockEntityType<?>> type, VoxelShape shape) {
            super(properties, type, shape);
            registerDefaultState(defaultBlockState().setValue(Looks.FILL, 0));
        }

        @Override
        protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
            super.createBlockStateDefinition(builder);
            builder.add(Looks.FILL);
        }

        @Override
        public BlockState look(BlockState state, BlockEntity entity) {
            return entity instanceof NitreBedBlockEntity bed ? state.setValue(Looks.FILL, bed.shownFill()) : state;
        }
    }

    /** 接触法转化器：装了铂网或钒触媒没有。 */
    public static final class Converter extends FacingDeviceBlock implements Looks.Source {
        public Converter(Properties properties, Supplier<? extends BlockEntityType<?>> type, VoxelShape north) {
            super(properties, type, north);
            registerDefaultState(defaultBlockState().setValue(Looks.FITTED, false));
        }

        @Override
        protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
            super.createBlockStateDefinition(builder);
            builder.add(Looks.FITTED);
        }

        @Override
        public BlockState look(BlockState state, BlockEntity entity) {
            return entity instanceof ContactConverterBlockEntity converter
                    ? state.setValue(Looks.FITTED, !converter.catalyst().isEmpty()) : state;
        }
    }

    private LookBlocks() {}
}
