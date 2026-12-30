package com.trtr.barge;

import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.stats.Stats;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.gameevent.GameEvent;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/** 对着水面放下一条驳船，船头朝着你面对的方向。同原版的船，只是不能放在地上，太挤的地方会说明原因。 */
public class BargeItem extends Item {
    public BargeItem(Properties properties) {
        super(properties);
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack held = player.getItemInHand(hand);
        BlockHitResult hit = getPlayerPOVHitResult(level, player, ClipContext.Fluid.ANY);
        if (hit.getType() != HitResult.Type.BLOCK) return InteractionResultHolder.pass(held);
        if (!level.getFluidState(hit.getBlockPos()).is(FluidTags.WATER)) {
            player.displayClientMessage(Component.translatable("message.trtr.barge_needs_water"), true);
            return InteractionResultHolder.fail(held);
        }
        BargeEntity barge = new BargeEntity(BargeModule.BARGE.get(), level);
        float course = player.getDirection().toYRot();
        Vec3 at = berth(level, barge, hit.getLocation());
        if (at == null) {
            player.displayClientMessage(Component.translatable("message.trtr.barge_no_room"), true);
            return InteractionResultHolder.fail(held);
        }
        barge.moveTo(at.x, at.y, at.z, course, 0);
        if (level instanceof ServerLevel server) {
            EntityType.<BargeEntity>createDefaultStackConfig(server, held, player).accept(barge);
            level.addFreshEntity(barge);
            level.gameEvent(player, GameEvent.ENTITY_PLACE, hit.getLocation());
            held.consume(1, player);
        }
        player.awardStat(Stats.ITEM_USED.get(this));
        return InteractionResultHolder.sidedSuccess(held, level.isClientSide());
    }

    /** 点中的地方；两格宽的水道里只有正中放得下，所以再试旁边的格线。 */
    private static Vec3 berth(Level level, BargeEntity barge, Vec3 hit) {
        for (double x : new double[] {hit.x, Math.floor(hit.x), Math.ceil(hit.x)}) {
            for (double z : new double[] {hit.z, Math.floor(hit.z), Math.ceil(hit.z)}) {
                barge.setPos(x, hit.y, z);
                if (level.noCollision(barge, barge.getBoundingBox())) return new Vec3(x, hit.y, z);
            }
        }
        return null;
    }
}
