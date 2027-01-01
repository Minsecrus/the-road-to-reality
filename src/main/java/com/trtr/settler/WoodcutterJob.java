package com.trtr.settler;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import com.trtr.TRTRItems;
import com.trtr.interaction.SurvivalInteractions;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import org.jetbrains.annotations.Nullable;

/**
 * 樵夫（docs/021 职业表）：林旗周围（默认 12 格）砍树、补种、劈柴。
 * 只砍长在土上、挨着树叶的原木（不拆木屋）；从离树根最远的一段砍起，不留悬空的木头；
 * 开了头的树记在工作记忆里，砍到只剩够不着树叶的树桩也会砍完；
 * 砍到树根时，阔叶树留下会发枝的树桩（{@link com.trtr.life.Woodland#coppice}），针叶树在原地补一株同种树苗（算作这棵树自己落下的）。
 * 原木就地劈开：一段 4 份木柴外加剥下的 2 根木棍，和玩家用刀剥皮再用斧劈一样。
 */
public final class WoodcutterJob extends Profession {
    private static final int TREE_LIMIT = 256;
    private static final int HEIGHT = 3;
    public static final int STICKS_PER_LOG = 2;
    private static final String FELLING = "felling";

    WoodcutterJob() {
        super("woodcutter");
    }

    @Override
    public boolean isWorkstation(ServerLevel level, BlockPos pos, BlockState state) {
        return state.is(SettlerModule.FOREST_FLAG.get());
    }

    @Override
    public int defaultRadius() {
        return 12;
    }

    @Override
    public Task plan(SettlerEntity worker, ServerLevel level, BlockPos station) {
        if (worker.carried(stack -> stack.is(ItemTags.LOGS)) > 0) {
            return new Task(worker.blockPosition(), 20, () -> split(worker));
        }
        if (worker.carriedCount() >= CARRY_LIMIT) {
            return deposit(worker, level, stack -> false);
        }
        // A tree he has started on is finished even after its stump has lost touch with the leaves.
        BlockPos felling = felling(worker);
        if (felling != null && level.isLoaded(felling) && level.getBlockState(felling).is(BlockTags.LOGS)) {
            return new Task(felling, 30, () -> chop(worker, level, felling));
        }
        worker.jobData().remove(FELLING);
        BlockPos base = Work.nearest(level, station, worker.workRadius(), HEIGHT, worker.blockPosition(),
                (pos, state) -> state.is(BlockTags.LOGS) && level.getBlockState(pos.below()).is(BlockTags.DIRT)
                        && tree(level, pos, true) != null);
        if (base == null) {
            return deposit(worker, level, stack -> false);
        }
        return new Task(base, 30, () -> chop(worker, level, base));
    }

    @Nullable
    private static BlockPos felling(SettlerEntity worker) {
        return worker.jobData().contains(FELLING) ? BlockPos.of(worker.jobData().getLong(FELLING)) : null;
    }

    /** 从树根出发连在一起的原木，按离树根由近到远；needLeaves 时周围没有树叶（不是树）返回 null。 */
    @Nullable
    public static List<BlockPos> tree(ServerLevel level, BlockPos base, boolean needLeaves) {
        List<BlockPos> logs = new ArrayList<>();
        Set<BlockPos> seen = new HashSet<>();
        ArrayDeque<BlockPos> queue = new ArrayDeque<>();
        queue.add(base);
        seen.add(base);
        boolean leaves = false;
        while (!queue.isEmpty() && logs.size() < TREE_LIMIT) {
            BlockPos pos = queue.poll();
            logs.add(pos);
            for (BlockPos next : BlockPos.betweenClosed(pos.offset(-1, 0, -1), pos.offset(1, 1, 1))) {
                if (seen.contains(next)) continue;
                BlockState state = level.getBlockState(next);
                leaves |= state.is(BlockTags.LEAVES);
                if (state.is(BlockTags.LOGS)) {
                    BlockPos found = next.immutable();
                    seen.add(found);
                    queue.add(found);
                }
            }
        }
        return leaves || !needLeaves ? logs : null;
    }

    private static void chop(SettlerEntity worker, ServerLevel level, BlockPos base) {
        boolean started = base.equals(felling(worker));
        List<BlockPos> logs = tree(level, base, !started);
        if (logs == null || !level.getBlockState(base).is(BlockTags.LOGS)) return;
        BlockPos target = logs.get(logs.size() - 1);
        if (target.equals(base)) {
            worker.jobData().remove(FELLING);
        } else {
            worker.jobData().putLong(FELLING, base.asLong());
        }
        BlockState log = level.getBlockState(target);
        Block sapling = saplingOf(log);
        Work.harvest(worker, level, target);
        // A broadleaf stump sprouts again by itself (life.Woodland); only a conifer needs a sapling.
        if (target.equals(base) && !com.trtr.life.Woodland.coppice(level, base, log) && sapling != null
                && level.getBlockState(base.below()).is(BlockTags.DIRT)) {
            level.setBlock(base, sapling.defaultBlockState(), 3);
        }
    }

    /** 这种原木对应的树苗：按名字找（oak_log、stripped_oak_wood → oak_sapling）。没有对应的不补种。 */
    @Nullable
    private static Block saplingOf(BlockState log) {
        ResourceLocation id = BuiltInRegistries.BLOCK.getKey(log.getBlock());
        String wood = id.getPath().replace("stripped_", "").replaceAll("_(log|wood|stem|hyphae)$", "");
        for (String suffix : new String[] {"_sapling", "_propagule", "_fungus"}) {
            ResourceLocation sapling = ResourceLocation.fromNamespaceAndPath(id.getNamespace(), wood + suffix);
            if (BuiltInRegistries.BLOCK.containsKey(sapling)) {
                Block block = BuiltInRegistries.BLOCK.get(sapling);
                if (block.defaultBlockState().is(BlockTags.SAPLINGS)) return block;
            }
        }
        return null;
    }

    private static void split(SettlerEntity worker) {
        ItemStack log = worker.takeCarried(stack -> stack.is(ItemTags.LOGS));
        if (log.isEmpty()) return;
        worker.carry(new ItemStack(TRTRItems.FIREWOOD.get(), SurvivalInteractions.FIREWOOD_PER_LOG));
        worker.carry(new ItemStack(Items.STICK, STICKS_PER_LOG));
    }
}
