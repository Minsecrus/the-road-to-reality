package com.trtr.fluid;

import java.util.stream.Stream;

import com.mojang.serialization.MapCodec;
import com.trtr.TRTR;
import com.trtr.chem.Solution;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.neoforged.neoforge.common.crafting.ICustomIngredient;
import net.neoforged.neoforge.common.crafting.IngredientType;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.registries.NeoForgeRegistries;

/**
 * "一桶清水"：原版水桶，或装着整桶淡水的木桶。原版桶没有配方（要铁的桶在这里做不出来），
 * 所以凡是按桶用水的地方都认木桶；合成里写成自定义原料 trtr:water_pail，合成后桶留在格子里。
 */
public final class WaterPails {
    public static final int BUCKET_MB = 1000;

    public static final DeferredRegister<IngredientType<?>> TYPES =
            DeferredRegister.create(NeoForgeRegistries.Keys.INGREDIENT_TYPES, TRTR.MODID);
    public static final DeferredHolder<IngredientType<?>, IngredientType<Pail>> PAIL =
            TYPES.register("water_pail", () -> new IngredientType<>(MapCodec.unit(Pail.INSTANCE)));

    public static boolean isWooden(ItemStack stack) {
        return stack.is(WoodenBucket.item());
    }

    /** 装着整桶清水。海水、碱液和没装满的都不算。 */
    public static boolean full(ItemStack stack) {
        if (stack.is(Items.WATER_BUCKET)) return true;
        if (!isWooden(stack)) return false;
        Solution content = FluidItems.content(stack);
        return content.solutes().isEmpty() && content.suspended().isEmpty() && content.waterMb() >= BUCKET_MB - 1;
    }

    /** 倒空以后手里剩下的那只桶。 */
    public static ItemStack emptied(ItemStack stack) {
        return isWooden(stack) ? new ItemStack(stack.getItem()) : new ItemStack(Items.BUCKET);
    }

    /** 能提着去接一桶的空桶。 */
    public static boolean empty(ItemStack stack) {
        return stack.is(Items.BUCKET) || (isWooden(stack) && FluidItems.content(stack).isEmpty());
    }

    public static ItemStack filled(ItemStack stack) {
        if (!isWooden(stack)) return new ItemStack(Items.WATER_BUCKET);
        ItemStack pail = new ItemStack(stack.getItem());
        FluidItems.setContent(pail, Solution.water(BUCKET_MB));
        return pail;
    }

    /** 从井里、河里打上来的一桶：木桶装得下任何水，铁桶只装整桶的清水，别的水它照清水算。 */
    public static ItemStack filled(ItemStack stack, Solution water) {
        if (!isWooden(stack)) return new ItemStack(Items.WATER_BUCKET);
        ItemStack pail = new ItemStack(stack.getItem());
        FluidItems.setContent(pail, water);
        return pail;
    }

    public static ItemStack emptyWooden() {
        return new ItemStack(WoodenBucket.item());
    }

    /** 一只装满清水的木桶。 */
    public static ItemStack fullWooden() {
        return filled(new ItemStack(WoodenBucket.item()));
    }

    public enum Pail implements ICustomIngredient {
        INSTANCE;

        @Override
        public boolean test(ItemStack stack) {
            return full(stack);
        }

        @Override
        public Stream<ItemStack> getItems() {
            return Stream.of(fullWooden(), new ItemStack(Items.WATER_BUCKET));
        }

        @Override
        public boolean isSimple() {
            return false;
        }

        @Override
        public IngredientType<?> getType() {
            return PAIL.get();
        }
    }

    private static final class WoodenBucket {
        private static net.minecraft.world.item.Item wooden;

        static net.minecraft.world.item.Item item() {
            if (wooden == null) wooden = BuiltInRegistries.ITEM.get(ResourceLocation.fromNamespaceAndPath(TRTR.MODID, "wooden_bucket"));
            return wooden;
        }
    }

    private WaterPails() {}
}
