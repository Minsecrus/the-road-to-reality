package com.trtr.electric;

import java.util.ArrayList;
import java.util.List;

import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import com.trtr.TRTR;
import com.trtr.TRTRItems;
import com.trtr.chem.AlloySteel;
import com.trtr.chem.Heat;
import com.trtr.chem.Mixture;
import com.trtr.component.Composition;
import com.trtr.component.Compositions;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.NonNullList;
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
 * 发电机、电动机的有序合成：配方里的瓷瓶导线就是绕组，它们的金属记在成品上（docs/017 电阻率）。
 * 铁芯位置收铁锭，也收铁板和钢板：含硅 3% 的钢板就是硅钢片，铁损减半；几块不一样的按平均算。
 * 配方里已经有一台同样的机器时是重绕：机器的别的组件（铁芯也在内）照旧，只换绕组，旧线当碎铜还回来。
 */
public class WoundMachineRecipe extends ShapedRecipe {
    public static final TagKey<Item> CORE = TRTRItems.ITEMS.createTagKey(ResourceLocation.fromNamespaceAndPath(TRTR.MODID, "machine_core"));

    private final ItemStack output;

    public WoundMachineRecipe(CraftingBookCategory category, ShapedRecipePattern pattern, ItemStack output) {
        super("", category, pattern, output);
        this.output = output;
    }

    @Override
    public ItemStack assemble(CraftingInput input, HolderLookup.Provider registries) {
        ItemStack machine = super.assemble(input, registries);
        Mixture winding = Mixture.empty(Heat.AMBIENT_K);
        double core = 0;
        boolean rewound = false;
        int cores = 0;
        List<ItemStack> wires = new ArrayList<>();
        for (ItemStack stack : input.items()) {
            if (stack.is(ElectricModule.OVERHEAD_WIRE.asItem())) {
                wires.add(stack.copyWithCount(1));
                for (var part : Compositions.of(stack).asMap().entrySet()) winding = winding.plus(part.getKey(), part.getValue());
            } else if (stack.is(output.getItem())) {
                machine = stack.copyWithCount(1);
                rewound = true;
            } else if (stack.is(CORE)) {
                core += AlloySteel.coreLossFactor(Compositions.of(stack));
                cores++;
            }
        }
        if (!winding.isEmpty()) machine.set(ElectricModule.WINDING.get(), Composition.of(winding));
        if (cores > 0 && Math.abs(core / cores - 1) > 1e-6) machine.set(ElectricModule.CORE_LOSS.get(), core / cores);
        machine.remove(ElectricModule.INSULATION_STATE.get()); // fresh wire, fresh cotton and varnish
        if (rewound) com.trtr.fit.Assembly.replace(machine, stack -> stack.is(ElectricModule.OVERHEAD_WIRE.asItem()), wires);
        return machine;
    }

    /** 重绕拆下来的旧线：绕过一次、漆皮都剥了，当碎铜回炉。 */
    @Override
    public NonNullList<ItemStack> getRemainingItems(CraftingInput input) {
        NonNullList<ItemStack> left = super.getRemainingItems(input);
        for (ItemStack stack : input.items()) {
            Composition old = stack.is(output.getItem()) ? stack.get(ElectricModule.WINDING.get()) : null;
            if (old == null || old.isEmpty()) continue;
            for (int slot = 0; slot < input.size(); slot++) {
                if (!input.getItem(slot).is(ElectricModule.OVERHEAD_WIRE.asItem())) continue;
                left.set(slot, com.trtr.ironworks.IronworksModule.chips(old.toMixture()));
                return left;
            }
        }
        return left;
    }

    @Override
    public RecipeSerializer<?> getSerializer() {
        return ElectricModule.WOUND_MACHINE.get();
    }

    public static class Serializer implements RecipeSerializer<WoundMachineRecipe> {
        private static final MapCodec<WoundMachineRecipe> CODEC = RecordCodecBuilder.mapCodec(instance -> instance.group(
                CraftingBookCategory.CODEC.fieldOf("category").orElse(CraftingBookCategory.MISC).forGetter(ShapedRecipe::category),
                ShapedRecipePattern.MAP_CODEC.forGetter(recipe -> recipe.pattern),
                ItemStack.STRICT_CODEC.fieldOf("result").forGetter(recipe -> recipe.output)
        ).apply(instance, WoundMachineRecipe::new));
        private static final StreamCodec<RegistryFriendlyByteBuf, WoundMachineRecipe> STREAM_CODEC = StreamCodec.of(
                (buffer, recipe) -> {
                    buffer.writeEnum(recipe.category());
                    ShapedRecipePattern.STREAM_CODEC.encode(buffer, recipe.pattern);
                    ItemStack.STREAM_CODEC.encode(buffer, recipe.output);
                },
                buffer -> new WoundMachineRecipe(buffer.readEnum(CraftingBookCategory.class),
                        ShapedRecipePattern.STREAM_CODEC.decode(buffer), ItemStack.STREAM_CODEC.decode(buffer)));

        @Override public MapCodec<WoundMachineRecipe> codec() { return CODEC; }
        @Override public StreamCodec<RegistryFriendlyByteBuf, WoundMachineRecipe> streamCodec() { return STREAM_CODEC; }
    }
}
