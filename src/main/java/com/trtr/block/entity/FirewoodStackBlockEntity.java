package com.trtr.block.entity;

import com.trtr.TRTRBlockEntities;
import com.trtr.chem.Mixture;
import com.trtr.component.MixtureNbt;
import com.trtr.process.CharcoalHeap;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

/** 闷烧中的柴堆：保存剩余木材与炭、已烧步数。规则在 process.CharcoalHeap。 */
public class FirewoodStackBlockEntity extends BlockEntity {
    private Mixture heap = CharcoalHeap.fresh();
    private int steps;
    /** 湿柴里还没赶走的水，kg。 */
    private double waterKg;

    public void wet(double kilograms) {
        waterKg = kilograms;
        setChanged();
    }

    public FirewoodStackBlockEntity(BlockPos pos, BlockState state) {
        super(TRTRBlockEntities.FIREWOOD_STACK.get(), pos, state);
    }

    /** 烧一步，返回是否已烧满。 */
    public boolean burn(int openFaces) {
        if (waterKg > 1e-9) { // white steam first; the wood that drives it off is lost to the charcoal
            double gone = Math.min(waterKg, CharcoalHeap.DRIED_PER_STEP_KG);
            waterKg -= gone;
            heap = CharcoalHeap.driedOut(heap, gone);
            setChanged();
            return false;
        }
        heap = CharcoalHeap.burnStep(heap, openFaces);
        steps++;
        setChanged();
        return steps >= CharcoalHeap.STEPS;
    }

    @Override
    public void setChanged() {
        super.setChanged();
        com.trtr.block.Looks.refresh(this);
    }

    public int finish() {
        return CharcoalHeap.charcoalPieces(CharcoalHeap.finish(heap));
    }

    private boolean jar;

    /** 柴堆边上埋着接焦油的陶罐。 */
    public boolean hasJar() {
        return jar;
    }

    public void setJar(boolean jar) {
        this.jar = jar;
        setChanged();
    }

    public int steps() {
        return steps;
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        tag.put("heap", MixtureNbt.write(heap));
        tag.putInt("steps", steps);
        if (waterKg > 0) tag.putDouble("water", waterKg);
        tag.putBoolean("jar", jar);
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        if (tag.contains("heap")) {
            heap = MixtureNbt.read(tag.getCompound("heap"));
        }
        steps = tag.getInt("steps");
        waterKg = tag.getDouble("water");
        jar = tag.getBoolean("jar");
    }
}
