package com.trtr.block.entity;

import com.trtr.TRTRItems;
import com.trtr.chem.Heat;
import com.trtr.multiblock.FurnaceBlockEntity;
import com.trtr.process.FurnaceFuel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;

/**
 * 早期的单方块小炉（陶窑、坩埚炉、锻炉）共有的几样，炉温、燃料和内容物都在通用炉窑模型里：
 * 只烧木柴和木炭；烧木柴攒草木灰；火色文字经过 {@link com.trtr.knowledge.StatusDecorators}；
 * 迁到通用模型之前写的存档照样读得进来。
 */
public abstract class SmallFurnaceBlockEntity extends FurnaceBlockEntity {
    public static final int FUEL_CAPACITY = 16;
    /** 每 8 份木柴攒一份草木灰（docs/016 非计量物料，与石灰模块的窑相同）。 */
    public static final int FIREWOOD_PER_ASH = 8;

    protected SmallFurnaceBlockEntity(BlockEntityType<?> type, BlockPos pos, BlockState state) {
        super(type, pos, state);
    }

    /** 小炉只认木柴和木炭；煤、焦炭要更大的炉子。 */
    public static FurnaceFuel smallFuelOf(ItemStack stack) {
        if (stack.is(TRTRItems.FIREWOOD.get())) return FurnaceFuel.FIREWOOD;
        if (stack.is(Items.CHARCOAL)) return FurnaceFuel.CHARCOAL;
        return null;
    }

    public int ash() {
        return furnace.litCount(FurnaceFuel.FIREWOOD) / FIREWOOD_PER_ASH;
    }

    /** 掏出炉膛里攒下的草木灰。 */
    public ItemStack takeAsh() {
        int ash = ash();
        if (ash <= 0) {
            return ItemStack.EMPTY;
        }
        furnace.takeLit(FurnaceFuel.FIREWOOD, ash * FIREWOOD_PER_ASH);
        setChanged();
        return new ItemStack(com.trtr.lime.LimeModule.WOOD_ASH.get(), ash);
    }

    @Override
    public Component fireColorText() {
        return com.trtr.knowledge.StatusDecorators.fireText(this, temperature(), super.fireColorText());
    }

    @Override
    public void dropFuel() {
        super.dropFuel();
        drop(takeAsh());
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        if (!tag.contains("furnace")) {
            loadBeforeModel(tag);
        }
    }

    /** 旧存档：温度、两种燃料各一个数、正在烧的那份、烧过的木柴都散在最外层，点没点着只记在方块状态里。 */
    private void loadBeforeModel(CompoundTag tag) {
        FurnaceFuel burning = tag.contains("burning")
                ? FurnaceFuel.byId(tag.getString("burning").toLowerCase(java.util.Locale.ROOT)) : null;
        furnace.restore(tag.contains("temperature") ? tag.getDouble("temperature") : Heat.AMBIENT_K, burning,
                burning == null ? 0 : tag.getInt("burn_left"), getBlockState().getValue(BlockStateProperties.LIT),
                tag.getInt("blast"), 0);
        furnace.setFuel(FurnaceFuel.FIREWOOD, tag.getInt("firewood"));
        furnace.setFuel(FurnaceFuel.CHARCOAL, tag.getInt("charcoal"));
        // The old counter went up when a piece caught, the model's when it has burnt out.
        furnace.setBurnt(FurnaceFuel.FIREWOOD, tag.getInt("wood_burnt") - (burning == FurnaceFuel.FIREWOOD ? 1 : 0));
    }
}
