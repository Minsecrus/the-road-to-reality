package com.trtr.settler;

import java.util.function.Predicate;

import com.trtr.TRTRItems;
import com.trtr.chem.Heat;
import com.trtr.forge.ForgeAnvilBlockEntity;
import com.trtr.forge.ForgeHearthBlockEntity;
import com.trtr.forge.ForgeModule;
import com.trtr.forge.TongsItem;
import com.trtr.forge.ToolKind;
import com.trtr.forge.Workpieces;
import com.trtr.process.ForgeHeat;
import com.trtr.process.Forging;
import com.trtr.process.Forging.Strike;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.state.BlockState;
import org.jetbrains.annotations.Nullable;

/**
 * 锻工（docs/021 职业表"锻炉 + 砧：按订单锻打"；docs/013 锻造）。工位是一座锻炉，{@value #ANVIL_RANGE} 格内要有一座砧；
 * 手里要有一张 {@code forge/…} 订单，身上要有锤子和钳子（从仓库取来留着用，锤子照常磨损）。
 *
 * <p>他照成品表（{@link Forging.Product}）把熟铁条打成订单上的东西，每一步都读工件此刻的状态决定下一锤：
 * <ol>
 * <li>生火：炉里添木炭到 {@value #FUEL} 块，点着。</li>
 * <li>备料：一条的料直接进炉；几条的料先在砧上码成一摞，再整摞进炉。</li>
 * <li>加热：整形只要锻造温度，他不鼓风（不鼓风的炭火烧不到焊合温度，折弯才不会变成折叠）；
 * 码摞的料要焊合、管和链和砧要在焊合温度定形，这时他压风箱，鼓风用完才压下一次——连着猛压会把铁烧坏。</li>
 * <li>上砧：用钳子夹到砧上；码摞的先一锤焊合，然后按"还差什么"拔长、镦粗、冲孔、折弯，状态对上了就定形。
 * 工件在砧上凉了就夹回炉里再烧。</li>
 * <li>成品取下交仓库，接着做下一件，直到没有铁条。</li>
 * </ol>
 * 落在红铁上的锤每 {@link SettlerEntity#HOT_WORK_INTERVAL} 下溅一次火星：没系皮围裙就烫伤、停工养伤。
 * 他不淬火、不渗碳、不装柄：订单做到锻件为止。"带徒弟"的凭据：主人背包里有过任何一件锻件。
 */
public final class SmithJob extends Profession {
    public static final int ANVIL_RANGE = 3;
    public static final int FUEL = 8;
    private static final Predicate<ItemStack> HAMMER =
            stack -> stack.is(ToolKind.HAMMER.tool()) || stack.is(TRTRItems.STONE_HAMMER.get());
    private static final Predicate<ItemStack> TONGS = stack -> stack.getItem() instanceof TongsItem;
    private static final Predicate<ItemStack> CHARCOAL = stack -> stack.is(Items.CHARCOAL);
    private static final Predicate<ItemStack> TOOLS = HAMMER.or(TONGS);

    SmithJob() {
        super("smith", 4);
    }

    @Override
    public boolean isWorkstation(ServerLevel level, BlockPos pos, BlockState state) {
        return state.is(ForgeModule.FORGE_HEARTH.get());
    }

    @Override
    public boolean proof(ItemStack stack) {
        return Workpieces.productOf(stack) != null;
    }

    @Nullable
    private static ForgeAnvilBlockEntity anvil(ServerLevel level, BlockPos hearth) {
        BlockPos pos = Work.nearest(level, hearth, ANVIL_RANGE, 1, hearth,
                (at, state) -> level.getBlockEntity(at) instanceof ForgeAnvilBlockEntity);
        return pos == null ? null : (ForgeAnvilBlockEntity) level.getBlockEntity(pos);
    }

    private static boolean isStockOf(ItemStack stack, Forging.Product product) {
        return product.stock() == Forging.Stock.BAR ? Workpieces.isBar(stack) : Workpieces.isPlate(stack);
    }

    /** 还差哪一锤；状态已经对上返回 FINISH；打过头了（弯多了、孔多了）返回 null。 */
    @Nullable
    public static Strike nextStrike(Forging.State now, Forging.State target) {
        if (now.bend() > target.bend() || now.holes() > target.holes()) return null;
        if (now.length() < target.length()) return Strike.DRAW;
        if (now.length() > target.length()) return Strike.UPSET;
        if (now.holes() < target.holes()) return Strike.PUNCH;
        if (now.bend() < target.bend()) return Strike.BEND;
        return Strike.FINISH;
    }

    private static boolean loosePile(ItemStack piece) {
        return Workpieces.isBar(piece) && Workpieces.stock(piece).loose();
    }

