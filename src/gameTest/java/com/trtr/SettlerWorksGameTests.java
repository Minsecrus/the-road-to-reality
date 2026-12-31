package com.trtr;

import static com.trtr.SettlerGameTests.CENTER;
import static com.trtr.SettlerGameTests.assign;
import static com.trtr.SettlerGameTests.civ;
import static com.trtr.SettlerGameTests.finish;
import static com.trtr.SettlerGameTests.floor;
import static com.trtr.SettlerGameTests.player;
import static com.trtr.SettlerGameTests.settlement;
import static com.trtr.SettlerGameTests.settler;
import static com.trtr.SettlerGameTests.stock;
import static com.trtr.SettlerGameTests.stored;
import static com.trtr.SettlerGameTests.work;

import com.trtr.chem.TRTRSubstances;
import com.trtr.fluid.Atmosphere;
import com.trtr.forge.ForgeAnvilBlockEntity;
import com.trtr.forge.ForgeHearthBlockEntity;
import com.trtr.forge.ForgeModule;
import com.trtr.forge.ToolKind;
import com.trtr.forge.Workpieces;
import com.trtr.life.LifeModule;
import com.trtr.mineworks.MineBlockEntities;
import com.trtr.mineworks.MineWorksModule;
import com.trtr.process.ForgeHeat;
import com.trtr.process.Forging;
import com.trtr.process.RoadRules;
import com.trtr.rockbreak.RockBreakModule;
import com.trtr.rockbreak.RoofCollapse;
import com.trtr.settler.BlueprintItem;
import com.trtr.settler.CarterJob;
import com.trtr.settler.FlagBlock;
import com.trtr.settler.Mastery;
import com.trtr.settler.MinerJob;
import com.trtr.settler.Professions;
import com.trtr.settler.RouteFlagBlock;
import com.trtr.settler.Settlement;
import com.trtr.settler.SettlerEntity;
import com.trtr.settler.SettlerModule;
import com.trtr.settler.SmithJob;
import com.trtr.settler.WorkOrderItem;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BarrelBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/**
 * 移民模块里要动土、动火、跑腿的几个职业（docs/021 职业表）：矿工、石匠、锻工、车夫、船工。
 * 搭法同 {@link SettlerGameTests}；工作循环用 {@code workStep()} 推进。
 */
@GameTestHolder(TRTR.MODID)
@PrefixGameTestTemplate(false)
public class SettlerWorksGameTests {
    private static BlockState flag(net.minecraft.world.level.block.Block block, Direction facing) {
        return block.defaultBlockState().setValue(FlagBlock.FACING, facing);
    }

    @GameTest(template = "empty")
    public static void minerDrivesAHeadingShovelsRubbleAndTimbersABadRoof(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        floor(helper, Blocks.DIRT);
        FakePlayer owner = player(helper, "miner-owner");
        Settlement settlement = settlement(helper, owner);
        civ(helper, 2);
        level.getGameRules().getRule(RockBreakModule.roofCollapseRule()).set(true, level.getServer());
        // A heading east from the flag into soft rock, under a roof of the same weak rock over the whole chamber.
        BlockPos flagPos = new BlockPos(1, 2, 4);
        helper.setBlock(flagPos, flag(SettlerModule.MINE_FLAG.get(), Direction.EAST));
        for (int x = 2; x <= 5; x++) {
            for (int z = 3; z <= 5; z++) {
                for (int y = 2; y <= 3; y++) helper.setBlock(new BlockPos(x, y, z), TRTRBlocks.SOFT_ROCK.get());
            }
        }
        for (int x = 0; x < 9; x++) {
            for (int z = 0; z < 9; z++) helper.setBlock(new BlockPos(x, 4, z), TRTRBlocks.SOFT_ROCK.get());
        }
        BlockPos barrowPos = new BlockPos(1, 3, 4); // parked right at the face, beside the first block to come down
        helper.setBlock(barrowPos, MineWorksModule.WHEELBARROW.get());

        SettlerEntity miner = settler(helper, settlement);
        helper.assertTrue(assign(helper, owner, miner, flagPos) != null, "The owner has never mined: no miners");
        BlockPos spot = new BlockPos(7, 2, 7);
        helper.setBlock(spot, Blocks.STONE);
        helper.assertTrue(owner.gameMode.destroyBlock(helper.absolutePos(spot)), "The owner breaks rock himself");
        helper.assertTrue(assign(helper, owner, miner, flagPos) == null && miner.profession() == Professions.MINER, "Now he can train a miner");

        helper.assertTrue(!miner.workStep(), "He brings no tools of his own: no pick and no hammer in the store, no digging");
        stock(helper, new ItemStack(RockBreakModule.TIMBER_PROP_ITEM.get(), 6), new ItemStack(TRTRItems.STONE_HAMMER.get()),
                new ItemStack(TRTRItems.STONE_HAMMER.get()));
        work(helper, miner);
        // The whole heading is out. A prop carries the roof block over it and that block's four neighbours, so inside
        // the rock he timbers every other slice (one and three); the fourth, next to the open chamber, needs its own.
        for (int x = 2; x <= 5; x++) {
            for (int y = 2; y <= 3; y++) {
                if (x != 3) {
                    helper.assertBlockPresent(RockBreakModule.TIMBER_PROP.get(), new BlockPos(x, y, 4));
                } else {
                    helper.assertBlockPresent(Blocks.AIR, new BlockPos(x, y, 4));
                }
                helper.assertBlockPresent(Blocks.AIR, new BlockPos(x, y, 3));
                helper.assertBlockPresent(Blocks.AIR, new BlockPos(x, y, 5));
            }
        }
        for (int x = 2; x <= 5; x++) {
            for (int z = 3; z <= 5; z++) {
                helper.assertTrue(!RoofCollapse.isUnstable(level, helper.absolutePos(new BlockPos(x, 4, z))),
                        "The props carry the roof over the heading at " + x + "," + z);
            }
        }
        helper.assertTrue(RoofCollapse.isUnstable(level, helper.absolutePos(new BlockPos(6, 4, 5))),
                "Beyond the last prop the roof hangs unsupported, and with no timber left he goes no further");
        helper.assertTrue(stored(helper, RockBreakModule.TIMBER_PROP_ITEM.get()) == 0, "All six props are in the roof");
        var barrow = (MineBlockEntities.WheelbarrowBlockEntity) helper.getBlockEntity(barrowPos);
        int inBarrow = barrow.container().countItem(TRTRItems.LOOSE_STONE.get());
        int inStore = stored(helper, TRTRItems.LOOSE_STONE.get());
        helper.assertTrue(inBarrow == 8, "The block beside the barrow was shovelled straight into it: " + inBarrow);
        helper.assertTrue(inBarrow + inStore == 24 * 8 && miner.carriedCount() == 0,
                "Twenty-four blocks of rock, eight shovelfuls each, nothing lost: " + inBarrow + " + " + inStore);
        level.getGameRules().getRule(RockBreakModule.roofCollapseRule()).set(true, level.getServer());
        finish(helper, settlement);
    }

