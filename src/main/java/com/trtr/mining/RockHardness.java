package com.trtr.mining;

import java.util.Map;

import com.trtr.TRTRItems;
import com.trtr.TRTRBlocks;
import com.trtr.chem.MaterialProperties;
import com.trtr.component.Compositions;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Tier;
import net.minecraft.world.item.TieredItem;
import net.minecraft.world.item.Tiers;
import net.minecraft.world.level.block.state.BlockState;

/**
 * 硬度数据（003 标尺，莫氏式连续值）。M0 以代码常量为种子数据，
 * 后续迁移 JSON（同 chem 的既定路线，ADR-003 数据化）。
 *
 * 岩石默认规则（可被 OVERRIDES 覆盖）：
 *   镐类  h = 1 + 2×原版破坏耗时（石头 1.5→4，与 003 表一致）
 *   斧类（木） h = 1.0 —— 手(h 1.5)可捶击取木，保底开局
 *   锹/锄类（土沙） h = 0.5
 */
public final class RockHardness {

    // —— 工具硬度（003：燧石 6.5；粗石镐取整块散石约 5）——
    public static final double H_HAND = 1.5;
    public static final double H_FLINT = 6.5;
    public static final double H_CRUDE_STONE = 5.0;
    public static final double H_OBSIDIAN = 5.0;
    /** 深板岩和里面的矿：比浅处的板岩（3.5）、片岩（4.5）致密，但不是花岗岩。好钢挖得动，青铜很慢，下深井是钢的时代的事。 */
    public static final double H_DEEPSLATE = 5.5;
    /** 孔雀石是软的碳酸盐矿物，粗石镐和冷锻铜镐都切得动。 */
    public static final double H_MALACHITE = 3.0;

    /** 原版 tier → trtr 硬度（ADR-005 数据映射；铁 4.5 与 003 一致）。 */
    private static final Map<Tier, Double> VANILLA_TIERS = Map.of(
            Tiers.WOOD, 2.0,
            Tiers.STONE, 4.0,
            Tiers.IRON, 4.5,
            Tiers.DIAMOND, 8.0,
            Tiers.GOLD, 3.0,
            Tiers.NETHERITE, 9.0);

    /** 003 明确标定的岩石（其余按默认规则推算）。 */
    private static final Map<ResourceLocation, Double> OVERRIDES = Map.ofEntries(
            Map.entry(loc("granite"), 7.0),
            Map.entry(loc("polished_granite"), 7.0),
            Map.entry(loc("iron_ore"), 5.5),
            Map.entry(loc("lapis_ore"), 5.5),
            Map.entry(loc("redstone_ore"), 5.5),
            Map.entry(loc("copper_ore"), 5.5),
            Map.entry(loc("gold_ore"), 5.5),
            Map.entry(loc("diamond_ore"), 5.5),
            Map.entry(loc("emerald_ore"), 5.5),
            // 黑曜石是火山玻璃，莫氏 5～5.5：韧性差，好钢 10 秒左右一块。按默认规则会算成 101，什么镐都挖不动。
            Map.entry(loc("obsidian"), H_OBSIDIAN),
            Map.entry(loc("crying_obsidian"), H_OBSIDIAN),
            Map.entry(loc("enchanting_table"), H_OBSIDIAN),
            Map.entry(loc("ender_chest"), H_OBSIDIAN),
            Map.entry(loc("respawn_anchor"), H_OBSIDIAN),
            // 同一条默认规则也把这几样算得比钻石镐还硬。
            Map.entry(loc("ancient_debris"), 7.0),
            Map.entry(loc("netherite_block"), 7.0),
            Map.entry(loc("diamond_block"), 7.0));

