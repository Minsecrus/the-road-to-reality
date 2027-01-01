package com.trtr.radiation;

import com.trtr.crafting.KnappingMenu;
import com.trtr.electric.DryCells;
import com.trtr.electric.ElectricModule;
import com.trtr.haulage.Carried;
import com.trtr.process.RadiationRules;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.Container;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomModelData;
import net.minecraft.world.level.Level;

/**
 * 盖革计数器（盖革、米勒 1928）：玻璃管里抽到一成大气压的气体，管壁和中间的钨丝之间加几百伏。一颗射线打出几个离子，
 * 被高压拉着一路撞出更多，管子放一次电，听筒里咔哒一声。高压由盒里的干电池经感应线圈升上去。
 * 开着、拿在手上才响；太强的时候管子歇不过来，数漏了，读数顶在头上。
 */
public class GeigerCounterItem extends Item {
    /** 振动子和线圈的耗电，W。 */
    public static final double WATTS = 1;
    private static final CustomModelData ON = new CustomModelData(1);
    /** 每个拿着计数器的人，管子此刻每秒数多少下。 */
    private static final Map<UUID, Double> COUNTS = new ConcurrentHashMap<>();

    public GeigerCounterItem(Properties properties) {
        super(properties);
    }

    private static boolean empty(ItemStack counter) {
        return counter.getDamageValue() >= DryCells.STEPS;
    }

    public static boolean on(ItemStack counter) {
        return counter.getItem() instanceof GeigerCounterItem && !empty(counter) && ON.equals(counter.get(DataComponents.CUSTOM_MODEL_DATA));
    }

    private static void turn(ItemStack counter, boolean on) {
        if (on) counter.set(DataComponents.CUSTOM_MODEL_DATA, ON);
        else counter.remove(DataComponents.CUSTOM_MODEL_DATA);
    }

    private static ItemStack held(Player player) {
        for (InteractionHand hand : InteractionHand.values()) if (on(player.getItemInHand(hand))) return player.getItemInHand(hand);
        return ItemStack.EMPTY;
    }

    /** 每刻：响几声；每秒重新量一次、耗一点电。 */
    static void tick(ServerPlayer player) {
        ItemStack counter = held(player);
        if (counter.isEmpty()) {
            COUNTS.remove(player.getUUID());
            return;
        }
        ServerLevel level = player.serverLevel();
        if (player.tickCount % 20 == 0 || !COUNTS.containsKey(player.getUUID())) {
            double rate = reading(level, player);
            double counts = RadiationRules.counts(rate);
            COUNTS.put(player.getUUID(), counts);
            player.displayClientMessage(Component.translatable("message.trtr.geiger", RadiationModule.rate(RadiationRules.fromCounts(counts)),
                    RadiationModule.dose(Exposure.of(player).today())), true);
            if (!player.isCreative() && level.random.nextDouble() < WATTS * DryCells.STEPS / DryCells.JOULES) {
                counter.setDamageValue(counter.getDamageValue() + 1);
                if (empty(counter)) turn(counter, false);
            }
        }
        double perTick = COUNTS.getOrDefault(player.getUUID(), 0.0) / 20;
        // The ear cannot tell more than a dozen clicks a second apart: beyond that it is a rattle of rising pitch.
        if (level.random.nextDouble() < Math.min(0.9, perTick)) {
            level.playSound(null, player.blockPosition(), SoundEvents.COMPARATOR_CLICK, SoundSource.PLAYERS, 0.3F, (float) Math.min(2, 1.6 + perTick / 50));
        }
    }

    /** 手上量到的：周围的，加上身上带的、沾的；低头对着地，再加上土里冒的氡。 */
    static double reading(ServerLevel level, ServerPlayer player) {
        double skin = Exposure.of(player).skin() * RadiationRules.GROUND_PER_MBQ / (RadiationRules.POCKET * RadiationRules.POCKET);
        double soil = player.getXRot() > 60 && player.onGround() ? RadiationField.emanation(level, player.getOnPos()) : 0;
        return Exposure.around(level, player) + Exposure.carried(player) + skin + soil;
    }

    /** 右键开关；蹲下右键换电池。 */
    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack counter = player.getItemInHand(hand);
        if (level.isClientSide()) return InteractionResultHolder.success(counter);
        if (player.isShiftKeyDown()) {
            swap(player, counter);
        } else if (empty(counter)) {
            player.displayClientMessage(Component.translatable("message.trtr.geiger.empty"), true);
        } else {
            turn(counter, !on(counter));
            level.playSound(null, player.blockPosition(), SoundEvents.LEVER_CLICK, SoundSource.PLAYERS, 0.4F, on(counter) ? 1.5F : 1.2F);
        }
        return InteractionResultHolder.consume(counter);
    }

    private static void swap(Player player, ItemStack counter) {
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
        ItemStack old = ItemStack.EMPTY;
        if (counter.getOrDefault(ElectricModule.LOADED.get(), false)) {
            old = empty(counter) ? DryCells.spent() : new ItemStack(ElectricModule.DRY_CELL.get());
            if (!empty(counter)) old.setDamageValue(counter.getDamageValue());
        }
        ItemStack fresh = carried.removeItem(best, 1);
        counter.setDamageValue(fresh.getDamageValue());
        counter.set(ElectricModule.LOADED.get(), true);
        if (!old.isEmpty()) KnappingMenu.give(player, old);
        player.displayClientMessage(Component.translatable("message.trtr.dry_cell.fitted", DryCells.percent(fresh)), true);
    }

    /** 刚做出来的里面没有电池。 */
    @Override
    public ItemStack getDefaultInstance() {
        ItemStack counter = super.getDefaultInstance();
        counter.setDamageValue(DryCells.STEPS);
        return counter;
    }

    @Override
    public boolean shouldCauseReequipAnimation(ItemStack old, ItemStack now, boolean slotChanged) {
        return slotChanged || on(old) != on(now);
    }
}
