package com.trtr.electric;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import com.trtr.TRTR;
import com.trtr.TRTRItems;
import com.trtr.chem.AlloySteel;
import com.trtr.component.Compositions;
import net.minecraft.core.HolderLookup;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.CraftingBookCategory;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.item.crafting.ShapedRecipe;
import net.minecraft.world.item.crafting.ShapedRecipePattern;

/**
 * 绕制电机（发电机、电动机）：铁芯和绕组用的是什么料，记在成品的 {@link MachineBuild} 里。
 * 铁芯位置收铁锭，也收铁板和钢板——含硅 3% 的钢板就是硅钢片，铁损减半；几块不一样的按平均算。
 */
public class WoundMachineRecipe extends ShapedRecipe {
    public static final TagKey<Item> CORE = TRTRItems.ITEMS.createTagKey(ResourceLocation.fromNamespaceAndPath(TRTR.MODID, "machine_core"));

    private final ItemStack output;

    public WoundMachineRecipe(String group, CraftingBookCategory category, ShapedRecipePattern pattern, ItemStack output, boolean showNotification) {
        super(group, category, pattern, output, showNotification);
        this.output = output;
    }

    static MachineBuild build(CraftingInput input) {
        double core = 0;
        int cores = 0;
        for (ItemStack stack : input.items()) {
            if (stack.is(CORE)) {
                core += AlloySteel.coreLossFactor(Compositions.of(stack));
                cores++;
            }
        }
        return new MachineBuild(1, cores == 0 ? 1 : core / cores);
    }

    @Override
    public ItemStack assemble(CraftingInput input, HolderLookup.Provider registries) {
        ItemStack machine = super.assemble(input, registries);
        machine.set(ElectricModule.BUILD.get(), build(input));
        return machine;
    }

    @Override
    public RecipeSerializer<?> getSerializer() {
        return ElectricModule.WOUND_MACHINE.get();
    }

    public static class Serializer implements RecipeSerializer<WoundMachineRecipe> {
        public static final MapCodec<WoundMachineRecipe> CODEC = RecordCodecBuilder.mapCodec(instance -> instance.group(
                Codec.STRING.optionalFieldOf("group", "").forGetter(ShapedRecipe::getGroup),
                CraftingBookCategory.CODEC.fieldOf("category").orElse(CraftingBookCategory.MISC).forGetter(ShapedRecipe::category),
                ShapedRecipePattern.MAP_CODEC.forGetter(recipe -> recipe.pattern),
                ItemStack.STRICT_CODEC.fieldOf("result").forGetter(recipe -> recipe.output),
                Codec.BOOL.optionalFieldOf("show_notification", true).forGetter(ShapedRecipe::showNotification)
        ).apply(instance, WoundMachineRecipe::new));
        public static final StreamCodec<RegistryFriendlyByteBuf, WoundMachineRecipe> STREAM_CODEC = StreamCodec.of(
                (buffer, recipe) -> {
                    buffer.writeUtf(recipe.getGroup());
                    buffer.writeEnum(recipe.category());
                    ShapedRecipePattern.STREAM_CODEC.encode(buffer, recipe.pattern);
                    ItemStack.STREAM_CODEC.encode(buffer, recipe.output);
                    buffer.writeBoolean(recipe.showNotification());
                },
                buffer -> new WoundMachineRecipe(buffer.readUtf(), buffer.readEnum(CraftingBookCategory.class),
                        ShapedRecipePattern.STREAM_CODEC.decode(buffer), ItemStack.STREAM_CODEC.decode(buffer), buffer.readBoolean()));

        @Override public MapCodec<WoundMachineRecipe> codec() { return CODEC; }
        @Override public StreamCodec<RegistryFriendlyByteBuf, WoundMachineRecipe> streamCodec() { return STREAM_CODEC; }
    }
}
