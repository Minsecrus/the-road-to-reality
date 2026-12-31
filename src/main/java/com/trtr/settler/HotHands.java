package com.trtr.settler;

import java.util.function.Predicate;

import com.trtr.forge.TongsItem;
import com.trtr.forge.Workpieces;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;

/**
 * 热工件（docs/013 火钳）：烫手的铁件要用钳子夹，和玩家一样——夹一次耗一点钳子的耐久，钳子烧坏就夹不起来；
 * 身上带着烫手的工件又没有钳子，烫一下就松手，工件掉在脚边（手套只管到 600 K）。
 */
public final class HotHands {
    public static final Predicate<ItemStack> TONGS = stack -> stack.getItem() instanceof TongsItem;

    /** 每秒看一眼他身上有没有拿不得的热工件：有就烫一下、扔掉它。返回这一秒有没有烫着。 */
    public static boolean second(SettlerEntity worker, ServerLevel level) {
        if (worker.carried(TONGS) > 0) return false;
        ItemStack hot = worker.findCarried(stack -> tooHot(worker, stack, level.getGameTime()));
        if (hot.isEmpty() || !worker.scald(1.0F)) return false;
        worker.spawnAtLocation(hot.copyAndClear());
        return true;
    }

    private static boolean tooHot(SettlerEntity worker, ItemStack stack, long now) {
        if (!Workpieces.isPiece(stack)) return false;
        double temperature = Workpieces.temperature(stack, now);
        return Workpieces.tooHotToTouch(temperature) && !worker.canHandle(temperature);
    }

    /** 用身上的钳子夹这一件。凉的直接拿；热的耗钳子一点耐久，没有钳子、钳子就此烧坏都夹不起来。 */
    public static boolean grip(SettlerEntity worker, ServerLevel level, ItemStack piece) {
        if (!Workpieces.tooHotToTouch(Workpieces.temperature(piece, level.getGameTime()))) return true;
        boolean[] held = {false};
        Hands.with(worker, level, player -> {
            ItemStack tongs = Hands.takeStack(worker, TONGS);
            if (tongs.isEmpty()) return;
            player.setItemInHand(InteractionHand.MAIN_HAND, tongs);
            tongs.hurtAndBreak(1, player, LivingEntity.getSlotForHand(InteractionHand.MAIN_HAND));
            held[0] = !tongs.isEmpty();
        });
        return held[0];
    }

    private HotHands() {}
}
