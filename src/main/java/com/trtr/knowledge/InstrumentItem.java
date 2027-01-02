package com.trtr.knowledge;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import com.trtr.chem.CopperAlloy;
import com.trtr.chem.Element;
import com.trtr.chem.Mixture;
import com.trtr.chem.Substance;
import com.trtr.component.Compositions;
import com.trtr.fluid.Atmosphere;
import com.trtr.haulage.Carried;
import com.trtr.measure.Gauge;
import com.trtr.measure.Gauges;
import com.trtr.measure.Measures;
import com.trtr.measure.Quantity;
import com.trtr.measure.Stamps;
import com.trtr.process.Describing;
import com.trtr.process.Instrument;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.Container;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;

/**
 * 仪器物品（docs/022 三）。放在背包里就解锁对应的显示层次；一部分还有手持操作：
 * 样品条、试金石、吹管对另一只手里的样品右键；焰色丝对着火右键；比重计、石蕊、温度计、高温计对着方块右键；温度计对着空处右键，量的是这里的气温。
 * 每次读数都记进笔记本。
 */
public class InstrumentItem extends Item {
    /** 一次读数：给玩家看的文字，以及记进笔记本的键与参数（参数以 # 开头表示它本身是语言键）。 */
    public record Reading(String key, List<String> args) {
        public Component text() {
            return Notebook.render(key, args);
        }
    }

    private static final String PREFIX = "message.trtr.knowledge.";

    private final Instrument instrument;

    public InstrumentItem(Instrument instrument, Properties properties) {
        super(properties);
        this.instrument = instrument;
    }

    public Instrument instrument() {
        return instrument;
    }

    // ---- 这件仪器自己

    /** 标准做工的这一种仪器；不给数字的（石蕊、试金石……）返回 null。 */
    public static Gauge gaugeOf(Instrument instrument) {
        return switch (instrument) {
            case MERCURY_THERMOMETER -> Gauges.THERMOMETER;
            case PYROMETER -> Gauges.PYROMETER;
            case HYDROMETER -> Gauges.HYDROMETER;
            case AMMETER -> Gauges.AMMETER;
            case VOLTMETER -> Gauges.VOLTMETER;
            case DYNAMOMETER -> Gauges.REVOLUTIONS;
            case MICROMETER -> Gauges.MICROMETER;
            default -> null;
        };
    }

    /** 手里这一件：做工粗的分度宽、每次读得不一样；精的都减半。 */
    static Gauge gauge(Instrument instrument, ItemStack held) {
        return gauge(gaugeOf(instrument), held);
    }

    /** 同一件仪器上的另一把尺。 */
    static Gauge gauge(Gauge standard, ItemStack held) {
        return standard.made(quality(held).factor(), standard.step() / 2);
    }

    /** 这件仪器的零点偏差。 */
    public static double zero(ItemStack held) {
        return held.getOrDefault(KnowledgeModule.INSTRUMENT_ZERO.get(), 0.0);
    }

    /** 第一次用：出厂时零点差多少，这时才看得出来。 */
    private static double settleZero(ItemStack held, Gauge gauge, net.minecraft.util.RandomSource random) {
        if (gauge.bias() > 0 && !held.has(KnowledgeModule.INSTRUMENT_ZERO.get())) {
            held.set(KnowledgeModule.INSTRUMENT_ZERO.get(), gauge.bias() * random.nextGaussian());
        }
        return zero(held);
    }

    /** 挂到机床上用：没用过的这时才定下零点差多少。 */
    public static void settle(ItemStack held, net.minecraft.util.RandomSource random) {
        if (held.getItem() instanceof InstrumentItem item) settleZero(held, gauge(item.instrument, held), random);
    }

    /** 这个人身上的那一件：先看手里，再翻随身的格子。没用过的到这时才定下零点差多少。 */
    static ItemStack carried(Player player, Instrument instrument) {
        for (InteractionHand hand : InteractionHand.values()) {
            if (InstrumentReach.is(player.getItemInHand(hand), instrument)) return settled(player, instrument, player.getItemInHand(hand));
        }
        net.minecraft.world.Container carried = Carried.of(player);
        for (int slot = 0; slot < carried.getContainerSize(); slot++) {
            ItemStack stack = carried.getItem(slot);
            if (!InstrumentReach.is(stack, instrument)) continue;
            settled(player, instrument, stack);
            carried.setChanged();
            return stack;
        }
        return ItemStack.EMPTY;
    }

