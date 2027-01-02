package com.trtr.ironworks;

import com.trtr.chem.Heat;
import com.trtr.process.BlastFurnaceRules;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

/**
 * 蓄热室（docs/014 热风炉）：一肚子格子砖。两座挨着活塞鼓风机放：一座烧炉顶煤气把砖烧热，另一座让冷风穿过去，
 * 轮流换。它自己不做事，温度由鼓风机每秒结算。平炉也用它预热空气。
 */
public class HotBlastStoveBlockEntity extends BlockEntity implements Device, com.trtr.measure.Heated, com.trtr.heat.Away.Cools {
    private double temperature = Heat.AMBIENT_K;

    public HotBlastStoveBlockEntity(BlockPos pos, BlockState state) {
        super(IronworksModule.HOT_BLAST_STOVE_ENTITY.get(), pos, state);
    }

    public double temperature() {
        return temperature;
    }

    public void setTemperature(double kelvin) {
        temperature = Math.max(Heat.AMBIENT_K, kelvin);
        setChanged();
        if (level != null) {
            DeviceBlock.setLit(level, worldPosition, temperature >= 600);
        }
    }

    @Override
    public boolean wants(ItemStack held) {
        return false;
    }

    @Override
    public void use(Player player, InteractionHand hand, ItemStack held) {
    }

    @Override
    public void useEmpty(Player player) {
        player.displayClientMessage(Component.translatable("message.trtr.hot_blast_stove", com.trtr.knowledge.Senses.heat(this, temperature)), true);
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        tag.putDouble("temperature", temperature);
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        temperature = tag.contains("temperature") ? tag.getDouble("temperature") : Heat.AMBIENT_K;
    }

    @Override
    public double heldK() {
        return temperature;
    }

    @Override
    public void holdK(double kelvin) {
        setTemperature(kelvin);
    }

    @Override
    public double keptEachSecond() {
        return BlastFurnaceRules.STOVE_KEPT;
    }

    /** 测点：温度。 */
    @Override
    public double measuredK() {
        return temperature;
    }
}
