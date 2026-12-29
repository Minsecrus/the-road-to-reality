package com.trtr;

import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.authlib.GameProfile;
import com.trtr.block.RunningState;
import com.trtr.chem.ElectricSubstances;
import com.trtr.chem.Heat;
import com.trtr.chem.Mixture;
import com.trtr.chem.Substance;
import com.trtr.chem.SynthesisSubstances;
import com.trtr.chem.TRTRSubstances;
import com.trtr.component.Composition;
import com.trtr.component.Compositions;
import com.trtr.electric.ApplianceBlockEntity;
import com.trtr.electric.BatteryBlockEntity;
import com.trtr.electric.ConductorBlockEntity;
import com.trtr.electric.ElectricBlock;
import com.trtr.electric.ElectricEndpoint;
import com.trtr.electric.ElectricFurnaceBlockEntity;
import com.trtr.electric.ElectricModule;
import com.trtr.electric.ElectricNetwork;
import com.trtr.electric.LampBlock;
import com.trtr.electric.SwitchBlock;
import com.trtr.fluid.FluidItems;
import com.trtr.network.PowerSettlement;
import com.trtr.process.ProductForm;
import com.trtr.synthesis.AmmoniaBurnerBlockEntity;
import com.trtr.synthesis.GasProducerBlockEntity;
import com.trtr.synthesis.LadleBlockEntity;
import com.trtr.synthesis.RotaryKilnBlockEntity;
import com.trtr.synthesis.SynthesisBlockEntity;
import com.trtr.synthesis.SynthesisModule;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.Property;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** 电气与合成两个模块里只关外观、但由方块状态和成分决定的行为：朝向、灯亮不亮、炉子红不红、产物是锭是粉。 */
@GameTestHolder(TRTR.MODID)
@PrefixGameTestTemplate(false)
public class DeviceLooksGameTests {
    private static final BlockPos AT = new BlockPos(2, 2, 2);

    private static List<Block> electric() {
        return List.of(ElectricModule.OVERHEAD_WIRE.get(), ElectricModule.BUSBAR.get(), ElectricModule.KNIFE_SWITCH.get(),
                ElectricModule.FUSE_BOX.get(), ElectricModule.AMMETER.get(), ElectricModule.VOLTMETER.get(), ElectricModule.VOLTAIC_PILE.get(),
                ElectricModule.DANIELL_CELL.get(), ElectricModule.LEAD_ACID_BATTERY.get(), ElectricModule.COPPER_REFINING_CELL.get(),
                ElectricModule.ZINC_ELECTROWINNING_CELL.get(), ElectricModule.WATER_ELECTROLYSER.get(), ElectricModule.DIAPHRAGM_CELL.get(),
                ElectricModule.MERCURY_CELL.get(), ElectricModule.DOWNS_CELL.get(), ElectricModule.MAGNESIUM_CELL.get(),
                ElectricModule.HALL_HEROULT_CELL.get(), ElectricModule.PLATING_BATH.get(), ElectricModule.RESISTANCE_FURNACE.get(),
                ElectricModule.ARC_FURNACE.get(), ElectricModule.TELEGRAPH.get(), ElectricModule.INCANDESCENT_LAMP.get(), ElectricModule.ARC_LAMP.get());
    }

    /** 出口背着玩家的：机械网络上的机器，和合成模块的全部设备。 */
    private static List<Block> outletAway() {
        return List.of(ElectricModule.DYNAMO.get(), ElectricModule.ELECTRIC_MOTOR.get(), ElectricModule.WATER_TURBINE.get(),
                SynthesisModule.GAS_PRODUCER.get(), SynthesisModule.SHIFT_CONVERTER.get(), SynthesisModule.GAS_SCRUBBER.get(),
                SynthesisModule.STONEWARE_SCRUBBER.get(), SynthesisModule.LEAD_SCRUBBER.get(), SynthesisModule.GAS_COMPRESSOR.get(),
                SynthesisModule.AMMONIA_CONVERTER.get(), SynthesisModule.AMMONIA_BURNER.get(), SynthesisModule.BAYER_DIGESTER.get(),
                SynthesisModule.ROTARY_KILN.get(), SynthesisModule.LEAD_RETORT.get(), SynthesisModule.THERMITE_POT.get(),
                SynthesisModule.STEEL_LADLE.get(), SynthesisModule.TUBE_FURNACE.get());
    }

