package com.trtr.process;

import com.trtr.chem.FluidSubstances;
import com.trtr.chem.Heat;
import com.trtr.chem.Mixture;
import com.trtr.chem.TRTRSubstances;

/**
 * 硝田（docs/013 M3 支线、docs/016 混合物表）：粪土 + 石灰 + 草木灰堆沤 3 个游戏日成硝土，
 * 淋洗出硝酸钙，与草木灰液复分解（nitre_conversion，在 FluidReactions 里），蒸发结晶得硝石。
 */
public final class NitreRules {
    /** 一床的料：2 粪 + 1 石灰 + 1 草木灰。两件粪的 4 mol 氮（{@link PlantMatter#DUNG_N}）正好成 4 块硝土里的 2 mol 硝酸钙。 */
    public static final int MANURE_ITEMS = 2;
    public static final int LIME_ITEMS = 1;
    public static final int ASH_ITEMS = 1;
    /** 堆沤 3 个游戏日。 */
    public static final long RIPEN_TICKS = 3 * 24000L;
    /** 熟了的床挖出这么多块硝土。 */
    public static final int DIRT_PER_BED = 4;
    /** 每块硝土 Ca(NO3)2 0.5 mol，其余为土（以石英计，不溶）。 */
    public static final double NITRATE_PER_DIRT = 0.5;
    public static final double SOIL_PER_DIRT = 1.5;
    /** 一件硝石物品 = 1 mol KNO3。 */
    public static final double SALTPETER_MOL = 1;
    /** 黑火药配比按件：硝 6、硫 1、炭 1 出 8 份（质量近似 016 的 75:10:15）。 */
    public static final int POWDER_NITRE_ITEMS = 6;
    public static final int POWDER_OUT = 8;

    /** 一块硝土的成分。 */
    public static Mixture nitreDirt() {
        return Mixture.of(Heat.AMBIENT_K, FluidSubstances.CALCIUM_NITRATE, NITRATE_PER_DIRT)
                .plus(TRTRSubstances.SILICA, SOIL_PER_DIRT);
    }

    public static boolean ripe(long chargedAt, long now) {
        return now - chargedAt >= RIPEN_TICKS;
    }

    public static long ticksLeft(long chargedAt, long now) {
        return Math.max(0, RIPEN_TICKS - (now - chargedAt));
    }

    private NitreRules() {}
}
