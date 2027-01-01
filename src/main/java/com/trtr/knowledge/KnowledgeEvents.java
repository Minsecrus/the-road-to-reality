package com.trtr.knowledge;

import com.trtr.TRTR;
import com.trtr.TRTRItems;
import com.trtr.block.FirewoodStackBlock;
import com.trtr.block.entity.CrucibleFurnaceBlockEntity;
import com.trtr.component.Compositions;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ShovelItem;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CampfireBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.living.LivingEntityUseItemEvent;
import net.neoforged.neoforge.event.entity.player.AdvancementEvent;
import net.neoforged.neoforge.event.entity.player.ItemEntityPickupEvent;
import net.neoforged.neoforge.event.entity.player.ItemTooltipEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.event.level.BlockEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

/** 本模块观察的事件：只看不改，别的模块的行为不受影响。 */
@EventBusSubscriber(modid = TRTR.MODID)
public final class KnowledgeEvents {
    private static final int FIRE_SEARCH = 5;

    @SubscribeEvent
    public static void onServerTick(ServerTickEvent.Post event) {
        if (event.getServer().getTickCount() % 20 == 0) {
            Watchers.tickSecond(event.getServer());
        }
    }

    /** 提示事件开头记下是谁在看，MaterialTooltips 经 Descriptor 按这个人的仪器决定显示到哪一层。 */
    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void beforeTooltips(ItemTooltipEvent event) {
        Descriptor.setViewer(event.getEntity());
    }

    @SubscribeEvent
    public static void tooltips(ItemTooltipEvent event) {
        ItemStack stack = event.getItemStack();
        String hint = stack.is(KnowledgeModule.ASSAY_BENCH_ITEM.get()) ? "assay_bench"
                : stack.is(KnowledgeModule.ASSAY_REAGENT.get()) ? "assay_reagent" : null;
        if (stack.is(KnowledgeModule.BLUE_GLASS.get())) {
            event.getToolTip().add(Component.translatable("tooltip.trtr.blue_glass").withStyle(ChatFormatting.GRAY));
        }
        if (hint != null) {
            event.getToolTip().add(Component.translatable("tooltip.trtr.knowledge." + hint).withStyle(ChatFormatting.GRAY));
        }
        if (stack.has(KnowledgeModule.SAMPLED.get())) {
            event.getToolTip().add(com.trtr.measure.Stamps.text(stack.get(KnowledgeModule.SAMPLED.get())).withStyle(ChatFormatting.GRAY));
        }
        if (Descriptor.assayed(stack)) {
            event.getToolTip().add(Component.translatable("tooltip.trtr.knowledge.assayed").withStyle(ChatFormatting.DARK_AQUA));
        }
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void afterTooltips(ItemTooltipEvent event) {
        Descriptor.setViewer(null);
    }

    @SubscribeEvent
    public static void onAdvancement(AdvancementEvent.AdvancementEarnEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            Milestones.onEarned(player, event.getAdvancement().id());
        }
    }

    /** 旧版本在炉子上方放过一块悬浮的状态文字，存档里读出来的直接丢掉：炉况看炉子本身，说明按查看键。 */
    @SubscribeEvent
    public static void onJoin(net.neoforged.neoforge.event.entity.EntityJoinLevelEvent event) {
        if (event.loadedFromDisk() && event.getEntity().getTags().contains("trtr_core_status")) event.setCanceled(true);
    }

    /** 钻木取火：钻完之后身边有刚点着的篝火。 */
    @SubscribeEvent
    public static void onUseFinished(LivingEntityUseItemEvent.Finish event) {
        if (!(event.getEntity() instanceof ServerPlayer player) || !event.getItem().is(TRTRItems.FIRE_DRILL.get())) {
            return;
        }
        BlockPos center = player.blockPosition();
        for (BlockPos pos : BlockPos.betweenClosed(center.offset(-FIRE_SEARCH, -2, -FIRE_SEARCH),
                center.offset(FIRE_SEARCH, 2, FIRE_SEARCH))) {
            BlockState state = player.level().getBlockState(pos);
            if (state.is(Blocks.CAMPFIRE) && state.getValue(CampfireBlock.LIT)) {
                Milestones.award(player, Milestones.FIRE);
                return;
            }
        }
    }

    @SubscribeEvent
    public static void onCrafted(PlayerEvent.ItemCraftedEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            Notebook.sawSubstances(player, Compositions.of(event.getCrafting()));
        }
    }

    @SubscribeEvent
    public static void onPickup(ItemEntityPickupEvent.Post event) {
        if (event.getPlayer() instanceof ServerPlayer player) {
            Watchers.inspect(player, event.getOriginalStack());
        }
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onBreak(BlockEvent.BreakEvent event) {
        if (!event.isCanceled() && event.getPlayer() instanceof ServerPlayer player
                && event.getLevel() instanceof ServerLevel level) {
            Watchers.breaking(player, level, event.getPos(), event.getState());
        }
    }

    /** 往坩埚口装料：在料进去之前预演它会引发的反应，并认出"回炉"。条件与 CrucibleFurnaceBlock 的装料分支相同。 */
    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onRightClickBlock(PlayerInteractEvent.RightClickBlock event) {
        if (event.isCanceled() || !(event.getEntity() instanceof ServerPlayer player) || event.getFace() != Direction.UP
                || !(event.getLevel().getBlockEntity(event.getPos()) instanceof CrucibleFurnaceBlockEntity furnace)
                || !furnace.lidOpen() || !player.getAbilities().mayBuild) {
            return;
        }
        ItemStack stack = event.getItemStack();
        if (stack.isEmpty() || FirewoodStackBlock.isTorch(stack) || TRTRItems.CastShape.ofMold(stack) != null
                || stack.getItem() instanceof ShovelItem || !CrucibleFurnaceBlockEntity.chargeable(stack)) {
            return;
        }
        Watchers.charging(player, furnace, stack.copyWithCount(1));
    }

    private KnowledgeEvents() {}
}
