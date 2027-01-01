package com.trtr.haulage;

import com.trtr.life.FacingBlock;
import com.trtr.settler.SettlerModule;
import com.trtr.signal.SignalLines;
import com.trtr.signal.SignalPort;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.phys.BlockHitResult;
import org.jetbrains.annotations.Nullable;

/**
 * 路签架（{@link Sections}）：立在单线区间的两头，紧挨着轨道。臂板扬起是进得去，平着是不许进；架上挂着路签，就是路签在这一头。
 * 拿着另一座路签架右键它，记下这一头，再放到区间的另一头，两座就接通了。四面都有仪表接线端，两座之间拉通仪表线就是电气路签机。
 */
public class TokenPostBlock extends FacingBlock implements SignalPort {
    public static final BooleanProperty CLEAR = BooleanProperty.create("clear");
    public static final BooleanProperty STAFF = BooleanProperty.create("staff");

    public TokenPostBlock(Properties properties) {
        super(properties, box(5, 0, 5, 11, 16, 11));
        registerDefaultState(defaultBlockState().setValue(CLEAR, false).setValue(STAFF, false));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        super.createBlockStateDefinition(builder);
        builder.add(CLEAR, STAFF);
    }

    @Override
    public boolean port(BlockState state, Direction side) {
        return true;
    }

    @Override
    protected void onPlace(BlockState state, Level level, BlockPos pos, BlockState old, boolean moved) {
        super.onPlace(state, level, pos, old, moved);
        if (!(level instanceof ServerLevel server) || old.is(this)) return;
        for (Direction side : Direction.values()) SignalLines.get(server).set(pos, side, SignalLines.Terminal.contact(false));
        level.scheduleTick(pos, this, 20);
    }

    /** 一秒看一次：线接上了、断了，臂板跟着变。 */
    @Override
    protected void tick(BlockState state, ServerLevel level, BlockPos pos, RandomSource random) {
        Sections.get(level).refresh(level, pos);
        level.scheduleTick(pos, this, 20);
    }

    /** 从前放下的、刚读进来的，计划刻没了就补上。 */
    @Override
    protected void randomTick(BlockState state, ServerLevel level, BlockPos pos, RandomSource random) {
        if (!level.getBlockTicks().hasScheduledTick(pos, this)) level.scheduleTick(pos, this, 1);
    }

    @Override
    protected ItemInteractionResult useItemOn(ItemStack stack, BlockState state, Level level, BlockPos pos, Player player, InteractionHand hand, BlockHitResult hit) {
        if (!stack.is(asItem())) return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
        if (level instanceof ServerLevel server) {
            BlockPos first = stack.get(SettlerModule.ROUTE_END.get());
            if (first != null && !first.equals(pos)) {
                stack.remove(SettlerModule.ROUTE_END.get());
                player.displayClientMessage(linked(server, pos, first), true);
            } else {
                stack.set(SettlerModule.ROUTE_END.get(), pos.immutable());
                player.displayClientMessage(Component.translatable("message.trtr.token.marked"), true);
            }
        }
        return ItemInteractionResult.sidedSuccess(level.isClientSide());
    }

    @Override
    public void setPlacedBy(Level level, BlockPos pos, BlockState state, @Nullable LivingEntity placer, ItemStack stack) {
        super.setPlacedBy(level, pos, state, placer, stack);
        BlockPos first = stack.get(SettlerModule.ROUTE_END.get());
        if (first == null || !(level instanceof ServerLevel server)) return;
        Component said = linked(server, pos, first);
        if (placer instanceof Player player) player.displayClientMessage(said, true);
    }

    private static Component linked(ServerLevel level, BlockPos here, BlockPos first) {
        if (!(level.getBlockState(first).getBlock() instanceof TokenPostBlock)) return Component.translatable("message.trtr.token.gone");
        Component problem = Sections.get(level).link(level, first, here);
        return problem != null ? problem : Component.translatable("message.trtr.token.linked", Sections.get(level).of(here).length());
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        if (level instanceof ServerLevel server) {
            var lines = Sections.get(server).tell(server, pos);
            if (lines.size() == 1) player.displayClientMessage(lines.getFirst(), true);
            else lines.forEach(line -> player.displayClientMessage(line, false));
        }
        return InteractionResult.sidedSuccess(level.isClientSide());
    }

    /** 不许进的时候送红石，接一盏灯、一只铃。 */
    @Override
    protected boolean isSignalSource(BlockState state) {
        return true;
    }

    @Override
    protected int getSignal(BlockState state, BlockGetter level, BlockPos pos, Direction side) {
        return state.getValue(CLEAR) ? 0 : 15;
    }

    @Override
    protected void onRemove(BlockState state, Level level, BlockPos pos, BlockState now, boolean moved) {
        if (level instanceof ServerLevel server && !now.is(this)) {
            Sections.get(server).unlink(server, pos);
            SignalLines.get(server).detach(pos);
        }
        super.onRemove(state, level, pos, now, moved);
    }
}
