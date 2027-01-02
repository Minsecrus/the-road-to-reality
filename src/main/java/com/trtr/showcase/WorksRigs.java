package com.trtr.showcase;

import static com.trtr.showcase.Rigs.add;
import static net.minecraft.core.Direction.UP;

import com.trtr.chem.ChemWorksSubstances;
import com.trtr.chem.ElectricSubstances;
import com.trtr.chem.FluidSubstances;
import com.trtr.chem.IronworksChemistry;
import com.trtr.chem.LateChemSubstances;
import com.trtr.chem.Mixture;
import com.trtr.chem.Solution;
import com.trtr.chem.SynthesisSubstances;
import com.trtr.chem.TRTRSubstances;
import com.trtr.geology.GeoOres;
import com.trtr.process.Ores;
import com.trtr.process.geo.OreType;
import net.minecraft.world.Container;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/**
 * The large works of the final round (docs/035 section 4), each running from its raw materials to its product:
 * aluminium, the electric furnaces, the two soda processes, Deacon chlorine, barium and vanadium.
 */
final class WorksRigs {
    private static ItemStack chunk(OreType type, int count) {
        return GeoOres.chunk(type, Ores.Grade.MEDIUM).copyWithCount(count);
    }

    /** A chest with the given stacks in its first slots. */
    static void chest(Rig rig, int x, int y, int z, ItemStack... stacks) {
        rig.set(x, y, z, "minecraft:chest");
        if (rig.stage.level.getBlockEntity(rig.p(x, y, z)) instanceof Container chest) {
            for (int slot = 0; slot < stacks.length; slot++) chest.setItem(slot, stacks[slot].copy());
        }
    }

    /** A row of the same block along x, y or z. */
    private static void run(Rig rig, String state, int x0, int y0, int z0, int x1, int y1, int z1) {
        rig.fill(x0, y0, z0, x1, y1, z1, state);
    }

    private static void bar(Rig rig, int x0, int x1, int y, int z) {
        for (int x = x0; x <= x1; x++) rig.wire(x, y, z, "busbar");
    }

    static void register() {
        aluminium();
        electricFurnaces();
        leblanc();
        solvay();
        deacon();
        barium();
        vanadium();
    }

