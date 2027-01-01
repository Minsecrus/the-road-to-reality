package com.trtr.life;

import java.util.ArrayList;
import java.util.List;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import com.trtr.TRTRItems;
import com.trtr.fluid.Atmosphere;
import com.trtr.process.Grazing;
import com.trtr.process.Nutrients;
import com.trtr.process.PlantMatter;
import com.trtr.process.SoilRules;
import com.trtr.process.SoilRules.Dose;
import com.trtr.process.SoilRules.Soil;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;

/**
 * 草场：每一格草地上还有多少草。没人动过的是野草地，不记；啃过、割过的才有一条，长回去就忘掉。
 *
 * <p>看得出来：草足的地方一丛丛立着，啃过的是贴地的草皮，啃过了头露出黄土，要等旁边的草慢慢爬回来。
 * 草里的氮磷钾从脚下的土里来，被吃走多少，土里少多少（{@link Soils}）。
 */
public final class Pasture {
    private record Sward(double kg, long day) {}

    /** 一个区块里动过的草地。 */
    public static final class Map {
        private record Entry(long pos, double kg, long day) {
            static final Codec<Entry> CODEC = RecordCodecBuilder.create(instance -> instance.group(Codec.LONG.fieldOf("pos").forGetter(Entry::pos),
                    Codec.DOUBLE.fieldOf("kg").forGetter(Entry::kg), Codec.LONG.fieldOf("day").forGetter(Entry::day)).apply(instance, Entry::new));
        }

        public static final Codec<Map> CODEC = Entry.CODEC.listOf().xmap(entries -> {
            Map map = new Map();
            for (Entry entry : entries) map.swards.put(entry.pos(), new Sward(entry.kg(), entry.day()));
            return map;
        }, map -> {
            List<Entry> entries = new ArrayList<>();
            map.swards.long2ObjectEntrySet().forEach(each -> entries.add(new Entry(each.getLongKey(), each.getValue().kg(), each.getValue().day())));
            return entries;
        });

        private final Long2ObjectOpenHashMap<Sward> swards = new Long2ObjectOpenHashMap<>();

        public boolean isEmpty() {
            return swards.isEmpty();
        }
    }

    /** 能长草的地面；啃秃了的泥土等着旁边的草爬回来。 */
    private static boolean turf(BlockState state) {
        return state.is(Blocks.GRASS_BLOCK);
    }

    /** ground 这格草地上此刻有多少草，kg；不是草地是 0。盖着雪、压着东西的吃不到。 */
    public static double kg(ServerLevel level, BlockPos ground) {
        if (!turf(level.getBlockState(ground))) return 0;
        BlockState above = level.getBlockState(ground.above());
        if (!above.isAir() && !above.is(Blocks.SHORT_GRASS) && !above.is(Blocks.TALL_GRASS) && !above.is(Blocks.FERN) && above.isSolid()) return 0;
        if (above.is(Blocks.SNOW)) return 0;
        LevelChunk chunk = level.getChunkAt(ground);
        Sward sward = chunk.hasData(LifeModule.PASTURE.get()) ? chunk.getData(LifeModule.PASTURE.get()).swards.get(ground.asLong()) : null;
        if (sward == null) return Grazing.WILD_KG;
        long today = Perishables.today(level);
        return Math.max(sward.kg(), Grazing.grown(sward.kg(), warmth(level, ground), feeds(level, ground), today - sward.day()));
    }

    private static double warmth(ServerLevel level, BlockPos ground) {
        return com.trtr.process.AirTemperature.growing(Atmosphere.dailyK(level, ground.above()), Grazing.GROWS_ABOVE_K);
    }

    /** 地里的氮供得上几成：存到一半就够草长。 */
    private static double feeds(ServerLevel level, BlockPos ground) {
        return Soils.enabled(level) ? SoilRules.satisfaction(Soils.get(level, ground).fullN(), 0.5) : 1;
    }

    /** 这一格草一天最多长出多少，kg：留茬合适、不啃过头的时候。 */
    static double mostPerDay(ServerLevel level, BlockPos ground) {
        return kg(level, ground) <= 0 ? 0 : Grazing.FULL_KG / 4 * warmth(level, ground) * feeds(level, ground);
    }

