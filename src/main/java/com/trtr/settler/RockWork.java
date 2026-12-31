package com.trtr.settler;

import java.util.function.Predicate;

import com.trtr.bronze.JarItem;
import com.trtr.fluid.WaterPails;
import com.trtr.item.HammerItem;
import com.trtr.rockbreak.RockBreak;
import com.trtr.rockbreak.RockBreakModule;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.FluidTags;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.neoforged.neoforge.common.util.FakePlayer;

/**
 * 矿工和石匠对付岩石的手法（docs/019 一）。每一下都借 {@link Hands} 走玩家右键、玩家挖掘的同一段代码：
 * 石锤、镐、钢钎、楔子照样磨损、消耗，顶板巡查和渗水登记也由那边的事件做。
 */
final class RockWork {
    /** 能敲岩面的锤子（石锤）。 */
    static final Predicate<ItemStack> HAMMER = stack -> stack.getItem() instanceof HammerItem;
    static final Predicate<ItemStack> PICK = stack -> stack.is(ItemTags.PICKAXES);
    static final Predicate<ItemStack> DRILL = stack -> stack.is(RockBreakModule.ROCK_DRILLS);
    static final Predicate<ItemStack> WOODEN_WEDGE = stack -> stack.is(RockBreakModule.WOODEN_WEDGE.get());
    static final Predicate<ItemStack> IRON_WEDGE = stack -> stack.is(RockBreakModule.IRON_WEDGES);
    static final Predicate<ItemStack> PAIL = WaterPails::full;

    /** 一次动作里最多连敲这么多锤（每锤 10 刻），免得一步站上好几分钟。 */
    static final int BLOWS = 32;
    static final int BLOW_TICKS = 10;
    /** 一次动作里打这么多下钎子（每下一秒）。 */
    static final int DRILL_BLOWS = 5;
    static final int DRILL_TICKS = 20;
    /** 一把镐挖一格要这么久以上（刻），就算它啃不动这种岩石。 */
    static final int SLOWEST_PICK = 600;
    private static final int WATER_RANGE = 4;

    /** 玩家拿这把镐挖这一格要多少刻（硬度差、裂纹、材质都算进去）。 */
    static int pickTicks(SettlerEntity worker, ServerLevel level, BlockPos pos, ItemStack pick) {
        FakePlayer player = Hands.of(worker, level);
        player.setOnGround(true);
        player.setItemInHand(InteractionHand.MAIN_HAND, pick.copyWithCount(1));
        float progress = level.getBlockState(pos).getDestroyProgress(player, level, pos);
        player.getInventory().clearContent();
        return progress <= 0 ? Integer.MAX_VALUE : (int) Math.ceil(1 / progress);
    }

    /** 啃得动这一格的镐。 */
    static Predicate<ItemStack> pickFor(SettlerEntity worker, ServerLevel level, BlockPos pos) {
        return stack -> PICK.test(stack) && pickTicks(worker, level, pos, stack) <= SLOWEST_PICK;
    }

    /** 用镐挖掉一格，掉落物收到身上。 */
    static void pick(SettlerEntity worker, ServerLevel level, BlockPos pos, Predicate<ItemStack> pick) {
        Hands.with(worker, level, player -> {
            player.setOnGround(true);
            player.setItemInHand(InteractionHand.MAIN_HAND, Hands.takeStack(worker, pick));
            player.gameMode.destroyBlock(pos);
        });
        gather(worker, level, pos);
    }

    /** 拿锤子敲到岩石碎了、裂到 until 这么多损伤、锤子用完，或敲满 {@link #BLOWS} 下。 */
    static void hammer(SettlerEntity worker, ServerLevel level, BlockPos pos, double until) {
        for (int blow = 0; blow < BLOWS && RockBreak.isNaturalRock(level.getBlockState(pos))
                && RockBreak.damageAt(level, pos) < until; blow++) {
            if (!Hands.click(worker, level, pos, HAMMER)) break;
        }
        gather(worker, level, pos);
    }

    /** 打几下钎子；够二十下就成了炮眼。 */
    static void drill(SettlerEntity worker, ServerLevel level, BlockPos pos, Direction face) {
        for (int blow = 0; blow < DRILL_BLOWS && RockBreak.isNaturalRock(level.getBlockState(pos)); blow++) {
            if (!Hands.click(worker, level, pos, face, DRILL, false)) break;
        }
    }

    /** 手边有没有水：身上提着一桶，或几步之内就有。 */
    static boolean waterAtHand(SettlerEntity worker, ServerLevel level, BlockPos pos) {
        return worker.carried(PAIL) > 0 || Work.nearest(level, pos, WATER_RANGE, 2, pos,
                (at, state) -> state.getFluidState().is(FluidTags.WATER) && state.getFluidState().isSource()) != null;
    }

    /** 往岩面上泼水：干木楔胀开，烧热的岩石炸裂。桶里的水泼下去再舀起来，和玩家放水、收水一样，不少。 */
    static void douse(SettlerEntity worker, ServerLevel level, BlockPos pos) {
        JarItem.pourWater(level, pos, WaterPails.BUCKET_MB);
        gather(worker, level, pos);
    }

    static void gather(SettlerEntity worker, ServerLevel level, BlockPos pos) {
        for (ItemEntity item : level.getEntitiesOfClass(ItemEntity.class, new AABB(pos).inflate(1.5))) {
            worker.carry(item.getItem().copy());
            item.discard();
        }
    }

    /** 有一面露在外头，下得去手。 */
    static boolean exposed(ServerLevel level, BlockPos pos) {
        for (Direction side : Direction.values()) {
            BlockPos beside = pos.relative(side);
            BlockState state = level.getBlockState(beside);
            if (state.getCollisionShape(level, beside).isEmpty()) return true;
        }
        return false;
    }

    private RockWork() {}
}
