package com.trtr.life;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import com.trtr.TRTRComponents;
import com.trtr.component.Compositions;
import com.trtr.component.Weights;
import com.trtr.process.Nutrients;
import com.trtr.process.PlantMatter;
import com.trtr.process.SoilRules;
import com.trtr.process.SoilRules.Dose;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.registries.DeferredHolder;

/**
 * 一件东西里有多少氮磷钾：地里、仓里、圈里、硝田里都问这里（docs/020、docs/057 “土地与生命”）。
 * 粪自己带着吃进去的那些；庄稼、种子、草料查 {@link PlantMatter}；化肥、灰、石灰照化学成分数原子。
 */
public final class PlantFood {
    private static final Codec<Nutrients> CODEC = RecordCodecBuilder.create(instance -> instance.group(
            Codec.DOUBLE.fieldOf("n").forGetter(Nutrients::n), Codec.DOUBLE.fieldOf("p").forGetter(Nutrients::p),
            Codec.DOUBLE.fieldOf("k").forGetter(Nutrients::k)).apply(instance, Nutrients::new));

    /** 这件粪里的氮磷钾。旧存档的粪没有这一项，按 {@link PlantMatter#DUNG} 算。 */
    public static final DeferredHolder<DataComponentType<?>, DataComponentType<Nutrients>> DUNG =
            TRTRComponents.COMPONENTS.registerComponentType("dung", builder -> builder.persistent(CODEC).networkSynchronized(
                    StreamCodec.composite(ByteBufCodecs.DOUBLE, Nutrients::n, ByteBufCodecs.DOUBLE, Nutrients::p, ByteBufCodecs.DOUBLE, Nutrients::k, Nutrients::new)));

    /** 一件 stack 里的。 */
    public static Nutrients of(ItemStack stack) {
        if (stack.isEmpty()) return Nutrients.NONE;
        if (stack.is(LifeModule.MANURE.get())) return stack.getOrDefault(DUNG.get(), PlantMatter.DUNG);
        PlantMatter.Matter matter = matter(stack);
        return matter != null ? matter.nutrients() : Nutrients.of(Compositions.of(stack));
    }

    /** 整叠一共有的。 */
    public static Nutrients ofAll(Iterable<ItemStack> stacks) {
        Nutrients sum = Nutrients.NONE;
        for (ItemStack stack : stacks) sum = sum.plus(of(stack).times(stack.getCount()));
        return sum;
    }

    /** 一件撒在地里相当于施了什么；能不能当肥料看 {@link Soils#isFertilizer}。 */
    public static Dose dose(ItemStack stack) {
        boolean living = stack.is(LifeModule.MANURE.get()) || matter(stack) != null;
        return living ? new Dose(of(stack), 0, 0) : SoilRules.dose(Compositions.of(stack));
    }

    public static PlantMatter.Matter matter(ItemStack stack) {
        return PlantMatter.of(BuiltInRegistries.ITEM.getKey(stack.getItem()).toString());
    }

    /** 攒下的 pool 起出 count 件粪。 */
    public static ItemStack dung(Nutrients each, int count) {
        ItemStack stack = new ItemStack(LifeModule.MANURE.get(), count);
        if (!each.equals(PlantMatter.DUNG)) stack.set(DUNG.get(), each);
        return stack;
    }

    static void init() {
        Weights.register(stack -> {
            if (stack.is(LifeModule.MANURE.get())) return PlantMatter.DUNG_KG;
            PlantMatter.Matter matter = matter(stack);
            return matter == null ? null : matter.kg();
        });
    }

    private PlantFood() {}
}
