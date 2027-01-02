package com.trtr;

import com.trtr.block.entity.CrucibleFurnaceBlockEntity;
import com.trtr.block.entity.DryingRackBlockEntity;
import com.trtr.block.entity.FirewoodStackBlockEntity;
import com.trtr.block.entity.KilnBlockEntity;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

public final class TRTRBlockEntities {
    public static final DeferredRegister<BlockEntityType<?>> TYPES =
            DeferredRegister.create(Registries.BLOCK_ENTITY_TYPE, TRTR.MODID);

    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<DryingRackBlockEntity>> DRYING_RACK =
            TYPES.register("drying_rack", () -> BlockEntityType.Builder
                    .of(DryingRackBlockEntity::new, TRTRBlocks.DRYING_RACK.get()).build(null));
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<FirewoodStackBlockEntity>> FIREWOOD_STACK =
            TYPES.register("firewood_stack", () -> BlockEntityType.Builder
                    .of(FirewoodStackBlockEntity::new, TRTRBlocks.FIREWOOD_STACK.get()).build(null));
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<KilnBlockEntity>> KILN =
            TYPES.register("kiln", () -> BlockEntityType.Builder
                    .of(KilnBlockEntity::new, TRTRBlocks.KILN.get()).build(null));
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<CrucibleFurnaceBlockEntity>> CRUCIBLE_FURNACE =
            TYPES.register("crucible_furnace", () -> BlockEntityType.Builder
                    .of(CrucibleFurnaceBlockEntity::new, TRTRBlocks.CRUCIBLE_FURNACE.get()).build(null));

    private TRTRBlockEntities() {}
}
