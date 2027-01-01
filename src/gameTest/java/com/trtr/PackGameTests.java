package com.trtr;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Predicate;

import com.trtr.haulage.Carried;
import com.trtr.haulage.HaulageEvents;
import com.trtr.haulage.HaulageModule;
import com.trtr.haulage.PackContainer;
import com.trtr.haulage.PackLayout;
import com.trtr.haulage.PackSlot;
import com.trtr.haulage.WornPack;
import com.trtr.knowledge.AssayBenchBlock;
import com.trtr.knowledge.InstrumentReach;
import com.trtr.knowledge.KnowledgeModule;
import com.trtr.life.FoodEvents;
import com.trtr.life.LifeModule;
import com.trtr.lime.LimeModule;
import com.trtr.power.PowerModule;
import com.trtr.power.WoodworkingBenchBlockEntity;
import com.trtr.process.Instrument;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.AnvilMenu;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.inventory.ContainerLevelAccess;
import net.minecraft.world.inventory.CraftingMenu;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.inventory.MenuConstructor;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.ItemContainerContents;
import net.minecraft.world.level.ItemLike;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** 随身收纳（docs/053“用一趟开荒验收”）：一趟走下来，每样东西始终只在一处。 */
@GameTestHolder(TRTR.MODID)
@PrefixGameTestTemplate(false)
public class PackGameTests {
    private static final int BACK = 46, PACK = 47;

