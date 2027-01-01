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

import com.trtr.chem.ElectricSubstances;
import com.trtr.chem.Heat;
import com.trtr.chem.Mixture;
import com.trtr.chem.Substance;
import com.trtr.chem.TRTRSubstances;
import com.trtr.component.Compositions;
import com.trtr.electric.BatteryBlockEntity;
import com.trtr.electric.CellBlockEntity;
import com.trtr.electric.ElectricEndpoint;
import com.trtr.electric.ElectricModule;
import com.trtr.electric.ElectricNetwork;
import com.trtr.fluid.FluidItems;
import com.trtr.forge.ForgeAnvilBlockEntity;
import com.trtr.forge.ForgeHearthBlockEntity;
import com.trtr.forge.ForgeModule;
import com.trtr.forge.ToolKind;
import com.trtr.forge.Workpieces;
import com.trtr.life.LifeModule;
import com.trtr.mineworks.MineBlockEntities;
import com.trtr.mineworks.MineWorksModule;
import com.trtr.process.Electrolysis;
import com.trtr.process.ForgeHeat;
import com.trtr.process.Forging;
import com.trtr.process.RoadRules;
import com.trtr.rockbreak.RockBreakModule;
import com.trtr.rockbreak.RoofCollapse;
import com.trtr.settler.FlagBlock;
import com.trtr.settler.Mastery;
import com.trtr.settler.MinerJob;
import com.trtr.settler.Professions;
import com.trtr.settler.RouteFlagBlock;
import com.trtr.settler.Settlement;
import com.trtr.settler.SettlementData;
import com.trtr.settler.Settlements;
import com.trtr.settler.SettlerEntity;
import com.trtr.settler.SettlerModule;
import com.trtr.settler.SmithJob;
import com.trtr.settler.WorkOrderItem;
import com.trtr.synthesis.SynthesisModule;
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
 * 真走路的场景（{@link SettlerWalkGameTests}）顾不到的几条：顶板支护和碎石的账、井下的空气和落石、淬火回火、船和驳船、
 * 铝电解槽、别人的聚落。工作循环用 {@code workStep()} 推进，设备用各自的 {@code stepSecond()} 推进。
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
        bare.hurt(level.damageSources().fallingBlock(null), 4.0F);
        hatted.hurt(level.damageSources().fallingBlock(null), 4.0F);
        float lost = hatted.getMaxHealth() - hatted.getHealth();
        helper.assertTrue(bare.getHealth() == bare.getMaxHealth() - 4 && lost > 0 && lost <= 2,
                "The hat takes half the blow (and what he wears a little more): " + bare.getHealth() + " / " + hatted.getHealth());
        helper.assertTrue(bare.injuredToday() && hatted.injuredToday(), "Both are hurt at work");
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
    public static void aSteelToolIsQuenchedAndTemperedAndTheSmithBurntWithoutAnApron(GameTestHelper helper) {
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

        int bars = stored(helper, ForgeModule.WROUGHT_IRON_BAR.get()) + smith.carried(Workpieces::isBar) + (Workpieces.isBar(anvil.piece()) ? Workpieces.stock(anvil.piece()).bars() : 0);
        for (ItemStack piece = hearth.isEmpty() ? ItemStack.EMPTY : hearth.take(hearth.hottestSlot()); !piece.isEmpty();
                piece = hearth.isEmpty() ? ItemStack.EMPTY : hearth.take(hearth.hottestSlot())) {
            if (Workpieces.isBar(piece)) bars += Workpieces.stock(piece).bars();
        }
        helper.assertTrue(bars == 2, "Two bars of the four went into it: " + bars + " left");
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
    public static void nobodyWorksOrLaysARouteInAnotherSettlement(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        floor(helper, Blocks.DIRT);
        FakePlayer owner = player(helper, "soil-owner");
        FakePlayer stranger = player(helper, "soil-stranger");
        Settlement settlement = settlement(helper, owner);
        civ(helper, 4);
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

    /**
     * 聚落外面的仓库旗自成一处工地仓库：公共的账看不见它，在那里干活的人只动它，家里有的才回家拿；没人认领的旧旗空手右键就归了自己。
     * 聚落长大圈了进来，它就是公共仓库。顺带：写了名字的工牌点得动空手右键有话说的工位。
     */
    @GameTest(template = "empty")
    public static void aFlagOutsideTheSettlementIsAStoreOfItsOwn(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        floor(helper, Blocks.DIRT);
        FakePlayer owner = player(helper, "site-owner");
        FakePlayer stranger = player(helper, "site-stranger");
        Settlement settlement = settlement(helper, owner);
        civ(helper, 1);
        SettlementData data = SettlementData.get(level);

        // The settlement draws in: the flag and the chest it began with are outside now. At home there is another pair.
        settlement.setRadius(2);
        BlockPos siteFlag = SettlerGameTests.STORE_FLAG, homeFlag = new BlockPos(6, 2, 5);
        BarrelBlockEntity home = barrel(helper, new BlockPos(6, 2, 6), new ItemStack(Items.BREAD, 1), new ItemStack(Items.CHARCOAL, 64));
        helper.setBlock(homeFlag, SettlerModule.STORAGE_FLAG.get());
        stock(helper, new ItemStack(Items.BREAD, 10), new ItemStack(TRTRItems.RAW_CRUCIBLE.get(), 2));

        // Whose it is: nobody's while it only stands there, the owner's once he asks.
        helper.setBlock(siteFlag, Blocks.AIR);
        helper.setBlock(siteFlag, SettlerModule.STORAGE_FLAG.get());
        use(helper, stranger, ItemStack.EMPTY, siteFlag, Direction.UP);
        helper.assertTrue(data.ofStorage(helper.absolutePos(siteFlag)) == null, "He who manages no settlement gets no store");
        use(helper, owner, ItemStack.EMPTY, siteFlag, Direction.UP);
        helper.assertTrue(data.ofStorage(helper.absolutePos(siteFlag)) == settlement && data.ofStorage(helper.absolutePos(homeFlag)) == settlement, "An old flag is taken up by asking it");
        Settlement other = Settlements.found(level, helper.absolutePos(new BlockPos(1, 2, 1)), stranger.getUUID());
        helper.assertTrue(data.ofStorage(helper.absolutePos(siteFlag)) == other && !settlement.storageFlags().contains(helper.absolutePos(siteFlag))
                && data.ofStorage(helper.absolutePos(homeFlag)) == settlement, "Founded over, it is the new settlement's alone");
        data.remove(other);
        use(helper, owner, ItemStack.EMPTY, siteFlag, Direction.UP);

        // What the settlement counts as its own.
        helper.assertTrue(settlement.store(level).count(Items.BREAD) == 1 && settlement.store(level).count(TRTRItems.RAW_CRUCIBLE.get()) == 0, "The site is not the settlement's store");
        SettlerEntity potter = settler(helper, settlement);
        long day = Settlements.day(level);
        Settlements.newDay(level, settlement, ++day);
        Settlements.newDay(level, settlement, ++day);
        helper.assertTrue(potter.hungryDays() == 1 && stored(helper, Items.BREAD) == 10, "One loaf at home is one day's food, whatever lies at the site");
        home.setItem(0, new ItemStack(Items.BREAD, 64));

        // A potter at a kiln by the site: the ware is there, the charcoal he has to bring from home, the pots he hands in there.
        BlockPos kiln = new BlockPos(2, 2, 1);
        helper.setBlock(kiln, com.trtr.TRTRBlocks.KILN.get());
        potter.assign(Professions.POTTER, helper.absolutePos(kiln));
        home.setItem(2, new ItemStack(TRTRItems.RAW_CRUCIBLE.get(), 5));
        helper.assertTrue(potter.workStep() && potter.carriedCount() == 2 && stored(helper, TRTRItems.RAW_CRUCIBLE.get()) == 0 && home.countItem(TRTRItems.RAW_CRUCIBLE.get()) == 5,
                "He takes from the site first and leaves home alone");
        helper.assertTrue(potter.workStep() && potter.workStep() && potter.carried(stack -> stack.is(Items.CHARCOAL)) > 0 && home.countItem(Items.CHARCOAL) < 64,
                "What the site has not got he brings from home");
        potter.carry(new ItemStack(Items.COBBLESTONE, 7));
        helper.assertTrue(potter.workStep() && stored(helper, Items.COBBLESTONE) == 7 && home.countItem(Items.COBBLESTONE) == 0, "He hands in at the site");

        // And a man at home has no business there while home has what he wants.
        SettlerEntity weaver = settler(helper, settlement);
        weaver.assign(Professions.GATHERER, helper.absolutePos(CENTER));
        weaver.carry(new ItemStack(Items.COBBLESTONE, 32));
        helper.setBlock(CENTER, SettlerModule.GATHER_FLAG.get());
        helper.assertTrue(weaver.workStep() && home.countItem(Items.COBBLESTONE) == 32 && stored(helper, Items.COBBLESTONE) == 7, "A man at home hands in at home");

        settlement.setRadius(4);
        helper.assertTrue(settlement.store(level).count(Items.COBBLESTONE) == 39, "A settlement that grows over a site takes it in");

        // A tag with a name on it reaches a post that has something to say to an empty hand.
        BlockPos clock = new BlockPos(7, 2, 2);
        helper.setBlock(clock, SettlerModule.WATCHMAN_CLOCK.get());
        ItemStack tag = new ItemStack(SettlerModule.WORK_TAG.get());
        tag.set(SettlerModule.SETTLER_REF.get(), weaver.getUUID());
        use(helper, owner, tag, clock, Direction.UP);
        helper.assertTrue(weaver.profession() == Professions.WATCHMAN && !tag.has(SettlerModule.SETTLER_REF.get()), "He is posted to the clock");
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
        helper.assertTrue(boatman.workStep() && boatman.carriedCount() == 20, "He crosses");
        helper.assertTrue(boatman.workStep(), "and unloads");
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

    private static Mixture mix(Object... parts) {
        Mixture mixture = Mixture.empty(Heat.AMBIENT_K);
        for (int i = 0; i < parts.length; i += 2) {
            mixture = mixture.plus((Substance) parts[i], ((Number) parts[i + 1]).doubleValue());
        }
        return mixture;
    }

    @GameTest(template = "empty")
    public static void electricianHangsAnodesFeedsAluminaAndTapsThePot(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        floor(helper, Blocks.DIRT);
        FakePlayer owner = player(helper, "electrician-owner");
        Settlement settlement = settlement(helper, owner);
        BlockPos potPos = CENTER;
        helper.setBlock(potPos, ElectricModule.HALL_HEROULT_CELL.get());
        helper.setBlock(potPos.south(), ElectricModule.LEAD_ACID_BATTERY.get());
        CellBlockEntity pot = (CellBlockEntity) helper.getBlockEntity(potPos);
        BatteryBlockEntity battery = (BatteryBlockEntity) helper.getBlockEntity(potPos.south());
        battery.fill();
        battery.setStoredJoules(com.trtr.process.ElectricSources.LEAD_ACID_JOULES);
        for (BlockPos pos : new BlockPos[] {potPos, potPos.south()}) {
            ElectricEndpoint endpoint = (ElectricEndpoint) helper.getBlockEntity(pos);
            endpoint.ensureElectricJoined();
            endpoint.refreshElectricLinks();
        }
        helper.assertTrue(pot.charge(mix(ElectricSubstances.CRYOLITE, 10, ElectricSubstances.ALUMINA, 6)), "The owner makes up the bath");

        SettlerEntity electrician = settler(helper, settlement);
        civ(helper, 7);
        helper.assertTrue(assign(helper, owner, electrician, potPos) != null, "No cell has made anything yet: no electricians");
        civ(helper, 8);
        helper.assertTrue(assign(helper, owner, electrician, potPos) == null && electrician.profession() == Professions.ELECTRICIAN, "An electrician");

        ItemStack alumina = FluidItems.crystals(mix(ElectricSubstances.ALUMINA, 3));
        alumina.setCount(2);
        stock(helper, new ItemStack(SynthesisModule.CARBON_ANODE.get(), 2), new ItemStack(Items.CHARCOAL, 4), alumina);
        work(helper, electrician);
        double anode = pot.anode().amountOf(TRTRSubstances.CARBON);
        helper.assertTrue(anode >= 15 && pot.ready() && stored(helper, SynthesisModule.CARBON_ANODE.get()) == 1 && stored(helper, Items.CHARCOAL) == 4,
                "He hangs one anode block, not the charcoal: " + anode);
        helper.assertTrue(stored(helper, stack -> stack.is(alumina.getItem())) == 2, "No alumina while the pot is content");

        for (int second = 0; second < 200 && pot.temperature() < 1230; second++) {
            helper.assertTrue(ElectricNetwork.settle(level, helper.absolutePos(potPos)) != null, "The pot is on the grid");
        }
        helper.assertTrue(pot.temperature() >= 1230, "Its own current melts the bath: " + pot.temperature());
        double faraday = Electrolysis.COULOMBS_PER_MOL;
        for (int second = 0; second < 40 && !pot.anodeEffect(); second++) pot.electrolyse(3 * faraday, 1);
        helper.assertTrue(pot.anodeEffect(), "Unfed, the pot starves into anode effect");
        double starved = pot.deposit().amountOf(ElectricSubstances.ALUMINUM);
        work(helper, electrician);
        helper.assertTrue(stored(helper, stack -> stack.is(alumina.getItem())) == 1, "He breaks the crust and feeds one measure of alumina");
        // The metal already made is tapped in the same visit: more than ten mol had collected.
        ItemStack metal = ItemStack.EMPTY;
        var chest = SettlerGameTests.chest(helper);
        for (int slot = 0; slot < chest.getContainerSize(); slot++) {
            if (chest.getItem(slot).is(ElectricModule.METAL_BUTTON.get())) metal = chest.getItem(slot);
        }
        helper.assertTrue(starved >= 10 && Math.abs(Compositions.of(metal).amountOf(ElectricSubstances.ALUMINUM) - starved) < 0.01
                && pot.deposit().isEmpty(), "Tapped aluminium is in the store: " + starved + " mol, got "
                + Compositions.of(metal).amountOf(ElectricSubstances.ALUMINUM));
        pot.electrolyse(3 * faraday, 1);
        helper.assertTrue(!pot.anodeEffect() && pot.deposit().amountOf(ElectricSubstances.ALUMINUM) > 0.99, "Fed again, it makes metal again");
        helper.assertTrue(!electrician.workStep() && electrician.carriedCount() == 0, "And he stands by");
        finish(helper, settlement);
    }
}
