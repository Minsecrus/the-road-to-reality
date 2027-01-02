package com.trtr.scene;

import java.util.List;

import com.trtr.block.Bellows;
import com.trtr.block.FirewoodStackBlock;
import com.trtr.bloomery.BloomeryBlockEntity;
import com.trtr.bloomery.BloomeryModule;
import com.trtr.bloomery.FurnaceDoorBlock;
import com.trtr.component.Compositions;
import com.trtr.forge.TongsItem;
import com.trtr.forge.Workpieces;
import com.trtr.lime.FurnaceCoreBlock;
import com.trtr.multiblock.FurnaceBlockEntity;
import com.trtr.process.BloomeryRules.Kind;
import com.trtr.process.FurnaceFuel;
import com.trtr.process.MechanicalPower;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;

/**
 * 块炼炉界面的服务端一半。手法：
 * <ul>
 * <li>炉口：拿着炭、矿、熔剂，左键把眼下这一层铺满，右键放一件；Shift 点格子也是铺满一层。一层炭一层矿，轮着点就码成了料柱。
 * <li>炉缸：火把点火；炉门拆开以后点铁坯夹出来，热的要带着火钳；拿棍子是扒炉。
 * <li>风箱按住就压；炉门点一下拆开，再点堵上；出渣口要带着棍子，捅一下就放渣。
 * </ul>
 * 每一下都是照世界里的样子对着那块砖右键（{@link SceneMenu#useInWorld}），配料单照样录得下。
 */
public final class BloomeryMenu extends SceneMenu {
    /** 部件号。三个风口的风箱是 BELLOWS、BELLOWS + 1、BELLOWS + 2。 */
    public static final int COLUMN = 0, HEARTH = 1, DOOR = 2, NOTCH = 3, SCALE = 4, PROMISE = 5, BELLOWS = 8;

    private static final int GLANCE_TICKS = 5;

    private final BloomeryBlockEntity furnace;
    private BloomeryState seen = BloomeryState.NONE;
    private CompoundTag written;
    private int sinceWritten, refusals, refused;

    /** 客户端：炉子在哪里由服务端管，这里只有发过来的状态。 */
    public BloomeryMenu(int id, Inventory inventory) {
        this(id, inventory, null);
    }

    public BloomeryMenu(int id, Inventory inventory, BloomeryBlockEntity furnace) {
        super(ShaftModule.BLOOMERY.get(), id, inventory);
        this.furnace = furnace;
    }

    public static boolean open(Player player, BloomeryBlockEntity furnace) {
        ServerPlayer server = viewer(player);
        if (server == null) return false;
        server.openMenu(new SimpleMenuProvider((id, inventory, who) -> new BloomeryMenu(id, inventory, furnace), Component.translatable("block.trtr.bloomery_tap_hole")));
        return true;
    }

    // ---- 状态

    @Override
    protected CompoundTag describe() {
        if (written == null || ++sinceWritten >= GLANCE_TICKS) {
            written = BloomeryState.of(furnace, player).write();
            written.putInt("refusals", refusals);
            written.putInt("refused", refused);
            sinceWritten = 0;
        }
        return written;
    }

    @Override
    protected void stateChanged() {
        seen = BloomeryState.read(state());
    }

    public BloomeryState bloomery() {
        return furnace == null ? seen : BloomeryState.of(furnace, player);
    }

    /** 没做成的那几下的次数，和毛病出在哪个部位：客户端看见变了就让它亮一下。 */
    public int refusals() {
        return state().getInt("refusals");
    }

    public int refused() {
        return state().getInt("refused");
    }

    @Override
    public boolean stillValid(Player who) {
        return furnace == null || !furnace.isRemoved() && furnace.getLevel() == who.level() && who.canInteractWithBlock(furnace.getBlockPos(), 4) && furnace.operable();
    }

    // ---- 动作

    private boolean mayWork(Player who) {
        return stillValid(who) && !who.isSpectator() && who.getAbilities().mayBuild && who.level().mayInteract(who, furnace.getBlockPos());
    }

    private void refuse(int part) {
        refusals++;
        refused = part;
    }

    private Direction face(BlockPos part) {
        return furnace.getLevel().getBlockState(part).getValue(FurnaceCoreBlock.FACING);
    }

    private void at(ServerPlayer who, ItemStack stack, BlockPos part) {
        useInWorld(who, stack, part, face(part));
    }

    /** 能从炉口投进去的：焦炭这类别的燃料，出渣口那里不收。 */
    public static Kind kindOf(ItemStack stack) {
        FurnaceFuel fuel = FurnaceBlockEntity.fuelOf(stack);
        return fuel != null && fuel != FurnaceFuel.CHARCOAL ? null : BloomeryModule.chargeKind(stack);
    }

