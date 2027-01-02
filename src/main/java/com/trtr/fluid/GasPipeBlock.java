package com.trtr.fluid;

import com.trtr.TRTR;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

/** 气管（docs/018「气体」）。接气管、烟道、竖直方向的烟囱、储气柜、容器，以及收气或放气的设备。 */
public class GasPipeBlock extends ConnectedBlock implements net.minecraft.world.level.block.EntityBlock {
    /** 会往旁边的气管放气的设备（不实现 {@link GasReceiver} 的）：气管朝它们伸出一段。 */
    public static final TagKey<Block> OUTLETS = TagKey.create(Registries.BLOCK,
            ResourceLocation.fromNamespaceAndPath(TRTR.MODID, "gas_outlets"));

    public GasPipeBlock(Properties properties) {
        super(properties, box(5, 5, 5, 11, 11, 11), side -> arm(side, 2.5));
    }

    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new com.trtr.steel.ThreadedBlockEntity(pos, state);
    }

    @Override
    protected boolean connects(LevelAccessor level, BlockPos neighbourPos, BlockState neighbour, Direction side) {
        if (neighbour.is(Atmosphere.CHIMNEY)) {
            return side.getAxis().isVertical();
        }
        if (neighbour.getBlock() instanceof GasPipeBlock || neighbour.getBlock() instanceof FlueBlock
                || neighbour.getBlock() instanceof VesselBlock || neighbour.is(OUTLETS)) {
            return true;
        }
        BlockEntity entity = neighbour.hasBlockEntity() ? level.getBlockEntity(neighbourPos) : null;
        return entity instanceof GasReceiver || entity instanceof GasHolderBlockEntity;
    }
}
