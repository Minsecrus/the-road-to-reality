package com.trtr.polymer;

import com.trtr.chem.Atoms;
import com.trtr.chem.FluidSubstances;
import com.trtr.chem.Heat;
import com.trtr.chem.Mixture;
import com.trtr.chem.PolymerReactions;
import com.trtr.chem.PolymerSubstances;
import com.trtr.chem.Reaction;
import com.trtr.process.MaterialCompatibility;
import com.trtr.process.PolymerRules;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** 聚合物一章的规则（docs/046）：反应守恒、凝聚要酸、硫化配比、聚合釜的压力窗口。 */
class PolymerRulesTest {

    /** 每条反应原子守恒，按限制反应物转化（本模块的反应不在共享的 ReactionBalanceTest 名单里）。 */
    @Test
    void everyReactionConservesAtoms() {
        for (Reaction reaction : PolymerReactions.all()) {
            Reaction.Condition condition = reaction.condition();
            Mixture charge = Mixture.empty(Math.min(condition.maxTempK(), condition.minTempK() + 1));
            for (var reactant : reaction.reactants().entrySet()) {
                charge = charge.plus(reactant.getKey(), reactant.getValue());
            }
            if (condition.catalyst() != null) charge = charge.plus(condition.catalyst(), 0.1);
            Reaction.Result result = reaction.solve(charge);
            assertTrue(result.occurred(), reaction.id());
            Atoms.assertConserved(Atoms.of(charge), Atoms.of(result.output()), reaction.id());
        }
    }

    /** 胶乳不碰酸就一直是胶乳；滴了酸整缸凝成生胶。 */
    @Test
    void latexCurdlesOnlyWithAcid() {
        Mixture latex = Mixture.of(300, PolymerSubstances.LATEX_RUBBER, 5);
        assertFalse(PolymerReactions.LATEX_COAGULATION.solve(latex).occurred());
        Reaction.Result curdled = PolymerReactions.LATEX_COAGULATION
                .solve(latex.plus(FluidSubstances.SULFURIC_ACID, 0.2));
        assertTrue(curdled.occurred());
        assertEquals(5, curdled.output().amountOf(PolymerSubstances.NATURAL_RUBBER), 1e-9);
        assertEquals(0.2, curdled.output().amountOf(FluidSubstances.SULFURIC_ACID), 1e-9, "酸是凝聚剂，不进产物");
    }

    /** 硫化的配比档：少于 2% 不熟，2～8% 软胶，25% 以上硬橡胶。 */
    @Test
    void cureGrades() {
        double rubber = PolymerRules.COAGULUM_MOL;
        assertEquals(PolymerRules.Cure.UNDER, PolymerRules.cure(PolymerRules.sulfurFraction(rubber, 0.01)));
        assertEquals(PolymerRules.Cure.SOFT, PolymerRules.cure(PolymerRules.sulfurFraction(rubber, 0.13)));
        assertEquals(PolymerRules.Cure.EBONITE, PolymerRules.cure(PolymerRules.sulfurFraction(rubber, 1.3)));
    }

    /**
     * 聚合釜的压力窗口自洽：常温下压缩机打得进的量，加热到工作点后在 1200 atm 之上、壳体上限之下，
     * 乙烯聚合的温度窗口也盖住工作点。氧配到飞温线以上时飞温反应真的能走。
     */
    @Test
    void autoclaveWindowIsReachable() {
        // 压缩机打到热釜里，room 按当下温度算：装到工作温度容积的九成
        double capAtWork = new com.trtr.chem.GasMixture(Mixture.empty(PolymerRules.JACKET_K),
                PolymerRules.AUTOCLAVE_VOLUME_BLOCKS, PolymerRules.JACKET_K).room(PolymerRules.AUTOCLAVE_MAX_ATM);
        Mixture charged = Mixture.of(PolymerRules.JACKET_K, com.trtr.chem.PetroleumSubstances.ETHYLENE, capAtWork * 0.9);
        double hot = new com.trtr.chem.GasMixture(charged, PolymerRules.AUTOCLAVE_VOLUME_BLOCKS, PolymerRules.JACKET_K).pressureAtm();
        assertTrue(hot >= PolymerRules.LDPE_MIN_ATM, "工作点压力 " + hot);
        assertTrue(hot <= PolymerRules.AUTOCLAVE_MAX_ATM, "壳体受得住 " + hot);
        Reaction.Condition window = PolymerReactions.ETHYLENE_POLYMERISATION.condition();
        assertTrue(window.minTempK() <= PolymerRules.JACKET_K && PolymerRules.JACKET_K <= window.maxTempK());
        // 飞温
        Mixture runaway = charged.plus(com.trtr.chem.TRTRSubstances.OXYGEN,
                charged.amountOf(com.trtr.chem.PetroleumSubstances.ETHYLENE) * 2 * PolymerRules.RUNAWAY_OXYGEN);
        assertTrue(PolymerReactions.ETHYLENE_RUNAWAY.solve(runaway).occurred());
    }

