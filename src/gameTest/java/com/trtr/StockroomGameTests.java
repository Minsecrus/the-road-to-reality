package com.trtr;

import static com.trtr.SettlerGameTests.CENTER;
import static com.trtr.SettlerGameTests.CHEST;
import static com.trtr.SettlerGameTests.STORE_FLAG;
import static com.trtr.SettlerGameTests.assign;
import static com.trtr.SettlerGameTests.chest;
import static com.trtr.SettlerGameTests.civ;
import static com.trtr.SettlerGameTests.click;
import static com.trtr.SettlerGameTests.finish;
import static com.trtr.SettlerGameTests.floor;
import static com.trtr.SettlerGameTests.player;
import static com.trtr.SettlerGameTests.settlement;
import static com.trtr.SettlerGameTests.settler;
import static com.trtr.SettlerGameTests.stock;
import static com.trtr.SettlerGameTests.stored;
import static com.trtr.SettlerGameTests.work;

import java.util.List;

import com.trtr.component.Weights;
import com.trtr.power.PowerModule;
import com.trtr.power.WoodworkingBenchBlockEntity;
import com.trtr.rockbreak.RockBreakModule;
import com.trtr.settler.ContractItem;
import com.trtr.settler.Mastery;
import com.trtr.settler.Professions;
import com.trtr.settler.Settlement;
import com.trtr.settler.SettlementData;
import com.trtr.settler.Settlements;
import com.trtr.settler.SettlerEntity;
import com.trtr.settler.SettlerModule;
import com.trtr.settler.StockCardItem;
import com.trtr.settler.Store;
import com.trtr.settler.Town;
import com.trtr.settler.Towns;
import com.trtr.settler.TradeMenu;
import com.trtr.storage.Nearby;
import com.trtr.storage.ShelfBlockEntity;
import com.trtr.storage.StorageModule;
import com.trtr.storage.ToteBlockEntity;
import com.trtr.storage.ToteItem;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.inventory.CraftingMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BarrelBlockEntity;
import net.minecraft.world.phys.AABB;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** 仓库的簿子：留给谁的别人拿不走，玩家的工作台和工人守同一套规矩；车夫不空着回来；和邻镇的合同。 */
@GameTestHolder(TRTR.MODID)
@PrefixGameTestTemplate(false)
public class StockroomGameTests {
    private static int near(ServerPlayer player, BlockPos bench, net.minecraft.world.item.Item item) {
        return Nearby.of(player, bench).countItem(item);
    }