    private static FakePlayer player(GameTestHelper helper) {
        FakePlayer player = new FakePlayer(helper.getLevel(), new GameProfile(UUID.randomUUID(), "looks-test"));
        player.setGameMode(GameType.SURVIVAL);
        Vec3 origin = Vec3.atCenterOf(helper.absolutePos(AT.above(2)));
        player.setPos(origin.x, origin.y, origin.z);
        return player;
    }

    private static Mixture mix(Object... pairs) {
        Mixture mixture = Mixture.empty(Heat.AMBIENT_K);
        for (int i = 0; i < pairs.length; i += 2) mixture = mixture.plus((Substance) pairs[i], ((Number) pairs[i + 1]).doubleValue());
        return mixture;
    }

    @SuppressWarnings("unchecked")
    private static <T> T place(GameTestHelper helper, BlockPos pos, Block block) {
        helper.setBlock(pos, block);
        Object entity = helper.getBlockEntity(pos);
        if (entity instanceof ElectricEndpoint endpoint) helper.assertTrue(endpoint.ensureElectricJoined(), "Joins the grid at " + pos);
        return (T) entity;
    }

    private static void rewire(GameTestHelper helper, BlockPos... positions) {
        for (BlockPos pos : positions) if (helper.getBlockEntity(pos) instanceof ElectricEndpoint endpoint) endpoint.refreshElectricLinks();
    }

    private static int light(GameTestHelper helper, BlockPos pos) {
        return helper.getBlockState(pos).getLightEmission(helper.getLevel(), helper.absolutePos(pos));
    }

    private static boolean running(GameTestHelper helper, BlockPos pos) {
        return helper.getBlockState(pos).getValue(RunningState.RUNNING);
    }

    /** 电气方块正面朝玩家；机器和合成设备的出口背着玩家，操作面朝玩家。 */
    @GameTest(template = "empty")
    public static void devicesTurnToThePlayerWhenPlaced(GameTestHelper helper) {
        FakePlayer player = player(helper);
        BlockPos pos = helper.absolutePos(AT);
        for (Direction looking : Direction.Plane.HORIZONTAL) {
            player.setYRot(looking.toYRot());
            for (Block block : electric()) {
                BlockState state = placed(player, block, pos);
                helper.assertTrue(state.getValue(ElectricBlock.FACING) == looking.getOpposite(), block + " faces the player looking " + looking);
            }
            for (Block block : outletAway()) {
                BlockState state = placed(player, block, pos);
                helper.assertTrue(state.getValue(BlockStateProperties.HORIZONTAL_FACING) == looking, block + " points its outlet away: " + looking);
                helper.assertTrue(!state.hasProperty(RunningState.RUNNING) || !state.getValue(RunningState.RUNNING), block + " starts cold");
            }
        }
        for (List<Block> group : List.of(electric(), outletAway())) {
            for (Block block : group) {
                helper.assertTrue(block.defaultBlockState().getValue(BlockStateProperties.HORIZONTAL_FACING) == Direction.NORTH,
                        block + " without a facing (an old save) is read as north");
            }
        }
        helper.succeed();
    }

    private static BlockState placed(FakePlayer player, Block block, BlockPos pos) {
        ItemStack stack = new ItemStack(block);
        BlockHitResult hit = new BlockHitResult(Vec3.atBottomCenterOf(pos), Direction.UP, pos, false);
        return block.getStateForPlacement(new BlockPlaceContext(player, InteractionHand.MAIN_HAND, stack, hit));
    }

