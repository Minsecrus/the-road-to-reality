package com.trtr.reactor;

import com.trtr.block.Looks;
import com.trtr.electric.ElectricBlock;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.phys.BlockHitResult;

/** 控制台的方块：左边的钮调低定值，右边的调高，中间的表看读数；潜行右键按下停堆钮，再按一次复位。 */
public class PileConsoleBlock extends ElectricBlock {
    public PileConsoleBlock(Properties properties) {
        super(properties, PileConsoleBlockEntity.Kind.CONSOLE, Block.box(0, 0, 2, 16, 15, 16), PileConsoleBlockEntity::new);
        registerDefaultState(defaultBlockState().setValue(Looks.RUNNING, false));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        super.createBlockStateDefinition(builder);
        builder.add(Looks.RUNNING);
    }

    /** 点在面板的哪里：-1 左边的钮，0 中间，1 右边的钮（对着正面站着看）。 */
    static int part(BlockState state, BlockPos pos, BlockHitResult hit) {
        Direction right = state.getValue(FACING).getCounterClockWise();
        double across = (hit.getLocation().x - pos.getX() - 0.5) * right.getStepX() + (hit.getLocation().z - pos.getZ() - 0.5) * right.getStepZ();
        return across < -0.19 ? -1 : across > 0.19 ? 1 : 0;
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        if (!player.getMainHandItem().isEmpty()) return InteractionResult.PASS;
        if (!level.isClientSide() && level.getBlockEntity(pos) instanceof PileConsoleBlockEntity console) {
            console.ensureElectricJoined();
            int part = part(state, pos, hit);
            if (part == 0 && !player.isShiftKeyDown() && com.trtr.scene.PileMenu.open(player, console)) return InteractionResult.CONSUME;
            if (player.isShiftKeyDown()) console.scram();
            else console.change(part);
            if (part != 0 || player.isShiftKeyDown()) {
                level.playSound(null, pos, SoundEvents.LEVER_CLICK, SoundSource.BLOCKS, 0.5F, 1.4F);
                player.displayClientMessage(console.reading(), true);
            } else {
                console.survey();
                player.displayClientMessage(console.reading(), false);
                for (Component line : console.verdict()) player.displayClientMessage(line, false);
            }
        }
        return InteractionResult.sidedSuccess(level.isClientSide());
    }
}
