package com.trtr.showcase;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;

import com.trtr.TRTR;
import com.trtr.chem.ElectricSubstances;
import com.trtr.chem.Mixture;
import com.trtr.chem.TRTRSubstances;
import com.trtr.electric.ElectricModule;
import com.trtr.environment.Pollution;
import com.trtr.fluid.Atmosphere;
import com.trtr.fluid.VesselBlockEntity;
import com.trtr.leadsilver.Fumes;
import com.trtr.mineworks.MineAtmosphere;
import com.trtr.process.ChronicLoad;
import com.trtr.rockbreak.RockBreakModule;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.animal.Pig;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.Property;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.common.util.FakePlayerFactory;

/**
 * Proof that the hazard exhibits do what their boards say (docs/035). Used only by the throwaway headless run
 * ({@code proveShowcaseHazards}): {@link #arm} does to each pen what a visitor would do (a torch to the fuse, a block dug
 * under the roof, quicklime and sodium thrown into the water, a lever, a pig on the wire) and {@link #verdicts} reads the
 * outcome after the world has run on. Nothing here is called in the saved exhibition world.
 */
final class ShowcaseHazards {
    private record Probe(String name, Supplier<String> outcome) {}

    private static final List<Probe> PROBES = new ArrayList<>();

    private static Block block(String name) {
        return BuiltInRegistries.BLOCK.get(name.contains(":") ? ResourceLocation.parse(name) : ResourceLocation.fromNamespaceAndPath(TRTR.MODID, name));
    }

    private static Item item(String name) {
        return BuiltInRegistries.ITEM.get(ResourceLocation.fromNamespaceAndPath(TRTR.MODID, name));
    }

    private static String id(BlockState state) {
        return BuiltInRegistries.BLOCK.getKey(state.getBlock()).getPath();
    }

    private static String value(BlockState state, String property) {
        for (Property<?> each : state.getProperties()) {
            if (each.getName().equals(property)) return String.valueOf(state.getValue(each));
        }
        return "-";
    }

    private static String say(boolean triggered, String detail) {
        return (triggered ? "TRIGGERED" : "NOT TRIGGERED") + " - " + detail;
    }

    private static String number(double value) {
        return String.format(java.util.Locale.ROOT, "%.3f", value);
    }

    private static ItemStack click(FakePlayer player, ServerLevel level, BlockPos pos, ItemStack held, Direction face) {
        player.setPos(pos.getX() + 0.5, pos.getY(), pos.getZ() - 1.5);
        player.setItemInHand(InteractionHand.MAIN_HAND, held);
        player.gameMode.useItemOn(player, level, held, InteractionHand.MAIN_HAND, new BlockHitResult(Vec3.atCenterOf(pos), face, pos, false));
        ItemStack left = player.getMainHandItem();
        player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
        return left;
    }

    private static ItemEntity drop(ServerLevel level, BlockPos pos, ItemStack stack) {
        ItemEntity entity = new ItemEntity(level, pos.getX() + 0.5, pos.getY() + 0.6, pos.getZ() + 0.5, stack);
        entity.setDeltaMovement(Vec3.ZERO);
        entity.setUnlimitedLifetime();
        level.addFreshEntity(entity);
        return entity;
    }

    private static int count(ServerLevel level, BlockPos from, BlockPos to, Block block) {
        int found = 0;
        for (BlockPos pos : BlockPos.betweenClosed(from, to)) {
            if (level.getBlockState(pos).is(block)) found++;
        }
        return found;
    }

    private interface Setup {
        Supplier<String> at(BlockPos origin);
    }

    private static void hazard(ServerLevel level, Hall hall, String name, Setup setup) {
        BlockPos origin = Showcase.rigOrigin(level, hall, name);
        if (origin == null) {
            PROBES.add(new Probe(hall.key() + "/" + name, () -> "NOT BUILT"));
            return;
        }
        try {
            Supplier<String> outcome = setup.at(origin);
            PROBES.add(new Probe(hall.key() + "/" + name, outcome));
        } catch (RuntimeException error) {
            PROBES.add(new Probe(hall.key() + "/" + name, () -> "NOT TRIGGERED - could not be set off: " + error));
        }
    }

