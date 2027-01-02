package com.trtr;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import com.mojang.authlib.GameProfile;
import com.trtr.block.BellowsBlock;
import com.trtr.bloomery.BloomeryBlockEntity;
import com.trtr.bloomery.BloomeryModule;
import com.trtr.bloomery.FurnaceDoorBlock;
import com.trtr.bloomery.IronOreBreakingRecipe;
import com.trtr.bloomery.TuyereBlock;
import com.trtr.chem.Element;
import com.trtr.chem.IronChemistry;
import com.trtr.chem.Mixture;
import com.trtr.chem.TRTRSubstances;
import com.trtr.component.Compositions;
import com.trtr.crafting.KilnRecipes;
import com.trtr.forge.ForgeModule;
import com.trtr.geology.GeoOres;
import com.trtr.lime.FurnaceCoreBlock;
import com.trtr.lime.LimeModule;
import com.trtr.process.BloomeryRules;
import com.trtr.process.BloomeryTrial;
import com.trtr.process.ChargeSheetRules;
import com.trtr.process.Ores;
import com.trtr.process.geo.OreType;
import com.trtr.settler.ChargeSheet;
import com.trtr.settler.ChargeSheets;
import com.trtr.settler.SettlerEntity;
import com.trtr.settler.SettlerModule;
import com.trtr.scene.BloomeryMenu;
import com.trtr.scene.BloomeryState;
import com.trtr.scene.ScenePayloads;
import com.trtr.settler.SmelterJob;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/**
 * 块炼炉接线测试（docs/013 M3b）。炉子都是在测试里现砌的：炉缸在 HEARTH，出渣口朝北、风口朝南、炉门朝西，
 * 底和四壁是砂浆砌砖。数值规则由 BloomeryRulesTest 覆盖；这里走的是方块、物品和玩家操作。
 */
@GameTestHolder(TRTR.MODID)
@PrefixGameTestTemplate(false)
public class BloomeryGameTests {
    private static final BlockPos HEARTH = new BlockPos(2, 1, 2);
    private static final BlockPos TAP = HEARTH.north();
    private static final BlockPos TUYERE = HEARTH.south();
    private static final BlockPos DOOR = HEARTH.west();
    private static final BlockPos BELLOWS = TUYERE.south();
    private static final BlockPos SPOUT = TAP.north();

    private static FakePlayer player(GameTestHelper helper) {
        FakePlayer player = new FakePlayer(helper.getLevel(), new GameProfile(UUID.randomUUID(), "bloomery-test"));
        player.setGameMode(GameType.SURVIVAL);
        player.getInventory().selected = 8; // keep the hand apart from where picked-up items land
        Vec3 origin = Vec3.atCenterOf(helper.absolutePos(new BlockPos(4, 1, 4)));
        player.setPos(origin.x, origin.y, origin.z);
        return player;
    }

    private static BlockHitResult hit(GameTestHelper helper, BlockPos relative) {
        BlockPos pos = helper.absolutePos(relative);
        return new BlockHitResult(new Vec3(pos.getX() + 0.5, pos.getY() + 0.75, pos.getZ() + 0.5), Direction.UP, pos, false);
    }

    /** Use the main-hand item (or an empty hand) on a block, the way a right click does when not sneaking. */
    private static void use(GameTestHelper helper, FakePlayer player, BlockPos relative, ItemStack held) {
        player.setItemInHand(InteractionHand.MAIN_HAND, held);
        BlockState state = helper.getBlockState(relative);
        BlockHitResult hit = hit(helper, relative);
        if (state.useItemOn(held, helper.getLevel(), player, InteractionHand.MAIN_HAND, hit)
                == ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION) {
            state.useWithoutItem(helper.getLevel(), player, hit);
        }
        player.getCooldowns().removeCooldown(held.getItem());
    }

