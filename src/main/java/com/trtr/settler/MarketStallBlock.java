package com.trtr.settler;

import com.trtr.life.FacingBlock;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.Shapes;
import org.jetbrains.annotations.Nullable;

/**
 * 集市摊位（docs/021 五）：显示本地价格。拿着东西右键看它的基准价值和本地价（不消耗）；
 * 空手右键看聚落概况。居民之间和玩家之间的挂单交易没有做。
 */
public class MarketStallBlock extends FacingBlock {
    public MarketStallBlock(Properties properties) {
        super(properties, Shapes.or(box(0, 0, 0, 16, 10, 16), box(0, 10, 0, 1, 13, 1), box(15, 10, 0, 16, 13, 1),
                box(0, 10, 15, 1, 15, 16), box(15, 10, 15, 16, 15, 16), box(0, 13, 0, 16, 16, 16)));
    }

    /** 这件东西在这里的报价；附近没有聚落返回 null。 */
    @Nullable
    public static Component quote(ServerLevel level, BlockPos pos, ItemStack stack) {
        Settlement settlement = SettlementData.get(level).at(pos);
        if (settlement == null) return null;
        double base = Prices.base(stack, Settlements.civLevel(level, settlement));
        if (!Double.isFinite(base)) {
            return Component.translatable("message.trtr.price_unknown", stack.getHoverName());
        }
        return Component.translatable("message.trtr.price", stack.getHoverName(), Trading.number(base),
                Trading.number(base * Prices.scarcity(level, settlement, stack)), Store.count(level, settlement, stack.getItem()));
    }

    @Override
    protected ItemInteractionResult useItemOn(ItemStack stack, BlockState state, Level level, BlockPos pos, Player player,
            InteractionHand hand, BlockHitResult hit) {
        if (stack.isEmpty()) {
            return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
        }
        if (level instanceof ServerLevel server) {
            Component quote = quote(server, pos, stack);
            player.displayClientMessage(quote != null ? quote : Component.translatable("message.trtr.no_settlement"), true);
        }
        return ItemInteractionResult.sidedSuccess(level.isClientSide());
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        if (level instanceof ServerLevel server) {
            Settlement settlement = SettlementData.get(server).at(pos);
            if (settlement != null && player instanceof net.minecraft.server.level.ServerPlayer visitor && !player.isShiftKeyDown()
                    && !(player instanceof net.neoforged.neoforge.common.util.FakePlayer)) {
                TradeMenu.openStall(visitor, settlement, pos); // the trading screen; sneak for the one-line summary
                return InteractionResult.CONSUME;
            }
            player.displayClientMessage(settlement == null ? Component.translatable("message.trtr.no_settlement")
                    : Component.translatable("message.trtr.market_summary", settlement.population(),
                            Settlements.beds(server, settlement.center(), settlement.radius()).size(),
                            Trading.number(Store.rationDays(server, settlement)), Trading.number(settlement.credit())), true);
        }
        return InteractionResult.sidedSuccess(level.isClientSide());
    }
}
