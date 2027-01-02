package com.trtr.forge;

import com.trtr.TRTRComponents;
import com.trtr.chem.AlloySteel;
import com.trtr.chem.Element;
import com.trtr.chem.Heat;
import com.trtr.chem.IronProperties;
import com.trtr.chem.IronProperties.Family;
import com.trtr.chem.IronProperties.Quench;
import com.trtr.chem.IronProperties.Treatment;
import com.trtr.chem.Mixture;
import com.trtr.chem.TRTRSubstances;
import com.trtr.component.Composition;
import com.trtr.component.Compositions;
import com.trtr.forge.ForgeComponents.Stock;
import com.trtr.forge.ForgeComponents.Temperature;
import com.trtr.process.Carburising;
import com.trtr.process.Carburising.Profile;
import com.trtr.process.ForgeHeat;
import com.trtr.process.Forging;
import com.trtr.process.Forging.Product;
import com.trtr.process.Forging.State;
import net.minecraft.network.chat.Component;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

/**
 * 铁件的读写：把物品上的组件翻译成规则（process、chem）用的数值，再把规则的结果写回去。
 * 成分组件是物料的账本；渣量、含碳分布两个组件改动时同步改成分。
 */
public final class Workpieces {
    /** 没有成分组件的熟铁（如创造模式取出的）按 0.05% 碳算。 */
    public static final double WROUGHT_CARBON_PERCENT = 0.05;

    // —— 用旧了 ——

    /** 刀刃钝了、丝杠的牙磨松了几成。磨多快由 process.Wear 算。 */
    public static double wear(ItemStack stack) {
        return stack.getOrDefault(ForgeComponents.WEAR.get(), 0F);
    }

    /** 记到一成为止，差不多的还能叠在一起；没磨过的不带。 */
    public static void setWear(ItemStack stack, double share) {
        float tenths = Math.round(10 * Math.clamp(share, 0, 1)) / 10F;
        if (tenths <= 0) stack.remove(ForgeComponents.WEAR.get());
        else stack.set(ForgeComponents.WEAR.get(), tenths);
    }

    // —— 分类 ——

    public static boolean isPiece(ItemStack stack) {
        return stack.getItem() instanceof HotItem;
    }

    public static boolean isBloom(ItemStack stack) {
        return stack.is(ForgeModule.IRON_BLOOM.get());
    }

    public static boolean isBar(ItemStack stack) {
        return stack.is(ForgeModule.WROUGHT_IRON_BAR.get());
    }

    public static boolean isPlate(ItemStack stack) {
        return stack.is(ForgeModule.IRON_PLATE.get());
    }

    /** 铁条或铁板：可以锻打成形的坯料。 */
    public static boolean isStock(ItemStack stack) {
        return isBar(stack) || isPlate(stack);
    }

    private static final java.util.List<java.util.function.Function<ItemStack, ItemStack>> STOCK_SOURCES =
            new java.util.concurrent.CopyOnWriteArrayList<>();

    /**
     * 扩展点：别的模块的钢锭（合金钢锭）进锻炉时换成一根带同样成分的条料。规则对一件物品返回条料，不认返回 null。
     */
    public static void registerStockSource(java.util.function.Function<ItemStack, ItemStack> rule) {
        STOCK_SOURCES.add(rule);
    }

    /** 一件外来的钢锭对应的条料；本来就是工件或不认得返回空。 */
    public static ItemStack stockFrom(ItemStack stack) {
        if (stack.isEmpty() || isPiece(stack)) return ItemStack.EMPTY;
        for (var rule : STOCK_SOURCES) {
            ItemStack bar = rule.apply(stack);
            if (bar != null && !bar.isEmpty()) return com.trtr.ironworks.Castings.with(bar, com.trtr.ironworks.Castings.flaw(stack));
        }
        return ItemStack.EMPTY;
    }

