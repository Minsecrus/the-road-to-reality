package com.trtr.engine;

import com.trtr.chem.FluidSubstances;
import com.trtr.chem.Solution;
import com.trtr.fluid.VesselBlockEntity;
import com.trtr.process.ElectricSources;
import com.trtr.process.EngineRules;
import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.context.UseOnContext;

/**
 * 起动电池：三格铅酸电池装在一只木箱里，六伏。做出来是干的，对着盛稀硫酸的容器右键灌满；
 * 装进发动机，由它带着的小发电机充电。电量记在组件里，没有这个组件就是还没灌酸。
 */
public class StarterBatteryItem extends Item {
    public StarterBatteryItem(Properties properties) {
        super(properties);
    }

    /** 剩多少电，J；没灌酸返回 -1。 */
    public static double charge(ItemStack battery) {
        return battery.getOrDefault(EngineModule.CHARGE.get(), -1.0);
    }

    public static ItemStack charged(double joules) {
        ItemStack battery = new ItemStack(EngineModule.STARTER_BATTERY.get());
        battery.set(EngineModule.CHARGE.get(), (double) Math.round(Math.max(0, Math.min(EngineRules.BATTERY_JOULES, joules))));
        return battery;
    }

    /** 在容器自己的右键之前：酸从容器里抽进电池，不然容器只会报一声状态。 */
    @Override
    public InteractionResult onItemUseFirst(ItemStack battery, UseOnContext context) {
        if (charge(battery) >= 0 || !(context.getLevel().getBlockEntity(context.getClickedPos()) instanceof VesselBlockEntity vessel)) {
            return InteractionResult.PASS;
        }
        if (context.getLevel().isClientSide()) return InteractionResult.SUCCESS;
        Solution acid = vessel.solution();
        if (!ElectricSources.fillsLeadAcid(acid.volumeMb(), acid.massFraction(FluidSubstances.SULFURIC_ACID))) {
            if (context.getPlayer() != null) context.getPlayer().displayClientMessage(Component.translatable("message.trtr.battery_needs_acid"), true);
            return InteractionResult.CONSUME;
        }
        vessel.drain(ElectricSources.LEAD_ACID_FILL_MB);
        battery.set(EngineModule.CHARGE.get(), 0.0);
        context.getLevel().playSound(null, context.getClickedPos(), SoundEvents.BOTTLE_FILL, SoundSource.BLOCKS, 0.6F, 0.8F);
        return InteractionResult.CONSUME;
    }

    @Override
    public boolean isBarVisible(ItemStack battery) {
        return charge(battery) >= 0;
    }

    @Override
    public int getBarWidth(ItemStack battery) {
        return (int) Math.round(13 * charge(battery) / EngineRules.BATTERY_JOULES);
    }

    @Override
    public int getBarColor(ItemStack battery) {
        return 0x6FC3E8;
    }

    @Override
    public void appendHoverText(ItemStack battery, TooltipContext context, List<Component> lines, TooltipFlag flag) {
        double charge = charge(battery);
        lines.add((charge < 0 ? Component.translatable("tooltip.trtr.starter_battery.dry")
                : Component.translatable("tooltip.trtr.starter_battery.charge", Math.round(100 * charge / EngineRules.BATTERY_JOULES)))
                .withStyle(ChatFormatting.GRAY));
    }
}