    private static ItemStack settled(Player player, Instrument instrument, ItemStack held) {
        if (!player.level().isClientSide() && gaugeOf(instrument) != null) settleZero(held, gauge(instrument, held), player.getRandom());
        return held;
    }

    /** 量的是哪一种量；不对着方块用的返回 null。 */
    private Quantity quantity() {
        return switch (instrument) {
            case HYDROMETER -> Quantity.DENSITY;
            case LITMUS_PAPER -> Quantity.ACIDITY;
            case MERCURY_THERMOMETER, PYROMETER -> Quantity.TEMPERATURE;
            case DYNAMOMETER -> Quantity.SPEED;
            default -> null;
        };
    }

    /** 手上这件东西量不量得出这种量：温度计、高温计、比重计，还有夹在线上的电流表、电压表。 */
    public static boolean measures(ItemStack held, Quantity quantity) {
        return !held.isEmpty() && reading(held, quantity) != null;
    }

    private static Instrument reading(ItemStack held, Quantity quantity) {
        List<Instrument> fit = switch (quantity) {
            case TEMPERATURE -> List.of(Instrument.MERCURY_THERMOMETER, Instrument.PYROMETER);
            case DENSITY -> List.of(Instrument.HYDROMETER);
            case CURRENT -> List.of(Instrument.AMMETER);
            case VOLTAGE -> List.of(Instrument.VOLTMETER);
            default -> List.of();
        };
        for (Instrument instrument : fit) if (InstrumentReach.is(held, instrument)) return instrument;
        return null;
    }

    /** 拿手上这件去对另一只表：真值在这里读成多少，连它自己的零点差一起。 */
    public static Gauge.Reading compare(ItemStack held, Quantity quantity, double truth, net.minecraft.util.RandomSource random) {
        Instrument instrument = reading(held, quantity);
        if (instrument == null) return Gauge.Reading.NOTHING;
        Gauge gauge = gauge(instrument, held);
        return gauge.read(truth, settleZero(held, gauge, random), random.nextGaussian());
    }

    /** 石蕊只分三档：pH &lt; 6 变红，&gt; 8 变蓝，其间不变色。返回语言键后缀。 */
    public static String litmus(double ph) {
        return ph < 6 ? "red" : ph > 8 ? "blue" : "unchanged";
    }

    private static InteractionHand other(InteractionHand hand) {
        return hand == InteractionHand.MAIN_HAND ? InteractionHand.OFF_HAND : InteractionHand.MAIN_HAND;
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack held = player.getItemInHand(hand);
        if (instrument == Instrument.MERCURY_THERMOMETER) {
            if (player instanceof ServerPlayer server) report(server, player.blockPosition(), gauged(level, player.blockPosition(), held, Atmosphere.ambientK(level, player.blockPosition()), true));
            return InteractionResultHolder.sidedSuccess(held, level.isClientSide());
        }
        if (instrument == Instrument.MICROMETER) {
            if (player instanceof ServerPlayer server) report(server, null, micrometer(held, player.getItemInHand(other(hand)), player.getRandom()));
            return InteractionResultHolder.sidedSuccess(held, level.isClientSide());
        }
        if (instrument != Instrument.SAMPLE_BARS && instrument != Instrument.TOUCHSTONE
                && instrument != Instrument.BLOWPIPE_KIT && instrument != Instrument.SPECTROSCOPE
                && instrument != Instrument.MICROSCOPE) {
            return InteractionResultHolder.pass(held);
        }
        if (player instanceof ServerPlayer server) {
            ItemStack sample = player.getItemInHand(other(hand));
            Mixture mixture = Compositions.of(sample);
            if (instrument == Instrument.SPECTROSCOPE && sample.isEmpty() && level.isDay() && !level.isRaining()
                    && level.canSeeSky(player.blockPosition().above()) && player.getXRot() < -20) {
                report(server, null, new Reading(PREFIX + "spectrum.sun", List.of()));
            } else if (sample.isEmpty() || mixture.isEmpty()) {
                server.displayClientMessage(Component.translatable(PREFIX + "no_sample"), true);
            } else {
                Reading reading = switch (instrument) {
                    case SAMPLE_BARS -> sampleBars(mixture);
                    case TOUCHSTONE -> touchstone(mixture);
                    case SPECTROSCOPE -> LabReadings.spectrum(mixture, quality(held));
                    case MICROSCOPE -> LabReadings.microscope(sample, mixture, quality(held));
                    default -> blowpipe(mixture);
                };
                report(server, null, reading);
                Notebook.sawSubstances(server, mixture);
            }
        }
        return InteractionResultHolder.sidedSuccess(held, level.isClientSide());
    }

