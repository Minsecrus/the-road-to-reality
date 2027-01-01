package com.trtr.life;

import java.util.ArrayList;
import java.util.List;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import com.trtr.process.SoilRules;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.RotatedPillarBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.chunk.LevelChunk;

/**
 * 干草捆：割来的草晒干捆好，留着草不长的时候喂。堆成垛，还剩多少一眼看得出来。
 *
 * <p>坏从外头坏起：淋得着雨的那一层、挨着湿泥地的那一层先发暗，再发霉；里头的不动。所以苫个顶、垫块木板，
 * 或者堆得高一点、露在外面的少一点。露天直接堆在地上的草捆一冬坏掉四分之一到三成，多半坏在挨地的一面
 * （密西西比州立大学、明尼苏达大学推广站的储草对比）；这里一捆就是外头那一层，所以整捆坏。
 */
public final class HayBaleBlock extends RotatedPillarBlock {
    /** 受了潮，颜色发暗，再不管就霉了。 */
    public static final BooleanProperty DAMP = BooleanProperty.create("damp");
    /** 平均的天气里一季淋下的雨（整天的几成），正好把露天的一捆淋坏。 */
    private static final double RAIN_ROTS = SoilRules.AVERAGE_RAIN * SoilRules.SEASON_DAYS;
    /** 挨着泥地，不淋雨也要这么多天。 */
    private static final double GROUND_ROTS_DAYS = 1.5 * SoilRules.SEASON_DAYS;

    public HayBaleBlock(Properties properties) {
        super(properties);
        registerDefaultState(defaultBlockState().setValue(DAMP, false));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        super.createBlockStateDefinition(builder);
        builder.add(DAMP);
    }

    /** 摔在草垛上，和原版的干草块一样。 */
    @Override
    public void fallOn(Level level, BlockState state, BlockPos pos, net.minecraft.world.entity.Entity entity, float distance) {
        entity.causeFallDamage(distance, 0.2F, level.damageSources().fall());
    }

    /** 一个区块里的草捆各湿了几成，1 就霉了。 */
    public static final class Stacks {
        private record Entry(long pos, double wet, long day) {
            static final Codec<Entry> CODEC = RecordCodecBuilder.create(instance -> instance.group(Codec.LONG.fieldOf("pos").forGetter(Entry::pos),
                    Codec.DOUBLE.fieldOf("wet").forGetter(Entry::wet), Codec.LONG.fieldOf("day").forGetter(Entry::day)).apply(instance, Entry::new));
        }

        public static final Codec<Stacks> CODEC = Entry.CODEC.listOf().xmap(entries -> {
            Stacks stacks = new Stacks();
            for (Entry entry : entries) stacks.bales.put(entry.pos(), entry);
            return stacks;
        }, stacks -> new ArrayList<>(stacks.bales.values()));

        private final Long2ObjectOpenHashMap<Entry> bales = new Long2ObjectOpenHashMap<>();

        public boolean isEmpty() {
            return bales.isEmpty();
        }
    }

    @Override
    protected void onPlace(BlockState state, Level level, BlockPos pos, BlockState old, boolean moved) {
        super.onPlace(state, level, pos, old, moved);
        if (!(level instanceof ServerLevel) || old.is(this)) return;
        LevelChunk chunk = level.getChunkAt(pos);
        chunk.getData(LifeModule.HAY.get()).bales.put(pos.asLong(), new Stacks.Entry(pos.asLong(), state.getValue(DAMP) ? 0.5 : 0, Perishables.today(level)));
        chunk.setUnsaved(true);
    }

    @Override
    protected void onRemove(BlockState state, Level level, BlockPos pos, BlockState next, boolean moved) {
        if (level instanceof ServerLevel && !next.is(this)) {
            LevelChunk chunk = level.getChunkAt(pos);
            if (chunk.hasData(LifeModule.HAY.get())) chunk.getData(LifeModule.HAY.get()).bales.remove(pos.asLong());
            chunk.setUnsaved(true);
        }
        super.onRemove(state, level, pos, next, moved);
    }

    /** 把这个区块里的草捆算到今天：哪天下了多少雨照雨量记录，离开多久都一样。 */
    public static void weather(ServerLevel level, LevelChunk chunk) {
        if (!chunk.hasData(LifeModule.HAY.get()) || !Perishables.enabled(level)) return;
        Stacks stacks = chunk.getData(LifeModule.HAY.get());
        RainGauge gauge = RainGauge.of(level);
        long today = Perishables.today(level);
        for (Stacks.Entry bale : List.copyOf(stacks.bales.values())) {
            BlockPos pos = BlockPos.of(bale.pos());
            BlockState state = level.getBlockState(pos);
            if (!(state.getBlock() instanceof HayBaleBlock)) {
                stacks.bales.remove(bale.pos());
                continue;
            }
            if (bale.day() >= today) continue;
            double wet = bale.wet();
            if (RainGauge.reaches(level, pos)) for (long day = bale.day(); day < today; day++) wet += gauge.on(day) / RAIN_ROTS;
            if (onDampGround(level, pos)) wet += (today - bale.day()) / GROUND_ROTS_DAYS;
            stacks.bales.put(bale.pos(), new Stacks.Entry(bale.pos(), wet, today));
            if (wet >= 1) level.setBlock(pos, LifeModule.MOULDY_HAY.get().defaultBlockState().setValue(AXIS, state.getValue(AXIS)), 3);
            else if (wet >= 0.5 != state.getValue(DAMP)) level.setBlock(pos, state.setValue(DAMP, wet >= 0.5), 3);
        }
        chunk.setUnsaved(true);
    }

    /** 测试：这一捆已经在这里放了 days 天。 */
    public static void backdate(ServerLevel level, BlockPos pos, long days) {
        level.getChunkAt(pos).getData(LifeModule.HAY.get()).bales.computeIfPresent(pos.asLong(), (at, bale) -> new Stacks.Entry(at, bale.wet(), bale.day() - days));
    }

    /** 底下就是泥土，而且这里会下雨：地气从下头往上返。 */
    private static boolean onDampGround(ServerLevel level, BlockPos pos) {
        return level.getBlockState(pos.relative(Direction.DOWN)).is(BlockTags.DIRT)
                && level.getBiome(pos).value().getPrecipitationAt(pos) != Biome.Precipitation.NONE;
    }
}
