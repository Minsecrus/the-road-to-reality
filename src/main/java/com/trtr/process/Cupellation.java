package com.trtr.process;

import static com.trtr.chem.LeadSilverSubstances.*;

import com.trtr.chem.Heat;
import com.trtr.chem.LeadSilverReactions;
import com.trtr.chem.Mixture;

/**
 * 灰吹法（docs/013 M3d）：粗铅在灰皿上敞开加热并鼓风，铅氧化成熔融的密陀僧被骨灰吸走，银不氧化，最后剩一粒银扣。纯 Java。
 */
public final class Cupellation {
    public static final double MIN_K = LeadSilverReactions.CUPELLATION.condition().minTempK();
    /** 每秒氧化的铅（mol）。一锭粗铅 5 秒吹完。 */
    public static final double RATE_MOL = 2;
    /** 密陀僧被灰皿吸走的份额；其余随烟挥发。 */
    public static final double ABSORBED_SHARE = 0.9;
    /** 一只灰皿吸得下的密陀僧（mol）：四锭粗铅。 */
    public static final double CUPEL_CAPACITY_MOL = 36;

    /** 一步的结果：皿上剩下的金属、这一秒灰皿吸进去的密陀僧、挥发掉的密陀僧。 */
    public record Step(Mixture metal, double absorbed, double fume) {
        public double oxidised() {
            return absorbed + fume;
        }
    }

    /** 一步（1 秒）。不到 1170 K、没有鼓风、灰皿吸饱了，都不动。 */
    public static Step step(Mixture metal, double temperatureK, boolean blast, double cupelRoomMol) {
        double lead = metal.amountOf(LEAD);
        if (temperatureK < MIN_K || !blast || lead <= 0 || cupelRoomMol <= 1e-9) {
            return new Step(metal, 0, 0);
        }
        double oxidised = Math.min(Math.min(lead, RATE_MOL), cupelRoomMol / ABSORBED_SHARE);
        if (oxidised > 1e-9) com.trtr.chem.ReactionLog.record(LeadSilverReactions.CUPELLATION);
        return new Step(metal.plus(LEAD, -oxidised), oxidised * ABSORBED_SHARE, oxidised * (1 - ABSORBED_SHARE));
    }

    /** "闪光"：最后一层氧化膜破开，皿上只剩银。 */
    public static boolean finished(Mixture metal) {
        return metal.amountOf(LEAD) <= 1e-9 && noble(metal) > 0;
    }

    /** 不氧化的贵金属：银、金、铂（docs/013 "金银不氧化"）。 */
    public static double noble(Mixture metal) {
        double total = metal.amountOf(SILVER);
        for (String id : new String[] {"gold", "platinum"}) {
            com.trtr.chem.Substance substance = com.trtr.chem.TRTRSubstances.byId(id);
            if (substance != null) total += metal.amountOf(substance);
        }
        return total;
    }

    /** 吸了密陀僧的灰皿：骨灰加密陀僧。砸碎回炉加炭，铅收得回来。 */
    public static Mixture spentCupel(Mixture cupel, double absorbedLitharge) {
        return cupel.plus(LITHARGE, absorbedLitharge).atTemperature(Heat.AMBIENT_K);
    }

    private Cupellation() {}
}
