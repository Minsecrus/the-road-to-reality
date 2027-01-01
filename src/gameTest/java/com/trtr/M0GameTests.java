package com.trtr;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.function.Consumer;
import com.mojang.authlib.GameProfile;
import com.trtr.block.DryingRackBlock;
import com.trtr.crafting.KnappingMenu;
import com.trtr.crafting.KnappingPattern;
import net.minecraft.commands.arguments.EntityAnchorArgument;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
import net.minecraft.world.level.storage.loot.parameters.LootContextParamSets;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.event.entity.living.LivingDropsEvent;
import net.neoforged.neoforge.event.level.BlockEvent;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder(TRTR.MODID)
@PrefixGameTestTemplate(false)
public class M0GameTests {
    private static final BlockPos POS = new BlockPos(3, 2, 3);

    private static FakePlayer player(GameTestHelper helper) {
        FakePlayer player = new FakePlayer(helper.getLevel(), new GameProfile(UUID.randomUUID(), "M0-test"));
        player.setGameMode(GameType.SURVIVAL);
        Vec3 origin = Vec3.atCenterOf(helper.absolutePos(POS.offset(0, 0, 2)));
        player.setPos(origin.x, origin.y, origin.z);
        return player;
    }

    private static BlockHitResult hit(GameTestHelper helper) {
        BlockPos pos = helper.absolutePos(POS);
        return new BlockHitResult(Vec3.atCenterOf(pos), Direction.UP, pos, false);
    }

