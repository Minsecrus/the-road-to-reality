package com.trtr.fit;

import java.util.ArrayList;
import java.util.List;

import com.trtr.TRTR;
import com.trtr.TRTRComponents;
import com.trtr.component.Compositions;
import com.trtr.fit.Parts.Feature;
import com.trtr.forge.ForgeComponents;
import com.trtr.knowledge.KnowledgeModule;
import com.trtr.power.MechBlock;
import com.trtr.process.Fits;
import com.trtr.process.Size;
import net.minecraft.core.component.DataComponentMap;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemContainerContents;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import org.jetbrains.annotations.Nullable;

/**
 * 机器是用哪些零件拼的（组件 {@code trtr:built_of}）。拼的时候记下每一件，连着它的成分和尺寸：机器的重量、漏不漏、转得顺不顺
 * 都从这里算，拆开还是那几件，回炉对得上账。没有记录的（旧存档的）照配方里的标准料算，当作配好的。
 */
public final class Assembly {
    /** 拼机器时记下用料（mixin.AssembledRecipeMixin 在有序、无序合成出成品时调用）。方块、有方块实体、一次出一台的才算机器。 */
    public static void record(ItemStack made, CraftingInput input) {
        if (made.getCount() != 1 || !(made.getItem() instanceof BlockItem block) || !(block.getBlock() instanceof EntityBlock)
                || made.has(FitModule.BUILT_OF.get()) || !BuiltInRegistries.ITEM.getKey(made.getItem()).getNamespace().equals(TRTR.MODID)
                || !Compositions.of(made).isEmpty()) return;
        List<ItemStack> parts = new ArrayList<>();
        boolean known = false;
        for (ItemStack used : input.items()) {
            if (used.isEmpty()) continue;
            known |= used.has(TRTRComponents.COMPOSITION.get()) || Parts.feature(used) != null;
            ItemStack left = used.getCraftingRemainingItem();
            if (!left.isEmpty()) continue; // a bucket, a hammer: it goes back to the builder
            ItemStack part = used.copyWithCount(1);
            part.remove(ForgeComponents.TEMPERATURE.get());
            part.remove(KnowledgeModule.SAMPLED.get());
            part.remove(KnowledgeModule.ASSAY.get());
            gather(parts, part);
        }
        if (known) made.set(FitModule.BUILT_OF.get(), ItemContainerContents.fromItems(parts));
    }

    private static void gather(List<ItemStack> parts, ItemStack part) {
        for (ItemStack there : parts) {
            if (ItemStack.isSameItemSameComponents(there, part) && there.getCount() + part.getCount() <= there.getMaxStackSize()) {
                there.grow(part.getCount());
                return;
            }
        }
        parts.add(part);
    }

    /** 机器还是那台，里面 old 认得的零件换成 fresh：重绕线圈。没有记录的不动。 */
    public static void replace(ItemStack machine, java.util.function.Predicate<ItemStack> old, List<ItemStack> fresh) {
        List<ItemStack> parts = new ArrayList<>(parts(machine));
        if (parts.isEmpty()) return;
        parts.removeIf(old);
        fresh.forEach(part -> gather(parts, part));
        machine.set(FitModule.BUILT_OF.get(), ItemContainerContents.fromItems(parts));
    }

    public static List<ItemStack> parts(@Nullable ItemContainerContents built) {
        return built == null ? List.of() : built.nonEmptyStream().map(ItemStack::copy).toList();
    }

    public static List<ItemStack> parts(ItemStack machine) {
        return parts(machine.get(FitModule.BUILT_OF.get()));
    }

    public static List<ItemStack> parts(BlockEntity machine) {
        return parts(machine.components().get(FitModule.BUILT_OF.get()));
    }

    /** 换掉记录：换了轴瓦、重绕了线圈。 */
    public static void rebuild(BlockEntity machine, List<ItemStack> parts) {
        machine.setComponents(DataComponentMap.builder().addAll(machine.components())
                .set(FitModule.BUILT_OF.get(), ItemContainerContents.fromItems(parts)).build());
        machine.setChanged();
    }

    // ---- 配合

    @Nullable
    private static ItemStack first(List<ItemStack> parts, Feature feature) {
        for (ItemStack part : parts) if (Parts.feature(part) == feature) return part;
        return null;
    }

    private static int worst(List<ItemStack> parts, Feature feature) {
        int form = 0;
        for (ItemStack part : parts) if (Parts.feature(part) == feature) form = Math.max(form, Parts.size(part).form());
        return form;
    }

