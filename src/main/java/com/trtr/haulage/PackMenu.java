package com.trtr.haulage;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

/**
 * 背包单独的界面：随身 36 格、背部栏、背包的格子。背着的按键打开，拿在手里的右键打开。
 * 手里的那只一离手界面就关上，此后的点击一概不算，免得同一刻里把东西取两遍。
 */
public final class PackMenu extends AbstractContainerMenu {
    private static final int BACK = 36, PACK = 37;

    private final Player player;
    private final Container pack;
    /** 打开的是哪只手里的背包；背着的为 null。 */
    private final InteractionHand hand;
    private final ItemStack held;

    private PackMenu(int id, Inventory inventory, InteractionHand hand, Container inside) {
        super(HaulageModule.PACK_MENU.get(), id);
        this.player = inventory.player;
        this.hand = hand;
        this.held = hand == null ? ItemStack.EMPTY : player.getItemInHand(hand);
        for (int slot = 0; slot < 36; slot++) {
            addSlot(new Slot(inventory, slot, 0, 0) {
                @Override
                public boolean mayPickup(Player who) {
                    return getContainerSlot() != heldSlot();
                }
            });
        }
        addSlot(new BackSlot(player, 0, 0));
        List<PackSlot> slots = PackSlot.all(player);
        if (inside != null) {
            slots = new ArrayList<>();
            for (int slot = 0; slot < inside.getContainerSize(); slot++) slots.add(new PackSlot(inside, slot, 0, 0));
        }
        slots.forEach(this::addSlot);
        pack = slots.getFirst().container;
    }

    static PackMenu read(int id, Inventory inventory, RegistryFriendlyByteBuf buffer) {
        int held = buffer.readVarInt();
        return held == 0 ? new PackMenu(id, inventory, null, null)
                : new PackMenu(id, inventory, buffer.readEnum(InteractionHand.class), new SimpleContainer(held));
    }

    static void openWorn(ServerPlayer player) {
        ItemStack worn = WornPack.get(player);
        if (worn.isEmpty() || player.isSpectator()) return;
        player.openMenu(new SimpleMenuProvider((id, inventory, opener) -> new PackMenu(id, inventory, null, null), worn.getHoverName()),
                buffer -> buffer.writeVarInt(0));
    }

    static void openHeld(ServerPlayer player, InteractionHand hand) {
        ItemStack held = player.getItemInHand(hand);
        PackContainer inside = PackContainer.spare(player, held);
        player.openMenu(new SimpleMenuProvider((id, inventory, opener) -> new PackMenu(id, inventory, hand, inside), held.getHoverName()),
                buffer -> buffer.writeVarInt(inside.getContainerSize()).writeEnum(hand));
    }

    private int heldSlot() {
        return hand == null ? -1 : hand == InteractionHand.MAIN_HAND ? player.getInventory().selected : Inventory.SLOT_OFFHAND;
    }

    public List<Slot> mainSlots() {
        return slots.subList(0, BACK);
    }

    public BackSlot backSlot() {
        return (BackSlot) slots.get(BACK);
    }

    public List<PackSlot> packSlots() {
        return slots.subList(PACK, slots.size()).stream().map(PackSlot.class::cast).toList();
    }

    @Override
    public boolean stillValid(Player who) {
        return who == player && who.isAlive() && (hand == null || who.level().isClientSide() || who.getItemInHand(hand) == held);
    }

    @Override
    public void clicked(int slot, int button, ClickType type, Player who) {
        if (!stillValid(who) || type == ClickType.SWAP && button == heldSlot()) return;
        super.clicked(slot, button, type, who);
    }

    @Override
    public ItemStack quickMoveStack(Player who, int index) {
        Slot slot = slots.get(index);
        ItemStack stack = slot.getItem();
        ItemStack before = stack.copy();
        if (stack.isEmpty()) return ItemStack.EMPTY;
        boolean moved = index >= BACK ? moveItemStackTo(stack, 0, BACK, false)
                : moveItemStackTo(stack, BACK, slots.size(), false)
                        || (index < 9 ? moveItemStackTo(stack, 9, BACK, false) : moveItemStackTo(stack, 0, 9, false));
        return moved ? PackSlot.taken(slot, stack, before, who) : ItemStack.EMPTY;
    }
}
