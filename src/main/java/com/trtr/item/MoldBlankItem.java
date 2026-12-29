package com.trtr.item;

import com.trtr.TRTRItems;
import com.trtr.crafting.KnappingMenu;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;

/** 范坯（docs/012 压范）：另一只手拿样板，在泥上压出型腔。样板不消耗。 */
public class MoldBlankItem extends Item {
    public MoldBlankItem(Properties properties) {
        super(properties);
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack blank = player.getItemInHand(hand);
        ItemStack pattern = player.getItemInHand(hand == InteractionHand.MAIN_HAND ? InteractionHand.OFF_HAND : InteractionHand.MAIN_HAND);
        TRTRItems.CastShape shape = TRTRItems.CastShape.ofPattern(pattern);
        if (shape == null) {
            return InteractionResultHolder.pass(blank);
        }
        if (!level.isClientSide()) {
            blank.consume(1, player);
            KnappingMenu.give(player, new ItemStack(shape.rawMold()));
            level.playSound(null, player.blockPosition(), SoundEvents.MUD_PLACE, SoundSource.PLAYERS, 0.7F, 1.1F);
        }
        return InteractionResultHolder.sidedSuccess(player.getItemInHand(hand), level.isClientSide());
    }
}
