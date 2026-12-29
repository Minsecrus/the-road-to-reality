package com.trtr.compat.recipes;

import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import com.trtr.chem.BronzeReactions;
import com.trtr.chem.CopperAlloy;
import com.trtr.chem.FluidReactions;
import com.trtr.chem.Heat;
import com.trtr.chem.LimeChemistry;
import com.trtr.chem.MaterialProperties;
import com.trtr.chem.Mixture;
import com.trtr.chem.Reaction;
import com.trtr.chem.ReactionRegistry;
import com.trtr.chem.Substance;
import com.trtr.chem.TRTRReactions;
import com.trtr.chem.TRTRSubstances;
import com.trtr.process.Blasting;
import com.trtr.process.BronzeSmelting;
import com.trtr.process.CharcoalHeap;
import com.trtr.process.Crucible;
import com.trtr.process.FireSetting;
import com.trtr.process.OreDressing;
import com.trtr.process.Ores;
import com.trtr.process.Roasting;
import com.trtr.process.RockDamage;

/**
 * 只靠纯规则类（com.trtr.chem、com.trtr.process）就能算出来的工艺条目。不依赖 Minecraft，JUnit 直接测。
 * 数值一律现算：柴堆出炭数调 {@link CharcoalHeap#simulate}，坩埚例子真的跑一遍 {@link Crucible}，
 * 反应条目遍历各设备实际使用的反应表。
 */
public final class PureProcesses {
    /** 一锭的金属量（mol），与 Compositions.INGOT_MOL、CastShape.INGOT 一致（游戏测试核对）。 */
    public static final double INGOT_MOL = 10;
    /** 坩埚例子保温的秒数：足够求解到稳态。 */
    public static final int SMELT_SECONDS = 60;
    /** 破岩条目的参照岩石：普通石头的硬度（游戏测试用 RockHardness 核对）。 */
    public static final double REFERENCE_ROCK_HARDNESS = 4.0;
    /** 火烧法条目里每轮烧的秒数。 */
    public static final int FIRE_SETTING_SECONDS = 60;

    private static final String CHARCOAL = "minecraft:charcoal";

    public static List<ProcessEntry> all() {
        return all(List.of());
    }

    /** extraReactions：见 {@link #reactions(Collection)}。 */
    public static List<ProcessEntry> all(Collection<Reaction> extraReactions) {
        List<ProcessEntry> entries = new ArrayList<>();
        entries.addAll(charcoalHeap());
        entries.addAll(washing());
        entries.addAll(crucible());
        entries.addAll(bronze());
        entries.addAll(rockBreaking());
        entries.addAll(reactions(extraReactions));
        return entries;
    }

    /** 本类覆盖的类别；其余类别要有物品注册表，由 GameProcesses 给出。 */
    public static Set<ProcessCategory> categories() {
        return Set.of(ProcessCategory.CHARCOAL_HEAP, ProcessCategory.DRESSING, ProcessCategory.CRUCIBLE,
                ProcessCategory.BRONZE, ProcessCategory.ROCK_BREAKING, ProcessCategory.REACTION);
    }

    // ---- 柴堆烧炭

    public static List<ProcessEntry> charcoalHeap() {
        List<ProcessEntry> entries = new ArrayList<>();
        int seconds = CharcoalHeap.STEPS * CharcoalHeap.STEP_TICKS / 20;
        int previous = -1;
        for (int openFaces = 0; openFaces <= 6; openFaces++) {
            int pieces = CharcoalHeap.simulate(openFaces);
            if (pieces == previous) continue;
            previous = pieces;
            ProcessEntry.Builder entry = ProcessEntry.of(ProcessCategory.CHARCOAL_HEAP, "open_" + openFaces)
                    .in("trtr:firewood_stack", 1)
                    .cond("heap_ignite")
                    .cond(openFaces == 0 ? "heap_sealed" : "heap_open", Arg.num(openFaces))
                    .cond("time_seconds", Arg.num(seconds))
                    .temperature(CharcoalHeap.HEAP_TEMPERATURE_K);
            if (pieces > 0) {
                entry.out(CHARCOAL, pieces);
            } else {
                entry.cond("heap_burnt_out");
            }
            entries.add(entry.build());
            if (pieces == 0) break;
        }
        return entries;
    }

    // ---- 淘洗