    /** 一根条料，成分照给的钢（合金元素都留着），含碳均匀，不夹渣。 */
    public static ItemStack barOf(Mixture steel) {
        ItemStack bar = new ItemStack(ForgeModule.WROUGHT_IRON_BAR.get());
        setComposition(bar, steel.atTemperature(Heat.AMBIENT_K));
        bar.set(ForgeComponents.CARBON.get(), Profile.uniform(IronProperties.carbonPercent(steel)));
        return bar;
    }

    public static boolean isIronTool(ItemStack stack) {
        return ToolKind.ofTool(stack) != null;
    }

    /** 锻打成品对应的物品。 */
    public static Item itemOf(Product product) {
        ToolKind kind = ToolKind.ofProduct(product);
        if (kind != null) return kind.head();
        return switch (product) {
            case NAILS -> ForgeModule.IRON_NAILS.get();
            case PLATE -> ForgeModule.IRON_PLATE.get();
            case PIPE -> ForgeModule.IRON_PIPE.get();
            case CHAIN -> ForgeModule.IRON_CHAIN.get();
            case ANVIL -> ForgeModule.IRON_ANVIL_ITEM.get();
            default -> {
                if (!PRODUCT_ITEMS.containsKey(product)) throw new IllegalStateException("No item for " + product);
                yield PRODUCT_ITEMS.get(product).get();
            }
        };
    }

    private static final java.util.Map<Product, java.util.function.Supplier<? extends Item>> PRODUCT_ITEMS = new java.util.concurrent.ConcurrentHashMap<>();

    /** 扩展点：别的模块的锻件（甲片）用哪件物品。物品要是 {@link HotItem}。 */
    public static void registerProduct(Product product, java.util.function.Supplier<? extends Item> item) {
        PRODUCT_ITEMS.put(product, item);
    }

    /** 这件物品是哪种锻打成品；不是则返回 null。 */
    public static Product productOf(ItemStack stack) {
        ToolKind kind = ToolKind.ofHead(stack);
        if (kind == null) kind = ToolKind.ofTool(stack);
        if (kind != null) return kind.product();
        if (stack.is(ForgeModule.IRON_NAILS.get())) return Product.NAILS;
        if (stack.is(ForgeModule.IRON_PLATE.get())) return Product.PLATE;
        if (stack.is(ForgeModule.IRON_PIPE.get())) return Product.PIPE;
        if (stack.is(ForgeModule.IRON_CHAIN.get())) return Product.CHAIN;
        if (stack.is(ForgeModule.IRON_ANVIL_ITEM.get())) return Product.ANVIL;
        for (var entry : PRODUCT_ITEMS.entrySet()) {
            if (stack.is(entry.getValue().get())) return entry.getKey();
        }
        return null;
    }

    /** 不带成分组件时的默认成分：按用料算的熟铁。别的物品返回 null。 */
    public static Mixture defaultComposition(ItemStack stack) {
        double bars;
        Product product = productOf(stack);
        if (isBar(stack)) {
            bars = stock(stack).bars();
        } else if (product != null) {
            bars = (product.stock() == Forging.Stock.PLATE ? Product.PLATE.bars() : product.bars()) / (double) product.count();
        } else if (isBloom(stack)) {
            return Blooms.typical(2.5 * Forging.BAR_MOL);
        } else if (stack.is(ForgeModule.IRON_SCRAP.get())) {
            bars = 0.5;
        } else {
            return null;
        }
        return wroughtIron(bars * Forging.BAR_MOL);
    }

    public static Mixture wroughtIron(double ironMol) {
        return IronProperties.withCarbonPercent(Mixture.of(Heat.AMBIENT_K, TRTRSubstances.IRON, ironMol), WROUGHT_CARBON_PERCENT);
    }

    // —— 温度 ——

    public static double temperature(ItemStack stack, long gameTime) {
        Temperature temperature = stack.get(ForgeComponents.TEMPERATURE.get());
        return temperature == null ? Heat.AMBIENT_K : temperature.at(gameTime);
    }

    /** 温带晴天里的热工件；知道它在哪儿时用下面那个。 */
    public static void setTemperature(ItemStack stack, double temperatureK, long gameTime) {
        setTemperature(stack, temperatureK, gameTime, Heat.AMBIENT_K);
    }

