package com.trtr;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import com.mojang.authlib.GameProfile;
import com.trtr.block.FirewoodStackBlock;
import com.trtr.block.entity.CrucibleFurnaceBlockEntity;
import com.trtr.block.entity.FirewoodStackBlockEntity;
import com.trtr.block.entity.KilnBlockEntity;
import com.trtr.bronze.BronzeModule;
import com.trtr.chem.Heat;
import com.trtr.chem.Mixture;
import com.trtr.chem.TRTRReactions;
import com.trtr.chem.TRTRSubstances;
import com.trtr.component.Composition;
import com.trtr.component.Compositions;
import com.trtr.forge.ForgeModule;
import com.trtr.interaction.MaterialTooltips;
import com.trtr.knowledge.AssayBenchBlock;
import com.trtr.knowledge.AssayReport;
import com.trtr.knowledge.Descriptor;
import com.trtr.knowledge.InstrumentItem;
import com.trtr.knowledge.InstrumentReach;
import com.trtr.knowledge.KnowledgeModule;
import com.trtr.knowledge.MilestoneTrigger;
import com.trtr.knowledge.Milestones;
import com.trtr.knowledge.Notebook;
import com.trtr.knowledge.Probes;
import com.trtr.knowledge.PyrometricConeItem;
import com.trtr.knowledge.Watchers;
import com.trtr.process.CharcoalHeap;
import com.trtr.process.InfoLevel;
import com.trtr.process.Instrument;
import com.trtr.process.NotebookData;
import com.trtr.process.SensoryCues;
import net.minecraft.advancements.AdvancementHolder;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** 信息、仪器与引导的接线测试（docs/022）。规则由 JUnit 覆盖（DescribingTest、NotebookDataTest）。 */
@GameTestHolder(TRTR.MODID)
@PrefixGameTestTemplate(false)
public class KnowledgeGameTests {
    private static final BlockPos POS = new BlockPos(3, 2, 3);
    /** Number of nodes scripts/generate_x_knowledge_data.py writes under data/trtr/advancement/trtr. */
    private static final int ADVANCEMENT_NODES = 103;

    /** A real server player (advancements and attachments work), in survival, standing two blocks from POS. */
    @SuppressWarnings("removal")
    private static ServerPlayer player(GameTestHelper helper) {
        ServerPlayer player = TestPlayers.mock(helper);
        player.setGameMode(GameType.SURVIVAL);
        Vec3 origin = Vec3.atCenterOf(helper.absolutePos(POS.offset(0, 0, 2)));
        player.setPos(origin.x, origin.y, origin.z);
        player.getInventory().selected = 8;
        return player;
    }

    private static void leave(GameTestHelper helper, ServerPlayer player) {
        helper.getLevel().getServer().getPlayerList().remove(player);
    }

    private static Mixture ore() {
        return Mixture.of(Heat.AMBIENT_K, TRTRSubstances.MALACHITE, 6.0).plus(TRTRSubstances.SILICA, 3.2)
                .plus(TRTRSubstances.HEMATITE, 0.75).plus(TRTRSubstances.TROILITE, 0.05);
    }

    private static String key(Component component) {
        return component.getContents() instanceof TranslatableContents contents ? contents.getKey() : "";
    }

    private static Object arg(Component component, int index) {
        return ((TranslatableContents) component.getContents()).getArgs()[index];
    }

    private static Instrument[] reach(ServerPlayer player) {
        InstrumentReach.invalidate(player);
        return Descriptor.instruments(player).toArray(Instrument[]::new);
    }

