package com.trtr.semiconductor;

import java.util.Locale;

import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;

/**
 * 两种探针，一只手拿探针右键，另一只手拿晶体或晶圆。
 *
 * <p>热探针：一根针烤热，一根针凉着，都按在晶体上。热端的载流子跑得快，往冷端散：跑的是电子，热端就带正电，电流表往一边摆，
 * 是 n 型；跑的是空穴就往另一边，是 p 型。掺得比本征还少，两种一样多，表针不动。
 *
 * <p>四探针（Valdes 1954）：四根针排成一行，外面两根通电流，里面两根量电压，接触电阻不掺和进来，得出电阻率；
 * 再用闪光灯照一下，看电导衰减得多快，得出少数载流子的寿命。沿着长度量四处，两头差多少一目了然。
 */
public class ProbeItem extends Item {
    private final boolean fourPoint;

    public ProbeItem(Properties properties, boolean fourPoint) {
        super(properties);
        this.fourPoint = fourPoint;
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack probe = player.getItemInHand(hand);
        ItemStack sample = player.getItemInHand(hand == InteractionHand.MAIN_HAND ? InteractionHand.OFF_HAND : InteractionHand.MAIN_HAND);
        Crystal crystal = Samples.crystal(sample);
        Wafer wafer = Samples.wafer(sample);
        if (crystal == null && wafer == null) return InteractionResultHolder.pass(probe);
        if (!level.isClientSide()) {
            if (fourPoint) measure(player, sample, crystal, wafer);
            else player.displayClientMessage(type(wafer != null ? wafer.material() : crystal.material(), wafer != null ? wafer.body() : crystal.cells().getFirst()), true);
            level.playSound(null, player.blockPosition(), SoundEvents.COMPARATOR_CLICK, SoundSource.PLAYERS, 0.5F, 1.6F);
        }
        return InteractionResultHolder.sidedSuccess(probe, level.isClientSide());
    }

    /** n 型、p 型，还是分不出。 */
    public static Component type(Semiconductor material, Trace trace) {
        String type = Math.abs(trace.net()) < material.intrinsic ? "intrinsic" : trace.net() > 0 ? "n" : "p";
        return Component.translatable("message.trtr.hot_probe." + type);
    }

    static String ohms(double value) {
        return String.format(Locale.ROOT, value < 1 ? "%.3f" : value < 100 ? "%.1f" : "%.0f", value);
    }

    static String microseconds(double seconds) {
        double us = seconds * 1e6;
        return String.format(Locale.ROOT, us < 1 ? "%.2f" : us < 100 ? "%.1f" : "%.0f", us);
    }

    private static void measure(Player player, ItemStack sample, Crystal crystal, Wafer wafer) {
        if (wafer != null) {
            player.displayClientMessage(line(wafer.material(), wafer.body(), wafer.lifetime(), null), false);
            return;
        }
        double traps = crystal.single() ? crystal.dislocations() : Math.max(crystal.dislocations(), Crystal.COARSE);
        int spots = Math.min(4, crystal.length());
        for (int i = 0; i < spots; i++) {
            int cell = spots == 1 ? 0 : i * (crystal.length() - 1) / (spots - 1);
            Trace trace = crystal.cells().get(cell);
            player.displayClientMessage(line(crystal.material(), trace, Semiconductor.lifetime(trace, traps),
                    Component.translatable("message.trtr.four_point.at", Math.round(100.0 * (cell + 0.5) / crystal.length()))), false);
        }
        Samples.put(sample, crystal.asTested());
        if (player instanceof net.minecraft.server.level.ServerPlayer server) com.trtr.knowledge.Milestones.award(server, "semiconductor/four_probes");
    }

    private static Component line(Semiconductor material, Trace trace, double lifetime, Component where) {
        Component reading = Component.translatable("message.trtr.four_point", type(material, trace), ohms(material.resistivity(trace)), microseconds(lifetime));
        return where == null ? reading : Component.empty().append(where).append(reading);
    }
}
