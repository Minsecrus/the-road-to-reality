package com.trtr.scene;

import com.trtr.fluid.FluidItems;
import com.trtr.semiconductor.RectifyingColumnBlockEntity;
import com.trtr.semiconductor.SemiconductorModule;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;

/** 精馏柱界面的服务端一半：点一格换一档回流；容器点釜是倒进、舀出；空瓶放进接收架，空手取走接满的。 */
public final class RectifyMenu extends SceneMenu {
    public static final int REFLUX = 0, POT = 1, RECEIVER = 2, COLUMN = 3, HEAT = 4, CHART = 5;

    private static final int GLANCE_TICKS = 5;

    private final RectifyingColumnBlockEntity column;
    private RectifyState seen = RectifyState.NONE;
    private CompoundTag written;
    private int sinceWritten, refusals, refused;

    /** 客户端：柱子在哪里由服务端管，这里只有发过来的状态。 */
    public RectifyMenu(int id, Inventory inventory) {
        this(id, inventory, null);
    }

    public RectifyMenu(int id, Inventory inventory, RectifyingColumnBlockEntity column) {
        super(ShaftModule.RECTIFYING_COLUMN.get(), id, inventory);
        this.column = column;
    }

    public static boolean open(Player player, RectifyingColumnBlockEntity column) {
        ServerPlayer server = viewer(player);
        if (server == null) return false;
        server.openMenu(new SimpleMenuProvider((id, inventory, who) -> new RectifyMenu(id, inventory, column), column.getBlockState().getBlock().getName()));
        return true;
    }

    @Override
    protected CompoundTag describe() {
        if (written == null || ++sinceWritten >= GLANCE_TICKS) {
            written = RectifyState.of(column).write();
            written.putInt("refusals", refusals);
            written.putInt("refused", refused);
            sinceWritten = 0;
        }
        return written;
    }

    @Override
    protected void stateChanged() {
        seen = RectifyState.read(state());
    }

    public RectifyState column() {
        return column == null ? seen : RectifyState.of(column);
    }

    public int refusals() {
        return state().getInt("refusals");
    }

    public int refused() {
        return state().getInt("refused");
    }

    @Override
    public boolean stillValid(Player who) {
        return column == null || !column.isRemoved() && column.getLevel() == who.level() && who.canInteractWithBlock(column.getBlockPos(), 4);
    }

    private boolean mayWork(Player who) {
        return stillValid(who) && !who.isSpectator() && who.getAbilities().mayBuild && who.level().mayInteract(who, column.getBlockPos());
    }

    private void refuse(int part) {
        refusals++;
        refused = part;
    }

    @Override
    public void act(ServerPlayer who, ScenePayloads.Act act) {
        written = null;
        if (!mayWork(who)) return;
        ItemStack held = getCarried();
        switch (act.part()) {
            case REFLUX -> {
                column.setReflux(act.arg());
                column.getLevel().playSound(null, column.getBlockPos(), SoundEvents.LEVER_CLICK, SoundSource.BLOCKS, 0.5F, 1.2F);
            }
            case POT -> {
                if (!held.isEmpty() && FluidItems.capacity(held) > 0) useInWorld(who, held, column.getBlockPos(), Direction.UP);
            }
            case RECEIVER -> {
                if (held.isEmpty() ? !column.collect(who) : bottles(who, held, act.button() == 1) == 0) refuse(RECEIVER);
            }
            default -> { }
        }
    }

    private int bottles(ServerPlayer who, ItemStack stack, boolean one) {
        int put = 0;
        while (stack.is(SemiconductorModule.REAGENT_BOTTLE.get()) && !stack.isEmpty() && (!one || put == 0) && column.insertItem(stack.copyWithCount(1), false)) {
            stack.consume(1, who);
            put++;
            if (who.hasInfiniteMaterials()) break;
        }
        return put;
    }

    @Override
    protected boolean claims(ItemStack stack) {
        return stack.is(SemiconductorModule.REAGENT_BOTTLE.get());
    }

    @Override
    protected int feed(ServerPlayer who, ItemStack stack) {
        written = null;
        return mayWork(who) ? bottles(who, stack, false) : 0;
    }
}
