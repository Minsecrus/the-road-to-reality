package com.trtr.lime;

import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;

/**
 * 生石灰（docs/013）：危险品。掉在水里或淋到雨就地消化成熟石灰并烫伤周围；
 * 背包里淋雨或泡水时，每秒有一成的概率消化一份并烫伤持有者。
 */
public class QuicklimeItem extends Item {
    public static final int WET_ODDS = 10;

    public QuicklimeItem(Properties properties) {
        super(properties);
    }

    @Override
    public boolean onEntityItemUpdate(ItemStack stack, ItemEntity entity) {
        if (!entity.level().isClientSide() && entity.isInWaterOrRain()) {
            entity.setItem(new ItemStack(LimeModule.SLAKED_LIME.get(), stack.getCount()));
            Scald.at(entity.level(), entity.blockPosition());
        }
        return false;
    }

    @Override
    public void inventoryTick(ItemStack stack, Level level, Entity entity, int slot, boolean selected) {
        if (level.isClientSide() || !(entity instanceof Player player) || player.tickCount % 20 != 0
                || player.isCreative() || !player.isInWaterOrRain() || level.random.nextInt(WET_ODDS) != 0) {
            return;
        }
        stack.shrink(1);
        ItemStack slaked = new ItemStack(LimeModule.SLAKED_LIME.get());
        if (!player.getInventory().add(slaked)) {
            player.drop(slaked, false);
        }
        Scald.at(level, player.blockPosition());
        player.displayClientMessage(Component.translatable("message.trtr.quicklime_wet"), true);
    }
}
