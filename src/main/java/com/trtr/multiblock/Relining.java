package com.trtr.multiblock;

import com.trtr.TRTR;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.network.chat.Component;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;

/**
 * 补砌出来的炉子的内衬（docs/018 磨损与检修）：炉子停了、凉了、出空了，人才进得去；拿着同样的耐火砖右键炉芯，吃掉多少补多少。
 * 从前只有等它吃穿，崩一块墙、洒一地料。内衬还厚的时候不拦着，砖照样砌得上去；蹲着也照样砌。
 */
@EventBusSubscriber(modid = TRTR.MODID)
public final class Relining {
    @SubscribeEvent
    public static void onUse(PlayerInteractEvent.RightClickBlock event) {
        Player player = event.getEntity();
        if (event.getHand() != InteractionHand.MAIN_HAND || player.isSecondaryUseActive() || !(event.getLevel().getBlockEntity(event.getPos()) instanceof MultiblockCoreBlockEntity core)) return;
        // The client does not know how the lining stands: it lets the server answer, and lays no brick of its own.
        boolean brick = MultiblockCoreBlockEntity.isBrick(event.getItemStack());
        if (!brick || !event.getLevel().isClientSide() && !core.liningWorn()) return;
        if (event.getLevel().isClientSide()) return;
        event.setCanceled(true);
        event.setCancellationResult(InteractionResult.SUCCESS);
        String refusal = core.reline(event.getItemStack(), player);
        if (refusal == null) event.getLevel().playSound(null, event.getPos(), SoundEvents.STONE_PLACE, SoundSource.BLOCKS, 0.8F, 0.9F);
        player.displayClientMessage(refusal == null ? core.structureStatus() : Component.translatable("message.trtr.reline." + refusal), true);
        player.inventoryMenu.sendAllDataToRemote(); // the client had begun to lay it
    }

    private Relining() {}
}
