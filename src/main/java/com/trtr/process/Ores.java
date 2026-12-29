package com.trtr.process;

import com.trtr.chem.Heat;
import com.trtr.chem.Mixture;
import com.trtr.chem.TRTRSubstances;

/** 矿块成分（docs/012、015）。单位 mol/块。后续迁移为数据（023）。 */
public final class Ores {
    public enum Grade {
        POOR, MEDIUM, RICH;

        public String key() {
            return name().toLowerCase(java.util.Locale.ROOT);
        }
    }

    public static Mixture malachite(Grade grade) {
        return switch (grade) {
            case POOR -> ore(3, 0.5, 16);
            case MEDIUM -> ore(5, 0.4, 12);
            case RICH -> ore(7, 0.3, 8);
        };
    }

    /** 原版粗铜（辉铜矿带）：硫化物，要先焙烧。 */
    public static Mixture chalcocite() {
        return Mixture.of(Heat.AMBIENT_K, TRTRSubstances.CHALCOCITE, 4)
                .plus(TRTRSubstances.TROILITE, 1.5)
                .plus(TRTRSubstances.SILICA, 10);
    }

    private static Mixture ore(double malachite, double hematite, double silica) {
        return Mixture.of(Heat.AMBIENT_K, TRTRSubstances.MALACHITE, malachite)
                .plus(TRTRSubstances.HEMATITE, hematite)
                .plus(TRTRSubstances.SILICA, silica);
    }

    private Ores() {}
}