    static void arm(ServerLevel level) {
        PROBES.clear();
        FakePlayer player = FakePlayerFactory.getMinecraft(level);
        player.setGameMode(GameType.SURVIVAL);
        level.getGameRules().getRule(RockBreakModule.roofCollapseRule()).set(true, level.getServer());

        hazard(level, Hall.ROCKBREAK, "shot_hole", o -> {
            BlockPos hole = o.offset(2, 0, 1);
            click(player, level, hole, new ItemStack(Items.TORCH), Direction.NORTH);
            String lit = value(level.getBlockState(hole), "lit");
            return () -> {
                int rubble = count(level, o.offset(0, 0, 1), o.offset(4, 1, 1), block("rubble"));
                BlockState now = level.getBlockState(hole);
                return say(rubble > 0 || !now.is(block("drill_hole")), "torch on the fuse (lit=" + lit + "); the hole is now " + id(now) + ", "
                        + rubble + " of the 10 blocks of the face are rubble");
            };
        });
        hazard(level, Hall.ROCKBREAK, "unsupported_roof", o -> {
            boolean dug = player.gameMode.destroyBlock(o.offset(2, 0, 2));
            return () -> {
                int roof = count(level, o.offset(0, 3, 0), o.offset(4, 3, 4), block("soft_rock"));
                int rubble = count(level, o.offset(0, 0, 0), o.offset(4, 2, 4), block("rubble"));
                return say(roof < 25, "a block dug under it (" + dug + "); " + roof + " of 25 roof blocks left, " + rubble + " piles of rubble below");
            };
        });
        hazard(level, Hall.LIME, "quicklime_water", o -> {
            ItemEntity lime = drop(level, o.offset(1, -1, 1), new ItemStack(item("quicklime"), 3));
            return () -> say(lime.getItem().is(item("slaked_lime")), "three pieces of quicklime thrown into the water are now "
                    + lime.getItem().getCount() + " x " + BuiltInRegistries.ITEM.getKey(lime.getItem().getItem()).getPath());
        });
        hazard(level, Hall.MINEWORKS, "bad_air", o -> {
            BlockPos inside = o.offset(3, 1, 2);
            MineAtmosphere.spaceAt(level, inside);
            gallery = inside.immutable();
            return () -> {
                if (visitor != null) visitor.discard();
                double methane = MineAtmosphere.methaneAt(level, inside);
                var space = MineAtmosphere.existing(level, inside);
                int bangs = space == null ? 0 : space.explosions();
                return say(bangs > 0, bangs + " explosion(s); " + blast + "; now firedamp " + number(methane * 100) + " %, carbon monoxide "
                        + number(Atmosphere.concentration(level, inside, TRTRSubstances.CARBON_MONOXIDE)) + " mol per cell, oxygen "
                        + number(MineAtmosphere.oxygenAt(level, inside) * 100)
                        + " %, bird alive=" + value(level.getBlockState(o.offset(4, 1, 2)), "alive") + ", lamp flame="
                        + value(level.getBlockState(o.offset(2, 1, 2)), "flame"));
            };
        });
        hazard(level, Hall.MINEWORKS, "foul_heading", o -> {
            BlockPos inside = o.offset(3, 1, 2);
            MineAtmosphere.spaceAt(level, inside);
            return () -> {
                double oxygen = MineAtmosphere.oxygenAt(level, inside);
                double monoxide = Atmosphere.concentration(level, inside, TRTRSubstances.CARBON_MONOXIDE);
                String bird = value(level.getBlockState(o.offset(4, 1, 2)), "alive");
                return say(oxygen < 0.2 || monoxide > 0 || bird.equals("false"), "oxygen " + number(oxygen * 100) + " %, carbon monoxide "
                        + number(monoxide) + " mol per cell, bird alive=" + bird + ", fire lit=" + value(level.getBlockState(o.offset(2, 1, 2)), "lit"));
            };
        });
        hazard(level, Hall.FLUID, "acid_in_iron", o -> () -> {
            BlockPos tank = o.offset(1, 0, 1);
            if (!(level.getBlockEntity(tank) instanceof VesselBlockEntity vessel)) return say(true, "the tank is gone: " + id(level.getBlockState(tank)));
            return say(vessel.integrity() <= 0, "integrity " + vessel.integrity() + ", " + Math.round(vessel.volumeMb()) + " mB left: "
                    + vessel.status().getString());
        });
        hazard(level, Hall.IRONWORKS, "dry_boiler", o -> {
            BlockPos boiler = o.offset(1, 0, 1);
            click(player, level, boiler, new ItemStack(Items.TORCH), Direction.UP);
            return () -> say(!level.getBlockState(boiler).is(block("copper_boiler")), "torch to the firebox of a dry boiler; where it stood is now "
                    + id(level.getBlockState(boiler)));
        });
        hazard(level, Hall.ENVIRONMENT, "acid_drainage", o -> () -> {
            BlockPos water = o.offset(2, -1, 1);
            // The survey of waste and wet acid rock only runs for chunks near a player: here it is run once by hand,
            // for the twenty minutes the world has been running.
            Pollution.survey(level, new net.minecraft.world.level.ChunkPos(o.offset(1, -1, 1)), 1200);
            double ph = Pollution.waterPh(level, water);
            BlockState crop = level.getBlockState(o.offset(2, 0, 2));
            return say(ph < 6.5, "the water beside the waste is pH " + number(ph) + "; the crop is " + id(crop) + " age=" + value(crop, "age"));
        });
        hazard(level, Hall.ELECTRIC, "hydrogen_room", o -> {
            BlockPos holder = o.offset(2, 0, 2);
            BlockPos torch = o.offset(3, 0, 2);
            level.setBlock(o.offset(1, 0, 2), Blocks.REDSTONE_BLOCK.defaultBlockState(), 3);
            level.setBlock(torch, Blocks.TORCH.defaultBlockState(), 3);
            return () -> say(!level.getBlockState(torch).is(Blocks.TORCH) || !level.getBlockState(holder).is(block("gas_holder")),
                    "holder opened into the room with a torch burning; torch cell is now " + id(level.getBlockState(torch)) + ", holder cell "
                            + id(level.getBlockState(holder)) + ", hydrogen left " + number(Atmosphere.amountIn(level, torch, TRTRSubstances.HYDROGEN))
                            + " mol, obsidian wall whole=" + (count(level, o, o.offset(4, 2, 4), Blocks.OBSIDIAN) >= 55));
        });
        hazard(level, Hall.ELECTRIC, "sodium_on_water", o -> {
            ItemEntity sodium = drop(level, o.offset(1, -1, 1), ElectricModule.metal(Mixture.of(293, ElectricSubstances.SODIUM, 4)));
            return () -> say(!sodium.isAlive(), "4 mol of sodium thrown into the water; the piece is " + (sodium.isAlive() ? "still there" : "gone")
                    + ", the basin is now " + id(level.getBlockState(o.offset(1, -1, 1))));
        });
        hazard(level, Hall.ELECTRIC, "bare_wire", o -> {
            Pig pig = EntityType.PIG.create(level);
            if (pig == null) return () -> "NOT TRIGGERED - no pig";
            pig.moveTo(o.getX() + 2.5, o.getY(), o.getZ() + 1.5, 0, 0);
            // With its AI on: a mob without AI never moves, and only a moving entity is tested against the blocks it is in.
            pig.setPersistenceRequired();
            level.addFreshEntity(pig);
            float before = pig.getHealth();
            return () -> say(!pig.isAlive() || pig.getHealth() < before, "a pig standing in the wire: health " + before + " -> "
                    + (pig.isAlive() ? String.valueOf(pig.getHealth()) : "dead"));
        });
        hazard(level, Hall.PETROLEUM, "shut_garage", o -> {
            ((com.trtr.engine.EngineBlockEntity) level.getBlockEntity(o.offset(3, 1, 3))).electricStart();
            return () -> {
                double air = com.trtr.fluid.Atmosphere.concentration(level, o.offset(2, 2, 3), com.trtr.chem.TRTRSubstances.CARBON_MONOXIDE);
                return say(air > 0.08, "carbon monoxide in the shut room " + number(air) + " mol a block");
            };
        });
        hazard(level, Hall.LEADSILVER, "lead_fume", o -> () -> {
            double exposure = Fumes.exposure(level, o.offset(0, 0, 0), ChronicLoad.Kind.LEAD);
            double far = Fumes.exposure(level, o.offset(1, 0, -8), ChronicLoad.Kind.LEAD);
            return say(exposure > 0, "lead exposure two blocks from the pan " + number(exposure) + ", nine blocks away " + number(far));
        });
        hazard(level, Hall.PETROLEUM, "blowout", o -> {
            BlockPos head = o.offset(4, 0, 3);
            if (!(level.getBlockEntity(head) instanceof com.trtr.petroleum.OilWellBlockEntity well)) {
                return () -> "NOT TRIGGERED - no well at " + head;
            }
            well.boreBlocks(3); // through the cap into the gas sand, with nothing but water in the pit
            return () -> {
                String phase = value(level.getBlockState(head), "well").toLowerCase(java.util.Locale.ROOT);
                return say("blowing".equals(phase) || "burning".equals(phase),
                        "drilled into the gas cap on water mud; the well is now " + phase + ", mud in the pit "
                                + number(well.mudMb()) + " mB");
            };
        });
    }