    @GameTest(template = "empty")
    public static void descriptorShowsMoreWithEachInstrumentTier(GameTestHelper helper) {
        ServerPlayer player = player(helper);
        ItemStack stack = Compositions.with(TRTRItems.CRUSHED_ORE.get(), ore());

        helper.assertTrue(reach(player).length == 0, "No instruments to begin with");
        helper.assertTrue(Descriptor.level(player) == InfoLevel.DESCRIPTION, "Bare hands: description only");
        List<Component> lines = Descriptor.describe(stack, player);
        helper.assertTrue(lines.size() == 1 && lines.getFirst().getSiblings().size() == 5,
                "Description: mostly malachite, some quartz, and impurities, got " + lines);
        helper.assertTrue(key(lines.getFirst().getSiblings().get(0)).equals("describe.trtr.mostly")
                && key(lines.getFirst().getSiblings().get(4)).equals("describe.trtr.impurities"), "Qualitative words only");

        // The sanctioned MaterialTooltips change: Shift no longer lists percentages without instruments.
        List<Component> tooltip = new ArrayList<>();
        MaterialTooltips.append(stack, tooltip, false);
        helper.assertTrue(key(tooltip.getLast()).equals("tooltip.trtr.hold_shift"), "Without Shift there is only the hint");
        tooltip.clear();
        MaterialTooltips.append(stack, tooltip, true);
        helper.assertTrue(tooltip.stream().noneMatch(line -> key(line).equals("tooltip.trtr.component")),
                "Shift without instruments must not show numbers");
        helper.assertTrue(key(tooltip.getLast().getSiblings().get(0)).equals("describe.trtr.mostly"), "but names the components");

        player.getInventory().add(new ItemStack(KnowledgeModule.SAMPLE_BARS.get()));
        helper.assertTrue(reach(player).length == 1 && Descriptor.level(player) == InfoLevel.COMPARISON, "Sample bars: comparison");
        lines = Descriptor.describe(stack, player);
        helper.assertTrue(lines.size() == 1 && lines.getFirst().getSiblings().size() == 7
                && key(lines.getFirst().getSiblings().get(6)).equals("describe.trtr.trace"), "Comparison names minor and trace parts");

        player.getInventory().add(new ItemStack(KnowledgeModule.BALANCE.get()));
        helper.assertTrue(reach(player).length == 2 && Descriptor.level(player, stack) == InfoLevel.MEASUREMENT, "Balance: measurement");
        lines = Descriptor.describe(stack, player);
        helper.assertTrue(lines.size() == 4 && key(lines.get(0)).equals("tooltip.trtr.component")
                && arg(lines.get(0), 1).equals("60") && arg(lines.get(2), 1).equals("8")
                && key(lines.get(3)).equals("describe.trtr.rest_unknown"), "Balance gives whole percent, got " + lines);

        stack.set(KnowledgeModule.ASSAY.get(), true);
        helper.assertTrue(Descriptor.level(player, stack) == InfoLevel.ANALYSIS, "Assayed stack: analysis");
        lines = Descriptor.describe(stack, player);
        helper.assertTrue(lines.size() == 4 && arg(lines.get(0), 1).equals("60.0") && arg(lines.get(3), 1).equals("0.5"),
                "Assay gives exact values, got " + lines);
        player.getInventory().clearContent();
        helper.assertTrue(reach(player).length == 0 && Descriptor.level(player, stack) == InfoLevel.ANALYSIS,
                "An assayed stack stays fully known without any instrument");
        helper.assertTrue(Descriptor.level(null, stack) == InfoLevel.ANALYSIS
                && Descriptor.level(null) == InfoLevel.DESCRIPTION, "No viewer means no instruments");
        leave(helper, player);
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void instrumentsWithinFourBlocksCountAndFurnaceStatusUsesThem(GameTestHelper helper) {
        ServerPlayer player = player(helper);
        helper.setBlock(POS, TRTRBlocks.KILN.get());
        KilnBlockEntity kiln = (KilnBlockEntity) helper.getBlockEntity(POS);
        for (int i = 0; i < 6; i++) kiln.addFuel(com.trtr.process.FurnaceFuel.CHARCOAL);
        helper.assertTrue(kiln.ignite(), "Fuelled kiln must light");
        for (int i = 0; i < 200; i++) kiln.stepSecond();
        double kelvin = kiln.temperature();
        helper.assertTrue(kelvin > 1200, "Charcoal kiln is hot, at " + kelvin);

        helper.assertTrue(reach(player).length == 0 && key(kiln.fireColorText()).equals("fire.trtr." + Heat.FireColor.of(kelvin).key()),
                "Without instruments the status is a colour word");
        player.getInventory().add(new ItemStack(KnowledgeModule.FIRE_COLOUR_CARD.get()));
        reach(player);
        Component text = kiln.fireColorText();
        int low = (int) Math.floor(kelvin / 100) * 100;
        helper.assertTrue(key(text).equals("fire.trtr.range") && arg(text, 1).equals(low) && arg(text, 2).equals(low + 100),
                "Fire-colour card gives a 100 K band, got " + text);
        player.getInventory().add(new ItemStack(KnowledgeModule.PYROMETER.get()));
        reach(player);
        text = kiln.fireColorText();
        helper.assertTrue(key(text).equals("fire.trtr.exact") && Math.abs((Integer) arg(text, 1) - kelvin) <= 2.5,
                "Pyrometer gives the temperature to 5 K, got " + text);
        helper.assertTrue(key((Component) arg(kiln.status(), 0)).equals("fire.trtr.exact"), "and the kiln status line carries it");
        helper.assertTrue(Probes.temperature(helper.getLevel(), helper.absolutePos(POS)).orElse(0) == kelvin,
                "Thermal block entities answer the temperature probe");

        player.getInventory().clearContent();
        helper.assertTrue(reach(player).length == 0, "Nothing in reach again");
        helper.setBlock(POS.offset(0, 0, 5), KnowledgeModule.ASSAY_BENCH.get());
        helper.assertTrue(reach(player).length == 1 && Descriptor.level(player) == InfoLevel.MEASUREMENT,
                "An assay bench three blocks away lends its balance");
        helper.setBlock(POS.offset(0, 0, 5), net.minecraft.world.level.block.Blocks.AIR);
        helper.setBlock(POS.offset(0, 0, 7), KnowledgeModule.ASSAY_BENCH.get());
        helper.assertTrue(reach(player).length == 0, "Five blocks away is out of reach");

        // Hand-held instruments (rules called directly).
        Mixture bronze = Mixture.of(Heat.AMBIENT_K, TRTRSubstances.COPPER, 85).plus(TRTRSubstances.TIN, 15);
        helper.assertTrue(InstrumentItem.sampleBars(bronze).key().endsWith("sample.paler"), "15% tin is paler than the bronze bar");
        helper.assertTrue(InstrumentItem.sampleBars(Mixture.of(Heat.AMBIENT_K, TRTRSubstances.COPPER, 10)).key().endsWith("sample.same"),
                "Pure copper matches the copper bar");
        helper.assertTrue(InstrumentItem.sampleBars(ore()).key().endsWith("sample.not_metal"), "Ore is not a metal");
        helper.assertTrue(InstrumentItem.blowpipe(ore()).args().getFirst().equals("#element.trtr.cu|#element.trtr.fe"),
                "Blowpipe finds copper and iron in the ore, got " + InstrumentItem.blowpipe(ore()).args());
        helper.assertTrue(InstrumentItem.flameTest(ore()).args().getFirst().equals("#flame.trtr.blue_green"), "Copper colours the flame");
        helper.assertTrue(InstrumentItem.touchstone(bronze).key().endsWith("touchstone.none"), "No gold in bronze");
        leave(helper, player);
        helper.succeed();
    }

    /** 收尾轮采矿与仪器：滴定、分项化验、谱线、按岩种用凿子、配料单存进笔记本，各走一遍玩家的点击。 */
    @GameTest(template = "empty")
    public static void laboratoryInstrumentsAndChisels(GameTestHelper helper) {
        ServerPlayer player = player(helper);
        // Burette on a vat of acid: exact strength, one litmus strip spent, the vat's own use does not get in the way.
        helper.setBlock(POS, com.trtr.fluid.FluidModule.block(com.trtr.fluid.VesselKind.STONEWARE_VAT));
        var vat = (com.trtr.fluid.VesselBlockEntity) helper.getBlockEntity(POS);
        vat.fill(com.trtr.chem.Solution.of(1000, com.trtr.chem.FluidSubstances.HYDROCHLORIC_ACID, 2));
        ItemStack burette = new ItemStack(KnowledgeModule.BURETTE.get());
        player.setItemInHand(InteractionHand.MAIN_HAND, burette);
        player.getInventory().add(new ItemStack(KnowledgeModule.LITMUS_PAPER.get(), 2));
        BlockPos at = helper.absolutePos(POS);
        var context = new net.minecraft.world.item.context.UseOnContext(player, InteractionHand.MAIN_HAND,
                new net.minecraft.world.phys.BlockHitResult(Vec3.atCenterOf(at), net.minecraft.core.Direction.UP, at, false));
        burette.onItemUseFirst(context);
        NotebookData notebook = Notebook.of(player);
        helper.assertTrue(notebook.readings().size() == 1 && notebook.readings().getFirst().key().endsWith("burette.acid"),
                "The burette reads acid, got " + notebook.readings());
        helper.assertTrue(player.getInventory().countItem(KnowledgeModule.LITMUS_PAPER.get()) == 1, "One strip is spent as indicator");

        // Itemised assay: a cupel in the other hand, no reagent, the stack stays unassayed.
        helper.setBlock(POS, KnowledgeModule.ASSAY_BENCH.get());
        ItemStack lead = Compositions.with(TRTRItems.CRUSHED_ORE.get(), Mixture.of(Heat.AMBIENT_K, com.trtr.chem.LeadSilverSubstances.LEAD, 10)
                .plus(com.trtr.chem.LeadSilverSubstances.SILVER, 0.02));
        player.setItemInHand(InteractionHand.MAIN_HAND, lead);
        player.setItemInHand(InteractionHand.OFF_HAND, new ItemStack(com.trtr.leadsilver.LeadSilverModule.CUPEL.get()));
        helper.useBlock(POS, player);
        helper.assertTrue(notebook.readings().getFirst().key().endsWith("itemised.precious")
                && Math.abs(Double.parseDouble(notebook.readings().getFirst().args().get(1)) - 0.104) < 0.002,
                "Cupellation weighs the trace of silver, got " + notebook.readings().getFirst());
        helper.assertTrue(player.getOffhandItem().isEmpty() && !Descriptor.assayed(lead), "The cupel is spent, the stack is not marked");

        // Traces: the blowpipe misses them, the spectroscope does not.
        helper.assertTrue(!InstrumentItem.blowpipe(Compositions.of(lead)).args().getFirst().contains("element.trtr.ag"), "Too little silver for the blowpipe");
        player.setItemInHand(InteractionHand.OFF_HAND, lead);
        ItemStack spectroscope = new ItemStack(KnowledgeModule.SPECTROSCOPE.get());
        player.setItemInHand(InteractionHand.MAIN_HAND, spectroscope);
        spectroscope.use(helper.getLevel(), player, InteractionHand.MAIN_HAND);
        helper.assertTrue(notebook.readings().getFirst().args().equals(List.of("#element.trtr.pb", "#element.trtr.ag")),
                "Lead, and faintly silver, got " + notebook.readings().getFirst());

        // Chisels by rock: copper for sandstone, steel for granite.
        ItemStack copper = new ItemStack(com.trtr.rockbreak.RockBreakModule.COPPER_CHISEL.get());
        helper.assertTrue(com.trtr.rockbreak.StoneGrade.of(com.trtr.rockbreak.StoneGrade.blank(2.6)).cutBy(copper)
                && !com.trtr.rockbreak.StoneGrade.of(com.trtr.rockbreak.StoneGrade.blank(7)).cutBy(copper), "A copper chisel only works soft stone");

        // The notebook keeps the charge-sheet chapter and the property column through a save.
        notebook.logSheet(new NotebookData.Sheet("block.trtr.kiln", 90, List.of(new NotebookData.Reading("", "screen.trtr.notebook.step.light",
                List.of("3", "", "1")))));
        notebook.noteProperty("malachite", "property.trtr.decomposes\t520");
        helper.assertTrue(Notebook.read(Notebook.write(notebook)).equals(notebook), "The notebook survives saving");
        leave(helper, player);
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void assayBenchConsumesReagentAndMarksTheStack(GameTestHelper helper) {
        ServerPlayer player = player(helper);
        helper.setBlock(POS, KnowledgeModule.ASSAY_BENCH.get());
        ItemStack sample = Compositions.with(TRTRItems.CRUSHED_ORE.get(), ore());
        sample.setCount(5);
        player.setItemInHand(InteractionHand.MAIN_HAND, sample);

        helper.useBlock(POS, player);
        helper.assertTrue(!Descriptor.assayed(sample), "No reagent, no assay");
        helper.assertTrue(player.getInventory().countItem(KnowledgeModule.ASSAY_SLIP.get()) == 0, "and no slip");

        player.getInventory().add(new ItemStack(KnowledgeModule.ASSAY_REAGENT.get(), 2));
        helper.useBlock(POS, player);
        helper.assertTrue(Descriptor.assayed(sample) && sample.getCount() == 5, "The whole stack is marked and kept");
        helper.assertTrue(player.getInventory().countItem(KnowledgeModule.ASSAY_REAGENT.get()) == 1, "One reagent is consumed");
        helper.assertTrue(player.getInventory().countItem(KnowledgeModule.ASSAY_SLIP.get()) == 1, "One slip is produced");
        ItemStack slip = ItemStack.EMPTY;
        for (int slot = 0; slot < player.getInventory().getContainerSize(); slot++) {
            if (player.getInventory().getItem(slot).is(KnowledgeModule.ASSAY_SLIP.get())) slip = player.getInventory().getItem(slot);
        }
        AssayReport report = slip.get(KnowledgeModule.ASSAY_REPORT.get());
        helper.assertTrue(report != null && report.composition().equals(Composition.of(ore())), "The slip carries the composition");
        helper.assertTrue(Descriptor.level(player, sample) == InfoLevel.ANALYSIS, "The stack now reads at the analysis level");
        NotebookData notebook = Notebook.of(player);
        helper.assertTrue(notebook.knowsFormula("malachite") && notebook.knowsFormula("troilite"), "Formulas appear after the assay");
        helper.assertTrue(notebook.readings().size() == 1 && notebook.readings().getFirst().instrument().equals("assay_bench"),
                "The assay is logged as a reading");

        helper.useBlock(POS, player);
        helper.assertTrue(player.getInventory().countItem(KnowledgeModule.ASSAY_REAGENT.get()) == 1
                && player.getInventory().countItem(KnowledgeModule.ASSAY_SLIP.get()) == 1, "An assayed stack is not assayed twice");
        player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.STICK));
        helper.assertTrue(AssayBenchBlock.assay(player, player.getMainHandItem()) == AssayBenchBlock.Result.NO_SAMPLE,
                "Things without a composition cannot be assayed");
        helper.assertTrue(player.getInventory().countItem(KnowledgeModule.ASSAY_REAGENT.get()) == 1, "and cost nothing");
        leave(helper, player);
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void pyrometricConeRecordsPeakKilnTemperature(GameTestHelper helper) {
        helper.setBlock(POS, TRTRBlocks.KILN.get());
        KilnBlockEntity kiln = (KilnBlockEntity) helper.getBlockEntity(POS);
        ItemStack cones = new ItemStack(KnowledgeModule.PYROMETRIC_CONE.get(), 2);
        helper.assertTrue(kiln.insert(cones) == 2 && cones.isEmpty(), "Cones go into the kiln");
        helper.assertTrue(PyrometricConeItem.peak(kiln.getItem(0)) == 0, "A fresh cone stands upright");
        for (int i = 0; i < 3; i++) kiln.addFuel(com.trtr.process.FurnaceFuel.CHARCOAL);
        helper.assertTrue(kiln.ignite(), "Fuelled kiln must light");
        double hottest = 0;
        for (int second = 0; second < 600; second++) {
            kiln.stepSecond();
            hottest = Math.max(hottest, kiln.temperature());
        }
        helper.assertTrue(!kiln.isLit() && kiln.temperature() < 700, "The fire is out and the kiln has cooled, at " + kiln.temperature());
        ItemStack taken = kiln.takeOut();
        int peak = PyrometricConeItem.peak(taken);
        helper.assertTrue(taken.is(KnowledgeModule.PYROMETRIC_CONE.get()) && taken.getCount() == 2, "Both cones come back");
        helper.assertTrue(hottest > 1250 && Math.abs(peak - hottest) <= 20,
                "The cone keeps the peak to 20 K: recorded " + peak + ", kiln reached " + hottest);
        helper.assertTrue(kiln.isEmpty(), "No cone is duplicated or left behind");
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void notebookRecordsPersistsAndSurvivesRespawn(GameTestHelper helper) {
        ServerPlayer player = player(helper);
        NotebookData notebook = Notebook.of(player);
        helper.assertTrue(notebook.isEmpty(), "A new player's notebook is empty");

        // Hooks: a composition-carrying stack in the inventory, a furnace watched through a melt, an ore site.
        player.getInventory().add(Compositions.with(TRTRItems.CRUSHED_ORE.get(), ore()));
        Watchers.scanInventory(player);
        helper.assertTrue(notebook.knowsSubstance("malachite") && notebook.knowsSubstance("silica")
                && !notebook.knowsFormula("malachite"), "Substances held are recorded, without formulas");

        helper.setBlock(POS, TRTRBlocks.CRUCIBLE_FURNACE.get());
        CrucibleFurnaceBlockEntity furnace = (CrucibleFurnaceBlockEntity) helper.getBlockEntity(POS);
        List<ServerPlayer> near = List.of(player);
        for (int i = 0; i < 8; i++) furnace.addFuel(com.trtr.process.FurnaceFuel.CHARCOAL);
        furnace.charge(Compositions.with(TRTRItems.ORE_CONCENTRATE.get(),
                Mixture.of(Heat.AMBIENT_K, TRTRSubstances.MALACHITE, 10).plus(TRTRSubstances.CARBON, 12)));
        helper.assertTrue(furnace.ignite(), "Fuelled furnace must light");
        Watchers.observe(helper.getLevel(), furnace, near);
        for (int second = 0; second < 240; second++) {
            if (second % 4 == 0) furnace.pump();
            furnace.stepSecond();
            Watchers.observe(helper.getLevel(), furnace, near);
        }
        helper.assertTrue(furnace.crucible().molten(furnace.temperature()), "The copper melted, at " + furnace.temperature());
        helper.assertTrue(notebook.knowsReaction(TRTRReactions.MALACHITE_DECOMPOSITION.id())
                && notebook.knowsReaction(TRTRReactions.CUPRIC_REDUCTION.id()), "Reactions caused are recorded: " + notebook.reactions());
        helper.assertTrue(!notebook.knowsReaction(TRTRReactions.LIME_CALCINATION.id()), "Reactions that did not happen are absent");
        helper.assertTrue(Milestones.has(player, Milestones.RED_METAL), "Liquid copper in the crucible awards the milestone");
        helper.assertTrue(notebook.charges().isEmpty(), "A charge is logged only when the crucible is emptied");
        while (furnace.canCast(TRTRItems.CastShape.INGOT)) {
            furnace.cast(TRTRItems.CastShape.INGOT);
            Watchers.observe(helper.getLevel(), furnace, near);
        }
        furnace.skim();
        furnace.crucible().dump();
        Watchers.observe(helper.getLevel(), furnace, near);
        helper.assertTrue(notebook.charges().size() == 1, "Emptying the crucible logs the charge");
        NotebookData.Charge charge = notebook.charges().getFirst();
        helper.assertTrue(charge.device().equals("crucible_furnace") && charge.seconds() >= 240
                && Math.abs(charge.charge().get("malachite") - 10) < 1e-6 && !charge.product().equals("none")
                && SensoryCues.Glow.valueOf(charge.peakColour().toUpperCase(java.util.Locale.ROOT)).fromK() >= 1300,
                "The log has charge, peak colour, duration and product: " + charge);

        helper.assertTrue(Notebook.markSite(player, "malachite_float", helper.absolutePos(POS)), "Ore site marked");
        helper.assertTrue(!Notebook.markSite(player, "malachite_float", helper.absolutePos(POS.above(3))), "once");
        Notebook.learnFormula(player, "copper");
        Notebook.reading(player, "pyrometer", "message.trtr.knowledge.pyrometer", "1235", "5");

        // Persistence: NBT round trip, the player's own save data, and the death copy.
        helper.assertTrue(Notebook.read(Notebook.write(notebook)).equals(notebook), "NBT round trip keeps everything");
        CompoundTag saved = player.saveWithoutId(new CompoundTag());
        FakePlayer loaded = new FakePlayer(helper.getLevel(), new GameProfile(UUID.randomUUID(), "knowledge-loaded"));
        loaded.load(saved);
        helper.assertTrue(Notebook.of(loaded).equals(notebook), "The notebook is saved with the player");
        FakePlayer respawned = new FakePlayer(helper.getLevel(), new GameProfile(UUID.randomUUID(), "knowledge-respawn"));
        helper.assertTrue(Notebook.of(respawned).isEmpty(), "A fresh entity starts empty");
        NeoForge.EVENT_BUS.post(new PlayerEvent.Clone(respawned, player, true));
        helper.assertTrue(Notebook.of(respawned).equals(notebook) && Notebook.of(respawned).knowsFormula("copper")
                && Notebook.of(respawned).charges().size() == 1, "The notebook survives death");
        leave(helper, player);
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void milestoneAwardsItsAdvancementAndEveryNodeLoads(GameTestHelper helper) {
        var manager = helper.getLevel().getServer().getAdvancements();
        List<AdvancementHolder> nodes = manager.getAllAdvancements().stream()
                .filter(holder -> holder.id().getNamespace().equals(TRTR.MODID) && holder.id().getPath().startsWith("trtr/")).toList();
        helper.assertTrue(nodes.size() == ADVANCEMENT_NODES,
                "Every generated advancement must load: expected " + ADVANCEMENT_NODES + ", loaded " + nodes.size());
        int custom = 0;
        for (AdvancementHolder holder : nodes) {
            String id = holder.id().getPath().substring("trtr/".length());
            helper.assertTrue(holder.value().display().isPresent(), id + " must have a display");
            helper.assertTrue(id.endsWith("/root") == holder.value().parent().isEmpty(), id + " must hang under its page root");
            helper.assertTrue(manager.tree().get(holder) != null, id + " must be in the advancement tree");
            for (var criterion : holder.value().criteria().values()) {
                if (criterion.triggerInstance() instanceof MilestoneTrigger.TriggerInstance instance) {
                    helper.assertTrue(instance.id().equals(id), id + " must be awarded by its own milestone id, not " + instance.id());
                    custom++;
                }
            }
        }
        helper.assertTrue(custom > 60, "Most nodes use the custom trigger, got " + custom);

        ServerPlayer player = player(helper);
        helper.assertTrue(!Milestones.has(player, Milestones.BLOWING) && !Milestones.has(player, "copper/root"), "Nothing earned yet");
        Milestones.award(player, Milestones.BLOWING);
        helper.assertTrue(Milestones.has(player, Milestones.BLOWING), "Awarding a milestone completes its advancement");
        helper.assertTrue(Milestones.has(player, "copper/root"), "and lights up the page it belongs to");
        helper.assertTrue(!Milestones.has(player, Milestones.RED_METAL) && !Milestones.has(player, "bronze/root"), "and nothing else");
        Milestones.award(player, "steam/coke");
        helper.assertTrue(Milestones.has(player, "steam/coke") && Milestones.has(player, "steam/root"),
                "Later pages are awardable by their modules");
        Milestones.award(player, "no/such_node");

        // Inventory-driven nodes: a fully work-hardened head, a 10% tin bronze, a quenched and tempered blade.
        ItemStack head = Compositions.with(TRTRItems.CastShape.AXE.head(), Mixture.of(Heat.AMBIENT_K, TRTRSubstances.COPPER, 30));
        head.set(TRTRComponents.WORK_HARDENING.get(), 4);
        player.getInventory().add(head.copy());
        Watchers.scanInventory(player);
        helper.assertTrue(!Milestones.has(player, Milestones.WORK_HARDENED), "Four blows of five is not the limit");
        head.set(TRTRComponents.WORK_HARDENING.get(), 5);
        player.getInventory().add(head.copy());
        player.getInventory().add(Compositions.with(BronzeModule.BRONZE_INGOT.get(),
                Mixture.of(Heat.AMBIENT_K, TRTRSubstances.COPPER, 9).plus(TRTRSubstances.TIN, 1)));
        player.getInventory().add(new ItemStack(ForgeModule.IRON_BLOOM.get()));
        Watchers.scanInventory(player);
        helper.assertTrue(Milestones.has(player, Milestones.WORK_HARDENED), "A head worked to its limit");
        helper.assertTrue(Milestones.has(player, Milestones.PROPORTION) && Milestones.has(player, "bronze/root"), "A 10% tin bronze");
        helper.assertTrue(!Milestones.has(player, Milestones.TOO_MUCH) && !Milestones.has(player, Milestones.QUENCH), "Nothing unearned");
        leave(helper, player);
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void charcoalHeapSmokeFollowsTheBurnAndKilnAwardsItsNodes(GameTestHelper helper) {
        ServerPlayer player = player(helper);
        List<ServerPlayer> near = List.of(player);
        helper.setBlock(POS, TRTRBlocks.FIREWOOD_STACK.get().defaultBlockState().setValue(FirewoodStackBlock.LIT, true));
        FirewoodStackBlockEntity stack = (FirewoodStackBlockEntity) helper.getBlockEntity(POS);
        SensoryCues.Smoke[] expected = {SensoryCues.Smoke.WHITE_LIGHT, SensoryCues.Smoke.WHITE_LIGHT, SensoryCues.Smoke.WHITE_LIGHT,
                SensoryCues.Smoke.YELLOW, SensoryCues.Smoke.YELLOW, SensoryCues.Smoke.YELLOW, SensoryCues.Smoke.THIN_BLUE,
                SensoryCues.Smoke.THIN_BLUE};
        for (int step = 0; step < CharcoalHeap.STEPS; step++) {
            helper.assertTrue(Watchers.heapSmoke(stack) == expected[step], "Smoke after " + step + " steps: " + Watchers.heapSmoke(stack));
            Watchers.observe(helper.getLevel(), stack, near);
            stack.burn(0);
        }
        helper.assertTrue(Notebook.of(player).knowsReaction(TRTRReactions.WOOD_PYROLYSIS.id()), "Watching the heap records charring");

        helper.setBlock(POS, TRTRBlocks.KILN.get());
        KilnBlockEntity kiln = (KilnBlockEntity) helper.getBlockEntity(POS);
        kiln.addFuel(com.trtr.process.FurnaceFuel.FIREWOOD);
        Watchers.observe(helper.getLevel(), kiln, near);
        helper.assertTrue(!Milestones.has(player, Milestones.KILN), "An unlit kiln awards nothing");
        kiln.ignite();
        Watchers.observe(helper.getLevel(), kiln, near);
        helper.assertTrue(Milestones.has(player, Milestones.KILN) && !Milestones.has(player, Milestones.CHIMNEY), "A lit kiln");
        for (int i = 1; i <= 3; i++) helper.setBlock(POS.above(i), net.minecraft.world.level.block.Blocks.BRICKS);
        Watchers.observe(helper.getLevel(), kiln, near);
        helper.assertTrue(Milestones.has(player, Milestones.CHIMNEY), "A lit kiln under a three-block chimney");
        leave(helper, player);
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void eventsRecordOreSitesFullHeapsAndRecycling(GameTestHelper helper) {
        ServerPlayer player = player(helper);
        BlockPos ground = POS.below();
        helper.setBlock(POS, TRTRBlocks.MALACHITE_FLOAT.get());
        player.gameMode.destroyBlock(helper.absolutePos(POS));
        List<NotebookData.Site> sites = Notebook.of(player).sites();
        helper.assertTrue(sites.size() == 1 && sites.getFirst().type().equals("malachite_float")
                && sites.getFirst().x() == helper.absolutePos(POS).getX(), "Breaking float marks an ore site: " + sites);

        for (int i = 0; i < 5; i++) {
            helper.setBlock(ground.offset(i - 2, 1, -1), TRTRBlocks.CHARCOAL_HEAP.get().defaultBlockState()
                    .setValue(com.trtr.block.CharcoalHeapBlock.COUNT, i == 4 ? 2 : 3));
        }
        player.gameMode.destroyBlock(helper.absolutePos(ground.offset(-2, 1, -1)));
        helper.assertTrue(!Milestones.has(player, Milestones.FULL_HEAP), "Four full heaps and a short one are not a full set");
        helper.setBlock(ground.offset(-2, 1, -1), TRTRBlocks.CHARCOAL_HEAP.get());
        helper.setBlock(ground.offset(2, 1, -1), TRTRBlocks.CHARCOAL_HEAP.get());
        player.gameMode.destroyBlock(helper.absolutePos(ground.offset(0, 1, -1)));
        helper.assertTrue(Milestones.has(player, Milestones.FULL_HEAP), "Five adjacent heaps of three");

        helper.setBlock(POS, TRTRBlocks.CRUCIBLE_FURNACE.get().defaultBlockState()
                .setValue(com.trtr.block.CrucibleFurnaceBlock.OPEN, true));
        CrucibleFurnaceBlockEntity furnace = (CrucibleFurnaceBlockEntity) helper.getBlockEntity(POS);
        ItemStack axe = new ItemStack(TRTRItems.COPPER_AXE.get());
        player.setItemInHand(InteractionHand.MAIN_HAND, axe);
        BlockPos at = helper.absolutePos(POS);
        var hit = new net.minecraft.world.phys.BlockHitResult(Vec3.atCenterOf(at), net.minecraft.core.Direction.UP, at, false);
        net.neoforged.neoforge.common.CommonHooks.onRightClickBlock(player, InteractionHand.MAIN_HAND, at, hit);
        helper.assertTrue(!Milestones.has(player, Milestones.RECYCLE), "A new tool is not recycling");
        axe.setDamageValue(40);
        net.neoforged.neoforge.common.CommonHooks.onRightClickBlock(player, InteractionHand.MAIN_HAND, at, hit);
        helper.assertTrue(Milestones.has(player, Milestones.RECYCLE), "A worn copper tool going into the crucible");
        helper.assertTrue(Notebook.of(player).knowsSubstance("copper"), "and its metal is noted");
        helper.assertTrue(furnace.crucible().isEmpty(), "Observing the click charges nothing by itself");
        leave(helper, player);
        helper.succeed();
    }
}
