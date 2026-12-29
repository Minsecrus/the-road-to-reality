package com.trtr.fluid;

import com.trtr.chem.Heat;
import com.trtr.chem.Mixture;
import com.trtr.component.MixtureNbt;
import com.trtr.process.GasRules;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

/** 烟道里沉下来的东西。 */
public class FlueBlockEntity extends BlockEntity {
    private Mixture deposit = Mixture.empty(Heat.AMBIENT_K);

    public FlueBlockEntity(BlockPos pos, BlockState state) {
        super(FluidModule.FLUE_ENTITY.get(), pos, state);
    }

    public Mixture deposit() {
        return deposit;
    }

    /** 烟气经过：截下 25% 的粉尘和升华物，返回剩下的烟气。 */
    public Mixture pass(Mixture smoke) {
        Mixture rest = smoke;
        for (var entry : smoke.asMap().entrySet()) {
            if (GasRules.isFume(entry.getKey())) {
                double caught = entry.getValue() * GasRules.FLUE_CAPTURE;
                deposit = deposit.plus(entry.getKey(), caught);
                rest = rest.plus(entry.getKey(), -caught);
            }
        }
        setChanged();
        return rest;
    }

    public ItemStack sweep() {
        if (deposit.isEmpty()) {
            return ItemStack.EMPTY;
        }
        ItemStack dust = FluidItems.crystals(deposit);
        deposit = Mixture.empty(Heat.AMBIENT_K);
        setChanged();
        return dust;
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        tag.put("deposit", MixtureNbt.write(deposit));
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        deposit = MixtureNbt.read(tag.getCompound("deposit"));
    }
}
