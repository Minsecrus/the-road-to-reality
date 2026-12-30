package com.trtr.lime;

import com.trtr.TRTRComponents;
import com.trtr.component.Composition;
import com.trtr.knowledge.Descriptor;
import com.trtr.process.InfoLevel;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;

/**
 * 放大镜（docs/013 玻璃制品："透镜 → 放大镜看矿物"）：另一只手拿着矿物，右键细看，说出它是由什么组成的。
 * 普通玻璃的镜片看得出主次；铅玻璃折射率高，镜片磨得好，能比较多少。镜片的壁厚决定放大镜能用几次。
 */
public class MagnifierItem extends Item {
    public MagnifierItem(Properties properties) {
        super(properties);
    }

    public static InfoLevel level(ItemStack magnifier) {
        return magnifier.getOrDefault(LimeModule.FLINT_LENS.get(), false) ? InfoLevel.COMPARISON : InfoLevel.DESCRIPTION;
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack magnifier = player.getItemInHand(hand);
        ItemStack specimen = player.getItemInHand(hand == InteractionHand.MAIN_HAND ? InteractionHand.OFF_HAND : InteractionHand.MAIN_HAND);
        Composition composition = specimen.get(TRTRComponents.COMPOSITION.get());
        if (composition == null || composition.isEmpty()) {
            return InteractionResultHolder.pass(magnifier);
        }
        if (!level.isClientSide()) {
            player.displayClientMessage(Component.translatable("message.trtr.magnifier", specimen.getHoverName()), false);
            for (Component line : Descriptor.composition(composition, level(magnifier))) {
                player.displayClientMessage(line, false);
            }
            magnifier.hurtAndBreak(1, player, LivingEntity.getSlotForHand(hand));
        }
        return InteractionResultHolder.sidedSuccess(magnifier, level.isClientSide());
    }
}
