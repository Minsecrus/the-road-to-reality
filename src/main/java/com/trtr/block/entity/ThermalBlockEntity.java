package com.trtr.block.entity;

import com.trtr.TRTRItems;
import com.trtr.chem.Heat;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.Containers;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;

/**
 * 炉窑基类（docs/018、023）：温度、燃料层、每秒一步。子类给出目标温度并处理内容物。
 * 木炭先烧，烧完再烧木柴。
 */
public abstract class ThermalBlockEntity extends BlockEntity {
    public static final int FUEL_CAPACITY = 16;
    public static final int STEP_TICKS = 20;

    protected double temperature = Heat.AMBIENT_K;
    protected int firewood;
    protected int charcoal;
    protected Heat.Fuel burning;
    protected int burnLeft;

    protected ThermalBlockEntity(BlockEntityType<?> type, BlockPos pos, BlockState state) {
        super(type, pos, state);
    }

    public static <T extends ThermalBlockEntity> void serverTick(Level level, BlockPos pos, BlockState state, T entity) {
        // Stagger furnaces so they do not all step on the same tick.
        if (Math.floorMod(level.getGameTime() + pos.hashCode(), STEP_TICKS) == 0) {
            com.trtr.integration.ReactionWatch.step(entity, entity::stepSecond);
            com.trtr.block.FireGlow.refresh(level, entity, entity.temperature());
        }
    }

    public static Heat.Fuel fuelOf(ItemStack stack) {
        if (stack.is(TRTRItems.FIREWOOD.get())) return Heat.Fuel.FIREWOOD;
        if (stack.is(Items.CHARCOAL)) return Heat.Fuel.CHARCOAL;
        return null;
    }

    public boolean isLit() {
        return getBlockState().getValue(BlockStateProperties.LIT);
    }

    public double temperature() {
        return temperature;
    }

    public int fuelCount() {
        return firewood + charcoal;
    }

    public boolean addFuel(Heat.Fuel fuel) {
        if (fuelCount() >= FUEL_CAPACITY) {
            return false;
        }
        if (fuel == Heat.Fuel.CHARCOAL) charcoal++; else firewood++;
        setChanged();
        return true;
    }

    /** 点火；没有燃料时点不着。 */
    public boolean ignite() {
        if (isLit() || (fuelCount() == 0 && burning == null)) {
            return false;
        }
        setLit(true);
        return true;
    }

    private void setLit(boolean lit) {
        if (level != null && getBlockState().getValue(BlockStateProperties.LIT) != lit) {
            level.setBlock(worldPosition, getBlockState().setValue(BlockStateProperties.LIT, lit), 3);
        }
    }

    /** 目标温度；burning 为 null 表示此刻没有火。 */
    protected abstract double targetTemperature(Heat.Fuel burning);

    /** 温度更新之后处理内容物。 */
    protected abstract void process();

    /** 一步 = 一秒。测试直接调用它，不必等真实时间。 */
    public void stepSecond() {
        if (isLit()) {
            if (burning == null) {
                if (charcoal > 0) {
                    charcoal--;
                    burning = Heat.Fuel.CHARCOAL;
                } else if (firewood > 0) {
                    firewood--;
                    woodBurnt++;
                    burning = Heat.Fuel.FIREWOOD;
                }
                burnLeft = burning == null ? 0 : burning.burnSeconds();
            }
            if (burning == null) {
                setLit(false);
            }
        }
        temperature = Heat.step(temperature, targetTemperature(isLit() ? burning : null));
        if (burning != null && --burnLeft <= 0) {
            burning = null;
        }
        process();
        setChanged();
    }

    /** 烧过的木柴份数；每 8 份攒一份草木灰（docs/016 非计量物料，与石灰模块的窑相同）。 */
    private int woodBurnt;
    public static final int FIREWOOD_PER_ASH = 8;

    public int ash() {
        return woodBurnt / FIREWOOD_PER_ASH;
    }

    /** 掏出炉膛里攒下的草木灰。 */
    public ItemStack takeAsh() {
        int ash = ash();
        if (ash <= 0) {
            return ItemStack.EMPTY;
        }
        woodBurnt -= ash * FIREWOOD_PER_ASH;
        setChanged();
        return new ItemStack(com.trtr.lime.LimeModule.WOOD_ASH.get(), ash);
    }

    public Component fireColorText() {
        return com.trtr.knowledge.StatusDecorators.fireText(this, temperature,
                Component.translatable("fire.trtr." + Heat.FireColor.of(temperature).key()));
    }

    public void dropFuel() {
        if (level == null) return;
        drop(new ItemStack(Items.CHARCOAL, charcoal));
        drop(new ItemStack(TRTRItems.FIREWOOD.get(), firewood));
        drop(takeAsh());
        charcoal = 0;
        firewood = 0;
    }

    protected void drop(ItemStack stack) {
        if (level != null && !stack.isEmpty()) {
            Containers.dropItemStack(level, worldPosition.getX(), worldPosition.getY(), worldPosition.getZ(), stack);
        }
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        tag.putDouble("temperature", temperature);
        tag.putInt("firewood", firewood);
        tag.putInt("charcoal", charcoal);
        tag.putInt("burn_left", burnLeft);
        tag.putInt("wood_burnt", woodBurnt);
        if (burning != null) {
            tag.putString("burning", burning.name());
        }
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        temperature = tag.contains("temperature") ? tag.getDouble("temperature") : Heat.AMBIENT_K;
        firewood = tag.getInt("firewood");
        charcoal = tag.getInt("charcoal");
        burnLeft = tag.getInt("burn_left");
        woodBurnt = tag.getInt("wood_burnt");
        burning = null;
        if (tag.contains("burning")) {
            try {
                burning = Heat.Fuel.valueOf(tag.getString("burning"));
            } catch (IllegalArgumentException ignored) {
                // Unknown fuel from a newer version: treat as burnt out.
            }
        }
    }
}