    public static List<ProcessEntry> washing() {
        Map<String, Mixture> ores = new LinkedHashMap<>();
        for (Ores.Grade grade : Ores.Grade.values()) {
            ores.put("malachite_" + grade.key(), Ores.malachite(grade));
        }
        ores.put("chalcocite", Ores.chalcocite());
        ores.put("tennantite", BronzeSmelting.tennantiteOre());
        List<ProcessEntry> entries = new ArrayList<>();
        ores.forEach((name, ore) -> entries.add(ProcessEntry.of(ProcessCategory.DRESSING, "wash_" + name)
                .in(Slot.of(StackRef.of("trtr:crushed_ore", 1, ore)))
                .in("trtr:sieve", 1)
                .out(Slot.of(StackRef.of("trtr:ore_concentrate", 1, OreDressing.wash(ore))))
                .cond("wash_at_water")
                .cond("wash_by_density")
                .build()));
        return entries;
    }

    // ---- 坩埚熔炼

    /** 一块木炭带进坩埚的碳。 */
    public static Mixture charcoal(int pieces) {
        return Mixture.of(Heat.AMBIENT_K, TRTRSubstances.CARBON, CharcoalHeap.CHARCOAL_PIECE_MOL * pieces);
    }

    /** 坩埚炉鼓风时的炉温。 */
    public static double blastTemperature() {
        return Heat.furnaceTarget(Heat.Fuel.CHARCOAL, true);
    }

    /** 把炉料装进一只新坩埚，盖着盖在给定温度下保温 {@link #SMELT_SECONDS} 秒。与方块实体每秒调用的是同一个 step。 */
    public static Crucible smelt(Mixture charge, double temperatureK) {
        Crucible crucible = new Crucible();
        if (!crucible.add(charge)) {
            throw new IllegalArgumentException("Charge does not fit the crucible: " + charge.totalMoles() + " mol");
        }
        for (int second = 0; second < SMELT_SECONDS; second++) {
            crucible.step(temperatureK, false);
        }
        return crucible;
    }

    /** 能浇出几锭。 */
    public static int ingots(Crucible crucible) {
        return (int) Math.floor(crucible.pourable() / INGOT_MOL + 1e-9);
    }

    /** 坩埚例子的炉料：n 份中品位孔雀石精矿加 k 块木炭。 */
    public static Mixture copperCharge(int concentrates, int charcoalPieces) {
        return concentrate().scaled(concentrates).plusAll(charcoal(charcoalPieces));
    }

    public static Mixture concentrate() {
        return OreDressing.wash(Ores.malachite(Ores.Grade.MEDIUM));
    }

    public static final int EXAMPLE_CONCENTRATES = 2;
    public static final int[] EXAMPLE_CHARCOAL = {0, 1, 2, 4};

    public static List<ProcessEntry> crucible() {
        List<ProcessEntry> entries = new ArrayList<>();
        double temperature = blastTemperature();
        for (int pieces : EXAMPLE_CHARCOAL) {
            Crucible crucible = smelt(copperCharge(EXAMPLE_CONCENTRATES, pieces), temperature);
            Mixture metal = crucible.metal();
            ProcessEntry.Builder entry = ProcessEntry.of(ProcessCategory.CRUCIBLE, "copper_charcoal_" + pieces)
                    .in(Slot.of(StackRef.of("trtr:ore_concentrate", EXAMPLE_CONCENTRATES, concentrate())))
                    .temperature(temperature);
            if (pieces > 0) {
                entry.in(CHARCOAL, pieces);
            }
            int ingots = ingots(crucible);
            if (ingots > 0) {
                entry.out(MaterialProperties.isIngotGrade(metal) ? "minecraft:copper_ingot" : "trtr:crude_copper", ingots);
            }
            if (!crucible.slag().isEmpty()) {
                entry.out(Slot.of(StackRef.of("trtr:slag", 1, crucible.slag())));
            }
            entry.cond("crucible_lid_closed");
            if (metal.totalMoles() > 1e-9) {
                entry.cond("melt_above", Arg.temp(crucible.liquidus()));
            }
            boolean copperInSlag = crucible.slag().amountOf(TRTRSubstances.COPPER_OXIDE)
                    + crucible.slag().amountOf(TRTRSubstances.CUPROUS_OXIDE) > 1e-6;
            if (copperInSlag) {
                entry.cond("crucible_under_carbon");
            } else if (crucible.carbon() > 1e-6) {
                entry.cond("crucible_over_carbon");
            } else {
                entry.cond("crucible_balanced");
            }
            if (metal.amountOf(TRTRSubstances.IRON) > 1e-6) {
                entry.cond("crucible_iron_pickup");
            }
            entries.add(entry.build());
        }
        refining(entries, temperature);
        return entries;
    }

