package com.trtr.showcase;

import static com.trtr.showcase.Rigs.add;
import static net.minecraft.core.Direction.NORTH;
import static net.minecraft.core.Direction.UP;

import com.trtr.TRTRItems;
import com.trtr.chem.Solution;
import com.trtr.component.Compositions;
import com.trtr.dressing.Grains;
import com.trtr.geology.GeoOres;
import com.trtr.process.GrainSize;
import com.trtr.process.Ores;
import com.trtr.process.geo.OreType;
import net.minecraft.core.BlockPos;
import net.minecraft.world.Container;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.vehicle.Minecart;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

/** Rigs for the content of the second round: conveyors and automation, mine gear, new farming, late chemistry. */
final class NewRigs {
    private static ItemStack chunk(OreType type) {
        return GeoOres.chunk(type, Ores.Grade.MEDIUM);
    }

    private static ItemStack crushed(OreType type, GrainSize grain) {
        return Grains.set(Compositions.with(TRTRItems.CRUSHED_ORE.get(), GeoOres.composition(type, Ores.Grade.MEDIUM)), grain);
    }

    /** Fills every slot of the container at a rig position with copies of a stack. */
    private static void stock(Rig rig, int x, int y, int z, ItemStack stack, int slots) {
        if (rig.stage.level.getBlockEntity(rig.p(x, y, z)) instanceof Container container) {
            for (int slot = 0; slot < Math.min(slots, container.getContainerSize()); slot++) container.setItem(slot, stack.copy());
        }
    }

    /** Sixteen of a food made today, so that its keeping can be watched. */
    private static ItemStack today(Rig rig, net.minecraft.world.item.Item food) {
        ItemStack stack = new ItemStack(food, 16);
        com.trtr.life.Perishables.stamp(stack, rig.stage.level);
        return stack;
    }

