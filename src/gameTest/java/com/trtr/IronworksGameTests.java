package com.trtr;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import com.mojang.authlib.GameProfile;
import com.trtr.chem.IronProperties;
import com.trtr.chem.IronworksChemistry;
import com.trtr.chem.Mixture;
import com.trtr.chem.TRTRSubstances;
import com.trtr.component.Compositions;
import com.trtr.fluid.FluidModule;
import com.trtr.fluid.GasHolderBlockEntity;
import com.trtr.forge.ForgeModule;
import com.trtr.forge.Workpieces;
import com.trtr.geology.GeoOres;
import com.trtr.ironworks.BlastFurnaceBlockEntity;
import com.trtr.ironworks.BoilerBlockEntity;
import com.trtr.ironworks.ConverterBlockEntity;
import com.trtr.process.SteelTrial;
import com.trtr.scene.BathMenu;
import com.trtr.scene.BathState;
import com.trtr.ironworks.FurnacePartBlock;
import com.trtr.ironworks.HotBlastStoveBlockEntity;
import com.trtr.ironworks.IronworksModule;
import com.trtr.ironworks.OpenHearthBlockEntity;
import com.trtr.ironworks.PistonBlowerBlockEntity;
import com.trtr.ironworks.PuddlingFurnaceBlockEntity;
import com.trtr.ironworks.RollingMillBlockEntity;
import com.trtr.ironworks.SandBedBlockEntity;
import com.trtr.ironworks.SteamEngineBlockEntity;
import com.trtr.lime.LimeModule;
import com.trtr.multiblock.Cell;
import com.trtr.multiblock.MasonryTags;
import com.trtr.network.PowerSettlement;
import com.trtr.power.MachineBlock;
import com.trtr.power.MechanicalBlockEntity;
import com.trtr.power.MechanicalNetwork;
import com.trtr.power.PowerModule;
import com.trtr.power.ShaftBlock;
import com.trtr.process.BlastFurnaceRules;
import com.trtr.process.CastIron;
import com.trtr.process.CastForm;
import com.trtr.process.FurnaceFuel;
import com.trtr.process.Ores;
import com.trtr.process.Rolling;
import com.trtr.process.SteamRules;
import com.trtr.process.Steelmaking;
import com.trtr.process.geo.OreType;
import com.trtr.scene.BlastMenu;
import com.trtr.scene.BlastState;
import com.trtr.scene.BoilerMenu;
import com.trtr.scene.SceneMenu;
import com.trtr.scene.ScenePayloads;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/**
 * M4a 接线测试（docs/014 铁水与蒸汽）：焦炭、鼓风炉、铸造、炼钢、轧制、蒸汽、机床。数值规则由 JUnit 覆盖
 * （IronworksRulesTest）。炉子都在测试里用方块现砌；炉窑用 stepSecond 推进，机械负载用 settled 喂一秒的功率，
 * 蒸汽机那一条用真实的机械网络结算。服务器自己的每秒结算可能多推一步，累计量的断言都留了余地。
 */
@GameTestHolder(TRTR.MODID)
@PrefixGameTestTemplate(false)
public class IronworksGameTests {
    private static final BlockPos CORE = new BlockPos(4, 1, 4);
    private static final PowerSettlement.Result FULL = PowerSettlement.Result.turning(1);

    private static FakePlayer player(GameTestHelper helper) {
        FakePlayer player = new FakePlayer(helper.getLevel(), new GameProfile(UUID.randomUUID(), "ironworks-test"));
        player.setGameMode(GameType.SURVIVAL);
        player.getInventory().selected = 8;
        Vec3 origin = Vec3.atCenterOf(helper.absolutePos(new BlockPos(4, 1, 0)));
        player.setPos(origin.x, origin.y, origin.z);
        return player;
    }

    private static void use(GameTestHelper helper, FakePlayer player, ItemStack held, BlockPos relative) {
        player.setItemInHand(InteractionHand.MAIN_HAND, held);
        BlockPos pos = helper.absolutePos(relative);
        BlockHitResult hit = new BlockHitResult(Vec3.atCenterOf(pos), Direction.NORTH, pos, false);
        BlockState state = helper.getBlockState(relative);
        var result = state.useItemOn(held, helper.getLevel(), player, InteractionHand.MAIN_HAND, hit);
        if (result == net.minecraft.world.ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION) {
            state.useWithoutItem(helper.getLevel(), player, hit);
        }
    }

    /** Sneaking with an empty hand: what a furnace with a screen gives out without opening it. */
    private static void take(GameTestHelper helper, FakePlayer player, BlockPos relative) {
        player.setShiftKeyDown(true);
        use(helper, player, ItemStack.EMPTY, relative);
        player.setShiftKeyDown(false);
    }

    private static int count(FakePlayer player, Item item) {
        int total = 0;
        for (int slot = 0; slot < player.getInventory().getContainerSize(); slot++) {
            ItemStack stack = player.getInventory().getItem(slot);
            if (stack.is(item)) total += stack.getCount();
        }
        return total;
    }

    private static ItemStack find(FakePlayer player, Item item) {
        for (int slot = 0; slot < player.getInventory().getContainerSize(); slot++) {
            if (player.getInventory().getItem(slot).is(item)) return player.getInventory().getItem(slot);
        }
        return ItemStack.EMPTY;
    }

    private static List<ItemStack> dropped(GameTestHelper helper, Item item) {
        List<ItemStack> stacks = new ArrayList<>();
        AABB area = AABB.encapsulatingFullBlocks(helper.absolutePos(BlockPos.ZERO), helper.absolutePos(new BlockPos(8, 12, 8)));
        for (ItemEntity entity : helper.getLevel().getEntitiesOfClass(ItemEntity.class, area)) {
            if (entity.getItem().is(item)) stacks.add(entity.getItem());
        }
        return stacks;
    }

    private static int total(List<ItemStack> stacks) {
        return stacks.stream().mapToInt(ItemStack::getCount).sum();
    }

    @SuppressWarnings("unchecked")
    private static <T> T place(GameTestHelper helper, BlockPos pos, BlockState state) {
        helper.setBlock(pos, state);
        Object entity = helper.getBlockEntity(pos);
        if (entity instanceof MechanicalBlockEntity mechanical) {
            mechanical.ensureJoined();
        }
        return (T) entity;
    }

    private static BlockState facing(Block block, Direction facing) {
        return block.defaultBlockState().setValue(MachineBlock.FACING, facing);
    }

    private static BlockState firebrick() {
        return LimeModule.MORTARED_REFRACTORY_BRICKS.get().defaultBlockState().setValue(MasonryTags.CURED, true);
    }

    /** A closed one-block chamber above core, with a chimney of the given height on its roof. */
    private static void chamber(GameTestHelper helper, BlockPos core, BlockState wall, int chimney) {
        BlockPos cavity = core.above();
        for (Direction side : Direction.Plane.HORIZONTAL) helper.setBlock(cavity.relative(side), wall);
        helper.setBlock(cavity.above(), wall);
        for (int i = 1; i <= chimney; i++) helper.setBlock(cavity.above(1 + i), LimeModule.REFRACTORY_BRICKS.get());
    }

    /**
     * The furnaces here stand taller than the test template, and the runner only clears the template's own box:
     * whatever a test builds above it has to be taken down again, or it is still there for the next test on this spot.
     */
    private static void clearAbove(GameTestHelper helper) {
        for (BlockPos pos : BlockPos.betweenClosed(new BlockPos(0, 5, 0), new BlockPos(8, 15, 8))) {
            if (!helper.getBlockState(pos).isAir()) helper.setBlock(pos, Blocks.AIR);
        }
    }

    // ---- blast furnace

    private static final BlockPos TUYERE = CORE.offset(2, 1, 0);
    private static final BlockPos TAP = CORE.offset(0, 1, -2);
    private static final BlockPos NOTCH = CORE.offset(-2, 1, 0);
    private static final int SHAFT = 7;
    private static final BlockPos BELL = CORE.above(SHAFT + 1);

