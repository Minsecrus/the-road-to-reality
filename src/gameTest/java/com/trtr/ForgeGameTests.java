package com.trtr;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import com.mojang.authlib.GameProfile;
import com.trtr.block.BellowsBlock;
import com.trtr.block.entity.KilnBlockEntity;
import com.trtr.block.entity.ThermalBlockEntity;
import com.trtr.chem.Heat;
import com.trtr.chem.IronProperties;
import com.trtr.chem.IronProperties.Quench;
import com.trtr.chem.IronProperties.Temper;
import com.trtr.chem.Mixture;
import com.trtr.component.Compositions;
import com.trtr.forge.Blooms;
import com.trtr.forge.CarburisingBoxItem;
import com.trtr.forge.ForgeAnvilBlock;
import com.trtr.forge.ForgeAnvilBlockEntity;
import com.trtr.forge.ForgeComponents;
import com.trtr.forge.ForgeHearthBlock;
import com.trtr.forge.ForgeHearthBlockEntity;
import com.trtr.forge.ForgeModule;
import com.trtr.forge.TongsItem;
import com.trtr.forge.ToolKind;
import com.trtr.forge.Workpieces;
import com.trtr.mining.RockHardness;
import com.trtr.process.Carburising;
import com.trtr.process.ForgeHeat;
import com.trtr.process.Forging;
import com.trtr.process.Forging.State;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LayeredCauldronBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** 锻造模块接线测试（docs/013 锻打、熟铁工具、渗碳、淬火与回火）。数值规则由 JUnit 覆盖。 */
@GameTestHolder(TRTR.MODID)
@PrefixGameTestTemplate(false)
public class ForgeGameTests {
    private static final BlockPos HEARTH = new BlockPos(3, 2, 3);
    private static final BlockPos BELLOWS = HEARTH.south();
    private static final BlockPos ANVIL = new BlockPos(1, 2, 3);
    private static final BlockPos TUB = new BlockPos(5, 2, 3);
    private static final BlockPos KILN = new BlockPos(3, 2, 1);

    private static FakePlayer player(GameTestHelper helper) {
        FakePlayer player = new FakePlayer(helper.getLevel(), new GameProfile(UUID.randomUUID(), "forge-test"));
        player.setGameMode(GameType.SURVIVAL);
        player.getInventory().selected = 8; // keep the hand apart from where picked-up items land
        Vec3 origin = Vec3.atCenterOf(helper.absolutePos(HEARTH.offset(0, 1, 0)));
        player.setPos(origin.x, origin.y, origin.z);
        return player;
    }

    private static long now(GameTestHelper helper) {
        return helper.getLevel().getGameTime();
    }

    /** A hit on the given face of a block; dx/dz place it on the top face (0.5 = centre). */
    private static BlockHitResult hit(GameTestHelper helper, BlockPos relative, Direction face, double dx, double dz) {
        BlockPos pos = helper.absolutePos(relative);
        return new BlockHitResult(new Vec3(pos.getX() + dx, pos.getY() + 0.75, pos.getZ() + dz), face, pos, false);
    }

    /** Use the main-hand item (or an empty hand) on a block, the way a right click does when not sneaking. */
    private static void use(GameTestHelper helper, FakePlayer player, BlockPos relative, ItemStack held, Direction face,
            double dx, double dz) {
        player.setItemInHand(InteractionHand.MAIN_HAND, held);
        BlockState state = helper.getBlockState(relative);
        BlockHitResult hit = hit(helper, relative, face, dx, dz);
        var result = state.useItemOn(held, helper.getLevel(), player, InteractionHand.MAIN_HAND, hit);
        if (result == ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION) {
            if (state.useWithoutItem(helper.getLevel(), player, hit) == net.minecraft.world.InteractionResult.PASS
                    && !held.isEmpty()) {
                held.useOn(new UseOnContext(player, InteractionHand.MAIN_HAND, hit));
            }
        }
        player.getCooldowns().removeCooldown(held.getItem());
    }

    private static void use(GameTestHelper helper, FakePlayer player, BlockPos relative, ItemStack held) {
        use(helper, player, relative, held, Direction.UP, 0.5, 0.5);
    }

    /** A sneaking right click goes through the event, as in the real game. */
    private static void sneakUse(GameTestHelper helper, FakePlayer player, BlockPos relative, ItemStack held) {
        player.setItemInHand(InteractionHand.MAIN_HAND, held);
        player.setShiftKeyDown(true);
        NeoForge.EVENT_BUS.post(new PlayerInteractEvent.RightClickBlock(player, InteractionHand.MAIN_HAND,
                helper.absolutePos(relative), hit(helper, relative, Direction.UP, 0.5, 0.5)));
        player.setShiftKeyDown(false);
        player.getCooldowns().removeCooldown(held.getItem());
    }