    // ---- the blast furnace, tended: lit when the hazards are armed, tapped whenever iron stands in the hearth

    private static int taps;
    private static double tapped;

    private static com.trtr.ironworks.BlastFurnaceBlockEntity furnace(ServerLevel level) {
        BlockPos o = Showcase.rigOrigin(level, Hall.IRONWORKS, "blast_furnace");
        return o != null && level.getBlockEntity(o.offset(4, 0, 4)) instanceof com.trtr.ironworks.BlastFurnaceBlockEntity found ? found : null;
    }

    // ---- the firedamp gallery: a torch carried in once the gas is inside the explosive range

    private static BlockPos gallery;
    private static FakePlayer visitor;
    private static String blast = "no torch brought in yet";

    /** Every ten seconds of the run: the torch into the gallery when it is ripe, and the hand work at the steel furnaces. */
    static void work(ServerLevel level) {
        if (gallery != null) {
            // Gas is only reckoned while somebody is in the heading: a stand-in for the visitor waits in it.
            if (visitor == null) {
                visitor = new FakePlayer(level, new com.mojang.authlib.GameProfile(java.util.UUID.nameUUIDFromBytes("showcase visitor".getBytes()), "[Visitor]"));
                visitor.setGameMode(GameType.SURVIVAL);
                visitor.setPos(gallery.getX() + 1.5, gallery.getY(), gallery.getZ() - 0.5);
                level.addFreshEntity(visitor);
            }
            MineAtmosphere.spaceAt(level, gallery);
            double methane = MineAtmosphere.methaneAt(level, gallery);
            if (methane >= 0.055) {
                level.setBlock(gallery, Blocks.TORCH.defaultBlockState(), 3);
                blast = "torch brought in at " + number(methane * 100) + " % after " + (level.getGameTime() - lit) / 1200 + " minutes";
                gallery = null;
            }
        }
        steel(level);
        // Ten minutes in, the arc furnaces are switched off: the heat should drop into the chest under each.
        if (level.getGameTime() - lit >= 12000 && !arcsOff) {
            arcsOff = true;
            for (int index = 0; index < ARCS.length; index++) {
                if (level.getBlockEntity(arc(level, index, new BlockPos(4, 1, 4))) instanceof com.trtr.electric.ElectricFurnaceBlockEntity furnace) furnace.setOn(false);
            }
        }
    }