    @GameTest(template = "empty")
    public static void whatIsSetAsideNobodyElseTakes(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        floor(helper, Blocks.DIRT);
        FakePlayer owner = player(helper, "stockroom-owner");
        Settlement settlement = settlement(helper, owner);
        // ---- a carpenter who wants four planks and a stick for a gear
        BlockPos bench = new BlockPos(5, 2, 1), table = new BlockPos(2, 2, 2);
        helper.setBlock(bench, PowerModule.WOODWORKING_BENCH.get());
        helper.<WoodworkingBenchBlockEntity>getBlockEntity(bench).select("wooden_gear");
        for (var tool : com.trtr.power.WoodworkingRecipes.ALL_TOOLS) {
            ItemStack any = net.minecraft.core.registries.BuiltInRegistries.ITEM.getOrCreateTag(com.trtr.power.WoodworkingRecipes.toolTag(tool)).get(0).value().getDefaultInstance();
            helper.<WoodworkingBenchBlockEntity>getBlockEntity(bench).hang(any);
        }
        helper.setBlock(table, Blocks.CRAFTING_TABLE);
        stock(helper, new ItemStack(Items.OAK_PLANKS, 5), new ItemStack(Items.STICK, 1));
        Mastery.grant(level, owner.getUUID(), Professions.CARPENTER.id());
        SettlerEntity carpenter = settler(helper, settlement);
        helper.assertTrue(assign(helper, owner, carpenter, bench) == null, "A carpenter at his bench");
        helper.assertTrue(carpenter.workStep(), "He goes to the store for the first of the two");
        Store store = settlement.store(level);
        helper.assertTrue(store.count(Items.OAK_PLANKS) == 1 && store.count(Items.STICK) == 0,
                "The whole lot is his before he has all of it: " + store.count(Items.OAK_PLANKS) + " planks, " + store.count(Items.STICK) + " sticks");
        helper.assertTrue(stored(helper, Items.STICK) == 1, "though the stick still lies in the chest");
        helper.assertTrue(Store.held(level, helper.absolutePos(CHEST)).stream().anyMatch(held -> held.why().getString().contains(carpenter.getName().getString())), "and it says whose it is");

        // ---- two players at the crafting table: the same rule, and the last plank goes once
        ServerPlayer first = TestPlayers.survivor(helper, "first-at-the-table"), second = TestPlayers.survivor(helper, "second-at-the-table");
        for (ServerPlayer each : List.of(first, second)) each.setPos(helper.absoluteVec(new net.minecraft.world.phys.Vec3(3, 2, 3)));
        BlockPos at = helper.absolutePos(table);
        helper.assertTrue(near(first, at, Items.OAK_PLANKS) == 0, "A stranger takes nothing from somebody's store");
        settlement.authorise(first.getUUID());
        settlement.authorise(second.getUUID());
        helper.assertTrue(near(first, at, Items.OAK_PLANKS) == 1 && near(first, at, Items.STICK) == 0, "Of the store, what nobody has spoken for");
        Container mine = Nearby.of(first, at), theirs = Nearby.of(second, at);
        int slot = -1;
        for (int i = 0; i < mine.getContainerSize(); i++) if (mine.getItem(i).is(Items.OAK_PLANKS)) slot = i;
        helper.assertTrue(mine.removeItem(slot, 1).getCount() == 1 && theirs.removeItem(slot, 1).isEmpty(), "Two reach for the last plank: one gets it");

        // ---- the book is in the save
        Settlement back = SettlementData.load(SettlementData.get(level).save(new CompoundTag(), level.registryAccess()), level.registryAccess()).byId(settlement.id());
        helper.assertTrue(back.stockroom().claims().size() == settlement.stockroom().claims().size() && !back.stockroom().claims().isEmpty(), "What is spoken for outlives a restart");

        work(helper, carpenter);
        helper.assertTrue(stored(helper, PowerModule.WOODEN_GEAR.get()) == 1 && settlement.stockroom().claims().isEmpty(), "He makes his gear and is done with the book");

        // ---- a card on the flag: one gear in stock is enough, so he leaves the timber alone
        click(helper, owner, STORE_FLAG, StockCardItem.of(new ItemStack(PowerModule.WOODEN_GEAR.get()), 1), Direction.UP);
        stock(helper, new ItemStack(Items.OAK_PLANKS, 8), new ItemStack(Items.STICK, 2));
        helper.assertTrue(work(helper, carpenter) == 0 && stored(helper, Items.OAK_PLANKS) == 8, "Enough in stock: he makes no more");
        chest(helper).setItem(0, ItemStack.EMPTY);
        chest(helper).clearContent();
        stock(helper, new ItemStack(Items.OAK_PLANKS, 8), new ItemStack(Items.STICK, 2));
        work(helper, carpenter);
        helper.assertTrue(stored(helper, PowerModule.WOODEN_GEAR.get()) == 1 && stored(helper, Items.OAK_PLANKS) == 4, "One is gone: he makes one and stops");

        // ---- the recipe book of the crafting table fills the grid from the chest and from a shelf
        BlockPos shelf = table.east(2);
        helper.setBlock(shelf, StorageModule.SHELF.get());
        helper.<ShelfBlockEntity>getBlockEntity(shelf).setItem(4, new ItemStack(Items.COBBLESTONE));
        chest(helper).clearContent();
        stock(helper, new ItemStack(Items.STICK));
        RecipeHolder<?> pick = level.getRecipeManager().byKey(ResourceLocation.withDefaultNamespace("lever")).orElseThrow();
        first.getRecipeBook().add(pick);
        CraftingMenu menu = new CraftingMenu(1, first.getInventory(), net.minecraft.world.inventory.ContainerLevelAccess.create(level, at));
        menu.handlePlacement(false, pick, first);
        helper.assertTrue(!menu.getSlot(0).getItem().isEmpty() && stored(helper, Items.STICK) == 0 && helper.<ShelfBlockEntity>getBlockEntity(shelf).isEmpty(),
                "One click on " + pick.id() + " and the makings come off the shelf and out of the chest: " + menu.getSlot(0).getItem());
        menu.removed(first);

        // ---- his own box: what is in it is his alone, he puts back what he had from it, and it moves with its load
        BlockPos box = STORE_FLAG.east();
        helper.setBlock(box, StorageModule.TOTE.get());
        ToteBlockEntity tote = helper.getBlockEntity(box);
        tote.setItem(0, new ItemStack(Items.OAK_PLANKS, 4));
        ItemStack tag = new ItemStack(SettlerModule.WORK_TAG.get());
        tag.set(SettlerModule.SETTLER_REF.get(), carpenter.getUUID());
        click(helper, owner, box, tag, Direction.UP);
        helper.assertTrue(settlement.store(level).count(Items.OAK_PLANKS) == 0 && settlement.store(level).as(carpenter.getUUID()).count(Items.OAK_PLANKS) == 4, "Only he draws on his box");
        List<ItemStack> drawn = settlement.store(level).as(carpenter.getUUID()).take(stack -> stack.is(Items.OAK_PLANKS), 4);
        ItemStack unused = drawn.getFirst().copyWithCount(3);
        settlement.store(level).as(carpenter.getUUID()).insert(unused);
        helper.assertTrue(tote.countItem(Items.OAK_PLANKS) == 3 && stored(helper, Items.OAK_PLANKS) == 0, "and what he brings back goes into it");
        level.destroyBlock(helper.absolutePos(box), true);
        ItemEntity dropped = level.getEntitiesOfClass(ItemEntity.class, new AABB(helper.absolutePos(box)).inflate(2), item -> item.getItem().is(StorageModule.TOTE_ITEM.get())).getFirst();
        helper.assertTrue(!ToteItem.empty(dropped.getItem()) && Weights.kg(dropped.getItem()) > 3 * Weights.kgEach(new ItemStack(Items.OAK_PLANKS)), "The box comes up with its load, and weighs it");
        dropped.discard();
        for (ServerPlayer each : List.of(first, second)) level.getServer().getPlayerList().remove(each);
        finish(helper, settlement);
    }

