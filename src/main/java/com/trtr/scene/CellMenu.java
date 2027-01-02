package com.trtr.scene;

import com.trtr.component.Compositions;
import com.trtr.electric.CellBlockEntity;
import com.trtr.electric.ElectricBlock;
import com.trtr.fluid.FluidItems;
import com.trtr.fluid.VesselBlockEntity;
import net.minecraft.core.BlockPos;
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
 * 电解槽界面的服务端一半。手法：
 * <ul>
 * <li>电流那道推子松手就换档，一整排一起换；别的三道只是试，松手弹回，这里收不到。
 * <li>槽：拿着阳极、盐、汞、工件点它就放进去；拿着桶、溶得进水的东西，是对着下面那只容器用。空手点它取产物。
 * </ul>
 */
public final class CellMenu extends SceneMenu {
    /** 部件号。0～3 是四道推子。 */
    public static final int BUS = 4, TANK = 5, RESULT = 6;

    private static final int GLANCE_TICKS = 5;

    private final CellBlockEntity cell;
    private CellState seen = CellState.NONE;
    private CompoundTag written;
    private int sinceWritten, refusals, refused;

    /** 客户端：槽在哪里由服务端管，这里只有发过来的状态。 */
    public CellMenu(int id, Inventory inventory) {
        this(id, inventory, null);
    }

    public CellMenu(int id, Inventory inventory, CellBlockEntity cell) {
        super(ShaftModule.CELL.get(), id, inventory);
        this.cell = cell;
    }

    public static boolean open(Player player, CellBlockEntity cell) {
        ServerPlayer server = viewer(player);
        if (server == null) return false;
        server.openMenu(new SimpleMenuProvider((id, inventory, who) -> new CellMenu(id, inventory, cell), cell.getBlockState().getBlock().getName()));
        return true;
    }

    // ---- 状态

    @Override
    protected CompoundTag describe() {
        if (written == null || ++sinceWritten >= GLANCE_TICKS) {
            written = cell().write(player.registryAccess());
            written.putInt("refusals", refusals);
            written.putInt("refused", refused);
            sinceWritten = 0;
        }
        return written;
    }

    @Override
    protected void stateChanged() {
        seen = CellState.read(state(), player.registryAccess());
    }

    public CellState cell() {
        return cell == null ? seen : com.trtr.knowledge.Senses.askedBy(player, () -> CellState.of(cell, player));
    }

    public int refusals() {
        return state().getInt("refusals");
    }

    public int refused() {
        return state().getInt("refused");
    }

    @Override
    public boolean stillValid(Player who) {
        return cell == null || !cell.isRemoved() && cell.getLevel() == who.level() && who.canInteractWithBlock(cell.getBlockPos(), 4);
    }

    // ---- 动作

    private boolean mayWork(Player who, BlockPos at) {
        return stillValid(who) && !who.isSpectator() && who.getAbilities().mayBuild && who.level().mayInteract(who, at) && who.canInteractWithBlock(at, 4);
    }

    private void refuse(int part) {
        refusals++;
        refused = part;
    }

    @Override
    public void act(ServerPlayer who, ScenePayloads.Act act) {
        written = null;
        if (!mayWork(who, cell.getBlockPos())) return;
        ItemStack held = getCarried();
        switch (act.part()) {
            case CellState.CURRENT -> {
                cell.setRowRating(act.arg());
                cell.getLevel().playSound(null, cell.getBlockPos(), SoundEvents.LEVER_CLICK, SoundSource.BLOCKS, 0.5F, 0.6F + 0.1F * cell.rating());
            }
            case TANK -> {
                if (held.isEmpty()) {
                    if (!cell.collect(who)) refuse(TANK);
                } else if (put(who, held, act.button() == 1) == 0) {
                    refuse(TANK);
                }
            }
            default -> { }
        }
    }

    /** 往槽里放，放不进槽的试下面的容器。返回用掉几件。 */
    private int put(ServerPlayer who, ItemStack stack, boolean one) {
        boolean plates = cell.wants(stack);
        VesselBlockEntity vessel = cell.kind().molten() ? null : cell.vessel();
        if (!plates && (vessel == null || !pours(stack) || !mayWork(who, vessel.getBlockPos()))) return 0;
        ItemStack part = one ? stack.split(1) : stack;
        int before = part.getCount(), had;
        do {
            had = part.getCount();
            if (plates) useInWorld(who, part, cell.getBlockPos(), cell.getBlockState().getValue(ElectricBlock.FACING));
            else useInWorld(who, part, vessel.getBlockPos(), Direction.UP);
        } while (!part.isEmpty() && part.getCount() < had);
        int used = before - part.getCount();
        if (one && !part.isEmpty()) stack.grow(1);
        return who.hasInfiniteMaterials() ? Math.max(1, used) : used;
    }

    /** 倒得进电解液里的：桶，溶得进水的料。 */
    public static boolean pours(ItemStack stack) {
        return FluidItems.capacity(stack) > 0 || stack.is(net.minecraft.world.item.Items.WATER_BUCKET) || !Compositions.of(stack).isEmpty();
    }

    @Override
    protected boolean claims(ItemStack stack) {
        return cell != null && cell.wants(stack);
    }

    @Override
    protected int feed(ServerPlayer who, ItemStack stack) {
        written = null;
        return mayWork(who, cell.getBlockPos()) && cell.wants(stack) ? put(who, stack, false) : 0;
    }
}