    @GameTest(template = "empty")
    public static void minerWillNotEnterBadAir(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        floor(helper, Blocks.DIRT);
        FakePlayer owner = player(helper, "gas-owner");
        Settlement settlement = settlement(helper, owner);
        civ(helper, 2);
        // A closed stone cell around the flag: the end of a blind heading.
        BlockPos flagPos = new BlockPos(5, 2, 5);
        for (BlockPos pos : BlockPos.betweenClosed(flagPos.offset(-1, -1, -1), flagPos.offset(1, 2, 1))) {
            boolean inside = pos.getX() == flagPos.getX() && pos.getZ() == flagPos.getZ() && pos.getY() >= flagPos.getY() && pos.getY() <= flagPos.getY() + 1;
            helper.setBlock(pos, inside ? Blocks.AIR : Blocks.STONE);
        }
        helper.setBlock(flagPos, flag(SettlerModule.MINE_FLAG.get(), Direction.EAST));
        Mastery.grant(level, owner.getUUID(), Professions.MINER.id());
        SettlerEntity miner = settler(helper, settlement);
        helper.assertTrue(assign(helper, owner, miner, flagPos) == null, "A miner");
        BlockPos head = helper.absolutePos(flagPos.above());
        helper.assertTrue(!MinerJob.badAir(level, head), "Clean air to begin with");
        Atmosphere.release(level, head, TRTRSubstances.CARBON_MONOXIDE, 1.0);
        helper.assertTrue(MinerJob.badAir(level, head), "Carbon monoxide in the heading: "
                + Atmosphere.concentration(level, head, TRTRSubstances.CARBON_MONOXIDE));
        helper.assertTrue(!miner.workStep(), "He refuses to go in");
        helper.assertBlockPresent(Blocks.STONE, flagPos.east());
        Atmosphere.clear(level);
        stock(helper, new ItemStack(TRTRItems.STONE_HAMMER.get()));
        helper.assertTrue(miner.workStep() && miner.workStep(), "With the air cleared he takes a hammer and starts on the face");
        helper.assertBlockPresent(RockBreakModule.RUBBLE.get(), flagPos.east().above());
        finish(helper, settlement);
    }

