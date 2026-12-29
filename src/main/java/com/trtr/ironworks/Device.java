package com.trtr.ironworks;

import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;

/** {@link DeviceBlock} 把玩家操作和每秒一步交给实现这个接口的方块实体。 */
public interface Device {
    /** 这件物品右键上来有没有用。客户端也调用，不能改状态。 */
    boolean wants(ItemStack held);

    /** 服务端：拿着 {@link #wants} 认可的物品右键。 */
    void use(Player player, InteractionHand hand, ItemStack held);

    /** 服务端：空手右键。 */
    void useEmpty(Player player);

    /** 方块被拆掉时掉出内容物。 */
    default void dropContents() {
    }

    /** 一步 = 一秒；不需要逐秒运行的设备不用管。 */
    default void stepSecond() {
    }
}
