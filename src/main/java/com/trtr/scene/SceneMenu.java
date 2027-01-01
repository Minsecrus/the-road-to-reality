package com.trtr.scene;

import com.trtr.crafting.KnappingMenu;
import com.trtr.haulage.PackContainer;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * 机器界面的服务端一半。格子只有玩家自己的：随身 36 格，背着背包再加背包的格子；机器上的东西都是画出来的部件，
 * 点了就发一个 {@link ScenePayloads.Act}。机器的状态写成一个标签，变了才发给看着的人。
 * <p>手法照原版：左键拿起一摞，拿着点部件是放（左键尽量多放，右键放一件），Shift 点格子直接送进机器。
 */
public abstract class SceneMenu extends AbstractContainerMenu {
    /** 前 27 格是背包上面三行，再 9 格是快捷栏，后面是背上的包。 */
    public static final int ROWS = 27, CARRIED = 36;

    protected final Player player;
    private final int packSize;
    private CompoundTag state = new CompoundTag();

    protected SceneMenu(MenuType<?> type, int id, Inventory inventory) {
        super(type, id);
        player = inventory.player;
        for (int slot = 9; slot < 36; slot++) addSlot(new Slot(inventory, slot, 0, 0));
        for (int slot = 0; slot < 9; slot++) addSlot(new Slot(inventory, slot, 0, 0));
        PackContainer pack = PackContainer.of(player);
        packSize = pack.getContainerSize();
        for (int slot = 0; slot < packSize; slot++) {
            addSlot(new Slot(pack, slot, 0, 0) {
                @Override
                public boolean mayPlace(ItemStack stack) {
                    return pack.canPlaceItem(getContainerSlot(), stack);
                }
            });
        }
    }

    public int packSize() {
        return packSize;
    }

    // ---- 状态

    /** 服务端：界面要画的一切。每刻问一次，别在里面做重活。 */
    protected abstract CompoundTag describe();

    /** 客户端收到的最近一份；服务端是上次发出去的那份。 */
    public CompoundTag state() {
        return state;
    }

    void receive(CompoundTag fresh) {
        state = fresh;
        stateChanged();
    }

    /** 客户端：新状态到了，把它读成界面要用的样子。 */
    protected void stateChanged() {}

    @Override
    public void broadcastChanges() {
        super.broadcastChanges();
        if (player instanceof ServerPlayer server) {
            CompoundTag now = describe();
            if (!now.equals(state)) {
                state = now;
                PacketDistributor.sendToPlayer(server, new ScenePayloads.State(containerId, now));
            }
        }
    }

    // ---- 动作

    /** 服务端：玩家动了一个部件。手上拿着的是 {@link #getCarried()}。 */
    protected abstract void act(ServerPlayer player, ScenePayloads.Act act);

    /** Shift 点格子：把这一摞尽量送进机器，直接从 stack 里扣，返回送了几件。收不下就返回 0，改在随身、快捷栏和背包之间挪。 */
    protected abstract int feed(ServerPlayer player, ItemStack stack);

    @Override
    public ItemStack quickMoveStack(Player who, int index) {
        Slot slot = slots.get(index);
        // only the server knows what the machine takes: a guess here would throw the stack across the pack and back
        if (!slot.hasItem() || !(who instanceof ServerPlayer server)) return ItemStack.EMPTY;
        ItemStack stack = slot.getItem();
        ItemStack before = stack.copy();
        if (feed(server, stack) > 0) {
            slot.set(stack.isEmpty() ? ItemStack.EMPTY : stack);
            return ItemStack.EMPTY; // one helping per click: what is left stays in its slot
        }
        boolean moved = index < ROWS ? moveItemStackTo(stack, ROWS, CARRIED, false) || moveItemStackTo(stack, CARRIED, slots.size(), false)
                : index < CARRIED ? moveItemStackTo(stack, 0, ROWS, false) || moveItemStackTo(stack, CARRIED, slots.size(), false)
                        : moveItemStackTo(stack, 0, CARRIED, false);
        if (!moved) return ItemStack.EMPTY;
        if (stack.isEmpty()) slot.set(ItemStack.EMPTY); else slot.setChanged();
        return stack.getCount() == before.getCount() ? ItemStack.EMPTY : before;
    }

    /** 从机器上取下来的东西：先进随身，装不下进背上的包，再不行掉在脚边。 */
    protected static void give(ServerPlayer player, ItemStack stack) {
        boolean here = player.isAlive() && !player.hasDisconnected() && player.containerMenu instanceof SceneMenu;
        if (here && !player.getInventory().add(stack)) ((SceneMenu) player.containerMenu).moveItemStackTo(stack, CARRIED, player.containerMenu.slots.size(), false);
        if (!stack.isEmpty()) KnappingMenu.give(player, stack);
    }

    /** 随身、快捷栏和背包里有没有这样东西。 */
    public boolean carries(java.util.function.Predicate<ItemStack> wanted) {
        if (wanted.test(getCarried())) return true;
        for (Slot slot : slots) if (wanted.test(slot.getItem())) return true;
        return false;
    }

    /** 换了背包，格子就对不上了：关掉重开。 */
    protected boolean samePack(Player who) {
        return PackContainer.of(who).getContainerSize() == packSize;
    }
}
