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

    public FirewoodStackBlockEntity(BlockPos pos, BlockState state) {
        super(TRTRBlockEntities.FIREWOOD_STACK.get(), pos, state);
    }

    /** 烧一步，返回是否已烧满。 */
    public boolean burn(int openFaces) {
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
        tag.putBoolean("jar", jar);
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        if (tag.contains("heap")) {
            heap = MixtureNbt.read(tag.getCompound("heap"));
        }
        steps = tag.getInt("steps");
        jar = tag.getBoolean("jar");
    }
}
