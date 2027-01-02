package com.trtr.knowledge.client;

import com.trtr.TRTR;
import com.trtr.knowledge.KnowledgeModule;
import com.trtr.knowledge.Notebook;
import com.trtr.knowledge.NotebookPayloads;
import com.trtr.knowledge.PyrometricConeItem;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.item.ItemProperties;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.fml.event.lifecycle.FMLClientSetupEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RegisterKeyMappingsEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import org.lwjgl.glfw.GLFW;

/** 客户端一侧：笔记本的快捷键与界面、测温锥弯曲贴图。只在客户端加载。 */
@EventBusSubscriber(modid = TRTR.MODID, value = Dist.CLIENT)
public final class KnowledgeClient {
    public static final KeyMapping OPEN_NOTEBOOK =
            new KeyMapping("key.trtr.notebook", GLFW.GLFW_KEY_N, "key.categories.trtr");

    @SubscribeEvent
    public static void onClientSetup(FMLClientSetupEvent event) {
        event.enqueueWork(() -> ItemProperties.register(KnowledgeModule.PYROMETRIC_CONE.get(),
                ResourceLocation.fromNamespaceAndPath(TRTR.MODID, "cone_bend"),
                (stack, level, entity, seed) -> PyrometricConeItem.bendStage(stack) / 3.0F));
    }

    @SubscribeEvent
    public static void registerKeys(RegisterKeyMappingsEvent event) {
        event.register(OPEN_NOTEBOOK);
    }

    @SubscribeEvent
    public static void onClientTick(ClientTickEvent.Post event) {
        Minecraft minecraft = Minecraft.getInstance();
        while (OPEN_NOTEBOOK.consumeClick()) {
            if (minecraft.player != null && minecraft.screen == null) {
                PacketDistributor.sendToServer(new NotebookPayloads.OpenRequest());
            }
        }
    }

    /** 收到服务端发来的笔记本内容：打开只读界面。 */
    public static void openNotebook(CompoundTag data) {
        Minecraft minecraft = Minecraft.getInstance();
        minecraft.execute(() -> minecraft.setScreen(new NotebookScreen(Notebook.read(data))));
    }

    private KnowledgeClient() {}
}
