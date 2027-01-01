package com.trtr.dressing;

import com.trtr.component.Compositions;
import com.trtr.crafting.KnappingMenu;
import com.trtr.process.Dressing;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;

/**
 * 天然磁石（docs/019 磁选：手选，小量）：另一只手拿含磁性矿物的矿料右键，一次吸一份。
 * 拿着金属就碰一碰，看它吸不吸（steel.Scrap）。磁性的那份成精矿，剩下的还是原来的物品，两份都回到背包。比电磁选机差：磁性矿物只吸得住 80%。
 */
public class LodestoneItem extends Item {
    public static final int COOLDOWN = 20;

    public LodestoneItem(Properties properties) {
        super(properties);
    }

    /** 吸一份：{磁性产物, 非磁性产物}；这份料里没有磁性矿物返回 null。 */
    public static ItemStack[] separate(ItemStack material) {
        if (!Grains.isMaterial(material) || !Dressing.hasMagnetic(Compositions.of(material))) {
            return null;
        }
        Dressing.Feed feed = Grains.feed(material);
        Dressing.Split split = Dressing.magnetic(feed, Dressing.Magnet.LODESTONE);
        return new ItemStack[] {Grains.concentrate(split.concentrate(), feed.grain()),
                Grains.product(material.getItem(), split.tailings(), feed.grain())};
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack lodestone = player.getItemInHand(hand);
        ItemStack ore = player.getItemInHand(hand == InteractionHand.MAIN_HAND ? InteractionHand.OFF_HAND : InteractionHand.MAIN_HAND);
        ItemStack[] products = separate(ore);
        if (products == null && com.trtr.steel.Scrap.touch(level, player, ore)) return InteractionResultHolder.sidedSuccess(lodestone, level.isClientSide());
        if (products == null) {
            return InteractionResultHolder.pass(lodestone);
        }
        if (level.isClientSide() || player.getCooldowns().isOnCooldown(this)) {
            return InteractionResultHolder.sidedSuccess(lodestone, level.isClientSide());
        }
        ore.consume(1, player);
        for (ItemStack product : products) {
            if (!product.isEmpty()) KnappingMenu.give(player, product);
        }
        level.playSound(null, player.blockPosition(), SoundEvents.SAND_HIT, SoundSource.PLAYERS, 0.5F, 1.4F);
        player.getCooldowns().addCooldown(this, COOLDOWN);
        return InteractionResultHolder.consume(lodestone);
    }
}