    /** 灯：不是整块方块，灭着不发光，通了电才亮；白炽灯随供电比例变暗，弧光灯低于一半不起弧。 */
    @GameTest(template = "empty")
    public static void lampsShineOnlyWhenFed(GameTestHelper helper) {
        BlockPos batteryPos = new BlockPos(1, 2, 1);
        BlockPos bulbPos = new BlockPos(2, 2, 1);
        BlockPos arcPos = new BlockPos(3, 2, 1);
        BatteryBlockEntity battery = place(helper, batteryPos, ElectricModule.LEAD_ACID_BATTERY.get());
        ApplianceBlockEntity bulb = place(helper, bulbPos, ElectricModule.INCANDESCENT_LAMP.get());
        helper.assertTrue(light(helper, bulbPos) == 0 && helper.getBlockState(bulbPos).getValue(LampBlock.LEVEL) == 0, "Dark when just placed");
        for (Block lamp : List.<Block>of(ElectricModule.INCANDESCENT_LAMP.get(), ElectricModule.ARC_LAMP.get())) {
            BlockState state = lamp.defaultBlockState();
            helper.assertTrue(!state.canOcclude(), lamp + " does not hide its neighbours");
            helper.assertTrue(!Block.isShapeFullBlock(state.getShape(helper.getLevel(), helper.absolutePos(bulbPos))), lamp + " is not a full cube");
        }
        battery.fill();
        battery.setStoredJoules(100_000);
        rewire(helper, batteryPos, bulbPos);
        ElectricNetwork.settle(helper.getLevel(), helper.absolutePos(bulbPos));
        helper.assertTrue(bulb.light() == 15 && light(helper, bulbPos) == 15, "Fed in full: " + bulb.light());

        ApplianceBlockEntity arc = place(helper, arcPos, ElectricModule.ARC_LAMP.get());
        helper.assertTrue(light(helper, arcPos) == 0, "The arc lamp is dark before it strikes");
        rewire(helper, batteryPos, bulbPos, arcPos);
        ElectricNetwork.settle(helper.getLevel(), helper.absolutePos(arcPos));
        helper.assertTrue(arc.light() == 15 && light(helper, arcPos) == 15, "The arc strikes: " + arc.light());

        battery.setStoredJoules(0);
        ElectricNetwork.settle(helper.getLevel(), helper.absolutePos(bulbPos));
        helper.assertTrue(light(helper, bulbPos) == 0 && light(helper, arcPos) == 0, "Flat battery: both go out");
        helper.succeed();
    }

    /** 闸刀和熔断器的通断看得见；导线把它的金属告诉客户端。 */
    @GameTest(template = "empty")
    public static void switchesShowWhetherTheyAreOpen(GameTestHelper helper) {
        BlockPos fusePos = AT.east(2);
        ConductorBlockEntity knife = place(helper, AT, ElectricModule.KNIFE_SWITCH.get());
        ConductorBlockEntity fuse = place(helper, fusePos, ElectricModule.FUSE_BOX.get());
        FakePlayer player = player(helper);
        helper.assertTrue(!helper.getBlockState(AT).getValue(SwitchBlock.OPEN), "Closed when placed");
        knife.useEmpty(player);
        helper.assertTrue(knife.isOpen() && helper.getBlockState(AT).getValue(SwitchBlock.OPEN), "Blade up");
        helper.assertTrue(helper.getBlockEntity(AT) == knife, "It is still the same block entity");
        knife.useEmpty(player);
        helper.assertTrue(!knife.isOpen() && !helper.getBlockState(AT).getValue(SwitchBlock.OPEN), "Blade down");
        fuse.trip();
        helper.assertTrue(fuse.isOpen() && helper.getBlockState(fusePos).getValue(SwitchBlock.OPEN), "A blown fuse looks blown");

        ConductorBlockEntity wire = place(helper, AT.south(2), ElectricModule.OVERHEAD_WIRE.get());
        wire.setComposition(Composition.of(mix(ElectricSubstances.ALUMINUM, 1.25)));
        CompoundTag sent = wire.getUpdateTag(helper.getLevel().registryAccess());
        helper.assertTrue(Math.abs(sent.getCompound("metal").getDouble("aluminum") - 1.25) < 1e-6, "The metal is sent to the client: " + sent);
        helper.succeed();
    }

