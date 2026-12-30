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
import com.trtr.dressing.DressingEvents;
import com.trtr.dressing.DressingMachineBlockEntity;
import com.trtr.dressing.DressingModule;
import com.trtr.dressing.Emissions;
import com.trtr.dressing.Grains;
import com.trtr.dressing.LodestoneItem;
import com.trtr.dressing.MagneticSeparatorBlockEntity;
import com.trtr.dressing.MortarBlock;
import com.trtr.dressing.PanItem;
import com.trtr.dressing.ReducingPackRecipe;
import com.trtr.dressing.RoastHeapBlock;
import com.trtr.dressing.RoastHeapBlockEntity;
import com.trtr.dressing.SluiceBlock;
import com.trtr.dressing.SluiceBlockEntity;
import com.trtr.dressing.SortingTableBlock;
import com.trtr.network.PowerSettlement;
import com.trtr.power.MachineBlock;
import com.trtr.power.MechanicalBlockEntity;
import com.trtr.power.MechanicalNetwork;
import com.trtr.power.PowerModule;
import com.trtr.power.PowerRecipes;
import com.trtr.power.ProcessorBlockEntity;
import com.trtr.power.ShaftBlock;
import com.trtr.power.WheelBlock;
import com.trtr.process.Dressing;
import com.trtr.process.DressingSubstances;
import com.trtr.process.GrainSize;
import com.trtr.process.OreDressing;
import com.trtr.process.Ores;
import com.trtr.process.Roasting;
import net.minecraft.commands.arguments.EntityAnchorArgument;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LiquidBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.CommonHooks;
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
    private static final Substance SPHALERITE = DressingSubstances.SPHALERITE;
    private static final Substance SILICA = TRTRSubstances.SILICA;
    private static final Substance MAGNETITE = TRTRSubstances.MAGNETITE;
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

    private static ItemStack crafted(GameTestHelper helper, int width, int height, ItemStack... stacks) {
        CraftingInput input = CraftingInput.of(width, height, List.of(stacks));
        var matches = helper.getLevel().getRecipeManager().getAllRecipesFor(RecipeType.CRAFTING).stream()
                .filter(recipe -> recipe.value().matches(input, helper.getLevel())).toList();
        helper.assertTrue(matches.size() == 1, "Recipe must have exactly one match, got " + matches.stream().map(r -> r.id().toString()).toList());
        return matches.getFirst().value().assemble(input, helper.getLevel().registryAccess());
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

    @GameTest(template = "empty")
    public static void finesLoseMaterialInEveryWetStep(GameTestHelper helper) {
        FakePlayer player = player(helper);
        BlockPos mortar = new BlockPos(1, 1, 1);
        helper.setBlock(mortar, DressingModule.MORTAR.get());
        Mixture ore = mix(CHALCOPYRITE, 6, SILICA, 14);
        use(helper, player, mortar, crushed(ore, GrainSize.MEDIUM));
        List<ItemStack> flour = held(player, TRTRItems.CRUSHED_ORE.get());
        helper.assertTrue(flour.size() == 1 && Grains.of(flour.getFirst()) == GrainSize.FINE
                && near(amount(flour.getFirst(), CHALCOPYRITE), 6, 1e-9), "The mortar pounds a portion to fine grain, composition kept");
        helper.assertTrue(MortarBlock.grind(flour.getFirst()).isEmpty() && MortarBlock.grind(chalcopyriteChunk()).isEmpty(),
                "Fine ore is not ground again and whole chunks are not ground at all");

        BlockPos head = new BlockPos(4, 1, 2);
        SluiceBlockEntity sluice = sluice(helper, head, 3);
        helper.setBlock(head.above(), FLOWING_WATER);
        sluice.insertItem(0, flour.getFirst().copy(), false);
        sluice.stepSecond();
        sluice.stepSecond();
        List<ItemStack> tailings = collect(helper, head.south(3), DressingModule.TAILINGS.get());
        double kept = amount(sluice.riffles(), CHALCOPYRITE);
        double out = kept + amount(tailings, CHALCOPYRITE);
        helper.assertTrue(near(kept, 6 * 0.92 * 0.92, 2e-3), "Fines: 8% goes with the water before the riffles see it, got " + kept);
        helper.assertTrue(near(out, 6 * 0.92, 3e-3) && near(amount(sluice.riffles(), SILICA) + amount(tailings, SILICA), 14 * 0.92, 3e-3),
                "Concentrate plus tailings is 92% of the feed, got " + out);
        // 再洗一遍精矿又丢 8%。
        ItemStack once = sluice.riffles().getFirst().copy();
        sluice.riffles().clear();
        sluice.insertItem(0, once, false);
        sluice.stepSecond();
        sluice.stepSecond();
        helper.assertTrue(near(amount(sluice.riffles(), CHALCOPYRITE), kept * 0.92 * 0.92, 3e-3), "Every wet step costs again");
        collect(helper, head.south(3), DressingModule.TAILINGS.get());

        // 筛子：粗粒孔雀石照旧走筛子自己的规则，细粒和尾矿按粒度规则。
        ItemStack plain = Compositions.with(TRTRItems.CRUSHED_ORE.get(), Ores.malachite(Ores.Grade.RICH));
        helper.assertTrue(!DressingEvents.sieveNeedsGrainRules(plain), "Coarse malachite still washes by the M2 rule");
        helper.assertTrue(near(amount(DressingEvents.sieved(plain), TRTRSubstances.MALACHITE), 7 * OreDressing.HEAVY_KEPT, 1e-3)
                && near(amount(DressingEvents.sieved(plain), SILICA), 8 * OreDressing.LIGHT_KEPT, 1e-3),
                "and the grain rule agrees with it: 95% / 15%");
        helper.assertTrue(DressingEvents.sieveNeedsGrainRules(flour.getFirst()) && DressingEvents.sieveNeedsGrainRules(tailings.getFirst())
                && DressingEvents.sieveNeedsGrainRules(crushed(ore, GrainSize.COARSE)),
                "Fines, tailings and coarse ore that is not liberated yet go by the grain rules");
        player.getInventory().clearContent();
        BlockPos pond = new BlockPos(3, 2, 6);
        helper.setBlock(pond, Blocks.WATER);
        player.lookAt(EntityAnchorArgument.Anchor.EYES, Vec3.atCenterOf(helper.absolutePos(pond)));
        ItemStack sieve = new ItemStack(TRTRItems.SIEVE.get());
        player.setItemInHand(InteractionHand.MAIN_HAND, sieve);
        player.setItemInHand(InteractionHand.OFF_HAND, flour.getFirst().copy());
        InteractionResult washed = CommonHooks.onItemRightClick(player, InteractionHand.MAIN_HAND);
        ItemStack concentrate = held(player, TRTRItems.ORE_CONCENTRATE.get()).stream().findFirst().orElse(ItemStack.EMPTY);
        helper.assertTrue(washed == InteractionResult.CONSUME && player.getOffhandItem().isEmpty() && sieve.getDamageValue() == 1,
                "The sieve event takes fine ore over");
        helper.assertTrue(near(amount(concentrate, CHALCOPYRITE), 6 * 0.92 * 0.95, 2e-3) && Grains.of(concentrate) == GrainSize.FINE,
                "A sieve loses 8% of fines too");
        player.getInventory().clearContent();
        player.setItemInHand(InteractionHand.MAIN_HAND, sieve);
        player.setItemInHand(InteractionHand.OFF_HAND, plain.copy());
        helper.assertTrue(CommonHooks.onItemRightClick(player, InteractionHand.MAIN_HAND) == null,
                "Plain crushed malachite is left to the sieve itself");

        // 淘金盘：只留极重的。
        ItemStack panned = PanItem.pan(crushed(mix(GALENA, 1, TRTRSubstances.MALACHITE, 1, SILICA, 1), GrainSize.MEDIUM));
        helper.assertTrue(near(amount(panned, GALENA), 0.97, 1e-3) && near(amount(panned, TRTRSubstances.MALACHITE), 0.10, 1e-3),
                "The pan keeps galena and lets malachite go");
        player.getInventory().clearContent();
        ItemStack pan = new ItemStack(DressingModule.GOLD_PAN.get());
        player.setItemInHand(InteractionHand.MAIN_HAND, pan);
        player.setItemInHand(InteractionHand.OFF_HAND, tailings.getFirst().copy());
        pan.use(helper.getLevel(), player, InteractionHand.MAIN_HAND);
        helper.assertTrue(player.getOffhandItem().isEmpty() && pan.getDamageValue() == 1, "Panning at water uses the portion up");
        helper.setBlock(pond, Blocks.AIR);
        helper.setBlock(head.above(), Blocks.AIR);
        helper.succeed();
    }

    /** Wet machines want water at hand: a full barrel beside (here: on top of) the machine. */
    private static void waterTub(GameTestHelper helper, BlockPos pos) {
        helper.setBlock(pos, com.trtr.fluid.FluidModule.block(com.trtr.fluid.VesselKind.LARGE_BARREL));
        ((com.trtr.fluid.VesselBlockEntity) helper.getBlockEntity(pos)).fill(com.trtr.chem.Solution.water(4000));
    }

    @GameTest(template = "empty")
    public static void shakingTableSplitsGalenaFromSphalerite(GameTestHelper helper) {
        FakePlayer player = player(helper);
        List<BlockPos> water = wheel(helper, WHEEL, 2); // 800 W
        place(helper, new BlockPos(1, 1, 2), shaft(PowerModule.CAMSHAFT.get(), Direction.Axis.Z));
        BlockPos tablePos = new BlockPos(2, 1, 2);
        DressingMachineBlockEntity table = place(helper, tablePos, facing(DressingModule.SHAKING_TABLE.get(), Direction.NORTH));
        DressingMachineBlockEntity offCam = place(helper, new BlockPos(2, 1, 1), facing(DressingModule.SHAKING_TABLE.get(), Direction.NORTH));
        waterTub(helper, tablePos.above());
        helper.assertTrue(table.networkComponent().size() == 4 && offCam.networkComponent().size() == 1,
                "A shaking table works off a camshaft, not off the wheel's side");
        helper.assertTrue(settle(helper, tablePos).ratedDemand() == 0, "An empty table takes no power");

        // 潜行空手调分界：3.5 → 4.5 → 5.5。
        player.setShiftKeyDown(true);
        use(helper, player, tablePos, ItemStack.EMPTY);
        use(helper, player, tablePos, ItemStack.EMPTY);
        player.setShiftKeyDown(false);
        helper.assertTrue(near(table.cut(), Dressing.GALENA_SPHALERITE_CUT, 1e-9), "Sneak-use moves the density cut to 5.5, got " + table.cut());

        ItemStack ore = crushed(mix(GALENA, 5, SPHALERITE, 5, SILICA, 10), GrainSize.MEDIUM);
        use(helper, player, tablePos, ore.copy());
        helper.assertTrue(player.getMainHandItem().isEmpty() && table.input().getCount() == 1, "Feed by hand");
        PowerSettlement.Result result = settle(helper, tablePos);
        helper.assertTrue(near(result.ratedDemand(), 500, 1e-6) && result.ratio() == 1.0, "The table asks for 500 W and gets it");
        settle(helper, tablePos);
        ItemStack lead = table.output().copy();
        ItemStack zincTailings = table.tailings().copy();
        helper.assertTrue(table.input().isEmpty() && lead.is(TRTRItems.ORE_CONCENTRATE.get()) && zincTailings.is(DressingModule.TAILINGS.get()),
                "Two seconds: one portion parted into concentrate and tailings");
        helper.assertTrue(near(amount(lead, GALENA), 4.85, 2e-3) && near(amount(lead, SPHALERITE), 0.15, 2e-3),
                "At 5.5 the galena stays and the sphalerite goes: " + Compositions.of(lead).asMap());
        helper.assertTrue(near(amount(zincTailings, SPHALERITE), 4.85, 2e-3) && near(amount(zincTailings, GALENA), 0.15, 2e-3),
                "The sphalerite is in the tailings");
        helper.assertTrue(near(amount(lead, SILICA) + amount(zincTailings, SILICA), 10, 2e-3), "Nothing lost");
        helper.assertTrue(Compositions.of(lead).purityOf(GALENA) > 0.9, "A clean lead concentrate");

        // 空手取货，尾矿回到默认分界再选：闪锌矿与石英分开。
        use(helper, player, tablePos, ItemStack.EMPTY);
        helper.assertTrue(table.output().isEmpty() && table.tailings().isEmpty()
                && held(player, TRTRItems.ORE_CONCENTRATE.get()).size() == 1 && held(player, DressingModule.TAILINGS.get()).size() == 1,
                "An empty hand takes both products");
        table.setCut(Dressing.DEFAULT_CUT);
        helper.assertTrue(table.insert(zincTailings.copy()) == 1, "Tailings can be treated again");
        settle(helper, tablePos);
        settle(helper, tablePos);
        ItemStack zinc = table.output();
        helper.assertTrue(near(amount(zinc, SPHALERITE), 4.85 * 0.97 * Dressing.TAILINGS_RETREAT, 3e-3)
                && Compositions.of(zinc).purityOf(SPHALERITE) > 0.9, "The second pass gives a zinc concentrate");
        drain(helper, water);
        helper.succeed();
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

    @GameTest(template = "empty")
    public static void magneticSeparationConcentratesMagnetite(GameTestHelper helper) {
        FakePlayer player = player(helper);
        BlockPos pos = new BlockPos(2, 1, 2);
        helper.setBlock(pos, DressingModule.MAGNETIC_SEPARATOR.get());
        MagneticSeparatorBlockEntity separator = (MagneticSeparatorBlockEntity) helper.getBlockEntity(pos);
        Mixture banded = mix(MAGNETITE, 4, SILICA, 12);
        ItemStack flour = crushed(banded, GrainSize.FINE);
        helper.assertTrue(!separator.accepts(crushed(mix(TRTRSubstances.HEMATITE, 4, SILICA, 12), GrainSize.FINE)),
                "Hematite is not magnetic: nothing to separate");
        use(helper, player, pos, flour.copy());
        helper.assertTrue(player.getMainHandItem().isEmpty() && separator.input().getCount() == 1, "Feed by hand");
        for (int i = 0; i < 4; i++) separator.stepSecond();
        helper.assertTrue(separator.power() == 0 && separator.demandWatts() == MagneticSeparatorBlockEntity.WATTS
                && separator.output().isEmpty(), "Without current the magnet does nothing (it asks the grid for 500 W)");
        separator.settled(null, 1, 0); // the grid settles it at full supply (the wiring itself: ElectricGameTests)
        separator.stepSecond();
        helper.assertTrue(separator.power() == 1 && separator.output().isEmpty(), "A portion takes two seconds");
        separator.stepSecond();
        ItemStack magnetic = separator.output().copy();
        ItemStack rest = separator.rest().copy();
        helper.assertTrue(near(amount(magnetic, MAGNETITE), 4 * 0.95, 2e-3) && near(amount(magnetic, SILICA), 12 * 0.05, 2e-3),
                "The magnet keeps 95% of the magnetite and 5% of the rest");
        helper.assertTrue(Compositions.of(magnetic).purityOf(MAGNETITE) > 0.85 && Compositions.of(magnetic).purityOf(MAGNETITE) > 3 * banded.purityOf(MAGNETITE),
                "Lean banded ore becomes a rich concentrate");
        helper.assertTrue(rest.is(TRTRItems.CRUSHED_ORE.get()) && near(amount(rest, MAGNETITE) + amount(magnetic, MAGNETITE), 4, 2e-3)
                && near(amount(rest, SILICA) + amount(magnetic, SILICA), 12, 2e-3), "The non-magnetic part is kept too; nothing lost");
        use(helper, player, pos, ItemStack.EMPTY);
        helper.assertTrue(separator.output().isEmpty() && held(player, TRTRItems.ORE_CONCENTRATE.get()).size() == 1, "An empty hand takes the products");
        // 没磨细的条带状矿分不干净。
        Dressing.Split locked = Dressing.magnetic(Grains.feed(crushed(banded, GrainSize.MEDIUM)), Dressing.Magnet.ELECTROMAGNET);
        helper.assertTrue(locked.concentrate().purityOf(MAGNETITE) < Compositions.of(magnetic).purityOf(MAGNETITE),
                "Banded ore must be ground fine first");

        // 天然磁石手选：差一些。
        player.getInventory().clearContent();
        ItemStack lodestone = new ItemStack(DressingModule.HAND_LODESTONE.get());
        player.setItemInHand(InteractionHand.MAIN_HAND, lodestone);
        player.setItemInHand(InteractionHand.OFF_HAND, flour.copy());
        lodestone.use(helper.getLevel(), player, InteractionHand.MAIN_HAND);
        List<ItemStack> pulled = held(player, TRTRItems.ORE_CONCENTRATE.get());
        helper.assertTrue(player.getOffhandItem().isEmpty() && pulled.size() == 1 && near(amount(pulled, MAGNETITE), 4 * 0.80, 2e-3)
                && near(amount(held(player, TRTRItems.CRUSHED_ORE.get()), MAGNETITE), 4 * 0.20, 2e-3),
                "A lodestone pulls 80% of the magnetite out and leaves the rest in hand");
        helper.assertTrue(LodestoneItem.separate(crushed(mix(CHALCOPYRITE, 6, SILICA, 14), GrainSize.FINE)) == null,
                "No magnetite, nothing for the lodestone");

        // 磁化焙烧：掺炭进窑，赤铁矿变磁铁矿，之后磁选机才收。
        ItemStack hematite = crushed(mix(TRTRSubstances.HEMATITE, 6, SILICA, 10), GrainSize.FINE);
        helper.assertTrue(KilnRecipes.result(hematite, 900) == null, "Plain hematite does not change in the kiln");
        helper.assertTrue(ReducingPackRecipe.packable(hematite) && !ReducingPackRecipe.packable(flour), "Only hematite ore is packed with charcoal");
        ItemStack packed = crafted(helper, 2, 1, hematite.copy(), new ItemStack(Items.CHARCOAL));
        helper.assertTrue(ItemStack.isSameItemSameComponents(packed, ReducingPackRecipe.pack(hematite))
                && near(amount(packed, TRTRSubstances.CARBON), 10, 1e-9), "Crafting ore with a piece of charcoal mixes the carbon in");
        helper.assertTrue(KilnRecipes.accepts(packed) && KilnRecipes.result(packed, 650) == null, "Below 700 K nothing happens");
        ItemStack magnetised = KilnRecipes.result(packed, 900);
        helper.assertTrue(magnetised != null && near(amount(magnetised, MAGNETITE), 4, 2e-3) && amount(magnetised, TRTRSubstances.CARBON) == 0
                && Grains.of(magnetised) == GrainSize.FINE, "Roasted with charcoal, 6 hematite become 4 magnetite");
        helper.assertTrue(separator.accepts(magnetised) && KilnRecipes.result(magnetised, 900) == null, "Now the magnet takes it; roasting is done");
        helper.setBlock(pos.east(), Blocks.AIR);
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void crushersSetTheGrainAndFlotationNeedsReagent(GameTestHelper helper) {
        FakePlayer player = player(helper);
        ItemStack chunk = chalcopyriteChunk();
        // 水力锻锤与捣矿机出中粒，石碾出中粒，颚式破碎机出粗粒，球磨机出细粒。
        helper.assertTrue(Grains.of(PowerRecipes.crush(chunk)) == GrainSize.MEDIUM && Grains.of(PowerRecipes.stamp(chunk)) == GrainSize.MEDIUM,
                "Trip hammer and stamp mill give medium grain");
        ItemStack coarse = crushed(mix(CHALCOPYRITE, 6, SILICA, 14), GrainSize.COARSE);
        helper.assertTrue(!coarse.has(DressingModule.GRAIN.get()) && Grains.of(coarse) == GrainSize.COARSE,
                "Coarse is the unmarked state, so hammer-crushed ore stacks with it");
        helper.assertTrue(Grains.of(PowerRecipes.stamp(coarse)) == GrainSize.MEDIUM && PowerRecipes.stamp(PowerRecipes.stamp(coarse)).isEmpty(),
                "The stamps take coarse ore down to medium, once");

        List<BlockPos> water = wheel(helper, WHEEL, 1);
        BlockPos millPos = new BlockPos(1, 1, 2);
        DressingMachineBlockEntity mill = place(helper, millPos, facing(DressingModule.EDGE_RUNNER_MILL.get(), Direction.NORTH));
        helper.assertTrue(mill.insert(chunk.copy()) == 1, "The edge runner takes a chunk");
        PowerSettlement.Result result = settle(helper, millPos);
        helper.assertTrue(near(result.ratedDemand(), 400, 1e-6) && result.ratio() == 1.0, "An edge runner is a 400 W load: one animal");
        for (int i = 0; i < 3; i++) settle(helper, millPos);
        helper.assertTrue(mill.output().is(TRTRItems.CRUSHED_ORE.get()) && Grains.of(mill.output()) == GrainSize.MEDIUM
                && near(amount(mill.output(), CHALCOPYRITE), 6, 1e-9) && mill.tailings().isEmpty(), "Four seconds: milled to medium, composition kept");
        drain(helper, water);

        BlockPos jawPos = new BlockPos(4, 1, 1);
        DressingMachineBlockEntity jaw = place(helper, jawPos, facing(DressingModule.JAW_CRUSHER.get(), Direction.NORTH));
        DressingMachineBlockEntity ball = place(helper, jawPos.south(2), facing(DressingModule.BALL_MILL.get(), Direction.NORTH));
        helper.assertTrue(jaw.demandWatts() == 0 && jaw.insert(coarse.copy()) == 0 && jaw.insert(chunk.copy()) == 1
                && jaw.demandWatts() == 1500, "The jaw crusher takes whole chunks only and asks for 1.5 kW");
        helper.assertTrue(Grains.of(jaw.process(chunk).primary()) == GrainSize.COARSE, "and gives coarse grain");
        helper.assertTrue(ball.addBalls(), "The ball mill takes a charge of grinding balls");
        helper.assertTrue(ball.insert(coarse.copy()) == 1 && ball.demandWatts() == 2000
                && Grains.of(ball.process(coarse).primary()) == GrainSize.FINE && ball.process(crushed(mix(GALENA, 1), GrainSize.FINE)) == null,
                "The ball mill grinds to fine grain for 2 kW");
        // 钢球的钩子：没有球就磨不了。
        DressingMachineBlockEntity.setGrindingMedia((machine, simulate) -> false);
        helper.assertTrue(ball.demandWatts() == 0, "Without grinding balls the mill stands still");
        DressingMachineBlockEntity.setGrindingMedia(null);
        helper.assertTrue(ball.demandWatts() == 2000, "Back on its own charge of balls");

        ItemStack plank = new ItemStack(Items.OAK_PLANKS);
        ItemStack troughs = crafted(helper, 3, 2, plank, ItemStack.EMPTY, plank, plank, new ItemStack(Items.STICK), plank);
        helper.assertTrue(troughs.is(DressingModule.SLUICE.get().asItem()) && troughs.getCount() == 2, "Planks and a riffle stick make two troughs");

        // 浮选槽：要药剂，只收细粒。
        BlockPos cellPos = new BlockPos(6, 1, 1);
        DressingMachineBlockEntity cell = place(helper, cellPos, facing(DressingModule.FLOTATION_CELL.get(), Direction.NORTH));
        waterTub(helper, cellPos.above());
        ItemStack porphyry = crushed(mix(CHALCOPYRITE, 1, SILICA, 97), GrainSize.FINE);
        helper.assertTrue(cell.insert(crushed(mix(CHALCOPYRITE, 1, SILICA, 97), GrainSize.MEDIUM)) == 0 && cell.insert(porphyry.copy()) == 1,
                "Only fines float");
        helper.assertTrue(cell.demandWatts() == 0, "No reagent, no flotation");
        use(helper, player, cellPos, new ItemStack(DressingModule.FLOTATION_REAGENT.get()));
        helper.assertTrue(player.getMainHandItem().isEmpty() && cell.reagentDoses() == DressingMachineBlockEntity.REAGENT_DOSES
                && cell.demandWatts() == 800, "One portion of reagent floats eight portions of ore");
        DressingMachineBlockEntity.Products floated = cell.process(porphyry);
        helper.assertTrue(near(amount(floated.primary(), CHALCOPYRITE), 0.92, 1e-3) && near(amount(floated.primary(), SILICA), 97 * 0.06, 2e-3)
                && near(amount(floated.secondary(), CHALCOPYRITE), 0.08, 1e-3), "Flotation keeps 92% of the sulfide and 6% of the rest");
        helper.succeed();
    }

    @GameTest(template = "empty", skyAccess = true)
    public static void roastHeapBurnsInTheOpenAndReleasesSulfurDioxide(GameTestHelper helper) {
        FakePlayer player = player(helper);
        BlockPos pos = new BlockPos(3, 1, 3);
        helper.setBlock(pos, DressingModule.ROAST_HEAP.get());
        RoastHeapBlockEntity heap = (RoastHeapBlockEntity) helper.getBlockEntity(pos);
        ItemStack ore = crushed(mix(CHALCOPYRITE, 6, SILICA, 14), GrainSize.MEDIUM);
        ore.setCount(5);
        for (int i = 0; i < 5; i++) use(helper, player, pos, player.getMainHandItem().isEmpty() ? ore : player.getMainHandItem());
        helper.assertTrue(heap.oreCount() == 5 && player.getMainHandItem().isEmpty(), "Ore goes onto the heap one portion a click");
        use(helper, player, pos, new ItemStack(Items.TORCH));
        helper.assertTrue(!heap.isLit(), "No firewood, no fire");
        use(helper, player, pos, new ItemStack(TRTRItems.FIREWOOD.get()));
        use(helper, player, pos, new ItemStack(Items.TORCH));
        helper.assertTrue(!heap.isLit() && heap.firewood() == 1, "Five portions want two firewood");
        use(helper, player, pos, new ItemStack(TRTRItems.FIREWOOD.get()));
        helper.setBlock(pos.above(), Blocks.STONE);
        use(helper, player, pos, new ItemStack(Items.TORCH));
        helper.assertTrue(!heap.isLit(), "A roast heap must stand under the open sky");
        helper.setBlock(pos.above(), Blocks.AIR);
        use(helper, player, pos, new ItemStack(Items.TORCH));
        helper.assertBlockProperty(pos, RoastHeapBlock.LIT, true);
        int seconds = Roasting.heapSeconds(GrainSize.MEDIUM);
        helper.assertTrue(heap.secondsLeft() == seconds && seconds == 400, "Medium grain burns for 400 seconds");
        use(helper, player, pos, ItemStack.EMPTY);
        helper.assertTrue(heap.oreCount() == 5 && !heap.addOre(ore.copyWithCount(1)), "A burning heap is left alone");

        double before = Emissions.total(TRTRSubstances.SULFUR_DIOXIDE.id());
        double[] seen = {0};
        Emissions.setSink((level, at, substance, mol) -> {
            if (at.equals(helper.absolutePos(pos)) && substance.equals("sulfur_dioxide")) seen[0] += mol;
        });
        for (int i = 0; i < seconds - 1; i++) heap.stepSecond();
        helper.assertTrue(heap.isLit() && amount(heap.ore(), CHALCOPYRITE) == 30, "Still burning: the ore is not done yet");
        heap.stepSecond();
        Emissions.setSink(null);
        helper.assertBlockProperty(pos, RoastHeapBlock.LIT, false);
        double expected = 5 * 12 * Roasting.HEAP_COMPLETENESS;
        helper.assertTrue(near(seen[0], expected, 1e-6) && Emissions.total("sulfur_dioxide") - before >= expected - 1e-6,
                "The heap gives off 2 SO2 per chalcopyrite roasted, got " + seen[0]);
        helper.assertTrue(near(amount(heap.ore(), TRTRSubstances.COPPER_OXIDE), 30 * 0.85, 0.01)
                && near(amount(heap.ore(), CHALCOPYRITE), 30 * 0.15, 0.01) && near(amount(heap.ore(), SILICA), 70, 0.01),
                "85% roasted through, the crust stays raw, the gangue is untouched");
        use(helper, player, pos, ItemStack.EMPTY);
        List<ItemStack> roasted = held(player, TRTRItems.CRUSHED_ORE.get());
        helper.assertTrue(heap.ore().isEmpty() && roasted.stream().mapToInt(ItemStack::getCount).sum() == 5
                && roasted.stream().allMatch(stack -> Grains.of(stack) == GrainSize.MEDIUM), "Five portions in, five roasted portions out");
        helper.succeed();
    }
}
