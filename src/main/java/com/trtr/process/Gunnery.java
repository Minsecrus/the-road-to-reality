package com.trtr.process;

import com.trtr.chem.Element;
import com.trtr.chem.IronProperties;
import com.trtr.chem.Mixture;

/**
 * 铸铁炮（docs/014 铸铁）：装药、初速、穿透和炸膛。纯函数。
 * 铁弹的动能正比于装药；打穿一格方块花掉一部分，花完就停。
 * 炮管全靠灰口铁的韧性兜住膛压：含硅不到 1.5% 时断口里夹着白口（麻口铁），磷多冷脆，都会提前炸。
 */
public final class Gunnery {
    public static final int MAX_POWDER = 4;
    /** 好炮管的足装药，份黑火药：到这里都不会炸。 */
    public static final int FULL_CHARGE = 2;
    /** 含硅到这么多才是全灰口，低于 {@link CastIron#GREY_SILICON_PERCENT} 是白口，中间按比例夹着白口。 */
    public static final double SOUND_SILICON_PERCENT = 1.5;
    public static final double BRITTLE_PHOSPHORUS_PERCENT = 0.3;
    /** 每份药给铁弹的动能，和下面打穿方块花掉的是同一个单位。 */
    public static final double ENERGY_PER_POWDER = 5;
    /** 硬度（mining.RockHardness）超过这个数的岩石，铁弹打不动。 */
    public static final double ROCK_LIMIT = 4.0;
    public static final double WOOD_COST = 1.5;

    /** 初速，格每刻。 */
    public static double muzzleSpeed(int powder) {
        return 1.6 * Math.sqrt(powder);
    }

    /** 炮管比全灰口的弱几倍，1 是完好。不知道成分的按完好。 */
    public static double weakness(Mixture barrel) {
        if (barrel.isEmpty()) return 1;
        double white = Math.max(0, Math.min(1, (SOUND_SILICON_PERCENT - CastIron.siliconPercent(barrel))
                / (SOUND_SILICON_PERCENT - CastIron.GREY_SILICON_PERCENT)));
        return 1 + 0.5 * white + (IronProperties.metalWeightPercent(barrel, Element.P) > BRITTLE_PHOSPHORUS_PERCENT ? 0.3 : 0);
    }

    /** 同上，炮管里还有 voids（%）的空洞：应力在孔边上翻倍，口子从那里开。 */
    public static double weakness(Mixture barrel, double voids) {
        return weakness(barrel) + (voids < Soundness.SOUND ? 0 : 0.12 * voids);
    }

    /** 这一炮炸膛的机会，0～0.9。 */
    public static double burstChance(int powder, double weakness) {
        double over = powder * weakness - FULL_CHARGE;
        return over <= 1e-9 ? 0 : Math.min(0.9, 0.1 * over + 0.08 * over * over);
    }

    private Gunnery() {}
}
