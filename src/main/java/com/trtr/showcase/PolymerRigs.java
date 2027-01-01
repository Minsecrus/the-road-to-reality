package com.trtr.showcase;

import static com.trtr.showcase.Rigs.add;
import static com.trtr.showcase.Rigs.blast;

import com.trtr.chem.Heat;
import com.trtr.chem.IronworksChemistry;
import com.trtr.chem.Mixture;
import com.trtr.chem.PetroleumSubstances;
import com.trtr.chem.PolymerSubstances;
import com.trtr.chem.Solution;
import com.trtr.chem.TRTRSubstances;
import com.trtr.polymer.PolymerEntities;
import com.trtr.process.PolymerRules;
import net.minecraft.core.Direction;

/** The polymer end of the petroleum hall (docs/046): the rubber yard, the plastics works, and the burst pot. */
final class PolymerRigs {

    static void register() {
        // The rubber yard: a tapped jungle trunk and a dandelion patch feed the vat, where acid curdles the
        // latex; the water wheel turns the calender, the pan over its fire cures the sheets with sulfur,
        // and the soot channel over a second fire blacks the tread stock.
        add(Hall.PETROLEUM, "rubber_works", 14, 9, rig -> {
            // the tapped trunk, standing on a jungle foot
            rig.set(1, 0, 2, "minecraft:jungle_log");
            rig.set(1, 1, 2, "tapped_jungle_log[facing=south,ready=true]");
            rig.set(1, 2, 2, "minecraft:jungle_log");
            rig.set(1, 3, 2, "minecraft:jungle_leaves[persistent=true]");
            // the rubber dandelion patch
            rig.set(3, -1, 2, "minecraft:farmland[moisture=7]");
            rig.set(4, -1, 2, "minecraft:farmland[moisture=7]");
            rig.water(5, -1, 2);
            rig.set(3, 0, 2, "kok_saghyz[age=7]");
            rig.set(4, 0, 2, "kok_saghyz[age=5]");
            // the settling tank: latex already in, a dash of acid curdling it during the soak; the curd sinks
            rig.vessel(6, 0, 3, "settling_tank", Solution.of(800,
                    Mixture.of(Heat.AMBIENT_K, PolymerSubstances.LATEX_RUBBER, 6)
                            .plus(com.trtr.chem.FluidSubstances.SULFURIC_ACID, 1), Heat.AMBIENT_K));
            // wheel and gears up to the calender (the wheel column stands at z = 1; its race runs east)
            rig.wheel(5, 1, 4);
            rig.set(5, 0, 2, "gearbox[axis=z,ratio=5]");
            rig.set(6, 0, 2, "calender[facing=north]");
            com.trtr.polymer.CalenderBlockEntity calender = rig.be(6, 0, 2);
            calender.insertItem(rig.stack("rubber_coagulum"), false);
            calender.insertItem(rig.stack("rubber_coagulum"), false);
            calender.insertItem(rig.stack("rubber_sheet"), false);
            calender.insertItem(rig.stack("cloth"), false);
            // the curing pan over its fire, charged to the soft-rubber recipe
            rig.campfire(11, 0, 3);
            rig.set(11, 1, 3, "vulcanising_pan[facing=north]");
            PolymerEntities.VulcanisingPanBlockEntity pan = rig.be(11, 1, 3);
            pan.insertItem(rig.stack("rubber_sheet"), false);
            pan.insertItem(rig.stack("rubber_sheet"), false);
            pan.insertItem(rig.solid(IronworksChemistry.SULFUR, 0.6), false);
            // the soot channel over the second fire, methane aboard
            rig.campfire(12, 0, 6);
            rig.set(12, 1, 6, "soot_channel[facing=north]");
            PolymerEntities.SootChannelBlockEntity channel = rig.be(12, 1, 6);
            channel.receiveGas(Mixture.of(Heat.AMBIENT_K, PetroleumSubstances.METHANE, 18));
            // the synthetic corner: the water-filled pot copolymerising butadiene and styrene (GR-S)
            rig.campfire(9, 0, 6);
            rig.set(9, 1, 6, "autoclave[facing=north]");
            PolymerEntities.AutoclaveBlockEntity sbrPot = rig.be(9, 1, 6);
            sbrPot.fillWater(PolymerRules.AUTOCLAVE_WATER_MB);
            sbrPot.inject(Mixture.of(Heat.AMBIENT_K, PetroleumSubstances.BUTADIENE, 4)
                    .plus(PolymerSubstances.STYRENE, 0.7).plus(TRTRSubstances.OXYGEN, 0.05));
            rig.set(6, 0, 6, "minecraft:chest");
            rig.supply("rubber_gloves", 1);
            rig.supply("rubber_boots", 1);
            rig.supply("solid_tyre", 2);
            rig.supply("pneumatic_tyre", 2);
            rig.supply("sbr_tyre", 2);
            rig.supply("buna_tyre", 1);
            rig.supply("sbr_tread", 2);
            rig.supply("rubber_belt", 1);
            rig.supply("gasket", 4);
        });

        // The plastics works: the wheel drives the compressor into the little autoclave over its fire;
        // ethylene with its trace of oxygen packs to over a thousand atmospheres and falls out as powder.
        // The extruder beside it blows film for the greenhouse corner; an insulated cable lies on the
        // ground where a bare wire could not; the plastic tank keeps acid that eats iron.
        add(Hall.PETROLEUM, "plastics_works", 14, 9, rig -> {
            // a turbine under six blocks of head: the compressor alone wants 15 kW
            rig.turbine(2, 1, 6);
            rig.set(2, 0, 2, "gearbox");
            rig.campfire(3, -1, 2);
            rig.set(3, 0, 2, "extruder[facing=south]");
            com.trtr.polymer.ExtruderBlockEntity extruder = rig.be(3, 0, 2);
            extruder.setDie(com.trtr.polymer.ExtruderBlockEntity.Die.FILM);
            for (int i = 0; i < 4; i++) extruder.insertItem(rig.stack("polyethylene"), false);
            rig.set(2, 0, 3, "gearbox");
            rig.set(3, 0, 3, "gas_compressor[facing=east]");
            rig.campfire(4, -1, 3); // the pot sits over its own fire
            rig.set(4, 0, 3, "autoclave[facing=north]");
            PolymerEntities.AutoclaveBlockEntity autoclave = rig.be(4, 0, 3);
            autoclave.inject(Mixture.of(Heat.AMBIENT_K, PetroleumSubstances.ETHYLENE, 120)
                    .plus(TRTRSubstances.OXYGEN, 3));
            com.trtr.synthesis.CompressorBlockEntity compressor = rig.be(3, 0, 3);
            compressor.receiveGas(Mixture.of(Heat.AMBIENT_K, PetroleumSubstances.ETHYLENE, 40));
            // the greenhouse corner: film over a crop (clear of the turbine's tail post at x = 9)
            rig.set(10, -1, 2, "minecraft:farmland[moisture=7]");
            rig.water(11, -1, 2);
            rig.set(10, 0, 2, "minecraft:wheat[age=5]");
            for (int x = 10; x <= 11; x++) for (int z = 1; z <= 3; z++) rig.set(x, 1, z, "film_sheet");
            // a cable lying on the walk, live wire overhead for contrast
            for (int x = 10; x <= 12; x++) rig.set(x, 0, 5, "insulated_cable");
            // the acid stays where iron fails: a plastic tank of dilute sulfuric, PVC pipe reaching in
            rig.vessel(12, 0, 2, "plastic_tank", Solution.of(2000,
                    Mixture.of(Heat.AMBIENT_K, com.trtr.chem.FluidSubstances.SULFURIC_ACID, 8), Heat.AMBIENT_K));
            rig.set(12, 1, 2, "pvc_pipe");
            // the Phillips pot (1951): chrome green in the water-filled pot, ethylene at tens of atmospheres —
            // hard polythene falls out; the hot-liquor tank beside it is what the powder is for
            rig.campfire(6, -1, 3);
            rig.set(6, 0, 3, "autoclave[facing=north]");
            PolymerEntities.AutoclaveBlockEntity phillips = rig.be(6, 0, 3);
            phillips.fillWater(PolymerRules.AUTOCLAVE_WATER_MB);
            phillips.inject(Mixture.of(Heat.AMBIENT_K, PetroleumSubstances.ETHYLENE, 8)
                    .plus(com.trtr.chem.SynthesisSubstances.CHROMIA, 0.2));
            rig.vessel(13, 0, 2, "hdpe_tank", Solution.of(3000,
                    Mixture.of(370, com.trtr.chem.FluidSubstances.SODIUM_CHLORIDE, 12), 370));
            rig.set(13, 1, 2, "hdpe_pipe");
            // The fibre corner (docs/046): a second extruder wears the spinneret and melt-spins nylon
            // over its fire; the cold vat beside it condenses the aramid that only sulfuric acid will spin;
            // the loom stands half-woven with nylon yarn.
            rig.campfire(1, -1, 3);
            rig.set(1, 0, 3, "extruder[facing=south]");
            com.trtr.polymer.ExtruderBlockEntity spinneret = rig.be(1, 0, 3);
            spinneret.setDie(com.trtr.polymer.ExtruderBlockEntity.Die.SPINNERET);
            for (int i = 0; i < 4; i++) spinneret.insertItem(rig.stack("nylon_chips"), false);
            rig.vessel(8, 0, 7, "settling_tank", Solution.of(500,
                    Mixture.of(Heat.AMBIENT_K, PolymerSubstances.TEREPHTHALOYL_CHLORIDE, 2)
                            .plus(PolymerSubstances.PHENYLENEDIAMINE, 2), Heat.AMBIENT_K));
            rig.set(10, 0, 7, "hand_loom[facing=north,fill=3,kind=1]");
            rig.set(6, 0, 6, "minecraft:chest");
            rig.supply("pvc_resin", 4);
            rig.supply("ptfe_sheet", 1);
            rig.supply("coil_former", 2);
            rig.supply("film", 8);
            rig.supply("hdpe", 4);
            rig.supply("plastic_drum", 1);
            rig.supply("nylon_yarn", 4);
            rig.supply("nylon_cloth", 2);
            rig.supply("aramid_yarn", 2);
            rig.supply("aramid_cloth", 2);
            rig.supply("nylon_rope", 2);
            rig.supply("nylon_fishing_rod", 1);
            rig.supply("nylon_belt", 1);
            rig.supply("nylon_tyre", 2);
        });

        // Hazard: too much oxygen in the pot. The charge is over the runaway line; the fire under it
        // lights during the soak and the pot lets go — the lesson ICI's fitters learnt more than once.
        blast(Hall.PETROLEUM, "runaway_pot", 7, 6, rig -> {
            rig.campfire(3, 0, 2);
            rig.set(3, 1, 2, "autoclave[facing=north]");
            PolymerEntities.AutoclaveBlockEntity pot = rig.be(3, 1, 2);
            pot.inject(Mixture.of(Heat.AMBIENT_K, PetroleumSubstances.ETHYLENE, 100)
                    .plus(TRTRSubstances.OXYGEN, 12));
        });
    }

    private PolymerRigs() {}
}
