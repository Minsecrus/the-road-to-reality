package com.trtr.scene;

import com.trtr.block.FirewoodStackBlock;
import com.trtr.chem.Mixture;
import com.trtr.component.Compositions;
import com.trtr.ironworks.BlastFurnaceBlockEntity;
import com.trtr.ironworks.FurnacePartBlock.Part;
import com.trtr.ironworks.IronworksModule;
import com.trtr.process.BlastTrial;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;

/**
 * 高炉界面的服务端一半。料钟：左键整摞下去，右键一件，Shift 点格子正好补上这一批还缺的焦或者熔剂。炉缸：火把点火，冻住的掏出来。
 * 出铁口、出渣口点一下就放。每一下都走世界里右键那块部件的同一段代码；站得远够不着的部件做不了。
 */
public final class BlastMenu extends SceneMenu {
    public static final int COLUMN = 0, HEARTH = 1, TAP = 2, NOTCH = 3, SCALE = 4, PIG = 5, THREAD = 6, BLAST = 7;

    private static final int GLANCE_TICKS = 5;

    private final BlastFurnaceBlockEntity furnace;
    /** 从哪一块打开的：站在炉顶的人看着的是料钟，不是八格下面的炉缸。 */
    private final BlockPos at;
    private BlastState seen = BlastState.NONE;
    private CompoundTag written;
    private int sinceWritten, refusals, refused;

    public BlastMenu(int id, Inventory inventory) {
        this(id, inventory, null, BlockPos.ZERO);
    }

    public BlastMenu(int id, Inventory inventory, BlastFurnaceBlockEntity furnace, BlockPos at) {
        super(ShaftModule.BLAST_FURNACE.get(), id, inventory);
        this.furnace = furnace;
        this.at = at.immutable();
    }

    /** 没砌好的炉子不打开，返回 false：那时要紧的是哪里没砌对，一句话说清楚。 */
    public static boolean open(Player player, BlastFurnaceBlockEntity furnace, BlockPos at) {
        ServerPlayer server = viewer(player);
        if (!furnace.ready() || server == null) return false;
        server.openMenu(new SimpleMenuProvider((id, inventory, who) -> new BlastMenu(id, inventory, furnace, at), Component.translatable("block.trtr.blast_furnace_hearth")));
        return true;
    }

    // ---- 状态

    @Override
    protected CompoundTag describe() {
        if (written == null || ++sinceWritten >= GLANCE_TICKS) {
            written = BlastState.of(furnace, player).write(player.registryAccess());
            written.putInt("refusals", refusals);
            written.putInt("refused", refused);
            sinceWritten = 0;
        }
        return written;
    }

    @Override
    protected void stateChanged() {
        seen = BlastState.read(state(), player.registryAccess());
    }

    public BlastState blast() {
        return furnace == null ? seen : BlastState.of(furnace, player);
    }

    public int refusals() {
        return state().getInt("refusals");
    }

    public int refused() {
        return state().getInt("refused");
    }

    @Override
    public boolean stillValid(Player who) {
        return furnace == null || !furnace.isRemoved() && furnace.getLevel() == who.level() && who.canInteractWithBlock(at, 4) && furnace.ready();
    }

    // ---- 动作

    private boolean mayWork(Player who) {
        return stillValid(who) && !who.isSpectator() && who.getAbilities().mayBuild && who.level().mayInteract(who, furnace.getBlockPos());
    }

    private void refuse(int part) {
        refusals++;
        refused = part;
    }

    /** 照世界里那样对着这块部件右键；没砌、够不着，就亮一下。 */
    private boolean at(ServerPlayer who, ItemStack stack, BlockPos part, int shown) {
        if (part == null || !BlastState.near(who, part) || !who.serverLevel().mayInteract(who, part)) {
            refuse(shown);
            return false;
        }
        BlockState state = who.serverLevel().getBlockState(part);
        useInWorld(who, stack, part, state.hasProperty(BlockStateProperties.HORIZONTAL_FACING) ? state.getValue(BlockStateProperties.HORIZONTAL_FACING) : Direction.UP);
        return true;
    }

