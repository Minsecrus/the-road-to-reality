package com.trtr.forge;

import com.trtr.chem.IronProperties;
import com.trtr.chem.IronProperties.Temper;
import com.trtr.process.Carburising.Profile;
import com.trtr.process.Incandescence;
import net.minecraft.world.item.ItemStack;

/** 同一件物品按材质、按状态换贴图：客户端物品属性的取值（物品模型的 overrides 按它选）。不依赖客户端，好测试。 */
public final class ForgeLooks {
    /** trtr:steel：熟铁 0，泡钢 0.5，钢 1。界线与名字（{@link Workpieces#name}）相同。 */
    public static float steel(ItemStack stack) {
        Profile profile = Workpieces.carbon(stack);
        return profile.blister() ? 0.5F : profile.surface() >= IronProperties.STEEL_CARBON ? 1 : 0;
    }

    /** trtr:glow：烧到看得见红 1，没有 0。烫手而不发红的（320～800 K）和凉的一个样，真的铁也是这样烫人的。 */
    public static float glow(ItemStack piece, long gameTime) {
        return Incandescence.visible(Workpieces.temperature(piece, gameTime)) ? 1 : 0;
    }

    /** 工件染什么颜色，0xAARRGGBB：发红的按火色，淬过火又回过火的按回火色，别的不染。 */
    public static int tint(ItemStack piece, long gameTime) {
        double temperature = Workpieces.temperature(piece, gameTime);
        return 0xFF000000 | (Incandescence.visible(temperature) ? Incandescence.colour(temperature) : film(Workpieces.treatment(piece).temper()));
    }

    /** 回火色是钢面上那层氧化膜的干涉色，膜越厚颜色越往后走，凉了也不褪；重新烧红才没有。染在蓝灰的钢上看。 */
    private static int film(Temper temper) {
        return switch (temper) {
            case NONE -> 0xffffff;
            case PALE_YELLOW -> 0xffe69c;
            case BROWN -> 0xe09a50;
            case PURPLE -> 0xc07cb0;
            case BLUE -> 0x5c86e8;
            case GREY -> 0x9a9890;
        };
    }

    /** trtr:holding：空钳 0，夹着不发红的 0.5，夹着发红的 1。 */
    public static float holding(ItemStack tongs, long gameTime) {
        ItemStack piece = TongsItem.held(tongs);
        if (piece.isEmpty()) return 0;
        return glow(piece, gameTime) > 0 ? 1 : 0.5F;
    }

    private ForgeLooks() {}
}