    private static void aluminium() {
        add(Hall.SYNTHESIS, "aluminium_line", 11, 10, rig -> {
            // Bauxite from the chest on top into the digester (4 m3 of caustic over a fire, a redstone block keeps it
            // discharging); the slurry runs down through two settling tanks that drop the red mud into chests, then into a
            // third where the cooled liquor lays down its hydroxide on what is already there; the pump lifts the lye back.
            // Every stage passes 100 mB a second, so each tank keeps what it was started with. Between the second and the third
            // the liquor goes through four radiators: nothing comes out of it above 340 K, and the shop is warm for nothing.
            Solution lye = Solution.of(2200, FluidSubstances.SODIUM_HYDROXIDE, 14);
            chest(rig, 1, 10, 2);
            FinalRigs.stock(rig, 1, 10, 2, chunk(OreType.BAUXITE, 64));
            rig.set(1, 9, 2, "minecraft:hopper[facing=down]");
            rig.posts(1, 2, 7);
            rig.campfire(1, 7, 2);
            rig.set(1, 8, 2, "bayer_digester[facing=east]");
            rig.<com.trtr.synthesis.DigesterBlockEntity>be(1, 8, 2).fill(lye);
            rig.set(0, 8, 2, "minecraft:redstone_block");
            int[][] tanks = {{2, 8}, {4, 7}, {6, 6}};
            for (int[] tank : tanks) rig.vessel(tank[0], tank[1], 2, "settling_tank", lye);
            rig.<com.trtr.fluid.VesselBlockEntity>be(6, 6, 2).addSolids(Mixture.of(293, SynthesisSubstances.GIBBSITE, 5));
            rig.set(3, 8, 2, "ceramic_pipe");
            rig.set(3, 7, 2, "ceramic_pipe");
            rig.set(4, 7, 3, "cast_iron_pipe");
            for (int x = 5; x <= 8; x++) rig.set(x, 7, 3, "cast_iron_radiator[facing=south]");
            rig.set(9, 7, 3, "cast_iron_pipe");
            for (int x = 9; x >= 6; x--) rig.set(x, 7, 2, "cast_iron_pipe");
            for (int index = 0; index < 2; index++) {
                rig.set(tanks[index][0], tanks[index][1] - 1, 2, "minecraft:hopper[facing=down]");
                rig.set(tanks[index][0], tanks[index][1] - 2, 2, "minecraft:chest");
                rig.posts(tanks[index][0], 2, tanks[index][1] - 2);
            }
            // The lye goes back up behind the tanks.
            rig.set(6, 6, 1, "pump[facing=north]");
            run(rig, "ceramic_pipe", 6, 6, 0, 6, 8, 0);
            run(rig, "ceramic_pipe", 1, 8, 0, 5, 8, 0);
            rig.set(1, 8, 1, "ceramic_pipe");
            // Hydroxide into the rotary kiln (charcoal from the north), alumina into a chest, from there to the pots.
            rig.set(6, 5, 2, "minecraft:hopper[facing=down]");
            rig.set(6, 4, 2, "rotary_kiln[facing=east]");
            rig.hopper(6, 4, 1, "south", rig.charcoal());
            rig.set(6, 3, 2, "minecraft:hopper[facing=down]");
            chest(rig, 6, 2, 2, rig.stack("carbon_anode", 16));
            rig.set(6, 1, 2, "minecraft:hopper[facing=south]");
            // Two pots in series at 300 A; only the first is fed by the hopper, the second was charged by hand.
            for (int x = 6; x <= 7; x++) {
                rig.set(x, 0, 3, "minecraft:hopper[facing=east]");
                rig.set(x, 1, 3, "hall_heroult_cell");
                rig.use(x, 1, 3, rig.solid(ElectricSubstances.CRYOLITE, 60, ElectricSubstances.ALUMINA, x == 6 ? 25 : 60), UP);
                rig.use(4, x, 1, 3, "carbon_anode", UP);
                rig.<com.trtr.electric.CellBlockEntity>be(x, 1, 3).setRating(3);
            }
            rig.set(8, 0, 3, "minecraft:chest");
            // A water turbine under six blocks of head (37 kW) for the dynamo, the kiln and the pump.
            rig.turbine(2, 6, 6);
            rig.set(2, 0, 5, "gearbox");
            rig.set(2, 0, 4, "dynamo");
            bar(rig, 3, 5, 0, 4);
            rig.wire(5, 0, 3, "busbar");
            rig.wire(5, 1, 3, "busbar");
            run(rig, "iron_shaft[axis=x]", 3, 0, 5, 8, 0, 5);
            rig.set(9, 0, 5, "gearbox");
            run(rig, "iron_shaft[axis=z]", 9, 0, 3, 9, 0, 4);
            rig.set(9, 0, 2, "gearbox");
            run(rig, "iron_shaft[axis=y]", 9, 1, 2, 9, 3, 2);
            rig.set(9, 4, 2, "gearbox");
            run(rig, "iron_shaft[axis=x]", 7, 4, 2, 8, 4, 2);
            rig.set(9, 5, 2, "iron_shaft[axis=y]");
            rig.set(9, 6, 2, "gearbox");
            rig.set(9, 6, 1, "gearbox");
            run(rig, "iron_shaft[axis=x]", 7, 6, 1, 8, 6, 1);
            // Cryolite on the side: fluorspar and strong acid in the lead retort, the hydrogen fluoride into hydroxide and lye.
            rig.campfire(0, 0, 0);
            rig.set(0, 1, 0, "lead_retort[facing=east]");
            rig.<com.trtr.synthesis.LeadRetortBlockEntity>be(0, 1, 0).fill(Solution.of(100, FluidSubstances.SULFURIC_ACID, 12));
            rig.hopper(0, 2, 0, "down", chunk(OreType.FLUORITE, 8));
            rig.set(1, 0, 0, "minecraft:stone_bricks");
            rig.set(1, 1, 0, "lead_scrubber[facing=east]");
            rig.<com.trtr.synthesis.ScrubberBlockEntity>be(1, 1, 0).fill(Solution.of(1500, FluidSubstances.SODIUM_HYDROXIDE, 12));
            rig.<com.trtr.synthesis.ScrubberBlockEntity>be(1, 1, 0).addSolids(Mixture.of(293, SynthesisSubstances.GIBBSITE, 4));
            rig.supply(chunk(OreType.BAUXITE, 64));
            rig.supply(chunk(OreType.FLUORITE, 16));
            rig.supply("caustic_soda", 32);
            rig.supply("settling_tank", 3);
            rig.supply("carbon_anode", 16);
            rig.supply(rig.solid(ElectricSubstances.CRYOLITE, 10).copyWithCount(4));
            rig.supply(rig.solid(ElectricSubstances.ALUMINA, 6).copyWithCount(8));
            rig.supply("minecraft:charcoal", 64);
        });
    }

