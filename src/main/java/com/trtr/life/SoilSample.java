package com.trtr.life;

import java.util.List;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import com.trtr.TRTRComponents;
import com.trtr.TRTRItems;
import com.trtr.knowledge.KnowledgeModule;
import com.trtr.knowledge.Notebook;
import com.trtr.measure.Gauge;
import com.trtr.measure.Gauges;
import com.trtr.measure.Measures;
import com.trtr.measure.Quantity;
import com.trtr.measure.Stamps;
import com.trtr.process.NotebookData.Stamp;
import com.trtr.process.SoilRules;
import com.trtr.process.SoilRules.Needs;
import com.trtr.process.SoilRules.Soil;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.FarmBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredItem;

/**
 * 看地力的两条路（docs/022“读数只有一本账”）。空手只看得见现象：土色、干湿、叶子的颜色（{@link #feel}）。
 * 要知道差多少、该施几件肥，铲一袋土样，写着取土的时间和地点，拿到化验台上用一份试剂，数写在袋子上、记进笔记本。
 */
public final class SoilSample extends Item {
    /** 袋里这把土有什么。tested 之前是真值，谁也看不见；化验以后换成化验出来的数，带着化验的误差。 */
    public record Contents(double n, double p, double k, double ph, boolean tested) {
        private static final Codec<Contents> CODEC = RecordCodecBuilder.create(instance -> instance.group(
                Codec.DOUBLE.fieldOf("n").forGetter(Contents::n), Codec.DOUBLE.fieldOf("p").forGetter(Contents::p),
                Codec.DOUBLE.fieldOf("k").forGetter(Contents::k), Codec.DOUBLE.fieldOf("ph").forGetter(Contents::ph),
                Codec.BOOL.optionalFieldOf("tested", false).forGetter(Contents::tested)).apply(instance, Contents::new));

        private String[] written() {
            return new String[] {write(Quantity.NITROGEN, n), write(Quantity.PHOSPHORUS, p), write(Quantity.POTASSIUM, k), Gauge.write(ph, PH.step())};
        }
    }

    public static final DeferredItem<SoilSample> ITEM = TRTRItems.ITEMS.register("soil_sample", () -> new SoilSample(new Item.Properties().stacksTo(16)));
    private static final DeferredHolder<DataComponentType<?>, DataComponentType<Contents>> CONTENTS =
            TRTRComponents.COMPONENTS.registerComponentType("soil_sample", builder -> builder.persistent(Contents.CODEC)
                    .networkSynchronized(ByteBufCodecs.fromCodec(Contents.CODEC)));
    /** 土加水搅浑了用指示剂比色，差零点一。 */
    private static final Gauge PH = new Gauge(3, 10, 0.1, 0.05, 0);

    private SoilSample(Properties properties) {
        super(properties);
    }

    static void init() {
        Measures.register((level, pos, quantity) -> {
            if (!quantity.laboratory || !(level instanceof ServerLevel) || !Soils.enabled(level)
                    || !level.getBlockState(pos).is(Blocks.FARMLAND) && !Soils.hasRecord(level, pos)) return Double.NaN;
            Soil soil = Soils.get(level, pos);
            return switch (quantity) {
                case NITROGEN -> soil.n();
                case PHOSPHORUS -> soil.p();
                case POTASSIUM -> soil.k();
                default -> Double.NaN;
            };
        });
    }

    /** 从 pos 那块耕地铲一袋。 */
    public static ItemStack dug(ServerLevel level, BlockPos pos) {
        ItemStack bag = new ItemStack(ITEM.get());
        bag.set(CONTENTS.get(), new Contents(Measures.truth(level, pos, Quantity.NITROGEN, null), Measures.truth(level, pos, Quantity.PHOSPHORUS, null),
                Measures.truth(level, pos, Quantity.POTASSIUM, null), Measures.truth(level, pos, Quantity.ACIDITY, null), false));
        bag.set(KnowledgeModule.SAMPLED.get(), Stamps.at(level, pos));
        return bag;
    }

    /** 还没化验过的土样。 */
    public static boolean untested(ItemStack stack) {
        Contents found = stack.get(CONTENTS.get());
        return stack.is(ITEM.get()) && found != null && !found.tested();
    }

    /** 化验出来的数；没化验过返回 null。 */
    public static Contents result(ItemStack stack) {
        Contents found = stack.get(CONTENTS.get());
        return found != null && found.tested() ? found : null;
    }