    /** 点着的发生炉、氨氧化炉、回转窑、通电的电炉、盛着钢水的钢包看得出来，而且不算上面容器的火源。 */
    @GameTest(template = "empty")
    public static void hotDevicesGlowAndGoOut(GameTestHelper helper) {
        BlockPos producerPos = new BlockPos(1, 2, 1);
        GasProducerBlockEntity producer = place(helper, producerPos, SynthesisModule.GAS_PRODUCER.get());
        producer.showState();
        helper.assertTrue(!running(helper, producerPos) && light(helper, producerPos) == 0, "Cold producer");
        producer.charge(mix(TRTRSubstances.CARBON, 40));
        helper.assertTrue(producer.ignite(), "It lights");
        producer.showState();
        helper.assertTrue(running(helper, producerPos) && light(helper, producerPos) > 0, "Lit producer glows");
        helper.assertTrue(Double.isNaN(SynthesisBlockEntity.fireBelowK(helper.getLevel(), helper.absolutePos(producerPos.above()))),
                "but it is no hearth for the device above");

        BlockPos burnerPos = new BlockPos(3, 2, 1);
        AmmoniaBurnerBlockEntity burner = place(helper, burnerPos, SynthesisModule.AMMONIA_BURNER.get());
        burner.install(new ItemStack(SynthesisModule.PLATINUM_GAUZE.get()));
        burner.ignite();
        burner.showState();
        helper.assertTrue(running(helper, burnerPos), "The gauze glows");
        for (int i = 0; i < 60; i++) burner.stepSecond();
        burner.showState();
        helper.assertTrue(!burner.isLit() && !running(helper, burnerPos), "Without ammonia it goes out");

        BlockPos ladlePos = new BlockPos(5, 2, 1);
        LadleBlockEntity ladle = place(helper, ladlePos, SynthesisModule.STEEL_LADLE.get());
        ladle.pour(mix(TRTRSubstances.IRON, 40), 2100);
        ladle.showState();
        helper.assertTrue(running(helper, ladlePos) && light(helper, ladlePos) > 0, "Molten steel lights the shop");
        for (int i = 0; i < 400 && ladle.molten(); i++) ladle.stepSecond();
        ladle.showState();
        helper.assertTrue(!running(helper, ladlePos), "Frozen steel does not");

        BlockPos kilnPos = new BlockPos(1, 2, 4);
        RotaryKilnBlockEntity kiln = place(helper, kilnPos, SynthesisModule.ROTARY_KILN.get());
        kiln.addCharge(mix(SynthesisSubstances.GIBBSITE, 20));
        kiln.addFuel(mix(TRTRSubstances.CARBON, 10));
        kiln.settled(new PowerSettlement.Result(1000, 1000, 1000, 0, 1.0));
        helper.assertTrue(running(helper, kilnPos), "Turning and burning");
        kiln.settled(PowerSettlement.Result.IDLE);
        helper.assertTrue(!running(helper, kilnPos), "Standing still it does not burn");

        BlockPos furnacePos = new BlockPos(4, 2, 4);
        ElectricFurnaceBlockEntity furnace = place(helper, furnacePos, ElectricModule.RESISTANCE_FURNACE.get());
        furnace.setOn(true);
        furnace.supply(1);
        furnace.stepSecond();
        helper.assertTrue(running(helper, furnacePos) && light(helper, furnacePos) > 0, "The window glows");
        furnace.setOn(false);
        furnace.stepSecond();
        helper.assertTrue(!running(helper, furnacePos) && light(helper, furnacePos) == 0, "Switched off");
        helper.succeed();
    }

    private static String nameKey(ItemStack stack) {
        return stack.get(DataComponents.ITEM_NAME).getContents() instanceof TranslatableContents text ? text.getKey() : "";
    }

