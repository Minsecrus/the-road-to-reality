package com.trtr;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

import static com.trtr.SettlerGameTests.CENTER;
import static com.trtr.SettlerGameTests.civ;
import static com.trtr.SettlerGameTests.finish;
import static com.trtr.SettlerGameTests.floor;
import static com.trtr.SettlerGameTests.player;
import static com.trtr.SettlerGameTests.settlement;
import static com.trtr.SettlerGameTests.stock;
import static com.trtr.SettlerGameTests.stored;

import java.util.UUID;

import com.trtr.chem.ElectricSubstances;
import com.trtr.chem.Heat;
import com.trtr.chem.Mixture;
import com.trtr.chem.TRTRSubstances;
import com.trtr.component.Compositions;
import com.trtr.electric.ElectricModule;
import com.trtr.geology.GeoOres;
import com.trtr.leadsilver.LeadSilverModule;
import com.trtr.life.LifeModule;
import com.trtr.process.Ores;
import com.trtr.process.SettlerRules;
import com.trtr.process.geo.OreType;
import com.trtr.settler.Prices;
import com.trtr.settler.Settlement;
import com.trtr.settler.Settlements;
import com.trtr.settler.SettlerEntity;
import com.trtr.settler.SettlerModule;
import com.trtr.settler.TradeMenu;
import com.trtr.settler.Trading;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** 经济（docs/021 四）：价值覆盖、交易界面背后的买卖、找零。 */
@GameTestHolder(TRTR.MODID)
@PrefixGameTestTemplate(false)
public class SettlerEconomyGameTests {
    /** Where the walk writes what it found, for the report: one item id a line. */
    public static final Path UNPRICED = Path.of("trtr-unpriced-items.txt");

    /** Every item of the mod that is not marked as untradeable, priced at the highest level (every route known). */
    static List<String> unpriced() {
        List<String> missing = new ArrayList<>();
        for (Item item : BuiltInRegistries.ITEM) {
            ResourceLocation id = BuiltInRegistries.ITEM.getKey(item);
            if (!id.getNamespace().equals(TRTR.MODID)) continue;
            ItemStack stack = new ItemStack(item);
            if (stack.is(SettlerModule.NOT_TRADEABLE) || stack.is(SettlerModule.PRICED_BY_CONTENTS)) continue;
            double value = Prices.base(stack, 8);
            if (!Double.isFinite(value) || value <= 0) missing.add(id.toString());
        }
        return missing;
    }

