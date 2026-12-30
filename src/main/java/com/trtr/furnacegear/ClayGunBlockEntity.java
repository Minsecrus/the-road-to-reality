package com.trtr.furnacegear;

import com.trtr.fluid.ItemPort;
import com.trtr.ironworks.BlastFurnaceBlockEntity;
import com.trtr.ironworks.FurnacePartBlock;
import com.trtr.power.MachineBlock;
import com.trtr.power.MechanicalBlockEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.state.BlockState;

/**
 * 泥炮：接轴的出铁机器。得到命令（红石上升沿、空手右键、居民照配料单来点）就把出铁口钻开，铁水沿砂沟流；
 * 流不动了，把一团黏土打进口里堵上。没有黏土不肯开口——开了就堵不上。
 * 流到一半断了动力，口就敞着：来一点铁流一点，风也从那里漏掉一半，等有了动力才堵。
 */
public class ClayGunBlockEntity extends MechanicalBlockEntity implements ItemPort.Device {
    /** 钻开、打泥时要的功率；平时不耗功。 */
    public static final double WATTS = 1000;
    public static final int CLAY_LIMIT = 16;
    public static final int DRILL_SECONDS = 3;
    /** 连着这么多秒没有铁流出来，算是出完了。 */
    public static final int DRY_SECONDS = 3;
    public static final int PLUG_SECONDS = 4;

    private enum Phase { READY, DRILLING, RUNNING, PLUGGING }

    private Phase phase = Phase.READY;
    /** 这一阶段走过的秒数；流铁时是连着没有铁出来的秒数。 */
    private double seconds;
    private int clay;
    private boolean powered;
    private int shownLevel;

    public ClayGunBlockEntity(BlockPos pos, BlockState state) {
        super(FurnaceGearModule.CLAY_GUN_ENTITY.get(), pos, state);
    }

    // ---- the tap hole in front

    /** 炮口对着的出铁口：紧挨着，或者隔着一格砂沟。没有返回 null。 */
    private BlockPos hole() {
        Direction facing = getBlockState().getValue(MachineBlock.FACING);
        for (int reach = 1; reach <= 2; reach++) {
            BlockPos pos = worldPosition.relative(facing, reach);
            if (level == null || !level.isLoaded(pos)) return null;
            BlockState state = level.getBlockState(pos);
            if (state.getBlock() instanceof FurnacePartBlock part && part.part() == FurnacePartBlock.Part.TAP_HOLE
                    && state.getValue(FurnacePartBlock.FACING) == facing.getOpposite()) {
                return pos;
            }
        }
        return null;
    }

    private BlastFurnaceBlockEntity furnace(BlockPos hole) {
        return hole == null ? null : BlastFurnaceBlockEntity.owning(level, hole);
    }

    /** 炉缸里的铁占存铁上限的十五分之几（比较器）。 */
    public int ironLevel() {
        BlastFurnaceBlockEntity furnace = furnace(hole());
        return furnace == null ? 0
                : (int) Math.min(15, Math.floor(15 * furnace.hearthIronMol() / BlastFurnaceBlockEntity.HEARTH_IRON_MOL + 1e-9));
    }

    // ---- orders

    /** 命令开口。开了返回 null，否则返回为什么不开。 */
    public Component open() {
        BlockPos hole = hole();
        BlastFurnaceBlockEntity furnace = furnace(hole);
        if (furnace == null) return Component.translatable("message.trtr.clay_gun.no_hole");
        if (phase != Phase.READY) return status();
        if (clay <= 0) return Component.translatable("message.trtr.clay_gun.no_clay");
        if (ratio() <= 0) return Component.translatable("message.trtr.clay_gun.no_power");
        Component refusal = furnace.refusesTap(hole);
        if (refusal != null) return refusal;
        enter(Phase.DRILLING);
        return null;
    }

    void signal(boolean now) {
        if (now && !powered) open();
        if (now != powered) {
            powered = now;
            setChanged();
        }
    }

    private void enter(Phase next) {
        phase = next;
        seconds = 0;
        setChanged();
    }

    // ---- running

    @Override
    public double demandWatts() {
        return phase == Phase.READY ? 0 : WATTS;
    }