    private static final Hall[] ARCS = {Hall.ELECTRIC, Hall.CHEMWORKS};
    private static final String[] ARC_RIGS = {"arc_and_carborundum", "barium_chain"};
    private static final BlockPos[] ARC_CHESTS = {new BlockPos(4, 0, 5), new BlockPos(5, 0, 4)};
    private static boolean arcsOff;

    private static BlockPos arc(ServerLevel level, int index, BlockPos at) {
        BlockPos origin = Showcase.rigOrigin(level, ARCS[index], ARC_RIGS[index]);
        return origin == null ? BlockPos.ZERO : origin.offset(at);
    }

    // ---- the steel furnaces, worked the way their board says

    private static long lit;
    private static int balls, crucibleBars, openHearthBars;

    private static void steel(ServerLevel level) {
        BlockPos o = Showcase.rigOrigin(level, Hall.IRONWORKS, "steel_furnaces");
        if (o == null) return;
        FakePlayer player = FakePlayerFactory.getMinecraft(level);
        boolean minute = level.getGameTime() % 1200 == 0;
        if (level.getBlockEntity(o.offset(1, 0, 1)) instanceof com.trtr.ironworks.PuddlingFurnaceBlockEntity puddler) {
            if (minute) for (int n = 0; n < 4; n++) click(player, level, o.offset(1, 0, 1), new ItemStack(Items.COAL), Direction.NORTH);
            if (puddler.progress() >= 1 - 1e-6 && !puddler.bath().isEmpty()) {
                for (ItemStack ball : puddler.takeBalls()) balls += ball.getCount();
            } else {
                click(player, level, o.offset(1, 0, 1), new ItemStack(item("rabble")), Direction.NORTH);
            }
        }
        if (level.getBlockEntity(o.offset(4, 0, 1)) instanceof com.trtr.ironworks.OpenHearthBlockEntity hearth) {
            if (minute) for (int n = 0; n < 4; n++) click(player, level, o.offset(4, 0, 1), new ItemStack(item("coke")), Direction.NORTH);
            if (hearth.hot() && hearth.seconds() > 0 && hearth.carbonPercent() <= 0.4) for (ItemStack bar : hearth.tapSteel()) openHearthBars += bar.getCount();
        }
        if (level.getBlockEntity(o.offset(7, 0, 1)) instanceof com.trtr.ironworks.CrucibleSteelBlockEntity crucible) {
            if (minute) for (int n = 0; n < 4; n++) click(player, level, o.offset(7, 0, 1), new ItemStack(item("coke")), Direction.NORTH);
            if (crucible.melted()) for (ItemStack bar : crucible.takeSteel()) crucibleBars += bar.getCount();
        }
    }

