package com.trtr.settler;

import java.util.List;
import java.util.function.Predicate;

import com.trtr.TRTRItems;
import com.trtr.chem.CopperAlloy;
import com.trtr.chem.IronProperties;
import com.trtr.chem.IronProperties.Quench;
import com.trtr.chem.IronProperties.Temper;
import com.trtr.component.Compositions;
import com.trtr.forge.ForgeAnvilBlock;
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
import net.minecraft.tags.FluidTags;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LayeredCauldronBlock;
import net.minecraft.world.level.block.state.BlockState;
import org.jetbrains.annotations.Nullable;

/**
 * 锻工（docs/021 职业表"锻炉 + 砧：按订单锻打"；docs/013 锻造）。工位是一座锻炉，{@value #ANVIL_RANGE} 格内要有一座砧；
 * 手里要有一张 {@code forge/…} 订单，身上要有锤子和钳子（从仓库取来留着用，锤子照常磨损）。
 *
 * <p>他照成品表（{@link Forging.Product}）把条料打成订单上的东西，每一步都读工件此刻的状态决定下一锤：
 * <ol>
 * <li>选料：工具优先用钢（渗过碳的条、坩埚钢和合金钢锭进炉成的条），钉、板、管、链、砧用熟铁；没有条料而仓库里有铁坯，
 * 就先把铁坯烧到焊合温度、锤出渣、切成条。生铁一锤就碎，锻不了；铸铁件归冶工和机工。</li>
 * <li>生火：炉里添木炭到 {@value #FUEL} 块，点着。</li>
 * <li>备料：一条的料直接进炉；几条的料先在砧上码成一摞，再整摞进炉。</li>
 * <li>加热：整形只要锻造温度，他不鼓风（不鼓风的炭火烧不到焊合温度，折弯才不会变成折叠）；
 * 码摞的料要焊合、管和链和砧要在焊合温度定形，这时他压风箱，鼓风快用完才压下一次——连着猛压会把铁烧坏。</li>
 * <li>上砧：用钳子夹到砧上；码摞的先一锤焊合，然后按"还差什么"拔长、镦粗、冲孔（要冲子）、折弯，状态对上了就定形。
 * 工件在砧上凉了就夹回炉里再烧。</li>
 * <li><b>淬火、回火</b>：钢打的工具头，{@value #QUENCH_RANGE} 格内有水、水锅或淬火油罐就淬：先烧红，夹进水里（含碳高的进油，
 * 免得淬裂），再放回火上看颜色，刀、锉、锯到淡黄，斧、镐、凿、锤到棕黄就夹出来。淬裂的成了碎铁。</li>
 * <li>成品取下交仓库，接着做下一件，直到没有料。</li>
 * </ol>
 * 没有铁活时，仓库里刚浇出来的铜、青铜工具头他用石锤冷锻到硬（再锤就裂的那一锤不锤）。
 *
 * <p>夹热件耗钳子（{@link HotHands}），没有钳子不碰热活。落在红铁上的锤每 {@link SettlerEntity#HOT_WORK_INTERVAL} 下溅一次火星：
 * 没系皮围裙就烫伤、停工养伤。渗碳和装柄他不做。"带徒弟"的凭据：主人背包里有过任何一件锻件。
 */