    /** 开盖吹炼最多试多少秒。 */
    public static final int REFINE_LIMIT_SECONDS = 600;
    /** 吹炼例子配的木炭块数。 */
    public static final int REFINE_CHARCOAL = 1;

    /** 熔化后开盖，空气先烧掉炭、再把铁烧进渣里：一秒一秒地跑，直到铜够锭的成色。到不了返回 -1。 */
    public static int refineSeconds(Crucible crucible, double temperatureK) {
        for (int second = 0; second <= REFINE_LIMIT_SECONDS; second++) {
            if (MaterialProperties.isIngotGrade(crucible.metal())) {
                return second;
            }
            crucible.step(temperatureK, true);
        }
        return -1;
    }

    private static void refining(List<ProcessEntry> entries, double temperature) {
        Crucible crucible = smelt(copperCharge(EXAMPLE_CONCENTRATES, REFINE_CHARCOAL), temperature);
        if (MaterialProperties.isIngotGrade(crucible.metal())) {
            return;
        }
        int seconds = refineSeconds(crucible, temperature);
        if (seconds < 0 || ingots(crucible) == 0) {
            return;
        }
        ProcessEntry.Builder entry = ProcessEntry.of(ProcessCategory.CRUCIBLE, "copper_refined")
                .in(Slot.of(StackRef.of("trtr:ore_concentrate", EXAMPLE_CONCENTRATES, concentrate())))
                .in(CHARCOAL, REFINE_CHARCOAL)
                .out("minecraft:copper_ingot", ingots(crucible))
                .temperature(temperature)
                .cond("crucible_refine", Arg.num(seconds))
                .cond("crucible_refine_loss");
        if (!crucible.slag().isEmpty()) {
            entry.out(Slot.of(StackRef.of("trtr:slag", 1, crucible.slag())));
        }
        entries.add(entry.build());
    }

    // ---- 青铜

    /** 铜锭与锡锭的配比例子：{铜锭数, 锡锭数}。 */
    public static final int[][] BRONZE_RATIOS = {{9, 1}, {8, 2}};

    public static Mixture bronzeCharge(int copperIngots, int tinIngots) {
        return Mixture.of(Heat.AMBIENT_K, TRTRSubstances.COPPER, INGOT_MOL * copperIngots)
                .plus(TRTRSubstances.TIN, INGOT_MOL * tinIngots);
    }

    public static List<ProcessEntry> bronze() {
        List<ProcessEntry> entries = new ArrayList<>();
        double temperature = blastTemperature();
        Mixture copper = Mixture.of(Heat.AMBIENT_K, TRTRSubstances.COPPER, INGOT_MOL);
        for (int[] ratio : BRONZE_RATIOS) {
            Crucible crucible = smelt(bronzeCharge(ratio[0], ratio[1]), temperature);
            Mixture metal = crucible.metal();
            ProcessEntry.Builder entry = ProcessEntry.of(ProcessCategory.BRONZE, "alloy_" + ratio[0] + "_" + ratio[1])
                    .in("minecraft:copper_ingot", ratio[0])
                    .in("trtr:tin_ingot", ratio[1])
                    .temperature(temperature)
                    .cond("melt_above", Arg.temp(CopperAlloy.liquidus(metal)))
                    .cond("bronze_cast_ingot_mold");
            if (CopperAlloy.isBronze(metal) && ingots(crucible) > 0) {
                entry.out(Slot.of(StackRef.of("trtr:bronze_ingot", ingots(crucible),
                        metal.scaled(INGOT_MOL / metal.totalMoles()))));
            }
            if (CopperAlloy.hardness(metal, 0) > CopperAlloy.hardness(copper, 0)) {
                entry.cond("bronze_harder");
            }
            int blows = CopperAlloy.workLimit(metal);
            if (blows > 0) {
                entry.cond("bronze_work_limit", Arg.num(blows));
            } else {
                entry.cond("bronze_brittle");
            }
            entries.add(entry.build());
        }
        // 砂锡还原要坩埚里登记了锡的反应（青铜模块在启动时接入）；没有接入时不列这一条。
        if (Crucible.reactions().all().contains(BronzeReactions.TIN_REDUCTION)) {
            int concentrates = 2;
            int pieces = 2;
            Crucible crucible = smelt(BronzeSmelting.tinConcentrate().scaled(concentrates).plusAll(charcoal(pieces)), temperature);
            ProcessEntry.Builder entry = ProcessEntry.of(ProcessCategory.BRONZE, "tin_smelting")
                    .in("trtr:tin_concentrate", concentrates)
                    .in(CHARCOAL, pieces)
                    .temperature(temperature)
                    .cond("crucible_lid_closed")
                    .cond("bronze_cast_ingot_mold");
            if (ingots(crucible) > 0) {
                entry.out("trtr:tin_ingot", ingots(crucible));
            }
            entries.add(entry.build());
        }
        return entries;
    }