    /** Once, when the hazards are armed: a torch to each steel furnace, magnesium to the thermite. */
    private static void start(ServerLevel level, FakePlayer player) {
        BlockPos o = Showcase.rigOrigin(level, Hall.IRONWORKS, "steel_furnaces");
        if (o != null) {
            for (int x : new int[] {1, 4, 7}) click(player, level, o.offset(x, 0, 1), new ItemStack(Items.TORCH), Direction.NORTH);
        }
        BlockPos pot = Showcase.rigOrigin(level, Hall.SYNTHESIS, "thermite_and_ladle");
        if (pot != null) {
            click(player, level, pot.offset(1, 1, 1), com.trtr.fluid.FluidItems.crystals(Mixture.of(293, ElectricSubstances.MAGNESIUM, 0.1)), Direction.UP);
            String ladle = level.getBlockEntity(pot.offset(1, 0, 1)) instanceof com.trtr.synthesis.LadleBlockEntity steel ? steel.status().getString() : "gone";
            operated.add("thermite_and_ladle: magnesium put to the pot, the ladle says: " + ladle);
        }
        BlockPos life = Showcase.rigOrigin(level, Hall.LIFE, "weir_wheel_and_ice");
        if (life != null) {
            player.getInventory().clearContent();
            ItemStack spun = click(player, level, life.offset(6, 0, 1), new ItemStack(item("cotton_fiber")), Direction.UP);
            operated.add("spinning wheel: one cotton fibre gives " + spun);
            player.getInventory().clearContent();
        }
        BlockPos wall = Showcase.rigOrigin(level, Hall.LIME, "shaft_kiln_and_whitewash");
        if (wall != null) {
            click(player, level, wall.offset(4, 0, 1), new ItemStack(item("limewash")), Direction.NORTH);
            operated.add("limewash on the brick wall: it is now " + id(level.getBlockState(wall.offset(4, 0, 1))));
        }
    }

