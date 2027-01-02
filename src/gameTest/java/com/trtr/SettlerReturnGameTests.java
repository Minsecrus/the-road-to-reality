package com.trtr;

import static com.trtr.SettlerGameTests.BEDS;
import static com.trtr.SettlerGameTests.CENTER;
import static com.trtr.SettlerGameTests.STORE_FLAG;
import static com.trtr.SettlerGameTests.assign;
import static com.trtr.SettlerGameTests.bed;
import static com.trtr.SettlerGameTests.campfire;
import static com.trtr.SettlerGameTests.civ;
import static com.trtr.SettlerGameTests.click;
import static com.trtr.SettlerGameTests.finish;
import static com.trtr.SettlerGameTests.floor;
import static com.trtr.SettlerGameTests.player;
import static com.trtr.SettlerGameTests.settlement;
import static com.trtr.SettlerGameTests.settler;
import static com.trtr.SettlerGameTests.stock;
import static com.trtr.SettlerGameTests.stored;
import static com.trtr.SettlerGameTests.well;
import static com.trtr.SettlerGameTests.work;

import com.trtr.chemworks.ChemWorksModule;
import com.trtr.chemworks.SulfurBurnerBlockEntity;
import com.trtr.environment.Pollution;
import com.trtr.haulage.HaulageModule;
import com.trtr.haulage.OxCart;
import com.trtr.leadsilver.LeadSilverModule;
import com.trtr.process.ChronicLoad;
import com.trtr.settler.ChargeSheet;
import com.trtr.settler.ChargeSheets;
import com.trtr.settler.Facilities;
import com.trtr.settler.Professions;
import com.trtr.settler.Settlement;
import com.trtr.settler.SettlementData;
import com.trtr.settler.Settlements;
import com.trtr.settler.SettlerEntity;
import com.trtr.settler.SettlerModule;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.animal.Cow;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BarrelBlockEntity;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** 移民模块里跨过存盘、跨过几天、真的走路的两条完整流程（docs/021）。 */
@GameTestHolder(TRTR.MODID)
@PrefixGameTestTemplate(false)
public class SettlerReturnGameTests {
    /** The settlements of this level written out and read back, as closing and opening the world does. */
    private static Settlement restart(ServerLevel level, Settlement settlement) {
        SettlementData read = SettlementData.load(SettlementData.get(level).save(new CompoundTag(), level.registryAccess()), level.registryAccess());
        level.getDataStorage().set(SettlementData.NAME, read);
        return read.byId(settlement.id());
    }

