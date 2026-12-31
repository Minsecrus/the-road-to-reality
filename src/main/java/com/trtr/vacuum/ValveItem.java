package com.trtr.vacuum;

import java.util.List;
import java.util.Locale;

import com.trtr.chem.Mixture;
import com.trtr.chem.RareMetals;
import com.trtr.component.Compositions;
import com.trtr.crafting.KnappingMenu;
import com.trtr.vacuum.ValveRules.Anode;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;

/** 芯柱、毛坯、成品和废管：提示里写它是怎么做的、因此是多少。废管拿在手里潜行右键敲开，收回电极。 */
public class ValveItem extends Item {
    public ValveItem(Properties properties) {
        super(properties);
    }

    private static String number(double value) {
        return String.format(Locale.ROOT, Math.abs(value) >= 10 ? "%.0f" : "%.1f", value);
    }

    @Override
    public Component getName(ItemStack stack) {
        ValveBuild build = stack.get(VacuumModule.BUILD.get());
        if (build == null || !build.complete() || !stack.is(VacuumModule.VALVE_BLANK.get())) return super.getName(stack);
        return Component.translatable("item.trtr.valve_blank.of", Component.translatable("valve.trtr." + build.kind().key()));
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> lines, TooltipFlag flag) {
        String fault = stack.get(VacuumModule.FAULT.get());
        if (fault != null) {
            lines.add(Component.translatable("fault.trtr." + fault).withStyle(ChatFormatting.RED));
            lines.add(Component.translatable("tooltip.trtr.dud_valve").withStyle(ChatFormatting.GRAY));
            return;
        }
        ValveBuild build = stack.get(VacuumModule.BUILD.get());
        if (build == null) return;
        if (!build.complete()) {
            lines.add(Component.translatable("tooltip.trtr.valve_stem", Component.translatable("glass.trtr.type." + build.glass()),
                    Component.translatable("seal.trtr." + build.lead())).withStyle(ChatFormatting.GRAY));
            return;
        }
        Anode anode = build.anode();
        lines.add(Component.translatable("tooltip.trtr.valve.cathode", Component.translatable("cathode.trtr." + build.cathode().key()),
                number(ValveRules.filamentWatts(build.cathode(), build.filament(), anode)),
                number(1000 * ValveRules.emissionAmperes(build.cathode(), build.filament(), anode) * stack.getOrDefault(VacuumModule.EMISSION.get(), 1.0)))
                .withStyle(ChatFormatting.GRAY));
        if (build.part(1) != null) {
            double a = build.part(stack.getOrDefault(VacuumModule.EMISSION.get(), 1.0)).a();
            lines.add(Component.translatable("tooltip.trtr.valve.perveance", String.format(Locale.ROOT, "%.1e", a),
                    number(1000 * a * Math.pow(ValveRules.workingVolts(anode), 1.5)), number(ValveRules.workingVolts(anode)),
                    number(ValveRules.anodeWatts(anode, build.gap()))).withStyle(ChatFormatting.DARK_AQUA));
        }
        if (build.pitch() >= 0) {
            lines.add(Component.translatable("tooltip.trtr.valve.mu", number(ValveRules.mu(anode, build.gap(), build.pitch()))).withStyle(ChatFormatting.DARK_AQUA));
        }
        if (stack.has(VacuumModule.EMISSION.get())) lines.add(Component.translatable("tooltip.trtr.valve.soft").withStyle(ChatFormatting.YELLOW));
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack held = player.getItemInHand(hand);
        if (!held.is(VacuumModule.DUD_VALVE.get()) || !player.isShiftKeyDown()) return InteractionResultHolder.pass(held);
        if (!level.isClientSide()) {
            ValveBuild build = held.get(VacuumModule.BUILD.get());
            level.playSound(null, player.blockPosition(), SoundEvents.GLASS_BREAK, SoundSource.PLAYERS, 0.7F, 1.2F);
            for (ItemStack part : salvage(build, held.getOrDefault(VacuumModule.FAULT.get(), ""))) KnappingMenu.give(player, part);
            held.consume(1, player);
        }
        return InteractionResultHolder.sidedSuccess(held, level.isClientSide());
    }

    /** 敲开玻壳还用得上的：阳极和钼栅。灯丝、消气剂和玻璃没用了。 */
    static List<ItemStack> salvage(@org.jetbrains.annotations.Nullable ValveBuild build, String fault) {
        if (build == null) return List.of(new ItemStack(VacuumModule.SEAL_WIRE.get()));
        List<ItemStack> parts = new java.util.ArrayList<>();
        if (build.anode() != null && !fault.equals("melted")) {
            parts.add(new ItemStack(switch (build.anode()) {
                case NICKEL -> VacuumModule.NICKEL_ANODE.get();
                case MOLYBDENUM -> VacuumModule.MOLYBDENUM_ANODE.get();
                case TARGET -> VacuumModule.TUNGSTEN_TARGET.get();
            }));
        }
        if (build.pitch() >= 0) {
            parts.add(Compositions.with(VacuumModule.FINE_WIRE.get(), Mixture.of(com.trtr.chem.Heat.AMBIENT_K, RareMetals.MOLYBDENUM,
                    VacuumModule.BAR_MOL / SwagingMachineBlockEntity.COILS)));
        }
        return parts;
    }
}
