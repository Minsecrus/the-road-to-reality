package com.trtr.leadsilver;

import com.mojang.serialization.Codec;
import com.trtr.TRTR;
import com.trtr.TRTRComponents;
import com.trtr.fluid.FluidModule;
import com.trtr.fluid.VesselBlockEntity;
import com.trtr.process.ChronicLoad;
import com.trtr.process.MaterialCompatibility.Material;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.alchemy.PotionContents;
import net.minecraft.world.item.alchemy.Potions;
import net.minecraft.world.level.Level;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.living.LivingEntityUseItemEvent;
import net.neoforged.neoforge.event.entity.player.ItemTooltipEvent;
import net.neoforged.neoforge.registries.DeferredHolder;

/**
 * 铅管饮水（docs/013 铅的毒）：玻璃瓶从容器里灌清水喝。水在铅槽里存过，或者容器上接着铅管，就溶进一点铅，
 * 喝下去累积铅负荷（{@link Toxicity}）。水看着、尝着都是好的，只有提示行写明。
 */
@EventBusSubscriber(modid = TRTR.MODID)
public final class LeadWater {
    public static final int BOTTLE_MB = 250;
    /** 一瓶铅水添的铅负荷：铅釉缸里一顿肉的三分之二。 */
    public static final double LEAD_PER_BOTTLE = 10;

    public static final DeferredHolder<DataComponentType<?>, DataComponentType<Boolean>> LEADED =
            TRTRComponents.COMPONENTS.registerComponentType("lead_taint",
                    builder -> builder.persistent(Codec.BOOL).networkSynchronized(ByteBufCodecs.BOOL));

    /** 从这只容器里灌一瓶水；里面不是够一瓶的清水就返回空。 */
    public static ItemStack bottle(Level level, BlockPos pos, VesselBlockEntity vessel) {
        var water = vessel.solution();
        if (water.waterMb() < BOTTLE_MB || !water.solutes().isEmpty() || !water.suspended().isEmpty()) return ItemStack.EMPTY;
        vessel.drain(BOTTLE_MB);
        ItemStack filled = PotionContents.createItemStack(Items.POTION, Potions.WATER);
        if (leaded(level, pos, vessel)) filled.set(LEADED.get(), true);
        return filled;
    }

    private static boolean leaded(Level level, BlockPos pos, VesselBlockEntity vessel) {
        if (vessel.kind().material() == Material.LEAD) return true;
        for (Direction side : Direction.values()) {
            if (level.getBlockState(pos.relative(side)).is(FluidModule.LEAD_PIPE.get())) return true;
        }
        return false;
    }

    @SubscribeEvent
    public static void onDrunk(LivingEntityUseItemEvent.Finish event) {
        if (event.getItem().getOrDefault(LEADED.get(), false) && event.getEntity() instanceof Player player) {
            Toxicity.add(player, ChronicLoad.Kind.LEAD, LEAD_PER_BOTTLE);
        }
    }

    @SubscribeEvent
    public static void onTooltip(ItemTooltipEvent event) {
        if (event.getItemStack().getOrDefault(LEADED.get(), false)) {
            event.getToolTip().add(Component.translatable("tooltip.trtr.lead_taint").withStyle(ChatFormatting.RED));
        }
    }

    static void init() {}

    private LeadWater() {}
}