    /** Press the leather bellows: the bellows block itself blows whatever BlastTarget stands at its nozzle (no event interception). */
    private static void pressBellows(GameTestHelper helper, FakePlayer player, BlockPos bellows) {
        player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
        var event = new PlayerInteractEvent.RightClickBlock(player, InteractionHand.MAIN_HAND, helper.absolutePos(bellows),
                hit(helper, bellows));
        NeoForge.EVENT_BUS.post(event);
        helper.assertTrue(!event.isCanceled(), "No module intercepts the bellows any more");
        helper.getBlockState(bellows).useWithoutItem(helper.getLevel(), player, hit(helper, bellows));
    }

    private static ItemStack craftedFrom(GameTestHelper helper, List<ItemStack> stacks) {
        List<ItemStack> slots = new ArrayList<>(stacks);
        while (slots.size() < 4) slots.add(ItemStack.EMPTY);
        CraftingInput input = CraftingInput.of(2, 2, slots);
        var matches = helper.getLevel().getRecipeManager().getAllRecipesFor(RecipeType.CRAFTING).stream()
                .filter(recipe -> recipe.value().matches(input, helper.getLevel())).toList();
        helper.assertTrue(matches.size() == 1, "Recipe must have exactly one match, got " + matches.stream().map(r -> r.id().toString()).toList());
        return matches.getFirst().value().assemble(input, helper.getLevel().registryAccess());
    }

    private static String key(Component component) {
        return component.getContents() instanceof TranslatableContents contents ? contents.getKey() : "";
    }

    /** The fifth argument of the status line is what the furnace is doing. */
    private static String stateKey(BloomeryBlockEntity furnace) {
        Component status = furnace.status();
        if (status.getContents() instanceof TranslatableContents contents && contents.getArgs().length == 5
                && contents.getArgs()[4] instanceof Component state) {
            return key(state);
        }
        return key(status);
    }

    private static BlockState mortared() {
        return LimeModule.MORTARED_BRICKS.get().defaultBlockState();
    }

    private static BlockState facing(BlockState state, Direction direction) {
        return state.setValue(FurnaceCoreBlock.FACING, direction);
    }

    /**
     * A shaft `height` blocks high around `hearth`: a floor, a ring of wall per level, the top open.
     * The tap hole goes in the north wall of the hearth; tuyeres and the door replace wall blocks afterwards.
     */
    private static BloomeryBlockEntity shaft(GameTestHelper helper, BlockPos hearth, int height, BlockState wall) {
        for (int dx = -1; dx <= 1; dx++) {
            for (int dz = -1; dz <= 1; dz++) {
                helper.setBlock(hearth.offset(dx, -1, dz), wall);
                for (int dy = 0; dy < height; dy++) {
                    if (dx != 0 || dz != 0) helper.setBlock(hearth.offset(dx, dy, dz), wall);
                }
            }
        }
        helper.setBlock(hearth.north(), facing(BloomeryModule.TAP_HOLE.get().defaultBlockState(), Direction.NORTH));
        return helper.getBlockEntity(hearth.north());
    }

    private static void tuyere(GameTestHelper helper, BlockPos hearth, Direction side) {
        helper.setBlock(hearth.relative(side), BloomeryModule.TUYERE.get().defaultBlockState().setValue(TuyereBlock.FACING, side));
    }

    /** The standard furnace of these tests: four high, one tuyere with a bellows, a door. */
    private static BloomeryBlockEntity standard(GameTestHelper helper, int height) {
        BloomeryBlockEntity furnace = shaft(helper, HEARTH, height, mortared());
        tuyere(helper, HEARTH, Direction.SOUTH);
        helper.setBlock(DOOR, BloomeryModule.DOOR.get().defaultBlockState().setValue(FurnaceDoorBlock.FACING, Direction.WEST));
        helper.setBlock(BELLOWS, TRTRBlocks.BELLOWS.get().defaultBlockState().setValue(BellowsBlock.FACING, Direction.NORTH));
        return furnace;
    }

