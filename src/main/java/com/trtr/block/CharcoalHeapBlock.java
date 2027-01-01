package com.trtr.block;

import com.trtr.fluid.Atmosphere;
import com.trtr.process.CharcoalHeap;
import com.trtr.process.ProtectionRules;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * 烧成的炭堆：挖开掉落 COUNT 块木炭。高度随块数，一眼看出封得好不好。
 * 刚烧成的还烫（{@link Looks#HOT}）：缝里透着余烬，炭上盖着白灰；凉透了余烬灭尽，灰落到脚下，露出炭的断面。
 */
public class CharcoalHeapBlock extends Block {
    public static final IntegerProperty COUNT = IntegerProperty.create("count", 1, 3);
    private static final VoxelShape[] SHAPES = {slumped(6), slumped(11), slumped(16)};

    /** 顶上三层往中间收。 */
    private static VoxelShape slumped(int height) {
        return Shapes.or(Block.box(0, 0, 0, 16, height - 3, 16), Block.box(1, height - 3, 1, 15, height - 2, 15),
                Block.box(2, height - 2, 2, 14, height - 1, 14), Block.box(4, height - 1, 4, 12, height, 12));
    }

    public CharcoalHeapBlock(Properties properties) {
        super(properties);
        registerDefaultState(stateDefinition.any().setValue(COUNT, 3).setValue(Looks.HOT, false));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(COUNT, Looks.HOT);
    }

    /** 烫的炭堆到凉透的那一刻换样子。被活塞推走也会重新走到这里。 */
    @Override
    protected void onPlace(BlockState state, Level level, BlockPos pos, BlockState old, boolean moved) {
        super.onPlace(state, level, pos, old, moved);
        if (state.getValue(Looks.HOT) && !level.isClientSide()) {
            level.scheduleTick(pos, this, Math.max(1, CharcoalHeap.coolingTicks(Atmosphere.ambientK(level, pos), ProtectionRules.BARE_HAND_MAX_K)));
        }
    }

    @Override
    protected void tick(BlockState state, ServerLevel level, BlockPos pos, RandomSource random) {
        if (state.getValue(Looks.HOT)) level.setBlock(pos, state.setValue(Looks.HOT, false), Block.UPDATE_CLIENTS);
    }

    /** 余烬偶尔冒一缕细烟；凉透了就没有。 */
    @Override
    public void animateTick(BlockState state, Level level, BlockPos pos, RandomSource random) {
        if (!state.getValue(Looks.HOT) || random.nextInt(4) != 0) return;
        level.addParticle(ParticleTypes.SMOKE, pos.getX() + 0.2 + random.nextDouble() * 0.6, pos.getY() + 0.35 * state.getValue(COUNT),
                pos.getZ() + 0.2 + random.nextDouble() * 0.6, 0, 0.02, 0);
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return SHAPES[state.getValue(COUNT) - 1];
    }
}
