package com.trtr.electric;

import java.util.List;

import com.trtr.haulage.Carried;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.Container;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.CustomModelData;
import net.minecraft.world.level.Level;

/**
 * 手提电灯：木盒里一节干电池，盒面一只碳丝灯泡。没有明火，瓦斯里、水里都能亮。
 * 耐久条就是里面那节电池；开着、拿在手上才照亮（光源由 mineworks.MineLighting 带着走）。
 */
public class HandLampItem extends Item {
    public static final double WATTS = 5;
    private static final CustomModelData ON = new CustomModelData(1);

    public HandLampItem(Properties properties) {
        super(properties);
    }

    private static boolean empty(ItemStack lamp) {
        return lamp.getDamageValue() >= DryCells.STEPS;
    }

    public static boolean on(ItemStack lamp) {
        return lamp.is(ElectricModule.HAND_LAMP.get()) && !empty(lamp) && ON.equals(lamp.get(DataComponents.CUSTOM_MODEL_DATA));
    }

    private static void turn(ItemStack lamp, boolean on) {
        if (on) lamp.set(DataComponents.CUSTOM_MODEL_DATA, ON);
        else lamp.remove(DataComponents.CUSTOM_MODEL_DATA);
    }

    /** 哪只手里有一盏亮着的；没有返回空。 */
    public static ItemStack lit(Player player) {
        for (InteractionHand hand : InteractionHand.values()) {
            if (on(player.getItemInHand(hand))) return player.getItemInHand(hand);
        }
        return ItemStack.EMPTY;
    }

    /** 每秒：亮着的那盏用掉一点电；用完了灯灭，废电池留在盒里，换电池时拿出来。 */
    public static void burn(ServerPlayer player) {
        ItemStack lamp = lit(player);
        if (lamp.isEmpty() || player.isCreative()) return;
        // One step of the bar is more than a second's current: spend it by chance, right on average.
        if (player.getRandom().nextDouble() >= WATTS * DryCells.STEPS / DryCells.JOULES) return;
        lamp.setDamageValue(lamp.getDamageValue() + 1);
        if (empty(lamp)) turn(lamp, false);
    }

    /** 右键开关。蹲下右键换电池：旧的退回来，从身上拿一节电最足的装进去。 */
    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack lamp = player.getItemInHand(hand);
        if (level.isClientSide()) return InteractionResultHolder.success(lamp);
        if (player.isShiftKeyDown()) {
            swap(player, lamp);
        } else if (empty(lamp)) {
            player.displayClientMessage(Component.translatable("message.trtr.hand_lamp.empty"), true);
        } else {
            turn(lamp, !on(lamp));
            level.playSound(null, player.blockPosition(), SoundEvents.LEVER_CLICK, SoundSource.PLAYERS, 0.4F, on(lamp) ? 1.5F : 1.2F);
        }
        return InteractionResultHolder.consume(lamp);
    }

    private static void swap(Player player, ItemStack lamp) {
        Container carried = Carried.of(player);
        int best = -1;
        for (int slot = 0; slot < carried.getContainerSize(); slot++) {
            ItemStack stack = carried.getItem(slot);
            if (stack.is(ElectricModule.DRY_CELL.get())
                    && (best < 0 || stack.getDamageValue() < carried.getItem(best).getDamageValue())) best = slot;
        }
        if (best < 0) {
            player.displayClientMessage(Component.translatable("message.trtr.hand_lamp.no_cell"), true);
            return;
        }
        ItemStack old = lamp.getOrDefault(ElectricModule.LOADED.get(), false) ? cellOf(lamp) : ItemStack.EMPTY;
        ItemStack fresh = carried.removeItem(best, 1);
        lamp.setDamageValue(fresh.getDamageValue());
        lamp.set(ElectricModule.LOADED.get(), true);
        if (!old.isEmpty()) com.trtr.crafting.KnappingMenu.give(player, old);
        player.displayClientMessage(Component.translatable("message.trtr.dry_cell.fitted", DryCells.percent(fresh)), true);
    }

    private static ItemStack cellOf(ItemStack lamp) {
        if (empty(lamp)) return DryCells.spent();
        ItemStack cell = new ItemStack(ElectricModule.DRY_CELL.get());
        cell.setDamageValue(lamp.getDamageValue());
        return cell;
    }

    /** 刚做出来的灯里没有电池。 */
    @Override
    public ItemStack getDefaultInstance() {
        ItemStack lamp = super.getDefaultInstance();
        lamp.setDamageValue(DryCells.STEPS);
        return lamp;
    }

    @Override
    public boolean shouldCauseReequipAnimation(ItemStack old, ItemStack now, boolean slotChanged) {
        return slotChanged || on(old) != on(now);
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> lines, TooltipFlag flag) {
        lines.add(Component.translatable("tooltip.trtr.hand_lamp").withStyle(net.minecraft.ChatFormatting.GRAY));
    }
}
