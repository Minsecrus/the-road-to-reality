package com.trtr;

import com.trtr.block.entity.KilnBlockEntity;
import com.trtr.chem.FluidSubstances;
import com.trtr.chem.Heat;
import com.trtr.chem.Mixture;
import com.trtr.cold.ColdRooms;
import com.trtr.cold.CompressionSetBlockEntity;
import com.trtr.cold.EvaporatorBlockEntity;
import com.trtr.fluid.Atmosphere;
import com.trtr.forge.ForgeModule;
import com.trtr.forge.Workpieces;
import com.trtr.knowledge.InstrumentItem;
import com.trtr.life.LifeGaps.CottonCropBlock;
import com.trtr.process.AirTemperature;
import com.trtr.process.FurnaceFuel;
import com.trtr.process.FurnaceModel;
import com.trtr.process.FurnaceParams;
import com.trtr.process.Refrigeration;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.commands.FillBiomeCommand;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/**
 * 自然气温从群系一直通到炉子、热工件、温度计和冷库（docs/054 的验收）。时刻和天气全世界共用，
 * 所以单独一批，并且整条测试在同一刻里做完，走之前还原。
 */
@GameTestHolder(TRTR.MODID)
@PrefixGameTestTemplate(false)
public class AirGameTests {
    private static final int NOON = 6000, DAWN = 0;

    private static void biome(GameTestHelper helper, ResourceKey<Biome> biome) {
        ServerLevel level = helper.getLevel();
        // The border between two biomes wanders a few blocks: fill a little beyond the plot.
        var failed = FillBiomeCommand.fill(level, helper.absolutePos(new BlockPos(-4, -4, -4)), helper.absolutePos(new BlockPos(19, 12, 19)),
                level.registryAccess().registryOrThrow(Registries.BIOME).getHolderOrThrow(biome)).right();
        helper.assertTrue(failed.isEmpty(), "The biome is laid: " + failed);
    }

    /** 一窑 32 件砖坯、八份木柴，烧到全熟，再等火灭；返回 {初温, 烧 10 秒的炉温, 烧成用的秒数}，逐秒与没有世界的试算核对。 */
    private static double[] fire(GameTestHelper helper, KilnBlockEntity kiln, double air) {
        ItemStack clay = new ItemStack(Items.CLAY_BALL, 32);
        com.trtr.chem.Mixture load = com.trtr.component.HeatLoad.of(clay);
        helper.assertTrue(kiln.insert(clay) == 32, "The kiln takes the batch");
        FurnaceModel forecast = new FurnaceModel();
        FurnaceParams params = FurnaceParams.potteryKiln(0).withAmbient(air);
        double start = kiln.temperature();
        forecast.startAt(start);
        forecast.setWare(load, air);
        for (int i = 0; i < 8; i++) {
            helper.assertTrue(kiln.addFuel(FurnaceFuel.FIREWOOD), "Room for the wood");
            forecast.addFuel(FurnaceFuel.FIREWOOD, params);
        }
        helper.assertTrue(kiln.ignite() && forecast.ignite(), "It lights");
        double early = 0;
        int seconds = 0;
        while (!kiln.getItem(1).is(Items.BRICK)) {
            helper.assertTrue(++seconds <= 400, "Eight pieces of wood fire the batch anywhere; at " + kiln.temperature() + " K");
            kiln.stepSecond();
            forecast.step(params, true);
            helper.assertTrue(Math.abs(kiln.temperature() - forecast.temperature()) < 1e-6, "The forecast holds: "
                    + kiln.temperature() + " against " + forecast.temperature());
            if (seconds == 10) early = kiln.temperature();
        }
        while (kiln.isLit()) kiln.stepSecond();
        for (int slot = 0; slot < 2; slot++) helper.assertTrue(kiln.takeOut().getCount() == 16, "Sixteen bricks to a shelf");
        return new double[] {start, early, seconds};
    }