    /** ambientK：它从这一刻起在几度的空气里凉。 */
    public static void setTemperature(ItemStack stack, double temperatureK, long gameTime, double ambientK) {
        if (temperatureK > Math.max(Heat.AMBIENT_K, ambientK) + 1) {
            stack.set(ForgeComponents.TEMPERATURE.get(), new Temperature((float) temperatureK, gameTime, Math.round(ambientK)));
        } else {
            stack.remove(ForgeComponents.TEMPERATURE.get());
        }
    }

    /**
     * 刚从 pos 这座炉子里出来的东西（铸件、渣、生铁、钢条都一样）：记下此刻的温度，从这一刻起在那里的空气里凉。
     * 谁先用到谁算，放着不管也照凉（{@link Temperature}）。
     */
    public static ItemStack hot(ItemStack stack, double temperatureK, @org.jetbrains.annotations.Nullable net.minecraft.world.level.Level level,
            net.minecraft.core.BlockPos pos) {
        if (level != null && !stack.isEmpty()) {
            setTemperature(stack, temperatureK, level.getGameTime(), com.trtr.fluid.Atmosphere.ambientK(level, pos));
        }
        return stack;
    }

    /** 这一件此刻的料：成分连着它的冷热。没记温度的当和周围一样。 */
    public static Mixture contents(ItemStack stack, long gameTime, double ambientK) {
        return Compositions.of(stack).atTemperature(stack.has(ForgeComponents.TEMPERATURE.get()) ? temperature(stack, gameTime) : ambientK);
    }

    public static boolean tooHotToTouch(double temperatureK) {
        return temperatureK >= ForgeHeat.SAFE_TO_TOUCH_K;
    }

    public static ForgeHeat.Zone zone(ItemStack stack, long gameTime) {
        return ForgeHeat.zone(carbon(stack).mean(), temperature(stack, gameTime));
    }

    // —— 状态 ——

    public static State state(ItemStack stack) {
        return stack.getOrDefault(ForgeComponents.FORGE_STATE.get(), State.ZERO);
    }

    public static void setState(ItemStack stack, State state) {
        if (state.isZero()) {
            stack.remove(ForgeComponents.FORGE_STATE.get());
        } else {
            stack.set(ForgeComponents.FORGE_STATE.get(), state);
        }
    }

    public static Stock stock(ItemStack stack) {
        return stack.getOrDefault(ForgeComponents.STOCK.get(), Stock.SINGLE);
    }

    public static void setStock(ItemStack stack, Stock stock) {
        if (stock.equals(Stock.SINGLE)) {
            stack.remove(ForgeComponents.STOCK.get());
        } else {
            stack.set(ForgeComponents.STOCK.get(), stock);
        }
    }

    public static void setWorkHardening(ItemStack stack, int count) {
        if (count <= 0) {
            stack.remove(TRTRComponents.WORK_HARDENING.get());
        } else {
            stack.set(TRTRComponents.WORK_HARDENING.get(), count);
        }
    }

    // —— 渣 ——

    public static double slag(ItemStack stack) {
        Float slag = stack.get(ForgeComponents.SLAG.get());
        return slag != null ? slag : IronProperties.slagPercent(Compositions.of(stack));
    }

    /** 把渣量调到给定质量百分数：成分里的渣相按比例减少，金属不动。 */
    public static void setSlag(ItemStack stack, double percent) {
        float rounded = Math.round(Math.max(0, percent) * 100.0) / 100.0F;
        setComposition(stack, IronProperties.withSlagPercent(Compositions.of(stack), percent));
        if (rounded <= 0) {
            stack.remove(ForgeComponents.SLAG.get());
        } else {
            stack.set(ForgeComponents.SLAG.get(), rounded);
        }
    }

    public static void setComposition(ItemStack stack, Mixture mixture) {
        stack.set(TRTRComponents.COMPOSITION.get(), Composition.of(mixture.withoutGases()));
    }

