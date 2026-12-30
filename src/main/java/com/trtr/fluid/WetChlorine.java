package com.trtr.fluid;

import java.util.List;

import com.trtr.chem.FluidSubstances;
import com.trtr.chem.Mixture;
import com.trtr.chem.Solution;
import com.trtr.chem.TRTRSubstances;
import com.trtr.process.MaterialCompatibility;
import com.trtr.process.MaterialCompatibility.Content;
import com.trtr.process.MaterialCompatibility.Material;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.state.BlockState;
import org.joml.Vector3f;

/**
 * 气体设备的耐蚀（docs/017 耐蚀表的湿氯、干氯两列，docs/027）。水溶液里冒出来的、水洗过的氯带着水汽，是湿氯，
 * 啃铁的气管和储气柜；熔盐槽出的氯是干的，铁装得住。湿氯过一座装浓硫酸的填料塔就干了；砖砌的烟道不怕湿氯。
 * 水汽就记在气体里（{@link TRTRSubstances#WATER}），干湿由它定。
 */
public final class WetChlorine {
    /** 室温下饱和的水汽：每 mol 氯带走的水，mol。 */
    public static final double VAPOUR = 0.023;
    /** 水汽少于饱和的三成就算干氯：浓硫酸塔要叠三段。 */
    public static final double DRY_BELOW = 0.3;
    /** 有湿氯经过时，一条管线（或一只柜）每秒蚀穿的机会：平均五分钟。 */
    public static final double BREACH_PER_SECOND = 1.0 / 300;
    private static final DustParticleOptions RUST = new DustParticleOptions(new Vector3f(0.55F, 0.27F, 0.08F), 1.0F);

    /** 从水里出来的一份气体：里面有氯就补足水汽。 */
    public static Mixture moist(Mixture gas) {
        double lacking = gas.amountOf(FluidSubstances.CHLORINE) * VAPOUR - gas.amountOf(TRTRSubstances.WATER);
        return lacking > 1e-9 ? gas.plus(TRTRSubstances.WATER, lacking) : gas;
    }

    /** 溶液里放出这份气体之后还剩的溶液：带走的水汽从水里扣。 */
    public static Solution after(Solution solution, Mixture dry, Mixture moist) {
        double carried = moist.amountOf(TRTRSubstances.WATER) - dry.amountOf(TRTRSubstances.WATER);
        return carried <= 0 ? solution : solution.withWater(Math.max(0, solution.waterMb() - carried * Solution.WATER_MOLAR_MASS));
    }

    /** 这份气体落在耐蚀表的哪一列；没有氯返回 null。 */
    public static Content classify(Mixture gas) {
        double chlorine = gas.amountOf(FluidSubstances.CHLORINE);
        if (chlorine < 1e-6) return null;
        return gas.amountOf(TRTRSubstances.WATER) >= chlorine * VAPOUR * DRY_BELOW ? Content.WET_CHLORINE : Content.DRY_CHLORINE;
    }

    /** 只剩水汽：到了管路末端就凝掉，不占储气柜。 */
    static Mixture condensed(Mixture gas) {
        return gas.components().size() == 1 && gas.amountOf(TRTRSubstances.WATER) > 0 ? Mixture.empty(gas.temperatureK()) : gas;
    }

    private static Material material(BlockState state) {
        return state.is(FluidModule.GAS_PIPE.get()) || state.is(FluidModule.GAS_HOLDER.get()) ? Material.IRON : Material.GLAZED;
    }

    /**
     * 气体经过这些管子、柜子的一秒：被蚀穿的那一列（✗）让其中随便一处冒锈，过一阵蚀穿一处。
     * 气管蚀穿之后下一秒的氯就从断口漏出来；柜子蚀穿，里面的全漏掉。
     */
    static void attack(ServerLevel level, List<BlockPos> parts, Mixture gas) {
        Content content = parts.isEmpty() ? null : classify(gas);
        if (content == null) return;
        BlockPos pos = parts.get(level.random.nextInt(parts.size()));
        BlockState state = level.getBlockState(pos);
        if (MaterialCompatibility.rating(material(state), content, gas.temperatureK(), 0) != MaterialCompatibility.Rating.FAIL) return;
        level.sendParticles(RUST, pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5, 2, 0.25, 0.25, 0.25, 0);
        if (level.random.nextDouble() >= BREACH_PER_SECOND) return;
        Component name = state.getBlock().getName();
        Mixture held = level.getBlockEntity(pos) instanceof GasHolderBlockEntity holder ? holder.gas() : null;
        level.destroyBlock(pos, false);
        if (held != null) Atmosphere.release(level, pos, held);
        FluidTransport.tellNearby(level, pos, Component.translatable("message.trtr.wet_chlorine", name));
    }

    private WetChlorine() {}
}
