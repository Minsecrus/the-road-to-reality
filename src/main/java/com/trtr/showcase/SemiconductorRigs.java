package com.trtr.showcase;

import static com.trtr.showcase.Rigs.add;
import static net.minecraft.core.Direction.UP;

import com.trtr.chem.FluidSubstances;
import com.trtr.chem.Heat;
import com.trtr.chem.LateChemSubstances;
import com.trtr.chem.LeadSilverSubstances;
import com.trtr.chem.Mixture;
import com.trtr.chem.Oils;
import com.trtr.chem.Solution;
import com.trtr.chem.Substance;
import com.trtr.chem.SynthesisSubstances;
import com.trtr.chem.TRTRSubstances;
import com.trtr.electric.ElectricModule;
import com.trtr.electric.TransformerCoilBlockEntity;
import com.trtr.fluid.GasHolderBlockEntity;
import com.trtr.semiconductor.CrystalPullerBlockEntity;
import com.trtr.semiconductor.Crystal;
import com.trtr.semiconductor.DiffusionFurnaceBlockEntity;
import com.trtr.semiconductor.Dopant;
import com.trtr.semiconductor.EtchingSinkBlockEntity;
import com.trtr.semiconductor.Planar;
import com.trtr.semiconductor.RectifyingColumnBlockEntity;
import com.trtr.semiconductor.Semiconductor;
import com.trtr.semiconductor.SemiconductorModule;
import com.trtr.semiconductor.SemiconductorSubstances;
import com.trtr.semiconductor.Trace;
import com.trtr.semiconductor.Wafer;
import com.trtr.semiconductor.ZoneRefinerBlockEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/**
 * Rigs of the semiconductor works. The street lies to the south of this hall, and the machines turn their backs to the busbar:
 * behind it stands the turbine that drives the dynamo.
 */
final class SemiconductorRigs {
    /** A turbine and dynamo in the back corner and a busbar along z = 3 from x = 2 to the given end. */
    private static void power(Rig rig, int to) {
        power(rig, to, 4);
    }

    private static void power(Rig rig, int to, int head) {
        rig.turbine(1, 1, head);
        rig.set(1, 0, 2, "gearbox");
        rig.set(1, 0, 3, "dynamo[facing=north]");
        for (int x = 2; x <= to; x++) rig.wire(x, 0, 3, "busbar");
    }

    /** A gas holder standing on something, open, with a pipe on into the machine below the pipe's end. */
    private static void gas(Rig rig, int x, int to, int z, Substance gas) {
        rig.set(x, 1, z, "gas_holder");
        rig.<GasHolderBlockEntity>be(x, 1, z).accept(Mixture.of(Heat.AMBIENT_K, gas, 40));
        for (int at = Math.min(x, to) + (x < to ? 1 : 0); at <= Math.max(x, to) - (x < to ? 0 : 1); at++) rig.set(at, 1, z, "gas_pipe");
        rig.set(x, 0, z, "minecraft:smooth_stone");
        rig.set(x, 2, z, "minecraft:redstone_block");
    }

    private static ItemStack solid(Substance substance, double mol) {
        return com.trtr.fluid.FluidItems.crystals(Mixture.of(Heat.AMBIENT_K, substance, mol));
    }

    private static final Trace PURE = Trace.of(Dopant.BORON, 1e12, Dopant.PHOSPHORUS, 3e12);

    private static ItemStack rod() {
        return SemiconductorModule.stack(Crystal.even(Semiconductor.SILICON, PURE, Crystal.LENGTH));
    }

    private static ItemStack single(Semiconductor material, Dopant dopant, double perCm3) {
        Crystal even = Crystal.even(material, Trace.of(dopant, perCm3, Dopant.METAL, 1e11), Crystal.LENGTH);
        return SemiconductorModule.stack(new Crystal(material, even.cells(), true, 0, false));
    }

    /** Polished wafers, as they come from the acid. */
    private static ItemStack wafers(Semiconductor material, Dopant dopant, double perCm3, int count) {
        Crystal crystal = com.trtr.semiconductor.Samples.crystal(single(material, dopant, perCm3));
        ItemStack stack = SemiconductorModule.wafer(Planar.etched(Wafer.sawn(crystal, 0)));
        stack.setCount(count);
        return stack;
    }

