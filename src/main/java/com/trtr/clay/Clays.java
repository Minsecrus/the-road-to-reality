package com.trtr.clay;

import com.trtr.TRTR;
import com.trtr.TRTRItems;
import com.trtr.fluid.Atmosphere;
import com.trtr.handwork.HandworkModule;
import com.trtr.ironworks.IronworksModule;
import com.trtr.lime.LimeModule;
import com.trtr.process.CastForm;
import com.trtr.process.ClayBody;
import com.trtr.process.ClayBody.Clay;
import com.trtr.process.ClayBody.Temper;
import com.trtr.process.Soundness;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.ItemTags;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.level.Level;
import org.jetbrains.annotations.Nullable;

/** 泥料跟着东西走：和好的泥、捏成的坯、烧成的器都记着是什么泥（{@link ClayBody}）；刚成形的坯、刚舂好的砂型记着几时干透。 */
public final class Clays {
    /** 捏好了还没烧的坯。 */
    public static final TagKey<Item> GREENWARE = TagKey.create(Registries.ITEM, ResourceLocation.fromNamespaceAndPath(TRTR.MODID, "greenware"));
    /** 刚做好，晾的钟还没走：合成的时候不知道是什么时候、在哪里，到了人手上才开始算。 */
    public static final long JUST_MADE = -1;
    /** 几时干透取整到这么多刻，同一会儿捏的几件才叠得到一起。 */
    private static final long BATCH_TICKS = 200;

    // ---- 什么泥

    /** 没有记录的（旧存档的）是从前那一种。 */
    public static ClayBody body(ItemStack stack) {
        return stack.getOrDefault(ClayModule.BODY.get(), ClayBody.USUAL);
    }

    /** 写上；和从前那种一样就不写，好和旧的叠在一起。 */
    public static ItemStack with(ItemStack stack, ClayBody body) {
        if (body.equals(ClayBody.USUAL)) stack.remove(ClayModule.BODY.get());
        else stack.set(ClayModule.BODY.get(), body);
        return stack;
    }

    /** 能直接和泥的黏土；别的返回 null。 */
    @Nullable
    public static Clay clay(ItemStack stack) {
        return stack.is(Items.CLAY_BALL) ? Clay.RIVER : stack.is(LimeModule.FIRECLAY_BALL.get()) ? Clay.FIRE : null;
    }

    /** 掺料；别的返回 null。 */
    @Nullable
    public static Temper temper(ItemStack stack) {
        return stack.is(ItemTags.SAND) ? Temper.SAND : stack.is(HandworkModule.FLINT_CHIPS.get()) ? Temper.FLINT
                : stack.is(com.trtr.civ.CivModule.POTSHERD.get()) || stack.is(LimeModule.GROG.get()) ? Temper.GROG : null;
    }

    /** 几份黏土几份掺料和成一团是什么泥；黏土、掺料各只能有一种，缺一样都不成，返回 null。 */
    @Nullable
    public static ClayBody kneaded(Iterable<ItemStack> heap) {
        Clay clay = null;
        Temper temper = null;
        int clays = 0, tempers = 0;
        for (ItemStack stack : heap) {
            if (stack.isEmpty()) continue;
            Clay kind = clay(stack);
            Temper grit = temper(stack);
            if (kind != null && (clay == null || clay == kind)) {
                clay = kind;
                clays++;
            } else if (grit != null && (temper == null || temper == grit)) {
                temper = grit;
                tempers++;
            } else {
                return null;
            }
        }
        return clays == 0 || tempers == 0 ? null : new ClayBody(clay, temper, Math.round(100f * tempers / (clays + tempers)), ClayBody.USUAL.wall());
    }

