package com.trtr;

import static com.trtr.chem.FluidSubstances.AMMONIA;
import static com.trtr.chem.FluidSubstances.NITRIC_ACID;
import static com.trtr.chem.SynthesisSubstances.*;
import static com.trtr.chem.TRTRSubstances.*;

import java.util.List;
import java.util.UUID;

import com.mojang.authlib.GameProfile;
import com.trtr.chem.AlloySteel;
import com.trtr.chem.ElectricSubstances;
import com.trtr.chem.Heat;
import com.trtr.chem.IronProperties;
import com.trtr.chem.Mixture;
import com.trtr.chem.Solution;
import com.trtr.chem.Substance;
import com.trtr.chemworks.ChemWorksModule;
import com.trtr.chemworks.ContactConverterBlockEntity;
import com.trtr.component.Compositions;
import com.trtr.dressing.DressingMachineBlockEntity;
import com.trtr.dressing.DressingModule;
import com.trtr.fluid.FluidItems;
import com.trtr.fluid.FluidModule;
import com.trtr.fluid.VesselBlockEntity;
import com.trtr.fluid.VesselKind;
import com.trtr.forge.Workpieces;
import com.trtr.ironworks.IronworksModule;
import com.trtr.ironworks.RollingMillBlockEntity;
import com.trtr.leadsilver.LeadSilverModule;
import com.trtr.mineworks.MineGearModule;
import com.trtr.mineworks.SunMirrorBlock;
import com.trtr.network.PowerSettlement;
import com.trtr.process.CastIron;
import com.trtr.process.Corrosion;
import com.trtr.process.Rolling;
import com.trtr.process.SunBeam;
import com.trtr.rockbreak.RockBreakModule;
import com.trtr.rockbreak.RoofCollapse;
import com.trtr.rockbreak.SteelSupportBlock;
import com.trtr.synthesis.LadleBlockEntity;
import com.trtr.synthesis.SynthesisModule;
import com.trtr.synthesis.ThermitePotBlockEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** 最后几个缺口走一遍：钒进钢、颚板、不锈钢罐、大梁、银镜、触媒烧结（docs/034）。 */
@GameTestHolder(TRTR.MODID)
@PrefixGameTestTemplate(false)
public class LastGapsGameTests {
    private static final PowerSettlement.Result FULL_POWER = new PowerSettlement.Result(20_000, 15_000, 15_000, 0, 1.0);

    private static Mixture mix(Object... pairs) {
        Mixture mixture = Mixture.empty(Heat.AMBIENT_K);
        for (int i = 0; i < pairs.length; i += 2) mixture = mixture.plus((Substance) pairs[i], ((Number) pairs[i + 1]).doubleValue());
        return mixture;
    }

    private static CraftingInput grid(int width, ItemStack... stacks) {
        return CraftingInput.of(width, stacks.length / width, List.of(stacks));
    }

    private static ItemStack crafted(GameTestHelper helper, CraftingInput input) {
        return helper.getLevel().getRecipeManager().getRecipeFor(RecipeType.CRAFTING, input, helper.getLevel())
                .map(recipe -> recipe.value().assemble(input, helper.getLevel().registryAccess())).orElse(ItemStack.EMPTY);
    }

    @GameTest(template = "empty")
    public static void theLastGapsOfTheIronAgeWork(GameTestHelper helper) {
        FakePlayer player = new FakePlayer(helper.getLevel(), new GameProfile(UUID.randomUUID(), "last-gaps"));
        player.setGameMode(GameType.SURVIVAL);
        ironAndSteel(helper, player);
        roof(helper);
        mirrors(helper);
        sintering(helper);
        // the sky light under a new roof settles off the main thread: give it a moment
        BlockPos second = new BlockPos(7, 2, 6);
        helper.setBlock(second.above(), Blocks.STONE);
        helper.runAfterDelay(20, () -> {
            sunlight(helper, second);
            helper.succeed();
        });
    }

