package com.trtr.scene;

import com.trtr.reactor.PileConsoleBlockEntity;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;

/**
 * 反应堆控制台界面的服务端一半。定值那道推子松手才换档，拖着的时候只是试；红钮停堆，停了再按是复位；中子源、要照的样品放进台上的那道口。
 */
public final class PileMenu extends SceneMenu {
    public static final int SETTING = 0, SCRAM = 1, PORT = 2, PILE = 3, FAN = 4, LEDGER = 5, CHART = 6, POWER = 7, HEAT = 8;

    /** 堆每秒走一步，半秒抄一次就够。 */
    private static final int GLANCE_TICKS = 10;

    private final PileConsoleBlockEntity console;
    private PileState seen = PileState.NONE;
    private CompoundTag written;
    private int sinceWritten, refusals;

    /** 客户端：控制台在哪里由服务端管，这里只有发过来的状态。 */
    public PileMenu(int id, Inventory inventory) {
        this(id, inventory, null);
    }

    public PileMenu(int id, Inventory inventory, PileConsoleBlockEntity console) {
        super(ShaftModule.PILE.get(), id, inventory);
        this.console = console;
    }

    public static boolean open(Player player, PileConsoleBlockEntity console) {
        ServerPlayer server = viewer(player);
        if (server == null) return false;
        console.survey();
        server.openMenu(new SimpleMenuProvider((id, inventory, who) -> new PileMenu(id, inventory, console), console.getBlockState().getBlock().getName()));
        return true;
    }

    @Override
    protected CompoundTag describe() {
        if (written == null || ++sinceWritten >= GLANCE_TICKS) {
            written = PileState.of(console).write(player.registryAccess());
            written.putInt("refusals", refusals);
            sinceWritten = 0;
        }
        return written;
    }

    @Override
    protected void stateChanged() {
        seen = PileState.read(state(), player.registryAccess());
    }

    public PileState pile() {
        return console == null ? seen : PileState.of(console);
    }

    public int refusals() {
        return state().getInt("refusals");
    }

    @Override
    public boolean stillValid(Player who) {
        return console == null || !console.isRemoved() && console.getLevel() == who.level() && who.canInteractWithBlock(console.getBlockPos(), 4);
    }

    private boolean mayWork(Player who) {
        return stillValid(who) && !who.isSpectator() && who.getAbilities().mayBuild && who.level().mayInteract(who, console.getBlockPos());
    }

    @Override
    public void act(ServerPlayer who, ScenePayloads.Act act) {
        written = null;
        if (!mayWork(who)) return;
        switch (act.part()) {
            case SETTING -> {
                console.set(act.arg());
                click(1.4F);
            }
            case SCRAM -> {
                console.scram();
                click(0.8F);
            }
            case PORT -> {
                if (!getCarried().isEmpty() && put(who, getCarried()) == 0) refusals++;
            }
            default -> { }
        }
    }

    private void click(float pitch) {
        console.getLevel().playSound(null, console.getBlockPos(), SoundEvents.LEVER_CLICK, SoundSource.BLOCKS, 0.5F, pitch);
    }

    private int put(ServerPlayer who, ItemStack stack) {
        if (!console.wants(stack)) return 0;
        int before = stack.getCount();
        useInWorld(who, stack, console.getBlockPos(), Direction.UP);
        return who.hasInfiniteMaterials() ? 1 : before - stack.getCount();
    }

    @Override
    protected boolean claims(ItemStack stack) {
        return console != null && console.wants(stack);
    }

    @Override
    protected int feed(ServerPlayer who, ItemStack stack) {
        written = null;
        return mayWork(who) ? put(who, stack) : 0;
    }
}
