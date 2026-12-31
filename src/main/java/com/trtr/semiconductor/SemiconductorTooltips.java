package com.trtr.semiconductor;

import java.util.List;
import java.util.Locale;
import java.util.Set;

import com.trtr.TRTR;
import com.trtr.circuit.Part;
import net.minecraft.ChatFormatting;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.event.entity.player.ItemTooltipEvent;

/** 物品提示。晶体的读数只有量过才写出来；片子写走到了哪一步、下一步缺什么。 */
final class SemiconductorTooltips {
    private static final Set<String> HINTS = Set.of("chlorination_bed", "rectifying_column", "column_section", "siemens_reactor", "zone_refiner",
            "crystal_puller", "wafer_saw", "diffusion_furnace", "etching_sink", "clean_bench", "mask_aligner", "air_filter", "silicon_rectifier",
            "solar_panel", "fused_quartz", "quartz_crucible", "reagent_bottle", "pure_germanium_dioxide", "doping_pellet", "photoresist", "photomask",
            "cat_whisker", "transistor_header", "rf_coil", "filter_pack", "clean_suit", "hot_probe", "four_point_probe", "wire_saw", "crystal_diode");

    static void show(ItemTooltipEvent event) {
        ItemStack stack = event.getItemStack();
        ResourceLocation id = BuiltInRegistries.ITEM.getKey(stack.getItem());
        if (!id.getNamespace().equals(TRTR.MODID)) return;
        List<Component> lines = event.getToolTip();
        if (HINTS.contains(id.getPath())) lines.add(Component.translatable("tooltip.trtr." + id.getPath()).withStyle(ChatFormatting.GRAY));
        Crystal crystal = stack.get(Samples.CRYSTAL.get());
        if (crystal != null) crystal(lines, crystal);
        Wafer wafer = Samples.wafer(stack);
        if (wafer != null) lines.add(stage(wafer).copy().withStyle(wafer.work().flaw().isEmpty() ? ChatFormatting.DARK_AQUA : ChatFormatting.RED));
        Trace trace = stack.get(SemiconductorModule.TRACE.get());
        if (trace != null) lines.add(purity(trace, id.getPath().startsWith("trichloro") ? 5.0e22 : 4.4e22).withStyle(ChatFormatting.DARK_AQUA));
        Dopant dopant = stack.get(SemiconductorModule.DOPANT.get());
        if (dopant != null) lines.add(Component.translatable("tooltip.trtr.dopant." + (dopant.acceptor() ? "p" : "n"), element(dopant)).withStyle(ChatFormatting.DARK_AQUA));
        Double seed = stack.get(SemiconductorModule.SEED.get());
        if (seed != null) lines.add(Component.translatable("tooltip.trtr.dislocations", power(seed)).withStyle(ChatFormatting.DARK_AQUA));
        Part part = id.getPath().endsWith("_diode") || id.getPath().endsWith("_transistor") ? Part.of(stack) : null;
        if (part != null) part(lines, part);
        Double volts = stack.get(SemiconductorModule.REVERSE_VOLTS.get());
        if (volts != null) lines.add(Component.translatable("tooltip.trtr.reverse_volts", Math.round(volts)).withStyle(ChatFormatting.DARK_AQUA));
        Double efficiency = stack.get(SemiconductorModule.EFFICIENCY.get());
        if (efficiency != null) {
            lines.add(Component.translatable("tooltip.trtr.solar_efficiency", String.format(Locale.ROOT, "%.1f", 100 * efficiency)).withStyle(ChatFormatting.DARK_AQUA));
        }
        ChipDesign design = stack.get(SemiconductorModule.DESIGN.get());
        Chip chip = stack.get(Chip.CHIP.get());
        if (chip != null) design = chip.design();
        if (design != null) {
            lines.add(Component.translatable("tooltip.trtr.chip_design", design.name(), design.count(Part.Kind.TRANSISTOR),
                    String.format(Locale.ROOT, "%.1f", 100 * design.area())).withStyle(ChatFormatting.DARK_AQUA));
        } else if (stack.is(SemiconductorModule.PHOTOMASK.get())) {
            lines.add(Component.translatable("message.trtr.mask_transistor").withStyle(ChatFormatting.DARK_AQUA));
        }
        if (chip != null) part(lines, chip.transistor());
    }

    static Component element(Dopant dopant) {
        return Component.translatable("trtr.dopant." + dopant.id());
    }

    static String power(double value) {
        if (value < 1) return "0";
        int exponent = (int) Math.floor(Math.log10(value));
        return exponent < 3 ? String.format(Locale.ROOT, "%.0f", value) : String.format(Locale.ROOT, "%.1f×10^%d", value / Math.pow(10, exponent), exponent);
    }

