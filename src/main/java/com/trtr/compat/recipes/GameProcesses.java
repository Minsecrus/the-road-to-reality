package com.trtr.compat.recipes;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Predicate;

import com.trtr.TRTR;
import com.trtr.TRTRBlocks;
import com.trtr.TRTRComponents;
import com.trtr.TRTRItems;
import com.trtr.block.entity.CrucibleFurnaceBlockEntity;
import com.trtr.bronze.BronzeModule;
import com.trtr.chem.CopperAlloy;
import com.trtr.chem.Heat;
import com.trtr.chem.IronProperties;
import com.trtr.chem.LateChemSubstances;
import com.trtr.chem.Mixture;
import com.trtr.chem.Solution;
import com.trtr.chem.Substance;
import com.trtr.chem.TRTRSubstances;
import com.trtr.chemworks.ChromeSalts;
import com.trtr.component.Compositions;
import com.trtr.component.Composition;
import com.trtr.crafting.KilnRecipes;
import com.trtr.crafting.KnappingMenu;
import com.trtr.crafting.KnappingPattern;
import com.trtr.crafting.ToolAssemblyRecipe;
import com.trtr.dressing.DressingMachineBlock;
import com.trtr.dressing.DressingMachineBlockEntity;
import com.trtr.dressing.DressingModule;
import com.trtr.dressing.Grains;
import com.trtr.dressing.LodestoneItem;
import com.trtr.dressing.MagneticSeparatorBlockEntity;
import com.trtr.dressing.MortarBlock;
import com.trtr.dressing.PanItem;
import com.trtr.dressing.RoastHeapBlockEntity;
import com.trtr.dressing.SluiceBlockEntity;
import com.trtr.dressing.SortingTableBlock;
import com.trtr.electric.ElectricModule;
import com.trtr.electric.VacuumPumpBlockEntity;
import com.trtr.fluid.FluidItems;
import com.trtr.fluid.FluidModule;
import com.trtr.fluid.VesselKind;
import com.trtr.forge.Blooms;
import com.trtr.forge.CarburisingBoxItem;
import com.trtr.forge.ForgeComponents;
import com.trtr.forge.ForgeModule;
import com.trtr.forge.Workpieces;
import com.trtr.item.HammerItem;
import com.trtr.ironworks.MachineToolBlockEntity;
import com.trtr.latechem.Bleaching;
import com.trtr.life.LifeBlocks;
import com.trtr.life.LifeModule;
import com.trtr.life.Provisions;
import com.trtr.life.Quern;
import com.trtr.lime.AnnealingOvenBlockEntity;
import com.trtr.lime.Glassware;
import com.trtr.lime.KilnHearthBlockEntity;
import com.trtr.lime.LimeModule;
import com.trtr.lime.MortarItem;
import com.trtr.lime.SlakingPitBlockEntity;
import com.trtr.power.PowerRecipes;
import com.trtr.power.ProcessorBlockEntity;
import com.trtr.power.WoodworkingRecipes;
import com.trtr.process.BronzeSmelting;
import com.trtr.process.Carburising;
import com.trtr.process.Dressing;
import com.trtr.process.ForgeHeat;
import com.trtr.process.Forging;
import com.trtr.process.FurnaceFuel;
import com.trtr.process.GlassRules;
import com.trtr.process.GrainSize;
import com.trtr.process.KilnRules;
import com.trtr.process.LimeRules;
import com.trtr.process.OreDressing;
import com.trtr.process.Roasting;
import com.trtr.process.TanningRules;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.CraftingBookCategory;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.item.crafting.RecipeManager;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.neoforge.registries.DeferredBlock;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * 要用到物品注册表和配方管理器的工艺条目。每个类别都去调游戏自己用的那段代码
 * （{@link KilnRecipes#result}、{@link CrucibleFurnaceBlockEntity#cast}、{@link PowerRecipes}、
 * {@link Workpieces#quench} 等），拿它的返回值当显示内容，不另抄表。
 * 只用服务端、客户端都有的类；专用服务器上可以直接调用。
 */
public final class GameProcesses {
    private static final Logger LOGGER = LoggerFactory.getLogger("trtr/compat");
    /** 找转变温度时扫描的范围（K）。上限高于任何一种窑能到的温度。 */
    private static final double SCAN_FROM_K = 400;
    /** 木炭鼓风时炉温的上限（FurnaceFuel.CHARCOAL）：瓷器 1650 K、镁砖 1700 K 都在里面。 */
    private static final double SCAN_TO_K = 1750;

    private interface Section {
        List<ProcessEntry> build();
    }

    public static List<ProcessEntry> all(RecipeManager recipes, HolderLookup.Provider registries) {
        List<ProcessEntry> entries = new ArrayList<>();
        add(entries, "knapping", GameProcesses::knapping);
        add(entries, "kiln", () -> kiln(recipes, registries));
        add(entries, "crushing", GameProcesses::crushing);
        add(entries, "ore_dressing", GameProcesses::oreDressing);
        add(entries, "casting", GameProcesses::casting);
        add(entries, "cold_working", GameProcesses::coldWorking);
        add(entries, "tool_assembly", () -> toolAssembly(recipes, registries));
        add(entries, "forging", GameProcesses::forging);
        add(entries, "carburising", GameProcesses::carburising);
        add(entries, "quench_temper", GameProcesses::quenchTemper);
        add(entries, "lime", GameProcesses::lime);
        add(entries, "glass", () -> glass(recipes, registries));
        add(entries, "machining", GameProcesses::machining);
        add(entries, "woodworking", GameProcesses::woodworking);
        add(entries, "tanning", GameProcesses::tanning);
        add(entries, "handwork", () -> handwork(registries));
        add(entries, "machine_fittings", GameProcesses::machineFittings);
        return entries;
    }

    /** 一个类别出错不能拖垮整个查看器；记日志，游戏测试会因为类别为空而失败。 */
    private static void add(List<ProcessEntry> entries, String name, Section section) {
        try {
            entries.addAll(section.build());
        } catch (RuntimeException e) {
            LOGGER.error("Could not describe the {} processes for recipe viewers", name, e);
        }
    }

    private static List<ItemStack> itemsMatching(Predicate<ItemStack> test) {
        List<ItemStack> found = new ArrayList<>();
        for (Item item : BuiltInRegistries.ITEM) {
            if (item == Items.AIR) continue;
            ItemStack stack = new ItemStack(item);
            if (test.test(stack)) found.add(stack);
        }
        return found;
    }

    private static boolean isTrtr(Item item) {
        return BuiltInRegistries.ITEM.getKey(item).getNamespace().equals(TRTR.MODID);
    }

    private static String path(ItemStack stack) {
        return BuiltInRegistries.ITEM.getKey(stack.getItem()).getPath();
    }

    // ---- 打制

    /** 每种登记过的打制形状一条（{@link KnappingMenu#shapes}，生活模块往里加了手斧、矛头等）。 */
    public static List<ProcessEntry> knapping() {
        List<ProcessEntry> entries = new ArrayList<>();
        for (KnappingMenu.Shape shape : KnappingMenu.shapes()) {
            ItemStack result = shape.result().get();
            if (result.isEmpty()) continue;
            ProcessEntry.Builder entry = ProcessEntry.of(ProcessCategory.KNAPPING, shape.id())
                    .in(Stacks.slot(itemsMatching(KnappingMenu::isFlint)))
                    .out(Stacks.slot(result))
                    .cond("knap_chips", Arg.num(KnappingPattern.offcuts(shape.mask())), Arg.num(Integer.bitCount(shape.mask())))
                    .cond("knap_edge")
                    .cond("knap_ruin");
            ItemStack byproduct = shape.byproduct().get();
            if (!byproduct.isEmpty()) {
                entry.out(Stacks.slot(byproduct)).cond("knap_byproduct");
            }
            entries.add(entry.build());
        }
        return entries;
    }

    // ---- 陶窑

    /** 石锤认的矿块。 */
    public static List<ItemStack> oreChunks() {
        return itemsMatching(HammerItem::isOreChunk);
    }

    /** 可能进窑的物品：本模组的全部物品、黏土球、配方产出的带组件物品（上釉的坯）、各种碎矿和精矿、冷锻过的铜件。 */
    static List<ItemStack> kilnCandidates(RecipeManager recipes, HolderLookup.Provider registries) {
        List<ItemStack> candidates = new ArrayList<>();
        candidates.add(new ItemStack(Items.CLAY_BALL));
        candidates.add(new ItemStack(Items.ANCIENT_DEBRIS));
        candidates.addAll(itemsMatching(stack -> isTrtr(stack.getItem())));
        for (RecipeHolder<?> holder : recipes.getRecipes()) {
            if (!holder.id().getNamespace().equals(TRTR.MODID)) continue;
            ItemStack result = holder.value().getResultItem(registries);
            if (!result.isEmpty() && !result.getComponentsPatch().isEmpty()) {
                candidates.add(result.copyWithCount(1));
            }
        }
        for (ItemStack chunk : oreChunks()) {
            ItemStack crushed = PowerRecipes.crush(chunk);
            candidates.add(crushed);
            candidates.add(Compositions.with(TRTRItems.ORE_CONCENTRATE.get(), OreDressing.wash(Compositions.of(crushed))));
        }
        for (TRTRItems.CastShape shape : TRTRItems.CastShape.values()) {
            if (shape.head() == null) continue;
            ItemStack head = Compositions.with(shape.head(), Compositions.of(new ItemStack(shape.head())));
            head.set(TRTRComponents.WORK_HARDENING.get(), 1);
            candidates.add(head);
        }
        return candidates;
    }

    private static boolean isOre(ItemStack stack) {
        return stack.is(TRTRItems.CRUSHED_ORE.get()) || stack.is(TRTRItems.ORE_CONCENTRATE.get());
    }

    public static List<ProcessEntry> kiln(RecipeManager recipes, HolderLookup.Provider registries) {
        List<ProcessEntry> entries = new ArrayList<>();
        List<ItemStack> seen = new ArrayList<>();
        for (ItemStack input : kilnCandidates(recipes, registries)) {
            if (!KilnRecipes.accepts(input) || CarburisingBoxItem.isPacked(input)
                    || seen.stream().anyMatch(other -> ItemStack.isSameItemSameComponents(other, input))) {
                continue;
            }
            seen.add(input);
            // 风门关死的窑：矿在 CO 里还原（赤铁矿变磁铁矿）。
            ItemStack smothered = isOre(input) ? KilnRecipes.smotheredResult(input, com.trtr.process.Roasting.MAGNETISE_K) : null;
            ItemStack aired = smothered == null ? null : KilnRecipes.result(input, com.trtr.process.Roasting.MAGNETISE_K);
            if (smothered != null && (aired == null || !ItemStack.matches(smothered, aired))) {
                ProcessEntry.Builder entry = ProcessEntry.of(ProcessCategory.KILN, path(input) + "_smothered_" + entries.size())
                        .in(Stacks.slot(input)).out(Stacks.slot(smothered)).temperature(com.trtr.process.Roasting.MAGNETISE_K)
                        .cond("kiln_smothered", Arg.temp(com.trtr.process.Roasting.MAGNETISE_K), Arg.num(KilnRules.SOAK_SECONDS));
                kilnFuel(entry, com.trtr.process.Roasting.MAGNETISE_K);
                entries.add(entry.build());
            }
            double first = Thresholds.lowest(t -> KilnRecipes.result(input, t) != null, SCAN_FROM_K, SCAN_TO_K);
            if (Double.isNaN(first)) continue;
            ItemStack atFirst = KilnRecipes.result(input, first);
            entries.add(kilnEntry(input, atFirst, first, entries.size()));
            // 更高的窑温下结果不同（先分解、后焙烧）：再列一条。
            ItemStack hottest = KilnRecipes.result(input, SCAN_TO_K);
            // 测温锥越烧越弯，还是那只锥：不算另一个结果。
            if (hottest != null && !ItemStack.matches(hottest, atFirst) && (isOre(input) || !hottest.is(input.getItem()))) {
                double second = Thresholds.lowest(t -> {
                    ItemStack result = KilnRecipes.result(input, t);
                    return result != null && ItemStack.matches(result, hottest);
                }, first, SCAN_TO_K);
                if (!Double.isNaN(second)) {
                    entries.add(kilnEntry(input, hottest, second, entries.size()));
                }
            }
        }
        return entries;
    }

    private static ProcessEntry kilnEntry(ItemStack input, ItemStack output, double temperature, int index) {
        ProcessEntry.Builder entry = ProcessEntry.of(ProcessCategory.KILN, path(input) + "_" + index)
                .in(Stacks.slot(input))
                .out(Stacks.slot(output))
                .temperature(temperature);
        boolean annealing = ItemStack.isSameItem(input, output) && Compositions.workHardening(input) > 0
                && Compositions.workHardening(output) == 0;
        entry.cond(isOre(input) ? "kiln_roast" : annealing ? "kiln_anneal" : "kiln_fire",
                Arg.temp(temperature), Arg.num(com.trtr.lime.KilnHearthBlockEntity.soakSeconds(input)));
        kilnFuel(entry, temperature);
        if (isOre(input)) {
            double fume = BronzeSmelting.arsenicFume(Compositions.of(input), temperature);
            if (fume > 0) {
                entry.cond("kiln_fumes", Arg.num(BronzeSmelting.SAFE_CHIMNEY), Arg.num(BronzeSmelting.FUME_RADIUS));
            }
        }
        return entry.build();
    }

    /** 陶窑要烧到这个温度至少得用什么燃料、几节烟囱；陶窑到不了就得用砌筑的大窑。 */
    private static void kilnFuel(ProcessEntry.Builder entry, double temperature) {
        FurnaceFuel bestFuel = null;
        int bestChimney = 0;
        double bestTarget = Double.MAX_VALUE;
        for (FurnaceFuel fuel : new FurnaceFuel[] {FurnaceFuel.FIREWOOD, FurnaceFuel.CHARCOAL}) {
            for (int chimney = 0; chimney <= 8; chimney++) { // past eight a course adds only a few kelvin
                double target = com.trtr.process.FurnaceParams.potteryKiln(chimney).targetK(fuel, false);
                // It creeps up to the last few dozen kelvin: what is only just in reach is not worth advising.
                if (target > temperature + 30 && target < bestTarget) {
                    bestTarget = target;
                    bestFuel = fuel;
                    bestChimney = chimney;
                }
            }
        }
        if (bestFuel == null) {
            entry.cond("kiln_needs_masonry");
        } else {
            entry.cond(bestChimney == 0 ? "kiln_fuel" : "kiln_fuel_chimney", fuelName(bestFuel), Arg.num(bestChimney));
        }
    }

    private static Arg fuelName(FurnaceFuel fuel) {
        return Arg.tr(fuel == FurnaceFuel.CHARCOAL ? Items.CHARCOAL.getDescriptionId() : TRTRItems.FIREWOOD.get().getDescriptionId());
    }

    // ---- 碎矿

    public static List<ProcessEntry> crushing() {
        List<ProcessEntry> entries = new ArrayList<>();
        for (ItemStack chunk : oreChunks()) {
            entries.add(ProcessEntry.of(ProcessCategory.DRESSING, "crush_" + path(chunk))
                    .in(Stacks.slot(chunk))
                    .in(Stacks.slot(new ItemStack(TRTRItems.STONE_HAMMER.get())))
                    .out(Stacks.slot(PowerRecipes.crush(chunk)))
                    .cond("crush_hammer")
                    .cond("crush_keeps_composition")
                    .build());
        }
        return entries;
    }

    // ---- 选矿各设备

    /** 选矿认的整块矿：石锤认的，加上物品标签 trtr:ore_chunks 里的。 */
    public static List<ItemStack> dressingChunks() {
        return itemsMatching(Grains::isChunk);
    }

    private static DressingMachineBlockEntity machine(DeferredBlock<DressingMachineBlock> block) {
        return new DressingMachineBlockEntity(BlockPos.ZERO, block.get().defaultBlockState());
    }

    private static Arg grainName(GrainSize grain) {
        return Arg.tr("compat.trtr.grain." + grain.key());
    }

    private static Arg percent(double fraction) {
        return Arg.num(Math.round(fraction * 100));
    }

    private static void outputs(ProcessEntry.Builder entry, ItemStack... stacks) {
        for (ItemStack stack : stacks) {
            if (stack != null && !stack.isEmpty()) entry.out(Stacks.slot(stack));
        }
    }

    private static ProcessEntry.Builder dressing(String device, ItemStack chunk, ItemStack feed) {
        return ProcessEntry.of(ProcessCategory.ORE_DRESSING, device + "_" + path(chunk)).in(Stacks.slot(feed));
    }

    private static boolean hasSulfide(Mixture ore) {
        return ore.components().stream().anyMatch(Dressing::isSulfide);
    }

    /**
     * 每种矿块过一遍每台设备，产物都是设备自己的代码算的：分拣台的 pick、研钵的 grind、淘金盘的 pan、
     * 机器方块实体的 process、手持磁石的 separate；溜槽和堆烧的结算写在各自的 tick 里，这里调它们用的同一条规则。
     * 重选、磁选、浮选的给料取"碎到该矿解离粒度"的碎矿（docs/019：没解离的连生体分不干净）。
     */
    public static List<ProcessEntry> oreDressing() {
        List<ProcessEntry> entries = new ArrayList<>();
        Map<DressingMachineBlockEntity.Kind, DeferredBlock<DressingMachineBlock>> machines = new EnumMap<>(DressingMachineBlockEntity.Kind.class);
        machines.put(DressingMachineBlockEntity.Kind.JAW_CRUSHER, DressingModule.JAW_CRUSHER);
        machines.put(DressingMachineBlockEntity.Kind.EDGE_RUNNER, DressingModule.EDGE_RUNNER_MILL);
        machines.put(DressingMachineBlockEntity.Kind.BALL_MILL, DressingModule.BALL_MILL);
        machines.put(DressingMachineBlockEntity.Kind.BUDDLE, DressingModule.BUDDLE);
        machines.put(DressingMachineBlockEntity.Kind.JIG, DressingModule.JIG);
        machines.put(DressingMachineBlockEntity.Kind.SHAKING_TABLE, DressingModule.SHAKING_TABLE);
        machines.put(DressingMachineBlockEntity.Kind.FLOTATION_CELL, DressingModule.FLOTATION_CELL);
        for (ItemStack chunk : dressingChunks()) {
            Mixture ore = Compositions.of(chunk);
            if (ore.isEmpty()) continue;
            GrainSize liberation = Dressing.liberationOf(ore);
            ItemStack coarse = Grains.crushed(chunk, GrainSize.COARSE);
            ItemStack liberated = Grains.crushed(chunk, liberation);
            ItemStack fine = Grains.crushed(chunk, GrainSize.FINE);

            ItemStack picked = SortingTableBlock.pick(chunk);
            if (!picked.isEmpty()) {
                entries.add(dressing("hand_pick", chunk, chunk).out(Stacks.slot(picked))
                        .cond("dress_hand_pick", percent(Dressing.PICK_GANGUE_REMOVED), percent(Dressing.PICK_MINERAL_LOST))
                        .cond("dress_hand_pick_once").build());
            }
            ItemStack ground = MortarBlock.grind(coarse);
            if (!ground.isEmpty()) {
                entries.add(dressing("mortar", chunk, coarse).out(Stacks.slot(ground))
                        .cond("dress_mortar", grainName(Grains.of(ground))).cond("dress_liberation", grainName(liberation)).build());
            }
            ItemStack panned = PanItem.pan(liberated);
            if (!panned.isEmpty()) {
                entries.add(dressing("pan", chunk, liberated).in(Stacks.slot(new ItemStack(DressingModule.GOLD_PAN.get())))
                        .out(Stacks.slot(panned))
                        .cond("dress_pan", Arg.num(Dressing.PAN_CUT, 1))
                        .cond("dress_kept", percent(Dressing.Gravity.PAN.heavyKept()), percent(Dressing.Gravity.PAN.lightKept()))
                        .cond("dress_liberation", grainName(liberation)).build());
            }
            // 溜槽：SluiceBlockEntity 每份料的结算就是这一行（满长的槽）。
            Dressing.Feed feed = Grains.feed(liberated);
            Dressing.Split sluiced = Dressing.gravity(feed, Dressing.Gravity.SLUICE, Dressing.DEFAULT_CUT,
                    Dressing.sluiceEfficiency(Dressing.SLUICE_FULL_LENGTH));
            ProcessEntry.Builder sluice = dressing("sluice", chunk, liberated)
                    .cond("dress_sluice", Arg.num(Dressing.SLUICE_FULL_LENGTH), Arg.num(SluiceBlockEntity.SECONDS_PER_PORTION))
                    .cond("dress_kept", percent(Dressing.Gravity.SLUICE.heavyKept()), percent(Dressing.Gravity.SLUICE.lightKept()))
                    .cond("dress_liberation", grainName(liberation));
            outputs(sluice, Grains.concentrate(sluiced.concentrate(), feed.grain()), Grains.tailings(sluiced.tailings(), feed.grain()));
            entries.add(sluice.build());

            machines.forEach((kind, block) -> {
                DressingMachineBlockEntity entity = machine(block);
                String name = BuiltInRegistries.BLOCK.getKey(block.get()).getPath();
                ItemStack given = kind == DressingMachineBlockEntity.Kind.JAW_CRUSHER ? chunk
                        : kind.crusher() ? coarse
                        : kind == DressingMachineBlockEntity.Kind.FLOTATION_CELL ? fine : liberated;
                if (kind == DressingMachineBlockEntity.Kind.FLOTATION_CELL && !hasSulfide(ore)) return;
                DressingMachineBlockEntity.Products products = entity.process(given);
                if (products == null) return;
                ProcessEntry.Builder entry = dressing(name, chunk, given)
                        .cond("machine_kind", Arg.tr(block.get().getDescriptionId()))
                        .cond("machine_power", Arg.num(kind.watts()), Arg.num(kind.seconds()));
                if (kind.crusher()) {
                    entry.cond("dress_crush_to", grainName(Grains.of(products.primary())));
                } else if (kind == DressingMachineBlockEntity.Kind.FLOTATION_CELL) {
                    entry.in(Stacks.slot(new ItemStack(DressingModule.FLOTATION_REAGENT.get())))
                            .cond("dress_flotation", percent(Dressing.FLOAT_SULFIDE_KEPT), percent(Dressing.FLOAT_OTHER_KEPT))
                            .cond("dress_reagent", Arg.num(DressingMachineBlockEntity.REAGENT_DOSES));
                } else {
                    entry.cond("dress_cut", Arg.num(entity.cut(), 1));
                    if (kind == DressingMachineBlockEntity.Kind.SHAKING_TABLE) entry.cond("dress_cut_adjustable");
                    entry.cond("dress_liberation", grainName(liberation));
                }
                outputs(entry, products.primary(), products.secondary());
                entries.add(entry.build());
            });

            ItemStack[] magnetic = LodestoneItem.separate(liberated);
            if (magnetic != null) {
                ProcessEntry.Builder entry = dressing("lodestone", chunk, liberated)
                        .in(Stacks.slot(new ItemStack(DressingModule.HAND_LODESTONE.get())))
                        .cond("dress_magnetic", percent(Dressing.Magnet.LODESTONE.magneticKept()), percent(Dressing.Magnet.LODESTONE.otherKept()));
                outputs(entry, magnetic);
                entries.add(entry.build());
                // 电磁选机的结算（MagneticSeparatorBlockEntity.products）是同一条规则换一种磁体。
                Dressing.Split split = Dressing.magnetic(feed, Dressing.Magnet.ELECTROMAGNET);
                ProcessEntry.Builder electric = dressing("magnetic_separator", chunk, liberated)
                        .cond("machine_kind", Arg.tr(DressingModule.MAGNETIC_SEPARATOR.get().getDescriptionId()))
                        .cond("dress_magnetic", percent(Dressing.Magnet.ELECTROMAGNET.magneticKept()), percent(Dressing.Magnet.ELECTROMAGNET.otherKept()))
                        .cond("dress_magnetic_power", Arg.num(MagneticSeparatorBlockEntity.WATTS));
                outputs(electric, Grains.concentrate(split.concentrate(), feed.grain()),
                        Grains.product(liberated.getItem(), split.tailings(), feed.grain()));
                entries.add(electric.build());
            }

            // 堆烧：RoastHeapBlockEntity 烧完时给每件矿换上的就是 Roasting.heap 的固体产物。烧了没变化的矿不列。
            Roasting.Roast roast = Roasting.heap(ore);
            if (RoastHeapBlockEntity.roastable(chunk) && !KilnRules.sameComposition(ore, roast.solids())) {
                ItemStack roasted = chunk.copyWithCount(1);
                roasted.set(TRTRComponents.COMPOSITION.get(), Composition.of(roast.solids()));
                ProcessEntry.Builder entry = dressing("roast_heap", chunk, chunk.copyWithCount(Roasting.HEAP_ORE_PER_FIREWOOD))
                        .in(Stacks.slot(new ItemStack(TRTRItems.FIREWOOD.get(), Roasting.heapFirewoodNeeded(Roasting.HEAP_ORE_PER_FIREWOOD))))
                        .out(Stacks.slot(roasted.copyWithCount(Roasting.HEAP_ORE_PER_FIREWOOD)))
                        .temperature(Roasting.HEAP_K)
                        .cond("dress_roast_heap", Arg.num(Roasting.HEAP_CAPACITY), Arg.num(Roasting.heapSeconds(GrainSize.COARSE)))
                        .cond("dress_roast_incomplete", percent(Roasting.HEAP_COMPLETENESS))
                        .cond("dress_roast_open_air");
                if (roast.sulfurDioxide() > 0) entry.cond("dress_roast_fumes");
                entries.add(entry.build());
            }
        }
        return entries;
    }

    // ---- 压范与浇铸

    private static CrucibleFurnaceBlockEntity furnaceHolding(Mixture melt) {
        CrucibleFurnaceBlockEntity furnace = new CrucibleFurnaceBlockEntity(BlockPos.ZERO,
                TRTRBlocks.CRUCIBLE_FURNACE.get().defaultBlockState());
        furnace.crucible().setContents(melt);
        return furnace;
    }

    public static List<ProcessEntry> casting() {
        List<ProcessEntry> entries = new ArrayList<>();
        Map<TRTRItems.CastShape, List<ItemStack>> patterns = new EnumMap<>(TRTRItems.CastShape.class);
        for (ItemStack stack : itemsMatching(stack -> TRTRItems.CastShape.ofPattern(stack) != null)) {
            patterns.computeIfAbsent(TRTRItems.CastShape.ofPattern(stack), shape -> new ArrayList<>()).add(stack);
        }
        patterns.forEach((shape, stacks) -> entries.add(ProcessEntry.of(ProcessCategory.CASTING, "press_" + shape.key())
                .in(Stacks.slot(new ItemStack(TRTRItems.MOLD_BLANK.get())))
                .in(Stacks.slot(stacks))
                .out(Stacks.slot(new ItemStack(shape.rawMold())))
                .cond("mold_press")
                .cond("mold_carve")
                .cond("mold_fire")
                .build()));
        Mixture bronze = PureProcesses.bronzeCharge(9, 1);
        for (TRTRItems.CastShape shape : TRTRItems.CastShape.values()) {
            int ingots = (int) Math.ceil(shape.metalMol() / Compositions.INGOT_MOL - 1e-9);
            Mixture copper = Mixture.of(Heat.AMBIENT_K, TRTRSubstances.COPPER, shape.metalMol());
            entries.add(castEntry(shape, "copper", new ItemStack(Items.COPPER_INGOT, ingots), copper));
            entries.add(castEntry(shape, "bronze", new ItemStack(BronzeModule.BRONZE_INGOT.get(), ingots),
                    bronze.scaled(shape.metalMol() / bronze.totalMoles())));
        }
        return entries;
    }

    private static ProcessEntry castEntry(TRTRItems.CastShape shape, String metal, ItemStack melt, Mixture poured) {
        // 与玩家拿着陶范右键坩埚炉走的是同一个 cast：倒出金属液，交给各模块登记的浇铸规则。
        ItemStack cast = furnaceHolding(poured).cast(shape);
        return ProcessEntry.of(ProcessCategory.CASTING, "cast_" + metal + "_" + shape.key())
                .in(Stacks.slot(new ItemStack(shape.mold())))
                .in(Stacks.slot(melt))
                .out(Stacks.slot(cast))
                .cond("cast_melt", Arg.num(melt.getCount()))
                .cond("cast_mold_uses", Arg.num(TRTRItems.CastShape.MOLD_USES))
                .build();
    }

    // ---- 冷锻

    public static List<ProcessEntry> coldWorking() {
        List<ProcessEntry> entries = new ArrayList<>();
        for (TRTRItems.CastShape shape : TRTRItems.CastShape.values()) {
            if (shape.head() == null) continue;
            Mixture metal = Compositions.of(new ItemStack(shape.head()));
            int limit = CopperAlloy.workLimit(metal);
            ItemStack soft = Compositions.with(shape.head(), metal);
            ItemStack hard = soft.copy();
            hard.set(TRTRComponents.WORK_HARDENING.get(), limit);
            entries.add(ProcessEntry.of(ProcessCategory.COLD_WORKING, shape.key())
                    .in(Stacks.slot(soft))
                    .in(Stacks.slot(new ItemStack(TRTRItems.STONE_HAMMER.get())))
                    .out(Stacks.slot(hard))
                    .cond("cold_work_blows", Arg.num(limit))
                    .cond("cold_work_crack")
                    .cond("cold_work_anneal")
                    .build());
        }
        return entries;
    }

    // ---- 组装工具

    public static List<ProcessEntry> toolAssembly(RecipeManager recipes, HolderLookup.Provider registries) {
        List<ProcessEntry> entries = new ArrayList<>();
        for (RecipeHolder<?> holder : recipes.getRecipes()) {
            if (!(holder.value() instanceof ToolAssemblyRecipe recipe)) continue;
            List<ItemStack> grid = new ArrayList<>();
            ProcessEntry.Builder entry = ProcessEntry.of(ProcessCategory.TOOL_ASSEMBLY, holder.id().getPath());
            for (Ingredient ingredient : recipe.getIngredients()) {
                ItemStack[] options = ingredient.getItems();
                grid.add(options.length == 0 ? ItemStack.EMPTY : options[0].copy());
                if (options.length > 0) {
                    entry.in(Stacks.slot(List.of(options)));
                }
            }
            // 成品由配方自己的 assemble 算：工具头的成分、冷锻次数、热处理带到成品上，耐久按成分定。
            ItemStack tool = recipe.assemble(CraftingInput.of(recipe.getWidth(), recipe.getHeight(), grid), registries);
            if (tool.isEmpty()) continue;
            entries.add(entry.out(Stacks.slot(tool)).cond("assembly_keeps_material").cond("assembly_durability").build());
        }
        return entries;
    }

    // ---- 锻打

    /** 从原始坯料到目标状态各锤法要用几次：在 {@link Forging.State#after} 上广度优先搜索。 */
    static Map<Forging.Strike, Integer> strikesTo(Forging.State target) {
        record Node(Forging.State state, Map<Forging.Strike, Integer> strikes) {}
        List<Forging.Strike> shaping = List.of(Forging.Strike.DRAW, Forging.Strike.UPSET, Forging.Strike.BEND, Forging.Strike.PUNCH);
        List<Node> frontier = List.of(new Node(Forging.State.ZERO, new EnumMap<>(Forging.Strike.class)));
        List<Forging.State> visited = new ArrayList<>();
        for (int depth = 0; depth <= 4 * Forging.STATE_LIMIT && !frontier.isEmpty(); depth++) {
            List<Node> next = new ArrayList<>();
            for (Node node : frontier) {
                if (node.state().equals(target)) {
                    return node.strikes();
                }
                for (Forging.Strike strike : shaping) {
                    Forging.State after = node.state().after(strike);
                    if (visited.contains(after)) continue;
                    visited.add(after);
                    Map<Forging.Strike, Integer> strikes = new EnumMap<>(node.strikes());
                    strikes.merge(strike, 1, Integer::sum);
                    next.add(new Node(after, strikes));
                }
            }
            frontier = next;
        }
        return Map.of();
    }

    public static List<ProcessEntry> forging() {
        List<ProcessEntry> entries = new ArrayList<>();
        ForgeHeat.Windows iron = ForgeHeat.windows(Workpieces.WROUGHT_CARBON_PERCENT);
        double bloomIron = 3 * Forging.BAR_MOL;
        entries.add(ProcessEntry.of(ProcessCategory.FORGING, "bloom_to_bar")
                .in(Stacks.slot(Blooms.create(Blooms.typical(bloomIron))))
                .out(Stacks.slot(new ItemStack(ForgeModule.WROUGHT_IRON_BAR.get(), Forging.barsFrom(bloomIron))))
                .temperature(iron.weldFromK())
                .cond("forge_consolidate", Arg.num(Forging.strikesToBarGrade(Forging.BLOOM_SLAG_PERCENT)))
                .cond("forge_weld_heat", Arg.temp(iron.weldFromK()))
                .build());
        for (Forging.Product product : Forging.Product.values()) {
            Item stock = product.stock() == Forging.Stock.PLATE ? ForgeModule.IRON_PLATE.get() : ForgeModule.WROUGHT_IRON_BAR.get();
            ProcessEntry.Builder entry = ProcessEntry.of(ProcessCategory.FORGING, product.key())
                    .in(Stacks.slot(new ItemStack(stock, product.bars())))
                    .out(Stacks.slot(new ItemStack(Workpieces.itemOf(product), product.count())))
                    .temperature(product.needsWeld() ? iron.weldFromK() : iron.forgeFromK());
            if (product.bars() > 1) {
                entry.cond("forge_pile", Arg.num(product.bars()), Arg.temp(iron.weldFromK()));
            }
            List<Arg> strikes = new ArrayList<>();
            strikesTo(product.target()).forEach((strike, count) ->
                    strikes.add(Arg.tr("compat.trtr.strike." + strike.key(), Arg.num(count))));
            entry.cond("forge_strikes", new Arg.Join(strikes, "compat.trtr.separator"));
            entry.cond("forge_heat", Arg.temp(iron.forgeFromK()), Arg.temp(iron.burnFromK()));
            entry.cond(product.needsWeld() ? "forge_finish_weld" : "forge_finish", Arg.temp(iron.weldFromK()));
            if (Forging.matching(product.stock(), product.bars(), product.target()).indexOf(product) > 0) {
                entry.cond("forge_alternative");
            }
            entries.add(entry.build());
        }
        return entries;
    }

    // ---- 渗碳

    public static List<ProcessEntry> carburising() {
        List<ProcessEntry> entries = new ArrayList<>();
        ItemStack bar = new ItemStack(ForgeModule.WROUGHT_IRON_BAR.get());
        Carburising.Depth previous = Carburising.Depth.NONE;
        boolean cracked = false;
        for (int seconds = KilnRules.SOAK_SECONDS; seconds <= 4 * Carburising.THROUGH_SECONDS && !cracked; seconds += KilnRules.SOAK_SECONDS) {
            Carburising.Depth depth = Carburising.depth(Carburising.effectiveSeconds(seconds, false));
            // 与玩家装盒、进窑、敲开走的是同一段代码：pack → 累计保温秒数 → unpacked。
            ItemStack box = CarburisingBoxItem.pack(bar, false);
            box.set(ForgeComponents.CARBURISING.get(), new ForgeComponents.BoxState(seconds, false));
            ItemStack result = CarburisingBoxItem.unpacked(box);
            cracked = result.is(ForgeModule.IRON_SCRAP.get());
            if (depth == previous && !cracked) continue;
            previous = depth;
            ProcessEntry.Builder entry = ProcessEntry.of(ProcessCategory.CARBURISING, "soak_" + seconds)
                    .in(Stacks.slot(bar))
                    .in(Stacks.slot(new ItemStack(ForgeModule.CARBURISING_BOX.get())))
                    .in(Stacks.slot(new ItemStack(Items.CHARCOAL)))
                    .out(Stacks.slot(result))
                    .temperature(Carburising.SOAK_K)
                    .cond("carburise_soak", Arg.temp(Carburising.SOAK_K), Arg.num(seconds));
            if (cracked) {
                entry.cond("carburise_cracked");
            } else {
                entry.cond("carburise_depth", Arg.tr("compat.trtr.depth." + depth.key()));
                if (Workpieces.carbon(result).blister()) {
                    entry.cond("carburise_fold");
                }
            }
            entry.cond("carburise_catalyst", Arg.tr(Items.BONE_MEAL.getDescriptionId()));
            entries.add(entry.build());
        }
        return entries;
    }

    // ---- 淬火与回火

    /** 一件烧到奥氏体化温度以上的中碳钢条。 */
    private static ItemStack hotSteel(double carbonPercent) {
        ItemStack piece = new ItemStack(ForgeModule.WROUGHT_IRON_BAR.get());
        Workpieces.setCarbon(piece, Carburising.Profile.uniform(carbonPercent));
        Workpieces.setTemperature(piece, ForgeHeat.AUSTENITE_K + 50, 0);
        return piece;
    }

    public static List<ProcessEntry> quenchTemper() {
        List<ProcessEntry> entries = new ArrayList<>();
        double carbon = 0.6;
        for (IronProperties.Quench medium : IronProperties.Quench.values()) {
            ItemStack hot = hotSteel(carbon);
            // 与火钳把工件浸进介质走的是同一个 quench。中碳钢不会淬裂，随机数用不上。
            Workpieces.Quenched quenched = Workpieces.quench(hot, medium, 0, RandomSource.create(0));
            ProcessEntry.Builder entry = ProcessEntry.of(ProcessCategory.QUENCH_TEMPER, "quench_" + medium.key())
                    .in(Stacks.slot(hot))
                    .out(Stacks.slot(quenched.stack()))
                    .temperature(ForgeHeat.AUSTENITE_K)
                    .cond("quench_medium", Arg.tr("compat.trtr.quench." + medium.key()));
            if (quenched.result() == Workpieces.QuenchResult.HARDENED) {
                entry.cond("quench_from", Arg.temp(ForgeHeat.AUSTENITE_K));
                entry.cond(medium.crackChance(IronProperties.QUENCH_CRACK_CARBON + 0.1) > 0 ? "quench_may_crack" : "quench_gentle");
                entry.cond("quench_then_temper");
            } else {
                entry.cond("quench_no_hardening");
            }
            entries.add(entry.build());
        }
        ItemStack hard = Workpieces.quench(hotSteel(carbon), IronProperties.Quench.WATER, 0, RandomSource.create(0)).stack();
        for (IronProperties.Temper temper : IronProperties.Temper.values()) {
            if (temper == IronProperties.Temper.NONE) continue;
            ItemStack tempered = hard.copy();
            Workpieces.setTreatment(tempered, Workpieces.treatment(hard).heatedTo(temper.fromK()));
            if (Workpieces.treatment(tempered).temper() != temper) continue;
            entries.add(ProcessEntry.of(ProcessCategory.QUENCH_TEMPER, "temper_" + temper.key())
                    .in(Stacks.slot(hard))
                    .out(Stacks.slot(tempered))
                    .temperature(temper.fromK())
                    .cond("temper_reheat", Arg.tr("temper.trtr." + temper.key()))
                    .cond("temper_at", Arg.temp(temper.fromK(), "temper.trtr." + temper.key()))
                    .cond(temper.toughness() >= 1.0 ? "temper_tough" : temper.retention() >= 0.9 ? "temper_hard" : "temper_balanced")
                    .build());
        }
        return entries;
    }

    // ---- 石灰

    public static List<ProcessEntry> lime() {
        List<ProcessEntry> entries = new ArrayList<>();
        for (ItemStack stone : itemsMatching(stack -> LimeModule.stoneOf(stack) != null)) {
            double first = Thresholds.lowest(t -> KilnHearthBlockEntity.result(stone, t) != null, SCAN_FROM_K, SCAN_TO_K);
            if (Double.isNaN(first)) continue;
            ProcessEntry.Builder entry = ProcessEntry.of(ProcessCategory.LIME, "burn_" + path(stone))
                    .in(Stacks.slot(stone))
                    .out(Stacks.slot(KilnHearthBlockEntity.result(stone, first)))
                    .temperature(first)
                    .cond("lime_burn", Arg.temp(first), Arg.num(KilnHearthBlockEntity.soakSeconds(stone)));
            for (double hot = first; hot <= 2400; hot += 10) {
                if (KilnHearthBlockEntity.result(stone, hot) == null) {
                    entry.cond("lime_dead_burnt", Arg.temp(hot));
                    break;
                }
            }
            entry.cond("lime_keep_dry");
            entries.add(entry.build());
        }
        // 消化：一只真的消化坑方块实体，加一桶水、投一份生石灰，立刻取与陈伏之后取。
        ItemStack quicklime = new ItemStack(LimeModule.QUICKLIME.get());
        for (boolean aged : new boolean[] {false, true}) {
            SlakingPitBlockEntity pit = new SlakingPitBlockEntity(BlockPos.ZERO, LimeModule.SLAKING_PIT.get().defaultBlockState());
            if (!pit.addBucket() || !pit.addLime(Compositions.of(quicklime), 0)) continue;
            ItemStack putty = pit.take(aged ? LimeRules.AGEING_TICKS : 0);
            ProcessEntry.Builder entry = ProcessEntry.of(ProcessCategory.LIME, aged ? "slake_aged" : "slake_fresh")
                    .in(Stacks.slot(quicklime))
                    .in(Stacks.slot(com.trtr.fluid.WaterPails.fullWooden()))
                    .out(Stacks.slot(putty))
                    .cond("lime_slake", Arg.num(LimeRules.SCALD_RADIUS));
            entry.cond(aged ? "lime_aged" : "lime_fresh", Arg.num(LimeRules.AGEING_TICKS / 20.0));
            entries.add(entry.build());
        }
        // 勾缝：砂浆物品自己的规则决定哪种砖变成哪种砌体。
        for (Block block : List.of(Blocks.BRICKS, LimeModule.REFRACTORY_BRICKS.get())) {
            Block target = MortarItem.mortared(block.defaultBlockState());
            if (target == null) continue;
            for (boolean hydraulic : new boolean[] {false, true}) {
                Item mortar = hydraulic ? LimeModule.HYDRAULIC_MORTAR.get() : LimeModule.LIME_MORTAR.get();
                entries.add(ProcessEntry.of(ProcessCategory.LIME, "mortar_" + path(new ItemStack(mortar)) + "_" + path(new ItemStack(block)))
                        .in(Stacks.slot(new ItemStack(block)))
                        .in(Stacks.slot(new ItemStack(mortar)))
                        .out(Stacks.slot(new ItemStack(target)))
                        .cond("mortar_apply")
                        .cond(hydraulic ? "mortar_hydraulic" : "mortar_cures", Arg.num(LimeRules.MORTAR_CURE_TICKS / 20.0))
                        .build());
            }
        }
        return entries;
    }

    // ---- 玻璃

    public static List<ProcessEntry> glass(RecipeManager recipes, HolderLookup.Provider registries) {
        List<ProcessEntry> entries = new ArrayList<>();
        List<ItemStack> batches = new ArrayList<>();
        batches.add(new ItemStack(LimeModule.GLASS_BATCH.get()));
        for (RecipeHolder<?> holder : recipes.getRecipes()) {
            ItemStack result = holder.value().getResultItem(registries);
            // 不带成分组件的配合料按默认成分算，与配方产出的同成分料是一回事，只列一次。
            if (result.is(LimeModule.GLASS_BATCH.get()) && batches.stream().noneMatch(other ->
                    KilnRules.sameComposition(Compositions.of(other), Compositions.of(result)))) {
                batches.add(result.copyWithCount(1));
            }
        }
        ItemStack sample = ItemStack.EMPTY;
        for (ItemStack batch : batches) {
            Mixture charge = Compositions.of(batch);
            if (!GlassRules.chargeable(charge)) continue;
            double fines = Thresholds.lowest(t -> GlassRules.fining(GlassRules.melt(charge, t), t), SCAN_FROM_K, 2000);
            double temperature = Double.isNaN(fines) ? 2000 : fines;
            Mixture melt = GlassRules.melt(charge, temperature);
            GlassRules.GlassType type = GlassRules.type(melt);
            ProcessEntry.Builder entry = ProcessEntry.of(ProcessCategory.GLASS, "melt_" + entries.size())
                    .in(Stacks.slot(batch))
                    .in(Stacks.slot(new ItemStack(LimeModule.BLOWPIPE.get())))
                    .temperature(temperature);
            if (Double.isNaN(fines)) {
                entry.cond("glass_never_fines", Arg.tr("glass.trtr.type." + type.key()));
            } else {
                entry.cond("glass_melt", Arg.temp(temperature), Arg.num(GlassRules.FINING_SECONDS));
                entry.cond("glass_result", Arg.tr("glass.trtr.type." + type.key()), Arg.tr("glass.trtr.color." + GlassRules.color(melt).key()));
            }
            if (!Double.isNaN(fines) && type.workable()) {
                Mixture gather = melt.scaled(Math.min(1.0, GlassRules.GATHER_MOL / melt.totalMoles()));
                List<ItemStack> ware = new ArrayList<>();
                for (Glassware.Shape shape : Glassware.Shape.values()) {
                    ware.add(Glassware.blown(shape, gather, GlassRules.Wall.EVEN));
                }
                if (sample.isEmpty()) sample = ware.get(0);
                entry.out(Stacks.slot(ware));
                entry.cond("glass_blow", Arg.num(GlassRules.EVEN_FROM_TICKS / 20.0, 1), Arg.num(GlassRules.THIN_FROM_TICKS / 20.0, 1));
                entry.cond("glass_unannealed");
            } else if (!Double.isNaN(fines)) {
                entry.cond("glass_unworkable");
            }
            entries.add(entry.build());
        }
        if (!sample.isEmpty()) {
            Mixture glass = Compositions.of(sample);
            List<ItemStack> raw = new ArrayList<>();
            List<ItemStack> done = new ArrayList<>();
            for (Glassware.Shape shape : Glassware.Shape.values()) {
                ItemStack blown = Glassware.blown(shape, glass, GlassRules.Wall.EVEN);
                raw.add(blown);
                done.add(Glassware.annealed(blown));
            }
            entries.add(ProcessEntry.of(ProcessCategory.GLASS, "anneal")
                    .in(Stacks.slot(raw))
                    .out(Stacks.slot(done))
                    .temperature(GlassRules.ANNEAL_K)
                    .cond("glass_anneal", Arg.temp(GlassRules.ANNEAL_K, "compat.trtr.word.below_red"), Arg.num(GlassRules.ANNEAL_SECONDS))
                    .cond("glass_anneal_oven", Arg.temp(AnnealingOvenBlockEntity.MAX_K))
                    .cond("glass_cylinder", Arg.num(Glassware.PANES_PER_CYLINDER))
                    .build());
        }
        return entries;
    }

    // ---- 捣矿、磨、锯

    public static List<ProcessEntry> machining() {
        List<ProcessEntry> entries = new ArrayList<>();
        for (ProcessorBlockEntity.Kind kind : ProcessorBlockEntity.Kind.values()) {
            String machine = kind.name().toLowerCase(java.util.Locale.ROOT);
            for (ItemStack input : itemsMatching(stack -> !kind.result(stack).isEmpty())) {
                entries.add(ProcessEntry.of(ProcessCategory.MACHINING, machine + "_" + path(input))
                        .in(Stacks.slot(input))
                        .out(Stacks.slot(kind.result(input)))
                        .cond("machine_kind", Arg.tr("block.trtr." + machine))
                        .cond("machine_power", Arg.num(kind.watts()), Arg.num(kind.seconds()))
                        .cond("machine_slow")
                        .build());
            }
        }
        entries.add(ProcessEntry.of(ProcessCategory.MACHINING, "vacuum_pump")
                .in(Stacks.slot(new ItemStack(ElectricModule.AIR_FILLED_LAMP.asItem())))
                .out(Stacks.slot(new ItemStack(ElectricModule.INCANDESCENT_LAMP.asItem())))
                .cond("machine_kind", Arg.tr("block.trtr.mercury_vacuum_pump"))
                .cond("machine_power", Arg.num(VacuumPumpBlockEntity.WATTS), Arg.num(VacuumPumpBlockEntity.SECONDS_PER_LAMP))
                .cond("machine_slow")
                .build());
        for (ItemStack input : itemsMatching(stack -> !Quern.result(stack).isEmpty())) {
            entries.add(ProcessEntry.of(ProcessCategory.MACHINING, "quern_" + path(input))
                    .in(Stacks.slot(input)).out(Stacks.slot(Quern.result(input))).cond("quern").build());
        }
        return entries;
    }

    // ---- 鞣皮：每种池液、每种能下池的皮各一条，结果问 TanningRules

    public static List<ProcessEntry> tanning() {
        List<ProcessEntry> entries = new ArrayList<>();
        for (TanningRules.Liquor liquor : TanningRules.Liquor.values()) {
            List<ItemStack> bath = switch (liquor) {
                case LIME -> List.of(new ItemStack(LimeModule.SLAKED_LIME.get()));
                case BARK -> List.of(new ItemStack(LifeModule.BARK.get(), LifeBlocks.TanningPitBlock.BARK_PER_BATH));
                case ALUM -> List.of(new ItemStack(LifeModule.ALUM.get()), new ItemStack(LifeModule.SALT.get()));
                case CHROME -> List.of(new ItemStack(ChromeSalts.CHROME_SALT.get()));
                case NONE, WATER -> List.of();
            };
            for (TanningRules.Hide hide : TanningRules.Hide.values()) {
                if (!TanningRules.accepts(liquor, hide)) continue;
                TanningRules.Hide done = TanningRules.result(liquor, hide, liquor.ticks());
                ProcessEntry.Builder entry = ProcessEntry.of(ProcessCategory.TANNING, liquor.name().toLowerCase(java.util.Locale.ROOT))
                        .in(Stacks.slot(new ItemStack(LifeBlocks.TanningPitBlock.itemOf(hide))));
                bath.forEach(stack -> entry.in(Stacks.slot(stack)));
                if (bath.isEmpty()) entry.cond("tan_water");
                else entry.cond("tan_bath", Arg.num(LifeBlocks.TanningPitBlock.CAPACITY));
                double days = liquor.ticks() / (double) TanningRules.TICKS_PER_DAY;
                if (days > 0) entry.cond("tan_days", Arg.num(days, days < 1 ? 2 : 0));
                else entry.cond("tan_rinse");
                entries.add(entry.out(Stacks.slot(new ItemStack(LifeBlocks.TanningPitBlock.itemOf(done)))).build());
            }
        }
        return entries;
    }

    // ---- 木工台

    public static List<ProcessEntry> woodworking() {
        List<ProcessEntry> entries = new ArrayList<>();
        for (WoodworkingRecipes.Recipe recipe : WoodworkingRecipes.all()) {
            ProcessEntry.Builder entry = ProcessEntry.of(ProcessCategory.WOODWORKING, recipe.id());
            for (WoodworkingRecipes.Input input : recipe.inputs()) {
                List<ItemStack> options = new ArrayList<>();
                for (ItemStack option : input.ingredient().getItems()) {
                    options.add(option.copyWithCount(input.count()));
                }
                entry.in(Stacks.slot(options));
            }
            entries.add(entry.out(Stacks.slot(recipe.output().get())).cond("woodworking_bench").build());
        }
        return entries;
    }

    // ---- 零活：蘸锡、熬果酱、过氧化氢漂白

    /** 一件带成分的晶体。 */
    private static ItemStack crystals(Substance substance, double mol) {
        return FluidItems.crystals(Mixture.of(Heat.AMBIENT_K, substance, mol));
    }

    public static List<ProcessEntry> handwork(HolderLookup.Provider registries) {
        List<ProcessEntry> entries = new ArrayList<>();
        for (ItemStack plain : itemsMatching(stack -> Provisions.dipped(stack) != null)) {
            entries.add(ProcessEntry.of(ProcessCategory.HANDWORK, "tin_" + path(plain))
                    .in(Stacks.slot(plain))
                    .in(Stacks.slot(new ItemStack(BronzeModule.TIN_INGOT.get())))
                    .out(Stacks.slot(new ItemStack(Provisions.dipped(plain))))
                    .cond("tin_dip", Arg.num(Provisions.MIN_TIN_PERCENT))
                    .cond("tin_dip_uses", Arg.num(Compositions.INGOT_MOL / Provisions.TIN_PER_DIP))
                    .build());
        }
        Provisions.Preserving preserving = new Provisions.Preserving(CraftingBookCategory.MISC);
        for (ItemStack pot : itemsMatching(Provisions::isPot)) {
            ItemStack preserve = preserving.assemble(CraftingInput.of(2, 2, List.of(pot, new ItemStack(Items.SWEET_BERRIES),
                    new ItemStack(Items.SWEET_BERRIES), new ItemStack(Items.SUGAR))), registries);
            if (preserve.isEmpty()) continue;
            ProcessEntry.Builder entry = ProcessEntry.of(ProcessCategory.HANDWORK, "preserve_" + path(pot))
                    .in(Stacks.slot(pot))
                    .in(Stacks.slot(new ItemStack(Items.SWEET_BERRIES, 2)))
                    .in(Stacks.slot(List.of(new ItemStack(Items.SUGAR), new ItemStack(Items.HONEY_BOTTLE))))
                    .out(Stacks.slot(preserve))
                    .cond("preserve_grid");
            if (preserve.getOrDefault(Provisions.VERDIGRIS.get(), false)) entry.cond("preserve_verdigris");
            entries.add(entry.build());
        }
        Map<Item, List<ItemStack>> dyed = new LinkedHashMap<>();
        for (ItemStack stack : itemsMatching(stack -> Bleaching.bleached(stack) != null)) {
            dyed.computeIfAbsent(Bleaching.bleached(stack), white -> new ArrayList<>()).add(stack);
        }
        ItemStack liquor = new ItemStack(FluidModule.item(VesselKind.GLAZED_JAR));
        FluidItems.setContent(liquor, Solution.of(200, LateChemSubstances.HYDROGEN_PEROXIDE, Bleaching.PEROXIDE_PER_PIECE));
        dyed.forEach((white, stacks) -> entries.add(ProcessEntry.of(ProcessCategory.HANDWORK, "bleach_" + path(new ItemStack(white)))
                .in(Stacks.slot(stacks))
                .in(Stacks.slot(liquor))
                .out(Stacks.slot(new ItemStack(white)))
                .cond("peroxide_bleach", Arg.num(Bleaching.PEROXIDE_PER_PIECE, 1))
                .build()));
        // Coils of overhead conductor: made in the grid, but the metal goes along with the coil (CoilRecipe).
        List<ItemStack> metals = List.of(new ItemStack(Items.COPPER_INGOT),
                ElectricModule.metal(Mixture.of(Heat.AMBIENT_K, com.trtr.chem.ElectricSubstances.ALUMINUM, Compositions.INGOT_MOL)));
        entries.add(ProcessEntry.of(ProcessCategory.HANDWORK, "conductor_coil").in(Stacks.slot(metals)).in(Stacks.slot(new ItemStack(ElectricModule.DRAW_PLATE.get())))
                .out(Stacks.slot(metals.stream().map(com.trtr.grid.CoilRecipe::coil).toList())).cond("coil_drawing").build());
        ItemStack aluminium = com.trtr.grid.CoilRecipe.coil(metals.get(1));
        entries.add(ProcessEntry.of(ProcessCategory.HANDWORK, "steel_cored_coil").in(Stacks.slot(aluminium.copyWithCount(com.trtr.grid.CoilRecipe.CORED)))
                .in(Stacks.slot(new ItemStack(com.trtr.ropeway.RopewayModule.WIRE_ROPE.get()))).out(Stacks.slot(com.trtr.grid.CoilRecipe.cored(aluminium)))
                .cond("coil_stranding").build());
        // Dies: four bars and a sample, cut out on the planer, then a few blows to a piece.
        ItemStack steel = com.trtr.forge.Workpieces.barOf(com.trtr.process.Steelmaking.pig(10, 0.6, 0.2, 0.5, 0));
        for (Item item : BuiltInRegistries.ITEM) {
            com.trtr.steel.Dies.Shape shape = com.trtr.steel.Dies.copied(new ItemStack(item));
            if (shape == null || !new ItemStack(item).is(shape.item())) continue;
            ItemStack blank = new ItemStack(com.trtr.steel.SteelModule.DIE_BLANK.get()), die = new ItemStack(com.trtr.steel.SteelModule.FORGING_DIE.get());
            blank.set(com.trtr.steel.SteelModule.DIE.get(), shape.key());
            die.set(com.trtr.steel.SteelModule.DIE.get(), shape.key());
            entries.add(ProcessEntry.of(ProcessCategory.FORGING, "die_blank_" + shape.key()).in(Stacks.slot(steel.copyWithCount(com.trtr.process.DieForging.DIE_BARS))).in(Stacks.slot(new ItemStack(item)))
                    .out(Stacks.slot(blank)).cond("die_blank").build());
            entries.add(ProcessEntry.of(ProcessCategory.FORGING, "die_forged_" + shape.key()).in(Stacks.slot(steel.copyWithCount(shape.bars()))).in(Stacks.slot(die))
                    .out(Stacks.slot(new ItemStack(item, shape.count()))).temperature(com.trtr.process.DieForging.MIN_K)
                    .cond("die_forged", Arg.temp(com.trtr.process.DieForging.MIN_K)).build());
        }
        ItemStack taps = new ItemStack(com.trtr.steel.SteelModule.TAPS_AND_DIES.get());
        entries.add(ProcessEntry.of(ProcessCategory.HANDWORK, "screwed_pipe").in(Stacks.slot(new ItemStack(ForgeModule.IRON_PIPE.get()))).in(Stacks.slot(taps))
                .out(Stacks.slot(new ItemStack(com.trtr.steel.SteelModule.SCREWED_PIPE.get()))).cond("threading").build());
        entries.add(ProcessEntry.of(ProcessCategory.HANDWORK, "taps_and_dies").in(Stacks.slot(steel.copy())).in(Stacks.slot(taps)).out(Stacks.slot(taps.copy())).cond("threading").build());
        // Pots off the wheel, and iron cast in sand.
        ItemStack clay = new ItemStack(TRTRItems.TEMPERED_CLAY.get());
        for (com.trtr.clay.PottersWheelBlockEntity.Pot pot : com.trtr.clay.PottersWheelBlockEntity.POTS) {
            ItemStack thrown = new ItemStack(pot.raw().get(), pot.count());
            entries.add(ProcessEntry.of(ProcessCategory.HANDWORK, "thrown_" + path(thrown)).in(Stacks.slot(clay.copyWithCount(pot.clay())))
                    .in(Stacks.slot(new ItemStack(com.trtr.clay.ClayModule.POTTERS_WHEEL.get()))).out(Stacks.slot(thrown)).cond("thrown").build());
        }
        for (com.trtr.process.CastForm form : com.trtr.process.CastForm.values()) {
            if (!form.sand()) continue;
            ItemStack mold = com.trtr.ironworks.IronworksModule.sandMold(form);
            entries.add(ProcessEntry.of(ProcessCategory.CASTING, "sand_mold_" + form.key()).in(Stacks.slot(new ItemStack(com.trtr.ironworks.IronworksModule.MOLDING_FLASK.get())))
                    .in(Stacks.slot(new ItemStack(com.trtr.ironworks.IronworksModule.MOLDING_SAND.get()))).in(Stacks.slot(com.trtr.ironworks.PatternItem.of(form)))
                    .out(Stacks.slot(mold)).cond("sand_mold").build());
            entries.add(ProcessEntry.of(ProcessCategory.CASTING, "sand_cast_" + form.key()).in(Stacks.slot(mold))
                    .in(Stacks.slot(new ItemStack(com.trtr.ironworks.IronworksModule.castingItem(com.trtr.process.CastForm.PIG), form.ingots())))
                    .out(Stacks.slot(new ItemStack(com.trtr.ironworks.IronworksModule.castingItem(form), form.count()))).cond("sand_cast", Arg.num(form.ingots())).build());
        }
        return entries;
    }

    // ---- 机床换的配件

    public static List<ProcessEntry> machineFittings() {
        ItemStack grinder = new ItemStack(BuiltInRegistries.ITEM.get(ResourceLocation.fromNamespaceAndPath(TRTR.MODID, "grinder")));
        return List.of(ProcessEntry.of(ProcessCategory.MACHINE_TOOLS, "grinder_wheel")
                .in(Stacks.slot(grinder))
                .in(Stacks.slot(crystals(LateChemSubstances.SILICON_CARBIDE, MachineToolBlockEntity.WHEEL_GRIT_MOL)))
                .out(Stacks.slot(grinder))
                .cond("grinder_wheel", Arg.num(MachineToolBlockEntity.WHEEL_GRIT_MOL), Arg.num(MachineToolBlockEntity.CARBORUNDUM_SPEED))
                .build());
    }

    private GameProcesses() {}
}
