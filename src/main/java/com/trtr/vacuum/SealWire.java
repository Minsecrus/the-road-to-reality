package com.trtr.vacuum;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import com.trtr.chem.Element;
import com.trtr.chem.Mixture;
import com.trtr.chem.SynthesisSubstances;
import com.trtr.chem.TRTRSubstances;
import com.trtr.component.Compositions;
import com.trtr.electric.ElectricModule;
import com.trtr.process.Conductors;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.Nullable;

/** 封接丝是什么金属、膨胀多少（1e-6/K，一位小数）。 */
public record SealWire(String metal, double expansion) {
    public static final Codec<SealWire> CODEC = RecordCodecBuilder.create(instance -> instance.group(
            Codec.STRING.fieldOf("metal").forGetter(SealWire::metal),
            Codec.DOUBLE.fieldOf("expansion").forGetter(SealWire::expansion)).apply(instance, SealWire::new));
    public static final StreamCodec<ByteBuf, SealWire> STREAM_CODEC = StreamCodec.composite(ByteBufCodecs.STRING_UTF8, SealWire::metal,
            ByteBufCodecs.DOUBLE, SealWire::expansion, SealWire::new);

    /** 做一批封接丝要的芯料，mol；铂贵，只埋在玻璃里那一小截用它。 */
    private static final double PLATINUM_MOL = 0.1, IRON_MOL = 2;

    private static SealWire of(String metal, double expansion) {
        return new SealWire(metal, Math.rint(expansion * 10) / 10);
    }

    /** 这块金属配上铜，拉出来的封接丝；不能用返回 null。 */
    @Nullable
    public static SealWire drawn(ItemStack core) {
        if (core.is(net.minecraft.world.item.Items.COPPER_INGOT)) return of("copper", ValveRules.COPPER_EXPANSION);
        Mixture metal = Compositions.of(core);
        double total = metal.totalMoles();
        if (total <= 0) return null;
        if (core.is(VacuumModule.FINE_WIRE.get())) {
            return metal.amountOf(SynthesisSubstances.TUNGSTEN) >= 0.9 * total ? of("tungsten", ValveRules.TUNGSTEN_EXPANSION) : null;
        }
        if (!core.is(ElectricModule.METAL_BUTTON.get())) return null;
        if (metal.amountOf(SynthesisSubstances.PLATINUM) >= Math.max(PLATINUM_MOL, 0.8 * total)) return of("platinum", ValveRules.PLATINUM_EXPANSION);
        double nickel = Conductors.massPercent(metal, Element.NI), iron = Conductors.massPercent(metal, Element.FE);
        if (metal.amountOf(TRTRSubstances.IRON) + metal.amountOf(SynthesisSubstances.NICKEL) < IRON_MOL || nickel + iron < 95) return null;
        return of("nickel_iron", ValveRules.sheathedExpansion(ValveRules.nickelIronExpansion(100 * nickel / (nickel + iron))));
    }

    /** 封得住钠钙、铅玻璃的灯泡。 */
    public boolean fitsSoftGlass() {
        return ValveRules.sealHolds("soda_lime", expansion, true);
    }
}
