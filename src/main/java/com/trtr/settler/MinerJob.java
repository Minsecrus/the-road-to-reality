package com.trtr.settler;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Predicate;

import com.trtr.TRTRBlocks;
import com.trtr.TRTRItems;
import com.trtr.block.FirewoodStackBlock;
import com.trtr.chem.Substance;
import com.trtr.chem.TRTRSubstances;
import com.trtr.fluid.Atmosphere;
import com.trtr.fluid.WaterPails;
import com.trtr.life.LifeBlocks;
import com.trtr.mineworks.MineAtmosphere;
import com.trtr.mineworks.MineDrainage;
import com.trtr.mineworks.MineEvents;
import com.trtr.mineworks.MineGearModule;
import com.trtr.mineworks.MineWorksModule;
import com.trtr.mining.RockHardness;
import com.trtr.power.PowerModule;
import com.trtr.process.Blasting;
import com.trtr.process.FireSetting;
import com.trtr.process.GasRules;
import com.trtr.process.MineAir;
import com.trtr.process.RockDamage;
import com.trtr.rockbreak.DrillHoleBlock;
import com.trtr.rockbreak.DrillHoleBlockEntity;
import com.trtr.rockbreak.RockBreak;
import com.trtr.rockbreak.RockBreakModule;
import com.trtr.rockbreak.RoofCollapse;
import com.trtr.rockbreak.RubbleBlock;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LadderBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.neoforged.neoforge.items.IItemHandler;
import net.neoforged.neoforge.items.ItemHandlerHelper;
import org.jetbrains.annotations.Nullable;

/**
 * 矿工（docs/021 职业表"矿旗（插在工作面）：沿标记挖掘、支护、运出"；docs/007、019）。
 *
 * <p>矿旗插在巷道口，旗面朝的方向就是掘进方向。巷道宽 {@value #WIDTH}、高 {@value #HEIGHT}，从旗前一格起掘
 * {@value #LENGTH} 格；旗上换成"下山""上山"（{@link MineFlagBlock}），就先在旗前凿一口 {@value #SHAFT} 格的井、
 * 挂上梯子，再从井的那一头往前掘。他一排一排地做，每一排依次：
 * <ol>
 * <li><b>看空气</b>（{@link #badAir}）：含氧低得发昏、瓦斯到爆炸下限、一氧化碳有了征兆，就出去等通风。
 * 瓦斯只有安全灯看得出来：煤层露在外头而手里没有点着的安全灯，他不下去。</li>
 * <li><b>治水</b>：地下水位以下先在巷道口边上掏一格水仓；水上了巷道就用空桶一桶桶提出去。
 * 附近有水泵就让泵抽。水连成片（多过 {@value #FLOODED} 格，桶舀不完）就停工报告。</li>
 * <li><b>清碎石</b>：一层层铲走，旁边有独轮车或筐就铲进去，没有就自己背；没有铲子慢四倍。</li>
 * <li><b>支护</b>：顶板不稳就先从底到顶立坑木（爆破崩高了的顶板也撑到顶）。没有坑木，他不在悬顶下面干活。</li>
 * <li><b>破岩</b>，仓库里有什么用什么：整面石头而火药、引线、黏土、火把、钢钎都有，就打眼放炮
 * （打眼 → 装药 → 塞泥 → 插引线 → 喊一声、等人走清 → 点火 → 躲开 → 等炮烟散、哑炮凉）；否则用啃得动的镐；
 * 镐啃不动的，层状岩用木楔和水，硬岩用火烧水激；再不行用石锤一锤锤敲。一样都没有就停工报告。</li>
 * </ol>
 * 工具和材料全从仓库取，每一下都和玩家同一段代码（{@link RockWork}），照样磨损。
 * "带徒弟"：主人亲手挖开过天然岩石或矿石（破坏方块事件）。
 */
public final class MinerJob extends Profession {
    public static final int WIDTH = 3;
    public static final int HEIGHT = 2;
    public static final int LENGTH = 16;
    /** 竖井、天井多深。 */
    public static final int SHAFT = 6;
    /** 巷道里的水多过这么多格就算淹了：三格水连在一起，舀走一格又补一格。 */
    public static final int FLOODED = 2;
    /** 一排里至少有这么多格整石头才值得打一个眼。 */
    private static final int SHOT_CELLS = 4;
    /** 比这软的岩石用镐更快，不放炮（石头是 4）。 */
    private static final double SHOT_HARDNESS = 4;
    /** 这么硬的岩石镐啃不动时用火烧法。 */
    private static final double FIRE_HARDNESS = 6;
    /** 引线插几根（每根一秒）：够他走到 {@link #SAFE} 格外。 */
    private static final int FUSE_LENGTH = 6;
    private static final int SAFE = 9;
    /** 点火前这么多格里不能有别人。 */
    private static final int CLEAR_RANGE = 5;
    /** 放炮后至少等这么多刻再回去：一响没响的炮，要凉这么久。 */
    private static final int AFTER_SHOT = Blasting.DUD_TICKS;
    private static final int PUMP_RANGE = 6;
    private static final int ROOF_SEARCH = 6;

