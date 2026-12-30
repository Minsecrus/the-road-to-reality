package com.trtr.compat.kubejs;

import java.util.List;
import java.util.Map;
import java.util.OptionalDouble;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Predicate;

import com.trtr.chem.Mixture;
import com.trtr.chem.Reaction;
import com.trtr.chem.ScriptChemistry;
import com.trtr.chem.Substance;
import com.trtr.civ.DisabledRecipes;
import com.trtr.component.Compositions;
import com.trtr.crafting.KilnRecipes;
import com.trtr.mining.RockHardness;
import com.trtr.process.Crucible;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;

/**
 * 脚本能调用的全部功能（docs/029 KubeJS）。本类不引用 KubeJS，所以总是可以加载、可以直接测试；
 * KubeJS 插件把它的一个实例作为 {@code TRTR} 绑定交给脚本。
 *
 * 物品和方块一律用字符串写："minecraft:flint" 是单个 id，"#c:ingots/iron" 是标签。
 * 启动脚本运行时注册表还没填好，所以 id 只在规则真正被问到时才解析。
 */
public final class ScriptApi {
    public static final ScriptApi INSTANCE = new ScriptApi();

    private static final Set<ResourceLocation> STARTUP_DISABLED = ConcurrentHashMap.newKeySet();
    private static final Set<ResourceLocation> STARTUP_ENABLED = ConcurrentHashMap.newKeySet();
    private static final Set<ResourceLocation> SERVER_DISABLED = ConcurrentHashMap.newKeySet();
    private static final Set<ResourceLocation> SERVER_ENABLED = ConcurrentHashMap.newKeySet();
    private static volatile boolean serverScripts;
    private static boolean installed;

    /** 模组构造时调用一次：把脚本的配方增删接到禁用清单上。 */
    public static synchronized void install() {
        if (installed) return;
        installed = true;
        DisabledRecipes.registerAdjuster(ScriptApi::adjust);
    }

    static void adjust(Set<ResourceLocation> disabled) {
        disabled.addAll(STARTUP_DISABLED);
        disabled.removeAll(STARTUP_ENABLED);
        disabled.addAll(SERVER_DISABLED);
        disabled.removeAll(SERVER_ENABLED);
    }

    /** 服务端脚本每次重载前调用：清掉上一轮服务端脚本写的增删，之后的增删记在"服务端"名下。 */
    public static void beginServerScripts() {
        SERVER_DISABLED.clear();
        SERVER_ENABLED.clear();
        serverScripts = true;
    }

    public static void endServerScripts() {
        serverScripts = false;
    }

    /** 丢掉脚本写过的全部配方增删（测试用）。 */
    public static void resetRecipeEdits() {
        STARTUP_DISABLED.clear();
        STARTUP_ENABLED.clear();
        SERVER_DISABLED.clear();
        SERVER_ENABLED.clear();
        serverScripts = false;
    }

    // ---- (a) 物质与反应

    /** 定义物质；id 已存在时返回已有的。温度单位 K，密度 g/cm³，未知传 NaN（脚本里写 NaN）。 */
    public Substance substance(String id, String formula, double meltK, double boilK, int color, double density) {
        return ScriptChemistry.substance(id, formula, meltK, boilK, color, density);
    }

    public Substance substance(String id, String formula) {
        return substance(id, formula, Double.NaN, Double.NaN, 0xFFFFFF, Double.NaN);
    }

    /** 定义一条反应，不指定发生地（之后可用 {@link #addToCrucible}）。maxTempK 传 0 表示没有上限。 */
    public Reaction reaction(String id, Map<String, ? extends Number> reactants, Map<String, ? extends Number> products,
            double minTempK, double maxTempK) {
        return ScriptChemistry.reaction(id, reactants, products, minTempK, maxTempK, null);
    }

    public Reaction catalysedReaction(String id, Map<String, ? extends Number> reactants, Map<String, ? extends Number> products,
            double minTempK, double maxTempK, String catalyst) {
        return ScriptChemistry.reaction(id, reactants, products, minTempK, maxTempK, catalyst);
    }

    /** 定义反应并加进坩埚的反应表（排在已有反应之后）。 */
    public Reaction crucibleReaction(String id, Map<String, ? extends Number> reactants, Map<String, ? extends Number> products,
            double minTempK, double maxTempK) {
        Reaction reaction = reaction(id, reactants, products, minTempK, maxTempK);
        addToCrucible(reaction);
        return reaction;
    }

