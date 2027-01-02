package com.trtr.steel;

import java.util.ArrayList;
import java.util.List;

import com.trtr.component.Composition;
import com.trtr.component.Compositions;
import com.trtr.fluid.FluidModule;
import com.trtr.forge.ForgeModule;
import com.trtr.forge.Workpieces;
import com.trtr.ironworks.IronworksModule;
import com.trtr.process.Threads;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.NonNullList;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.CraftingBookCategory;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.CustomRecipe;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.level.Level;
import org.jetbrains.annotations.Nullable;

/**
 * 攻丝：丝锥板牙和几根铁管，车成丝扣管；再放一根气管当样子，就截短了车成气管；和没车过的气管、阀门，给它车上；
 * 和一根别家螺纹的，另一头改车这种，成转接头；和一根好钢条，照着自己攻出一副新的。
 * 丝锥板牙留下，用一次钝一点。
 */
public class ThreadingRecipe extends CustomRecipe {
    /** 一副丝锥板牙车得了多少个活：手工攻丝几百口就钝，照用量压缩。 */
    public static final int USES = 128;

    public ThreadingRecipe(CraftingBookCategory category) {
        super(category);
    }

    /** 一根铁管截成几节气管：管壁薄，比铸的省一小半铁。 */
    private static final int GAS_PIPES = 3;

    /** sample 是当样子的那根气管，用完还给人。 */
    private record Work(ItemStack taps, ItemStack piece, int count, ItemStack sample) {
        ItemStack made() {
            return sample.isEmpty() ? make(taps, piece, count)
                    : Threading.with(new ItemStack(FluidModule.GAS_PIPE.get(), count * GAS_PIPES), Threading.threads(taps));
        }
    }

    @Nullable
    private static Work work(CraftingInput input) {
        ItemStack taps = ItemStack.EMPTY, piece = ItemStack.EMPTY, sample = ItemStack.EMPTY;
        int count = 0;
        boolean tubes = input.items().stream().anyMatch(stack -> stack.is(ForgeModule.IRON_PIPE.get()));
        for (ItemStack stack : input.items()) {
            if (stack.isEmpty()) continue;
            if (stack.is(SteelModule.TAPS_AND_DIES.get())) {
                if (!taps.isEmpty()) return null;
                taps = stack;
            } else if (tubes && sample.isEmpty() && stack.is(FluidModule.GAS_PIPE.get().asItem())) {
                sample = stack;
            } else if (piece.isEmpty() || ItemStack.isSameItemSameComponents(piece, stack)) {
                piece = stack;
                count++;
            } else {
                return null;
            }
        }
        if (taps.isEmpty() || piece.isEmpty() || Threading.threads(taps).isEmpty()) return null;
        Work work = new Work(taps, piece, count, sample);
        return work.made().isEmpty() ? null : work;
    }

    /** 接口车得了螺纹的管件。 */
    private static boolean fitting(ItemStack stack) {
        return stack.is(SteelModule.SCREWED_PIPE_ITEM.get()) || stack.is(FluidModule.GAS_PIPE.get().asItem()) || stack.is(FluidModule.VALVE.get().asItem())
                || stack.is(FluidModule.REDSTONE_VALVE.get().asItem());
    }

    private static ItemStack make(ItemStack taps, ItemStack piece, int count) {
        List<Integer> own = Threading.threads(taps);
        if (piece.is(ForgeModule.IRON_PIPE.get())) {
            ItemStack pipes = new ItemStack(SteelModule.SCREWED_PIPE_ITEM.get(), count);
            if (piece.has(com.trtr.TRTRComponents.COMPOSITION.get())) pipes.set(com.trtr.TRTRComponents.COMPOSITION.get(), Composition.of(Compositions.of(piece)));
            return Threading.with(pipes, own);
        }
        if (fitting(piece)) {
            List<Integer> has = Threading.threads(piece);
            if (has.isEmpty()) return Threading.with(piece.copyWithCount(count), own);
            if (count != 1 || has.size() != 1 || Threads.mate(has, own)) return ItemStack.EMPTY;
            List<Integer> both = new ArrayList<>(has);
            both.add(own.getFirst());
            both.sort(null);
            return Threading.with(piece.copyWithCount(1), both);
        }
        if (Workpieces.isBar(piece) && count == 1 && Workpieces.stock(piece).bars() == 1 && IronworksModule.cleanSteel(piece)) {
            ItemStack copy = Compositions.with(SteelModule.TAPS_AND_DIES.get(), Compositions.of(piece));
            return Threading.with(copy, List.of(Threads.copied(own.getFirst(), 0)));
        }
        return ItemStack.EMPTY;
    }

    @Override
    public boolean matches(CraftingInput input, Level level) {
        return work(input) != null;
    }

    @Override
    public ItemStack assemble(CraftingInput input, HolderLookup.Provider registries) {
        Work work = work(input);
        return work == null ? ItemStack.EMPTY : work.made();
    }

    @Override
    public NonNullList<ItemStack> getRemainingItems(CraftingInput input) {
        NonNullList<ItemStack> left = NonNullList.withSize(input.size(), ItemStack.EMPTY);
        Work work = work(input);
        for (int i = 0; work != null && i < left.size(); i++) {
            ItemStack stack = input.getItem(i);
            if (!work.sample().isEmpty() && stack == work.sample()) left.set(i, stack.copyWithCount(1));
            if (!stack.is(SteelModule.TAPS_AND_DIES.get())) continue;
            ItemStack worn = stack.copyWithCount(1);
            worn.setDamageValue(worn.getDamageValue() + work.count());
            if (worn.getDamageValue() < worn.getMaxDamage()) left.set(i, worn);
        }
        return left;
    }

    @Override
    public boolean canCraftInDimensions(int width, int height) {
        return width * height >= 2;
    }

    @Override
    public RecipeSerializer<?> getSerializer() {
        return SteelModule.THREADING.get();
    }
}
