package com.trtr.control;

import com.trtr.scene.SceneMenu;
import com.trtr.scene.ScenePayloads;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;

/**
 * 仪表柜面的服务端一半，各种仪表共用一个：画面要的都在 {@link Panel#panel} 那张标签里，点了什么交给 {@link Panel#act}。
 * 拿着继电器、白纸、卡点柜面，或者 Shift 点格子，就是世界里拿着它右键柜子的那一下。
 */
public final class ControlMenu extends SceneMenu {
    private static final int GLANCE_TICKS = 5;

    private final Panel device;
    private CompoundTag written;
    private int sinceWritten;

    public ControlMenu(MenuType<ControlMenu> type, int id, Inventory inventory, Panel device) {
        super(type, id, inventory);
        this.device = device;
    }

    public static void open(ServerPlayer player, Panel device) {
        player.openMenu(new SimpleMenuProvider((id, inventory, who) -> new ControlMenu(device.menu(), id, inventory, device), block(device).getBlockState().getBlock().getName()));
    }

    private static BlockEntity block(Panel device) {
        return (BlockEntity) device;
    }

    @Override
    protected CompoundTag describe() {
        if (written == null || ++sinceWritten >= GLANCE_TICKS) {
            written = device.panel(player.registryAccess());
            sinceWritten = 0;
        }
        return written;
    }

    @Override
    public boolean stillValid(Player who) {
        return device == null || !block(device).isRemoved() && block(device).getLevel() == who.level() && who.canInteractWithBlock(device.getBlockPos(), 4);
    }

    private boolean mayWork(Player who) {
        return stillValid(who) && !who.isSpectator() && who.getAbilities().mayBuild && who.level().mayInteract(who, device.getBlockPos());
    }

    @Override
    public void act(ServerPlayer who, ScenePayloads.Act act) {
        written = null;
        if (!mayWork(who)) return;
        if (!getCarried().isEmpty()) hand(who, getCarried());
        else device.act(who, new Panel.Action(act.part(), act.button(), act.arg()));
    }

    private int hand(ServerPlayer who, ItemStack stack) {
        if (!device.takes(stack)) return 0;
        int before = stack.getCount();
        useInWorld(who, stack, device.getBlockPos(), Direction.UP);
        return before - stack.getCount();
    }

    @Override
    protected int feed(ServerPlayer who, ItemStack stack) {
        written = null;
        return mayWork(who) ? hand(who, stack) : 0;
    }

    @Override
    protected boolean claims(ItemStack stack) {
        return device != null && device.takes(stack);
    }
}
