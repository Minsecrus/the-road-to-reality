package com.trtr;

import static com.trtr.SettlerGameTests.CENTER;
import static com.trtr.SettlerGameTests.civ;
import static com.trtr.SettlerGameTests.finish;
import static com.trtr.SettlerGameTests.floor;
import static com.trtr.SettlerGameTests.player;
import static com.trtr.SettlerGameTests.settlement;
import static com.trtr.SettlerGameTests.settler;

import java.util.List;

import com.trtr.civ.Civilization;
import com.trtr.knowledge.Milestones;
import com.trtr.knowledge.Notebook;
import com.trtr.leadsilver.LeadSilverModule;
import com.trtr.settler.Desk;
import com.trtr.settler.Mastery;
import com.trtr.settler.Professions;
import com.trtr.settler.ScribeBooks;
import com.trtr.settler.ScribeDesk;
import com.trtr.settler.Settlement;
import com.trtr.settler.SettlerEntity;
import com.trtr.settler.SettlerModule;
import com.trtr.settler.WorkTagItem;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/**
 * 一个世界里两个玩家（docs/021 六）。单人的测试碰不到这些：谁管得着谁的聚落、两个人站在同一张讲台前、
 * 学到的东西是各人的还是全服的。每个测试都真的往玩家名单里放两个人，而不是一个玩家加一个假人。
 */
@GameTestHolder(TRTR.MODID)
@PrefixGameTestTemplate(false)
public class MultiplayerGameTests {
    private static final BlockPos DESK = CENTER.offset(1, 0, 0);

    /** 把讲台和九格书架摆好，返回讲台的绝对坐标。 */
    private static BlockPos lectern(GameTestHelper helper) {
        helper.setBlock(DESK, Blocks.LECTERN);
        for (int x = 0; x < 9; x++) helper.setBlock(new BlockPos(x, 3, 8), Blocks.BOOKSHELF);
        return helper.absolutePos(DESK);
    }

    /** 这个玩家拿着工牌把这个工人派到这个工位上，返回拒绝的话（派成了是 null）。 */
    private static Component assignAs(GameTestHelper helper, ServerPlayer who, SettlerEntity settler, BlockPos station) {
        ItemStack tag = new ItemStack(SettlerModule.WORK_TAG.get());
        tag.set(SettlerModule.SETTLER_REF.get(), settler.getUUID());
        return WorkTagItem.assign(helper.getLevel(), who, tag, station);
    }

    /**
     * 聚落认建立者和授权名单，不认"在场的玩家"：别人进得来、看得见，却指派不动工人，也花不着聚落的钱；
     * 授权以后两样都行，撤销以后又都不行，而他自己挣的钱一直是他自己的。
     */
    @GameTest(template = "empty")
    public static void anotherPlayerCannotCommandYourSettlementUntilYouSaySo(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        floor(helper, Blocks.DIRT);
        FakePlayer owner = player(helper, "share-owner");
        ServerPlayer guest = TestPlayers.mock(helper, "share-guest");
        Settlement settlement = settlement(helper, owner);
        civ(helper, 2);
        BlockPos desk = lectern(helper);
        owner.getInventory().add(new ItemStack(Items.BOOK)); // 装订过书的人才教得了抄书
        Mastery.scan(level, owner);
        SettlerEntity hand = settler(helper, settlement);

        // ---- 外人：自己的账归自己，动不了聚落的账
        settlement.addCredit(100);
        settlement.addBalance(guest.getUUID(), 7);
        helper.assertTrue(settlement.credit() == 100, "An outsider's earnings do not go into the settlement's purse: " + settlement.credit());
        helper.assertTrue(settlement.balance(guest.getUUID()) == 7, "He spends only what he earned: " + settlement.balance(guest.getUUID()));
        helper.assertTrue(settlement.balance(owner.getUUID()) == 100, "The owner spends the settlement's purse");

        // ---- 外人指派不动工人
        helper.assertTrue(!settlement.canManage(guest), "A guest does not manage what he did not found");
        helper.assertTrue(assignAs(helper, guest, hand, desk) != null && hand.profession() == null,
                "A guest is refused the work tag");
        helper.assertTrue(assignAs(helper, owner, hand, desk) == null && hand.profession() == Professions.SCRIBE,
                "The owner is not");
        hand.unassign();

        // ---- 授权：管得着，而且用的是聚落的公账
        helper.assertTrue(settlement.authorise(guest.getUUID()), "The owner adds him to the list");
        helper.assertTrue(settlement.canManage(guest), "and now he manages it");
        helper.assertTrue(settlement.balance(guest.getUUID()) == 100, "and buys out of the common purse: " + settlement.balance(guest.getUUID()));
        helper.assertTrue(assignAs(helper, guest, hand, desk) == null && hand.profession() == Professions.SCRIBE,
                "and may staff a station");

        // ---- 学到的东西是各人的，世界走到哪一步是全服的
        Milestones.award(guest, Milestones.TEMPER_COLOUR);
        helper.assertTrue(ScribeBooks.scan(guest) >= 1, "The guest's tempering is counted once");
        helper.assertTrue(Notebook.of(guest).crafts().stream().anyMatch(craft -> craft.id().equals("temper")),
                "What the guest did stands in the guest's notebook: " + Notebook.of(guest).crafts());
        helper.assertTrue(Notebook.of(owner).crafts().stream().noneMatch(craft -> craft.id().equals("temper")),
                "and not in the owner's: " + Notebook.of(owner).crafts());
        helper.assertTrue(Civilization.level(guest) == Civilization.level(owner)
                        && Civilization.level(owner) == Civilization.level(level),
                "but how far the world has come is one number for the whole server: "
                        + Civilization.level(guest) + " / " + Civilization.level(owner) + " / " + Civilization.level(level));

        // ---- 撤销：又成了外人，自己那 7 枚还在
        helper.assertTrue(settlement.revoke(guest.getUUID()), "The owner takes him off again");
        helper.assertTrue(!settlement.canManage(guest), "and he manages nothing");
        helper.assertTrue(settlement.balance(guest.getUUID()) == 7, "with his own 7 still his: " + settlement.balance(guest.getUUID()));

        finish(helper, settlement);
    }