    /** 设备和容器自己也接右键（报状态），会抢在 useOn 之前；它们身上有读数时仪器先来。 */
    @Override
    public InteractionResult onItemUseFirst(ItemStack stack, UseOnContext context) {
        Level level = context.getLevel();
        BlockPos pos = context.getClickedPos();
        boolean reads = level.getBlockEntity(pos) != null && switch (instrument) {
            case HYDROMETER, LITMUS_PAPER, MERCURY_THERMOMETER, PYROMETER, DYNAMOMETER ->
                    Measures.quantities(level, pos, context.getClickedFace()).contains(quantity());
            case BURETTE -> level.getBlockEntity(pos) instanceof com.trtr.fluid.VesselBlockEntity;
            case SPECTROSCOPE -> level.getBlockEntity(pos) instanceof com.trtr.ironworks.ConverterBlockEntity;
            default -> false;
        };
        return reads ? useOn(context) : InteractionResult.PASS;
    }

    @Override
    public InteractionResult useOn(UseOnContext context) {
        Player player = context.getPlayer();
        Level level = context.getLevel();
        if (player == null) {
            return InteractionResult.PASS;
        }
        Reading reading;
        BlockPos at = context.getClickedPos();
        if (quantity() != null) {
            if (player instanceof ServerPlayer server) {
                at = aim(level, context, quantity());
                report(server, at, pointed(level, at, context));
            }
            return InteractionResult.sidedSuccess(level.isClientSide());
        }
        switch (instrument) {
            case FLAME_TEST_WIRE -> {
                if (!isFlame(level.getBlockState(context.getClickedPos()))) {
                    return InteractionResult.PASS;
                }
                ItemStack sample = player.getItemInHand(other(context.getHand()));
                Mixture mixture = Compositions.of(sample);
                reading = sample.isEmpty() || mixture.isEmpty() ? new Reading(PREFIX + "no_sample", List.of())
                        : flameTest(mixture, Carried.of(player).hasAnyMatching(stack -> stack.is(KnowledgeModule.BLUE_GLASS.get())));
            }
            case BURETTE -> {
                if (!(level.getBlockEntity(context.getClickedPos()) instanceof com.trtr.fluid.VesselBlockEntity vessel)
                        || vessel.solution().isEmpty()) {
                    reading = new Reading(PREFIX + "nothing_to_measure", List.of());
                } else if (!takeIndicator(player, level.isClientSide())) {
                    reading = new Reading(PREFIX + "burette.no_indicator", List.of());
                } else {
                    reading = LabReadings.burette(vessel.solution(), quality(context.getItemInHand()));
                }
            }
            case SPECTROSCOPE -> {
                reading = level.getBlockEntity(context.getClickedPos()) instanceof com.trtr.ironworks.ConverterBlockEntity converter
                        ? LabReadings.converterFlame(converter) : null;
                if (reading == null) return InteractionResult.PASS;
            }
            default -> {
                return InteractionResult.PASS;
            }
        }
        if (player instanceof ServerPlayer server) {
            report(server, at, reading);
            if (instrument == Instrument.FLAME_TEST_WIRE) {
                SubstanceNotes.fromFlame(Notebook.of(server), Compositions.of(player.getItemInHand(other(context.getHand()))));
            }
        }
        return InteractionResult.sidedSuccess(level.isClientSide());
    }

    /** 仪器凑到哪里：被点的方块报得出这个量就量它，否则量点中那一面外侧的一格（液面、空气）。 */
    private static BlockPos aim(Level level, UseOnContext context, Quantity quantity) {
        return Double.isNaN(Measures.truth(level, context.getClickedPos(), quantity, context.getClickedFace()))
                ? context.getClickedPos().relative(context.getClickedFace()) : context.getClickedPos();
    }

