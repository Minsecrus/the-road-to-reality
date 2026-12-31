package com.trtr.vacuum;

import java.util.stream.Stream;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import com.trtr.chem.Heat;
import com.trtr.chem.Mixture;
import com.trtr.chem.Substance;
import com.trtr.chem.TRTRSubstances;
import com.trtr.component.Compositions;
import com.trtr.electric.ElectricModule;
import com.trtr.fluid.FluidItems;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.common.crafting.ICustomIngredient;
import net.neoforged.neoforge.common.crafting.IngredientType;

/**
 * 合成原料 trtr:holds：里面至少有 mol 这么多的 substance，占全部的 share 以上。
 * form 是什么样的料：loose 一块金属、一份晶体或粉末，配 {@link PortionRecipe} 只取走这么多，剩下的退回来；
 * bar 烧结条、wire 细丝，整件用掉。
 */
public record Holds(String substance, double mol, double share, String form) implements ICustomIngredient {
    public static final MapCodec<Holds> CODEC = RecordCodecBuilder.mapCodec(instance -> instance.group(
            Codec.STRING.fieldOf("substance").forGetter(Holds::substance),
            Codec.DOUBLE.fieldOf("mol").forGetter(Holds::mol),
            Codec.DOUBLE.optionalFieldOf("share", 0.9).forGetter(Holds::share),
            Codec.STRING.optionalFieldOf("form", "loose").forGetter(Holds::form)).apply(instance, Holds::new));

    private boolean loose() {
        return form.equals("loose");
    }

    private boolean shaped(ItemStack stack) {
        if (!loose()) return stack.is(form.equals("bar") ? VacuumModule.SINTERED_BAR.get() : VacuumModule.FINE_WIRE.get());
        return stack.is(ElectricModule.METAL_BUTTON.get()) || stack.is(com.trtr.fluid.FluidModule.CRYSTALS.get());
    }

    private double amount(Mixture mixture) {
        Substance wanted = TRTRSubstances.byId(substance);
        return wanted == null ? 0 : mixture.amountOf(wanted);
    }

    @Override
    public boolean test(ItemStack stack) {
        if (!shaped(stack)) return false;
        Mixture mixture = Compositions.of(stack);
        double amount = amount(mixture);
        return amount >= mol - 1e-6 && amount >= share * mixture.totalMoles() - 1e-9;
    }

    /** 从这一件里取走的那一份。 */
    public Mixture taken(ItemStack stack) {
        Mixture mixture = Compositions.of(stack);
        return mixture.scaled(Math.min(1, mol / amount(mixture)));
    }

    /** 剩下的；不够再取一丝一毫就是空。 */
    public ItemStack left(ItemStack stack) {
        if (!loose()) return ItemStack.EMPTY;
        Mixture mixture = Compositions.of(stack);
        Mixture rest = mixture.scaled(Math.max(0, 1 - mol / amount(mixture)));
        if (rest.totalMoles() < 0.002) return ItemStack.EMPTY;
        return stack.is(ElectricModule.METAL_BUTTON.get()) ? ElectricModule.metal(rest) : FluidItems.crystals(rest);
    }

    @Override
    public Stream<ItemStack> getItems() {
        Substance wanted = TRTRSubstances.byId(substance);
        if (wanted == null) return Stream.empty();
        if (!loose()) {
            boolean bar = form.equals("bar");
            return Stream.of(Compositions.with(bar ? VacuumModule.SINTERED_BAR.get() : VacuumModule.FINE_WIRE.get(),
                    Mixture.of(Heat.AMBIENT_K, wanted, VacuumModule.BAR_MOL / (bar ? 1 : SwagingMachineBlockEntity.COILS))));
        }
        Mixture one = Mixture.of(Heat.AMBIENT_K, wanted, mol);
        // Tungsten and molybdenum come out of the tube furnace as powder, the other metals from cells and furnaces.
        boolean metal = wanted.formula().atoms().size() == 1 && wanted.meltK() < 2500;
        return Stream.of(metal ? ElectricModule.metal(one) : FluidItems.crystals(one));
    }

    @Override
    public boolean isSimple() {
        return false;
    }

    @Override
    public IngredientType<?> getType() {
        return VacuumModule.HOLDS.get();
    }
}
