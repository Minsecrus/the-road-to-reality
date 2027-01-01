package com.trtr.crafting;

import com.trtr.TRTRItems;
import com.trtr.TRTRMenus;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.SimpleContainerData;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/** The server owns the shape and escrows one flint; replayed or forged button packets cannot create items. */
public final class KnappingMenu extends AbstractContainerMenu {
    public static final int NEW_FLINT = 25;
    /** 撤销上一次剥片：需要压制剥片器（角），每块燧石一次（docs/020）。 */
    public static final int UNDO = 26;
    /** 选择形状：SELECT_SHAPE + 形状序号。只在燧石还没动过时有效。 */
    public static final int SELECT_SHAPE = 32;

    /** 一种可打制的形状。byproduct 是边角料出的小件，可为空。 */
    public record Shape(String id, int mask, java.util.function.Supplier<ItemStack> result,
            java.util.function.Supplier<ItemStack> byproduct) {}

    private static final java.util.List<Shape> SHAPES = new java.util.concurrent.CopyOnWriteArrayList<>(java.util.List.of(
            new Shape("blade", KnappingPattern.BLADE, () -> new ItemStack(TRTRItems.FLINT_BLADE.get()), () -> ItemStack.EMPTY)));
    private static volatile java.util.function.Predicate<ItemStack> undoTool = stack -> false;

    /** 扩展点：模块登记新的打制形状。序号 0 永远是刃。 */
    public static void registerShape(Shape shape) {
        SHAPES.add(shape);
    }

    /** 扩展点：背包里有这种物品（压制剥片器）时允许撤销一次。 */
    public static void setUndoTool(java.util.function.Predicate<ItemStack> tool) {
        undoTool = tool;
    }

    public static java.util.List<Shape> shapes() {
        return java.util.List.copyOf(SHAPES);
    }

    private final Player owner;
    private final SimpleContainerData data = new SimpleContainerData(4);
    private ItemStack material = ItemStack.EMPTY;
    private int previousMask = -1;

    public KnappingMenu(int id, Inventory inventory) {
        super(TRTRMenus.KNAPPING.get(), id);
        owner = inventory.player;
        data.set(0, KnappingPattern.FULL);
        addDataSlots(data);
    }

    public KnappingMenu(int id, Inventory inventory, InteractionHand hand) {
        this(id, inventory);
        ItemStack source = owner.getItemInHand(hand);
        if (isFlint(source)) {
            material = owner.hasInfiniteMaterials() ? source.copyWithCount(1) : source.split(1);
            data.set(1, 1);
        }
    }

    public static boolean isFlint(ItemStack stack) {
        return stack.is(TRTRItems.FLINT.get()) || stack.is(Items.FLINT);
    }

    public static void open(Player player, InteractionHand hand) {
        if (player instanceof ServerPlayer server && isFlint(player.getItemInHand(hand))) {
            server.openMenu(new SimpleMenuProvider(
                    (id, inventory, ignored) -> new KnappingMenu(id, inventory, hand),
                    Component.translatable("menu.trtr.knapping")));
        }
    }

    public int mask() { return data.get(0); }
    public boolean hasMaterial() { return data.get(1) == 1; }
    public int shapeIndex() { return Math.max(0, Math.min(SHAPES.size() - 1, data.get(2))); }
    public Shape shape() { return SHAPES.get(shapeIndex()); }
    public int target() { return shape().mask(); }
    /** 这块燧石的撤销机会用掉了没有。 */
    public boolean undoSpent() { return data.get(3) == 1; }

    private boolean hasUndoTool(Player player) {
        for (int i = 0; i < player.getInventory().getContainerSize(); i++) {
            if (undoTool.test(player.getInventory().getItem(i))) return true;
        }
        return false;
    }

    @Override
    public boolean clickMenuButton(Player player, int button) {
        if (player.level().isClientSide() || !stillValid(player)) return false;
        if (button == NEW_FLINT) {
            if (hasMaterial() && mask() == KnappingPattern.FULL) return false;
            for (int i = 0; i < player.getInventory().getContainerSize(); i++) {
                ItemStack source = player.getInventory().getItem(i);
                if (isFlint(source)) {
                    sweep(player);
                    material = player.hasInfiniteMaterials() ? source.copyWithCount(1) : source.split(1);
                    data.set(0, KnappingPattern.FULL);
                    data.set(1, 1);
                    data.set(3, 0);
                    previousMask = -1;
                    broadcastChanges();
                    return true;
                }
            }
            player.displayClientMessage(Component.translatable("message.trtr.knapping_no_flint"), true);
            return false;
        }
        if (button >= SELECT_SHAPE && button < SELECT_SHAPE + SHAPES.size()) {
            if (hasMaterial() && mask() != KnappingPattern.FULL) return false;
            data.set(2, button - SELECT_SHAPE);
            broadcastChanges();
            return true;
        }
        if (button == UNDO) {
            if (!hasMaterial() || previousMask < 0 || undoSpent() || !hasUndoTool(player)) return false;
            data.set(0, previousMask);
            data.set(3, 1);
            previousMask = -1;
            broadcastChanges();
            return true;
        }
        int target = target();
        if (!hasMaterial() || KnappingPattern.ruined(mask(), target) || !KnappingPattern.canChip(mask(), button)) return false;
        previousMask = mask();
        int next = mask() & ~(1 << button);
        data.set(0, next);
        player.level().playSound(null, player.blockPosition(), SoundEvents.STONE_HIT, SoundSource.PLAYERS, 0.5F, 1.4F);
        if (KnappingPattern.complete(next, target)) {
            Shape done = shape();
            material = ItemStack.EMPTY;
            data.set(1, 0);
            previousMask = -1;
            give(player, done.result().get());
            ItemStack extra = done.byproduct().get();
            if (!extra.isEmpty()) give(player, extra);
        }
        broadcastChanges();
        return true;
    }

    /** 敲过又不要了的那块：剩一把碎片。没动过的由 {@link #removed} 原样还回去。 */
    private void sweep(Player player) {
        if (!material.isEmpty() && mask() != KnappingPattern.FULL) give(player, com.trtr.handwork.Sherds.flint());
        material = ItemStack.EMPTY;
    }

    /** 放进随身，装不下就掉在脚边。人死了或者断了线，随身已经掉完、存好了，再放进去就没了：也掉在脚边。 */
    public static void give(Player player, ItemStack stack) {
        boolean here = player.isAlive() && !(player instanceof ServerPlayer server && server.hasDisconnected());
        if (here && com.trtr.forge.HotItems.scalds(player, stack)) {
            com.trtr.forge.HotItems.grip(player, stack); // 烫手的用钳子夹，夹不下的搁在地上凉着
            if (!stack.isEmpty()) player.drop(stack, false);
            return;
        }
        if (!here || !player.getInventory().add(stack)) player.drop(stack, false);
    }

    @Override
    public void removed(Player player) {
        super.removed(player);
        if (!player.level().isClientSide() && mask() == KnappingPattern.FULL && !material.isEmpty()
                && !player.hasInfiniteMaterials()) {
            give(player, material);
        } else if (!player.level().isClientSide()) {
            sweep(player);
        }
        material = ItemStack.EMPTY;
        data.set(1, 0);
    }

    @Override public boolean stillValid(Player player) { return player == owner && player.isAlive(); }
    @Override public ItemStack quickMoveStack(Player player, int index) { return ItemStack.EMPTY; }
}