    @Override
    public void act(ServerPlayer who, ScenePayloads.Act act) {
        written = null;
        if (!mayWork(who)) return;
        ItemStack held = getCarried();
        switch (act.part()) {
            case COLUMN -> {
                if (!held.isEmpty()) charge(who, held, act.button() == 1 ? 1 : held.getCount());
            }
            case HEARTH -> {
                if (furnace.frozen() && !furnace.isLit() && held.isEmpty()) {
                    if (BlastState.near(who, furnace.getBlockPos())) furnace.useEmpty(who); else refuse(HEARTH);
                } else {
                    light(who, held.isEmpty() ? find(FirewoodStackBlock::isTorch) : held);
                }
            }
            case TAP -> {
                BlockPos hole = furnace.part(Part.TAP_HOLE);
                if (hole == null || furnace.refusesTap(hole) != null) refuse(TAP); else at(who, ItemStack.EMPTY, hole, TAP);
            }
            case NOTCH -> {
                if (furnace.slagPieces() <= 0) refuse(NOTCH); else at(who, ItemStack.EMPTY, furnace.part(Part.SLAG_NOTCH), NOTCH);
            }
            default -> { }
        }
    }

    @Override
    protected boolean claims(ItemStack stack) {
        return FirewoodStackBlock.isTorch(stack) || BlastFurnaceBlockEntity.chargeKind(stack) >= 0;
    }

    @Override
    protected int feed(ServerPlayer who, ItemStack stack) {
        written = null;
        if (!mayWork(who)) return 0;
        if (FirewoodStackBlock.isTorch(stack)) {
            light(who, stack);
            return 0;
        }
        int kind = BlastFurnaceBlockEntity.chargeKind(stack);
        if (kind < 0) return 0;
        Mixture each = Compositions.of(stack);
        BlastTrial.Plan plan = blast().trial(furnace.hearth(), kind == 1 ? each : coke(ItemStack.EMPTY), kind == 2 ? each : flux(ItemStack.EMPTY));
        return charge(who, stack, wanted(plan, kind));
    }

    /** Shift 点一下这类料送下去几件：缺几件送几件，什么也不缺就是一件。 */
    public static int wanted(BlastTrial.Plan plan, int kind) {
        return Math.max(1, kind == 1 ? Math.max(plan.bed(), plan.coke()) : kind == 2 ? plan.flux() : 1);
    }

    /** 试算里拿哪一种焦、哪一种熔剂补：给了就用给的，没有就按焦炭、石灰岩算。 */
    public static Mixture coke(ItemStack stack) {
        return Compositions.of(stack.isEmpty() ? new ItemStack(IronworksModule.COKE.get()) : stack);
    }

    public static Mixture flux(ItemStack stack) {
        return stack.isEmpty() ? com.trtr.process.LimeRules.limestone() : Compositions.of(stack);
    }

    /** 从料钟下去至多 most 件，返回下去几件。 */
    private int charge(ServerPlayer who, ItemStack stack, int most) {
        if (BlastFurnaceBlockEntity.chargeKind(stack) < 0) return 0;
        ItemStack part = stack.split(Math.min(most, stack.getCount()));
        int sent = part.getCount();
        boolean reached = at(who, part, furnace.part(Part.BELL), COLUMN);
        int left = part.getCount();
        stack.grow(left);
        if (reached && left == sent && !who.hasInfiniteMaterials()) refuse(COLUMN);
        return sent - left;
    }

    private void light(ServerPlayer who, ItemStack torch) {
        if (furnace.isLit() || furnace.frozen()) return;
        if (FirewoodStackBlock.isTorch(torch) && !at(who, torch, furnace.getBlockPos(), HEARTH)) return;
        if (!furnace.isLit()) refuse(furnace.column().isEmpty() ? COLUMN : HEARTH);
    }
}
