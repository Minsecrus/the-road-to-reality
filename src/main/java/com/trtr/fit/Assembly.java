package com.trtr.fit;

import java.util.ArrayList;
import java.util.List;

import com.trtr.TRTR;
import com.trtr.TRTRComponents;
import com.trtr.chem.Mixture;
import com.trtr.component.Compositions;
import com.trtr.fit.Parts.Feature;
import com.trtr.forge.ForgeComponents;
import com.trtr.ironworks.IronworksModule;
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
            known |= used.has(TRTRComponents.COMPOSITION.get()) || used.has(com.trtr.clay.ClayModule.BODY.get()) || Parts.feature(used) != null;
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

    private static boolean has(List<ItemStack> parts, Feature feature) {
        return parts.stream().anyMatch(part -> Parts.feature(part) == feature);
    }

    private static int worst(List<ItemStack> parts, Feature feature) {
        int form = 0;
        for (ItemStack part : parts) if (Parts.feature(part) == feature) form = Math.max(form, Parts.size(part).form());
        return form;
    }

    /** 同样的几件里余量最大的那件卡得最紧。 */
    private static int fullest(List<ItemStack> parts, Feature feature) {
        return parts.stream().filter(part -> Parts.feature(part) == feature).mapToInt(part -> Parts.size(part).spare()).max().orElse(0);
    }

    /** 裂通了的缸，缝有这么宽，微米；镗开的气孔每占 1% 的体积，顶得上缸壁不圆这么多。 */
    private static final double SPLIT = 50_000, PORE = 40;

    /** 这些零件里没有要镗的气缸时返回 0：不漏。几只缸看最差的那只。气孔镗开了通到壁外，裂了更是，也都漏。 */
    public static double cylinder(List<ItemStack> parts) {
        double worst = 0;
        for (ItemStack part : parts) {
            if (Parts.feature(part) != Feature.CYLINDER) continue;
            com.trtr.process.Flaw flaw = com.trtr.ironworks.Castings.flaw(part);
            worst = Math.max(worst, flaw.broken() ? SPLIT : Parts.size(part).form() + PORE * flaw.voids());
        }
        return worst;
    }

    /** 受汽压的，和受扭、受弯的。 */
    public static final java.util.Set<Feature> PRESSED = java.util.EnumSet.of(Feature.CYLINDER), LOADED = java.util.EnumSet.of(Feature.GEAR, Feature.FRAME, Feature.JOURNAL);

    /** 这几样零件里最糟的那件，顶得上空洞占百分之几（{@link Parts#weakness}）；都实在、已经裂了的不算，返回 0。 */
    public static double voids(List<ItemStack> parts, java.util.Set<Feature> which) {
        return parts.stream().filter(part -> which.contains(Parts.feature(part)) && !com.trtr.ironworks.Castings.flaw(part).broken())
                .mapToDouble(Parts::weakness).max().orElse(0);
    }

    /** 轴颈比标准的细多少微米：磨了 thinned，加上从前磨掉、磨床上光掉的。没有轴这件零件、不细的是 0。 */
    public static double thinShaft(List<ItemStack> parts, double thinned) {
        return parts.stream().filter(part -> Parts.feature(part) == Feature.JOURNAL).mapToDouble(part -> thinned - Parts.size(part).spare()).max().orElse(0);
    }

    /** 缸壁又磨得不圆了 microns 微米。磨掉的那几十克跟着油走了，镗缸的时候算在切下来的屑里。 */
    public static void wornBore(BlockEntity machine, int microns) {
        List<ItemStack> parts = new ArrayList<>(parts(machine));
        for (ItemStack part : parts) {
            if (Parts.feature(part) == Feature.CYLINDER) Parts.sized(part, Size.of(Parts.size(part).spare(), Parts.size(part).form() + microns));
        }
        rebuild(machine, parts);
    }

    /** 这几样零件里已经断了的那件；没有返回 null。 */
    @Nullable
    public static Feature broken(List<ItemStack> parts, java.util.Set<Feature> which) {
        for (ItemStack part : parts) if (which.contains(Parts.feature(part)) && com.trtr.ironworks.Castings.flaw(part).broken()) return Parts.feature(part);
        return null;
    }

    /** 最糟的那件上的裂纹又长了 percent；返回有没有刚刚裂通的。 */
    public static boolean crack(BlockEntity machine, java.util.Set<Feature> which, int percent) {
        List<ItemStack> parts = new ArrayList<>(parts(machine));
        double worst = voids(parts, which);
        boolean split = false;
        for (ItemStack part : parts) {
            com.trtr.process.Flaw flaw = com.trtr.ironworks.Castings.flaw(part);
            if (!which.contains(Parts.feature(part)) || flaw.broken() || Parts.weakness(part) < worst - 1e-9) continue;
            com.trtr.process.Flaw now = flaw.cracked(flaw.crack() + percent);
            com.trtr.ironworks.Castings.with(part, now);
            split |= now.broken();
        }
        rebuild(machine, parts);
        return split;
    }

    /** 轴转在哪一样里：有轴瓦用轴瓦，没有就转在刨好的机架上；都没有返回 null。 */
    @Nullable
    private static Feature seat(List<ItemStack> parts) {
        return has(parts, Feature.SEAT) ? Feature.SEAT : has(parts, Feature.FRAME) ? Feature.FRAME : null;
    }

    /** 这台机器有几副轴瓦，要换就一起换；直接转在机架上的镶一副进去。 */
    public static int bushings(List<ItemStack> parts) {
        return Math.max(1, parts.stream().filter(part -> Parts.feature(part) == Feature.SEAT).mapToInt(ItemStack::getCount).sum());
    }

    /** 轴和轴瓦以外的零件带来的歪斜：机架不平的一半，齿轮不匀的四分之一（齿一推一松，轴跟着晃）。 */
    private static double shake(List<ItemStack> parts, boolean bushed) {
        return worst(parts, Feature.JOURNAL) + (bushed ? worst(parts, Feature.FRAME) / 2.0 : 0) + worst(parts, Feature.GEAR) / 4.0;
    }

    /** 刚拼好的时候轴和轴瓦的样子；这台机器没有要配的轴返回 null。零件里没有轴的，轴是照着瓦现做的。 */
    @Nullable
    public static Fits.Bearing fresh(List<ItemStack> parts, double ambientK) {
        Feature seat = seat(parts);
        boolean shaft = has(parts, Feature.JOURNAL);
        if (seat == null && !shaft) return null;
        double spare = seat == null ? 0 : fullest(parts, seat);
        double form = shake(parts, seat == Feature.SEAT) + (seat == null ? 0 : worst(parts, seat));
        double journal = shaft && seat != null ? fullest(parts, Feature.JOURNAL) : Fits.madeFor(spare, form);
        double hardness = parts.stream().filter(part -> Parts.feature(part) == seat).mapToDouble(Parts::hardness).min().orElse(1);
        // On balls the shaft only rolls; in a plain bush it slides, and how much of the wear it takes depends on how hard the bush is.
        boolean rolls = parts.stream().anyMatch(part -> part.is(com.trtr.power.Journal.ROLLING));
        double steel = parts.stream().filter(part -> Parts.feature(part) == Feature.JOURNAL).mapToDouble(Parts::hardness).min().orElse(0);
        return new Fits.Bearing(Fits.running(journal, spare, form), journal, hardness, ambientK)
                .wearing(steel > 0 && seat != null && !rolls ? Fits.fromJournal(hardness, steel) : 0, 0);
    }

    /** 这台机器的轴（磨细了、拉出过沟的那根）换上这样一副瓦，会配成什么样。 */
    static Fits.Running refitted(List<ItemStack> parts, Fits.Bearing now, ItemStack seat) {
        Fits.Bearing start = fresh(parts, now.kelvin());
        double scored = start == null ? 0 : now.scored(start.fit().form());
        return Fits.running(now.journal() - now.thinned(), Parts.size(seat).spare(), shake(parts, true) + scored + Parts.size(seat).form());
    }

    /**
     * 轴和瓦用过以后各成了什么样：磨掉的按软硬分在两边，锉掉的全在瓦上，抱死拉出来的沟一边一半；没有轴这件零件的都算在瓦上。
     * 轻了多少，filings 里就多出多少屑。
     */
    static List<ItemStack> used(List<ItemStack> parts, Fits.Bearing now, List<ItemStack> filings) {
        Fits.Bearing start = fresh(parts, now.kelvin());
        Feature seat = seat(parts);
        List<ItemStack> out = new ArrayList<>();
        for (ItemStack part : parts) {
            boolean shaft = Parts.feature(part) == Feature.JOURNAL;
            if (start == null || seat == null || Parts.feature(part) != seat && !shaft) {
                out.add(part);
                continue;
            }
            Size was = Parts.size(part);
            double gone = shaft ? now.thinned() : now.fit().gap() - (Fits.CLEARANCE - now.journal() - fullest(parts, seat)) - now.thinned();
            double scratched = now.scored(start.fit().form()), scored = shaft ? scratched : Math.max(0, now.fit().form() - start.fit().form()) - scratched;
            if (Math.abs(gone) < 1e-9 && scored == 0) {
                out.add(part);
                continue;
            }
            ItemStack worn = part.copy();
            Mixture dust = Parts.shave(worn, gone);
            if (dust.totalMoles() > 1e-6) filings.add(IronworksModule.chips(dust));
            out.add(Parts.sized(worn, Size.of(was.spare() - gone, was.form() + scored)));
        }
        return out;
    }

    // ---- 拆开

    /** 拆开得到哪些零件；没有记录的机器照配方给标准料。 */
    static List<ItemStack> takenApart(Level level, BlockEntity machine, @Nullable Fits.Bearing now) {
        List<ItemStack> parts = parts(machine);
        if (parts.isEmpty()) return machine.getBlockState().getBlock() instanceof MechBlock ? standard(level, machine.getBlockState().getBlock().asItem()) : List.of();
        if (now == null) return parts;
        List<ItemStack> filings = new ArrayList<>(), all = new ArrayList<>(used(parts, now, filings));
        all.addAll(filings);
        return all;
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
