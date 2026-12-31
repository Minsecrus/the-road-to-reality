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
