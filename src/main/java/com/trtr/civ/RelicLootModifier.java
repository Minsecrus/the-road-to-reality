package com.trtr.civ;

import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import it.unimi.dsi.fastutil.objects.ObjectArrayList;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.storage.loot.LootContext;
import net.minecraft.world.level.storage.loot.LootTable;
import net.minecraft.world.level.storage.loot.predicates.LootItemCondition;
import net.neoforged.neoforge.common.loot.IGlobalLootModifier;
import net.neoforged.neoforge.common.loot.LootModifier;

/**
 * 往几种原版箱子里添"前人遗物"（docs/021 二：地牢、神殿、雪屋、矿井）；原版的产出一件不少。
 */
public final class RelicLootModifier extends LootModifier {
    public static final MapCodec<RelicLootModifier> CODEC = RecordCodecBuilder.mapCodec(instance -> codecStart(instance)
            .and(ResourceKey.codec(Registries.LOOT_TABLE).fieldOf("table").forGetter(modifier -> modifier.table))
            .apply(instance, RelicLootModifier::new));

    private final ResourceKey<LootTable> table;

    public RelicLootModifier(LootItemCondition[] conditions, ResourceKey<LootTable> table) {
        super(conditions);
        this.table = table;
    }

    @SuppressWarnings("deprecation")
    @Override
    protected ObjectArrayList<ItemStack> doApply(ObjectArrayList<ItemStack> loot, LootContext context) {
        if (CivModule.vanillaWorld(context.getLevel())) {
            return loot;
        }
        var relics = context.getResolver().get(Registries.LOOT_TABLE, table);
        if (relics.isEmpty()) {
            return loot;
        }
        // 子表不再过一遍全局修改器。
        relics.get().value().getRandomItemsRaw(context, LootTable.createStackSplitter(context.getLevel(), loot::add));
        return loot;
    }

    @Override
    public MapCodec<? extends IGlobalLootModifier> codec() {
        return CODEC;
    }
}
