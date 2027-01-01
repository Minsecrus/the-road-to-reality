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

    /** 刀刃钝了、丝杠的牙磨松了十分之几；没磨过的不带。磨多快由 process.Wear 算。 */
    public static final DeferredHolder<DataComponentType<?>, DataComponentType<Integer>> WEAR =
            COMPONENTS.registerComponentType("wear",
                    builder -> builder.persistent(Codec.intRange(1, 10)).networkSynchronized(ByteBufCodecs.VAR_INT));

    /** 磨掉了几成。 */
    public static double wear(net.minecraft.world.item.ItemStack stack) {
        return stack.getOrDefault(WEAR.get(), 0) / 10.0;
    }

    public static void wear(net.minecraft.world.item.ItemStack stack, double share) {
        int tenths = (int) Math.round(10 * Math.clamp(share, 0, 1));
        if (tenths == 0) stack.remove(WEAR.get());
        else stack.set(WEAR.get(), tenths);
    }

    private TRTRComponents() {}
}
