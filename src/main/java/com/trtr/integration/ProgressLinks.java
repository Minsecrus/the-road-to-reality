package com.trtr.integration;

import com.trtr.TRTR;
import com.trtr.chem.AlloySteel;
import com.trtr.chem.ElectricSubstances;
import com.trtr.chem.FluidSubstances;
import com.trtr.chem.IronProperties;
import com.trtr.chem.Mixture;
import com.trtr.chem.Solution;
import com.trtr.chem.TRTRSubstances;
import com.trtr.civ.Civilization;
import com.trtr.civ.Milestone;
import com.trtr.component.Compositions;
import com.trtr.electric.ElectricModule;
import com.trtr.fluid.FluidItems;
import com.trtr.forge.Workpieces;
import com.trtr.haulage.Carried;
import com.trtr.knowledge.Milestones;
import com.trtr.leadsilver.LeadSilverModule;
import com.trtr.life.LifeModule;
import com.trtr.lime.LimeModule;
import com.trtr.synthesis.SynthesisModule;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;

/**
 * 进度树页五～八（铁、蒸汽、酸、电）与文明等级里跨模块的那部分接线（docs/021 一、docs/022 五）。
 *
 * <p>两种判据：
 * <ul>
 * <li>手里有了某样东西（银粒、锌锭、电解铜、装着酸的罐子……）：每两秒看一遍背包，和页一～四"背包里有某物"的节点一样；</li>
 * <li>设备做成了某件事（电解槽出气、发电机发电、合成塔出氨……）：设备在那一刻调用 {@link #near}。</li>
 * </ul>
 * 节点 id 见 scripts/generate_x_knowledge_data.py。
 */
@EventBusSubscriber(modid = TRTR.MODID)
public final class ProgressLinks {
    private static final int SCAN_INTERVAL = 40;
    /** 设备附近多少格内的玩家算在场。 */
    public static final double RANGE = 16;
    /** 罐子里的酸、碱到这个浓度（mol/L）才算数。 */
    public static final double MIN_CONCENTRATION = 0.1;
    /** 电解铜的纯度（摩尔分数）。 */
    public static final double CATHODE_PURITY = 0.999;

    /** 设备附近的玩家达成一个节点。level 不是服务端时什么也不做。 */
    public static void near(Level level, BlockPos pos, String id) {
        if (level instanceof ServerLevel server) {
            Milestones.awardNear(server, pos, RANGE, id);
        }
    }

    @SubscribeEvent
    public static void onPlayerTick(PlayerTickEvent.Post event) {
        if (event.getEntity() instanceof ServerPlayer player && (player.tickCount + player.getId()) % SCAN_INTERVAL == 0
                && !player.isSpectator()) {
            scan(player);
        }
    }

    /** 看一遍背包：每件物品能证明的节点都点亮。测试直接调用。 */
    public static void scan(ServerPlayer player) {
        Container inventory = Carried.of(player);
        for (int slot = 0; slot < inventory.getContainerSize(); slot++) {
            ItemStack stack = inventory.getItem(slot);
            if (!stack.isEmpty()) {
                proves(player, stack);
            }
        }
    }