    /**
     * A batch is half recorded when the world closes, and the sheet is finished after it opens again; a chemist's own batch is cut
     * the same way, and he comes back two seconds after his burner. Then the owner is away for ten days with food for four of them.
     */
    @GameTest(template = "empty", batch = "settler_return", skyAccess = true)
    public static void batchesSurviveARestartAndTheDaysAwayAreSettled(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        floor(helper, Blocks.DIRT);
        FakePlayer owner = player(helper, "return-owner");
        Settlement settlement = settlement(helper, owner);
        civ(helper, 7);
        BlockPos pos = new BlockPos(6, 2, 6);
        BlockPos abs = helper.absolutePos(pos);
        helper.setBlock(pos, ChemWorksModule.SULFUR_BURNER.get());
        SulfurBurnerBlockEntity burner = helper.getBlockEntity(pos);

        ItemStack sheet = new ItemStack(SettlerModule.CHARGE_SHEET.get());
        click(helper, owner, pos, sheet, Direction.UP);
        click(helper, owner, pos, new ItemStack(LeadSilverModule.SULFUR.get()), Direction.UP);
        click(helper, owner, pos, new ItemStack(Items.CHARCOAL), Direction.UP);
        run(level, abs, burner, 3);
        settlement = restart(level, settlement);
        helper.assertTrue(ChargeSheets.recording(level, abs), "The burner is still being recorded");
        click(helper, owner, pos, new ItemStack(Items.TORCH), Direction.UP);
        run(level, abs, burner, 5);
        click(helper, owner, pos, sheet, Direction.UP);
        ChargeSheet written = sheet.get(SettlerModule.SHEET.get());
        helper.assertTrue(written != null && written.seconds() == 8 && written.ops().size() == 3 && written.ops().getLast().second() == 3,
                "One sheet from both halves: " + written);
        // Burnt out and cold again: sulfur thrown on a hot hearth would take fire by itself.
        for (int second = 0; second < 900 && (burner.isLit() || !burner.charge().isEmpty() || burner.temperature() > 400); second++) burner.stepSecond();

        SettlerEntity chemist = settler(helper, settlement);
        helper.assertTrue(assign(helper, owner, chemist, pos) == null, "A chemist");
        owner.setItemInHand(InteractionHand.MAIN_HAND, sheet);
        chemist.interact(owner, InteractionHand.MAIN_HAND);
        stock(helper, new ItemStack(LeadSilverModule.SULFUR.get()), new ItemStack(Items.CHARCOAL), new ItemStack(Items.TORCH));
        work(helper, chemist);
        run(level, abs, burner, 1);
        CompoundTag body = new CompoundTag();
        helper.assertTrue(chemist.save(body), "He is saved with his chunk");
        chemist.remove(Entity.RemovalReason.UNLOADED_TO_CHUNK);
        settlement = restart(level, settlement);
        run(level, abs, burner, 3); // the burner's chunk is in first
        helper.assertTrue(!burner.isLit(), "Nobody there to light it in the third second");
        chemist = (SettlerEntity) EntityType.create(body, level).orElseThrow();
        level.addFreshEntity(chemist);
        run(level, abs, burner, 1);
        helper.assertTrue(burner.isLit(), "Back at his burner he catches up");
        run(level, abs, burner, 3);
        work(helper, chemist);
        helper.assertTrue(stored(helper, Items.TORCH) == 1 && chemist.carriedCount() == 0, "and ends the batch on the eighth second");

        // ---- ten days away: two people, three beds, twelve loaves
        civ(helper, 1);
        chemist.unassign();
        campfire(helper, true);
        for (BlockPos foot : BEDS) bed(helper, foot, true);
        settler(helper, settlement);
        stock(helper, new ItemStack(Items.BREAD, 12));
        long day = Settlements.day(level) + 10;
        Settlements.newDay(level, settlement, day);
        var people = Settlements.residents(level, settlement);
        helper.assertTrue(stored(helper, Items.BREAD) == 0, "The loaves were eaten");
        helper.assertTrue(settlement.population() == 3 && people.size() == 3, "A newcomer took the third bed, and nobody left: " + settlement.population());
        helper.assertTrue(people.stream().allMatch(settler -> settler.hungryDays() == 2), "All of them are at the end of their patience");
        stock(helper, new ItemStack(Items.BREAD, 3));
        Settlements.newDay(level, settlement, day + 1);
        helper.assertTrue(settlement.population() == 3 && Settlements.residents(level, settlement).stream().allMatch(settler -> settler.hungryDays() == 0),
                "Fed on the first day home, they stay");

        // ---- the well turns
        BlockPos mouth = new BlockPos(7, 2, 1);
        well(helper, mouth);
        Pollution.addMercury(level, helper.absolutePos(mouth), 20);
        helper.assertTrue(Facilities.survey(level, settlement).mercury() > 0, "Mercury in the well");
        stock(helper, new ItemStack(Items.BREAD, 3));
        Settlements.newDay(level, settlement, day + 2);
        helper.assertTrue(Settlements.residents(level, settlement).stream().allMatch(settler ->
                settler.chronicLoad(ChronicLoad.Kind.MERCURY) > 0 && settler.offWorkDays() > 0), "It makes them ill");
        Pollution.clear(level, new net.minecraft.world.level.ChunkPos(helper.absolutePos(mouth)));
        finish(helper, settlement);
    }

