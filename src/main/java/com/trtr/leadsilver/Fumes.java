package com.trtr.leadsilver;

import static com.trtr.chem.LeadSilverSubstances.*;

import com.trtr.block.entity.KilnBlockEntity;
import com.trtr.chem.Element;
import com.trtr.chem.Mixture;
import com.trtr.chem.TRTRSubstances;
import com.trtr.component.Compositions;
import com.trtr.fluid.Atmosphere;
import com.trtr.fluid.FluidModule;
import com.trtr.process.ChronicLoad;
import com.trtr.process.LeadSmelting;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

/** 铅烟、汞蒸气和焙烧的烟气：气体交给流体模块的空气；慢性负荷由 Toxicity 每秒按玩家周围的设备来算。 */
public final class Fumes {
    /** 没有烟囱的窑焙烧朱砂时，旁边的人每秒增加的汞负荷：保温一轮（30 秒）就过阈值。 */
    public static final double MERCURY_KILN_PER_SECOND = 2;

    /** 设备正上方接了烟囱、烟道或气管就算有排烟。 */
    public static boolean vented(Level level, BlockPos pos) {
        BlockState above = level.getBlockState(pos.above());
        return above.is(Atmosphere.CHIMNEY) || above.is(FluidModule.FLUE.get()) || above.is(FluidModule.GAS_PIPE.get());
    }

    /** 冒毒烟的设备：方块实体实现它，报出此刻每秒给旁边的人增加的负荷。 */
    public interface Source {
        double fume(ChronicLoad.Kind kind);
    }

    /** 站在这里每秒增加的负荷：三格内没有排烟的设备各自的烟量之和。 */
    public static double exposure(Level level, BlockPos center, ChronicLoad.Kind kind) {
        int radius = ChronicLoad.FUME_RADIUS;
        double total = 0;
        for (BlockPos pos : BlockPos.betweenClosed(center.offset(-radius, -radius, -radius), center.offset(radius, radius, radius))) {
            BlockEntity entity = level.getBlockEntity(pos);
            if (entity instanceof Source source && !vented(level, pos)) {
                total += source.fume(kind);
            } else if (entity instanceof KilnBlockEntity kiln) {
                total += kilnFume(kiln, kind);
            }
            if (kind == ChronicLoad.Kind.LEAD && entity instanceof com.trtr.block.entity.CrucibleFurnaceBlockEntity furnace
                    && !vented(level, pos) && furnace.temperature() >= com.trtr.chem.LeadAlloys.LEAD_MELT_K
                    && furnace.crucible().contents().amountOf(LEAD) > 1) {
                total += ChronicLoad.LEAD_FUME_PER_SECOND; // 坩埚里的铅水同样冒烟（docs/013 铅中毒：熔铅时）
            }
        }
        return total;
    }

    /** 陶窑此刻的毒烟：点着、没有烟囱，窑里正在焙烧方铅矿（铅烟）或朱砂（汞蒸气）。 */
    public static double kilnFume(KilnBlockEntity kiln, ChronicLoad.Kind kind) {
        if (!kiln.isLit() || kiln.chimneyHeight() > 0) {
            return 0;
        }
        double total = 0;
        for (int slot = 0; slot < KilnBlockEntity.SLOTS; slot++) {
            ItemStack stack = kiln.getItem(slot);
            if (stack.isEmpty() || !LeadSilverModule.isOreItem(stack)) continue;
            Mixture raw = Compositions.of(stack);
            if (!LeadSmelting.roastable(raw)) continue;
            LeadSmelting.Roast roast = LeadSmelting.roast(raw, kiln.temperature());
            if (kind == ChronicLoad.Kind.LEAD && raw.amountOf(GALENA) > roast.solids().amountOf(GALENA) + 1e-9) {
                total += ChronicLoad.LEAD_FUME_PER_SECOND;
            }
            if (kind == ChronicLoad.Kind.MERCURY && roast.mercury() > 1e-9) {
                total += MERCURY_KILN_PER_SECOND;
            }
        }
        return total;
    }

    public static void release(Level level, BlockPos pos, Mixture gases) {
        if (level instanceof ServerLevel server && !gases.isEmpty()) {
            Atmosphere.release(server, pos, gases);
        }
    }

    /** 陶窑里一格矿石焙烧完的那一刻：脱掉的硫成 SO2、朱砂的汞成蒸气，进空气。 */
    static void kilnFired(Level level, BlockPos pos, ItemStack before, ItemStack after) {
        if (!LeadSilverModule.isOreItem(before)) {
            return;
        }
        Mixture raw = Compositions.of(before);
        if (!LeadSmelting.roastable(raw)) {
            return;
        }
        Mixture fired = Compositions.of(after);
        int count = before.getCount();
        double sulfur = (LeadSmelting.atoms(raw, Element.S) - LeadSmelting.atoms(fired, Element.S)) * count;
        double mercury = (LeadSmelting.atoms(raw, Element.HG) - LeadSmelting.atoms(fired, Element.HG)) * count;
        Mixture gases = Mixture.empty(com.trtr.chem.Heat.AMBIENT_K);
        if (sulfur > 1e-9) gases = gases.plus(TRTRSubstances.SULFUR_DIOXIDE, sulfur);
        if (mercury > 1e-9) gases = gases.plus(MERCURY, mercury);
        release(level, pos, gases);
    }

    private Fumes() {}
}