    private static final List<String> operated = new ArrayList<>();

    static void light(ServerLevel level) {
        lit = level.getGameTime();
        start(level, FakePlayerFactory.getMinecraft(level));
        BlockPos o = Showcase.rigOrigin(level, Hall.IRONWORKS, "blast_furnace");
        if (o == null) return;
        FakePlayer player = FakePlayerFactory.getMinecraft(level);
        click(player, level, o.offset(4, 0, 4), new ItemStack(Items.TORCH), Direction.NORTH);
    }

    /** Once a game minute: open the tap hole when there is an ingot's worth of iron in the hearth. */
    static void tend(ServerLevel level) {
        com.trtr.ironworks.BlastFurnaceBlockEntity furnace = furnace(level);
        BlockPos o = Showcase.rigOrigin(level, Hall.IRONWORKS, "blast_furnace");
        if (furnace == null || o == null || furnace.hearthIronMol() < 20) return;
        double before = furnace.hearthIronMol();
        click(FakePlayerFactory.getMinecraft(level), level, o.offset(4, 1, 2), ItemStack.EMPTY, Direction.NORTH);
        if (furnace.hearthIronMol() < before - 1) {
            taps++;
            tapped += before - furnace.hearthIronMol();
        }
    }

    static List<String> verdicts(ServerLevel level) {
        List<String> lines = new ArrayList<>();
        for (Probe probe : PROBES) {
            String outcome;
            try {
                outcome = probe.outcome().get();
            } catch (RuntimeException error) {
                outcome = "NOT TRIGGERED - could not be read: " + error;
            }
            lines.add("HAZARD " + probe.name() + ": " + outcome);
        }
        operated.forEach(line -> lines.add("OPERATED " + line));
        for (int index = 0; index < ARCS.length; index++) {
            StringBuilder held = new StringBuilder();
            if (level.getBlockEntity(arc(level, index, ARC_CHESTS[index])) instanceof net.minecraft.world.Container chest) {
                for (int slot = 0; slot < chest.getContainerSize(); slot++) {
                    ItemStack stack = chest.getItem(slot);
                    if (!stack.isEmpty()) held.append(stack).append(" (").append(Showcase.amounts(com.trtr.component.Compositions.of(stack))).append(") ");
                }
            }
            lines.add("OPERATED " + ARC_RIGS[index] + ": arc furnace switched off after ten minutes, the chest under it holds " + (held.isEmpty() ? "nothing" : held));
        }
        BlockPos shaft = arc(level, 1, new BlockPos(14, 0, 2));
        if (level.getBlockEntity(shaft) instanceof com.trtr.lime.KilnHearthBlockEntity kiln) {
            ItemStack fired = kiln.takeOut();
            lines.add("OPERATED barium_chain: out of the shaft kiln comes " + fired + " of " + Showcase.amounts(com.trtr.component.Compositions.of(fired)) + " each");
        }
        lines.add("PLANT ironworks/steel_furnaces: lit with a torch, stirred, fed and tapped: " + balls + " balls of wrought iron, " + openHearthBars
                + " bars from the open hearth, " + crucibleBars + " bars of crucible steel");
        com.trtr.ironworks.BlastFurnaceBlockEntity furnace = furnace(level);
        BlockPos o = Showcase.rigOrigin(level, Hall.IRONWORKS, "blast_furnace");
        if (furnace != null && o != null) {
            lines.add("PLANT ironworks/blast_furnace: " + (taps > 0 ? "TAPPED" : "NOT TAPPED") + " - lit with a torch, tended once a minute: "
                    + taps + " tap(s), " + number(tapped) + " mol of iron run out; now " + furnace.status().getString()
                    + "; tuyere cell is " + id(level.getBlockState(o.offset(6, 1, 4))) + ", sand bed cell " + id(level.getBlockState(o.offset(4, 0, 1))));
        }
        return lines;
    }

    private ShowcaseHazards() {}
}
