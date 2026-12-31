package com.trtr.radiation;

import com.trtr.process.RadiationRules;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;

/**
 * 闪烁屏（克鲁克斯 1903）：一片硫化锌，前面一只放大镜。每颗射线打上去亮一下，在黑暗里数得清一颗一颗。
 * 另一只手拿着样品就数样品，空着就数这里的空气。眼睛要适应黑暗：亮处什么也看不见。
 */
public class ScintillationScreenItem extends Item {
    /** 亮过这么多就看不见闪光。 */
    public static final int DARK = 4;

    public ScintillationScreenItem(Properties properties) {
        super(properties);
    }

    /** 一分钟数到多少下；太亮返回 -1。 */
    public static int flashes(ServerLevel level, Player player, ItemStack sample) {
        BlockPos eyes = BlockPos.containing(player.getEyePosition());
        if (level.getMaxLocalRawBrightness(eyes) > DARK) return -1;
        double field = sample.isEmpty() ? RadiationField.measure(level, eyes)
                : RadiationRules.inverseSquare(Radioactivity.of(sample.copyWithCount(1)), RadiationRules.POCKET);
        return (int) Math.min(600, Math.round((RadiationRules.BACKGROUND + field) * 2000));
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack held = player.getItemInHand(hand);
        if (level instanceof ServerLevel server) {
            ItemStack sample = player.getItemInHand(hand == InteractionHand.MAIN_HAND ? InteractionHand.OFF_HAND : InteractionHand.MAIN_HAND);
            int flashes = flashes(server, player, sample);
            player.displayClientMessage(flashes < 0 ? Component.translatable("message.trtr.scintillation.too_bright")
                    : flashes >= 600 ? Component.translatable("message.trtr.scintillation.swarm")
                    : Component.translatable("message.trtr.scintillation", flashes), true);
        }
        return InteractionResultHolder.sidedSuccess(held, level.isClientSide());
    }
}
