package com.trtr;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import com.mojang.authlib.GameProfile;
import com.trtr.block.entity.CrucibleFurnaceBlockEntity;
import com.trtr.chem.Element;
import com.trtr.chem.Mixture;
import com.trtr.chem.TRTRSubstances;
import com.trtr.component.Composition;
import com.trtr.component.Compositions;
import com.trtr.component.Weights;
import com.trtr.electric.ConductorRecipe;
import com.trtr.forge.ForgeComponents;
import com.trtr.forge.HotItems;
import com.trtr.forge.Workpieces;
import com.trtr.haulage.Carried;
import com.trtr.ironworks.IronworksModule;
import com.trtr.knowledge.AssayBenchBlock;
import com.trtr.knowledge.AssayReport;
import com.trtr.knowledge.KnowledgeModule;
import com.trtr.process.FurnaceFuel;
import com.trtr.process.MachineTools;
import com.trtr.process.NotebookData;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** 物质的账（docs/057）：一锅铜一路浇、拉、车、码、砌、拆、存读，成分和重量一点不多不少，也洗不干净；来历靠料签。 */
@GameTestHolder(TRTR.MODID)
@PrefixGameTestTemplate(false)
public final class MatterGameTests {
    private static void near(GameTestHelper helper, double expected, double actual, double tolerance, String what) {
        helper.assertTrue(Math.abs(expected - actual) <= tolerance, what + ": " + actual + ", expected " + expected);
    }

    private static Mixture held(List<ItemStack> stacks) {
        Mixture sum = Mixture.empty(293);
        for (ItemStack stack : stacks) sum = sum.plusAll(Compositions.of(stack).scaled(stack.getCount()));
        return sum;
    }

    private static ItemStack craft(ServerLevel level, int width, int height, List<ItemStack> grid) {
        CraftingInput input = CraftingInput.of(width, height, grid);
        return level.getRecipeManager().getRecipeFor(RecipeType.CRAFTING, input, level)
                .map(recipe -> recipe.value().assemble(input, level.registryAccess())).orElse(ItemStack.EMPTY);
    }