    /** 这些零件里没有要镗的气缸时返回 0：不漏。几只缸看最差的那只。 */
    public static double cylinder(List<ItemStack> parts) {
        return worst(parts, Feature.CYLINDER);
    }

    /** 轴在哪一件里转；没有返回 null。有轴瓦用轴瓦，没有就转在刨好的机架上。 */
    @Nullable
    static ItemStack seat(List<ItemStack> parts) {
        ItemStack bushing = first(parts, Feature.SEAT);
        return bushing != null ? bushing : first(parts, Feature.FRAME);
    }

    /** 轴瓦以外的零件带来的歪斜：机架不平的一半，齿轮不匀的四分之一（齿一推一松，轴跟着晃）。 */
    private static double shake(List<ItemStack> parts) {
        return (first(parts, Feature.SEAT) == null ? 0 : worst(parts, Feature.FRAME) / 2.0) + worst(parts, Feature.GEAR) / 4.0;
    }

    /** 刚拼好的时候轴和轴瓦配成什么样；这台机器没有要配的轴返回 null。 */
    @Nullable
    public static Fits.Running running(List<ItemStack> parts) {
        ItemStack journal = first(parts, Feature.JOURNAL), seat = seat(parts);
        if (journal == null && seat == null) return null;
        return Fits.running(journal == null ? null : Parts.size(journal), seat == null ? null : Parts.size(seat), shake(parts));
    }

    /** 轴瓦比纯铜耐磨几倍。 */
    public static double hardness(List<ItemStack> parts) {
        ItemStack seat = seat(parts);
        return seat == null ? 1 : Parts.hardness(seat);
    }

    /** 拿一件现成的轴瓦换进去会配成什么样。机器里的轴没有记录时是标准的。 */
    static Fits.Running refitted(List<ItemStack> parts, ItemStack seat) {
        ItemStack journal = first(parts, Feature.JOURNAL);
        double shake = worst(parts, Feature.FRAME) / 2.0 + worst(parts, Feature.GEAR) / 4.0;
        return Fits.running(journal == null ? new Size(0, 0) : Parts.size(journal), Parts.size(seat), shake);
    }

    /** 轴瓦用过以后自己成了什么样：磨掉的、锉掉的都算在瓦上，它比轴软。 */
    static ItemStack used(List<ItemStack> parts, ItemStack seat, Fits.Running now) {
        ItemStack journal = first(parts, Feature.JOURNAL);
        Size shaft = journal == null ? new Size(0, 0) : Parts.size(journal);
        double form = Math.max(Parts.size(seat).form(), now.form() - shaft.form() - shake(parts));
        return Parts.sized(seat.copy(), Size.of(Fits.CLEARANCE - shaft.spare() - now.gap(), form));
    }

    // ---- 拆开

    /** 拆开得到哪些零件。now 是轴和轴瓦此刻的样子，没有返回 null；没有记录的机器照配方给标准料。 */
    static List<ItemStack> takenApart(Level level, BlockEntity machine, @Nullable Fits.Running now) {
        List<ItemStack> parts = new ArrayList<>(parts(machine));
        if (parts.isEmpty()) return machine.getBlockState().getBlock() instanceof MechBlock ? standard(level, machine.getBlockState().getBlock().asItem()) : List.of();
        ItemStack seat = now == null || now.equals(running(parts)) ? null : seat(parts);
        if (seat == null) return parts;
        ItemStack worn = used(parts, seat, now).copyWithCount(1);
        seat.shrink(1);
        parts.removeIf(ItemStack::isEmpty);
        parts.add(worn);
        return parts;
    }

    private static List<ItemStack> standard(Level level, Item machine) {
        for (var holder : level.getRecipeManager().getAllRecipesFor(RecipeType.CRAFTING)) {
            var recipe = holder.value();
            ItemStack result = recipe.getResultItem(level.registryAccess());
            if (!result.is(machine) || result.getCount() != 1 || recipe.isSpecial()) continue;
            List<ItemStack> parts = new ArrayList<>();
            boolean itself = false;
            for (Ingredient ingredient : recipe.getIngredients()) {
                ItemStack[] choices = ingredient.getItems();
                if (choices.length == 0) continue;
                itself |= ingredient.test(new ItemStack(machine)); // rewinding, refitting
                if (choices[0].getCraftingRemainingItem().isEmpty()) gather(parts, choices[0].copyWithCount(1));
            }
            if (!itself && !parts.isEmpty()) return parts;
        }
        return List.of();
    }

    private Assembly() {}
}
