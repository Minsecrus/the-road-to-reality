package com.trtr.showcase;

import static com.trtr.showcase.Rigs.add;
import static net.minecraft.core.Direction.UP;

import com.trtr.chem.FluidSubstances;
import com.trtr.chem.Heat;
import com.trtr.chem.Mixture;
import com.trtr.chem.Oils;
import com.trtr.chem.OrganicSubstances;
import com.trtr.chem.Solution;
import com.trtr.process.Coking;

/** The coal-tar hall (docs/038): the still under its column, the dye vats, and the bakelite shop. */
final class OrganicRigs {
    private static void base(Rig rig, int x, int z) {
        rig.set(x, 0, z, "minecraft:stone_bricks");
    }

    static void register() {
        add(Hall.ORGANIC, "tar_still", 8, 4, rig -> {
            // The still charged with forty coals' tar, three column sections, the condenser at the head,
            // the receiver on posts under it. It cuts the tar apart while the hall is watched.
            base(rig, 1, 1);
            rig.campfire(1, 1, 1);
            rig.vessel(1, 2, 1, "retort", Oils.of(Coking.tarPerCoal().scaled(40)));
            for (int y = 3; y <= 5; y++) rig.set(1, y, 1, "fractionating_column");
            rig.set(2, 5, 1, "condenser");
            rig.posts(2, 1, 4);
            rig.vessel(2, 4, 1, "large_barrel", null);
            // A barrel of the oven's liquor, pitch already settling, and the paved yard it all pays for.
            rig.vessel(4, 1, 1, "large_barrel", Solution.of(2000,
                    Mixture.of(Heat.AMBIENT_K, FluidSubstances.AMMONIA, 4).plusAll(Coking.tarPerCoal().scaled(60)), Heat.AMBIENT_K));
            // The yard sits one row in front of the chain (z=3), which paves its own slabs where the steps stand.
            for (int x = 3; x <= 6; x++) rig.set(x, 0, 2, "tarmac");
            rig.set(6, 1, 1, "timber_prop[tarred=true]");
            rig.chain(0, 3, "coal_tar_pitch", "naphthalene", "carbolic_acid", "salicylic_acid", "bakelite");
            rig.supply("coal_tar_pitch", 8);
            rig.supply("minecraft:gravel", 32);
        });

        add(Hall.ORGANIC, "dye_works", 8, 4, rig -> {
            // Perkin's vat mid-oxidation: the purple falls while the visitor looks on; beside it the red of alizarin.
            base(rig, 1, 1);
            rig.vessel(1, 1, 1, "stoneware_vat", Solution.of(400,
                    Mixture.of(Heat.AMBIENT_K, OrganicSubstances.ANILINE, 12)
                            .plus(OrganicSubstances.SODIUM_CHROMATE, 8).plus(FluidSubstances.SULFURIC_ACID, 20),
                    Heat.AMBIENT_K));
            base(rig, 3, 1);
            rig.campfire(3, 1, 1);
            rig.vessel(3, 2, 1, "stoneware_vat", Solution.of(400,
                    Mixture.of(Heat.AMBIENT_K, OrganicSubstances.ANTHRACENE, 2)
                            .plus(OrganicSubstances.SODIUM_CHROMATE, 4).plus(FluidSubstances.SULFURIC_ACID, 10),
                    Heat.AMBIENT_K));
            // What the dyes are for.
            rig.set(5, 1, 1, "minecraft:purple_wool");
            rig.set(6, 1, 1, "minecraft:red_wool");
            rig.chain(0, 3, "mauveine", "mauve_cloth", "alizarin", "turkey_red_cloth");
            rig.supply("mauveine", 2);
            rig.supply("alizarin", 2);
            rig.supply("alum", 4);
            rig.supply("cloth", 8);
        });

        add(Hall.ORGANIC, "bakelite_shop", 8, 4, rig -> {
            // The wood retort fired and charged: the liquor condenses while the soak runs. The press cures its sheets.
            base(rig, 1, 1);
            rig.campfire(1, 1, 1);
            rig.set(1, 2, 1, "wood_retort");
            rig.use(8, 1, 2, 1, "minecraft:oak_log", UP);
            rig.set(2, 2, 1, "condenser");
            rig.vessel(2, 1, 1, "stoneware_vat", null);
            base(rig, 4, 1);
            rig.campfire(4, 1, 1);
            rig.vessel(4, 2, 1, "stoneware_vat", Solution.of(300,
                    Mixture.of(Heat.AMBIENT_K, OrganicSubstances.PHENOL, 3)
                            .plus(OrganicSubstances.FORMALDEHYDE, 3).plus(FluidSubstances.HYDROCHLORIC_ACID, 1),
                    Heat.AMBIENT_K));
            base(rig, 6, 1);
            rig.campfire(6, 1, 1);
            rig.set(6, 2, 1, "moulding_press");
            rig.use(4, 6, 2, 1, "bakelite_resin", UP);
            rig.chain(0, 3, "minecraft:oak_log", "minecraft:charcoal", "bakelite_resin", "bakelite", "porcelain_insulator");
            rig.supply("bakelite_resin", 8);
            rig.supply("minecraft:oak_log", 16);
        });
    }

    private OrganicRigs() {}
}
