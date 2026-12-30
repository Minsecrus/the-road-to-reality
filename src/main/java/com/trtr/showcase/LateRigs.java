package com.trtr.showcase;

import static com.trtr.showcase.Rigs.add;
import static com.trtr.showcase.Rigs.hazard;
import static net.minecraft.core.Direction.NORTH;
import static net.minecraft.core.Direction.UP;

import java.util.UUID;

import com.trtr.chem.ElectricSubstances;
import com.trtr.chem.FluidSubstances;
import com.trtr.chem.Solution;
import com.trtr.chem.TRTRSubstances;
import com.trtr.geology.GeoOres;
import com.trtr.process.Ores;
import com.trtr.process.geo.OreType;
import com.trtr.settler.Profession;
import com.trtr.settler.Professions;
import com.trtr.settler.Settlement;
import com.trtr.settler.SettlementData;
import com.trtr.settler.SettlerEntity;
import com.trtr.settler.Settlements;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.BedBlock;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BedPart;

/** Rigs of the halls from the chemical works to knowledge. */
final class LateRigs {
    /** The exhibition's settlement is founded in this name; {@code /trtr showcase claim} adds the caller to its trusted list. */
    static final UUID FOUNDER = UUID.fromString("5e771e12-7a1d-4c0f-9d3b-0a5e771e1201");

    private static ItemStack chunk(OreType type) {
        return GeoOres.chunk(type, Ores.Grade.MEDIUM);
    }

    private static void base(Rig rig, int x, int z) {
        rig.set(x, 0, z, "minecraft:stone_bricks");
    }

