package com.trtr.showcase;

import static com.trtr.showcase.Rigs.add;
import static net.minecraft.core.Direction.UP;

import com.trtr.chem.Heat;
import com.trtr.chem.Mixture;
import com.trtr.chem.RareMetals;
import com.trtr.chem.SynthesisSubstances;
import com.trtr.chem.TRTRSubstances;
import com.trtr.component.Compositions;
import com.trtr.vacuum.ExhaustBenchBlockEntity;
import com.trtr.vacuum.SealWire;
import com.trtr.vacuum.SealWireRecipe;
import com.trtr.vacuum.SinteringBottleBlockEntity;
import com.trtr.vacuum.SwagingMachineBlockEntity;
import com.trtr.vacuum.VacuumChemistry;
import com.trtr.vacuum.VacuumModule;
import com.trtr.vacuum.ValveBenchBlockEntity;
import com.trtr.vacuum.ValveBuild;
import com.trtr.vacuum.ValveRules;
import com.trtr.vacuum.VacuumRules;
import com.trtr.vacuum.XRayApparatusBlockEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

/** The electronics hall: from tungsten powder to wire, lamps and valves on the pump, and the X-ray room. */
final class ValveRigs {
    private static ItemStack bar(Item item, com.trtr.chem.Substance metal) {
        return Compositions.with(item, Mixture.of(Heat.AMBIENT_K, metal, VacuumModule.BAR_MOL));
    }

    private static ItemStack wire(com.trtr.chem.Substance metal) {
        return Compositions.with(VacuumModule.FINE_WIRE.get(), Mixture.of(Heat.AMBIENT_K, metal, VacuumModule.BAR_MOL / SwagingMachineBlockEntity.COILS));
    }

    private static ItemStack stem(String glass, String lead, double expansion) {
        ItemStack stem = new ItemStack(VacuumModule.VALVE_STEM.get());
        stem.set(VacuumModule.BUILD.get(), ValveBuild.stem(glass, lead, expansion, true));
        return stem;
    }

    private static Mixture hydrogen(double mol) {
        return Mixture.of(Heat.AMBIENT_K, TRTRSubstances.HYDROGEN, mol);
    }

