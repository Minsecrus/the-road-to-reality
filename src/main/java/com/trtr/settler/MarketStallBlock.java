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
 * 空手右键开交易界面，潜行空手右键看聚落概况。
 *
 * <p><b>玩家之间的挂单</b>（docs/021 六）：拿着货潜行右键把整摞押上摊位挂单（要价 = 本地价）；
 * 别的玩家潜行空手右键买下最早一张不是自己挂的单（钱从他的账上扣、记到卖家账上，货到手）。
 * 挂单记录在内存里，服务器重启即丢。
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
            Settlement settlement = SettlementData.get(server).at(pos);
            if (player.isShiftKeyDown() && settlement != null && !(player instanceof net.neoforged.neoforge.common.util.FakePlayer)) {
                // post an order: the whole stack at the local price
                double base = Prices.base(stack, Settlements.civLevel(server, settlement));
                if (!Double.isFinite(base)) {
                    player.displayClientMessage(Component.translatable("message.trtr.price_unknown", stack.getHoverName()), true);
                    return ItemInteractionResult.CONSUME;
                }
                double each = base * Prices.scarcity(server, settlement, stack);
                settlement.postOrder(new Settlement.Order(player.getUUID(), stack.copy(), each));
                player.displayClientMessage(Component.translatable("message.trtr.order_posted",
                        stack.getCount(), stack.getHoverName(), Trading.number(each)), true);
                stack.setCount(0);
                return ItemInteractionResult.CONSUME;
            }
            Component quote = quote(server, pos, stack);
            player.displayClientMessage(quote != null ? quote : Component.translatable("message.trtr.no_settlement"), true);
        }
        return ItemInteractionResult.sidedSuccess(level.isClientSide());
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        if (level instanceof ServerLevel server) {
            Settlement settlement = SettlementData.get(server).at(pos);
            if (settlement != null && player.isShiftKeyDown() && player instanceof net.minecraft.server.level.ServerPlayer buyer
                    && !(player instanceof net.neoforged.neoforge.common.util.FakePlayer) && fillOrder(server, settlement, buyer)) {
                return InteractionResult.CONSUME;
            }
            if (settlement != null && player instanceof net.minecraft.server.level.ServerPlayer visitor && !player.isShiftKeyDown()
                    && !(player instanceof net.neoforged.neoforge.common.util.FakePlayer)) {
                TradeMenu.openStall(visitor, settlement, pos); // the trading screen; sneak for the one-line summary
                return InteractionResult.CONSUME;
            }
            player.displayClientMessage(settlement == null ? Component.translatable("message.trtr.no_settlement")
                    : Component.translatable("message.trtr.market_summary", settlement.population(),
                            Settlements.beds(server, settlement.center(), settlement.radius()).size(),
                            Trading.number(Store.rationDays(server, settlement)), Trading.number(settlement.credit())), true);
            if (settlement != null) settlement.watches().forEach(watch -> player.sendSystemMessage(Watches.line(server, watch)));
            if (settlement != null && settlement.population() >= com.trtr.process.SettlerRules.MARKET_POPULATION) wanted(server, settlement, player);
        }
        return InteractionResult.sidedSuccess(level.isClientSide());
    }

    /** 居民想买、集市上没有的几类东西，写在聊天栏里。 */
    private static void wanted(ServerLevel level, Settlement settlement, Player player) {
        net.minecraft.network.chat.MutableComponent list = Component.empty();
        for (var want : Growth.missing(level, settlement)) {
            if (!list.getSiblings().isEmpty()) list.append(Component.translatable("message.trtr.list_comma"));
            list.append(Component.translatable("want.trtr." + want.key()));
        }
        if (!list.getSiblings().isEmpty()) player.sendSystemMessage(Component.translatable("message.trtr.market_wants", list));
    }

    /** 自己挂着单就先撤最近的一张、货拿回来；没有就买下最早一张别人挂的单。都没有返回 false（落到聚落概况）。 */
    public static boolean fillOrder(ServerLevel level, Settlement settlement, net.minecraft.server.level.ServerPlayer buyer) {
        for (Settlement.Order order : settlement.orders().reversed()) {
            if (!order.seller().equals(buyer.getUUID())) continue;
            settlement.removeOrder(order);
            buyer.getInventory().placeItemBackInInventory(order.goods().copy());
            buyer.displayClientMessage(Component.translatable("message.trtr.order_withdrawn",
                    order.goods().getCount(), order.goods().getHoverName()), true);
            return true;
        }
        for (Settlement.Order order : settlement.orders()) {
            if (order.seller().equals(buyer.getUUID())) continue;
            double price = order.each() * order.goods().getCount();
            if (settlement.balance(buyer.getUUID()) < price) {
                buyer.displayClientMessage(Component.translatable("message.trtr.order_too_dear",
                        order.goods().getCount(), order.goods().getHoverName(), Trading.number(price)), true);
                return true;
            }
            settlement.addBalance(buyer.getUUID(), -price);
            settlement.addBalance(order.seller(), price);
            settlement.removeOrder(order);
            buyer.getInventory().placeItemBackInInventory(order.goods().copy());
            buyer.displayClientMessage(Component.translatable("message.trtr.order_filled",
                    order.goods().getCount(), order.goods().getHoverName(), Trading.number(price)), true);
            return true;
        }
        return false;
    }
}