    private static void ironAndSteel(GameTestHelper helper, FakePlayer player) {
        // vanadium pentoxide and aluminium over a ladle of steel
        BlockPos ladlePos = new BlockPos(1, 1, 1);
        helper.setBlock(ladlePos, SynthesisModule.STEEL_LADLE.get());
        helper.setBlock(ladlePos.above(), SynthesisModule.THERMITE_POT.get());
        LadleBlockEntity ladle = helper.getBlockEntity(ladlePos);
        ThermitePotBlockEntity pot = helper.getBlockEntity(ladlePos.above());
        ladle.pour(mix(IRON, 97, CARBON, 1), 2000);
        helper.assertTrue(pot.add(mix(VANADIUM_PENTOXIDE, 1.5, ALUMINUM, 5)) && pot.ignite(), "Vanadium thermite must light");
        helper.assertTrue(Math.abs(ladle.melt().amountOf(VANADIUM) - 3) < 1e-6 && AlloySteel.vanadium(ladle.melt()) > 1,
                "3V2O5 + 10Al gives all the vanadium: " + ladle.melt());
        ladle.cast();

        // manganese steel cast into a jaw plate outlasts plain steel
        ItemStack mold = IronworksModule.sandMold(CastIron.Casting.JAW_PLATE);
        ladle.pour(mix(IRON, 20, CARBON, 0.4), 2200);
        ItemStack plain = ladle.castJawPlate();
        ladle.pour(mix(IRON, 17, MANGANESE, 3, CARBON, 1), 2200);
        player.setItemInHand(InteractionHand.MAIN_HAND, mold);
        ladle.use(player, InteractionHand.MAIN_HAND, mold);
        ItemStack hard = player.getInventory().items.stream().filter(stack -> stack.is(IronworksModule.JAW_PLATE.get())).findFirst().orElse(ItemStack.EMPTY);
        helper.assertTrue(!plain.isEmpty() && !hard.isEmpty() && hard.getMaxDamage() > 5 * plain.getMaxDamage(),
                "Manganese steel lasts many times longer: " + hard.getMaxDamage() + " against " + plain.getMaxDamage());

        BlockPos jawPos = new BlockPos(3, 1, 1);
        helper.setBlock(jawPos, DressingModule.JAW_CRUSHER.get());
        DressingMachineBlockEntity jaw = helper.getBlockEntity(jawPos);
        jaw.insert(new ItemStack(TRTRItems.MALACHITE_CHUNK.get(), 8));
        jaw.settled(FULL_POWER);
        helper.assertTrue(jaw.output().getCount() == 1, "The built-in jaws crush one chunk a second and never wear");
        plain.setDamageValue(plain.getMaxDamage() - 3);
        jaw.fitPlate(plain);
        jaw.settled(FULL_POWER);
        helper.assertTrue(jaw.output().getCount() == 3 && !jaw.plate().isEmpty(), "Two a second with a plate");
        jaw.settled(FULL_POWER);
        helper.assertTrue(jaw.plate().isEmpty(), "and the plate wears out");

        // a tank of stainless ingots holds nitric acid, plain steel ones make no tank
        ItemStack ingot = Compositions.with(SynthesisModule.ALLOY_STEEL_INGOT.get(), mix(IRON, 8.2, CHROMIUM, 1.8));
        ItemStack soft = Compositions.with(SynthesisModule.ALLOY_STEEL_INGOT.get(), mix(IRON, 9.5, CHROMIUM, 0.5));
        ItemStack none = ItemStack.EMPTY;
        helper.assertTrue(crafted(helper, grid(3, ingot, ingot, ingot, ingot, none, ingot, ingot, ingot, ingot))
                .is(FluidModule.item(VesselKind.STAINLESS_TANK)), "Eight stainless ingots make a tank");
        helper.assertTrue(crafted(helper, grid(3, soft, soft, soft, soft, none, soft, soft, soft, soft)).isEmpty(), "5% chromium does not");
        BlockPos tankPos = new BlockPos(5, 1, 1);
        helper.setBlock(tankPos, FluidModule.block(VesselKind.STAINLESS_TANK));
        VesselBlockEntity tank = helper.getBlockEntity(tankPos);
        tank.fill(Solution.of(2000, NITRIC_ACID, 4));
        tank.corrodeMinute();
        helper.assertTrue(tank.integrity() == Corrosion.FULL_INTEGRITY, "Nitric acid leaves stainless alone");

        // three clean steel bars roll into one girder
        BlockPos millPos = new BlockPos(7, 1, 1);
        helper.setBlock(millPos, IronworksModule.ROLLING_MILL.get());
        RollingMillBlockEntity mill = helper.getBlockEntity(millPos);
        mill.setProduct(Rolling.Product.GIRDER);
        mill.addRoll();
        mill.addRoll();
        ItemStack bars = Workpieces.barOf(IronProperties.withCarbonPercent(mix(IRON, 10), 0.4)).copyWithCount(3);
        Workpieces.setTemperature(bars, 1400, helper.getLevel().getGameTime());
        mill.insert(bars);
        for (int i = 0; i < 4; i++) mill.settled(FULL_POWER);
        helper.assertTrue(mill.output().is(RockBreakModule.STEEL_GIRDER_ITEM.get()), "A steel girder, got " + mill.output());
    }

