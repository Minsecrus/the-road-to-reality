package com.trtr.item;

import com.trtr.TRTRItems;
import com.trtr.crafting.KnappingMenu;
import com.trtr.scene.CarvedClay;
import com.trtr.scene.MoldMenu;
import com.trtr.scene.MoldModule;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;

/**
 * 范坯（docs/056 第一只范从哪里来）：对着空中右键，照着轮廓在泥上刻出型腔；另一只手拿着样板就直接压出来，样板不消耗。
 * 刻过的坯要先抹平才压得出干净的型腔，所以总是打开刻范界面，不会一下子压掉刻了一半的。
 */
public class MoldBlankItem extends Item {
    public MoldBlankItem(Properties properties) {
        super(properties);
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack blank = player.getItemInHand(hand);
        ItemStack pattern = player.getItemInHand(hand == InteractionHand.MAIN_HAND ? InteractionHand.OFF_HAND : InteractionHand.MAIN_HAND);
        TRTRItems.CastShape shape = blank.has(MoldModule.CARVED_CLAY.get()) ? null : TRTRItems.CastShape.ofPattern(pattern);
        if (shape == null) {
            if (player instanceof ServerPlayer server) MoldMenu.open(server, hand);
        } else if (!level.isClientSide()) {
            ItemStack pressed = com.trtr.clay.Clays.shaped(blank, new ItemStack(shape.rawMold()), level, player.blockPosition());
            blank.consume(1, player);
            KnappingMenu.give(player, pressed);
            level.playSound(null, player.blockPosition(), SoundEvents.MUD_PLACE, SoundSource.PLAYERS, 0.7F, 1.1F);
        }
        return InteractionResultHolder.sidedSuccess(player.getItemInHand(hand), level.isClientSide());
    }

    /** 刻了一半的叫得出是什么：几块放在一起才分得清接着刻哪一块。 */
    @Override
    public Component getName(ItemStack stack) {
        CarvedClay carved = stack.get(MoldModule.CARVED_CLAY.get());
        return carved == null ? super.getName(stack)
                : Component.translatable("item.trtr.mold_blank.carved", Component.translatable(carved.cast().rawMold().getDescriptionId()));
    }
}
