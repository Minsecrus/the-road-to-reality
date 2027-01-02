package com.trtr.crafting;

import com.trtr.TRTRComponents;
import com.trtr.TRTRItems;
import com.trtr.chem.Mixture;
import com.trtr.component.Composition;
import com.trtr.component.Compositions;
import com.trtr.process.KilnRules;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/**
 * 陶窑里物品的转变（docs/012 陶窑表）。结果由 process.KilnRules 的化学求解决定，
 * 这里只把"成分变了""烧到了哪一级"翻译成物品。后续迁移为数据（023 kiln_recipe）。
 */
public final class KilnRecipes {
    private static final double HOTTEST_K = 1500;
    /** 远古残骸烧成下界合金碎片（原版的熔炉配方由陶窑接手）：木炭窑不加烟囱就够。 */
    private static final double DEBRIS_K = 1250;

    /** 扩展点：模块登记自己的窑内转变。 */
    public interface Rule {
        boolean accepts(ItemStack stack);

        /** 该窑温下保温后的结果；没有变化返回 null。数量与输入相同。 */
        ItemStack result(ItemStack stack, double temperatureK);
    }

    /** 扩展点：风门关死、窑里闷着烧（全是 CO）时才有的转变，先于平常的规则。没有变化返回 null，不挡后面的。 */
    private static final java.util.List<Rule> SMOTHERED = new java.util.concurrent.CopyOnWriteArrayList<>();

    public static void registerSmothered(Rule rule) {
        SMOTHERED.add(rule);
    }

    /** 闷着烧的窑里会变成什么：要空气的转变（焙烧脱硫）不进行，还原性的转变照 {@link #registerSmothered}。 */
    public static ItemStack smotheredResult(ItemStack stack, double temperatureK) {
        for (Rule rule : SMOTHERED) {
            ItemStack reduced = !stack.isEmpty() && rule.accepts(stack) ? rule.result(stack, temperatureK) : null;
            if (reduced != null) return reduced;
        }
        ItemStack fired = result(stack, temperatureK);
        return fired == null || KilnRules.needsAir(Compositions.of(stack), Compositions.of(fired)) ? null : fired;
    }

    private static final java.util.List<Rule> RULES = new java.util.concurrent.CopyOnWriteArrayList<>();

    public static void register(Rule rule) {
        RULES.add(rule);
    }

    /** 扩展点：窑里一格物品转变的那一刻通知（排烟、毒烟由模块自己处理）。before、after 都是整格，数量相同。 */
    public interface FiredListener {
        void fired(net.minecraft.world.level.Level level, net.minecraft.core.BlockPos pos, ItemStack before, ItemStack after);
    }

    private static final java.util.List<FiredListener> FIRED_LISTENERS = new java.util.concurrent.CopyOnWriteArrayList<>();

    public static void registerFiredListener(FiredListener listener) {
        FIRED_LISTENERS.add(listener);
    }

    /** 由窑的方块实体在替换物品之前调用。 */
    public static void notifyFired(net.minecraft.world.level.Level level, net.minecraft.core.BlockPos pos,
            ItemStack before, ItemStack after) {
        for (FiredListener listener : FIRED_LISTENERS) {
            listener.fired(level, pos, before, after);
        }
    }

    /** 该物品能否放进窑。 */
    public static boolean accepts(ItemStack stack) {
        for (Rule rule : RULES) {
            if (rule.accepts(stack)) return true;
        }
        return stack.is(Items.CLAY_BALL) || stack.is(Items.ANCIENT_DEBRIS) || stack.is(TRTRItems.RAW_CRUCIBLE.get())
                || com.trtr.item.CrucibleItem.isCharged(stack)
                || TRTRItems.CastShape.ofRawMold(stack) != null || isOre(stack)
                || TRTRItems.CastShape.ofHead(stack) != null;
    }

    private static boolean isOre(ItemStack stack) {
        return stack.is(TRTRItems.CRUSHED_ORE.get()) || stack.is(TRTRItems.ORE_CONCENTRATE.get());
    }