    private static void proves(ServerPlayer player, ItemStack stack) {
        // —— 页五：铁（石灰、玻璃、铅银锌）——
        if (stack.is(LimeModule.SLAKED_LIME.get()) || stack.is(LimeModule.FRESH_LIME_PUTTY.get()) || stack.is(LimeModule.LIME_PUTTY.get())) {
            Milestones.award(player, "iron/slaking");
        } else if (stack.is(LimeModule.REFRACTORY_BRICK.get())) {
            Milestones.award(player, "iron/refractory");
        } else if (stack.is(LimeModule.GLASS_CYLINDER.get()) || stack.is(LimeModule.GLASS_FLASK.get()) || stack.is(LimeModule.GLASS_RETORT.get())
                || stack.is(LimeModule.GLASS_TUBE.get()) || stack.is(LimeModule.GLASS_LENS.get()) || stack.is(LimeModule.LAMP_CHIMNEY.get())) {
            Milestones.award(player, "iron/glass");
        } else if (stack.is(LeadSilverModule.SILVER_BUTTON.get())) {
            Milestones.award(player, "iron/cupellation");
        } else if (stack.is(LeadSilverModule.ZINC_INGOT.get())) {
            Milestones.award(player, "iron/zinc");
        } else if (stack.is(LifeModule.SUPERPHOSPHATE.get())) {
            Milestones.award(player, "acid/fertiliser");
        } else if (stack.is(com.trtr.chemworks.ChemWorksModule.BLEACHING_POWDER.get())) {
            Milestones.award(player, "acid/bleaching");
        } else if (stack.is(ElectricModule.ANODE_SLIME.get())) {
            Milestones.award(player, "electric/anode_mud");
        } else if (stack.is(ElectricModule.METAL_BUTTON.get())) {
            Mixture metal = Compositions.of(stack);
            double total = metal.totalMoles();
            if (total > 0 && metal.amountOf(TRTRSubstances.COPPER) >= CATHODE_PURITY * total) {
                Milestones.award(player, "electric/electro_copper");
            } else if (total > 0 && metal.amountOf(ElectricSubstances.ALUMINUM) >= 0.9 * total) {
                Milestones.award(player, "electric/aluminium");
            }
        } else if (stack.is(SynthesisModule.ALLOY_STEEL_INGOT.get()) || Workpieces.isPiece(stack)) {
            Mixture steel = Compositions.of(stack);
            if (IronProperties.ironMol(steel) > 0 && AlloySteel.isStainless(steel)) {
                Milestones.award(player, "electric/stainless");
            }
        }
        // —— 页七：酸。手里的容器装着什么。——
        if (FluidItems.capacity(stack) > 0) {
            Solution content = FluidItems.content(stack);
            if (content.isEmpty()) return;
            if (content.concentration(FluidSubstances.SULFURIC_ACID) >= MIN_CONCENTRATION) Milestones.award(player, "acid/vitriol_oil");
            if (content.concentration(FluidSubstances.HYDROCHLORIC_ACID) >= MIN_CONCENTRATION) Milestones.award(player, "acid/hydrochloric");
            if (content.concentration(FluidSubstances.NITRIC_ACID) >= MIN_CONCENTRATION) Milestones.award(player, "acid/nitric");
            if (content.concentration(FluidSubstances.SODIUM_HYDROXIDE) >= MIN_CONCENTRATION) Milestones.award(player, "acid/caustic_soda");
            if (content.solutes().amountOf(ElectricSubstances.CHLOROAURIC_ACID) > 1e-6) Milestones.award(player, "acid/aqua_regia");
        }
    }

    // —— 文明等级 ——

    /**
     * 水轮在转（每秒由水轮调用）：附近有人带着淬过火的钢工具，就是"钢与水力"（等级 5）。
     * 两个条件要同时成立，所以放在这里判，而不是各自的模块里。
     */
    public static void waterWheelTurning(Level level, BlockPos pos) {
        if (level instanceof ServerLevel server && server.getGameTime() % 100 == 0) {
            checkSteelAndWater(server, pos);
        }
    }

    /** 这台转着的水轮附近（24 格）有没有人带着淬硬的钢工具；有就达成等级 5。 */
    public static void checkSteelAndWater(ServerLevel server, BlockPos pos) {
        for (ServerPlayer player : server.players()) {
            if (player.isSpectator() || player.blockPosition().distSqr(pos) > 24 * 24) continue;
            if (Civilization.level(player) >= Milestone.STEEL_AND_WATER.level()) continue;
            if (carriesHardenedSteel(player)) {
                Civilization.reach(player, Milestone.STEEL_AND_WATER);
            }
        }
    }

    /** 背包里有没有淬硬的钢工具或钢工具头（含碳 ≥ 0.3%，淬过火）。 */
    public static boolean carriesHardenedSteel(ServerPlayer player) {
        Container inventory = Carried.of(player);
        for (int slot = 0; slot < inventory.getContainerSize(); slot++) {
            if (isHardenedSteelTool(inventory.getItem(slot))) return true;
        }
        return false;
    }

