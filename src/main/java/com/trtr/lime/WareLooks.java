package com.trtr.lime;

import com.trtr.chem.Mixture;
import com.trtr.process.GlassRules;
import com.trtr.process.LimeRules;
import net.minecraft.world.item.ItemStack;

/** 陶缸按釉、玻璃器按玻璃颜色、吹管按有没有料换贴图：客户端物品属性的取值。不依赖客户端，好测试。 */
public final class WareLooks {
    /** trtr:glaze：没上釉 0，灰釉 0.25，铅釉 0.5，盐釉 0.75；烧成以后开了片加 0.05，剥了釉加 0.1。 */
    public static float glaze(ItemStack stack) {
        LimeRules.Glaze glaze = LimeModule.glazeOf(stack);
        if (glaze == null) return 0;
        return 0.25F * (glaze.ordinal() + 1) + (stack.is(LimeModule.CROCK.get()) ? 0.05F * com.trtr.clay.Glazing.fit(stack).ordinal() : 0);
    }

    /** trtr:glass_color：淡绿（也是不带成分时的样子）0，无色 0.5，绿 1。 */
    public static float glassColor(ItemStack stack) {
        Mixture glass = Glassware.glassOf(stack);
        if (glass == null) return 0;
        GlassRules.GlassColor color = GlassRules.color(glass);
        return color == GlassRules.GlassColor.CLEAR ? 0.5F : color == GlassRules.GlassColor.GREEN ? 1 : 0;
    }

    /** trtr:gather：空吹管 0，挑着料 1。 */
    public static float gather(ItemStack stack) {
        return BlowpipeItem.hasGather(stack) ? 1 : 0;
    }

    private WareLooks() {}
}
