package com.trtr;

import com.trtr.block.entity.KilnBlockEntity;
import com.trtr.chem.Heat;
import com.trtr.chem.Solution;
import com.trtr.chem.TRTRSubstances;
import com.trtr.fluid.Atmosphere;
import com.trtr.fluid.FluidModule;
import com.trtr.fluid.VesselBlockEntity;
import com.trtr.fluid.VesselKind;
import com.trtr.heat.Fires;
import com.trtr.heat.GreenStackBlock;
import com.trtr.heat.GreenStackBlockEntity;
import com.trtr.heat.HeatModule;
import com.trtr.ironworks.BoilerBlockEntity;
import com.trtr.ironworks.IronworksModule;
import com.trtr.process.FurnaceFuel;
import com.trtr.process.Solutions;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CampfireBlock;
import net.minecraft.world.level.block.CandleBlock;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** 热只有一本账（docs/057）：架在火上的从火里取，烟带着成分走，余热有人接，没人看着的炉子按经过的时间走完。 */
@GameTestHolder(TRTR.MODID)
@PrefixGameTestTemplate(false)
public class HeatGameTests {
    @GameTest(template = "empty")
    public static void whatTheFireGivesIsWhatThePotTakes(GameTestHelper helper) {
        BlockPos fire = new BlockPos(2, 1, 2);
        helper.setBlock(fire, Blocks.CANDLE.defaultBlockState().setValue(CandleBlock.LIT, true));
        helper.assertTrue(Fires.under(helper.getLevel(), helper.absolutePos(fire.above())) == null, "A candle is no fire to boil on");

        helper.setBlock(fire, Blocks.CAMPFIRE);
        helper.setBlock(fire.above(), FluidModule.block(VesselKind.EVAPORATING_PAN));
        VesselBlockEntity pan = helper.getBlockEntity(fire.above());
        pan.setSolution(Solution.water(900));
        var campfire = helper.getLevel().getBlockEntity(helper.absolutePos(fire));
        double wood = Fires.campfireJoules(campfire), cold = pan.solution().temperatureK(), capacity = Solutions.heatCapacity(pan.solution()) + Fires.BODY_J_PER_K;
        for (int i = 0; i < 5; i++) pan.stepSecond();
        double gained = capacity * (pan.solution().temperatureK() - cold), burnt = wood - Fires.campfireJoules(campfire);
        helper.assertTrue(pan.solution().waterMb() == 900 && gained > 2.5e5 && Math.abs(gained - burnt / 2) < 1e-3 * gained,
                "Half of what the wood gave is in the water, the rest went up with the smoke: " + gained + " of " + burnt);
        for (int i = 0; i < 60 && pan.solution().temperatureK() < Solutions.BOILING_K - 1e-6; i++) pan.stepSecond();
        double water = pan.solution().waterMb();
        wood = Fires.campfireJoules(campfire);
        for (int i = 0; i < 10; i++) pan.stepSecond();
        helper.assertTrue(Math.abs((water - pan.solution().waterMb()) * Solutions.VAPORISATION_J_PER_MB - (wood - Fires.campfireJoules(campfire)) / 2) < 1e3,
                "At the boil every joule goes into steam: " + (water - pan.solution().waterMb()) + " mB");

        // It is a pile of wood, not a well of heat: it burns out, and wood keeps it going.
        int seconds = 0;
        while (helper.getBlockState(fire).getValue(CampfireBlock.LIT) && seconds++ < 3600) {
            if (pan.solution().waterMb() < 300) pan.setSolution(Solution.water(900));
            pan.stepSecond();
        }
        helper.assertTrue(seconds > 200 && seconds < 3600 && Fires.under(helper.getLevel(), helper.absolutePos(fire.above())) == null, "The campfire is out after " + seconds + " s");
        helper.assertTrue(Fires.feedCampfire(helper.getLevel(), helper.absolutePos(fire), FurnaceFuel.FIREWOOD)
                && Fires.campfireJoules(campfire) >= FurnaceFuel.FIREWOOD.joules(), "A stick of firewood goes on");
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void aBoilerSmokesAndItsFlueWarmsTheFeedTank(GameTestHelper helper) {
        for (BlockPos pos : BlockPos.betweenClosed(new BlockPos(1, 1, 1), new BlockPos(6, 5, 5))) {
            boolean wall = pos.getX() == 1 || pos.getX() == 6 || pos.getY() == 1 || pos.getY() == 5 || pos.getZ() == 1 || pos.getZ() == 5;
            helper.setBlock(pos, wall ? Blocks.STONE : Blocks.AIR);
        }
        BlockPos at = new BlockPos(3, 2, 3);
        helper.setBlock(at, IronworksModule.COPPER_BOILER.get());
        helper.setBlock(at.east(), FluidModule.block(VesselKind.LARGE_BARREL));
        VesselBlockEntity tank = helper.getBlockEntity(at.east());
        tank.setSolution(Solution.water(4000));
        BoilerBlockEntity boiler = helper.getBlockEntity(at);
        boiler.boiler().setSafetyValve(true);
        boiler.boiler().addWater(10_000, true);
        for (int i = 0; i < 20; i++) boiler.boiler().addFuel(FurnaceFuel.COAL);
        boiler.boiler().ignite();
        double cold = tank.solution().temperatureK();
        for (int i = 0; i < 40; i++) boiler.stepSecond();
        BlockPos air = helper.absolutePos(at.above());
        helper.assertTrue(Atmosphere.concentration(helper.getLevel(), air, TRTRSubstances.CARBON_MONOXIDE) > 0
                && Atmosphere.concentration(helper.getLevel(), air, TRTRSubstances.SULFUR_DIOXIDE) > 0, "Coal under a boiler in a shut room fouls the air like any other fire");
        helper.assertTrue(tank.solution().temperatureK() > cold + 5 && tank.solution().waterMb() == 4000, "The tank against the boiler is warmed by the flue: " + tank.solution().temperatureK());
        helper.succeed();
    }

    /** 同样的两窑：一窑有人守着，一窑烧到一半人走远了，回来时一模一样。 */
    @GameTest(template = "empty")
    public static void aKilnLeftAloneComesToTheSameEnd(GameTestHelper helper) {
        var registries = helper.getLevel().registryAccess();
        KilnBlockEntity[] kilns = new KilnBlockEntity[2];
        for (int i = 0; i < 2; i++) {
            BlockPos pos = new BlockPos(2 + 3 * i, 1, 3);
            helper.setBlock(pos, TRTRBlocks.KILN.get());
            kilns[i] = helper.getBlockEntity(pos);
            kilns[i].insert(new ItemStack(Items.CLAY_BALL, 16));
            for (int piece = 0; piece < 8; piece++) kilns[i].addFuel(FurnaceFuel.FIREWOOD);
            kilns[i].ignite();
            for (int second = 0; second < 50; second++) kilns[i].stepSecond();
        }
        for (int away : new int[] {100, 1500}) { // back while it still burns, and again long after it is out
            for (int second = 0; second < away; second++) kilns[0].stepSecond();
            CompoundTag tag = kilns[1].saveWithoutMetadata(registries);
            tag.putLong("asleep", helper.getLevel().getGameTime() - away * 20L);
            kilns[1].loadWithComponents(tag, registries);
            kilns[1].catchUp();
            helper.assertTrue(Math.abs(kilns[0].temperature() - kilns[1].temperature()) < 1e-3 && kilns[0].isLit() == kilns[1].isLit()
                    && kilns[0].fuelCount() == kilns[1].fuelCount() && kilns[0].ash() == kilns[1].ash()
                    && ItemStack.matches(kilns[0].getItem(2), kilns[1].getItem(2)), "After " + away + " s: " + kilns[0].temperature() + " K and "
                    + kilns[0].getItem(2) + " watched, " + kilns[1].temperature() + " K and " + kilns[1].getItem(2) + " left alone");
        }
        helper.assertTrue(kilns[1].getItem(2).is(Items.BRICK) && kilns[1].temperature() < Heat.AMBIENT_K + 100, "Fired, out and cold");
        helper.succeed();
    }

    /**
     * 木柴里的水：湿柴垛在风里晾一天，挨着窑就几分钟，水吃掉的热一焦不差；湿柴点的窑烧不熟砖，干的烧得熟；
     * 压一只换热器，同样的炭烧得更热，出去的烟反而更凉。
     */
    @GameTest(template = "empty")
    public static void greenWoodDriesInTheWindAndByTheKiln(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        BlockPos out = new BlockPos(1, 1, 1), kilnAt = new BlockPos(4, 1, 4), beside = kilnAt.west(), other = new BlockPos(7, 1, 7);
        helper.setBlock(out, HeatModule.GREEN_STACK.get());
        GreenStackBlockEntity aired = helper.getBlockEntity(out);
        int hours = 0;
        for (; helper.getBlockState(out).is(HeatModule.GREEN_STACK.get()) && hours < 400; hours++) {
            aired.air(60);
            if (aired.waterKg() > 0 && aired.waterKg() < com.trtr.process.WoodDrying.STACK_WATER_KG / 2) {
                helper.assertTrue(helper.getBlockState(out).getValue(GreenStackBlock.HALF), "Half dry, and its ends are paler");
            }
        }
        helper.assertTrue(helper.getBlockState(out).is(TRTRBlocks.FIREWOOD_STACK.get()) && hours > 8 && hours < 120, "A day or so of wind, not " + hours + " minutes");

        helper.setBlock(beside, HeatModule.GREEN_STACK.get());
        helper.setBlock(kilnAt, TRTRBlocks.KILN.get());
        helper.setBlock(other, TRTRBlocks.KILN.get());
        KilnBlockEntity kiln = helper.getBlockEntity(kilnAt), plain = helper.getBlockEntity(other);
        for (KilnBlockEntity each : new KilnBlockEntity[] {kiln, plain}) {
            for (int i = 0; i < 16; i++) each.addFuel(FurnaceFuel.CHARCOAL);
            each.ignite();
        }
        GreenStackBlockEntity warmed = helper.getBlockEntity(beside);
        double before = warmed.waterKg(), offered = warmed.takeHeat(1000, 1200);
        helper.assertTrue(offered == 1000 && Math.abs((before - warmed.waterKg()) * com.trtr.process.WoodDrying.BOIL_J_PER_KG - 1000) < 1e-3, "Every joule it takes goes into steam");
        helper.assertTrue(warmed.takeHeat(1000, 360) == 0, "Air cooler than boiling water drives nothing off this way");
        int seconds = 0;
        for (; helper.getBlockState(beside).is(HeatModule.GREEN_STACK.get()) && seconds < 900; seconds++) {
            kiln.stepSecond();
            plain.stepSecond();
        }
        helper.assertTrue(seconds < 300 && Math.abs(kiln.temperature() - plain.temperature()) < 1e-6, "Dry in " + seconds + " s on heat the kiln had no more use for");
        helper.assertTrue(com.trtr.heat.Warmth.dryingBeside(level, helper.absolutePos(kilnAt.east())) > 0
                && com.trtr.heat.Warmth.dryingBeside(level, helper.absolutePos(out)) == 0, "A rack against the kiln is in the warm");

        var params = com.trtr.process.FurnaceParams.potteryKiln(0);
        double wet = params.targetK(FurnaceFuel.GREEN_FIREWOOD, false), dry = params.targetK(FurnaceFuel.FIREWOOD, false);
        helper.assertTrue(com.trtr.process.KilnRules.ceramicStage(wet) == com.trtr.process.KilnRules.CeramicStage.RAW
                && com.trtr.process.KilnRules.ceramicStage(dry) != com.trtr.process.KilnRules.CeramicStage.RAW, "Green wood bakes no brick at " + wet + " K, dry wood does at " + dry);

        // A vat of hot water left alone is as cool as one that was watched.
        helper.setBlock(out, FluidModule.block(VesselKind.STONEWARE_VAT));
        VesselBlockEntity vat = helper.getBlockEntity(out);
        double[] kelvins = new double[2];
        for (int i = 0; i < 2; i++) {
            vat.setSolution(Solution.water(2000).atTemperature(360));
            if (i == 0) for (int second = 0; second < 40; second++) vat.stepSecond(); else vat.away(40);
            kelvins[i] = vat.solution().temperatureK();
        }
        helper.assertTrue(kelvins[0] < 350 && Math.abs(kelvins[0] - kelvins[1]) < 0.01, "Watched " + kelvins[0] + " K, left alone " + kelvins[1] + " K");

        helper.setBlock(kilnAt.above(), HeatModule.RECUPERATOR.get());
        helper.setBlock(other.above(), Blocks.BRICKS);
        for (int i = 0; i < 16; i++) {
            kiln.addFuel(FurnaceFuel.CHARCOAL);
            plain.addFuel(FurnaceFuel.CHARCOAL);
        }
        double hotter = 0, worn = 0;
        for (int second = 0; second < 900 && helper.getBlockState(kilnAt).is(TRTRBlocks.KILN.get()); second++) {
            kiln.stepSecond();
            plain.stepSecond();
            hotter = Math.max(hotter, kiln.temperature() - plain.temperature());
            worn = Math.max(worn, kiln.furnace().liningWear());
        }
        helper.assertTrue(hotter > 100, "Warm air makes the hotter fire, by " + hotter + " K");
        helper.assertTrue(worn > 0 && !helper.getBlockState(kilnAt).is(TRTRBlocks.KILN.get()) && plain.furnace().liningWear() == 0,
                "and a kiln of river clay slumps in it, while the plain one stands");
        helper.succeed();
    }

    /** 玻璃曲颈甑热震（钠钙炸裂、硼硅扛住）与冷却塔直连氨冷器。 */
    @GameTest(template = "empty")
    public static void glassRetortThermalShockAndCoolingTowerAmmoniaCondenser(GameTestHelper helper) {
        BlockPos sodaPos = new BlockPos(2, 2, 2), boroPos = new BlockPos(4, 2, 2);
        ItemStack sodaRetort = new ItemStack(FluidModule.item(VesselKind.RETORT));
        sodaRetort.set(TRTRComponents.COMPOSITION.get(), com.trtr.component.Composition.of(com.trtr.process.GlassRules.sodaBatch(true)));
        ItemStack boroRetort = new ItemStack(FluidModule.item(VesselKind.RETORT));
        boroRetort.set(TRTRComponents.COMPOSITION.get(), com.trtr.component.Composition.of(com.trtr.process.GlassRules.borosilicateBatch()));
        helper.setBlock(sodaPos, FluidModule.block(VesselKind.RETORT));
        helper.setBlock(boroPos, FluidModule.block(VesselKind.RETORT));
        VesselBlockEntity soda = helper.getBlockEntity(sodaPos), boro = helper.getBlockEntity(boroPos);
        soda.applyComponentsFromItemStack(sodaRetort);
        boro.applyComponentsFromItemStack(boroRetort);
        helper.assertTrue(soda.wall() == com.trtr.process.MaterialCompatibility.Material.GLASS
                && boro.wall() == com.trtr.process.MaterialCompatibility.Material.BOROSILICATE,
                "Walls follow glass composition: " + soda.wall() + " / " + boro.wall());
        Solution boiling = Solution.water(400).atTemperature(373);
        soda.fill(boiling);
        boro.fill(boiling);
        helper.assertTrue(soda.integrity() == 0 && boro.integrity() == com.trtr.process.Corrosion.FULL_INTEGRITY,
                "Boiling water cracks soda-lime (" + soda.integrity() + ") but borosilicate survives (" + boro.integrity() + ")");

        // 冷却塔挨着氨冷器：比空冷多凝氨，并接走冷凝热。
        BlockPos airPos = new BlockPos(2, 2, 5), towerCond = new BlockPos(5, 2, 5), towerPos = towerCond.east();
        helper.setBlock(airPos, com.trtr.synthesis.SynthesisModule.AMMONIA_CONDENSER.get());
        helper.setBlock(towerCond, com.trtr.synthesis.SynthesisModule.AMMONIA_CONDENSER.get());
        helper.setBlock(towerPos.below(), Blocks.WATER);
        helper.setBlock(towerPos, HeatModule.COOLING_TOWER.get());
        helper.setBlock(towerPos.above(), HeatModule.COOLING_TOWER.get());
        com.trtr.heat.CoolingTower tower = helper.getBlockEntity(towerPos);
        tower.stepSecond();
        com.trtr.synthesis.AmmoniaCondenserBlockEntity air = helper.getBlockEntity(airPos);
        com.trtr.synthesis.AmmoniaCondenserBlockEntity cooled = helper.getBlockEntity(towerCond);
        double byAir = air.condense(1.0);
        double byTower = cooled.condense(1.0);
        tower.stepSecond();
        helper.assertTrue(byTower > byAir && tower.watts() > 0,
                "Cooling tower condenses more ammonia (" + byTower + " > " + byAir + ") and takes " + tower.watts() + " W");
        helper.succeed();
    }
}
