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

    /** 这件粪、这件堆肥里的氮磷钾。没有这一项的粪（旧存档的、买来的）按 {@link PlantMatter#DUNG} 算，堆肥查表。 */
    public static final DeferredHolder<DataComponentType<?>, DataComponentType<Nutrients>> DUNG =
            TRTRComponents.COMPONENTS.registerComponentType("dung", builder -> builder.persistent(CODEC).networkSynchronized(
                    StreamCodec.composite(ByteBufCodecs.DOUBLE, Nutrients::n, ByteBufCodecs.DOUBLE, Nutrients::p, ByteBufCodecs.DOUBLE, Nutrients::k, Nutrients::new)));

    /** 一件 stack 里的。 */
    public static Nutrients of(ItemStack stack) {
        if (stack.isEmpty()) return Nutrients.NONE;
        if (stack.has(DUNG.get())) return stack.get(DUNG.get());
        if (stack.is(LifeModule.MANURE.get())) return PlantMatter.DUNG;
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
        return living ? new Dose(of(stack), 0, 0, 0) : SoilRules.dose(Compositions.of(stack));
    }

    /** 一块肉：二百克瘦肉，含氮 3.4%、磷 0.2%、钾 0.35%。生的熟的都是这么多，烤只赶走水。 */
    public static final Nutrients MEAT = Nutrients.ofMass(0.2, 3.4, 0.2, 0.35);
    private static final net.minecraft.tags.TagKey<net.minecraft.world.item.Item> COOKED_MEAT = net.minecraft.tags.TagKey.create(
            net.minecraft.core.registries.Registries.ITEM, net.minecraft.resources.ResourceLocation.fromNamespaceAndPath(com.trtr.TRTR.MODID, "cooked_meat"));

    static boolean isMeat(ItemStack stack) {
        return stack.is(LifeModule.RAW_MEAT) || stack.is(COOKED_MEAT);
    }

    /** 一点饱食度的别的食物里有多少，吃下去就排出来：一个面包五点，是一件小麦磨的面。 */
    private static final Nutrients PER_NUTRITION = new Nutrients(0.073, 0.0045, 0.0055);

    /** 一件食物吃下去以后排出来多少。 */
    public static Nutrients eaten(ItemStack food) {
        PlantMatter.Matter matter = matter(food);
        if (matter != null) return matter.nutrients();
        if (isMeat(food)) return MEAT;
        var eaten = food.get(net.minecraft.core.component.DataComponents.FOOD);
        return eaten == null ? Nutrients.NONE : PER_NUTRITION.times(eaten.nutrition());
    }

    /** 扔进堆肥桶的一件。没登记过的树叶、杂草按原版的沤成机会估它有多大：含氮一成、钾一成不到（千分之十、千分之七）的落叶。 */
    static Nutrients compostable(ItemStack stack) {
        Nutrients known = of(stack);
        return !known.isEmpty() ? known : Nutrients.ofMass(0.25 * net.minecraft.world.level.block.ComposterBlock.getValue(stack), 1, 0.1, 0.7);
    }

    /** 牲口在 holder 旁边吃了 meal：排出来的先攒在那里，够一件就落一件粪。 */
    public static void droppings(net.minecraft.world.level.block.entity.BlockEntity holder, ItemStack meal) {
        if (!(holder.getLevel() instanceof net.minecraft.server.level.ServerLevel level)) return;
        net.minecraft.nbt.CompoundTag kept = holder.getPersistentData().getCompound("trtrDung");
        Nutrients pool = new Nutrients(kept.getDouble("n"), kept.getDouble("p"), kept.getDouble("k")).plus(of(meal));
        int count = PlantMatter.dungItems(pool);
        if (count > 0) {
            Nutrients each = PlantMatter.dungEach(pool);
            pool = pool.minus(each.times(count)).positive();
            net.minecraft.world.level.block.Block.popResource(level, holder.getBlockPos(), dung(each, count));
        }
        kept.putDouble("n", pool.n());
        kept.putDouble("p", pool.p());
        kept.putDouble("k", pool.k());
        holder.getPersistentData().put("trtrDung", kept);
        holder.setChanged();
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
