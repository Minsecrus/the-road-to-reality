package com.trtr.arms;

import java.util.stream.Stream;

import com.mojang.serialization.MapCodec;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import com.trtr.chem.AlloySteel;
import com.trtr.chem.ArmsChemistry;
import com.trtr.chem.IronProperties;
import com.trtr.chem.IronProperties.Quench;
import com.trtr.chem.IronProperties.Temper;
import com.trtr.chem.IronProperties.Treatment;
import com.trtr.forge.Workpieces;
import com.trtr.process.Carburising.Profile;
import com.trtr.process.Forging;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.common.crafting.ICustomIngredient;
import net.neoforged.neoforge.common.crafting.IngredientType;

/**
 * 合成原料 trtr:steel_stock：某种锻件，要是钢（grade = steel），或者要是某个牌号的合金钢（spring、high_speed、manganese）。
 * tempered：还要淬过火、回过火，不脆。
 */
public record SteelStock(Item item, String grade, boolean tempered) implements ICustomIngredient {
    public static final MapCodec<SteelStock> CODEC = RecordCodecBuilder.mapCodec(instance -> instance.group(
            BuiltInRegistries.ITEM.byNameCodec().fieldOf("item").forGetter(SteelStock::item),
            Codec.STRING.fieldOf("grade").forGetter(SteelStock::grade),
            Codec.BOOL.optionalFieldOf("tempered", false).forGetter(SteelStock::tempered)).apply(instance, SteelStock::new));

    /** 照一个牌号做的、热处理合适的一件（展览、配方查看器、测试用）：碳钢、弹簧钢回火到紫，高速钢 560 ℃，高锰钢水韧。 */
    public static ItemStack treated(Item item, String grade, double ironMol) {
        ItemStack stack = new ItemStack(item);
        Workpieces.setComposition(stack, ArmsChemistry.steel(grade, ironMol));
        stack.set(com.trtr.forge.ForgeComponents.CARBON.get(), Profile.uniform(IronProperties.carbonPercent(ArmsChemistry.steel(grade, ironMol))));
        Workpieces.setTreatment(stack, grade.equals("wrought") ? Treatment.NONE : new Treatment(Quench.WATER,
                grade.equals("manganese") ? 0 : (int) (grade.equals("high_speed") ? AlloySteel.SECONDARY_FROM_K + 30 : Temper.PURPLE.fromK())));
        return stack;
    }

    @Override
    public boolean test(ItemStack stack) {
        if (!stack.is(item) || tempered && (!Workpieces.treatment(stack).hardened() || Workpieces.toughness(stack, false) < 0.7)) return false;
        AlloySteel.Grade found = Workpieces.grade(stack);
        return grade.equals("steel") ? Workpieces.family(stack) == IronProperties.Family.STEEL && !Workpieces.carbon(stack).blister()
                : found != null && found.key().equals(grade);
    }

    @Override
    public Stream<ItemStack> getItems() {
        return Stream.of(treated(item, grade, Forging.BAR_MOL));
    }

    @Override
    public boolean isSimple() {
        return false;
    }

    @Override
    public IngredientType<?> getType() {
        return ArmsModule.STEEL_STOCK.get();
    }
}
