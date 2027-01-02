package com.trtr.ironworks;

import java.util.ArrayList;
import java.util.List;

import com.trtr.chem.Heat;
import com.trtr.knowledge.Milestones;
import com.trtr.multiblock.FurnaceBlockEntity;
import com.trtr.forge.BlastTarget;
import com.trtr.process.FurnaceModel;
import com.trtr.power.MachineBlock;
import com.trtr.power.MechanicalBlockEntity;
import com.trtr.process.BlastFurnaceRules;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

/**
 * 活塞鼓风机（docs/018 负载）：2 kW，顶 13 只风箱。出风口对着鼓风炉的风口或转炉。
 * 旁边挨着两座蓄热室时风从热的那座穿过去（3 kW，风温 700 K），另一座烧炉顶煤气，凉了就换。
 * 对着别的炉子时，风要从一只风嘴里挤过去，吹得进的只有额定的一小半，也只费那么多力。
 */
public class PistonBlowerBlockEntity extends MechanicalBlockEntity implements com.trtr.measure.Heated {
    /** 一只内径五厘米的风嘴，3 kPa 的风压下每秒过得去这么多空气，mol：约 0.16 m³，顶三只不停压的皮风箱。 */
    public static final double NOZZLE_MOL = 3 * FurnaceModel.STROKE_MOL / FurnaceModel.BLAST_PER_PUMP;
    /** 送这么多风要的轴功率，W：体积乘风压。 */
    public static final double NOZZLE_WATTS = NOZZLE_MOL * com.trtr.process.MechanicalPower.AIR_M3_PER_MOL * 3000;

    private int onBlast;
    private double lastBlastK = Heat.AMBIENT_K;

    public PistonBlowerBlockEntity(BlockPos pos, BlockState state) {
        super(IronworksModule.PISTON_BLOWER_ENTITY.get(), pos, state);
    }

    private BlockPos targetPos() {
        return worldPosition.relative(getBlockState().getValue(MachineBlock.FACING));
    }

    private BlastFurnaceBlockEntity furnace() {
        BlockPos pos = targetPos();
        if (level == null || !level.isLoaded(pos)) return null;
        return level.getBlockState(pos).getBlock() instanceof FurnacePartBlock part && part.part() == FurnacePartBlock.Part.TUYERE
                ? BlastFurnaceBlockEntity.owning(level, pos) : null;
    }

    /** 出风口前的转炉、风口或炉窑。早期的小炉用风箱，蒸汽鼓风机的风嘴接不上。 */
    private BlockEntity other() {
        BlockPos pos = targetPos();
        if (level == null || !level.isLoaded(pos)) return null;
        BlockEntity entity = level.getBlockEntity(pos);
        return entity instanceof ConverterBlockEntity
                || entity instanceof BlastTarget target && target.takesBlast() && !(entity instanceof com.trtr.block.entity.SmallFurnaceBlockEntity)
                ? entity : null;
    }

    /** 挨着鼓风机的蓄热室（出风口那一面不算）。 */
    public List<HotBlastStoveBlockEntity> stoves() {
        List<HotBlastStoveBlockEntity> stoves = new ArrayList<>();
        Direction outlet = getBlockState().getValue(MachineBlock.FACING);
        for (Direction side : Direction.values()) {
            if (side == outlet) continue;
            BlockPos next = worldPosition.relative(side);
            if (level.isLoaded(next) && level.getBlockEntity(next) instanceof HotBlastStoveBlockEntity stove) {
                stoves.add(stove);
            }
        }
        return stoves;
    }

    public double lastBlastK() {
        return lastBlastK;
    }

    @Override
    public boolean connects(Direction side, MechanicalBlockEntity other) {
        return side != getBlockState().getValue(MachineBlock.FACING) && super.connects(side, other);
    }

    /** 鼓风活塞每分钟打二三十个来回，先是水轮带，后来才是蒸汽机。 */
    @Override
    public double ratedSpeed() {
        return com.trtr.process.Shafting.MILL;
    }