    private static final Predicate<ItemStack> PROP = stack -> stack.is(RockBreakModule.TIMBER_PROP_ITEM.get());
    private static final Predicate<ItemStack> SHOVEL = RubbleBlock::isShovel;
    private static final Predicate<ItemStack> LAMP = stack -> stack.is(MineWorksModule.SAFETY_LAMP.get().asItem());
    private static final Predicate<ItemStack> OIL = LifeBlocks.OilLampBlock::isOil;
    private static final Predicate<ItemStack> EMPTY_PAIL = WaterPails::empty;
    private static final Predicate<ItemStack> LADDER = stack -> stack.is(Items.LADDER);
    private static final Predicate<ItemStack> POWDER = stack -> stack.is(RockBreakModule.BLACK_POWDER.get());
    private static final Predicate<ItemStack> FUSE = stack -> stack.is(RockBreakModule.FUSE.get());
    private static final Predicate<ItemStack> CLAY = stack -> stack.is(Items.CLAY_BALL);
    private static final Predicate<ItemStack> IGNITER = FirewoodStackBlock::isTorch;
    private static final Predicate<ItemStack> FIREWOOD = stack -> stack.is(TRTRItems.FIREWOOD_STACK.get());
    /** 干活时留在身上的，别的都是要交的石头和矿。 */
    private static final Predicate<ItemStack> KIT = PROP.or(SHOVEL).or(LAMP).or(OIL).or(EMPTY_PAIL).or(RockWork.PAIL).or(LADDER)
            .or(IGNITER).or(RockWork.PICK).or(RockWork.HAMMER).or(RockWork.DRILL).or(RockWork.WOODEN_WEDGE);
    private static final Predicate<ItemStack> SHOT_KIT = KIT.or(POWDER).or(FUSE).or(CLAY);

    private static final String SHOT_UNTIL = "shot_until";
    private static final String SHOT_CLEAR = "shot_clear";
    private static final String LAMP_UNTIL = "lamp_until";
    /** 身上那桶水是从巷道里舀的，回去之前要倒掉。 */
    private static final String BAILING = "bailing";

    /** 眼下干不了：收拾东西回去。 */
    private static final Task STOP = new Task(BlockPos.ZERO, 0, () -> {});

    MinerJob() {
        super("miner");
    }

    @Override
    public boolean isWorkstation(ServerLevel level, BlockPos pos, BlockState state) {
        return state.is(SettlerModule.MINE_FLAG.get());
    }

    /**
     * 这里的空气能不能进人。井下空气规则关着（{@code trtrMineAtmosphere}）时不看含氧和瓦斯；
     * 毒气规则关着时不看一氧化碳。
     */
    public static boolean badAir(ServerLevel level, BlockPos pos) {
        if (MineAtmosphere.enabled(level)) {
            MineAtmosphere.spaceAt(level, pos); // 工人不带火也不带鸟：进去之前把这片井下空间立起来看一眼
            if (MineAtmosphere.oxygenAt(level, pos) < MineAir.DIM_OXYGEN) return true;
            if (MineAtmosphere.methaneAt(level, pos) >= MineAir.LOWER_EXPLOSIVE) return true;
        }
        Substance monoxide = TRTRSubstances.byId("carbon_monoxide");
        return monoxide != null && level.getGameRules().getBoolean(com.trtr.fluid.FluidModule.RULE_GAS_HAZARDS)
                && Atmosphere.concentration(level, pos, monoxide) >= GasRules.Hazard.CARBON_MONOXIDE.notice();
    }

    /**
     * 第 index 排（从 1 起）的格子：一列一列排，先中线、再两边，每列自上而下。
     * 中线先打通，支护的坑木才立得住；所以前 {@value #HEIGHT} 格就是中线那一列，最后一格在地面。
     */
    public static List<BlockPos> slice(BlockPos flag, Direction heading, int index) {
        List<BlockPos> cells = new ArrayList<>();
        BlockPos centre = flag.relative(heading, index);
        Direction side = heading.getClockWise();
        int[] columns = new int[WIDTH];
        for (int w = 1; w <= WIDTH / 2; w++) {
            columns[2 * w - 1] = w;
            columns[2 * w] = -w;
        }
        for (int column : columns) {
            for (int y = HEIGHT - 1; y >= 0; y--) {
                cells.add(centre.relative(side, column).above(y));
            }
        }
        return cells;
    }

    private static boolean passable(BlockState state) {
        return state.isAir() || state.is(RockBreakModule.TIMBER_PROP.get()) || state.is(RockBreakModule.TIMBER_SET.get())
                || state.is(BlockTags.CLIMBABLE)
                || state.getCollisionShape(net.minecraft.world.level.EmptyBlockGetter.INSTANCE, BlockPos.ZERO).isEmpty();
    }