    /** 六格宽：钢支架撑不住，大梁撑得住。 */
    private static void roof(GameTestHelper helper) {
        for (SteelSupportBlock beam : List.of(RockBreakModule.STEEL_SUPPORT.get(), RockBreakModule.IRON_GIRDER.get())) {
            for (int x = 1; x <= 6; x++) {
                helper.setBlock(new BlockPos(x, 5, 6), Blocks.STONE);
                helper.setBlock(new BlockPos(x, 4, 6), beam.defaultBlockState());
            }
            helper.setBlock(new BlockPos(1, 3, 6), Blocks.COBBLESTONE);
            helper.setBlock(new BlockPos(6, 3, 6), Blocks.COBBLESTONE);
            helper.assertTrue(RoofCollapse.supported(helper.getLevel(), helper.absolutePos(new BlockPos(3, 5, 6)))
                    == beam.span() >= 6, beam + " across six blocks");
        }
    }

    private static void mirrors(GameTestHelper helper) {
        BlockPos vatPos = new BlockPos(1, 1, 4);
        helper.setBlock(vatPos, FluidModule.block(VesselKind.STONEWARE_VAT));
        VesselBlockEntity vat = helper.getBlockEntity(vatPos);
        vat.fill(Solution.of(1000, NITRIC_ACID, 4));
        vat.addSolids(Compositions.of(new ItemStack(LeadSilverModule.SILVER_INGOT.get())).scaled(0.3));
        for (int i = 0; i < 5; i++) vat.stepSecond();
        helper.assertTrue(Math.abs(vat.solution().solutes().amountOf(ElectricSubstances.SILVER_NITRATE) - 3) < 1e-3,
                "3Ag + 4HNO3: " + vat.solution());
        ItemStack jar = new ItemStack(FluidModule.item(VesselKind.GLAZED_JAR));
        FluidItems.setContent(jar, vat.drain(200).plusSolute(AMMONIA, 1));
        double silver = FluidItems.content(jar).solutes().amountOf(ElectricSubstances.SILVER_NITRATE);
        CraftingInput input = grid(2, new ItemStack(Items.GLASS_PANE), new ItemStack(Items.SUGAR), new ItemStack(Items.STICK), jar);
        helper.assertTrue(crafted(helper, input).is(MineGearModule.SUN_MIRROR.asItem()), "Tollens' bath silvers a pane");
        ItemStack left = helper.getLevel().getRecipeManager().getRecipeFor(RecipeType.CRAFTING, input, helper.getLevel())
                .orElseThrow().value().getRemainingItems(input).get(3);
        helper.assertTrue(Math.abs(FluidItems.content(left).solutes().amountOf(ElectricSubstances.SILVER_NITRATE) - silver + 0.1) < 1e-3,
                "The jar comes back with a tenth of a mol of silver less");

    }

    /** The light goes from mirror to mirror, and a wall stops it. */
    private static void sunlight(GameTestHelper helper, BlockPos second) {
        BlockState lit = MineGearModule.SUN_MIRROR.get().defaultBlockState().setValue(SunMirrorBlock.FACING, Direction.SOUTH)
                .setValue(SunMirrorBlock.BEAM, SunBeam.FULL);
        BlockPos first = new BlockPos(7, 2, 3);
        helper.setBlock(first, lit);
        BlockPos at = helper.absolutePos(second);
        helper.assertTrue(SunMirrorBlock.beamAt(helper.getLevel(), at, Direction.WEST) == SunBeam.FULL - 1, "The second mirror passes it on, a step weaker: "
                + SunMirrorBlock.beamAt(helper.getLevel(), at, Direction.WEST));
        helper.setBlock(new BlockPos(7, 2, 5), Blocks.STONE);
        helper.assertTrue(SunMirrorBlock.beamAt(helper.getLevel(), at, Direction.WEST) == 0, "Stone in the way");
    }

    private static void sintering(GameTestHelper helper) {
        BlockPos pos = new BlockPos(3, 2, 4);
        helper.setBlock(pos.below(), Blocks.CAMPFIRE);
        helper.setBlock(pos, ChemWorksModule.CONTACT_CONVERTER.get());
        ContactConverterBlockEntity converter = helper.getBlockEntity(pos);
        converter.useItem(new ItemStack(ChemWorksModule.VANADIUM_CATALYST.get()), null, InteractionHand.MAIN_HAND);
        double fresh = converter.activity();
        for (int i = 0; i < 300; i++) converter.stepSecond();
        helper.assertTrue(converter.activity() == fresh, "A campfire keeps the bed in its window");
        helper.setBlock(pos.below(), Blocks.FURNACE.defaultBlockState().setValue(net.minecraft.world.level.block.FurnaceBlock.LIT, true));
        for (int i = 0; i < 300; i++) converter.stepSecond();
        double burnt = converter.activity();
        helper.assertTrue(burnt < fresh / 2, "Five minutes over a furnace sinter it: " + burnt);
        helper.setBlock(pos.below(), Blocks.CAMPFIRE);
        for (int i = 0; i < 300; i++) converter.stepSecond();
        helper.assertTrue(converter.activity() <= burnt && converter.activity() > 0, "and it never comes back");
    }

