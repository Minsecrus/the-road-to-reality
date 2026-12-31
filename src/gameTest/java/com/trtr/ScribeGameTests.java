package com.trtr;

import static com.trtr.SettlerGameTests.CENTER;
import static com.trtr.SettlerGameTests.CHEST;
import static com.trtr.SettlerGameTests.assign;
import static com.trtr.SettlerGameTests.civ;
import static com.trtr.SettlerGameTests.finish;
import static com.trtr.SettlerGameTests.floor;
import static com.trtr.SettlerGameTests.player;
import static com.trtr.SettlerGameTests.settlement;
import static com.trtr.SettlerGameTests.settler;
import static com.trtr.SettlerGameTests.stock;
import static com.trtr.SettlerGameTests.stored;

import java.util.List;
import java.util.Set;
import java.util.TreeSet;
import java.util.stream.Collectors;

import com.trtr.knowledge.Milestones;
import com.trtr.knowledge.Notebook;
import com.trtr.leadsilver.LeadSilverModule;
import com.trtr.settler.Desk;
import com.trtr.settler.Mastery;
import com.trtr.settler.Prices;
import com.trtr.settler.Professions;
import com.trtr.settler.ScribeBooks;
import com.trtr.settler.ScribeDesk;
import com.trtr.settler.Settlement;
import com.trtr.settler.SettlementData;
import com.trtr.settler.Settlements;
import com.trtr.settler.SettlerEntity;
import com.trtr.settler.SettlerModule;
import com.trtr.settler.TradeMenu;
import com.trtr.settler.Trading;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.EnchantmentTags;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.item.enchantment.ItemEnchantments;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CropBlock;
import net.minecraft.world.level.block.LecternBlock;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** 抄书人（docs/048）：从做成一件事，到书进仓库、卖出去、在学堂里教人；以及那张表没有写错名字。 */
@GameTestHolder(TRTR.MODID)
@PrefixGameTestTemplate(false)
public class ScribeGameTests {
    private static final BlockPos DESK = CENTER.offset(1, 0, 0);

    private static ResourceLocation id(net.minecraft.resources.ResourceKey<Enchantment> key) {
        return key.location();
    }

    private static int books(GameTestHelper helper, net.minecraft.resources.ResourceKey<Enchantment> key, int enchantmentLevel) {
        var enchantment = ScribeBooks.enchantment(helper.getLevel().registryAccess(), key.location());
        return stored(helper, stack -> stack.is(Items.ENCHANTED_BOOK)
                && stack.getOrDefault(DataComponents.STORED_ENCHANTMENTS, ItemEnchantments.EMPTY).getLevel(enchantment) == enchantmentLevel);
    }

    private static void write(GameTestHelper helper, SettlerEntity scribe, java.util.function.BooleanSupplier until) {
        for (int steps = 0; !until.getAsBoolean(); steps++) helper.assertTrue(scribe.workStep() && steps < 400, "The scribe stopped after " + steps + " steps");
    }

