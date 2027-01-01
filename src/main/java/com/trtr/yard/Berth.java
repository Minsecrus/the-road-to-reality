package com.trtr.yard;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;

import com.trtr.barge.BargeEntity;
import com.trtr.engine.Lorry;
import com.trtr.haulage.OxCart;
import com.trtr.ropeway.RopewayTowerBlockEntity;
import com.trtr.settler.CarterJob;
import com.trtr.settler.Facilities;
import com.trtr.settler.SettlerModule;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.Container;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.vehicle.AbstractMinecart;
import net.minecraft.world.level.block.BaseRailBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.items.IItemHandler;
import net.neoforged.neoforge.items.wrapper.InvWrapper;

/**
 * 停在货场跟前、装卸得了的一辆车船，或者索道的一头。矿车、牛车、汽车、驳船、索道在这里是一回事：都有一只货舱。
 * 动着的、玩家坐着的、有车夫自己管着的不算。旁边有几块牌子，它归最近的那一块：停在“卸车”跟前的，“装车”那块不会又给它装回去。
 */
public record Berth(Kind kind, Component name, IItemHandler hold, Vec3 at) {
    public enum Kind {
        TRAIN, CART, LORRY, BARGE, BUCKET;

        public Component title() {
            return Component.translatable("yard.trtr.kind." + name().toLowerCase(java.util.Locale.ROOT));
        }
    }

    /** 离牌子这么远的车船，人走几步够得着，吊车也够得着。 */
    public static final int REACH = 6;
    private static final int HEIGHT = 3;
    private static final double STANDING = 0.02;

    static List<Berth> around(ServerLevel level, BlockPos board) {
        List<Berth> found = new ArrayList<>();
        for (Entity entity : level.getEntities((Entity) null, new AABB(board).inflate(REACH, HEIGHT, REACH))) {
            Kind kind = kind(entity);
            if (kind == null || entity.getDeltaMovement().horizontalDistance() > STANDING || entity.getPassengers().stream().anyMatch(Player.class::isInstance)
                    || CarterJob.crewed(level, entity)) continue;
            Container hold = entity instanceof BargeEntity barge ? barge.cargo() : (Container) entity;
            if (YardBoardBlockEntity.nearest(level, entity.position(), board)) found.add(new Berth(kind, entity.getDisplayName(), new InvWrapper(hold), entity.position()));
        }
        for (BlockPos pos : BlockPos.betweenClosed(board.offset(-REACH, -HEIGHT, -REACH), board.offset(REACH, HEIGHT, REACH))) {
            if (level.isLoaded(pos) && level.getBlockEntity(pos) instanceof RopewayTowerBlockEntity tower && tower.partner() != null
                    && YardBoardBlockEntity.nearest(level, pos.getCenter(), board)) {
                found.add(new Berth(Kind.BUCKET, tower.getBlockState().getBlock().getName(), tower.port(), pos.getCenter()));
            }
        }
        found.sort(Comparator.comparingDouble(berth -> berth.at().distanceToSqr(board.getCenter())));
        return found;
    }

    private static Kind kind(Entity entity) {
        return entity instanceof BargeEntity ? Kind.BARGE : entity instanceof Lorry ? Kind.LORRY : entity instanceof OxCart ? Kind.CART
                : entity instanceof AbstractMinecart cart && entity instanceof Container && BaseRailBlock.isRail(cart.level(), cart.getCurrentRailPosition()) ? Kind.TRAIN : null;
    }

    /** 这里来得了哪几样：有轨道来矿车，有系船柱来驳船，有塔架来吊斗，有路线旗来车夫的车。 */
    static Set<Kind> expected(ServerLevel level, BlockPos board) {
        Set<Kind> kinds = EnumSet.noneOf(Kind.class);
        for (BlockPos pos : BlockPos.betweenClosed(board.offset(-REACH, -HEIGHT, -REACH), board.offset(REACH, HEIGHT, REACH))) {
            if (!level.isLoaded(pos)) continue;
            BlockState state = level.getBlockState(pos);
            if (state.getBlock() instanceof BaseRailBlock) kinds.add(Kind.TRAIN);
            else if (state.is(SettlerModule.MOORING_POST.get())) kinds.add(Kind.BARGE);
            else if (state.is(SettlerModule.ROUTE_FLAG.get())) kinds.add(Facilities.isDock(level, pos) ? Kind.BARGE : Kind.CART);
            else if (level.getBlockEntity(pos) instanceof RopewayTowerBlockEntity) kinds.add(Kind.BUCKET);
        }
        if (kinds.isEmpty()) kinds.addAll(List.of(Kind.CART, Kind.LORRY));
        return kinds;
    }
}