    /** 铅管饮水、炻器烧成、三合土池底：喝到的是带铅的水，坯要 1500 K，池子坐在三合土上快一半。 */
    @GameTest(template = "empty")
    public static void leadedWaterFiredStonewareAndLinedPonds(GameTestHelper helper) {
        var player = new FakePlayer(helper.getLevel(), new GameProfile(UUID.randomUUID(), "drinker"));
        player.setGameMode(GameType.SURVIVAL);
        BlockPos vatPos = new BlockPos(2, 2, 2);
        for (VesselKind kind : new VesselKind[] {VesselKind.STONEWARE_VAT, VesselKind.LEAD_TANK}) {
            for (boolean piped : new boolean[] {false, true}) {
                helper.setBlock(vatPos.east(), piped ? FluidModule.LEAD_PIPE.get() : Blocks.AIR);
                helper.setBlock(vatPos, FluidModule.block(kind));
                VesselBlockEntity vessel = helper.getBlockEntity(vatPos);
                vessel.fill(Solution.water(1000));
                ItemStack bottle = com.trtr.leadsilver.LeadWater.bottle(helper.getLevel(), helper.absolutePos(vatPos), vessel);
                boolean lead = piped || kind == VesselKind.LEAD_TANK;
                helper.assertTrue(bottle.is(Items.POTION) && bottle.getOrDefault(com.trtr.leadsilver.LeadWater.LEADED.get(), false) == lead
                        && vessel.solution().volumeMb() < 1000, kind + (piped ? " on a lead pipe" : "") + ": " + bottle);
                double before = com.trtr.leadsilver.Toxicity.load(player, com.trtr.process.ChronicLoad.Kind.LEAD);
                com.trtr.leadsilver.LeadWater.onDrunk(new net.neoforged.neoforge.event.entity.living.LivingEntityUseItemEvent.Finish(
                        player, bottle, 0, ItemStack.EMPTY));
                double drunk = com.trtr.leadsilver.Toxicity.load(player, com.trtr.process.ChronicLoad.Kind.LEAD) - before;
                helper.assertTrue(lead == drunk > 0, "Lead taken in from " + kind + ": " + drunk);
                helper.setBlock(vatPos, Blocks.AIR);
            }
        }
        helper.setBlock(vatPos, FluidModule.block(VesselKind.STONEWARE_VAT));
        VesselBlockEntity acid = helper.getBlockEntity(vatPos);
        acid.fill(Solution.of(1000, com.trtr.chem.FluidSubstances.SULFURIC_ACID, 5));
        helper.assertTrue(com.trtr.leadsilver.LeadWater.bottle(helper.getLevel(), helper.absolutePos(vatPos), acid).isEmpty(), "Nobody bottles acid to drink");

        ItemStack pipes = new ItemStack(FluidModule.RAW_CERAMIC_PIPE.get(), 6);
        helper.assertTrue(com.trtr.crafting.KilnRecipes.result(pipes, 1420) == null, "The small kiln leaves the pipes raw");
        ItemStack fired = com.trtr.crafting.KilnRecipes.result(pipes, 1500);
        helper.assertTrue(fired.is(FluidModule.CERAMIC_PIPE.get().asItem()) && fired.getCount() == 6, "Six pipes: " + fired);
        helper.assertTrue(com.trtr.crafting.KilnRecipes.result(new ItemStack(FluidModule.RAW_STONEWARE_VAT.get()), 1500)
                .is(FluidModule.block(VesselKind.STONEWARE_VAT).asItem()), "and the vat");

        BlockPos pondPos = new BlockPos(5, 2, 5);
        helper.setBlock(pondPos, com.trtr.environment.EnvironmentModule.TAILINGS_POND.get());
        com.trtr.environment.PondBlockEntity pond = helper.getBlockEntity(pondPos);
        helper.setBlock(pondPos.below(), Blocks.DIRT);
        helper.assertFalse(pond.lined(), "Bare earth lets it through");
        helper.setBlock(pondPos.below(), com.trtr.lime.LimeModule.TABBY.get());
        helper.assertTrue(pond.lined() && com.trtr.process.PollutionRules.settled(40, true) > com.trtr.process.PollutionRules.settled(40),
                "Tabby holds the water");
        helper.succeed();
    }
}
