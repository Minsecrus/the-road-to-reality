package com.trtr.scene;

import java.util.List;

import com.trtr.block.FirewoodStackBlock;
import com.trtr.electric.ElectricFurnaceBlockEntity;
import com.trtr.forge.ForgeModule;
import com.trtr.ironworks.ConverterBlockEntity;
import com.trtr.ironworks.Device;
import com.trtr.ironworks.IronworksModule;
import com.trtr.ironworks.OpenHearthBlockEntity;
import com.trtr.ironworks.PuddlingFurnaceBlockEntity;
import com.trtr.lime.FurnaceStation;
import com.trtr.multiblock.FurnaceBlockEntity;
import com.trtr.multiblock.MultiblockCoreBlockEntity;
import com.trtr.process.FurnaceFuel;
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
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;

/**
 * 炼钢炉界面的服务端一半：搅炼炉、转炉、平炉、电弧炉共用。手法：
 * <ul>
 * <li>池子：拿着料左键尽量多装、右键装一件；取样勺舀一勺；搅炼炉空手按住就是搅，用身上带着的搅棒；电弧炉拿搅棒点一下是扒渣。
 * <li>炉排：燃料左键尽量多添、右键添一件，火把点火。Shift 点格子里的燃料，正好补上试算说缺的几件。
 * <li>出钢口点一下就出。电弧炉先拉闸；转炉要先停风；凝死的转炉点它是往外凿。
 * <li>电弧炉左边的推子定温度，底下的闸合上、拉开。
 * </ul>
 */
public final class BathMenu extends SceneMenu {
    /** 部件号。NEED 不是部位：客户端算出还缺几件燃料，告诉服务端一声，Shift 添燃料时照着添。 */
    public static final int POOL = 0, GRATE = 1, TAP = 2, LADLE = 3, CHART = 4, LEVER = 5, DIAL = 6, TEST = 7, STOVES = 8, NEED = 15;

    private static final int GLANCE_TICKS = 5;

    private final BlockEntity furnace;
    private BathState seen = BathState.NONE;
    private CompoundTag written;
    private int sinceWritten, refusals, refused, need;

    /** 客户端：炉子在哪里由服务端管，这里只有发过来的状态。 */
    public BathMenu(int id, Inventory inventory) {
        this(id, inventory, null);
    }

    public BathMenu(int id, Inventory inventory, BlockEntity furnace) {
        super(ShaftModule.STEEL_BATH.get(), id, inventory);
        this.furnace = furnace;
    }

    public static boolean open(Player player, BlockEntity furnace) {
        ServerPlayer server = viewer(player);
        if (server == null) return false;
        server.openMenu(new SimpleMenuProvider((id, inventory, who) -> new BathMenu(id, inventory, furnace), furnace.getBlockState().getBlock().getName()));
        return true;
    }

    // ---- 状态

    @Override
    protected CompoundTag describe() {
        if (written == null || ++sinceWritten >= GLANCE_TICKS) {
            written = BathState.of(furnace, player).write();
            written.putInt("refusals", refusals);
            written.putInt("refused", refused);
            sinceWritten = 0;
        }
        return written;
    }

    @Override
    protected void stateChanged() {
        seen = BathState.read(state());
    }

    public BathState bath() {
        return furnace == null ? seen : BathState.of(furnace, player);
    }

    public int refusals() {
        return state().getInt("refusals");
    }

    public int refused() {
        return state().getInt("refused");
    }

    @Override
    public boolean stillValid(Player who) {
        return furnace == null || !furnace.isRemoved() && furnace.getLevel() == who.level() && who.canInteractWithBlock(furnace.getBlockPos(), 4)
                && !(furnace instanceof MultiblockCoreBlockEntity built && !built.structureValid());
    }

    // ---- 动作

    private boolean mayWork(Player who) {
        return stillValid(who) && !who.isSpectator() && who.getAbilities().mayBuild && who.level().mayInteract(who, furnace.getBlockPos());
    }

    private void refuse(int part) {
        refusals++;
        refused = part;
    }

    @Override
    public void act(ServerPlayer who, ScenePayloads.Act act) {
        if (act.part() == NEED) {
            need = Math.clamp(act.arg(), 0, 64);
            return;
        }
        written = null;
        if (!mayWork(who)) return;
        ItemStack held = getCarried();
        boolean one = act.button() == 1;
        switch (act.part()) {
            case POOL -> {
                if (furnace instanceof PuddlingFurnaceBlockEntity && (held.isEmpty() || held.is(IronworksModule.RABBLE.get()))) stir(who, held);
                else if (!held.isEmpty()) put(who, held, one);
            }
            case GRATE -> {
                FurnaceFuel fuel = FurnaceBlockEntity.fuelOf(held);
                if (fuel != null) stoke(fuel, held, one ? 1 : held.getCount());
                else light(who, held.isEmpty() ? find(FirewoodStackBlock::isTorch) : held);
            }
            case TAP -> tap(who);
            case LEVER -> {
                if (furnace instanceof ElectricFurnaceBlockEntity arc) {
                    arc.setOn(!arc.on());
                    arc.getLevel().playSound(null, arc.getBlockPos(), SoundEvents.LEVER_CLICK, SoundSource.BLOCKS, 0.5F, arc.on() ? 0.7F : 0.5F);
                    if (arc.on() && arc.electrodeSeconds() <= 0) refuse(POOL);
                }
            }
            case DIAL -> {
                if (furnace instanceof ElectricFurnaceBlockEntity arc) arc.setSetpoint(act.arg());
            }
            default -> { }
        }
    }