    public static boolean isHardenedSteelTool(ItemStack stack) {
        if (stack.isEmpty() || !(Workpieces.isIronTool(stack) || com.trtr.forge.ToolKind.ofHead(stack) != null)) return false;
        IronProperties.Treatment treatment = Workpieces.treatment(stack);
        return Workpieces.family(stack) == IronProperties.Family.STEEL && treatment != null
                && treatment.quench() != IronProperties.Quench.AIR;
    }

    /** 吸收塔把三氧化硫吸成了硫酸（接触法的最后一步）：等级 7，并点亮"催化"。 */
    public static void sulfuricAcidAbsorbed(Level level, BlockPos pos) {
        if (level instanceof ServerLevel server) {
            Civilization.reach(server, Milestone.SULFURIC_ACID);
            Milestones.awardNear(server, pos, RANGE, "acid/contact");
        }
    }

    // —— 页七：酸厂的设备（chemworks、latechem）——

    /** 铅室带着两座回收塔连续产酸这么多秒（一个游戏日），就是"闭环"。 */
    public static final int CLOSED_LOOP_SECONDS = 1200;
    /** 铂网的活性掉到这个比例以下，旁边的人看得出它"中毒"了。 */
    public static final double POISONED_ACTIVITY = 0.5;

    /**
     * 铅室这一秒做出了酸。recovered：两座回收塔都在（硝在循环）；recoveredSeconds：带着两座塔累计产酸的秒数。
     * 铅室法同样达成文明等级 7（铅室自己调用 {@code Civilization.reach}）。
     */
    public static void chamberAcidMade(Level level, BlockPos pos, boolean recovered, int recoveredSeconds) {
        near(level, pos, "acid/lead_chamber");
        if (recovered) near(level, pos, "acid/nitrogen_cycle");
        if (recovered && recoveredSeconds >= CLOSED_LOOP_SECONDS) near(level, pos, "acid/closed_loop");
    }

    /** 转化器里的铂网被砷占住了：活性掉到一半以下。 */
    public static void catalystPoisoned(Level level, BlockPos pos, double activity) {
        if (activity <= POISONED_ACTIVITY) near(level, pos, "acid/poisoned");
    }

    /** 碳化塔析出了碳酸氢钠：氨碱法这条路走通了（另一条是路布兰法的黑灰）。 */
    public static void solvayBicarbonate(Level level, BlockPos pos) {
        near(level, pos, "acid/two_roads");
    }

    /** 漂白粉室里熟石灰吃进了氯。 */
    public static void bleachMade(Level level, BlockPos pos) {
        near(level, pos, "acid/bleaching");
    }

    /**
     * 容器里发生了水溶液反应（容器在换上新溶液之前调用）。氯化铵少了、氯化钙多了，就是石灰把氨赶了回来：
     * "氨的循环"。
     */
    public static void vesselReacted(Level level, BlockPos pos, Solution before, Solution after) {
        double salAmmoniac = before.solutes().amountOf(com.trtr.chem.ChemWorksSubstances.AMMONIUM_CHLORIDE)
                - after.solutes().amountOf(com.trtr.chem.ChemWorksSubstances.AMMONIUM_CHLORIDE);
        double calcium = after.solutes().amountOf(FluidSubstances.CALCIUM_CHLORIDE)
                - before.solutes().amountOf(FluidSubstances.CALCIUM_CHLORIDE);
        if (salAmmoniac > 1e-6 && calcium > 1e-6) near(level, pos, "acid/ammonia_cycle");
    }

    /**
     * 进度树里由代码点亮的节点之外，剩下的都是原版判据（背包里有某物）和各页的根节点（页内任一节点达成时
     * 由 {@code Milestones.onEarned} 点亮）。故意点不亮的节点列在这里；现在没有。
     * {@code ProgressionCoverageTest} 逐个节点核对：要么代码里有它的 id，要么在这张表里。
     */
    public static final java.util.Set<String> UNREACHABLE = java.util.Set.of();

    private ProgressLinks() {}
}