    /**
     * 做成过的事才写得出，书架定级数；自己挑的抄到一半，主人的订单插进来，写完再接着抄，纸墨只用一份，存盘读回一页不少；
     * 书进了仓库有价、集市上一本是一本，学堂里照着学快一倍。
     */
    @GameTest(template = "empty")
    public static void theScribeCopiesWhatHasBeenDoneAndOrdersComeFirst(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        floor(helper, Blocks.DIRT);
        FakePlayer owner = player(helper, "scribe-owner");
        ServerPlayer friend = TestPlayers.mock(helper);
        Settlement settlement = settlement(helper, owner);
        settlement.authorise(friend.getUUID());
        civ(helper, 2);
        helper.setBlock(DESK, Blocks.LECTERN);
        BlockPos desk = helper.absolutePos(DESK);
        SettlerEntity scribe = settler(helper, settlement);
        owner.getInventory().add(new ItemStack(Items.BOOK));
        helper.assertTrue(assign(helper, owner, scribe, DESK) != null, "Nobody who has never bound a book can teach one");
        Mastery.scan(level, owner);
        helper.assertTrue(assign(helper, owner, scribe, DESK) != null && scribe.profession() == null, "A lectern without shelves is no place to copy");
        for (int x = 0; x < 9; x++) helper.setBlock(new BlockPos(x, 3, 8), Blocks.BOOKSHELF);
        helper.assertTrue(assign(helper, owner, scribe, DESK) == null && scribe.profession() == Professions.SCRIBE, "With nine it is");

        // Both people who run the place count, and what they have done stands in their notebooks.
        stock(helper, new ItemStack(Items.PAPER, 12), new ItemStack(SettlerModule.INK_STICK.get(), 4), new ItemStack(Items.LEATHER, 2));
        helper.assertTrue(!scribe.workStep(), "Nothing done, nothing to write down");
        Milestones.award(friend, Milestones.TEMPER_COLOUR);
        helper.assertTrue(ScribeBooks.scan(friend) >= 1 && Notebook.of(friend).crafts().stream().anyMatch(craft -> craft.id().equals("temper")),
                "The friend's tempering is in his notebook: " + Notebook.of(friend).crafts());
        owner.getInventory().add(new ItemStack(LeadSilverModule.LEAD_INGOT.get()));
        helper.assertTrue(ScribeBooks.scan(owner) == 1 && ScribeBooks.scan(owner) == 0, "The owner's lead counts once");
        helper.assertTrue(!ScribeDesk.order(level, settlement, desk, id(Enchantments.SHARPNESS), 3), "Sharpness III is beyond nine shelves");
        helper.assertTrue(!ScribeDesk.order(level, settlement, desk, id(Enchantments.MENDING), 1), "nobody has mended a tool");

        // Left to himself he starts on the first book the store lacks, as high as the shelves allow.
        write(helper, scribe, () -> settlement.openDesk(desk).pages() > 10);
        Desk writing = settlement.openDesk(desk);
        helper.assertTrue(writing.current().equals(new Desk.Copy(id(Enchantments.SHARPNESS), 2, false)), "He copies " + writing.current());
        helper.assertTrue(level.getBlockState(desk).getValue(LecternBlock.HAS_BOOK), "The sheets lie open on the lectern");
        double before = writing.pages();
        helper.assertTrue(ScribeDesk.order(level, settlement, desk, id(Enchantments.DENSITY), 2), "Density II can be ordered");
        Settlement reread = SettlementData.load(SettlementData.get(level).save(new CompoundTag(), level.registryAccess()), level.registryAccess()).byId(settlement.id());
        helper.assertTrue(reread.desk(desk).pages() == before && reread.desk(desk).orders().equals(writing.orders()) && reread.desk(desk).current().equals(writing.current()),
                "The desk survives a save");
        write(helper, scribe, () -> books(helper, Enchantments.DENSITY, 2) == 1);
        helper.assertTrue(books(helper, Enchantments.SHARPNESS, 2) == 0, "The order came first");
        write(helper, scribe, () -> writing.current() != null);
        helper.assertTrue(writing.pages() == before, "and he goes on where he left off: " + writing.pages());
        write(helper, scribe, () -> books(helper, Enchantments.SHARPNESS, 2) == 1);
        helper.assertTrue(stored(helper, Items.PAPER) == 0 && stored(helper, SettlerModule.INK_STICK.get()) == 0 && stored(helper, Items.LEATHER) == 0
                && scribe.carriedCount() == 0, "Two books of level II: twelve sheets, four sticks, two hides, no more and no less");
        helper.assertTrue(!level.getBlockState(desk).getValue(LecternBlock.HAS_BOOK) && !scribe.workStep(), "The desk is cleared and the store lacks nothing");

        // For sale: worth more than what went into it, and the stall tells one book from another.
        TradeMenu stall = TradeMenu.atStall(1, owner.getInventory(), settlement, desk);
        int shown = 0;
        for (int slot = 0; slot < TradeMenu.OFFERS; slot++) if (stall.offer(slot).is(Items.ENCHANTED_BOOK)) shown++;
        helper.assertTrue(shown == 2, "Two different books are two wares: " + shown);
        ItemStack sold = ScribeBooks.copy(ScribeBooks.enchantment(level.registryAccess(), id(Enchantments.SHARPNESS)), 5);
        double materials = 15 * Prices.base(new ItemStack(Items.PAPER), 2) + 5 * Prices.base(new ItemStack(SettlerModule.INK_STICK.get()), 2);
        helper.assertTrue(Prices.base(sold, 2) > materials && Trading.sell(level, settlement, sold) > materials && settlement.credit() > materials, "A trader pays for the work in it");

        // A farmer at a school with a book about reaping learns two days in one.
        civ(helper, 5);
        SettlerEntity farmer = settler(helper, settlement);
        BlockPos field = new BlockPos(2, 2, 5);
        helper.setBlock(field, SettlerModule.FIELD_FLAG.get());
        helper.setBlock(field.offset(1, -1, 0), Blocks.FARMLAND);
        helper.setBlock(field.offset(1, 0, 0), Blocks.WHEAT.defaultBlockState().setValue(CropBlock.AGE, CropBlock.MAX_AGE));
        farmer.assign(Professions.FARMER, helper.absolutePos(field));
        helper.setBlock(new BlockPos(0, 2, 3), SettlerModule.SCHOOL_SIGN.get());
        helper.setBlock(new BlockPos(0, 5, 3), Blocks.OAK_PLANKS);
        stock(helper, ScribeBooks.copy(ScribeBooks.enchantment(level.registryAccess(), id(Enchantments.SWEEPING_EDGE)), 1));
        helper.assertTrue(farmer.workStep(), "He reaps");
        Settlements.newDay(level, settlement, Settlements.day(level) + 1);
        helper.assertTrue(farmer.workDays() == 2 && scribe.workDays() == 1, "The farmer has read about it, nobody writes about copying: "
                + farmer.workDays() + ", " + scribe.workDays());
        level.getServer().getPlayerList().remove(friend);
        helper.setBlock(CHEST, Blocks.AIR);
        finish(helper, settlement);
    }