    static void register() {
        add(Hall.ELECTRONICS, "vacuum_works", 14, 8, rig -> {
            // One turbine turns the alternator, the fore pump and the drawing machine; the busbar runs in a trench under the devices:
            // the sintering bottle alone takes as much as a wire will carry.
            rig.turbine(1, 1, 5);
            rig.set(1, 0, 2, "gearbox");
            for (int x = 2; x <= 9; x++) rig.set(x, 0, 2, x == 6 || x == 9 ? "gearbox" : "wooden_shaft[axis=x]");
            rig.set(1, 0, 3, "alternator[facing=north]");
            rig.wire(1, -1, 3, "busbar");
            for (int x = 1; x <= 8; x++) rig.wire(x, -1, 4, "busbar");
            rig.set(6, 0, 3, "rotary_vacuum_pump[facing=north]");
            rig.set(9, 0, 3, "swaging_machine[facing=north]");
            rig.set(2, 0, 4, "tungsten_lamp[facing=south]");
            rig.set(3, 0, 4, "sintering_bottle[facing=south]");
            rig.set(4, 0, 4, "gas_filled_lamp[facing=south]");
            rig.set(5, 0, 4, "mcleod_gauge[facing=south]");
            rig.set(6, 0, 4, "exhaust_bench[facing=south]");
            rig.set(7, 0, 4, "diffusion_pump[facing=south]");
            rig.set(8, 0, 4, "fluorescent_lamp[facing=south]");
            rig.set(11, 0, 4, "valve_bench[facing=south]");
            rig.<SinteringBottleBlockEntity>be(3, 0, 4).receiveGas(hydrogen(10));
            rig.use(3, 0, 4, bar(VacuumModule.PRESSED_BAR.get(), SynthesisSubstances.TUNGSTEN), UP);
            rig.<SwagingMachineBlockEntity>be(9, 0, 3).receiveGas(hydrogen(20));
            rig.use(9, 0, 3, rig.stack("diamond_die"), UP);
            rig.use(9, 0, 3, bar(VacuumModule.SINTERED_BAR.get(), RareMetals.MOLYBDENUM), UP);
            rig.use(7, 0, 4, rig.stack("minecraft:ice"), UP);
            // A triode half built on the bench: stem, coated cathode, grid.
            rig.<ValveBenchBlockEntity>be(11, 0, 4).receiveGas(hydrogen(20));
            rig.use(11, 0, 4, stem("soda_lime", "platinum", ValveRules.PLATINUM_EXPANSION), UP);
            rig.use(11, 0, 4, rig.stack("coated_cathode"), UP);
            rig.use(11, 0, 4, wire(RareMetals.MOLYBDENUM), UP);
            rig.check(rig.<ValveBenchBlockEntity>be(11, 0, 4).draft().pitch() >= 0, "the grid is not on the valve");
            // Four finished blanks on the pump, baking.
            ItemStack blank = new ItemStack(VacuumModule.VALVE_BLANK.get(), 4);
            blank.set(VacuumModule.BUILD.get(), ValveBuild.stem("soda_lime", "platinum", ValveRules.PLATINUM_EXPANSION, true)
                    .withCathode(ValveRules.Cathode.OXIDE, 1).withPitch(2).withAnode(ValveRules.Anode.NICKEL, 1).withGetter(VacuumRules.Getter.BARIUM));
            rig.use(6, 0, 4, blank, UP);
            rig.use(6, 0, 4, ItemStack.EMPTY, UP);
            rig.use(6, 0, 4, ItemStack.EMPTY, UP);
            rig.check(rig.<ExhaustBenchBlockEntity>be(6, 0, 4).stage() == ExhaustBenchBlockEntity.Stage.BAKE, "the valves are not baking");
            rig.chain(1, 6, rig.solid(SynthesisSubstances.TUNGSTEN_TRIOXIDE, 5), rig.solid(SynthesisSubstances.TUNGSTEN, 5),
                    bar(VacuumModule.PRESSED_BAR.get(), SynthesisSubstances.TUNGSTEN), bar(VacuumModule.SINTERED_BAR.get(), SynthesisSubstances.TUNGSTEN),
                    wire(SynthesisSubstances.TUNGSTEN), rig.stack("tungsten_lamp_blank"), rig.stack("tungsten_lamp"));
            rig.chain(9, 6, "coated_cathode", "vacuum_diode", "triode", "cathode_ray_tube");
            rig.supply(wire(SynthesisSubstances.TUNGSTEN).copyWithCount(16), wire(RareMetals.MOLYBDENUM).copyWithCount(16),
                    SealWireRecipe.made(new SealWire("platinum", ValveRules.PLATINUM_EXPANSION)), stem("soda_lime", "platinum", ValveRules.PLATINUM_EXPANSION).copyWithCount(8),
                    rig.solid(SynthesisSubstances.TUNGSTEN, 5).copyWithCount(4), rig.solid(VacuumChemistry.THORIUM_NITRATE, 0.5));
            for (String part : new String[] {"nickel_anode", "coated_cathode", "magnesium_getter", "barium_getter", "glass_flask", "glass_tube", "tungsten_lamp_blank", "minecraft:ice"}) {
                rig.supply(part, 8);
            }
            rig.supply("pressing_mold", 1);
        });
        add(Hall.ELECTRONICS, "xray_room", 11, 6, rig -> {
            // A wheel, an alternator, the tube, and a lump of tungsten ore before the screen: an empty hand on the apparatus shows it.
            rig.wheel(1, 1, 4);
            rig.set(1, 0, 2, "gearbox[axis=z,ratio=5]");
            rig.set(2, 0, 2, "alternator[facing=north]");
            rig.wire(2, 0, 3, "overhead_wire");
            rig.set(3, 0, 3, "xray_apparatus[facing=east]");
            ItemStack tube = new ItemStack(VacuumModule.XRAY_TUBE.get());
            tube.set(VacuumModule.BUILD.get(), ValveBuild.stem("borosilicate", "tungsten", ValveRules.TUNGSTEN_EXPANSION, true)
                    .withCathode(ValveRules.Cathode.TUNGSTEN, 1).withAnode(ValveRules.Anode.TARGET, 1));
            rig.use(3, 0, 3, tube, UP);
            rig.set(7, 0, 3, "fluoroscope[facing=east]");
            rig.use(7, 0, 3, Compositions.with(rig.i("ore_chunk"), com.trtr.process.geo.OreType.SCHEELITE.composition(com.trtr.process.Ores.Grade.MEDIUM)), UP);
            rig.check(!rig.<XRayApparatusBlockEntity>be(3, 0, 3).tube().isEmpty(), "no tube in the X-ray apparatus");
            rig.supply("lead_ingot", 1);
            rig.supply("trtr:cannon_ball", 1);
        });
    }

    private ValveRigs() {}
}
