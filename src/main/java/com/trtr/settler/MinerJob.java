package com.trtr.settler;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Predicate;

import com.trtr.TRTRItems;
import com.trtr.chem.Substance;
import com.trtr.chem.TRTRSubstances;
import com.trtr.fluid.Atmosphere;
import com.trtr.mineworks.MineAtmosphere;
import com.trtr.mineworks.MineDrainage;
import com.trtr.mineworks.MineEvents;
import com.trtr.mining.RockHardness;
import com.trtr.process.GasRules;
import com.trtr.process.MineAir;
import com.trtr.process.RockDamage;
import com.trtr.rockbreak.RockBreak;
import com.trtr.rockbreak.RockBreakModule;
import com.trtr.rockbreak.RoofCollapse;
import com.trtr.rockbreak.RubbleBlock;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.neoforged.neoforge.items.IItemHandler;
import net.neoforged.neoforge.items.ItemHandlerHelper;
import org.jetbrains.annotations.Nullable;

/**
 * 矿工（docs/021 职业表"矿旗（插在工作面）：沿标记挖掘、支护、运出"；docs/003、007、019）。
 *
 * <p>矿旗插在巷道口，旗面朝的方向就是掘进方向。巷道宽 {@value #WIDTH}、高 {@value #HEIGHT}，从旗前一格起掘
 * {@value #LENGTH} 格。他一排一排地做，每一排依次：
 * <ol>
 * <li><b>看空气</b>（{@link #badAir}）：工作面的含氧低于让人发昏的线、瓦斯到了爆炸下限、或一氧化碳有了征兆，
 * 他就不进去，停在外面等通风——和玩家下井看火苗、看鸟是一回事。</li>
 * <li><b>清碎石</b>：这一排里的碎石堆一层层铲走，旁边有独轮车或筐就铲进去（{@code MineEvents.loadingTarget}），
 * 没有就自己背，背满了送回仓库。</li>
 * <li><b>支护</b>：这一排的顶板不稳（{@code RoofCollapse.isUnstable}，跨度超了又没撑住）就先支护再往前：
 * 从仓库取坑木，在巷道正中从底立到顶。仓库里没有坑木，他不在悬顶下面干活。</li>
 * <li><b>掘进</b>：自上而下、逐格打掉这一排的岩石。天然岩石走破岩的累积损伤（和石锤同一个入口，打碎成碎石堆），
 * 矿石和别的方块直接采下收掉落物。每打掉一格都登记顶板巡查和渗水（玩家挖掘事件做的那两件事）。</li>
 * </ol>
 * "带徒弟"：主人亲手挖开过天然岩石或矿石（破坏方块事件）。
 */
public final class MinerJob extends Profession {
    public static final int WIDTH = 3;
    public static final int HEIGHT = 2;
    public static final int LENGTH = 16;
    private static final Predicate<ItemStack> PROP = stack -> stack.is(RockBreakModule.TIMBER_PROP_ITEM.get());

    MinerJob() {
        super("miner", 2);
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
                || state.getCollisionShape(net.minecraft.world.level.EmptyBlockGetter.INSTANCE, BlockPos.ZERO).isEmpty();
    }

