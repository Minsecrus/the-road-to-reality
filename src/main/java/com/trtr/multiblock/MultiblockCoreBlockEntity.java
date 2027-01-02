package com.trtr.multiblock;

import java.util.ArrayList;
import java.util.List;

import com.trtr.multiblock.MasonryScan.Pos;
import com.trtr.process.FurnaceParams;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;

/**
 * 自由砌筑设备的核心部件（docs/018、023、025）：扫描器 + 通用炉窑模型。
 * 子类给出扫描选项和由扫描结果导出的参数；本类负责缓存、失效监听、结构无效时停炉、炉衬耗尽时崩一块壁。
 *
 * 扫描结果缓存到结构包围盒内有方块更新为止（{@link StructureWatch}）；另外每 {@link #RESCAN_STEPS}
 * 步无条件重扫一次，兜住不发邻居更新的改动。
 */
public abstract class MultiblockCoreBlockEntity extends FurnaceBlockEntity implements com.trtr.upkeep.Serviced {
    public static final int RESCAN_STEPS = 60;

    private MasonryScan scan;
    private FurnaceParams cachedParams;
    private boolean dirty = true;
    private int stepsSinceScan;
    private final List<BlockPos> dampers = new ArrayList<>();

    protected MultiblockCoreBlockEntity(BlockEntityType<?> type, BlockPos pos, BlockState state) {
        super(type, pos, state);
    }

    /** 尺寸上限、是否允许敞口、最低壁材等级、是否必须砂浆。 */
    protected abstract MasonryScanner.Options scanOptions();

    /** 在几何参数的基础上补上设备自己的部分（鼓风、气氛、反应表、容量）。只在重扫后调用一次。 */
    protected abstract FurnaceParams paramsFor(MasonryScan scan, FurnaceParams.Builder fromGeometry);

    /** 结构无效时用的参数：炉子只会冷却。 */
    protected FurnaceParams idleParams() {
        return FurnaceParams.builder().build();
    }

    /** 内膛的候选起点，默认是核心六面相邻的格子，上方优先。 */
    protected List<BlockPos> seeds() {
        List<BlockPos> seeds = new ArrayList<>();
        seeds.add(worldPosition.above());
        for (Direction side : Direction.Plane.HORIZONTAL) {
            seeds.add(worldPosition.relative(side));
        }
        seeds.add(worldPosition.below());
        return seeds;
    }

    /** 重扫之后的回调（内膛变小时吐出装不下的物品等）。 */
    protected void onRescan(MasonryScan scan) {}

    /** 当前扫描结果；脏了就重扫。客户端或未放入世界时返回 null。 */
    public MasonryScan scan() {
        if (level == null || level.isClientSide()) {
            return scan;
        }
        if (scan == null || dirty) {
            List<Pos> seeds = seeds().stream().map(pos -> new Pos(pos.getX(), pos.getY(), pos.getZ())).toList();
            scan = MasonryScanner.scan(new LevelCellLookup(level, worldPosition), seeds, scanOptions());
            cachedParams = scan.valid() ? paramsFor(scan, FurnaceParams.masonry(scan)) : idleParams();
            dirty = false;
            stepsSinceScan = 0;
            StructureWatch.track(this);
            dampers.clear();
            for (Pos wall : scan.walls()) {
                BlockPos pos = new BlockPos(wall.x(), wall.y(), wall.z());
                if (level.getBlockState(pos).getBlock() instanceof com.trtr.furnacegear.DamperBlock) dampers.add(pos);
            }
            onRescan(scan);
        }
        return scan;
    }

    /** 烟从内膛最高的那一格上头出去：敞着的窑口，或者拱顶上砌的烟囱。 */
    @Override
    protected BlockPos flueAt() {
        MasonryScan current = scan();
        Pos top = null;
        if (current != null && current.valid()) {
            for (Pos cell : current.interior()) {
                if (top == null || cell.y() > top.y() || cell.y() == top.y()
                        && level.getBlockState(new BlockPos(cell.x(), cell.y() + 2, cell.z())).is(com.trtr.fluid.Atmosphere.CHIMNEY)) top = cell;
            }
        }
        return top == null ? worldPosition : new BlockPos(top.x(), top.y() + 1, top.z());
    }

    /** 自由砌筑的炉子，风门砌在炉壁上。 */
    @Override
    public double air() {
        scan();
        double air = Double.NaN;
        for (BlockPos damper : dampers) air = narrower(air, damper);
        return Double.isNaN(air) ? 1 : air;
    }

    /** 没砌好时参数是空的，看不出收不收风：先当作收，风送不进去时炉况会说哪里没砌好。 */
    @Override
    public boolean takesBlast() {
        return !structureValid() || super.takesBlast();
    }

    public boolean structureValid() {
        MasonryScan current = scan();
        return current != null && current.valid();
    }

    public void markStructureDirty() {
        dirty = true;
    }

    boolean watches(BlockPos pos) {
        return scan == null || scan.watches(pos.getX(), pos.getY(), pos.getZ());
    }

    @Override
    public FurnaceParams params() {
        scan();
        return cachedParams == null ? idleParams() : cachedParams;
    }

    @Override
    protected boolean canRun() {
        return structureValid();
    }

    @Override
    public void stepSecond() {
        if (++stepsSinceScan >= RESCAN_STEPS) {
            dirty = true;
        }
        super.stepSecond();
        if (level instanceof net.minecraft.server.level.ServerLevel server && scan() != null) {
            com.trtr.integration.MachineHazards.hotShaft(server, scan(), temperature());
        }
        if (structureValid() && furnace.liningFailed(params())) {
            breach();
        }
    }