    private static void electricFurnaces() {
        add(Hall.ELECTRIC, "arc_and_carborundum", 11, 7, rig -> {
            // Twenty blocks of head and two dynamos on the one shaft, some 200 kW: 60 for the one arc, the rest for the
            // carborundum, which drinks heat as long as it lasts. Five rods in the resistance furnace let it take that much.
            rig.turbine(2, 1, 20);
            // Coupled face to face: an iron shaft between them would be twisted off.
            rig.set(2, 0, 2, "dynamo");
            rig.set(2, 0, 3, "dynamo");
            rig.wire(3, 0, 2, "busbar");
            bar(rig, 3, 7, 0, 3);
            // Chromite and coke, one heat in the hopper on top; the electrodes feed in from the front.
            rig.wire(4, 1, 3, "busbar");
            rig.set(4, 1, 4, "arc_furnace");
            rig.hopper(4, 2, 4, "down", chunk(OreType.CHROMITE, 8), rig.stack("coke", 20));
            rig.hopper(4, 1, 5, "north", rig.stack("graphite_electrode", 16), rig.stack("graphite_electrode", 16));
            rig.set(4, 0, 4, "minecraft:hopper[facing=south]");
            rig.set(4, 0, 5, "minecraft:chest");
            rig.use(4, 1, 4, rig.stack("graphite_electrode"), UP);
            var arc = rig.<com.trtr.electric.ElectricFurnaceBlockEntity>be(4, 1, 4);
            arc.setSetpoint(2100);
            arc.setOn(true);
            // Sand and coke into the resistance furnace, three carbon to one silica; the grit drops into the chest.
            rig.wire(7, 1, 3, "busbar");
            rig.set(7, 1, 4, "resistance_furnace");
            rig.set(7, 2, 4, "minecraft:hopper[facing=down]");
            rig.set(7, 3, 4, "minecraft:chest");
            FinalRigs.stock(rig, 7, 3, 4, rig.stack("coke", 64));
            rig.set(7, 1, 5, "minecraft:hopper[facing=north]");
            rig.set(7, 2, 5, "minecraft:chest");
            FinalRigs.stock(rig, 7, 2, 5, new ItemStack(Items.SAND, 64));
            rig.set(7, 0, 4, "minecraft:hopper[facing=south]");
            rig.set(7, 0, 5, "minecraft:chest");
            for (int n = 0; n < 5; n++) rig.use(7, 1, 4, rig.stack("graphite_electrode"), UP);
            rig.set(8, 1, 4, "insulating_bricks");
            rig.<com.trtr.electric.ElectricFurnaceBlockEntity>be(7, 1, 4).setOn(true);
            rig.supply(chunk(OreType.CHROMITE, 64));
            rig.supply(chunk(OreType.PYROLUSITE, 64));
            rig.supply("coke", 64);
            rig.supply("graphite_electrode", 16);
            rig.supply("minecraft:sand", 64);
        });
    }

    /** A pottery kiln burning charcoal from a hopper: its charge from a hopper (and a chest) above, lit. */
    private static void kiln(Rig rig, int x, int y, int z, ItemStack charge, int fx, int fz, String fuelFacing) {
        rig.set(x, y, z, "kiln");
        if (charge != null) {
            rig.set(x, y + 1, z, "minecraft:hopper[facing=down]");
            rig.set(x, y + 2, z, "minecraft:chest");
            FinalRigs.stock(rig, x, y + 2, z, charge);
        }
        rig.hopper(fx, y, fz, fuelFacing, rig.charcoal());
        for (int n = 0; n < 4; n++) rig.use(x, y, z, new ItemStack(Items.CHARCOAL), UP);
        rig.use(x, y, z, new ItemStack(Items.TORCH), UP);
        rig.check(rig.state(x, y, z).getValue(net.minecraft.world.level.block.state.properties.BlockStateProperties.LIT), "a kiln did not light");
    }

