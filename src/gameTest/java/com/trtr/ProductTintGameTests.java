package com.trtr;

import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.function.ToIntFunction;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.trtr.chem.Mixture;
import com.trtr.chem.TRTRSubstances;
import com.trtr.component.Compositions;
import com.trtr.integration.ProductTints;
import com.trtr.process.ProductForm;
import com.trtr.synthesis.SynthesisModule;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** docs/033：原来共用一张图的通用物品接到“成分 → 染色”上。颜色规则在服务端也算得出来，这里核对规则和资源。 */
@GameTestHolder(TRTR.MODID)
@PrefixGameTestTemplate(false)
public class ProductTintGameTests {
    private static int tint(Item item, ItemStack stack) {
        for (var entry : ProductTints.all().entrySet()) {
            if (entry.getKey().get() == item) return entry.getValue().applyAsInt(stack);
        }
        throw new IllegalStateException(item + " is not tinted");
    }

    @GameTest(template = "empty")
    public static void genericProductsAreColouredByWhatTheyHold(GameTestHelper helper) {
        helper.assertTrue(ProductTints.all().size() == 12, "Twelve items are connected, got " + ProductTints.all().size());
        Item crushed = TRTRItems.CRUSHED_ORE.get();
        int quartz = tint(crushed, Compositions.with(crushed, Mixture.of(293, TRTRSubstances.SILICA, 10)));
        int chalcocite = tint(crushed, Compositions.with(crushed, Mixture.of(293, TRTRSubstances.CHALCOCITE, 10)));
        helper.assertTrue(quartz != chalcocite, "Crushed quartz and crushed chalcocite are told apart");
        helper.assertTrue(quartz == ProductForm.tintOfLoose(Mixture.of(293, TRTRSubstances.SILICA, 10)), "By the rule of the loose goods");

        Item crude = TRTRItems.CRUDE_COPPER.get();
        int copper = tint(crude, Compositions.with(crude, Mixture.of(293, TRTRSubstances.COPPER, 10)));
        int leady = tint(crude, Compositions.with(crude, Mixture.of(293, TRTRSubstances.COPPER, 6).plus(com.trtr.chem.LeadSilverSubstances.LEAD, 4)));
        helper.assertTrue(copper == ProductForm.tintOfMetal(Mixture.of(293, TRTRSubstances.COPPER, 10)) && copper != leady,
                "Crude copper shows the lead in it");

        Item gauze = SynthesisModule.PLATINUM_GAUZE.get();
        ItemStack fresh = new ItemStack(gauze);
        ItemStack poisoned = new ItemStack(gauze);
        SynthesisModule.setActivity(poisoned, 0.2);
        helper.assertTrue(tint(gauze, fresh) == ProductForm.tintOfCatalyst(1) && tint(gauze, poisoned) == ProductForm.tintOfCatalyst(0.2)
                && tint(gauze, fresh) != tint(gauze, poisoned), "A poisoned gauze looks poisoned");
        Item net = com.trtr.chemworks.ChemWorksModule.PLATINUM_NET.get();
        ItemStack usedNet = Compositions.with(net, Compositions.of(new ItemStack(net))
                .plus(com.trtr.chem.BronzeSubstances.ARSENIC_TRIOXIDE, 5));
        helper.assertTrue(tint(net, usedNet) != tint(net, new ItemStack(net)), "So does a platinum net that has passed arsenic");

        // A stack without a composition keeps the item's usual colour: never white, never black.
        for (var entry : ProductTints.all().entrySet()) {
            int colour = entry.getValue().applyAsInt(new ItemStack(entry.getKey().get()));
            int brightest = Math.max(colour >> 16 & 255, Math.max(colour >> 8 & 255, colour & 255));
            helper.assertTrue(colour != 0xffffff && brightest >= 0x40, entry.getKey().get() + " plain: " + Integer.toHexString(colour));
        }
        helper.succeed();
    }

    /** Layer 0 is the grey body under textures/item/tint, layer 1 its outline; both sprites exist. */
    @GameTest(template = "empty")
    public static void tintedItemsHaveABodyAndAnOutline(GameTestHelper helper) throws java.io.IOException {
        for (var item : ProductTints.all().keySet()) {
            String id = BuiltInRegistries.ITEM.getKey(item.get()).getPath();
            JsonObject textures;
            try (var in = TRTR.class.getResourceAsStream("/assets/trtr/models/item/" + id + ".json")) {
                helper.assertTrue(in != null, "Item model of " + id);
                textures = JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject().getAsJsonObject("textures");
            }
            helper.assertTrue(textures.get("layer0").getAsString().equals("trtr:item/tint/" + id)
                    && textures.get("layer1").getAsString().equals("trtr:item/tint/" + id + "_outline"), id + ": " + textures);
            for (String sprite : new String[] {id, id + "_outline"}) {
                try (var in = TRTR.class.getResourceAsStream("/assets/trtr/textures/item/tint/" + sprite + ".png")) {
                    helper.assertTrue(in != null, "Sprite item/tint/" + sprite);
                }
            }
        }
        ToIntFunction<ItemStack> any = ProductTints.all().values().iterator().next();
        helper.assertTrue(any != null, "The table is not empty");
        helper.succeed();
    }
}
