package com.trtr.integration;

import java.util.ArrayList;
import java.util.List;

import com.trtr.TRTRItems;
import com.trtr.bronze.BronzeModule;
import com.trtr.ironworks.IronworksModule;
import com.trtr.leadsilver.LeadSilverModule;
import com.trtr.process.CastForm;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;

/** 从炉子里、范里、砂型里出来时会发红，自己又没有按成分染色的铸件。不依赖客户端类，好测试。 */
public final class HotCastings {
    public static Item[] items() {
        List<Item> all = new ArrayList<>(List.of(Items.COPPER_INGOT, Items.GOLD_INGOT, BronzeModule.TIN_INGOT.get(), BronzeModule.BRONZE_INGOT.get(),
                BronzeModule.DULL_BELL.get(), LeadSilverModule.LEAD_INGOT.get(), LeadSilverModule.CRUDE_LEAD.get(), LeadSilverModule.SOLDER.get(),
                LeadSilverModule.SILVER_INGOT.get(), LeadSilverModule.SILVER_BUTTON.get(), LeadSilverModule.ZINC_INGOT.get(), LeadSilverModule.BRASS_INGOT.get(),
                IronworksModule.SPIEGELEISEN.get(), IronworksModule.BLAST_FURNACE_SLAG.get(), com.trtr.settler.SettlerModule.COIN.get()));
        for (TRTRItems.CastShape shape : TRTRItems.CastShape.values()) {
            if (shape.head() != null) all.add(shape.head());
        }
        for (CastForm casting : CastForm.values()) {
            if (!casting.sand()) continue;
            Item item = IronworksModule.castingItem(casting);
            if (!(item instanceof BlockItem) && !all.contains(item)) all.add(item);
        }
        return all.toArray(Item[]::new);
    }

    private HotCastings() {}
}
