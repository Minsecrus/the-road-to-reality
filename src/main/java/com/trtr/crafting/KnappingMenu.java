package com.trtr.crafting;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Predicate;
import java.util.function.Supplier;

import com.trtr.TRTRItems;
import com.trtr.TRTRMenus;
import com.trtr.handwork.Sherds;
import com.trtr.haulage.Carried;
import com.trtr.scene.KnapModule;
import com.trtr.scene.Knapped;
import com.trtr.scene.SceneMenu;
import com.trtr.scene.ScenePayloads;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/**
 * 打制燧石：手里的一块放到皮垫上，照着轮廓从边上一片片敲掉多余的，敲准了成品直接进背包。手法和刻范台一样（{@link com.trtr.scene.MoldMenu}），
 * 只是石头敲掉的接不回去：打偏了改打一件还容得下的小件，什么都打不成的剩一把碎片。
 * <p>台上的那块从手里拿走了一件，关掉界面时打到哪里就带着哪里的样子还回去。客户端只说敲的是哪一格，成不成由这里判。
 */
public final class KnappingMenu extends SceneMenu {
    /** 部件号。样式栏的第 i 种是 STYLE + i；STONE 的 arg 是敲哪一格。 */
    public static final int STONE = 0, HAMMER = 1, HORN = 2, CHIPS = 3, SPARE = 4, STYLE = 16;

    /** 一种可打制的形状。byproduct 是边角料出的小件，可为空。 */
    public record Shape(String id, int mask, Supplier<ItemStack> result, Supplier<ItemStack> byproduct) {}

    private static final List<Shape> SHAPES = new CopyOnWriteArrayList<>(List.of(
            new Shape("blade", KnappingPattern.BLADE, () -> new ItemStack(TRTRItems.FLINT_BLADE.get()), () -> ItemStack.EMPTY)));
    private static volatile Predicate<ItemStack> undoTool = stack -> false;

    /** 扩展点：模块登记新的打制形状。序号 0 永远是刃。 */
    public static void registerShape(Shape shape) {
        SHAPES.add(shape);
    }

    /** 扩展点：带着这种物品（压制剥片器）时，每块燧石允许撤销一次（docs/020）。 */
    public static void setUndoTool(Predicate<ItemStack> tool) {
        undoTool = tool;
    }

    public static boolean isUndoTool(ItemStack stack) {
        return undoTool.test(stack);
    }

    public static List<Shape> shapes() {
        return List.copyOf(SHAPES);
    }

    private final InteractionHand hand;
    private ItemStack material = ItemStack.EMPTY;
    private int mask = KnappingPattern.FULL, previous = -1, shape, made = -1;
    private boolean undone;

    public KnappingMenu(int id, Inventory inventory) {
        super(TRTRMenus.KNAPPING.get(), id, inventory);
        hand = InteractionHand.MAIN_HAND;
    }

    /** 服务端：把这只手里的一块燧石放到垫上。 */
    public KnappingMenu(int id, Inventory inventory, InteractionHand hand) {
        super(TRTRMenus.KNAPPING.get(), id, inventory);
        this.hand = hand;
        lay(inventory.player.getItemInHand(hand));
    }

    public static boolean isFlint(ItemStack stack) {
        return stack.is(TRTRItems.FLINT.get()) || stack.is(Items.FLINT);
    }

    public static void open(Player player, InteractionHand hand) {
        if (player instanceof ServerPlayer server && isFlint(player.getItemInHand(hand))) {
            server.openMenu(new SimpleMenuProvider((id, inventory, ignored) -> new KnappingMenu(id, inventory, hand), Component.translatable("menu.trtr.knapping")));
        }
    }

    // ---- 两边都看得到的

    public boolean hasMaterial() {
        return !material.isEmpty();
    }

    public int mask() {
        return mask;
    }

    public int shapeIndex() {
        return Math.clamp(shape, 0, SHAPES.size() - 1);
    }

    public Shape shape() {
        return SHAPES.get(shapeIndex());
    }

    /** 刚打成的那一件是第几种形状，垫上还空着时看得到；没有是 −1。 */
    public int made() {
        return made;
    }

    /** 这块燧石撤销得回上一片：带着压制剥片器，机会还没用掉。 */
    public boolean canUndo() {
        return hasMaterial() && previous >= 0 && !undone && carries(undoTool);
    }

    public boolean undoSpent() {
        return undone;
    }

    /** 此刻垫上的燧石还打得出第 index 种形状。 */
    public boolean leaves(int index) {
        return !hasMaterial() || !KnappingPattern.ruined(mask, SHAPES.get(index).mask());
    }

