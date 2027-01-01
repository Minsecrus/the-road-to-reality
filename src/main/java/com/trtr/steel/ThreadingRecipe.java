package com.trtr.steel;

import java.util.ArrayList;
import java.util.List;

import com.trtr.component.Composition;
import com.trtr.component.Compositions;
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
 * 攻丝：丝锥板牙和几根铁管，车成丝扣管；和一根别家螺纹的丝扣管，另一头改车这种，成转接头；和一根好钢条，照着自己攻出一副新的。
 * 丝锥板牙留下，用一次钝一点。
 */
public class ThreadingRecipe extends CustomRecipe {
    /** 一副丝锥板牙车得了多少个活：手工攻丝几百口就钝，照用量压缩。 */
    public static final int USES = 128;

    public ThreadingRecipe(CraftingBookCategory category) {
        super(category);
    }

    private record Work(ItemStack taps, ItemStack piece, int count) {}

    @Nullable
    private static Work work(CraftingInput input) {
        ItemStack taps = ItemStack.EMPTY, piece = ItemStack.EMPTY;
        int count = 0;
        for (ItemStack stack : input.items()) {
            if (stack.isEmpty()) continue;
            if (stack.is(SteelModule.TAPS_AND_DIES.get())) {
                if (!taps.isEmpty()) return null;
                taps = stack;
            } else if (piece.isEmpty() || ItemStack.isSameItemSameComponents(piece, stack)) {
                piece = stack;
                count++;
            } else {
                return null;
            }
        }
        return taps.isEmpty() || piece.isEmpty() || make(taps, piece, count).isEmpty() ? null : new Work(taps, piece, count);
    }

    private static ItemStack make(ItemStack taps, ItemStack piece, int count) {
        List<Integer> own = Threading.threads(taps);
        if (piece.is(ForgeModule.IRON_PIPE.get())) {
            ItemStack pipes = new ItemStack(SteelModule.SCREWED_PIPE_ITEM.get(), count);
            if (piece.has(com.trtr.TRTRComponents.COMPOSITION.get())) pipes.set(com.trtr.TRTRComponents.COMPOSITION.get(), Composition.of(Compositions.of(piece)));
            return Threading.with(pipes, own);
        }
        if (piece.is(SteelModule.SCREWED_PIPE_ITEM.get()) && count == 1) {
            List<Integer> has = Threading.threads(piece);
            if (has.size() != 1 || own.isEmpty() || Threads.mate(has, own)) return ItemStack.EMPTY;
            List<Integer> both = new ArrayList<>(has);
            both.add(own.getFirst());
            both.sort(null);
            return Threading.with(piece.copyWithCount(1), both);
        }
        if (Workpieces.isBar(piece) && count == 1 && Workpieces.stock(piece).bars() == 1 && IronworksModule.cleanSteel(piece) && !own.isEmpty()) {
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
        return work == null ? ItemStack.EMPTY : make(work.taps(), work.piece(), work.count());
    }

    @Override
    public NonNullList<ItemStack> getRemainingItems(CraftingInput input) {
        NonNullList<ItemStack> left = NonNullList.withSize(input.size(), ItemStack.EMPTY);
        Work work = work(input);
        for (int i = 0; work != null && i < left.size(); i++) {
            ItemStack stack = input.getItem(i);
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