    @GameTest(template = "empty")
    public static void everyTradeableItemOfTheModHasAPrice(GameTestHelper helper) {
        List<String> missing = unpriced();
        try {
            Files.write(UNPRICED, missing);
        } catch (IOException error) {
            throw new IllegalStateException(error);
        }
        helper.assertTrue(missing.isEmpty(), missing.size() + " tradeable item(s) have neither a seed, a route nor priced contents: "
                + missing.subList(0, Math.min(12, missing.size())) + " (full list in " + UNPRICED.toAbsolutePath() + ")");
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void pricesFollowContentsRecipesAndTheReferenceTable(GameTestHelper helper) {
        // Carriers told apart by composition: a bare one is worth nothing, a filled one what it holds.
        helper.assertTrue(!Double.isFinite(Prices.base(new ItemStack(ElectricModule.METAL_BUTTON.get()), 8)), "An empty button has no price");
        ItemStack rich = GeoOres.chunk(OreType.CHALCOPYRITE, Ores.Grade.RICH);
        ItemStack poor = GeoOres.chunk(OreType.CHALCOPYRITE, Ores.Grade.POOR);
        helper.assertTrue(Prices.base(rich, 2) > Prices.base(poor, 2) && Prices.base(poor, 2) > 0,
                "Rich ore is worth more than poor: " + Prices.base(rich, 2) + " / " + Prices.base(poor, 2));
        helper.assertTrue(Prices.base(rich, 8) < Prices.base(rich, 2), "and less once copper is cheap");
        for (Item carrier : new Item[] {TRTRItems.SLAG.get(), SettlerModule.COIN.get()}) {
            helper.assertTrue(new ItemStack(carrier).is(SettlerModule.PRICED_BY_CONTENTS), carrier + " is priced by contents");
        }
        // The reference table (docs/021): an ingot is ten mol.
        Mixture copper = Mixture.of(Heat.AMBIENT_K, TRTRSubstances.COPPER, 10);
        ItemStack cast = Compositions.with(Items.COPPER_INGOT, copper);
        helper.assertTrue(Math.abs(Prices.base(cast, 2) - 40) < 1e-6 && Math.abs(Prices.base(cast, 5) - 15) < 1e-6
                && Math.abs(Prices.base(cast, 8) - 4) < 1e-6, "A cast copper ingot: 40 / 15 / 4, got " + Prices.base(cast, 2));
        ItemStack silver = new ItemStack(LeadSilverModule.SILVER_INGOT.get());
        helper.assertTrue(Math.abs(Prices.base(silver, 5) - 800) < 1e-6 && Math.abs(Prices.base(silver, 8) - 300) < 1e-6,
                "A silver ingot: 800 / 300, got " + Prices.base(silver, 5) + " / " + Prices.base(silver, 8));
        ItemStack aluminium = ElectricModule.metal(Mixture.of(Heat.AMBIENT_K, ElectricSubstances.ALUMINUM, 10));
        helper.assertTrue(Math.abs(Prices.base(aluminium, 8) - 20) < 1e-6, "Ten mol of aluminium at level 8: 20, got " + Prices.base(aluminium, 8));
        ItemStack bar = new ItemStack(com.trtr.forge.ForgeModule.WROUGHT_IRON_BAR.get());
        helper.assertTrue(Math.abs(Prices.base(bar, 5) - 12) < 0.01 && Math.abs(Prices.base(bar, 8) - 1.5) < 0.01,
                "A wrought iron bar: 12 / 1.5, got " + Prices.base(bar, 5) + " / " + Prices.base(bar, 8));
        // Debased metal is not worth the name on it.
        ItemStack leaded = Compositions.with(Items.COPPER_INGOT, Mixture.of(Heat.AMBIENT_K, TRTRSubstances.COPPER, 5)
                .plus(com.trtr.chem.LeadSilverSubstances.LEAD, 5));
        helper.assertTrue(Prices.base(leaded, 2) < Prices.base(cast, 2), "Half lead, less than copper");
        // Anything made at a crafting grid is priced through its recipe.
        double tag = Prices.base(new ItemStack(SettlerModule.WORK_TAG.get()), 1);
        double flag = Prices.base(new ItemStack(SettlerModule.MINE_FLAG_ITEM.get()), 2);
        helper.assertTrue(tag > 0 && tag < 0.2 && flag > tag, "A work tag is a quarter of a plank and a flint blade: " + tag + ", a flag more: " + flag);
        double ring = Prices.base(new ItemStack(SettlerModule.COPPER_RING.get()), 2);
        helper.assertTrue(Math.abs(ring - Prices.base(new ItemStack(Items.COPPER_INGOT), 2) / 8) < 0.05, "A copper ring is an eighth of an ingot: " + ring);
        helper.succeed();
    }

    /** The slot frames are painted into the background: each must stand exactly round the slot the menu puts there. */
    @GameTest(template = "empty")
    public static void tradingScreenBackgroundFramesEverySlot(GameTestHelper helper) throws java.io.IOException {
        TradeMenu menu = new TradeMenu(9, player(helper, "trade-frames").getInventory());
        try (var in = com.trtr.TRTR.class.getResourceAsStream("/assets/trtr/textures/gui/container/trade.png")) {
            helper.assertTrue(in != null, "The trading screen has a background");
            var image = javax.imageio.ImageIO.read(in);
            helper.assertTrue(image.getWidth() == 256 && image.getHeight() == 256, "A 256x256 sheet, as GuiGraphics.blit expects");
            for (var slot : menu.slots) {
                helper.assertTrue(image.getRGB(slot.x - 1, slot.y - 1) == 0xFF373737 && image.getRGB(slot.x, slot.y) == 0xFF8B8B8B
                        && image.getRGB(slot.x + 15, slot.y + 15) == 0xFF8B8B8B && image.getRGB(slot.x + 16, slot.y + 16) == 0xFFFFFFFF,
                        "Slot " + slot.index + " at " + slot.x + ", " + slot.y + " stands in a painted frame");
            }
        }
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void tradingScreenBuysSellsAndMakesChangeAndStrangersUseTheirOwnPurse(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        floor(helper, Blocks.DIRT);
        FakePlayer owner = player(helper, "trade-owner");
        FakePlayer stranger = player(helper, "trade-stranger");
        Settlement settlement = settlement(helper, owner);
        civ(helper, 2);
        SettlerEntity trader = Settlements.spawnTrader(level, settlement, helper.absolutePos(CENTER.above()));
        int salt = -1;
        for (int i = 0; i < trader.offers().size(); i++) {
            if (trader.offers().get(i).stack().is(LifeModule.SALT.get())) salt = i;
        }

        // ---- the trader, on the settlement's account
        TradeMenu menu = TradeMenu.withTrader(1, owner.getInventory(), settlement, trader);
        helper.assertTrue(menu.open() && menu.offer(salt).is(LifeModule.SALT.get()) && menu.offer(salt).getCount() == 16,
                "The shelf shows his salt and how much of it");
        helper.assertTrue(Math.abs(menu.price(salt) - Trading.price(level, settlement, trader.offers().get(salt))) < 0.006, "and its price");
        helper.assertTrue(!menu.clickMenuButton(owner, salt), "Nothing on account, nothing bought");
        double ingot = Prices.local(level, settlement, new ItemStack(Items.COPPER_INGOT));
        menu.getSlot(TradeMenu.OFFERS).set(new ItemStack(Items.COPPER_INGOT));
        menu.broadcastChanges();
        helper.assertTrue(Math.abs(menu.sellValue() - ingot) < 0.006, "He offers the local price for a copper ingot: " + menu.sellValue());
        helper.assertTrue(menu.clickMenuButton(owner, TradeMenu.SELL) && menu.sellingStack().isEmpty()
                && Math.abs(settlement.credit() - ingot) < 1e-9 && Math.abs(menu.balance() - ingot) < 0.006, "Sold: on the account");
        double price = Trading.price(level, settlement, trader.offers().get(salt));
        helper.assertTrue(menu.clickMenuButton(owner, salt) && owner.getInventory().countItem(LifeModule.SALT.get()) == 1
                && Math.abs(settlement.credit() - (ingot - price)) < 1e-9 && menu.offer(salt).getCount() == 15, "A click buys one salt");
        // Change: what is left on account, in salt, cloth and copper rings from his purse, the dearest first.
        double before = settlement.credit();
        owner.getInventory().clearContent();
        helper.assertTrue(menu.clickMenuButton(owner, TradeMenu.CHANGE), "He makes change");
        double paid = 0;
        double smallest = Double.MAX_VALUE;
        for (Item coin : new Item[] {LifeModule.SALT.get(), LifeModule.CLOTH.get(), SettlerModule.COPPER_RING.get()}) {
            double each = Prices.base(new ItemStack(coin), 2);
            paid += owner.getInventory().countItem(coin) * each;
            if (trader.till().countItem(coin) > 0) smallest = Math.min(smallest, each);
        }
        helper.assertTrue(paid > 0 && Math.abs(before - paid - settlement.credit()) < 1e-6, "What he hands over comes off the account: " + paid);
        helper.assertTrue(settlement.credit() < smallest, "Only what no piece is small enough for stays: " + settlement.credit());
        TradeMenu theirs = TradeMenu.withTrader(2, stranger.getInventory(), settlement, trader);
        settlement.addCredit(100);
        helper.assertTrue(!theirs.open() && !theirs.clickMenuButton(stranger, salt) && settlement.credit() >= 100,
                "A stranger cannot spend the settlement's account with its trader");

        // ---- the market stall: the communal store at local prices
        net.minecraft.core.BlockPos stall = new net.minecraft.core.BlockPos(6, 2, 6);
        helper.setBlock(stall, SettlerModule.MARKET_STALL.get());
        stock(helper, new ItemStack(Items.BREAD, 10));
        TradeMenu market = TradeMenu.atStall(3, stranger.getInventory(), settlement, helper.absolutePos(stall));
        helper.assertTrue(!market.open() && !market.clickMenuButton(stranger, 0), "A small settlement's stall does not trade with strangers");
        while (settlement.population() < SettlerRules.MARKET_POPULATION) settlement.addResident(UUID.randomUUID());
        market.broadcastChanges();
        helper.assertTrue(market.open() && market.offer(0).is(Items.BREAD), "Thirty people: the market is open, and shows the store");
        helper.assertTrue(!market.clickMenuButton(stranger, 0), "He has nothing on account here yet");
        double credit = settlement.credit();
        double leather = Prices.local(level, settlement, new ItemStack(Items.LEATHER, 1));
        market.getSlot(TradeMenu.OFFERS).set(new ItemStack(Items.LEATHER, 2));
        helper.assertTrue(market.clickMenuButton(stranger, TradeMenu.SELL) && stored(helper, Items.LEATHER) == 2,
                "What he sells goes into the communal store");
        helper.assertTrue(Math.abs(settlement.balance(stranger.getUUID()) - 2 * leather) < 1e-6 && settlement.credit() == credit,
                "and is credited to his own purse, not the settlement's: " + settlement.balance(stranger.getUUID()));
        double bread = market.price(0);
        helper.assertTrue(market.clickMenuButton(stranger, 0) && stranger.getInventory().countItem(Items.BREAD) == 1
                && stored(helper, Items.BREAD) == 9 && settlement.balance(stranger.getUUID()) < 2 * leather, "He buys bread with it: " + bread);
        helper.assertTrue(settlement.credit() == credit, "The settlement's account is untouched by a stranger's dealings");
        // The saved data keeps both purses, and the goods a player has put up for sale at the stall.
        ItemStack ore = Compositions.with(Items.RAW_COPPER, Mixture.of(Heat.AMBIENT_K, TRTRSubstances.CHALCOCITE, 2));
        settlement.postOrder(new Settlement.Order(stranger.getUUID(), ore, 1.5));
        var saved = com.trtr.settler.SettlementData.get(level).save(new net.minecraft.nbt.CompoundTag(), level.registryAccess());
        var loaded = com.trtr.settler.SettlementData.load(saved, level.registryAccess()).byId(settlement.id());
        helper.assertTrue(Math.abs(loaded.balance(stranger.getUUID()) - settlement.balance(stranger.getUUID())) < 1e-9
                && Math.abs(loaded.credit() - credit) < 1e-9, "Purses survive a save");
        helper.assertTrue(loaded.orders().size() == 1 && ItemStack.matches(loaded.orders().getFirst().goods(), ore)
                && loaded.orders().getFirst().seller().equals(stranger.getUUID()) && loaded.orders().getFirst().each() == 1.5,
                "Goods on offer survive a save with what is in them");
        settlement.removeOrder(settlement.orders().getFirst());
        trader.discard();
        finish(helper, settlement);
    }

    @GameTest(template = "empty")
    public static void tradersBringSaltpetrePlatinumAndTheAlloyOres(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        floor(helper, Blocks.DIRT);
        FakePlayer owner = player(helper, "goods-owner");
        Settlement settlement = settlement(helper, owner);
        civ(helper, 4);
        SettlerEntity early = Settlements.spawnTrader(level, settlement, helper.absolutePos(CENTER.above()));
        helper.assertTrue(early.offers().stream().anyMatch(offer -> offer.stack().is(com.trtr.chemworks.ChemWorksModule.SALTPETER.get())),
                "Saltpetre from level 4");
        helper.assertTrue(early.offers().stream().noneMatch(offer -> offer.stack().is(ElectricModule.METAL_BUTTON.get())), "No platinum yet");
        early.discard();
        civ(helper, 8);
        SettlerEntity late = Settlements.spawnTrader(level, settlement, helper.absolutePos(CENTER.above()));
        SettlerEntity.Offer platinum = late.offers().stream().filter(offer -> offer.stack().is(ElectricModule.METAL_BUTTON.get())).findFirst().orElse(null);
        helper.assertTrue(platinum != null && Compositions.of(platinum.stack()).amountOf(ElectricSubstances.PLATINUM) == 0.5
                && platinum.stack().getCount() == 4, "Level 7: four grains of native platinum, half a mol each");
        helper.assertTrue(Math.abs(Trading.price(level, settlement, platinum) - 0.5 * 400 * 2.0) < 1e-6,
                "Priced by the platinum in it, with a long road's freight: " + Trading.price(level, settlement, platinum));
        for (String ore : new String[] {"chromite_ore", "pyrolusite_ore", "bauxite", "fluorite_ore"}) {
            Item item = BuiltInRegistries.ITEM.get(ResourceLocation.fromNamespaceAndPath(TRTR.MODID, ore));
            SettlerEntity.Offer offer = late.offers().stream().filter(o -> o.stack().is(item)).findFirst().orElse(null);
            helper.assertTrue(offer != null && Double.isFinite(Trading.price(level, settlement, offer)) && Trading.price(level, settlement, offer) > 0,
                    "The trader brings " + ore + " and can name a price for it");
        }
        late.discard();
        finish(helper, settlement);
    }
}