    public void addToCrucible(Reaction reaction) {
        synchronized (Crucible.class) {
            Crucible.setReactions(ScriptChemistry.appended(Crucible.reactions(), List.of(reaction)));
        }
    }

    /** 定义反应并加进陶窑的反应表（烧坯、焙烧矿石都用它），排在已有反应之后。 */
    public Reaction kilnReaction(String id, Map<String, ? extends Number> reactants, Map<String, ? extends Number> products,
            double minTempK, double maxTempK) {
        Reaction reaction = reaction(id, reactants, products, minTempK, maxTempK);
        addToKiln(reaction);
        return reaction;
    }

    public void addToKiln(Reaction reaction) {
        com.trtr.process.KilnRules.registerReaction(reaction);
        com.trtr.process.BronzeSmelting.registerKilnReaction(reaction);
    }

    /** 定义反应并加进石灰窑的反应表。 */
    public Reaction limeKilnReaction(String id, Map<String, ? extends Number> reactants, Map<String, ? extends Number> products,
            double minTempK, double maxTempK) {
        Reaction reaction = reaction(id, reactants, products, minTempK, maxTempK);
        addToLimeKiln(reaction);
        return reaction;
    }

    public void addToLimeKiln(Reaction reaction) {
        com.trtr.process.LimeRules.registerKilnReaction(reaction);
    }

    /** 定义反应并加进柴堆闷烧的反应表（每步有漏进来的氧气）。 */
    public Reaction heapReaction(String id, Map<String, ? extends Number> reactants, Map<String, ? extends Number> products,
            double minTempK, double maxTempK) {
        Reaction reaction = reaction(id, reactants, products, minTempK, maxTempK);
        addToHeap(reaction);
        return reaction;
    }

    public void addToHeap(Reaction reaction) {
        com.trtr.process.CharcoalHeap.registerReaction(reaction);
    }

    /** 把一种物质算进坩埚的金属相（能倒出来）。 */
    public void crucibleMetal(String substance) {
        Crucible.registerMetalPhase(ScriptChemistry.require(substance));
    }

    // ---- (b) 默认成分

    /** 不带成分组件的物品按这个成分算（mol/件）。 */
    public void composition(String item, Map<String, ? extends Number> amounts) {
        Predicate<ItemStack> matches = itemMatcher(item);
        Mixture mixture = ScriptChemistry.mixture(amounts);
        Compositions.registerDefault(stack -> matches.test(stack) ? mixture : null);
    }

    // ---- (c) 陶窑转变

    /** 窑温达到 minTempK 并保温后，input 变成同样数量的 output。 */
    public void kiln(String input, String output, double minTempK) {
        Predicate<ItemStack> matches = itemMatcher(input);
        ResourceLocation outputId = ResourceLocation.parse(output);
        KilnRecipes.register(new KilnRecipes.Rule() {
            @Override
            public boolean accepts(ItemStack stack) {
                return matches.test(stack);
            }

            @Override
            public ItemStack result(ItemStack stack, double temperatureK) {
                if (temperatureK < minTempK) return null;
                Item item = BuiltInRegistries.ITEM.getOptional(outputId).orElse(null);
                return item == null ? null : new ItemStack(item, stack.getCount());
            }
        });
    }

    // ---- (d) 硬度

    /** 岩石硬度（docs/003 的莫氏式标尺）。 */
    public void rockHardness(String block, double hardness) {
        Predicate<BlockState> matches = blockMatcher(block);
        RockHardness.registerRock(state -> matches.test(state) ? OptionalDouble.of(hardness) : OptionalDouble.empty());
    }

    /** 工具硬度。 */
    public void toolHardness(String item, double hardness) {
        Predicate<ItemStack> matches = itemMatcher(item);
        RockHardness.registerTool(stack -> matches.test(stack) ? OptionalDouble.of(hardness) : OptionalDouble.empty());
    }

    /** 工具的挖掘速度系数（与其他系数相乘）。 */
    public void toolSpeed(String item, double factor) {
        Predicate<ItemStack> matches = itemMatcher(item);
        RockHardness.registerSpeedFactor(stack -> matches.test(stack) ? factor : 1.0);
    }

    // ---- (e2) 后来的登记器（docs/034：KubeJS 绑定补缺）

    /** 把反应追加进容器的默认水溶液反应表（docs/027 FluidReactions.append）。 */
    public void addToAqueous(com.trtr.chem.Reaction reaction) {
        com.trtr.chem.FluidReactions.append(reaction);
    }

