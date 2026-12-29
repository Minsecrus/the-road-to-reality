package com.trtr;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import com.mojang.authlib.GameProfile;
import com.trtr.block.BellowsBlock;
import com.trtr.bloomery.BloomeryBlockEntity;
import com.trtr.bloomery.BloomeryEvents;
import com.trtr.bloomery.BloomeryModule;
import com.trtr.bloomery.FurnaceDoorBlock;
import com.trtr.bloomery.IronOreBreakingRecipe;
import com.trtr.bloomery.TuyereBlock;
import com.trtr.bloomery.TuyereBlockEntity;
import com.trtr.chem.Element;
import com.trtr.chem.IronChemistry;
import com.trtr.chem.IronProperties;
import com.trtr.chem.Mixture;
import com.trtr.chem.TRTRSubstances;
import com.trtr.civ.Civilization;
import com.trtr.civ.Milestone;
import com.trtr.component.Compositions;
import com.trtr.crafting.KilnRecipes;
import com.trtr.forge.ForgeAnvilBlockEntity;
import com.trtr.forge.ForgeHearthBlockEntity;
import com.trtr.forge.ForgeModule;
import com.trtr.forge.TongsItem;
import com.trtr.forge.ToolKind;
import com.trtr.forge.Workpieces;
import com.trtr.geology.GeoOres;
import com.trtr.lime.FurnaceCoreBlock;
import com.trtr.lime.LimeModule;
import com.trtr.multiblock.MasonryScan;
import com.trtr.multiblock.MasonryTags;
import com.trtr.power.BlastReceiver;
import com.trtr.process.BloomeryRules;
import com.trtr.process.BloomeryRules.Outcome;
import com.trtr.process.CivLedger;
import com.trtr.process.ForgeHeat;
import com.trtr.process.Forging;
import com.trtr.process.Ores;
import com.trtr.process.ShaftFurnace;
import com.trtr.process.geo.OreType;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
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
    private static final BlockPos ANVIL = new BlockPos(6, 1, 6);
    private static final BlockPos FORGE = new BlockPos(6, 1, 3);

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

    private static ItemStack crafted(GameTestHelper helper, Item... items) {
        List<ItemStack> slots = new ArrayList<>();
        for (Item item : items) slots.add(item == null ? ItemStack.EMPTY : new ItemStack(item));
        return craftedFrom(helper, slots);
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

    /** Light a piece of charcoal and preheat for a minute, all through the tap hole block. */
    private static void lightAndPreheat(GameTestHelper helper, FakePlayer player, BloomeryBlockEntity furnace, BlockPos tap) {
        use(helper, player, tap, new ItemStack(Items.CHARCOAL));
        helper.assertTrue(player.getMainHandItem().isEmpty() && furnace.shaft().layerCount() == 1, "Charcoal goes in as burden");
        use(helper, player, tap, new ItemStack(Items.TORCH));
        helper.assertBlockProperty(tap, FurnaceCoreBlock.LIT, true);
        for (int i = 0; i < 60; i++) furnace.stepSecond();
        helper.assertTrue(furnace.temperature() > 1250, "Preheated: " + furnace.temperature());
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

    // ---- recipes

    @GameTest(template = "empty")
    public static void bloomeryRecipesAreUniqueAndHandCraftable(GameTestHelper helper) {
        Item brick = Items.BRICK;
        helper.assertTrue(crafted(helper, brick, brick, brick, Items.STICK).is(BloomeryModule.TAP_HOLE_ITEM.get()), "Tap hole");
        helper.assertTrue(crafted(helper, brick, brick, brick, LimeModule.FIRECLAY_BALL.get()).is(BloomeryModule.TUYERE_ITEM.get()), "Tuyere");
        helper.assertTrue(crafted(helper, brick, brick, brick, LimeModule.LIME_MORTAR.get()).is(BloomeryModule.DOOR_ITEM.get()), "Door brick");
        ItemStack flux = crafted(helper, LimeModule.QUICKLIME.get());
        helper.assertTrue(flux.is(BloomeryModule.LIME_FLUX.get()) && flux.getCount() == 16, "One quicklime crushes to sixteen flux");
        // Sixteen pieces of flux hold exactly the lime of one piece of quicklime.
        helper.assertTrue(Math.abs(16 * Compositions.of(flux).amountOf(TRTRSubstances.CALCIUM_OXIDE)
                - Compositions.of(new ItemStack(LimeModule.QUICKLIME.get())).amountOf(TRTRSubstances.CALCIUM_OXIDE)) < 1e-6, "No lime is made or lost");
        helper.succeed();
    }

    // ---- the whole chain

    @GameTest(template = "empty")
    public static void fourHighShaftSmeltsRoastedOreIntoABloomThatForgesIntoBars(GameTestHelper helper) {
        FakePlayer player = player(helper);
        BloomeryBlockEntity furnace = standard(helper, 4);
        MasonryScan scan = furnace.scan();
        helper.assertTrue(scan.valid() && scan.height() == 4 && scan.volume() == 4 && scan.openTop(), "Four-high open shaft: " + scan.failure());
        helper.assertTrue(scan.mortared() && scan.openings() == 2, "Mortared, with a tuyere and a door in the wall");
        helper.assertTrue(BloomeryBlockEntity.find(helper.getLevel(), helper.absolutePos(TUYERE)) == furnace, "The tuyere finds its furnace");

        ItemStack ore = roastedOre(helper);
        helper.assertTrue(BloomeryModule.reducibility(ore) == 1.0
                && BloomeryModule.reducibility(new ItemStack(Items.RAW_IRON)) < 1.0, "Roasting is what makes ore reducible");
        lightAndPreheat(helper, player, furnace, TAP);
        ItemStack lump = KilnRecipes.result(new ItemStack(Items.RAW_IRON), 900);
        use(helper, player, TAP, lump);
        helper.assertTrue(lump.getCount() == 1 && furnace.shaft().layerCount() == 1, "A whole lump of ore is too big to charge");

        // Charging: by hand at the tap hole, at the tuyere, and thrown into the mouth.
        use(helper, player, TAP, new ItemStack(Items.CHARCOAL));
        ItemStack inHand = ore.copyWithCount(3);
        use(helper, player, TAP, inHand);
        helper.assertTrue(inHand.getCount() == 2 && furnace.shaft().layerCount() == 1, "Ore joins the charcoal as one layer");
        use(helper, player, TUYERE, new ItemStack(Items.CHARCOAL));
        use(helper, player, TUYERE, inHand);
        helper.assertTrue(inHand.getCount() == 1 && furnace.shaft().layerCount() == 2, "Charging works at the tuyere too");
        use(helper, player, TAP, new ItemStack(Items.SAND));
        helper.assertTrue(player.getMainHandItem().getCount() == 1 && furnace.shaft().layerCount() == 2, "Sand is no charge");
        Vec3 mouth = Vec3.atCenterOf(helper.absolutePos(HEARTH.above(3)));
        helper.getLevel().addFreshEntity(new ItemEntity(helper.getLevel(), mouth.x, mouth.y, mouth.z, new ItemStack(Items.CHARCOAL)));
        furnace.stepSecond();
        helper.getLevel().addFreshEntity(new ItemEntity(helper.getLevel(), mouth.x, mouth.y, mouth.z, ore.copyWithCount(1)));
        furnace.stepSecond();
        helper.assertTrue(furnace.shaft().layerCount() == 3, "Thrown charcoal and ore are taken in as the next layer");
        helper.assertTrue(itemsNear(helper, HEARTH.above(3), Items.CHARCOAL).isEmpty(), "and are gone from the shaft");
        fill(furnace, 1, 1, ore);
        helper.assertTrue(furnace.shaft().layerCount() == 16, "Four layers to the block: " + furnace.shaft().layerCount());
        use(helper, player, TAP, new ItemStack(Items.CHARCOAL));
        helper.assertTrue(player.getMainHandItem().getCount() == 1, "A full shaft takes no more");
        double charged = furnace.shaft().ironCharged();

        // Blast and tapping.
        int taps = 0, slagLumps = 0;
        for (int second = 0; second < 600 && furnace.shaft().layerCount() > 0; second++) {
            if (second % 5 == 0) pressBellows(helper, player, BELLOWS);
            furnace.stepSecond();
            if (second == 30) {
                helper.assertTrue(furnace.temperature() > 1500 && stateKey(furnace).equals("message.trtr.bloomery.state.blast"),
                        "One bellows brings the tuyere to 1550 K: " + furnace.temperature());
                helper.assertTrue(furnace.shaft().layerCount() == 15, "A layer has gone down in the first 30 s of blast");
            }
            if (furnace.shaft().slagLevel() > 0.7) {
                use(helper, player, TAP, new ItemStack(Items.STICK));
                helper.assertTrue(furnace.shaft().slag().isEmpty(), "Poking the tap hole runs the slag out");
                taps++;
            }
        }
        helper.assertTrue(furnace.shaft().layerCount() == 0, "The burden has run through");
        helper.assertTrue(taps >= 2, "A four-high charge needs tapping more than once, tapped " + taps);
        use(helper, player, TAP, new ItemStack(Items.STICK));
        double slagIron = 0;
        for (ItemStack slag : itemsNear(helper, SPOUT, TRTRItems.SLAG.get())) {
            Mixture composition = Compositions.of(slag);
            helper.assertTrue(composition.contains(IronChemistry.FAYALITE), "The slag carries its composition: fayalite");
            slagIron += iron(composition) * slag.getCount();
            slagLumps += slag.getCount();
        }
        helper.assertTrue(slagLumps >= taps && furnace.shaft().slag().isEmpty(), "Slag lumps lie outside the tap hole: " + slagLumps);

        // The bloom.
        double recovery = furnace.shaft().recovery();
        // Rich hematite as mined carries more gangue than the reference charge of docs/013 (50% at this height).
        helper.assertTrue(Math.abs(recovery - 0.46) < 0.04, "A four-high shaft recovers a little under half the iron, got " + recovery);
        helper.assertTrue(furnace.shaft().outcome() == Outcome.WROUGHT, "One charcoal to one ore gives wrought iron");
        helper.assertTrue(stateKey(furnace).equals("message.trtr.bloomery.state.done"), "The status says the bloom is ready");
        double bloomIron = furnace.shaft().bloomIronMol();
        // Iron is conserved: bloom + slag still in the furnace + slag tapped = iron charged.
        double inBloom = iron(furnace.shaft().rawBloom());
        helper.assertTrue(Math.abs(inBloom + slagIron - charged) < 0.1, "Iron in = iron out: " + charged + " vs " + (inBloom + slagIron));

        int civBefore = Civilization.level(player), worldBefore = Civilization.level(helper.getLevel());
        List<ItemStack> first = new ArrayList<>();
        java.util.function.BiConsumer<net.minecraft.world.entity.player.Player, ItemStack> hook = (who, bloom) -> first.add(bloom);
        BloomeryEvents.FIRST_BLOOM.add(hook);
        ItemStack tongs = new ItemStack(ForgeModule.IRON_TONGS.get());
        use(helper, player, DOOR, tongs);
        helper.assertBlockProperty(DOOR, FurnaceDoorBlock.OPEN, true);
        helper.assertTrue(TongsItem.held(tongs).isEmpty(), "The first click only opens the door");
        player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
        helper.assertTrue(furnace.takeBloom(player, InteractionHand.MAIN_HAND).isEmpty() && furnace.hasBloom(),
                "A glowing bloom cannot be taken with bare hands");
        use(helper, player, DOOR, tongs);
        ItemStack bloom = TongsItem.held(tongs);
        helper.assertTrue(bloom.is(ForgeModule.IRON_BLOOM.get()) && !furnace.hasBloom(), "Tongs lift the bloom out through the door");
        helper.assertTrue(first.size() == 1, "The first-bloom hook fires");
        helper.assertTrue(Civilization.level(player) >= Milestone.WROUGHT_IRON.level(), "The first bloom opens the iron age");
        Civilization.set(helper.getLevel().getServer(), Civilization.scopeOf(player), civBefore);
        Civilization.set(helper.getLevel().getServer(), CivLedger.SERVER, worldBefore);
        use(helper, player, DOOR, tongs);
        helper.assertTrue(first.size() == 1 && TongsItem.held(tongs).getCount() == 1, "and there is no second bloom");
        BloomeryEvents.FIRST_BLOOM.remove(hook);
        long now = helper.getLevel().getGameTime();
        helper.assertTrue(Workpieces.zone(bloom, now) == ForgeHeat.Zone.WELD, "It comes out at welding heat");
        helper.assertTrue(Math.abs(Workpieces.slag(bloom) - Forging.BLOOM_SLAG_PERCENT) < 5, "About a quarter slag: " + Workpieces.slag(bloom));
        helper.assertTrue(Math.abs(IronProperties.ironMol(Compositions.of(bloom)) - bloomIron) < 0.01, "The bloom carries all the iron");
        helper.assertTrue(IronProperties.carbonPercent(Compositions.of(bloom)) < 0.1, "Wrought iron: C < 0.1%");

        // Onto the anvil, and worked down into bars by the forge module.
        helper.setBlock(ANVIL, ForgeModule.IRON_ANVIL.get());
        ForgeAnvilBlockEntity anvil = helper.getBlockEntity(ANVIL);
        use(helper, player, ANVIL, tongs);
        helper.assertTrue(anvil.piece().is(ForgeModule.IRON_BLOOM.get()), "The bloom lies on the anvil");
        ItemStack hammer = new ItemStack(ToolKind.HAMMER.tool());
        int blows = 0;
        while (anvil.piece().is(ForgeModule.IRON_BLOOM.get()) && blows < 20) {
            use(helper, player, ANVIL, hammer);
            blows++;
        }
        ItemStack bars = anvil.piece();
        int expected = (int) Math.floor(bloomIron / Forging.BAR_MOL + 1e-9);
        helper.assertTrue(bars.is(ForgeModule.WROUGHT_IRON_BAR.get()) && bars.getCount() == expected && expected >= 2,
                "Welding blows turn " + bloomIron + " mol of bloom iron into " + expected + " bars, got " + bars + " after " + blows);
        helper.assertTrue(Workpieces.slag(bars) < Forging.BAR_SLAG_PERCENT, "Bar-grade iron");
        helper.succeed();
    }

    /** Iron atoms in a mixture, whatever they are bound in. */
    private static double iron(Mixture mixture) {
        double atoms = 0;
        for (var entry : mixture.asMap().entrySet()) {
            atoms += entry.getKey().formula().atoms().getOrDefault(Element.FE, 0) * entry.getValue();
        }
        return atoms;
    }

    // ---- height

    private static double runStandard(GameTestHelper helper, FakePlayer player, BloomeryBlockEntity furnace, BlockPos hearth) {
        BlockPos tap = hearth.north();
        tuyere(helper, hearth, Direction.SOUTH);
        TuyereBlockEntity tuyere = helper.getBlockEntity(hearth.south());
        lightAndPreheat(helper, player, furnace, tap);
        fill(furnace, 1, 1, new ItemStack(BloomeryModule.ROASTED_IRON_ORE.get()));
        helper.assertTrue(furnace.shaft().layerCount() == ShaftFurnace.capacity(furnace.height()), "Filled to capacity");
        for (int second = 0; second < 900 && furnace.shaft().layerCount() > 0; second++) {
            if (second % 5 == 0) tuyere.pump();
            furnace.stepSecond();
            if (furnace.shaft().slagLevel() > 0.7) furnace.tap(player);
        }
        helper.assertTrue(furnace.shaft().layerCount() == 0, "Ran through");
        return furnace.shaft().recovery();
    }

    @GameTest(template = "empty")
    public static void tallerShaftRecoversMoreIron(GameTestHelper helper) {
        FakePlayer player = player(helper);
        BlockPos low = new BlockPos(2, 1, 2), high = new BlockPos(6, 1, 6);
        BloomeryBlockEntity three = shaft(helper, low, 3, mortared());
        BloomeryBlockEntity five = shaft(helper, high, 5, mortared());
        helper.assertTrue(three.scan().height() == 3 && five.scan().height() == 5, "Heights 3 and 5");
        double short_ = runStandard(helper, player, three, low);
        double tall = runStandard(helper, player, five, high);
        helper.assertTrue(Math.abs(short_ - 0.35) < 0.04, "Height 3 recovers about 35%, got " + short_);
        helper.assertTrue(Math.abs(tall - 0.60) < 0.04, "Height 5 recovers about 60%, got " + tall);
        helper.assertTrue(tall > short_ + 0.15, "The taller shaft wins clearly");
        helper.assertTrue(five.shaft().bloomIronMol() > 2 * three.shaft().bloomIronMol(), "and its bloom is more than twice as heavy");
        helper.succeed();
    }

    // ---- slag

    @GameTest(template = "empty")
    public static void untappedSlagChokesTheTuyereAndFreezes(GameTestHelper helper) {
        FakePlayer player = player(helper);
        BloomeryBlockEntity furnace = standard(helper, 4);
        lightAndPreheat(helper, player, furnace, TAP);
        fill(furnace, 1, 1, roastedOre(helper));
        int second = 0;
        for (; second < 400 && !furnace.shaft().choked(); second++) {
            if (second % 5 == 0) pressBellows(helper, player, BELLOWS);
            furnace.stepSecond();
        }
        helper.assertTrue(furnace.shaft().choked() && furnace.shaft().layerCount() > 4,
                "Without tapping the slag reaches the tuyere with most of the burden still up: " + furnace.shaft().layerCount());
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

    // ---- cast iron

    @GameTest(template = "empty")
    public static void overFuelledHotRunGivesPigIronThatTheForgeRefuses(GameTestHelper helper) {
        FakePlayer player = player(helper);
        // 1650 K is past what red brick stands for a whole run (docs/013 炉体耐温): this furnace is of refractory brick.
        BloomeryBlockEntity furnace = shaft(helper, HEARTH, 4, LimeModule.MORTARED_REFRACTORY_BRICKS.get().defaultBlockState());
        for (Direction side : List.of(Direction.SOUTH, Direction.EAST, Direction.WEST)) tuyere(helper, HEARTH, side);
        helper.assertTrue(furnace.scan().valid() && furnace.scan().openings() == 3, "Three tuyeres in the hearth wall");
        helper.setBlock(BELLOWS, TRTRBlocks.BELLOWS.get().defaultBlockState().setValue(BellowsBlock.FACING, Direction.NORTH));
        TuyereBlockEntity east = helper.getBlockEntity(HEARTH.east());
        TuyereBlockEntity west = helper.getBlockEntity(HEARTH.west());
        lightAndPreheat(helper, player, furnace, TAP);
        fill(furnace, 2, 1, new ItemStack(BloomeryModule.ROASTED_IRON_ORE.get())); // the reference charge of docs/013
        int pig = 0;
        double peak = 0;
        for (int second = 0; second < 1200 && furnace.shaft().layerCount() > 0; second++) {
            if (second % 5 == 0) {
                pressBellows(helper, player, BELLOWS);   // the leather bellows
                ((BlastReceiver) east).pump();           // what a powered bellows calls
                west.pump();
            }
            furnace.stepSecond();
            peak = Math.max(peak, furnace.temperature());
            if (second == 40) {
                helper.assertTrue(furnace.shaft().activeBellows() == 3 && stateKey(furnace).equals("message.trtr.bloomery.state.blast"),
                        "Three tuyeres blowing");
            }
            if (furnace.shaft().slagLevel() > 0.7) {
                use(helper, player, TAP, new ItemStack(Items.STICK));
            }
        }
        use(helper, player, TAP, new ItemStack(Items.STICK));
        helper.assertTrue(Math.abs(peak - 1650) < 5, "Three bellows: 1650 K at the tuyere, got " + peak);
        helper.assertTrue(furnace.shaft().layerCount() == 0 && furnace.shaft().outcome() == Outcome.CAST_IRON,
                "Two charcoal to one ore at 1650 K: most of the iron runs out as cast iron, got " + furnace.shaft().outcome());
        List<ItemStack> lumps = itemsNear(helper, SPOUT, BloomeryModule.PIG_IRON.get());
        double pigIron = 0;
        for (ItemStack lump : lumps) {
            pig += lump.getCount();
            pigIron += BloomeryRules.metallicIronMol(Compositions.of(lump)) * lump.getCount();
            helper.assertTrue(IronProperties.carbonPercent(Compositions.of(lump)) > 2, "Pig iron holds more than 2% carbon");
        }
        helper.assertTrue(pig >= 1 && Math.abs(pigIron - furnace.shaft().castIronTapped()) < 0.05,
                "Pig iron lumps at the tap hole carry what ran out: " + pigIron);
        helper.assertTrue(pigIron > furnace.shaft().bloomIronMol(), "More iron in the pig than in the bloom");

        // The forge will not take it; the bloomery will.
        helper.setBlock(FORGE, ForgeModule.FORGE_HEARTH.get());
        ForgeHearthBlockEntity forge = helper.getBlockEntity(FORGE);
        ItemStack lump = lumps.getFirst().copyWithCount(1);
        use(helper, player, FORGE, lump);
        helper.assertTrue(forge.isEmpty() && lump.getCount() == 1, "Pig iron cannot be forged");
        helper.assertTrue(new ItemStack(BloomeryModule.PIG_IRON.get()).getItem() != ForgeModule.IRON_BLOOM.get()
                && !Workpieces.isPiece(lump), "It is not a workpiece");
        use(helper, player, TAP, lump);
        helper.assertTrue(lump.isEmpty() && furnace.shaft().layerCount() == 1, "but it can be charged again");
        helper.succeed();
    }

    // ---- structure

    @GameTest(template = "empty")
    public static void unmortaredOrMisbuiltShaftIsRefusedWithTheReason(GameTestHelper helper) {
        FakePlayer player = player(helper);
        BloomeryBlockEntity furnace = shaft(helper, HEARTH, 4, Blocks.BRICKS.defaultBlockState());
        tuyere(helper, HEARTH, Direction.SOUTH);
        TuyereBlockEntity tuyere = helper.getBlockEntity(TUYERE);
        helper.assertTrue(furnace.scan().failure() == MasonryScan.Failure.NOT_MORTARED, "Dry-laid brick: " + furnace.scan().failure());
        helper.assertTrue(key(furnace.status()).equals("message.trtr.masonry.not_mortared"), "The status names the reason: " + key(furnace.status()));
        ItemStack charcoal = new ItemStack(Items.CHARCOAL, 4);
        use(helper, player, TAP, charcoal);
        helper.assertTrue(charcoal.getCount() == 4 && furnace.shaft().layerCount() == 0, "Nothing can be charged");
        helper.assertTrue(!furnace.charge(new ItemStack(BloomeryModule.ROASTED_IRON_ORE.get())), "nor ore");
        use(helper, player, TAP, new ItemStack(Items.TORCH));
        helper.assertBlockProperty(TAP, FurnaceCoreBlock.LIT, false);
        helper.assertTrue(key(tuyere.status()).equals("message.trtr.bloomery.no_furnace"), "A tuyere on a refused shaft has no furnace");

        // Wet mortar does not count yet; set mortar does.
        shaft(helper, HEARTH, 4, mortared().setValue(MasonryTags.CURED, false));
        tuyere(helper, HEARTH, Direction.SOUTH);
        furnace = helper.getBlockEntity(TAP);
        helper.assertTrue(key(furnace.status()).equals("message.trtr.masonry.not_mortared"), "Wet mortar: " + key(furnace.status()));
        shaft(helper, HEARTH, 4, mortared());
        tuyere(helper, HEARTH, Direction.SOUTH);
        furnace = helper.getBlockEntity(TAP);
        helper.assertTrue(furnace.operable() && key(furnace.status()).equals("message.trtr.bloomery.status"), "Set mortar: " + key(furnace.status()));
        use(helper, player, TAP, charcoal);
        helper.assertTrue(charcoal.getCount() == 3, "Now it takes charcoal");

        // A gap in the wall lowers the mouth; a gap at the foot is a leak.
        helper.setBlock(HEARTH.offset(1, 2, 0), Blocks.AIR);
        helper.assertTrue(furnace.scan().valid() && furnace.height() == 2, "The shaft only counts up to the gap: " + furnace.height());
        helper.setBlock(HEARTH.offset(1, 2, 0), mortared());
        helper.setBlock(HEARTH.east(), Blocks.AIR);
        helper.assertTrue(key(furnace.status()).equals("message.trtr.masonry.not_enclosed"), "A hole at the foot: " + key(furnace.status()));
        helper.setBlock(HEARTH.east(), mortared());
        helper.assertTrue(furnace.operable(), "Repaired");

        // The tap hole belongs at the foot of the shaft.
        BlockPos other = new BlockPos(6, 1, 6);
        shaft(helper, other, 4, mortared());
        helper.setBlock(other.north(), mortared());
        helper.setBlock(other.above().north(), BloomeryModule.TAP_HOLE.get().defaultBlockState());
        BloomeryBlockEntity raised = helper.getBlockEntity(other.above().north());
        helper.assertTrue(raised.scan().valid() && !raised.operable(), "A tap hole one block up");
        helper.assertTrue(key(raised.status()).equals("message.trtr.bloomery.not_at_bottom"), "is refused: " + key(raised.status()));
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
}
