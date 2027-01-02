package com.trtr.life;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import com.trtr.TRTR;
import com.trtr.environment.Pollution;
import com.trtr.process.Fishery;
import com.trtr.process.PollutionRules;
import com.trtr.process.Tapping;
import com.trtr.water.Waters;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.TagKey;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.chunk.LevelChunk;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.tick.EntityTickEvent;

/**
 * 一片水里有多少鱼（docs/020 鱼塘），记在区块上；规则在 {@link Fishery}。肥分、水温、流不流都问水那本账
 * （{@link Waters}、{@link Pollution}），不另记。没打过鱼的水不记：那里是天然的鱼量。
 */
@EventBusSubscriber(modid = TRTR.MODID)
public final class Fisheries {
    /** 丢进塘里化开、养鱼的：粪、麸皮、次粉、酒糟、青草。 */
    public static final TagKey<Item> POND_FEED = TagKey.create(Registries.ITEM, ResourceLocation.fromNamespaceAndPath(TRTR.MODID, "pond_feed"));

    /** 一个区块里的鱼，kg，记到 at（一天里的刻）。 */
    public record Stock(double kg, long at) {
        public static final Codec<Stock> CODEC = RecordCodecBuilder.create(instance -> instance.group(
                Codec.DOUBLE.fieldOf("kg").forGetter(Stock::kg), Codec.LONG.fieldOf("at").forGetter(Stock::at)).apply(instance, Stock::new));
    }

    /** 挨着 pos 的一格水；没有是 null。 */
    public static BlockPos water(ServerLevel level, BlockPos pos) {
        for (Direction side : Direction.values()) {
            BlockPos next = pos.relative(side);
            if (Waters.has(level, next)) return next;
        }
        return null;
    }

    /** 这里是冷水还是暖水的鱼。 */
    public static Fishery.Kind kind(ServerLevel level, BlockPos water) {
        return Waters.temperatureK(level, water) >= 295 ? Fishery.Kind.WARM : Fishery.Kind.COLD;
    }

    /** 这里打上来的是什么鱼：暖水里是暖水鱼（拿热带鱼代鲤鱼一类），河里是鲑，别处是鳕。 */
    public static Item fish(ServerLevel level, BlockPos water) {
        return kind(level, water) == Fishery.Kind.WARM ? Items.TROPICAL_FISH
                : level.getBiome(water).is(net.minecraft.tags.BiomeTags.IS_RIVER) ? Items.SALMON : Items.COD;
    }

    /** 这片水此刻养得起多少鱼，kg。 */
    public static double capacity(ServerLevel level, BlockPos water) {
        PollutionRules.Load load = Pollution.at(level, water);
        double other = (1 - PollutionRules.waterSeverity(load)) * (1 - PollutionRules.MERCURY_FISH_LOSS * PollutionRules.mercurySeverity(load));
        return Fishery.capacity(kind(level, water), Waters.temperatureK(level, water), load.nutrients(), Waters.running(level, water), other);
    }

    /** 把这片水的鱼算到此刻；翻了塘的，浮上来几条死鱼。返回现在有多少，kg。 */
    public static double settle(ServerLevel level, BlockPos water) {
        LevelChunk chunk = level.getChunkAt(water);
        long now = level.getDayTime();
        double can = capacity(level, water);
        Stock was = chunk.hasData(LifeWorks.FISH.get()) ? chunk.getData(LifeWorks.FISH.get()) : null;
        double kg = was == null ? Fishery.NATURAL_KG : was.kg();
        double years = was == null ? 0 : Math.max(0, now - was.at()) / Tapping.YEAR_TICKS;
        double warmth = kind(level, water).warmth(Waters.temperatureK(level, water));
        double after = Fishery.grow(Math.max(kg, Fishery.FISH_KG), can, years, warmth);
        int dead = (int) Math.min(3, Math.floor((kg - after) / Fishery.FISH_KG));
        for (int i = 0; i < dead; i++) {
            ItemStack floating = new ItemStack(fish(level, water));
            floating.set(LifeModule.MADE_DAY.get(), com.trtr.process.Freshness.madeFrom(com.trtr.process.Freshness.Kind.FRESH, true, Perishables.today(level)));
            Block.popResource(level, water.above(), floating);
        }
        chunk.setData(LifeWorks.FISH.get(), new Stock(after, now));
        chunk.setUnsaved(true);
        return after;
    }

    /** 打走一条。 */
    public static void take(ServerLevel level, BlockPos water) {
        LevelChunk chunk = level.getChunkAt(water);
        Stock stock = chunk.getData(LifeWorks.FISH.get());
        chunk.setData(LifeWorks.FISH.get(), new Stock(Math.max(0, stock.kg() - Fishery.FISH_KG), stock.at()));
        chunk.setUnsaved(true);
    }

    /** 鱼多的水里下一条进梁的机会：少了的难打，天然的水打到三成上下就很难再打。 */
    public static double catchChance(double kg) {
        return kg / (kg + Fishery.NATURAL_KG / 2);
    }

    /** 粪、麸皮、酒糟丢进水里：化开了，肥分进了水那本账，塘就肥。 */
    @SubscribeEvent
    public static void onFeed(EntityTickEvent.Post event) {
        if (!(event.getEntity() instanceof ItemEntity item) || item.tickCount % 20 != 0 || !item.isInWater()
                || !(item.level() instanceof ServerLevel level) || !item.getItem().is(POND_FEED)) return;
        ItemStack stack = item.getItem();
        Pollution.addNutrients(level, item.blockPosition(), PlantFood.of(stack).times(stack.getCount()).algae());
        item.discard();
    }

    /** 测试、展览：这片水记成有 kg 的鱼。 */
    public static void stock(Level level, BlockPos water, double kg) {
        LevelChunk chunk = level.getChunkAt(water);
        chunk.setData(LifeWorks.FISH.get(), new Stock(kg, level.getDayTime()));
        chunk.setUnsaved(true);
    }

    private Fisheries() {}
}
