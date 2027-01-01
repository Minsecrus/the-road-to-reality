package com.trtr.heat;

import com.trtr.TRTR;
import com.trtr.multiblock.FurnaceBlockEntity;
import com.trtr.process.FurnaceFuel;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.InteractionResult;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;

/** 拿木柴、木炭、煤对着篝火右键：添柴。柴还够的时候不收，手里的东西照原来的用。 */
@EventBusSubscriber(modid = TRTR.MODID)
public final class CampfireFeeding {
    @SubscribeEvent
    public static void onUse(PlayerInteractEvent.RightClickBlock event) {
        FurnaceFuel fuel = FurnaceBlockEntity.fuelOf(event.getItemStack());
        if (fuel == null || !(event.getLevel() instanceof ServerLevel level) || !level.getBlockState(event.getPos()).is(BlockTags.CAMPFIRES)
                || !Fires.feedCampfire(level, event.getPos(), fuel)) return;
        event.getItemStack().consume(1, event.getEntity());
        level.playSound(null, event.getPos(), SoundEvents.WOOD_PLACE, SoundSource.BLOCKS, 0.6F, 1.0F);
        event.setCancellationResult(InteractionResult.SUCCESS);
        event.setCanceled(true);
    }

    private CampfireFeeding() {}
}