    @Override
    public Task plan(SettlerEntity worker, ServerLevel level, BlockPos station) {
        Forging.Product product = WorkOrderItem.forge(worker.sheet());
        ForgeAnvilBlockEntity anvil = anvil(level, station);
        if (product == null || anvil == null || !(level.getBlockEntity(station) instanceof ForgeHearthBlockEntity hearth)) return null;
        long now = level.getGameTime();
        Predicate<ItemStack> stock = stack -> isStockOf(stack, product) && Workpieces.state(stack).isZero()
                && Workpieces.stock(stack).bars() == 1;
        Predicate<ItemStack> keep = TOOLS.or(CHARCOAL).or(stock);
        if (worker.carried(HAMMER) == 0) return fetch(worker, level, HAMMER, 1);
        if (worker.carried(TONGS) == 0) return fetch(worker, level, TONGS, 1);

        ItemStack piece = anvil.piece();
        BlockPos anvilPos = anvil.getBlockPos();
        if (!piece.isEmpty()) {
            if (!isStockOf(piece, product)) {
                return new Task(anvilPos, 10, () -> worker.carry(anvil.take())); // finished, or not his business
            }
            ForgeHeat.Zone zone = Workpieces.zone(piece, now);
            boolean hot = zone == ForgeHeat.Zone.FORGE || zone == ForgeHeat.Zone.WELD;
            if (loosePile(piece) || (product.bars() > 1 && Workpieces.stock(piece).bars() < product.bars())) {
                if (Workpieces.stock(piece).bars() < product.bars()) {
                    if (worker.carried(stock) == 0) return fetch(worker, level, stock, product.bars() - Workpieces.stock(piece).bars());
                    return new Task(anvilPos, 10, () -> {
                        ItemStack bar = worker.takeCarried(stock);
                        if (!bar.isEmpty() && !anvil.place(bar)) worker.carry(bar);
                    });
                }
                return zone == ForgeHeat.Zone.WELD ? strike(worker, level, anvil, Strike.DRAW) : reheat(anvil, hearth);
            }
            Strike next = nextStrike(Workpieces.state(piece), product.target());
            if (next == null) {
                return new Task(anvilPos, 10, () -> worker.carry(anvil.take())); // spoilt: back to the store as it is
            }
            boolean ready = next == Strike.BEND ? zone == ForgeHeat.Zone.FORGE
                    : next == Strike.FINISH && product.needsWeld() ? zone == ForgeHeat.Zone.WELD : hot;
            if (ready) return strike(worker, level, anvil, next);
            // Too hot to bend without folding: let it cool where it lies. Otherwise back into the fire.
            return next == Strike.BEND && zone == ForgeHeat.Zone.WELD ? null : reheat(anvil, hearth);
        }

        // ---- the fire
        if (!hearth.isLit()) {
            if (hearth.fuelCount() >= FUEL / 2) return new Task(station, 10, hearth::ignite);
            if (worker.carried(CHARCOAL) > 0) {
                return new Task(station, 10, () -> {
                    while (hearth.fuelCount() < FUEL && !worker.takeCarried(CHARCOAL).isEmpty()) {
                        hearth.addFuel(com.trtr.process.FurnaceFuel.CHARCOAL);
                    }
                });
            }
            Task charcoal = fetch(worker, level, CHARCOAL, FUEL - hearth.fuelCount());
            if (charcoal != null) return charcoal;
            return worker.carried(keep.negate()) > 0 ? deposit(worker, level, keep) : null;
        }

        // ---- a piece in the fire
        int slot = hearth.hottestSlot();
        if (slot >= 0) {
            ItemStack heating = hearth.getPiece(slot);
            ForgeHeat.Zone zone = Workpieces.zone(heating, now);
            Strike next = isStockOf(heating, product) ? nextStrike(Workpieces.state(heating), product.target()) : null;
            boolean weld = loosePile(heating) || (next == Strike.FINISH && product.needsWeld());
            boolean ready = weld ? zone == ForgeHeat.Zone.WELD
                    : zone == ForgeHeat.Zone.FORGE || (zone == ForgeHeat.Zone.WELD && next != Strike.BEND);
            if (ready || next == null && !loosePile(heating)) {
                return new Task(station, 10, () -> {
                    ItemStack taken = hearth.take(slot);
                    if (!anvil.place(taken)) worker.carry(taken);
                });
            }
            return weld && hearth.blastSeconds() == 0 ? new Task(station, 10, hearth::pump) : null;
        }

        // ---- nothing in hand: deliver, then the next piece of stock
        if (worker.carried(keep.negate()) > 0) {
            Task deposit = deposit(worker, level, keep);
            if (deposit != null) return deposit;
        }
        if (worker.carried(stock) == 0) {
            Task bars = fetch(worker, level, stock, product.bars());
            return bars != null ? bars : null;
        }
        if (product.bars() > 1) {
            return new Task(anvilPos, 10, () -> {
                ItemStack bar = worker.takeCarried(stock);
                if (!bar.isEmpty() && !anvil.place(bar)) worker.carry(bar);
            });
        }
        return new Task(station, 10, () -> {
            ItemStack bar = worker.takeCarried(stock);
            if (!bar.isEmpty() && !hearth.insert(bar)) worker.carry(bar);
        });
    }

    private static Task reheat(ForgeAnvilBlockEntity anvil, ForgeHearthBlockEntity hearth) {
        return new Task(hearth.getBlockPos(), 10, () -> {
            ItemStack taken = anvil.take();
            if (!taken.isEmpty() && !hearth.insert(taken)) anvil.place(taken);
        });
    }

    private static Task strike(SettlerEntity worker, ServerLevel level, ForgeAnvilBlockEntity anvil, Strike strike) {
        return new Task(anvil.getBlockPos(), 30, () -> {
            ItemStack hammer = worker.findCarried(HAMMER);
            if (hammer.isEmpty()) return;
            ForgeAnvilBlockEntity.Blow[] blow = new ForgeAnvilBlockEntity.Blow[1];
            Hands.with(worker, level, player -> blow[0] = anvil.strike(player, hammer, InteractionHand.MAIN_HAND, strike));
            if (blow[0] != null && blow[0].landed()) worker.hotWork();
        });
    }
}