    @GameTest(template = "plant", batch = "natural_air", skyAccess = true)
    public static void theAirReachesTheKilnTheIronAndTheColdStore(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        long time = level.getDayTime();
        try {
            level.setDayTime(NOON);

            // One thing at a time in one biome: the height, the hour, the weather, a roof, the depth.
            BlockPos low = helper.absolutePos(new BlockPos(8, 0, 8)).atY(90), high = low.atY(190);
            double mild = Atmosphere.naturalK(level, low);
            helper.assertTrue(Math.abs(mild - Heat.AMBIENT_K) < 1, "A clear noon on the plains is what every recipe is set for: " + mild);
            helper.assertTrue(Math.abs(mild - Atmosphere.naturalK(level, high) - 100 * AirTemperature.LAPSE_K_PER_BLOCK) < 1e-6,
                    "A hundred blocks up the height counts once: " + Atmosphere.naturalK(level, high));
            level.setRainLevel(1);
            double wet = Atmosphere.naturalK(level, low);
            BlockPos sheltered = low.east(2);
            level.setBlockAndUpdate(sheltered.above(2), Blocks.STONE.defaultBlockState());
            double dry = Atmosphere.naturalK(level, sheltered);
            level.setRainLevel(0);
            level.removeBlock(sheltered.above(2), false);
            helper.assertTrue(CottonCropBlock.warm(level, low) && !CottonCropBlock.warm(level, high), "Cotton grows on the plain, not up there");
            helper.assertTrue(wet < dry && dry < mild, "Rain cools the noon and a roof keeps it off: " + wet + ", " + dry + ", " + mild);

            // The same hot bar cools faster where the air is colder.
            long now = level.getGameTime();
            double[] left = new double[2];
            for (int i = 0; i < 2; i++) {
                ItemStack bar = new ItemStack(ForgeModule.WROUGHT_IRON_BAR.get());
                Workpieces.setTemperature(bar, 1300, now, Atmosphere.ambientK(level, i == 0 ? low : high));
                left[i] = Workpieces.temperature(bar, now + 2400);
            }
            helper.assertTrue(left[1] < left[0] - 2, "A bar left two minutes up there is colder: " + left[1] + " against " + left[0]);

            // The same kiln in three countries.
            double[][] runs = new double[3][];
            var countries = java.util.List.of(Biomes.SNOWY_PLAINS, Biomes.PLAINS, Biomes.DESERT);
            KilnBlockEntity kiln = null;
            for (int i = 0; i < 3; i++) {
                biome(helper, countries.get(i));
                BlockPos pos = new BlockPos(5 + 3 * i, 1, 11);
                helper.setBlock(pos, TRTRBlocks.KILN.get());
                kiln = helper.getBlockEntity(pos);
                kiln.stepSecond(); // one cold second: a new kiln takes the temperature of its place
                double air = Atmosphere.ambientK(level, helper.absolutePos(pos));
                String read = InstrumentItem.thermometer(air, true, ItemStack.EMPTY).args().getFirst();
                helper.assertTrue(read.equals(String.valueOf(Math.round(air))), "The thermometer reads the same air: " + read);
                runs[i] = fire(helper, kiln, air);
                helper.assertTrue(i > 0 || runs[i][0] < 273 && Atmosphere.waterK(level, helper.absolutePos(pos)) == 273,
                        "It freezes on the snow plains at noon, and the water stands at the ice: " + runs[i][0]);
                helper.assertTrue(i == 0 || runs[i][0] > runs[i - 1][0] + 5 && runs[i][1] > runs[i - 1][1] && runs[i][2] <= runs[i - 1][2],
                        "The warmer the country the less the kiln has to make up: " + java.util.Arrays.deepToString(runs));
            }
            // Fired again while hot it starts from what it kept, and is ready sooner.
            helper.assertTrue(runs[2][0] > Heat.AMBIENT_K + 5, "The desert is hot at noon: " + runs[2][0]);
            double[] again = fire(helper, kiln, runs[2][0]);
            helper.assertTrue(again[0] > 800 && again[2] < runs[2][2], "The hot kiln keeps its heat: " + again[0] + " K, " + again[2] + " s");

            // Day and night above the ground and deep in it, still in the desert.
            BlockPos open = helper.absolutePos(new BlockPos(8, 1, 14)), deep = open.atY(level.getMinBuildHeight() + 1);
            double day = Atmosphere.naturalK(level, open), rock = Atmosphere.naturalK(level, deep);
            level.setDayTime(DAWN);
            double night = Atmosphere.naturalK(level, open);
            helper.assertTrue(day - night > 10, "The desert night is cold: " + night + " after " + day);
            helper.assertTrue(Atmosphere.naturalK(level, deep) == rock && night < rock && rock < day && Atmosphere.waterK(level, open) == rock,
                    "The rock below and the water keep the mean: " + rock);
            level.setDayTime(NOON);

            coldStoreInTheHeat(helper);
            helper.succeed();
        } finally {
            level.setRainLevel(0);
            level.setDayTime(time);
            biome(helper, Biomes.PLAINS);
        }
    }