    private static ItemStack crafted(GameTestHelper helper, ItemStack... stacks) {
        List<ItemStack> slots = new ArrayList<>();
        for (ItemStack stack : stacks) slots.add(stack == null ? ItemStack.EMPTY : stack);
        CraftingInput input = CraftingInput.of(2, 2, slots);
        var matches = helper.getLevel().getRecipeManager().getAllRecipesFor(RecipeType.CRAFTING).stream()
                .filter(recipe -> recipe.value().matches(input, helper.getLevel())).toList();
        helper.assertTrue(matches.size() == 1, "Recipe must have exactly one match, got " + matches.stream().map(r -> r.id().toString()).toList());
        return matches.getFirst().value().assemble(input, helper.getLevel().registryAccess());
    }

    private static ItemStack craftedItems(GameTestHelper helper, Item... items) {
        ItemStack[] stacks = new ItemStack[items.length];
        for (int i = 0; i < items.length; i++) stacks[i] = items[i] == null ? null : new ItemStack(items[i]);
        return crafted(helper, stacks);
    }

    private static ForgeHearthBlockEntity hearth(GameTestHelper helper) {
        helper.setBlock(HEARTH, ForgeModule.FORGE_HEARTH.get());
        helper.setBlock(BELLOWS, TRTRBlocks.BELLOWS.get().defaultBlockState().setValue(BellowsBlock.FACING, Direction.NORTH));
        return (ForgeHearthBlockEntity) helper.getBlockEntity(HEARTH);
    }

    private static ForgeAnvilBlockEntity anvil(GameTestHelper helper, boolean stone) {
        helper.setBlock(ANVIL, stone ? ForgeModule.STONE_ANVIL.get() : ForgeModule.IRON_ANVIL.get());
        return (ForgeAnvilBlockEntity) helper.getBlockEntity(ANVIL);
    }

    /** Charcoal through the block interaction, lit with a torch. */
    private static void fire(GameTestHelper helper, FakePlayer player, ForgeHearthBlockEntity hearth) {
        use(helper, player, HEARTH, new ItemStack(Items.CHARCOAL, 16));
        for (int i = 1; i < 16; i++) hearth.addFuel(Heat.Fuel.CHARCOAL);
        use(helper, player, HEARTH, new ItemStack(Items.TORCH));
        helper.assertBlockProperty(HEARTH, ForgeHearthBlock.LIT, true);
    }

    /** Run the hearth; pumpEvery > 0 presses the bellows that often (seconds), through the bellows block itself. */
    private static void run(GameTestHelper helper, FakePlayer player, ThermalBlockEntity entity, int seconds, int pumpEvery) {
        player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
        for (int i = 0; i < seconds; i++) {
            if (pumpEvery > 0 && i % pumpEvery == 0) {
                var event = new PlayerInteractEvent.RightClickBlock(player, InteractionHand.MAIN_HAND,
                        helper.absolutePos(BELLOWS), hit(helper, BELLOWS, Direction.UP, 0.5, 0.5));
                NeoForge.EVENT_BUS.post(event);
                helper.assertTrue(!event.isCanceled(), "No module intercepts the bellows any more");
                helper.getBlockState(BELLOWS).useWithoutItem(helper.getLevel(), player, hit(helper, BELLOWS, Direction.UP, 0.5, 0.5));
            }
            entity.stepSecond();
        }
    }

    private static ItemStack bar(GameTestHelper helper, double carbonPercent, double temperatureK) {
        ItemStack bar = new ItemStack(ForgeModule.WROUGHT_IRON_BAR.get());
        Workpieces.setComposition(bar, Blooms.typical(Forging.BAR_MOL, 1.5, carbonPercent));
        Workpieces.setSlag(bar, 1.5);
        Workpieces.setTemperature(bar, temperatureK, now(helper));
        return bar;
    }

    private static ItemStack tongsHolding(ItemStack piece) {
        ItemStack tongs = new ItemStack(ForgeModule.IRON_TONGS.get());
        TongsItem.setHeld(tongs, piece);
        return tongs;
    }

    private static ItemStack inInventory(FakePlayer player, Item item) {
        for (ItemStack stack : player.getInventory().items) {
            if (stack.is(item)) return stack;
        }
        return ItemStack.EMPTY;
    }

