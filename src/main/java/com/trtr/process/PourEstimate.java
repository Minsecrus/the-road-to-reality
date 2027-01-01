package com.trtr.process;

import com.trtr.chem.TRTRSubstances;

/**
 * 手头的金属浇得满哪只范（docs/056 点火前能算）。只认倒得出多少 mol，不认是什么金属、从什么炉子里倒：
 * 以后的砂型、钢包、坩埚搬到别处去浇，都用它。
 *
 * @param sure 至少有这么多
 * @param most 至多有这么多；化开了量得准，两个数相等
 */
public record PourEstimate(double sure, double most) {
    public static final PourEstimate NOTHING = new PourEstimate(0, 0);
    /**
     * 眼睛分辨成色的细度。矿块分得出贫、中、富三档（{@link OreLooks}），相邻两档含铜差四成；锅里的料是按量画的，比一块矿看得细一倍，
     * 所以一格是四成的一半（比例上取平方根）。
     */
    private static final double EYE = Math.sqrt(Ores.malachite(Ores.Grade.RICH).amountOf(TRTRSubstances.MALACHITE)
            / Ores.malachite(Ores.Grade.MEDIUM).amountOf(TRTRSubstances.MALACHITE));

    /** 量得准的：化开的金属，数得清的锭。 */
    public static PourEstimate measured(double mol) {
        return mol < 1e-6 ? NOTHING : new PourEstimate(mol, mol);
    }

    /** 还在矿里，只能凭成色估的。界线是眼睛分得出的那一格的两头，料看上去没变就不动，所以推不出精确的成分。 */
    public static PourEstimate byEye(double mol) {
        if (mol < 1e-6) return NOTHING;
        double step = Math.floor(Math.log(mol) / Math.log(EYE) + 1e-9);
        return new PourEstimate(Math.pow(EYE, step), Math.pow(EYE, step + 1));
    }

    public boolean exact() {
        return most - sure < 1e-9;
    }

    /** 要这么多才浇得满的范，至少能浇到几成。 */
    public double sureOf(double needed) {
        return Math.min(1, sure / needed);
    }

    public double mostOf(double needed) {
        return Math.min(1, most / needed);
    }
}