    // —— 碳与热处理 ——

    public static Profile carbon(ItemStack stack) {
        Profile profile = stack.get(ForgeComponents.CARBON.get());
        return profile != null ? profile : Profile.uniform(IronProperties.carbonPercent(Compositions.of(stack)));
    }

    /** 写入含碳分布，并把成分里的碳调到平均含碳量。 */
    public static void setCarbon(ItemStack stack, Profile profile) {
        setComposition(stack, IronProperties.withCarbonPercent(Compositions.of(stack), profile.mean()));
        stack.set(ForgeComponents.CARBON.get(), profile);
    }

    public static Treatment treatment(ItemStack stack) {
        return stack.getOrDefault(ForgeComponents.TREATMENT.get(), Treatment.NONE);
    }

    public static void setTreatment(ItemStack stack, Treatment treatment) {
        if (treatment.hardened() || treatment.coarse()) {
            stack.set(ForgeComponents.TREATMENT.get(), treatment);
        } else {
            stack.remove(ForgeComponents.TREATMENT.get());
        }
    }

    // —— 属性（docs/017）——

    public static double hardness(ItemStack stack) {
        Mixture mixture = Compositions.of(stack);
        Treatment treatment = treatment(stack);
        // 合金元素的硬度项按含量比例加（017）：块炼铁里那点锰也算；铬钢油淬就淬透，高速钢、高锰钢各有各的热处理。
        double hardness = IronProperties.hardness(carbon(stack).surface(), AlloySteel.effective(mixture, treatment), Compositions.workHardening(stack))
                + AlloySteel.hardnessBonus(mixture);
        // 高锰钢挨了砸才硬：锹每一下都往石子里砸，刀剑的刃口碰不出这层硬皮。
        return ToolKind.ofTool(stack) == ToolKind.SHOVEL && AlloySteel.isManganese(mixture) ? hardness + AlloySteel.IMPACT_HARDENING : hardness;
    }

    /** 芯子多硬：渗过碳的外面硬、里面软，别的里外一样。 */
    public static double coreHardness(ItemStack stack) {
        Profile profile = carbon(stack);
        Treatment treatment = treatment(stack);
        int worked = Compositions.workHardening(stack);
        return hardness(stack) - IronProperties.hardness(profile.surface(), treatment, worked) + IronProperties.hardness(profile.core(), treatment, worked);
    }

    /** 韧性按芯部含碳算；泡钢未均匀化时按表面算并打折。cold：是否在寒冷处（冷脆）。 */
    public static double toughness(ItemStack stack, boolean cold) {
        Mixture mixture = Compositions.of(stack);
        Profile profile = carbon(stack);
        double toughness = IronProperties.toughness(AlloySteel.effectiveToughness(mixture, treatment(stack)), slag(stack),
                IronProperties.metalWeightPercent(mixture, Element.P), IronProperties.metalWeightPercent(mixture, Element.S),
                IronProperties.metalWeightPercent(mixture, Element.MN), profile.blister() ? profile.surface() : profile.core(),
                cold, false);
        if (AlloySteel.isAlloySteel(mixture)) {
            toughness = Math.min(IronProperties.MAX_TOUGHNESS, toughness + AlloySteel.toughnessBonus(mixture));
        }
        return profile.blister() ? Math.max(IronProperties.MIN_TOUGHNESS, toughness * Carburising.BLISTER_TOUGHNESS) : toughness;
    }

    /** 来回弯着用扛得住正火中碳钢几倍的劲（{@link IronProperties#endurance}）：看表面的硬度，所以渗过碳的轴、调过质的轴都比退火的经用。 */
    public static double endurance(ItemStack stack) {
        return IronProperties.endurance(hardness(stack));
    }

    public static Family family(ItemStack stack) {
        return Family.of(carbon(stack).surface());
    }

    /** 合金钢族（017 工具数值表）：是钢（表面含碳 ≥ 0.3%），合金元素合计 ≥ 1%。 */
    public static boolean isAlloySteel(ItemStack stack) {
        return family(stack) == Family.STEEL && AlloySteel.isAlloySteel(Compositions.of(stack));
    }