    /** 沙漠正午砌一间砖墙冷库：库外还是热的，库里降下来；停了机慢慢回到库外的温度，越过 293 K 也不停。 */
    private static void coldStoreInTheHeat(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        CompressionSetBlockEntity set = ColdGameTests.plant(helper, "CHILL");
        EvaporatorBlockEntity coil = helper.getBlockEntity(new BlockPos(7, 2, 1));
        for (BlockPos pos : BlockPos.betweenClosed(new BlockPos(6, 1, 2), new BlockPos(9, 4, 5))) {
            boolean wall = pos.getX() == 6 || pos.getX() == 9 || pos.getZ() == 2 || pos.getZ() == 5 || pos.getY() == 1 || pos.getY() == 4;
            if (wall) helper.setBlock(pos, Blocks.STONE_BRICKS);
        }
        helper.setBlock(new BlockPos(7, 2, 2), Blocks.AIR);
        for (BlockPos pos : new BlockPos[] {new BlockPos(7, 1, 1), new BlockPos(7, 3, 1), new BlockPos(7, 2, 0)}) {
            helper.setBlock(pos, Blocks.STONE_BRICKS);
        }
        set.receiveGas(Mixture.of(Heat.AMBIENT_K, FluidSubstances.AMMONIA, Refrigeration.CHARGE_MOL));
        helper.assertTrue(coil.serves() == EvaporatorBlockEntity.Serves.ROOM, "The coil makes a cold store: " + coil.serves());
        BlockPos inside = helper.absolutePos(new BlockPos(7, 2, 3)), outside = helper.absolutePos(new BlockPos(12, 2, 4));
        double air = Atmosphere.ambientK(level, outside);
        for (int i = 0; i < 300; i++) ColdGameTests.second(set, coil);
        helper.assertTrue(ColdRooms.coldStore(level, inside) && Atmosphere.ambientK(level, inside) == coil.roomK(),
                "The store is pulled down in the heat: " + coil.roomK());
        helper.assertTrue(set.condenserK() > Refrigeration.WATER_COOLED_K, "and its water is warmer than in a mild country: " + set.condenserK());
        helper.assertTrue(Atmosphere.ambientK(level, outside) == air && air > Heat.AMBIENT_K + 5 && !ColdRooms.coldStore(level, outside),
                "Outside it is as hot as before: " + Atmosphere.ambientK(level, outside));
        double before = coil.roomK();
        for (int i = 0; i < 600; i++) coil.stepSecond();
        double warming = coil.roomK();
        for (int i = 0; i < 8000; i++) coil.stepSecond();
        helper.assertTrue(before < warming - 5 && warming < Heat.AMBIENT_K && coil.roomK() > Heat.AMBIENT_K + 3 && coil.roomK() <= air,
                "Stopped, it creeps back to the air outside: " + before + ", " + warming + ", " + coil.roomK() + " of " + air);
    }
}