    /** A 3×3 shaft seven high on a firebrick floor, with tuyere, tap hole, slag notch and bell. */
    private static BlastFurnaceBlockEntity blastFurnace(GameTestHelper helper) {
        BlockState brick = firebrick();
        for (int dx = -1; dx <= 1; dx++) {
            for (int dz = -1; dz <= 1; dz++) helper.setBlock(CORE.offset(dx, 0, dz), brick);
        }
        helper.setBlock(CORE, IronworksModule.BLAST_FURNACE_HEARTH.get());
        for (int y = 1; y <= SHAFT; y++) {
            for (int a = -1; a <= 1; a++) {
                helper.setBlock(CORE.offset(a, y, -2), brick);
                helper.setBlock(CORE.offset(a, y, 2), brick);
                helper.setBlock(CORE.offset(-2, y, a), brick);
                helper.setBlock(CORE.offset(2, y, a), brick);
            }
        }
        helper.setBlock(TUYERE, IronworksModule.BLAST_TUYERE.get().defaultBlockState().setValue(FurnacePartBlock.FACING, Direction.EAST));
        helper.setBlock(TAP, IronworksModule.IRON_TAP_HOLE.get().defaultBlockState().setValue(FurnacePartBlock.FACING, Direction.NORTH));
        helper.setBlock(NOTCH, IronworksModule.SLAG_NOTCH.get().defaultBlockState().setValue(FurnacePartBlock.FACING, Direction.WEST));
        helper.setBlock(BELL, IronworksModule.CHARGING_BELL.get());
        return helper.getBlockEntity(CORE);
    }

    /** The bed: coke alone, to heat the hearth before the first ore comes down. */
    static void bed(GameTestHelper helper, FakePlayer player, BlockPos bell) {
        use(helper, player, new ItemStack(IronworksModule.COKE.get(), 24), bell);
    }

    /** Blows until the hearth is hot enough to make iron; how many seconds that took. */
    static int blowIn(BlastFurnaceBlockEntity furnace) {
        int seconds = 0;
        for (; seconds < 900 && !furnace.blownIn(); seconds++) {
            furnace.blast(1, 293);
            furnace.stepSecond();
        }
        return seconds;
    }

    /** One round at the bell: an ore, twelve coke, a limestone. */
    private static void chargeRound(GameTestHelper helper, FakePlayer player) {
        use(helper, player, GeoOres.chunk(OreType.HEMATITE, Ores.Grade.MEDIUM), BELL);
        use(helper, player, new ItemStack(IronworksModule.COKE.get(), 12), BELL);
        use(helper, player, new ItemStack(LimeModule.LIMESTONE_ITEM.get()), BELL);
        helper.assertTrue(player.getMainHandItem().isEmpty(), "The round goes down the bell");
    }

    private static double ironInSystem(BlastFurnaceBlockEntity furnace) {
        double iron = IronProperties.ironMol(furnace.hearthIron()) + furnace.hearthSlag().amountOf(IronworksChemistry.WUSTITE);
        for (BlastFurnaceRules.Burden layer : furnace.column()) iron += BlastFurnaceRules.ironMol(layer.all()) + layer.coke().amountOf(TRTRSubstances.TROILITE);
        return iron;
    }

    @GameTest(template = "empty", timeoutTicks = 600)
    public static void smallBlastFurnaceIsChargedBlownAndTapped(GameTestHelper helper) {
        clearAbove(helper);
        BlastFurnaceBlockEntity furnace = blastFurnace(helper);
        helper.assertTrue(furnace.ready() && furnace.height() == SHAFT, "A 3x3x7 mortared firebrick shaft: " + furnace.scan().failure());
        helper.assertTrue(furnace.tuyereCount() == 1 && furnace.hasBell(), "Tuyere and bell are found");
        helper.assertTrue(BlastFurnaceBlockEntity.owning(helper.getLevel(), helper.absolutePos(TAP)) == furnace, "Parts know their furnace");
        FakePlayer player = player(helper);

        use(helper, player, new ItemStack(Items.TORCH), CORE);
        helper.assertTrue(!furnace.isLit(), "An empty furnace does not light");
        int rounds = 10;
        double orePerRound = BlastFurnaceRules.ironMol(Compositions.of(GeoOres.chunk(OreType.HEMATITE, Ores.Grade.MEDIUM)));
        helper.assertTrue(orePerRound > 10, "Hematite ore carries iron");
        bed(helper, player, BELL);
        for (int round = 0; round < rounds; round++) chargeRound(helper, player);
        helper.assertTrue(furnace.column().size() == rounds + 1, "The bed and each round is a layer, got " + furnace.column().size());
        use(helper, player, new ItemStack(IronworksModule.COKE.get()), CORE);
        helper.assertTrue(player.getMainHandItem().getCount() == 1, "Coke goes in at the bell, not at the hearth");
        double inCoke = furnace.column().stream().mapToDouble(layer -> layer.coke().amountOf(TRTRSubstances.TROILITE)).sum();
        double charged = rounds * orePerRound + inCoke;
        helper.assertTrue(Math.abs(ironInSystem(furnace) - charged) < 1e-6, "All the iron is in the stack");

        use(helper, player, new ItemStack(Items.TORCH), CORE);
        helper.assertTrue(furnace.isLit() && !furnace.blownIn(), "Lit, and blowing in");
        // without blast nothing happens
        for (int second = 0; second < 30; second++) furnace.stepSecond();
        helper.assertTrue(!furnace.blownIn() && furnace.hearthIronMol() == 0, "No blast, no iron");
        int blowingIn = blowIn(furnace);
        helper.assertTrue(blowingIn > 60 && blowingIn < 300 && furnace.hearthIronMol() == 0, "The hearth is hot enough to run after some minutes of blast, not " + blowingIn + " s");
        for (int second = 0; second < 240; second++) {
            furnace.blast(1, 293);
            furnace.stepSecond();
        }
        helper.assertTrue(furnace.stateKey().equals("running"), "Running, got " + furnace.stateKey());
        var result = furnace.lastResult();
        helper.assertTrue(result.basicity() >= 1.0 && result.basicity() <= 1.3, "Basicity in the window: " + result.basicity());
        helper.assertTrue(result.ingotsPerDay() > 30 && result.ingotsPerDay() < 42, "Cold blast: under 40 ingots a day, got " + result.ingotsPerDay());
        double made = furnace.hearthIronMol();
        helper.assertTrue(made > 55 && made < 95, "Four minutes of cold blast: six to nine ingots, got " + made / 10);
        helper.assertTrue(furnace.column().size() < rounds, "The burden has come down");
        helper.assertTrue(Math.abs(ironInSystem(furnace) - charged) < 1e-6, "Iron is neither made nor lost: " + ironInSystem(furnace));
        double carbon = IronProperties.carbonPercent(furnace.hearthIron());
        helper.assertTrue(carbon >= 3.5 && carbon <= 4.6, "Pig iron carbon: " + carbon);
        helper.assertTrue(furnace.hearthIron().amountOf(IronworksChemistry.PHOSPHORUS) > 0, "The phosphorus of the ore is in the iron");
        helper.assertTrue(furnace.hearthIron().amountOf(TRTRSubstances.TROILITE) > 0, "So is some sulfur from the coke");

        // tapping: no channel, then a row of beds, one with a mould, and a converter at the end
        use(helper, player, ItemStack.EMPTY, TAP);
        helper.assertTrue(Math.abs(furnace.hearthIronMol() - made) < 1e-9, "Nowhere to run: the iron stays in the hearth");
        BlockPos first = TAP.north().below();
        List<BlockPos> beds = List.of(first, first.west(), first.west(2), first.east(), first.east(2));
        for (BlockPos bed : beds) helper.setBlock(bed, IronworksModule.SAND_BED.get());
        ConverterBlockEntity converter = place(helper, first.east(3), IronworksModule.ACID_CONVERTER.get().defaultBlockState());
        use(helper, player, IronworksModule.sandMold(CastForm.GRATE), first.west(2));
        SandBedBlockEntity molded = helper.getBlockEntity(first.west(2));
        helper.assertTrue(molded.hasMold() && molded.casting() == CastForm.GRATE, "A grate mould on the last bed");
        use(helper, player, ItemStack.EMPTY, TAP);
        for (BlockPos bed : beds) {
            SandBedBlockEntity entity = helper.getBlockEntity(bed);
            helper.assertTrue(entity.filled() && Math.abs(IronProperties.ironMol(entity.metal()) - 10) < 1e-6, "Each bed takes an ingot");
        }
        double inConverter = IronProperties.ironMol(converter.bath());
        helper.assertTrue(inConverter > 0 && furnace.hearthIronMol() < 0.1, "The rest runs into the converter, but for the odds and ends of the grading: " + inConverter);
        helper.assertTrue(Math.abs(inConverter + 50 + furnace.hearthIronMol() - made) < 1e-6, "Tapped iron is all accounted for");
        double tapped = inConverter + 50;
        use(helper, player, ItemStack.EMPTY, first);
        helper.assertTrue(count(player, com.trtr.bloomery.BloomeryModule.PIG_IRON.get()) == 0, "Too hot to lift yet");

        // top gas: flared at the throat unless a gas main leads it away
        helper.assertTrue(helper.getBlockState(BELL).getValue(FurnacePartBlock.LIT), "Uncollected top gas burns at the throat");
        helper.setBlock(BELL.north(), FluidModule.GAS_PIPE.get());
        helper.setBlock(BELL.north(2), FluidModule.GAS_HOLDER.get());
        GasHolderBlockEntity holder = helper.getBlockEntity(BELL.north(2));

        // hot blast: a blower with two stoves, fed by the furnace's own top gas
        BlockPos blowerPos = TUYERE.east();
        PistonBlowerBlockEntity blower = place(helper, blowerPos, facing(IronworksModule.PISTON_BLOWER.get(), Direction.WEST));
        helper.assertTrue(blower.demandWatts() == 2000, "Cold blast takes 2 kW, got " + blower.demandWatts());
        HotBlastStoveBlockEntity north = place(helper, blowerPos.north(), IronworksModule.HOT_BLAST_STOVE.get().defaultBlockState());
        place(helper, blowerPos.south(), IronworksModule.HOT_BLAST_STOVE.get().defaultBlockState());
        helper.assertTrue(blower.stoves().size() == 2 && blower.demandWatts() == 3000, "Through the stoves it takes 3 kW");
        for (int second = 0; second < 200; second++) {
            blower.settled(FULL);
            furnace.stepSecond();
        }
        helper.assertTrue(blower.lastBlastK() > 690, "The stoves bring the blast to 700 K, got " + blower.lastBlastK());
        helper.assertTrue(north.temperature() > 600, "Chequerwork is hot");
        double monoxide = holder.gas().amountOf(TRTRSubstances.CARBON_MONOXIDE);
        helper.assertTrue(!helper.getBlockState(BELL).getValue(FurnacePartBlock.LIT) && holder.gas().totalMoles() > 39
                && monoxide > 5 && monoxide < 15, "The gas main fills the holder with top gas, about a quarter CO: " + monoxide);
        helper.assertTrue(furnace.lastResult().siliconPercent() > result.siliconPercent() + 0.3
                && furnace.lastResult().recovery() > result.recovery(), "Hot blast on a cold-blast burden: a hotter hearth, more silicon");
        helper.assertTrue(Math.abs(ironInSystem(furnace) + tapped - charged) < 1e-6, "Still no iron made or lost");

        // slag
        double slag = furnace.hearthSlag().totalMoles();
        helper.assertTrue(slag > 40, "Slag has gathered: " + slag);
        use(helper, player, ItemStack.EMPTY, NOTCH);
        helper.assertTrue(total(dropped(helper, IronworksModule.BLAST_FURNACE_SLAG.get())) == (int) Math.floor(slag / 20),
                "A piece of slag per 20 mol");

        helper.runAfterDelay(CastForm.PIG.solidifySeconds() * 20L + 5, () -> {
            use(helper, player, ItemStack.EMPTY, first);
            ItemStack pig = find(player, com.trtr.bloomery.BloomeryModule.PIG_IRON.get());
            helper.assertTrue(!pig.isEmpty() && Math.abs(IronProperties.ironMol(Compositions.of(pig)) - 10) < 1e-6, "A pig of ten mol");
            use(helper, player, ItemStack.EMPTY, first);
            helper.assertTrue(count(player, com.trtr.bloomery.BloomeryModule.PIG_IRON.get()) == 1, "One pig per bed");
            use(helper, player, ItemStack.EMPTY, first.west(2));
            helper.assertTrue(count(player, IronworksModule.FIRE_GRATE.get()) == 1 && count(player, IronworksModule.MOLDING_FLASK.get()) == 1,
                    "The grate comes out and the flask comes back");
            helper.assertTrue(!molded.hasMold(), "The mould is used up");
            furnace.blowOut();
            clearAbove(helper);
        helper.succeed();
        });
    }