    /** 表里写错一个名字，那本书就永远没人写得出，而且谁也不会知道。 */
    @GameTest(template = "empty")
    public static void everyDeedCanBeDoneAndOnlyTheIntendedEnchantmentsAreLeftOut(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        Set<String> wrong = new TreeSet<>();
        for (ScribeBooks.Deed deed : ScribeBooks.deeds().values()) {
            for (ScribeBooks.Proof proof : deed.any()) {
                boolean known = switch (proof.kind()) {
                    case MILESTONE -> level.getServer().getAdvancements().get(Milestones.advancementId(proof.id())) != null
                            || proof.id().equals("forge/plate"); // the armour worker's node, not there yet
                    case ADVANCEMENT -> level.getServer().getAdvancements().get(ResourceLocation.parse(proof.id())) != null;
                    case ITEM -> proof.id().startsWith("#")
                            ? BuiltInRegistries.ITEM.getTag(TagKey.create(Registries.ITEM, ResourceLocation.parse(proof.id().substring(1)))).isPresent()
                            : BuiltInRegistries.ITEM.containsKey(ResourceLocation.parse(proof.id()));
                    case TRADE -> Professions.get(proof.id()) != null || proof.id().equals(ScribeBooks.REPAIR);
                    case REACTION -> Notebook.reaction(proof.id()) != null;
                    case SUBSTANCE -> com.trtr.chem.TRTRSubstances.byId(proof.id()) != null;
                };
                if (!known) wrong.add(deed.id() + " <- " + proof.id());
            }
        }
        for (ScribeBooks.Book book : ScribeBooks.books().values()) {
            if (ScribeBooks.enchantment(level.registryAccess(), book.enchantment()) == null) wrong.add("no enchantment " + book.enchantment());
            for (String need : book.needs()) if (!ScribeBooks.deeds().containsKey(need)) wrong.add(book.enchantment() + " needs " + need);
            for (String trade : book.readBy()) if (Professions.get(trade) == null) wrong.add(book.enchantment() + " read by " + trade);
        }
        helper.assertTrue(wrong.isEmpty(), "Names that lead nowhere: " + wrong);
        Set<String> left = level.registryAccess().registryOrThrow(Registries.ENCHANTMENT).holders()
                .filter(holder -> holder.key().location().getNamespace().equals("minecraft") && !holder.is(EnchantmentTags.CURSE)
                        && !ScribeBooks.books().containsKey(holder.key().location()))
                .map(holder -> holder.key().location().getPath()).collect(Collectors.toCollection(TreeSet::new));
        helper.assertTrue(left.equals(new TreeSet<>(List.of("infinity", "soul_speed", "swift_sneak", "wind_burst"))), "Nobody can write down " + left);
        helper.succeed();
    }
}
