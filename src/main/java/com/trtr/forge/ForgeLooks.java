package com.trtr.forge;

import com.trtr.chem.IronProperties;
import com.trtr.process.Carburising.Profile;
import net.minecraft.world.item.ItemStack;

/** 同一件物品按材质、按状态换贴图：客户端物品属性的取值（物品模型的 overrides 按它选）。不依赖客户端，好测试。 */
public final class ForgeLooks {
    /** trtr:steel：熟铁 0，泡钢 0.5，钢 1。界线与名字（{@link Workpieces#name}）相同。 */
    public static float steel(ItemStack stack) {
        Profile profile = Workpieces.carbon(stack);
        return profile.blister() ? 0.5F : profile.surface() >= IronProperties.STEEL_CARBON ? 1 : 0;
    }

    /** trtr:holding：空钳 0，夹着凉的 0.5，夹着烫的 1。 */
    public static float holding(ItemStack tongs, long gameTime) {
        ItemStack piece = TongsItem.held(tongs);
        if (piece.isEmpty()) return 0;
        return Workpieces.tooHotToTouch(Workpieces.temperature(piece, gameTime)) ? 1 : 0.5F;
    }

    private ForgeLooks() {}
}
