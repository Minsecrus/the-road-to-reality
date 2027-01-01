package com.trtr.power;

import com.trtr.process.MechanicalPower;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.FluidState;

/**
 * 链泵（docs/018 负载）：每 8 格扬程 200 W，满速每秒 100 mB。
 * 从泵的正下方往下找水面（中间只能是空气、链条之类不挡路的东西），攒够一桶（1000 mB）
 * 就把那一格水源搬到泵的出水口（FACING 一侧）。流体系统落地前，水以整格为单位搬运。
 */
public class ChainPumpBlockEntity extends MechanicalBlockEntity {
    public static final int MAX_DEPTH = 64;
    public static final int BUCKET_MB = 1000;

    private double collected;

    public ChainPumpBlockEntity(BlockPos pos, BlockState state) {
        super(PowerModule.CHAIN_PUMP_ENTITY.get(), pos, state);
    }

    @Override
    public boolean connects(net.minecraft.core.Direction side, MechanicalBlockEntity other) {
        return super.connects(side, other) && !other.isReciprocating();
    }

    /** 下方最近的水源格；被挡住或太深返回 null。 */
    public BlockPos intake() {
        if (level == null) return null;
        BlockPos.MutableBlockPos cursor = worldPosition.mutable();
        for (int depth = 1; depth <= MAX_DEPTH; depth++) {
            cursor.move(0, -1, 0);
            if (!level.isLoaded(cursor)) return null;
            FluidState fluid = level.getFluidState(cursor);
            if (fluid.is(FluidTags.WATER)) {
                return fluid.isSource() ? cursor.immutable() : null;
            }
            if (!level.getBlockState(cursor).getCollisionShape(level, cursor).isEmpty()) return null;
        }
        return null;
    }

    /** 扬程：泵到水面的格数。 */
    public int head() {
        BlockPos intake = intake();
        return intake == null ? 0 : worldPosition.getY() - intake.getY();
    }

    private BlockPos outlet() {
        return worldPosition.relative(getBlockState().getValue(MachineBlock.FACING));
    }

    private boolean outletFree() {
        BlockPos outlet = outlet();
        if (!level.isLoaded(outlet)) return false;
        BlockState state = level.getBlockState(outlet);
        return !level.getFluidState(outlet).isSource() && (state.isAir() || state.canBeReplaced());
    }

    /** 链轮慢慢转，快了水都甩在半路。 */
    @Override
    public double ratedSpeed() {
        return com.trtr.process.Shafting.MILL;
    }

    @Override
    public double demandWatts() {
        return level != null && outletFree() && !frozen() ? MechanicalPower.pump(head()) : 0;
    }

    /** 活塞和缸、叶轮和壳之间的缝跟着轴瓦一起松。 */
    @Override
    protected boolean leaks() {
        return true;
    }

    @Override
    protected void work(double ratio) {
        if (ratio <= 0) return;
        BlockPos intake = intake();
        if (intake == null || !outletFree() || freezeTest.test(level, intake)) return;
        collected += MechanicalPower.PUMP_MB_PER_SECOND * ratio;
        if (collected >= BUCKET_MB) {
            collected -= BUCKET_MB;
            level.setBlock(intake, Blocks.AIR.defaultBlockState(), 3);
            level.setBlock(outlet(), Blocks.WATER.defaultBlockState(), 3);
            level.playSound(null, worldPosition, SoundEvents.BUCKET_EMPTY, SoundSource.BLOCKS, 0.6F, 1.0F);
        }
        setChanged();
    }

    @Override
    public void useEmpty(Player player) {
        int head = head();
        player.displayClientMessage(head == 0 ? Component.translatable("message.trtr.pump_no_water")
                : Component.translatable("message.trtr.pump_status", head, watts(MechanicalPower.pump(head)), status()), true);
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        tag.putDouble("collected", collected);
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        collected = tag.getDouble("collected");
    }

    // —— 气候接缝（compat-world）：默认不封冻，季节模组接入时由 com.trtr.compat 换掉 ——

    private static volatile java.util.function.BiPredicate<net.minecraft.world.level.Level, BlockPos> freezeTest =
            (level, pos) -> false;

    /** 扩展点：进水口那一格水是否封冻（默认：从不）。封冻时链泵不耗功也不提水。 */
    public static void setFreezeTest(java.util.function.BiPredicate<net.minecraft.world.level.Level, BlockPos> test) {
        freezeTest = java.util.Objects.requireNonNull(test);
    }

    /** 进水口是否封冻；没有进水口返回 false。 */
    public boolean frozen() {
        BlockPos intake = intake();
        return intake != null && freezeTest.test(level, intake);
    }
}