    /** 炉衬耗尽：最不耐热的一块壁碎裂，炉料洒出（docs/013 炉体耐温）。 */
    protected void breach() {
        if (level == null || scan == null) {
            return;
        }
        BlockPos weakest = null;
        double rating = Double.POSITIVE_INFINITY;
        for (Pos wall : scan.walls()) {
            BlockPos pos = new BlockPos(wall.x(), wall.y(), wall.z());
            if (pos.equals(worldPosition) || dampers.contains(pos)) continue;
            RefractoryTier tier = MasonryTags.tierOf(level.getBlockState(pos));
            double value = tier == null ? 0 : tier.ratingK();
            if (value < rating) {
                rating = value;
                weakest = pos;
            }
        }
        furnace.reline();
        if (weakest != null) {
            level.destroyBlock(weakest, false);
        }
        spill();
        markStructureDirty();
        setChanged();
    }

    // ---- 补内衬（{@link Relining}）

    /** 内衬吃掉这么多，就该趁停炉补上。 */
    private static final double THIN = 0.5;
    /** 凉到这个温度人才待得住。 */
    private static final double COOL_K = 330;
    /** 一摩尔砖多少克：硅石、白云石、铝硅砖都在六十上下。 */
    private static final double BRICK_G_PER_MOL = 60;

    static boolean isBrick(net.minecraft.world.item.ItemStack stack) {
        return stack.getItem() instanceof net.minecraft.world.item.BlockItem block && MasonryTags.tierOf(block.getBlock().defaultBlockState()) != null;
    }

    boolean liningWorn() {
        return structureValid() && furnace.liningLeft(params()) <= THIN;
    }

    /** 补得上的砖：耐温不比墙上最差的低，酸碱和这座炉子的内衬一样。 */
    private boolean suits(net.minecraft.world.item.ItemStack stack) {
        if (!isBrick(stack) || !structureValid()) return false;
        Cell brick = MasonryTags.cellOf(((net.minecraft.world.item.BlockItem) stack.getItem()).getBlock().defaultBlockState());
        return brick.ratingK() >= scan().minRatingK() && brick.lining() == scan().lining();
    }

    /** 人进得去：熄了、凉了、空了。 */
    private boolean enterable() {
        return !furnace.isLit() && temperature() <= COOL_K && furnace.contents().isEmpty();
    }

    /** 拿这叠砖把内衬补厚，用掉几块算几块。补不了返回原因（语言键后缀）。 */
    @org.jetbrains.annotations.Nullable
    String reline(net.minecraft.world.item.ItemStack bricks, net.minecraft.world.entity.player.Player player) {
        if (!suits(bricks)) return "wrong_brick";
        if (!enterable()) return "not_empty";
        double each = com.trtr.component.Weights.kgEach(bricks) * 1000 / BRICK_G_PER_MOL;
        int used = (int) Math.clamp(Math.ceil(furnace.liningWear() / each), 1, bricks.getCount());
        furnace.reline(Math.max(0, furnace.liningWear() - used * each));
        bricks.consume(used, player);
        setChanged();
        return null;
    }

    /** 内衬吃薄了，停炉的时候补。 */
    @Override
    @org.jetbrains.annotations.Nullable
    public com.trtr.upkeep.Fault due() {
        if (level == null || !liningWorn()) return null;
        net.minecraft.world.item.ItemStack sample = null;
        for (Pos wall : scan.walls()) {
            net.minecraft.world.item.ItemStack brick = new net.minecraft.world.item.ItemStack(level.getBlockState(new BlockPos(wall.x(), wall.y(), wall.z())).getBlock());
            if (suits(brick)) sample = brick;
        }
        if (sample == null) return null;
        double left = furnace.liningLeft(params());
        int count = (int) Math.clamp(Math.ceil(furnace.liningWear() * BRICK_G_PER_MOL / 1000 / com.trtr.component.Weights.kgEach(sample)), 1, sample.getMaxStackSize());
        return com.trtr.upkeep.Fault.of(this, "lining", "line", left < 0.2 ? com.trtr.upkeep.Fault.Urgency.BAD : com.trtr.upkeep.Fault.Urgency.SOON,
                enterable() ? com.trtr.upkeep.Fault.First.NOTHING : com.trtr.upkeep.Fault.First.DRAIN, 1000,
                List.of(new com.trtr.upkeep.Fault.Spare(this::suits, sample, count)), who -> who.click(worldPosition, this::suits));
    }

    /** 炉料洒出：子类把内容物变成掉落物。 */
    protected abstract void spill();

    /** 结构状况的一行文字：失败原因，或内膛尺寸与壁材。 */
    public Component structureStatus() {
        MasonryScan current = scan();
        if (current == null) {
            return Component.empty();
        }
        if (!current.valid()) {
            return Component.translatable("message.trtr.masonry." + current.failure().key());
        }
        return Component.translatable("message.trtr.masonry.ok", current.volume(), current.height(),
                (int) current.minRatingK(),
                Component.translatable(current.mortared() ? "message.trtr.masonry.mortared" : "message.trtr.masonry.dry"),
                (int) Math.round(furnace.liningLeft(params()) * 100));
    }

    @Override
    public void setRemoved() {
        StructureWatch.untrack(this);
        super.setRemoved();
    }
}