    private static void leblanc() {
        add(Hall.CHEMWORKS, "leblanc", 12, 6, rig -> {
            // First stage: salt and strong acid in a retort over a fire. Second: the dry charge in a kiln past 800 K, salt cake
            // into the chest. Both send their acid gas along one main into the washing tower, spirit of salt into the vats.
            rig.campfire(1, 0, 2);
            rig.vessel(1, 1, 2, "retort", Solution.of(0, FluidSubstances.SULFURIC_ACID, 15));
            rig.hopper(1, 2, 2, "down", rig.stack("salt", 30));
            run(rig, "gas_pipe", 1, 1, 1, 3, 1, 1);
            rig.posts(3, 1, 1);
            kiln(rig, 3, 1, 2, rig.solid(FluidSubstances.SODIUM_CHLORIDE, 1, ChemWorksSubstances.SODIUM_BISULFATE, 1).copyWithCount(16), 2, 2, "east");
            rig.set(3, 0, 2, "minecraft:hopper[facing=south]");
            rig.set(3, 0, 3, "minecraft:chest");
            rig.set(4, 0, 1, "ceramic_pipe");
            for (int y = 1; y <= 5; y++) rig.vessel(4, y, 1, "absorption_tower", Solution.water(300));
            rig.vessel(5, 0, 1, "stoneware_vat", null);
            rig.vessel(4, 0, 0, "stoneware_vat", null);
            rig.set(5, 5, 1, "wooden_trough");
            rig.set(5, 6, 1, "wooden_trough");
            rig.posts(6, 1, 6);
            rig.vessel(6, 6, 1, "large_barrel", Solution.water(8000));
            // Black ash: the charge in a kiln, the ash through a hopper into the leaching tank, water from three barrels, the
            // liquor into four pans in the sun; the soda that settles in them drops through hoppers into the chests.
            kiln(rig, 7, 5, 4, rig.stack("black_ash_charge", 16), 8, 4, "west");
            rig.set(7, 4, 4, "minecraft:hopper[facing=down]");
            rig.posts(7, 4, 3);
            rig.vessel(7, 3, 4, "leaching_tank", null);
            rig.set(6, 4, 4, "wooden_trough");
            rig.set(6, 3, 4, "wooden_trough");
            for (int[] barrel : new int[][] {{5, 4}, {6, 3}, {6, 5}}) {
                rig.posts(barrel[0], barrel[1], 4);
                rig.vessel(barrel[0], 4, barrel[1], "large_barrel", Solution.water(8000));
            }
            rig.set(8, 3, 4, "ceramic_pipe");
            run(rig, "ceramic_pipe", 8, 2, 4, 10, 2, 4);
            for (int x = 9; x <= 10; x++) {
                rig.vessel(x, 2, 3, "evaporating_pan", Solution.of(950, FluidSubstances.SODIUM_CARBONATE, 1.8));
                rig.vessel(x, 2, 5, "evaporating_pan", Solution.of(950, FluidSubstances.SODIUM_CARBONATE, 1.8));
                rig.set(x, 1, 3, "minecraft:hopper[facing=south]");
                rig.set(x, 1, 5, "minecraft:hopper[facing=north]");
                rig.posts(x, 4, 1);
                rig.set(x, 1, 4, "minecraft:chest");
            }
            rig.supply("salt", 64);
            rig.supply("limestone", 32);
            rig.supply("black_ash_charge", 16);
            rig.supply("minecraft:charcoal", 64);
            rig.supply("wooden_bucket", 2);
            rig.supply("minecraft:water_bucket", 1);
            rig.supply("minecraft:torch", 4);
        });
    }