    /** 对着一处量一次。 */
    private Reading pointed(Level level, BlockPos at, UseOnContext context) {
        ItemStack held = context.getItemInHand();
        double truth = Measures.truth(level, at, quantity(), context.getClickedFace());
        // 没有设备可量，温度计量的就是那里的空气。
        boolean air = instrument == Instrument.MERCURY_THERMOMETER && Double.isNaN(truth);
        if (air) truth = Atmosphere.ambientK(level, at);
        if (Double.isNaN(truth)) return new Reading(PREFIX + "nothing_to_measure", List.of());
        if (instrument == Instrument.LITMUS_PAPER) {
            held.consume(1, context.getPlayer());
            return new Reading(PREFIX + "litmus." + litmus(truth), List.of());
        }
        if (instrument == Instrument.DYNAMOMETER) return turning(level, at, held, truth, context.getClickedFace());
        return gauged(level, at, held, truth, air);
    }

    /** 测功仪夹在点着的那一面轴上：转速、扭矩，和两个读数乘出来的功率。 */
    private static Reading turning(Level level, BlockPos at, ItemStack held, double rpm, net.minecraft.core.Direction side) {
        Gauge.Reading turns = gauge(Gauges.REVOLUTIONS, held).read(rpm, 0, level.getRandom().nextGaussian());
        Gauge.Reading pull = gauge(Gauges.TORSION, held).read(Measures.truth(level, at, Quantity.TORQUE, side), 0, level.getRandom().nextGaussian());
        if (pull.state() == Gauge.State.NOTHING) return new Reading(PREFIX + "nothing_to_measure", List.of());
        return new Reading(PREFIX + "dynamometer", List.of(Gauge.write(turns.value(), turns.step()), Gauge.write(pull.value(), pull.step()),
                String.valueOf(Math.round(com.trtr.process.Shafting.rpm(turns.value()) * pull.value()))));
    }

    /** 千分尺卡在另一只手的零件上：比标准尺寸多了少了多少，不圆多少。卡在量规上是对零：量规的尺寸是知道的。 */
    private static Reading micrometer(ItemStack held, ItemStack part, net.minecraft.util.RandomSource random) {
        com.trtr.fit.Parts.Feature feature = com.trtr.fit.Parts.feature(part);
        if (feature == null) return new Reading(PREFIX + "micrometer.no_sample", List.of());
        Gauge gauge = gauge(Instrument.MICROMETER, held);
        double zero = settleZero(held, gauge, random);
        if (part.is(com.trtr.fit.FitModule.LIMIT_GAUGE.get())) {
            // Set to read nothing on the gauge: whatever the gauge is out by, the micrometer now is too.
            held.set(KnowledgeModule.INSTRUMENT_ZERO.get(), -com.trtr.fit.Parts.deviation(part));
            return new Reading(PREFIX + "micrometer.zeroed", List.of());
        }
        com.trtr.process.Size size = com.trtr.fit.Parts.size(part);
        String form = Senses.millimetres(gauge.rounded(Math.max(0, size.form() + gauge.scatter() * random.nextGaussian())));
        if (!feature.mates()) return new Reading(PREFIX + "micrometer.form", List.of("#" + part.getDescriptionId(), form));
        double off = gauge.rounded(size.spare() + com.trtr.fit.Parts.spareOf(feature, zero) + gauge.scatter() * random.nextGaussian()); // it reads a bore large when it reads a shaft thick
        String way = feature == com.trtr.fit.Parts.Feature.JOURNAL == off >= 0 ? "over" : "under";
        return new Reading(PREFIX + "micrometer." + way, List.of("#" + part.getDescriptionId(), Senses.millimetres(Math.abs(off)), form));
    }

