package com.trtr.civ;

import java.util.List;
import java.util.Optional;

import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import it.unimi.dsi.fastutil.objects.ObjectArrayList;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.storage.loot.LootContext;
import net.minecraft.world.level.storage.loot.predicates.LootItemCondition;
import net.neoforged.neoforge.common.loot.IGlobalLootModifier;
import net.neoforged.neoforge.common.loot.LootModifier;

/**
 * 从战利品里剔除世界此刻不该有的东西（docs/021 二）：标签 {@code trtr:banned_loot/always} 里的一律剔除，
 * {@code trtr:banned_loot/until_level_N} 里的在文明等级低于 N 时剔除。可选的 {@code extra} 标签无条件剔除，
 * 用来配合 {@code conditions} 只管某几张表（僵尸的胡萝卜、土豆）。
 *
 * <p>只管生物掉落、钓鱼、以物易物这类。结构里的宝箱、陶罐、发射器、刷怪笼奖励和考古与原版相同；
 * 方块掉落（{@code blocks/} 下的表）也不管：玩家拆自己放的铁块应该拿回铁块。
 * 规则 trtrVanillaStructures 开启时整个不生效。
 */
public final class BannedLootModifier extends LootModifier {
    public static final MapCodec<BannedLootModifier> CODEC = RecordCodecBuilder.mapCodec(instance -> codecStart(instance)
            .and(TagKey.codec(Registries.ITEM).optionalFieldOf("extra").forGetter(modifier -> modifier.extra))
            .apply(instance, BannedLootModifier::new));

    /** 不过滤的表：方块掉落，和结构里原本就有的东西。 */
    private static final List<String> UNFILTERED = List.of("blocks/", "chests/", "pots/", "dispensers/", "spawners/", "archaeology/");

    private final Optional<TagKey<Item>> extra;

    public BannedLootModifier(LootItemCondition[] conditions, Optional<TagKey<Item>> extra) {
        super(conditions);
        this.extra = extra;
    }

    @Override
    protected ObjectArrayList<ItemStack> doApply(ObjectArrayList<ItemStack> loot, LootContext context) {
        ResourceLocation table = context.getQueriedLootTableId();
        if (table != null && UNFILTERED.stream().anyMatch(table.getPath()::startsWith) || CivModule.vanillaWorld(context.getLevel())) {
            return loot;
        }
        int level = Civilization.level(context.getLevel());
        loot.removeIf(stack -> extra.isPresent() ? stack.is(extra.get()) : BannedLoot.isBanned(stack, level));
        return loot;
    }

    @Override
    public MapCodec<? extends IGlobalLootModifier> codec() {
        return CODEC;
    }
}