    /** 在该窑温下保温后会变成什么；没有变化返回 null。数量与输入相同。坯要多热看它是什么泥（clay.Clays），烧成了泥料跟过去。 */
    public static ItemStack result(ItemStack stack, double temperatureK) {
        com.trtr.process.ClayBody body = stack.get(com.trtr.clay.ClayModule.BODY.get());
        ItemStack fired = transformed(stack, body == null || !stack.is(com.trtr.clay.Clays.GREENWARE) ? temperatureK : temperatureK - body.hotter());
        return fired == null || body == null ? fired : com.trtr.clay.Clays.fired(stack, fired);
    }

    private static ItemStack transformed(ItemStack stack, double temperatureK) {
        if (stack.isEmpty()) {
            return null;
        }
        for (Rule rule : RULES) {
            if (rule.accepts(stack)) return rule.result(stack, temperatureK);
        }
        KilnRules.CeramicStage stage = KilnRules.ceramicStage(temperatureK);
        if (stack.is(Items.CLAY_BALL)) {
            return stage == KilnRules.CeramicStage.RAW ? null : new ItemStack(Items.BRICK, stack.getCount());
        }
        if (stack.is(Items.ANCIENT_DEBRIS)) {
            return temperatureK < DEBRIS_K ? null : new ItemStack(Items.NETHERITE_SCRAP, stack.getCount());
        }
        TRTRItems.CastShape shape = TRTRItems.CastShape.ofRawMold(stack);
        if (shape != null) {
            return stage == KilnRules.CeramicStage.RAW ? null : new ItemStack(shape.mold(), stack.getCount());
        }
        if (stack.is(TRTRItems.RAW_CRUCIBLE.get())) {
            return stage == KilnRules.CeramicStage.STONEWARE ? new ItemStack(TRTRItems.CRUCIBLE.get(), stack.getCount()) : null;
        }
        if (isOre(stack)) {
            Mixture before = Compositions.of(stack);
            Mixture after = KilnRules.fire(before, temperatureK);
            if (KilnRules.sameComposition(before, after)) {
                return null;
            }
            ItemStack fired = stack.copy();
            fired.set(TRTRComponents.COMPOSITION.get(), Composition.of(after));
            return fired;
        }
        if (TRTRItems.CastShape.ofHead(stack) != null && Compositions.workHardening(stack) > 0
                && temperatureK >= KilnRules.ANNEAL_K) {
            ItemStack annealed = stack.copy();
            annealed.remove(TRTRComponents.WORK_HARDENING.get());
            return annealed;
        }
        return null;
    }

    /**
     * 问"还会不会变"要问的几个窑温。硫化矿只在一段窑温里脱得掉硫（方铅矿 900～1100 K，黄铜矿、辉铜矿到 1400 K），
     * 只问最热的那个，生矿就被当成烧好的，漏斗一装进去就又抽走了。
     */
    private static final double[] PROBES_K = {1000, 1300, HOTTEST_K};

    /** 已经烧到头、再烧也不会变的物品：取出时优先。再热只会白白跑掉一部分的（三氧化钼升华）也算烧好了。 */
    public static boolean finished(ItemStack stack) {
        if (stack.isEmpty() || com.trtr.item.CrucibleItem.isCharged(stack)) return false;
        for (double kelvin : PROBES_K) {
            ItemStack after = result(stack, kelvin);
            if (after != null && !onlyLost(stack, after)) return false;
        }
        return true;
    }

    /** 没有生成新东西，只是少了一部分。 */
    private static boolean onlyLost(ItemStack before, ItemStack after) {
        if (!before.is(after.getItem())) return false;
        Mixture had = Compositions.of(before), left = Compositions.of(after);
        return !KilnRules.sameComposition(had, left)
                && left.asMap().entrySet().stream().allMatch(part -> part.getValue() <= had.amountOf(part.getKey()) + 1e-6);
    }

    private KilnRecipes() {}
}
