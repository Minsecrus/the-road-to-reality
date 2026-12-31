package com.trtr.arms;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import com.trtr.TRTRComponents;
import com.trtr.TRTRItems;
import com.trtr.chem.CopperAlloy;
import com.trtr.chem.IronProperties;
import com.trtr.component.Compositions;
import com.trtr.electric.ElectricModule;
import com.trtr.forge.ForgeComponents;
import com.trtr.forge.ForgeModule;
import com.trtr.forge.Workpieces;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.NonNullList;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.CraftingBookCategory;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.item.crafting.ShapedRecipe;
import net.minecraft.world.item.crafting.ShapedRecipePattern;

/**
 * 拼甲、拉甲丝（docs/047）：甲的好坏由最软的那一片说了算，成分、含碳、热处理、冷锻从那一片带到成品上，重量是各片之和。
 * 拉丝板留在格子里。
 */
public final class ArmsAssemblyRecipe extends ShapedRecipe {
    private final ItemStack output;

    public ArmsAssemblyRecipe(String group, CraftingBookCategory category, ShapedRecipePattern pattern, ItemStack output, boolean notify) {
        super(group, category, pattern, output, notify);
        this.output = output;
    }

    /** 决定成品好坏的料：锻件、甲丝、铜族甲片。铆钉不算。 */
    private static boolean isPart(ItemStack stack) {
        return Workpieces.isPiece(stack) && !stack.is(ForgeModule.IRON_NAILS.get()) || stack.is(TRTRItems.CastShape.PLATE.head());
    }

    private static double hardness(ItemStack part) {
        return Workpieces.isPiece(part) ? Workpieces.hardness(part) : CopperAlloy.hardness(Compositions.of(part), Compositions.workHardening(part));
    }

    @Override
    public ItemStack assemble(CraftingInput input, HolderLookup.Provider registries) {
        ItemStack made = super.assemble(input, registries);
        ItemStack softest = ItemStack.EMPTY;
        double mol = 0, wear = 0;
        int parts = 0;
        for (ItemStack stack : input.items()) {
            if (!isPart(stack)) continue;
            parts++;
            mol += Compositions.of(stack).totalMoles();
            wear += stack.getOrDefault(ForgeComponents.WEAR.get(), 0F);
            if (softest.isEmpty() || hardness(stack) < hardness(softest)) softest = stack;
        }
        if (parts == 0) return made;
        var metal = Compositions.of(softest);
        Workpieces.setComposition(made, metal.scaled(mol / metal.totalMoles() / made.getCount()));
        for (DataComponentType<?> type : new DataComponentType<?>[] {ForgeComponents.CARBON.get(), ForgeComponents.SLAG.get(), ForgeComponents.TREATMENT.get(),
                TRTRComponents.WORK_HARDENING.get(), DataComponents.ENCHANTMENTS}) copy(softest, made, type);
        if (made.is(ArmsModule.IRON_WIRE.get())) {
            // Drawn through eight or ten holes the wire is as hard as cold work makes it; steel above 0.3% carbon the model leaves as it is.
            made.remove(ForgeComponents.TREATMENT.get());
            Workpieces.setWorkHardening(made, Workpieces.carbon(made).surface() < IronProperties.STEEL_CARBON ? IronProperties.COLD_WORK_LIMIT : 0);
        }
        if (made.getItem() instanceof SuitItem suit) suit.settle(made);
        if (wear > 0 && made.isDamageableItem()) made.setDamageValue((int) (made.getMaxDamage() * Math.min(0.99, wear / parts)));
        return made;
    }

    private static <T> void copy(ItemStack from, ItemStack to, DataComponentType<T> type) {
        T value = from.get(type);
        if (value != null) to.set(type, value);
    }

    @Override
    public NonNullList<ItemStack> getRemainingItems(CraftingInput input) {
        NonNullList<ItemStack> left = super.getRemainingItems(input);
        for (int slot = 0; slot < input.size(); slot++) {
            if (input.getItem(slot).is(ElectricModule.DRAW_PLATE.get())) left.set(slot, input.getItem(slot).copyWithCount(1));
        }
        return left;
    }

    @Override
    public RecipeSerializer<?> getSerializer() {
        return ArmsModule.ASSEMBLY.get();
    }

    public static final class Serializer implements RecipeSerializer<ArmsAssemblyRecipe> {
        private static final MapCodec<ArmsAssemblyRecipe> CODEC = RecordCodecBuilder.mapCodec(instance -> instance.group(
                Codec.STRING.optionalFieldOf("group", "").forGetter(ShapedRecipe::getGroup),
                CraftingBookCategory.CODEC.fieldOf("category").orElse(CraftingBookCategory.EQUIPMENT).forGetter(ShapedRecipe::category),
                ShapedRecipePattern.MAP_CODEC.forGetter(recipe -> recipe.pattern),
                ItemStack.STRICT_CODEC.fieldOf("result").forGetter(recipe -> recipe.output),
                Codec.BOOL.optionalFieldOf("show_notification", true).forGetter(ShapedRecipe::showNotification)
        ).apply(instance, ArmsAssemblyRecipe::new));
        private static final StreamCodec<RegistryFriendlyByteBuf, ArmsAssemblyRecipe> STREAM_CODEC = StreamCodec.of((buffer, recipe) -> {
            buffer.writeUtf(recipe.getGroup());
            buffer.writeEnum(recipe.category());
            ShapedRecipePattern.STREAM_CODEC.encode(buffer, recipe.pattern);
            ItemStack.STREAM_CODEC.encode(buffer, recipe.output);
            buffer.writeBoolean(recipe.showNotification());
        }, buffer -> new ArmsAssemblyRecipe(buffer.readUtf(), buffer.readEnum(CraftingBookCategory.class),
                ShapedRecipePattern.STREAM_CODEC.decode(buffer), ItemStack.STREAM_CODEC.decode(buffer), buffer.readBoolean()));

        @Override public MapCodec<ArmsAssemblyRecipe> codec() { return CODEC; }
        @Override public StreamCodec<RegistryFriendlyByteBuf, ArmsAssemblyRecipe> streamCodec() { return STREAM_CODEC; }
    }
}
