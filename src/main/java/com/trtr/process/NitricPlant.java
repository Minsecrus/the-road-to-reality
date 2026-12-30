package com.trtr.process;

import static com.trtr.chem.TRTRSubstances.*;

import com.trtr.chem.FluidSubstances;
import com.trtr.chem.Heat;
import com.trtr.chem.Mixture;
import com.trtr.chem.SynthesisSubstances;

/**
 * 氨氧化制硝酸（docs/014 奥斯特瓦尔德法；docs/017 催化剂表）。纯函数，一步一秒。
 * 氧化炉：氨与过量一倍的空气穿过红热的铂网，4NH3 + 5O2 → 4NO + 6H2O；出炉冷下来 2NO + O2 → 2NO2。
 * 反应自热，点着之后只要有氨就维持在窗口里；断了氨 10 秒就灭。铂网每小时损耗 0.1%。
 * 吸收在洗涤塔里（{@link Scrubbing}）。
 */
public final class NitricPlant {
    /** 每秒最多烧的氨 mol。 */
    public static final double BURN_MOL = 1;
    /** 空气过量系数（按氨氧化 + NO 氧化所需的氧，再留给吸收塔一倍）。 */
    public static final double AIR_EXCESS = 2.0;
    public static final double GAUZE_K = 1100;
    public static final int FLAME_OUT_SECONDS = 10;
    /** 铂网每运行一秒损耗的比例：每小时 0.1%。 */
    public static final double GAUZE_LOSS_PER_SECOND = 0.001 / 3600;

    public record Burn(Mixture out, double burned, double gauze) {}

    /**
     * 一批氨气过铂网。gauze 是铂网剩余的比例（0～1），也是转化率；没转化的氨原样漏过去。
     * 进气里别的成分原样带出。
     */
    public static Burn burn(Mixture in, double gauze) {
        double ammonia = Math.min(BURN_MOL, in.amountOf(FluidSubstances.AMMONIA));
        if (ammonia <= 0 || gauze <= 0) {
            return new Burn(in, 0, gauze);
        }
        double burned = ammonia * Math.min(1, gauze);
        // 4NH3 + 5O2 → 4NO, then 2NO + O2 → 2NO2: 1.75 O2 per NH3 in all
        double needed = burned * (5.0 / 4 + 0.5);
        double oxygen = needed * AIR_EXCESS;
        double nitrogen = oxygen * (1 - SynGas.OXYGEN_IN_AIR) / SynGas.OXYGEN_IN_AIR;
        Mixture out = in.plus(FluidSubstances.AMMONIA, -burned)
                .plus(SynthesisSubstances.NITROGEN_DIOXIDE, burned)
                .plus(OXYGEN, oxygen - needed)
                .plus(FluidSubstances.NITROGEN, nitrogen);
        com.trtr.chem.ReactionLog.record(com.trtr.chem.SynthesisReactions.AMMONIA_OXIDATION);
        com.trtr.chem.ReactionLog.record(com.trtr.chem.SynthesisReactions.NITRIC_OXIDE_OXIDATION);
        return new Burn(out.atTemperature(Heat.AMBIENT_K), burned, Math.max(0, gauze - GAUZE_LOSS_PER_SECOND));
    }

    private NitricPlant() {}
}