public final class SmithJob extends Profession {
    public static final int ANVIL_RANGE = 3;
    public static final int FUEL = 12;
    /** 剩到这么几块就去添，路上还有得烧。 */
    private static final int LOW_FUEL = 3;
    private static final Predicate<ItemStack> FORGING_HAMMER = stack -> stack.is(ToolKind.HAMMER.tool());
    /** 打铁有锻锤就用锻锤；石锤也打得动，坏得快。 */
    private static final Predicate<ItemStack> HAMMER = FORGING_HAMMER.or(stack -> stack.is(TRTRItems.STONE_HAMMER.get()));
    /** 淬火的水、油要在锻炉这么近。 */
    public static final int QUENCH_RANGE = 4;
    /** 烧到这么热才夹去淬：离奥氏体化温度留了走几步路的余地。 */
    private static final double QUENCH_FROM_K = 1200;
    /** 出炉时要比锻造温度的下限热这么多，够打几锤。 */
    private static final double GOOD_HEAT_K = 120;
    /** 焊合温度只多留这么点：鼓风的炭火也就比它高几十度。 */
    private static final double GOOD_WELD_K = 20;
    /** 鼓风只剩这么多秒就再压一下：断了风炉温就掉，烧不到焊合温度。压得这么勤，风叠着送，火比一下一下压的白。 */
    private static final int BLAST_LEFT = 4;
    private static final Predicate<ItemStack> TONGS = HotHands.TONGS;
    private static final Predicate<ItemStack> PUNCH = stack -> stack.is(ForgeModule.PUNCH.get());
    private static final Predicate<ItemStack> CHARCOAL = stack -> stack.is(Items.CHARCOAL);
    private static final Predicate<ItemStack> BLOOM = Workpieces::isBloom;
    private static final Predicate<ItemStack> TOOLS = HAMMER.or(TONGS).or(PUNCH);
    /** 淬过还没回火的工具头。 */
    private static final Predicate<ItemStack> GLASS_HARD = stack -> ToolKind.ofHead(stack) != null
            && Workpieces.treatment(stack).hardened() && Workpieces.treatment(stack).temper() == Temper.NONE;

    SmithJob() {
        super("smith");
    }