    /** 挖不得的：基岩，或者里头有岩浆。 */
    private static boolean untouchable(ServerLevel level, BlockPos pos, BlockState state) {
        return state.getDestroySpeed(level, pos) < 0 || state.getFluidState().is(FluidTags.LAVA);
    }

    /** 他自己为火烧法堆的柴、烧剩的炭，不当石头挖。 */
    private static boolean ownFire(BlockState state) {
        return state.getBlock() instanceof FirewoodStackBlock || state.is(TRTRBlocks.CHARCOAL_HEAP.get());
    }

    private static boolean pool(BlockState state) {
        return state.getFluidState().is(FluidTags.WATER) && state.getFluidState().isSource();
    }

    @Override
    public Task plan(SettlerEntity worker, ServerLevel level, BlockPos station) {
        BlockState flag = level.getBlockState(station);
        Direction heading = flag.getValue(FlagBlock.FACING);
        int step = flag.getValue(MineFlagBlock.WAY).step();
        CompoundTag job = worker.jobData();
        if (job.contains(SHOT_UNTIL)) {
            if (level.getGameTime() < job.getLong(SHOT_UNTIL)) {
                return job.getBoolean(SHOT_CLEAR) ? null : takeCover(worker, level, station, heading, step);
            }
            job.remove(SHOT_UNTIL);
            job.remove(SHOT_CLEAR);
        }
        if (worker.carried(KIT.negate()) >= CARRY_LIMIT) {
            return deposit(worker, level, KIT);
        }
        BlockPos base = station; // where the drive starts: the flag, or the far end of the shaft
        if (step != 0) {
            Task shaft = shaft(worker, level, station.relative(heading), heading, step);
            if (shaft != null) return shaft == STOP ? finish(worker, level) : shaft;
            base = station.relative(heading).above(step * SHAFT);
        }
        for (int index = 1; index <= LENGTH; index++) {
            Task task = slice(worker, level, station, base, heading, step, index);
            if (task != null) return task == STOP ? finish(worker, level) : task;
        }
        settled(worker);
        // 这条巷道掘完了：巷道尽头 CHAIN_REACH 格内还有一面矿旗就接着掘它（docs/021"矿工只会一条直巷"已放宽：
        // 可以拐弯、可以接力）。换旗要同样的授权判定，由指派时已经做过——这里只认同一聚落登记过的工位。
        BlockPos endOfDrive = base.relative(heading, LENGTH);
        Settlement settlement = worker.settlement();
        if (settlement != null) {
            BlockPos next = Work.nearest(level, endOfDrive, CHAIN_REACH, CHAIN_REACH,
                    station, (pos, state) -> state.is(SettlerModule.MINE_FLAG.get()) && !pos.equals(station));
            if (next != null) {
                worker.assign(this, next);
                return plan(worker, level, next);
            }
        }
        return finish(worker, level);
    }

    /** 掘完一条巷道后，去尽头这么多格内找下一面矿旗。 */
    public static final int CHAIN_REACH = 4;

    @Nullable
    private Task finish(SettlerEntity worker, ServerLevel level) {
        if (worker.jobData().getBoolean(BAILING) && worker.carried(RockWork.PAIL) > 0 && worker.workstation() != null) {
            return empty(worker, worker.workstation(), level.getBlockState(worker.workstation()).getValue(FlagBlock.FACING));
        }
        return deposit(worker, level, stack -> false);
    }

    /** 这一排要做的下一件事；做完了返回 null，做不下去返回 {@link #STOP}。 */
    @Nullable
    private Task slice(SettlerEntity worker, ServerLevel level, BlockPos station, BlockPos base, Direction heading, int step, int index) {
        List<BlockPos> cells = slice(base, heading, index);
        BlockPos rubble = null;
        BlockPos rock = null;
        BlockPos water = null;
        for (BlockPos cell : cells) {
            if (!level.isLoaded(cell)) return STOP;
            BlockState state = level.getBlockState(cell);
            if (state.is(RockBreakModule.RUBBLE.get())) {
                if (rubble == null) rubble = cell;
            } else if (untouchable(level, cell, state)) {
                return STOP;
            } else if (pool(state)) {
                water = cell;
            } else if (!passable(state) && rock == null && !ownFire(state)) {
                rock = cell;
            }
        }
        BlockPos sump = index == 2 ? sump(level, base, heading) : null;
        boolean roof = unstable(level, cells);
        if (rubble == null && rock == null && water == null && sump == null && !roof) return null; // this slice is done

        BlockPos stand = base.relative(heading, index - 1); // where he stands to work this slice
        if (badAir(level, stand) || badAir(level, stand.above())) return STOP; // he will not go in; whatever he carries goes home
        Task lamp = lamp(worker, level, stand.above());
        if (lamp != null) return lamp;
        if (water != null) return bail(worker, level, station, heading, water, pools(level, base, heading));
        if (sump != null) {
            if (level.getBlockState(sump).is(RockBreakModule.RUBBLE.get())) return muck(worker, level, sump);
            if (!pool(level.getBlockState(sump))) return dig(worker, level, sump);
            Task bail = (worker.carried(RockWork.PAIL) > 0 || available(worker, level, new Need(EMPTY_PAIL, 1))) && !pumped(level, sump)
                    ? bail(worker, level, station, heading, sump, 1) : null;
            if (bail != null) return bail;
            if (rubble == null && rock == null && !roof) return null;
        }
        if (rubble != null) return muck(worker, level, rubble);
        if (roof) return timber(worker, level, cells);
        Task shot = blast(worker, level, stand, cells);
        if (shot != null) return shot;
        Task fire = fireSet(worker, level, cells.get(HEIGHT - 1), heading, index);
        if (fire != null) return fire;
        return dig(worker, level, rock);
    }

