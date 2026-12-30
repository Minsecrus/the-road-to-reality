package com.trtr.lime;

import com.trtr.chem.Mixture;
import com.trtr.process.LimeRules;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

/**
 * 消化坑（docs/013 石灰）：存水、石灰膏份数和最近一次投料的时刻。陈伏不逐刻计算，
 * 取料时用"现在 − 投料时刻"判断（docs/023 惰性求值）。
 */
public class SlakingPitBlockEntity extends BlockEntity {
    public static final int CAPACITY = 16;
    public static final double WATER_CAPACITY_MOL = 4 * LimeRules.BUCKET_WATER_MOL;

    private double water;
    private int putty;
    private long slakedAt;

    public SlakingPitBlockEntity(BlockPos pos, BlockState state) {
        super(LimeModule.SLAKING_PIT_ENTITY.get(), pos, state);
    }

    public double water() {
        return water;
    }

    public int putty() {
        return putty;
    }

    public boolean addBucket() {
        if (water + LimeRules.BUCKET_WATER_MOL > WATER_CAPACITY_MOL + 1e-9) {
            return false;
        }
        water += LimeRules.BUCKET_WATER_MOL;
        setChanged();
        return true;
    }

    /**
     * 投入一份生石灰（或已经消化的熟石灰粉）。水不够或坑满返回 false。
     * 每次投料都让整坑重新开始陈伏。
     */
    public boolean addLime(Mixture lime, long now) {
        double demand = LimeRules.waterDemandMol(lime);
        if (putty >= CAPACITY || water + 1e-9 < demand || water <= 0) {
            return false;
        }
        Mixture slaked = LimeRules.slake(lime, water);
        water = slaked.amountOf(com.trtr.chem.TRTRSubstances.WATER);
        putty++;
        slakedAt = now;
        setChanged();
        return true;
    }

    /** 放回一份没陈伏够的石灰膏；坑满返回 false。 */
    public boolean addFresh(long now) {
        if (putty >= CAPACITY) {
            return false;
        }
        putty++;
        slakedAt = now;
        setChanged();
        return true;
    }

    public boolean aged(long now) {
        return putty > 0 && LimeRules.aged(slakedAt, now);
    }

    /** 取出全部石灰膏：陈伏够了是石灰膏，不够是新石灰膏。 */
    public ItemStack take(long now) {
        if (putty == 0) {
            return ItemStack.EMPTY;
        }
        ItemStack taken = new ItemStack(aged(now) ? LimeModule.LIME_PUTTY.get() : LimeModule.FRESH_LIME_PUTTY.get(), putty);
        putty = 0;
        setChanged();
        return taken;
    }

    public Component status(long now) {
        int buckets = (int) Math.floor(water / LimeRules.BUCKET_WATER_MOL * 10 + 1e-6);
        if (putty == 0) {
            return Component.translatable("message.trtr.pit_water", buckets / 10.0);
        }
        long left = LimeRules.ageingLeftTicks(slakedAt, now);
        return left == 0 ? Component.translatable("message.trtr.pit_aged", putty)
                : Component.translatable("message.trtr.pit_ageing", putty, (left + 19) / 20);
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        tag.putDouble("water", water);
        tag.putInt("putty", putty);
        tag.putLong("slaked_at", slakedAt);
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        water = tag.getDouble("water");
        putty = tag.getInt("putty");
        slakedAt = tag.getLong("slaked_at");
    }

    /** 状态变了就把外观属性对上（docs/033）；只在档位变化时写方块。 */
    @Override
    public void setChanged() {
        super.setChanged();
        com.trtr.block.Looks.refresh(this);
    }
}