    /**
     * One furnace-sized piece of roasted ore, made the way a player makes it: rich hematite as the geology module
     * drops it, roasted whole in a kiln at 900 K, then broken up in the crafting grid.
     */
    private static ItemStack roastedOre(GameTestHelper helper) {
        ItemStack lump = GeoOres.drop(OreType.HEMATITE, Ores.Grade.RICH);
        helper.assertTrue(lump.is(Items.RAW_IRON), "Rich hematite drops as raw iron");
        ItemStack roasted = KilnRecipes.result(lump, 900);
        helper.assertTrue(roasted != null && roasted.is(BloomeryModule.ROASTED_IRON_ORE.get()) && roasted.getCount() == 1,
                "Raw iron roasts in a kiln at 900 K, lump for lump");
        ItemStack pieces = craftedFrom(helper, List.of(roasted));
        helper.assertTrue(pieces.is(BloomeryModule.ROASTED_IRON_ORE.get()) && pieces.getCount() == 8, "and breaks into eight pieces: " + pieces);
        return pieces.copyWithCount(1);
    }

    /** Light six pieces of charcoal and preheat for a few minutes, all through the tap hole block. */
    private static void lightAndPreheat(GameTestHelper helper, FakePlayer player, BloomeryBlockEntity furnace, BlockPos tap) {
        for (int piece = 0; piece < 6; piece++) {
            use(helper, player, tap, new ItemStack(Items.CHARCOAL));
            helper.assertTrue(player.getMainHandItem().isEmpty() && furnace.shaft().layerCount() > 0, "Charcoal goes in as burden");
        }
        use(helper, player, tap, new ItemStack(Items.TORCH));
        helper.assertBlockProperty(tap, FurnaceCoreBlock.LIT, true);
        for (int i = 0; i < 400 && furnace.temperature() < 1050; i++) furnace.stepSecond();
        helper.assertTrue(furnace.temperature() >= 1050, "Preheated: " + furnace.temperature());
    }

    /** Fill the shaft with layers of `fuel` charcoal and `ore` ore, directly on the block entity. */
    private static void fill(BloomeryBlockEntity furnace, int fuel, int ore, ItemStack orePiece) {
        boolean full = false;
        for (int guard = 0; !full && guard < 100; guard++) {
            for (int i = 0; i < fuel && !full; i++) full = !furnace.charge(new ItemStack(Items.CHARCOAL));
            for (int i = 0; i < ore && !full; i++) full = !furnace.charge(orePiece);
        }
    }

    private static List<ItemStack> itemsNear(GameTestHelper helper, BlockPos relative, Item item) {
        return helper.getLevel().getEntitiesOfClass(ItemEntity.class, new AABB(helper.absolutePos(relative)).inflate(1.5)).stream()
                .map(ItemEntity::getItem).filter(stack -> stack.is(item)).toList();
    }

    /** Iron atoms in a mixture, whatever they are bound in. */
    private static double iron(Mixture mixture) {
        double atoms = 0;
        for (var entry : mixture.asMap().entrySet()) {
            atoms += entry.getKey().formula().atoms().getOrDefault(Element.FE, 0) * entry.getValue();
        }
        return atoms;
    }

    // ---- the hired smelter

