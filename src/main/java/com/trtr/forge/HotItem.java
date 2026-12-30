package com.trtr.forge;

import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;

/**
 * 可以烧热的铁件：铁坯、铁条、板、工具头等。温度写在组件里惰性求值（docs/023）；
 * 这里只负责凉透后摘掉组件（好让同样的物品重新堆叠），以及空手揣着热件会烫伤。
 */
public class HotItem extends Item {
    public HotItem(Properties properties) {
        super(properties);
    }

    @Override
    public void inventoryTick(ItemStack stack, Level level, Entity entity, int slot, boolean selected) {
        if (level.isClientSide() || (level.getGameTime() + slot) % 20 != 0 || !stack.has(ForgeComponents.TEMPERATURE.get())) {
            return;
        }
        double temperature = Workpieces.temperature(stack, level.getGameTime());
        if (!Workpieces.tooHotToTouch(temperature)) {
            stack.remove(ForgeComponents.TEMPERATURE.get());
        } else if (entity instanceof Player player && !player.hasInfiniteMaterials()
                && !com.trtr.life.Protection.canHandle(player, temperature)) {
            player.hurt(level.damageSources().hotFloor(), 1.0F);
            player.displayClientMessage(Component.translatable("message.trtr.forge.burnt_hands"), true);
        }
    }

    @Override
    public Component getName(ItemStack stack) {
        return Workpieces.name(stack, getDescriptionId(stack));
    }
}
