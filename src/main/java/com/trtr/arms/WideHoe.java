package com.trtr.arms;

import java.util.function.Function;

import com.trtr.forge.Workpieces;
import net.minecraft.core.BlockPos;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

/** 合金钢的锄头刃宽，一次锄三乘三格；蹲下只锄一格。每格照样磨一点。 */
public final class WideHoe {
    public static InteractionResult till(UseOnContext context, Function<UseOnContext, InteractionResult> one) {
        InteractionResult result = one.apply(context);
        Player player = context.getPlayer();
        ItemStack hoe = context.getItemInHand();
        if (!result.consumesAction() || player == null || player.isShiftKeyDown() || Workpieces.grade(hoe) == null) return result;
        BlockPos centre = context.getClickedPos();
        for (BlockPos near : BlockPos.betweenClosed(centre.offset(-1, 0, -1), centre.offset(1, 0, 1))) {
            if (hoe.isEmpty()) break;
            if (near.equals(centre) || !context.getLevel().mayInteract(player, near)) continue;
            BlockPos pos = near.immutable();
            one.apply(new UseOnContext(context.getLevel(), player, context.getHand(), hoe,
                    new BlockHitResult(Vec3.atCenterOf(pos).add(0, 0.5, 0), context.getClickedFace(), pos, false)));
        }
        return result;
    }

    private WideHoe() {}
}
