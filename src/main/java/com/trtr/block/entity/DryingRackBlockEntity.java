package com.trtr.block.entity;

import com.trtr.TRTRBlockEntities;
import com.trtr.process.ClayBody;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import org.jetbrains.annotations.Nullable;

/** 晾架上晾砖坯时记下这一板砖的泥料（{@link ClayBody}）；晾皮和晾柴时为空。无每刻更新。 */
public class DryingRackBlockEntity extends BlockEntity {
    @Nullable
    private ClayBody brickBody;

    public DryingRackBlockEntity(BlockPos pos, BlockState state) {
        super(TRTRBlockEntities.DRYING_RACK.get(), pos, state);
    }

    public ClayBody brickBody() {
        return brickBody == null ? ClayBody.USUAL : brickBody;
    }

    public void setBrickBody(@Nullable ClayBody body) {
        this.brickBody = body;
        setChanged();
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        if (brickBody != null) {
            tag.putString("clay", brickBody.clay().key());
            tag.putString("temper", brickBody.kind().key());
            tag.putInt("temper_pct", brickBody.temper());
            tag.putString("wall", brickBody.wall().key());
        }
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        brickBody = tag.contains("clay") ? new ClayBody(
                ClayBody.Clay.valueOf(tag.getString("clay").toUpperCase(java.util.Locale.ROOT)),
                ClayBody.Temper.valueOf(tag.getString("temper").toUpperCase(java.util.Locale.ROOT)),
                tag.getInt("temper_pct"),
                ClayBody.Wall.valueOf(tag.getString("wall").toUpperCase(java.util.Locale.ROOT))) : null;
    }
}