    /**
     * 两个人站在同一张讲台前，单子是共用的一张。界面每两秒才来问一次，所以一个人撤掉一本以后，
     * 另一个人屏幕上的行号已经错位了：撤书说的必须是哪一本书，不是第几行，否则撤掉的是别人的书。
     */
    @GameTest(template = "empty")
    public static void twoPlayersAtOneLecternCancelTheBookTheyNameNotTheRow(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        floor(helper, Blocks.DIRT);
        FakePlayer owner = player(helper, "desk-owner");
        ServerPlayer mate = TestPlayers.mock(helper, "desk-mate");
        Settlement settlement = settlement(helper, owner);
        settlement.authorise(mate.getUUID());
        civ(helper, 2);
        BlockPos desk = lectern(helper);
        // 写得出哪几本，看聚落里做成过什么事（ScribeBooks.missing）：回火的颜色、一锭铅。
        // 两个人做成的事都算，所以回火记在同伴名下。
        Milestones.award(mate, Milestones.TEMPER_COLOUR);
        ScribeBooks.scan(mate);
        owner.getInventory().add(new ItemStack(LeadSilverModule.LEAD_INGOT.get()));
        ScribeBooks.scan(owner);

        ResourceLocation sharpness = Enchantments.SHARPNESS.location();
        ResourceLocation density = Enchantments.DENSITY.location();
        helper.assertTrue(ScribeDesk.order(level, settlement, desk, sharpness, 1), "Sharpness I is ordered");
        helper.assertTrue(ScribeDesk.order(level, settlement, desk, density, 2), "Density II is ordered");
        helper.assertTrue(ScribeDesk.order(level, settlement, desk, sharpness, 2), "Sharpness II is ordered");
        Desk list = settlement.openDesk(desk);
        helper.assertTrue(list.orders().size() == 3, "Three books on the one list: " + list.orders());

        // 两个人都开着界面。主人撤掉第一本，单子往前挪了一位。
        ScribeDesk.cancel(settlement, desk, sharpness, 1);
        helper.assertTrue(list.orders().equals(List.of(new Desk.Copy(density, 2, true), new Desk.Copy(sharpness, 2, true))),
                "The owner's cancel takes Sharpness I: " + list.orders());

        // 另一个人的屏幕上还是原来的三行：他点的“板载 II”在第 1 行，而第 1 行现在是“锋利 II”。
        ScribeDesk.cancel(settlement, desk, density, 2);
        helper.assertTrue(list.orders().equals(List.of(new Desk.Copy(sharpness, 2, true))),
                "His cancel takes the book he pointed at, not whatever moved into that row: " + list.orders());

        // 同一本订两回，撤一回只去一本。
        helper.assertTrue(ScribeDesk.order(level, settlement, desk, sharpness, 2), "Sharpness II is ordered again");
        ScribeDesk.cancel(settlement, desk, sharpness, 2);
        helper.assertTrue(list.orders().equals(List.of(new Desk.Copy(sharpness, 2, true))),
                "Two of a kind, one cancelled, one left: " + list.orders());

        finish(helper, settlement);
    }
}