    static void register() {
        add(Hall.ELECTRONICS, "germanium_refinery", 16, 6, rig -> {
            // From the dirt of the zinc works to a bar pure to eight nines, one machine for each step.
            power(rig, 14);
            Mixture dirt = Mixture.of(Heat.AMBIENT_K, SemiconductorSubstances.GERMANIUM_DIOXIDE, 1.5).plus(LeadSilverSubstances.ZINC_OXIDE, 2)
                    .plus(SemiconductorSubstances.INDIUM_OXIDE, 0.3).plus(TRTRSubstances.SILICA, 4);
            rig.set(3, 0, 4, "chlorination_bed[facing=north]");
            rig.use(3, 0, 4, com.trtr.fluid.FluidItems.crystals(dirt), UP);
            gas(rig, 2, 3, 4, FluidSubstances.HYDROCHLORIC_ACID);
            rig.set(5, 0, 4, "rectifying_column[facing=north]");
            for (int y = 1; y <= 4; y++) rig.set(5, y, 4, "column_section");
            rig.<RectifyingColumnBlockEntity>be(5, 0, 4).fill(Oils.of(Mixture.of(Heat.AMBIENT_K, SemiconductorSubstances.GERMANIUM_TETRACHLORIDE, 4)));
            rig.use(5, 0, 4, rig.stack("reagent_bottle", 8), UP);
            rig.set(7, 0, 4, "etching_sink[facing=north]");
            rig.set(7, 1, 4, "chimney");
            rig.<EtchingSinkBlockEntity>be(7, 0, 4).fill(Solution.water(900));
            ItemStack bottle = rig.stack("germanium_tetrachloride_bottle");
            bottle.set(SemiconductorModule.TRACE.get(), Trace.of(Dopant.ARSENIC, 5e10, Dopant.METAL, 1e10));
            rig.use(7, 0, 4, bottle, UP);
            rig.set(9, 0, 4, "diffusion_furnace[facing=north]");
            ItemStack oxide = rig.stack("pure_germanium_dioxide", 2);
            oxide.set(SemiconductorModule.TRACE.get(), Trace.of(Dopant.ARSENIC, 5e10, Dopant.METAL, 1e10));
            rig.use(9, 0, 4, oxide, UP);
            rig.<DiffusionFurnaceBlockEntity>be(9, 0, 4).setSetpoint(950);
            gas(rig, 8, 9, 4, TRTRSubstances.HYDROGEN);
            rig.set(11, 0, 4, "zone_refiner[facing=north]");
            rig.use(11, 0, 4, SemiconductorModule.stack(Crystal.even(Semiconductor.GERMANIUM, Trace.of(Dopant.ARSENIC, 2e18, Dopant.BORON, 1e14, Dopant.METAL, 5e17), Crystal.LENGTH)), UP);
            rig.<ZoneRefinerBlockEntity>be(11, 0, 4).setProgram(0, 4);
            rig.set(13, 0, 4, "zone_refiner[facing=north]");
            rig.use(13, 0, 4, rig.stack("rf_coil"), UP);
            rig.use(13, 0, 4, rod(), UP);
            rig.use(13, 0, 4, SemiconductorModule.seed(Semiconductor.SILICON, 1e3, 1), UP);
            rig.<ZoneRefinerBlockEntity>be(13, 0, 4).setProgram(0, 1);
            rig.chain(3, 5, rig.stack("slag"), solid(SemiconductorSubstances.GERMANIUM_DIOXIDE, 0.5), rig.stack("germanium_tetrachloride_bottle"), rig.stack("pure_germanium_dioxide"),
                    rig.stack("germanium_bar"), rig.stack("germanium_crystal"), solid(SemiconductorSubstances.INDIUM, 0.5));
            rig.supply(solid(SemiconductorSubstances.GERMANIUM_DIOXIDE, 0.5).copyWithCount(4), SemiconductorModule.stack(Crystal.even(Semiconductor.GERMANIUM,
                    Trace.of(Dopant.ARSENIC, 2e18, Dopant.BORON, 1e14, Dopant.METAL, 5e17), Crystal.LENGTH)), rod());
            for (String tool : new String[] {"hot_probe", "four_point_probe", "wire_saw"}) rig.supply(tool, 1);
            rig.supply("reagent_bottle", 16);
        });
        add(Hall.ELECTRONICS, "silicon_works", 14, 6, rig -> {
            // Hydrogen chloride over ground silicon, the column, and the rods: three bottles of distilled trichlorosilane make one rod.
            power(rig, 12, 6);
            rig.set(4, 0, 4, "chlorination_bed[facing=north]");
            rig.use(4, 0, 4, ElectricModule.metal(Mixture.of(Heat.AMBIENT_K, SemiconductorSubstances.SILICON, 40)), UP);
            gas(rig, 2, 4, 4, FluidSubstances.HYDROCHLORIC_ACID);
            rig.set(7, 0, 4, "rectifying_column[facing=north]");
            for (int y = 1; y <= 5; y++) rig.set(7, y, 4, "column_section");
            rig.<RectifyingColumnBlockEntity>be(7, 0, 4).fill(Oils.of(Mixture.of(Heat.AMBIENT_K, SemiconductorSubstances.TRICHLOROSILANE, 28)
                    .plus(SemiconductorSubstances.SILICON_TETRACHLORIDE, 4)));
            rig.use(7, 0, 4, rig.stack("reagent_bottle", 8), UP);
            rig.set(11, 0, 4, "siemens_reactor[facing=north]");
            ItemStack silane = rig.stack("trichlorosilane_bottle", 6);
            silane.set(SemiconductorModule.TRACE.get(), Trace.of(Dopant.BORON, 7e10, Dopant.PHOSPHORUS, 8e10, Dopant.METAL, 1e10));
            rig.use(11, 0, 4, silane, UP);
            gas(rig, 9, 11, 4, TRTRSubstances.HYDROGEN);
            rig.chain(2, 5, ElectricModule.metal(Mixture.of(Heat.AMBIENT_K, SemiconductorSubstances.SILICON, 10)), rig.stack("trichlorosilane_bottle"), rig.stack("silicon_rod"),
                    rig.stack("silicon_crystal"), rig.stack("silicon_wafer"));
            rig.supply("reagent_bottle", 16);
        });
        add(Hall.ELECTRONICS, "crystal_pulling", 14, 8, rig -> {
            // Left: the comparator reads the girth and trims the heat through a ring of comparators, so nobody has to watch.
            // Right: charged, all but the seed: put it in and work the knobs. Behind, the saw on the turbine's own shaft.
            power(rig, 11);
            rig.set(0, 0, 2, "wafer_saw[facing=north]");
            rig.use(0, 0, 2, single(Semiconductor.SILICON, Dopant.PHOSPHORUS, 4e15), UP);
            rig.use(0, 0, 2, solid(LateChemSubstances.SILICON_CARBIDE, 2), UP);
            for (int x : new int[] {4, 10}) {
                rig.set(x, 0, 4, "crystal_puller[facing=north]");
                rig.use(x, 0, 4, rod(), UP);
                rig.use(x, 0, 4, rod(), UP);
                rig.use(x, 0, 4, rig.stack("quartz_crucible"), UP);
                rig.use(x, 0, 4, SemiconductorModule.pellets(Dopant.PHOSPHORUS, 2), UP);
                rig.check(rig.<CrystalPullerBlockEntity>be(x, 0, 4).cells() == 2 * Crystal.LENGTH, "the puller did not take its charge");
            }
            rig.set(5, 0, 4, "minecraft:comparator[facing=west]");
            rig.set(6, 0, 4, "minecraft:redstone_wire");
            rig.set(6, 0, 5, "minecraft:comparator[facing=north]");
            rig.set(6, 0, 6, "minecraft:redstone_wire");
            rig.set(5, 0, 6, "minecraft:comparator[facing=east]");
            rig.set(4, 0, 6, "minecraft:redstone_wire");
            rig.set(4, 0, 5, "minecraft:comparator[facing=south]");
            rig.use(4, 0, 4, SemiconductorModule.seed(Semiconductor.SILICON, 1e3, 1), UP);
            rig.supply(SemiconductorModule.seed(Semiconductor.SILICON, 1e3, 4), SemiconductorModule.seed(Semiconductor.GERMANIUM, 1e3, 4), rod(), rod(), rod(), rod(),
                    SemiconductorModule.pellets(Dopant.PHOSPHORUS, 32), SemiconductorModule.pellets(Dopant.BORON, 32));
            rig.supply("quartz_crucible", 8);
            rig.supply("four_point_probe", 1);
            rig.supply("wire_saw", 1);
        });
        add(Hall.ELECTRONICS, "clean_room", 14, 10, rig -> {
            // A tight glass-fronted room; two fan filter units in its west wall blow filtered air in, and the current comes in through them.
            power(rig, 1);
            for (int z = 4; z <= 5; z++) rig.wire(1, 0, z, "busbar");
            rig.shell(2, 0, 4, 10, 3, 9, rig.s("minecraft:white_concrete"), true);
            for (int x = 3; x <= 9; x++) for (int y = 0; y <= 2; y++) rig.set(x, y, 9, "minecraft:glass");
            for (int x = 3; x <= 9; x++) for (int z = 5; z <= 8; z++) {
                rig.loose(x, 0, z, "minecraft:air");
                rig.set(x, 3, z, "minecraft:glass");
            }
            rig.set(6, 0, 9, "minecraft:birch_door[facing=north,half=lower]");
            rig.set(6, 1, 9, "minecraft:birch_door[facing=north,half=upper]");
            for (int y = 0; y <= 1; y++) for (int z = 5; z <= (y == 0 ? 5 : 6); z++) {
                rig.set(2, y, z, "air_filter[facing=west]");
                rig.use(2, y, z, rig.stack("filter_pack"), net.minecraft.core.Direction.EAST);
            }
            rig.set(3, 0, 5, "clean_bench[facing=north]");
            rig.use(3, 0, 5, wafers(Semiconductor.GERMANIUM, Dopant.ARSENIC, 1.5e15, 8), UP);
            rig.use(3, 0, 5, rig.stack("cat_whisker", 64), UP);
            rig.use(3, 0, 5, rig.stack("cat_whisker", 64), UP);
            rig.use(3, 0, 5, rig.stack("transistor_header", 64), UP);
            rig.set(4, 0, 5, "mask_aligner[facing=north]");
            rig.use(4, 0, 5, rig.stack("photomask"), UP);
            Wafer blank = com.trtr.semiconductor.Samples.wafer(wafers(Semiconductor.SILICON, Dopant.PHOSPHORUS, 4e15, 1));
            for (int s = 0; s < 25; s++) blank = Planar.second(blank, 1400, Planar.Ambient.STEAM, null);
            ItemStack coated = SemiconductorModule.wafer(Planar.coated(blank));
            coated.setCount(8);
            rig.use(4, 0, 5, coated, UP);
            rig.set(5, 0, 5, "diffusion_furnace[facing=north]");
            rig.use(5, 0, 5, wafers(Semiconductor.SILICON, Dopant.PHOSPHORUS, 4e15, 16), UP);
            rig.use(5, 0, 5, SemiconductorModule.pellets(Dopant.BORON, 2), UP);
            rig.<DiffusionFurnaceBlockEntity>be(5, 0, 5).setSetpoint(1450);
            rig.set(7, 0, 5, "etching_sink[facing=north]");
            rig.set(6, 0, 5, "minecraft:smooth_stone");
            rig.wire(6, 1, 5, "busbar");
            rig.wire(5, 1, 5, "busbar");
            rig.wire(7, 1, 5, "busbar");
            rig.<EtchingSinkBlockEntity>be(7, 0, 5).fill(Solution.of(800, SynthesisSubstances.HYDROFLUORIC_ACID, 6).plusSolute(FluidSubstances.NITRIC_ACID, 3));
            rig.set(8, 0, 5, "incandescent_lamp");
            rig.chain(3, 8, "germanium_wafer", "silicon_wafer", "photomask", "crystal_diode", "point_contact_transistor", "alloy_transistor", "planar_transistor");
            rig.supply(wafers(Semiconductor.SILICON, Dopant.PHOSPHORUS, 4e15, 16), wafers(Semiconductor.GERMANIUM, Dopant.ARSENIC, 1.5e15, 16),
                    SemiconductorModule.pellets(Dopant.BORON, 16), SemiconductorModule.pellets(Dopant.PHOSPHORUS, 16), solid(SemiconductorSubstances.INDIUM, 0.2));
            rig.supply("clean_suit", 1);
            rig.supply("filter_pack", 8);
            rig.supply("photoresist", 32);
            rig.supply("transistor_header", 64);
            rig.supply("cat_whisker", 64);
        });
        add(Hall.ELECTRONICS, "silicon_power", 14, 8, rig -> {
            // An alternator, a transformer coil against a silicon rectifier, and direct current for the lamps; in front, a roof of solar cells.
            rig.turbine(1, 1, 4);
            rig.set(1, 0, 2, "iron_shaft[axis=z]");
            rig.set(1, 0, 3, "alternator[facing=north]");
            for (int x = 2; x <= 3; x++) rig.wire(x, 0, 3, "busbar");
            rig.set(4, 0, 3, "transformer_coil[facing=west]");
            rig.set(5, 0, 3, "silicon_rectifier[facing=east]");
            Mixture copper = Mixture.of(Heat.AMBIENT_K, TRTRSubstances.COPPER, 1.25);
            rig.<TransformerCoilBlockEntity>be(4, 0, 3).wind(16, copper);
            rig.<TransformerCoilBlockEntity>be(5, 0, 3).wind(18, copper);
            ItemStack diodes = rig.stack("power_diode", 4);
            diodes.set(SemiconductorModule.REVERSE_VOLTS.get(), 400.0);
            rig.use(5, 0, 3, diodes, UP);
            for (int x = 6; x <= 9; x++) rig.wire(x, 0, 3, "busbar");
            for (int x = 7; x <= 9; x += 2) rig.set(x, 0, 4, "incandescent_lamp");
            for (int x = 2; x <= 9; x++) {
                rig.set(x, 0, 6, "solar_panel[facing=south]");
                ItemStack cells = rig.stack("solar_cell", 8);
                cells.set(SemiconductorModule.EFFICIENCY.get(), 0.14);
                rig.use(x, 0, 6, cells, UP);
            }
            rig.wire(10, 0, 6, "overhead_wire");
            for (int x = 11; x <= 12; x++) rig.set(x, 0, 6, "incandescent_lamp");
            rig.supply("power_diode", 4);
            rig.supply("solar_cell", 8);
            rig.supply(new ItemStack(Items.COPPER_INGOT, 8));
        });
    }

    private SemiconductorRigs() {}
}