    @GameTest(template = "empty", batch = "packs", timeoutTicks = 200)
    public static void aFirstTripWithAPackLosesNothing(GameTestHelper helper) {
        BlockPos pool = new BlockPos(4, 1, 4);
        Vec3 at = helper.absoluteVec(Vec3.atBottomCenterOf(pool));

        // four plant fibres fill the 2x2 grid; the satchel goes on by shift and brings its slots
        ServerPlayer player = TestPlayers.survivor(helper, "settler");
        player.moveTo(at);
        InventoryMenu menu = player.inventoryMenu;
        for (int slot = 1; slot <= 4; slot++) menu.getSlot(slot).set(new ItemStack(TRTRItems.PLANT_FIBER.get()));
        menu.clicked(0, 0, ClickType.QUICK_MOVE, player);
        check(helper, usable(menu) == 0, "No pack, no extra slots");
        shift(player, menu, find(menu, HaulageModule.GRASS_SATCHEL.get()));
        check(helper, usable(menu) == 27 && PackContainer.of(player).getContainerSize() == 27, "A worn satchel adds 27 slots, got " + usable(menu));
        remove(player);

        // a save from before: a nine slot basket in the chest slot, and the old slowdown
        ServerPlayer veteran = TestPlayers.survivor(helper, "veteran");
        veteran.moveTo(at);
        double walk = veteran.getAttributeValue(Attributes.MOVEMENT_SPEED);
        List<ItemStack> nine = new ArrayList<>();
        for (int count = 1; count <= 9; count++) nine.add(new ItemStack(Items.FLINT, count));
        ItemStack basket = new ItemStack(HaulageModule.BACK_BASKET.get());
        basket.set(DataComponents.CONTAINER, ItemContainerContents.fromItems(nine));
        veteran.getInventory().armor.set(2, basket);
        veteran.getAttribute(Attributes.MOVEMENT_SPEED).addPermanentModifier(new AttributeModifier(
                ResourceLocation.fromNamespaceAndPath(TRTR.MODID, "back_basket"), -0.045, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL));
        player = relog(helper, veteran);
        menu = player.inventoryMenu;
        PackContainer pack = PackContainer.of(player);
        check(helper, pack.getContainerSize() == 81 && count(pack, Items.FLINT) == 45 && player.getItemBySlot(EquipmentSlot.CHEST).isEmpty(),
                "The old basket sits on the back with everything in it");
        pack.clearContent();

        // breastplate and basket together; a full inventory still picks up, topping up what is there first
        player.setItemSlot(EquipmentSlot.CHEST, new ItemStack(Items.IRON_CHESTPLATE));
        check(helper, WornPack.get(player).is(HaulageModule.BACK_BASKET.get()), "Armour and pack are worn together");
        for (int slot = 0; slot < 36; slot++) player.getInventory().setItem(slot, new ItemStack(Items.COBBLESTONE, 64));
        check(helper, pickUp(helper, player, new ItemStack(Items.RAW_COPPER, 60)) && count(pack, Items.RAW_COPPER) == 60, "The ore goes into the basket");
        player.getInventory().setItem(20, ItemStack.EMPTY);
        check(helper, pickUp(helper, player, new ItemStack(Items.RAW_COPPER, 6)) && pack.getItem(0).getCount() == 64
                && player.getInventory().getItem(20).getCount() == 2, "First the stack begun in the basket, then a new slot in the inventory");
        player.getInventory().setItem(20, ItemStack.EMPTY);
        shift(player, menu, PACK);
        check(helper, pack.getItem(0).isEmpty() && player.getInventory().getItem(20).getCount() == 64, "Shift takes it out again");
        shift(player, menu, 20); // menu slots 9 to 35 are inventory slots 9 to 35
        check(helper, pack.getItem(0).getCount() == 64 && player.getInventory().getItem(20).isEmpty(), "and puts it back");

        // made by hand with no room left: the planks go into the basket, the log is used once
        player.getInventory().setItem(20, new ItemStack(Items.COBBLESTONE, 64));
        menu.getSlot(1).set(new ItemStack(Items.OAK_LOG));
        shift(player, menu, 0);
        check(helper, count(pack, Items.OAK_PLANKS) == 4 && menu.getSlot(1).getItem().isEmpty(), "Shift on the result fills the basket when the inventory is full");
        pack.setItem(1, ItemStack.EMPTY);
        player.getInventory().setItem(20, ItemStack.EMPTY);

        // the last slot, a double click that gathers, a number key
        menu.setCarried(new ItemStack(Items.DIAMOND, 3));
        menu.clicked(PACK + 80, 0, ClickType.PICKUP, player);
        check(helper, menu.getCarried().isEmpty() && pack.getItem(80).getCount() == 3, "The 81st slot takes the diamonds");
        pack.setItem(40, new ItemStack(Items.DIAMOND, 2));
        menu.clicked(PACK + 80, 0, ClickType.PICKUP, player);
        menu.clicked(PACK + 80, 0, ClickType.PICKUP_ALL, player);
        check(helper, menu.getCarried().getCount() == 5 && count(Carried.of(player), Items.DIAMOND) == 0, "A double click gathers from the basket");
        menu.clicked(PACK + 80, 0, ClickType.PICKUP, player);
        menu.clicked(PACK + 80, 3, ClickType.SWAP, player);
        check(helper, player.getInventory().getItem(3).is(Items.DIAMOND) && pack.getItem(80).is(Items.COBBLESTONE), "A number key swaps with the hotbar");
        menu.clicked(PACK + 80, 3, ClickType.SWAP, player);

        // no pack inside a pack; a view of a pack that has been taken off is dead
        menu.setCarried(new ItemStack(HaulageModule.GRASS_SATCHEL.get()));
        menu.clicked(PACK + 5, 0, ClickType.PICKUP, player);
        check(helper, pack.getItem(5).isEmpty() && !menu.getCarried().isEmpty(), "A satchel does not go into the basket");
        menu.clicked(BACK, 0, ClickType.PICKUP, player);
        pack.setItem(7, new ItemStack(Items.DIRT));
        check(helper, usable(menu) == 27 && pack.getContainerSize() == 0 && pack.getItem(80).isEmpty() && !new PackSlot(pack, 7, 0, 0).mayPlace(new ItemStack(Items.DIRT))
                && count(Carried.of(player), Items.DIAMOND) == 0 && inside(menu.getCarried(), Items.DIRT) == 0, "The swapped basket took its load along, the old view is shut");
        menu.clicked(BACK, 0, ClickType.PICKUP, player);
        menu.setCarried(ItemStack.EMPTY);
        player = relog(helper, player);
        menu = player.inventoryMenu;
        pack = PackContainer.of(player);
        check(helper, pack.getItem(80).getCount() == 5 && count(pack, Items.RAW_COPPER) == 64 && player.getItemBySlot(EquipmentSlot.CHEST).is(Items.IRON_CHESTPLATE),
                "Back on after a swap and a new login, slot 81 still holds the diamonds");

        // a full basket walks as fast as an empty one
        for (int slot = 10; slot < 80; slot++) pack.setItem(slot, new ItemStack(Items.STONE, 64));
        NeoForge.EVENT_BUS.post(new PlayerTickEvent.Post(player));
        check(helper, player.getAttributeValue(Attributes.MOVEMENT_SPEED) == walk, "No slowdown");

        // a second basket in the arms slows by the slots it has filled, never to a standstill; the rest of the pockets full of them nearly does
        ItemStack spare = WornPack.get(player).copy();
        player.getInventory().setItem(20, spare);
        HaulageEvents.carrySpares(player);
        double burdened = player.getAttributeValue(Attributes.MOVEMENT_SPEED) / walk;
        spare.set(DataComponents.CONTAINER, ItemContainerContents.fromItems(List.of(new ItemStack(Items.RAW_GOLD, 3))));
        HaulageEvents.carrySpares(player);
        double light = player.getAttributeValue(Attributes.MOVEMENT_SPEED) / walk;
        int filled = (int) WornPack.get(player).get(DataComponents.CONTAINER).nonEmptyStream().count();
        check(helper, filled > 70 && Math.abs(1 - burdened - filled * HaulageEvents.SLOWED_PER_SLOT) < 1e-6 && Math.abs(1 - light - HaulageEvents.SLOWED_PER_SLOT) < 1e-6,
                "A spare basket slows by its filled slots: " + burdened + ", " + light);
        for (int slot = 0; slot < 36; slot++) if (slot != 20) player.getInventory().setItem(slot, WornPack.get(player).copy());
        HaulageEvents.carrySpares(player);
        check(helper, Math.abs(1 - player.getAttributeValue(Attributes.MOVEMENT_SPEED) / walk - HaulageEvents.MOST_SLOWED) < 1e-6, "Pockets full of them: as slow as it gets");
        for (int slot = 0; slot < 36; slot++) if (slot != 20) player.getInventory().setItem(slot, ItemStack.EMPTY);
        check(helper, count(Carried.of(player), Items.RAW_GOLD) == 3, "What is in a spare basket is carried too, and counted once");
        player.getInventory().setItem(20, ItemStack.EMPTY);
        HaulageEvents.carrySpares(player);

        // the rules reach into the basket: lime slakes in the water, food gets its day
        for (int slot = 10; slot < 80; slot++) pack.setItem(slot, ItemStack.EMPTY);
        helper.setBlock(pool, Blocks.WATER);
        player.baseTick();
        pack.setItem(30, new ItemStack(LimeModule.QUICKLIME.get()));
        pack.setItem(31, new ItemStack(Items.BEEF));
        for (int second = 0; second < 400 && !pack.getItem(30).isEmpty(); second++) {
            player.tickCount = 20 * (second + 1);
            NeoForge.EVENT_BUS.post(new PlayerTickEvent.Post(player));
        }
        FoodEvents.stampInventory(player);
        check(helper, pack.getItem(30).isEmpty() && count(Carried.of(player), LimeModule.SLAKED_LIME.get()) == 1, "Quicklime slakes in a wet basket");
        check(helper, inside(WornPack.get(player), stack -> stack.has(LifeModule.MADE_DAY.get())) == 1, "Meat in the basket is dated");
        helper.setBlock(pool, Blocks.AIR);

        // instruments, reagents, tools and materials are found in it, and used up in it
        player.getInventory().clearContent();
        check(helper, !InstrumentReach.compute(player).contains(Instrument.BALANCE), "No balance at hand");
        pack.setItem(50, new ItemStack(KnowledgeModule.BALANCE.get()));
        pack.setItem(51, new ItemStack(KnowledgeModule.ASSAY_REAGENT.get(), 2));
        check(helper, InstrumentReach.compute(player).contains(Instrument.BALANCE), "The balance in the basket counts");
        check(helper, AssayBenchBlock.assay(player, new ItemStack(Items.RAW_COPPER)) == AssayBenchBlock.Result.ASSAYED
                && inside(WornPack.get(player), KnowledgeModule.ASSAY_REAGENT.get()) == 1, "An assay uses one reagent from the basket");
        BlockPos bench = new BlockPos(6, 1, 6);
        helper.setBlock(bench, PowerModule.WOODWORKING_BENCH.get());
        WoodworkingBenchBlockEntity joinery = helper.getBlockEntity(bench);
        int slot = 52;
        for (String tool : new String[] {"iron_saw", "hand_plane", "iron_chisel"}) pack.setItem(slot++, new ItemStack(item(tool)));
        for (var input : joinery.recipe().inputs()) pack.setItem(slot++, input.ingredient().getItems()[0].copyWithCount(input.count()));
        check(helper, joinery.craft(player), "The joiner's bench takes tools and wood from the basket");
        check(helper, inside(WornPack.get(player), stack -> stack.getDamageValue() == 1) == 3 && pack.getItem(55).isEmpty(), "The tools wear, the wood is gone");

        // every screen with the 36 slots reaches it: the crafting grid and a chest take from it, an anvil has no use for cobble and lets it go home
        pack.setItem(60, new ItemStack(Items.OAK_LOG));
        AbstractContainerMenu table = open(player, (id, inventory, who) -> new CraftingMenu(id, inventory, ContainerLevelAccess.NULL));
        shift(player, table, 46 + 60);
        check(helper, table.getSlot(1).getItem().is(Items.OAK_LOG) && pack.getItem(60).isEmpty(), "Shift sends a log from the basket to the grid");
        table.getSlot(1).set(ItemStack.EMPTY);
        pack.setItem(61, new ItemStack(Items.COBBLESTONE, 7));
        AbstractContainerMenu anvil = open(player, (id, inventory, who) -> new AnvilMenu(id, inventory));
        shift(player, anvil, find(anvil, Items.COBBLESTONE));
        check(helper, pack.getItem(61).isEmpty() && player.getInventory().countItem(Items.COBBLESTONE) == 7, "and the cobble to the inventory");
        for (int i = 0; i < 36; i++) player.getInventory().setItem(i, new ItemStack(Items.COBBLESTONE, 64));
        BlockPos chestPos = new BlockPos(2, 1, 2);
        helper.setBlock(chestPos, Blocks.CHEST);
        ChestBlockEntity chest = helper.getBlockEntity(chestPos);
        chest.setItem(0, new ItemStack(Items.RAW_COPPER, 10));
        pack.setItem(0, new ItemStack(Items.RAW_COPPER, 60));
        AbstractContainerMenu store = open(player, chest);
        shift(player, store, 0);
        check(helper, chest.isEmpty() && pack.getItem(0).getCount() == 64 && count(pack, Items.RAW_COPPER) == 70, "Out of a chest past a full inventory into the basket");
        shift(player, store, 27 + 36);
        check(helper, chest.countItem(Items.RAW_COPPER) == 64 && pack.getItem(0).isEmpty(), "and back into the chest");
        chest.clearContent();

        // two players, one piece
        ServerPlayer rival = TestPlayers.survivor(helper, "rival");
        rival.moveTo(at);
        WornPack.wear(rival, new ItemStack(HaulageModule.GRASS_SATCHEL.get()));
        for (ServerPlayer each : List.of(player, rival)) for (int i = 0; i < 36; i++) each.getInventory().setItem(i, new ItemStack(Items.COBBLESTONE, 64));
        ItemEntity last = drop(helper, player, new ItemStack(Items.EMERALD));
        last.playerTouch(player);
        last.playerTouch(rival);
        chest.setItem(0, new ItemStack(Items.NETHER_STAR));
        AbstractContainerMenu mine = open(player, chest), theirs = open(rival, chest);
        shift(player, mine, 0);
        shift(rival, theirs, 0);
        check(helper, count(Carried.of(player), Items.EMERALD) + count(Carried.of(rival), Items.EMERALD) == 1
                && count(Carried.of(player), Items.NETHER_STAR) + count(Carried.of(rival), Items.NETHER_STAR) + chest.countItem(Items.NETHER_STAR) == 1,
                "Only one of the two gets the last piece");

        // through the End gate the pack stays on, death drops it with its load, once
        player = player.server.getPlayerList().respawn(player, true, Entity.RemovalReason.CHANGED_DIMENSION);
        player.moveTo(at);
        check(helper, PackContainer.of(player).getItem(80).getCount() == 5, "The pack comes along through a gate");
        player.die(helper.getLevel().damageSources().generic());
        AABB around = new AABB(player.blockPosition()).inflate(4);
        int dropped = helper.getLevel().getEntitiesOfClass(ItemEntity.class, around).stream().mapToInt(entity -> inside(entity.getItem(), Items.DIAMOND)).sum();
        check(helper, dropped == 5 && WornPack.get(player).isEmpty() && PackContainer.of(player).getContainerSize() == 0, "Death drops the basket with its load, got " + dropped);
        helper.getLevel().getEntitiesOfClass(ItemEntity.class, around).forEach(Entity::discard);
        remove(player);
        remove(rival);

        // the panel: in the smallest windows the last cell still comes into view, clear of the inventory and of a recipe viewer
        for (int[] window : new int[][] {{427, 240}, {320, 240}}) {
            for (int viewer : new int[] {0, 80}) {
                PackLayout panel = PackLayout.of(window[0], window[1], 176, 166, 81, -1, viewer);
                PackLayout beside = PackLayout.of(window[0], window[1], 176, 166, 81, (window[0] - 176) / 2, 0);
                check(helper, beside.columns() > 0 && beside.x() + beside.width() <= window[0], "and beside a screen that stays put: " + beside);
                check(helper, panel.columns() > 0 && panel.columns() * panel.rows() >= 81 && panel.visible() > 0 && panel.left() >= 0
                        && panel.x() >= panel.left() + 176 && panel.x() + panel.width() <= window[0] && panel.y() >= 0 && panel.y() + panel.height() <= window[1],
                        "The panel fits a " + window[0] + " x " + window[1] + " window: " + panel);
            }
        }
        helper.succeed();
    }

