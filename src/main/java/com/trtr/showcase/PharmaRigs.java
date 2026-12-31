package com.trtr.showcase;

import static com.trtr.showcase.Rigs.add;
import static net.minecraft.core.Direction.UP;

import com.trtr.chem.ChemWorksSubstances;
import com.trtr.chem.FluidSubstances;
import com.trtr.chem.Heat;
import com.trtr.chem.Mixture;
import com.trtr.chem.OrganicSubstances;
import com.trtr.chem.PharmaSubstances;
import com.trtr.chem.Solution;
import com.trtr.pharma.FermenterBlockEntity;
import com.trtr.process.MedicineRules;

/** 药（docs/050）：乙酰化的药缸、磺胺那条染料链、还有正在长菌的发酵罐和它旁边的冰窖。 */
final class PharmaRigs {
    private static void base(Rig rig, int x, int z) {
        rig.set(x, 0, z, "minecraft:stone_bricks");
    }

    static void register() {
        add(Hall.LIFE, "aspirin_shop", 8, 4, rig -> {
            // 水浴上的乙酰化缸：水杨酸、乙酸酐和一滴硫酸，看着它在参观的时候结晶。
            base(rig, 1, 1);
            rig.campfire(1, 1, 1);
            rig.vessel(1, 2, 1, "stoneware_vat", Solution.of(1200,
                    Mixture.of(Heat.AMBIENT_K, OrganicSubstances.SALICYLIC_ACID, 4)
                            .plus(PharmaSubstances.ACETIC_ANHYDRIDE, 4)
                            .plus(FluidSubstances.SULFURIC_ACID, 0.2),
                    Heat.AMBIENT_K));
            // 旁边一缸刚从甑里切下来的醋酸，和收乙烯酮的吸收塔。
            rig.vessel(3, 1, 1, "large_barrel", Solution.of(400,
                    Mixture.of(Heat.AMBIENT_K, PharmaSubstances.ACETIC_ACID, 12), Heat.AMBIENT_K));
            rig.set(5, 1, 1, "gas_pipe");
            rig.vessel(5, 2, 1, "absorption_tower", Solution.of(400,
                    Mixture.of(Heat.AMBIENT_K, PharmaSubstances.ACETIC_ACID, 6), Heat.AMBIENT_K));
            // 浑液落底的地方：刮出来的才是一包阿司匹林。
            rig.vessel(7, 1, 1, "settling_tank", null);
            rig.chain(0, 3, "salicylic_acid", "aspirin");
            rig.supply("aspirin", 8);
            rig.supply("salicylic_acid", 8);
        });

        add(Hall.LIFE, "sulfa_works", 8, 4, rig -> {
            // 染料厂那条链：苯胺和醋酸在火上回流成乙酰苯胺，隔壁冷缸里氯磺化、氨解、水解。
            base(rig, 1, 1);
            rig.campfire(1, 1, 1);
            rig.vessel(1, 2, 1, "stoneware_vat", Solution.of(600,
                    Mixture.of(Heat.AMBIENT_K, OrganicSubstances.ANILINE, 3)
                            .plus(PharmaSubstances.ACETIC_ACID, 3),
                    Heat.AMBIENT_K));
            // 干缸：一滴水也没有，氯磺酸才留得住（有水它先水解回硫酸）。
            rig.vessel(3, 1, 1, "stoneware_vat", Solution.of(0,
                    Mixture.of(Heat.AMBIENT_K, PharmaSubstances.ACETANILIDE, 2)
                            .plus(PharmaSubstances.CHLOROSULFONIC_ACID, 4),
                    Heat.AMBIENT_K));
            // 吸收塔里的发烟硫酸，氯磺酸就是从这里来的。
            rig.vessel(5, 2, 1, "absorption_tower", Solution.of(0,
                    Mixture.of(Heat.AMBIENT_K, FluidSubstances.SULFURIC_ACID, 4)
                            .plus(FluidSubstances.SULFUR_TRIOXIDE, 4),
                    Heat.AMBIENT_K));
            rig.set(5, 1, 1, "gas_pipe");
            rig.vessel(7, 1, 1, "crystallising_pond", Solution.of(900,
                    Mixture.of(Heat.AMBIENT_K, PharmaSubstances.ACETSULFANILYL_CHLORIDE, 2)
                            .plus(FluidSubstances.AMMONIA, 4),
                    Heat.AMBIENT_K));
            rig.chain(0, 3, "acetanilide", "sulfanilamide");
            rig.supply("sulfanilamide", 8);
            rig.supply("acetanilide", 8);
        });

        add(Hall.LIFE, "penicillin_shop", 8, 4, rig -> {
            // 一罐正在长菌的青霉，旁边砌着冰窖；再旁边一缸下一炉的料液在火上烧开灭菌。
            base(rig, 1, 1);
            rig.campfire(1, 1, 1);
            rig.vessel(1, 2, 1, "stoneware_vat", Solution.of(2000,
                    Mixture.of(Heat.AMBIENT_K, PharmaSubstances.STARCH, 4)
                            .plus(ChemWorksSubstances.AMMONIUM_SULFATE, 1),
                    Heat.AMBIENT_K));
            base(rig, 3, 1);
            rig.set(3, 1, 1, "fermenter");
            for (int x = 4; x <= 5; x++) {
                for (int y = 1; y <= 2; y++) rig.set(x, y, 1, "minecraft:packed_ice");
            }
            charge(rig);
            // 提取那头：滤布架滤掉菌丝，蒸发锅里晾着浓缩。
            rig.vessel(7, 1, 1, "filter_rack", null);
            rig.use(1, 7, 1, 1, "filter_cloth", UP);
            rig.chain(0, 3, "mould_culture", "penicillin");
            rig.supply("penicillin", 4);
            rig.supply("mould_culture", 4);
            rig.supply("filter_cloth", 8);
        });
    }

    /** 像玩家那样配一炉：倒水、投料、装滤布，烧开灭菌，撤火放凉，接种，再让它长一阵。 */
    private static void charge(Rig rig) {
        FermenterBlockEntity vat = rig.be(3, 1, 1);
        if (vat == null) return;
        rig.use(2, 3, 1, 1, "minecraft:water_bucket", UP);
        rig.use(MedicineRules.FEED_PER_BATCH, 3, 1, 1, "flour", UP);
        rig.use(MedicineRules.NUTRIENT_SALT_PER_BATCH, 3, 1, 1, "ammonium_sulfate", UP);
        rig.use(1, 3, 1, 1, "filter_cloth", UP);
        rig.campfire(3, 0, 1); // 灭菌的那把火，一会儿撤掉
        for (int second = 0; second <= MedicineRules.STERILISE_SECONDS; second++) vat.stepSecond();
        rig.set(3, 0, 1, "minecraft:stone_bricks");
        for (int second = 0; second < 40; second++) vat.stepSecond(); // 冰窖边上很快就凉透
        rig.use(1, 3, 1, 1, "mould_culture", UP);
        for (int second = 0; second < 30; second++) vat.stepSecond();
        rig.check(vat.phase() == FermenterBlockEntity.Phase.GROWING, "fermenter growing");
    }

    private PharmaRigs() {}
}
