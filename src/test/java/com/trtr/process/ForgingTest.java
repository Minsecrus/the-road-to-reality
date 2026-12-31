package com.trtr.process;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;

import com.trtr.process.Forging.Product;
import org.junit.jupiter.api.Test;

/** docs/013 锻打：成品之间不撞形。 */
class ForgingTest {
    @Test
    void everyProductHasItsOwnRecipeApartFromKnifeAndChisel() {
        for (Product product : Product.values()) {
            List<Product> same = Forging.matching(product.stock(), product.bars(), product.target());
            if (product == Product.KNIFE_HEAD || product == Product.CHISEL_HEAD) {
                assertEquals(2, same.size());
            } else {
                assertEquals(List.of(product), same);
            }
            assertTrue(product.bars() <= Forging.MAX_STOCK);
        }
    }
}
