package com.trtr.chemworks;

import com.trtr.process.CementRules;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

/** 刚浇的混凝土只存一个时刻：什么时候浇的。 */
public class FreshConcreteBlockEntity extends BlockEntity {
    private static final long UNSET = Long.MIN_VALUE;

    private long pouredAt = UNSET;

    public FreshConcreteBlockEntity(BlockPos pos, BlockState state) {
        super(ChemWorksModule.FRESH_CONCRETE_ENTITY.get(), pos, state);
    }

    public long pouredAt() {
        if (pouredAt == UNSET && level != null) {
            pouredAt = level.getGameTime();
            setChanged();
        }
        return pouredAt;
    }

    /** 命令、测试用：当作早就浇好了这么久。 */
    public void advance(long ticks) {
        pouredAt = pouredAt() - ticks;
        setChanged();
    }

    /** 区块重新加载：离开期间也在硬化，按时间戳重排计划刻。 */
    @Override
    public void onLoad() {
        super.onLoad();
        if (level != null && !level.isClientSide()) {
            long left = CementRules.ticksLeft(pouredAt(), level.getGameTime());
            level.scheduleTick(worldPosition, getBlockState().getBlock(), (int) Math.max(1, left));
        }
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        if (pouredAt != UNSET) tag.putLong("poured_at", pouredAt);
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        pouredAt = tag.contains("poured_at") ? tag.getLong("poured_at") : UNSET;
    }
}
