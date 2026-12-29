package com.trtr.bloomery;

import java.util.List;
import java.util.Set;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.BiConsumer;

import com.trtr.TRTR;
import com.trtr.chem.Mixture;
import com.trtr.civ.Civilization;
import com.trtr.civ.Milestone;
import com.trtr.knowledge.Milestones;
import com.trtr.component.Compositions;
import com.trtr.process.BloomeryRules;
import net.minecraft.ChatFormatting;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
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
    public static final String MILESTONE_BLOOM = "iron/bloom";
    public static final String MILESTONE_TALLER_FURNACE = "iron/taller_furnace";
    public static final String MILESTONE_ACCIDENT = "iron/accident";
    /** 炉高到这么多格，取出铁坯时点亮"炉子高一点"。 */
    public static final int TALL_FURNACE = 5;
    private static final String FIRST_BLOOM_TAG = "trtr.first_bloom";
    private static final Set<String> HINTS = Set.of("bloomery_tap_hole", "bloomery_tuyere", "bloomery_door",
            "roasted_iron_ore", "pig_iron", "lime_flux");

    static void bloomTaken(Player player, ItemStack bloom) {
        if (player.getPersistentData().getBoolean(FIRST_BLOOM_TAG)) {
            return;
        }
        player.getPersistentData().putBoolean(FIRST_BLOOM_TAG, true);
        if (player instanceof ServerPlayer server) {
            // 文明等级：第一块铁坯就算进了铁器时代（docs/021）；进度树上"化不开的金属"同时点亮。
            Civilization.reach(server, Milestone.WROUGHT_IRON);
            Milestones.award(server, MILESTONE_BLOOM);
        }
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
            boolean raw = BloomeryModule.reducibility(stack) < 1;
            lines.add(Component.translatable(raw ? "tooltip.trtr.iron_ore.raw" : "tooltip.trtr.iron_ore.roasted",
                    String.format(java.util.Locale.ROOT, "%.1f", BloomeryRules.oreIronMol(ore)))
                    .withStyle(raw ? ChatFormatting.YELLOW : ChatFormatting.GOLD));
            if (BloomeryRules.tooBig(ore)) {
                lines.add(Component.translatable("tooltip.trtr.iron_ore.lump", BloomeryRules.portions(ore))
                        .withStyle(ChatFormatting.GRAY));
            }
        }
    }

    private BloomeryEvents() {}
}