    @GameTest(template = "empty")
    public static void forgeRecipesAreUniqueAndHandCraftable(GameTestHelper helper) {
        Item bar = ForgeModule.WROUGHT_IRON_BAR.get(), rope = TRTRItems.ROPE.get();
        helper.assertTrue(craftedItems(helper, Items.BRICK, Items.CHARCOAL, Items.BRICK, Items.BRICK)
                .is(ForgeModule.FORGE_HEARTH_ITEM.get()), "Forge hearth");
        helper.assertTrue(craftedItems(helper, Items.GRANITE, Items.GRANITE, null, null).is(ForgeModule.STONE_ANVIL_ITEM.get()), "Granite anvil");
        helper.assertTrue(craftedItems(helper, Items.BASALT, Items.BASALT, null, null).is(ForgeModule.STONE_ANVIL_ITEM.get()), "Basalt anvil");
        helper.assertTrue(craftedItems(helper, Items.STICK, null, rope, Items.STICK).is(ForgeModule.WOODEN_TONGS.get()), "Wooden tongs");
        helper.assertTrue(craftedItems(helper, bar, null, ForgeModule.IRON_NAILS.get(), bar).is(ForgeModule.IRON_TONGS.get()), "Iron tongs");
        helper.assertTrue(craftedItems(helper, bar, null, Items.STICK, null).is(ForgeModule.PUNCH.get()), "Punch");
        helper.assertTrue(craftedItems(helper, Items.BRICK, Items.BRICK, Items.BRICK, TRTRItems.TEMPERED_CLAY.get())
                .is(ForgeModule.CARBURISING_BOX.get()), "Carburising box");
        helper.assertTrue(craftedItems(helper, TRTRItems.CRUCIBLE.get(), Items.PORKCHOP, Items.PORKCHOP, Items.PORKCHOP)
                .is(ForgeModule.QUENCH_OIL_ITEM.get()), "Quenching oil");
        for (ToolKind kind : ToolKind.values()) {
            ItemStack tool = craftedItems(helper, kind.head(), null, rope, Items.STICK);
            helper.assertTrue(tool.is(kind.tool()), "Assembled " + kind);
            helper.assertTrue(tool.getMaxDamage() == (int) Math.round(350 * kind.toolFactor()),
                    "Clean wrought iron " + kind + " lasts 350 x its tool factor, got " + tool.getMaxDamage());
        }
        // A packed box is not an empty box: it cannot be packed twice.
        ItemStack packed = crafted(helper, new ItemStack(ForgeModule.CARBURISING_BOX.get()), new ItemStack(bar),
                new ItemStack(Items.CHARCOAL), new ItemStack(Items.BONE_MEAL));
        helper.assertTrue(CarburisingBoxItem.isPacked(packed) && CarburisingBoxItem.state(packed).catalyst(), "Packed with bone meal");
        CraftingInput again = CraftingInput.of(2, 2, List.of(packed, new ItemStack(bar), new ItemStack(Items.CHARCOAL), ItemStack.EMPTY));
        helper.assertTrue(helper.getLevel().getRecipeManager().getRecipeFor(RecipeType.CRAFTING, again, helper.getLevel()).isEmpty(),
                "A sealed box takes nothing more");
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void bloomIsHeatedWithBlastAndConsolidatedIntoBars(GameTestHelper helper) {
        FakePlayer player = player(helper);
        ForgeHearthBlockEntity hearth = hearth(helper);
        ForgeAnvilBlockEntity anvil = anvil(helper, false);
        Mixture charge = Blooms.typical(25);
        ItemStack bloom = Blooms.create(charge);
        helper.assertTrue(Math.abs(Workpieces.slag(bloom) - 25) < 0.05, "A bloom is a quarter slag");

        use(helper, player, HEARTH, new ItemStack(TRTRItems.FIREWOOD.get()));
        helper.assertTrue(hearth.fuelCount() == 0, "The hearth burns charcoal only");
        fire(helper, player, hearth);
        use(helper, player, HEARTH, bloom);
        helper.assertTrue(hearth.getPiece(0).is(ForgeModule.IRON_BLOOM.get()) && player.getMainHandItem().isEmpty(),
                "A cold bloom goes in by hand");

        run(helper, player, hearth, 90, 0);
        helper.assertTrue(hearth.temperature() < 1310, "Without blast the fire stays at charcoal heat");
        helper.assertTrue(Workpieces.zone(hearth.getPiece(0), now(helper)) == ForgeHeat.Zone.FORGE, "which is forging heat, not welding heat");
        use(helper, player, HEARTH, ItemStack.EMPTY);
        helper.assertTrue(!hearth.isEmpty() && inInventory(player, ForgeModule.IRON_BLOOM.get()).isEmpty(),
                "A glowing bloom cannot be taken with bare hands");

        // A forging-heat blow does not move the slag.
        ItemStack tongs = new ItemStack(ForgeModule.WOODEN_TONGS.get());
        ItemStack hammer = new ItemStack(ToolKind.HAMMER.tool());
        use(helper, player, HEARTH, tongs);
        helper.assertTrue(TongsItem.held(tongs).is(ForgeModule.IRON_BLOOM.get()) && hearth.isEmpty(), "Tongs lift it out");
        helper.assertTrue(tongs.getDamageValue() == 1, "and green wood chars a little each time");
        use(helper, player, ANVIL, tongs);
        helper.assertTrue(TongsItem.held(tongs).isEmpty() && anvil.piece().is(ForgeModule.IRON_BLOOM.get()), "onto the anvil");
        helper.assertBlockProperty(ANVIL, ForgeAnvilBlock.OCCUPIED, true);
        use(helper, player, ANVIL, hammer);
        helper.assertTrue(Math.abs(Workpieces.slag(anvil.piece()) - 25) < 0.05, "Below welding heat the slag stays in");
        use(helper, player, ANVIL, tongs);
        use(helper, player, HEARTH, tongs);

        // With the bellows going it reaches welding heat.
        run(helper, player, hearth, 60, 4);
        helper.assertTrue(hearth.blastSeconds() > 0 && hearth.temperature() > 1500, "Blast brings the fire past 1500 K, got " + hearth.temperature());
        helper.assertTrue(Workpieces.zone(hearth.getPiece(0), now(helper)) == ForgeHeat.Zone.WELD, "The bloom is at welding heat");
        use(helper, player, HEARTH, tongs);
        use(helper, player, ANVIL, tongs);

        int blows = 0;
        while (anvil.piece().is(ForgeModule.IRON_BLOOM.get()) && blows < 20) {
            use(helper, player, ANVIL, hammer);
            blows++;
        }
        helper.assertTrue(blows == Forging.strikesToBarGrade(25), "Eight welding blows work a 25% bloom down, took " + blows);
        ItemStack bars = anvil.piece();
        helper.assertTrue(bars.is(ForgeModule.WROUGHT_IRON_BAR.get()) && bars.getCount() == 2, "25 mol of iron make two bars, got " + bars);
        helper.assertTrue(Workpieces.slag(bars) < Forging.BAR_SLAG_PERCENT, "Bar-grade iron holds under 2% slag");
        helper.assertTrue(hammer.getDamageValue() == blows + 1, "Every blow that lands wears the hammer once");
        // Nothing is duplicated and no metal is lost: two 10 mol bars and 5 mol of offcut.
        helper.assertTrue(Math.abs(IronProperties.ironMol(Compositions.of(bars)) - Forging.BAR_MOL) < 0.01, "Each bar is 10 mol of iron");
        helper.assertItemEntityCountIs(ForgeModule.IRON_SCRAP.get(), ANVIL.above(), 2, 1);
        var scrap = helper.getLevel().getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class,
                new net.minecraft.world.phys.AABB(helper.absolutePos(ANVIL)).inflate(2)).getFirst().getItem();
        helper.assertTrue(Math.abs(IronProperties.ironMol(Compositions.of(scrap)) - 5) < 0.01, "The offcut carries the other 5 mol");

        use(helper, player, ANVIL, hammer);
        helper.assertTrue(Workpieces.state(anvil.piece()).isZero(), "Two bars cannot be struck at once");
        use(helper, player, ANVIL, tongs);
        helper.assertTrue(TongsItem.held(tongs).getCount() == 2 && anvil.piece().isEmpty(), "The tongs carry both bars off");
        helper.assertBlockProperty(ANVIL, ForgeAnvilBlock.OCCUPIED, false);
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void pickaxeHeadIsForgedThroughItsTargetStateAndAssembled(GameTestHelper helper) {
        FakePlayer player = player(helper);
        ForgeAnvilBlockEntity anvil = anvil(helper, true);
        ItemStack hammer = new ItemStack(TRTRItems.STONE_HAMMER.get());
        for (int i = 0; i < 3; i++) {
            use(helper, player, ANVIL, tongsHolding(bar(helper, 0.05, 1300)));
        }
        helper.assertTrue(Workpieces.stock(anvil.piece()).bars() == 3 && Workpieces.stock(anvil.piece()).loose(), "Three bars piled");
        helper.assertTrue(Math.abs(IronProperties.ironMol(Compositions.of(anvil.piece())) - 30) < 0.01, "holding all 30 mol");
        use(helper, player, ANVIL, hammer);
        helper.assertTrue(Workpieces.stock(anvil.piece()).loose() && hammer.getDamageValue() == 0, "A pile does not weld at forging heat");
        Workpieces.setTemperature(anvil.piece(), 1560, now(helper));
        use(helper, player, ANVIL, hammer);
        helper.assertTrue(!Workpieces.stock(anvil.piece()).loose(), "At welding heat one blow joins it");
        helper.assertTrue(hammer.getDamageValue() == Forging.STONE_HAMMER_WEAR, "A stone hammer wears three times as fast on iron");

        // 拔长 2 弯折 1 冲孔 1, with one wasted blow undone by its opposite.
        Workpieces.setTemperature(anvil.piece(), 1300, now(helper));
        sneakUse(helper, player, ANVIL, hammer);
        helper.assertTrue(anvil.piece().is(ForgeModule.WROUGHT_IRON_BAR.get()), "Plain stock finishes into nothing");
        use(helper, player, ANVIL, hammer, Direction.UP, 0.5, 0.5);
        use(helper, player, ANVIL, hammer, Direction.UP, 0.5, 0.5);
        helper.assertTrue(Workpieces.state(anvil.piece()).equals(new State(2, -2, 0, 0)), "Two blows on the face draw it out");
        use(helper, player, ANVIL, hammer, Direction.NORTH, 0.5, 0.0);
        helper.assertTrue(Workpieces.state(anvil.piece()).equals(new State(1, -1, 0, 0)), "A blow on the side upsets it");
        use(helper, player, ANVIL, hammer, Direction.UP, 0.5, 0.5);
        use(helper, player, ANVIL, hammer, Direction.UP, 0.9, 0.5);
        helper.assertTrue(Workpieces.state(anvil.piece()).equals(new State(2, -2, 1, 0)), "A blow at the edge of the face bends it");
        ItemStack punch = new ItemStack(ForgeModule.PUNCH.get());
        player.setItemInHand(InteractionHand.OFF_HAND, punch);
        use(helper, player, ANVIL, hammer, Direction.UP, 0.5, 0.5);
        player.setItemInHand(InteractionHand.OFF_HAND, ItemStack.EMPTY);
        helper.assertTrue(Workpieces.state(anvil.piece()).equals(State.of(2, 0, 1, 1)) && punch.getDamageValue() == 1,
                "With a punch under the hammer the blow makes the eye");
        sneakUse(helper, player, ANVIL, hammer);
        ItemStack head = anvil.piece();
        helper.assertTrue(head.is(ToolKind.PICKAXE.head()), "Finishing at the target state gives the pickaxe head, got " + head);
        helper.assertTrue(Math.abs(IronProperties.ironMol(Compositions.of(head)) - 30) < 0.01, "It is the same 30 mol of iron");
        helper.assertTrue(Workpieces.slag(head) < 1.5, "the welding blow squeezed a little more slag out");
        helper.assertTrue(anvil.strikes() == 8, "Eight blows landed on the anvil, counted " + anvil.strikes());

        Workpieces.setTemperature(head, Heat.AMBIENT_K, now(helper));
        use(helper, player, ANVIL, ItemStack.EMPTY);
        ItemStack taken = inInventory(player, ToolKind.PICKAXE.head());
        helper.assertTrue(!taken.isEmpty() && anvil.piece().isEmpty(), "Once cold it comes off by hand");
        ItemStack pickaxe = crafted(helper, taken, null, new ItemStack(TRTRItems.ROPE.get()), new ItemStack(Items.STICK));
        helper.assertTrue(pickaxe.is(ToolKind.PICKAXE.tool()), "Head, cord and stick make the pickaxe");
        helper.assertTrue(Math.abs(RockHardness.ofTool(pickaxe) - 4.5) < 0.06, "Wrought iron is 4.5 hard, got " + RockHardness.ofTool(pickaxe));
        int expected = IronProperties.durability(IronProperties.Family.WROUGHT_IRON, 1 - 0.02 * Workpieces.slag(pickaxe), 1.0);
        helper.assertTrue(pickaxe.get(DataComponents.MAX_DAMAGE) == expected && expected > 335 && expected < 350,
                "Durability is 350 less what the slag costs, got " + pickaxe.getMaxDamage());
        helper.assertTrue(Math.abs(RockHardness.speedFactor(pickaxe) - 1.0) < 0.02, "and it cuts at the wrought iron base speed");

        // A knife blank finishes as a knife; finishing again turns it into the chisel that shares its shape.
        use(helper, player, ANVIL, tongsHolding(bar(helper, 0.05, 1300)));
        use(helper, player, ANVIL, hammer);
        use(helper, player, ANVIL, hammer);
        sneakUse(helper, player, ANVIL, hammer);
        helper.assertTrue(anvil.piece().is(ToolKind.KNIFE.head()), "拔长 2 finishes as a knife");
        sneakUse(helper, player, ANVIL, hammer);
        helper.assertTrue(anvil.piece().is(ToolKind.CHISEL.head()), "and once more as a chisel");
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void coldStrikingHardensThenCracks(GameTestHelper helper) {
        FakePlayer player = player(helper);
        ForgeAnvilBlockEntity anvil = anvil(helper, false);
        ItemStack hammer = new ItemStack(ToolKind.HAMMER.tool());
        ItemStack head = new ItemStack(ToolKind.AXE.head());
        Workpieces.setComposition(head, Workpieces.wroughtIron(30));
        use(helper, player, ANVIL, head);
        helper.assertTrue(anvil.piece().is(ToolKind.AXE.head()), "A cold head goes on by hand");
        for (int blow = 1; blow <= IronProperties.COLD_WORK_LIMIT; blow++) {
            use(helper, player, ANVIL, hammer);
            helper.assertTrue(Compositions.workHardening(anvil.piece()) == blow, "Cold blow " + blow + " hardens");
        }
        helper.assertTrue(Math.abs(Workpieces.hardness(anvil.piece()) - 5.0) < 0.06, "Fully cold-worked wrought iron is 5.0");
        ItemStack tool = crafted(helper, anvil.piece().copy(), null, new ItemStack(TRTRItems.ROPE.get()), new ItemStack(Items.STICK));
        helper.assertTrue(Math.abs(RockHardness.ofTool(tool) - 5.0) < 0.06, "and the assembled axe keeps it");
        use(helper, player, ANVIL, hammer);
        helper.assertTrue(anvil.piece().is(ForgeModule.IRON_SCRAP.get()), "One blow past the limit cracks it");
        helper.assertTrue(Math.abs(IronProperties.ironMol(Compositions.of(anvil.piece())) - 30) < 0.01, "The cracked iron is still all there");

        // Heating to a red heat anneals the hardening away.
        ForgeHearthBlockEntity hearth = hearth(helper);
        ItemStack worked = new ItemStack(ToolKind.AXE.head());
        Workpieces.setWorkHardening(worked, 4);
        fire(helper, player, hearth);
        use(helper, player, HEARTH, worked);
        run(helper, player, hearth, 60, 0);
        helper.assertTrue(Compositions.workHardening(hearth.getPiece(0)) == 0, "The fire anneals a cold-worked piece");
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void carburisedQuenchedAndTemperedPickaxe(GameTestHelper helper) {
        FakePlayer player = player(helper);
        ItemStack head = new ItemStack(ToolKind.PICKAXE.head());
        Workpieces.setComposition(head, Workpieces.wroughtIron(30));
        ItemStack box = crafted(helper, new ItemStack(ForgeModule.CARBURISING_BOX.get()), head, new ItemStack(Items.CHARCOAL), null);
        helper.assertTrue(CarburisingBoxItem.isPacked(box), "The head is sealed in the box with charcoal");

        // Five minutes at heat in the pottery kiln.
        helper.setBlock(KILN, TRTRBlocks.KILN.get());
        KilnBlockEntity kiln = (KilnBlockEntity) helper.getBlockEntity(KILN);
        helper.assertTrue(kiln.insert(box) == 1, "The kiln takes a packed box");
        helper.assertTrue(kiln.insert(new ItemStack(ForgeModule.CARBURISING_BOX.get())) == 0, "but not an empty one");
        for (int i = 0; i < 16; i++) kiln.addFuel(Heat.Fuel.CHARCOAL);
        kiln.ignite();
        int seconds = 0;
        while (CarburisingBoxItem.state(kiln.getItem(0)).seconds() < 300 && seconds++ < 600) kiln.stepSecond();
        helper.assertTrue(seconds > 300 && seconds < 360, "Soaking only counts once the kiln is at 1200 K, took " + seconds);
        ItemStack soaked = kiln.takeOut();
        helper.assertTrue(kiln.isEmpty(), "The box comes out once");
        player.setItemInHand(InteractionHand.MAIN_HAND, soaked);
        soaked.use(helper.getLevel(), player, InteractionHand.MAIN_HAND);
        ItemStack steel = inInventory(player, ToolKind.PICKAXE.head()).copy();
        player.getInventory().clearContent();
        helper.assertTrue(!steel.isEmpty(), "Breaking the seal gives the head back");
        Carburising.Profile profile = Workpieces.carbon(steel);
        helper.assertTrue(Math.abs(profile.surface() - 0.9) < 1e-6 && !profile.blister(), "Five minutes: 0.9% carbon at the surface, got " + profile);
        helper.assertTrue(Math.abs(IronProperties.carbonPercent(Compositions.of(steel)) - profile.mean()) < 0.02, "The composition took up the carbon");
        helper.assertTrue(Math.abs(IronProperties.ironMol(Compositions.of(steel)) - 30) < 0.01, "and kept its iron");
        helper.assertTrue(Math.abs(Workpieces.hardness(steel) - 5.4) < 0.01, "Unhardened it is barely harder than iron");

        // Cherry red in the plain fire, then into the water.
        ForgeHearthBlockEntity hearth = hearth(helper);
        fire(helper, player, hearth);
        ItemStack tongs = new ItemStack(ForgeModule.IRON_TONGS.get());
        helper.setBlock(TUB, Blocks.WATER_CAULDRON.defaultBlockState().setValue(LayeredCauldronBlock.LEVEL, 3));
        use(helper, player, HEARTH, steel.copy());
        run(helper, player, hearth, 8, 0);
        use(helper, player, HEARTH, tongs);
        use(helper, player, TUB, tongs);
        helper.assertTrue(!Workpieces.treatment(TongsItem.held(tongs)).hardened(), "Quenched too cold it does not harden");
        helper.assertBlockProperty(TUB, LayeredCauldronBlock.LEVEL, 2);
        use(helper, player, HEARTH, tongs);
        run(helper, player, hearth, 120, 0);
        helper.assertTrue(Workpieces.temperature(hearth.getPiece(0), now(helper)) >= ForgeHeat.AUSTENITE_K, "Cherry red");
        use(helper, player, HEARTH, tongs);
        use(helper, player, TUB, tongs);
        ItemStack hard = TongsItem.held(tongs);
        helper.assertTrue(Workpieces.treatment(hard).quench() == Quench.WATER && Workpieces.treatment(hard).temper() == Temper.NONE, "Water-hardened");
        helper.assertTrue(!hard.has(ForgeComponents.TEMPERATURE.get()), "and cold");
        helper.assertTrue(Math.abs(Workpieces.hardness(hard) - 7.5) < 0.01, "Glass-hard: 7.5, got " + Workpieces.hardness(hard));
        helper.assertTrue(Math.abs(Workpieces.toughness(hard, false) - 0.3) < 0.01, "and brittle");
        helper.assertBlockProperty(TUB, LayeredCauldronBlock.LEVEL, 1);

        // Back into the fire, watching the colours run, and out at purple.
        use(helper, player, HEARTH, tongs);
        List<Temper> colours = new ArrayList<>();
        while (Workpieces.treatment(hearth.getPiece(0)).temper() != Temper.PURPLE && colours.size() < 12) {
            hearth.stepSecond();
            colours.add(Workpieces.treatment(hearth.getPiece(0)).temper());
        }
        helper.assertTrue(colours.equals(List.of(Temper.NONE, Temper.NONE, Temper.NONE, Temper.PALE_YELLOW, Temper.BROWN, Temper.PURPLE)),
                "The temper colours pass in order, one a second: " + colours);
        use(helper, player, HEARTH, tongs);
        ItemStack tempered = TongsItem.held(tongs);
        TongsItem.setHeld(tongs, ItemStack.EMPTY);
        helper.assertTrue(Math.abs(Workpieces.hardness(tempered) - 7.1) < 0.05, "Purple-tempered tool steel is 7.1, got " + Workpieces.hardness(tempered));
        helper.assertTrue(Math.abs(Workpieces.toughness(tempered, false) - 0.85) < 0.01, "and tough again");

        Workpieces.setTemperature(tempered, Heat.AMBIENT_K, now(helper));
        ItemStack pickaxe = crafted(helper, tempered, null, new ItemStack(TRTRItems.ROPE.get()), new ItemStack(Items.STICK));
        helper.assertTrue(Math.abs(RockHardness.ofTool(pickaxe) - 7.1) < 0.05, "The steel pickaxe is 7.1 hard: it cuts granite (7.0)");
        helper.assertTrue(pickaxe.getMaxDamage() == 595, "Steel base 700 x toughness 0.85, got " + pickaxe.getMaxDamage());
        helper.assertTrue(pickaxe.getHoverName().getString().equals(
                net.minecraft.network.chat.Component.translatable("item.trtr.iron_pickaxe.steel").getString()), "and is called a steel pickaxe");
        helper.assertTrue(RockHardness.speedFactor(pickaxe) > 1.15, "Steel cuts faster than wrought iron");

        // Reheated to cherry red the hardening is gone; oil hardens a little less.
        ItemStack again = tempered.copy();
        use(helper, player, HEARTH, again);
        run(helper, player, hearth, 60, 0);
        helper.assertTrue(!Workpieces.treatment(hearth.getPiece(0)).hardened(), "Red heat undoes the quench");
        helper.setBlock(TUB, ForgeModule.QUENCH_OIL.get());
        use(helper, player, HEARTH, tongs);
        use(helper, player, TUB, tongs);
        helper.assertTrue(Workpieces.treatment(TongsItem.held(tongs)).quench() == Quench.OIL, "Oil-hardened");
        helper.assertTrue(Math.abs(Workpieces.hardness(TongsItem.held(tongs)) - (5.4 + 2.1 * 0.85)) < 0.01, "to 85% of the water gain");
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void blisterSteelIsFoldedEvenAndSulphurousIronCracksHot(GameTestHelper helper) {
        FakePlayer player = player(helper);
        ForgeAnvilBlockEntity anvil = anvil(helper, false);
        ItemStack hammer = new ItemStack(ToolKind.HAMMER.tool());
        ItemStack blister = bar(helper, 0.05, Heat.AMBIENT_K);
        Workpieces.setCarbon(blister, Carburising.carburise(0.05, 600, false));
        double mean = Workpieces.carbon(blister).mean();
        helper.assertTrue(blister.getHoverName().getString().equals(
                net.minecraft.network.chat.Component.translatable("item.trtr.wrought_iron_bar.blister").getString()), "Ten minutes in the box make blister steel");
        Workpieces.setTemperature(blister, 1450, now(helper));
        use(helper, player, ANVIL, tongsHolding(blister));
        helper.assertTrue(Workpieces.zone(anvil.piece(), now(helper)) == ForgeHeat.Zone.WELD, "High-carbon steel welds at a lower heat than iron");
        int folds = 0;
        while (!Workpieces.carbon(anvil.piece()).uniform() && folds < 10) {
            use(helper, player, ANVIL, hammer, Direction.UP, 0.9, 0.5);
            folds++;
        }
        Carburising.Profile even = Workpieces.carbon(anvil.piece());
        helper.assertTrue(folds == 3 && !even.blister() && Math.abs(even.mean() - mean) < 0.02, "Three fold-welds even the carbon out: " + even);
        helper.assertTrue(Workpieces.state(anvil.piece()).isZero() && Workpieces.slag(anvil.piece()) < 1.5 / 7, "folding halves the slag and leaves plain stock");
        helper.assertTrue(anvil.piece().getHoverName().getString().equals(
                net.minecraft.network.chat.Component.translatable("item.trtr.wrought_iron_bar.steel").getString()), "and it is a steel bar now");
        anvil.take();

        // Iron smelted with sulphur cannot be forged: it cracks under the first hot blow.
        ItemStack sulphurous = bar(helper, 0.05, 1300);
        Workpieces.setComposition(sulphurous, Compositions.of(sulphurous).plus(com.trtr.chem.TRTRSubstances.TROILITE, 0.1));
        helper.assertTrue(Workpieces.hotShortness(sulphurous) >= 1.0, "About 1% sulphur is hopeless");
        use(helper, player, ANVIL, tongsHolding(sulphurous));
        use(helper, player, ANVIL, hammer);
        helper.assertTrue(anvil.piece().is(ForgeModule.IRON_SCRAP.get()), "Hot-short iron cracks on the anvil");
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void overheatingBurnsThePiece(GameTestHelper helper) {
        FakePlayer player = player(helper);
        ForgeHearthBlockEntity hearth = hearth(helper);
        fire(helper, player, hearth);
        use(helper, player, HEARTH, bar(helper, 0.8, Heat.AMBIENT_K));
        use(helper, player, HEARTH, bar(helper, 0.05, Heat.AMBIENT_K));
        helper.assertTrue(hearth.getPiece(0).getHoverName().getString().equals(
                net.minecraft.network.chat.Component.translatable("item.trtr.wrought_iron_bar.steel").getString()), "0.8% carbon makes it a steel bar");
        run(helper, player, hearth, 70, 0);
        helper.assertTrue(hearth.getPiece(0).is(ForgeModule.WROUGHT_IRON_BAR.get()), "A plain charcoal fire never burns steel");

        // Blast takes the fire to welding heat for iron, which is past what high-carbon steel survives.
        run(helper, player, hearth, 80, 4);
        helper.assertTrue(hearth.getPiece(0).is(ForgeModule.IRON_SCRAP.get()), "Steel left in the blast is burnt to scrap");
        helper.assertTrue(Math.abs(IronProperties.ironMol(Compositions.of(hearth.getPiece(0))) - 10) < 0.01, "scrap that still holds its iron");
        helper.assertTrue(hearth.getPiece(1).is(ForgeModule.WROUGHT_IRON_BAR.get())
                && Math.abs(IronProperties.ironMol(Compositions.of(hearth.getPiece(1))) - 10) < 0.01, "Wrought iron stands a normal blast");

        helper.assertTrue(hearth.temperature() < 1560 && !hearth.blowingHard(), "A steady stroke holds 1550 K, got " + hearth.temperature());

        // Pumping without pause is blowing hard: 1750 K, and iron itself burns away.
        run(helper, player, hearth, 120, 2);
        helper.assertTrue(hearth.blowingHard() && hearth.temperature() > 1700, "Hard pumping overheats the fire, got " + hearth.temperature());
        double left = hearth.getPiece(1).isEmpty() ? 0 : IronProperties.ironMol(Compositions.of(hearth.getPiece(1)));
        helper.assertTrue(left < 9.5, "Overheated wrought iron burns away at 5% a second, " + left + " mol left");
        helper.succeed();
    }
}
