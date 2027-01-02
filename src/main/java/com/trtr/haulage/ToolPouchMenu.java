package com.trtr.haulage;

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

/** 工具袋的 9 格收纳界面：上面 1 排 9 格工具位，下面 36 格玩家物品栏。 */
public final class ToolPouchMenu extends AbstractContainerMenu {
    private static final int POUCH_SLOTS = ToolPouchItem.SLOTS;

    private final Player player;
    private final InteractionHand hand;
    private final ItemStack held;

    private ToolPouchMenu(int id, Inventory inventory, InteractionHand hand, Container inside) {
        super(HaulageModule.TOOL_POUCH_MENU.get(), id);
        this.player = inventory.player;
        this.hand = hand;
        this.held = player.getItemInHand(hand);

        for (int slot = 0; slot < POUCH_SLOTS; slot++) {
            addSlot(new Slot(inside, slot, 8 + slot * 18, 18) {
                @Override
                public boolean mayPlace(ItemStack stack) {
                    return ToolPouchItem.accepts(stack);
                }

                @Override
                public int getMaxStackSize() {
                    return 1;
                }
            });
        }
        for (int row = 0; row < 3; row++) {
            for (int col = 0; col < 9; col++) {
                int idx = col + row * 9 + 9;
                addSlot(new Slot(inventory, idx, 8 + col * 18, 50 + row * 18) {
                    @Override
                    public boolean mayPickup(Player who) {
                        return getContainerSlot() != heldSlot();
                    }
                });
            }
        }
        for (int col = 0; col < 9; col++) {
            addSlot(new Slot(inventory, col, 8 + col * 18, 108) {
                @Override
                public boolean mayPickup(Player who) {
                    return getContainerSlot() != heldSlot();
                }
            });
        }
    }

    static ToolPouchMenu read(int id, Inventory inventory, RegistryFriendlyByteBuf buffer) {
        InteractionHand hand = buffer.readEnum(InteractionHand.class);
        return new ToolPouchMenu(id, inventory, hand, new SimpleContainer(POUCH_SLOTS));
    }

    static void open(ServerPlayer player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        ToolPouchContainer inside = ToolPouchContainer.of(stack, () -> player.getItemInHand(hand), null);
        player.openMenu(new SimpleMenuProvider((id, inventory, opener) -> new ToolPouchMenu(id, inventory, hand, inside),
                stack.getHoverName()), buffer -> buffer.writeEnum(hand));
    }

    private int heldSlot() {
        return hand == InteractionHand.MAIN_HAND ? player.getInventory().selected : Inventory.SLOT_OFFHAND;
    }

    @Override
    public boolean stillValid(Player who) {
        return who == player && who.isAlive() && (who.level().isClientSide() || who.getItemInHand(hand) == held);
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
        if (stack.isEmpty()) return ItemStack.EMPTY;
        ItemStack before = stack.copy();
        int mainEnd = Math.min(slots.size(), POUCH_SLOTS + 36);
        boolean moved = index < POUCH_SLOTS
                ? moveItemStackTo(stack, POUCH_SLOTS, mainEnd, false) || (mainEnd < slots.size() && moveItemStackTo(stack, mainEnd, slots.size(), false))
                : ToolPouchItem.accepts(stack) && moveItemStackTo(stack, 0, POUCH_SLOTS, false);
        if (!moved) return ItemStack.EMPTY;
        if (stack.isEmpty()) slot.setByPlayer(ItemStack.EMPTY);
        else slot.setChanged();
        slot.onTake(who, stack);
        return before;
    }
}
