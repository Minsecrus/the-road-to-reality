package com.trtr;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import com.mojang.authlib.GameProfile;
import com.trtr.chem.Heat;
import com.trtr.chem.Mixture;
import com.trtr.chem.Substance;
import com.trtr.chem.TRTRSubstances;
import com.trtr.component.Composition;
import com.trtr.component.Compositions;
import com.trtr.crafting.KilnRecipes;
import com.trtr.dressing.DressingMachineBlockEntity;
import com.trtr.dressing.DressingModule;
import com.trtr.dressing.Grains;
import com.trtr.dressing.SluiceBlock;
import com.trtr.dressing.SluiceBlockEntity;
import com.trtr.dressing.SortingTableBlock;
import com.trtr.network.PowerSettlement;
import com.trtr.power.MachineBlock;
import com.trtr.power.MechanicalBlockEntity;
import com.trtr.power.MechanicalNetwork;
import com.trtr.power.PowerModule;
import com.trtr.power.ProcessorBlockEntity;
import com.trtr.power.ShaftBlock;
import com.trtr.power.WheelBlock;
import com.trtr.process.Dressing;
import com.trtr.process.DressingSubstances;
import com.trtr.process.GrainSize;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LiquidBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/**
 * 选矿模块接线测试（docs/019 三、选矿）。数值规则由 DressingRulesTest 覆盖，这里验证方块、物品与规则的连接。
 * 每条测试都在一刻之内做完：直接调用 stepSecond 和 MechanicalNetwork.settle 推进，不等真实时间。
 */
@GameTestHolder(TRTR.MODID)
@PrefixGameTestTemplate(false)
public class DressingGameTests {
    private static final Substance CHALCOPYRITE = DressingSubstances.CHALCOPYRITE;
    private static final Substance GALENA = DressingSubstances.GALENA;
    private static final Substance SILICA = TRTRSubstances.SILICA;
    private static final BlockPos WHEEL = new BlockPos(1, 1, 1);

    private static FakePlayer player(GameTestHelper helper) {
        FakePlayer player = new FakePlayer(helper.getLevel(), new GameProfile(UUID.randomUUID(), "dressing-test"));
        player.setGameMode(GameType.SURVIVAL);
        player.getInventory().selected = 8;
        Vec3 origin = Vec3.atCenterOf(helper.absolutePos(new BlockPos(4, 1, 7)));
        player.setPos(origin.x, origin.y, origin.z);
        return player;
    }

    /** Use the main-hand item (or an empty hand) on the block at pos, the way a click would. */
    private static void use(GameTestHelper helper, FakePlayer player, BlockPos relative, ItemStack held) {
        player.setItemInHand(InteractionHand.MAIN_HAND, held);
        BlockPos pos = helper.absolutePos(relative);
        BlockHitResult hit = new BlockHitResult(Vec3.atCenterOf(pos), Direction.UP, pos, false);
        BlockState state = helper.getBlockState(relative);
        var result = state.useItemOn(held, helper.getLevel(), player, InteractionHand.MAIN_HAND, hit);
        if (result == net.minecraft.world.ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION) {
            state.useWithoutItem(helper.getLevel(), player, hit);
        }
    }

    @SuppressWarnings("unchecked")
    private static <T> T place(GameTestHelper helper, BlockPos pos, BlockState state) {
        helper.setBlock(pos, state);
        Object entity = helper.getBlockEntity(pos);
        if (entity instanceof MechanicalBlockEntity mechanical) {
            helper.assertTrue(mechanical.ensureJoined(), "Node joins its network at " + pos);
        }
        return (T) entity;
    }

    private static <T> T place(GameTestHelper helper, BlockPos pos, Block block) {
        return place(helper, pos, block.defaultBlockState());
    }

    private static BlockState shaft(Block block, Direction.Axis axis) {
        return block.defaultBlockState().setValue(ShaftBlock.AXIS, axis);
    }

    private static BlockState facing(Block block, Direction facing) {
        return block.defaultBlockState().setValue(MachineBlock.FACING, facing);
    }

    /** An overshot wheel with its axle along Z, `head` blocks tall at full flow: 400 W per block of head. */
    private static List<BlockPos> wheel(GameTestHelper helper, BlockPos base, int head) {
        for (int i = 0; i < head; i++) {
            place(helper, base.above(i), PowerModule.OVERSHOT_WHEEL.get().defaultBlockState()
                    .setValue(WheelBlock.AXIS, Direction.Axis.Z));
        }
        List<BlockPos> water = new ArrayList<>();
        for (int i = 0; i < 8; i++) {
            BlockPos pos = base.above(head).east(i);
            helper.setBlock(pos, Blocks.WATER);
            water.add(pos);
        }
        return water;
    }