    private static void solvay() {
        add(Hall.CHEMWORKS, "solvay", 11, 7, rig -> {
            // Brine: a two-block wheel drives the pump, water up to the vat, salt from the chest above it.
            rig.wheel(1, 1, 2);
            run(rig, "wooden_shaft[axis=z]", 1, 0, 2, 1, 0, 3);
            for (int x = 0; x <= 2; x++) rig.water(x, -1, 4);
            rig.set(1, 0, 4, "pump[facing=up]");
            run(rig, "ceramic_pipe", 1, 1, 4, 1, 9, 4);
            run(rig, "ceramic_pipe", 2, 9, 4, 3, 9, 4);
            rig.vessel(4, 9, 4, "stoneware_vat", Solution.of(3000, FluidSubstances.SODIUM_CHLORIDE, 16));
            rig.set(4, 10, 4, "minecraft:hopper[facing=down]");
            rig.set(4, 11, 4, "minecraft:chest");
            FinalRigs.stock(rig, 4, 11, 4, rig.stack("salt", 64));
            // The brine trickles down six sections against the ammonia of the still and falls into the carbonating tower.
            rig.set(5, 9, 4, "wooden_trough");
            rig.set(5, 8, 4, "wooden_trough");
            for (int y = 4; y <= 9; y++) rig.vessel(6, y, 4, "absorption_tower", Solution.of(400, FluidSubstances.SODIUM_CHLORIDE, 2));
            rig.set(6, 3, 4, "ceramic_pipe");
            rig.set(6, 3, 5, "carbonating_tower");
            // It makes its own heat and lays nothing down above 310 K: a cooling tower over a barrel stands against its tubes.
            rig.vessel(6, 2, 6, "large_barrel", Solution.water(8000));
            rig.set(6, 3, 6, "cooling_tower[facing=north]");
            rig.set(6, 4, 6, "cooling_tower[facing=north]");
            // Bicarbonate drops into a kiln: soda ash into the chest, its carbon dioxide back to the tower.
            rig.set(6, 2, 5, "minecraft:hopper[facing=down]");
            kiln(rig, 6, 1, 5, null, 7, 5, "west");
            rig.set(6, 0, 5, "minecraft:hopper[facing=south]");
            rig.set(6, 0, 6, "minecraft:chest");
            run(rig, "gas_pipe", 6, 1, 4, 7, 1, 4);
            run(rig, "gas_pipe", 7, 2, 4, 7, 3, 4);
            rig.set(7, 3, 5, "gas_pipe");
            // The limestone kiln gives the rest of the carbon dioxide: a brick shaft burning day and night. (A pottery kiln
            // takes the better part of an hour to get a full load of stone hot.) The gas is drawn off at the hearth.
            rig.set(9, 2, 5, "kiln_hearth");
            rig.ring(9, 2, 5, 3, rig.s("minecraft:bricks"));
            rig.hopper(10, 2, 5, "west", rig.stack("limestone", 64), new ItemStack(Items.CHARCOAL, 64), new ItemStack(Items.CHARCOAL, 64), new ItemStack(Items.CHARCOAL, 64),
                    new ItemStack(Items.CHARCOAL, 64));
            for (int n = 0; n < 4; n++) rig.use(9, 2, 5, new ItemStack(Items.CHARCOAL), UP);
            rig.use(9, 2, 5, new ItemStack(Items.TORCH), UP);
            rig.check(rig.<com.trtr.lime.KilnHearthBlockEntity>be(9, 2, 5).isLit(), "the lime kiln did not light");
            rig.set(9, 1, 5, "minecraft:hopper[facing=down]");
            rig.set(9, 0, 5, "minecraft:chest");
            rig.set(8, 2, 5, "gas_pipe");
            rig.set(8, 2, 4, "gas_pipe");
            // The spent liquor runs into the still, slaked lime sets its ammonia free, and the gas goes back up the absorber.
            rig.set(5, 3, 5, "ceramic_pipe");
            rig.set(5, 2, 5, "ceramic_pipe");
            rig.set(4, 0, 5, "minecraft:stone_bricks");
            rig.campfire(4, 1, 5);
            rig.vessel(4, 2, 5, "retort", null);
            rig.hopper(4, 3, 5, "down", rig.stack("slaked_lime", 64), rig.stack("slaked_lime", 64));
            run(rig, "gas_pipe", 4, 2, 4, 4, 4, 4);
            rig.set(5, 4, 4, "gas_pipe");
            rig.set(5, 4, 3, "gas_holder");
            rig.<com.trtr.fluid.GasHolderBlockEntity>be(5, 4, 3).accept(Mixture.of(293, FluidSubstances.AMMONIA, 40));
            rig.set(5, 4, 2, "minecraft:redstone_block");
            // Calcium chloride liquor to waste: six barrels.
            run(rig, "ceramic_pipe", 3, 0, 5, 3, 2, 5);
            for (int y = 0; y <= 1; y++) {
                rig.vessel(3, y, 6, "large_barrel", null);
                rig.vessel(2, y, 5, "large_barrel", null);
                rig.vessel(3, y, 4, "large_barrel", null);
            }
            rig.supply("salt", 64);
            rig.supply("limestone", 64);
            rig.supply("slaked_lime", 64);
            for (int i = 0; i < 2; i++) {
                ItemStack ammonia = rig.stack("wooden_bucket");
                com.trtr.fluid.FluidItems.setContent(ammonia, Solution.of(1000, FluidSubstances.AMMONIA, 5));
                rig.supply(ammonia);
            }
            rig.supply("minecraft:charcoal", 64);
            rig.supply("minecraft:torch", 4);
        });
    }

