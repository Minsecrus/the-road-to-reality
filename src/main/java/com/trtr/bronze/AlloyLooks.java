package com.trtr.bronze;

import com.trtr.TRTRComponents;
import com.trtr.chem.CopperAlloy;
import com.trtr.component.Compositions;
import net.minecraft.world.item.ItemStack;

/** 铜族工具按合金换贴图：客户端物品属性 trtr:alloy 的取值。不依赖客户端，好测试。 */
public final class AlloyLooks {
    public static final float COPPER = 0, ARSENICAL = 0.25F, BRONZE = 0.5F, WHITE_BRONZE = 0.75F;

    /** 成色按 {@link CopperAlloy#appearance}：含砷的银灰，青铜金黄，高锡的泛白。硫、铁的缺陷看不出颜色。 */
    public static float alloy(ItemStack stack) {
        if (!stack.has(TRTRComponents.COMPOSITION.get())) return COPPER;
        return switch (CopperAlloy.appearance(Compositions.of(stack))) {
            case "arsenical" -> ARSENICAL;
            case "bronze_low", "bronze_golden" -> BRONZE;
            case "bronze_pale", "bronze_white" -> WHITE_BRONZE;
            default -> CopperAlloy.isBronze(Compositions.of(stack)) ? BRONZE : COPPER;
        };
    }

    private AlloyLooks() {}
}
