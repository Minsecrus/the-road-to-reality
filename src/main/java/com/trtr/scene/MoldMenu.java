package com.trtr.scene;

import java.util.Arrays;
import java.util.BitSet;
import java.util.List;

import com.trtr.TRTRItems;
import com.trtr.TRTRItems.CastShape;
import com.trtr.crafting.MoldClay;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

/**
 * 刻范：手里的一块湿范坯放到面前，照着轮廓刮、补、抹平，或者拿现物压一下，刮准了取下一件生范。
 * 客户端送来的只是笔走过的路；泥刮成什么样、算不算成，都由这里重放、判定。
 * <p>台上的那块从手里拿走了一件，关掉界面时连刮痕一起还回去。
 */
public final class MoldMenu extends SceneMenu {
    /** 部件号。样式栏的第 i 种是 STYLE + i。 */
    public static final int CLAY = 0, SCRAPER = 1, LUMP = 2, PADDLE = 3, SPARE = 4, STYLE = 16;

    /**
     * 能刻的形状：{@link CastShape} 里能直接脱模、{@link MoldArt} 里画得出轮廓的。
     * 聚落模块的币范不在内：币面的花纹要拿尖刃刻，这里的刮刀一刀就比花纹宽。它本来就是范坯配燧石片合成，不缺样板。
     */
    public static final List<CastShape> STYLES = Arrays.stream(CastShape.values()).filter(shape -> shape.open() && MoldArt.knows(shape.key())).toList();

    private final InteractionHand hand;
    private ItemStack blank = ItemStack.EMPTY;
    private MoldClay clay = new MoldClay();
    private CastShape shape = STYLES.getFirst();
    /** 最后收到的那一笔的编号：客户端靠它知道哪些笔已经算进来了。 */
    private int stroke;
    private int changes;

    public MoldMenu(int id, Inventory inventory) {
        this(id, inventory, InteractionHand.MAIN_HAND);
    }

    private MoldMenu(int id, Inventory inventory, InteractionHand hand) {
        super(MoldModule.MENU.get(), id, inventory);
        this.hand = hand;
    }

    /** 服务端：把这只手里的一块湿范坯放到台上。 */
    public static MoldMenu lay(int id, Inventory inventory, InteractionHand hand) {
        MoldMenu menu = new MoldMenu(id, inventory, hand);
        menu.lay(inventory.player.getItemInHand(hand));
        return menu;
    }

    public static void open(ServerPlayer player, InteractionHand hand) {
        player.openMenu(new SimpleMenuProvider((id, inventory, who) -> lay(id, inventory, hand), Component.translatable("item.trtr.mold_blank")));
    }

    public static CastShape style(String key) {
        for (CastShape shape : STYLES) if (shape.key().equals(key)) return shape;
        return STYLES.getFirst();
    }

    // ---- 两边都看得到的

    public boolean hasBlank() {
        return !blank.isEmpty();
    }

    public CastShape shape() {
        return shape;
    }

    /** 泥面的一份拷贝；客户端是服务端上次说的样子。 */
    public MoldClay clay() {
        return clay.copy();
    }

    public boolean finished() {
        return hasBlank() && clay.fit(outline()).good();
    }

    public BitSet outline() {
        return MoldArt.outline(shape.key());
    }

    /** 服务端已经算进去的最后一笔。 */
    public int lastStroke() {
        return stroke;
    }

    /** 客户端：收到过几次新状态。 */
    public int changes() {
        return changes;
    }

    // ---- 状态

    @Override
    protected CompoundTag describe() {
        CompoundTag tag = new CompoundTag();
        tag.putBoolean("blank", hasBlank());
        tag.putString("shape", shape.key());
        tag.putLongArray("dug", clay.dug().toLongArray());
        tag.putInt("stroke", stroke);
        return tag;
    }