    /** 工地在聚落外面：矿石运回来，工地缺的支护木捎过去；家里自己常备的留着。封着的箱子整箱到，空箱跟车走。 */
    @GameTest(template = "plant")
    public static void theCarterDoesNotComeBackEmptyHanded(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        for (int x = 0; x < 16; x++) for (int z = 0; z < 16; z++) helper.setBlock(new BlockPos(x, 1, z), Blocks.DIRT);
        FakePlayer owner = player(helper, "haul-owner");
        Settlement settlement = settlement(helper, owner);
        BlockPos depot = new BlockPos(13, 2, 13), home = STORE_FLAG.south(), site = depot.west();
        helper.setBlock(site, SettlerModule.STORAGE_FLAG.get());
        click(helper, owner, site, ItemStack.EMPTY, Direction.UP); // it says whose store it is, and is claimed
        helper.setBlock(depot, SettlerModule.ROUTE_FLAG.get());
        helper.setBlock(home, SettlerModule.ROUTE_FLAG.get());
        settlement.link(helper.absolutePos(depot), helper.absolutePos(home));
        helper.setBlock(depot.east(), Blocks.BARREL);
        BarrelBlockEntity barrel = helper.getBlockEntity(depot.east());
        barrel.setItem(0, new ItemStack(Items.RAW_COPPER, 40));
        barrel.setItem(1, new ItemStack(StorageModule.TOTE_ITEM.get())); // an open box to pack into
        helper.setBlock(depot.north(), StorageModule.TOTE.get());
        ToteBlockEntity sealed = helper.getBlockEntity(depot.north());
        sealed.setItem(0, new ItemStack(Items.IRON_INGOT, 7));
        sealed.setLabel(new com.trtr.storage.ToteLabel(java.util.Optional.empty(), sealed.getName(), 0, helper.absolutePos(depot)));
        ItemStack prop = new ItemStack(RockBreakModule.TIMBER_PROP_ITEM.get());
        stock(helper, prop.copyWithCount(20));
        click(helper, owner, site, StockCardItem.of(prop, 8), Direction.UP);
        click(helper, owner, STORE_FLAG, StockCardItem.of(prop, 15), Direction.UP);
        SettlerEntity carter = settler(helper, settlement);
        carter.setPos(net.minecraft.world.phys.Vec3.atBottomCenterOf(helper.absolutePos(depot.south())));
        carter.assign(Professions.CARTER, helper.absolutePos(depot));
        int steps = 0;
        do { // a step does not walk him there: he is put where the trip has got to
            boolean back = carter.jobData().getInt("trip") == 2 && carter.inventory().countItem(prop.getItem()) == 0;
            carter.setPos(net.minecraft.world.phys.Vec3.atBottomCenterOf(helper.absolutePos(back ? home.south() : depot.south())));
        } while (carter.workStep() && ++steps < 40);

        helper.assertTrue(stored(helper, Items.RAW_COPPER) == 40, "The ore is in the store at home: " + stored(helper, Items.RAW_COPPER));
        helper.assertTrue(stored(helper, stack -> stack.getItem() instanceof ToteItem && !ToteItem.empty(stack) && !ToteItem.open(stack)) == 1
                && helper.getBlockState(depot.north()).isAir(), "The sealed box came whole");
        helper.assertTrue(stored(helper, prop.getItem()) == 15 && barrel.countItem(prop.getItem()) == 5,
                "The mine wanted eight props and home could spare five: " + stored(helper, prop.getItem()) + " and " + barrel.countItem(prop.getItem()));
        helper.assertTrue(carter.inventory().countItem(StorageModule.TOTE_ITEM.get()) == 1 && carter.carriedCount() == 1, "The empty box stays with him for the next load");
        Settlement.Run run = settlement.lastRun(helper.absolutePos(depot));
        helper.assertTrue(run != null && run.kgOut() > run.kgBack() && run.kgBack() > 0, "and the flag knows what went each way: " + run);
        finish(helper, settlement);
    }

