package com.trtr;

import java.util.UUID;

import com.mojang.authlib.GameProfile;
import com.trtr.block.BellowsBlock;
import com.trtr.multiblock.FurnaceBlockEntity;
import com.trtr.chem.IronProperties;
import com.trtr.chem.Mixture;
import com.trtr.component.Compositions;
import com.trtr.forge.Blooms;
import com.trtr.forge.ForgeAnvilBlock;
import com.trtr.forge.ForgeAnvilBlockEntity;
import com.trtr.forge.ForgeHearthBlock;
import com.trtr.forge.ForgeHearthBlockEntity;
import com.trtr.forge.ForgeModule;
import com.trtr.forge.TongsItem;
import com.trtr.forge.ToolKind;
import com.trtr.forge.Workpieces;
import com.trtr.process.ForgeHeat;
import com.trtr.process.Forging;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.GameType;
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
        for (int i = 1; i < 16; i++) hearth.addFuel(com.trtr.process.FurnaceFuel.CHARCOAL);
        use(helper, player, HEARTH, new ItemStack(Items.TORCH));
        helper.assertBlockProperty(HEARTH, ForgeHearthBlock.LIT, true);
    }

    /** Run the hearth; pumpEvery > 0 presses the bellows that often (seconds), through the bellows block itself. */
    private static void run(GameTestHelper helper, FakePlayer player, FurnaceBlockEntity entity, int seconds, int pumpEvery) {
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

    private static ItemStack inInventory(FakePlayer player, Item item) {
        for (ItemStack stack : player.getInventory().items) {
            if (stack.is(item)) return stack;
        }
        return ItemStack.EMPTY;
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
}