    private static void drain(GameTestHelper helper, List<BlockPos> water) {
        for (BlockPos pos : water) helper.setBlock(pos, Blocks.AIR);
    }

    private static PowerSettlement.Result settle(GameTestHelper helper, BlockPos pos) {
        return MechanicalNetwork.settle(helper.getLevel(), helper.absolutePos(pos));
    }

    private static Mixture mix(Object... parts) {
        Mixture mixture = Mixture.empty(Heat.AMBIENT_K);
        for (int i = 0; i < parts.length; i += 2) {
            mixture = mixture.plus((Substance) parts[i], ((Number) parts[i + 1]).doubleValue());
        }
        return mixture;
    }

    /** A medium chalcopyrite ore chunk, 6 mol of copper (docs/019 回收率的累积). */
    private static ItemStack chalcopyriteChunk() {
        return Compositions.with(TRTRItems.MALACHITE_CHUNK.get(), mix(CHALCOPYRITE, 6, SILICA, 14));
    }

    private static ItemStack crushed(Mixture ore, GrainSize grain) {
        return Grains.set(Compositions.with(TRTRItems.CRUSHED_ORE.get(), ore), grain);
    }

    private static double amount(ItemStack stack, Substance substance) {
        return Compositions.of(stack).amountOf(substance) * stack.getCount();
    }

    private static double amount(List<ItemStack> stacks, Substance substance) {
        return stacks.stream().mapToDouble(stack -> amount(stack, substance)).sum();
    }

    private static boolean near(double actual, double expected, double tolerance) {
        return Math.abs(actual - expected) <= tolerance;
    }

    private static List<ItemEntity> itemsAt(GameTestHelper helper, BlockPos pos) {
        return helper.getLevel().getEntitiesOfClass(ItemEntity.class, new AABB(helper.absolutePos(pos)).inflate(0.5));
    }

    /** Pick the lying stacks of one item up (and remove them from the world). */
    private static List<ItemStack> collect(GameTestHelper helper, BlockPos pos, Item item) {
        List<ItemStack> stacks = new ArrayList<>();
        for (ItemEntity entity : itemsAt(helper, pos)) {
            if (entity.getItem().is(item)) {
                stacks.add(entity.getItem().copy());
                entity.discard();
            }
        }
        return stacks;
    }

    private static List<ItemStack> held(FakePlayer player, Item item) {
        return player.getInventory().items.stream().filter(stack -> stack.is(item)).map(ItemStack::copy).toList();
    }

    /** A sluice of `length` troughs running south from `head`. */
    private static SluiceBlockEntity sluice(GameTestHelper helper, BlockPos head, int length) {
        for (int i = 0; i < length; i++) {
            helper.setBlock(head.south(i), DressingModule.SLUICE.get().defaultBlockState().setValue(SluiceBlock.FACING, Direction.SOUTH));
        }
        return (SluiceBlockEntity) helper.getBlockEntity(head);
    }

    private static final BlockState FLOWING_WATER = Blocks.WATER.defaultBlockState().setValue(LiquidBlock.LEVEL, 2);