    @GameTest(template = "empty")
    public static void cancelledMiningCannotGiveLootOrWear(GameTestHelper helper) {
        FakePlayer player = player(helper);
        ItemStack pick = new ItemStack(TRTRItems.CRUDE_STONE_PICKAXE.get());
        player.setItemInHand(InteractionHand.MAIN_HAND, pick);
        helper.setBlock(POS, Blocks.IRON_ORE);
        Consumer<BlockEvent.BreakEvent> cancel = event -> {
            if (event.getPlayer() == player) event.setCanceled(true);
        };
        NeoForge.EVENT_BUS.addListener(EventPriority.HIGHEST, false, BlockEvent.BreakEvent.class, cancel);
        try {
            helper.assertFalse(player.gameMode.destroyBlock(helper.absolutePos(POS)), "Break must be cancelled");
        } finally {
            NeoForge.EVENT_BUS.unregister(cancel);
        }
        helper.assertBlockPresent(Blocks.IRON_ORE, POS);
        helper.assertTrue(pick.getDamageValue() == 0, "Cancelled mining must not damage tools");
        helper.assertItemEntityNotPresent(Items.RAW_IRON, POS, 3);
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void gravelKeepsVanillaDropsAlongsideShards(GameTestHelper helper) {
        FakePlayer player = player(helper);
        var enchantments = helper.getLevel().registryAccess().lookupOrThrow(Registries.ENCHANTMENT);
        ItemStack silk = new ItemStack(Items.IRON_SHOVEL);
        silk.enchant(enchantments.getOrThrow(Enchantments.SILK_TOUCH), 1);
        player.setItemInHand(InteractionHand.MAIN_HAND, silk);
        helper.setBlock(POS, Blocks.GRAVEL);
        player.gameMode.destroyBlock(helper.absolutePos(POS));
        helper.assertItemEntityCountIs(Items.GRAVEL, POS, 2, 1);
        helper.assertItemEntityNotPresent(TRTRItems.FLINT.get(), POS, 2);
        helper.assertItemEntityNotPresent(TRTRItems.LOOSE_STONE.get(), POS, 2);

        ItemStack fortune = new ItemStack(Items.IRON_SHOVEL);
        fortune.enchant(enchantments.getOrThrow(Enchantments.FORTUNE), 3);
        player.setItemInHand(InteractionHand.MAIN_HAND, fortune);
        helper.setBlock(POS, Blocks.GRAVEL);
        player.gameMode.destroyBlock(helper.absolutePos(POS));
        helper.assertItemEntityCountIs(Items.FLINT, POS, 2, 1);
        helper.assertItemEntityCountIs(TRTRItems.FLINT.get(), POS, 2, 1);
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void splittingStrippedLogsRequiresSneaking(GameTestHelper helper) {
        FakePlayer player = player(helper);
        ItemStack axe = new ItemStack(Items.IRON_AXE);
        player.setItemInHand(InteractionHand.MAIN_HAND, axe);
        helper.setBlock(POS, Blocks.STRIPPED_OAK_LOG);
        var click = new PlayerInteractEvent.RightClickBlock(player, InteractionHand.MAIN_HAND, helper.absolutePos(POS), hit(helper));
        NeoForge.EVENT_BUS.post(click);
        helper.assertFalse(click.isCanceled(), "Normal axe use must pass through");
        helper.assertBlockPresent(Blocks.STRIPPED_OAK_LOG, POS);
        helper.assertTrue(axe.getDamageValue() == 0, "Normal click must not wear the axe");
        helper.assertItemEntityNotPresent(com.trtr.heat.HeatModule.GREEN_FIREWOOD.get(), POS, 2);

        player.setShiftKeyDown(true);
        NeoForge.EVENT_BUS.post(new PlayerInteractEvent.RightClickBlock(player, InteractionHand.MAIN_HAND, helper.absolutePos(POS), hit(helper)));
        helper.assertBlockPresent(Blocks.AIR, POS);
        helper.assertItemEntityCountIs(com.trtr.heat.HeatModule.GREEN_FIREWOOD.get(), POS, 2, 4);
        helper.assertTrue(axe.getDamageValue() == 1, "Splitting costs one durability");
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void breakingDryingRackPreservesItsContents(GameTestHelper helper) {
        FakePlayer player = player(helper);
        helper.setBlock(POS, TRTRBlocks.DRYING_RACK.get().defaultBlockState().setValue(DryingRackBlock.STAGE, 2));
        player.gameMode.destroyBlock(helper.absolutePos(POS));
        helper.assertItemEntityCountIs(TRTRItems.DRYING_RACK.get(), POS, 3, 1);
        helper.assertItemEntityCountIs(TRTRItems.SCRAPED_HIDE.get(), POS, 3, 1);
        helper.assertItemEntityNotPresent(Items.LEATHER, POS, 3);
        helper.setBlock(POS, TRTRBlocks.DRYING_RACK.get().defaultBlockState().setValue(DryingRackBlock.STAGE, 3));
        player.gameMode.destroyBlock(helper.absolutePos(POS));
        helper.assertItemEntityCountIs(TRTRItems.DRYING_RACK.get(), POS, 3, 2);
        helper.assertItemEntityCountIs(TRTRItems.SCRAPED_HIDE.get(), POS, 3, 1);
        helper.assertItemEntityCountIs(Items.LEATHER, POS, 3, 1);
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void naturalHidesDoNotReplaceDeathInventoryOrCargo(GameTestHelper helper) {
        var cow = helper.spawn(EntityType.COW, POS);
        var params = new LootParams.Builder(helper.getLevel())
                .withParameter(LootContextParams.THIS_ENTITY, cow)
                .withParameter(LootContextParams.ORIGIN, cow.position())
                .withParameter(LootContextParams.DAMAGE_SOURCE, helper.getLevel().damageSources().generic())
                .create(LootContextParamSets.ENTITY);
        for (String animal : List.of("cow", "donkey", "hoglin", "horse", "llama", "mooshroom", "mule", "trader_llama")) {
            var key = ResourceKey.create(Registries.LOOT_TABLE, ResourceLocation.withDefaultNamespace("entities/" + animal));
            var table = helper.getLevel().getServer().reloadableRegistries().getLootTable(key);
            int hides = 0;
            for (int seed = 1; seed <= 16; seed++) {
                for (ItemStack stack : table.getRandomItems(params, seed)) {
                    helper.assertFalse(stack.is(Items.LEATHER), "Natural leather bypass in " + animal);
                    if (stack.is(TRTRItems.HIDE.get())) hides += stack.getCount();
                }
            }
            helper.assertTrue(hides > 0, "Natural raw hides missing for " + animal);
        }
        for (var entity : List.of(player(helper), helper.spawn(EntityType.DONKEY, POS))) {
            ItemStack leather = new ItemStack(Items.LEATHER, 4);
            var drops = new ArrayList<ItemEntity>();
            drops.add(new ItemEntity(helper.getLevel(), entity.getX(), entity.getY(), entity.getZ(), leather));
            NeoForge.EVENT_BUS.post(new LivingDropsEvent(entity, helper.getLevel().damageSources().generic(), drops, false));
            helper.assertTrue(drops.getFirst().getItem().is(Items.LEATHER)
                    && drops.getFirst().getItem().getCount() == 4, "Existing inventory/cargo leather must remain leather");
        }
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void scrapingCannotRepeatOnOneLog(GameTestHelper helper) {
        FakePlayer player = player(helper);
        ItemStack knife = new ItemStack(TRTRItems.FLINT_KNIFE.get());
        player.setItemInHand(InteractionHand.MAIN_HAND, knife);
        helper.setBlock(POS, Blocks.OAK_LOG);
        NeoForge.EVENT_BUS.post(new PlayerInteractEvent.RightClickBlock(player, InteractionHand.MAIN_HAND, helper.absolutePos(POS), hit(helper)));
        player.getCooldowns().removeCooldown(knife.getItem());
        NeoForge.EVENT_BUS.post(new PlayerInteractEvent.RightClickBlock(player, InteractionHand.MAIN_HAND, helper.absolutePos(POS), hit(helper)));
        helper.assertBlockPresent(Blocks.STRIPPED_OAK_LOG, POS);
        helper.assertTrue(player.getInventory().countItem(Items.STICK) == 2, "A log only yields one set of sticks");
        helper.assertTrue(knife.getDamageValue() == 1, "One scrape costs one durability");
        helper.succeed();
    }

    private static void knap(FakePlayer player, KnappingMenu menu, int cell) {
        menu.act(player, new com.trtr.scene.ScenePayloads.Act(menu.containerId, KnappingMenu.STONE, 0, false, cell, new byte[0]));
    }

    @GameTest(template = "empty")
    public static void knappingEscrowAndPacketReplayAreSafe(GameTestHelper helper) {
        FakePlayer player = player(helper);
        player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.FLINT, 2));
        KnappingMenu abandoned = new KnappingMenu(1, player.getInventory(), InteractionHand.MAIN_HAND);
        abandoned.removed(player);
        helper.assertTrue(player.getInventory().countItem(Items.FLINT) == 2, "Unworked material must be refunded");
        KnappingMenu menu = new KnappingMenu(2, player.getInventory(), InteractionHand.MAIN_HAND);
        knap(player, menu, -1);
        knap(player, menu, 100);
        knap(player, menu, 12);
        helper.assertTrue(menu.mask() == KnappingPattern.FULL, "Nothing comes off where no edge is");
        // Half done and put away: the flint keeps its shape, and is taken up again where it was left.
        knap(player, menu, 0);
        int half = menu.mask();
        menu.removed(player);
        ItemStack begun = ItemStack.EMPTY;
        for (ItemStack stack : player.getInventory().items) if (stack.has(com.trtr.scene.KnapModule.KNAPPED.get())) begun = stack;
        helper.assertTrue(!begun.isEmpty() && player.getInventory().countItem(Items.FLINT) == 2, "The half-worked flint comes back as it is");
        player.setItemInHand(InteractionHand.OFF_HAND, begun.split(1));
        menu = new KnappingMenu(3, player.getInventory(), InteractionHand.OFF_HAND);
        helper.assertTrue(menu.mask() == half, "and is taken up where it was left");
        for (int pass = 0; pass < 25 && menu.hasMaterial(); pass++) {
            for (int cell = 0; cell < 25; cell++) {
                if ((KnappingPattern.BLADE & (1 << cell)) == 0) knap(player, menu, cell);
            }
        }
        helper.assertTrue(player.getInventory().countItem(TRTRItems.FLINT_BLADE.get()) == 1, "One flint yields one blade");
        for (int cell = 0; cell < 25; cell++) knap(player, menu, cell);
        helper.assertTrue(player.getInventory().countItem(TRTRItems.FLINT_BLADE.get()) == 1, "Replay must not duplicate output");
        helper.assertTrue(player.getInventory().countItem(Items.FLINT) == 1, "Worked material must not be refunded");
        // A slip: the blade is lost, a smaller thing is still in the stone; then that is lost too, and chips are left.
        menu.act(player, new com.trtr.scene.ScenePayloads.Act(3, KnappingMenu.SPARE, 0, false, 0, new byte[0]));
        knap(player, menu, 2);
        int arrowhead = KnappingMenu.shapes().stream().map(KnappingMenu.Shape::id).toList().indexOf("arrowhead");
        helper.assertTrue(menu.hasMaterial() && !menu.leaves(0) && menu.leaves(arrowhead) && !menu.scrap(), "The tip is off: no blade, but an arrowhead yet");
        menu.act(player, new com.trtr.scene.ScenePayloads.Act(3, KnappingMenu.STYLE + arrowhead, 0, false, 0, new byte[0]));
        knap(player, menu, 7);
        helper.assertTrue(menu.scrap(), "Nothing is left in it now");
        menu.removed(player);
        helper.assertTrue(player.getInventory().countItem(com.trtr.handwork.HandworkModule.FLINT_CHIPS.get()) == 1 && player.getInventory().countItem(Items.FLINT) == 0, "but a handful of chips");
        helper.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 6000)
    public static void hideCanBeScrapedDriedAndCollected(GameTestHelper helper) {
        FakePlayer player = player(helper);
        ItemStack knife = new ItemStack(TRTRItems.FLINT_KNIFE.get());
        player.setItemInHand(InteractionHand.MAIN_HAND, knife);
        player.setItemInHand(InteractionHand.OFF_HAND, new ItemStack(TRTRItems.HIDE.get()));
        NeoForge.EVENT_BUS.post(new PlayerInteractEvent.RightClickItem(player, InteractionHand.MAIN_HAND));
        helper.assertTrue(player.getInventory().countItem(TRTRItems.SCRAPED_HIDE.get()) == 1, "Scraping output missing");
        helper.assertTrue(player.getInventory().countItem(TRTRItems.HIDE.get()) == 0, "Hide must be consumed");
        player.getInventory().clearContent();
        player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(TRTRItems.SCRAPED_HIDE.get()));
        helper.setBlock(POS, TRTRBlocks.DRYING_RACK.get());
        helper.useBlock(POS, player);
        helper.assertBlockProperty(POS, DryingRackBlock.STAGE, 1);
        player.lookAt(EntityAnchorArgument.Anchor.EYES, Vec3.atCenterOf(helper.absolutePos(POS)));
        helper.assertTrue(player.pick(player.blockInteractionRange(), 1.0F, false) instanceof BlockHitResult target
                && target.getBlockPos().equals(helper.absolutePos(POS)), "The visible hide must be targetable for collection");
        helper.setBlock(POS.above(2), Blocks.STONE); // Roof keeps this test independent of the world's weather.
        helper.startSequence().thenWaitUntil(() -> helper.assertBlockProperty(POS, DryingRackBlock.STAGE, 3)).thenExecute(() -> {
            helper.useBlock(POS, player);
            helper.assertBlockProperty(POS, DryingRackBlock.STAGE, 0);
            helper.assertTrue(player.getInventory().countItem(Items.LEATHER) == 1, "Finished leather missing");
            helper.useBlock(POS, player);
            helper.assertTrue(player.getInventory().countItem(Items.LEATHER) == 1, "Rack must not duplicate leather");
            helper.succeed();
        });
    }
}
