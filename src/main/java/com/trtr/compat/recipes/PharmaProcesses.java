package com.trtr.compat.recipes;

import java.util.List;

import com.trtr.chem.Heat;
import com.trtr.chem.Mixture;
import com.trtr.chem.PharmaReactions;
import com.trtr.chem.PharmaSubstances;
import com.trtr.chem.Reaction;
import com.trtr.chem.Solution;
import com.trtr.chem.Substance;
import com.trtr.organic.WoodRetortBlockEntity;
import com.trtr.pharma.PharmaModule;
import com.trtr.process.MedicineRules;

/**
 * 药一章的查看器条目（docs/050，类别 MEDICINE）：木醋液里分出醋酸、乙烯酮法的乙酸酐、
 * 阿司匹林、磺胺那条染料链、发酵罐里的青霉素，以及医馆用药。
 * 数值一律从 process.MedicineRules、反应条件和设备常数取，不另抄。
 */
public final class PharmaProcesses {
    public static List<ProcessEntry> all() {
        return List.of(
                // 醋酸：木醋液在甑上分馏，甲醇先跑、水次之，醋酸留在釜底。
                ProcessEntry.of(ProcessCategory.MEDICINE, "acetic_acid")
                        .in(aqueous(Solution.of(200, Mixture.of(Heat.AMBIENT_K, PharmaSubstances.ACETIC_ACID, 1)
                                .plus(com.trtr.chem.OrganicSubstances.METHANOL, 0.5), Heat.AMBIENT_K)))
                        .out(aqueous(Solution.of(0, Mixture.of(Heat.AMBIENT_K, PharmaSubstances.ACETIC_ACID, 1), Heat.AMBIENT_K)))
                        .cond("acetic_cut", Arg.num(com.trtr.chem.OrganicSubstances.METHANOL.boilK()),
                                Arg.num(PharmaSubstances.ACETIC_ACID.boilK()),
                                Arg.num(WoodRetortBlockEntity.ACETIC_ACID_MOL_PER_LOG, 1))
                        .build(),
                // 乙酸酐：醋酸蒸气过热管裂解成乙烯酮，通进冷醋酸里成酐。
                reaction("acetic_anhydride", PharmaReactions.ACETIC_CRACKING)
                        .in(aqueous(Solution.of(0, Mixture.of(Heat.AMBIENT_K, PharmaSubstances.ACETIC_ACID, 2), Heat.AMBIENT_K)))
                        .in("trtr:gas_pipe", 1).in("trtr:phosphorite", 1)
                        .out(aqueous(Solution.of(0, Mixture.of(Heat.AMBIENT_K, PharmaSubstances.ACETIC_ANHYDRIDE, 1), Heat.AMBIENT_K)))
                        .cond("ketene", Arg.num(PharmaReactions.ACETIC_CRACKING.condition().minTempK()),
                                Arg.num(PharmaReactions.ACETIC_CRACKING.condition().maxTempK()),
                                Arg.num(PharmaReactions.ACETIC_ANHYDRIDE_FORMATION.condition().maxTempK()))
                        .build(),
                // 阿司匹林：水杨酸加乙酸酐，一滴硫酸，90 ℃；凉下来结晶，刮成药包。
                reaction("aspirin", PharmaReactions.ASPIRIN_ACETYLATION)
                        .in("trtr:salicylic_acid", 1)
                        .in(aqueous(Solution.of(0, Mixture.of(Heat.AMBIENT_K, PharmaSubstances.ACETIC_ANHYDRIDE, 1), Heat.AMBIENT_K)))
                        .out("trtr:aspirin", 1)
                        .cond("acetylation", Arg.num(PharmaReactions.ASPIRIN_ACETYLATION.condition().minTempK()),
                                Arg.num(PharmaReactions.ASPIRIN_ACETYLATION.condition().maxTempK()),
                                Arg.num(PharmaModule.ASPIRIN_MOL, 2))
                        .build(),
                // 乙酰苯胺：苯胺和醋酸回流，把氨基护起来。
                reaction("acetanilide", PharmaReactions.ACETANILIDE_ACETYLATION)
                        .in(oil(com.trtr.chem.OrganicSubstances.ANILINE, 1))
                        .in(aqueous(Solution.of(0, Mixture.of(Heat.AMBIENT_K, PharmaSubstances.ACETIC_ACID, 1), Heat.AMBIENT_K)))
                        .out("trtr:acetanilide", 1)
                        .cond("acetanilide", Arg.num(PharmaReactions.ACETANILIDE_ACETYLATION.condition().minTempK()))
                        .build(),
                // 氯磺酸：干氯化氢通进吸收塔里的发烟硫酸。
                reaction("chlorosulfonic_acid", PharmaReactions.CHLOROSULFONIC_FORMATION)
                        .in(aqueous(Solution.of(0, Mixture.of(Heat.AMBIENT_K, com.trtr.chem.FluidSubstances.SULFURIC_ACID, 2)
                                .plus(com.trtr.chem.FluidSubstances.SULFUR_TRIOXIDE, 2), Heat.AMBIENT_K)))
                        .in("trtr:gas_pipe", 1)
                        .out(aqueous(Solution.of(0, Mixture.of(Heat.AMBIENT_K, PharmaSubstances.CHLOROSULFONIC_ACID, 2)
                                .plus(com.trtr.chem.FluidSubstances.SULFURIC_ACID, 2), Heat.AMBIENT_K)))
                        .cond("chlorosulfonic_acid", Arg.num(PharmaReactions.CHLOROSULFONIC_FORMATION.condition().maxTempK()))
                        .reaction(PharmaReactions.CHLOROSULFONIC_HYDROLYSIS.id())
                        .build(),
                // 氯磺化：氯磺酸把乙酰苯胺磺上氯。缸必须是干的。
                reaction("chlorosulfonation", PharmaReactions.SULFANILAMIDE_CHLOROSULFONATION)
                        .in("trtr:acetanilide", 1)
                        .in(aqueous(Solution.of(0, Mixture.of(Heat.AMBIENT_K, PharmaSubstances.CHLOROSULFONIC_ACID, 2), Heat.AMBIENT_K)))
                        .out(Slot.of(StackRef.of("trtr:crystals", 1,
                                Mixture.of(Heat.AMBIENT_K, PharmaSubstances.ACETSULFANILYL_CHLORIDE, 1))))
                        .cond("chlorosulfonation",
                                Arg.num(PharmaReactions.SULFANILAMIDE_CHLOROSULFONATION.condition().maxTempK()))
                        .build(),
                // 磺胺：冷氨水氨解，再在稀盐酸里回流水解掉乙酰基。
                reaction("sulfanilamide", PharmaReactions.SULFANILAMIDE_HYDROLYSIS)
                        .in(Slot.of(StackRef.of("trtr:crystals", 1,
                                Mixture.of(Heat.AMBIENT_K, PharmaSubstances.ACETSULFANILYL_CHLORIDE, 1))))
                        .in("trtr:gas_pipe", 1)
                        .out("trtr:sulfanilamide", 1)
                        .cond("sulfanilamide", Arg.num(PharmaReactions.SULFANILAMIDE_AMIDATION.condition().maxTempK()),
                                Arg.num(PharmaReactions.SULFANILAMIDE_HYDROLYSIS.condition().minTempK()),
                                Arg.num(PharmaModule.SULFANILAMIDE_MOL, 2))
                        .build(),
                // 发酵罐：配料、灭菌、放凉接种、通气长菌，全程要冷。
                ProcessEntry.of(ProcessCategory.MEDICINE, "penicillin_broth")
                        .in("trtr:flour", MedicineRules.FEED_PER_BATCH)
                        .in("trtr:ammonium_sulfate", MedicineRules.NUTRIENT_SALT_PER_BATCH)
                        .in("trtr:filter_cloth", 1).in("trtr:mould_culture", 1)
                        .out(aqueous(Solution.of(MedicineRules.BROTH_MB, Mixture.of(Heat.AMBIENT_K, PharmaSubstances.PENICILLIN,
                                MedicineRules.penicillinMol(MedicineRules.FEED_PER_BATCH * MedicineRules.STARCH_MOL_PER_FEED)),
                                Heat.AMBIENT_K)))
                        .cond("ferment", Arg.num(MedicineRules.STERILISE_K), Arg.num(MedicineRules.STERILISE_SECONDS),
                                Arg.num(MedicineRules.SEED_K), Arg.num(MedicineRules.GROW_SECONDS),
                                Arg.num(MedicineRules.GROW_SECONDS * MedicineRules.WATER_JACKET_FACTOR),
                                Arg.num(MedicineRules.SPOIL_SECONDS))
                        .reaction(PharmaReactions.PENICILLIN_FERMENTATION.id())
                        .build(),
                // 提取：滤掉菌丝，在蒸发锅里晾着浓缩，结晶刮成一支一支。加热就水解掉。
                ProcessEntry.of(ProcessCategory.MEDICINE, "penicillin")
                        .in(aqueous(Solution.of(MedicineRules.BROTH_MB, Mixture.of(Heat.AMBIENT_K, PharmaSubstances.PENICILLIN,
                                MedicineRules.penicillinMol(MedicineRules.FEED_PER_BATCH * MedicineRules.STARCH_MOL_PER_FEED)),
                                Heat.AMBIENT_K)))
                        .in("trtr:filter_cloth", 1)
                        .out("trtr:penicillin", (int) Math.round(MedicineRules.penicillinMol(
                                MedicineRules.FEED_PER_BATCH * MedicineRules.STARCH_MOL_PER_FEED) / PharmaModule.PENICILLIN_MOL))
                        .cond("penicillin_recovery", Arg.num(PharmaReactions.PENICILLIN_HYDROLYSIS.condition().minTempK()),
                                Arg.num(PharmaModule.PENICILLIN_MOL, 3))
                        .reaction(PharmaReactions.PENICILLIN_HYDROLYSIS.id())
                        .build(),
                // 医馆：仓库里备着药，病人晚上真的好起来。
                ProcessEntry.of(ProcessCategory.MEDICINE, "infirmary")
                        .in("trtr:infirmary_sign", 1).in("trtr:sulfanilamide", 1).in("trtr:penicillin", 1)
                        .out("trtr:aspirin", 1)
                        .cond("infirmary_care", Arg.num(MedicineRules.SULFANILAMIDE_DAYS),
                                Arg.num(MedicineRules.PENICILLIN_MIN_DAYS))
                        .build());
    }

    /** 一条在设备里走的反应：带上温度窗口和方程式。 */
    private static ProcessEntry.Builder reaction(String id, Reaction reaction) {
        ProcessEntry.Builder entry = ProcessEntry.of(ProcessCategory.MEDICINE, id).reaction(reaction.id());
        if (reaction.condition().minTempK() > 0) {
            entry.temperature(reaction.condition().minTempK());
        }
        return entry;
    }

    private static Slot oil(Substance substance, double moles) {
        return Slot.of(StackRef.liquid(com.trtr.chem.Oils.of(Mixture.of(Heat.AMBIENT_K, substance, moles))));
    }

    private static Slot aqueous(Solution solution) {
        return Slot.of(StackRef.liquid(solution));
    }

    private PharmaProcesses() {}
}