    @Override
    protected boolean showsRunning(double ratio) {
        return phase == Phase.DRILLING || phase == Phase.PLUGGING;
    }

    @Override
    protected void work(double ratio) {
        BlockPos hole = phase == Phase.READY ? null : hole();
        BlastFurnaceBlockEntity furnace = furnace(hole);
        if (phase != Phase.READY && furnace == null) {
            enter(Phase.READY); // the hole or the furnace is gone
        }
        switch (phase) {
            case READY -> { }
            case DRILLING -> {
                seconds += ratio;
                if (ratio > 0) effect(hole, SoundEvents.GRINDSTONE_USE, 0.6F, false);
                if (seconds >= DRILL_SECONDS) enter(Phase.RUNNING);
            }
            case RUNNING -> {
                furnace.tapHoleOpen();
                if (furnace.run(hole) > 0) {
                    seconds = 0;
                    effect(hole, SoundEvents.LAVA_POP, 0.8F, true);
                } else {
                    seconds++;
                }
                if (seconds >= DRY_SECONDS && ratio > 0 && clay > 0) enter(Phase.PLUGGING);
            }
            case PLUGGING -> {
                furnace.tapHoleOpen();
                seconds += ratio;
                if (seconds >= PLUG_SECONDS) {
                    clay--;
                    effect(hole, SoundEvents.PISTON_EXTEND, 0.6F, false);
                    enter(Phase.READY);
                }
            }
        }
        int shown = ironLevel();
        if (shown != shownLevel) {
            shownLevel = shown;
            level.updateNeighbourForOutputSignal(worldPosition, getBlockState().getBlock());
        }
        if (phase != Phase.READY) setChanged();
    }

    private void effect(BlockPos hole, SoundEvent sound, float pitch, boolean iron) {
        level.playSound(null, hole, sound, SoundSource.BLOCKS, 0.8F, pitch);
        if (level instanceof ServerLevel server) {
            Direction out = getBlockState().getValue(MachineBlock.FACING).getOpposite();
            server.sendParticles(iron ? ParticleTypes.LAVA : ParticleTypes.SMOKE, hole.getX() + 0.5 + out.getStepX() * 0.6,
                    hole.getY() + 0.3, hole.getZ() + 0.5 + out.getStepZ() * 0.6, 4, 0.1, 0.05, 0.1, 0.01);
        }
    }

    // ---- hands

    public int clay() {
        return clay;
    }

    public boolean holeOpen() {
        return phase == Phase.RUNNING || phase == Phase.PLUGGING;
    }

    @Override
    public boolean insertItem(ItemStack one, boolean simulate) {
        if (!one.is(Items.CLAY_BALL) || clay >= CLAY_LIMIT) return false;
        if (!simulate) {
            clay++;
            setChanged();
        }
        return true;
    }

    @Override
    public boolean wants(ItemStack held) {
        return held.is(Items.CLAY_BALL);
    }

    @Override
    public void use(Player player, InteractionHand hand, ItemStack held) {
        while (!held.isEmpty() && insertItem(held, false)) held.consume(1, player);
        player.displayClientMessage(status(), true);
    }

    /** 空手右键：开口；不能开就说为什么。 */
    @Override
    public void useEmpty(Player player) {
        Component refusal = open();
        player.displayClientMessage(refusal == null ? status() : refusal, true);
    }

    @Override
    public Component status() {
        if (networkRefused()) return super.status();
        return Component.translatable("message.trtr.clay_gun.status",
                Component.translatable("message.trtr.clay_gun.phase." + phase.name().toLowerCase(java.util.Locale.ROOT)), clay, CLAY_LIMIT);
    }

    @Override
    public void dropContents() {
        drop(new ItemStack(Items.CLAY_BALL, clay));
        clay = 0;
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        tag.putInt("phase", phase.ordinal());
        tag.putDouble("seconds", seconds);
        tag.putInt("clay", clay);
        tag.putBoolean("powered", powered);
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        phase = Phase.values()[Math.floorMod(tag.getInt("phase"), Phase.values().length)];
        seconds = tag.getDouble("seconds");
        clay = tag.getInt("clay");
        powered = tag.getBoolean("powered");
    }
}