    private static void deacon() {
        add(Hall.CHEMWORKS, "deacon_and_bleach", 8, 5, rig -> {
            // The acid gas of a salt-cake kiln over copper chloride at 700 K, through a wash that keeps back what did not react,
            // into the chamber where slaked lime takes up the chlorine.
            kiln(rig, 1, 1, 2, rig.solid(FluidSubstances.SODIUM_CHLORIDE, 0.5, ChemWorksSubstances.SODIUM_BISULFATE, 0.5).copyWithCount(64), 0, 2, "east");
            rig.set(1, 0, 2, "minecraft:hopper[facing=south]");
            rig.set(1, 0, 3, "minecraft:chest");
            rig.set(2, 1, 2, "gas_pipe");
            rig.campfire(3, 0, 2);
            rig.set(3, 1, 2, "deacon_reactor");
            rig.use(3, 1, 2, rig.solid(FluidSubstances.CUPRIC_CHLORIDE, 2), UP);
            rig.set(3, 2, 2, "gas_pipe");
            rig.set(4, 2, 2, "gas_pipe");
            rig.posts(5, 2, 2);
            rig.set(5, 2, 2, "stoneware_scrubber[facing=east]");
            rig.<com.trtr.synthesis.ScrubberBlockEntity>be(5, 2, 2).fill(Solution.water(1800));
            rig.set(6, 2, 2, "bleach_chamber");
            rig.hopper(6, 3, 2, "down", rig.stack("slaked_lime", 64), rig.stack("slaked_lime", 64));
            rig.set(6, 1, 2, "minecraft:hopper[facing=down]");
            rig.set(6, 0, 2, "minecraft:chest");
            rig.supply(rig.solid(FluidSubstances.CUPRIC_CHLORIDE, 1).copyWithCount(2));
            rig.supply("slaked_lime", 64);
            rig.supply("salt", 64);
            rig.supply("minecraft:charcoal", 64);
            rig.supply("minecraft:water_bucket", 1);
            rig.supply("minecraft:torch", 4);
        });
    }