    static void register() {
        // ---- chemical works
        add(Hall.CHEMWORKS, "lead_chamber", 9, 5, rig -> {
            rig.set(1, 0, 2, "sulfur_burner");
            rig.set(2, 0, 2, "gas_pipe");
            rig.set(3, 0, 2, "lead_chamber");
            rig.set(3, 0, 1, "glover_tower");
            rig.set(3, 0, 3, "gay_lussac_tower");
            rig.use(1, 0, 2, rig.stack("sulfur", 8), UP);
            for (int i = 0; i < 7; i++) rig.use(1, 0, 2, rig.stack("sulfur"), UP);
            rig.use(1, 0, 2, new ItemStack(Items.CHARCOAL, 2), UP);
            rig.use(3, 0, 2, new ItemStack(Items.WATER_BUCKET), UP);
            rig.use(3, 0, 2, new ItemStack(Items.WATER_BUCKET), UP);
            rig.use(3, 0, 2, rig.stack("saltpeter"), UP);
            rig.use(1, 0, 2, new ItemStack(Items.TORCH), UP);
            // Sulfur and charcoal from a hopper on the west keep the burner going.
            rig.hopper(0, 0, 2, "east", rig.stack("sulfur", 64), new ItemStack(Items.CHARCOAL, 32), rig.stack("sulfur", 64));
            rig.vessel(5, 0, 2, "lead_tank", null);
            rig.campfire(7, 0, 2);
            rig.vessel(7, 1, 2, "lead_evaporating_pan", null);
            rig.set(5, 0, 4, "bell_jar");
            rig.chain(0, 0, chunk(OreType.PYRITE), rig.stack("sulfur"), rig.stack("saltpeter"), rig.stack("lead_sheet"), rig.stack("green_vitriol"));
            rig.supply("sulfur", 64);
            rig.supply("saltpeter", 16);
            rig.supply("minecraft:charcoal", 16);
            rig.supply("minecraft:water_bucket", 1);
            rig.supply("glazed_jar", 4);
            rig.supply("minecraft:torch", 4);
        });
        add(Hall.CHEMWORKS, "contact_plant", 9, 4, rig -> {
            // Burner, gas main up and over into the converter (kept hot by a fire), on into the foot of the absorption tower.
            base(rig, 1, 1);
            rig.set(0, 1, 1, "minecraft:hopper[facing=east]");
            if (rig.stage.level.getBlockEntity(rig.p(0, 1, 1)) instanceof net.minecraft.world.level.block.entity.HopperBlockEntity hopper) {
                hopper.setItem(0, new ItemStack(Items.CHARCOAL, 24));
                for (int slot = 1; slot < 5; slot++) hopper.setItem(slot, rig.stack("sulfur", 64));
            }
            rig.set(1, 1, 1, "sulfur_burner");
            rig.set(1, 2, 1, "gas_pipe");
            rig.set(2, 2, 1, "gas_pipe");
            base(rig, 3, 1);
            rig.campfire(3, 1, 1);
            rig.set(3, 2, 1, "contact_converter");
            rig.use(3, 2, 1, rig.stack("platinum_net"), UP);
            rig.set(3, 3, 1, "gas_pipe");
            rig.set(4, 3, 1, "gas_pipe");
            // The acid gathers in the foot of the tower (with a pipe under it the water runs through before the gas comes).
            rig.vessel(5, 0, 1, "stoneware_vat", null);
            for (int y = 1; y <= 5; y++) rig.set(5, y, 1, "absorption_tower");
            rig.liquid(5, 5, 1, Solution.water(400));
            rig.use(1, 1, 1, rig.stack("sulfur", 8), UP);
            rig.use(1, 1, 1, new ItemStack(Items.CHARCOAL, 2), UP);
            rig.use(1, 1, 1, new ItemStack(Items.TORCH), UP);
            rig.chain(0, 3, "vanadium_slag", "ground_vanadium_slag", "vanadium_charge", "roasted_vanadium_slag", "diatomite", "vanadium_catalyst",
                    "superphosphate", "ammonium_sulfate");
            rig.supply("sulfur", 64);
            rig.supply("platinum_net", 1);
            rig.supply("vanadium_catalyst", 1);
            rig.supply("minecraft:charcoal", 16);
            rig.supply("minecraft:torch", 4);
        });
        add(Hall.CHEMWORKS, "leblanc_and_solvay", 12, 5, rig -> {
            // Leblanc: salt and acid to salt cake in a retort, black ash from the kiln, leached and boiled down.
            rig.campfire(0, 0, 1);
            rig.vessel(0, 1, 1, "retort", Solution.of(400, FluidSubstances.SULFURIC_ACID, 2));
            rig.set(1, 1, 1, "gas_pipe");
            rig.set(2, 0, 1, "absorption_tower");
            rig.set(2, 1, 1, "absorption_tower");
            rig.liquid(2, 1, 1, Solution.water(400));
            rig.set(3, 0, 1, "kiln");
            rig.vessel(4, 0, 1, "leaching_tank", Solution.water(1000));
            rig.campfire(5, 0, 1);
            rig.vessel(5, 1, 1, "evaporating_pan", null);
            // Solvay: kiln gas into the carbonating tower charged with ammoniacal brine; the still brings the ammonia back.
            rig.set(7, 0, 1, "kiln_hearth");
            rig.ring(7, 0, 1, 3, rig.s("minecraft:bricks"));
            rig.set(8, 4, 1, "gas_pipe");
            rig.set(9, 4, 1, "gas_pipe");
            rig.fill(9, 0, 1, 9, 2, 1, "minecraft:stone_bricks");
            rig.set(9, 3, 1, "carbonating_tower");
            rig.campfire(11, 0, 1);
            rig.vessel(11, 1, 1, "retort", null);
            rig.set(11, 2, 1, "gas_holder");
            rig.chain(0, 3, "salt", "salt_cake", "black_ash_charge", "black_ash", "soda_ash", "caustic_soda", "bleaching_powder");
            rig.supply("salt", 32);
            rig.supply("limestone", 32);
            rig.supply("minecraft:charcoal", 32);
            rig.supply("black_ash_charge", 8);
            for (int i = 0; i < 2; i++) {
                ItemStack ammonia = rig.stack("wooden_bucket");
                com.trtr.fluid.FluidItems.setContent(ammonia, Solution.of(1000, FluidSubstances.AMMONIA, 5));
                rig.supply(ammonia);
            }
            rig.supply("wooden_bucket", 2);
            rig.supply("minecraft:torch", 4);
        });
        add(Hall.CHEMWORKS, "cement_works", 12, 7, rig -> {
            rig.wheel(1, 1, 2);
            rig.set(1, 0, 2, "wooden_shaft[axis=z]");
            rig.set(1, 0, 3, "cement_kiln");
            rig.use(1, 0, 3, rig.stack("cement_raw_meal", 4), UP);
            rig.use(1, 0, 3, new ItemStack(Items.CHARCOAL, 4), UP);
            rig.use(1, 0, 3, new ItemStack(Items.TORCH), UP);
            // A beam being cast: formwork round fresh concrete, a cured piece and a reinforced one beside it.
            for (int x = 4; x <= 7; x++) {
                for (int z = 4; z <= 6; z++) {
                    boolean rim = x == 4 || x == 7 || z == 4 || z == 6;
                    if (rim) rig.set(x, 0, z, "formwork"); else rig.loose(x, 0, z, "fresh_concrete");
                }
            }
            rig.set(9, 0, 5, "cast_concrete");
            rig.set(10, 0, 5, "reinforced_concrete");
            rig.loose(11, 0, 5, "fresh_reinforced_concrete");
            rig.chain(3, 3, "cement_raw_mix", "cement_raw_meal", "cement_clinker", "ground_clinker", "cement", "reinforcing_bar");
            rig.supply("cement_raw_meal", 16);
            rig.supply("cement", 16);
            rig.supply("reinforcing_bar", 8);
            rig.supply("formwork", 16);
            rig.supply("minecraft:charcoal", 16);
            rig.supply("minecraft:torch", 4);
        });
        add(Hall.CHEMWORKS, "nitre_and_chlorine", 9, 3, rig -> {
            rig.set(1, 0, 1, "nitre_bed");
            rig.use(1, 0, 1, rig.stack("manure", 2), UP);
            rig.use(1, 0, 1, rig.stack("manure", 2), UP);
            rig.use(1, 0, 1, rig.stack("slaked_lime"), UP);
            rig.use(1, 0, 1, rig.stack("wood_ash"), UP);
            rig.set(3, 0, 1, "deacon_reactor");
            rig.set(4, 0, 1, "gas_pipe");
            rig.set(5, 0, 1, "bleach_chamber");
            rig.use(5, 0, 1, rig.stack("slaked_lime", 4), UP);
            rig.chain(2, 2, "nitre_dirt", "saltpeter", "sulfur", "minecraft:charcoal", "black_powder", "assay_reagent");
            rig.supply("manure", 16);
            rig.supply("slaked_lime", 16);
            rig.supply("wood_ash", 16);
        });

        // ---- electricity
        add(Hall.ELECTRIC, "power_station", 13, 6, rig -> {
            // A four-block wheel on the dynamo; switch, fuse, meters, lamps, a battery, and a refining cell over its tank.
            rig.wheel(1, 1, 4);
            rig.set(1, 0, 2, "wooden_shaft[axis=z]");
            rig.set(1, 0, 3, "dynamo");
            rig.wire(2, 0, 3, "overhead_wire");
            rig.wire(3, 0, 3, "knife_switch[open=false]");
            rig.wire(4, 0, 3, "fuse_box");
            rig.use(4, 0, 3, rig.stack("fuse_link"), UP);
            rig.wire(5, 0, 3, "ammeter");
            for (int x = 6; x <= 9; x++) rig.wire(x, 0, 3, "busbar");
            rig.set(6, 0, 4, "incandescent_lamp");
            rig.set(7, 0, 4, "arc_lamp");
            rig.wire(8, 0, 4, "voltmeter");
            rig.set(6, 0, 2, "lead_acid_battery");
            if (rig.stage.level.getBlockEntity(rig.p(6, 0, 2)) instanceof com.trtr.electric.BatteryBlockEntity battery) battery.fill();
            rig.set(8, 0, 2, "electric_motor");
            rig.wire(10, 0, 3, "overhead_wire");
            rig.wire(10, 1, 3, "overhead_wire");
            rig.vessel(11, 0, 3, "lead_tank", Solution.of(800, com.trtr.chem.Mixture.of(293, FluidSubstances.COPPER_SULFATE, 0.6)
                    .plus(FluidSubstances.SULFURIC_ACID, 0.5), 293));
            rig.set(11, 1, 3, "copper_refining_cell");
            ItemStack blister = com.trtr.component.Compositions.with(rig.i("crude_copper"),
                    com.trtr.chem.Mixture.of(293, TRTRSubstances.COPPER, 9.6).plus(TRTRSubstances.IRON, 0.4));
            rig.use(11, 1, 3, blister.copy(), UP);
            rig.supply(blister.copyWithCount(16));
            rig.chain(3, 5, "draw_plate", "porcelain_insulator", "fuse_link", "crude_copper", "anode_slime", "metal_button");
            rig.supply("crude_copper", 16);
            rig.supply("fuse_link", 8);
            rig.supply("overhead_wire", 32);
            rig.supply("porcelain_insulator", 16);
            rig.supply("glazed_jar", 4);
        });
        add(Hall.ELECTRIC, "cell_room", 14, 6, rig -> {
            // A second set on a water turbine (25 kW): busbar along a row of cells, each on its tank; two furnaces at the end.
            rig.turbine(1, 1, 4);
            rig.set(1, 0, 2, "iron_shaft[axis=z]");
            rig.set(1, 0, 3, "dynamo");
            rig.wire(1, 1, 3, "busbar");
            String[] cells = {"zinc_electrowinning_cell", "water_electrolyser", "diaphragm_cell", "mercury_cell", "downs_cell", "magnesium_cell",
                    "hall_heroult_cell", "plating_bath"};
            for (int x = 2; x <= 12; x++) {
                base(rig, x, 3);
                rig.wire(x, 1, 3, "busbar");
            }
            for (int index = 0; index < cells.length; index++) {
                rig.vessel(2 + index, 0, 4, "stoneware_vat", null);
                rig.set(2 + index, 1, 4, cells[index]);
            }
            rig.liquid(2, 0, 4, Solution.of(800, ElectricSubstances.ZINC_SULFATE, 2));
            rig.liquid(3, 0, 4, Solution.of(3000, FluidSubstances.POTASSIUM_HYDROXIDE, 3));
            rig.liquid(4, 0, 4, Solution.of(1000, FluidSubstances.SODIUM_CHLORIDE, 5));
            rig.liquid(5, 0, 4, Solution.of(1000, FluidSubstances.SODIUM_CHLORIDE, 5));
            rig.liquid(9, 0, 4, Solution.of(1000, ElectricSubstances.ZINC_SULFATE, 1));
            if (rig.stage.level.getBlockEntity(rig.p(5, 1, 4)) instanceof com.trtr.electric.CellBlockEntity mercury) mercury.addMercury(2);
            if (rig.stage.level.getBlockEntity(rig.p(6, 1, 4)) instanceof com.trtr.electric.CellBlockEntity downs) {
                downs.charge(com.trtr.chem.Mixture.of(293, FluidSubstances.SODIUM_CHLORIDE, 20));
            }
            if (rig.stage.level.getBlockEntity(rig.p(7, 1, 4)) instanceof com.trtr.electric.CellBlockEntity magnesium) {
                magnesium.charge(com.trtr.chem.Mixture.of(293, FluidSubstances.MAGNESIUM_CHLORIDE, 20));
            }
            rig.use(9, 1, 4, new ItemStack(Items.IRON_SHOVEL), UP);
            // Hydrogen and oxygen of the water cell into a holder each.
            rig.set(3, 2, 4, "gas_pipe");
            rig.use(8, 1, 4, rig.solid(ElectricSubstances.CRYOLITE, 10, ElectricSubstances.ALUMINA, 6), UP);
            rig.use(8, 1, 4, rig.stack("carbon_anode", 2), UP);
            base(rig, 11, 4);
            rig.set(11, 1, 4, "resistance_furnace");
            rig.use(11, 1, 4, rig.stack("anode_slime", 8), UP);
            if (rig.stage.level.getBlockEntity(rig.p(11, 1, 4)) instanceof com.trtr.electric.ElectricFurnaceBlockEntity furnace) furnace.setOn(true);
            base(rig, 12, 4);
            rig.set(12, 1, 4, "arc_furnace");
            rig.use(12, 1, 4, rig.stack("graphite_electrode"), UP);
            rig.chain(3, 5, "green_electrode", "graphite_electrode", "green_anode", "carbon_anode", "mercury_flask", "caustic_soda");
            rig.supply("salt", 32);
            rig.supply("carbon_anode", 8);
            rig.supply("graphite_electrode", 4);
            rig.supply(rig.solid(ElectricSubstances.ALUMINA, 6).copyWithCount(8));
            rig.supply(rig.solid(ElectricSubstances.CRYOLITE, 10).copyWithCount(2));
            rig.supply("zinc_ingot", 8);
            rig.supply("mercury_flask", 2);
            rig.supply("glazed_jar", 4);
        });
        add(Hall.ELECTRIC, "telegraph", 10, 3, rig -> {
            rig.set(0, 0, 1, "minecraft:lever");
            rig.set(1, 0, 1, "telegraph");
            rig.set(2, 0, 1, "daniell_cell");
            if (rig.stage.level.getBlockEntity(rig.p(2, 0, 1)) instanceof com.trtr.electric.BatteryBlockEntity cell) {
                cell.addZinc(10);
                cell.pour(Solution.of(400, FluidSubstances.COPPER_SULFATE, 0.5));
            }
            for (int x = 3; x <= 7; x++) rig.wire(x, 0, 1, "overhead_wire");
            rig.set(8, 0, 1, "telegraph");
            rig.set(2, 0, 2, "voltaic_pile");
            if (rig.stage.level.getBlockEntity(rig.p(2, 0, 2)) instanceof com.trtr.electric.BatteryBlockEntity pile) pile.addZinc(10);
            rig.supply("zinc_ingot", 8);
            rig.supply("minecraft:copper_ingot", 8);
            rig.supply("cloth", 8);
            rig.supply("salt", 8);
        });

        Rigs.blast(Hall.ELECTRIC, "hydrogen_room", 5, 5, rig -> {
            // A sealed obsidian room with a gas holder full of hydrogen: pull the lever outside and it empties into the
            // room; bring a torch in afterwards (or leave one) and the room goes up.
            // Two high inside: 17 free cells, so the holder's 40 mol is about six per cent, inside the explosive range.
            for (BlockPos pos : BlockPos.betweenClosed(0, 0, 0, 4, 2, 4)) {
                boolean wall = pos.getX() == 0 || pos.getX() == 4 || pos.getZ() == 0 || pos.getZ() == 4 || pos.getY() == 2;
                if (wall) rig.loose(pos.getX(), pos.getY(), pos.getZ(), pos.getZ() == 0 && pos.getY() == 1 && pos.getX() == 2 ? "minecraft:glass" : "minecraft:obsidian");
            }
            rig.loose(2, 0, 2, "gas_holder");
            if (rig.stage.level.getBlockEntity(rig.p(2, 0, 2)) instanceof com.trtr.fluid.GasHolderBlockEntity holder) {
                holder.accept(com.trtr.chem.Mixture.of(293, TRTRSubstances.HYDROGEN, 40));
            }
            rig.supply("minecraft:torch", 2);
            rig.supply("minecraft:redstone_block", 1);
        });
        Rigs.blast(Hall.ELECTRIC, "sodium_on_water", 3, 3, rig -> {
            // A basin of water. Throw the sodium from the chest into it.
            rig.water(1, -1, 1);
            rig.supply(com.trtr.electric.ElectricModule.metal(com.trtr.chem.Mixture.of(293, ElectricSubstances.SODIUM, 4)).copyWithCount(4));
        });
        hazard(Hall.ELECTRIC, "bare_wire", 5, 3, rig -> {
            // A charged battery, a bare copper wire at walking height, a lamp: the wire is live. Walk into it.
            rig.loose(0, 0, 1, "lead_acid_battery");
            if (rig.stage.level.getBlockEntity(rig.p(0, 0, 1)) instanceof com.trtr.electric.BatteryBlockEntity battery) {
                battery.fill();
                battery.setStoredJoules(battery.capacityJoules());
            }
            for (int x = 1; x <= 3; x++) rig.wire(x, 0, 1, "overhead_wire");
            rig.set(4, 0, 1, "incandescent_lamp");
        });

        // ---- synthesis, aluminium, alloy steel
        add(Hall.SYNTHESIS, "ammonia_loop", 16, 6, rig -> {
            for (int x = 1; x <= 12; x++) base(rig, x, 1);
            // A water turbine (25 kW) for the compressor's 15 kW.
            rig.turbine(6, 3, 4);
            rig.set(1, 1, 1, "gas_producer[facing=east]");
            rig.set(1, 2, 1, "gas_holder");
            rig.campfire(2, 0, 1);
            rig.set(2, 1, 1, "shift_converter[facing=east]");
            rig.use(2, 1, 1, rig.stack("shift_catalyst"), UP);
            rig.set(3, 1, 1, "gas_scrubber[facing=east]");
            // Make-up gas (three parts hydrogen, one nitrogen) waits in four holders round a short main in front of the
            // compressor, each beside a redstone block and so letting its gas out: 240 mol in all
            // (the converter wants 150). The main does not touch the scrubber of the gas train: gas would run back into it.
            rig.set(5, 1, 1, "gas_pipe");
            rig.set(5, 2, 1, "gas_pipe");
            int[][] holders = {{5, 1, 0}, {5, 1, 2}, {4, 2, 1}, {5, 3, 1}, {5, 2, 0}, {5, 2, 2}};
            int[][] signals = {{5, 0, 0}, {5, 0, 2}, {4, 3, 1}, {5, 4, 1}, {5, 3, 0}, {5, 3, 2}};
            for (int index = 0; index < holders.length; index++) {
                int[] d = holders[index];
                rig.set(signals[index][0], signals[index][1], signals[index][2], "minecraft:redstone_block");
                rig.set(d[0], d[1], d[2], "gas_holder");
                if (rig.stage.level.getBlockEntity(rig.p(d[0], d[1], d[2])) instanceof com.trtr.fluid.GasHolderBlockEntity holder) {
                    holder.accept(com.trtr.chem.Mixture.of(293, TRTRSubstances.HYDROGEN, 30).plus(FluidSubstances.NITROGEN, 10));
                }
            }
            rig.set(6, 1, 1, "gas_compressor[facing=east]");
            rig.set(6, 0, 2, "gearbox");
            rig.set(6, 1, 2, "gearbox");
            rig.campfire(7, 0, 1);
            rig.set(7, 1, 1, "ammonia_converter[facing=east]");
            rig.use(7, 1, 1, rig.stack("iron_catalyst"), UP);
            rig.use(7, 1, 1, rig.stack("soft_iron_liner"), UP);
            rig.set(8, 1, 1, "ammonia_condenser");
            rig.set(9, 1, 1, "lead_scrubber[facing=east]");
            rig.liquid0(9, 1, 1);
            rig.set(11, 1, 1, "ammonia_burner[facing=east]");
            rig.use(11, 1, 1, rig.stack("platinum_gauze"), UP);
            rig.set(12, 1, 1, "stoneware_scrubber");
            for (int i = 0; i < 16; i++) rig.use(1, 1, 1, new ItemStack(Items.CHARCOAL), UP);
            rig.chain(8, 5, "raw_iron_catalyst", "iron_catalyst", "shift_catalyst", "soft_iron_liner", "platinum_gauze", "ammonium_nitrate");
            rig.supply("minecraft:charcoal", 64);
            rig.supply("coke", 32);
            rig.supply("iron_catalyst", 2);
            rig.supply("soft_iron_liner", 2);
            rig.supply("platinum_gauze", 1);
            rig.supply("minecraft:water_bucket", 1);
            rig.supply("minecraft:torch", 4);
        });
        add(Hall.SYNTHESIS, "aluminium_line", 12, 4, rig -> {
            base(rig, 1, 1);
            rig.campfire(1, 1, 1);
            rig.set(1, 2, 1, "bayer_digester[facing=east]");
            rig.vessel(2, 1, 1, "stoneware_vat", null);
            base(rig, 2, 1);
            rig.set(2, 2, 1, "filter_rack");
            rig.use(2, 2, 1, rig.stack("filter_cloth"), UP);
            rig.use(1, 2, 1, chunk(OreType.BAUXITE), UP);
            rig.set(4, 0, 1, "rotary_kiln[facing=east]");
            rig.set(6, 0, 1, "tube_furnace[facing=east]");
            rig.campfire(8, 0, 1);
            rig.set(8, 1, 1, "lead_retort[facing=east]");
            rig.set(9, 1, 1, "lead_scrubber[facing=east]");
            base(rig, 9, 1);
            rig.chain(1, 3, chunk(OreType.BAUXITE), rig.solid(ElectricSubstances.ALUMINA, 3), chunk(OreType.FLUORITE),
                    rig.solid(ElectricSubstances.CRYOLITE, 3), rig.stack("green_anode"), rig.stack("carbon_anode"),
                    rig.solid(ElectricSubstances.ALUMINUM, 10));
            rig.supply(chunk(OreType.BAUXITE).copyWithCount(16));
            rig.supply(chunk(OreType.FLUORITE).copyWithCount(8));
            rig.supply("caustic_soda", 16);
            rig.supply("filter_cloth", 4);
            rig.supply("minecraft:water_bucket", 1);
        });
        add(Hall.SYNTHESIS, "thermite_and_ladle", 8, 3, rig -> {
            rig.set(1, 0, 1, "steel_ladle[facing=east]");
            rig.set(1, 1, 1, "thermite_pot[facing=east]");
            rig.use(1, 1, 1, rig.solid(TRTRSubstances.HEMATITE, 20), UP);
            rig.use(1, 1, 1, rig.solid(ElectricSubstances.ALUMINUM, 40), UP);
            rig.chain(3, 1, rig.solid(TRTRSubstances.HEMATITE, 20), rig.solid(ElectricSubstances.ALUMINUM, 40),
                    rig.solid(ElectricSubstances.MAGNESIUM, 0.1), rig.stack("thermite_regulus"), rig.stack("alloy_steel_ingot"));
            rig.supply(rig.solid(ElectricSubstances.MAGNESIUM, 0.1).copyWithCount(4));
            rig.supply(rig.solid(TRTRSubstances.HEMATITE, 20).copyWithCount(2));
            rig.supply(rig.solid(ElectricSubstances.ALUMINUM, 40).copyWithCount(2));
            rig.supply(chunk(OreType.CHROMITE).copyWithCount(8));
            rig.supply(chunk(OreType.PYROLUSITE).copyWithCount(8));
        });

        // ---- environment
        add(Hall.ENVIRONMENT, "ponds_and_waste", 10, 4, rig -> {
            rig.set(1, 0, 1, "tailings_pond");
            rig.use(1, 0, 1, rig.stack("tailings", 4), UP);
            rig.set(3, 0, 1, "neutralization_pond");
            rig.use(3, 0, 1, rig.stack("agricultural_lime", 2), UP);
            rig.set(5, 0, 1, "slag_bricks");
            rig.set(6, 0, 1, "slag_paving");
            rig.set(8, 0, 1, "chimney");
            rig.set(8, 1, 1, "chimney");
            rig.chain(1, 3, "slag", "ground_slag", "slag_bricks", "tailings", "iron_red_pigment");
            rig.supply("tailings", 16);
            rig.supply("agricultural_lime", 16);
            rig.supply("slag", 16);
            rig.supply("litmus_paper", 4);
        });
        hazard(Hall.ENVIRONMENT, "acid_drainage", 4, 4, rig -> {
            // Pyrite lying open with water against it: what runs off turns the water acid and the crop beside it suffers.
            // (Sulfide waste itself gives off hydrogen sulfide; it is the wet pyrite and sulfurous coal that make acid.)
            for (int z = 0; z <= 2; z++) rig.loose(1, -1, z, "pyrite_ore");
            rig.loose(3, -1, 1, "pyrite_ore");
            rig.loose(3, 0, 3, "sulfide_waste");
            rig.water(2, -1, 1);
            rig.loose(2, -1, 2, "minecraft:farmland[moisture=7]");
            rig.show(2, 0, 2, "barley[age=5]");
        });

        // ---- settlers and economy
        add(Hall.SETTLER, "settlement", 30, 24, rig -> {
            var level = rig.stage.level;
            BlockPos centre = rig.p(14, 0, 10);
            SettlementData data = SettlementData.get(level);
            Settlement old = data.at(centre);
            if (old != null) {
                Settlements.residents(level, old).forEach(net.minecraft.world.entity.Entity::discard);
                data.remove(old);
            }
            // Plaza: the fire, three roads out of it (earth, gravel, stone slab), the well and the stall.
            rig.campfire(14, 0, 10);
            for (int x = 2; x <= 26; x++) {
                if (x < 13 || x > 15) rig.set(x, -1, 10, x < 10 ? "packed_earth_road" : x < 20 ? "gravel_road" : "stone_slab_road");
            }
            rig.set(12, 0, 8, "well");
            rig.set(16, 0, 8, "market_stall[facing=south]");
            rig.set(10, 0, 8, "infirmary_sign");
            rig.set(18, 0, 8, "school_sign");
            // Six roofed beds in a longhouse walled with ashlar.
            rig.shell(8, -1, 1, 20, 3, 5, rig.s("ashlar"), true);
            rig.set(14, 0, 5, Blocks.AIR);
            rig.set(14, 1, 5, Blocks.AIR);
            rig.set(14, -1, 3, "minecraft:spruce_planks");
            for (int bed = 0; bed < 6; bed++) {
                int x = 9 + 2 * bed;
                BlockState foot = Blocks.RED_BED.defaultBlockState().setValue(BedBlock.FACING, Direction.NORTH);
                rig.stage.set(rig.p(x, 0, 3), foot.setValue(BedBlock.PART, BedPart.FOOT));
                rig.stage.set(rig.p(x, 0, 2), foot.setValue(BedBlock.PART, BedPart.HEAD));
            }
            rig.set(11, 2, 4, "minecraft:torch");
            // Store: chest under the storage flag, stocked with food, salt and seed.
            rig.set(21, 0, 8, "storage_flag");
            rig.stage.chest(rig.p(22, 0, 8), java.util.List.of(new ItemStack(Items.BREAD, 64), new ItemStack(Items.BREAD, 64),
                    rig.stack("salt", 32), new ItemStack(Items.WHEAT_SEEDS, 32), rig.stack("firewood", 32), new ItemStack(Items.CLAY_BALL, 32),
                    rig.stack("coin", 32), rig.stack("copper_ring", 16), rig.stack("dried_meat", 32)));
            // Work places, each under its flag.
            for (int x = 3; x <= 7; x++) {
                for (int z = 13; z <= 17; z++) rig.loose(x, -1, z, "minecraft:dirt");
            }
            rig.set(5, 0, 15, "field_flag");
            rig.water(5, -1, 18);
            for (int x = 10; x <= 14; x += 2) rig.loose(x, 0, 16, "minecraft:oak_sapling");
            for (int x = 10; x <= 14; x++) rig.loose(x, -1, 16, "minecraft:dirt");
            rig.set(12, 0, 14, "forest_flag");
            rig.set(17, 0, 15, "heap_flag");
            rig.set(21, 0, 15, "gather_flag");
            rig.loose(22, 0, 16, "loose_stone");
            rig.loose(20, 0, 16, "loose_stone");
            rig.set(25, 0, 14, "kiln");
            rig.fill(24, 0, 18, 28, 2, 20, "minecraft:stone");
            rig.set(26, 0, 17, "quarry_flag");
            rig.set(23, 0, 19, "mine_flag");
            // Dock: a basin, a mooring post at the water, a route flag beside it and one at the store.
            for (int x = 24; x <= 28; x++) {
                for (int z = 2; z <= 5; z++) rig.water(x, -1, z);
            }
            rig.set(26, 0, 6, "mooring_post");
            rig.set(25, 0, 7, "route_flag");
            rig.set(20, 0, 9, "route_flag");

            Settlement settlement = Settlements.found(level, centre, FOUNDER);
            // Settlers only do what the founder has done once by hand: the exhibition's founder has done all of it.
            for (Profession profession : Professions.all()) com.trtr.settler.Mastery.grant(level, FOUNDER, profession.id());
            settlement.setRadius(16);
            settlement.addStorage(rig.p(21, 0, 8));
            Object[][] crew = {{Professions.FARMER, rig.p(5, 0, 15)}, {Professions.WOODCUTTER, rig.p(12, 0, 14)},
                    {Professions.CHARCOAL_BURNER, rig.p(17, 0, 15)}, {Professions.GATHERER, rig.p(21, 0, 15)}, {Professions.POTTER, rig.p(25, 0, 14)}};
            for (int index = 0; index < crew.length; index++) {
                SettlerEntity settler = Settlements.spawnSettler(level, settlement, rig.p(11 + 2 * index, 0, 11));
                settler.addTag(Stage.TAG);
                settler.setPersistenceRequired();
                settler.assign((Profession) crew[index][0], (BlockPos) crew[index][1]);
            }
            SettlerEntity idle = Settlements.spawnSettler(level, settlement, rig.p(13, 0, 12));
            idle.setPersistenceRequired();
            SettlerEntity trader = Settlements.spawnTrader(level, settlement, rig.p(17, 0, 9));
            if (trader != null) trader.setPersistenceRequired();
            rig.chain(2, 22, "raw_coin_mold", "coin_mold", "coin", "copper_ring", "work_tag", "work_order", "charge_sheet", "blueprint");
            rig.supply("work_tag", 8);
            rig.supply("work_order", 8);
            rig.supply("charge_sheet", 4);
            rig.supply("blueprint", 4);
            rig.supply("coin", 32);
            rig.supply("minecraft:bread", 64);
            rig.supply("salt", 32);
        });

        // ---- knowledge and instruments
        add(Hall.KNOWLEDGE, "assay_office", 12, 3, rig -> {
            rig.set(1, 0, 1, "assay_bench[facing=north]");
            rig.use(1, 0, 1, rig.stack("assay_reagent", 4), UP);
            rig.set(3, 0, 1, "kiln");
            rig.use(3, 0, 1, rig.stack("pyrometric_cone"), NORTH);
            rig.chain(0, 2, "fire_colour_card", "touchstone", "balance", "litmus_paper", "flame_test_wire", "blowpipe_kit", "hydrometer",
                    "mercury_thermometer", "pyrometer", "pyrometric_cone", "sample_bars", "notebook");
            for (String item : new String[] {"notebook", "assay_reagent", "assay_slip", "balance", "blowpipe_kit", "fire_colour_card",
                    "flame_test_wire", "hydrometer", "litmus_paper", "mercury_thermometer", "pyrometer", "pyrometric_cone", "sample_bars",
                    "touchstone"}) {
                rig.supply(item, item.equals("assay_reagent") || item.equals("litmus_paper") ? 16 : 1);
            }
            rig.supply(chunk(OreType.GALENA).copyWithCount(8));
            rig.supply(chunk(OreType.CHALCOPYRITE).copyWithCount(8));
        });
    }

    private LateRigs() {}
}
