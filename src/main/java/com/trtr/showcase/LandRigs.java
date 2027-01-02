package com.trtr.showcase;

import static com.trtr.showcase.Rigs.add;

import net.minecraft.core.Direction;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/** What grows on the land on its way to people (docs/020): the bolting mill, a glasshouse, a coppice and tapped trees. */
final class LandRigs {
    static void register() {
        add(Hall.LIFE, "bolting_mill", 12, 5, rig -> {
            // The wheel turns the millstone; the chest beside it is shaken by the same spindle and takes the meal as it comes.
            rig.wheel(2, 1, 3);
            rig.set(2, 0, 2, "wooden_shaft[axis=z]");
            rig.set(2, 0, 3, "millstone[facing=north]");
            rig.set(3, 0, 3, "bolter[facing=north]");
            rig.use(3, 0, 3, rig.stack("cloth"), Direction.UP);
            rig.use(2, 0, 3, new ItemStack(Items.WHEAT, 64), Direction.UP);
            rig.chain(5, 4, "minecraft:wheat", "flour", "white_flour", "middlings", "bran");
            rig.supply("minecraft:wheat", 64);
            rig.supply("cloth", 2);
        });
        add(Hall.LIFE, "glasshouse", 9, 8, rig -> {
            // Seven by seven of glass over a wheat field with a pool in the middle: shut tight, warm and damp.
            for (int x = 1; x <= 5; x++) {
                for (int z = 1; z <= 5; z++) {
                    if (x == 3 && z == 3) rig.water(x, -1, z);
                    else {
                        rig.loose(x, -1, z, "minecraft:farmland[moisture=7]");
                        rig.loose(x, 0, z, "minecraft:wheat[age=" + ((x + z) % 8) + "]");
                    }
                }
            }
            for (int x = 0; x <= 6; x++) {
                for (int z = 0; z <= 6; z++) {
                    boolean wall = x == 0 || x == 6 || z == 0 || z == 6;
                    for (int y = 0; y <= 2; y++) if (wall) rig.set(x, y, z, "minecraft:glass");
                    rig.set(x, 3, z, "minecraft:glass");
                }
            }
            rig.supply("minecraft:wheat_seeds", 16);
            rig.supply("minecraft:oak_trapdoor", 4);
            rig.supply("heating_pipe", 8);
        });
        add(Hall.LIFE, "coppice_and_tapping", 12, 6, rig -> {
            var level = rig.stage.level;
            // An oak stool cut eight years ago, in its pole stage; a birch planted today, still a sapling at the end.
            rig.set(1, -1, 2, "minecraft:dirt");
            rig.loose(1, 0, 2, "coppice_stool[wood=oak,shoots=3]");
            com.trtr.life.Woodland.plantedYearsAgo(level, rig.p(1, 0, 2), 8);
            rig.set(3, -1, 2, "minecraft:dirt");
            rig.loose(3, 0, 2, "minecraft:birch_sapling");
            com.trtr.life.Woodland.plantedYearsAgo(level, rig.p(3, 0, 2), 0);
            // A spruce and a jungle tree, each cut once with a knife some days ago (the hall's clock stands still): what ran is in the cups.
            tree(rig, 6, 2, "minecraft:spruce_log", "minecraft:spruce_leaves");
            rig.sneakUse(6, 1, 2, rig.stack("flint_knife"), Direction.NORTH);
            tree(rig, 9, 2, "minecraft:jungle_log", "minecraft:jungle_leaves");
            rig.sneakUse(9, 1, 2, rig.stack("flint_knife"), Direction.NORTH);
            long days = (long) (3 * com.trtr.process.Tapping.DAY_TICKS);
            for (int x : new int[] {6, 9}) {
                com.trtr.life.Woodland.backdate(level, rig.p(x, 1, 2), days);
                com.trtr.life.Woodland.backdate(level, rig.p(x, 0, 2), days);
                rig.state(x, 1, 2).tick(level, rig.p(x, 1, 2), level.random);
            }
            rig.supply("flint_knife", 2);
            rig.supply("jar", 2);
        });
        add(Hall.LIFE, "crock_and_pond", 12, 6, rig -> {
            var level = rig.stage.level;
            // A crock of ale boiled, pitched and left three weeks (the hall's clock stands still, so it was set going long ago).
            rig.set(1, 0, 2, "brewing_crock");
            rig.use(1, 0, 2, new ItemStack(Items.WATER_BUCKET), Direction.UP);
            rig.use(1, 0, 2, rig.stack("barley", 2), Direction.UP);
            rig.use(1, 0, 2, rig.stack("yeast"), Direction.UP);
            com.trtr.life.Crock.Pot pot = rig.be(1, 0, 2);
            for (int second = 0; second < com.trtr.life.Crock.BOIL_SECONDS; second++) pot.stepSecondAt(level, 400);
            pot.stepSecond(level);
            pot.backdate(21 * 24000);
            pot.stepSecond(level);
            // A fishpond with a weir, fed a little.
            for (int x = 5; x <= 10; x++) for (int z = 1; z <= 4; z++) rig.water(x, -1, z);
            rig.set(7, -1, 2, "fish_weir");
            com.trtr.environment.Pollution.addNutrients(level, rig.p(8, -1, 2), 20);
            rig.supply("barley", 16);
            rig.supply("yeast", 2);
            rig.supply("minecraft:glass_bottle", 8);
            rig.supply("manure", 8);
        });
    }

    /** A trunk of five on dirt with a crown of leaves about its top. */
    private static void tree(Rig rig, int x, int z, String log, String leaves) {
        // A rebuilt hall replaces its blocks without felling them: what the woodland book held for this spot is void.
        for (int y = 0; y < 5; y++) com.trtr.life.Woodland.forget(rig.stage.level, rig.p(x, y, z));
        rig.set(x, -1, z, "minecraft:dirt");
        for (int y = 0; y < 5; y++) rig.loose(x, y, z, log);
        for (int y = 3; y < 5; y++) {
            rig.loose(x + 1, y, z, leaves + "[distance=1]");
            rig.loose(x - 1, y, z, leaves + "[distance=1]");
            rig.loose(x, y, z + 1, leaves + "[distance=1]");
            rig.loose(x, y, z - 1, leaves + "[distance=1]");
        }
        rig.loose(x, 5, z, leaves + "[distance=1]");
    }

    private LandRigs() {}
}
