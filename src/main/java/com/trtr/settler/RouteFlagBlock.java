package com.trtr.settler;

import java.util.List;

import com.trtr.process.Freight;
import com.trtr.process.Way;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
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
 * <p>连线要过归属这一关：哪一头都不能在别人的聚落里。线记在有一头的那个聚落名下；两头都在外面（两处工地之间），
 * 就记在连线的人管得了的最近一个名下。多远都行：走得到就走，路中间停着就算时候（{@link CarterJob}）。
 */
public class RouteFlagBlock extends FlagBlock {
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

    /** 空手看这条线：多远，上一个来回运了多少、每百千克合多少工钱。立在摊位旁没连线的，看它去哪座镇子；潜行空手换一座。 */
    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        if (!(level instanceof ServerLevel server)) return InteractionResult.SUCCESS;
        for (Settlement settlement : SettlementData.get(server).all()) {
            BlockPos end = settlement.routeEnd(pos);
            if (end == null) continue;
            Settlement.Run here = settlement.lastRun(pos), run = here != null ? here : settlement.lastRun(end);
            player.displayClientMessage(Component.translatable("message.trtr.route", (int) Math.sqrt(pos.distSqr(end)), end.getX(), end.getZ()), run == null);
            for (SettlerEntity man : Settlements.residents(server, settlement)) {
                if (man.profession() instanceof CarterJob && (pos.equals(man.workstation()) || end.equals(man.workstation()))) player.displayClientMessage(CarterJob.doing(man), false);
            }
            if (run == null || run.kgOut() + run.kgBack() <= 0) return InteractionResult.CONSUME;
            player.displayClientMessage(Component.translatable("message.trtr.route_run", Math.round(run.kgOut()), Math.round(run.kgBack()), run.ticks() / 20,
                    Trading.number(Freight.wagePerHundredKg(run.ticks(), run.kgOut() + run.kgBack()))), false);
            if (run.kgBack() > 0 && run.kgOut() > 0) {
                player.displayClientMessage(Component.translatable("message.trtr.route_empty", Trading.number(Freight.wagePerHundredKg(run.ticks(), run.kgOut()))), false);
            }
            return InteractionResult.CONSUME;
        }
        Settlement home = SettlementData.get(server).at(pos);
        if (home == null || home.neighbour() == null || !CarterJob.byStall(server, pos)) {
            player.displayClientMessage(Component.translatable("message.trtr.route_loose"), true);
            return InteractionResult.CONSUME;
        }
        if (player.isSecondaryUseActive() && home.canManage(player)) {
            List<Town> known = home.towns();
            home.setBound(pos, known.get((known.indexOf(home.boundFor(pos)) + 1) % known.size()));
        }
        tellCaravan(server, home, pos, home.boundFor(pos), player);
        return InteractionResult.CONSUME;
    }

    /** 这面旗去哪座镇子：路多远、走通没有，那边有什么，家里还缺他们的什么，按上一趟带回来的重量还要跑几趟。 */
    private static void tellCaravan(ServerLevel level, Settlement home, BlockPos flag, Town town, Player player) {
        boolean water = Facilities.isDock(level, flag);
        Way way = water ? home.waterWay(town) : home.landWay(town);
        player.displayClientMessage(Component.translatable("message.trtr.route_town", Towns.name(town), town.pos().getX(), town.pos().getZ(),
                way == null ? (int) Math.sqrt(home.center().distSqr(town.pos())) : (int) way.length(),
                Component.translatable("message.trtr.route_way." + (way == null ? "no_water" : water || home.trodden(town) ? "known" : "wild"))), false);
        Towns.tell(level, home, town).forEach(line -> player.displayClientMessage(line, false));
        Settlement.Run run = home.lastRun(flag);
        if (run != null) player.displayClientMessage(Component.translatable("message.trtr.route_run", Math.round(run.kgOut()), Math.round(run.kgBack()), run.ticks() / 20,
                run.kgOut() + run.kgBack() <= 0 ? "-" : Trading.number(Freight.wagePerHundredKg(run.ticks(), run.kgOut() + run.kgBack()))), false);
        double kg = 0;
        for (String good : town.goods()) {
            int lacking = home.store(level).shortOf(Towns.stackOf(good));
            if (lacking <= 0) continue;
            double weight = lacking * com.trtr.component.Weights.kgEach(Towns.stackOf(good));
            kg += weight;
            player.displayClientMessage(Component.translatable(town.ordered(home.id(), good) > 0 ? "message.trtr.route_ordered" : "message.trtr.route_lacking",
                    Towns.stackOf(good).getHoverName(), lacking, Trading.number(weight)), false);
        }
        if (kg > 0 && run != null && run.kgBack() > 0) {
            player.displayClientMessage(Component.translatable("message.trtr.route_trips", (int) Math.ceil(kg / run.kgBack()), run.ticks() / 20), false);
        }
        for (SettlerEntity man : Settlements.residents(level, home)) {
            if (man.profession() instanceof CarterJob && flag.equals(man.workstation())) player.displayClientMessage(CarterJob.doing(man), false);
        }
        if (home.towns().size() > 1) player.displayClientMessage(Component.translatable("message.trtr.route_choose", home.towns().size()), true);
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
        // The far flag may be out of sight by now: this reads its chunk in, once, because a player asked.
        if (here.equals(there) || !level.getBlockState(there).is(SettlerModule.ROUTE_FLAG.get())) {
            return Component.translatable("message.trtr.route_end_gone");
        }
        SettlementData data = SettlementData.get(level);
        java.util.Set<Settlement> ours = new java.util.LinkedHashSet<>(); // a route between two settlements is in the books of both: a carter of either can take it
        boolean foreign = false;
        for (BlockPos end : new BlockPos[] {here, there}) {
            Settlement at = data.at(end);
            if (at != null && at.canManage(player)) ours.add(at);
            // An end inside somebody else's settlement would let a carter empty their chests.
            foreign |= at != null && !at.canManage(player);
        }
        if (ours.isEmpty() && data.nearestManaged(here, player) instanceof Settlement nearest) ours.add(nearest);
        if (ours.isEmpty() || foreign) {
            return Component.translatable("message.trtr.route_not_yours");
        }
        ours.forEach(settlement -> settlement.link(here, there));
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