    private static final java.util.List<java.util.function.Function<ItemStack, java.util.OptionalDouble>> TOOL_RULES =
            new java.util.concurrent.CopyOnWriteArrayList<>();
    private static final java.util.List<java.util.function.Function<BlockState, java.util.OptionalDouble>> ROCK_RULES =
            new java.util.concurrent.CopyOnWriteArrayList<>();
    private static final java.util.List<java.util.function.ToDoubleFunction<ItemStack>> SPEED_RULES =
            new java.util.concurrent.CopyOnWriteArrayList<>();

    /** 扩展点：模块为自己的工具给出硬度（返回 empty 表示不管）。先登记的优先。 */
    public static void registerTool(java.util.function.Function<ItemStack, java.util.OptionalDouble> rule) {
        TOOL_RULES.add(rule);
    }

    /** 扩展点：模块为自己的方块给出岩石硬度。 */
    public static void registerRock(java.util.function.Function<BlockState, java.util.OptionalDouble> rule) {
        ROCK_RULES.add(rule);
    }

    /** 扩展点：材料对挖掘速度的系数（默认 1）。各规则相乘。 */
    public static void registerSpeedFactor(java.util.function.ToDoubleFunction<ItemStack> rule) {
        SPEED_RULES.add(rule);
    }

    public static float speedFactor(ItemStack tool) {
        double factor = 1.0;
        for (var rule : SPEED_RULES) factor *= rule.applyAsDouble(tool);
        return (float) factor;
    }

    public static double of(BlockState state, BlockGetter level, BlockPos pos) {
        for (var rule : ROCK_RULES) {
            java.util.OptionalDouble hardness = rule.apply(state);
            if (hardness.isPresent()) return hardness.getAsDouble();
        }
        if (state.is(TRTRBlocks.SOFT_ROCK.get())) {
            return 2.0;
        }
        if (state.is(TRTRBlocks.MALACHITE_ORE.get())) {
            return H_MALACHITE;
        }
        ResourceLocation id = BuiltInRegistries.BLOCK.getKey(state.getBlock());
        Double override = OVERRIDES.get(id);
        if (override != null) {
            return override;
        }
        if (id.getNamespace().equals("minecraft") && id.getPath().contains("deepslate")) {
            return H_DEEPSLATE;
        }
        if (state.is(BlockTags.MINEABLE_WITH_PICKAXE)) {
            return 1.0 + 2.0 * state.getDestroySpeed(level, pos);
        }
        if (state.is(BlockTags.MINEABLE_WITH_AXE)) {
            return 1.0;
        }
        return 0.5;
    }

    public static double ofTool(ItemStack tool) {
        if (tool.isEmpty()) {
            return H_HAND;
        }
        for (var rule : TOOL_RULES) {
            java.util.OptionalDouble hardness = rule.apply(tool);
            if (hardness.isPresent()) return hardness.getAsDouble();
        }
        if (tool.is(TRTRItems.FLINT_AXE.get()) || tool.is(TRTRItems.FLINT_KNIFE.get())
                || tool.is(TRTRItems.FLINT_SHOVEL.get()) || tool.is(TRTRItems.FLINT_HOE.get())) {
            return H_FLINT;
        }
        if (tool.is(TRTRItems.CRUDE_STONE_PICKAXE.get())) {
            return H_CRUDE_STONE;
        }
        if (TRTRItems.isCopperTool(tool)) {
            // ADR-007: computed from what the tool is actually made of and how it was worked.
            return MaterialProperties.copperHardness(Compositions.of(tool), Compositions.workHardening(tool));
        }
        if (tool.getItem() instanceof TieredItem tiered) {
            return VANILLA_TIERS.getOrDefault(tiered.getTier(), 2.0);
        }
        return H_HAND;
    }

    /** 硬度差：h_tool − h_rock（003：效率 = f(diff)）。 */
    public static double diff(ItemStack tool, BlockState state, BlockGetter level, BlockPos pos) {
        return ofTool(tool) - of(state, level, pos);
    }

    private static ResourceLocation loc(String path) {
        return ResourceLocation.withDefaultNamespace(path);
    }

    private RockHardness() {}
}
