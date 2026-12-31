package com.trtr.showcase;

import java.util.List;

import com.trtr.process.ScribeRules;
import com.trtr.settler.Desk;
import com.trtr.settler.Professions;
import com.trtr.settler.ScribeBooks;
import com.trtr.settler.ScribeDesk;
import com.trtr.settler.Settlement;
import com.trtr.settler.SettlerModule;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.enchantment.Enchantment;

/** The settlement's library, east of the watchmen's lodge: eighteen shelves round a lectern, open to the street, a door to the plaza, and a scribe. */
final class ScribeRigs {
    static void library(Rig rig, Settlement settlement) {
        var level = rig.stage.level;
        rig.fill(38, -1, 1, 43, -1, 5, "minecraft:spruce_planks");
        for (int x = 38; x <= 43; x++) {
            if (x != 39) rig.fill(x, 0, 5, x, 1, 5, "minecraft:bookshelf"); // the gap is the way in from the road
        }
        for (int x = 38; x <= 43; x += 5) {
            rig.fill(x, 0, 3, x, 1, 4, "minecraft:bookshelf");
            rig.fill(x, 2, 2, x, 2, 4, "minecraft:spruce_planks");
            rig.fill(x, 0, 1, x, 2, 1, "minecraft:spruce_log");
        }
        rig.fill(38, 2, 5, 43, 2, 5, "minecraft:spruce_planks");
        rig.fill(38, 3, 1, 43, 3, 5, "minecraft:spruce_slab[type=bottom]");
        rig.set(39, 2, 3, "minecraft:lantern[hanging=true]");
        rig.set(42, 2, 3, "minecraft:lantern[hanging=true]");
        rig.loose(41, 0, 3, "minecraft:lectern[facing=north]"); // the sheets on it come and go
        rig.stage.chest(rig.p(24, 0, 8), List.of(new ItemStack(Items.PAPER, 64), new ItemStack(Items.PAPER, 64), new ItemStack(SettlerModule.INK_STICK.get(), 48),
                new ItemStack(Items.LEATHER, 16), book(rig, "protection", 3), book(rig, "respiration", 2), book(rig, "mending", 1)));
        ScribeBooks.grantAll(level, LateRigs.FOUNDER);
        CraftRigs.hire(rig, settlement, Professions.SCRIBE, rig.p(41, 0, 3), 40);
        // A long copy nearly done and two more on order.
        BlockPos desk = rig.p(41, 0, 3);
        Holder<Enchantment> sharpness = enchantment(rig, "sharpness");
        settlement.openDesk(desk).begin(new Desk.Copy(sharpness.unwrapKey().orElseThrow().location(), 5, true),
                0.85 * ScribeRules.pages(sharpness.value().getMinCost(5)));
        rig.check(ScribeDesk.order(level, settlement, desk, ResourceLocation.withDefaultNamespace("fortune"), 3)
                && ScribeDesk.order(level, settlement, desk, ResourceLocation.withDefaultNamespace("unbreaking"), 3), "two books ordered at the lectern");
    }

    private static Holder<Enchantment> enchantment(Rig rig, String name) {
        return ScribeBooks.enchantment(rig.stage.level.registryAccess(), ResourceLocation.withDefaultNamespace(name));
    }

    private static ItemStack book(Rig rig, String name, int level) {
        return ScribeBooks.copy(enchantment(rig, name), level);
    }

    private ScribeRigs() {}
}
