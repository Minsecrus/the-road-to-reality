package com.trtr.bloomery;

import java.util.List;
import java.util.Set;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.BiConsumer;

import com.trtr.TRTR;
import com.trtr.chem.Mixture;
import com.trtr.component.Compositions;
import com.trtr.process.BloomeryRules;
import net.minecraft.ChatFormatting;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.ItemTooltipEvent;

/** 块炼炉模块的事件：第一块铁坯的钩子、物品提示。 */
@EventBusSubscriber(modid = TRTR.MODID)
public final class BloomeryEvents {
    /**
     * 玩家第一次从竖炉里取出铁坯时调用（每个玩家一次）。文明进度、成就等模块往这里登记；
     * 参数是玩家和取出的铁坯。
     */
    public static final List<BiConsumer<Player, ItemStack>> FIRST_BLOOM = new CopyOnWriteArrayList<>();
    private static final String FIRST_BLOOM_TAG = "trtr.first_bloom";
    private static final Set<String> HINTS = Set.of("bloomery_tap_hole", "bloomery_tuyere", "bloomery_door",
            "bog_iron_crust", "bog_iron_nodule", "roasted_iron_ore", "pig_iron", "lime_flux");

    static void bloomTaken(Player player, ItemStack bloom) {
        if (player.getPersistentData().getBoolean(FIRST_BLOOM_TAG)) {
            return;
        }
        player.getPersistentData().putBoolean(FIRST_BLOOM_TAG, true);
        for (BiConsumer<Player, ItemStack> hook : FIRST_BLOOM) {
            hook.accept(player, bloom);
        }
    }

    @SubscribeEvent
    public static void onTooltip(ItemTooltipEvent event) {
        ItemStack stack = event.getItemStack();
        List<Component> lines = event.getToolTip();
        var id = BuiltInRegistries.ITEM.getKey(stack.getItem());
        if (id.getNamespace().equals(TRTR.MODID) && HINTS.contains(id.getPath())) {
            lines.add(Component.translatable("tooltip.trtr." + id.getPath()).withStyle(ChatFormatting.GRAY));
        }
        if (BloomeryModule.chargeKind(stack) == BloomeryRules.Kind.ORE) {
            Mixture ore = Compositions.of(stack);
            boolean raw = BloomeryRules.rawFraction(ore) > 0;
            lines.add(Component.translatable(raw ? "tooltip.trtr.iron_ore.raw" : "tooltip.trtr.iron_ore.roasted",
                    String.format(java.util.Locale.ROOT, "%.1f", BloomeryRules.oreIronMol(ore)))
                    .withStyle(raw ? ChatFormatting.YELLOW : ChatFormatting.GOLD));
        }
    }

    private BloomeryEvents() {}
}
