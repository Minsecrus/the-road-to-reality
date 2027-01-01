package com.trtr.knowledge;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.OptionalDouble;

import com.trtr.chem.CopperAlloy;
import com.trtr.chem.Element;
import com.trtr.chem.MaterialProperties;
import com.trtr.chem.Mixture;
import com.trtr.chem.Substance;
import com.trtr.component.Compositions;
import com.trtr.fluid.Atmosphere;
import com.trtr.haulage.Carried;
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

    private static InteractionHand other(InteractionHand hand) {
        return hand == InteractionHand.MAIN_HAND ? InteractionHand.OFF_HAND : InteractionHand.MAIN_HAND;
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack held = player.getItemInHand(hand);
        if (instrument == Instrument.MERCURY_THERMOMETER) {
            if (player instanceof ServerPlayer server) report(server, thermometer(Atmosphere.ambientK(level, player.blockPosition()), true, held));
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
                report(server, new Reading(PREFIX + "spectrum.sun", List.of()));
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
                report(server, reading);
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
            case HYDROMETER -> Probes.density(level, pos).isPresent();
            case LITMUS_PAPER -> Probes.acidity(level, pos).isPresent();
            case MERCURY_THERMOMETER, PYROMETER -> Probes.temperature(level, pos).isPresent();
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
            case HYDROMETER -> {
                OptionalDouble density = probeValue(level, context, Probes::density);
                double step = Describing.step(Describing.HYDROMETER_STEP, 0.005, quality(context.getItemInHand()));
                reading = density.isEmpty() ? new Reading(PREFIX + "nothing_to_measure", List.of())
                        : new Reading(PREFIX + "hydrometer", List.of(String.format(Locale.ROOT, step < 0.01 ? "%.3f" : "%.2f",
                                Describing.rounded(density.getAsDouble(), step))));
            }
            case LITMUS_PAPER -> {
                OptionalDouble ph = probeValue(level, context, Probes::acidity);
                reading = ph.isEmpty() ? new Reading(PREFIX + "nothing_to_measure", List.of())
                        : new Reading(PREFIX + "litmus." + Probes.litmus(ph.getAsDouble()), List.of());
                if (ph.isPresent() && !level.isClientSide()) {
                    context.getItemInHand().consume(1, player);
                }
            }
            case MERCURY_THERMOMETER -> {
                OptionalDouble kelvin = probeValue(level, context, Probes::temperature);
                // 没有设备可量，量的就是那里的空气。
                reading = thermometer(kelvin.orElseGet(() -> Atmosphere.ambientK(level, context.getClickedPos().relative(context.getClickedFace()))),
                        kelvin.isEmpty(), context.getItemInHand());
            }
            case PYROMETER -> {
                OptionalDouble kelvin = probeValue(level, context, Probes::temperature);
                double step = Describing.step(Describing.PYROMETER_STEP_K, 1, quality(context.getItemInHand()));
                reading = kelvin.isEmpty() ? new Reading(PREFIX + "nothing_to_measure", List.of())
                        : new Reading(PREFIX + "pyrometer", List.of(String.valueOf(Math.round(Describing.rounded(kelvin.getAsDouble(), step))),
                                step == Math.rint(step) ? String.valueOf((int) step) : String.valueOf(step)));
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
            report(server, reading);
            if (instrument == Instrument.FLAME_TEST_WIRE) {
                SubstanceNotes.fromFlame(Notebook.of(server), Compositions.of(player.getItemInHand(other(context.getHand()))));
            }
        }
        return InteractionResult.sidedSuccess(level.isClientSide());
    }

    /** 水银温度计的一次读数；air：量的是空气，不是设备。 */
    public static Reading thermometer(double kelvin, boolean air, ItemStack held) {
        if (!Describing.thermometerReads(kelvin)) {
            return new Reading(PREFIX + "thermometer_out_of_range", List.of());
        }
        double step = Describing.step(Describing.THERMOMETER_STEP_K, 0.5, quality(held));
        double shown = Describing.rounded(kelvin, step);
        return new Reading(PREFIX + (air ? "thermometer_air" : "thermometer"),
                List.of(step < 1 ? String.format(Locale.ROOT, "%.1f", shown) : String.valueOf(Math.round(shown))));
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

    private void report(ServerPlayer player, Reading reading) {
        player.displayClientMessage(reading.text(), true);
        if (!reading.key().endsWith("no_sample") && !reading.key().endsWith("nothing_to_measure")
                && !reading.key().endsWith("no_indicator") && !reading.key().endsWith("microscope.nothing")) {
            Notebook.reading(player, instrument.id(), reading.key(), reading.args().toArray(String[]::new));
        }
    }

    private interface ProbeCall {
        OptionalDouble read(Level level, BlockPos pos);
    }

    /** 先问被点的方块，再问它点中那一面外侧的一格（液面）。 */
    private static OptionalDouble probeValue(Level level, UseOnContext context, ProbeCall call) {
        OptionalDouble value = call.read(level, context.getClickedPos());
        return value.isPresent() ? value : call.read(level, context.getClickedPos().relative(context.getClickedFace()));
    }

    private static Reading probe(Level level, UseOnContext context, ProbeCall call, String name, String format) {
        OptionalDouble value = probeValue(level, context, call);
        return value.isEmpty() ? new Reading(PREFIX + "nothing_to_measure", List.of())
                : new Reading(PREFIX + name, List.of(String.format(Locale.ROOT, format, value.getAsDouble())));
    }

    private static boolean isFlame(BlockState state) {
        return state.is(BlockTags.FIRE) || state.is(BlockTags.CAMPFIRES) && state.getValue(BlockStateProperties.LIT)
                || state.hasProperty(BlockStateProperties.LIT) && state.getValue(BlockStateProperties.LIT);
    }

    // ---- 读数规则（静态，测试直接调用）

    /** 各元素的重量百分数，从多到少。 */
    static List<Map.Entry<Element, Double>> elements(Mixture mixture) {
        Map<Element, Double> atoms = new EnumMap<>(Element.class);
        double total = 0;
        for (Map.Entry<Substance, Double> entry : mixture.asMap().entrySet()) {
            for (Map.Entry<Element, Integer> atom : entry.getKey().formula().atoms().entrySet()) {
                double count = atom.getValue() * entry.getValue();
                atoms.merge(atom.getKey(), count, Double::sum);
                total += count;
            }
        }
        List<Map.Entry<Element, Double>> sorted = new ArrayList<>();
        for (Map.Entry<Element, Double> entry : atoms.entrySet()) {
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
        double iron = MaterialProperties.weightPercent(sample, Element.FE);
        double copper = MaterialProperties.weightPercent(sample, Element.CU);
        boolean bronze = tin >= 5;
        String verdict = bronze ? Describing.compareToStandard(copper - 90, tin - 10, iron)
                : Describing.compareToStandard(copper - 100, tin, iron);
        return new Reading(PREFIX + "sample." + verdict,
                List.of("#" + PREFIX + (bronze ? "sample.standard_bronze" : "sample.standard_copper")));
    }

    /** 试金石：金、银的成色，取整到 5%。 */
    public static Reading touchstone(Mixture sample) {
        double gold = MaterialProperties.weightPercent(sample, Element.AU);
        double silver = MaterialProperties.weightPercent(sample, Element.AG);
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