    // ---- 井：一格见方，一边挂梯子

    @Nullable
    private Task shaft(SettlerEntity worker, ServerLevel level, BlockPos top, Direction heading, int step) {
        int last = step < 0 ? SHAFT : SHAFT + HEIGHT - 1; // a raise needs head room where he steps off
        for (int d = step < 0 ? 1 : 0; d <= last; d++) {
            BlockPos cell = top.above(step * d);
            if (!level.isLoaded(cell)) return STOP;
            BlockState state = level.getBlockState(cell);
            if (untouchable(level, cell, state)) return STOP;
            boolean ladder = step < 0 || d < SHAFT;
            if (state.is(BlockTags.CLIMBABLE) || !ladder && passable(state) && !pool(state)) continue;
            BlockPos stand = cell.above(step < 0 ? 1 : -1);
            if (badAir(level, stand)) return STOP;
            Task lamp = lamp(worker, level, stand);
            if (lamp != null) return lamp;
            if (pool(state)) return bail(worker, level, top.relative(heading.getOpposite()), heading, cell, 1);
            if (state.is(RockBreakModule.RUBBLE.get())) return muck(worker, level, cell);
            if (!passable(state)) return dig(worker, level, cell);
            if (worker.carried(LADDER) == 0) {
                Task ladders = equip(worker, level, KIT, new Need(LADDER, 1 + last - d));
                if (ladders != null && available(worker, level, new Need(LADDER, 1))) return ladders;
                report(worker, level, "message.trtr.miner_no_ladder");
                return STOP;
            }
            BlockState rung = rung(level, cell, heading);
            if (rung == null) return STOP; // nothing to fasten it to
            return new Task(cell, 10, () -> {
                if (!worker.takeCarried(LADDER).isEmpty()) level.setBlock(cell, rung, 3);
            });
        }
        return null;
    }

    @Nullable
    private static BlockState rung(ServerLevel level, BlockPos cell, Direction heading) {
        for (Direction facing : new Direction[] {heading, heading.getClockWise(), heading.getCounterClockWise(), heading.getOpposite()}) {
            BlockState rung = Blocks.LADDER.defaultBlockState().setValue(LadderBlock.FACING, facing);
            if (rung.canSurvive(level, cell)) return rung;
        }
        return null;
    }

    // ---- 灯

    private static boolean lit(SettlerEntity worker, ServerLevel level) {
        return worker.carried(LAMP) > 0 && worker.jobData().getLong(LAMP_UNTIL) > level.getGameTime();
    }

    private static boolean firedampAround(ServerLevel level, BlockPos head) {
        if (!MineAtmosphere.enabled(level)) return false;
        MineAtmosphere.Space space = MineAtmosphere.spaceAt(level, head);
        return space != null && space.firedampFaces() > 0;
    }

    /** 安全灯：仓库里有就提上，一天添一份油。有煤面而没有点着的安全灯，他不下去。 */
    @Nullable
    private Task lamp(SettlerEntity worker, ServerLevel level, BlockPos head) {
        if (lit(worker, level)) return null;
        if (available(worker, level, new Need(LAMP, 1), new Need(OIL, 1))) {
            Task fetch = equip(worker, level, KIT, new Need(LAMP, 1), new Need(OIL, 1));
            if (fetch != null) return fetch;
            return new Task(worker.blockPosition(), 10, () -> {
                if (!worker.takeCarried(OIL).isEmpty()) {
                    worker.jobData().putLong(LAMP_UNTIL, level.getGameTime() + LifeBlocks.OilLampBlock.BURN_TICKS);
                }
            });
        }
        if (!firedampAround(level, head)) return null;
        report(worker, level, "message.trtr.miner_no_lamp");
        return STOP;
    }

    // ---- 水

    /** 水仓：巷道口边上、比底板低一格。还没掏（而这里会渗水）、掏下来的碎石还堵着，或已经满了就返回它。 */
    @Nullable
    private static BlockPos sump(ServerLevel level, BlockPos base, Direction heading) {
        BlockPos sump = base.relative(heading).relative(heading.getClockWise()).below();
        BlockState state = level.getBlockState(sump);
        if (pool(state) || state.is(RockBreakModule.RUBBLE.get())) return sump;
        return RockBreak.isNaturalRock(state) && MineDrainage.enabled(level) && MineDrainage.wet(level, sump) ? sump : null;
    }

