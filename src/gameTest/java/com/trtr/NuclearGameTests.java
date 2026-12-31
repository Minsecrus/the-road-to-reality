package com.trtr;

import com.trtr.chem.ElectricSubstances;
import com.trtr.chem.FluidSubstances;
import com.trtr.chem.Heat;
import com.trtr.chem.LateChemSubstances;
import com.trtr.chem.Mixture;
import com.trtr.chem.Solution;
import com.trtr.chem.Uranium;
import com.trtr.component.Compositions;
import com.trtr.fluid.FluidModule;
import com.trtr.fluid.VesselBlockEntity;
import com.trtr.fluid.VesselKind;
import com.trtr.geology.GeoOres;
import com.trtr.process.Ores;
import com.trtr.process.RadiationRules;
import com.trtr.process.geo.OreType;
import com.trtr.radiation.Contamination;
import com.trtr.radiation.Exposure;
import com.trtr.radiation.RadiationField;
import com.trtr.radiation.RadiationModule;
import com.trtr.settler.SettlerModule;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** Radioactivity and nuclear power end to end (docs/045). The numbers themselves are in NuclearRulesTest. */
@GameTestHolder(TRTR.MODID)
@PrefixGameTestTemplate(false)
public class NuclearGameTests {
    private static final double K = Heat.AMBIENT_K;

    private static VesselBlockEntity vat(GameTestHelper helper, int x, Mixture solids, Solution liquor) {
        BlockPos pos = new BlockPos(x, 1, 1);
        helper.setBlock(pos, FluidModule.block(VesselKind.SETTLING_TANK));
        VesselBlockEntity vat = helper.getBlockEntity(pos);
        vat.setSolution(liquor);
        vat.addSolids(solids);
        for (int second = 0; second < 5; second++) vat.stepSecond();
        return vat;
    }

    /** Ore in, yellowcake and radium out: the uranium goes with the acid, the radium stays with the barium, peroxide leaves the manganese behind. */
    @GameTest(template = "empty")
    public static void oreGivesYellowcakeAndRadium(GameTestHelper helper) {
        Mixture ore = GeoOres.composition(OreType.PITCHBLENDE, Ores.Grade.MEDIUM);
        double uranium = Uranium.uraniumMol(ore);
        Mixture charge = ore.plus(ElectricSubstances.PYROLUSITE, 1.5);
        VesselBlockEntity leach = vat(helper, 1, charge, Solution.of(3000, FluidSubstances.SULFURIC_ACID, 7));
        double dissolved = leach.solution().solutes().amountOf(Uranium.URANYL_SULFATE);
        helper.assertTrue(dissolved > 0.95 * uranium, "The acid takes the uranium: " + dissolved + " of " + uranium);
        Mixture residue = leach.takeSediment();
        helper.assertTrue(residue.contains(Uranium.RADIUM_BARITE), "The radium stays with the barium in the residue");

        VesselBlockEntity crude = vat(helper, 2, Mixture.empty(K), leach.solution());
        crude.fill(Solution.of(800, FluidSubstances.AMMONIA, 24));
        for (int second = 0; second < 90; second++) crude.stepSecond();
        ItemStack cake = crude.scrape();
        helper.assertTrue(cake.is(RadiationModule.YELLOWCAKE.get()) && Compositions.of(cake).contains(Uranium.MANGANESE_HYDROXIDE), "Crude yellowcake carries manganese: " + cake);

        Mixture whole = Mixture.empty(K);
        for (var entry : Compositions.of(cake).asMap().entrySet()) whole = whole.plus(entry.getKey(), entry.getValue() * cake.getCount());
        VesselBlockEntity pure = vat(helper, 3, whole, Solution.of(3000, FluidSubstances.SULFURIC_ACID, 12));
        pure.fill(Solution.of(500, LateChemSubstances.HYDROGEN_PEROXIDE, 6));
        for (int second = 0; second < 90; second++) pure.stepSecond();
        ItemStack peroxide = pure.scrape();
        helper.assertTrue(peroxide.is(RadiationModule.YELLOWCAKE.get()) && Compositions.of(peroxide).contains(Uranium.URANIUM_PEROXIDE)
                && !Compositions.of(peroxide).contains(Uranium.MANGANESE_HYDROXIDE), "Peroxide brings down the uranium alone: " + Compositions.of(peroxide));

        Mixture barium = residue.filter(substance -> substance == Uranium.RADIUM_BARITE).scaled(10);
        VesselBlockEntity soda = vat(helper, 4, barium, Solution.of(2000, FluidSubstances.SODIUM_CARBONATE, 3).atTemperature(370));
        VesselBlockEntity acid = vat(helper, 5, soda.takeSediment(), Solution.of(300, FluidSubstances.HYDROCHLORIC_ACID, 3));
        acid.evaporate(5000, true);
        helper.assertTrue(acid.sediment().contains(Uranium.RADIUM_BARIUM_CHLORIDE), "Boiled down, the radium-bearing chloride crystallises: " + acid.sediment());
        helper.succeed();
    }

    /** A chest of radium irradiates whoever stands by it, lead stops it, a splash of water clears spilt activity. */
    @GameTest(template = "empty")
    public static void doseFollowsDistanceShieldingAndWashing(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        BlockPos chest = helper.absolutePos(new BlockPos(1, 1, 4)), near = helper.absolutePos(new BlockPos(3, 1, 4)), far = helper.absolutePos(new BlockPos(6, 1, 4));
        level.setBlock(chest, Blocks.CHEST.defaultBlockState(), 3);
        ((ChestBlockEntity) level.getBlockEntity(chest)).setItem(0, new ItemStack(RadiationModule.RADIUM_TUBE.get(), 16));
        var settler = SettlerModule.SETTLER.get().create(level);
        settler.setPos(Vec3.atBottomCenterOf(near));
        level.addFreshEntity(settler);
        double close = Exposure.around(level, settler);
        settler.setPos(Vec3.atBottomCenterOf(far));
        double away = Exposure.around(level, settler);
        helper.assertTrue(close > 3 * away && away > 0, "Distance thins it: " + close + " near, " + away + " far");
        settler.setPos(Vec3.atBottomCenterOf(near));
        for (int second = 0; second < 30; second++) Exposure.second(level, settler);
        double dose = Exposure.of(settler).body();
        helper.assertTrue(Math.abs(dose - 30 * close * RadiationRules.HOURS_PER_SECOND) < 0.2 * dose, "Thirty seconds of it are reckoned up: " + dose);
        for (int y = 0; y < 3; y++) for (int z = 3; z <= 5; z++) helper.setBlock(new BlockPos(2, 1 + y, z), RadiationModule.LEAD_BRICKS.get());
        helper.assertTrue(Exposure.around(level, settler) < 0.01 * close, "A lead wall stops it");
        settler.discard();

        BlockPos ground = helper.absolutePos(new BlockPos(6, 0, 1));
        level.setBlock(ground, Blocks.STONE.defaultBlockState(), 3);
        Contamination.add(level, ground, 10);
        double before = RadiationField.at(level, Vec3.upFromBottomCenterOf(ground, 2));
        com.trtr.bronze.JarItem.pourWater(level, ground, 1000);
        helper.assertTrue(before > 0 && Contamination.at(level, ground) < 3, "A jar of water washes most of it away: " + Contamination.at(level, ground));
        helper.succeed();
    }
}
