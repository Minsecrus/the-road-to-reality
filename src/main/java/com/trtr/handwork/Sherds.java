package com.trtr.handwork;

import com.trtr.TRTRItems;
import com.trtr.civ.CivModule;
import com.trtr.crafting.KnappingMenu;
import com.trtr.lime.LimeModule;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;

/**
 * 坏了的石器、陶器还是料。烧过的泥不会再变软，也不再收缩：碎陶片、碎燧石捣碎了掺进生泥，顶得了砂（史前陶器大多这样掺）。
 * 坩埚烧到过瓷化，碎块就是耐火的熟料，能做下一代的耐火砖。
 */
public final class Sherds {
    /** 一团泥烧成的东西碎成一片陶片；陶范用两团，坩埚用四团。 */
    public static final int MOLD_CLAYS = 2, CRUCIBLE_CLAYS = 4;

    public static ItemStack pottery(int clays) {
        return new ItemStack(CivModule.POTSHERD.get(), clays);
    }

    public static ItemStack mold() {
        return pottery(MOLD_CLAYS);
    }

    public static ItemStack crucible() {
        return new ItemStack(LimeModule.CHAMOTTE.get(), CRUCIBLE_CLAYS);
    }

    /** 敲坏的燧石，剩下一把碎片。 */
    public static ItemStack flint() {
        return new ItemStack(HandworkModule.FLINT_CHIPS.get());
    }

    /** 浇了一次，范磨一下；浇裂了，碎陶片归他。 */
    public static void wearMold(ItemStack mold, Player player, InteractionHand hand) {
        boolean clay = TRTRItems.CastShape.ofMold(mold) != null || mold.is(com.trtr.settler.SettlerModule.COIN_MOLD.get());
        mold.hurtAndBreak(1, player, LivingEntity.getSlotForHand(hand));
        if (clay && mold.isEmpty()) KnappingMenu.give(player, mold());
    }

    private Sherds() {}
}
