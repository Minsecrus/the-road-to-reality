package com.trtr.circuit;

import java.util.List;
import java.util.Locale;

import com.trtr.semiconductor.Chip;
import com.trtr.vacuum.VacuumModule;
import com.trtr.vacuum.ValveBuild;
import com.trtr.vacuum.ValveRules;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.world.item.ItemStack;

/** 元件物品的共同规矩：旋钮拧到哪里算几欧几法，数值怎么写给人看，过载的界限在哪里。 */
public final class Parts {
    /** 有旋钮可拧的：可变电阻、滑动线圈、可变电容、矿石检波器的触丝。 */
    public static boolean adjustable(ItemStack stack) {
        return stack.is(CircuitModule.RHEOSTAT.get()) || stack.is(CircuitModule.SLIDER_COIL.get())
                || stack.is(CircuitModule.VARIABLE_CAPACITOR.get()) || stack.is(CircuitModule.CRYSTAL_DETECTOR.get());
    }

    private static final Part CHIP = new Part(Part.Kind.CHIP, 0, 0, 0);

    /** 这件物品是什么元件；不是元件返回 null。集成电路没有 {@link Part} 组件，它的内容在 {@link Chip} 里。 */
    public static Part of(ItemStack stack) {
        Part part = Part.of(stack);
        return part == null && stack.has(Chip.CHIP.get()) ? CHIP : part;
    }

    /** 旋钮拧到 setting（0～1）时它相当于怎样一个元件。 */
    public static Part effective(ItemStack stack, float setting) {
        Part part = of(stack);
        if (part == null || !adjustable(stack)) return part;
        if (stack.is(CircuitModule.RHEOSTAT.get())) return new Part(part.kind(), part.a() * Math.max(0.005, setting), part.b(), part.c());
        if (stack.is(CircuitModule.VARIABLE_CAPACITOR.get())) return new Part(part.kind(), part.a() * (0.05 + 0.95 * setting), part.b(), part.c());
        if (stack.is(CircuitModule.SLIDER_COIL.get())) {
            // Turns in use: a tenth to all. The inductance goes with their square, less as the winding gets short.
            double share = 0.1 + 0.9 * setting;
            return new Part(part.kind(), part.a() * Math.pow(share, 1.7), part.b() * share, 0);
        }
        return contact(part, stack.getOrDefault(CircuitModule.CRYSTAL.get(), 0), setting);
    }

    /**
     * 触丝点在矿石的哪里。方铅矿表面只有零星几个点检得了波，别处接近一只普通电阻；每块矿石的点各在各的地方。
     * 好坏是几个相位由矿石自己定的波叠起来的。
     */
    private static Part contact(Part part, int crystal, float setting) {
        double quality = sensitive(crystal, setting);
        return new Part(part.kind(), part.a() * (1 + 20 * (1 - quality)), part.b() + 0.4 * (1 - quality), part.c() + 3000 * (1 - quality));
    }

    /** 0 是死点，1 是最灵的点。 */
    public static double sensitive(int crystal, float setting) {
        java.util.Random random = new java.util.Random(crystal * 7919L + 17);
        double best = 0;
        for (int spot = 0; spot < 5; spot++) {
            double at = random.nextDouble(), width = 0.012 + 0.03 * random.nextDouble(), height = spot == 0 ? 1 : 0.3 + 0.6 * random.nextDouble();
            double off = (setting - at) / width;
            best = Math.max(best, height * Math.exp(-off * off));
        }
        return best;
    }

    /** 不知道屏极多大的管子，按灯丝功率的几倍算：1920 年代的玻璃管在两到四倍之间。自己做的管子知道，不用猜。 */
    private static final double PLATE_PER_FILAMENT = 3;

    /** 这个元件最多受得住多少功率，W。 */
    public static double ratedWatts(ItemStack stack, Part part) {
        return switch (part.kind()) {
            case RESISTOR -> stack.is(CircuitModule.RHEOSTAT.get()) ? 10 : 3;
            case INDUCTOR -> 10;
            case DIODE -> stack.is(CircuitModule.CRYSTAL_DETECTOR.get()) ? 0.05 : part.c() > 0 && part.a() > 1e-7 ? 0.5 : 5;
            case VACUUM_DIODE, TRIODE -> {
                ValveBuild build = stack.get(VacuumModule.BUILD.get());
                yield build != null && build.anode() != null ? ValveRules.anodeWatts(build.anode(), build.gap()) : Math.max(0.5, PLATE_PER_FILAMENT * part.c());
            }
            case TRANSISTOR -> part.c() > 0 ? part.c() : 0.15;
            case RELAY -> 4;
            case CAPACITOR, CHIP -> Double.MAX_VALUE;
        };
    }