    @Override
    public double demandWatts() {
        BlastFurnaceBlockEntity furnace = furnace();
        if (furnace != null) {
            return furnace.isLit() ? BlastFurnaceRules.blowerWatts(stoves().size() >= 2) : 0;
        }
        BlockEntity other = other();
        if (other instanceof ConverterBlockEntity converter) {
            return converter.wantsBlast() ? BlastFurnaceRules.COLD_BLAST_WATTS : 0;
        }
        return other instanceof BlastTarget target && target.isLit() ? NOZZLE_WATTS : 0;
    }

    /** 风压只有几千帕，缝里的风跑不到音速；风不烫，活塞边上钉一圈皮，十八世纪起就这样做。 */
    private static final com.trtr.process.Packing.Duty PISTON = new com.trtr.process.Packing.Duty(com.trtr.process.Packing.airFlux(0, 300) * Math.sqrt(0.1), NOZZLE_MOL, 300, 0, com.trtr.process.Packing.LEATHER);

    @Override
    protected com.trtr.process.Packing.Duty piston() {
        return PISTON;
    }

    @Override
    public double[] pulses() {
        return com.trtr.process.Torsion.DOUBLE_ACTING;
    }

    /** 活塞和缸、叶轮和壳之间的缝跟着轴瓦一起松。 */
    @Override
    protected boolean leaks() {
        return true;
    }

    @Override
    protected void work(double ratio) {
        if (ratio <= 0) return;
        BlastFurnaceBlockEntity furnace = furnace();
        if (furnace != null) {
            if (!furnace.isLit()) return;
            List<HotBlastStoveBlockEntity> stoves = stoves();
            double blastK = Heat.AMBIENT_K;
            if (stoves.size() >= 2) {
                HotBlastStoveBlockEntity first = stoves.get(0);
                HotBlastStoveBlockEntity second = stoves.get(1);
                onBlast = BlastFurnaceRules.stoveOnBlast(first.temperature(), second.temperature(), onBlast);
                HotBlastStoveBlockEntity blown = onBlast == 0 ? first : second;
                HotBlastStoveBlockEntity heated = onBlast == 0 ? second : first;
                blastK = BlastFurnaceRules.stoveBlastK(blown.temperature());
                double around = com.trtr.fluid.Atmosphere.ambientK(level, worldPosition);
                blown.setTemperature(BlastFurnaceRules.stoveBlown(blown.temperature(), BlastFurnaceRules.blastOxygen(blastK, ratio) * BlastFurnaceRules.AIR_PER_O2, around));
                heated.setTemperature(BlastFurnaceRules.stoveHeated(heated.temperature(),
                        furnace.takeStoveGas(BlastFurnaceRules.STOVE_CO_MOL) * BlastFurnaceRules.STOVE_CO_MOL, around));
                if (blastK >= BlastFurnaceRules.HOT_BLAST_K - 1 && level instanceof ServerLevel server) {
                    Milestones.awardNear(server, worldPosition, 16, "steam/hot_blast");
                }
            }
            lastBlastK = blastK;
            furnace.blast(ratio, blastK);
            return;
        }
        BlockEntity other = other();
        if (other instanceof ConverterBlockEntity converter) {
            converter.blow(ratio);
        } else if (other instanceof BlastTarget target) {
            target.blow(NOZZLE_MOL * ratio, Double.NaN);
        }
    }

    @Override
    public void useEmpty(Player player) {
        player.displayClientMessage(furnace() == null && other() == null
                ? Component.translatable("message.trtr.piston_blower.no_target")
                : Component.translatable("message.trtr.piston_blower.status", com.trtr.knowledge.Senses.heat(this, lastBlastK), status()), true);
    }

    /** 测点：出风口的风温；别的面上是它吸进去的空气。两头差多少，就是热风炉给了多少。 */
    @Override
    public double measuredK() {
        return lastBlastK;
    }

    @Override
    public double measuredK(Direction side) {
        return side == null || side == getBlockState().getValue(MachineBlock.FACING) ? lastBlastK : com.trtr.fluid.Atmosphere.ambientK(level, worldPosition);
    }
}