    /** 同一个主人的两处聚落：这一处的车夫把石头送过去，那一处仓里多的木板，他照这一处牌子上缺的数捎回来。 */
    @GameTest(template = "yard")
    public static void twoSettlementsOfOneOwnerSupplyEachOther(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        civ(helper, 0);
        for (int x = 0; x < 26; x++) for (int z = 0; z < 9; z++) helper.setBlock(new BlockPos(x, 1, z), Blocks.STONE);
        FakePlayer owner = player(helper, "two-places");
        Settlement here = settlement(helper, owner);
        SettlementData data = SettlementData.get(level);
        Settlement there = data.create(helper.absolutePos(new BlockPos(20, 2, 4)), owner.getUUID(), Settlements.day(level));
        there.setRadius(4);
        BlockPos chest = new BlockPos(22, 2, 4), depot = new BlockPos(21, 2, 3), home = new BlockPos(2, 2, 1);
        helper.setBlock(chest, Blocks.BARREL);
        helper.setBlock(chest.south(), SettlerModule.STORAGE_FLAG.get());
        there.addStorage(helper.absolutePos(chest.south()));
        BarrelBlockEntity barrel = helper.getBlockEntity(chest);
        barrel.setItem(0, new ItemStack(Items.OAK_PLANKS, 40));
        helper.setBlock(depot, SettlerModule.ROUTE_FLAG.get());
        helper.setBlock(home, SettlerModule.ROUTE_FLAG.get());
        helper.assertTrue(com.trtr.settler.RouteFlagBlock.link(level, owner, helper.absolutePos(home), helper.absolutePos(depot)) == null, "A route between the two");
        here.stockroom().want(helper.absolutePos(CENTER.above(2)), here.store(level), List.of(new com.trtr.settler.Stockroom.Want(new ItemStack(Items.OAK_PLANKS), 24, net.minecraft.network.chat.Component.empty())));
        stock(helper, new ItemStack(Items.COBBLESTONE, 30));
        SettlerEntity carter = settler(helper, here);
        carter.assign(Professions.CARTER, helper.absolutePos(home));
        int steps = 0;
        do { // a step does not walk him there: he is put where the trip has got to
            boolean far = carter.jobData().getInt("trip") == 1 || carter.jobData().getInt("trip") == 2 && carter.inventory().countItem(Items.OAK_PLANKS) < 24;
            carter.setPos(net.minecraft.world.phys.Vec3.atBottomCenterOf(helper.absolutePos(far ? depot.north() : home.north())));
        } while (carter.workStep() && ++steps < 40 && here.lastRun(helper.absolutePos(home)) == null);
        helper.assertTrue(barrel.countItem(Items.COBBLESTONE) == 30, "The stone is in the other store: " + barrel.countItem(Items.COBBLESTONE) + ", " + carter.jobData() + carter.inventory().getItems());
        helper.assertTrue(stored(helper, Items.OAK_PLANKS) == 24 && barrel.countItem(Items.OAK_PLANKS) == 16, "and as many planks as are wanted here came back: " + stored(helper, Items.OAK_PLANKS));
        data.remove(there);
        finish(helper, here);
    }

    private static ItemStack contract(FakePlayer player, TradeMenu menu, String need) {
        menu.refresh();
        for (int page = 0; page < menu.pages(); page++) {
            for (int index = 0; index < TradeMenu.OFFERS; index++) {
                ContractItem.Paper paper = menu.offer(index).get(SettlerModule.CONTRACT.get());
                if (paper == null || !paper.good().equals(need)) continue;
                menu.clickMenuButton(player, index);
                for (ItemStack stack : player.getInventory().items) if (stack.is(SettlerModule.SUPPLY_CONTRACT.get())) return stack.split(1);
            }
            menu.clickMenuButton(player, TradeMenu.NEXT);
        }
        return ItemStack.EMPTY;
    }