    private static int pools(ServerLevel level, BlockPos base, Direction heading) {
        int pools = 0;
        for (int index = 1; index <= LENGTH; index++) {
            for (BlockPos cell : slice(base, heading, index)) {
                if (level.isLoaded(cell) && pool(level.getBlockState(cell))) pools++;
            }
        }
        return pools;
    }

    private static boolean pumped(ServerLevel level, BlockPos water) {
        return Work.nearest(level, water, PUMP_RANGE, PUMP_RANGE, water, (pos, state) -> state.is(PowerModule.CHAIN_PUMP.get())
                || state.is(MineGearModule.SCREW_PUMP.get()) || state.is(MineGearModule.PISTON_PUMP.get())) != null;
    }

    /** 提一桶水出去倒掉。水太多、没有桶就停工报告；旁边有泵就等泵抽。 */
    private Task bail(SettlerEntity worker, ServerLevel level, BlockPos station, Direction heading, BlockPos water, int pools) {
        if (pools <= FLOODED && worker.carried(RockWork.PAIL) > 0) return empty(worker, station, heading);
        if (pools > FLOODED || worker.carried(EMPTY_PAIL) == 0 && !available(worker, level, new Need(EMPTY_PAIL, 1))) {
            if (!pumped(level, water) || pools > 4 * FLOODED) report(worker, level, "message.trtr.miner_flooded");
            return STOP;
        }
        if (pumped(level, water)) return STOP;
        Task pail = equip(worker, level, KIT, new Need(EMPTY_PAIL, 1));
        if (pail != null) return pail;
        return new Task(water, 20, () -> {
            if (!pool(level.getBlockState(water))) return;
            ItemStack empty = worker.takeCarried(EMPTY_PAIL);
            if (empty.isEmpty()) return;
            com.trtr.water.Waters.scoop(level, water, WaterPails.BUCKET_MB);
            worker.carry(WaterPails.filled(empty));
            worker.jobData().putBoolean(BAILING, true);
        });
    }

    /** 到巷道外面把桶里的水倒掉。 */
    private static Task empty(SettlerEntity worker, BlockPos station, Direction heading) {
        return new Task(station.relative(heading.getOpposite(), 2), 10, () -> {
            ItemStack pail = worker.takeCarried(RockWork.PAIL);
            if (!pail.isEmpty()) {
                worker.carry(WaterPails.emptied(pail));
                if (worker.level() instanceof ServerLevel level) {
                    com.trtr.water.Waters.discharge(level, station.relative(heading.getOpposite(), 2), com.trtr.chem.Solution.water(WaterPails.BUCKET_MB));
                }
            }
            worker.jobData().remove(BAILING);
        });
    }

    // ---- 碎石

    private Task muck(SettlerEntity worker, ServerLevel level, BlockPos pile) {
        if (worker.carried(SHOVEL) == 0 && available(worker, level, new Need(SHOVEL, 1))) {
            Task shovel = equip(worker, level, KIT, new Need(SHOVEL, 1));
            if (shovel != null) return shovel;
        }
        int layers = level.getBlockState(pile).getValue(RubbleBlock.LAYERS);
        int ticks = (int) (10 * layers / (worker.carried(SHOVEL) > 0 ? 1 : RubbleBlock.BARE_HAND_CHANCE));
        return new Task(pile, ticks, () -> shovel(worker, level, pile));
    }

    private static void shovel(SettlerEntity worker, ServerLevel level, BlockPos pos) {
        for (int layer = 0; layer < RubbleBlock.MAX_LAYERS; layer++) {
            BlockState state = level.getBlockState(pos);
            if (!state.is(RockBreakModule.RUBBLE.get())) return;
            if (Hands.click(worker, level, pos, SHOVEL)) continue;
            ItemStack stone = new ItemStack(TRTRItems.LOOSE_STONE.get());
            IItemHandler cart = MineEvents.loadingTarget(level, pos, stone);
            RubbleBlock.removeLayer(level, pos, state);
            if (cart != null) {
                ItemHandlerHelper.insertItemStacked(cart, stone, false);
            } else {
                worker.carry(stone);
            }
        }
    }

    // ---- 顶板

    /** 这一列的顶板：平时就在巷道顶上，放炮崩高了就再往上找几格。 */
    @Nullable
    private static BlockPos roofOver(ServerLevel level, BlockPos top) {
        BlockPos.MutableBlockPos cursor = top.mutable();
        for (int i = 0; i < ROOF_SEARCH; i++) {
            BlockState state = level.getBlockState(cursor.move(Direction.UP));
            if (!passable(state)) return cursor.immutable();
        }
        return null;
    }

    private static boolean unstableAt(ServerLevel level, BlockPos top) {
        if (!level.getBlockState(top).isAir()) return false;
        BlockPos roof = roofOver(level, top);
        return roof != null && RoofCollapse.isUnstable(level, roof);
    }