    private static final com.trtr.network.ElectricSettlement.Result LIVE = new com.trtr.network.ElectricSettlement.Result(100, 100, 0, 0, 1);

    /** The solenoid against a machine, a redstone block against the solenoid; its second is given by hand like the shaft's. */
    private static com.trtr.furnacegear.SolenoidBlockEntity solenoid(GameTestHelper helper, BlockPos pos, BlockPos signal) {
        helper.setBlock(pos, com.trtr.furnacegear.FurnaceGearModule.SOLENOID.get());
        helper.setBlock(signal, Blocks.REDSTONE_BLOCK);
        return helper.getBlockEntity(pos);
    }

    /**
     * The furnace without a man at it: the skip hoist repeats the batch loaded by hand, the slag stopper and the clay gun
     * open and close by solenoid, the pig machine fills a chest, and a boiler burns the top gas instead of its coal.
     */
    @GameTest(template = "empty", timeoutTicks = 600)
    public static void blastFurnaceRunsUnattendedOnSolenoids(GameTestHelper helper) {
        clearAbove(helper);
        BlastFurnaceBlockEntity furnace = blastFurnace(helper);
        FakePlayer player = player(helper);
        // hoist against the south wall, track up to the level of the bell
        BlockPos hoistPos = CORE.south(3);
        com.trtr.furnacegear.SkipHoistBlockEntity hoist = place(helper, hoistPos,
                facing(com.trtr.furnacegear.FurnaceGearModule.SKIP_HOIST.get(), Direction.NORTH));
        BlockState track = com.trtr.furnacegear.FurnaceGearModule.SKIP_TRACK.get().defaultBlockState();
        for (int y = 1; y <= SHAFT + 1; y++) helper.setBlock(hoistPos.above(y), track);
        hoist.settled(FULL);
        helper.assertTrue(hoist.command() != null, "Nothing in the skip: it does not guess a batch");
        helper.assertTrue(!hoist.insertItem(new ItemStack(IronworksModule.COKE.get()), true), "No batch yet, so the hopper has to wait");
        use(helper, player, GeoOres.chunk(OreType.HEMATITE, Ores.Grade.MEDIUM), hoistPos);
        use(helper, player, new ItemStack(IronworksModule.COKE.get(), 12), hoistPos);
        use(helper, player, new ItemStack(LimeModule.LIMESTONE_ITEM.get()), hoistPos);
        var pull = solenoid(helper, hoistPos.east(), hoistPos.east(2));
        pull.settled(LIVE, 0, 0);
        hoist.settled(FULL);
        helper.assertTrue(furnace.column().isEmpty() && hoist.demandWatts() == 0, "A dead line pulls nothing");
        // Off the grid a dry cell does it: four from a zinc ingot, pyrolusite, sal ammoniac and charcoal, used up in the end.
        ItemStack salt = com.trtr.fluid.FluidItems.crystals(com.trtr.chem.Mixture.of(293, TRTRSubstances.byId("ammonium_chloride"), 6));
        var grid = net.minecraft.world.item.crafting.CraftingInput.of(2, 2, List.of(new ItemStack(com.trtr.leadsilver.LeadSilverModule.ZINC_INGOT.get()),
                GeoOres.chunk(OreType.PYROLUSITE, Ores.Grade.MEDIUM), salt, new ItemStack(Items.CHARCOAL)));
        ItemStack cells = helper.getLevel().getRecipeManager().getRecipeFor(net.minecraft.world.item.crafting.RecipeType.CRAFTING, grid, helper.getLevel())
                .map(recipe -> recipe.value().assemble(grid, helper.getLevel().registryAccess())).orElse(ItemStack.EMPTY);
        helper.assertTrue(cells.is(com.trtr.electric.ElectricModule.DRY_CELL.get()) && cells.getCount() == 4, "Four dry cells: " + cells);
        use(helper, player, cells.copyWithCount(1), hoistPos.east());
        pull.settled(LIVE, 0, 0);
        helper.assertTrue(hoist.demandWatts() > 0, "The cell in the solenoid sends the skip up without a wire");
        for (int second = 0; second < com.trtr.electric.DryCells.JOULES / 20 + 20; second++) com.trtr.electric.DryCells.draw(pull, 20);
        ItemStack dead = pull.cell();
        helper.assertTrue(dead.is(com.trtr.electric.ElectricModule.SPENT_DRY_CELL.get())
                && com.trtr.process.RetortRules.distillable(Compositions.of(dead)), "Run down, it is good only for the zinc retort: " + dead);
        // The bed by hand; then six batches, the first from the skip, the rest from the bins, all alike.
        bed(helper, player, BELL);
        int sent = 0;
        for (int second = 0; second < 200; second++) {
            for (ItemStack one : new ItemStack[] {GeoOres.chunk(OreType.HEMATITE, Ores.Grade.MEDIUM), new ItemStack(IronworksModule.COKE.get()),
                    new ItemStack(LimeModule.LIMESTONE_ITEM.get())}) hoist.insertItem(one, false);
            if (furnace.column().size() < 7) pull.settled(LIVE, 1, 1);
            hoist.settled(FULL);
            sent = furnace.column().size();
        }
        helper.assertTrue(sent >= 7, "Six skips went up: " + sent);
        for (BlastFurnaceRules.Burden layer : furnace.column().subList(1, sent)) {
            helper.assertTrue(Math.abs(layer.coke().totalMoles() - furnace.column().get(1).coke().totalMoles()) < 1e-6
                    && BlastFurnaceRules.ironMol(layer.ore()) > 10, "Every layer is the batch that was loaded by hand");
        }

        // a boiler on the gas main, lit with a little coal
        helper.setBlock(BELL.north(), FluidModule.GAS_PIPE.get());
        helper.setBlock(BELL.north(2), IronworksModule.COPPER_BOILER.get());
        BoilerBlockEntity boiler = helper.getBlockEntity(BELL.north(2));
        boiler.boiler().setSafetyValve(true);
        boiler.boiler().addWater(5000, true);
        for (int i = 0; i < 12; i++) boiler.boiler().addFuel(FurnaceFuel.COAL);
        boiler.boiler().ignite();
        use(helper, player, new ItemStack(Items.TORCH), CORE);
        for (int second = 0; second < 900 && !furnace.blownIn(); second++) {
            furnace.blast(1, 293);
            furnace.stepSecond();
            boiler.stepSecond();
        }
        double coal = 0, burnt = 0;
        for (int second = 0; second < 260; second++) {
            furnace.blast(1, 293);
            furnace.stepSecond();
            if (second == 5) coal = boiler.boiler().fuelJoules();
            boiler.boiler().bleed(40_000); // something draws steam
            boiler.stepSecond();
            if (second > 5) burnt += boiler.boiler().fireWatts();
        }
        double used = coal - boiler.boiler().fuelJoules();
        helper.assertTrue(burnt > 0 && used < 0.1 * burnt, "Top gas keeps the boiler hot, the coal stays: burnt " + burnt + " J, of it coal " + used);

        // slag: into the chest under the stopper
        BlockPos stopperPos = NOTCH.west();
        helper.setBlock(stopperPos.below(), Blocks.CHEST);
        com.trtr.furnacegear.SlagStopperBlockEntity stopper = place(helper, stopperPos,
                facing(com.trtr.furnacegear.FurnaceGearModule.SLAG_STOPPER.get(), Direction.EAST));
        int pieces = furnace.slagPieces();
        helper.assertTrue(pieces >= 3 && stopper.slagLevel() > 0, "Slag to run off: " + pieces);
        var open = solenoid(helper, stopperPos.above(), stopperPos.above(2));
        stopper.settled(FULL);
        open.settled(LIVE, 1, 1);
        for (int second = 0; second < 30; second++) stopper.settled(FULL);
        net.minecraft.world.level.block.entity.ChestBlockEntity slagBox = helper.getBlockEntity(stopperPos.below());
        helper.assertTrue(furnace.slagPieces() == 0 && slagBox.countItem(IronworksModule.BLAST_FURNACE_SLAG.get()) == pieces
                && stopper.demandWatts() == 0, "All the slag is in the chest and the notch is closed: " + slagBox.countItem(IronworksModule.BLAST_FURNACE_SLAG.get()));

        // iron: gun over one sand bed, the pig machine at the end of it
        BlockPos bed = TAP.north().below();
        helper.setBlock(bed, IronworksModule.SAND_BED.get());
        com.trtr.furnacegear.ClayGunBlockEntity gun = place(helper, TAP.north(),
                facing(com.trtr.furnacegear.FurnaceGearModule.CLAY_GUN.get(), Direction.SOUTH));
        use(helper, player, new ItemStack(Items.CLAY_BALL, 4), TAP.north());
        com.trtr.furnacegear.PigCasterBlockEntity caster = place(helper, bed.east(),
                facing(com.trtr.furnacegear.FurnaceGearModule.PIG_CASTER.get(), Direction.EAST));
        helper.setBlock(bed.east(2), Blocks.CHEST);
        double iron = furnace.hearthIronMol();
        helper.assertTrue(iron > 50 && gun.ironLevel() > 0, "Iron to tap: " + iron);
        gun.settled(FULL);
        caster.settled(FULL);
        helper.assertTrue(caster.accept(furnace.hearthIron()) == 0, "No water, no casting");
        helper.setBlock(bed.east().below(), Blocks.WATER);
        var fire = solenoid(helper, TAP.north().above(), TAP.north().above(2));
        fire.settled(LIVE, 1, 1);
        for (int second = 0; second < 60; second++) {
            gun.settled(FULL);
            caster.settled(FULL);
        }
        net.minecraft.world.level.block.entity.ChestBlockEntity pigs = helper.getBlockEntity(bed.east(2));
        int cast = pigs.countItem(com.trtr.bloomery.BloomeryModule.PIG_IRON.get());
        helper.assertTrue(cast == (int) Math.floor((iron - 10) / 10 + 1e-6) && furnace.hearthIronMol() < 0.1 && gun.demandWatts() == 0,
                "One pig stays in the bed, the rest are in the chest, the hole is plugged: " + cast + " of " + iron / 10);

        furnace.blowOut();
        boiler.boiler().extinguish();
        clearAbove(helper);
        helper.succeed();
    }