    @GameTest(template = "empty")
    public static void aTownOrdersAheadAndIsSuppliedInLots(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        civ(helper, 0);
        floor(helper, Blocks.DIRT);
        FakePlayer owner = player(helper, "contract-owner");
        Settlement settlement = settlement(helper, owner);
        SettlementData data = SettlementData.get(level);
        Town town = data.addTown(helper.absolutePos(CENTER).offset(900, 0, -700), List.of("trtr:salt", "trtr:alum", "minecraft:leather"));
        settlement.setNeighbour(town);
        Towns.settle(level, town, Settlements.day(level) + 60); // by then what they had laid in is broken or worn
        BlockPos flag = new BlockPos(6, 2, 6);
        helper.setBlock(flag, SettlerModule.ROUTE_FLAG.get());
        helper.setBlock(flag.east(), SettlerModule.MARKET_STALL.get());
        TradeMenu menu = TradeMenu.abroad(1, owner.getInventory(), town, helper.absolutePos(flag.east()));
        List<String> ordered = new java.util.ArrayList<>();
        for (int index = 0; index < TradeMenu.OFFERS; index++) if (menu.offer(index).has(SettlerModule.CONTRACT.get())) ordered.add(menu.offer(index).get(SettlerModule.CONTRACT.get()).toString());
        ItemStack paper = contract(owner, menu, "trtr:tallow_candle");
        ContractItem.Paper terms = paper.get(SettlerModule.CONTRACT.get());
        helper.assertTrue(terms != null && terms.count() > 1, "A salt town without cattle would order candles: " + terms + " among " + ordered);
        click(helper, owner, STORE_FLAG, paper, Direction.UP);
        helper.assertTrue(paper.isEmpty() && contract(owner, menu, "trtr:tallow_candle").isEmpty(), "Signed, and off the counter");

        // ---- what comes in is kept for it, and nobody else gets it
        ItemStack candle = new ItemStack(net.minecraft.core.registries.BuiltInRegistries.ITEM.get(ResourceLocation.parse("trtr:tallow_candle")));
        int lot = terms.count() / 2;
        ItemStack share = candle.copyWithCount(lot);
        double owed = town.owed(owner.getUUID()), earned = Towns.sell(level, town, owner.getUUID(), share);
        helper.assertTrue(share.isEmpty() && Math.abs(earned - lot * terms.price()) < 1e-6 && Math.abs(town.owed(owner.getUUID()) - owed - earned) < 1e-6,
                "The first lot is paid for at the price agreed: " + earned + " for " + lot + " at " + terms.price());
        int rest = terms.count() - lot;
        for (int left = rest + 3; left > 0; left -= candle.getMaxStackSize()) stock(helper, candle.copyWithCount(Math.min(left, candle.getMaxStackSize())));
        helper.assertTrue(settlement.store(level).count(candle.getItem()) == 3, "All but three are spoken for: " + settlement.store(level).count(candle.getItem()));
        Settlement back = SettlementData.load(data.save(new CompoundTag(), level.registryAccess()), level.registryAccess()).byId(settlement.id());
        helper.assertTrue(back.store(level).count(candle.getItem()) == 3, "after a restart too");

        // ---- the carter takes the rest in one load
        SettlerEntity carter = settler(helper, settlement);
        Mastery.grant(level, owner.getUUID(), Professions.CARTER.id());
        helper.assertTrue(assign(helper, owner, carter, flag) == null, "A carter for the road to town");
        work(helper, carter);
        helper.assertTrue(stored(helper, candle.getItem()) == 3 && Store.held(level, helper.absolutePos(CHEST)).isEmpty(), "Delivered in full: " + stored(helper, candle.getItem()) + " left");

        // ---- one that is let slide: it lapses, and they will not sign another for a while
        paper = contract(owner, menu, "trtr:cloth");
        helper.assertTrue(!paper.isEmpty(), "They would order cloth as well");
        click(helper, owner, STORE_FLAG, paper, Direction.UP);
        helper.assertTrue(!Store.held(level, helper.absolutePos(CHEST)).isEmpty(), "Signed");
        Towns.settle(level, town, Settlements.day(level) + 90);
        helper.assertTrue(Store.held(level, helper.absolutePos(CHEST)).isEmpty(), "Past its day: off the book");
        ItemStack again = contract(owner, menu, "trtr:cloth");
        if (!again.isEmpty()) {
            click(helper, owner, STORE_FLAG, again, Direction.UP);
            helper.assertTrue(!again.isEmpty(), "and they remember it");
        }
        data.removeTown(town);
        finish(helper, settlement);
    }
}