    /**
     * 丁苯的链段配方对得上胎面胶的通值（苯乙烯 23.5% 质量上下），质量法的配比对三种胶都落在同一档；
     * Phillips 的窗口在带水的釜（373 K、30～50 atm）里真的够得着。
     */
    @Test
    void sbrAndPhillipsWindows() {
        double styreneShare = 104.15 / PolymerSubstances.SBR.molarMass();
        assertTrue(styreneShare > 0.22 && styreneShare < 0.26, "苯乙烯质量分数 " + styreneShare);
        // 半段丁苯（214 g）配 0.3 mol 硫是 4.5%：软胶档，和天然胶同一把尺
        double grams = 0.5 * PolymerSubstances.SBR.molarMass();
        assertEquals(PolymerRules.Cure.SOFT, PolymerRules.cure(PolymerRules.sulfurFractionOf(grams, 0.3)));
        assertEquals(PolymerRules.Cure.UNDER, PolymerRules.cure(PolymerRules.sulfurFractionOf(grams, 0.05)));
        // 带水的釜恒温在沸点上：373 K 在共聚和 Phillips 的窗口里
        Reaction.Condition sbr = PolymerReactions.SBR_COPOLYMERISATION.condition();
        Reaction.Condition phillips = PolymerReactions.PHILLIPS_POLYMERISATION.condition();
        assertTrue(sbr.minTempK() <= 373 && 373 <= sbr.maxTempK());
        assertTrue(phillips.minTempK() <= 373 && 373 <= phillips.maxTempK());
        // 8 mol 乙烯在 0.004 格、373 K 下过 30 atm、安全阀（50 atm）放掉的那部分仍留在窗口里
        double atm = new com.trtr.chem.GasMixture(Mixture.of(373, com.trtr.chem.PetroleumSubstances.ETHYLENE, 8),
                PolymerRules.AUTOCLAVE_VOLUME_BLOCKS, 373).pressureAtm();
        assertTrue(atm >= PolymerRules.HDPE_MIN_ATM, "压力 " + atm);
        assertTrue(PolymerRules.HDPE_MIN_ATM < PolymerRules.WATER_POT_VENT_ATM);
    }

    /** 纤维的窗口自洽（docs/046）：干釜的夹套温度在尼龙缩聚窗口里；芳纶的缩聚窗口冷得够着常温、
     * 热不过水解线；熔纺的门槛在尼龙 66 的熔点之上。 */
    @Test
    void fibreWindowsAreReachable() {
        Reaction.Condition nylon = PolymerReactions.NYLON_POLYCONDENSATION.condition();
        assertTrue(nylon.minTempK() <= PolymerRules.JACKET_K && PolymerRules.JACKET_K <= nylon.maxTempK(),
                "干釜的 540 K 必须落在缩聚窗口里");
        Reaction.Condition aramid = PolymerReactions.ARAMID_POLYCONDENSATION.condition();
        assertTrue(aramid.minTempK() <= Heat.AMBIENT_K && Heat.AMBIENT_K <= aramid.maxTempK(), "冷缸常温就走");
        assertTrue(aramid.maxTempK() < 373, "热了酰氯先被水解，窗口必须冷");
        assertTrue(PolymerRules.NYLON_SPIN_K > PolymerSubstances.NYLON66.meltK(), "纺位在熔点之上");
        // 带水的釜恒温在 373：尼龙的窗口够不着——干釜才是它的家
        assertTrue(nylon.minTempK() > 373);
    }

    /** 耐蚀表的聚合物行说到做到：聚乙烯装碱和盐酸、PTFE 装氢氟酸都完好，铁装那几样会坏。 */
    @Test
    void polymerRowsHoldWhatIronCannot() {
        assertEquals(MaterialCompatibility.Rating.OK, MaterialCompatibility.cell(
                MaterialCompatibility.Material.POLYETHYLENE, MaterialCompatibility.Content.CAUSTIC));
        assertEquals(MaterialCompatibility.Rating.OK, MaterialCompatibility.cell(
                MaterialCompatibility.Material.PVC, MaterialCompatibility.Content.HYDROCHLORIC));
        assertEquals(MaterialCompatibility.Rating.OK, MaterialCompatibility.cell(
                MaterialCompatibility.Material.PTFE, MaterialCompatibility.Content.HYDROFLUORIC));
        assertEquals(MaterialCompatibility.Rating.FAIL, MaterialCompatibility.cell(
                MaterialCompatibility.Material.IRON, MaterialCompatibility.Content.HYDROCHLORIC));
    }
}