    /**
     * 第二炉交给冶工：单子录得下隔着风口压的风箱，一只归一只；他在另一座朝向不同的炉子上照样一下不差。
     */
    @GameTest(template = "empty")
    public static void theSmelterBlowsTheBloomeryThroughItsTuyeresAsRecorded(GameTestHelper helper) {
        var level = helper.getLevel();
        SettlerGameTests.civ(helper, 2);
        SettlerGameTests.floor(helper, Blocks.DIRT);
        FakePlayer owner = SettlerGameTests.player(helper, "bloomery-owner");
        var settlement = SettlerGameTests.settlement(helper, owner);
        BlockPos hearth = new BlockPos(5, 2, 5);
        ItemStack ore = roastedOre(helper);

        // The player's batch: a few layers, two bellows, the eastern one worked twice as often as the southern.
        BloomeryBlockEntity furnace = shaft(helper, hearth, 3, mortared());
        BlockPos tap = hearth.north();
        for (Direction side : List.of(Direction.SOUTH, Direction.EAST)) {
            tuyere(helper, hearth, side);
            helper.setBlock(hearth.relative(side, 2), TRTRBlocks.BELLOWS.get().defaultBlockState().setValue(BellowsBlock.FACING, side.getOpposite()));
        }
        helper.assertTrue(furnace.operable(), "A working bloomery: " + furnace.scan().failure());
        ItemStack sheet = new ItemStack(SettlerModule.CHARGE_SHEET.get());
        SettlerGameTests.click(helper, owner, tap, sheet, Direction.NORTH);
        for (int i = 0; i < 2; i++) {
            SettlerGameTests.click(helper, owner, tap, new ItemStack(Items.CHARCOAL), Direction.NORTH);
            SettlerGameTests.click(helper, owner, tap, ore.copy(), Direction.NORTH);
        }
        SettlerGameTests.click(helper, owner, tap, new ItemStack(Items.TORCH), Direction.NORTH);
        List<java.util.Map<Long, Integer>> blown = new ArrayList<>();
        for (int second = 0; second < 90; second++) {
            if (second >= 60 && second % 5 == 0) SettlerGameTests.click(helper, owner, hearth.east(2), ItemStack.EMPTY, Direction.UP);
            if (second >= 60 && second % 10 == 0) SettlerGameTests.click(helper, owner, hearth.south(2), ItemStack.EMPTY, Direction.UP);
            blown.add(java.util.Map.copyOf(furnace.shaft().blastTimers()));
            furnace.stepSecond();
            ChargeSheets.furnaceSecond(level, helper.absolutePos(tap));
        }
        SettlerGameTests.click(helper, owner, tap, sheet, Direction.NORTH);
        ChargeSheet written = sheet.get(SettlerModule.SHEET.get());
        helper.assertTrue(written != null && written.ops().stream().filter(op -> op.kind() == ChargeSheetRules.Kind.PUMP).count() == 9,
                "Nine strokes of the bellows are on the sheet: " + written);
        double heat = furnace.temperature();
        int layers = furnace.shaft().layerCount();

        // The same sheet on a furnace that faces east: its tuyeres stand a quarter turn further round.
        for (BlockPos pos : BlockPos.betweenClosed(hearth.offset(-2, -1, -2), hearth.offset(2, 3, 2))) helper.setBlock(pos, Blocks.AIR);
        SettlerGameTests.floor(helper, Blocks.DIRT);
        shaft(helper, hearth, 3, mortared());
        helper.setBlock(hearth.north(), mortared());
        BlockPos station = hearth.east();
        helper.setBlock(station, facing(BloomeryModule.TAP_HOLE.get().defaultBlockState(), Direction.EAST));
        for (Direction side : List.of(Direction.WEST, Direction.SOUTH)) {
            tuyere(helper, hearth, side);
            helper.setBlock(hearth.relative(side, 2), TRTRBlocks.BELLOWS.get().defaultBlockState().setValue(BellowsBlock.FACING, side.getOpposite()));
        }
        BloomeryBlockEntity second = helper.getBlockEntity(station);
        helper.assertTrue(second.operable(), "The second bloomery works: " + second.scan().failure());
        SettlerEntity smelter = SettlerGameTests.settler(helper, settlement);
        helper.assertTrue(SettlerGameTests.assign(helper, owner, smelter, station) == null, "A smelter takes the tap hole for his post");
        smelter.giveSheet(sheet.copy());
        SettlerGameTests.stock(helper, new ItemStack(Items.CHARCOAL, 2), ore.copyWithCount(2), new ItemStack(Items.TORCH));
        SettlerGameTests.work(helper, smelter);
        helper.assertTrue(SmelterJob.running(smelter), "He has lit it");
        java.util.Map<Long, Long> turned = java.util.Map.of(
                helper.absolutePos(hearth.east()).asLong(), helper.absolutePos(hearth.south()).asLong(),
                helper.absolutePos(hearth.south()).asLong(), helper.absolutePos(hearth.west()).asLong());
        for (int i = 0; i < 90; i++) {
            java.util.Map<Long, Integer> expected = new java.util.HashMap<>();
            blown.get(i).forEach((at, left) -> expected.put(turned.get(at), left));
            helper.assertTrue(expected.equals(second.shaft().blastTimers()), "Second " + i + ": " + second.shaft().blastTimers() + ", the player had " + expected);
            second.stepSecond();
            ChargeSheets.furnaceSecond(level, helper.absolutePos(station));
        }
        helper.assertTrue(second.shaft().layerCount() == layers && Math.abs(second.temperature() - heat) < 1e-6,
                "The same fire and the same burden: " + second.temperature() + " / " + heat);
        SettlerGameTests.finish(helper, settlement);
    }