    /** 合金钢的牌号；熟铁、碳钢返回 null。 */
    @org.jetbrains.annotations.Nullable
    public static AlloySteel.Grade grade(ItemStack stack) {
        return family(stack) == Family.STEEL ? AlloySteel.grade(Compositions.of(stack)) : null;
    }

    public static int durability(ItemStack stack, double toolFactor) {
        int sound = isAlloySteel(stack) ? AlloySteel.durability(Compositions.of(stack), toughness(stack, false), toolFactor)
                : IronProperties.durability(family(stack), toughness(stack, false), toolFactor);
        return Math.max(1, (int) Math.round(sound * com.trtr.process.Soundness.keeps(com.trtr.ironworks.Castings.flaw(stack).voids())));
    }

    /** 挖掘速度：族基础速度 × (1 + 0.1 × (H − 族基准))；合金钢取 8.0 / 7.5，高锰钢的锹 12。 */
    public static double miningSpeed(ItemStack stack) {
        if (ToolKind.ofTool(stack) == ToolKind.SHOVEL && AlloySteel.isManganese(Compositions.of(stack))) return AlloySteel.MANGANESE_SPEED;
        return isAlloySteel(stack) ? AlloySteel.miningSpeed(hardness(stack))
                : IronProperties.miningSpeed(family(stack), hardness(stack));
    }

    /** 每一锤的热脆开裂概率：硫、铜、锡。 */
    public static double hotShortness(ItemStack stack) {
        return com.trtr.process.Residuals.redShort(Compositions.of(stack));
    }

    public static String appearance(ItemStack stack) {
        return IronProperties.appearance(carbon(stack).surface(), treatment(stack), slag(stack),
                IronProperties.metalWeightPercent(Compositions.of(stack), Element.P));
    }

    /** 名字随材质变：泡钢、钢、合金钢的牌号。 */
    public static Component name(ItemStack stack, String descriptionId) {
        AlloySteel.Grade grade = grade(stack);
        if (grade != null && !isBloom(stack) && !stack.is(ForgeModule.IRON_SCRAP.get())) {
            return Component.translatable(descriptionId + ".alloy", Component.translatable("steel.trtr." + grade.key()));
        }
        Profile profile = carbon(stack);
        if (isBloom(stack) || stack.is(ForgeModule.IRON_SCRAP.get())) {
            return Component.translatable(descriptionId);
        }
        if (profile.blister()) {
            return Component.translatable(isBar(stack) ? descriptionId + ".blister" : descriptionId + ".steel");
        }
        return Component.translatable(profile.surface() >= IronProperties.STEEL_CARBON ? descriptionId + ".steel" : descriptionId);
    }

    // —— 工序 ——

    /** 报废：裂了、烧坏了。金属还在，成了碎铁。 */
    public static ItemStack scrap(ItemStack piece) {
        ItemStack scrap = new ItemStack(ForgeModule.IRON_SCRAP.get(), piece.getCount());
        setComposition(scrap, Compositions.of(piece));
        Temperature temperature = piece.get(ForgeComponents.TEMPERATURE.get());
        if (temperature != null) {
            scrap.set(ForgeComponents.TEMPERATURE.get(), temperature);
        }
        return scrap;
    }