    // ---- 破岩

    /** 贴着火烧多少秒，岩面才到能热震的温度。 */
    public static int secondsToShockHeat() {
        double temperature = FireSetting.AMBIENT_K;
        int seconds = 0;
        while (temperature < FireSetting.MIN_SHOCK_K && seconds < 3600) {
            temperature = FireSetting.heatStep(temperature);
            seconds++;
        }
        return seconds;
    }

    public static List<ProcessEntry> rockBreaking() {
        double hardness = REFERENCE_ROCK_HARDNESS;
        List<ProcessEntry> entries = new ArrayList<>();
        entries.add(ProcessEntry.of(ProcessCategory.ROCK_BREAKING, "hammer")
                .in(Slot.of(StackRef.of("trtr:stone_hammer", 1), StackRef.of("trtr:forging_hammer", 1)))
                .out("trtr:rubble", 1)
                .cond("rock_reference")
                .cond("rock_hammer", Arg.num(RockDamage.actionsToBreak(0, RockDamage.HAMMER_STRIKE, hardness)))
                .cond("rock_damage_stays")
                .build());
        entries.add(ProcessEntry.of(ProcessCategory.ROCK_BREAKING, "wedge")
                .in("trtr:wooden_wedge", 1)
                .out(Slot.of(StackRef.of("trtr:stone_blank", 1), StackRef.of("trtr:rubble", 1)))
                .cond("rock_wedge_needs_crack")
                .cond("rock_wedge", Arg.num(RockDamage.actionsToBreak(RockDamage.WEDGE_MIN_DAMAGE, RockDamage.WOODEN_WEDGE, hardness)))
                .cond("rock_wedge_layered")
                .build());
        double heated = FireSetting.heatFor(FireSetting.AMBIENT_K, FIRE_SETTING_SECONDS);
        entries.add(ProcessEntry.of(ProcessCategory.ROCK_BREAKING, "fire_setting")
                .in("trtr:firewood_stack", 1)
                .in("trtr:jar", 1)
                .out("trtr:rubble", 1)
                .temperature(heated)
                .cond("rock_fire_heat", Arg.num(secondsToShockHeat()), Arg.temp(FireSetting.MIN_SHOCK_K, "compat.trtr.word.scalding"))
                .cond("rock_fire_quench", Arg.num(FIRE_SETTING_SECONDS), Arg.num(FireSetting.quenchesToBreak(heated, hardness)))
                .cond("rock_fire_air")
                .cond("rock_fire_steam", Arg.num(FireSetting.STEAM_RADIUS))
                .build());
        entries.add(ProcessEntry.of(ProcessCategory.ROCK_BREAKING, "blasting")
                .in("trtr:creative_rock_drill", 1)
                .in("trtr:black_powder", Blasting.MAX_CHARGE)
                .in("trtr:fuse", Blasting.MAX_FUSE)
                .out("trtr:rubble", 1)
                .cond("rock_blast_charge", Arg.num(Blasting.MAX_CHARGE), Arg.num(Blasting.MAX_FUSE),
                        Arg.num(Blasting.FUSE_TICKS / 20.0))
                .cond("rock_blast_radius", Arg.num(Blasting.breakRadius(1, true, hardness), 1),
                        Arg.num(Blasting.breakRadius(Blasting.MAX_CHARGE, true, hardness), 1))
                .cond("rock_blast_unconfined")
                .cond("rock_blast_dud", Arg.num(Blasting.DUD_TICKS / 20.0))
                .build());
        return entries;
    }

    // ---- 反应

    /** 发生地 → 该设备实际求解用的反应表。坩埚取运行时的表（模块可能已经往里插了反应）。 */
    public static Map<String, List<Reaction>> reactionSites() {
        Map<String, List<Reaction>> sites = new LinkedHashMap<>();
        // 柴堆、陶窑、石灰窑也取运行时的表：脚本可能往里加了反应。
        sites.put("charcoal_heap", new ArrayList<>(com.trtr.process.CharcoalHeap.reactions()));
        sites.put("kiln", new ArrayList<>(com.trtr.process.KilnRules.reactions()));
        sites.put("crucible", Crucible.reactions().all());
        sites.put("lime_kiln", com.trtr.process.LimeRules.kilnReactions());
        sites.put("glass_furnace", LimeChemistry.glassRegistry().all());
        // 下面三处的反应表是各自规则类的私有字段，这里按规则类的用法补上发生地。
        sites.get("kiln").add(BronzeReactions.TENNANTITE_ROASTING);
        sites.get("charcoal_heap").add(TRTRReactions.WOOD_PYROLYSIS);
        sites.put("slaking_pit", List.of(LimeChemistry.LIME_SLAKING));
        sites.put("mortar", List.of(LimeChemistry.LIME_CARBONATION));
        // 选矿模块的硫化矿焙烧：陶窑里的规则和露天堆烧用的是同一组反应（process.Roasting）。
        sites.get("kiln").addAll(Roasting.all());
        sites.put("roast_heap", Roasting.all());
        sites.put("vessel", FluidReactions.all());
        return sites;
    }

