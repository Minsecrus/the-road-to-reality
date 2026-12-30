package com.trtr.latechem;

import com.trtr.TRTR;
import com.trtr.chem.LateChemSubstances;
import com.trtr.chem.Mixture;
import com.trtr.chem.Solution;
import com.trtr.crafting.KnappingMenu;
import com.trtr.fluid.VesselBlockEntity;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;

/**
 * 过氧化氢漂白（docs/014 其他）：拿染过色的羊毛、地毯对着装过氧化氢的容器右键，漂成白的，一件用掉 0.5 mol，
 * 过氧化氢放出氧变成水。漂白粉漂羊毛走合成格（data/trtr/recipe/bleached_wool.json）。
 */
@EventBusSubscriber(modid = TRTR.MODID)
public final class Bleaching {
    public static final double PEROXIDE_PER_PIECE = 0.5;

    /** 漂白以后的样子；本来就是白的、或漂不了的返回 null。 */
    public static Item bleached(ItemStack stack) {
        if (stack.is(ItemTags.WOOL)) return stack.is(Items.WHITE_WOOL) ? null : Items.WHITE_WOOL;
        if (stack.is(ItemTags.WOOL_CARPETS)) return stack.is(Items.WHITE_CARPET) ? null : Items.WHITE_CARPET;
        return null;
    }

    /** 容器里的过氧化氢够漂几件就漂几件；返回漂好的件数，液里的过氧化氢变成水。 */
    public static int bleach(VesselBlockEntity vessel, int pieces) {
        Solution liquor = vessel.solution();
        double peroxide = liquor.solutes().amountOf(LateChemSubstances.HYDROGEN_PEROXIDE);
        int done = Math.min(pieces, (int) Math.floor(peroxide / PEROXIDE_PER_PIECE + 1e-6));
        if (done <= 0) return 0;
        double used = Math.min(peroxide, done * PEROXIDE_PER_PIECE);
        Mixture left = liquor.solutes().filter(s -> s != LateChemSubstances.HYDROGEN_PEROXIDE);
        if (peroxide - used > 1e-6) left = left.plus(LateChemSubstances.HYDROGEN_PEROXIDE, peroxide - used);
        vessel.setSolution(liquor.withSolutes(left).withWater(liquor.waterMb() + used * Solution.WATER_MOLAR_MASS));
        return done;
    }

    /** 排在容器自己的交互之前；液里没有过氧化氢就不接这次点击。 */
    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void onUseOnVessel(PlayerInteractEvent.RightClickBlock event) {
        ItemStack held = event.getItemStack();
        Item white = bleached(held);
        if (white == null || event.getLevel().isClientSide()
                || !(event.getLevel().getBlockEntity(event.getPos()) instanceof VesselBlockEntity vessel)
                || !event.getLevel().mayInteract(event.getEntity(), event.getPos())) {
            return;
        }
        int done = bleach(vessel, held.getCount());
        if (done == 0) return;
        held.shrink(done);
        KnappingMenu.give(event.getEntity(), new ItemStack(white, done));
        event.getLevel().playSound(null, event.getPos(), SoundEvents.GENERIC_SPLASH, SoundSource.BLOCKS, 0.4F, 1.3F);
        event.getEntity().displayClientMessage(Component.translatable("message.trtr.bleached", done), true);
        event.setCanceled(true);
        event.setCancellationResult(InteractionResult.SUCCESS);
    }

    private Bleaching() {}
}