    @Override
    public Task plan(SettlerEntity worker, ServerLevel level, BlockPos station) {
        Direction heading = level.getBlockState(station).getValue(FlagBlock.FACING);
        if (worker.carried(PROP.negate()) >= CARRY_LIMIT) {
            return deposit(worker, level, PROP);
        }
        for (int index = 1; index <= LENGTH; index++) {
            List<BlockPos> cells = slice(station, heading, index);
            BlockPos centre = cells.get(HEIGHT - 1); // the floor cell on the centre line
            BlockPos rubble = null;
            BlockPos rock = null;
            for (BlockPos cell : cells) {
                if (!level.isLoaded(cell)) return finish(worker, level);
                BlockState state = level.getBlockState(cell);
                if (state.is(RockBreakModule.RUBBLE.get())) {
                    if (rubble == null) rubble = cell;
                } else if (!passable(state)) {
                    if (state.getDestroySpeed(level, cell) < 0 || !state.getFluidState().isEmpty()) return finish(worker, level);
                    if (rock == null) rock = cell;
                }
            }
            if (rubble == null && rock == null && !unstable(level, cells)) continue; // this slice is done
            BlockPos stand = station.relative(heading, index - 1); // where he stands to work this slice
            if (badAir(level, stand) || badAir(level, stand.above())) {
                return finish(worker, level); // he will not go in; whatever he carries goes home
            }
            if (rubble != null) {
                BlockPos pile = rubble;
                return new Task(pile, 10 * level.getBlockState(pile).getValue(RubbleBlock.LAYERS), () -> shovel(worker, level, pile));
            }
            if (unstable(level, cells)) {
                // Timber before anything else under a bad roof: a prop on the centre line, floor to roof.
                BlockPos foot = null;
                for (int y = 0; y < HEIGHT; y++) {
                    if (level.getBlockState(centre.above(y)).isAir()) {
                        foot = centre.above(y);
                        break;
                    }
                }
                if (foot == null) return finish(worker, level); // the centre line is blocked: nothing he can do
                if (worker.carried(PROP) == 0) {
                    Task props = fetch(worker, level, PROP, HEIGHT * 2);
                    return props != null ? props : finish(worker, level);
                }
                BlockPos place = foot;
                return new Task(place, 20, () -> {
                    if (!worker.takeCarried(PROP).isEmpty()) {
                        level.setBlock(place, RockBreakModule.TIMBER_PROP.get().defaultBlockState(), 3);
                    }
                });
            }
            BlockPos face = rock;
            BlockState state = level.getBlockState(face);
            double hardness = RockHardness.of(state, level, face);
            int strikes = !breaksToRubble(state) ? 10
                    : RockDamage.actionsToBreak(RockBreak.damageAt(level, face), RockDamage.HAMMER_STRIKE, hardness);
            return new Task(face, Math.max(20, Math.min(1200, strikes * 10)), () -> dig(worker, level, face));
        }
        // 这条巷道掘完了：巷道尽头 CHAIN_REACH 格内还有一面矿旗就接着掘它（docs/021"矿工只会一条直巷"已放宽：
        // 可以拐弯、可以接力）。换旗要同样的授权判定，由指派时已经做过——这里只认同一聚落登记过的工位。
        BlockPos endOfDrive = station.relative(heading, LENGTH);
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
        return deposit(worker, level, stack -> false);
    }

    private static boolean breaksToRubble(BlockState state) {
        return RockBreak.isNaturalRock(state) && !RockBreak.isOre(state);
    }

    /** 这一排上方有没有不稳的顶板。 */
    private static boolean unstable(ServerLevel level, List<BlockPos> cells) {
        if (!RoofCollapse.enabled(level)) return false;
        for (int i = 0; i < cells.size(); i += HEIGHT) {
            BlockPos top = cells.get(i);
            if (level.getBlockState(top).isAir() && RoofCollapse.isUnstable(level, top.above())) return true;
        }
        return false;
    }

    private static void dig(SettlerEntity worker, ServerLevel level, BlockPos pos) {
        BlockState state = level.getBlockState(pos);
        if (breaksToRubble(state)) {
            for (int strike = 0; strike < 4096 && !RockBreak.damage(level, pos, RockDamage.HAMMER_STRIKE, RockBreak.Cause.HAMMER); strike++) {
                // one blow after another until it shatters into rubble
            }
        } else {
            Work.harvest(worker, level, pos);
        }
        // Ore shatters into dropped chunks: pick them up.
        for (ItemEntity item : level.getEntitiesOfClass(ItemEntity.class, new AABB(pos).inflate(1.5))) {
            worker.carry(item.getItem().copy());
            item.discard();
        }
        // What the player's block-break event does for him: watch the roof, and let the water in.
        RoofCollapse.scan(level, pos);
        MineDrainage.registerWorking(level, pos);
    }

    private static void shovel(SettlerEntity worker, ServerLevel level, BlockPos pos) {
        for (int layer = 0; layer < 8; layer++) {
            BlockState state = level.getBlockState(pos);
            if (!state.is(RockBreakModule.RUBBLE.get())) return;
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
}