    @GameTest(template = "empty")
    public static void metalKeepsWhatItIsMadeOfFromThePotToTheWall(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        FakePlayer player = new FakePlayer(level, new GameProfile(UUID.randomUUID(), "matter"));
        player.setGameMode(GameType.SURVIVAL);

        // ---- one heat of impure copper, with something in it that no installed module knows
        BlockPos furnaceAt = new BlockPos(1, 2, 1);
        helper.setBlock(furnaceAt, TRTRBlocks.CRUCIBLE_FURNACE.get());
        CrucibleFurnaceBlockEntity furnace = helper.getBlockEntity(furnaceAt);
        Mixture charge = Mixture.of(293, TRTRSubstances.COPPER, 118.4).plus(TRTRSubstances.IRON, 1.437).plus(TRTRSubstances.TIN, 0.0531);
        furnace.crucible().setContents(charge.plus(TRTRSubstances.orUnknown("gone_mod_dust"), 0.5));
        for (int i = 0; i < 6; i++) furnace.addFuel(FurnaceFuel.CHARCOAL);
        helper.assertTrue(furnace.ignite() && furnace.heatNumber() == 1, "The first heat of this furnace");
        for (int second = 0; second < 400 && !furnace.canCast(TRTRItems.CastShape.INGOT); second++) {
            if (second % 4 == 0) furnace.pump();
            if (furnace.fuelCount() < 4) furnace.addFuel(FurnaceFuel.CHARCOAL);
            furnace.stepSecond();
        }
        Mixture before = furnace.crucible().contents();
        List<ItemStack> ingots = new ArrayList<>();
        for (int i = 0; i < 9; i++) {
            if (i == 4) furnace.loadWithComponents(furnace.saveWithoutMetadata(level.registryAccess()), level.registryAccess());
            ingots.add(furnace.cast(TRTRItems.CastShape.INGOT));
        }
        helper.assertTrue(furnace.crucible().contents().amountOf(TRTRSubstances.orUnknown("gone_mod_dust")) == 0.5, "What nobody knows is still in the pot after a reload");
        for (Element element : new Element[] {Element.CU, Element.FE, Element.SN}) {
            near(helper, before.weightPercent(element) * before.totalMass(), held(ingots).weightPercent(element) * held(ingots).totalMass()
                    + furnace.crucible().contents().weightPercent(element) * furnace.crucible().contents().totalMass(), 0.05, "Poured and left, " + element);
        }
        ItemStack first = ingots.getFirst();
        double iron = Compositions.of(first).weightPercent(Element.FE);
        helper.assertTrue(first.is(Items.COPPER_INGOT) && iron > 0.8 && iron < 1.1 && Workpieces.temperature(first, level.getGameTime()) > 1000,
                "Ingot copper, red hot, that knows its iron: " + iron);
        ingots.forEach(stack -> stack.remove(ForgeComponents.TEMPERATURE.get()));
        helper.assertTrue(ingots.stream().allMatch(stack -> ItemStack.isSameItemSameComponents(first, stack)), "One heat is one stack once it is cold");

        // ---- nine ingots to a block, laid, dug up, and back to ingots: the iron is not washed out on the way
        ingots.set(0, Compositions.with(Items.COPPER_INGOT, Mixture.of(293, TRTRSubstances.COPPER, 10)));
        Mixture nine = held(ingots);
        ItemStack block = craft(level, 3, 3, ingots);
        near(helper, nine.amountOf(TRTRSubstances.IRON), Compositions.of(block).amountOf(TRTRSubstances.IRON), 1e-5, "The block has the iron of all nine");
        BlockPos wall = new BlockPos(5, 1, 5);
        helper.setBlock(wall, Blocks.STONE);
        BlockPos on = helper.absolutePos(wall.above());
        player.setPos(Vec3.atCenterOf(on.north(2)));
        player.setItemInHand(InteractionHand.MAIN_HAND, block.copy());
        player.gameMode.useItemOn(player, level, player.getMainHandItem(), InteractionHand.MAIN_HAND,
                new BlockHitResult(Vec3.atCenterOf(on).subtract(0, 0.5, 0), Direction.UP, on.below(), false));
        helper.assertBlockPresent(Blocks.COPPER_BLOCK, wall.above());
        player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.NETHERITE_PICKAXE));
        player.gameMode.destroyBlock(on);
        List<ItemStack> dug = level.getEntitiesOfClass(ItemEntity.class, new AABB(on).inflate(2)).stream().map(ItemEntity::getItem).filter(stack -> stack.is(Items.COPPER_BLOCK)).toList();
        helper.assertTrue(dug.size() == 1 && ItemStack.isSameItemSameComponents(dug.getFirst(), block), "Dug up it is the same block: " + dug);
        ItemStack again = craft(level, 1, 1, List.of(dug.getFirst()));
        near(helper, nine.totalMass(), held(List.of(again)).totalMass(), 0.01, "and gives the same metal back");
        helper.assertTrue(again.getCount() == 9 && Compositions.of(again).weightPercent(Element.FE) > 0.7, "no purer than it was");

        // ---- drawn and turned: part and waste weigh what went in, and weigh the same on any cart
        ItemStack wire = ConductorRecipe.wires(first);
        near(helper, Weights.kg(first), Weights.kg(wire), 1e-4, "A wire weighs its ingot");
        ItemStack bronze = Compositions.with(com.trtr.bronze.BronzeModule.BRONZE_INGOT.get(), Mixture.of(293, TRTRSubstances.COPPER, 9.4).plus(TRTRSubstances.TIN, 0.6));
        for (ItemStack blank : List.of(first, bronze, new ItemStack(com.trtr.forge.ForgeModule.WROUGHT_IRON_BAR.get()))) {
            IronworksModule.Machined turned = IronworksModule.machining(MachineTools.Tool.TREADLE_LATHE, blank, 0);
            helper.assertTrue(!turned.part().isEmpty(), "The lathe takes " + blank);
            near(helper, Weights.kg(blank), Weights.kg(turned.part()) + turned.chips().stream().mapToDouble(Weights::kg).sum(), 1e-4, "Part and chips of " + blank);
        }
        ItemStack wrought = new ItemStack(com.trtr.forge.ForgeModule.WROUGHT_IRON_BAR.get());
        helper.assertTrue(IronworksModule.machined(MachineTools.Tool.SCREW_LATHE, wrought, 3).isEmpty()
                && "needs_steel".equals(IronworksModule.refusal(MachineTools.Tool.SCREW_LATHE, wrought, 3)), "Wrought iron makes no steel shaft");

        // ---- split and put together a thousand times over
        Composition tally = first.get(TRTRComponents.COMPOSITION.get());
        for (int i = 0; i < 1000; i++) {
            int parts = 2 + i % 7;
            Composition part = Composition.of(tally.toMixture().scaled(1.0 / parts));
            tally = Composition.of(part.toMixture().scaled(parts));
        }
        near(helper, Compositions.of(first).totalMass(), tally.toMixture().totalMass(), 0.05, "Nothing gained or lost by dividing");
        Composition strange = new Composition(Map.of("copper", 1.0, "gone_mod_dust", 0.25));
        helper.assertTrue(Composition.of(strange.toMixture()).equals(strange), "An item keeps what it cannot name");
        helper.succeed();
    }

    /** 料签：对着炉子写，系上就和没签的分开；化验单抄着同一张签；解下来又叠得到一起。 */
    @GameTest(template = "empty")
    public static void aTaggedLotIsToldFromTheRest(GameTestHelper helper) {
        ServerPlayer player = TestPlayers.survivor(helper, "matter-foreman");
        Vec3 stand = Vec3.atBottomCenterOf(helper.absolutePos(new BlockPos(4, 2, 4)));
        player.moveTo(stand.x, stand.y, stand.z);
        ServerLevel level = helper.getLevel();
        BlockPos furnaceAt = new BlockPos(2, 2, 2);
        helper.setBlock(furnaceAt, TRTRBlocks.CRUCIBLE_FURNACE.get());
        BlockPos at = helper.absolutePos(furnaceAt);
        CrucibleFurnaceBlockEntity furnace = helper.getBlockEntity(furnaceAt);
        furnace.addFuel(FurnaceFuel.CHARCOAL);
        furnace.ignite();
        ItemStack lot = new ItemStack(Items.COPPER_INGOT, 5), rest = lot.copy();
        player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(KnowledgeModule.SAMPLE_TAG.get(), 2));
        player.setItemInHand(InteractionHand.OFF_HAND, lot);
        BlockHitResult hit = new BlockHitResult(Vec3.atCenterOf(at), Direction.UP, at, false);
        player.getMainHandItem().onItemUseFirst(new UseOnContext(player, InteractionHand.MAIN_HAND, hit));
        NotebookData.Stamp label = player.getOffhandItem().get(KnowledgeModule.SAMPLED.get());
        helper.assertTrue(label != null && label.x() == at.getX() && label.y() == at.getY() && label.z() == at.getZ() && label.heat() == 1 && label.subject().equals(TRTRBlocks.CRUCIBLE_FURNACE.get().getDescriptionId()),
                "The tag says which furnace and which heat: " + label);
        helper.assertTrue(!ItemStack.isSameItemSameComponents(player.getOffhandItem(), rest), "and the lot no longer mixes with the rest");

        player.getInventory().add(new ItemStack(KnowledgeModule.ASSAY_REAGENT.get()));
        BlockPos bench = new BlockPos(4, 2, 2);
        helper.setBlock(bench, KnowledgeModule.ASSAY_BENCH.get());
        helper.assertTrue(AssayBenchBlock.assay(player, player.getOffhandItem()) == AssayBenchBlock.Result.ASSAYED, "Assayed");
        ItemStack slip = player.getInventory().items.stream().filter(stack -> stack.is(KnowledgeModule.ASSAY_SLIP.get())).findFirst().orElse(ItemStack.EMPTY);
        AssayReport report = slip.get(KnowledgeModule.ASSAY_REPORT.get());
        helper.assertTrue(report != null && report.stamp().equals(label), "The slip points back at the lot: " + report);

        player.getOffhandItem().remove(KnowledgeModule.SAMPLED.get());
        player.getOffhandItem().remove(KnowledgeModule.ASSAY.get());
        helper.assertTrue(ItemStack.isSameItemSameComponents(player.getOffhandItem(), rest), "Untied, it is copper like any other");

        // ---- handed over red hot it lies at his feet; cold, it is one more on the pile
        player.setItemInHand(InteractionHand.OFF_HAND, ItemStack.EMPTY);
        player.getInventory().add(rest.copy());
        Carried.give(player, Workpieces.hot(new ItemStack(Items.COPPER_INGOT), 1300, level, at));
        helper.assertTrue(player.getInventory().countItem(Items.COPPER_INGOT) == 5, "Nobody pockets a red-hot ingot");
        ItemStack lain = level.getEntitiesOfClass(ItemEntity.class, player.getBoundingBox().inflate(3)).stream().map(ItemEntity::getItem)
                .filter(stack -> stack.is(Items.COPPER_INGOT)).findFirst().orElse(ItemStack.EMPTY).copy();
        helper.assertTrue(HotItems.scalds(player, lain), "It is on the ground: " + lain);
        Carried.give(player, Workpieces.hot(lain, 300, level, at));
        helper.assertTrue(player.getInventory().items.stream().anyMatch(stack -> stack.is(Items.COPPER_INGOT) && stack.getCount() == 6), "Cold, it joins the others");
        helper.succeed();
    }

    private MatterGameTests() {}
}