    @Override
    public void act(ServerPlayer who, ScenePayloads.Act act) {
        written = null;
        if (!mayWork(who)) return;
        ItemStack held = getCarried();
        BlockPos pos = furnace.getBlockPos(), door = furnace.door();
        boolean open = door != null && furnace.getLevel().getBlockState(door).getValue(FurnaceDoorBlock.OPEN);
        switch (act.part()) {
            case COLUMN -> {
                if (!held.isEmpty()) charge(who, held, act.button() == 1 ? 1 : Integer.MAX_VALUE);
            }
            case HEARTH -> {
                if (open && BloomeryBlockEntity.isPoker(held)) at(who, held, door);
                else if (furnace.hasBloom() && open && (held.isEmpty() || TongsItem.isTongs(held))) takeBloom(who, held, door);
                else if (FirewoodStackBlock.isTorch(held) || held.isEmpty() && !furnace.isLit() && furnace.shaft().layerCount() > 0) light(who, held.isEmpty() ? find(FirewoodStackBlock::isTorch) : held);
                else if (furnace.hasBloom() && !open) refuse(DOOR);
            }
            case DOOR -> {
                if (door != null && who.level().mayInteract(who, door)) FurnaceDoorBlock.swing(who.level(), door, who.level().getBlockState(door));
            }
            case NOTCH -> {
                ItemStack poker = held.isEmpty() ? find(BloomeryBlockEntity::isPoker) : held;
                boolean runs = furnace.temperature() >= com.trtr.process.BloomeryRules.SLAG_FREEZE_K && !(furnace.shaft().slag().isEmpty() && furnace.shaft().melt().isEmpty());
                if (BloomeryBlockEntity.isPoker(poker) && runs) at(who, poker, pos); else refuse(NOTCH);
            }
            default -> pump(who, act.part() - BELLOWS);
        }
    }

    @Override
    protected boolean claims(ItemStack stack) {
        return FirewoodStackBlock.isTorch(stack) || kindOf(stack) != null;
    }

    @Override
    protected int feed(ServerPlayer who, ItemStack stack) {
        written = null;
        if (!mayWork(who)) return 0;
        if (FirewoodStackBlock.isTorch(stack)) {
            light(who, stack);
            return 0;
        }
        return kindOf(stack) == null ? 0 : charge(who, stack, Integer.MAX_VALUE);
    }

    /** 把眼下这一层铺满，至多 most 件。 */
    private int charge(ServerPlayer who, ItemStack stack, int most) {
        Kind kind = kindOf(stack);
        if (kind == null) return 0;
        int wanted = Math.min(most, furnace.shaft().roomInLayer(kind, furnace.height())), before = stack.getCount();
        for (int i = 0; i < wanted && !stack.isEmpty(); i++) {
            int had = stack.getCount();
            at(who, stack, furnace.getBlockPos());
            if (stack.getCount() == had && !who.hasInfiniteMaterials()) break;
        }
        int added = before - stack.getCount();
        if (added == 0 && !who.hasInfiniteMaterials()) refuse(COLUMN);
        return added;
    }

    private void light(ServerPlayer who, ItemStack torch) {
        if (furnace.isLit()) return;
        if (FirewoodStackBlock.isTorch(torch)) at(who, torch, furnace.getBlockPos());
        if (!furnace.isLit()) refuse(furnace.shaft().burdenCarbonMol() > 0 ? HEARTH : COLUMN);
    }

    /** 热的要火钳，手里没拿就用身上带着的那把；凉透了直接拿。 */
    private void takeBloom(ServerPlayer who, ItemStack held, BlockPos door) {
        boolean hot = Workpieces.tooHotToTouch(furnace.temperature());
        ItemStack tongs = !held.isEmpty() || !hot ? held : find(BloomeryMenu::freeTongs);
        if (hot && !freeTongs(tongs)) refuse(HEARTH); else at(who, tongs, door);
    }

    public static boolean freeTongs(ItemStack stack) {
        return TongsItem.isTongs(stack) && TongsItem.held(stack).isEmpty();
    }

    private void pump(ServerPlayer who, int index) {
        List<BlockPos> tuyeres = furnace.tuyeres();
        if (index < 0 || index >= tuyeres.size()) return;
        ServerLevel level = who.serverLevel();
        BlockPos at = Bellows.against(level, tuyeres.get(index));
        if (at == null || !level.mayInteract(who, at)) return;
        BlockState bellows = level.getBlockState(at);
        if (CrucibleMenu.pressable(bellows)) Bellows.stroke(level, at, who, MechanicalPower.BELLOWS_HAND_EXHAUSTION);
    }

    /** 这一件此刻码不码得上；整块的矿要先敲碎。 */
    public static int fits(BloomeryState state, ItemStack stack) {
        Kind kind = stack.isEmpty() ? null : kindOf(stack);
        return kind == null || com.trtr.process.BloomeryRules.tooBig(Compositions.of(stack)) ? 0 : state.shaft().roomInLayer(kind, state.height());
    }
}
