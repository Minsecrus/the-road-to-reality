package com.trtr.lime;

import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;

/** 炉窑方块实体对玩家操作的响应；{@link FurnaceCoreBlock} 处理完燃料和点火后把其余的交给它。 */
public interface FurnaceStation {
    /** 手里这件不收，又说得出为什么；没什么可说的返回 null。 */
    @org.jetbrains.annotations.Nullable
    default net.minecraft.network.chat.Component refusal(ItemStack stack) {
        return null;
    }

    /** 这件物品（非燃料、非火把）能否用在这台设备上。 */
    boolean accepts(ItemStack stack);

    /** 手持物品右键。返回 false 表示这次没做成（装满了、条件不够），由状态提示说明。 */
    boolean useItem(ItemStack stack, Player player, InteractionHand hand);

    /** 空手右键打开这台设备的界面；没有界面、此刻开不了的返回 false，照旧走 {@link #useEmpty}。潜行时不问。 */
    default boolean open(Player player) {
        return false;
    }

    /** 空手右键：取出成品。 */
    void useEmpty(Player player);

    Component status();

    void dropContents();
}
