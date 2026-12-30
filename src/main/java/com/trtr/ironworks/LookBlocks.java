package com.trtr.ironworks;

import com.trtr.block.Looks;
import com.trtr.lime.FurnaceCoreBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.phys.shapes.VoxelShape;

/** 本模块里多带一个外观属性的方块（docs/033）：锅炉的水位、砂床上的模子、焦炉里装的料。 */
public final class LookBlocks {
    /** 锅炉：水位表上看得见的三档水位。 */
    public static final class Boiler extends DeviceBlock implements Looks.Source {
        public Boiler(Properties properties, VoxelShape north) {
            super(properties, north, BoilerBlockEntity::new, true);
            registerDefaultState(defaultBlockState().setValue(Looks.FILL, 0));
        }

        @Override
        protected void looks(StateDefinition.Builder<Block, BlockState> builder) {
            builder.add(Looks.FILL);
        }

        @Override
        public BlockState look(BlockState state, BlockEntity entity) {
            return entity instanceof BoilerBlockEntity boiler
                    ? state.setValue(Looks.FILL, Looks.fill(boiler.boiler().waterFraction(), 1)) : state;
        }
    }

    /** 砂床：压了砂型没有（浇了铁水以后的红热另由 LIT 表示）。 */
    public static final class SandBed extends DeviceBlock implements Looks.Source {
        public SandBed(Properties properties) {
            super(properties, Outlines.SAND_BED, SandBedBlockEntity::new, false);
            registerDefaultState(defaultBlockState().setValue(Looks.FITTED, false));
        }

        @Override
        protected void looks(StateDefinition.Builder<Block, BlockState> builder) {
            builder.add(Looks.FITTED);
        }

        @Override
        public BlockState look(BlockState state, BlockEntity entity) {
            return entity instanceof SandBedBlockEntity bed ? state.setValue(Looks.FITTED, bed.hasMold()) : state;
        }
    }

    /** 焦炉：0 空，1 装着煤，2 出了焦。 */
    public static final class CokeOven extends FurnaceCoreBlock implements Looks.Source {
        public static final IntegerProperty CHARGE = IntegerProperty.create("charge", 0, 2);

        public CokeOven(Properties properties, VoxelShape north) {
            super(properties, north, () -> IronworksModule.COKE_OVEN_ENTITY.get());
            registerDefaultState(defaultBlockState().setValue(CHARGE, 0));
        }

        @Override
        protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
            super.createBlockStateDefinition(builder);
            builder.add(CHARGE);
        }

        @Override
        public BlockState look(BlockState state, BlockEntity entity) {
            return entity instanceof CokeOvenBlockEntity oven
                    ? state.setValue(CHARGE, oven.coke() > 0 ? 2 : oven.coal() > 0 ? 1 : 0) : state;
        }
    }

    private LookBlocks() {}
}