    // ---- numbers for people

    private static final String[] PREFIX = {"p", "n", "µ", "m", "", "k", "M"};

    /** 三位有效数字加词头：0.00025 F 写成 250 µF。 */
    public static String si(double value, String unit) {
        if (value == 0 || Double.isNaN(value)) return "0 " + unit;
        double size = Math.abs(value);
        int step = Math.clamp((int) Math.floor(Math.log10(size * 1.0000001) / 3), -4, 2);
        double shown = value / Math.pow(1000, step);
        double digits = Math.abs(shown);
        return String.format(Locale.ROOT, digits >= 99.95 ? "%.0f" : digits >= 9.995 ? "%.1f" : "%.2f", shown).replaceAll("(\\.\\d*?)0+$", "$1").replaceAll("\\.$", "")
                + " " + PREFIX[step + 4] + unit;
    }

    /** 元件的数值，一行。 */
    public static MutableComponent describe(Part part) {
        return switch (part.kind()) {
            case RESISTOR -> Component.literal(si(part.a(), "Ω"));
            case CAPACITOR -> part.b() > 0 ? Component.translatable("part.trtr.capacitor", si(part.a(), "F"), si(part.b(), "V")) : Component.literal(si(part.a(), "F"));
            case INDUCTOR -> Component.translatable("part.trtr.inductor", si(part.a(), "H"), si(part.b(), "Ω"));
            case DIODE -> Component.translatable("part.trtr.diode", si(part.a(), "A"), si(part.b(), "V"));
            case VACUUM_DIODE -> Component.translatable("part.trtr.vacuum_diode", si(part.a() * 1000, "A"), si(part.c(), "W"));
            case TRIODE -> Component.translatable("part.trtr.triode", String.format(Locale.ROOT, "%.0f", part.b()), si(part.a() * 1000, "A"), si(part.c(), "W"));
            case TRANSISTOR -> Component.translatable(part.a() < 0 ? "part.trtr.transistor_pnp" : "part.trtr.transistor_npn",
                    String.format(Locale.ROOT, "%.0f", Math.abs(part.a())), si(part.c(), "W"));
            case RELAY -> Component.translatable("part.trtr.relay", si(part.a(), "A"), si(part.b(), "Ω"));
            case CHIP -> Component.translatable("part.trtr.chip");
        };
    }

    /** 元件怎么做的：多少匝、多大。 */
    public static Component describe(Making.Recipe recipe) {
        MutableComponent line = Component.empty();
        for (int axis = 0; axis < recipe.kind().axes.length; axis++) {
            if (axis > 0) line.append(", ");
            line.append(knob(recipe, axis));
        }
        return line;
    }

    /** 一个旋钮停着的值。 */
    public static Component knob(Making.Recipe recipe, int axis) {
        String key = recipe.kind().axes[axis].key();
        double value = recipe.value(axis);
        return switch (key) {
            case "ohms" -> Component.literal(si(value, "Ω"));
            case "core" -> Component.translatable(value > 0 ? "part.trtr.axis.core.iron" : "part.trtr.axis.core.air");
            case "area" -> Component.translatable("part.trtr.axis.value.area", value < 1e4 ? String.format(Locale.ROOT, "%.0f cm²", value) : String.format(Locale.ROOT, "%.1f m²", value / 1e4));
            default -> Component.translatable("part.trtr.axis.value." + key, value == Math.rint(value) ? String.valueOf((long) value) : String.valueOf(value));
        };
    }

    static void tooltip(ItemStack stack, List<Component> lines) {
        // Valves, transistors and chips tell their own story, how they were built and what came of it.
        Part part = stack.has(CircuitModule.MADE.get()) || stack.is(CircuitModule.CRYSTAL_DETECTOR.get()) ? of(stack) : null;
        if (part != null) lines.add(describe(part).withStyle(ChatFormatting.DARK_AQUA));
        Making.Recipe recipe = stack.get(CircuitModule.MADE.get());
        if (recipe != null && recipe.kind().axes.length > 0 && !recipe.kind().axes[0].key().equals("ohms")) {
            lines.add(describe(recipe).copy().withStyle(ChatFormatting.GRAY));
        }
    }

    private Parts() {}
}
