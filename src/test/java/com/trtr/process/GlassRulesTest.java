package com.trtr.process;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import com.trtr.chem.Mixture;
import com.trtr.chem.Substance;
import org.junit.jupiter.api.Test;

/** 玻璃配合料：生成的配方与规则类里的成分一致。 */
class GlassRulesTest {
    private static final double EPS = 1e-9;

    private static double amount(String json, String substance) {
        Matcher matcher = Pattern.compile('"' + substance + "\":\\s*([0-9.]+)").matcher(json);
        return matcher.find() ? Double.parseDouble(matcher.group(1)) : 0;
    }

    private static void assertRecipeMatches(String recipe, Mixture expected) throws IOException {
        String json = Files.readString(Path.of("src/main/resources/data/trtr/recipe", recipe + ".json"));
        for (Substance substance : expected.components()) {
            assertEquals(expected.amountOf(substance), amount(json, substance.id()), EPS, recipe + " " + substance);
        }
        assertEquals(expected.components().size(), json.split("trtr:composition")[1].split("}")[0].split(":").length - 2,
                recipe + " lists exactly the batch's components");
    }

    @Test
    void generatedBatchRecipesCarryTheSameCompositions() throws IOException {
        assertRecipeMatches("glass_batch_potash", GlassRules.potashBatch(false));
        assertRecipeMatches("glass_batch_potash_quartz", GlassRules.potashBatch(true));
        assertRecipeMatches("glass_batch_soda", GlassRules.sodaBatch(false));
        assertRecipeMatches("glass_batch_soda_quartz", GlassRules.sodaBatch(true));
        assertRecipeMatches("glass_batch_limeless", GlassRules.limelessBatch());
    }
}