    static void register() {
        // ---- ironworks: conveyor and the automation parts
        add(Hall.IRONWORKS, "conveyor_line", 13, 5, rig -> {
            // A chest behind the driving head, eight blocks of belt, a chest at the far end; a wheel on the head.
            rig.wheel(2, 1, 1);
            rig.set(2, 0, 2, "wooden_shaft[axis=z]");
            rig.set(1, 0, 3, "minecraft:chest");
            stock(rig, 1, 0, 3, rig.stack("coke", 64), 27);
            for (int x = 2; x <= 9; x++) rig.set(x, 0, 3, "conveyor_belt[facing=east]");
            rig.set(10, 0, 3, "minecraft:chest");
            // The stock rod reads how full the far chest is; the lamp lights once anything has arrived.
            rig.set(10, 1, 3, "stock_rod[facing=down]");
            rig.set(11, 1, 3, "minecraft:redstone_lamp");
            rig.set(11, 0, 3, "minecraft:stone_bricks");
            rig.supply("coke", 64);
            rig.supply("conveyor_belt", 16);
        });
        add(Hall.IRONWORKS, "automation", 12, 4, rig -> {
            // Thermo plug on a fired kiln lights a lamp past 1000 K; a feeder, pulsed by a clock of two observers, drops
            // limestone into a lime kiln's mouth.
            rig.set(1, 0, 1, "kiln");
            rig.use(1, 0, 1, new ItemStack(Items.CLAY_BALL, 8), NORTH);
            rig.use(4, 1, 0, 1, "minecraft:charcoal", NORTH);
            rig.use(1, 0, 1, new ItemStack(Items.TORCH), NORTH);
            rig.hopper(0, 0, 1, "east", rig.charcoal());
            rig.set(2, 0, 1, "thermo_plug[facing=west,step=2]");
            rig.set(3, 0, 1, "minecraft:redstone_lamp");
            rig.set(6, 0, 1, "kiln_hearth");
            rig.ring(6, 0, 1, 3, rig.s("minecraft:bricks"));
            rig.fill(7, 0, 2, 7, 3, 2, "minecraft:stone_bricks");
            rig.set(8, 0, 1, "minecraft:stone_bricks");
            rig.set(8, 1, 1, "minecraft:stone_bricks");
            rig.set(8, 2, 1, "minecraft:stone_bricks");
            rig.set(8, 3, 1, "minecraft:stone_bricks");
            rig.set(7, 4, 1, "feeder[facing=west]");
            if (rig.stage.level.getBlockEntity(rig.p(7, 4, 1)) instanceof com.trtr.fluid.FeederBlock.Entity feeder) {
                feeder.buffer().setStackInSlot(0, rig.stack("limestone", 64));
            }
            rig.set(8, 4, 1, "minecraft:lever");
            rig.supply("limestone", 64);
            rig.supply("feeder", 2);
            rig.supply("thermo_plug", 2);
            rig.supply("stock_rod", 2);
            rig.supply("minecraft:charcoal", 16);
        });

        // ---- electricity: relay and contactor on a live line
        add(Hall.ELECTRIC, "switchgear", 13, 6, rig -> {
            // Dynamo, relay (trips above its set current and lights the lamp beside it), contactor closed by a lever, lamps.
            rig.wheel(1, 1, 4);
            rig.set(1, 0, 2, "gearbox[axis=z,ratio=5]");
            rig.set(2, 0, 2, "dynamo");
            rig.wire(2, 0, 3, "overhead_wire");
            rig.wire(3, 0, 3, "current_relay");
            rig.set(3, 0, 4, "minecraft:redstone_lamp");
            rig.wire(4, 0, 3, "overhead_wire");
            rig.wire(5, 0, 3, "contactor[open=true]");
            rig.set(5, 0, 4, "minecraft:lever[powered=true]");
            rig.wire(6, 0, 3, "overhead_wire");
            rig.set(7, 0, 3, "incandescent_lamp");
            rig.wire(7, 0, 4, "overhead_wire");
            rig.set(8, 0, 4, "arc_lamp");
            rig.supply("current_relay", 2);
            rig.supply("contactor", 2);
            rig.supply("minecraft:lever", 2);
        });

        // ---- mine works: compressed air, pumps, wells, incline
        add(Hall.MINEWORKS, "compressed_air", 13, 6, rig -> {
            // Two full wheels (3200 W of the compressor's 4 kW) fill the receiver; the pneumatic drill draws from it.
            rig.wheel(2, 1, 4);
            rig.wheel(2, 5, 4);
            rig.set(2, 0, 2, "wooden_shaft[axis=z]");
            rig.set(2, 0, 3, "gearbox[axis=z,ratio=5]");
            rig.set(2, 0, 4, "wooden_shaft[axis=z]");
            rig.set(3, 0, 3, "air_compressor[facing=east]");
            rig.set(4, 0, 3, "air_receiver");
            for (int x = 6; x <= 8; x++) {
                rig.loose(x, 0, 3, "minecraft:granite");
                rig.loose(x, 1, 3, "minecraft:granite");
            }
            rig.set(5, 0, 2, "carbide_lamp");
            rig.set(5, 0, 4, "dim_torch");
            rig.supply("pneumatic_drill", 1);
            rig.supply("drill_steel", 1);
            rig.supply("plug_and_feathers", 4);
            rig.supply("black_powder", 8);
            rig.supply("fuse", 8);
        });
        add(Hall.MINEWORKS, "mine_pumps", 12, 7, rig -> {
            // Screw pump: one stage of lift out of a sump the rock keeps filling. Piston pump on the same line shaft.
            // Each spills into a ditch that runs off: a walled-in outlet holds one block and stops the pump.
            // (The flat world is four blocks deep, so the sumps are three.)
            rig.wheel(3, 1, 2);
            rig.set(3, 0, 2, "wooden_shaft[axis=z]");
            rig.set(3, 0, 3, "gearbox");
            rig.set(4, 0, 3, "screw_pump[facing=east]");
            rig.set(2, 0, 3, "piston_pump[facing=west]");
            for (int x = 2; x <= 4; x += 2) {
                for (int y = -3; y <= -1; y++) rig.stage.set(rig.p(x, y, 3), Blocks.AIR.defaultBlockState());
                rig.spring(x, -3, 3);
            }
            // The ditches start a block away from the shafts, or the water would run straight back down.
            for (int[] d : new int[][] {{6, 3}, {7, 3}, {8, 3}, {0, 3}, {0, 4}, {0, 5}}) rig.stage.set(rig.p(d[0], -1, d[1]), Blocks.AIR.defaultBlockState());
            rig.supply("minecraft:water_bucket", 1);
            rig.supply("minecraft:bucket", 1);
        });
        add(Hall.MINEWORKS, "wells", 13, 7, rig -> {
            // Percussion drill on top of a pile of strata (sneak with an empty hand reads the core). Brine well over rock
            // salt, fed with water from a barrel, its brine running into a vat. Frasch well over native sulfur
            // beside its boiler and air receiver. The flat world is four blocks deep: the beds lie right under the floor.
            rig.wheel(2, 4, 1, 2);
            rig.posts(2, 2, 4);
            rig.set(2, 4, 2, "wooden_shaft[axis=z]");
            rig.set(2, 4, 3, "gearbox");
            for (int y = 1; y <= 3; y++) rig.set(2, y, 3, "wooden_shaft[axis=y]");
            rig.set(2, 0, 3, "gearbox");
            rig.set(3, 4, 3, "percussion_drill[facing=north]");
            String[] column = {"siderite_ore", "fireclay", "bituminous_coal_seam", "shale"};
            for (int y = 0; y < column.length; y++) rig.show(3, y, 3, column[y]);
            rig.set(1, 0, 3, "brine_well[facing=north]");
            rig.set(7, 0, 3, "frasch_well[facing=east]");
            for (int depth = 2; depth <= 3; depth++) {
                for (int dx = -1; dx <= 1; dx++) {
                    for (int dz = -1; dz <= 1; dz++) {
                        rig.show(1 + dx, -depth, 3 + dz, "rock_salt");
                        rig.show(7 + dx, -depth, 3 + dz, "sulfur_ore");
                    }
                }
            }
            rig.posts(1, 5, 2);
            rig.vessel(1, 2, 5, "large_barrel", Solution.water(8000));
            rig.set(1, 1, 5, "ceramic_pipe");
            rig.set(1, 0, 5, "ceramic_pipe");
            rig.set(1, 0, 4, "ceramic_pipe");
            rig.set(0, 0, 3, "ceramic_pipe");
            rig.vessel(0, 0, 2, "stoneware_vat", null);
            // The boiler: valve, gauge and feed pump, water from a spring under it (the well drinks ten tonnes of hot water to
            // a tonne of sulfur), coal from the hopper on top.
            rig.spring(7, -1, 2);
            rig.set(7, 0, 2, "steel_boiler");
            for (int i = 0; i < 12; i++) rig.use(7, 0, 2, new ItemStack(Items.WATER_BUCKET), UP);
            for (String part : new String[] {"safety_valve", "pressure_gauge", "water_gauge", "boiler_feed_pump"}) rig.use(7, 0, 2, rig.stack(part), UP);
            for (int i = 0; i < 12; i++) rig.use(7, 0, 2, new ItemStack(Items.COAL), UP);
            rig.use(7, 0, 2, new ItemStack(Items.TORCH), UP);
            rig.hopper(7, 1, 2, "down", new ItemStack(Items.COAL, 64), new ItemStack(Items.COAL, 64), new ItemStack(Items.COAL, 64),
                    new ItemStack(Items.COAL, 64), new ItemStack(Items.COAL, 64));
            rig.set(7, 0, 4, "air_receiver");
            // Full of air (200 mol, enough for 400 mol of sulfur); a compressor on it would keep it so.
            rig.<com.trtr.mineworks.MineGearEntities.AirReceiverBlockEntity>be(7, 0, 4).charge(200);
            rig.set(8, 0, 3, "minecraft:chest");
            // The wheel sinks this well too: a shaft in front of the strata to its west side.
            rig.set(2, 0, 4, "gearbox");
            for (int x = 3; x <= 5; x++) rig.set(x, 0, 4, "wooden_shaft[axis=x]");
            rig.set(6, 0, 4, "gearbox");
            rig.set(6, 0, 3, "gearbox");
            rig.supply("minecraft:coal", 64);
            rig.supply("minecraft:water_bucket", 1);
            rig.supply("safety_valve", 1);
            rig.supply("minecraft:torch", 4);
        });
        add(Hall.MINEWORKS, "incline", 12, 5, rig -> {
            // A ramp of rails with a cart at the foot; the winder at the top hauls it up, geared down three to one (on a redstone signal it lets it down again).
            rig.wheel(9, 1, 6);
            for (int step = 0; step <= 5; step++) {
                int x = 7 - step;
                int y = 5 - step;
                for (int fill = 0; fill < y; fill++) rig.set(x, fill, 3, "minecraft:stone_bricks");
                rig.set(x, y, 3, "minecraft:rail[shape=ascending_east]");
            }
            rig.set(1, 0, 3, "minecraft:rail[shape=east_west]");
            rig.set(0, 0, 3, "minecraft:rail[shape=east_west]");
            for (int fill = 0; fill < 6; fill++) rig.set(8, fill, 3, "minecraft:stone_bricks");
            rig.set(8, 6, 3, "minecraft:rail[shape=east_west]");
            for (int fill = 0; fill < 6; fill++) rig.set(9, fill, 3, "minecraft:stone_bricks");
            rig.set(9, 6, 3, "incline_winder[facing=west]");
            for (int y = 0; y <= 5; y++) rig.set(9, y, 2, y == 5 ? "gearbox" : "wooden_shaft[axis=y]");
            rig.set(9, 6, 2, "gearbox[axis=z,ratio=3]");
            Minecart cart = EntityType.MINECART.create(rig.stage.level);
            if (cart != null) {
                BlockPos at = rig.p(1, 0, 3);
                cart.moveTo(at.getX() + 0.5, at.getY() + 0.1, at.getZ() + 0.5, 0, 0);
                rig.stage.level.addFreshEntity(cart);
            }
            rig.supply("minecraft:minecart", 2);
            rig.supply("minecraft:lever", 1);
        });
        add(Hall.MINEWORKS, "cableway", 14, 7, rig -> {
            // Coal goes down from the chest on the high tower to the chest under the low one, over whatever lies between.
            rig.wheel(2, 2, 1, 1);
            for (int z = 2; z <= 4; z++) rig.set(2, 2, z, "wooden_shaft[axis=z]");
            rig.set(2, 0, 5, "minecraft:chest");
            rig.set(2, 1, 5, "minecraft:hopper");
            rig.set(2, 2, 5, "cableway_tower");
            for (int y = 0; y < 4; y++) rig.set(12, y, 5, "minecraft:stone_bricks");
            rig.set(12, 4, 5, "cableway_tower");
            rig.set(12, 5, 5, "minecraft:hopper");
            rig.set(12, 6, 5, "minecraft:chest");
            stock(rig, 12, 6, 5, rig.stack("coke", 64), 27);
            ItemStack rope = rig.use(2, 2, 5, rig.stack("wire_rope", 1), UP);
            rig.use(12, 4, 5, rope, UP);
            rig.supply("coke", 64);
        });
        add(Hall.SETTLER, "canal_lock", 17, 4, rig -> {
            // Two pounds a block apart in height, a chamber between two gates, a barge waiting in it at the lower level.
            BlockState brick = Blocks.STONE_BRICKS.defaultBlockState();
            for (int x = 5; x <= 16; x++) for (int z : new int[] {0, 3}) for (int y = 0; y <= 1; y++) rig.set(x, y, z, brick);
            for (int z = 1; z <= 2; z++) for (int y = 0; y <= 1; y++) rig.set(16, y, z, brick);
            for (int z = 1; z <= 2; z++) {
                for (int x = 1; x <= 15; x++) if (x != 5 && x != 11) rig.water(x, -1, z);
                for (int x = 12; x <= 15; x++) rig.water(x, 0, z);
                for (int x : new int[] {5, 11}) for (int y = -1; y <= 1; y++) rig.set(x, y, z, "lock_gate[axis=z]");
            }
            rig.spring(15, 0, 1);
            com.trtr.barge.BargeEntity barge = com.trtr.barge.BargeModule.BARGE.get().create(rig.stage.level);
            if (barge != null) {
                barge.moveTo(net.minecraft.world.phys.Vec3.atBottomCenterOf(rig.p(8, 0, 1)).add(0, -0.4, 0.5));
                rig.stage.level.addFreshEntity(barge);
            }
            rig.supply("lock_gate", 4);
        });
        add(Hall.SETTLER, "barge", 15, 6, rig -> {
            // A channel two blocks wide between towpaths; the barge lies laden at its mooring post.
            for (int z : new int[] {1, 4}) rig.fill(0, 0, z, 14, 0, z, Blocks.STONE_BRICKS.defaultBlockState());
            for (int x : new int[] {0, 14}) rig.fill(x, 0, 2, x, 0, 3, Blocks.STONE_BRICKS.defaultBlockState());
            for (int x = 1; x <= 13; x++) {
                for (int z = 2; z <= 3; z++) rig.water(x, 0, z);
            }
            rig.set(3, 1, 4, "mooring_post");
            com.trtr.barge.BargeEntity barge = com.trtr.barge.BargeModule.BARGE.get().create(rig.stage.level);
            if (barge != null) {
                BlockPos at = rig.p(4, 0, 3);
                barge.moveTo(at.getX(), at.getY() + 0.4, at.getZ(), -90, 0);
                barge.cargo().addItem(rig.stack("coke", 64));
                rig.stage.level.addFreshEntity(barge);
                barge.setLeashedTo(net.minecraft.world.entity.decoration.LeashFenceKnotEntity.getOrCreateKnot(rig.stage.level, rig.p(3, 1, 4)), true);
            }
            rig.supply("minecraft:lead", 2);
            rig.supply("barge", 1);
        });

        add(Hall.MINEWORKS, "haulage", 14, 7, rig -> {
            // A line with a live activator rail at each end: the locomotive shuttles two loaded carts between them. In front, a cart and its cow.
            for (int x = 1; x <= 12; x++) rig.set(x, 0, 2, "minecraft:rail[shape=east_west]");
            for (int x : new int[] {0, 13}) {
                rig.set(x, 0, 1, "minecraft:redstone_block");
                rig.set(x, 0, 2, "minecraft:activator_rail[shape=east_west,powered=true]");
            }
            for (int x = 1; x <= 12; x++) rig.set(x, 0, 5, "stone_slab_road");
            var level = rig.stage.level;
            var engine = com.trtr.haulage.SteamLocomotive.onRail(level, rig.p(7, 0, 2), -90);
            engine.boiler().addWater(4000, true);
            for (int slot = 0; slot < com.trtr.haulage.SteamLocomotive.BUNKER; slot++) engine.bunker().insertItem(slot, new ItemStack(Items.COAL, 64), false);
            engine.boiler().addFuel(3.3e6);
            engine.boiler().ignite();
            level.addFreshEntity(engine);
            for (double x : new double[] {5.7, 4.2}) {
                var cart = EntityType.CHEST_MINECART.create(level);
                BlockPos at = rig.p(0, 0, 2);
                cart.moveTo(at.getX() + x, at.getY() + 0.0625, at.getZ() + 0.5);
                cart.setItem(0, new ItemStack(Items.IRON_ORE, 64));
                level.addFreshEntity(cart);
            }
            engine.couple();
            engine.setRegulator(1);
            var oxCart = com.trtr.haulage.HaulageModule.OX_CART.get().create(level);
            BlockPos road = rig.p(5, 1, 5);
            oxCart.moveTo(road.getX() + 0.5, road.getY(), road.getZ() + 0.5, -90, 0);
            level.addFreshEntity(oxCart);
            var cow = EntityType.COW.create(level);
            cow.moveTo(road.getX() + 2.7, road.getY(), road.getZ() + 0.5, -90, 0);
            cow.setPersistenceRequired();
            level.addFreshEntity(cow);
            oxCart.hitch(cow);
            rig.supply("back_basket", 1);
            rig.supply("ox_cart", 1);
            rig.supply("minecraft:lead", 2);
            rig.supply("steam_locomotive", 1);
            rig.supply("minecraft:chest_minecart", 2);
            rig.supply("minecraft:coal", 64);
        });

        // ---- rock breaking: steel supports
        add(Hall.ROCKBREAK, "steel_supports", 9, 5, rig -> {
            // A five-wide heading under a weak roof held by one steel beam on its legs.
            for (int x = 0; x <= 8; x++) {
                for (int z = 0; z <= 4; z++) rig.set(x, 3, z, "soft_rock");
            }
            for (int z = 0; z <= 4; z++) {
                rig.fill(0, 0, z, 0, 2, z, "minecraft:stone");
                rig.fill(8, 0, z, 8, 2, z, "minecraft:stone");
            }
            for (int x = 2; x <= 6; x++) rig.set(x, 2, 2, "steel_support[axis=x]");
            rig.fill(1, 0, 2, 1, 2, 2, "minecraft:iron_bars");
            rig.fill(7, 0, 2, 7, 2, 2, "minecraft:iron_bars");
            rig.supply("steel_support", 16);
            rig.supply("i_beam", 8);
        });

        // ---- ore dressing: multiple-hearth roaster and the waste dump
        add(Hall.DRESSING, "hearth_roaster", 12, 6, rig -> {
            // A hopper feeds sulfide concentrate; the rabble arms turn off a wheel; the gas goes up a flue and chimney.
            rig.wheel(2, 1, 2);
            rig.set(2, 0, 2, "wooden_shaft[axis=z]");
            rig.set(2, 0, 3, "gearbox");
            rig.set(3, 0, 3, "multiple_hearth_roaster[facing=north]");
            rig.set(3, 1, 3, "chimney");
            rig.set(3, 2, 3, "chimney");
            rig.set(3, 3, 3, "chimney");
            ItemStack feed = crushed(OreType.CHALCOPYRITE, GrainSize.FINE).copyWithCount(64);
            rig.use(3, 0, 3, feed.copy(), UP);
            rig.set(4, 0, 3, "minecraft:hopper[facing=west]");
            stock(rig, 4, 0, 3, feed, 5);
            // Sorting table with its waste beside it.
            rig.set(7, 0, 3, "ore_sorting_table");
            rig.loose(8, 0, 3, "waste_rock_dump[layers=4]");
            rig.loose(9, 0, 3, "waste_rock_dump[layers=8]");
            for (int i = 0; i < 3; i++) rig.use(7, 0, 3, chunk(OreType.CHALCOPYRITE), UP);
            rig.chain(6, 5, crushed(OreType.CHALCOPYRITE, GrainSize.FINE), rig.stack("grinding_balls"), rig.stack("flotation_reagent"),
                    rig.stack("hand_lodestone"));
            rig.supply(feed);
            rig.supply(chunk(OreType.CHALCOPYRITE).copyWithCount(32));
            rig.supply("grinding_balls", 4);
        });

        // ---- life: paddy, new crops, irrigation, fish weir, spinning, ice
        add(Hall.LIFE, "paddy_and_channels", 14, 10, rig -> {
            // Rice at every age in a flooded paddy; the five other new crops, one row each, watered by channels:
            // an earthen channel that gives out after five blocks and a lined one that carries on.
            for (int age = 0; age <= 7; age++) {
                rig.loose(1 + age, -1, 1, "minecraft:farmland[moisture=7]");
                rig.show(1 + age, 0, 1, "rice[age=" + age + "]");
                rig.water(1 + age, -1, 0);
            }
            String[] crops = {"millet", "cotton", "rapeseed", "sesame", "sugar_beet"};
            for (int row = 0; row < crops.length; row++) {
                int z = 3 + row;
                for (int age = 0; age <= 7; age++) {
                    rig.loose(1 + age, -1, z, "minecraft:farmland[moisture=7]");
                    rig.show(1 + age, 0, z, crops[row] + "[age=" + age + "]");
                }
            }
            rig.water(0, -1, 2);
            for (int x = 1; x <= 9; x++) rig.loose(x, -1, 2, "irrigation_channel");
            rig.water(0, -1, 8);
            for (int x = 1; x <= 12; x++) rig.loose(x, -1, 8, "lined_irrigation_channel");
            for (int x = 1; x <= 12; x++) rig.loose(x, -1, 9, "minecraft:farmland");
            rig.set(11, 0, 4, "threshing_floor");
            rig.set(11, 0, 6, "salt_lick");
            rig.supply("rice", 16);
            rig.supply("millet", 16);
            rig.supply("cotton_seeds", 16);
            rig.supply("rapeseed", 16);
            rig.supply("sesame", 16);
            rig.supply("sugar_beet", 16);
            rig.supply("flail", 1);
            rig.supply("iron_sickle", 1);
            rig.supply("iron_plough", 1);
        });
        add(Hall.LIFE, "weir_wheel_and_ice", 12, 5, rig -> {
            // Fish weir in running water (a source at one end of a ditch, the weir standing in the flow).
            for (int x = 0; x <= 4; x++) rig.stage.set(rig.p(x, -1, 1), Blocks.AIR.defaultBlockState());
            rig.water(0, -1, 1);
            rig.loose(3, -1, 1, "fish_weir");
            rig.set(6, 0, 1, "spinning_wheel[facing=north]");
            rig.set(8, 0, 1, "ice_box");
            stock(rig, 8, 0, 1, new ItemStack(Items.ICE, 16), 1);
            if (rig.stage.level.getBlockEntity(rig.p(8, 0, 1)) instanceof Container box && box.getContainerSize() > 2) {
                box.setItem(1, today(rig, Items.BEEF));
                box.setItem(2, today(rig, Items.COD));
            }
            // The same meat of the same day in a basket: ten days on it is long gone, the iced one is a day old.
            rig.set(9, 0, 1, "wicker_basket");
            stock(rig, 9, 0, 1, today(rig, Items.BEEF), 1);
            rig.set(10, 0, 1, "bedroll[facing=north]");
            rig.chain(1, 3, "cotton_fiber", "thread", "cloth", "canvas", "felt", "asbestos_fibre", "asbestos_cloth");
            rig.chain(1, 4, "butter", "cheese", "flatbread", "fried_meat", "potted_meat", "threshed_grain");
            rig.supply("cotton_fiber", 16);
            rig.supply("flax_fiber", 16);
            rig.supply("bone_fish_hook", 1);
            rig.supply("minecraft:ice", 16);
        });

        // ---- lime: the shaft kiln charged in layers, whitewash
        add(Hall.LIME, "shaft_kiln_and_whitewash", 11, 4, rig -> {
            // Limestone and charcoal are thrown in at the mouth (here by a hopper on top) and drawn at the bottom.
            rig.set(1, 0, 1, "kiln_hearth");
            rig.ring(1, 0, 1, 4, rig.s("minecraft:bricks"));
            rig.set(2, 0, 1, "minecraft:hopper[facing=west]");
            if (rig.stage.level.getBlockEntity(rig.p(2, 0, 1)) instanceof Container hopper) {
                hopper.setItem(0, rig.stack("limestone", 64));
                for (int slot = 1; slot < 5; slot++) hopper.setItem(slot, new ItemStack(Items.CHARCOAL, 64));
            }
            rig.use(3, 1, 0, 1, "minecraft:charcoal", NORTH);
            rig.use(1, 0, 1, new ItemStack(Items.TORCH), NORTH);
            // The lime is drawn at the bottom into a hopper under the hearth and a chest beside it.
            rig.hopper(1, -1, 1, "west");
            rig.set(0, -1, 1, "minecraft:chest");
            // Three walls and the same three whitewashed.
            rig.set(4, 0, 1, "minecraft:bricks");
            rig.set(5, 0, 1, "minecraft:stone");
            rig.set(6, 0, 1, "minecraft:oak_planks");
            rig.set(4, 1, 1, "whitewashed_bricks");
            rig.set(5, 1, 1, "whitewashed_stone");
            rig.set(6, 1, 1, "whitewashed_planks");
            rig.chain(4, 3, "lime_putty", "limewash", "crock", "barilla", "borax", "glassmakers_soap", "magnifier");
            rig.supply("limewash", 16);
            rig.supply("limestone", 64);
            rig.supply("minecraft:charcoal", 32);
            rig.supply("crock", 2);
        });

        // ---- chemical works: liquid air
        add(Hall.CHEMWORKS, "liquid_air", 11, 4, rig -> {
            // A water turbine under a four-block penstock (25 kW) drives the liquefier (15 kW): a water wheel's 1.6 kW is
            // below the 30 % at which a machine stalls. Oxygen goes into the holder in front, the nitrogen is let go.
            rig.turbine(2, 1, 4);
            rig.set(2, 0, 2, "iron_shaft[axis=z]");
            rig.set(2, 0, 3, "gearbox");
            rig.set(3, 0, 3, "air_liquefier[facing=east]");
            rig.set(4, 0, 3, "gas_holder");
        });
    }

    private NewRigs() {}
}