    // ---- slag

    @GameTest(template = "empty")
    public static void untappedSlagChokesTheTuyereAndFreezes(GameTestHelper helper) {
        FakePlayer player = player(helper);
        BloomeryBlockEntity furnace = standard(helper, 4);
        lightAndPreheat(helper, player, furnace, TAP);
        fill(furnace, 1, 1, roastedOre(helper));
        int filled = furnace.shaft().layerCount();
        int second = 0;
        for (; second < 400 && !furnace.shaft().choked(); second++) {
            if (second % 5 == 0) pressBellows(helper, player, BELLOWS);
            furnace.stepSecond();
        }
        helper.assertTrue(furnace.shaft().choked() && furnace.shaft().layerCount() > 2,
                "Without tapping the slag reaches the tuyere with burden still up: " + furnace.shaft().layerCount() + " of " + filled + " after " + second + " s");
        helper.assertTrue(stateKey(furnace).equals("message.trtr.bloomery.state.choked"), "The status says so: " + stateKey(furnace));
        int stuck = furnace.shaft().layerCount();
        for (int i = 0; i < 120; i++) {
            if (i % 5 == 0) pressBellows(helper, player, BELLOWS);
            furnace.stepSecond();
        }
        helper.assertTrue(furnace.shaft().layerCount() == stuck, "The blast no longer gets in and nothing descends");
        helper.assertTrue(furnace.temperature() < BloomeryRules.SLAG_FREEZE_K, "The hearth has cooled: " + furnace.temperature());
        use(helper, player, TAP, new ItemStack(Items.STICK));
        helper.assertTrue(furnace.shaft().choked() && itemsNear(helper, SPOUT, TRTRItems.SLAG.get()).isEmpty(), "Frozen slag will not run");

        // The way out: open the door and rake everything out. Nothing is lost.
        double iron = furnace.shaft().ironCharged();
        use(helper, player, DOOR, ItemStack.EMPTY);
        helper.assertBlockProperty(DOOR, FurnaceDoorBlock.OPEN, true);
        helper.assertTrue(stateKey(furnace).equals("message.trtr.bloomery.state.choked"), "Still choked");
        use(helper, player, DOOR, new ItemStack(Items.STICK));
        helper.assertTrue(furnace.shaft().layerCount() == 0 && !furnace.hasBloom() && furnace.shaft().slag().isEmpty(), "Raked clean");
        BlockPos pile = DOOR.west();
        double found = 0;
        for (ItemEntity entity : helper.getLevel().getEntitiesOfClass(ItemEntity.class, new AABB(helper.absolutePos(pile)).inflate(1.5))) {
            found += iron(Compositions.of(entity.getItem())) * entity.getItem().getCount();
        }
        helper.assertTrue(Math.abs(found - iron) < 0.2, "Every mol of iron charged comes back out: " + iron + " vs " + found);
        helper.assertTrue(!itemsNear(helper, pile, ForgeModule.IRON_BLOOM.get()).isEmpty(), "among it the half-made bloom");
        helper.assertTrue(!itemsNear(helper, pile, Items.CHARCOAL).isEmpty(), "and the unburnt charcoal");
        helper.succeed();
    }

    // ---- ores