    @GameTest(template = "empty")
    public static void handPickStampAndSluiceReproduceTheDocumentedRecovery(GameTestHelper helper) {
        FakePlayer player = player(helper);
        // 手选。
        BlockPos table = new BlockPos(5, 1, 1);
        helper.setBlock(table, DressingModule.SORTING_TABLE.get());
        use(helper, player, table, chalcopyriteChunk());
        helper.assertTrue(player.getMainHandItem().isEmpty(), "The raw chunk is used up");
        List<ItemStack> pickedOnes = held(player, TRTRItems.MALACHITE_CHUNK.get());
        helper.assertTrue(pickedOnes.size() == 1 && pickedOnes.getFirst().getCount() == 1, "One chunk in, one picked chunk out");
        ItemStack picked = pickedOnes.getFirst();
        helper.assertTrue(Grains.handPicked(picked) && near(amount(picked, CHALCOPYRITE), 6 * 0.98, 1e-3)
                && near(amount(picked, SILICA), 14 * 0.70, 1e-3), "Hand picking sheds 30% of the gangue for 2% of the mineral");
        player.getInventory().clearContent();
        use(helper, player, table, picked.copy());
        helper.assertTrue(ItemStack.isSameItemSameComponents(player.getMainHandItem(), picked)
                && held(player, TRTRItems.MALACHITE_CHUNK.get()).size() == 1, "A chunk is picked over only once");
        player.getInventory().clearContent();
        ItemStack gravel = crushed(mix(CHALCOPYRITE, 6, SILICA, 14), GrainSize.COARSE);
        use(helper, player, table, gravel);
        helper.assertTrue(player.getMainHandItem().getCount() == 1 && SortingTableBlock.pick(gravel).isEmpty(),
                "Crushed ore cannot be picked by hand");
        // 每选三块掉一块废石。
        use(helper, player, table, chalcopyriteChunk());
        use(helper, player, table, chalcopyriteChunk());
        helper.assertTrue(itemsAt(helper, table.above()).stream().anyMatch(entity -> entity.getItem().is(TRTRItems.LOOSE_STONE.get()))
                || Direction.Plane.HORIZONTAL.stream().anyMatch(side -> helper.getBlockState(table.relative(side)).is(DressingModule.WASTE_DUMP.get())),
                "The waste rock comes off the table as a dump beside it (or as loose stone where there is no room)");
        Direction.Plane.HORIZONTAL.forEach(side -> {
            if (helper.getBlockState(table.relative(side)).is(DressingModule.WASTE_DUMP.get())) helper.setBlock(table.relative(side), Blocks.AIR);
        });
        itemsAt(helper, table.above()).forEach(ItemEntity::discard);
        player.getInventory().clearContent();

        // 捣到中粒。
        List<BlockPos> water = wheel(helper, WHEEL, 1);
        place(helper, new BlockPos(1, 1, 2), shaft(PowerModule.CAMSHAFT.get(), Direction.Axis.Z));
        ProcessorBlockEntity stamps = place(helper, new BlockPos(2, 1, 2), facing(PowerModule.STAMP_MILL.get(), Direction.NORTH));
        helper.assertTrue(stamps.insert(picked.copy()) == 1, "The stamps take the picked chunk");
        // 400 W 的轮子带 400 W 的捣矿机，凸轮轴损耗 1%，所以略慢于 4 秒一块。
        for (int i = 0; i < 5; i++) settle(helper, WHEEL);
        ItemStack sand = stamps.output().copy();
        helper.assertTrue(sand.is(TRTRItems.CRUSHED_ORE.get()) && sand.getCount() == 1 && Grains.of(sand) == GrainSize.MEDIUM,
                "The stamp mill gives medium grain");
        helper.assertTrue(Composition.of(Compositions.of(picked)).equals(sand.get(TRTRComponents.COMPOSITION.get()))
                && !Grains.handPicked(sand), "Stamping keeps the composition");
        drain(helper, water);

        // 溜槽：三节，槽头上方有流水。
        BlockPos head = new BlockPos(5, 1, 3);
        SluiceBlockEntity sluice = sluice(helper, head, 3);
        BlockPos outlet = head.south(3);
        helper.assertTrue(sluice.length() == 3 && ((SluiceBlockEntity) helper.getBlockEntity(head.south(2))).head() == sluice,
                "Three troughs in a line are one sluice");
        helper.setBlock(head.above(), FLOWING_WATER);
        use(helper, player, head.south(1), sand.copy());
        helper.assertTrue(player.getMainHandItem().isEmpty() && sluice.input().getCount() == 1, "Feed put on any trough goes to the head");
        sluice.stepSecond();
        helper.assertTrue(sluice.riffles().isEmpty(), "A portion takes two seconds");
        sluice.stepSecond();
        helper.assertTrue(sluice.input().isEmpty() && sluice.riffleLoad() == 1, "The concentrate stays behind the riffles");
        List<ItemStack> firstTailings = collect(helper, outlet, DressingModule.TAILINGS.get());
        helper.assertTrue(firstTailings.size() == 1 && Grains.of(firstTailings.getFirst()) == GrainSize.MEDIUM,
                "The tailings wash out at the foot");
        double copperIn = amount(sand, CHALCOPYRITE);
        double gangueIn = amount(sand, SILICA);
        helper.assertTrue(near(amount(sluice.riffles(), CHALCOPYRITE), 0.92 * copperIn, 2e-3)
                && near(amount(sluice.riffles(), SILICA), 0.20 * gangueIn, 2e-3), "A sluice keeps 92% heavy and 20% light");
        helper.assertTrue(near(amount(firstTailings, CHALCOPYRITE), 0.08 * copperIn, 2e-3), "8% of the metal is still in the tailings");

        // 尾矿再选一次并入。
        use(helper, player, head, firstTailings.getFirst().copy());
        sluice.stepSecond();
        sluice.stepSecond();
        List<ItemStack> lastTailings = collect(helper, outlet, DressingModule.TAILINGS.get());
        double copper = amount(sluice.riffles(), CHALCOPYRITE);
        double gangue = amount(sluice.riffles(), SILICA);
        helper.assertTrue(near(copper / 6, 0.95, 0.005), "About 95% of the copper is kept overall, got " + copper / 6);
        helper.assertTrue(near(gangue / 14, 0.21, 0.01), "About 21% of the gangue is kept overall, got " + gangue / 14);
        helper.assertTrue(near(copper + amount(lastTailings, CHALCOPYRITE), copperIn, 5e-3)
                && near(gangue + amount(lastTailings, SILICA), gangueIn, 5e-3), "Nothing lost and nothing made from nothing");

        // 清理横档。
        use(helper, player, head.south(2), ItemStack.EMPTY);
        List<ItemStack> concentrate = held(player, TRTRItems.ORE_CONCENTRATE.get());
        helper.assertTrue(sluice.riffles().isEmpty() && near(amount(concentrate, CHALCOPYRITE), copper, 1e-9),
                "Cleaning the riffles hands over the concentrate");
        helper.assertTrue(concentrate.stream().allMatch(stack -> Grains.of(stack) == GrainSize.MEDIUM), "Concentrate keeps its grain");
        // 进窑焙烧：铜一点不丢。
        ItemStack roasted = KilnRecipes.result(concentrate.getFirst(), 1000);
        helper.assertTrue(roasted != null && near(amount(roasted, TRTRSubstances.COPPER_OXIDE), amount(concentrate.getFirst(), CHALCOPYRITE), 2e-3)
                && amount(roasted, CHALCOPYRITE) == 0, "The kiln roasts chalcopyrite to copper oxide");
        helper.setBlock(head.above(), Blocks.AIR);
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void sluiceNeedsFlowingWaterAndACleanOut(GameTestHelper helper) {
        BlockPos head = new BlockPos(3, 1, 2);
        SluiceBlockEntity sluice = sluice(helper, head, 1);
        ItemStack sand = crushed(mix(GALENA, 4, SILICA, 12), GrainSize.MEDIUM);
        sand.setCount(12);
        helper.assertTrue(sluice.insertItem(0, sand.copy(), false).isEmpty(), "A hopper can feed the trough");
        helper.assertTrue(!sluice.insertItem(0, new ItemStack(TRTRItems.MALACHITE_CHUNK.get()), true).isEmpty(),
                "Whole chunks do not go down a sluice");
        for (int i = 0; i < 4; i++) sluice.stepSecond();
        helper.assertTrue(!sluice.hasFlow() && sluice.input().getCount() == 12 && sluice.riffles().isEmpty(), "A dry sluice does nothing");
        helper.setBlock(head.above(), Blocks.WATER);
        for (int i = 0; i < 4; i++) sluice.stepSecond();
        helper.assertTrue(!sluice.hasFlow() && sluice.input().getCount() == 12, "Standing water is not flowing water");
        helper.setBlock(head.above(), FLOWING_WATER);
        helper.setBlock(head.south(), Blocks.STONE);
        for (int i = 0; i < 4; i++) sluice.stepSecond();
        helper.assertTrue(!sluice.hasFlow() && sluice.input().getCount() == 12, "A blocked foot stops the flow");
        helper.setBlock(head.south(), Blocks.AIR);

        sluice.stepSecond();
        sluice.stepSecond();
        helper.assertTrue(sluice.hasFlow() && sluice.input().getCount() == 11 && sluice.riffleLoad() == 1, "With flowing water it runs unattended");
        double shortKept = Dressing.sluiceEfficiency(1) * 0.92;
        helper.assertTrue(near(amount(sluice.riffles(), GALENA), 4 * shortKept, 2e-3) && shortKept < 0.6,
                "A single trough catches far less than a full-length sluice");
        // 一节槽的横档只装 8 份：之后的料整份冲走。
        for (int i = 0; i < 2 * 11; i++) sluice.stepSecond();
        helper.assertTrue(sluice.input().isEmpty() && sluice.riffleLoad() == SluiceBlockEntity.RIFFLE_CAPACITY,
                "Full riffles hold no more, got " + sluice.riffleLoad());
        List<ItemStack> tailings = collect(helper, head.south(), DressingModule.TAILINGS.get());
        helper.assertTrue(near(amount(sluice.riffles(), GALENA) + amount(tailings, GALENA), 48, 0.02)
                && near(amount(tailings, GALENA), 48 - 8 * 4 * shortKept, 0.02),
                "What the full riffles cannot hold goes out with the tailings, nothing is lost");
        // 拆掉槽，存货掉出来。
        helper.setBlock(head.above(), Blocks.AIR);
        helper.setBlock(head, Blocks.AIR);
        helper.assertTrue(itemsAt(helper, head).stream().filter(entity -> entity.getItem().is(TRTRItems.ORE_CONCENTRATE.get()))
                .mapToInt(entity -> entity.getItem().getCount()).sum() == 8, "Breaking the trough drops what the riffles held");
        itemsAt(helper, head).forEach(ItemEntity::discard);
        helper.succeed();
    }

    /** Wet machines want water at hand: a full barrel beside (here: on top of) the machine. */
    private static void waterTub(GameTestHelper helper, BlockPos pos) {
        helper.setBlock(pos, com.trtr.fluid.FluidModule.block(com.trtr.fluid.VesselKind.LARGE_BARREL));
        ((com.trtr.fluid.VesselBlockEntity) helper.getBlockEntity(pos)).fill(com.trtr.chem.Solution.water(4000));
    }

    @GameTest(template = "empty")
    public static void poweredJigStopsWhenTheNetworkIsOverloaded(GameTestHelper helper) {
        FakePlayer player = player(helper);
        BlockPos crankPos = new BlockPos(1, 1, 1);
        place(helper, crankPos, PowerModule.HAND_CRANK.get());
        place(helper, new BlockPos(1, 1, 2), shaft(PowerModule.CAMSHAFT.get(), Direction.Axis.Z));
        BlockPos jigPos = new BlockPos(2, 1, 2);
        DressingMachineBlockEntity jig = place(helper, jigPos, facing(DressingModule.JIG.get(), Direction.NORTH));
        waterTub(helper, jigPos.above());
        ItemStack ore = crushed(mix(GALENA, 4, SILICA, 12), GrainSize.MEDIUM);
        ore.setCount(2);
        helper.assertTrue(jig.insert(ore.copy()) == 2 && jig.insert(chalcopyriteChunk()) == 0, "A jig takes crushed ore, not chunks");

        use(helper, player, crankPos, ItemStack.EMPTY);
        PowerSettlement.Result stalled = settle(helper, crankPos);
        helper.assertTrue(near(stalled.supply(), 75, 1e-6) && near(stalled.ratedDemand(), 300, 1e-6) && stalled.ratio() == 0,
                "75 W against a 300 W jig is 25%: below 30% everything stops, got " + stalled.ratio());
        for (int i = 0; i < 4; i++) {
            use(helper, player, crankPos, ItemStack.EMPTY);
            settle(helper, crankPos);
        }
        helper.assertTrue(jig.ratio() == 0 && jig.input().getCount() == 2 && jig.output().isEmpty() && jig.tailings().isEmpty(),
                "A stalled jig does no work");

        // 接上一只水轮：400 W 带得动。
        BlockPos wheelPos = new BlockPos(1, 1, 3);
        List<BlockPos> water = wheel(helper, wheelPos, 1);
        PowerSettlement.Result running = settle(helper, jigPos);
        helper.assertTrue(running.supply() >= 400 && running.ratio() == 1.0, "With a water wheel the jig runs at rated speed");
        settle(helper, jigPos);
        helper.assertTrue(jig.input().getCount() == 1 && jig.output().getCount() == 1 && jig.tailings().getCount() == 1,
                "Two seconds, one portion");
        helper.assertTrue(near(amount(jig.output(), GALENA), 4 * 0.96, 2e-3) && near(amount(jig.output(), SILICA), 12 * 0.06, 2e-3),
                "A jig keeps 96% heavy and 6% light");
        helper.assertTrue(near(amount(jig.output(), GALENA) + amount(jig.tailings(), GALENA), 4, 2e-3), "Nothing lost");
        settle(helper, jigPos);
        settle(helper, jigPos);
        helper.assertTrue(jig.input().isEmpty() && jig.output().getCount() == 2 && settle(helper, jigPos).ratedDemand() == 0,
                "Done: equal portions stack and the jig idles");
        // 拆掉机器，里面的东西掉出来。
        helper.setBlock(jigPos, Blocks.AIR);
        helper.assertTrue(itemsAt(helper, jigPos).stream().mapToInt(entity -> entity.getItem().getCount()).sum() == 4,
                "Breaking the jig drops its concentrate and tailings");
        itemsAt(helper, jigPos).forEach(ItemEntity::discard);
        drain(helper, water);
        helper.succeed();
    }
}