    private static void check(GameTestHelper helper, boolean holds, String what) {
        helper.assertTrue(holds, what);
    }

    private static Item item(String name) {
        return BuiltInRegistries.ITEM.get(ResourceLocation.fromNamespaceAndPath(TRTR.MODID, name));
    }

    private static long usable(InventoryMenu menu) {
        return menu.slots.stream().skip(PACK).filter(Slot::isActive).count();
    }

    private static int find(AbstractContainerMenu menu, ItemLike wanted) {
        for (Slot slot : menu.slots) if (slot.getItem().is(wanted.asItem())) return slot.index;
        return -1;
    }

    private static AbstractContainerMenu open(ServerPlayer player, MenuConstructor menu) {
        player.openMenu(new SimpleMenuProvider(menu, Component.empty()));
        return player.containerMenu;
    }

    private static void shift(Player player, AbstractContainerMenu menu, int slot) {
        menu.clicked(slot, 0, ClickType.QUICK_MOVE, player);
    }

    private static int count(Container container, Item item) {
        return container.countItem(item);
    }

    /** 背包物品自己的组件里记着几件：确认改动真的写回去了。 */
    private static int inside(ItemStack pack, Item item) {
        return pack.getOrDefault(DataComponents.CONTAINER, ItemContainerContents.EMPTY).nonEmptyStream().filter(stack -> stack.is(item)).mapToInt(ItemStack::getCount).sum();
    }

