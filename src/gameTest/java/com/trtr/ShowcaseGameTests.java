package com.trtr;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import com.trtr.showcase.Hall;
import com.trtr.showcase.Showcase;
import com.trtr.showcase.ShowcaseData;
import com.trtr.showcase.Stage;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.decoration.ItemFrame;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.levelgen.Heightmap;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/**
 * The exhibition world (docs/035): built whole in the test server, far from the other tests. Every block and item of
 * the mod must be on show. The world then runs for a few hundred ticks; what the rigs did in that time is logged, not
 * asserted: that belongs in the soak report ({@code buildShowcaseWorld -PshowcaseSoakMinutes}).
 */
@GameTestHolder(TRTR.MODID)
@PrefixGameTestTemplate(false)
public class ShowcaseGameTests {
    private static final int RUN_TICKS = 300;
    private static final org.slf4j.Logger LOG = org.slf4j.LoggerFactory.getLogger("Showcase");

    /** Its own batch, after the ordinary tests: it runs for hundreds of ticks and its rigs touch server-wide state. */
    @GameTest(template = "empty", timeoutTicks = 4000, batch = "zy_showcase")
    public static void exhibitionShowsEveryRegisteredBlockAndItem(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        // The far chunk has to be there before its height can be asked: an absent chunk answers with the world's bottom.
        level.getChunk(3000 >> 4, 3000 >> 4);
        BlockPos origin = new BlockPos(3000, level.getHeight(Heightmap.Types.WORLD_SURFACE, 3000, 3000), 3000);
        Showcase.Report[] done = new Showcase.Report[1];
        var server = level.getServer();
        int civBefore = com.trtr.civ.Civilization.level(server, com.trtr.process.CivLedger.SERVER);
        helper.assertTrue(Showcase.start(level, origin, Showcase.Mode.BUILD, null, true, report -> done[0] = report), "The builder is free");
        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(done[0] != null, "The exhibition is still being built"))
                .thenExecute(() -> {
                    if (!done[0].problems.isEmpty()) LOG.warn("Showcase: problems while building: {}", done[0].problems);
                    coverage(helper, level, origin);
                })
                .thenIdle(RUN_TICKS)
                .thenExecute(() -> {
                    List<String> changed = Showcase.audit(level);
                    // Leave the test world as it was for the other tests: no forced chunks, no settlement of ours.
                    Showcase.release();
                    com.trtr.fluid.Atmosphere.clear(level);
                    com.trtr.civ.Civilization.set(server, com.trtr.process.CivLedger.SERVER, civBefore);
                    var settlements = com.trtr.settler.SettlementData.get(level);
                    for (var settlement : java.util.List.copyOf(settlements.all())) {
                        if (Showcase.bounds(origin).contains(settlement.center().getCenter())) {
                            com.trtr.settler.Settlements.residents(level, settlement).forEach(net.minecraft.world.entity.Entity::discard);
                            settlements.remove(settlement);
                        }
                    }
                    if (!changed.isEmpty()) LOG.warn("Showcase: rigs that changed in {} ticks: {}", RUN_TICKS, changed);
                })
                .thenSucceed();
    }

    private static void coverage(GameTestHelper helper, ServerLevel level, BlockPos origin) {
        ShowcaseData data = ShowcaseData.get(level);
        Set<Block> placed = new HashSet<>();
        Set<Item> framed = new HashSet<>();
        for (Hall hall : Hall.values()) {
            Stage stage = Showcase.stage(level, origin, hall);
            for (int u = 0; u < stage.width; u++) {
                for (int v = 0; v < data.galleryDepth(hall); v++) {
                    for (int y = 0; y < 3; y++) placed.add(level.getBlockState(stage.at(u, y, v)).getBlock());
                }
            }
            for (ItemFrame frame : level.getEntitiesOfClass(ItemFrame.class, stage.bounds())) framed.add(frame.getItem().getItem());
        }
        List<String> missing = new ArrayList<>();
        int blocks = 0, items = 0;
        for (Block block : BuiltInRegistries.BLOCK) {
            ResourceLocation id = BuiltInRegistries.BLOCK.getKey(block);
            if (!id.getNamespace().equals(TRTR.MODID)) continue;
            blocks++;
            if (!placed.contains(block) || !data.exhibited().contains("block/" + id)) missing.add("block " + id);
        }
        for (Item item : BuiltInRegistries.ITEM) {
            ResourceLocation id = BuiltInRegistries.ITEM.getKey(item);
            if (!id.getNamespace().equals(TRTR.MODID)) continue;
            items++;
            boolean shown = item instanceof BlockItem blockItem ? placed.contains(blockItem.getBlock()) : framed.contains(item);
            if (!shown || !data.exhibited().contains("item/" + id)) missing.add("item " + id);
        }
        helper.assertTrue(missing.isEmpty(), "Registered but not exhibited: " + missing);
        helper.assertTrue(blocks > 0 && items > 0, "The registries were walked");
        LOG.info("Showcase coverage: {} of {} blocks placed, {} of {} items shown ({} in frames)",
                blocks, blocks, items, items, framed.size());
    }
}
