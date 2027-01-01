package com.trtr;

import java.util.List;
import java.util.UUID;

import com.mojang.authlib.GameProfile;
import com.trtr.block.entity.CrucibleFurnaceBlockEntity;
import com.trtr.chem.Heat;
import com.trtr.chem.Mixture;
import com.trtr.chem.TRTRReactions;
import com.trtr.chem.TRTRSubstances;
import com.trtr.component.Compositions;
import com.trtr.knowledge.MilestoneTrigger;
import com.trtr.knowledge.Milestones;
import com.trtr.knowledge.Notebook;
import com.trtr.knowledge.Watchers;
import com.trtr.process.NotebookData;
import com.trtr.process.SensoryCues;
import net.minecraft.advancements.AdvancementHolder;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;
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
            if (furnace.fuelCount() < 4) furnace.addFuel(com.trtr.process.FurnaceFuel.CHARCOAL);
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
        int files = helper.getLevel().getServer().getResourceManager().listResources("advancement/trtr",
                file -> file.getNamespace().equals(TRTR.MODID) && file.getPath().endsWith(".json")).size();
        helper.assertTrue(files > 0 && nodes.size() == files, "A node with a mistake in it is dropped silently: " + files + " files, " + nodes.size() + " loaded");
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
        leave(helper, player);
        helper.succeed();
    }
}
