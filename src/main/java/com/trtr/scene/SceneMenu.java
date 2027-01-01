package com.trtr.scene;

import com.trtr.crafting.KnappingMenu;
import com.trtr.haulage.PackContainer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.CommonHooks;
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

    /** 这类东西归机器管：机器此刻收不下，Shift 点它也不改在格子之间挪，免得东西跳走。 */
    protected boolean claims(ItemStack stack) {
        return false;
    }

    @Override
    public ItemStack quickMoveStack(Player who, int index) {
        Slot slot = slots.get(index);
        // only the server knows what the machine takes: a guess here would throw the stack across the pack and back
        if (!slot.hasItem() || !(who instanceof ServerPlayer server)) return ItemStack.EMPTY;
        ItemStack stack = slot.getItem();
        ItemStack before = stack.copy();
        if (feed(server, stack) > 0) {
            // What the machine gave back may already lie in this slot, if the stack was used up.
            if (slot.getItem() == stack) slot.set(stack.isEmpty() ? ItemStack.EMPTY : stack); else slot.setChanged();
            return ItemStack.EMPTY; // one helping per click: what is left stays in its slot
        }
        if (claims(stack)) return ItemStack.EMPTY;
        boolean moved = index < ROWS ? moveItemStackTo(stack, ROWS, CARRIED, false) || moveItemStackTo(stack, CARRIED, slots.size(), false)
                : index < CARRIED ? moveItemStackTo(stack, 0, ROWS, false) || moveItemStackTo(stack, CARRIED, slots.size(), false)
                        : moveItemStackTo(stack, 0, CARRIED, false);
        if (!moved) return ItemStack.EMPTY;
        if (stack.isEmpty()) slot.set(ItemStack.EMPTY); else slot.setChanged();
        return stack.getCount() == before.getCount() ? ItemStack.EMPTY : before;
    }

    /** 从机器上取下来的东西：先进随身，装不下进背上的包，再不行掉在脚边。 */
    protected static void give(ServerPlayer player, ItemStack stack) {
        if (!stack.isEmpty()) KnappingMenu.give(player, stack);
    }

    /**
     * 照世界里的样子用一下：把这一摞临时放到手上，对着机器的这一面右键。规则、事件、配料单记录都是世界里那一套，
     * 界面里不另写。stack 当场被扣；要用空手就给 EMPTY。没有这种用法的东西什么也不发生，不会被放成方块。
     */
    protected static void useInWorld(ServerPlayer player, ItemStack stack, BlockPos pos, Direction face) {
        Inventory inventory = player.getInventory();
        ItemStack inHand = inventory.items.get(inventory.selected);
        inventory.items.set(inventory.selected, stack);
        try {
            BlockHitResult hit = new BlockHitResult(Vec3.atCenterOf(pos).relative(face, 0.5), face, pos, false);
            if (CommonHooks.onRightClickBlock(player, InteractionHand.MAIN_HAND, pos, hit).isCanceled()) return;
            BlockState state = player.serverLevel().getBlockState(pos);
            if (stack.isEmpty()) state.useWithoutItem(player.serverLevel(), player, hit);
            else state.useItemOn(stack, player.serverLevel(), player, InteractionHand.MAIN_HAND, hit);
        } finally {
            ItemStack left = inventory.items.get(inventory.selected);
            inventory.items.set(inventory.selected, inHand);
            if (left != stack) give(player, left); // something handed back landed where the used-up stack had been
        }
    }

    /** 随身、快捷栏和背包里有没有这样东西。 */
    public boolean carries(java.util.function.Predicate<ItemStack> wanted) {
        return !find(wanted).isEmpty();
    }

    /** 随身、快捷栏和背包里的第一件，没有返回 EMPTY。 */
    protected ItemStack find(java.util.function.Predicate<ItemStack> wanted) {
        if (wanted.test(getCarried())) return getCarried();
        for (Slot slot : slots) if (wanted.test(slot.getItem())) return slot.getItem();
        return ItemStack.EMPTY;
    }

    /** 换了背包，格子就对不上了：关掉重开。 */
    protected boolean samePack(Player who) {
        return PackContainer.of(who).getContainerSize() == packSize;
    }
}