    // ---- puddling, crucible steel, open hearth

    @GameTest(template = "empty")
    public static void puddlingTurnsPigIntoBloomsForTheForge(GameTestHelper helper) {
        clearAbove(helper);
        helper.setBlock(CORE, IronworksModule.PUDDLING_FURNACE.get());
        chamber(helper, CORE, firebrick(), 10);
        PuddlingFurnaceBlockEntity furnace = helper.getBlockEntity(CORE);
        helper.assertTrue(furnace.structureValid(), "Closed firebrick chamber: " + furnace.scan().failure());
        helper.assertTrue(furnace.params().stackCells() == 10, "Ten blocks of chimney draw the fire, got " + furnace.params().stackCells());
        FakePlayer player = player(helper);
        use(helper, player, new ItemStack(com.trtr.bloomery.BloomeryModule.PIG_IRON.get(), 5), CORE);
        for (int i = 0; i < 4; i++) use(helper, player, player.getMainHandItem(), CORE);
        helper.assertTrue(Math.abs(furnace.ingots() - 5) < 1e-6, "Five pigs charged, got " + furnace.ingots());
        ItemStack rabble = new ItemStack(IronworksModule.RABBLE.get());
        use(helper, player, rabble, CORE);
        helper.assertTrue(rabble.getDamageValue() == 0 && furnace.progress() == 0, "A cold bath cannot be stirred");
        for (int i = 0; i < 16; i++) use(helper, player, new ItemStack(Items.COAL), CORE);
        helper.assertTrue(furnace.fuelCount() == 16, "Coal on the grate");
        use(helper, player, new ItemStack(Items.TORCH), CORE);
        for (int second = 0; second < 120; second++) furnace.stepSecond();
        helper.assertTrue(furnace.temperature() >= Steelmaking.PUDDLE_MIN_K, "Coal and a tall chimney reach puddling heat: " + furnace.temperature());
        helper.assertTrue(furnace.progress() == 0, "Hot but not stirred: nothing happens");
        int needed = (int) Steelmaking.puddleSeconds(furnace.bath());
        helper.assertTrue(needed == 450, "Ninety seconds of stirring per pig");
        for (int second = 0; second < needed / 2; second++) {
            if (furnace.fuelCount() < 8) use(helper, player, new ItemStack(Items.COAL), CORE);
            if (second % 5 == 0) use(helper, player, rabble, CORE);
            furnace.stepSecond();
        }
        helper.assertTrue(rabble.getDamageValue() > 0, "The rabble wears");
        helper.assertTrue(furnace.progress() > 0.45 && furnace.progress() < 0.56, "Half way: " + furnace.progress());
        for (int second = 0; second < needed / 2 + 5; second++) {
            if (furnace.fuelCount() < 8) use(helper, player, new ItemStack(Items.COAL), CORE);
            if (second % 5 == 0) use(helper, player, rabble, CORE);
            furnace.stepSecond();
        }
        helper.assertTrue(furnace.progress() >= 1, "Come to nature");
        take(helper, player, CORE);
        helper.assertTrue(count(player, ForgeModule.IRON_BLOOM.get()) == 2 && furnace.bath().isEmpty(), "Two balls out of five pigs");
        ItemStack ball = find(player, ForgeModule.IRON_BLOOM.get());
        Mixture iron = Compositions.of(ball);
        helper.assertTrue(Workpieces.isBloom(ball) && Math.abs(IronProperties.ironMol(iron) - 22.5) < 1e-6, "45 mol of iron in two balls");
        helper.assertTrue(Math.abs(IronProperties.carbonPercent(iron) - 0.05) < 0.01, "Wrought iron: C " + IronProperties.carbonPercent(iron));
        helper.assertTrue(Math.abs(Workpieces.slag(ball) - Steelmaking.PUDDLE_BALL_SLAG_PERCENT) < 0.1, "Slaggy, to be shingled at the forge");
        helper.assertTrue(Workpieces.temperature(ball, helper.getLevel().getGameTime()) > 1200, "It comes out at welding heat");
        helper.assertTrue(com.trtr.process.Forging.barsFrom(IronProperties.ironMol(iron)) == 2, "Each ball forges into two bars");
        take(helper, player, CORE);
        helper.assertTrue(count(player, ForgeModule.IRON_BLOOM.get()) == 2, "No second helping");
        clearAbove(helper);
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void openHearthBringsCarbonDownSlowly(GameTestHelper helper) {
        clearAbove(helper);
        helper.setBlock(CORE, IronworksModule.OPEN_HEARTH.get());
        chamber(helper, CORE, IronworksModule.SILICA_BRICKS.get().defaultBlockState(), 8);
        OpenHearthBlockEntity furnace = helper.getBlockEntity(CORE);
        helper.assertTrue(furnace.structureValid() && furnace.lining() == Cell.Lining.ACIDIC, "Silica brick, acid: " + furnace.scan().failure());
        FakePlayer player = player(helper);
        use(helper, player, new ItemStack(com.trtr.bloomery.BloomeryModule.PIG_IRON.get(), 10), CORE);
        use(helper, player, new ItemStack(ForgeModule.WROUGHT_IRON_BAR.get(), 10), CORE);
        helper.assertTrue(player.getMainHandItem().isEmpty() && Math.abs(Steelmaking.ironMol(furnace.bath()) - 200) < 1e-6, "Pig and scrap, half and half");
        double start = furnace.carbonPercent();

        // without regenerators coke does not get there
        for (int i = 0; i < 16; i++) use(helper, player, new ItemStack(IronworksModule.COKE.get()), CORE);
        use(helper, player, new ItemStack(Items.TORCH), CORE);
        for (int second = 0; second < 200; second++) furnace.stepSecond();
        helper.assertTrue(!furnace.hot() && furnace.seconds() == 0, "Coke alone stops short of 1900 K: " + furnace.temperature());

        place(helper, CORE.east(), IronworksModule.HOT_BLAST_STOVE.get().defaultBlockState());
        place(helper, CORE.west(), IronworksModule.HOT_BLAST_STOVE.get().defaultBlockState());
        helper.assertTrue(furnace.regenerators() == 2, "Two regenerators");
        for (int second = 0; second < 400; second++) {
            if (furnace.fuelCount() < 8) use(helper, player, new ItemStack(IronworksModule.COKE.get()), CORE);
            furnace.stepSecond();
        }
        helper.assertTrue(furnace.hot() && furnace.seconds() > 200, "With preheated air it does: " + furnace.temperature());
        double middle = furnace.carbonPercent();
        helper.assertTrue(middle < start - 0.5 && middle > 0.3, "Carbon comes down slowly: " + start + " -> " + middle);
        use(helper, player, new ItemStack(IronworksModule.SAMPLING_SPOON.get()), CORE);
        helper.assertTrue(player.getMainHandItem().is(IronworksModule.SAMPLING_SPOON.get()), "Sampling keeps the spoon");
        ItemStack sample = find(player, ForgeModule.IRON_SCRAP.get());
        helper.assertTrue(Math.abs(Workpieces.carbon(sample).surface() - middle) < 0.02 && Math.abs(furnace.carbonPercent() - middle) < 0.001
                && Math.abs(IronProperties.ironMol(Compositions.of(sample)) + Steelmaking.ironMol(furnace.bath()) - 200) < 0.01,
                "A piece of the same steel, taken out of the bath: C " + Workpieces.carbon(sample).surface() + " against " + middle);
        helper.assertTrue(sample.get(com.trtr.knowledge.KnowledgeModule.SAMPLED.get()).subject().equals(IronworksModule.OPEN_HEARTH.get().getDescriptionId()),
                "Marked with where and when it was taken");
        // ore hurries it along
        use(helper, player, GeoOres.chunk(OreType.HEMATITE, Ores.Grade.MEDIUM), CORE);
        double drop = 0;
        for (int second = 0; second < 200 && drop < 0.05; second++) { // the cold lump chills the bath; once that is white again the ore works all at once
            if (furnace.fuelCount() < 8) use(helper, player, new ItemStack(IronworksModule.COKE.get()), CORE);
            double was = furnace.carbonPercent();
            furnace.stepSecond();
            drop = was - furnace.carbonPercent();
        }
        helper.assertTrue(drop >= 0.05, "A lump of ore takes carbon out at once: " + drop + " at " + furnace.temperature());
        take(helper, player, CORE);
        int bars = count(player, ForgeModule.WROUGHT_IRON_BAR.get());
        helper.assertTrue(bars >= 20 && bars <= 22 && furnace.bath().isEmpty(), "Tapped as steel ingots: " + bars);
        ItemStack steel = find(player, ForgeModule.WROUGHT_IRON_BAR.get());
        helper.assertTrue(Workpieces.carbon(steel).surface() < middle, "At the carbon it was tapped at");
        clearAbove(helper);
        helper.succeed();
    }

    private static void press(ServerPlayer player, int part, int arg, ItemStack carried) {
        BathMenu menu = (BathMenu) player.containerMenu;
        menu.setCarried(carried);
        menu.act(player, new ScenePayloads.Act(menu.containerId, part, 0, false, arg, new byte[0]));
        menu.broadcastChanges();
    }

    private static int index(SteelTrial.Plan plan, SteelTrial.Stage stage) {
        for (int i = 0; i < plan.moments().size(); i++) if (plan.at(i).stage() == stage) return i;
        return -1;
    }

    /** 转炉只用界面炼一炉：说几秒到终点、倒进钢包几秒凝住，照着做都兑现；冷料拿在手上就先说会凝死。 */
    @GameTest(template = "empty")
    public static void aHeatOfSteelIsBlownAndTappedFromTheScreen(GameTestHelper helper) {
        clearAbove(helper);
        ConverterBlockEntity vessel = place(helper, CORE, IronworksModule.ACID_CONVERTER.get().defaultBlockState().setValue(com.trtr.ironworks.DeviceBlock.FACING, Direction.NORTH));
        helper.setBlock(CORE.north(), com.trtr.synthesis.SynthesisModule.STEEL_LADLE.get());
        com.trtr.synthesis.LadleBlockEntity ladle = helper.getBlockEntity(CORE.north());
        vessel.accept(Steelmaking.standardPig(600));
        ServerPlayer player = TestPlayers.survivor(helper, "steel-screen");
        player.setPos(Vec3.atBottomCenterOf(helper.absolutePos(CORE.offset(2, 0, 0))));
        vessel.useEmpty(player);
        helper.assertTrue(player.containerMenu instanceof BathMenu, "An empty hand opens the converter");
        BathMenu menu = (BathMenu) player.containerMenu;
        ItemStack pigs = new ItemStack(com.trtr.bloomery.BloomeryModule.PIG_IRON.get(), 64);
        BathState state = BathState.read(menu.bath().write());
        helper.assertTrue(state.with(pigs.copyWithCount(40)) != state && SteelTrial.plan(state.with(pigs.copyWithCount(40)).bath()).moments().getLast().stage() == SteelTrial.Stage.FROZEN,
                "Forty cold pigs held over it: it says they would freeze the heat");
        helper.assertTrue(vessel.coldIronMol() == 0 && !vessel.frozen(), "and nothing has gone in");
        press(player, BathMenu.POOL, 0, pigs.split(2));
        helper.assertTrue(Math.abs(vessel.coldIronMol() - 20) < 1e-6, "Two go in: " + vessel.coldIronMol());

        state = BathState.read(menu.bath().write());
        SteelTrial.Plan plan = SteelTrial.plan(state.bath());
        int end = index(plan, SteelTrial.Stage.DONE);
        helper.assertTrue(end > 0, "It comes to an end: " + plan.moments().getLast());
        for (int second = 0; second < end * plan.step(); second++) {
            helper.assertTrue(vessel.phase() != Steelmaking.Phase.END, "Not before it was said to: " + second);
            vessel.blow(1);
        }
        helper.assertTrue(vessel.phase() == Steelmaking.Phase.END && !vessel.frozen(), "The flame drops when it was said to");
        press(player, BathMenu.TAP, 0, ItemStack.EMPTY);
        helper.assertTrue(vessel.hasCharge(), "Not while the blast is on");
        com.trtr.process.LadleTrial.Plan after = state.ladle(plan.at(end));
        helper.runAfterDelay(31, () -> {
            press(player, BathMenu.TAP, 0, ItemStack.EMPTY);
            helper.assertTrue(!vessel.hasCharge() && ladle.molten() && Math.abs(ladle.melt().totalMoles() - after.melt()) < 1e-3 && Math.abs(ladle.temperatureK() - after.kelvin()) < 2,
                    "In the ladle as foretold: " + ladle.melt().totalMoles() + " at " + ladle.temperatureK() + ", " + after);
            int seconds = 0;
            for (; ladle.molten(); seconds++) ladle.stepSecond();
            helper.assertTrue(Math.abs(seconds - after.runs()) <= 2, "It sets when it was said to: " + seconds + ", " + after);
            player.closeContainer();
            clearAbove(helper);
            helper.succeed();
        });
    }

    /** 搅炼炉和电弧炉：还缺几块煤、搅多久、电弧烧多久，界面说的和真炼的一样。 */
    @GameTest(template = "empty")
    public static void puddlingAndTheArcAreForetoldOnTheSameScreen(GameTestHelper helper) {
        clearAbove(helper);
        helper.setBlock(CORE, IronworksModule.PUDDLING_FURNACE.get());
        chamber(helper, CORE, firebrick(), 10);
        PuddlingFurnaceBlockEntity furnace = helper.getBlockEntity(CORE);
        ServerPlayer player = TestPlayers.survivor(helper, "puddling-screen");
        player.setPos(Vec3.atBottomCenterOf(helper.absolutePos(CORE.offset(0, 0, -2))));
        player.getInventory().setItem(20, new ItemStack(Items.TORCH));
        player.getInventory().setItem(21, new ItemStack(IronworksModule.RABBLE.get()));
        helper.assertTrue(furnace.open(player), "An empty hand opens the furnace");
        BathMenu menu = (BathMenu) player.containerMenu;
        press(player, BathMenu.POOL, 0, new ItemStack(com.trtr.bloomery.BloomeryModule.PIG_IRON.get(), 2));
        helper.assertTrue(Math.abs(furnace.ingots() - 2) < 1e-6, "Two pigs: " + furnace.ingots());
        int coal = SteelTrial.missing(BathState.read(menu.bath().write()).bath(), com.trtr.process.FurnaceFuel.COAL, 0.06);
        helper.assertTrue(coal > 1 && coal < 64, "So much coal: " + coal);
        player.getInventory().setItem(9, new ItemStack(Items.COAL, 64));
        press(player, BathMenu.NEED, coal, ItemStack.EMPTY);
        menu.quickMoveStack(player, 0);
        helper.assertTrue(furnace.fuelCount() == coal, "Shift-click puts in just that: " + furnace.fuelCount());
        press(player, BathMenu.GRATE, 0, ItemStack.EMPTY);
        helper.assertTrue(furnace.isLit(), "Lit with the torch that is carried");
        SteelTrial.Plan plan = SteelTrial.plan(BathState.read(menu.bath().write()).bath());
        int seconds = 0;
        for (; furnace.progress() < 1 && seconds < 3600; seconds++) {
            if (furnace.stirringSeconds() <= 1) press(player, BathMenu.POOL, 0, ItemStack.EMPTY);
            furnace.stepSecond();
        }
        helper.assertTrue(Math.abs(seconds - plan.seconds()) <= 10, "It comes to nature when it was said to: " + seconds + ", " + plan.seconds() + ", " + furnace.progress() + " at " + furnace.temperature() + " K on " + furnace.fuelCount() + ", stirring " + furnace.stirringSeconds());
        press(player, BathMenu.TAP, 0, ItemStack.EMPTY);
        int balls = player.getInventory().countItem(ForgeModule.IRON_BLOOM.get()) + helper.getLevel().getEntitiesOfClass(ItemEntity.class, player.getBoundingBox().inflate(3),
                entity -> entity.getItem().is(ForgeModule.IRON_BLOOM.get())).size(); // bare hands let go of it
        helper.assertTrue(balls == 1 && furnace.bath().isEmpty(), "A ball of iron: " + balls);
        player.closeContainer();
        clearAbove(helper);

        com.trtr.electric.ElectricFurnaceBlockEntity arc = place(helper, CORE, com.trtr.electric.ElectricModule.ARC_FURNACE.get().defaultBlockState());
        arc.useEmpty(player);
        helper.assertTrue(player.containerMenu instanceof BathMenu, "The arc furnace has the same screen");
        menu = (BathMenu) player.containerMenu;
        press(player, BathMenu.POOL, 0, new ItemStack(com.trtr.electric.ElectricModule.GRAPHITE_ELECTRODE.get()));
        press(player, BathMenu.POOL, 0, new ItemStack(ForgeModule.WROUGHT_IRON_BAR.get(), 8));
        press(player, BathMenu.DIAL, 2100, ItemStack.EMPTY);
        press(player, BathMenu.LEVER, 0, ItemStack.EMPTY);
        helper.assertTrue(arc.on() && arc.setpoint() == 2100 && arc.furnace().contents().totalMoles() > 79, "Charged, set and switched on: " + arc.status().getString());
        arc.supply(1);
        plan = SteelTrial.plan(BathState.read(menu.bath().write()).bath());
        int melted = index(plan, SteelTrial.Stage.DONE) * plan.step();
        helper.assertTrue(melted > 0, "It melts: " + plan.moments().getLast());
        for (seconds = 0; seconds < 3600 && arc.temperature() < com.trtr.chem.AlloySteel.liquidusK(com.trtr.process.ArcBath.metal(arc.furnace().contents())); seconds++) {
            arc.supply(1);
            arc.stepSecond();
        }
        helper.assertTrue(Math.abs(seconds - melted) <= 3, "Molten when it was said to be: " + seconds + ", " + melted);
        press(player, BathMenu.TAP, 0, ItemStack.EMPTY);
        helper.assertTrue(!arc.furnace().contents().isEmpty(), "Not while the switch is closed");
        press(player, BathMenu.LEVER, 0, ItemStack.EMPTY);
        press(player, BathMenu.TAP, 0, ItemStack.EMPTY);
        helper.assertTrue(arc.furnace().contents().isEmpty(), "Tapped");
        player.closeContainer();
        clearAbove(helper);
        helper.succeed();
    }

    // ---- steam and rolling

    @GameTest(template = "empty")
    public static void wattEngineDrivesTheRollingMillAndStopsWithoutWater(GameTestHelper helper) {
        clearAbove(helper);
        BlockPos boilerPos = new BlockPos(1, 1, 4);
        BlockPos enginePos = boilerPos.east();
        BlockPos flywheelPos = enginePos.east();
        BlockPos millPos = flywheelPos.east();
        BoilerBlockEntity boiler = place(helper, boilerPos, IronworksModule.COPPER_BOILER.get().defaultBlockState());
        SteamEngineBlockEntity engine = place(helper, enginePos, facing(IronworksModule.WATT_ENGINE.get(), Direction.NORTH));
        RollingMillBlockEntity mill = place(helper, millPos, facing(IronworksModule.ROLLING_MILL.get(), Direction.NORTH));
        helper.assertTrue(engine.engine() == SteamRules.Engine.WATT && boiler.boiler().tier() == SteamRules.BoilerTier.COPPER, "Watt engine on a copper boiler");
        FakePlayer player = player(helper);

        // the mill: two rolls, hot steel, the rail pass
        use(helper, player, new ItemStack(IronworksModule.MILL_ROLL.get()), millPos);
        use(helper, player, IronworksModule.castItem(com.trtr.process.CastForm.ROLL, Steelmaking.pig(com.trtr.process.CastForm.ROLL.mol(), 3, 2, 0.5, 0)), millPos);
        helper.assertTrue(mill.rolls() == 2 && player.getMainHandItem().isEmpty(), "Two rolls fitted");
        helper.assertTrue(Math.abs(mill.rollWear()) < 1e-6, "Both are new, whatever iron they were cast of: " + mill.rollWear());
        Mixture steel = Steelmaking.steel(IronProperties.withCarbonPercent(Mixture.of(1800, TRTRSubstances.IRON, 70), 0.2)); // the seventh is the head of the ingot
        long now = helper.getLevel().getGameTime();
        ItemStack cold = IronworksModule.steelBars(steel, 293, now, 293).getFirst();
        ItemStack hot = IronworksModule.steelBars(steel, 1400, now, 293).getFirst();
        helper.assertTrue(hot.getCount() == 6, "Six bars of steel");
        mill.setProduct(Rolling.Product.RAIL);
        helper.assertTrue(mill.insert(cold.copy()) == 6 && mill.refusal() == Rolling.Refusal.TOO_COLD && mill.demandWatts() == 0, "Cold steel will not roll");
        use(helper, player, ItemStack.EMPTY, millPos);
        helper.assertTrue(count(player, ForgeModule.WROUGHT_IRON_BAR.get()) == 6, "It comes back out");
        use(helper, player, hot, millPos);
        helper.assertTrue(mill.input().getCount() == 6 && mill.demandWatts() == 2 * Rolling.WATTS, "Hot steel: two bars to a rail take 6 kW");

        // the boiler: water, coal, fittings, fire
        use(helper, player, new ItemStack(Items.WATER_BUCKET), boilerPos);
        helper.assertTrue(boiler.boiler().waterMb() == 1000 && player.getMainHandItem().is(Items.BUCKET), "A bucket of water");
        use(helper, player, new ItemStack(Items.COAL, 10), boilerPos);
        for (int i = 0; i < 9; i++) use(helper, player, player.getMainHandItem(), boilerPos);
        helper.assertTrue(Math.abs(boiler.boiler().fuelJoules() - 10 * FurnaceFuel.COAL.joules()) < 1, "Ten coal on the grate");
        use(helper, player, new ItemStack(IronworksModule.SAFETY_VALVE.get()), boilerPos);
        use(helper, player, new ItemStack(IronworksModule.PRESSURE_GAUGE.get()), boilerPos);
        use(helper, player, new ItemStack(IronworksModule.WATER_GAUGE.get()), boilerPos);
        helper.assertTrue(boiler.boiler().safetyValve() && boiler.hasPressureGauge() && boiler.hasWaterGauge(), "Valve and gauges fitted");
        use(helper, player, new ItemStack(Items.TORCH), boilerPos);
        helper.assertTrue(boiler.boiler().lit(), "Fired");

        // no flywheel yet: the engine will not run
        for (int second = 0; second < 15; second++) boiler.stepSecond();
        helper.assertTrue(boiler.boiler().gaugeAtm() > 0.3, "Steam is up: " + boiler.boiler().gaugeAtm());
        place(helper, flywheelPos, PowerModule.IRON_SHAFT.get().defaultBlockState().setValue(ShaftBlock.AXIS, Direction.Axis.X));
        MechanicalNetwork.settle(helper.getLevel(), helper.absolutePos(enginePos));
        helper.assertTrue(engine.output() == 0 && engine.stopped().equals("no_flywheel"), "A Watt engine needs a flywheel: " + engine.stopped());
        place(helper, flywheelPos, PowerModule.FLYWHEEL.get().defaultBlockState().setValue(ShaftBlock.AXIS, Direction.Axis.X));
        boiler.addWater(com.trtr.chem.Solution.water(3000));
        double fuelBefore = boiler.boiler().fuelJoules(), waterBefore = boiler.boiler().waterMb();
        double hardest = 0;
        for (int second = 0; second < 20; second++) {
            boiler.stepSecond();
            MechanicalNetwork.settle(helper.getLevel(), helper.absolutePos(enginePos));
            hardest = Math.max(hardest, engine.output());
        }
        helper.assertTrue(hardest > 2 * Rolling.WATTS && hardest < 12_000, "The engine gives what the rolls and the flywheel take: " + hardest);
        helper.assertTrue(engine.stopped().equals("running") && engine.lastResult().ratio() > 1, "With its work done the engine runs light and fast: " + engine.lastResult());
        int rails = mill.output().getCount();
        helper.assertTrue(mill.output().is(IronworksModule.STEEL_RAIL.get()) && rails >= 3, "Rails come out, got " + rails);
        helper.assertTrue(mill.input().isEmpty() && rails == 3, "Two bars a rail: three rails from six bars");
        Mixture rail = Compositions.of(mill.output());
        helper.assertTrue(Math.abs(IronProperties.ironMol(rail) - 20) < 1e-6, "Each rail holds the iron of two bars");
        helper.assertTrue(fuelBefore - boiler.boiler().fuelJoules() > 1e6, "And coal is burnt for it");
        double boiled = 20 * SteamRules.Engine.WATT.steamWatts() / com.trtr.process.Solutions.VAPORISATION_J_PER_MB;
        helper.assertTrue(boiler.boiler().waterMb() > waterBefore - 0.5 * boiled, "The condenser gives most of its water back: " + (waterBefore - boiler.boiler().waterMb()) + " of " + boiled);

        // out of water: the engine stops (and the fire is drawn before worse happens)
        var state = boiler.boiler();
        state.restore(0.5, state.steamJoules(), state.fuelJoules(), state.fireWatts(), state.scale(), state.hardWater(), true, true, 0);
        mill.insert(IronworksModule.steelBars(steel, 1400, now, 293).getFirst());
        boolean stopped = false;
        for (int second = 0; second < 60 && !stopped; second++) {
            boiler.stepSecond();
            MechanicalNetwork.settle(helper.getLevel(), helper.absolutePos(enginePos));
            stopped = engine.output() == 0;
        }
        helper.assertTrue(stopped && engine.stopped().equals("no_water"), "Dry boiler, dead engine: " + engine.stopped());
        helper.assertBlockPresent(IronworksModule.COPPER_BOILER.get(), boilerPos);
        state.extinguish();
        helper.setBlock(boilerPos, Blocks.AIR);
        clearAbove(helper);
        helper.succeed();
    }

    // ---- the screens

    private static void touch(ServerPlayer player, int part, int button, ItemStack carried) {
        SceneMenu menu = (SceneMenu) player.containerMenu;
        menu.setCarried(carried);
        ScenePayloads.Act act = new ScenePayloads.Act(menu.containerId, part, button, false, 0, new byte[0]);
        if (menu instanceof BlastMenu blast) blast.act(player, act); else ((BoilerMenu) menu).act(player, act);
        menu.broadcastChanges();
    }

    private static void shiftClick(ServerPlayer player, int inventorySlot) {
        player.containerMenu.quickMoveStack(player, inventorySlot < 9 ? SceneMenu.ROWS + inventorySlot : inventorySlot - 9);
        player.containerMenu.broadcastChanges();
    }

    /** The bell takes what the top batch lacks, no more; the iron that runs is the iron foretold; tap hole and notch work from the picture. */
    @GameTest(template = "empty", timeoutTicks = 600)
    public static void theBlastFurnaceIsWorkedFromItsScreen(GameTestHelper helper) {
        clearAbove(helper);
        BlastFurnaceBlockEntity furnace = blastFurnace(helper);
        ServerPlayer player = TestPlayers.survivor(helper, "blast-screen");
        player.setPos(Vec3.atBottomCenterOf(helper.absolutePos(CORE.offset(0, 1, -3))));
        helper.assertTrue(furnace.open(player) && player.containerMenu instanceof BlastMenu, "An empty hand opens the furnace");
        BlastMenu menu = (BlastMenu) player.containerMenu;
        var coking = Compositions.of(new ItemStack(IronworksModule.COKE.get()));
        var stone = Compositions.of(new ItemStack(LimeModule.LIMESTONE_ITEM.get()));
        ItemStack coke = new ItemStack(IronworksModule.COKE.get(), 6);
        touch(player, BlastMenu.COLUMN, 0, coke);
        helper.assertTrue(coke.isEmpty() && furnace.column().size() == 1, "The left button sends the whole stack down the bell");
        player.getInventory().setItem(10, new ItemStack(IronworksModule.COKE.get(), 64));
        player.getInventory().setItem(11, new ItemStack(LimeModule.LIMESTONE_ITEM.get(), 16));
        helper.assertTrue(menu.blast().trial(furnace.hearth(), coking, stone).bed() > 0, "Six pieces make no bed");
        shiftClick(player, 10);
        helper.assertTrue(menu.blast().trial(furnace.hearth(), coking, stone).bed() == 0 && player.getInventory().getItem(10).getCount() > 30, "A shift click makes the bed up, and no more");
        touch(player, BlastMenu.COLUMN, 0, new ItemStack(IronworksModule.COKE.get(), 10));
        touch(player, BlastMenu.COLUMN, 1, GeoOres.chunk(OreType.HEMATITE, Ores.Grade.MEDIUM).copyWithCount(3));
        helper.assertTrue(menu.getCarried().getCount() == 2, "The right button sends one");
        touch(player, BlastMenu.COLUMN, 0, menu.getCarried());
        menu.setCarried(ItemStack.EMPTY);
        com.trtr.process.BlastTrial.Plan lacking = menu.blast().trial(furnace.hearth(), coking, stone);
        helper.assertTrue(lacking.coke() > 0 && lacking.flux() > 0, "Three lumps of ore want coke and stone: " + lacking);
        player.getInventory().setItem(10, new ItemStack(IronworksModule.COKE.get(), 64));
        com.trtr.process.BlastTrial.Plan plan = lacking;
        for (int guard = 0; guard < 6 && plan.coke() + plan.flux() > 0; guard++) {
            shiftClick(player, 10);
            shiftClick(player, 11);
            plan = menu.blast().trial(furnace.hearth(), coking, stone);
        }
        int used = 64 - player.getInventory().getItem(10).getCount();
        plan = BlastState.read(menu.blast().write(helper.getLevel().registryAccess()), helper.getLevel().registryAccess()).trial(furnace.hearth(), coking, stone);
        helper.assertTrue(plan.coke() == 0 && plan.flux() == 0 && plan.top() == BlastFurnaceRules.State.RUNNING && used <= lacking.coke() + 3,
                "A shift click on each makes the batch right without waste: " + used + " coke, " + plan);

        player.getInventory().setItem(12, new ItemStack(Items.TORCH));
        touch(player, BlastMenu.TAP, 0, ItemStack.EMPTY);
        touch(player, BlastMenu.HEARTH, 0, ItemStack.EMPTY);
        helper.assertTrue(furnace.isLit(), "Lit from the picture");
        for (int second = 0; second < 1500 && !furnace.column().isEmpty(); second++) {
            furnace.blast(1, 293);
            furnace.stepSecond();
        }
        helper.assertTrue(Math.abs(furnace.hearthIronMol() - plan.ironMol()) < 0.02 * plan.ironMol(), "The iron foretold: " + furnace.hearthIronMol() + ", " + plan.ironMol());
        helper.setBlock(TAP.north().below(), IronworksModule.SAND_BED.get());
        double held = furnace.hearthIronMol();
        touch(player, BlastMenu.TAP, 0, ItemStack.EMPTY);
        helper.assertTrue(furnace.hearthIronMol() < held - 9, "It runs out at the tap hole");
        touch(player, BlastMenu.NOTCH, 0, ItemStack.EMPTY);
        helper.assertTrue(furnace.slagPieces() == 0, "and the slag at the notch");
        player.closeContainer();
        helper.succeed();
    }

    /** Pails are emptied, not copied; the fittings go on where they belong; the coal put in by a shift click outlasts the water. */
    @GameTest(template = "empty")
    public static void theBoilerIsWorkedFromItsScreen(GameTestHelper helper) {
        BlockPos at = new BlockPos(3, 1, 3);
        helper.setBlock(at, IronworksModule.COPPER_BOILER.get());
        BoilerBlockEntity boiler = helper.getBlockEntity(at);
        ServerPlayer player = TestPlayers.survivor(helper, "boiler-screen");
        player.setPos(Vec3.atBottomCenterOf(helper.absolutePos(at.north(2))));
        boiler.useEmpty(player);
        helper.assertTrue(player.containerMenu instanceof BoilerMenu, "An empty hand opens the boiler");
        player.getInventory().setItem(10, new ItemStack(Items.WATER_BUCKET));
        player.getInventory().setItem(11, new ItemStack(IronworksModule.SAFETY_VALVE.get()));
        player.getInventory().setItem(13, new ItemStack(Items.TORCH));
        shiftClick(player, 10);
        touch(player, BoilerMenu.WATER, 0, new ItemStack(Items.WATER_BUCKET));
        helper.assertTrue(Math.abs(boiler.boiler().waterMb() - 2000) < 1e-6, "Two pails of water: " + boiler.boiler().waterMb());
        helper.assertTrue(player.getInventory().countItem(Items.WATER_BUCKET) == 0 && player.containerMenu.getCarried().isEmpty()
                && player.getInventory().countItem(Items.BUCKET) == 2, "and two empty pails back: " + player.getInventory().countItem(Items.BUCKET));
        touch(player, BoilerMenu.WATER, 0, new ItemStack(IronworksModule.WATER_GAUGE.get()));
        helper.assertTrue(!boiler.hasWaterGauge(), "A gauge does not go in at the manhole");
        touch(player, BoilerMenu.GLASS, 0, player.containerMenu.getCarried());
        shiftClick(player, 11);
        helper.assertTrue(boiler.hasWaterGauge() && boiler.boiler().safetyValve() && player.containerMenu.getCarried().isEmpty(), "Gauge and valve are fitted");
        player.getInventory().setItem(12, new ItemStack(com.trtr.multiblock.FurnaceBlockEntity.itemOf(FurnaceFuel.COAL), 64));
        shiftClick(player, 12);
        int laid = 64 - player.getInventory().getItem(12).getCount();
        helper.assertTrue(laid > 0 && laid < 64, "Coal by the trial, not the whole stack: " + laid);
        touch(player, BoilerMenu.GRATE, 0, ItemStack.EMPTY);
        helper.assertTrue(boiler.boiler().lit(), "Lit with the torch that is carried");
        for (int second = 0; second < 120; second++) boiler.stepSecond();
        com.trtr.process.BoilerTrial.Plan plan = com.trtr.process.BoilerTrial.plan(boiler.boiler(), 293, false, true);
        helper.assertTrue(plan.failure() == SteamRules.Failure.NONE && plan.steam() == 0, "Steam up, and it is safe: " + plan);
        player.closeContainer();
        helper.succeed();
    }
}
