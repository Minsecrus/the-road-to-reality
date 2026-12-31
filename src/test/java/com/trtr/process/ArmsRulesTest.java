package com.trtr.process;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.trtr.chem.AlloySteel;
import com.trtr.chem.ArmsChemistry;
import com.trtr.chem.IronProperties.Quench;
import com.trtr.chem.IronProperties.Temper;
import com.trtr.chem.IronProperties.Treatment;
import com.trtr.chem.Mixture;
import com.trtr.process.ArmsRules.Suit;
import com.trtr.process.ArmsRules.Weapon;
import org.junit.jupiter.api.Test;

/** docs/047：几种合金钢各有各的热处理，混穿的甲挡不过整套。 */
class ArmsRulesTest {
    private static Treatment water(double temperK) {
        return new Treatment(Quench.WATER, (int) temperK);
    }

    private static double hardness(String grade, Treatment treatment) {
        return AlloySteel.hardness(ArmsChemistry.steel(grade, 10), treatment, 0);
    }

    private static double toughness(String grade, Treatment treatment) {
        return AlloySteel.toughness(ArmsChemistry.steel(grade, 10), treatment, false, false);
    }

    @Test
    void everyGradeWantsItsOwnHeat() {
        // Carbon steel: glass-hard and brittle as quenched, right at purple.
        Treatment purple = water(Temper.PURPLE.fromK());
        assertEquals(10, Weapon.SWORD.damage(hardness("steel", purple)));
        assertTrue(hardness("steel", water(0)) > hardness("steel", purple) && toughness("steel", water(0)) < 0.4);
        // High-speed steel laughs at the heat that tempers carbon steel, and stays brittle; about 560 °C is its own, past 630 °C it softens.
        assertEquals(toughness("high_speed", water(0)), toughness("high_speed", purple), 1e-9);
        assertEquals(0.85, toughness("high_speed", water(830)), 0.01);
        assertEquals(15, Weapon.SWORD.damage(hardness("high_speed", water(830))));
        assertTrue(hardness("high_speed", water(950)) < hardness("high_speed", water(830)) - 0.4);
        // Hadfield's steel: the water makes it tough, not hard; heated again it is brittle.
        assertEquals(hardness("manganese", Treatment.NONE), hardness("manganese", water(0)), 1e-9);
        assertTrue(toughness("manganese", Treatment.NONE) < 0.4 && toughness("manganese", water(0)) > 0.9 && toughness("manganese", water(750)) < 0.4);
        Mixture spring = ArmsChemistry.steel("spring", 10);
        assertEquals(AlloySteel.Grade.SPRING, AlloySteel.grade(spring));
        assertTrue(AlloySteel.durability(spring, 0.85, 1) > 2 * AlloySteel.durability(ArmsChemistry.steel("alloy", 10), 0.85, 1));
    }

    @Test
    void theSuitAddsUpAndMixingDoesNotBeatIt() {
        for (Suit suit : Suit.values()) {
            double armour = 0, slowing = 0;
            for (int piece = 0; piece < 4; piece++) {
                armour += suit.armour(piece, 99);
                slowing += suit.slowing(piece);
            }
            assertTrue(armour <= 20 && slowing <= 0.08 + 1e-9, suit + ": " + armour + ", " + slowing);
        }
        Suit m = Suit.COMPOSITE;
        assertEquals(ArmsRules.PHYSICAL, ArmsRules.absorbed(new Suit[] {m, m, m, m}, false), 1e-9);
        assertEquals(ArmsRules.BLAST, ArmsRules.absorbed(new Suit[] {m, m, m, m}, true), 1e-9);
        assertEquals(ArmsRules.BLAST, ArmsRules.absorbed(new Suit[] {m, Suit.NYLON, m, m}, true), 1e-9, "the nylon vest under the ceramic suit's other pieces");
        assertEquals(0, ArmsRules.absorbed(new Suit[] {null, Suit.NYLON, null, Suit.PLATE}, false), 1e-9);
    }
}
