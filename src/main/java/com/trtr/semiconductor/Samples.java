package com.trtr.semiconductor;

import java.util.List;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import com.trtr.TRTRComponents;
import com.trtr.chem.Mixture;
import com.trtr.component.Compositions;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.registries.DeferredHolder;

/** 晶体、晶圆、痕量杂质的数据组件：存盘的写法，和物品之间的往来。规则类本身不依赖 Minecraft。 */
public final class Samples {
    static final Codec<Dopant> DOPANT_CODEC = Codec.STRING.xmap(id -> Dopant.valueOf(id.toUpperCase(java.util.Locale.ROOT)), Dopant::id);
    private static final Codec<Semiconductor> MATERIAL_CODEC = Codec.STRING.xmap(id -> Semiconductor.valueOf(id.toUpperCase(java.util.Locale.ROOT)), Semiconductor::id);
    static final Codec<Trace> TRACE_CODEC = Codec.unboundedMap(DOPANT_CODEC, Codec.DOUBLE).xmap(Trace::new, Trace::perCm3);

    private static final Codec<Crystal> CRYSTAL_CODEC = RecordCodecBuilder.create(instance -> instance.group(
            MATERIAL_CODEC.fieldOf("material").forGetter(Crystal::material),
            TRACE_CODEC.listOf().fieldOf("cells").forGetter(Crystal::cells),
            Codec.BOOL.optionalFieldOf("single", false).forGetter(Crystal::single),
            Codec.DOUBLE.optionalFieldOf("dislocations", Crystal.POLY).forGetter(Crystal::dislocations),
            Codec.BOOL.optionalFieldOf("tested", false).forGetter(Crystal::tested)).apply(instance, Crystal::new));

    private static final Codec<Wafer.Surface> SURFACE_CODEC = RecordCodecBuilder.create(instance -> instance.group(
            Codec.DOUBLE.fieldOf("micron").forGetter(Wafer.Surface::micron),
            Codec.DOUBLE.optionalFieldOf("damage", 0.0).forGetter(Wafer.Surface::damage),
            Codec.DOUBLE.optionalFieldOf("oxide", 0.0).forGetter(Wafer.Surface::oxide),
            Codec.BOOL.optionalFieldOf("window", false).forGetter(Wafer.Surface::window),
            Codec.DOUBLE.optionalFieldOf("defects", 0.0).forGetter(Wafer.Surface::defects)).apply(instance, Wafer.Surface::new));
    private static final Codec<Wafer.Layer> LAYER_CODEC = RecordCodecBuilder.create(instance -> instance.group(
            DOPANT_CODEC.fieldOf("dopant").forGetter(Wafer.Layer::dopant),
            Codec.DOUBLE.fieldOf("dose").forGetter(Wafer.Layer::dose),
            Codec.DOUBLE.fieldOf("dt").forGetter(Wafer.Layer::dt)).apply(instance, Wafer.Layer::new));
    private static final Codec<Wafer.Work> WORK_CODEC = RecordCodecBuilder.create(instance -> instance.group(
            Codec.INT.optionalFieldOf("resist", 0).forGetter(Wafer.Work::resist),
            Codec.INT.optionalFieldOf("masks", 0).forGetter(Wafer.Work::masks),
            Codec.INT.optionalFieldOf("bead", 0).forGetter(Wafer.Work::bead),
            Codec.DOUBLE.optionalFieldOf("alloy_k", 0.0).forGetter(Wafer.Work::alloyK),
            Codec.BOOL.optionalFieldOf("metal", false).forGetter(Wafer.Work::metal),
            Codec.STRING.optionalFieldOf("flaw", "").forGetter(Wafer.Work::flaw),
            ChipDesign.CODEC.optionalFieldOf("design").forGetter(Wafer.Work::design)).apply(instance, Wafer.Work::new));
    private static final Codec<Wafer> WAFER_CODEC = RecordCodecBuilder.create(instance -> instance.group(
            MATERIAL_CODEC.fieldOf("material").forGetter(Wafer::material),
            TRACE_CODEC.fieldOf("body").forGetter(Wafer::body),
            Codec.BOOL.optionalFieldOf("single", false).forGetter(Wafer::single),
            Codec.DOUBLE.optionalFieldOf("dislocations", Crystal.POLY).forGetter(Wafer::dislocations),
            SURFACE_CODEC.fieldOf("surface").forGetter(Wafer::surface),
            LAYER_CODEC.listOf().optionalFieldOf("layers", List.of()).forGetter(Wafer::layers),
            WORK_CODEC.optionalFieldOf("work", Wafer.Work.NONE).forGetter(Wafer::work)).apply(instance, Wafer::new));

    public static final DeferredHolder<DataComponentType<?>, DataComponentType<Crystal>> CRYSTAL = TRTRComponents.COMPONENTS
            .registerComponentType("crystal", builder -> builder.persistent(CRYSTAL_CODEC).networkSynchronized(ByteBufCodecs.fromCodec(CRYSTAL_CODEC)));
    public static final DeferredHolder<DataComponentType<?>, DataComponentType<Wafer>> WAFER = TRTRComponents.COMPONENTS
            .registerComponentType("wafer", builder -> builder.persistent(WAFER_CODEC).networkSynchronized(ByteBufCodecs.fromCodec(WAFER_CODEC)));

    /** 这件物品当晶体看是什么：带组件的按组件；电炉出的硅、粗锗按成分折成段数。都不是返回 null。 */
    public static Crystal crystal(ItemStack stack) {
        Crystal crystal = stack.get(CRYSTAL.get());
        if (crystal != null || stack.isEmpty() || stack.isDamageableItem()) return crystal;
        Mixture mixture = Compositions.of(stack);
        for (Semiconductor material : Semiconductor.values()) {
            double mol = mixture.amountOf(material.substance());
            int cells = (int) Math.floor(mol / Crystal.cellMol(material) + 1e-6);
            if (cells > 0 && mol >= 0.98 * mixture.totalMoles()) {
                return Crystal.even(material, material == Semiconductor.SILICON ? Crystal.METALLURGICAL : Crystal.CRUDE_GERMANIUM,
                        Math.min(cells, 4 * Crystal.LENGTH));
            }
        }
        return null;
    }

    public static Wafer wafer(ItemStack stack) {
        return stack.get(WAFER.get());
    }

    public static ItemStack put(ItemStack stack, Crystal crystal) {
        stack.set(CRYSTAL.get(), crystal);
        return stack;
    }

    public static ItemStack put(ItemStack stack, Wafer wafer) {
        stack.set(WAFER.get(), wafer);
        return stack;
    }

    private Samples() {}
}