    /** 这一排上方有没有不稳的顶板。 */
    private static boolean unstable(ServerLevel level, List<BlockPos> cells) {
        if (!RoofCollapse.enabled(level)) return false;
        for (int i = 0; i < cells.size(); i += HEIGHT) {
            if (unstableAt(level, cells.get(i))) return true;
        }
        return false;
    }

    /** 悬顶之下先支护：中线从底立到顶，中线立满了还不稳就立在悬着的那一列。 */
    private Task timber(SettlerEntity worker, ServerLevel level, List<BlockPos> cells) {
        for (int column = 0; column < cells.size(); column += HEIGHT) {
            BlockPos top = cells.get(column);
            if (column > 0 && !unstableAt(level, top)) continue;
            BlockPos roof = roofOver(level, top);
            BlockPos floor = cells.get(column + HEIGHT - 1);
            if (roof == null) continue;
            for (BlockPos cell = floor; cell.getY() < roof.getY(); cell = cell.above()) {
                if (!level.getBlockState(cell).isAir()) continue;
                if (worker.carried(PROP) == 0) {
                    Task props = available(worker, level, new Need(PROP, 1))
                            ? equip(worker, level, KIT, new Need(PROP, Math.max(HEIGHT * 2, roof.getY() - cell.getY()))) : null;
                    if (props != null) return props;
                    report(worker, level, "message.trtr.miner_no_timber");
                    return STOP;
                }
                BlockPos place = cell;
                return new Task(place, 20, () -> {
                    if (!worker.takeCarried(PROP).isEmpty()) {
                        level.setBlock(place, RockBreakModule.TIMBER_PROP.get().defaultBlockState(), 3);
                    }
                });
            }
        }
        return STOP; // every column is blocked: nothing he can do
    }

    // ---- 爆破

    /** 崩开炮眼和紧挨着它的一圈要几份药。 */
    static int chargeFor(double hardness) {
        double needed = RockDamage.resistance(hardness);
        for (int charge = 1; charge < Blasting.MAX_CHARGE; charge++) {
            if (Blasting.strength(charge, 1, true) >= needed) return charge;
        }
        return Blasting.MAX_CHARGE;
    }

    /** 打眼放炮的下一步；不适合放炮、料不齐返回 null（改用别的办法）。 */
    @Nullable
    private Task blast(SettlerEntity worker, ServerLevel level, BlockPos stand, List<BlockPos> cells) {
        BlockPos hole = null;
        int solid = 0;
        for (BlockPos cell : cells) {
            BlockState state = level.getBlockState(cell);
            if (state.is(RockBreakModule.DRILL_HOLE.get())) hole = cell;
            if (RockBreak.isNaturalRock(state)) solid++;
        }
        BlockPos at = hole != null ? hole : cells.get(HEIGHT - 1);
        BlockState rock = RockBreak.rockAt(level, at);
        if (rock == null || hole == null && solid < SHOT_CELLS) return null;
        double hardness = RockHardness.of(rock, level, at);
        // No shot where the lamp shows gas, or where coal gives it off and there is no lamp to show it.
        boolean gas = MineAtmosphere.enabled(level) && MineAir.flameHeight(MineAtmosphere.methaneAt(level, stand.above())) > 0
                || !lit(worker, level) && firedampAround(level, stand.above());
        if (gas || hole == null && hardness < SHOT_HARDNESS) return null;

        DrillHoleBlockEntity drilled = level.getBlockEntity(at) instanceof DrillHoleBlockEntity entity ? entity : null;
        if (drilled != null && drilled.dudIsLive(level)) return new Task(stand, 100, () -> {}); // leave it alone until it is dead
        boolean tamped = drilled != null && drilled.tamped();
        int powder = tamped ? 0 : chargeFor(hardness) - (drilled == null ? 0 : drilled.charge());
        int fuse = FUSE_LENGTH - (drilled == null ? 0 : drilled.fuse());
        Need[] needs = {new Need(POWDER, powder), new Need(CLAY, tamped ? 0 : 1), new Need(FUSE, fuse), new Need(IGNITER, 1),
                new Need(RockWork.DRILL, drilled == null ? 1 : 0)};
        if (!kit(worker, level, needs)) return null;
        Task kit = equip(worker, level, SHOT_KIT, needs);
        if (kit != null) return kit;
        settled(worker);
        CompoundTag job = worker.jobData();
        Direction face = Direction.getNearest(stand.getX() - at.getX(), 0, stand.getZ() - at.getZ());
        if (drilled == null) {
            return new Task(at, RockWork.DRILL_BLOWS * RockWork.DRILL_TICKS, () -> RockWork.drill(worker, level, at, face));
        }
        if (powder > 0 || !tamped || fuse > 0) {
            return new Task(at, 60, () -> {
                for (int i = 0; i < powder; i++) Hands.click(worker, level, at, face, POWDER, false);
                if (!tamped) Hands.click(worker, level, at, face, CLAY, false);
                for (int i = 0; i < fuse; i++) Hands.click(worker, level, at, face, FUSE, false);
            });
        }
        // "Fire in the hole!" Whoever hears it goes; he lights nothing while anybody is still there, and keeps calling.
        if (bystander(worker, level, at)) return new Task(stand, CALL_TICKS, () -> call(worker, level, at));
        job.remove(CALLED);
        return new Task(at, 10, () -> {
            if (bystander(worker, level, at)) return;
            clear(worker, level, at, Blasting.fuseTicks(FUSE_LENGTH) + CALL_TICKS); // and nobody walks back in while the fuse burns
            Hands.click(worker, level, at, face, IGNITER, false);
            if (level.getBlockState(at).getOptionalValue(DrillHoleBlock.LIT).orElse(false)) {
                worker.jobData().putLong(SHOT_UNTIL, level.getGameTime() + Blasting.fuseTicks(FUSE_LENGTH) + AFTER_SHOT);
                worker.jobData().putBoolean(SHOT_CLEAR, false);
            }
        });
    }