    @GameTest(template = "empty")
    public static void ironOresAreKnownByCompositionRoastedAndBrokenWithoutLoss(GameTestHelper helper) {
        // Every iron ore of the geology module: recognised, roasted lump for lump, broken into portions, nothing lost.
        for (OreType type : new OreType[] {OreType.HEMATITE, OreType.BOG_IRON, OreType.GOSSAN, OreType.MAGNETITE,
                OreType.BANDED_IRON, OreType.SIDERITE}) {
            ItemStack lump = GeoOres.drop(type, Ores.Grade.MEDIUM);
            helper.assertTrue(BloomeryModule.chargeKind(lump) == BloomeryRules.Kind.ORE, type.key() + " is an iron ore");
            helper.assertTrue(!BloomeryModule.isRoasted(lump) && BloomeryModule.reducibility(lump) == BloomeryRules.RAW_REDUCIBILITY,
                    type.key() + " is raw as mined");
            ItemStack stack = lump.copyWithCount(3);
            helper.assertTrue(KilnRecipes.accepts(stack) && KilnRecipes.result(stack, 500) == null, "Too cool a kiln changes nothing");
            ItemStack roasted = KilnRecipes.result(stack, 900);
            helper.assertTrue(roasted.is(BloomeryModule.ROASTED_IRON_ORE.get()) && roasted.getCount() == 3, "Three in, three out");
            Mixture before = Compositions.of(lump), after = Compositions.of(roasted);
            helper.assertTrue(Math.abs(iron(before) - iron(after)) < 0.01, type.key() + " keeps its iron in the kiln");
            helper.assertTrue(!after.contains(IronChemistry.GOETHITE) && !after.contains(IronChemistry.SIDERITE)
                    && !after.contains(TRTRSubstances.MAGNETITE) && !after.contains(IronChemistry.PHOSPHORUS),
                    type.key() + " roasts to hematite: " + after.components());
            helper.assertTrue(KilnRecipes.finished(roasted) && BloomeryModule.reducibility(roasted) == 1.0, "Roasted once is enough");
            // Raw or roasted, a lump breaks into portions of the same item; the pieces add up to the lump.
            for (ItemStack whole : List.of(lump, roasted.copyWithCount(1))) {
                helper.assertTrue(IronOreBreakingRecipe.breakable(whole), type.key() + " comes as a lump");
                ItemStack pieces = craftedFrom(helper, List.of(whole));
                helper.assertTrue(pieces.is(whole.getItem()) && pieces.getCount() == BloomeryRules.portions(Compositions.of(whole))
                        && pieces.getCount() >= 2, type.key() + " breaks into portions: " + pieces);
                helper.assertTrue(Math.abs(iron(Compositions.of(pieces)) * pieces.getCount() - iron(Compositions.of(whole))) < 0.02,
                        "No iron is made or lost by breaking " + type.key() + ": " + Compositions.of(whole).asMap() + " -> " + pieces.getCount() + " x " + Compositions.of(pieces).asMap());
                helper.assertTrue(!IronOreBreakingRecipe.breakable(pieces), "A piece does not break again");
                helper.assertTrue(BloomeryModule.isRoasted(pieces) == BloomeryModule.isRoasted(whole), "Breaking does not roast");
            }
        }
        // Bog iron keeps its phosphorus through the kiln, as the oxide.
        ItemStack bog = KilnRecipes.result(GeoOres.drop(OreType.BOG_IRON, Ores.Grade.MEDIUM), 900);
        helper.assertTrue(Math.abs(Compositions.of(bog).amountOf(IronChemistry.PHOSPHORUS_PENTOXIDE)
                - 2 * OreType.BOG_IRON.mediumMol("phosphorus")) < 2e-3, "The phosphorus is still there");

        // The furnace takes the pieces, raw ones too, and refuses lumps.
        BloomeryBlockEntity furnace = standard(helper, 4);
        ItemStack rawLump = GeoOres.drop(OreType.HEMATITE, Ores.Grade.RICH);
        ItemStack rawPiece = craftedFrom(helper, List.of(rawLump)).copyWithCount(1);
        helper.assertTrue(furnace.charge(new ItemStack(Items.CHARCOAL)) && !furnace.charge(rawLump) && furnace.charge(rawPiece),
                "Pieces go in, lumps do not");
        helper.assertTrue(furnace.shaft().layers().getFirst().reducibility() == BloomeryRules.RAW_REDUCIBILITY, "Unroasted ore is charged as such");
        // Any item whose composition is an iron ore is accepted, here crushed ore carrying siderite.
        ItemStack ground = Compositions.with(TRTRItems.ORE_CONCENTRATE.get(), BloomeryRules.magnetiteOre());
        helper.assertTrue(BloomeryModule.chargeKind(ground) == BloomeryRules.Kind.ORE && BloomeryModule.reducibility(ground) == 1.0
                && KilnRecipes.result(ground, 900) == null, "Ground magnetite concentrate is charged as it is");
        ItemStack siderite = Compositions.with(TRTRItems.CRUSHED_ORE.get(), BloomeryRules.sideriteOre());
        helper.assertTrue(BloomeryModule.chargeKind(siderite) == BloomeryRules.Kind.ORE, "Siderite ore is recognised by composition");
        ItemStack calcined = KilnRecipes.result(siderite, 900);
        helper.assertTrue(calcined.is(BloomeryModule.ROASTED_IRON_ORE.get())
                && !Compositions.of(calcined).contains(IronChemistry.SIDERITE), "and roasts to hematite");
        // Copper ores keep going through the M2 rules; ore packed with charcoal is the dressing module's.
        ItemStack malachite = new ItemStack(TRTRItems.MALACHITE_CHUNK.get());
        helper.assertTrue(BloomeryModule.chargeKind(malachite) == null && !IronOreBreakingRecipe.breakable(malachite), "Malachite is not an iron ore");
        ItemStack crushed = Compositions.with(TRTRItems.CRUSHED_ORE.get(), Ores.malachite(Ores.Grade.RICH));
        ItemStack fired = KilnRecipes.result(crushed, 900);
        helper.assertTrue(fired != null && fired.is(TRTRItems.CRUSHED_ORE.get()), "Crushed copper ore still roasts as before");
        ItemStack packed = Compositions.with(TRTRItems.CRUSHED_ORE.get(),
                BloomeryRules.richHematite().plus(TRTRSubstances.CARBON, 10));
        ItemStack magnetised = KilnRecipes.result(packed, 900);
        helper.assertTrue(magnetised == null || !magnetised.is(BloomeryModule.ROASTED_IRON_ORE.get()),
                "A reducing pack is not roasted to hematite here");
        helper.succeed();
    }

