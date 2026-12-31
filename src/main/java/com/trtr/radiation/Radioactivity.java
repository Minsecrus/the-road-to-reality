package com.trtr.radiation;

import java.util.IdentityHashMap;
import java.util.Map;
import java.util.function.ToDoubleFunction;

import com.trtr.chem.Mixture;
import com.trtr.chem.Substance;
import com.trtr.chem.Uranium;
import com.trtr.component.Compositions;
import com.trtr.geology.GeoOres;
import com.trtr.process.Ores;
import com.trtr.process.RadiationRules;
import com.trtr.process.geo.OreType;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;

/** 一件东西有多强：一米外 mSv/h。矿和镭从成分算，别的东西（封好的源、烧过的燃料）自己登记一条。 */
public final class Radioactivity {
    private static final Map<Item, ToDoubleFunction<ItemStack>> ITEMS = new IdentityHashMap<>();

    /** 扩展点：这种物品一件的强弱。 */
    public static synchronized void register(Item item, ToDoubleFunction<ItemStack> strength) {
        ITEMS.put(item, strength);
    }

    /** 一叠的强弱。封好的源、燃料棒有几件算几件；矿这样的散料堆在一起自己挡着自己，按件数的平方根算。 */
    public static double of(ItemStack stack) {
        if (stack.isEmpty()) return 0;
        ToDoubleFunction<ItemStack> own = ITEMS.get(stack.getItem());
        if (own != null) return own.applyAsDouble(stack) * stack.getCount();
        double one = of(Compositions.of(stack));
        return one <= 0 ? 0 : one * Math.sqrt(stack.getCount());
    }

    public static double of(Mixture mixture) {
        double total = 0;
        for (var entry : mixture.asMap().entrySet()) total += entry.getValue() * perMol(entry.getKey());
        return total;
    }

    private static double perMol(Substance substance) {
        if (substance == Uranium.RADIUM_BARITE || substance == Uranium.RADIUM_BARIUM_CARBONATE || substance == Uranium.RADIUM_BARIUM_CHLORIDE) {
            return RadiationRules.RADIUM_MG_PER_MOL_BARIUM * RadiationRules.RADIUM_PER_MG;
        }
        int atoms = substance.formula().atoms().getOrDefault(com.trtr.chem.Element.U, 0);
        if (atoms == 0) return 0;
        // The radium of the ore stays behind in the residue (RADIUM_BARITE), so here it is only what the uranium itself gives off.
        return atoms * RadiationRules.RADIUM_MG_PER_MOL_URANIUM * RadiationRules.RADIUM_PER_MG * RadiationRules.PURE_URANIUM_FACTOR;
    }

    /** 矿层里的一格矿；不是铀矿返回 0。 */
    public static double ofOre(BlockState state) {
        OreType type = GeoOres.typeOf(state);
        if (type != OreType.PITCHBLENDE && type != OreType.CARNOTITE) return 0;
        Ores.Grade grade = state.hasProperty(com.trtr.block.MalachiteOreBlock.GRADE)
                ? state.getValue(com.trtr.block.MalachiteOreBlock.GRADE).ore() : Ores.Grade.MEDIUM;
        double share = Uranium.uraniumMol(type.composition(grade)) / Uranium.uraniumMol(OreType.PITCHBLENDE.composition(Ores.Grade.MEDIUM));
        return RadiationRules.ORE_BLOCK * share;
    }

    private Radioactivity() {}
}