    /** 代码里登记的全部反应：各设备的反应表，加上三个模块的反应清单（还没有设备用到的也列出）。 */
    public static List<Reaction> allReactions() {
        Set<Reaction> seen = new LinkedHashSet<>();
        reactionSites().values().forEach(seen::addAll);
        seen.addAll(TRTRReactions.all());
        seen.addAll(BronzeReactions.all());
        seen.addAll(LimeChemistry.all());
        seen.addAll(Roasting.all());
        seen.addAll(FluidReactions.all());
        return List.copyOf(seen);
    }

    public static String equation(Reaction reaction) {
        return side(reaction.reactants()) + " \u2192 " + side(reaction.products());
    }

    private static String side(Map<Substance, Integer> substances) {
        StringBuilder text = new StringBuilder();
        substances.forEach((substance, coefficient) -> {
            if (text.length() > 0) text.append(" + ");
            if (coefficient != 1) text.append(coefficient);
            text.append(substance.formula());
        });
        return text.toString();
    }

    public static List<ProcessEntry> reactions() {
        return reactions(List.of());
    }

    /**
     * extra：运行时才知道的反应（笔记本的反应目录，含脚本定义的）。id 已经列过的不重复。
     * 反应 id 就是笔记本里记的那个 id，查看器按它筛选。
     */
    public static List<ProcessEntry> reactions(Collection<Reaction> extra) {
        Map<String, List<Reaction>> sites = reactionSites();
        List<ProcessEntry> entries = new ArrayList<>();
        Set<String> ids = new LinkedHashSet<>();
        List<Reaction> all = new ArrayList<>(allReactions());
        all.addAll(extra);
        for (Reaction reaction : all) {
            if (!ids.add(reaction.id())) continue;
            ProcessEntry.Builder entry = ProcessEntry.of(ProcessCategory.REACTION, reaction.id())
                    .reaction(reaction.id())
                    .cond("reaction_id", new Arg.Named("reaction.trtr." + reaction.id(), reaction.id()))
                    .cond("reaction_equation", new Arg.Equation(reaction.id(), equation(reaction)));
            Reaction.Condition condition = reaction.condition();
            boolean hasMin = condition.minTempK() > 0;
            boolean hasMax = condition.maxTempK() < 1.0e9;
            if (hasMin && hasMax) {
                entry.cond("reaction_between", Arg.temp(condition.minTempK()), Arg.temp(condition.maxTempK()));
            } else if (hasMin) {
                entry.cond("reaction_above", Arg.temp(condition.minTempK()));
            } else if (hasMax) {
                entry.cond("reaction_below", Arg.temp(condition.maxTempK()));
            } else {
                entry.cond("reaction_any_temperature");
            }
            if (hasMin) {
                entry.temperature(condition.minTempK());
            }
            if (condition.catalyst() != null) {
                entry.cond("reaction_catalyst", Arg.lit(condition.catalyst().formula().toString()));
            }
            List<Arg> where = new ArrayList<>();
            sites.forEach((site, list) -> {
                // 按 id 比：两个模块各自定义的同名反应（lime_slaking）算同一条。
                if (registered(list, reaction.id())) where.add(Arg.tr("compat.trtr.site." + site));
            });
            if (where.isEmpty()) {
                where.add(Arg.tr("compat.trtr.site.none"));
            }
            entry.cond("reaction_site", new Arg.Join(where, "compat.trtr.separator"));
            entries.add(entry.build());
        }
        return entries;
    }

    /** 反应表里有没有这条反应（按 id）。 */
    public static boolean registered(ReactionRegistry registry, String reactionId) {
        return registered(registry.all(), reactionId);
    }

    public static boolean registered(Collection<Reaction> reactions, String reactionId) {
        return reactions.stream().anyMatch(reaction -> reaction.id().equals(reactionId));
    }

    private PureProcesses() {}
}