    private static void barium() {
        add(Hall.CHEMWORKS, "barium_chain", 16, 8, rig -> {
            // Eight blocks of head (50 kW): dynamo for the arc furnace, air liquefier, pump and bellows.
            rig.turbine(2, 6, 8);
            rig.set(2, 0, 5, "gearbox");
            rig.set(2, 0, 4, "dynamo");
            rig.wire(3, 0, 4, "busbar");
            rig.wire(3, 1, 4, "busbar");
            rig.set(3, 0, 5, "iron_shaft[axis=x]");
            rig.set(4, 0, 5, "gearbox");
            run(rig, "iron_shaft[axis=x]", 5, 0, 5, 7, 0, 5);
            rig.set(8, 0, 5, "gearbox");
            rig.use(6, 0, 5, rig.stack("vulcanised_rubber"), UP); // or the liquefier's pistons would shake the line at this length
            run(rig, "iron_shaft[axis=y]", 4, 1, 5, 4, 2, 5);
            run(rig, "iron_shaft[axis=y]", 4, 3, 5, 4, 4, 5);
            rig.set(4, 5, 5, "gearbox");
            rig.set(5, 5, 5, "iron_shaft[axis=x]");
            rig.set(6, 5, 5, "gearbox");
            run(rig, "iron_shaft[axis=z]", 6, 5, 2, 6, 5, 4);
            rig.set(6, 5, 1, "gearbox");
            // 1. Barite and coke to barium sulfide in the arc furnace; switched off, it drops into the chest.
            rig.set(4, 1, 4, "arc_furnace");
            rig.hopper(4, 2, 4, "down", chunk(OreType.BARITE, 4), rig.stack("coke", 14));
            rig.hopper(5, 1, 4, "west", rig.stack("graphite_electrode", 16), rig.stack("graphite_electrode", 16));
            rig.use(4, 1, 4, rig.stack("graphite_electrode"), UP);
            rig.set(4, 0, 4, "minecraft:hopper[facing=east]");
            rig.set(5, 0, 4, "minecraft:chest");
            var arc = rig.<com.trtr.electric.ElectricFurnaceBlockEntity>be(4, 1, 4);
            arc.setSetpoint(1500);
            arc.setOn(true);
            // 2. Sulfide and soda in a vat, barium carbonate settling in the tank below, the liquor pumped round.
            rig.posts(9, 2, 6);
            rig.vessel(9, 6, 2, "stoneware_vat", Solution.of(2500, FluidSubstances.SODIUM_CARBONATE, 2));
            rig.hopper(9, 7, 2, "down", rig.solid(LateChemSubstances.BARIUM_SULFIDE, 1, FluidSubstances.SODIUM_CARBONATE, 1).copyWithCount(64));
            rig.set(8, 6, 2, "ceramic_pipe");
            rig.set(8, 5, 2, "ceramic_pipe");
            rig.vessel(7, 5, 2, "settling_tank", Solution.of(2500, FluidSubstances.SODIUM_CARBONATE, 2));
            rig.set(7, 5, 1, "pump[facing=north]");
            run(rig, "ceramic_pipe", 7, 5, 0, 7, 6, 0);
            run(rig, "ceramic_pipe", 8, 6, 0, 9, 6, 0);
            rig.set(9, 6, 1, "ceramic_pipe");
            rig.set(7, 4, 2, "minecraft:hopper[facing=down]");
            rig.set(7, 3, 2, "minecraft:chest");
            // 3. A batch of the carbonate in a brick shaft, coke and a powered bellows: past 1450 K it is barium oxide.
            run(rig, "iron_shaft[axis=x]", 9, 0, 5, 11, 0, 5);
            rig.set(12, 0, 5, "gearbox");
            run(rig, "wooden_shaft[axis=z]", 12, 0, 3, 12, 0, 4);
            rig.set(12, 0, 2, "camshaft[axis=z]");
            rig.set(14, 0, 2, "kiln_hearth");
            rig.ring(14, 0, 2, 4, rig.s("refractory_bricks"));
            rig.set(13, 0, 2, "powered_bellows[facing=east]");
            rig.use(14, 0, 2, rig.solid(LateChemSubstances.BARIUM_CARBONATE, 2).copyWithCount(16), UP);
            for (int n = 0; n < 16; n++) rig.use(14, 0, 2, rig.stack("coke"), UP);
            rig.use(14, 0, 2, new ItemStack(Items.TORCH), UP);
            rig.check(rig.<com.trtr.lime.KilnHearthBlockEntity>be(14, 0, 2).isLit(), "the shaft kiln did not light");
            rig.hopper(15, 0, 2, "west", rig.stack("coke", 64), rig.stack("coke", 64), rig.stack("coke", 64), rig.stack("coke", 64), rig.stack("coke", 64));
            // 4. The oxide into a tube furnace over a fire, oxygen from the air liquefier: barium peroxide, taken out by hand.
            rig.hopper(6, 2, 2, "down", rig.solid(LateChemSubstances.BARIUM_OXIDE, 2).copyWithCount(32));
            rig.set(6, 1, 2, "tube_furnace[facing=west]");
            rig.campfire(6, 0, 2);
            rig.set(8, 0, 4, "air_liquefier[facing=west]");
            run(rig, "gas_pipe", 7, 0, 2, 7, 0, 4);
            rig.set(7, 1, 2, "gas_pipe");
            // 5. Peroxide into cold dilute sulfuric acid: hydrogen peroxide, barite falls out again.
            rig.vessel(10, 0, 3, "stoneware_vat", Solution.of(3500, FluidSubstances.SULFURIC_ACID, 14));
            rig.hopper(10, 1, 3, "down", rig.solid(LateChemSubstances.BARIUM_PEROXIDE, 2).copyWithCount(6));
            rig.supply(chunk(OreType.BARITE, 16));
            rig.supply("coke", 64);
            rig.supply("soda_ash", 32);
            rig.supply("graphite_electrode", 8);
            rig.supply(rig.solid(LateChemSubstances.BARIUM_PEROXIDE, 2).copyWithCount(4));
            rig.supply("minecraft:charcoal", 64);
            rig.supply("glazed_jar", 4);
        });
    }