    /** 物质的溶解度：g/100 g 水，293 K 与 373 K 两点（docs/027）。deliquescent：潮解。 */
    public void solubility(String substance, double cold, double hot, boolean deliquescent) {
        com.trtr.chem.Substance subject = com.trtr.chem.TRTRSubstances.byId(substance);
        if (subject == null) throw new IllegalArgumentException("unknown substance " + substance);
        com.trtr.chem.Solubility.register(subject, cold, hot, deliquescent);
    }

    public void solubility(String substance, double cold, double hot) {
        solubility(substance, cold, hot, false);
    }

    /** 捣矿机的新规则：input 一件进去，output 出来（物品 id 或 #标签 → 物品 id）。 */
    public void stamping(String input, String output, int count) {
        Predicate<ItemStack> matches = itemMatcher(input);
        Item product = item(output);
        com.trtr.power.PowerRecipes.registerStamping(stack -> matches.test(stack) ? new ItemStack(product, count) : null);
    }

    /** 磨盘的新规则。 */
    public void milling(String input, String output, int count) {
        Predicate<ItemStack> matches = itemMatcher(input);
        Item product = item(output);
        com.trtr.power.PowerRecipes.registerMilling(stack -> matches.test(stack) ? new ItemStack(product, count) : null);
    }

    /** 锯的新规则。 */
    public void sawing(String input, String output, int count) {
        Predicate<ItemStack> matches = itemMatcher(input);
        Item product = item(output);
        com.trtr.power.PowerRecipes.registerSawing(stack -> matches.test(stack) ? new ItemStack(product, count) : null);
    }

    /** 石磨盘（生活模块）能碾的东西。 */
    public void quern(String input, String output, int count) {
        Item in = item(input);
        Item product = item(output);
        com.trtr.life.Quern.register(() -> in, () -> new ItemStack(product, count));
    }

    /** 物品的价值路线（docs/021 经济）：原料（物品 id → 件数）加工时，出 count 件产品，从 fromLevel 级起可用。 */
    public void economyRoute(String product, int count, Map<String, ? extends Number> inputs, double labourHours, int fromLevel) {
        Map<String, Double> amounts = new java.util.LinkedHashMap<>();
        inputs.forEach((id, number) -> amounts.put(id, number.doubleValue()));
        com.trtr.process.Economy.registerRoute(com.trtr.process.Economy.Route.of(
                "kubejs/" + product, product, count, amounts, labourHours, Map.of(), fromLevel));
    }

    private static Item item(String id) {
        Item found = BuiltInRegistries.ITEM.get(ResourceLocation.parse(id));
        if (found == Items.AIR) throw new IllegalArgumentException("unknown item " + id);
        return found;
    }

    // ---- (f) 配方禁用清单

    /** 禁用一条配方（配方 id）。启动脚本里写的一直有效；服务端脚本里写的随 /reload 重算。 */
    public void disableRecipe(String recipe) {
        (serverScripts ? SERVER_DISABLED : STARTUP_DISABLED).add(ResourceLocation.parse(recipe));
    }

    /** 把一条配方从禁用清单里拿掉（包括数据包里列出的）。 */
    public void enableRecipe(String recipe) {
        (serverScripts ? SERVER_ENABLED : STARTUP_ENABLED).add(ResourceLocation.parse(recipe));
    }

    /** 最近一次重载后实际生效的禁用清单。 */
    public Set<ResourceLocation> disabledRecipes() {
        return DisabledRecipes.current();
    }

    // ---- 解析

    static Predicate<ItemStack> itemMatcher(String spec) {
        if (spec.startsWith("#")) {
            TagKey<Item> tag = TagKey.create(Registries.ITEM, ResourceLocation.parse(spec.substring(1)));
            return stack -> stack.is(tag);
        }
        ResourceLocation id = ResourceLocation.parse(spec);
        return stack -> !stack.isEmpty() && id.equals(BuiltInRegistries.ITEM.getKey(stack.getItem()));
    }

    static Predicate<BlockState> blockMatcher(String spec) {
        if (spec.startsWith("#")) {
            TagKey<Block> tag = TagKey.create(Registries.BLOCK, ResourceLocation.parse(spec.substring(1)));
            return state -> state.is(tag);
        }
        ResourceLocation id = ResourceLocation.parse(spec);
        return state -> id.equals(BuiltInRegistries.BLOCK.getKey(state.getBlock()));
    }

    private ScriptApi() {}
}