    /** 产物的形态：名字和客户端选模型用的是同一条规则。 */
    @GameTest(template = "empty")
    public static void productsAreNamedAfterTheirForm(GameTestHelper helper) {
        Map<ItemStack, ProductForm> metals = Map.of(
                ElectricModule.metal(mix(ElectricSubstances.ALUMINUM, 12)), ProductForm.INGOT,
                ElectricModule.metal(mix(ElectricSubstances.GOLD, 0.05)), ProductForm.BUTTON,
                ElectricModule.metal(mix(ElectricSubstances.SODIUM, 10)), ProductForm.JAR,
                ElectricModule.metal(mix(ElectricSubstances.MERCURY, 1)), ProductForm.FLASK,
                ElectricModule.metal(mix(ElectricSubstances.CHROMIUM, 10, TRTRSubstances.IRON, 5)), ProductForm.LUMP);
        metals.forEach((stack, form) -> {
            helper.assertTrue(ProductForm.ofMetal(Compositions.of(stack)) == form, stack + " is a " + form);
            helper.assertTrue(nameKey(stack).equals("item.trtr.form." + form.id()), stack + " is named " + nameKey(stack));
        });
        Map<ItemStack, ProductForm> loose = Map.of(
                FluidItems.crystals(mix(ElectricSubstances.ALUMINA, 6)), ProductForm.POWDER,
                FluidItems.crystals(mix(ElectricSubstances.CRYOLITE, 6)), ProductForm.CRYSTALS,
                FluidItems.crystals(mix(SynthesisSubstances.TUNGSTEN, 2)), ProductForm.POWDER);
        loose.forEach((stack, form) -> {
            helper.assertTrue(ProductForm.ofLoose(Compositions.of(stack)) == form, stack + " is " + form);
            helper.assertTrue(nameKey(stack).equals("item.trtr.form." + form.id()), stack + " is named " + nameKey(stack));
        });
        helper.succeed();
    }

    /** 每个方块状态在 blockstates 文件里恰好对上一个变体，变体指向的模型文件都在。 */
    @GameTest(template = "empty")
    public static void everyStateHasAModel(GameTestHelper helper) {
        List<Block> blocks = new ArrayList<>(electric());
        blocks.addAll(outletAway());
        blocks.add(SynthesisModule.AMMONIA_CONDENSER.get());
        for (Block block : blocks) {
            String name = BuiltInRegistries.BLOCK.getKey(block).getPath();
            JsonObject states = json(helper, "blockstates/" + name);
            if (states.has("multipart")) { // put together from parts (wires by connection, overlays): every part's model exists
                for (JsonElement part : states.getAsJsonArray("multipart")) {
                    String model = part.getAsJsonObject().getAsJsonObject("apply").get("model").getAsString();
                    json(helper, "models/" + model.substring(model.indexOf(':') + 1));
                }
                continue;
            }
            JsonObject variants = states.getAsJsonObject("variants");
            for (Map.Entry<String, JsonElement> variant : variants.entrySet()) {
                String model = variant.getValue().getAsJsonObject().get("model").getAsString();
                json(helper, "models/" + model.substring(model.indexOf(':') + 1));
            }
            for (BlockState state : block.getStateDefinition().getPossibleStates()) {
                long matching = variants.keySet().stream().filter(key -> matches(state, key)).count();
                helper.assertTrue(matching == 1, state + " matches " + matching + " variants");
            }
        }
        helper.succeed();
    }

    private static JsonObject json(GameTestHelper helper, String path) {
        try (InputStream in = DeviceLooksGameTests.class.getResourceAsStream("/assets/trtr/" + path + ".json")) {
            helper.assertTrue(in != null, "Missing resource " + path);
            return JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject();
        } catch (IOException e) {
            throw new IllegalStateException(path, e);
        }
    }

    private static boolean matches(BlockState state, String key) {
        if (key.isEmpty()) return true;
        for (String part : key.split(",")) {
            String[] pair = part.split("=");
            Property<?> property = state.getBlock().getStateDefinition().getProperty(pair[0]);
            if (property == null || !valueName(state, property).equals(pair[1])) return false;
        }
        return true;
    }

    private static <T extends Comparable<T>> String valueName(BlockState state, Property<T> property) {
        return property.getName(state.getValue(property));
    }
}
