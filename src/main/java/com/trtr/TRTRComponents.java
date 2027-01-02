package com.trtr;

import com.mojang.serialization.Codec;
import com.trtr.component.Composition;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.codec.ByteBufCodecs;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

/** 数据组件（docs/023）。 */
public final class TRTRComponents {
    public static final DeferredRegister.DataComponents COMPONENTS =
            DeferredRegister.createDataComponents(Registries.DATA_COMPONENT_TYPE, TRTR.MODID);

    /** 成分表：一切带成分的物品。 */
    public static final DeferredHolder<DataComponentType<?>, DataComponentType<Composition>> COMPOSITION =
            COMPONENTS.registerComponentType("composition",
                    builder -> builder.persistent(Composition.CODEC).networkSynchronized(Composition.STREAM_CODEC));

    /** 冷加工次数：冷锻 +1，退火清零。 */
    public static final DeferredHolder<DataComponentType<?>, DataComponentType<Integer>> WORK_HARDENING =
            COMPONENTS.registerComponentType("work_hardening",
                    builder -> builder.persistent(Codec.intRange(0, 64)).networkSynchronized(ByteBufCodecs.VAR_INT));

    /** 独立坩埚的内容物、熔化记录与冷热次数（docs/056 第三步）。 */
    public static final DeferredHolder<DataComponentType<?>, DataComponentType<com.trtr.item.CrucibleItem.CrucibleData>> CRUCIBLE_STATE =
            COMPONENTS.registerComponentType("crucible_state",
                    builder -> builder.persistent(com.trtr.item.CrucibleItem.CrucibleData.CODEC)
                            .networkSynchronized(com.trtr.item.CrucibleItem.CrucibleData.STREAM_CODEC));

    private TRTRComponents() {}
}