    private static List<LivingEntity> bystanders(SettlerEntity worker, ServerLevel level, BlockPos hole) {
        // As the crow flies, like the distance those who hear him keep: by a box, whoever stopped in its corner was out of it for himself and in it for the miner.
        return level.getEntitiesOfClass(LivingEntity.class, new AABB(hole).inflate(CLEAR_RANGE + 1),
                entity -> entity != worker && entity.isAlive() && entity.blockPosition().closerThan(hole, CLEAR_RANGE + 0.5) && (entity instanceof Player player && !player.isSpectator() || entity instanceof SettlerEntity));
    }

    private static boolean bystander(SettlerEntity worker, ServerLevel level, BlockPos hole) {
        return !bystanders(worker, level, hole).isEmpty();
    }

    /** 喊一声隔多久；喊了这么多声还有人不走，就告诉主人是谁。 */
    private static final int CALL_TICKS = 40, CALLS = 10;
    private static final String CALLED = "called";

    /** 喊：居民自己走开，站在一边等炮响；玩家眼前写着谁在等他走。 */
    private static void call(SettlerEntity worker, ServerLevel level, BlockPos hole) {
        List<LivingEntity> there = bystanders(worker, level, hole);
        if (there.isEmpty()) return;
        level.playSound(null, hole, net.minecraft.sounds.SoundEvents.NOTE_BLOCK_DIDGERIDOO.value(), net.minecraft.sounds.SoundSource.NEUTRAL, 2, 1.4F);
        clear(worker, level, hole, 5 * CALL_TICKS);
        Component wait = Component.translatable("message.trtr.miner_fire_in_the_hole", worker.getName(), CLEAR_RANGE);
        for (LivingEntity one : there) if (one instanceof Player player) player.displayClientMessage(wait, true);
        int called = worker.jobData().getInt(CALLED) + 1;
        worker.jobData().putInt(CALLED, called);
        if (called == CALLS && worker.settlement() != null) {
            Settlements.notify(level, worker.settlement(), Component.translatable("message.trtr.miner_waits_for", worker.getName(), there.getFirst().getDisplayName(), hole.getX(), hole.getY(), hole.getZ()));
        }
    }

    /** 炮眼四周听得见的居民，这么多刻里都站到外头去；点炮的那个自己知道往哪儿躲。 */
    private static void clear(SettlerEntity worker, ServerLevel level, BlockPos hole, int ticks) {
        for (SettlerEntity one : level.getEntitiesOfClass(SettlerEntity.class, new AABB(hole).inflate(2 * SAFE), each -> each != worker)) one.standClear(hole, CLEAR_RANGE + 2, ticks);
    }

    /** 点了火就走：到 {@link #SAFE} 格外，等引线烧完。 */
    private Task takeCover(SettlerEntity worker, ServerLevel level, BlockPos station, Direction heading, int step) {
        BlockPos refuge = step == 0 ? station.relative(heading.getOpposite(), SAFE - 1) : station;
        if (step == 0) {
            // Deep in the drive the drive itself is long enough.
            BlockPos here = worker.blockPosition();
            int depth = (here.getX() - station.getX()) * heading.getStepX() + (here.getZ() - station.getZ()) * heading.getStepZ();
            if (depth > SAFE) refuge = station.relative(heading, depth - SAFE);
        }
        return new Task(refuge, Blasting.fuseTicks(FUSE_LENGTH), () -> worker.jobData().putBoolean(SHOT_CLEAR, true));
    }

    // ---- 火烧法（docs/019）：镐啃不动的硬岩