    private static int inside(ItemStack pack, Predicate<ItemStack> wanted) {
        return (int) pack.getOrDefault(DataComponents.CONTAINER, ItemContainerContents.EMPTY).nonEmptyStream().filter(wanted).count();
    }

    private static ItemEntity drop(GameTestHelper helper, Player at, ItemStack stack) {
        ItemEntity entity = new ItemEntity(helper.getLevel(), at.getX(), at.getY(), at.getZ(), stack);
        entity.setNoPickUpDelay();
        helper.getLevel().addFreshEntity(entity);
        return entity;
    }

    private static boolean pickUp(GameTestHelper helper, Player player, ItemStack stack) {
        ItemEntity entity = drop(helper, player, stack);
        entity.playerTouch(player);
        return entity.isRemoved();
    }

    /** 存盘、退出、再进来。 */
    private static ServerPlayer relog(GameTestHelper helper, ServerPlayer player) {
        CompoundTag saved = player.saveWithoutId(new CompoundTag());
        saved.remove("UUID");
        remove(player);
        ServerPlayer back = TestPlayers.survivor(helper, player.getScoreboardName());
        back.load(saved);
        HaulageEvents.settle(back);
        return back;
    }

    private static void remove(ServerPlayer player) {
        player.server.getPlayerList().remove(player);
    }
}