    /** 搅一下，用手上的或者身上带着的搅棒，磨损也照算。 */
    private void stir(ServerPlayer who, ItemStack held) {
        ItemStack rabble = held.isEmpty() ? find(stack -> stack.is(IronworksModule.RABBLE.get())) : held;
        PuddlingFurnaceBlockEntity puddling = (PuddlingFurnaceBlockEntity) furnace;
        if (rabble.isEmpty() || !puddling.inside().fluid(puddling.temperature())) refuse(rabble.isEmpty() ? POOL : GRATE);
        else useInWorld(who, rabble, furnace.getBlockPos(), face());
    }

    private boolean wants(ItemStack stack) {
        return furnace instanceof FurnaceStation station ? station.accepts(stack) : furnace instanceof Device device ? device.wants(stack) : furnace instanceof ElectricFurnaceBlockEntity arc && arc.wants(stack);
    }

    /** 一件一件照世界里那样对着炉子用，用到它不收为止。返回用掉几件。 */
    private int put(ServerPlayer who, ItemStack stack, boolean one) {
        if (!wants(stack) || FurnaceBlockEntity.fuelOf(stack) != null && furnace instanceof FurnaceStation) return 0;
        ItemStack part = one ? stack.split(1) : stack;
        int before = part.getCount(), had;
        do {
            had = part.getCount();
            useInWorld(who, part, furnace.getBlockPos(), face());
        } while (!part.isEmpty() && part.getCount() < had);
        int used = before - part.getCount();
        if (one && !part.isEmpty()) stack.grow(1);
        if (used == 0 && !who.hasInfiniteMaterials() && !stack.isDamageableItem() && !stack.is(IronworksModule.SAMPLING_SPOON.get())) refuse(POOL);
        return used;
    }

    private int stoke(FurnaceFuel fuel, ItemStack stack, int wanted) {
        if (!(furnace instanceof FurnaceBlockEntity fired) || fired instanceof ElectricFurnaceBlockEntity) return 0;
        int added = 0;
        while (added < wanted && !stack.isEmpty() && fired.addFuel(fuel)) {
            stack.shrink(1);
            added++;
        }
        if (added > 0) fired.getLevel().playSound(null, fired.getBlockPos(), SoundEvents.WOOD_PLACE, SoundSource.BLOCKS, 0.6F, 1.0F); else refuse(GRATE);
        return added;
    }

    private void light(ServerPlayer who, ItemStack torch) {
        if (!(furnace instanceof FurnaceBlockEntity fired) || fired.isLit() || !FirewoodStackBlock.isTorch(torch)) return;
        useInWorld(who, torch, furnace.getBlockPos(), face());
        if (!fired.isLit()) refuse(GRATE);
    }

    private void tap(ServerPlayer who) {
        switch (furnace) {
            case PuddlingFurnaceBlockEntity puddling when puddling.inside().stirred() > 0 -> puddling.takeBalls().forEach(ball -> give(who, ball));
            case OpenHearthBlockEntity hearth when hearth.canTap() -> hearth.tapSteel().forEach(stack -> give(who, stack));
            case ConverterBlockEntity converter when converter.canPour() || converter.frozen() -> converter.empty(who);
            case ElectricFurnaceBlockEntity arc when !arc.on() -> arc.tap().forEach(stack -> give(who, stack));
            default -> {
                refuse(furnace instanceof ElectricFurnaceBlockEntity ? LEVER : POOL);
                return;
            }
        }
        furnace.getLevel().playSound(null, furnace.getBlockPos(), SoundEvents.LAVA_POP, SoundSource.BLOCKS, 0.8F, 0.8F);
    }

    private Direction face() {
        BlockState state = furnace.getBlockState();
        return state.hasProperty(BlockStateProperties.HORIZONTAL_FACING) ? state.getValue(BlockStateProperties.HORIZONTAL_FACING) : Direction.UP;
    }

    @Override
    protected boolean claims(ItemStack stack) {
        return FirewoodStackBlock.isTorch(stack) || FurnaceBlockEntity.fuelOf(stack) != null || furnace != null && wants(stack);
    }

    @Override
    protected int feed(ServerPlayer who, ItemStack stack) {
        written = null;
        if (!mayWork(who)) return 0;
        if (FirewoodStackBlock.isTorch(stack)) {
            light(who, stack);
            return 0;
        }
        FurnaceFuel fuel = FurnaceBlockEntity.fuelOf(stack);
        if (fuel != null && furnace instanceof FurnaceStation) return stoke(fuel, stack, Math.max(1, need));
        return stack.isDamageableItem() || stack.is(IronworksModule.SAMPLING_SPOON.get()) ? 0 : put(who, stack, false);
    }
}
