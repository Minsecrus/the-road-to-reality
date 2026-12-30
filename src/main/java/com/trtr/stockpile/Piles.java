package com.trtr.stockpile;

import com.trtr.process.StockpileRules;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.capabilities.Capabilities;
import org.jetbrains.annotations.Nullable;

/** 散料在世界里怎么走：往一处倒、往下落、往矮的一侧淌。料只在格子之间搬，不会没了。 */
public final class Piles {
    /** 塌落一步隔几刻。 */
    static final int STEP_TICKS = 3;
    private static final int MAX_FALL = 64;

    public static boolean isBulk(ItemStack stack) {
        return !stack.isEmpty() && stack.is(StockpileModule.BULK);
    }

    @Nullable
    public static PileBlockEntity at(ServerLevel level, BlockPos pos) {
        return level.isLoaded(pos) && level.getBlockEntity(pos) instanceof PileBlockEntity pile ? pile : null;
    }

    /** 料能占的格子：空气、草、雪、水。 */
    private static boolean open(ServerLevel level, BlockPos pos) {
        if (!level.isLoaded(pos) || level.isOutsideBuildHeight(pos)) return false;
        BlockState state = level.getBlockState(pos);
        return state.canBeReplaced() && !state.is(StockpileModule.BULK_PILE.get()) && !state.getFluidState().is(FluidTags.LAVA)
                && !state.is(BlockTags.PORTALS);
    }

    /** 托得住料的：有碰撞箱的都算（漏斗上面也能堆）。火把、铁轨托不住。 */
    private static boolean bears(ServerLevel level, BlockPos pos) {
        return !level.getBlockState(pos).getCollisionShape(level, pos).isEmpty();
    }

    static int room(ServerLevel level, BlockPos spot) {
        PileBlockEntity pile = at(level, spot);
        return pile == null ? StockpileRules.CAPACITY : pile.room();
    }

    /** 从空的一格往下，停在哪一格；没有托的地方返回 null。 */
    @Nullable
    private static BlockPos land(ServerLevel level, BlockPos from) {
        BlockPos pos = from;
        for (int fallen = 0; fallen < MAX_FALL; fallen++) {
            BlockPos below = pos.below();
            PileBlockEntity pile = at(level, below);
            if (pile != null) return pile.room() > 0 ? below : pos;
            if (!open(level, below)) return bears(level, below) ? pos : null;
            pos = below;
        }
        return null;
    }

    /** 往 pos 倒料，下一把落在哪一格：这格满了堆到上面，上面顶着东西（漏斗）就漫到最矮的邻格。没有地方返回 null。 */
    @Nullable
    static BlockPos spot(ServerLevel level, BlockPos pos) {
        PileBlockEntity pile = at(level, pos);
        if (pile == null) return open(level, pos) ? land(level, pos) : null;
        BlockPos cell = pos;
        while (pile != null) {
            if (pile.room() > 0) return cell;
            cell = cell.above();
            pile = at(level, cell);
        }
        if (open(level, cell)) return cell;
        BlockPos best = null;
        double lowest = Double.MAX_VALUE;
        for (Direction side : Direction.Plane.HORIZONTAL) {
            BlockPos next = cell.below().relative(side);
            PileBlockEntity other = at(level, next);
            BlockPos rest = other != null ? other.room() > 0 ? next : null : open(level, next) ? land(level, next) : null;
            if (rest == null) continue;
            double height = rest.getY() + 1 - (double) room(level, rest) / StockpileRules.CAPACITY;
            if (height < lowest) {
                lowest = height;
                best = rest;
            }
        }
        return best;
    }

    /** 把至多 amount 件放进这一格（没有堆就起一堆），返回放下的件数。 */
    static int put(ServerLevel level, BlockPos spot, ItemStack stack, int amount) {
        PileBlockEntity pile = at(level, spot);
        if (pile == null) pile = start(level, spot);
        return pile == null ? 0 : pile.add(stack, amount);
    }

    @Nullable
    private static PileBlockEntity start(ServerLevel level, BlockPos spot) {
        level.setBlock(spot, StockpileModule.BULK_PILE.get().defaultBlockState(), Block.UPDATE_ALL);
        return at(level, spot);
    }

    /** 往一格里倒，收多少从 stack 里扣多少。返回倒下的件数。 */
    public static int pour(ServerLevel level, BlockPos pos, ItemStack stack) {
        int poured = 0;
        while (isBulk(stack)) {
            BlockPos spot = spot(level, pos);
            int put = spot == null ? 0 : put(level, spot, stack, stack.getCount());
            if (put <= 0) break;
            stack.shrink(put);
            poured += put;
        }
        return poured;
    }

    /**
     * 皮带、溜槽、给料机把料抛在空处：下面是平地或料堆就倒成堆，返回 true（整份都倒下了）。
     * 下面是水、容器或别的机器时不管，仍按掉落物抛出。
     */
    public static boolean tip(ServerLevel level, BlockPos pos, ItemStack stack) {
        if (!isBulk(stack)) return false;
        BlockPos spot = spot(level, pos);
        if (spot == null || room(level, spot) < stack.getCount()) return false;
        if (at(level, spot) == null) {
            BlockPos floor = spot.below();
            if (!level.getFluidState(spot).isEmpty() || at(level, floor) == null
                    && (!level.getBlockState(floor).isFaceSturdy(level, floor, Direction.UP)
                            || level.getCapability(Capabilities.ItemHandler.BLOCK, floor, Direction.UP) != null)) {
                return false;
            }
        }
        return put(level, spot, stack, stack.getCount()) == stack.getCount();
    }

    // ---- 塌落

    static void stir(ServerLevel level, BlockPos pos) {
        if (level.isLoaded(pos) && level.getBlockState(pos).is(StockpileModule.BULK_PILE.get())) {
            level.scheduleTick(pos, StockpileModule.BULK_PILE.get(), STEP_TICKS);
        }
    }

    /** 走一步：先落，再往下面没满的一格里漏，最后往最矮的邻格淌一层。 */
    static void settle(ServerLevel level, BlockPos pos) {
        PileBlockEntity pile = at(level, pos);
        if (pile == null || pile.count() <= 0) return;
        BlockPos below = pos.below();
        if (open(level, below)) {
            PileBlockEntity lower = start(level, below);
            if (lower != null) pile.handOver(lower);
            return;
        }
        PileBlockEntity lower = at(level, below);
        if (lower != null && lower.room() > 0) {
            pile.moveTo(lower, lower.room(), false);
            return;
        }
        if (at(level, pos.above()) != null) return;
        BlockPos lowest = null;
        int most = StockpileRules.REPOSE;
        int turn = level.random.nextInt(4);
        for (int i = 0; i < 4; i++) {
            BlockPos next = pos.relative(Direction.from2DDataValue(turn + i & 3));
            PileBlockEntity other = at(level, next);
            BlockPos rest = other != null ? next : open(level, next) ? land(level, next) : null;
            if (rest == null) continue;
            int drop = pile.count() + (pos.getY() - rest.getY() - 1) * StockpileRules.CAPACITY + room(level, rest);
            // 立在实地上的一格，旁边再深也留得住半格高的一堆；压在别的料上面的一直淌到坡缓为止
            if (lower == null) drop = Math.min(drop, pile.count());
            if (drop > most) {
                most = drop;
                lowest = rest;
            }
        }
        if (lowest == null) return;
        PileBlockEntity target = at(level, lowest);
        if (target == null) target = start(level, lowest);
        if (target != null) pile.moveTo(target, StockpileRules.PER_LAYER, true);
        stir(level, pos);
    }

    private Piles() {}
}
