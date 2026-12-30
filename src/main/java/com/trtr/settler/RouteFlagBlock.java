package com.trtr.settler;

import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import org.jetbrains.annotations.Nullable;

/**
 * 路线旗（docs/021 职业表"车夫、船工：路线旗，在两个仓库之间运货"）。两面旗连成一条路线：
 * 手持一面还没放下的路线旗右键已经插好的一面，手里那面就记下了另一头；把它插到别处，两面就连上了。
 * 被指派到其中一面的车夫，把这面旗旁边容器里的东西运到另一面旗旁边。
 *
 * <p>连线要过归属这一关：两头至少有一头在放旗的人管得了的聚落里（建立者或授权名单），线记在那个聚落名下。
 */
public class RouteFlagBlock extends FlagBlock {
    /** 两面旗最远隔这么多格（居民寻路的范围）。 */
    public static final int MAX_LENGTH = 48;
    /** 水路可以更远。 */
    public static final int MAX_WATER_LENGTH = 256;

    public RouteFlagBlock(Properties properties) {
        super(properties);
    }

    @Override
    protected ItemInteractionResult useItemOn(ItemStack stack, BlockState state, Level level, BlockPos pos, Player player,
            InteractionHand hand, BlockHitResult hit) {
        if (!stack.is(SettlerModule.ROUTE_FLAG_ITEM.get())) {
            return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
        }
        if (!level.isClientSide()) {
            stack.set(SettlerModule.ROUTE_END.get(), pos.immutable());
            player.displayClientMessage(Component.translatable("message.trtr.route_marked"), true);
        }
        return ItemInteractionResult.sidedSuccess(level.isClientSide());
    }

    @Override
    public void setPlacedBy(Level level, BlockPos pos, BlockState state, @Nullable LivingEntity placer, ItemStack stack) {
        super.setPlacedBy(level, pos, state, placer, stack);
        BlockPos end = stack.get(SettlerModule.ROUTE_END.get());
        if (end != null && level instanceof ServerLevel server && placer instanceof Player player) {
            Component problem = link(server, player, pos, end);
            player.displayClientMessage(problem != null ? problem
                    : Component.translatable("message.trtr.route_linked", (int) Math.sqrt(pos.distSqr(end))), true);
        }
    }

    /** 把两面旗连成路线。成功返回 null，否则返回原因。连上的那一刻，这个玩家算亲手走过一趟（车夫的"带徒弟"）。 */
    @Nullable
    public static Component link(ServerLevel level, Player player, BlockPos here, BlockPos there) {
        if (here.equals(there) || !level.isLoaded(there) || !level.getBlockState(there).is(SettlerModule.ROUTE_FLAG.get())) {
            return Component.translatable("message.trtr.route_end_gone");
        }
        boolean water = Facilities.isDock(level, here) && Facilities.isDock(level, there);
        if (here.distSqr(there) > (double) (water ? MAX_WATER_LENGTH * MAX_WATER_LENGTH : MAX_LENGTH * MAX_LENGTH)) {
            return Component.translatable("message.trtr.route_too_long", water ? MAX_WATER_LENGTH : MAX_LENGTH);
        }
        SettlementData data = SettlementData.get(level);
        Settlement settlement = null;
        boolean foreign = false;
        for (BlockPos end : new BlockPos[] {here, there}) {
            Settlement at = data.at(end);
            if (at != null && at.canManage(player)) settlement = at;
            // An end inside somebody else's settlement would let a carter empty their chests.
            foreign |= at != null && !at.canManage(player);
        }
        if (settlement == null || foreign) {
            return Component.translatable("message.trtr.route_not_yours");
        }
        settlement.link(here, there);
        Mastery.grant(level, player.getUUID(), Professions.CARTER.id());
        Mastery.grant(level, player.getUUID(), Professions.BOATMAN.id());
        return null;
    }

    @Override
    protected void onRemove(BlockState state, Level level, BlockPos pos, BlockState newState, boolean moved) {
        if (level instanceof ServerLevel server && !newState.is(this)) {
            for (Settlement settlement : SettlementData.get(server).all()) {
                settlement.unlink(pos);
            }
        }
        super.onRemove(state, level, pos, newState, moved);
    }
}
