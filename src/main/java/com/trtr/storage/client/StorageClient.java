package com.trtr.storage.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import com.trtr.TRTR;
import com.trtr.storage.ShelfBlock;
import com.trtr.storage.ShelfBlockEntity;
import com.trtr.storage.StockNotes;
import com.trtr.storage.StorageModule;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.entity.ItemRenderer;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import net.neoforged.neoforge.client.event.ScreenEvent;
import net.neoforged.neoforge.event.entity.player.ItemTooltipEvent;

/** 收纳的客户端：架子上摆着的东西，箱子里哪些是谁留着的，台子旁边还有料可用。 */
@EventBusSubscriber(modid = TRTR.MODID, value = Dist.CLIENT)
public final class StorageClient {
    @SubscribeEvent
    public static void registerRenderers(EntityRenderersEvent.RegisterRenderers event) {
        event.registerBlockEntityRenderer(StorageModule.SHELF_ENTITY.get(), ShelfRenderer::new);
    }

    private static boolean current() {
        var player = Minecraft.getInstance().player;
        return player != null && player.containerMenu != player.inventoryMenu && StockNotes.Seen.notes().menu() == player.containerMenu.containerId;
    }

    /** 指着箱子里的东西，说出留给谁。 */
    @SubscribeEvent
    public static void onTooltip(ItemTooltipEvent event) {
        if (!(Minecraft.getInstance().screen instanceof AbstractContainerScreen<?>) || !current()) return;
        for (StockNotes.Held held : StockNotes.Seen.notes().held()) {
            if (!ItemStack.isSameItem(held.sample(), event.getItemStack())) continue;
            event.getToolTip().add(Component.translatable("tooltip.trtr.held", held.count(), held.why()).withStyle(ChatFormatting.GOLD));
        }
    }

    /** 台子的界面上沿：旁边还有几样料可用，或者刚从哪儿拿了什么。 */
    @SubscribeEvent
    public static void onRender(ScreenEvent.Render.Post event) {
        if (!(event.getScreen() instanceof AbstractContainerScreen<?> screen) || !current()) return;
        Component taken = StockNotes.Seen.taken();
        int kinds = StockNotes.Seen.notes().materials().size();
        if (taken.getString().isEmpty() && kinds == 0) return;
        Component line = taken.getString().isEmpty() ? Component.translatable("gui.trtr.nearby", kinds) : taken;
        event.getGuiGraphics().drawCenteredString(Minecraft.getInstance().font, line, screen.width / 2, Math.max(2, screen.getGuiTop() - 11), 0xFFE0E0E0);
    }

    /** 三层架子，一格一件，大堆的摆两件。 */
    private static final class ShelfRenderer implements BlockEntityRenderer<ShelfBlockEntity> {
        private static final float SCALE = 0.27F;
        private final ItemRenderer items;

        ShelfRenderer(BlockEntityRendererProvider.Context context) {
            items = context.getItemRenderer();
        }

        @Override
        public void render(ShelfBlockEntity shelf, float partial, PoseStack pose, MultiBufferSource buffers, int light, int overlay) {
            pose.pushPose();
            pose.translate(0.5, 0, 0.5);
            pose.mulPose(Axis.YP.rotationDegrees(180 - shelf.getBlockState().getValue(ShelfBlock.FACING).toYRot())); // now the front looks north
            for (int slot = 0; slot < ShelfBlock.SLOTS; slot++) {
                ItemStack stack = shelf.getItem(slot);
                if (stack.isEmpty()) continue;
                int column = slot % ShelfBlock.COLUMNS, row = slot / ShelfBlock.ROWS;
                int copies = stack.getCount() > stack.getMaxStackSize() / 2 && stack.getCount() > 1 ? 2 : 1;
                for (int copy = 0; copy < copies; copy++) {
                    pose.pushPose();
                    // the left end, as one looks at it, is the east one
                    pose.translate((1 - column) * 0.31 - 0.04 * copy, (ShelfBlock.ROWS - 1 - row) / 3.0 + 0.205, 0.22 - 0.07 * copy);
                    pose.scale(SCALE, SCALE, SCALE);
                    items.renderStatic(stack, ItemDisplayContext.FIXED, light, overlay, pose, buffers, shelf.getLevel(), slot);
                    pose.popPose();
                }
            }
            pose.popPose();
        }
    }

    private StorageClient() {}
}
