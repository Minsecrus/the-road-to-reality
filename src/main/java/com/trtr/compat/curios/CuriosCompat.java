package com.trtr.compat.curios;

import java.util.ArrayList;
import java.util.List;

import com.trtr.compat.api.ProtectiveSlots;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.items.IItemHandlerModifiable;
import top.theillusivec4.curios.api.CuriosApi;

/**
 * Curios 接入：穿在饰品栏里的东西也算"穿着"（docs/020 四）。
 * 栏位本身（head、face、hands、body）和哪些物品能放进去都是数据：
 * data/trtr/curios/slots、data/trtr/curios/entities、data/curios/tags/item，由生成脚本写。
 * 只有在装了 curios 时才会加载本类。
 */
public final class CuriosCompat implements ProtectiveSlots.Service {
    public static final String NAME = "curios";

    public static void install() {
        ProtectiveSlots.set(new CuriosCompat());
    }

    @Override
    public Iterable<ItemStack> worn(Player player) {
        List<ItemStack> worn = new ArrayList<>();
        player.getArmorSlots().forEach(worn::add);
        CuriosApi.getCuriosInventory(player).ifPresent(handler -> {
            IItemHandlerModifiable equipped = handler.getEquippedCurios();
            for (int slot = 0; slot < equipped.getSlots(); slot++) {
                ItemStack stack = equipped.getStackInSlot(slot);
                if (!stack.isEmpty()) worn.add(stack);
            }
        });
        return worn;
    }

    /** 玩家身上有哪些饰品栏（栏位 id）。 */
    public static java.util.Set<String> playerSlots(net.minecraft.world.level.Level level) {
        return java.util.Set.copyOf(CuriosApi.getPlayerSlots(level).keySet());
    }

    @Override
    public String name() {
        return NAME;
    }

    private CuriosCompat() {}
}
