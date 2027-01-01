package com.trtr.integration;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.function.Function;
import java.util.function.Supplier;

import com.google.common.cache.Cache;
import com.google.common.cache.CacheBuilder;
import com.trtr.TRTRComponents;
import com.trtr.TRTRItems;
import com.trtr.chem.Mixture;
import com.trtr.component.Composition;
import com.trtr.component.Compositions;
import com.trtr.forge.CarburisingBoxItem;
import com.trtr.forge.ForgeComponents;
import com.trtr.process.OreLooks;
import com.trtr.process.SlagLooks;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

/**
 * 从物品贴图上读出状态（docs/022 物体如何表现状态）：物品模型属性的取值，和分层贴图每一层的颜色。
 * 背包、地上、展示框用的是同一个模型，所以处处一致。只给档位，不给数。
 * 不依赖客户端；登记在 {@code client.ProductClient}，模型由 scripts/generate_x_zz_looks_data.py 写，贴图由 scripts/paint_state_textures.py 画。
 */
public final class ItemLooks {
    /** 物品的第几层染什么颜色，0xRRGGBB。 */
    public interface LayerTint {
        int of(ItemStack stack, int layer);
    }

    private static final int PLAIN = 0xffffff;

    private static final Function<ItemStack, OreLooks.Look> ORE = remembered(ore -> OreLooks.of(ore, false));
    private static final Function<ItemStack, OreLooks.Look> CONCENTRATE = remembered(ore -> OreLooks.of(ore, true));
    private static final Function<ItemStack, SlagLooks.Look> SLAG = remembered(SlagLooks::of);

    /** 第 0 层脉石、第 1 层矿物；渣的第 0 层渣体、第 1 层夹着的颗粒。描边在最后一层，不染。 */
    private static final Map<Supplier<? extends Item>, LayerTint> LAYERS = new LinkedHashMap<>();

    static {
        LAYERS.put(TRTRItems.CRUSHED_ORE, (stack, layer) -> ore(ORE.apply(stack), layer));
        LAYERS.put(TRTRItems.ORE_CONCENTRATE, (stack, layer) -> ore(CONCENTRATE.apply(stack), layer));
        LAYERS.put(TRTRItems.SLAG, (stack, layer) -> {
            SlagLooks.Look look = SLAG.apply(stack);
            return layer == 0 ? look.body() : layer == 1 ? look.specks() : PLAIN;
        });
    }

    private static int ore(OreLooks.Look look, int layer) {
        return layer == 0 ? look.gangue() : layer == 1 ? look.mineral() : PLAIN;
    }

    public static Map<Supplier<? extends Item>, LayerTint> layers() {
        return LAYERS;
    }

    /** trtr:grade：贫 0，中 0.5，富 1。 */
    public static float grade(ItemStack stack) {
        return (stack.is(TRTRItems.ORE_CONCENTRATE.get()) ? CONCENTRATE : ORE).apply(stack).grade().ordinal() / 2F;
    }

    /** trtr:slag：{@link SlagLooks.Kind} 的序号 / 4。 */
    public static float slag(ItemStack stack) {
        return SLAG.apply(stack).kind().ordinal() / 4F;
    }

    /** trtr:wear：寿命用掉不到三分之一 0，三分之一以上 0.5（钝了、起了裂纹），三分之二以上 1（崩了口）。拆下来的旧工具头照它记着的磨损算。 */
    public static float wear(ItemStack stack) {
        float used = stack.isDamageableItem() ? (float) stack.getDamageValue() / stack.getMaxDamage()
                : stack.getOrDefault(ForgeComponents.WEAR.get(), 0F);
        return used >= 2 / 3F ? 1 : used >= 1 / 3F ? 0.5F : 0;
    }

    /** trtr:leaked：渗碳盒的泥封烧裂了没有。 */
    public static float leaked(ItemStack box) {
        return CarburisingBoxItem.state(box).leaked() > 0 ? 1 : 0;
    }

    /**
     * 物品着色器对贴图上的每个面各问一次，一格物品一帧就是上百次，所以同一份成分只算一回。
     * 成分组件不可变，按对象认就够（weakKeys），物品没了记录也跟着没。
     */
    private static <T> Function<ItemStack, T> remembered(Function<Mixture, T> rule) {
        Cache<Composition, T> seen = CacheBuilder.newBuilder().weakKeys().build();
        return stack -> {
            Composition made = stack.get(TRTRComponents.COMPOSITION.get());
            if (made == null) return rule.apply(Compositions.of(stack));
            T known = seen.getIfPresent(made);
            if (known == null) {
                known = rule.apply(made.toMixture());
                seen.put(made, known);
            }
            return known;
        };
    }

    private ItemLooks() {}
}
