package com.trtr.chem;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class FormulaTest {
    @Test
    void parsesNestedGroupsAndRejectsMalformedInput() {
        Formula f = Formula.parse("Fe2(SO4)3");
        assertEquals(2, f.atoms().get(Element.FE));
        assertEquals(3, f.atoms().get(Element.S));
        assertEquals(12, f.atoms().get(Element.O));
        assertEquals(399.858, f.molarMass(), 1e-9);

        assertThrows(IllegalArgumentException.class, () -> Formula.parse("Fe2(SO4"));
        assertThrows(IllegalArgumentException.class, () -> Formula.parse("h2o"));
        assertThrows(IllegalArgumentException.class, () -> Formula.parse(""));
    }
}