    private static void run(ServerLevel level, BlockPos pos, SulfurBurnerBlockEntity burner, int seconds) {
        for (int second = 0; second < seconds; second++) {
            burner.stepSecond();
            ChargeSheets.furnaceSecond(level, pos);
        }
    }

    /** Ten stacks of stone stand by the far flag, more than a man can carry, and more than one ox draws at once on a dirt road. He loads the ox cart, leads it home through a gate two blocks wide and
     *  over a ridge two blocks high, unloads and brings it back. */
    @GameTest(template = "plant", batch = "settler_haul", timeoutTicks = 4000)
    public static void theCarterLeadsAnOxCartHomeAndBack(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        for (int x = 0; x < 16; x++) {
            for (int z = 0; z < 16; z++) helper.setBlock(new BlockPos(x, 1, z), SettlerModule.PACKED_EARTH_ROAD.get());
        }
        level.setDayTime(1000); // nobody sets out at night, and other tests have let the day run on
        for (int x = 0; x < 16; x++) {
            for (int z = 5; z <= 8; z++) {
                for (int y = 2; y <= (z == 6 || z == 7 ? 3 : 2); y++) helper.setBlock(new BlockPos(x, y, z), SettlerModule.PACKED_EARTH_ROAD.get());
            }
            for (int y = 2; y <= 3 && x != 12 && x != 13; y++) helper.setBlock(new BlockPos(x, y, 9), Blocks.STONE_BRICKS);
        }
        Settlement settlement = settlement(helper, player(helper, "cart-owner"));
        settlement.setRadius(16);
        BlockPos depot = new BlockPos(13, 2, 13);
        BlockPos home = STORE_FLAG.offset(1, 0, 1);
        for (BlockPos flag : new BlockPos[] {depot, home}) helper.setBlock(flag, SettlerModule.ROUTE_FLAG.get());
        settlement.link(helper.absolutePos(depot), helper.absolutePos(home));
        helper.setBlock(depot.east(), Blocks.BARREL);
        BarrelBlockEntity barrel = helper.getBlockEntity(depot.east());
        for (int slot = 0; slot < 10; slot++) barrel.setItem(slot, new ItemStack(Items.COBBLESTONE, 64));

        OxCart cart = new OxCart(HaulageModule.OX_CART.get(), level);
        Vec3 at = helper.absoluteVec(new Vec3(10.5, 2, 13.5));
        cart.moveTo(at.x, at.y, at.z, 180, 0);
        level.addFreshEntity(cart);
        Cow ox = helper.spawn(EntityType.COW, new Vec3(10.5, 2, 11.3));
        cart.hitch(ox);
        SettlerEntity carter = settler(helper, settlement);
        carter.setPos(Vec3.atBottomCenterOf(helper.absolutePos(depot.west())));
        carter.assign(Professions.CARTER, helper.absolutePos(depot));

        boolean[] away = {false};
        helper.onEachTick(() -> away[0] |= helper.relativeVec(cart.position()).y > 2.9);
        helper.succeedWhen(() -> {
            helper.assertTrue(stored(helper, Items.COBBLESTONE) == 10 * 64, "All ten stacks are in the store: " + stored(helper, Items.COBBLESTONE)
                    + "; cart " + helper.relativeVec(cart.position()) + ", ox " + helper.relativeVec(ox.position()) + ", carter " + helper.relativeVec(carter.position()));
            helper.assertTrue(away[0] && cart.isEmpty() && cart.hitched(), "The cart itself went through the gate and up the ridge");
            helper.assertTrue(cart.distanceToSqr(Vec3.atCenterOf(helper.absolutePos(depot))) < 81, "and is back at the depot: " + helper.relativeVec(cart.position()));
            cart.unhitch();
            cart.discard();
            ox.discard();
            finish(helper, settlement);
        });
    }
}