    @GameTest(template = "empty")
    public static void settlersObeyMineAirAndFallingRockAndTheSameGearProtectsThem(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        FakePlayer owner = player(helper, "hazard-owner");
        // A sealed heading in solid stone, four torches burning the air out of it (the mine works' own scene).
        for (BlockPos pos : BlockPos.betweenClosed(new BlockPos(1, 0, 1), new BlockPos(7, 3, 5))) {
            boolean wall = pos.getX() == 1 || pos.getX() == 7 || pos.getY() == 0 || pos.getY() == 3 || pos.getZ() == 1 || pos.getZ() == 5;
            helper.setBlock(pos, wall ? Blocks.STONE : Blocks.AIR);
        }
        java.util.List<BlockPos> torches = java.util.List.of(new BlockPos(2, 1, 2), new BlockPos(6, 1, 2), new BlockPos(2, 1, 4), new BlockPos(6, 1, 4));
        for (BlockPos torch : torches) helper.setBlock(torch, Blocks.TORCH);
        Settlement settlement = settlement(helper, owner);
        civ(helper, 2);
        BlockPos inside = helper.absolutePos(new BlockPos(4, 1, 3));
        var space = com.trtr.mineworks.MineAtmosphere.spaceAt(level, inside);
        helper.assertTrue(space != null && !MinerJob.badAir(level, inside), "A sealed heading with fresh air");
        for (int second = 0; second < 4000 && torches.stream().anyMatch(torch -> helper.getBlockState(torch).is(Blocks.TORCH)); second++) {
            space.step();
        }
        double oxygen = com.trtr.mineworks.MineAtmosphere.oxygenAt(level, inside);
        helper.assertTrue(oxygen < com.trtr.process.MineAir.DIM_OXYGEN && oxygen >= com.trtr.process.MineAir.OUT_OXYGEN,
                "The torches have burnt the air down until they went out: " + oxygen);
        helper.assertTrue(MinerJob.badAir(level, inside), "A miner would not go in here");
        SettlerEntity dazed = settler(helper, settlement);
        dazed.setPos(inside.getX() + 0.5, inside.getY(), inside.getZ() + 0.5);
        float health = dazed.getHealth();
        // The gas rule is server-wide and other tests switch it: this one needs it on.
        level.getGameRules().getRule(com.trtr.fluid.FluidModule.RULE_GAS_HAZARDS).set(true, level.getServer());
        // Torches starved of air also make carbon monoxide; how much is left where he stands varies with how they died.
        double monoxide = com.trtr.fluid.Atmosphere.concentration(level, BlockPos.containing(dazed.getEyePosition()),
                com.trtr.chem.TRTRSubstances.CARBON_MONOXIDE);
        boolean poisonous = monoxide >= com.trtr.process.GasRules.Hazard.CARBON_MONOXIDE.harm();
        dazed.hazardSecond(level);
        helper.assertTrue(dazed.hasEffect(net.minecraft.world.effect.MobEffects.MOVEMENT_SLOWDOWN),
                "A settler who is in it anyway is dazed and slow, as a player is (oxygen " + oxygen + ")");
        helper.assertTrue((dazed.getHealth() < health) == poisonous,
                "Thin air alone does not choke him yet; the monoxide in it harms him exactly when it would a player: CO " + monoxide
                + ", health " + dazed.getHealth() + " of " + health);

        // Falling rock: four points on a bare head, two under a straw hat (the life module's table).
        SettlerEntity bare = settler(helper, settlement);
        SettlerEntity hatted = settler(helper, settlement);
        owner.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(LifeModule.STRAW_HAT.get()));
        hatted.interact(owner, InteractionHand.MAIN_HAND);
        owner.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(LifeModule.THICK_BOOTS.get()));
        hatted.interact(owner, InteractionHand.MAIN_HAND);
        helper.assertTrue(hatted.gear().contains(com.trtr.process.ProtectionRules.Gear.HAT)
                && hatted.gear().contains(com.trtr.process.ProtectionRules.Gear.BOOTS) && owner.getMainHandItem().isEmpty(), "Hat and boots on");
        bare.hurt(level.damageSources().fallingBlock(null), 4.0F);
        hatted.hurt(level.damageSources().fallingBlock(null), 4.0F);
        float lost = hatted.getMaxHealth() - hatted.getHealth();
        helper.assertTrue(bare.getHealth() == bare.getMaxHealth() - 4 && lost > 0 && lost <= 2,
                "The hat takes half the blow (and what he wears a little more): " + bare.getHealth() + " / " + hatted.getHealth());
        helper.assertTrue(bare.injuredToday() && hatted.injuredToday(), "Both are hurt at work");
        hatted.invulnerableTime = 0;
        bare.invulnerableTime = 0;
        float before = hatted.getHealth();
        helper.assertTrue(!hatted.hurt(level.damageSources().hotFloor(), 2.0F) && hatted.getHealth() == before
                && bare.hurt(level.damageSources().hotFloor(), 2.0F), "Thick boots take hot ground; bare feet do not");
        // A death at work is mourned by everyone (docs/021 hazards: -20 for all).
        bare.invulnerableTime = 0;
        bare.hurt(level.damageSources().fallingBlock(null), 100.0F);
        helper.assertTrue(!bare.isAlive() && settlement.moralePenalty() == com.trtr.process.SettlerRules.DEATH_PENALTY
                && !settlement.residents().contains(bare.getUUID()), "Killed by the fall: the settlement mourns");
        finish(helper, settlement);
    }

    private static void use(GameTestHelper helper, FakePlayer player, ItemStack held, BlockPos target, Direction face) {
        BlockPos pos = helper.absolutePos(target);
        player.setItemInHand(InteractionHand.MAIN_HAND, held);
        player.gameMode.useItemOn(player, helper.getLevel(), held, InteractionHand.MAIN_HAND,
                new BlockHitResult(Vec3.atCenterOf(pos), face, pos, false));
    }

    @GameTest(template = "empty")
    public static void masonSplitsSquaresAndBuildsTheMarkedWall(GameTestHelper helper) {
        floor(helper, Blocks.DIRT);
        FakePlayer owner = player(helper, "mason-owner");
        Settlement settlement = settlement(helper, owner);
        civ(helper, 2);
        BlockPos flagPos = CENTER;
        BlockPos rock = new BlockPos(6, 2, 4);
        helper.setBlock(flagPos, flag(SettlerModule.QUARRY_FLAG.get(), Direction.NORTH));
        helper.setBlock(rock, Blocks.SANDSTONE);
        SettlerEntity mason = settler(helper, settlement);
        helper.assertTrue(assign(helper, owner, mason, flagPos) != null, "The owner has never squared a stone");
        owner.getInventory().add(new ItemStack(RockBreakModule.SQUARED_STONE.get()));
        Mastery.scan(helper.getLevel(), owner);
        owner.getInventory().clearContent();
        helper.assertTrue(assign(helper, owner, mason, flagPos) == null && mason.profession() == Professions.MASON, "A mason");

        stock(helper, new ItemStack(TRTRItems.STONE_HAMMER.get()));
        helper.assertTrue(work(helper, mason) >= 2, "He cracks the sandstone with the hammer, then wants a wedge");
        helper.assertBlockPresent(Blocks.SANDSTONE, rock);
        stock(helper, new ItemStack(RockBreakModule.WOODEN_WEDGE.get(), 2), com.trtr.fluid.WaterPails.fullWooden(),
                new ItemStack(RockBreakModule.COPPER_CHISEL.get()));
        work(helper, mason);
        helper.assertBlockPresent(Blocks.AIR, rock);
        helper.assertTrue(stored(helper, RockBreakModule.SQUARED_STONE.get()) == 1 && stored(helper, RockBreakModule.STONE_BLANK.get()) == 0,
                "The split-off blank is squared and delivered");
        helper.assertTrue(stored(helper, RockBreakModule.WOODEN_WEDGE.get()) == 1, "One wedge did it; the other is back in the store");

        // The wall: marked with the plan on the ground the way a player does it, four long and two high.
        ItemStack plan = new ItemStack(SettlerModule.BLUEPRINT.get());
        use(helper, owner, plan, new BlockPos(2, 1, 7), Direction.UP);
        use(helper, owner, plan, new BlockPos(5, 1, 6), Direction.UP);
        // Two corners on a diagonal now mark a rectangular enclosure: 4x2 ring, two high.
        BlueprintItem.Wall ring = plan.get(SettlerModule.WALL_PLAN.get());
        helper.assertTrue(ring.complete() && ring.cells().size() == 2 * (4 + 4), "A diagonal second mark rings the yard: " + ring.cells().size());
        // Start over and mark the straight wall.
        use(helper, owner, plan, new BlockPos(2, 1, 7), Direction.UP);
        use(helper, owner, plan, new BlockPos(5, 1, 7), Direction.UP);
        BlueprintItem.Wall wall = plan.get(SettlerModule.WALL_PLAN.get());
        helper.assertTrue(wall.complete() && wall.cells().size() == 8, "Four long, two high: " + wall.cells().size());
        owner.setItemInHand(InteractionHand.MAIN_HAND, plan);
        mason.interact(owner, InteractionHand.MAIN_HAND);
        helper.assertTrue(mason.sheet().has(SettlerModule.WALL_PLAN.get()), "He takes the plan");
        stock(helper, new ItemStack(RockBreakModule.SQUARED_STONE.get(), 6));
        work(helper, mason);
        int laid = 0;
        for (int x = 2; x <= 5; x++) {
            for (int y = 2; y <= 3; y++) {
                if (helper.getBlockState(new BlockPos(x, y, 7)).is(SettlerModule.ASHLAR.get())) laid++;
            }
        }
        helper.assertTrue(laid == 7 && helper.getBlockState(new BlockPos(2, 2, 7)).is(SettlerModule.ASHLAR.get())
                && !helper.getBlockState(new BlockPos(5, 3, 7)).is(SettlerModule.ASHLAR.get()),
                "Seven squared stones lay seven blocks, bottom course first: " + laid);
        helper.assertTrue(stored(helper, RockBreakModule.SQUARED_STONE.get()) == 0, "One stone a block");
        // No squared stone left: a brick finishes the wall, and mortar from the store points it.
        stock(helper, new ItemStack(Items.BRICKS), new ItemStack(com.trtr.lime.LimeModule.HYDRAULIC_MORTAR.get()));
        work(helper, mason);
        helper.assertBlockPresent(com.trtr.lime.LimeModule.MORTARED_BRICKS.get(), new BlockPos(5, 3, 7));
        finish(helper, settlement);
    }

    @GameTest(template = "empty")
    public static void smithForgesTheOrderAndIsBurntWithoutAnApron(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        floor(helper, Blocks.DIRT);
        FakePlayer owner = player(helper, "smith-owner");
        Settlement settlement = settlement(helper, owner);
        civ(helper, 4);
        BlockPos hearthPos = new BlockPos(4, 2, 4);
        BlockPos anvilPos = new BlockPos(6, 2, 4);
        helper.setBlock(hearthPos, ForgeModule.FORGE_HEARTH.get());
        helper.setBlock(anvilPos, ForgeModule.IRON_ANVIL.get());
        ForgeHearthBlockEntity hearth = (ForgeHearthBlockEntity) helper.getBlockEntity(hearthPos);
        ForgeAnvilBlockEntity anvil = (ForgeAnvilBlockEntity) helper.getBlockEntity(anvilPos);
        SettlerEntity smith = settler(helper, settlement);
        Item hoeHead = Workpieces.itemOf(Forging.Product.HOE_HEAD);
        helper.assertTrue(assign(helper, owner, smith, hearthPos) != null, "The owner has forged nothing yet");
        owner.getInventory().add(new ItemStack(Workpieces.itemOf(Forging.Product.KNIFE_HEAD)));
        Mastery.scan(level, owner);
        owner.getInventory().clearContent();
        helper.assertTrue(assign(helper, owner, smith, hearthPos) == null && smith.profession() == Professions.SMITH, "A smith");

        // Two bars of tool steel and two of wrought iron; a cauldron beside the hearth to quench in.
        ItemStack steel = new ItemStack(ForgeModule.WROUGHT_IRON_BAR.get(), 2);
        Workpieces.setCarbon(steel, com.trtr.process.Carburising.Profile.uniform(0.8));
        helper.setBlock(new BlockPos(4, 2, 6), Blocks.WATER_CAULDRON.defaultBlockState()
                .setValue(net.minecraft.world.level.block.LayeredCauldronBlock.LEVEL, 3));
        stock(helper, new ItemStack(ForgeModule.WROUGHT_IRON_BAR.get(), 2), steel, new ItemStack(Items.CHARCOAL, 32),
                new ItemStack(ToolKind.HAMMER.tool()), new ItemStack(ForgeModule.WOODEN_TONGS.get()));
        helper.assertTrue(!smith.workStep(), "No order, no work");
        smith.giveSheet(WorkOrderItem.of("forge/hoe_head"));

        float health = smith.getHealth();
        forge(helper, smith, hearth, anvil, hoeHead, 1);
        helper.assertTrue(stored(helper, hoeHead) == 1, "A hoe head: two bars welded, drawn, bent and finished");
        helper.assertTrue(stored(helper, stack -> stack.is(hoeHead) && Workpieces.treatment(stack).temper() == com.trtr.chem.IronProperties.Temper.BROWN) == 1,
                "Steel first for a tool, quenched in the cauldron and tempered to brown");
        helper.assertTrue(smith.getHealth() < health && smith.injuredToday(),
                "Four blows on hot iron without an apron: the sparks burnt him (" + smith.getHealth() + ")");

        // With a leather apron on (handed over like any gear) the second head costs him nothing.
        owner.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(LifeModule.LEATHER_APRON.get()));
        smith.interact(owner, InteractionHand.MAIN_HAND);
        helper.assertTrue(smith.gear().contains(com.trtr.process.ProtectionRules.Gear.APRON), "He wears the apron");
        smith.invulnerableTime = 0;
        health = smith.getHealth();
        forge(helper, smith, hearth, anvil, hoeHead, 2);
        helper.assertTrue(stored(helper, hoeHead) == 2 && smith.getHealth() == health, "The second head, and no burn");
        helper.assertTrue(stored(helper, ForgeModule.WROUGHT_IRON_BAR.get()) == 0 && smith.carried(Workpieces::isBar) == 0
                && anvil.piece().isEmpty() && hearth.isEmpty(), "Two bars a head: four bars, two heads, nothing left over");
        helper.assertTrue(smith.carried(stack -> stack.is(ToolKind.HAMMER.tool())) == 1, "He keeps his hammer");
        finish(helper, settlement);
    }

    /** Run the forge second by second until the store holds this many of the product. */
    private static void forge(GameTestHelper helper, SettlerEntity smith, ForgeHearthBlockEntity hearth, ForgeAnvilBlockEntity anvil,
            Item product, int wanted) {
        long now = helper.getLevel().getGameTime();
        for (int second = 0; second < 900 && stored(helper, product) < wanted; second++) {
            hearth.stepSecond();
            for (int step = 0; step < 20 && smith.workStep(); step++) {
                // everything he can do this second
            }
            ItemStack piece = anvil.piece();
            // The test runs inside one tick, so nothing cools by itself: a welding-hot piece waiting to be bent
            // is set to a forging heat, which is what a quarter of a minute on the anvil does.
            if (!piece.isEmpty() && Workpieces.isBar(piece) && !Workpieces.stock(piece).loose()
                    && Workpieces.zone(piece, now) == ForgeHeat.Zone.WELD
                    && SmithJob.nextStrike(Workpieces.state(piece), Forging.Product.HOE_HEAD.target()) == Forging.Strike.BEND) {
                Workpieces.setTemperature(piece, 1300, now);
            }
        }
    }

    @GameTest(template = "empty")
    public static void carpenterWorksTheBenchPatternAndHerderTendsThePen(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        floor(helper, Blocks.DIRT);
        FakePlayer owner = player(helper, "wood-owner");
        Settlement settlement = settlement(helper, owner);
        civ(helper, 4);
        BlockPos benchPos = new BlockPos(6, 2, 2);
        helper.setBlock(benchPos, com.trtr.power.PowerModule.WOODWORKING_BENCH.get());
        // the bench now needs its saw, plane and chisel (docs/013): the settlement's bench has them hanging on it
        var bench = (com.trtr.power.WoodworkingBenchBlockEntity) helper.getBlockEntity(benchPos);
        for (String tool : new String[] {"iron_saw", "hand_plane", "iron_chisel"}) {
            bench.hang(new ItemStack(net.minecraft.core.registries.BuiltInRegistries.ITEM.get(
                    net.minecraft.resources.ResourceLocation.fromNamespaceAndPath(TRTR.MODID, tool))));
        }
        Item gear = com.trtr.power.PowerModule.WOODEN_GEAR.get();
        SettlerEntity carpenter = settler(helper, settlement);
        helper.assertTrue(assign(helper, owner, carpenter, benchPos) != null, "The owner has made nothing at a bench yet");
        owner.getInventory().add(new ItemStack(gear));
        Mastery.scan(level, owner);
        owner.getInventory().clearContent();
        helper.assertTrue(assign(helper, owner, carpenter, benchPos) == null && carpenter.profession() == Professions.CARPENTER, "A carpenter");
        // The bench's pattern is his order: wooden gears, four planks and a stick each.
        stock(helper, new ItemStack(Items.OAK_PLANKS, 9), new ItemStack(Items.STICK, 3));
        work(helper, carpenter);
        helper.assertTrue(stored(helper, gear) == 2 && stored(helper, Items.OAK_PLANKS) == 1 && stored(helper, Items.STICK) == 1
                && carpenter.carriedCount() == 0, "Two gears from eight planks and two sticks; the odd plank stays: " + stored(helper, gear));

        // The herder: manure from the pen, wool off the sheep, and wheat to a pair of cows while the herd is small.
        BlockPos penPos = new BlockPos(4, 2, 6);
        helper.setBlock(penPos, LifeModule.MANURE_PEN.get());
        var pen = (com.trtr.life.LifeBlockEntities.VatBlockEntity) helper.getBlockEntity(penPos);
        var cowA = helper.spawnWithNoFreeWill(net.minecraft.world.entity.EntityType.COW, penPos.east());
        var cowB = helper.spawnWithNoFreeWill(net.minecraft.world.entity.EntityType.COW, penPos.west());
        var sheep = helper.spawnWithNoFreeWill(net.minecraft.world.entity.EntityType.SHEEP, penPos.north());
        SettlerEntity herder = settler(helper, settlement);
        helper.assertTrue(assign(helper, owner, herder, penPos) != null, "The owner has never kept animals");
        owner.getInventory().add(new ItemStack(LifeModule.MANURE.get()));
        Mastery.scan(level, owner);
        owner.getInventory().clearContent();
        helper.assertTrue(assign(helper, owner, herder, penPos) == null && herder.profession() == Professions.HERDER, "A herder");
        pen.setStart(level.getGameTime());
        pen.advance(24000);
        stock(helper, new ItemStack(Items.WHEAT, 6));
        work(helper, herder);
        helper.assertTrue(stored(helper, LifeModule.MANURE.get()) == 3, "A day of three animals: three manure, got " + stored(helper, LifeModule.MANURE.get()));
        helper.assertTrue(sheep.isSheared() && stored(helper, stack -> stack.is(net.minecraft.tags.ItemTags.WOOL)) == 1, "The sheep is shorn, its wool in the store");
        helper.assertTrue(cowA.isInLove() && cowB.isInLove() && stored(helper, Items.WHEAT) == 4 && herder.carriedCount() == 0,
                "One pair fed a day, two wheat: " + stored(helper, Items.WHEAT));
        cowA.discard();
        cowB.discard();
        sheep.discard();
        finish(helper, settlement);
    }

    @GameTest(template = "empty")
    public static void farmerManuresHungrySoilAndNobodyWorksInAnotherSettlement(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        floor(helper, Blocks.DIRT);
        FakePlayer owner = player(helper, "soil-owner");
        FakePlayer stranger = player(helper, "soil-stranger");
        Settlement settlement = settlement(helper, owner);
        civ(helper, 4);
        BlockPos flagPos = new BlockPos(4, 2, 4);
        BlockPos plot = new BlockPos(5, 1, 4);
        helper.setBlock(flagPos, SettlerModule.FIELD_FLAG.get());
        helper.setBlock(plot, Blocks.FARMLAND);
        BlockPos soilPos = helper.absolutePos(plot);
        var worn = com.trtr.life.Soils.get(level, soilPos);
        com.trtr.life.Soils.set(level, soilPos, new com.trtr.process.SoilRules.Soil(10, 10, 10, worn.ph(), worn.leach(), worn.burned(), worn.fallowSince()));
        Mastery.grant(level, owner.getUUID(), Professions.FARMER.id());
        SettlerEntity farmer = settler(helper, settlement);
        helper.assertTrue(assign(helper, owner, farmer, flagPos) == null, "A farmer");
        farmer.setWorkRadius(2);
        stock(helper, new ItemStack(LifeModule.MANURE.get(), 2), new ItemStack(LifeModule.AGRICULTURAL_LIME.get(), 2));
        work(helper, farmer);
        var fed = com.trtr.life.Soils.get(level, soilPos);
        helper.assertTrue(fed.n() > 10 && stored(helper, LifeModule.MANURE.get()) < 2, "Manure from the store went on the worn plot: N " + fed.n());
        helper.assertTrue(stored(helper, LifeModule.AGRICULTURAL_LIME.get()) == 2, "Lime changes the soil's reaction: he leaves that to the owner");
        com.trtr.life.Soils.set(level, soilPos, worn);

        // docs/021 六: a workstation or a route end inside somebody else's settlement is not his to use.
        BlockPos theirs = new BlockPos(8, 2, 8);
        Settlement other = com.trtr.settler.SettlementData.get(level).create(helper.absolutePos(theirs), stranger.getUUID(), 0);
        other.setRadius(1);
        helper.setBlock(theirs, SettlerModule.GATHER_FLAG.get());
        Mastery.grant(level, owner.getUUID(), Professions.GATHERER.id());
        SettlerEntity idle = settler(helper, settlement);
        helper.assertTrue(assign(helper, owner, idle, theirs) != null && idle.profession() == null,
                "He cannot post his settler to a flag in a stranger's settlement");
        other.authorise(owner.getUUID());
        helper.assertTrue(assign(helper, owner, idle, theirs) == null, "Once on their list he can");
        other.revoke(owner.getUUID());
        BlockPos near = new BlockPos(6, 2, 6);
        helper.setBlock(near, flag(SettlerModule.ROUTE_FLAG.get(), Direction.NORTH));
        helper.setBlock(theirs, flag(SettlerModule.ROUTE_FLAG.get(), Direction.NORTH));
        helper.assertTrue(RouteFlagBlock.link(level, owner, helper.absolutePos(near), helper.absolutePos(theirs)) != null
                && settlement.routeEnd(helper.absolutePos(near)) == null, "Nor run a route into it to empty their chests");
        com.trtr.settler.SettlementData.get(level).remove(other);
        finish(helper, settlement);
    }

    private static BarrelBlockEntity barrel(GameTestHelper helper, BlockPos pos, ItemStack... stacks) {
        helper.setBlock(pos, Blocks.BARREL);
        BarrelBlockEntity barrel = (BarrelBlockEntity) helper.getBlockEntity(pos);
        for (int i = 0; i < stacks.length; i++) barrel.setItem(i, stacks[i]);
        return barrel;
    }

    /** Plant the far flag from an item that remembers the near one: the way a player links a route. */
    private static void plant(GameTestHelper helper, FakePlayer player, BlockPos near, BlockPos far) {
        ItemStack held = new ItemStack(SettlerModule.ROUTE_FLAG_ITEM.get());
        use(helper, player, held, near, Direction.UP);
        helper.assertTrue(helper.absolutePos(near).equals(held.get(SettlerModule.ROUTE_END.get())), "The flag in hand remembers the planted one");
        BlockState state = flag(SettlerModule.ROUTE_FLAG.get(), Direction.NORTH);
        helper.setBlock(far, state);
        state.getBlock().setPlacedBy(helper.getLevel(), helper.absolutePos(far), state, player, held);
    }

    @GameTest(template = "empty")
    public static void carterHaulsAlongALinkedRouteAndRoadsShortenTheTrip(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        floor(helper, Blocks.DIRT);
        FakePlayer owner = player(helper, "carter-owner");
        FakePlayer stranger = player(helper, "carter-stranger");
        Settlement settlement = settlement(helper, owner);
        civ(helper, 4);
        BlockPos depot = new BlockPos(7, 2, 6); // by the mine: a barrel of ore
        BlockPos home = new BlockPos(2, 2, 1); // inside the reach of the storage flag
        BarrelBlockEntity barrel = barrel(helper, new BlockPos(7, 2, 7), new ItemStack(TRTRItems.MALACHITE_CHUNK.get(), 40),
                new ItemStack(TRTRItems.LOOSE_STONE.get(), 12));
        helper.setBlock(depot, flag(SettlerModule.ROUTE_FLAG.get(), Direction.NORTH));
        SettlerEntity carter = settler(helper, settlement);
        helper.assertTrue(assign(helper, owner, carter, depot) != null, "Nobody has laid out a route yet");
        plant(helper, stranger, depot, home);
        helper.assertTrue(settlement.routeEnd(helper.absolutePos(depot)) == null, "A stranger cannot link a route in this settlement");
        plant(helper, owner, depot, home);
        helper.assertTrue(helper.absolutePos(home).equals(settlement.routeEnd(helper.absolutePos(depot)))
                && helper.absolutePos(depot).equals(settlement.routeEnd(helper.absolutePos(home))), "Linked both ways");
        helper.assertTrue(assign(helper, owner, carter, depot) == null && carter.profession() == Professions.CARTER, "A carter");

        work(helper, carter);
        helper.assertTrue(barrel.isEmpty() && stored(helper, TRTRItems.MALACHITE_CHUNK.get()) == 40
                && stored(helper, TRTRItems.LOOSE_STONE.get()) == 12 && carter.carriedCount() == 0,
                "Everything at the depot is in the communal store");

        // Roads: the same trip over stone slabs takes two thirds of the time, and he walks faster on them.
        BlockPos from = helper.absolutePos(depot);
        BlockPos to = helper.absolutePos(home);
        int rough = CarterJob.tripTicks(level, from, to);
        helper.assertTrue(carter.updateRoadSpeed(level) == 1.0, "Bare earth");
        floor(helper, SettlerModule.STONE_SLAB_ROAD.get());
        int paved = CarterJob.tripTicks(level, from, to);
        helper.assertTrue(paved == RoadRules.tripTicks(Math.sqrt(from.distSqr(to)), 1.5) && paved < rough * 0.7,
                "Paved: " + paved + " ticks against " + rough);
        helper.assertTrue(carter.updateRoadSpeed(level) == 1.5, "He walks half as fast again on slabs");
        floor(helper, SettlerModule.PACKED_EARTH_ROAD.get());
        helper.assertTrue(CarterJob.tripTicks(level, from, to) > paved && CarterJob.tripTicks(level, from, to) < rough, "Packed earth lies between");
        helper.setBlock(depot, Blocks.AIR);
        helper.assertTrue(settlement.routeEnd(to) == null, "Pulling up a flag breaks the route");
        finish(helper, settlement);
    }

    @GameTest(template = "empty")
    public static void boatmanCarriesBetweenTwoDocks(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        floor(helper, Blocks.DIRT);
        FakePlayer owner = player(helper, "boat-owner");
        Settlement settlement = settlement(helper, owner);
        civ(helper, 4);
        BlockPos here = new BlockPos(7, 2, 6);
        BlockPos there = new BlockPos(1, 2, 6);
        helper.setBlock(here, flag(SettlerModule.ROUTE_FLAG.get(), Direction.NORTH));
        BarrelBlockEntity cargo = barrel(helper, new BlockPos(7, 2, 5), new ItemStack(LifeModule.SALT.get(), 20));
        BarrelBlockEntity landing = barrel(helper, new BlockPos(1, 2, 5));
        plant(helper, owner, here, there);
        SettlerEntity boatman = settler(helper, settlement);
        helper.assertTrue(assign(helper, owner, boatman, here) == null && boatman.profession() == Professions.CARTER,
                "Without docks the route goes by land");
        // A mooring post by the water at each end makes it a water route.
        for (BlockPos end : new BlockPos[] {here, there}) {
            helper.setBlock(end.south(), SettlerModule.MOORING_POST.get());
            helper.setBlock(end.south().below().below(), Blocks.DIRT);
            helper.setBlock(end.south(2).below().below(), Blocks.DIRT);
            helper.setBlock(end.south(2).below(), Blocks.WATER);
        }
        helper.assertTrue(com.trtr.settler.Facilities.isDock(level, helper.absolutePos(here)), "A post at the water's edge is a dock");
        helper.assertTrue(assign(helper, owner, boatman, here) == null && boatman.profession() == Professions.BOATMAN, "Now he is a boatman");
        helper.assertTrue(boatman.workStep(), "He loads");
        helper.assertTrue(cargo.isEmpty() && boatman.carriedCount() == 20, "The cargo is aboard");
        helper.assertTrue(boatman.workStep(), "He crosses and unloads");
        helper.assertTrue(landing.countItem(LifeModule.SALT.get()) == 20 && boatman.blockPosition().distManhattan(helper.absolutePos(there)) <= 1,
                "Man and cargo are at the far dock");
        helper.assertTrue(boatman.workStep() && boatman.blockPosition().distManhattan(helper.absolutePos(here)) <= 1 && !boatman.workStep(),
                "The empty boat comes back and waits for the next load");
        double distance = Math.sqrt(helper.absolutePos(here).distSqr(helper.absolutePos(there)));
        helper.assertTrue(RoadRules.boatTicks(distance) < RoadRules.tripTicks(distance, 1.5), "Water beats even a paved road");

        // A barge moored by the near dock, and a channel two blocks wide between the docks: twenty stacks go in one trip.
        for (int x = 0; x < 9; x++) {
            for (int z = 3; z <= 4; z++) {
                helper.setBlock(new BlockPos(x, 0, z), Blocks.DIRT);
                helper.setBlock(new BlockPos(x, 1, z), Blocks.WATER);
            }
        }
        var barge = new com.trtr.barge.BargeEntity(com.trtr.barge.BargeModule.BARGE.get(), level);
        Vec3 berth = helper.absoluteVec(new Vec3(7, 1.55, 4));
        barge.moveTo(berth.x, berth.y, berth.z, 90, 0);
        level.addFreshEntity(barge);
        barge.tick();
        landing.clearContent();
        for (int slot = 0; slot < 20; slot++) cargo.setItem(slot, new ItemStack(Items.COBBLESTONE, 64));
        work(helper, boatman);
        helper.assertTrue(cargo.isEmpty() && landing.countItem(Items.COBBLESTONE) == 20 * 64 && barge.cargo().isEmpty()
                && barge.distanceToSqr(berth) < 9, "One trip there and back with the barge: " + helper.relativeVec(barge.position()));
        barge.discard();
        finish(helper, settlement);
    }
}
