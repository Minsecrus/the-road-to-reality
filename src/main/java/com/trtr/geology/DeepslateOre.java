package com.trtr.geology;

import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.properties.BooleanProperty;

import com.trtr.process.geo.OreType;

/** 伸进深板岩层的矿石：同一种方块，嵌在深板岩里时换一层底色。掉落、品位、硬度都不变。 */
public final class DeepslateOre {
    public static final BooleanProperty DEEPSLATE = BooleanProperty.create("deepslate");

    static final class Graded extends GradedOreBlock {
        Graded(OreType type, BlockBehaviour.Properties properties) {
            super(type, properties);
            registerDefaultState(defaultBlockState().setValue(DEEPSLATE, false));
        }

        @Override
        protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
            super.createBlockStateDefinition(builder);
            builder.add(DEEPSLATE);
        }
    }

    static final class Plain extends PlainOreBlock {
        Plain(OreType type, BlockBehaviour.Properties properties) {
            super(type, properties);
            registerDefaultState(defaultBlockState().setValue(DEEPSLATE, false));
        }

        @Override
        protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
            builder.add(DEEPSLATE);
        }
    }

    private DeepslateOre() {}
}