    /** 从这一格拿走最多 kg 公斤草，啃到 leave 为止；返回真拿到的。草里的养分从土里扣，扣不出来的说明草本来就长不了那么多。 */
    static double take(ServerLevel level, BlockPos ground, double kg, double leave, Nutrients perKg) {
        double standing = kg(level, ground);
        double taken = Math.min(kg, standing - leave);
        if (taken <= 0) return 0;
        if (Soils.enabled(level)) {
            Soil soil = Soils.get(level, ground);
            taken *= soil.store().covers(perKg.times(taken));
            if (taken <= 0) return 0;
            Soils.set(level, ground, soil.with(soil.store().minus(perKg.times(taken)).positive()));
        }
        put(level, ground, standing - taken);
        return taken;
    }

    private static void put(ServerLevel level, BlockPos ground, double kg) {
        LevelChunk chunk = level.getChunkAt(ground);
        chunk.getData(LifeModule.PASTURE.get()).swards.put(ground.asLong(), new Sward(kg, Perishables.today(level)));
        chunk.setUnsaved(true);
        show(level, ground, kg);
    }

    /** 让这一格看上去就是这么多草。 */
    private static void show(ServerLevel level, BlockPos ground, double kg) {
        BlockPos above = ground.above();
        BlockState plant = level.getBlockState(above);
        if (kg <= Grazing.BARE_KG) {
            if (plant.is(Blocks.SHORT_GRASS)) level.removeBlock(above, false);
            level.setBlock(ground, Blocks.DIRT.defaultBlockState(), 3);
        } else if (kg < Grazing.GRAZED_KG) {
            if (plant.is(Blocks.SHORT_GRASS) || plant.is(Blocks.FERN)) level.removeBlock(above, false);
        } else if (kg >= Grazing.TUSSOCK_KG && plant.isAir() && Math.floorMod(ground.hashCode() * 31, 3) == 0) {
            level.setBlock(above, Blocks.SHORT_GRASS.defaultBlockState(), 3);
        }
    }

    /** 一天看一遍这个区块：长到哪了看得出来，长回野草地的就不再记。 */
    static void tend(ServerLevel level, LevelChunk chunk) {
        if (!chunk.hasData(LifeModule.PASTURE.get())) return;
        Map map = chunk.getData(LifeModule.PASTURE.get());
        long today = Perishables.today(level);
        for (long at : map.swards.keySet().toLongArray()) {
            BlockPos ground = BlockPos.of(at);
            Sward sward = map.swards.get(at);
            BlockState state = level.getBlockState(ground);
            if (!turf(state)) {
                // Bare earth keeps its place in the book, so that the grass that creeps back starts thin.
                if (state.is(Blocks.DIRT) || state.is(Blocks.COARSE_DIRT)) map.swards.put(at, new Sward(Grazing.BARE_KG * 2, today));
                else map.swards.remove(at);
                continue;
            }
            double kg = kg(level, ground);
            show(level, ground, kg);
            if (kg >= Grazing.WILD_KG) map.swards.remove(at);
            else if (sward.day() != today) map.swards.put(at, new Sward(kg, today));
        }
        chunk.setUnsaved(true);
    }

    /** 一件植物纤维合多少干草，kg。 */
    private static final double FIBRE_KG = PlantMatter.of("trtr:plant_fiber").dryKg();

    /** 这一格的草高得值得下镰刀。 */
    public static boolean worthMowing(ServerLevel level, BlockPos ground) {
        return kg(level, ground) >= 2 * Grazing.STUBBLE_KG;
    }

    /** 拿镰刀割一片草，半径 reach，留着茬。割下来的干草一件件交给割草的人；没草可割返回空。 */
    public static ItemStack mow(ServerLevel level, BlockPos centre, int reach) {
        double kg = 0;
        Nutrients perKg = PlantMatter.of("trtr:plant_fiber").nutrients().times(1 / FIBRE_KG);
        List<BlockPos> cut = new ArrayList<>();
        for (BlockPos near : BlockPos.betweenClosed(centre.offset(-reach, -1, -reach), centre.offset(reach, 1, reach))) {
            if (kg(level, near) > Grazing.STUBBLE_KG) cut.add(near.immutable());
        }
        for (BlockPos ground : cut) kg += take(level, ground, Grazing.FULL_KG, Grazing.STUBBLE_KG, perKg);
        int fibres = (int) Math.floor(kg / FIBRE_KG);
        // What does not make a whole bundle stays lying on the meadow.
        double left = kg - fibres * FIBRE_KG;
        if (left > 1e-9 && !cut.isEmpty()) Soils.add(level, cut.getFirst(), new Dose(perKg.times(left), 0, 0, 0));
        return fibres == 0 ? ItemStack.EMPTY : new ItemStack(TRTRItems.PLANT_FIBER.get(), fibres);
    }

    private Pasture() {}
}