    @Nullable
    private Task fireSet(SettlerEntity worker, ServerLevel level, BlockPos face, Direction heading, int index) {
        BlockState rock = level.getBlockState(face);
        BlockPos hearth = face.relative(heading.getOpposite());
        BlockState at = level.getBlockState(hearth);
        if (at.is(TRTRBlocks.CHARCOAL_HEAP.get())) return new Task(hearth, 10, () -> Work.harvest(worker, level, hearth));
        if (!RockBreak.isNaturalRock(rock) || rock.is(RockBreakModule.CALCINING_ROCK)) return null;
        if (at.getBlock() instanceof FirewoodStackBlock && at.getValue(FirewoodStackBlock.LIT)) return STOP; // the smoke has the drive to itself
        if (RockBreak.temperatureAt(level, face) >= FireSetting.MIN_SHOCK_K) {
            if (!RockWork.waterAtHand(worker, level, face)) {
                Task pail = equip(worker, level, KIT, new Need(RockWork.PAIL, 1));
                return pail != null && available(worker, level, new Need(RockWork.PAIL, 1)) ? pail : null;
            }
            return new Task(face, 20, () -> RockWork.douse(worker, level, face));
        }
        Predicate<ItemStack> pick = RockWork.pickFor(worker, level, face);
        if (index < 2 || RockHardness.of(rock, level, face) < FIRE_HARDNESS || available(worker, level, new Need(pick, 1))) return null;
        Need torch = new Need(IGNITER, 1);
        boolean laid = at.getBlock() instanceof FirewoodStackBlock;
        Need wood = new Need(FIREWOOD, laid ? 0 : 1);
        boolean water = RockWork.waterAtHand(worker, level, face) || available(worker, level, new Need(RockWork.PAIL, 1));
        if (!laid && !at.isAir() || !water || !available(worker, level, torch, wood)) return null;
        Task kit = equip(worker, level, KIT.or(FIREWOOD), torch, wood);
        if (kit != null) return kit;
        return laid ? new Task(hearth, 10, () -> Hands.click(worker, level, hearth, IGNITER))
                : new Task(hearth, 20, () -> Hands.click(worker, level, hearth.below(), FIREWOOD));
    }

    // ---- 镐、楔、锤

    /** 挖掉一格：啃得动的镐；层状岩用木楔和水；再不行用石锤。 */
    private Task dig(SettlerEntity worker, ServerLevel level, BlockPos rock) {
        BlockState state = level.getBlockState(rock);
        Predicate<ItemStack> pick = RockWork.pickFor(worker, level, rock);
        if (worker.carried(pick) == 0 && available(worker, level, new Need(pick, 1))) {
            Task fetch = equip(worker, level, KIT, new Need(pick, 1));
            if (fetch != null) return fetch;
        }
        if (worker.carried(pick) > 0) {
            settled(worker);
            return new Task(rock, Math.max(10, RockWork.pickTicks(worker, level, rock, worker.findCarried(pick))),
                    () -> RockWork.pick(worker, level, rock, pick));
        }
        if (!RockBreak.isNaturalRock(state)) {
            return new Task(rock, 40, () -> { // earth, planks: bare hands will do
                Work.harvest(worker, level, rock);
                RoofCollapse.scan(level, rock);
                MineDrainage.registerWorking(level, rock);
            });
        }
        Task wedge = wedge(worker, level, rock, state);
        if (wedge != null) return wedge;
        if (worker.carried(RockWork.HAMMER) == 0) {
            Task fetch = available(worker, level, new Need(RockWork.HAMMER, 1)) ? equip(worker, level, KIT, new Need(RockWork.HAMMER, 1)) : null;
            if (fetch != null) return fetch;
            report(worker, level, "message.trtr.miner_no_tools");
            return STOP;
        }
        settled(worker);
        int blows = RockDamage.actionsToBreak(RockBreak.damageAt(level, rock), RockDamage.HAMMER_STRIKE, RockHardness.of(state, level, rock));
        return new Task(rock, Math.min(blows, RockWork.BLOWS) * RockWork.BLOW_TICKS, () -> {
            RockWork.hammer(worker, level, rock, RockDamage.BROKEN);
            if (!RockBreak.isNaturalRock(level.getBlockState(rock))) RoofCollapse.scan(level, rock);
        });
    }

    /** 裂了缝的层状岩：打一根干木楔，泼水胀开。 */
    @Nullable
    private Task wedge(SettlerEntity worker, ServerLevel level, BlockPos rock, BlockState state) {
        if (!RockBreak.isLayered(state) || RockBreak.damageAt(level, rock) < RockDamage.WEDGE_MIN_DAMAGE) return null;
        boolean set = RockBreak.isWedged(level, rock);
        if (!RockWork.waterAtHand(worker, level, rock) && !available(worker, level, new Need(RockWork.PAIL, 1))
                || !set && !available(worker, level, new Need(RockWork.WOODEN_WEDGE, 1))) {
            return null;
        }
        if (!set) {
            Task wedges = equip(worker, level, KIT, new Need(RockWork.WOODEN_WEDGE, 1));
            return wedges != null ? wedges : new Task(rock, 20, () -> Hands.click(worker, level, rock, RockWork.WOODEN_WEDGE));
        }
        if (!RockWork.waterAtHand(worker, level, rock)) return equip(worker, level, KIT, new Need(RockWork.PAIL, 1));
        return new Task(rock, 20, () -> RockWork.douse(worker, level, rock));
    }
}