    private static void touch(ServerPlayer player, int part, int button, ItemStack carried) {
        BloomeryMenu menu = (BloomeryMenu) player.containerMenu;
        menu.setCarried(carried);
        menu.act(player, new ScenePayloads.Act(menu.containerId, part, button, false, 0, new byte[0]));
        menu.broadcastChanges();
    }

    /** From an empty furnace to a bloom in the tongs with nothing but the screen, and the trial said beforehand what would come out. */
    @GameTest(template = "empty", timeoutTicks = 600)
    public static void aBloomIsMadeFromTheScreen(GameTestHelper helper) {
        BloomeryBlockEntity furnace = standard(helper, 4);
        ServerPlayer player = TestPlayers.survivor(helper, "bloomery-screen");
        player.setPos(Vec3.atBottomCenterOf(helper.absolutePos(new BlockPos(4, 1, 1))));
        player.getInventory().setItem(20, new ItemStack(Items.TORCH));
        player.getInventory().setItem(21, new ItemStack(ForgeModule.WOODEN_TONGS.get()));
        player.getInventory().setItem(22, new ItemStack(Items.STICK));
        helper.assertTrue(furnace.open(player) && player.containerMenu instanceof BloomeryMenu, "An empty hand opens the furnace");
        BloomeryMenu menu = (BloomeryMenu) player.containerMenu;

        BloomeryTrial.Plan warming = null;
        ItemStack charcoal = new ItemStack(Items.CHARCOAL, 64), ore = roastedOre(helper).copyWithCount(64);
        touch(player, BloomeryMenu.COLUMN, 1, charcoal);
        helper.assertTrue(furnace.shaft().layers().getFirst().fuel() == 1 && charcoal.getCount() == 63, "The right button puts in one piece");
        for (int guard = 0; guard < 8 && (warming = menu.bloomery().trial()).charcoal() > 0; guard++) touch(player, BloomeryMenu.COLUMN, 0, charcoal);
        helper.assertTrue(warming.state() == BloomeryTrial.State.HEATING && warming.charcoal() == 0, "Charcoal enough to warm the furnace: " + warming);
        for (int i = 0; i < 2; i++) touch(player, BloomeryMenu.COLUMN, 0, charcoal);
        touch(player, BloomeryMenu.HEARTH, 0, ItemStack.EMPTY);
        helper.assertTrue(furnace.isLit(), "Lit with the torch that is carried");
        for (int second = 0; second < 400 && furnace.temperature() < 1050; second++) furnace.stepSecond();
        while (furnace.shaft().layerCount() < 15) {
            touch(player, BloomeryMenu.COLUMN, 0, charcoal);
            touch(player, BloomeryMenu.COLUMN, 0, ore);
        }
        helper.assertTrue(furnace.shaft().layers().getLast().fuel() == 2 && furnace.shaft().layers().getLast().ore() == 2, "The left button fills the layer");

        // What the client reads back is the same furnace, and the trial run on it tells what this one will do.
        BloomeryTrial.Plan plan = BloomeryState.read(menu.bloomery().write()).trial();
        helper.assertTrue(plan.state() == BloomeryTrial.State.GOOD && plan.firstTap() > 0, "A good bloom is foretold: " + plan);
        int seconds = 0;
        for (; seconds < 900 && furnace.shaft().layerCount() > 0; seconds++) {
            if (seconds % 5 == 0) {
                helper.setBlock(BELLOWS, helper.getBlockState(BELLOWS).setValue(com.trtr.block.Bellows.BAG, com.trtr.block.Bellows.Bag.FULL));
                touch(player, BloomeryMenu.BELLOWS, 0, ItemStack.EMPTY);
            }
            furnace.stepSecond();
            if (furnace.shaft().slagLevel() >= BloomeryTrial.TAP_AT && furnace.temperature() >= BloomeryRules.SLAG_FREEZE_K) {
                touch(player, BloomeryMenu.NOTCH, 0, ItemStack.EMPTY);
                helper.assertTrue(furnace.shaft().slag().isEmpty(), "The slag runs out at a prod with the stick");
            }
        }
        helper.assertTrue(Math.abs(seconds - plan.seconds()) <= 15, "The burden takes as long as foretold: " + seconds + " s, " + plan);
        double iron = furnace.shaft().bloomIronMol();
        helper.assertTrue(Math.abs(iron - plan.ironMol()) < 0.03 * plan.ironMol(), "and gives the iron foretold: " + iron + ", " + plan);

        touch(player, BloomeryMenu.HEARTH, 0, ItemStack.EMPTY);
        helper.assertTrue(furnace.hasBloom(), "The bloom stays behind the shut door");
        touch(player, BloomeryMenu.DOOR, 0, ItemStack.EMPTY);
        helper.assertBlockProperty(DOOR, FurnaceDoorBlock.OPEN, true);
        touch(player, BloomeryMenu.HEARTH, 0, ItemStack.EMPTY);
        ItemStack tongs = player.getInventory().getItem(21);
        helper.assertTrue(!furnace.hasBloom() && com.trtr.forge.TongsItem.held(tongs).is(ForgeModule.IRON_BLOOM.get()), "The hot bloom is in the tongs: " + tongs);
        touch(player, BloomeryMenu.DOOR, 0, ItemStack.EMPTY);
        helper.assertBlockProperty(DOOR, FurnaceDoorBlock.OPEN, false);
        player.closeContainer();
        helper.succeed();
    }
}