    private static void vanadium() {
        add(Hall.CHEMWORKS, "vanadium_line", 11, 7, rig -> {
            Mixture slag = Mixture.of(293, IronworksChemistry.COULSONITE, 1).plus(IronworksChemistry.FAYALITE, 1).plus(TRTRSubstances.SILICA, 0.5);
            // The wheel turns the millstone (slag from the converter to powder) and the pump of the liquor.
            rig.wheel(1, 1, 3);
            rig.set(1, 0, 2, "wooden_shaft[axis=z]");
            rig.set(1, 0, 3, "gearbox");
            rig.set(1, 1, 3, "wooden_shaft[axis=y]");
            rig.set(1, 2, 3, "gearbox");
            rig.set(1, 2, 4, "millstone");
            chest(rig, 1, 4, 4, com.trtr.component.Compositions.with(rig.i("vanadium_slag"), slag).copyWithCount(64));
            rig.set(1, 3, 4, "minecraft:hopper[facing=down]");
            rig.set(1, 1, 4, "minecraft:hopper[facing=down]");
            rig.set(1, 0, 4, "minecraft:chest");
            // Powder and soda (mixed by hand) roast in a kiln; the clinker drops into the leaching tank.
            ItemStack charge = com.trtr.component.Compositions.with(rig.i("vanadium_charge"), slag.plus(FluidSubstances.SODIUM_CARBONATE, 1));
            kiln(rig, 4, 7, 4, charge.copyWithCount(16), 3, 4, "east");
            rig.set(4, 6, 4, "minecraft:hopper[facing=down]");
            rig.posts(4, 4, 5);
            rig.vessel(4, 5, 4, "leaching_tank", Solution.water(2500));
            // The liquor runs into a vat with ammonium sulfate, the precipitate settles in the next tank, the pump lifts the rest back.
            rig.set(5, 5, 4, "ceramic_pipe");
            rig.set(5, 4, 4, "ceramic_pipe");
            rig.posts(6, 4, 4);
            rig.vessel(6, 4, 4, "stoneware_vat", Solution.water(2500));
            rig.hopper(6, 5, 4, "down", rig.stack("ammonium_sulfate", 24));
            rig.set(7, 4, 4, "ceramic_pipe");
            rig.set(7, 3, 4, "ceramic_pipe");
            rig.vessel(8, 3, 4, "settling_tank", Solution.water(2500));
            rig.set(8, 3, 5, "pump[facing=south]");
            run(rig, "ceramic_pipe", 8, 3, 6, 8, 5, 6);
            run(rig, "ceramic_pipe", 4, 5, 6, 7, 5, 6);
            rig.set(4, 5, 5, "ceramic_pipe");
            run(rig, "wooden_shaft[axis=x]", 2, 0, 3, 8, 0, 3);
            rig.set(9, 0, 3, "gearbox");
            run(rig, "wooden_shaft[axis=y]", 9, 1, 3, 9, 2, 3);
            rig.set(9, 3, 3, "gearbox");
            rig.set(9, 3, 4, "wooden_shaft[axis=z]");
            rig.set(9, 3, 5, "gearbox");
            // The precipitate is fired to vanadium pentoxide; with potash and diatomite it makes the catalyst.
            rig.set(8, 2, 4, "minecraft:hopper[facing=down]");
            kiln(rig, 8, 1, 4, null, 7, 4, "east");
            rig.set(8, 0, 4, "minecraft:hopper[facing=south]");
            rig.set(8, 0, 5, "minecraft:chest");
            rig.supply("soda_ash", 32);
            rig.supply("ammonium_sulfate", 16);
            rig.supply("potash", 8);
            rig.supply("diatomite", 8);
            rig.supply("minecraft:charcoal", 64);
            rig.supply("minecraft:torch", 4);
        });
    }

    private WorksRigs() {}
}