    /** 化验这一袋：试剂由化验台扣，这里只读数、写标签、记笔记。 */
    public static Component test(ServerPlayer player, ItemStack bag) {
        Contents truth = bag.get(CONTENTS.get());
        var random = player.getRandom();
        Contents read = new Contents(gauge(Quantity.NITROGEN).read(truth.n(), 0, random.nextGaussian()).value(),
                gauge(Quantity.PHOSPHORUS).read(truth.p(), 0, random.nextGaussian()).value(),
                gauge(Quantity.POTASSIUM).read(truth.k(), 0, random.nextGaussian()).value(), PH.read(truth.ph(), 0, random.nextGaussian()).value(), true);
        bag.set(CONTENTS.get(), read);
        Stamp stamp = bag.getOrDefault(KnowledgeModule.SAMPLED.get(), Stamps.here(player.level(), player.blockPosition(), ""));
        Notebook.reading(player, stamp, "assay_bench", "message.trtr.soil_test", read.written());
        return Component.translatable("message.trtr.soil_test", (Object[]) read.written());
    }

    private static Gauge gauge(Quantity quantity) {
        return Gauges.dials(quantity).getFirst();
    }

    private static String write(Quantity quantity, double value) {
        return Gauge.write(value, gauge(quantity).step());
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> lines, TooltipFlag flag) {
        Contents read = result(stack);
        lines.add((read == null ? Component.translatable("tooltip.trtr.soil_sample")
                : Component.translatable("message.trtr.soil_test", (Object[]) read.written())).withStyle(ChatFormatting.GRAY));
    }

    // ---- 空手

    /** 叶子上看得出缺肥的那条线：长不足九成五才显。 */
    private static final double SYMPTOM = 0.95;

    /** 抓一把土、翻一翻叶子：黑土养分多，白霜是化不开的肥，缺氮的老叶发黄，缺磷的发紫，缺钾的叶边焦枯。 */
    static Component feel(ServerLevel level, BlockPos farmland) {
        Soil soil = Soils.get(level, farmland);
        MutableComponent text = word("tilth." + (soil.fullN() > 0.65 ? "black" : soil.fullN() > 0.35 ? "brown" : "pale"));
        BlockState ground = level.getBlockState(farmland);
        int wet = ground.getOptionalValue(FarmBlock.MOISTURE).orElse(0);
        add(text, word("moisture." + (wet == FarmBlock.MAX_MOISTURE ? "wet" : wet > 0 ? "damp" : "dry")));
        if (soil.n() > SoilRules.HOLDS.n() || soil.p() > SoilRules.HOLDS.p() || soil.k() > SoilRules.HOLDS.k()) add(text, word("crust"));
        BlockState crop = level.getBlockState(farmland.above());
        if (SoilEvents.isCrop(crop)) add(text, word("leaf." + leaf(soil, SoilEvents.needsOf(crop), Measures.truth(level, farmland, Quantity.ACIDITY, null))));
        if (level.getGameRules().getBoolean(LifeModule.RULE_SOIL_NUMBERS)) {
            add(text, Component.translatable("message.trtr.soil", Math.round(100 * soil.fullN()), Math.round(100 * soil.fullP()), Math.round(100 * soil.fullK()),
                    Gauge.write(soil.ph(), PH.step())));
        }
        return text;
    }

    /** 叶子的样子只说最要命的那一样，和产量由最缺的那一样定是一回事。 */
    private static String leaf(Soil soil, Needs needs, double ph) {
        double n = SoilRules.satisfaction(soil.fullN(), needs.needN()), p = SoilRules.satisfaction(soil.fullP(), needs.needP()),
                k = SoilRules.satisfaction(soil.fullK(), needs.needK()), sour = SoilRules.phFactor(ph, needs.phMin(), needs.phMax());
        double worst = Math.min(Math.min(n, p), Math.min(k, sour));
        if (worst >= SYMPTOM) return "green";
        return worst == n ? "yellow" : worst == p ? "purple" : worst == k ? "scorched" : ph < needs.phMin() ? "stunted" : "veined";
    }

    private static MutableComponent word(String key) {
        return Component.translatable("sense.trtr.soil." + key);
    }

    private static void add(MutableComponent text, Component more) {
        text.append(Component.translatable("describe.trtr.separator")).append(more);
    }
}