    /** 读一次刻度：超出量程就说超出，量到真值人人知道的东西就顺手把零点对准。 */
    private Reading gauged(Level level, BlockPos at, ItemStack held, double truth, boolean air) {
        Gauge gauge = gauge(instrument, held);
        double zero = settleZero(held, gauge, level.getRandom());
        Gauge.Reading shown = gauge.read(truth, zero, level.getRandom().nextGaussian());
        String unit = quantity().unit;
        if (shown.state() != Gauge.State.READS) {
            return new Reading(PREFIX + (shown.state() == Gauge.State.BELOW ? "below_scale" : "above_scale"), List.of(Gauge.write(shown.value(), gauge.step()), unit));
        }
        double known = air ? Double.NaN : Standards.known(level, at, quantity());
        String value = Gauge.write(shown.value(), gauge.step());
        if (!Double.isNaN(known)) {
            double off = shown.value() - known;
            held.set(KnowledgeModule.INSTRUMENT_ZERO.get(), zero - off);
            boolean true_ = Math.abs(off) < gauge.step() * 0.75;
            return new Reading(PREFIX + (true_ ? "calibrated" : "calibrating"), List.of(value, unit, Gauge.write(gauge.rounded(known), gauge.step())));
        }
        return switch (instrument) {
            case HYDROMETER -> new Reading(PREFIX + "hydrometer", List.of(value));
            case PYROMETER -> new Reading(PREFIX + "pyrometer", List.of(value, Gauge.write(gauge.step(), gauge.step())));
            default -> new Reading(PREFIX + (air ? "thermometer_air" : "thermometer"), List.of(value));
        };
    }

    /** 滴定要指示剂：用掉一张石蕊试纸。 */
    private static boolean takeIndicator(Player player, boolean simulate) {
        if (player.hasInfiniteMaterials()) return true;
        Container carried = Carried.of(player);
        for (int slot = 0; slot < carried.getContainerSize(); slot++) {
            if (carried.getItem(slot).is(KnowledgeModule.LITMUS_PAPER.get())) {
                if (!simulate) carried.removeItem(slot, 1);
                return true;
            }
        }
        return false;
    }

    /** at 是量的那一处；拿着样品比对、看天色的读数没有，记人站的地方。 */
    private void report(ServerPlayer player, BlockPos at, Reading reading) {
        player.displayClientMessage(reading.text(), true);
        if (!reading.key().endsWith("no_sample") && !reading.key().endsWith("nothing_to_measure")
                && !reading.key().endsWith("no_indicator") && !reading.key().endsWith("microscope.nothing")) {
            Notebook.reading(player, at == null ? Stamps.here(player.level(), player.blockPosition(), "") : Stamps.at(player.level(), at),
                    instrument.id(), reading.key(), reading.args().toArray(String[]::new));
        }
    }

    private static boolean isFlame(BlockState state) {
        return state.is(BlockTags.FIRE) || state.is(BlockTags.CAMPFIRES) && state.getValue(BlockStateProperties.LIT)
                || state.hasProperty(BlockStateProperties.LIT) && state.getValue(BlockStateProperties.LIT);
    }

    // ---- 读数规则（静态，测试直接调用）

    /** 各元素的重量百分数，从多到少：天平、吹管、分光镜说的都是重量。 */
    static List<Map.Entry<Element, Double>> elements(Mixture mixture) {
        Map<Element, Double> grams = new EnumMap<>(Element.class);
        double total = 0;
        for (Map.Entry<Substance, Double> entry : mixture.asMap().entrySet()) {
            for (Map.Entry<Element, Integer> atom : entry.getKey().formula().atoms().entrySet()) {
                double mass = atom.getValue() * entry.getValue() * atom.getKey().atomicMass();
                grams.merge(atom.getKey(), mass, Double::sum);
                total += mass;
            }
        }
        List<Map.Entry<Element, Double>> sorted = new ArrayList<>();
        for (Map.Entry<Element, Double> entry : grams.entrySet()) {
            if (entry.getValue() > 0) {
                sorted.add(Map.entry(entry.getKey(), 100.0 * entry.getValue() / total));
            }
        }
        sorted.sort(Map.Entry.<Element, Double>comparingByValue(Comparator.reverseOrder()));
        return sorted;
    }

    static String elementKey(Element element) {
        return "#element.trtr." + element.name().toLowerCase(Locale.ROOT);
    }

