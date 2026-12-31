package com.trtr.settler;

import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.BooleanOp;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * 水井的井口（docs/021 五）：一圈井栏，中间是空的。正下方是竖井，往下 {@link Facilities#WELL_DEPTH} 格内
 * 一路无阻、见到水，这口井才出水。空手右键看它出不出水。
 */
public class WellBlock extends Block {
    private static final VoxelShape SHAPE = Shapes.join(Block.box(0, 0, 0, 16, 12, 16), Block.box(3, 0, 3, 13, 12, 13),
            BooleanOp.ONLY_FIRST);

    public WellBlock(Properties properties) {
        super(properties);
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return SHAPE;
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        if (level instanceof ServerLevel server) {
            int depth = Facilities.wellDepth(server, pos);
            // The same signs as filling a bottle: foul water is plain to see and smell, mercury only glints at the bottom.
            String look = depth < 0 ? "well_dry" : Facilities.foulWell(server, pos) ? "well_foul"
                    : Facilities.mercuryInWell(server, pos) > 0 ? "well_mercury" : "well_water";
            player.displayClientMessage(Component.translatable("message.trtr." + look, depth < 0 ? Facilities.WELL_DEPTH : depth), true);
        }
        return InteractionResult.sidedSuccess(level.isClientSide());
    }
}