    /** 铁热到火候只有十来秒的窗口。 */
    @Override
    public int pause() {
        return 20;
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

    /** 当条料用的样子：钢锭进炉就是一根条，别的原样。 */
    private static ItemStack asStock(ItemStack stack) {
        ItemStack bar = Workpieces.stockFrom(stack);
        return bar.isEmpty() ? stack : bar;
    }

    private static boolean steel(ItemStack stack) {
        return Workpieces.family(asStock(stack)) == IronProperties.Family.STEEL;
    }

    /** 这张订单用哪种料：砧上已经码了一条就用同一种；工具先用钢，别的先用熟铁；哪种都不够就有什么用什么。 */
    private static Predicate<ItemStack> stockFor(SettlerEntity worker, ServerLevel level, Forging.Product product, ItemStack pile) {
        Predicate<ItemStack> any = stack -> {
            ItemStack bar = asStock(stack);
            return isStockOf(bar, product) && Workpieces.state(bar).isZero() && Workpieces.stock(bar).bars() == 1
                    && com.trtr.ironworks.Castings.flaw(bar).shrink() == 0; // the head of an ingot he leaves for the furnace
        };
        Predicate<ItemStack> steel = any.and(SmithJob::steel);
        Predicate<ItemStack> iron = any.and(stack -> !steel(stack));
        boolean started = Workpieces.isBar(pile);
        boolean wantSteel = started ? steel(pile) : ToolKind.ofProduct(product) != null;
        Predicate<ItemStack> first = wantSteel ? steel : iron;
        Predicate<ItemStack> second = wantSteel ? iron : steel;
        int left = started ? product.bars() - Workpieces.stock(pile).bars() : product.bars();
        if (available(worker, level, new Need(first, left))) return first;
        return available(worker, level, new Need(second, left)) ? second : any;
    }

    // ---- 淬火、回火

    /** 淬这件工具头用的介质在哪；没有返回 null。 */
    @Nullable
    private static BlockPos medium(ServerLevel level, BlockPos hearth, ItemStack head) {
        BlockPos oil = Work.nearest(level, hearth, QUENCH_RANGE, 1, hearth, (at, state) -> state.is(ForgeModule.QUENCH_OIL.get()));
        BlockPos water = Work.nearest(level, hearth, QUENCH_RANGE, 2, hearth, (at, state) -> state.is(Blocks.WATER_CAULDRON)
                || state.getFluidState().is(FluidTags.WATER) && state.getFluidState().isSource());
        boolean wantsOil = Quench.WATER.crackChance(Workpieces.carbon(head).surface()) > 0
                || com.trtr.chem.AlloySteel.oilHardening(Compositions.of(head));
        return wantsOil ? oil != null ? oil : water : water != null ? water : oil;
    }

    private static boolean hardenable(ServerLevel level, BlockPos hearth, ItemStack head) {
        return ToolKind.ofHead(head) != null && head.getCount() == 1 && steel(head) && !Workpieces.treatment(head).hardened()
                && medium(level, hearth, head) != null;
    }

    /** 回火到什么颜色：割东西的刃要硬，挨震的要韧。 */
    private static Temper temperFor(ItemStack head) {
        return switch (ToolKind.ofHead(head)) {
            case KNIFE, FILE, SAW -> Temper.PALE_YELLOW;
            case SWORD, SPEAR, CROSSBOW -> Temper.PURPLE;
            default -> Temper.BROWN;
        };
    }

    /** 回火要烧到多热：高速钢到刚发暗红才算数，别的看回火色。 */
    private static double temperTo(ItemStack head) {
        return com.trtr.chem.AlloySteel.isHighSpeed(Compositions.of(head)) ? com.trtr.chem.AlloySteel.SECONDARY_FROM_K + 10 : temperFor(head).fromK();
    }

    /** 夹着烧红的工具头浸进水或油里；水锅里的水烧掉一层。 */
    private static void quench(SettlerEntity worker, ServerLevel level, BlockPos at, ItemStack head) {
        Hands.with(worker, level, player -> {
            ItemStack tongs = Hands.takeStack(worker, TONGS);
            player.setItemInHand(InteractionHand.MAIN_HAND, tongs);
            BlockState state = level.getBlockState(at);
            Quench quench = state.is(ForgeModule.QUENCH_OIL.get()) ? Quench.OIL
                    : state.is(Blocks.WATER_CAULDRON) ? Quench.WATER : TongsItem.mediumOfWater(level, at);
            TongsItem.setHeld(tongs, head);
            TongsItem.quench(level, player, tongs, quench, at);
            worker.carry(TongsItem.held(tongs));
            TongsItem.setHeld(tongs, ItemStack.EMPTY);
            if (state.is(Blocks.WATER_CAULDRON)) LayeredCauldronBlock.lowerFillLevel(state, level, at);
        });
    }

    // ---- 冷锻铜件

    /** 刚浇出来、还没锤到头的铜或青铜工具头。 */
    private static final Predicate<ItemStack> SOFT_HEAD = stack -> TRTRItems.CastShape.ofHead(stack) != null
            && Compositions.workHardening(stack) < CopperAlloy.workLimit(Compositions.of(stack));

    @Nullable
    private Task coldWork(SettlerEntity worker, ServerLevel level, BlockPos anvil) {
        Need head = new Need(SOFT_HEAD, 1);
        Need hammer = new Need(RockWork.HAMMER, 1);
        if (!available(worker, level, head, hammer)) return null;
        Task fetch = equip(worker, level, TOOLS, head, hammer);
        if (fetch != null) return fetch;
        return new Task(anvil, 50, () -> Hands.with(worker, level, player -> {
            player.setItemInHand(InteractionHand.MAIN_HAND, Hands.takeStack(worker, RockWork.HAMMER));
            player.setItemInHand(InteractionHand.OFF_HAND, worker.takeCarried(SOFT_HEAD));
            while (SOFT_HEAD.test(player.getOffhandItem()) && RockWork.HAMMER.test(player.getMainHandItem())) {
                player.getCooldowns().removeCooldown(player.getMainHandItem().getItem());
                player.getMainHandItem().use(level, player, InteractionHand.MAIN_HAND);
            }
        }));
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

    /** 火里、砧上还有一件没做完。 */
    @Override
    public boolean busy(SettlerEntity worker, ServerLevel level, BlockPos station) {
        ForgeAnvilBlockEntity anvil = anvil(level, station);
        return level.getBlockEntity(station) instanceof ForgeHearthBlockEntity hearth && hearth.isLit()
                && (!hearth.isEmpty() || anvil != null && !anvil.piece().isEmpty());
    }

    @Override
    public Task plan(SettlerEntity worker, ServerLevel level, BlockPos station) {
        ForgeAnvilBlockEntity anvil = anvil(level, station);
        if (anvil == null || !(level.getBlockEntity(station) instanceof ForgeHearthBlockEntity hearth)) return null;
        BlockPos anvilPos = anvil.getBlockPos();
        Forging.Product product = WorkOrderItem.forge(worker.sheet());
        Task iron = product == null ? null : ironWork(worker, level, station, hearth, anvil, product);
        if (iron != null || product != null && (hearth.isLit() && !hearth.isEmpty() || !anvil.piece().isEmpty())) return iron;
        Task copper = coldWork(worker, level, anvilPos);
        if (copper != null) return copper;
        return worker.carried(TOOLS.or(CHARCOAL).negate()) > 0 ? deposit(worker, level, TOOLS.or(CHARCOAL)) : null;
    }

    @Nullable
    private Task ironWork(SettlerEntity worker, ServerLevel level, BlockPos station, ForgeHearthBlockEntity hearth,
            ForgeAnvilBlockEntity anvil, Forging.Product product) {
        long now = level.getGameTime();
        ItemStack piece = anvil.piece();
        BlockPos anvilPos = anvil.getBlockPos();
        Predicate<ItemStack> stock = stockFor(worker, level, product, piece);
        // No bars, but a bloom in the store: shingle that into bars first.
        boolean shingle = !available(worker, level, new Need(stock, product.bars())) && available(worker, level, new Need(BLOOM, 1));
        if (piece.isEmpty() && hearth.isEmpty() && worker.carried(GLASS_HARD) == 0 && (enough(worker, WorkOrderItem.icon(worker.sheet()))
                || !shingle && !kit(worker, level, new Need(stock, product.bars())))) {
            return null;
        }
        Predicate<ItemStack> keep = TOOLS.or(CHARCOAL).or(stock).or(GLASS_HARD).or(shingle ? BLOOM : stack -> false);
        Predicate<ItemStack> hammer = available(worker, level, new Need(FORGING_HAMMER, 1)) ? FORGING_HAMMER : HAMMER;
        for (Predicate<ItemStack> tool : List.of(hammer, TONGS, product.target().holes() > 0 ? PUNCH : hammer)) {
            if (worker.carried(tool) > 0) continue;
            Task fetch = fetch(worker, level, tool, 1);
            if (fetch == null) report(worker, level, tool == TONGS ? "message.trtr.smith_no_tongs" : "message.trtr.smith_no_tools");
            return fetch;
        }
        settled(worker);

        if (!piece.isEmpty()) {
            if (Workpieces.isBloom(piece)) {
                return Workpieces.zone(piece, now) == ForgeHeat.Zone.WELD ? strike(worker, level, anvil, Strike.DRAW)
                        : reheat(worker, level, anvil, hearth);
            }
            if (!isStockOf(piece, product) || piece.getCount() > 1) {
                if (hardenable(level, station, piece)) {
                    if (Workpieces.temperature(piece, now) < QUENCH_FROM_K) return reheat(worker, level, anvil, hearth);
                    BlockPos bath = medium(level, station, piece);
                    return new Task(bath, 5, () -> {
                        if (HotHands.grip(worker, level, anvil.piece())) quench(worker, level, bath, anvil.take());
                    });
                }
                return takeOff(worker, level, anvil); // finished, or not his business
            }
            ForgeHeat.Zone zone = Workpieces.zone(piece, now);
            boolean hot = zone == ForgeHeat.Zone.FORGE || zone == ForgeHeat.Zone.WELD;
            if (loosePile(piece) || (product.bars() > 1 && Workpieces.stock(piece).bars() < product.bars())) {
                if (Workpieces.stock(piece).bars() < product.bars()) {
                    if (worker.carried(stock) == 0) return fetch(worker, level, stock, product.bars() - Workpieces.stock(piece).bars());
                    return new Task(anvilPos, 10, () -> placeBar(worker, anvil, stock));
                }
                return zone == ForgeHeat.Zone.WELD ? strike(worker, level, anvil, Strike.DRAW) : reheat(worker, level, anvil, hearth);
            }
            Strike next = nextStrike(Workpieces.state(piece), product.target());
            if (next == null) return takeOff(worker, level, anvil); // spoilt: back to the store as it is
            boolean ready = next == Strike.BEND ? zone == ForgeHeat.Zone.FORGE
                    : next == Strike.FINISH && product.needsWeld() ? zone == ForgeHeat.Zone.WELD : hot;
            if (ready) return strike(worker, level, anvil, next);
            // Too hot to bend without folding: let it cool where it lies. Otherwise back into the fire.
            return next == Strike.BEND && zone == ForgeHeat.Zone.WELD ? null : reheat(worker, level, anvil, hearth);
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

        // He feeds the fire while it burns: let it die and the next heat starts from a cold hearth.
        if (hearth.fuelCount() <= LOW_FUEL) {
            if (worker.carried(CHARCOAL) > 0) {
                return new Task(station, 10, () -> {
                    while (hearth.fuelCount() < FUEL && !worker.takeCarried(CHARCOAL).isEmpty()) {
                        hearth.addFuel(com.trtr.process.FurnaceFuel.CHARCOAL);
                    }
                });
            }
            Task charcoal = fetch(worker, level, CHARCOAL, FUEL - hearth.fuelCount());
            if (charcoal != null) return charcoal;
        }

        // ---- a piece in the fire
        int slot = hearth.hottestSlot();
        if (slot >= 0) {
            ItemStack heating = hearth.getPiece(slot);
            if (Workpieces.treatment(heating).hardened()) {
                // Tempering: he stands over it and takes it out when the colour comes; a few seconds too long and it is soft.
                boolean done = Workpieces.temperature(heating, now) >= temperTo(heating);
                return new Task(station, 1, () -> {
                    if (done && HotHands.grip(worker, level, heating)) worker.carry(hearth.take(slot));
                });
            }
            if (hardenable(level, station, heating)) {
                if (Workpieces.temperature(heating, now) < QUENCH_FROM_K) return null;
                BlockPos bath = medium(level, station, heating);
                return new Task(bath, 5, () -> {
                    if (HotHands.grip(worker, level, heating)) quench(worker, level, bath, hearth.take(slot));
                });
            }
            ForgeHeat.Zone zone = Workpieces.zone(heating, now);
            boolean bloom = Workpieces.isBloom(heating);
            Strike next = isStockOf(heating, product) ? nextStrike(Workpieces.state(heating), product.target()) : null;
            boolean weld = bloom || loosePile(heating) || (next == Strike.FINISH && product.needsWeld());
            // Off the fire it loses thirty kelvin a second: he waits for a good heat, or it is black before the first blow.
            ForgeHeat.Windows windows = ForgeHeat.windows(Workpieces.carbon(heating).mean());
            double soaked = windows.forgeFromK() + GOOD_HEAT_K;
            boolean ready = weld ? zone == ForgeHeat.Zone.WELD && Workpieces.temperature(heating, now) >= windows.weldFromK() + GOOD_WELD_K
                    : zone == ForgeHeat.Zone.FORGE && Workpieces.temperature(heating, now) >= soaked
                            || zone == ForgeHeat.Zone.WELD && next != Strike.BEND;
            if (ready || next == null && !bloom && !loosePile(heating)) {
                return new Task(station, 10, () -> {
                    // Half a second has gone by since he looked: if it has dropped below a welding heat the blow would be wasted.
                    if (ready && weld && Workpieces.zone(heating, level.getGameTime()) != ForgeHeat.Zone.WELD) return;
                    if (!HotHands.grip(worker, level, heating)) return;
                    ItemStack taken = hearth.take(slot);
                    if (!anvil.place(taken)) {
                        worker.carry(taken);
                    } else if (weld || next != null) {
                        // A welding heat lasts one second on the anvil: from the fire to the first blow in one movement.
                        blow(worker, level, anvil, next == null || loosePile(taken) ? Strike.DRAW : next);
                    }
                });
            }
            if (!weld) return null;
            // At the bellows until it is white-hot: a smith who wanders off lets the fire drop and has to begin again.
            return hearth.blastSeconds() <= BLAST_LEFT ? new Task(station, 10, () -> com.trtr.block.Bellows.tend(level, station, hearth)) : new Task(station, 20, () -> {});
        }
        if (worker.carried(GLASS_HARD) > 0) {
            return new Task(station, 5, () -> {
                ItemStack head = worker.takeCarried(GLASS_HARD);
                if (!head.isEmpty() && !hearth.insert(head)) worker.carry(head);
            });
        }

        // ---- nothing in hand: deliver, then the next piece of stock
        if (worker.carried(keep.negate()) > 0) {
            Task deposit = deposit(worker, level, keep);
            if (deposit != null) return deposit;
        }
        Predicate<ItemStack> next = shingle ? BLOOM : stock;
        if (worker.carried(next) == 0) return fetch(worker, level, next, shingle ? 1 : product.bars());
        if (product.bars() > 1 && !shingle) return new Task(anvilPos, 10, () -> placeBar(worker, anvil, stock));
        return new Task(station, 10, () -> {
            ItemStack bar = asStock(worker.takeCarried(next));
            if (!bar.isEmpty() && !hearth.insert(bar)) worker.carry(bar);
        });
    }

    private static void placeBar(SettlerEntity worker, ForgeAnvilBlockEntity anvil, Predicate<ItemStack> stock) {
        ItemStack bar = asStock(worker.takeCarried(stock));
        if (!bar.isEmpty() && !anvil.place(bar)) worker.carry(bar);
    }

    private static Task takeOff(SettlerEntity worker, ServerLevel level, ForgeAnvilBlockEntity anvil) {
        return new Task(anvil.getBlockPos(), 10, () -> {
            if (HotHands.grip(worker, level, anvil.piece())) worker.carry(anvil.take());
        });
    }

    private static Task reheat(SettlerEntity worker, ServerLevel level, ForgeAnvilBlockEntity anvil, ForgeHearthBlockEntity hearth) {
        return new Task(hearth.getBlockPos(), 10, () -> {
            if (!HotHands.grip(worker, level, anvil.piece())) return;
            ItemStack taken = anvil.take();
            if (!taken.isEmpty() && !hearth.insert(taken)) anvil.place(taken);
        });
    }

    private static Task strike(SettlerEntity worker, ServerLevel level, ForgeAnvilBlockEntity anvil, Strike strike) {
        return new Task(anvil.getBlockPos(), ForgeAnvilBlock.STRIKE_COOLDOWN, () -> {
            ItemStack piece = anvil.piece();
            boolean weld = Workpieces.isBloom(piece) || loosePile(piece);
            if (!weld || Workpieces.zone(piece, level.getGameTime()) == ForgeHeat.Zone.WELD) blow(worker, level, anvil, strike);
        });
    }

    private static void blow(SettlerEntity worker, ServerLevel level, ForgeAnvilBlockEntity anvil, Strike strike) {
        ItemStack hammer = worker.findCarried(worker.carried(FORGING_HAMMER) > 0 ? FORGING_HAMMER : HAMMER);
        if (hammer.isEmpty()) return;
        ForgeAnvilBlockEntity.Blow[] blow = new ForgeAnvilBlockEntity.Blow[1];
        Hands.with(worker, level, player -> blow[0] = anvil.strike(player, hammer, InteractionHand.MAIN_HAND, strike));
        if (blow[0] == null || !blow[0].landed()) return;
        if (strike == Strike.PUNCH) worker.findCarried(PUNCH).hurtAndBreak(1, level, worker, broken -> {});
        worker.hotWork();
    }
}