    private static void crystal(List<Component> lines, Crystal crystal) {
        lines.add(Component.translatable(crystal.single() ? "tooltip.trtr.crystal_single" : crystal.dislocations() <= Crystal.COARSE ? "tooltip.trtr.crystal_coarse"
                : "tooltip.trtr.crystal_poly", crystal.length(), Crystal.LENGTH).withStyle(ChatFormatting.DARK_AQUA));
        if (!crystal.tested()) {
            lines.add(Component.translatable("tooltip.trtr.crystal_untested").withStyle(ChatFormatting.GRAY));
            return;
        }
        Trace head = crystal.cells().getFirst();
        Trace tail = crystal.cells().getLast();
        lines.add(Component.translatable("tooltip.trtr.crystal_reading", ProbeItem.type(crystal.material(), head), ProbeItem.ohms(crystal.material().resistivity(head)),
                ProbeItem.type(crystal.material(), tail), ProbeItem.ohms(crystal.material().resistivity(tail))).withStyle(ChatFormatting.DARK_AQUA));
        if (crystal.single()) lines.add(Component.translatable("tooltip.trtr.dislocations", power(crystal.dislocations())).withStyle(ChatFormatting.DARK_AQUA));
    }

    /** 杂质总数折成几个九。 */
    private static MutableComponent purity(Trace trace, double atoms) {
        double dirt = (trace.donors() + trace.acceptors() + trace.of(Dopant.METAL)) / atoms;
        double nines = dirt <= 0 ? 12 : Math.min(12, -Math.log10(dirt));
        return Component.translatable("tooltip.trtr.nines", String.format(Locale.ROOT, "%.1f", nines), power(trace.donors()), power(trace.acceptors()));
    }

    private static void part(List<Component> lines, Part part) {
        if (part.kind() == Part.Kind.TRANSISTOR) {
            lines.add(Component.translatable(part.a() < 0 ? "tooltip.trtr.transistor_pnp" : "tooltip.trtr.transistor_npn", Math.round(Math.abs(part.a())),
                    scientific(part.b()), String.format(Locale.ROOT, "%.2f", part.c())).withStyle(ChatFormatting.DARK_AQUA));
        } else {
            lines.add(Component.translatable("tooltip.trtr.diode", scientific(part.a()), ProbeItem.ohms(part.c())).withStyle(ChatFormatting.DARK_AQUA));
        }
    }

    private static String scientific(double value) {
        int exponent = (int) Math.floor(Math.log10(Math.max(1e-30, value)));
        return String.format(Locale.ROOT, "%.1f×10^%d", value / Math.pow(10, exponent), exponent);
    }

    /** 这一片走到了哪一步。 */
    static Component stage(Wafer wafer) {
        if (wafer == null) return Component.empty();
        Wafer.Work work = wafer.work();
        if (!work.flaw().isEmpty()) return Component.translatable("message.trtr.device_failure." + work.flaw());
        if (wafer.surface().damage() > 0) return Component.translatable("tooltip.trtr.wafer.sawn");
        if (work.bead() > 0) {
            return work.bead() == 1 ? Component.translatable("tooltip.trtr.wafer.beaded")
                    : Component.translatable("tooltip.trtr.wafer.alloyed", Math.round(work.alloyK()));
        }
        if (work.metal()) return Component.translatable("tooltip.trtr.wafer.metal");
        MutableComponent text = Component.translatable(work.resist() == 1 ? "tooltip.trtr.wafer.coated" : work.resist() == 2 ? "tooltip.trtr.wafer.exposed"
                : wafer.surface().window() ? "tooltip.trtr.wafer.window" : wafer.layers().isEmpty() ? "tooltip.trtr.wafer.polished" : "tooltip.trtr.wafer.diffused",
                work.masks());
        if (wafer.surface().oxide() > 0) text.append(" · ").append(Component.translatable("tooltip.trtr.wafer.oxide", Math.round(wafer.surface().oxide())));
        double[] depth = Devices.junctions(wafer);
        if (depth != null) {
            text.append(" · ").append(Component.translatable("tooltip.trtr.wafer.base", microns(depth[0]), microns(depth[1])));
        } else if (!wafer.layers().isEmpty()) {
            text.append(" · ").append(Component.translatable("tooltip.trtr.wafer.junction", microns(Devices.junction(wafer))));
        }
        return text;
    }

    private static String microns(double cm) {
        return String.format(Locale.ROOT, "%.2f", cm * 1e4);
    }

    private SemiconductorTooltips() {}
}
