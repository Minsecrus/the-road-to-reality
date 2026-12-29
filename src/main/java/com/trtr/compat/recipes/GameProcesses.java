package com.trtr.compat.recipes;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.function.Predicate;

import com.trtr.TRTR;
import com.trtr.TRTRBlocks;
import com.trtr.TRTRComponents;
import com.trtr.TRTRItems;
import com.trtr.block.entity.CrucibleFurnaceBlockEntity;
import com.trtr.bronze.BronzeModule;
import com.trtr.chem.Heat;
import com.trtr.chem.IronProperties;
import com.trtr.chem.MaterialProperties;
import com.trtr.chem.Mixture;
import com.trtr.chem.TRTRSubstances;
import com.trtr.component.Compositions;
import com.trtr.crafting.KilnRecipes;
import com.trtr.crafting.KnappingMenu;
import com.trtr.crafting.KnappingPattern;
import com.trtr.crafting.ToolAssemblyRecipe;
import com.trtr.forge.Blooms;
import com.trtr.forge.CarburisingBoxItem;
import com.trtr.forge.ForgeComponents;
import com.trtr.forge.ForgeModule;
import com.trtr.forge.Workpieces;
import com.trtr.item.HammerItem;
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
import com.trtr.process.ForgeHeat;
import com.trtr.process.Forging;
import com.trtr.process.GlassRules;
import com.trtr.process.KilnRules;
import com.trtr.process.LimeRules;
import com.trtr.process.OreDressing;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.item.crafting.RecipeManager;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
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
    private static final double SCAN_TO_K = 1600;

    private interface Section {
        List<ProcessEntry> build();
    }

    public static List<ProcessEntry> all(RecipeManager recipes, HolderLookup.Provider registries) {
        List<ProcessEntry> entries = new ArrayList<>();
        add(entries, "knapping", GameProcesses::knapping);
        add(entries, "kiln", () -> kiln(recipes, registries));
        add(entries, "crushing", GameProcesses::crushing);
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

    public static List<ProcessEntry> knapping() {
        int chips = Integer.bitCount(KnappingPattern.FULL) - Integer.bitCount(KnappingPattern.BLADE);
        return List.of(ProcessEntry.of(ProcessCategory.KNAPPING, "flint_blade")
                .in(Stacks.slot(itemsMatching(KnappingMenu::isFlint)))
                .out(Stacks.slot(new ItemStack(TRTRItems.FLINT_BLADE.get())))
                .cond("knap_chips", Arg.num(chips), Arg.num(Integer.bitCount(KnappingPattern.BLADE)))
                .cond("knap_edge")
                .cond("knap_ruin")
                .build());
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
            double first = Thresholds.lowest(t -> KilnRecipes.result(input, t) != null, SCAN_FROM_K, SCAN_TO_K);
            if (Double.isNaN(first)) continue;
            ItemStack atFirst = KilnRecipes.result(input, first);
            entries.add(kilnEntry(input, atFirst, first, entries.size()));
            // 更高的窑温下结果不同（先分解、后焙烧）：再列一条。
            ItemStack hottest = KilnRecipes.result(input, SCAN_TO_K);
            if (hottest != null && !ItemStack.matches(hottest, atFirst)) {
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
                Arg.temp(temperature), Arg.num(KilnRules.SOAK_SECONDS));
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
        Heat.Fuel bestFuel = null;
        int bestChimney = 0;
        double bestTarget = Double.MAX_VALUE;
        for (Heat.Fuel fuel : Heat.Fuel.values()) {
            for (int chimney = 0; chimney <= Heat.MAX_CHIMNEY; chimney++) {
                double target = Heat.kilnTarget(fuel, chimney);
                if (target > temperature && target < bestTarget) {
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

    private static Arg fuelName(Heat.Fuel fuel) {
        return Arg.tr(fuel == Heat.Fuel.CHARCOAL ? Items.CHARCOAL.getDescriptionId() : TRTRItems.FIREWOOD.get().getDescriptionId());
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
            int limit = MaterialProperties.copperWorkLimit(metal);
            ItemStack soft = Compositions.with(shape.head(), metal);
            ItemStack hard = soft.copy();
            hard.set(TRTRComponents.WORK_HARDENING.get(), limit);
            entries.add(ProcessEntry.of(ProcessCategory.COLD_WORKING, shape.key())
                    .in(Stacks.slot(soft))
                    .in(Stacks.slot(new ItemStack(TRTRItems.STONE_HAMMER.get())))
                    .out(Stacks.slot(hard))
                    .cond("cold_work_blows", Arg.num(limit))
                    .cond("cold_work_crack")
                    .cond("cold_work_anneal", Arg.temp(KilnRules.ANNEAL_K, "compat.trtr.word.below_red"))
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
                .cond("forge_weld_heat", Arg.temp(iron.weldFromK()), Arg.temp(iron.weldToK()))
                .cond("forge_burning", Arg.temp(iron.burnFromK()))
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
                    .in(Stacks.slot(new ItemStack(Items.WATER_BUCKET)))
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
                        .cond(hydraulic ? "mortar_hydraulic" : "mortar_cures", Arg.num(LimeRules.expectedCureSeconds()))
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

    private GameProcesses() {}
}