    /**
     * 工件在火里过一秒：升温；到再结晶温度冷加工硬化清零；淬过的件记下回火温度，
     * 重新烧到奥氏体化温度则淬火作废，粗了的晶粒也重新长细；再热晶粒又粗；过烧则钢报废、熟铁烧损 5%。返回留在炉里的物品。
     * 没有温度记录的冷件从 ambientK 起步。
     */
    public static ItemStack heatStep(ItemStack piece, double fireK, long gameTime, double ambientK) {
        // The clock on the piece cools it in the open; during the second it has just spent in the fire it does not cool.
        // (Counting both, a piece in a 1550 K fire stalled near 1090 K and never reached a welding heat.)
        double before = piece.has(ForgeComponents.TEMPERATURE.get()) ? temperature(piece, gameTime - ForgeHeat.STEP_TICKS) : ambientK;
        double temperature = ForgeHeat.inFire(before, fireK);
        setTemperature(piece, temperature, gameTime, ambientK);
        if (temperature >= ForgeHeat.ANNEAL_K) {
            setWorkHardening(piece, 0);
        }
        Treatment treatment = treatment(piece);
        // Through cherry red the grains form anew, small (that is all normalising is); left too hot they grow.
        if (temperature >= ForgeHeat.COARSENS_K) setTreatment(piece, Treatment.OVERHEATED);
        else if (temperature >= ForgeHeat.AUSTENITE_K) setTreatment(piece, treatment.coarse() && before >= ForgeHeat.AUSTENITE_K ? Treatment.OVERHEATED : Treatment.NONE);
        else setTreatment(piece, treatment.heatedTo(temperature));
        ForgeHeat.Windows windows = ForgeHeat.windows(carbon(piece).mean());
        if (temperature > windows.burnFromK() && !piece.is(ForgeModule.IRON_SCRAP.get())) {
            if (windows.ruinedByBurning()) {
                return scrap(piece);
            }
            Mixture left = Compositions.of(piece).scaled(1 - ForgeHeat.BURN_LOSS_PER_SECOND);
            if (IronProperties.ironMol(left) * piece.getCount() < 1) {
                return ItemStack.EMPTY;
            }
            setComposition(piece, left);
        }
        return piece;
    }

    public enum QuenchResult { TOO_COLD, HARDENED, CRACKED }

    public record Quenched(ItemStack stack, QuenchResult result) {}

    /** 淬入介质：到了奥氏体化温度才淬得硬；高碳钢入水可能淬裂。无论如何都凉了。 */
    public static Quenched quench(ItemStack piece, Quench medium, long gameTime, RandomSource random) {
        double temperature = temperature(piece, gameTime);
        ItemStack cooled = piece.copy();
        cooled.remove(ForgeComponents.TEMPERATURE.get());
        if (temperature < ForgeHeat.AUSTENITE_K || !medium.hardens()) {
            return new Quenched(cooled, QuenchResult.TOO_COLD);
        }
        if (random.nextDouble() < AlloySteel.crackChance(Compositions.of(piece), carbon(piece).surface(), medium)) {
            return new Quenched(scrap(cooled), QuenchResult.CRACKED);
        }
        setTreatment(cooled, new Treatment(medium, 0, treatment(piece).coarse()));
        setWorkHardening(cooled, 0);
        com.trtr.fit.Parts.warp(cooled, medium);
        return new Quenched(cooled, QuenchResult.HARDENED);
    }

    /** 把工件（坯料或工具头）变成另一种物品，带上成分、含碳分布、渣量和温度；每件分到 1/count 的物料。 */
    public static ItemStack convert(ItemStack piece, Item item, int count) {
        ItemStack result = new ItemStack(item, count);
        Mixture each = Compositions.of(piece).scaled(1.0 / count);
        setComposition(result, each);
        copy(piece, result, ForgeComponents.CARBON.get());
        copy(piece, result, ForgeComponents.SLAG.get());
        // What is forged or rolled hot is kneaded fine again, however coarse it went in.
        Treatment treatment = treatment(piece);
        setTreatment(result, new Treatment(treatment.quench(), treatment.temperK()));
        copy(piece, result, ForgeComponents.TEMPERATURE.get());
        // Hot working closes clean blowholes in mild steel; the pipe of an ingot head stays in as a seam.
        com.trtr.ironworks.Castings.with(result, com.trtr.process.SteelCasting.worked(com.trtr.ironworks.Castings.flaw(piece), carbon(piece).mean()));
        return result;
    }

    static <T> void copy(ItemStack from, ItemStack to, net.minecraft.core.component.DataComponentType<T> type) {
        T value = from.get(type);
        if (value != null) {
            to.set(type, value);
        }
    }

    private Workpieces() {}
}