    @Override
    protected void stateChanged() {
        CompoundTag tag = state();
        blank = tag.getBoolean("blank") ? new ItemStack(TRTRItems.MOLD_BLANK.get()) : ItemStack.EMPTY;
        shape = style(tag.getString("shape"));
        clay = new MoldClay(BitSet.valueOf(tag.getLongArray("dug")));
        stroke = tag.getInt("stroke");
        changes++;
    }

    // ---- 动作

    /** 一笔：data 是 {@link com.trtr.crafting.MoldStroke} 的字节，button 1 是补，arg 是客户端给这一笔的编号。其余的是点一下。 */
    @Override
    public void act(ServerPlayer player, ScenePayloads.Act act) {
        int part = act.part();
        if (part == CLAY && act.data().length > 0) {
            stroke = act.arg();
            if (!hasBlank()) return;
            MoldClay before = clay.copy();
            clay.stroke(act.data(), act.button() == 1);
            if (!clay.equals(before)) sound(act.button() == 1 ? SoundEvents.MUD_STEP : SoundEvents.MUD_HIT, 0.4F);
        } else if (part == CLAY && hasBlank()) {
            if (!getCarried().isEmpty()) press(getCarried());
            else if (finished()) take(player);
        } else if (part == CLAY || part == SPARE) {
            if (!getCarried().isEmpty()) lay(getCarried()); else layFromPack();
        } else if (part == PADDLE && !clay.untouched()) {
            clay.smooth();
            sound(SoundEvents.MUD_PLACE, 0.5F);
        } else if (part >= STYLE && part < STYLE + STYLES.size()) {
            shape = STYLES.get(part - STYLE);
        }
    }

    /** Shift 点范坯是放上台，点样板是压一下（样板还在原处）。 */
    @Override
    protected int feed(ServerPlayer player, ItemStack stack) {
        return lay(stack) || press(stack) ? 1 : 0;
    }

    private boolean lay(ItemStack from) {
        if (hasBlank() || !from.is(TRTRItems.MOLD_BLANK.get())) return false;
        blank = from.split(1);
        CarvedClay carved = blank.get(MoldModule.CARVED_CLAY.get());
        clay = carved == null ? new MoldClay() : new MoldClay(carved.dug());
        if (carved != null) shape = carved.cast();
        return true;
    }

    private void layFromPack() {
        for (Slot slot : slots) {
            if (!lay(slot.getItem())) continue;
            if (slot.getItem().isEmpty()) slot.set(ItemStack.EMPTY); else slot.setChanged();
            return;
        }
    }

    private boolean press(ItemStack pattern) {
        CastShape pressed = CastShape.ofPattern(pattern);
        if (pressed == null || !hasBlank() || !clay.press(MoldArt.outline(pressed.key()))) return false;
        shape = pressed;
        sound(SoundEvents.MUD_PLACE, 0.7F);
        return true;
    }

    private void take(ServerPlayer player) {
        clay.smooth();
        ItemStack carved = com.trtr.clay.Clays.shaped(blank, new ItemStack(shape.rawMold()), player.level(), player.blockPosition());
        if (!player.hasInfiniteMaterials()) blank = ItemStack.EMPTY;
        give(player, carved);
        sound(SoundEvents.MUD_BREAK, 0.7F);
    }

    private void sound(SoundEvent sound, float volume) {
        player.level().playSound(null, player.blockPosition(), sound, SoundSource.PLAYERS, volume, 1.1F);
    }

    @Override
    public void removed(Player who) {
        super.removed(who);
        if (!(who instanceof ServerPlayer server) || !hasBlank()) return;
        ItemStack left = blank;
        blank = ItemStack.EMPTY;
        if (clay.untouched()) left.remove(MoldModule.CARVED_CLAY.get());
        else left.set(MoldModule.CARVED_CLAY.get(), new CarvedClay(shape.key(), clay.dug()));
        if (server.isAlive() && !server.hasDisconnected() && server.getItemInHand(hand).isEmpty()) server.setItemInHand(hand, left);
        else give(server, left);
    }

    @Override
    public boolean stillValid(Player who) {
        return who == player && who.isAlive();
    }
}
