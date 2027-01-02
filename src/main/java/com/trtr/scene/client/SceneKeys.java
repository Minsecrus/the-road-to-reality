package com.trtr.scene.client;

import com.mojang.blaze3d.platform.InputConstants;
import com.trtr.TRTR;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RegisterKeyMappingsEvent;
import net.neoforged.neoforge.client.settings.KeyConflictContext;
import org.lwjgl.glfw.GLFW;

/** 查看键：在机器界面里按住，才解释指着的那一处（docs/022）。只在界面里起作用，所以不和世界里的按键抢。 */
@EventBusSubscriber(modid = TRTR.MODID, value = Dist.CLIENT)
public final class SceneKeys {
    public static final KeyMapping INSPECT = new KeyMapping("key.trtr.inspect", KeyConflictContext.GUI,
            InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_H, "key.categories.trtr");

    @SubscribeEvent
    public static void registerKeys(RegisterKeyMappingsEvent event) {
        event.register(INSPECT);
    }

    private static boolean held;

    /** 自动拍照的时候没有键盘：当它一直按着，直到松开。 */
    public static void hold(boolean down) {
        held = down;
    }

    /** 此刻按着没有。直接问键盘：界面里 KeyMapping 自己不更新；窗口失了焦点就当松开。 */
    public static boolean inspecting() {
        if (held) return true;
        Minecraft minecraft = Minecraft.getInstance();
        InputConstants.Key key = INSPECT.getKey();
        if (!minecraft.isWindowActive() || key.getValue() == InputConstants.UNKNOWN.getValue()) return false;
        long window = minecraft.getWindow().getWindow();
        return key.getType() == InputConstants.Type.MOUSE ? GLFW.glfwGetMouseButton(window, key.getValue()) == GLFW.GLFW_PRESS
                : InputConstants.isKeyDown(window, key.getValue());
    }

    private SceneKeys() {}
}