    /** 合成的时候把泥料交给坯（mixin.AssembledRecipeMixin）：几团不同的泥揉在一起按份数摊。坯是湿的。 */
    public static void shape(ItemStack made, CraftingInput input) {
        if (made.is(TRTRItems.TEMPERED_CLAY.get())) {
            ClayBody mixed = kneaded(input.items());
            if (mixed != null) with(made, mixed);
            return;
        }
        if (made.is(com.trtr.fluid.FluidModule.UNFIRED_GLAZED_JAR.get())) { // a fired jar dipped in ash: the same jar
            input.items().stream().filter(stack -> stack.has(ClayModule.BODY.get())).findFirst().ifPresent(jar -> with(made, body(jar)));
            return;
        }
        if (!made.is(GREENWARE)) return;
        ClayBody body = null;
        int lumps = 0;
        for (ItemStack stack : input.items()) {
            if (!stack.is(TRTRItems.TEMPERED_CLAY.get()) && !stack.is(GREENWARE)) continue; // greenware: a pot dipped in glaze is the same pot, and wet again
            lumps++;
            body = body == null ? body(stack) : body.kneadedWith(body(stack), 1 - 1.0 / lumps);
        }
        if (body != null) with(made, body);
        wet(made);
    }

    /** 从这团泥、这块范坯做出来的坯：料性一样，湿的，从此刻起晾着。 */
    public static ItemStack shaped(ItemStack from, ItemStack made, Level level, BlockPos pos) {
        with(made, body(from));
        wet(made);
        startDrying(made, level, pos);
        return made;
    }

    /** 坯烧成了器，泥料跟过去；陶范能浇几次看泥料。 */
    public static ItemStack fired(ItemStack raw, ItemStack made) {
        ClayBody body = raw.get(ClayModule.BODY.get());
        if (body == null) return made;
        with(made, body);
        TRTRItems.CastShape shape = TRTRItems.CastShape.ofMold(made);
        if (shape != null && shape.open()) made.set(DataComponents.MAX_DAMAGE, body.casts(TRTRItems.CastShape.MOLD_USES));
        return made;
    }

    // ---- 干湿

    private static boolean dries(ItemStack stack) {
        return stack.is(GREENWARE) && !stack.is(TRTRItems.MOLD_BLANK.get()) || stack.is(IronworksModule.SAND_MOLD.get()); // a blank is kept damp to be carved
    }

    private static void wet(ItemStack stack) {
        if (dries(stack)) stack.set(ClayModule.DRYING.get(), JUST_MADE);
    }

    /** 刚做好的坯、砂型。 */
    public static ItemStack freshlyMade(ItemStack stack) {
        wet(stack);
        return stack;
    }

    /** 平原上平均的天气里要晾多少刻。 */
    private static double fullTicks(ItemStack stack) {
        CastForm form = IronworksModule.moldKind(stack);
        return 20 * (stack.is(IronworksModule.SAND_MOLD.get()) ? Soundness.dryingSeconds(form == null ? CastForm.GRATE : form) : body(stack).dryingSeconds());
    }

    /** 从此刻、在这里开始晾：天越干、风越大干得越快。已经在晾的不动。 */
    public static void startDrying(ItemStack stack, Level level, BlockPos pos) {
        if (stack.getOrDefault(ClayModule.DRYING.get(), 0L) != JUST_MADE) return;
        double ticks = fullTicks(stack) / Math.max(0.05, Atmosphere.dryingPower(level, pos)); // in air as wet as it can be it still dries, in an hour
        stack.set(ClayModule.DRYING.get(), (long) Math.ceil((level.getGameTime() + ticks) / BATCH_TICKS) * BATCH_TICKS);
    }

    /** 还带着几成的水，0～1；没有记录的是干的。 */
    public static double wetness(ItemStack stack, long gameTime) {
        Long dry = stack.get(ClayModule.DRYING.get());
        return dry == null ? 0 : dry == JUST_MADE ? 1 : Math.clamp((dry - gameTime) / fullTicks(stack), 0, 1);
    }

    /** 干透了就摘掉记录，好和别的干坯叠在一起；摘掉了返回 true。 */
    public static boolean settle(ItemStack stack, long gameTime) {
        Long dry = stack.get(ClayModule.DRYING.get());
        if (dry == null || dry == JUST_MADE || dry > gameTime) return false;
        stack.remove(ClayModule.DRYING.get());
        return true;
    }

    private Clays() {}
}