    /** 哪一种都打不成了。 */
    public boolean scrap() {
        for (int i = 0; i < SHAPES.size(); i++) if (leaves(i)) return false;
        return true;
    }

    // ---- 状态

    @Override
    protected CompoundTag describe() {
        CompoundTag tag = new CompoundTag();
        tag.putBoolean("material", hasMaterial());
        tag.putInt("mask", mask);
        tag.putInt("previous", previous);
        tag.putInt("shape", shape);
        tag.putInt("made", made);
        tag.putBoolean("undone", undone);
        return tag;
    }

    @Override
    protected void stateChanged() {
        CompoundTag tag = state();
        material = tag.getBoolean("material") ? new ItemStack(TRTRItems.FLINT.get()) : ItemStack.EMPTY;
        mask = tag.getInt("mask");
        previous = tag.getInt("previous");
        shape = tag.getInt("shape");
        made = tag.getInt("made");
        undone = tag.getBoolean("undone");
    }

    // ---- 动作

    @Override
    public void act(ServerPlayer who, ScenePayloads.Act act) {
        int part = act.part();
        if (part == STONE) {
            chip(who, act.arg());
        } else if (part == SPARE && !hasMaterial()) {
            if (!getCarried().isEmpty()) lay(getCarried()); else layFromPack();
        } else if (part == HORN && canUndo()) {
            mask = previous;
            previous = -1;
            undone = true;
            sound(1.1F);
        } else if (part == CHIPS && hasMaterial() && mask != KnappingPattern.FULL) {
            material = ItemStack.EMPTY;
            give(who, Sherds.flint());
            sound(0.8F);
        } else if (part >= STYLE && part < STYLE + SHAPES.size() && leaves(part - STYLE)) {
            shape = part - STYLE;
            finish(who);
        }
    }

    /** 敲一格：只有露在边上的敲得下来，打不成眼下这种形状的石头也不再往下敲。 */
    private void chip(ServerPlayer who, int cell) {
        if (!hasMaterial() || KnappingPattern.ruined(mask, shape().mask()) || !KnappingPattern.canChip(mask, cell)) return;
        previous = mask;
        mask &= ~(1 << cell);
        sound(1.4F);
        finish(who);
    }

    private void finish(ServerPlayer who) {
        if (!hasMaterial() || !KnappingPattern.complete(mask, shape().mask())) return;
        material = ItemStack.EMPTY;
        made = shapeIndex();
        give(who, shape().result().get());
        ItemStack extra = shape().byproduct().get();
        if (!extra.isEmpty()) give(who, extra);
    }

    @Override
    protected boolean claims(ItemStack stack) {
        return isFlint(stack);
    }

    @Override
    protected int feed(ServerPlayer who, ItemStack stack) {
        return lay(stack) ? 1 : 0;
    }

    private boolean lay(ItemStack from) {
        if (hasMaterial() || !isFlint(from)) return false;
        material = player.hasInfiniteMaterials() ? from.copyWithCount(1) : from.split(1);
        Knapped begun = material.get(KnapModule.KNAPPED.get());
        mask = begun == null ? KnappingPattern.FULL : begun.mask();
        undone = begun != null && begun.undone();
        previous = made = -1;
        for (int i = 0; begun != null && i < SHAPES.size(); i++) if (SHAPES.get(i).id().equals(begun.shape())) shape = i;
        return true;
    }

    private void layFromPack() {
        for (Slot slot : slots) {
            if (!lay(slot.getItem())) continue;
            if (slot.getItem().isEmpty()) slot.set(ItemStack.EMPTY); else slot.setChanged();
            return;
        }
    }

    private void sound(float pitch) {
        player.level().playSound(null, player.blockPosition(), SoundEvents.STONE_HIT, SoundSource.PLAYERS, 0.5F, pitch);
    }

    /** 见 {@link Carried#give}。 */
    public static void give(Player player, ItemStack stack) {
        Carried.give(player, stack);
    }

    @Override
    public void removed(Player who) {
        super.removed(who);
        if (!(who instanceof ServerPlayer server) || !hasMaterial()) return;
        ItemStack left = material;
        boolean whole = mask == KnappingPattern.FULL, lost = scrap();
        material = ItemStack.EMPTY;
        if (whole && server.hasInfiniteMaterials()) return;
        if (lost) left = Sherds.flint();
        else if (whole) left.remove(KnapModule.KNAPPED.get());
        else left.set(KnapModule.KNAPPED.get(), new Knapped(shape().id(), mask, undone));
        if (server.isAlive() && !server.hasDisconnected() && server.getItemInHand(hand).isEmpty()) server.setItemInHand(hand, left);
        else give(server, left);
    }

    @Override
    public boolean stillValid(Player who) {
        return who == player && who.isAlive();
    }
}
