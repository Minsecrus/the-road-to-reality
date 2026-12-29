package com.trtr;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.UUID;

import com.mojang.authlib.GameProfile;
import com.trtr.chem.Element;
import com.trtr.chem.IronProperties;
import com.trtr.chem.IronworksChemistry;
import com.trtr.chem.Mixture;
import com.trtr.chem.TRTRSubstances;
import com.trtr.component.Compositions;
import com.trtr.fluid.FluidModule;
import com.trtr.fluid.GasHolderBlockEntity;
import com.trtr.fluid.VesselBlockEntity;
import com.trtr.fluid.VesselKind;
import com.trtr.forge.ForgeModule;
import com.trtr.forge.Workpieces;
import com.trtr.geology.GeoOres;
import com.trtr.ironworks.BlastFurnaceBlockEntity;
import com.trtr.ironworks.BoilerBlockEntity;
import com.trtr.ironworks.CoalHeapBlock;
import com.trtr.ironworks.CokeOvenBlockEntity;
import com.trtr.ironworks.ConverterBlockEntity;
import com.trtr.ironworks.CrucibleSteelBlockEntity;
import com.trtr.ironworks.DeviceBlock;
import com.trtr.ironworks.FurnacePartBlock;
import com.trtr.ironworks.HotBlastStoveBlockEntity;
import com.trtr.ironworks.IronworksModule;
import com.trtr.ironworks.MachineToolBlockEntity;
import com.trtr.ironworks.OpenHearthBlockEntity;
import com.trtr.ironworks.PatternItem;
import com.trtr.ironworks.PistonBlowerBlockEntity;
import com.trtr.ironworks.PuddlingFurnaceBlockEntity;
import com.trtr.ironworks.RollingMillBlockEntity;
import com.trtr.ironworks.SandBedBlockEntity;
import com.trtr.ironworks.SteamEngineBlockEntity;
import com.trtr.life.LifeModule;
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
import com.trtr.process.CastIron.Casting;
import com.trtr.process.Coking;
import com.trtr.process.IronworksFuels;
import com.trtr.process.MachineTools;
import com.trtr.process.Ores;
import com.trtr.process.Rolling;
import com.trtr.process.SteamRules;
import com.trtr.process.Steelmaking;
import com.trtr.process.geo.OreType;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.CraftingRecipe;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.item.crafting.ShapedRecipe;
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
    private static final PowerSettlement.Result FULL = new PowerSettlement.Result(10_000, 3_000, 3_000, 0, 1);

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

    // ---- recipes

    private static final Set<String> RECIPES = Set.of("coal_heap", "beehive_oven", "byproduct_oven", "raw_silica_brick",
            "silica_bricks", "raw_dolomite_brick", "dolomite_bricks", "blast_furnace_hearth", "blast_tuyere", "iron_tap_hole",
            "slag_notch", "charging_bell", "hot_blast_stove", "piston_blower", "molding_sand", "sand_bed", "molding_flask",
            "wooden_pattern", "rabble", "sampling_spoon", "puddling_furnace", "crucible_steel_furnace", "acid_converter",
            "basic_converter", "open_hearth", "rolling_mill", "safety_valve", "pressure_gauge", "water_gauge", "copper_boiler",
            "iron_boiler", "steel_boiler", "atmospheric_engine", "watt_engine", "high_pressure_engine", "compound_engine",
            "steam_turbine", "treadle_lathe", "boring_mill", "screw_lathe", "planer", "grinder", "rail_from_steel_rail");

    private static ItemStack sample(Ingredient ingredient) {
        return ingredient.isEmpty() ? ItemStack.EMPTY : ingredient.getItems()[0].copy();
    }

    @GameTest(template = "empty")
    public static void ironworksRecipesAreUnique(GameTestHelper helper) {
        clearAbove(helper);
        var manager = helper.getLevel().getRecipeManager();
        List<RecipeHolder<CraftingRecipe>> all = manager.getAllRecipesFor(RecipeType.CRAFTING);
        int checked = 0;
        for (RecipeHolder<CraftingRecipe> holder : all) {
            if (!holder.id().getNamespace().equals(TRTR.MODID) || !RECIPES.contains(holder.id().getPath())) continue;
            List<ItemStack> slots = new ArrayList<>();
            int width;
            int height;
            if (holder.value() instanceof ShapedRecipe shaped) {
                width = shaped.getWidth();
                height = shaped.getHeight();
            } else {
                width = holder.value().getIngredients().size();
                height = 1;
            }
            for (Ingredient ingredient : holder.value().getIngredients()) slots.add(sample(ingredient));
            CraftingInput input = CraftingInput.of(width, height, slots);
            List<String> matches = all.stream().filter(recipe -> recipe.value().matches(input, helper.getLevel()))
                    .map(recipe -> recipe.id().toString()).toList();
            helper.assertTrue(matches.equals(List.of(holder.id().toString())), holder.id() + " must be the only match, got " + matches);
            checked++;
        }
        helper.assertTrue(checked == RECIPES.size(), "All " + RECIPES.size() + " recipes are loaded, found " + checked);

        // The sand mould is a special recipe: flask + sand + pattern, and the pattern comes back.
        ItemStack pattern = PatternItem.of(Casting.CYLINDER);
        CraftingInput molding = CraftingInput.of(2, 2, List.of(new ItemStack(IronworksModule.MOLDING_FLASK.get()),
                new ItemStack(IronworksModule.MOLDING_SAND.get()), pattern, ItemStack.EMPTY));
        var molds = all.stream().filter(recipe -> recipe.value().matches(molding, helper.getLevel())).toList();
        helper.assertTrue(molds.size() == 1, "Moulding has exactly one match, got " + molds.stream().map(r -> r.id().toString()).toList());
        ItemStack mold = molds.getFirst().value().assemble(molding, helper.getLevel().registryAccess());
        helper.assertTrue(mold.is(IronworksModule.SAND_MOLD.get()) && IronworksModule.moldKind(mold) == Casting.CYLINDER, "A cylinder mould");
        var remaining = molds.getFirst().value().getRemainingItems(molding);
        helper.assertTrue(remaining.get(2).is(IronworksModule.WOODEN_PATTERN.get()) && remaining.get(0).isEmpty(),
                "The pattern is kept, the flask goes into the mould");
        helper.assertTrue(PatternItem.next(Casting.ANVIL) == Casting.GRATE, "Patterns cycle past the pig");
        clearAbove(helper);
        helper.succeed();
    }

    // ---- coke

    @GameTest(template = "empty")
    public static void coalHeapCokesOnlyWhenCovered(GameTestHelper helper) {
        clearAbove(helper);
        BlockPos covered = new BlockPos(2, 1, 2);
        BlockPos open = new BlockPos(6, 1, 6);
        for (BlockPos heap : List.of(covered, open)) helper.setBlock(heap, IronworksModule.COAL_HEAP.get());
        for (Direction side : Direction.values()) {
            if (side != Direction.DOWN) helper.setBlock(covered.relative(side), Blocks.DIRT);
        }
        FakePlayer player = player(helper);
        use(helper, player, new ItemStack(Items.TORCH), open);
        helper.assertTrue(helper.getBlockState(open).getValue(CoalHeapBlock.LIT), "A torch lights the heap");
        helper.assertTrue(CoalHeapBlock.ignite(helper.getLevel(), helper.absolutePos(covered)), "Lit before the last sod went on");
        helper.assertTrue(CoalHeapBlock.covered(helper.getLevel(), helper.absolutePos(covered))
                && !CoalHeapBlock.covered(helper.getLevel(), helper.absolutePos(open)), "One heap is covered, one is not");
        CoalHeapBlock.finish(helper.getLevel(), helper.absolutePos(covered));
        CoalHeapBlock.finish(helper.getLevel(), helper.absolutePos(open));
        helper.assertBlockPresent(IronworksModule.COKED_HEAP.get(), covered);
        helper.assertBlockPresent(Blocks.AIR, open);
        helper.assertTrue(Coking.batch(Coking.HEAP_COAL, Coking.Method.HEAP).coke() == 3, "Five coal, three coke");
        clearAbove(helper);
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void beehiveOvenTurnsTenCoalIntoSevenCoke(GameTestHelper helper) {
        clearAbove(helper);
        helper.setBlock(CORE, IronworksModule.BEEHIVE_OVEN.get());
        chamber(helper, CORE, Blocks.BRICKS.defaultBlockState(), 0);
        CokeOvenBlockEntity oven = helper.getBlockEntity(CORE);
        helper.assertTrue(oven.structureValid() && oven.capacity() == 10, "A one-block chamber holds ten coal: " + oven.scan().failure());
        FakePlayer player = player(helper);
        for (int i = 0; i < 12; i++) use(helper, player, new ItemStack(Items.COAL), CORE);
        helper.assertTrue(oven.coal() == 10, "The eleventh coal does not fit, got " + oven.coal());
        helper.assertTrue(IronworksFuels.COKE.flameK() > IronworksFuels.COAL.flameK(), "Coke burns hotter than coal");
        use(helper, player, new ItemStack(Items.TORCH), CORE);
        helper.assertTrue(oven.coking() && helper.getBlockState(CORE).getValue(DeviceBlock.LIT), "The charge is alight");
        use(helper, player, ItemStack.EMPTY, CORE);
        helper.assertTrue(count(player, IronworksModule.COKE.get()) == 0, "Nothing to draw while it cokes");
        for (int second = 0; second < Coking.COKING_SECONDS; second++) oven.stepSecond();
        helper.assertTrue(!oven.coking() && oven.coke() == 7 && oven.coal() == 0, "Seven coke after two minutes, got " + oven.coke());
        use(helper, player, ItemStack.EMPTY, CORE);
        helper.assertTrue(count(player, IronworksModule.COKE.get()) == 7 && oven.coke() == 0, "Coke is drawn once, no more");
        clearAbove(helper);
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void byproductOvenRecoversGasTarAndAmmonia(GameTestHelper helper) {
        clearAbove(helper);
        BlockPos core = new BlockPos(4, 2, 4);
        BlockPos condenser = core.east();
        helper.setBlock(core, IronworksModule.BYPRODUCT_OVEN.get());
        chamber(helper, core, firebrick(), 0);
        helper.setBlock(condenser, FluidModule.CONDENSER.get());
        helper.setBlock(condenser.below(), FluidModule.block(VesselKind.LARGE_BARREL));
        helper.setBlock(condenser.east(), FluidModule.GAS_PIPE.get());
        helper.setBlock(condenser.east().east(), FluidModule.GAS_HOLDER.get());
        CokeOvenBlockEntity oven = helper.getBlockEntity(core);
        VesselBlockEntity barrel = helper.getBlockEntity(condenser.below());
        GasHolderBlockEntity holder = helper.getBlockEntity(condenser.east().east());
        helper.assertTrue(oven.structureValid() && oven.method() == Coking.Method.BYPRODUCT, "Mortared chamber: " + oven.scan().failure());
        for (int i = 0; i < 10; i++) helper.assertTrue(oven.chargeCoal(), "Coal " + i);
        helper.assertTrue(oven.ignite(), "Lit");
        for (int second = 0; second < Coking.COKING_SECONDS; second++) oven.stepSecond();
        helper.assertTrue(oven.coke() == 7, "Seven coke");
        double ammonia = barrel.solution().solutes().amountOf(IronworksChemistry.AMMONIA)
                + barrel.solution().suspended().amountOf(IronworksChemistry.AMMONIA);
        helper.assertTrue(Math.abs(ammonia - 2.0) < 0.05, "0.2 mol NH3 per coal in the liquor, got " + ammonia);
        double tar = barrel.solution().solutes().amountOf(IronworksChemistry.COAL_TAR)
                + barrel.solution().suspended().amountOf(IronworksChemistry.COAL_TAR) + barrel.sediment().amountOf(IronworksChemistry.COAL_TAR);
        helper.assertTrue(Math.abs(tar - 10 * Coking.tarMolPerCoal()) < 0.01, "20 mB of tar per coal under the condenser, got " + tar);
        double gas = holder.gas().totalMoles();
        helper.assertTrue(gas > 29 && gas <= 31, "30 mol of gas in the holder, got " + gas);
        helper.assertTrue(holder.gas().amountOf(TRTRSubstances.HYDROGEN) > 14, "Half of it hydrogen");

        // Without a condenser the by-products are lost.
        helper.setBlock(condenser, Blocks.AIR);
        double before = barrel.solution().volumeMb();
        for (int i = 0; i < 10; i++) oven.chargeCoal();
        oven.ignite();
        for (int second = 0; second < Coking.COKING_SECONDS; second++) oven.stepSecond();
        helper.assertTrue(oven.coke() == 14 && Math.abs(barrel.solution().volumeMb() - before) < 1e-6, "Coke all the same, no liquor");
        clearAbove(helper);
        helper.succeed();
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

    /** One round at the bell: an ore, twelve coke, a limestone. */
    private static void chargeRound(GameTestHelper helper, FakePlayer player) {
        use(helper, player, GeoOres.chunk(OreType.HEMATITE, Ores.Grade.MEDIUM), BELL);
        use(helper, player, new ItemStack(IronworksModule.COKE.get(), 12), BELL);
        use(helper, player, new ItemStack(LimeModule.LIMESTONE_ITEM.get()), BELL);
        helper.assertTrue(player.getMainHandItem().isEmpty(), "The round goes down the bell");
    }

    private static double ironInSystem(BlastFurnaceBlockEntity furnace) {
        double iron = IronProperties.ironMol(furnace.hearthIron()) + furnace.hearthSlag().amountOf(IronworksChemistry.WUSTITE);
        for (BlastFurnaceRules.Burden layer : furnace.column()) iron += BlastFurnaceRules.ironMol(layer.all());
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
        for (int round = 0; round < rounds; round++) chargeRound(helper, player);
        helper.assertTrue(furnace.column().size() == rounds, "Each round is a layer, got " + furnace.column().size());
        use(helper, player, new ItemStack(IronworksModule.COKE.get()), CORE);
        helper.assertTrue(player.getMainHandItem().getCount() == 1, "Coke goes in at the bell, not at the hearth");
        double charged = rounds * orePerRound;
        helper.assertTrue(Math.abs(ironInSystem(furnace) - charged) < 1e-6, "All the iron is in the stack");

        use(helper, player, new ItemStack(Items.TORCH), CORE);
        helper.assertTrue(furnace.isLit() && !furnace.blownIn(), "Lit, and blowing in");
        // without blast nothing happens
        for (int second = 0; second < 30; second++) furnace.stepSecond();
        helper.assertTrue(!furnace.blownIn() && furnace.hearthIronMol() == 0, "No blast, no iron");
        for (int second = 0; second < BlastFurnaceRules.BLOW_IN_SECONDS; second++) {
            furnace.blast(1, 293);
            furnace.stepSecond();
        }
        helper.assertTrue(furnace.blownIn() && furnace.hearthIronMol() == 0, "Blown in after two minutes of blast");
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
        use(helper, player, IronworksModule.sandMold(Casting.GRATE), first.west(2));
        SandBedBlockEntity molded = helper.getBlockEntity(first.west(2));
        helper.assertTrue(molded.hasMold() && molded.casting() == Casting.GRATE, "A grate mould on the last bed");
        use(helper, player, ItemStack.EMPTY, TAP);
        for (BlockPos bed : beds) {
            SandBedBlockEntity entity = helper.getBlockEntity(bed);
            helper.assertTrue(entity.filled() && Math.abs(IronProperties.ironMol(entity.metal()) - 10) < 1e-6, "Each bed takes an ingot");
        }
        double inConverter = IronProperties.ironMol(converter.bath());
        helper.assertTrue(inConverter > 0 && furnace.hearthIronMol() < 1e-6, "The rest runs into the converter: " + inConverter);
        helper.assertTrue(Math.abs(inConverter + 50 - made) < 1e-6, "Tapped iron is all accounted for");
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
        helper.assertTrue(Math.abs(ironInSystem(furnace) + made - charged) < 1e-6, "Still no iron made or lost");

        // slag
        double slag = furnace.hearthSlag().totalMoles();
        helper.assertTrue(slag > 40, "Slag has gathered: " + slag);
        use(helper, player, ItemStack.EMPTY, NOTCH);
        helper.assertTrue(total(dropped(helper, IronworksModule.BLAST_FURNACE_SLAG.get())) == (int) Math.floor(slag / 20),
                "A piece of slag per 20 mol");

        helper.runAfterDelay(CastIron.SOLIDIFY_SECONDS * 20L + 5, () -> {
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

    @GameTest(template = "empty")
    public static void blastFurnaceFreezesOnLimeAndRunsColdWithoutCoke(GameTestHelper helper) {
        clearAbove(helper);
        BlastFurnaceBlockEntity furnace = blastFurnace(helper);
        FakePlayer player = player(helper);
        // far too much limestone
        use(helper, player, GeoOres.chunk(OreType.HEMATITE, Ores.Grade.MEDIUM), BELL);
        use(helper, player, new ItemStack(IronworksModule.COKE.get(), 12), BELL);
        use(helper, player, new ItemStack(LimeModule.LIMESTONE_ITEM.get(), 3), BELL);
        helper.assertTrue(furnace.ignite(), "Lit");
        for (int second = 0; second < BlastFurnaceRules.BLOW_IN_SECONDS + 5; second++) {
            furnace.blast(1, 293);
            furnace.stepSecond();
        }
        helper.assertTrue(furnace.frozen() && !furnace.isLit(), "Basicity " + furnace.lastResult().basicity() + " freezes the hearth");
        use(helper, player, new ItemStack(Items.TORCH), CORE);
        helper.assertTrue(!furnace.isLit(), "A frozen furnace does not relight");
        use(helper, player, ItemStack.EMPTY, CORE);
        helper.assertTrue(!furnace.frozen(), "Dug out");

        // a furnace that is not 3x3x7 is refused
        helper.setBlock(CORE.offset(1, SHAFT, -2), Blocks.AIR);
        furnace.markStructureDirty();
        helper.assertTrue(!furnace.ready(), "A gap in the top course makes the shaft too short");
        helper.assertTrue(!furnace.charge(Coking.coke(), 1), "And it takes no burden");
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
        for (int second = 0; second < 80; second++) furnace.stepSecond();
        helper.assertTrue(furnace.temperature() >= Steelmaking.PUDDLE_MIN_K, "Coal and a tall chimney reach puddling heat: " + furnace.temperature());
        helper.assertTrue(furnace.progress() == 0, "Hot but not stirred: nothing happens");
        int needed = (int) Steelmaking.puddleSeconds(furnace.bath());
        helper.assertTrue(needed == 450, "Ninety seconds of stirring per pig");
        for (int second = 0; second < needed / 2; second++) {
            if (second % 5 == 0) use(helper, player, rabble, CORE);
            furnace.stepSecond();
        }
        helper.assertTrue(rabble.getDamageValue() > 0, "The rabble wears");
        helper.assertTrue(furnace.progress() > 0.45 && furnace.progress() < 0.56, "Half way: " + furnace.progress());
        for (int second = 0; second < needed / 2 + 5; second++) {
            if (second % 5 == 0) use(helper, player, rabble, CORE);
            furnace.stepSecond();
        }
        helper.assertTrue(furnace.progress() >= 1, "Come to nature");
        use(helper, player, ItemStack.EMPTY, CORE);
        helper.assertTrue(count(player, ForgeModule.IRON_BLOOM.get()) == 2 && furnace.bath().isEmpty(), "Two balls out of five pigs");
        ItemStack ball = find(player, ForgeModule.IRON_BLOOM.get());
        Mixture iron = Compositions.of(ball);
        helper.assertTrue(Workpieces.isBloom(ball) && Math.abs(IronProperties.ironMol(iron) - 22.5) < 1e-6, "45 mol of iron in two balls");
        helper.assertTrue(Math.abs(IronProperties.carbonPercent(iron) - 0.05) < 0.01, "Wrought iron: C " + IronProperties.carbonPercent(iron));
        helper.assertTrue(Math.abs(Workpieces.slag(ball) - Steelmaking.PUDDLE_BALL_SLAG_PERCENT) < 0.1, "Slaggy, to be shingled at the forge");
        helper.assertTrue(Workpieces.temperature(ball, helper.getLevel().getGameTime()) > 1200, "It comes out at welding heat");
        helper.assertTrue(com.trtr.process.Forging.barsFrom(IronProperties.ironMol(iron)) == 2, "Each ball forges into two bars");
        use(helper, player, ItemStack.EMPTY, CORE);
        helper.assertTrue(count(player, ForgeModule.IRON_BLOOM.get()) == 2, "No second helping");
        clearAbove(helper);
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void crucibleSteelMeltsWroughtIronWithPig(GameTestHelper helper) {
        clearAbove(helper);
        helper.setBlock(CORE, IronworksModule.CRUCIBLE_STEEL_FURNACE.get());
        for (int i = 1; i <= 6; i++) helper.setBlock(CORE.above(i), LimeModule.REFRACTORY_BRICKS.get());
        CrucibleSteelBlockEntity furnace = helper.getBlockEntity(CORE);
        FakePlayer player = player(helper);
        use(helper, player, new ItemStack(ForgeModule.WROUGHT_IRON_BAR.get(), 2), CORE);
        use(helper, player, player.getMainHandItem(), CORE);
        use(helper, player, new ItemStack(com.trtr.bloomery.BloomeryModule.PIG_IRON.get(), 2), CORE);
        use(helper, player, player.getMainHandItem(), CORE);
        helper.assertTrue(player.getMainHandItem().getCount() == 1, "A pot holds three ingots, the fourth stays out");
        for (int i = 0; i < 16; i++) use(helper, player, new ItemStack(IronworksModule.COKE.get()), CORE);
        helper.assertTrue(furnace.fuelCount() == 16, "Coke is fuel here");
        use(helper, player, new ItemStack(Items.TORCH), CORE);
        for (int second = 0; second < 150; second++) furnace.stepSecond();
        helper.assertTrue(furnace.temperature() < Steelmaking.CRUCIBLE_MIN_K && !furnace.melted(), "Without blast it stays below 1850 K: " + furnace.temperature());
        for (int second = 0; second < 150; second++) {
            if (second % 5 == 0) furnace.pump();
            furnace.stepSecond();
        }
        helper.assertTrue(furnace.melted(), "Coke, blast and chimney melt the charge: " + furnace.temperature());
        use(helper, player, ItemStack.EMPTY, CORE);
        helper.assertTrue(count(player, ForgeModule.WROUGHT_IRON_BAR.get()) == 3, "Three ingots of steel");
        ItemStack steel = find(player, ForgeModule.WROUGHT_IRON_BAR.get());
        double carbon = Workpieces.carbon(steel).surface();
        helper.assertTrue(carbon > 1.2 && carbon < 1.5 && Workpieces.carbon(steel).core() == carbon, "Even tool steel through and through: " + carbon);
        helper.assertTrue(Workpieces.slag(steel) == 0, "The slag floated off");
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
        for (int i = 0; i < 4; i++) use(helper, player, new ItemStack(IronworksModule.COKE.get()), CORE);
        use(helper, player, new ItemStack(Items.TORCH), CORE);
        for (int second = 0; second < 200; second++) furnace.stepSecond();
        helper.assertTrue(!furnace.hot() && furnace.seconds() == 0, "Coke alone stops short of 1900 K: " + furnace.temperature());

        place(helper, CORE.east(), IronworksModule.HOT_BLAST_STOVE.get().defaultBlockState());
        place(helper, CORE.west(), IronworksModule.HOT_BLAST_STOVE.get().defaultBlockState());
        helper.assertTrue(furnace.regenerators() == 2, "Two regenerators");
        for (int i = 0; i < 12; i++) use(helper, player, new ItemStack(IronworksModule.COKE.get()), CORE);
        for (int second = 0; second < 400; second++) furnace.stepSecond();
        helper.assertTrue(furnace.hot() && furnace.seconds() > 200, "With preheated air it does: " + furnace.temperature());
        double middle = furnace.carbonPercent();
        helper.assertTrue(middle < start - 0.5 && middle > 0.3, "Carbon comes down slowly: " + start + " -> " + middle);
        use(helper, player, new ItemStack(IronworksModule.SAMPLING_SPOON.get()), CORE);
        helper.assertTrue(player.getMainHandItem().is(IronworksModule.SAMPLING_SPOON.get()), "Sampling keeps the spoon");
        // ore hurries it along
        use(helper, player, GeoOres.chunk(OreType.HEMATITE, Ores.Grade.MEDIUM), CORE);
        furnace.stepSecond();
        helper.assertTrue(furnace.carbonPercent() < middle - 0.05, "A lump of ore takes carbon out at once");
        use(helper, player, ItemStack.EMPTY, CORE);
        int bars = count(player, ForgeModule.WROUGHT_IRON_BAR.get());
        helper.assertTrue(bars >= 20 && bars <= 22 && furnace.bath().isEmpty(), "Tapped as steel ingots: " + bars);
        ItemStack steel = find(player, ForgeModule.WROUGHT_IRON_BAR.get());
        helper.assertTrue(Workpieces.carbon(steel).surface() < middle, "At the carbon it was tapped at");
        clearAbove(helper);
        helper.succeed();
    }

    // ---- converter

    private static int blowTo(ConverterBlockEntity converter, Steelmaking.Phase phase, int limit) {
        int seconds = 0;
        while (converter.phase() != phase && seconds < limit) {
            converter.blow(1);
            seconds++;
        }
        return seconds;
    }

    @GameTest(template = "empty")
    public static void converterBlowsMildSteelAndOverblows(GameTestHelper helper) {
        clearAbove(helper);
        BlockPos good = new BlockPos(2, 1, 2);
        BlockPos burnt = new BlockPos(6, 1, 6);
        ConverterBlockEntity converter = place(helper, good, IronworksModule.ACID_CONVERTER.get().defaultBlockState());
        FakePlayer player = player(helper);
        helper.assertTrue(converter.accept(Steelmaking.standardPig(600)) == 600, "Sixty ingots of hot metal");
        helper.assertTrue(converter.accept(Steelmaking.standardPig(600)) == 400, "It holds a hundred");
        // the blower sees the charge
        PistonBlowerBlockEntity blower = place(helper, good.south(), facing(IronworksModule.PISTON_BLOWER.get(), Direction.NORTH));
        helper.assertTrue(blower.demandWatts() == 2000, "The blower wants to blow");
        blower.settled(FULL);
        helper.assertTrue(converter.blownSeconds() == 1 && helper.getBlockState(good).getValue(DeviceBlock.LIT), "One second of blast");
        helper.assertTrue(converter.accept(Steelmaking.standardPig(10)) == 0, "No topping up a heat that is being blown");
        int silicon = 1 + blowTo(converter, Steelmaking.Phase.CARBON, 200);
        int end = silicon + blowTo(converter, Steelmaking.Phase.END, 200);
        helper.assertTrue(Math.abs(silicon - 30) <= 2 && Math.abs(end - 80) <= 3, "Sparks to " + silicon + " s, flame drops at " + end + " s");
        helper.assertTrue(Steelmaking.carbonPercent(converter.bath()) < 0.1, "Carbon is out");
        use(helper, player, new ItemStack(IronworksModule.SPIEGELEISEN.get(), 3), good);
        for (int i = 0; i < 2; i++) use(helper, player, player.getMainHandItem(), good);
        helper.assertTrue(player.getMainHandItem().isEmpty(), "Three pieces of spiegel");
        double carbon = Steelmaking.carbonPercent(converter.bath());
        helper.assertTrue(carbon > 0.12 && carbon < 0.3, "Mild steel: C " + carbon);
        int bars = converter.pour();
        helper.assertTrue(bars >= 101 && bars <= 103, "A hundred ingots and the spiegel come out as steel, got " + bars);
        List<ItemStack> steel = dropped(helper, ForgeModule.WROUGHT_IRON_BAR.get());
        helper.assertTrue(total(steel) == bars && !converter.hasCharge(), "Poured in front of the vessel");
        ItemStack bar = steel.getFirst();
        helper.assertTrue(Math.abs(Workpieces.carbon(bar).surface() - carbon) < 0.02 && Workpieces.slag(bar) < 0.5, "Clean low-carbon steel");
        helper.assertTrue(Workpieces.temperature(bar, helper.getLevel().getGameTime()) > 1100, "Hot enough to roll");
        helper.assertTrue(CastIron.massPercent(Compositions.of(bar), Element.MN) > 0.3, "With the manganese of the spiegel");
        helper.assertTrue(converter.liningLeft() == 1, "An acid heat does not hurt a silica lining");
        steel.forEach(stack -> stack.setCount(0));

        // overblown
        ConverterBlockEntity second = place(helper, burnt, IronworksModule.ACID_CONVERTER.get().defaultBlockState());
        second.accept(Steelmaking.standardPig(1000));
        for (int i = 0; i < 110; i++) second.blow(1);
        helper.assertTrue(second.phase() == Steelmaking.Phase.OVERBLOWN, "Half a minute too long: brown smoke");
        int fewer = second.pour();
        helper.assertTrue(fewer < 95, "Iron went up the stack: " + fewer);
        ItemStack brittle = dropped(helper, ForgeModule.WROUGHT_IRON_BAR.get()).stream().filter(stack -> stack.getCount() > 0).findFirst().orElseThrow();
        helper.assertTrue(Workpieces.slag(brittle) > 1.5, "The steel is full of oxide: " + Workpieces.slag(brittle));
        helper.assertTrue(Workpieces.toughness(brittle, false) < Workpieces.toughness(bar, false), "And less tough for it");
        clearAbove(helper);
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void basicConverterSendsPhosphorusToTheSlag(GameTestHelper helper) {
        clearAbove(helper);
        BlockPos acidPos = new BlockPos(2, 1, 2);
        BlockPos basicPos = new BlockPos(6, 1, 6);
        Mixture pig = Steelmaking.pig(1000, 3.8, 0.6, 1.0, 1.8);
        ConverterBlockEntity acid = place(helper, acidPos, IronworksModule.ACID_CONVERTER.get().defaultBlockState());
        ConverterBlockEntity basic = place(helper, basicPos, IronworksModule.BASIC_CONVERTER.get().defaultBlockState());
        helper.assertTrue(acid.lining() == Cell.Lining.ACIDIC && basic.lining() == Cell.Lining.BASIC, "Two linings");
        FakePlayer player = player(helper);
        use(helper, player, new ItemStack(LimeModule.QUICKLIME.get(), 10), basicPos);
        helper.assertTrue(player.getMainHandItem().isEmpty() && basic.bath().amountOf(TRTRSubstances.CALCIUM_OXIDE) > 100, "Lime goes in first");
        acid.accept(pig);
        basic.accept(pig);
        blowTo(acid, Steelmaking.Phase.END, 300);
        helper.assertTrue(Math.abs(acid.bath().amountOf(IronworksChemistry.PHOSPHORUS) - pig.amountOf(IronworksChemistry.PHOSPHORUS)) < 1e-9,
                "The acid converter leaves every bit of phosphorus in");
        blowTo(basic, Steelmaking.Phase.AFTERBLOW, 300);
        int afterblow = blowTo(basic, Steelmaking.Phase.END, 300);
        helper.assertTrue(afterblow > 5 && basic.bath().amountOf(IronworksChemistry.PHOSPHORUS) < 1e-6, "The afterblow takes it out");
        helper.assertTrue(basic.liningLeft() > 0.9, "Limed slag spares the dolomite");
        acid.pour();
        int acidPhosphate = total(dropped(helper, LifeModule.THOMAS_PHOSPHATE.get()));
        basic.pour();
        int phosphate = total(dropped(helper, LifeModule.THOMAS_PHOSPHATE.get()));
        helper.assertTrue(acidPhosphate == 0 && phosphate >= 15, "The basic slag is Thomas phosphate: " + phosphate);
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
        use(helper, player, new ItemStack(IronworksModule.MILL_ROLL.get(), 2), millPos);
        use(helper, player, player.getMainHandItem(), millPos);
        helper.assertTrue(mill.rolls() == 2 && player.getMainHandItem().isEmpty(), "Two rolls fitted");
        Mixture steel = Steelmaking.steel(IronProperties.withCarbonPercent(Mixture.of(1800, TRTRSubstances.IRON, 60), 0.2));
        long now = helper.getLevel().getGameTime();
        ItemStack cold = IronworksModule.steelBars(steel, 293, now).getFirst();
        ItemStack hot = IronworksModule.steelBars(steel, 1400, now).getFirst();
        helper.assertTrue(hot.getCount() == 6, "Six bars of steel");
        mill.setProduct(Rolling.Product.RAIL);
        helper.assertTrue(mill.insert(cold.copy()) == 6 && mill.refusal() == Rolling.Refusal.TOO_COLD && mill.demandWatts() == 0, "Cold steel will not roll");
        use(helper, player, ItemStack.EMPTY, millPos);
        helper.assertTrue(count(player, ForgeModule.WROUGHT_IRON_BAR.get()) == 6, "It comes back out");
        use(helper, player, hot, millPos);
        helper.assertTrue(mill.input().getCount() == 6 && mill.demandWatts() == Rolling.WATTS, "Hot steel: the mill asks for 3 kW");

        // the boiler: water, coal, fittings, fire
        use(helper, player, new ItemStack(Items.WATER_BUCKET), boilerPos);
        helper.assertTrue(boiler.boiler().waterMb() == 1000 && player.getMainHandItem().is(Items.BUCKET), "A bucket of water");
        use(helper, player, new ItemStack(Items.COAL, 10), boilerPos);
        for (int i = 0; i < 9; i++) use(helper, player, player.getMainHandItem(), boilerPos);
        helper.assertTrue(Math.abs(boiler.boiler().fuelJoules() - 10 * IronworksFuels.COAL_JOULES) < 1, "Ten coal: 33 MJ");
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
        double fuelBefore = boiler.boiler().fuelJoules();
        for (int second = 0; second < 12; second++) {
            boiler.stepSecond();
            MechanicalNetwork.settle(helper.getLevel(), helper.absolutePos(enginePos));
        }
        helper.assertTrue(engine.output() == 10_000 && engine.stopped().equals("running"), "10 kW on the shaft: " + engine.stopped());
        helper.assertTrue(engine.lastResult().ratio() == 1, "The mill runs at full speed");
        int rails = mill.output().getCount();
        helper.assertTrue(mill.output().is(IronworksModule.STEEL_RAIL.get()) && rails >= 3, "Rails come out, got " + rails);
        helper.assertTrue(mill.input().isEmpty() && rails == 3, "Two bars a rail: three rails from six bars");
        Mixture rail = Compositions.of(mill.output());
        helper.assertTrue(Math.abs(IronProperties.ironMol(rail) - 20) < 1e-6, "Each rail holds the iron of two bars");
        helper.assertTrue(fuelBefore - boiler.boiler().fuelJoules() > 1e6, "And coal is burnt for it");
        helper.assertTrue(boiler.boiler().waterMb() < 1000 && boiler.boiler().waterMb() > 990, "A condensing engine uses little water");

        // out of water: the engine stops (and the fire is drawn before worse happens)
        var state = boiler.boiler();
        state.restore(0.5, state.steamJoules(), state.fuelJoules(), state.fireWatts(), state.scale(), state.hardWater(), true, true, 0);
        mill.insert(IronworksModule.steelBars(steel, 1400, now).getFirst());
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

    @GameTest(template = "empty")
    public static void atmosphericEngineBlowsTheConverter(GameTestHelper helper) {
        clearAbove(helper);
        // an atmospheric engine needs no flywheel and no bored cylinder; 4 kW is enough for the 2 kW blower
        BlockPos boilerPos = new BlockPos(2, 1, 4);
        BlockPos enginePos = boilerPos.east();
        BlockPos blowerPos = enginePos.east();
        BlockPos converterPos = blowerPos.east();
        BoilerBlockEntity boiler = place(helper, boilerPos, IronworksModule.COPPER_BOILER.get().defaultBlockState());
        SteamEngineBlockEntity engine = place(helper, enginePos, facing(IronworksModule.ATMOSPHERIC_ENGINE.get(), Direction.NORTH));
        place(helper, blowerPos, facing(IronworksModule.PISTON_BLOWER.get(), Direction.EAST));
        ConverterBlockEntity converter = place(helper, converterPos, IronworksModule.ACID_CONVERTER.get().defaultBlockState());
        converter.accept(Steelmaking.standardPig(100));
        boiler.boiler().addWater(2000, true);
        boiler.boiler().addFuel(40 * IronworksFuels.CHARCOAL_JOULES);
        boiler.boiler().setSafetyValve(true);
        boiler.boiler().ignite();
        for (int second = 0; second < 10; second++) boiler.stepSecond();
        double fuel = boiler.boiler().fuelJoules();
        int blown = converter.blownSeconds();
        for (int second = 0; second < 20; second++) {
            boiler.stepSecond();
            MechanicalNetwork.settle(helper.getLevel(), helper.absolutePos(enginePos));
        }
        helper.assertTrue(engine.output() == 4000 && engine.stopped().equals("running"), "4 kW: " + engine.stopped());
        helper.assertTrue(converter.blownSeconds() - blown >= 19, "The engine's blower blows the converter");
        // half load on a 1% engine: about 200 kW of fire, a piece of charcoal every twenty seconds
        double burnt = fuel - boiler.boiler().fuelJoules();
        helper.assertTrue(burnt > 2.5e6 && burnt < 6e6, "Twenty seconds at half load burn about a piece of charcoal: " + burnt);
        boiler.boiler().extinguish();
        helper.setBlock(boilerPos, Blocks.AIR);
        clearAbove(helper);
        helper.succeed();
    }

    // ---- machine tools

    private static void run(MachineToolBlockEntity tool, int seconds) {
        PowerSettlement.Result power = new PowerSettlement.Result(1000, 800, 800, 0, 1);
        for (int second = 0; second < seconds; second++) tool.settled(power);
    }

    @GameTest(template = "empty")
    public static void machineToolsBuildPrecisionStepByStep(GameTestHelper helper) {
        clearAbove(helper);
        MachineToolBlockEntity treadle = place(helper, new BlockPos(1, 1, 1), facing(IronworksModule.TREADLE_LATHE.get(), Direction.NORTH));
        MachineToolBlockEntity boring = place(helper, new BlockPos(3, 1, 1), facing(IronworksModule.BORING_MILL.get(), Direction.NORTH));
        MachineToolBlockEntity lathe = place(helper, new BlockPos(5, 1, 1), facing(IronworksModule.SCREW_LATHE.get(), Direction.NORTH));
        MachineToolBlockEntity planer = place(helper, new BlockPos(1, 1, 5), facing(IronworksModule.PLANER.get(), Direction.NORTH));
        MachineToolBlockEntity grinder = place(helper, new BlockPos(3, 1, 5), facing(IronworksModule.GRINDER.get(), Direction.NORTH));
        helper.assertTrue(treadle.tool() == MachineTools.Tool.TREADLE_LATHE && grinder.tool() == MachineTools.Tool.GRINDER, "Each block is its tool");
        helper.assertTrue(boring.demandWatts() == 0, "An empty machine takes no power");
        FakePlayer player = player(helper);
        Item bar = ForgeModule.WROUGHT_IRON_BAR.get();

        // treadle lathe: by foot, precision 1
        use(helper, player, new ItemStack(Items.COPPER_INGOT), new BlockPos(1, 1, 1));
        helper.assertTrue(treadle.input().getCount() == 1, "Copper on the lathe");
        run(treadle, 10);
        helper.assertTrue(treadle.output().isEmpty(), "Nobody treading, nothing turned");
        use(helper, player, ItemStack.EMPTY, new BlockPos(1, 1, 1));
        run(treadle, (int) MachineTools.SECONDS);
        use(helper, player, ItemStack.EMPTY, new BlockPos(1, 1, 1));
        helper.assertTrue(count(player, IronworksModule.TURNED_BUSHING.get()) == 1, "A turned bushing");
        treadle.insert(new ItemStack(bar));
        treadle.treadle();
        run(treadle, (int) MachineTools.SECONDS);
        ItemStack crude = treadle.takeOutput();
        helper.assertTrue(crude.is(IronworksModule.CRUDE_LEAD_SCREW.get()), "A hand-cut lead screw");

        // screw lathe: each screw cuts a better one
        helper.assertTrue(lathe.insert(new ItemStack(bar)) == 0, "No lead screw, no screw cutting");
        use(helper, player, crude, new BlockPos(5, 1, 1));
        helper.assertTrue(lathe.screwPrecision() == 1 && lathe.insert(new ItemStack(bar)) == 1 && lathe.demandWatts() == 500, "Crude screw fitted");
        run(lathe, (int) MachineTools.SECONDS);
        ItemStack better = lathe.takeOutput();
        helper.assertTrue(better.is(IronworksModule.LEAD_SCREW.get()), "Precision 2 from a precision 1 screw");
        ItemStack old = lathe.installScrew(better);
        helper.assertTrue(old.is(IronworksModule.CRUDE_LEAD_SCREW.get()), "The old screw comes out");
        lathe.insert(new ItemStack(bar));
        run(lathe, (int) MachineTools.SECONDS);
        ItemStack fine = lathe.takeOutput();
        helper.assertTrue(fine.is(IronworksModule.PRECISION_LEAD_SCREW.get()) && fine.getCount() == 1, "Precision 3 from a precision 2 screw");
        lathe.installScrew(fine);
        lathe.insert(new ItemStack(bar));
        run(lathe, (int) MachineTools.SECONDS);
        ItemStack shaft = lathe.takeOutput();
        helper.assertTrue(shaft.is(IronworksModule.STEEL_SHAFT.get()), "And then it turns shafts");

        // boring mill: grey iron only
        ItemStack white = IronworksModule.castItem(Casting.CYLINDER, Steelmaking.pig(40, 4.0, 0.6, 0, 0));
        ItemStack grey = IronworksModule.castItem(Casting.CYLINDER, Steelmaking.pig(40, 4.0, 1.5, 0, 0));
        helper.assertTrue(boring.insert(white) == 0, "White iron cannot be bored");
        helper.assertTrue(boring.insert(grey) == 1 && boring.demandWatts() == 600, "Grey iron can: 600 W");
        run(boring, (int) MachineTools.SECONDS / 2);
        helper.assertTrue(boring.output().isEmpty(), "Half way");
        run(boring, (int) MachineTools.SECONDS / 2);
        ItemStack cylinder = boring.takeOutput();
        helper.assertTrue(cylinder.is(IronworksModule.BORED_CYLINDER.get()) && boring.input().isEmpty(), "A bored cylinder, the casting used up");

        // planer and grinder
        planer.insert(IronworksModule.castItem(Casting.GEAR_BLANK, Steelmaking.pig(20, 4.0, 1.5, 0, 0)));
        run(planer, (int) MachineTools.SECONDS);
        helper.assertTrue(planer.takeOutput().is(IronworksModule.CUT_GEAR.get()), "A cut gear");
        helper.assertTrue(grinder.insert(new ItemStack(Items.COPPER_INGOT)) == 0 && grinder.insert(shaft) == 1, "The grinder takes shafts");
        run(grinder, (int) MachineTools.SECONDS);
        ItemStack bearing = grinder.takeOutput();
        helper.assertTrue(bearing.is(IronworksModule.BEARING.get()), "A bearing");

        // precision tags: n and better
        helper.assertTrue(bearing.is(IronworksModule.precisionTag(4)) && bearing.is(IronworksModule.precisionTag(1)), "Bearing: precision 4");
        helper.assertTrue(cylinder.is(IronworksModule.precisionTag(2)) && !cylinder.is(IronworksModule.precisionTag(3)), "Cylinder: precision 2");
        ItemStack crudeScrew = new ItemStack(IronworksModule.CRUDE_LEAD_SCREW.get());
        ItemStack fineScrew = new ItemStack(IronworksModule.PRECISION_LEAD_SCREW.get());
        helper.assertTrue(crudeScrew.is(IronworksModule.precisionTag(1)) && !crudeScrew.is(IronworksModule.precisionTag(2)), "Crude screw: precision 1");
        helper.assertTrue(fineScrew.is(IronworksModule.precisionTag(3)) && !fineScrew.is(IronworksModule.precisionTag(4)), "Fine screw: precision 3");
        helper.assertTrue(new ItemStack(com.trtr.bloomery.BloomeryModule.PIG_IRON.get()).is(IronworksModule.PIG_IRON), "Pig iron is tagged as such");
        clearAbove(helper);
        helper.succeed();
    }

    /** docs/033：风口、出铁口、出渣口有点燃的模型，炉缸点着它们就跟着亮，停炉就灭。 */
    @GameTest(template = "empty", timeoutTicks = 200)
    public static void blastFurnaceWallPartsGlowWithTheHearth(GameTestHelper helper) {
        clearAbove(helper);
        BlastFurnaceBlockEntity furnace = blastFurnace(helper);
        FakePlayer player = player(helper);
        for (BlockPos part : List.of(TUYERE, TAP, NOTCH)) {
            helper.assertTrue(!helper.getBlockState(part).getValue(FurnacePartBlock.LIT), "Cold when built");
        }
        for (int round = 0; round < 3; round++) chargeRound(helper, player);
        use(helper, player, new ItemStack(Items.TORCH), CORE);
        furnace.stepSecond();
        helper.assertTrue(furnace.isLit(), "The furnace is lit");
        for (BlockPos part : List.of(TUYERE, TAP, NOTCH)) {
            helper.assertTrue(helper.getBlockState(part).getValue(FurnacePartBlock.LIT), "Glowing with the hearth: " + helper.getBlockState(part));
        }
        helper.assertTrue(helper.getBlockState(TUYERE).getValue(FurnacePartBlock.FACING) == Direction.EAST, "Facing is untouched");
        furnace.blowOut();
        for (BlockPos part : List.of(TUYERE, TAP, NOTCH)) {
            helper.assertTrue(!helper.getBlockState(part).getValue(FurnacePartBlock.LIT), "Dark again when blown out");
        }
        helper.succeed();
    }

    /** docs/033：焦炉里装的是什么看得出来——空、煤、焦。 */
    @GameTest(template = "empty")
    public static void cokeOvenShowsItsCharge(GameTestHelper helper) {
        clearAbove(helper);
        helper.setBlock(CORE, IronworksModule.BEEHIVE_OVEN.get());
        chamber(helper, CORE, Blocks.BRICKS.defaultBlockState(), 0);
        CokeOvenBlockEntity oven = helper.getBlockEntity(CORE);
        var charge = com.trtr.ironworks.LookBlocks.CokeOven.CHARGE;
        helper.assertTrue(helper.getBlockState(CORE).getValue(charge) == 0, "Empty oven");
        helper.assertTrue(oven.chargeCoal(), "Coal goes in");
        helper.assertTrue(helper.getBlockState(CORE).getValue(charge) == 1, "Coal in the oven: " + helper.getBlockState(CORE));
        for (int i = 0; i < 9; i++) oven.chargeCoal();
        helper.assertTrue(oven.ignite(), "Lit");
        for (int second = 0; second < Coking.COKING_SECONDS + 5; second++) oven.stepSecond();
        helper.assertTrue(oven.coke() > 0 && helper.getBlockState(CORE).getValue(charge) == 2, "Coke in the oven: " + helper.getBlockState(CORE));
        helper.succeed();
    }
}
