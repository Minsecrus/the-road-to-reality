package com.trtr.furnacegear;

import java.util.Locale;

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
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;

/**
 * 堵渣机：一根带铁塞头的长杆堵着出渣口。渣浮在铁水上面，出渣口比出铁口高，两次出铁之间放几回。
 * 得到命令就拔开塞头，渣流到不剩一块，再把塞头顶回去。渣块落进机器下面的容器，没有容器就掉在机器后面。
 */
public class SlagStopperBlockEntity extends MechanicalBlockEntity implements Commanded {
    public static final double WATTS = 500;
    public static final int MOVE_SECONDS = 2;
    /** 每秒流出的渣块。 */
    public static final int PIECES_PER_SECOND = 4;

    private enum Phase { READY, OPENING, RUNNING, CLOSING }

    private Phase phase = Phase.READY;
    private double seconds;
    private int shownLevel;

    public SlagStopperBlockEntity(BlockPos pos, BlockState state) {
        super(FurnaceGearModule.SLAG_STOPPER_ENTITY.get(), pos, state);
    }

    private Direction facing() {
        return getBlockState().getValue(MachineBlock.FACING);
    }

    private BlastFurnaceBlockEntity furnace() {
        if (level == null) return null;
        BlockPos notch = worldPosition.relative(facing());
        if (!level.isLoaded(notch)) return null;
        BlockState state = level.getBlockState(notch);
        return state.getBlock() instanceof FurnacePartBlock part && part.part() == FurnacePartBlock.Part.SLAG_NOTCH
                && state.getValue(FurnacePartBlock.FACING) == facing().getOpposite() ? BlastFurnaceBlockEntity.owning(level, notch) : null;
    }

    /** 炉缸里的渣占上限的十五分之几（比较器）。 */
    public int slagLevel() {
        BlastFurnaceBlockEntity furnace = furnace();
        return furnace == null ? 0
                : (int) Math.min(15, Math.floor(15 * furnace.hearthSlag().totalMoles() / BlastFurnaceBlockEntity.HEARTH_SLAG_MOL + 1e-9));
    }

    @Override
    public Component command() {
        BlastFurnaceBlockEntity furnace = furnace();
        if (furnace == null) return Component.translatable("message.trtr.slag_stopper.no_notch");
        if (phase != Phase.READY) return status();
        if (ratio() <= 0) return Component.translatable("message.trtr.clay_gun.no_power");
        if (furnace.slagPieces() <= 0) return Component.translatable("message.trtr.blast_furnace.no_slag");
        enter(Phase.OPENING);
        return null;
    }

    private void enter(Phase next) {
        phase = next;
        seconds = 0;
        setChanged();
    }

    @Override
    public double demandWatts() {
        return phase == Phase.OPENING || phase == Phase.CLOSING ? WATTS : 0;
    }

    @Override
    protected boolean showsRunning(double ratio) {
        return phase != Phase.READY;
    }

    @Override
    protected void work(double ratio) {
        BlastFurnaceBlockEntity furnace = furnace();
        if (phase != Phase.READY && furnace == null) enter(Phase.READY); // the notch or the furnace is gone
        switch (phase) {
            case READY -> { }
            case OPENING -> {
                seconds += ratio;
                if (seconds >= MOVE_SECONDS) {
                    sound(SoundEvents.PISTON_CONTRACT, 0.7F);
                    enter(Phase.RUNNING);
                }
            }
            case RUNNING -> {
                ItemStack slag = furnace.drawSlag(PIECES_PER_SECOND);
                if (slag.isEmpty()) {
                    enter(Phase.CLOSING);
                } else {
                    if (Outlet.container(level, worldPosition.below()) != null) slag.remove(com.trtr.forge.ForgeComponents.TEMPERATURE.get()); // 在箱子里闷凉，才归得成一摞
                    Outlet.give(level, worldPosition.below(), worldPosition.relative(facing().getOpposite()), slag);
                    sound(SoundEvents.LAVA_POP, 0.7F);
                    if (level instanceof ServerLevel server) {
                        BlockPos notch = worldPosition.relative(facing());
                        server.sendParticles(ParticleTypes.LAVA, notch.getX() + 0.5 - facing().getStepX() * 0.6, notch.getY() + 0.5,
                                notch.getZ() + 0.5 - facing().getStepZ() * 0.6, 3, 0.1, 0.05, 0.1, 0.01);
                    }
                }
            }
            case CLOSING -> {
                seconds += ratio;
                if (seconds >= MOVE_SECONDS) {
                    sound(SoundEvents.PISTON_EXTEND, 0.7F);
                    enter(Phase.READY);
                }
            }
        }
        int shown = slagLevel();
        if (shown != shownLevel) {
            shownLevel = shown;
            level.updateNeighbourForOutputSignal(worldPosition, getBlockState().getBlock());
        }
        if (phase != Phase.READY) setChanged();
    }

    private void sound(SoundEvent sound, float pitch) {
        level.playSound(null, worldPosition, sound, SoundSource.BLOCKS, 0.7F, pitch);
    }

    @Override
    public void useEmpty(Player player) {
        Component refusal = command();
        player.displayClientMessage(refusal == null ? status() : refusal, true);
    }

    @Override
    public Component status() {
        if (networkRefused()) return super.status();
        return Component.translatable("message.trtr.slag_stopper.phase." + phase.name().toLowerCase(Locale.ROOT));
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        tag.putInt("phase", phase.ordinal());
        tag.putDouble("seconds", seconds);
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        phase = Phase.values()[Math.floorMod(tag.getInt("phase"), Phase.values().length)];
        seconds = tag.getDouble("seconds");
    }
}