    /** 样品条：和最接近的标准条（纯铜、含锡一成的青铜）比颜色，只说更红、更白、更灰。 */
    public static Reading sampleBars(Mixture sample) {
        double metal = 0;
        for (Map.Entry<Element, Double> entry : elements(sample)) {
            if (Describing.isMetal(entry.getKey().name())) metal += entry.getValue();
        }
        if (metal < 80) {
            return new Reading(PREFIX + "sample.not_metal", List.of());
        }
        double tin = CopperAlloy.tin(sample);
        double iron = sample.weightPercent(Element.FE);
        double copper = sample.weightPercent(Element.CU);
        boolean bronze = tin >= 5;
        String verdict = bronze ? Describing.compareToStandard(copper - 90, tin - 10, iron)
                : Describing.compareToStandard(copper - 100, tin, iron);
        return new Reading(PREFIX + "sample." + verdict,
                List.of("#" + PREFIX + (bronze ? "sample.standard_bronze" : "sample.standard_copper")));
    }

    /** 试金石：金、银的成色，取整到 5%。 */
    public static Reading touchstone(Mixture sample) {
        double gold = sample.weightPercent(Element.AU);
        double silver = sample.weightPercent(Element.AG);
        if (gold <= 0 && silver <= 0) {
            return new Reading(PREFIX + "touchstone.none", List.of());
        }
        boolean isGold = gold >= silver;
        return new Reading(PREFIX + "touchstone", List.of(elementKey(isGold ? Element.AU : Element.AG),
                String.valueOf(Describing.touchstoneFineness(isGold ? gold : silver)),
                String.valueOf(Describing.TOUCHSTONE_STEP_PERCENT)));
    }

    /**
     * 吹管：小样里有哪些金属，从多到少，不给数量；铅、锌、砷、锑另有认得出的征象
     * （黄色升华圈、热黄冷白、蒜臭、白烟，docs/015 找矿）。不足 0.5% 的留不下看得见的痕迹。
     */
    public static Reading blowpipe(Mixture sample) {
        List<String> metals = new ArrayList<>();
        List<String> signs = new ArrayList<>();
        for (Map.Entry<Element, Double> entry : elements(sample)) {
            if (entry.getValue() < LabReadings.BLOWPIPE_FLOOR_PERCENT) continue;
            if (Describing.isMetal(entry.getKey().name())) {
                metals.add(elementKey(entry.getKey()));
            }
            String sign = Describing.blowpipeSign(entry.getKey().name());
            if (sign != null) signs.add("#blowpipe.trtr." + sign);
        }
        if (metals.isEmpty() && signs.isEmpty()) return new Reading(PREFIX + "blowpipe.none", List.of());
        return signs.isEmpty() ? new Reading(PREFIX + "blowpipe", List.of(String.join("|", metals)))
                : new Reading(PREFIX + "blowpipe_signs", List.of(String.join("|", metals), String.join("|", signs)));
    }

    /** 焰色丝：样品里会显色的元素各是什么颜色；blueGlass：隔着蓝玻璃片看（滤去钠黄，看得见钾紫）。 */
    public static Reading flameTest(Mixture sample, boolean blueGlass) {
        List<String> symbols = new ArrayList<>();
        for (Map.Entry<Element, Double> entry : elements(sample)) symbols.add(entry.getKey().name());
        List<String> colours = new ArrayList<>();
        for (String colour : Describing.flameColours(symbols, blueGlass)) colours.add("#flame.trtr." + colour);
        if (colours.isEmpty()) return new Reading(PREFIX + "flame.none", List.of());
        return new Reading(PREFIX + (Describing.potassiumMasked(symbols, blueGlass) ? "flame_masked" : "flame"),
                List.of(String.join("|", colours)));
    }

    /** 这件仪器的制造质量；没有记就是标准。 */
    public static Describing.Quality quality(ItemStack stack) {
        String key = stack.get(KnowledgeModule.INSTRUMENT_QUALITY.get());
        return key == null ? Describing.Quality.STANDARD : Describing.Quality.byKey(key);
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> lines, TooltipFlag flag) {
        lines.add(Component.translatable("tooltip.trtr.knowledge." + instrument.id()).withStyle(ChatFormatting.GRAY));
        Describing.Quality quality = quality(stack);
        if (quality != Describing.Quality.STANDARD) {
            lines.add(Component.translatable("tooltip.trtr.knowledge.quality." + quality.key()).withStyle(ChatFormatting.DARK_GRAY));
        }
    }
}
