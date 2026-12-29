package com.trtr.dressing;

import com.trtr.TRTRItems;
import com.trtr.chem.Mixture;
import com.trtr.component.Composition;
import com.trtr.component.Compositions;
import com.trtr.item.HammerItem;
import com.trtr.process.Dressing;
import com.trtr.process.GrainSize;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ItemLike;

/** 矿料物品 ↔ 选矿规则：粒度组件、哪些物品算矿块和矿料、产物怎么变回物品。 */
public final class Grains {
    /** 粒度；没有标记的按粗粒。 */
    public static GrainSize of(ItemStack stack) {
        return stack.getOrDefault(DressingModule.GRAIN.get(), GrainSize.COARSE);
    }

    /** 标上粒度。粗粒不写组件，这样和石锤敲出来的碎矿是同一种物品，可以堆叠。 */
    public static ItemStack set(ItemStack stack, GrainSize grain) {
        if (grain == GrainSize.COARSE) {
            stack.remove(DressingModule.GRAIN.get());
        } else {
            stack.set(DressingModule.GRAIN.get(), grain);
        }
        return stack;
    }

    /** 整块矿：手选和粗碎的对象。别的模块把自己的矿块加进物品标签 trtr:ore_chunks 即可。 */
    public static boolean isChunk(ItemStack stack) {
        return !stack.isEmpty() && (HammerItem.isOreChunk(stack) || stack.is(DressingModule.ORE_CHUNKS));
    }

    /** 碎过的矿料：碎矿、精矿、尾矿。 */
    public static boolean isMaterial(ItemStack stack) {
        return stack.is(TRTRItems.CRUSHED_ORE.get()) || stack.is(TRTRItems.ORE_CONCENTRATE.get())
                || stack.is(DressingModule.TAILINGS.get());
    }

    public static boolean isTailings(ItemStack stack) {
        return stack.is(DressingModule.TAILINGS.get());
    }

    public static boolean handPicked(ItemStack stack) {
        return stack.getOrDefault(DressingModule.HAND_PICKED.get(), false);
    }

    /** 把一件矿料读成规则里的给料。 */
    public static Dressing.Feed feed(ItemStack stack) {
        return new Dressing.Feed(Compositions.of(stack), of(stack), isTailings(stack));
    }

    /** 一份产物；成分少到取整后为空时返回空物品（这份料等于没有）。 */
    public static ItemStack product(ItemLike item, Mixture mixture, GrainSize grain) {
        Composition composition = Composition.of(mixture);
        if (composition.isEmpty()) {
            return ItemStack.EMPTY;
        }
        ItemStack stack = new ItemStack(item);
        stack.set(com.trtr.TRTRComponents.COMPOSITION.get(), composition);
        return set(stack, grain);
    }

    public static ItemStack concentrate(Mixture mixture, GrainSize grain) {
        return product(TRTRItems.ORE_CONCENTRATE.get(), mixture, grain);
    }

    public static ItemStack tailings(Mixture mixture, GrainSize grain) {
        return product(DressingModule.TAILINGS.get(), mixture, grain);
    }

    /**
     * 把一件矿块或矿料碎到 target 粒度：矿块变碎矿，矿料保持原来的物品；成分不变。
     * 已经一样细或更细的返回空（不用再碎）。
     */
    public static ItemStack crushed(ItemStack input, GrainSize target) {
        if (isChunk(input)) {
            return set(Compositions.with(TRTRItems.CRUSHED_ORE.get(), Compositions.of(input)), target);
        }
        if (!isMaterial(input) || of(input).atOrFinerThan(target)) {
            return ItemStack.EMPTY;
        }
        return set(input.copyWithCount(1), target);
    }

    private Grains() {}
}
