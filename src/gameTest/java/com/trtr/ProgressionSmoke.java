package com.trtr;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;

import com.trtr.block.BellowsBlock;
import com.trtr.block.CharcoalHeapBlock;
import com.trtr.block.CrucibleFurnaceBlock;
import com.trtr.block.FirewoodStackBlock;
import com.trtr.block.KilnBlock;
import com.trtr.block.entity.CrucibleFurnaceBlockEntity;
import com.trtr.block.entity.KilnBlockEntity;
import com.trtr.bloomery.BloomeryBlockEntity;
import com.trtr.bloomery.BloomeryModule;
import com.trtr.bloomery.FurnaceDoorBlock;
import com.trtr.bloomery.TuyereBlock;
import com.trtr.bronze.BronzeModule;
import com.trtr.check.Pacing;
import com.trtr.chem.BronzeSubstances;
import com.trtr.chem.CopperAlloy;
import com.trtr.chem.ElectricSubstances;
import com.trtr.chem.FluidSubstances;
import com.trtr.chem.Heat;
import com.trtr.chem.IronworksChemistry;
import com.trtr.chem.Solution;
import com.trtr.chem.SynthesisSubstances;
import com.trtr.chem.IronProperties;
import com.trtr.chem.Element;
import com.trtr.chem.MaterialProperties;
import com.trtr.chem.Mixture;
import com.trtr.chem.TRTRSubstances;
import com.trtr.civ.CivTriggers;
import com.trtr.civ.Civilization;
import com.trtr.component.Composition;
import com.trtr.component.Compositions;
import com.trtr.crafting.KnappingMenu;
import com.trtr.crafting.KnappingPattern;
import com.trtr.electric.CellBlockEntity;
import com.trtr.electric.ConductorBlockEntity;
import com.trtr.electric.ConductorRecipe;
import com.trtr.electric.DynamoBlockEntity;
import com.trtr.electric.ElectricEndpoint;
import com.trtr.electric.ElectricModule;
import com.trtr.electric.ElectricNetwork;
import com.trtr.environment.Pollution;
import com.trtr.fluid.Atmosphere;
import com.trtr.fluid.FluidItems;
import com.trtr.fluid.FluidModule;
import com.trtr.fluid.GasHolderBlockEntity;
import com.trtr.fluid.VesselBlockEntity;
import com.trtr.fluid.VesselKind;
import com.trtr.forge.CarburisingBoxItem;
import com.trtr.forge.ForgeAnvilBlockEntity;
import com.trtr.forge.ForgeHearthBlock;
import com.trtr.forge.ForgeHearthBlockEntity;
import com.trtr.forge.ForgeModule;
import com.trtr.forge.TongsItem;
import com.trtr.forge.ToolKind;
import com.trtr.forge.Workpieces;
import com.trtr.geology.GeoOres;
import com.trtr.integration.ProgressLinks;
import com.trtr.ironworks.BlastFurnaceBlockEntity;
import com.trtr.ironworks.CokeOvenBlockEntity;
import com.trtr.ironworks.ConverterBlockEntity;
import com.trtr.ironworks.FurnacePartBlock;
import com.trtr.ironworks.IronworksModule;
import com.trtr.ironworks.MachineToolBlockEntity;
import com.trtr.ironworks.PistonBlowerBlockEntity;
import com.trtr.lime.FurnaceCoreBlock;
import com.trtr.lime.KilnHearthBlockEntity;
import com.trtr.lime.LimeModule;
import com.trtr.lime.SlakingPitBlockEntity;
import com.trtr.multiblock.MasonryTags;
import com.trtr.network.ElectricSettlement;
import com.trtr.network.PowerSettlement;
import com.trtr.power.MachineBlock;
import com.trtr.power.MechanicalBlockEntity;
import com.trtr.power.MechanicalNetwork;
import com.trtr.power.PowerModule;
import com.trtr.power.ShaftBlock;
import com.trtr.power.SourceBlockEntity;
import com.trtr.power.WheelBlock;
import com.trtr.process.Bayer;
import com.trtr.process.BlastFurnaceRules;
import com.trtr.process.BloomeryRules;
import com.trtr.process.CharcoalHeap;
import com.trtr.process.CivLedger;
import com.trtr.process.Coking;
import com.trtr.process.Electrolysis;
import com.trtr.process.ForgeHeat;
import com.trtr.process.LimeRules;
import com.trtr.process.MachineTools;
import com.trtr.civ.Milestone;
import com.trtr.process.OreDressing;
import com.trtr.process.Ores;
import com.trtr.process.Steelmaking;
import com.trtr.process.geo.OreType;
import com.trtr.synthesis.DigesterBlockEntity;
import com.trtr.synthesis.RotaryKilnBlockEntity;
import com.trtr.synthesis.SynthesisModule;
import net.minecraft.commands.arguments.EntityAnchorArgument;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CampfireBlock;
import net.minecraft.world.level.block.LayeredCauldronBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * The main line from flint to aluminium, walked in one go with the real blocks and the modules' own interfaces
 * (IntegrationGameTests.theMainLineRunsFromFlintToAluminium). At each hand-over the stack one module produced is the
 * stack the next one is given. Everything is advanced synchronously: furnaces by stepSecond, mechanical loads by
 * their settlement, cells by electrolyse. Each stage builds on the cleared template and is torn down before the next.
 *
 * Inputs that come from nature or from a side branch (flint, fibre, logs, clay, sand, ore, limestone, coal, water, the
 * bellows, firebrick, spiegeleisen, blue vitriol, lye, cryolite) are made by hand, and one cord or stick stands for the
 * several a player would cut. Devices are placed as blocks once their recipe has been shown to take the parts. Where a
 * step falls back from the real device to a block entity's own method the comment says so and why.
 */
final class ProgressionSmoke {
    private static final Logger LOG = LoggerFactory.getLogger("ProgressionSmoke");

    private final GameTestHelper helper;
    private final ServerLevel level;
    private final FakePlayer player;
    /** Charcoal that really came out of a charcoal heap; every fire of the line burns from this pile. */
    private final Deque<ItemStack> charcoalPile = new ArrayDeque<>();
    private int heapsBurnt;
    private ItemStack torch = ItemStack.EMPTY;
    // What one stage hands to the next.
    private ItemStack rope = ItemStack.EMPTY;
    private ItemStack bricks = ItemStack.EMPTY;
    private ItemStack roastedOre = ItemStack.EMPTY;
    private final List<ItemStack> copperIngots = new ArrayList<>();
    private final List<ItemStack> anodeCopper = new ArrayList<>();
    private ItemStack quicklime = ItemStack.EMPTY;
    private ItemStack mortar = ItemStack.EMPTY;
    private ItemStack bloom = ItemStack.EMPTY;
    private ItemStack steelCutter = ItemStack.EMPTY;
    private int coke;
    private ItemStack pitch = ItemStack.EMPTY;
    private final List<ItemStack> steelBars = new ArrayList<>();
    private ItemStack bearing = ItemStack.EMPTY;

    private ProgressionSmoke(GameTestHelper helper) {
        this.helper = helper;
        this.level = helper.getLevel();
        this.player = IntegrationGameTests.player(helper);
    }

    static void run(GameTestHelper helper) {
        var server = helper.getLevel().getServer();
        ProgressionSmoke smoke = new ProgressionSmoke(helper);
        int savedWorld = Civilization.level(server, CivLedger.SERVER);
        String scope = Civilization.scopeOf(smoke.player);
        int savedScope = Civilization.level(server, scope);
        try {
            smoke.wipe();
            smoke.walk();
        } finally {
            Pacing.write(net.neoforged.fml.loading.FMLPaths.GAMEDIR.get());
            smoke.wipe();
            // Furnaces without chimneys and coke ovens without gas mains smoke into the open air: the pollution is recorded
            // on the chunks under the test ground and gas may sit in what was an enclosed space. Leave both clean.
            Atmosphere.clear(helper.getLevel());
            for (int x = 0; x <= 8; x += 8) {
                for (int z = 0; z <= 8; z += 8) Pollution.clear(helper.getLevel(), new ChunkPos(helper.absolutePos(new BlockPos(x, 1, z))));
            }
            Civilization.set(server, scope, savedScope);
            Civilization.set(server, CivLedger.SERVER, savedWorld);
        }
        helper.succeed();
    }

    private void walk() {
        Pacing.stage("1 flint, fire, charcoal, pottery, copper, bronze"); // the early-game ledger
        stoneAge();
        wipe();
        Pacing.stage("2 lime, slaking, mortar");
        lime();
        wipe();
        Pacing.stage("3 the bloomery");
        bloomery();
        Pacing.stage("4 forging, carburising, quenching");
        forge();
        Pacing.close(); // the waits of the later stages are not written down, so their sums would mean nothing
        wipe();
        coke();
        wipe();
        blastFurnaceAndConverter();
        wipe();
        machineTools();
        wipe();
        dynamoAndCopper();
        wipe();
        aluminium();
        LOG.info("Flint to aluminium on {} charcoal heaps and {} coke left over", heapsBurnt, coke);
    }

    // ---- helpers

    private void check(boolean condition, String message) {
        helper.assertTrue(condition, message);
    }

    private BlockHitResult hit(BlockPos relative, Direction face) {
        BlockPos pos = helper.absolutePos(relative);
        return new BlockHitResult(Vec3.atCenterOf(pos), face, pos, false);
    }

    /** Use the given stack (or an empty hand) on a face of a block, as a right click does. Returns what is left in the hand. */
    private ItemStack use(BlockPos relative, ItemStack held, Direction face) {
        Pacing.act();
        Item was = held.getItem();
        int had = held.getCount();
        player.setItemInHand(InteractionHand.MAIN_HAND, held);
        BlockState state = helper.getBlockState(relative);
        BlockHitResult hit = hit(relative, face);
        var result = state.useItemOn(held, level, player, InteractionHand.MAIN_HAND, hit);
        if (result == net.minecraft.world.ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION
                && state.useWithoutItem(level, player, hit) == net.minecraft.world.InteractionResult.PASS && !held.isEmpty()) {
            held.useOn(new UseOnContext(player, InteractionHand.MAIN_HAND, hit));
        }
        if (!held.isEmpty()) player.getCooldowns().removeCooldown(held.getItem());
        ItemStack left = player.getMainHandItem();
        Pacing.gather(was, had - (left.is(was) ? left.getCount() : 0));
        player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
        return left;
    }

    private ItemStack use(BlockPos relative, ItemStack held) {
        return use(relative, held, Direction.NORTH);
    }

    /** Empty-handed and sneaking: a slot of the pottery kiln comes out without opening its screen. */
    private void unload(BlockPos kiln) {
        player.setShiftKeyDown(true);
        use(kiln, ItemStack.EMPTY);
        player.setShiftKeyDown(false);
    }

    /** A right click that goes through the event bus first (knife on a log, stick on a campfire, hammer blows while sneaking). */
    private boolean click(BlockPos relative, ItemStack held, Direction face) {
        Pacing.act();
        player.setItemInHand(InteractionHand.MAIN_HAND, held);
        var event = new PlayerInteractEvent.RightClickBlock(player, InteractionHand.MAIN_HAND, helper.absolutePos(relative), hit(relative, face));
        NeoForge.EVENT_BUS.post(event);
        if (!held.isEmpty()) player.getCooldowns().removeCooldown(held.getItem());
        player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
        return event.isCanceled();
    }

    /** Takes the first stack of an item out of the player's inventory. */
    private ItemStack take(Item item) {
        for (int slot = 0; slot < player.getInventory().getContainerSize(); slot++) {
            if (player.getInventory().getItem(slot).is(item)) return player.getInventory().removeItemNoUpdate(slot);
        }
        return ItemStack.EMPTY;
    }

    private ItemStack need(Item item, String what) {
        ItemStack taken = take(item);
        check(!taken.isEmpty(), what);
        return taken;
    }

    private AABB box() {
        return AABB.encapsulatingFullBlocks(helper.absolutePos(new BlockPos(-1, -1, -1)), helper.absolutePos(new BlockPos(9, 16, 9)));
    }

    /** Picks up every dropped stack of an item lying in the test ground. */
    private List<ItemStack> pickUp(Item item) {
        List<ItemStack> stacks = new ArrayList<>();
        for (ItemEntity entity : level.getEntitiesOfClass(ItemEntity.class, box())) {
            if (entity.isAlive() && entity.getItem().is(item)) {
                stacks.add(entity.getItem().copy());
                entity.discard();
            }
        }
        return stacks;
    }

    /** Tears down everything built so far: blocks to air, dropped items gone. What is carried on stays in the test's hands. */
    private void wipe() {
        for (BlockPos pos : BlockPos.betweenClosed(new BlockPos(0, 0, 0), new BlockPos(8, 15, 8))) {
            if (!helper.getBlockState(pos).isAir()) helper.setBlock(pos, Blocks.AIR);
        }
        for (ItemEntity entity : level.getEntitiesOfClass(ItemEntity.class, box())) entity.discard();
        player.getInventory().clearContent();
    }

    private ItemStack craft(String what, int width, int height, ItemStack... grid) {
        Pacing.act(); // one crafting action, and what nature had to give for it
        List<ItemStack> slots = new ArrayList<>();
        for (ItemStack stack : grid) {
            slots.add(stack == null ? ItemStack.EMPTY : stack.copyWithCount(1));
            if (stack != null) Pacing.gather(stack.getItem(), 1);
        }
        while (slots.size() < width * height) slots.add(ItemStack.EMPTY);
        return dried(IntegrationGameTests.crafted(helper, CraftingInput.of(width, height, slots), what));
    }

    /** Damp clay and green sand stand on the shelf until they are dry; the walk does not wait for them. */
    private static ItemStack dried(ItemStack made) {
        made.remove(com.trtr.clay.ClayModule.DRYING.get());
        return made;
    }

    private static ItemStack of(Item item) {
        return new ItemStack(item);
    }

    /** n of the kiln's bricks. */
    private ItemStack brick(int count) {
        check(bricks.getCount() >= count, "Enough kiln bricks left for " + count + ": " + bricks);
        return bricks.split(count);
    }

    /** Burns the given number of seconds in a pottery kiln, feeding it charcoal from the pile whenever the hearth is empty. */
    private void fire(BlockPos kilnPos, KilnBlockEntity kiln, int seconds) {
        Pacing.seconds(seconds);
        for (int second = 0; second < seconds; second++) {
            if (kiln.fuelCount() == 0) check(use(kilnPos, charcoal()).isEmpty(), "The kiln takes the heap's charcoal as fuel");
            if (!kiln.isLit()) {
                use(kilnPos, torch);
                helper.assertBlockProperty(kilnPos, KilnBlock.LIT, true);
            }
            kiln.stepSecond();
        }
    }

    // ---- stage 1: flint, fire, charcoal, the pottery kiln, copper, bronze

    private static final BlockPos CAMPFIRE = new BlockPos(1, 1, 1);
    private static final BlockPos LOG_POS = new BlockPos(1, 1, 6);
    /** The charcoal burner's corner: no stage builds on this cell or the six round it. */
    private static final BlockPos HEAP = new BlockPos(7, 2, 7);
    private static final BlockPos KILN = new BlockPos(4, 1, 1);
    private static final BlockPos CRUCIBLE = new BlockPos(4, 1, 4);

    /** One flint knapped to a blade in the knapping menu. */
    private ItemStack knapBlade() {
        player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(TRTRItems.FLINT.get()));
        KnappingMenu menu = new KnappingMenu(1, player.getInventory(), InteractionHand.MAIN_HAND);
        for (int pass = 0; pass < 25 && menu.hasMaterial(); pass++) {
            for (int cell = 0; cell < 25; cell++) {
                if ((KnappingPattern.BLADE & (1 << cell)) == 0) {
                    menu.act(player, new com.trtr.scene.ScenePayloads.Act(menu.containerId, KnappingMenu.STONE, 0, false, cell, new byte[0]));
                    Pacing.act(); // one blow of the hammerstone
                }
            }
        }
        Pacing.gather(TRTRItems.FLINT.get(), 1);
        menu.removed(player);
        player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
        return need(TRTRItems.FLINT_BLADE.get(), "A flint knaps to a blade");
    }

    /** A covered firewood stack lit with the torch and burnt out; the charcoal is dug out and joins the pile. */
    private void burnHeap() {
        for (Direction side : Direction.values()) check(helper.getBlockState(HEAP.relative(side)).isAir(), "The charcoal burner's corner is free");
        helper.setBlock(HEAP, TRTRBlocks.FIREWOOD_STACK.get());
        use(HEAP, torch, Direction.UP);
        helper.assertBlockProperty(HEAP, FirewoodStackBlock.LIT, true);
        for (Direction side : Direction.values()) helper.setBlock(HEAP.relative(side), Blocks.DIRT);
        BlockPos pos = helper.absolutePos(HEAP);
        for (int step = 0; step < CharcoalHeap.STEPS; step++) helper.getBlockState(HEAP).tick(level, pos, level.random);
        BlockState done = helper.getBlockState(HEAP);
        check(done.is(TRTRBlocks.CHARCOAL_HEAP.get()) && done.getValue(CharcoalHeapBlock.COUNT) == 3 && done.getValue(com.trtr.block.Looks.HOT),
                "A sealed heap burns to three charcoal, still hot: " + done);
        helper.setBlock(HEAP.above(), Blocks.AIR);
        player.gameMode.destroyBlock(pos);
        int got = 0;
        for (ItemStack stack : pickUp(Items.CHARCOAL)) {
            for (int i = 0; i < stack.getCount(); i++) charcoalPile.add(stack.copyWithCount(1));
            got += stack.getCount();
        }
        check(got == 3, "Three pieces of charcoal dug out of the heap, got " + got);
        for (Direction side : Direction.values()) helper.setBlock(HEAP.relative(side), Blocks.AIR);
        heapsBurnt++;
        // one log peeled and split into the stack, the heap's own wait, six blocks of earth heaped over it
        // and taken off again, and digging the charcoal out.
        Pacing.gather(Items.OAK_LOG, 1);
        Pacing.seconds(CharcoalHeap.STEPS * CharcoalHeap.STEP_TICKS / 20);
        Pacing.act(16);
        Pacing.heap();
    }

    /** One piece of charcoal from the pile; another heap is burnt when it runs out. */
    private ItemStack charcoal() {
        if (charcoalPile.isEmpty()) burnHeap();
        Pacing.fuel(1);
        return charcoalPile.poll();
    }

    private void stoneAge() {
        // ---- flint: three blades, cord from fibre; knife and axe
        Item fibre = TRTRItems.PLANT_FIBER.get();
        rope = craft("rope", 2, 2, of(fibre), of(fibre), of(fibre), null);
        check(rope.is(TRTRItems.ROPE.get()), "Fibre twists into cord");
        ItemStack knife = craft("flint knife", 2, 2, knapBlade(), null, rope, of(Items.STICK));
        ItemStack axe = craft("flint axe", 2, 2, knapBlade(), knapBlade(), rope, of(Items.STICK));
        check(knife.is(TRTRItems.FLINT_KNIFE.get()) && TRTRItems.isKnife(knife) && axe.is(TRTRItems.FLINT_AXE.get()), "Blades make the knife and the axe");

        // The knife peels a log into sticks, the axe splits the peeled log into firewood, four firewood make a stack.
        helper.setBlock(LOG_POS, Blocks.OAK_LOG);
        check(click(LOG_POS, knife, Direction.NORTH), "The flint knife peels the log");
        ItemStack sticks = need(Items.STICK, "Peeling gives sticks");
        check(sticks.getCount() == 2, "Two sticks from a log");
        player.setShiftKeyDown(true);
        check(click(LOG_POS, axe, Direction.UP), "The flint axe splits the peeled log while sneaking");
        player.setShiftKeyDown(false);
        List<ItemStack> green = pickUp(com.trtr.heat.HeatModule.GREEN_FIREWOOD.get());
        check(green.size() == 1 && green.getFirst().getCount() == 4, "Four pieces of green firewood: " + green);
        ItemStack sap = green.getFirst();
        check(craft("green stack", 2, 2, sap, sap, sap, sap).is(com.trtr.heat.HeatModule.GREEN_STACK.get().asItem()), "Green wood is stacked to dry");
        helper.setBlock(LOG_POS, com.trtr.heat.HeatModule.GREEN_STACK.get());
        // Fallback (block entity method): a synchronous test cannot wait for the wind; he does something else that day.
        for (int minute = 0; minute < 200 && helper.getBlockEntity(LOG_POS) instanceof com.trtr.heat.GreenStackBlockEntity drying; minute++) drying.air(60);
        helper.assertBlockPresent(TRTRBlocks.FIREWOOD_STACK.get(), LOG_POS);
        player.gameMode.destroyBlock(helper.absolutePos(LOG_POS));
        List<ItemStack> firewood = pickUp(TRTRItems.FIREWOOD.get());
        check(firewood.size() == 1 && firewood.getFirst().getCount() == 4, "Dry, it comes apart into four pieces of firewood: " + firewood);
        ItemStack wood = firewood.getFirst();
        ItemStack stack = craft("firewood stack", 2, 2, wood, wood, wood, wood);
        check(stack.getItem() == TRTRBlocks.FIREWOOD_STACK.get().asItem(), "Four firewood make the stack that the heap is built of");

        // ---- fire: the drill (peeled sticks and cord) on a campfire, then a stick lit at it is the torch
        ItemStack drill = craft("fire drill", 2, 2, sticks, rope, sticks, null);
        check(drill.is(TRTRItems.FIRE_DRILL.get()), "Sticks and cord make the fire drill");
        ItemStack tinder = craft("tinder", 2, 2, of(fibre), of(fibre), null, null);
        ItemStack campfire = craft("campfire", 2, 2, of(Items.OAK_LOG), tinder, of(Items.OAK_LOG), of(Items.OAK_LOG));
        check(campfire.is(Items.CAMPFIRE), "Logs and tinder lay a campfire");
        helper.setBlock(CAMPFIRE, Blocks.CAMPFIRE.defaultBlockState().setValue(CampfireBlock.LIT, false));
        helper.setBlock(CAMPFIRE.above(2), Blocks.STONE);
        // The drill is held down for four seconds; FakePlayer does not tick, so a mock player does the drilling.
        Player driller = helper.makeMockPlayer(GameType.SURVIVAL);
        Vec3 stand = Vec3.atBottomCenterOf(helper.absolutePos(CAMPFIRE.offset(0, 0, 2)));
        driller.setPos(stand.x, stand.y, stand.z);
        driller.setNoGravity(true);
        driller.lookAt(EntityAnchorArgument.Anchor.EYES, Vec3.atCenterOf(helper.absolutePos(CAMPFIRE)).add(0, -0.25, 0));
        driller.setItemInHand(InteractionHand.MAIN_HAND, drill);
        driller.setItemInHand(InteractionHand.OFF_HAND, tinder);
        check(drill.getItem().useOn(new UseOnContext(driller, InteractionHand.MAIN_HAND, hit(CAMPFIRE, Direction.UP))).consumesAction(), "Drilling starts");
        for (int tick = 0; tick < 100 && !helper.getBlockState(CAMPFIRE).getValue(CampfireBlock.LIT); tick++) driller.tick();
        helper.assertBlockProperty(CAMPFIRE, CampfireBlock.LIT, true);
        check(driller.getOffhandItem().isEmpty() && drill.getDamageValue() == 1, "The tinder is burnt and the drill worn once");
        check(click(CAMPFIRE, new ItemStack(Items.STICK), Direction.UP), "A stick takes fire at the campfire");
        torch = need(Items.TORCH, "The torch");

        // ---- charcoal: the stack, lit with that torch and covered, burns to charcoal
        burnHeap();

        // ---- pottery kiln, fired with the heap's charcoal: bricks and the crucible first
        Item clay = TRTRItems.TEMPERED_CLAY.get();
        check(craft("tempered clay", 2, 2, of(Items.CLAY_BALL), of(Items.CLAY_BALL), of(Items.CLAY_BALL), of(Items.SAND)).is(clay), "Clay tempered with sand");
        check(craft("kiln", 2, 2, of(TRTRItems.LOOSE_STONE.get()), of(TRTRItems.LOOSE_STONE.get()), of(clay), of(clay)).is(TRTRItems.KILN.get()), "The kiln");
        ItemStack rawCrucible = craft("crucible blank", 2, 2, of(clay), of(clay), of(clay), of(clay));
        helper.setBlock(KILN, TRTRBlocks.KILN.get());
        KilnBlockEntity kiln = helper.getBlockEntity(KILN);
        check(use(KILN, new ItemStack(Items.CLAY_BALL, 16)).isEmpty() && use(KILN, rawCrucible).isEmpty(), "Clay and the crucible blank go into the kiln");
        fire(KILN, kiln, 450);
        while (kiln.temperature() > KilnBlockEntity.FINE_CLAY_SHOCK_K) { kiln.stepSecond(); Pacing.seconds(1); } // fine clay cracks if pulled out glowing
        for (int i = 0; i < 4; i++) unload(KILN);
        bricks = need(Items.BRICK, "Bricks out of the kiln");
        ItemStack crucible = need(TRTRItems.CRUCIBLE.get(), "The fired crucible");
        check(bricks.getCount() == 16 && kiln.isEmpty(), "Sixteen bricks: " + bricks);
        check(CivTriggers.proves(crucible) == Milestone.FIRED_POTTERY, "Fired ware proves the pottery milestone");

        // Moulds: blanks pressed with a brick (ingot), the flint knife and the flint axe, then fired.
        ItemStack blanks = ItemStack.EMPTY;
        while (blanks.getCount() < 4) {
            ItemStack more = craft("mould blank", 2, 2, of(clay), of(clay), null, null);
            check(more.is(TRTRItems.MOLD_BLANK.get()), "Mould blank");
            blanks = blanks.isEmpty() ? more : blanks.copyWithCount(blanks.getCount() + more.getCount());
        }
        for (ItemStack pattern : List.of(bricks.copyWithCount(1), bricks.copyWithCount(1), knife, axe)) {
            player.setItemInHand(InteractionHand.MAIN_HAND, blanks);
            player.setItemInHand(InteractionHand.OFF_HAND, pattern);
            blanks.use(level, player, InteractionHand.MAIN_HAND);
        }
        player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
        player.setItemInHand(InteractionHand.OFF_HAND, ItemStack.EMPTY);
        ItemStack rawIngot = dried(need(TRTRItems.CastShape.INGOT.rawMold(), "A brick presses the ingot mould"));
        ItemStack rawKnife = dried(need(TRTRItems.CastShape.KNIFE.rawMold(), "The flint knife presses the knife mould"));
        ItemStack rawAxe = dried(need(TRTRItems.CastShape.AXE.rawMold(), "The flint axe presses the axe mould"));
        check(rawIngot.getCount() == 2, "Two ingot moulds");
        check(use(KILN, rawIngot).isEmpty() && use(KILN, rawKnife).isEmpty() && use(KILN, rawAxe).isEmpty(), "The raw moulds go into the kiln");
        // The same kiln roasts the iron ore the bloomery will want: rich hematite as geology drops it, lump for lump.
        ItemStack lumps = GeoOres.drop(OreType.HEMATITE, Ores.Grade.RICH).copyWithCount(3);
        check(lumps.is(Items.RAW_IRON) && use(KILN, lumps).isEmpty(), "Lump iron ore goes into the kiln");
        fire(KILN, kiln, 300);
        for (int i = 0; i < 4; i++) unload(KILN);
        ItemStack roastedLumps = need(BloomeryModule.ROASTED_IRON_ORE.get(), "The kiln roasts the ore");
        check(roastedLumps.getCount() == 3, "Three roasted lumps: " + roastedLumps);
        ItemStack pieces = craft("breaking roasted ore", 2, 2, roastedLumps);
        check(pieces.is(BloomeryModule.ROASTED_IRON_ORE.get()) && pieces.getCount() == 8, "A roasted lump breaks into eight furnace-sized pieces: " + pieces);
        roastedOre = pieces.copyWithCount(24);
        List<ItemStack> ingotMoulds = new ArrayList<>();
        for (ItemStack mould = take(TRTRItems.CastShape.INGOT.mold()); !mould.isEmpty(); mould = take(TRTRItems.CastShape.INGOT.mold())) ingotMoulds.add(mould);
        ItemStack knifeMould = need(TRTRItems.CastShape.KNIFE.mold(), "The fired knife mould");
        ItemStack axeMould = need(TRTRItems.CastShape.AXE.mold(), "The fired axe mould");
        check(ingotMoulds.size() == 2 && kiln.isEmpty(), "Two fired ingot moulds: " + ingotMoulds);

        // ---- copper: the crucible furnace is built from the kiln's bricks and crucible; the kiln's moulds cast its melt
        ItemStack furnaceBricks = brick(3);
        ItemStack furnaceItem = craft("crucible furnace", 2, 2, furnaceBricks, furnaceBricks, crucible, furnaceBricks);
        check(furnaceItem.is(TRTRItems.CRUCIBLE_FURNACE.get()), "Kiln bricks and the kiln's crucible make the crucible furnace");
        helper.setBlock(CRUCIBLE, TRTRBlocks.CRUCIBLE_FURNACE.get());
        helper.setBlock(CRUCIBLE.south(), TRTRBlocks.BELLOWS.get().defaultBlockState().setValue(BellowsBlock.FACING, Direction.NORTH));
        CrucibleFurnaceBlockEntity furnace = helper.getBlockEntity(CRUCIBLE);
        for (int i = 0; i < 4; i++) check(use(CRUCIBLE, charcoal(), Direction.EAST).isEmpty(), "Charcoal through the side is the furnace's fuel");
        use(CRUCIBLE, ItemStack.EMPTY, Direction.UP);
        helper.assertBlockProperty(CRUCIBLE, CrucibleFurnaceBlock.OPEN, true);
        // Ore from nature: rich malachite, crushed and washed (the dressing by hand is M2's own test).
        ItemStack concentrate = Compositions.with(TRTRItems.ORE_CONCENTRATE.get(), OreDressing.wash(Ores.malachite(Ores.Grade.RICH)));
        for (int i = 0; i < 10; i++) check(use(CRUCIBLE, concentrate.copy(), Direction.UP).isEmpty(), "Concentrate " + i + " is charged");
        for (int i = 0; i < 7; i++) check(use(CRUCIBLE, charcoal(), Direction.UP).isEmpty(), "Charcoal through the mouth is the reductant");
        use(CRUCIBLE, ItemStack.EMPTY, Direction.UP);
        use(CRUCIBLE, torch, Direction.EAST);
        helper.assertBlockProperty(CRUCIBLE, CrucibleFurnaceBlock.LIT, true);
        Pacing.seconds(120);
        for (int second = 0; second < 120; second++) {
            stoke(furnace);
            furnace.stepSecond();
        }
        blow(furnace, 90);
        check(furnace.crucible().molten(furnace.temperature()), "The blast melts the copper, at " + furnace.temperature());
        use(CRUCIBLE, ItemStack.EMPTY, Direction.UP);
        use(CRUCIBLE, knifeMould, Direction.UP);
        ItemStack copperHead = need(TRTRItems.CastShape.KNIFE.head(), "The knife mould casts a copper knife head");
        check(CivTriggers.proves(copperHead) == Milestone.COPPER_TOOL, "A cast copper head proves the copper milestone");
        // Seven pieces of charcoal over-reduce: the first ingots are iron-bearing crude copper, kept for the refining cell.
        for (int i = 0; i < 2; i++) {
            use(CRUCIBLE, ingotMoulds.getFirst(), Direction.UP);
            ItemStack crude = take(TRTRItems.CRUDE_COPPER.get());
            anodeCopper.add(crude.isEmpty() ? need(Items.COPPER_INGOT, "An ingot for the anode") : crude);
        }
        check(anodeCopper.getFirst().is(TRTRItems.CRUDE_COPPER.get()), "Over-reduced melt casts crude copper: " + anodeCopper);
        // With the lid open the air takes the iron out; then the same melt casts clean ingots.
        // Down to a hundredth of iron: ingot grade still holds two, and wound with that a dynamo would hardly give a spark.
        for (int second = 0; second < 200 && furnace.crucible().metal().weightPercent(Element.FE) > 1; second++) blow(furnace, 1);
        check(CopperAlloy.isIngotGrade(furnace.crucible().metal()), "Blown clean: " + furnace.crucible().metal().asMap());
        for (int i = 0; i < 9; i++) {
            ItemStack mould = ingotMoulds.get(i < 5 ? 0 : 1);
            if (!furnace.crucible().molten(furnace.temperature())) blow(furnace, 8);
            use(CRUCIBLE, mould, Direction.UP);
            copperIngots.add(need(Items.COPPER_INGOT, "Clean copper ingot " + i));
        }
        check(ingotMoulds.getFirst().getDamageValue() == 7, "Every cast wears the mould once");

        // ---- bronze: placer tin and seven of those ingots on what is left of the melt
        for (int i = 0; i < 4; i++) use(CRUCIBLE, charcoal(), Direction.EAST);
        double copperLeft = furnace.crucible().metal().amountOf(TRTRSubstances.COPPER);
        check(use(CRUCIBLE, of(BronzeModule.TIN_CONCENTRATE.get()), Direction.UP).isEmpty(), "Placer tin is charged");
        for (int i = 0; i < 2; i++) use(CRUCIBLE, charcoal(), Direction.UP);
        for (int i = 0; i < 7; i++) {
            copperLeft += Compositions.of(copperIngots.getLast()).amountOf(TRTRSubstances.COPPER);
            check(use(CRUCIBLE, copperIngots.removeLast(), Direction.UP).isEmpty(), "A cast copper ingot goes back into the crucible");
        }
        check(near(furnace.crucible().contents().amountOf(TRTRSubstances.COPPER), copperLeft, 1e-4)
                && near(furnace.crucible().contents().amountOf(BronzeSubstances.CASSITERITE), 5, 1e-6), "The copper of seven ingots and five mol of cassiterite");
        use(CRUCIBLE, ItemStack.EMPTY, Direction.UP);
        for (int second = 0; second < 240 && (furnace.crucible().contents().contains(BronzeSubstances.CASSITERITE)
                || !furnace.crucible().molten(furnace.temperature())); second += 4) blow(furnace, 4);
        check(near(furnace.crucible().metal().amountOf(TRTRSubstances.TIN), 5, 1e-6) && furnace.crucible().molten(furnace.temperature()),
                "The tin is reduced into the copper: " + furnace.crucible().contents().asMap());
        use(CRUCIBLE, ItemStack.EMPTY, Direction.UP);
        use(CRUCIBLE, axeMould, Direction.UP);
        use(CRUCIBLE, ingotMoulds.get(1), Direction.UP);
        ItemStack bronzeHead = need(TRTRItems.CastShape.AXE.head(), "The axe mould casts a bronze head");
        ItemStack bronzeIngot = need(BronzeModule.BRONZE_INGOT.get(), "The ingot mould casts a bronze ingot");
        double tin = Compositions.of(bronzeHead).weightPercent(Element.SN);
        check(tin > 8 && tin < 13, "About a tenth tin: " + tin);
        check(CivTriggers.proves(bronzeHead) == Milestone.BRONZE && CivTriggers.proves(bronzeIngot) == Milestone.BRONZE, "Bronze proves the bronze milestone");
        check(copperIngots.size() == 2, "Two clean copper ingots are carried on");
    }

    private static boolean near(double actual, double expected, double tolerance) {
        return Math.abs(actual - expected) <= tolerance;
    }

    // ---- stage 2: lime, burnt with the heap's charcoal, slaked and made into mortar

    private static final BlockPos LIME_KILN = new BlockPos(4, 1, 4);
    private static final BlockPos PIT = new BlockPos(1, 1, 1);

    private void lime() {
        helper.setBlock(LIME_KILN, LimeModule.KILN_HEARTH.get());
        for (int y = 1; y <= 3; y++) {
            for (int dx = -1; dx <= 1; dx++) {
                for (int dz = -1; dz <= 1; dz++) {
                    if (dx != 0 || dz != 0) helper.setBlock(LIME_KILN.offset(dx, y, dz), Blocks.BRICKS);
                }
            }
        }
        KilnHearthBlockEntity kiln = helper.getBlockEntity(LIME_KILN);
        check(kiln.scan().valid() && kiln.slots() == 9, "A three-high brick shaft: " + kiln.scan().failure());
        for (int i = 0; i < 6; i++) check(use(LIME_KILN, charcoal()).isEmpty(), "The lime kiln burns the heap's charcoal");
        use(LIME_KILN, torch);
        helper.assertBlockProperty(LIME_KILN, FurnaceCoreBlock.LIT, true);
        // Stone and charcoal go in at the mouth, two pieces of charcoal to a stone, as the column goes down.
        ItemStack stone = new ItemStack(LimeModule.LIMESTONE_ITEM.get(), 12), coal = new ItemStack(Items.CHARCOAL);
        for (int second = 0; second < 3600 && kiln.drawnCount() < 12; second++) {
            if (!stone.isEmpty() && kiln.insertItem(stone.copyWithCount(1), false)) stone.shrink(1);
            else if (kiln.insertItem(coal, true)) kiln.insertItem(charcoal(), false);
            kiln.stepSecond();
            Pacing.seconds(1);
        }
        player.setShiftKeyDown(true); // an empty hand that does not sneak opens the kiln's screen
        for (int i = 0; i < 9 && !kiln.isEmpty(); i++) use(LIME_KILN, ItemStack.EMPTY);
        player.setShiftKeyDown(false);
        quicklime = need(LimeModule.QUICKLIME.get(), "Limestone burns to quicklime");
        check(quicklime.getCount() == 12 && kiln.isEmpty(), "Twelve limestone, twelve quicklime: " + quicklime);

        helper.setBlock(PIT, LimeModule.SLAKING_PIT.get());
        SlakingPitBlockEntity pit = helper.getBlockEntity(PIT);
        for (int i = 0; i < 4; i++) check(com.trtr.fluid.WaterPails.empty(use(PIT, pail())), "Water into the pit");
        for (int i = 0; i < 10; i++) use(PIT, quicklime);
        check(quicklime.getCount() == 2 && pit.putty() == 10, "Ten pieces of the kiln's quicklime slake in the pit: " + pit.putty());
        // Fallback (block entity method): the putty ages five minutes of game time, which a synchronous test cannot wait for,
        // so it is taken with the pit's own take() at the time it would be ready.
        Pacing.seconds((int) (LimeRules.AGEING_TICKS / 20)); // the putty has to age
        ItemStack putty = pit.take(level.getGameTime() + LimeRules.AGEING_TICKS);
        check(putty.is(LimeModule.LIME_PUTTY.get()) && putty.getCount() == 10, "Aged putty: " + putty);
        ItemStack four = craft("lime mortar", 2, 2, putty, of(Items.SAND), of(Items.SAND), of(Items.SAND));
        check(four.is(LimeModule.LIME_MORTAR.get()) && four.getCount() == 4, "Putty and sand make mortar: " + four);
        mortar = four.copyWithCount(4 * putty.getCount());
    }

    // ---- stage 3: the bloomery, laid in that mortar, smelts the kiln's roasted ore with the heap's charcoal

    private static final BlockPos HEARTH = new BlockPos(2, 1, 2);
    private static final BlockPos TAP = HEARTH.north();
    private static final BlockPos TUYERE = HEARTH.south();
    private static final BlockPos DOOR = HEARTH.west();
    private static final BlockPos BELLOWS = TUYERE.south();
    private static final int SHAFT_HEIGHT = 4;

    private void bloomery() {
        // Dry-laid brick first: the furnace refuses to work until the joints are pointed and the mortar has set.
        List<BlockPos> masonry = new ArrayList<>();
        for (int dx = -1; dx <= 1; dx++) {
            for (int dz = -1; dz <= 1; dz++) {
                masonry.add(HEARTH.offset(dx, -1, dz));
                for (int dy = 0; dy < SHAFT_HEIGHT; dy++) {
                    BlockPos pos = HEARTH.offset(dx, dy, dz);
                    if ((dx != 0 || dz != 0) && !pos.equals(TAP) && !pos.equals(TUYERE) && !pos.equals(DOOR)) masonry.add(pos);
                }
            }
        }
        for (BlockPos pos : masonry) helper.setBlock(pos, Blocks.BRICKS);
        // the walk is given its brick; a player fires four clay balls a brick in the pottery kiln.
        Pacing.gather(Items.CLAY_BALL, 4 * masonry.size());
        Pacing.act(masonry.size());
        ItemStack doorBricks = brick(3);
        check(craft("furnace door", 2, 2, doorBricks, doorBricks, doorBricks, mortar).is(BloomeryModule.DOOR_ITEM.get()), "Kiln bricks and lime mortar make the door brick");
        mortar.shrink(1);
        helper.setBlock(TAP, BloomeryModule.TAP_HOLE.get().defaultBlockState().setValue(FurnaceCoreBlock.FACING, Direction.NORTH));
        helper.setBlock(TUYERE, BloomeryModule.TUYERE.get().defaultBlockState().setValue(TuyereBlock.FACING, Direction.SOUTH));
        helper.setBlock(DOOR, BloomeryModule.DOOR.get().defaultBlockState().setValue(FurnaceDoorBlock.FACING, Direction.WEST));
        helper.setBlock(BELLOWS, TRTRBlocks.BELLOWS.get().defaultBlockState().setValue(BellowsBlock.FACING, Direction.NORTH));
        BloomeryBlockEntity furnace = helper.getBlockEntity(TAP);
        check(!furnace.scan().mortared() && !furnace.operable(), "Dry-laid brick is no bloomery");
        check(mortar.getCount() >= masonry.size(), "Enough mortar for " + masonry.size() + " blocks: " + mortar);
        player.setItemInHand(InteractionHand.MAIN_HAND, mortar);
        for (BlockPos pos : masonry) {
            mortar.useOn(new UseOnContext(player, InteractionHand.MAIN_HAND, hit(pos, Direction.NORTH)));
            helper.assertBlockPresent(LimeModule.MORTARED_BRICKS.get(), pos);
        }
        player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
        check(!furnace.scan().mortared() && !furnace.operable(), "Wet mortar does not count yet");
        // One action a joint, then the whole furnace sets together; he may go and do something else meanwhile.
        // Fallback: a synchronous test cannot wait ten minutes, so each joint is asked at the time it would be due.
        Pacing.act(masonry.size());
        Pacing.seconds(LimeRules.MORTAR_CURE_TICKS / 20);
        for (BlockPos pos : masonry) {
            com.trtr.lime.MortarSetting.settle(level, helper.absolutePos(pos), helper.getBlockState(pos),
                    level.getGameTime() + LimeRules.MORTAR_CURE_TICKS);
            helper.assertBlockProperty(pos, MasonryTags.CURED, true);
        }
        var scan = furnace.scan();
        check(scan.valid() && scan.mortared() && scan.height() == SHAFT_HEIGHT && furnace.operable(),
                "Pointed with the lime module's mortar and set, it is a bloomery: " + scan.failure());

        // Flux from the same quicklime; the ore is what the pottery kiln roasted.
        ItemStack flux = craft("lime flux", 2, 2, quicklime);
        check(flux.is(BloomeryModule.LIME_FLUX.get()) && BloomeryModule.chargeKind(flux) == BloomeryRules.Kind.FLUX, "Quicklime crushes to flux the furnace knows");
        check(BloomeryModule.chargeKind(roastedOre) == BloomeryRules.Kind.ORE && BloomeryModule.reducibility(roastedOre) == 1.0, "Kiln-roasted ore is fully reducible charge");
        for (int i = 0; i < 6; i++) check(use(TAP, charcoal()).isEmpty() && furnace.shaft().layerCount() > 0, "Heap charcoal goes in as burden");
        use(TAP, torch);
        helper.assertBlockProperty(TAP, FurnaceCoreBlock.LIT, true);
        for (int second = 0; second < 400 && furnace.temperature() < 1050; second++) {
            furnace.stepSecond();
            Pacing.seconds(1);
        }
        check(furnace.temperature() >= 1050, "Preheated: " + furnace.temperature());
        check(use(TAP, flux.copyWithCount(1)).isEmpty(), "A piece of flux is charged");
        int layers = 0;
        while (roastedOre.getCount() > 0) {
            ItemStack coal = charcoal();
            if (!use(TAP, coal).isEmpty()) {
                charcoalPile.addFirst(coal);
                break;
            }
            int before = roastedOre.getCount();
            use(TAP, roastedOre);
            if (roastedOre.getCount() == before) break;
            layers++;
        }
        check(layers >= 12 && furnace.shaft().layerCount() >= 4 * SHAFT_HEIGHT - 1, "The shaft is charged full, charcoal and ore in turn: " + layers + " rounds, "
                + furnace.shaft().layerCount() + " layers");
        int taps = 0;
        for (int second = 0; second < 600 && furnace.shaft().layerCount() > 0; second++) {
            Pacing.seconds(1);
            if (second % 5 == 0) {
                helper.getBlockState(BELLOWS).useWithoutItem(level, player, hit(BELLOWS, Direction.UP));
                Pacing.act();
            }
            furnace.stepSecond();
            if (furnace.shaft().slagLevel() > 0.7) {
                use(TAP, new ItemStack(Items.STICK));
                taps++;
            }
        }
        use(TAP, new ItemStack(Items.STICK));
        check(furnace.shaft().layerCount() == 0 && furnace.hasBloom() && furnace.shaft().outcome() == BloomeryRules.Outcome.WROUGHT,
                "The burden runs through to a wrought bloom (tapped " + taps + " times): " + furnace.shaft().outcome());
        ItemStack tongs = craft("wooden tongs", 2, 2, of(Items.STICK), null, rope, of(Items.STICK));
        check(tongs.is(ForgeModule.WOODEN_TONGS.get()), "Wooden tongs");
        use(DOOR, tongs);
        helper.assertBlockProperty(DOOR, FurnaceDoorBlock.OPEN, true);
        tongs = use(DOOR, tongs);
        bloom = TongsItem.held(tongs);
        check(bloom.is(ForgeModule.IRON_BLOOM.get()) && !furnace.hasBloom(), "The tongs lift the bloom out through the door");
        check(Civilization.level(player) >= Milestone.WROUGHT_IRON.level(), "The first bloom opens the iron age");
        this.tongs = tongs;
    }

    private ItemStack tongs = ItemStack.EMPTY;

    // ---- stage 4: the forge works the bloom to bar, a bar to a chisel head, and box, fire and water make it steel

    private static final BlockPos ANVIL = new BlockPos(6, 1, 6);
    private static final BlockPos FORGE = new BlockPos(6, 1, 2);
    private static final BlockPos TUB = new BlockPos(6, 1, 4);
    private static final BlockPos STEEL_KILN = new BlockPos(4, 1, 7);

    private void sneakStrike(ItemStack hammer) {
        player.setShiftKeyDown(true);
        click(ANVIL, hammer, Direction.UP);
        player.setShiftKeyDown(false);
    }

    private void forge() {
        check(craft("stone anvil", 2, 2, of(Items.GRANITE), of(Items.GRANITE), null, null).is(ForgeModule.STONE_ANVIL_ITEM.get()), "A granite anvil");
        ItemStack hammer = craft("stone hammer", 2, 2, of(TRTRItems.LOOSE_STONE.get()), null, rope, of(Items.STICK));
        check(hammer.is(TRTRItems.STONE_HAMMER.get()), "A stone hammer");
        helper.setBlock(ANVIL, ForgeModule.STONE_ANVIL.get());
        ForgeAnvilBlockEntity anvil = helper.getBlockEntity(ANVIL);
        long now = level.getGameTime();
        check(Workpieces.zone(bloom, now) == ForgeHeat.Zone.WELD, "The bloom comes out of the bloomery at welding heat");
        double bloomIron = IronProperties.ironMol(Compositions.of(bloom));
        tongs = use(ANVIL, tongs, Direction.UP);
        check(anvil.piece().is(ForgeModule.IRON_BLOOM.get()) && TongsItem.held(tongs).isEmpty(), "The bloomery's bloom lies on the forge's anvil");
        int blows = 0;
        while (anvil.piece().is(ForgeModule.IRON_BLOOM.get()) && blows < 30) {
            hammer = use(ANVIL, hammer, Direction.UP);
            blows++;
        }
        ItemStack bars = anvil.piece();
        int expected = (int) Math.floor(bloomIron / 10 + 1e-9);
        check(bars.is(ForgeModule.WROUGHT_IRON_BAR.get()) && bars.getCount() == expected && expected >= 2,
                blows + " welding blows turn " + bloomIron + " mol of bloom iron into bars: " + bars);
        // One bar stays on the anvil; the rest are carried off in the tongs, and a second pair does the rest of the work.
        ItemStack spare = use(ANVIL, tongs, Direction.UP);
        check(TongsItem.held(spare).getCount() == expected && anvil.piece().isEmpty(), "The tongs carry the bars");
        spare = use(ANVIL, spare, Direction.UP);
        check(anvil.piece().getCount() == 1 && Workpieces.isBar(anvil.piece()), "One bar back on the anvil");
        tongs = craft("wooden tongs", 2, 2, of(Items.STICK), null, rope, of(Items.STICK));
        // Drawn out twice it finishes as a knife head, and once more as the chisel that shares its shape.
        hammer = use(ANVIL, hammer, Direction.UP);
        hammer = use(ANVIL, hammer, Direction.UP);
        sneakStrike(hammer);
        check(anvil.piece().is(ToolKind.KNIFE.head()), "Two drawing blows finish as a knife head: " + anvil.piece());
        sneakStrike(hammer);
        check(anvil.piece().is(ToolKind.CHISEL.head()), "and once more as a chisel head: " + anvil.piece());
        // Cooled in the tub (a real quench: wrought iron takes no hardness from it), set down and picked up by hand.
        helper.setBlock(TUB, Blocks.WATER_CAULDRON.defaultBlockState().setValue(LayeredCauldronBlock.LEVEL, 3));
        tongs = use(ANVIL, tongs, Direction.UP);
        tongs = use(TUB, tongs, Direction.UP);
        check(!Workpieces.tooHotToTouch(Workpieces.temperature(TongsItem.held(tongs), now)), "Quenched cold");
        tongs = use(ANVIL, tongs, Direction.UP);
        use(ANVIL, ItemStack.EMPTY, Direction.UP);
        ItemStack head = need(ToolKind.CHISEL.head(), "The cold head comes off the anvil by hand");
        check(Workpieces.family(head) == IronProperties.Family.WROUGHT_IRON && !ProgressLinks.isHardenedSteelTool(head), "Still wrought iron");

        // Carburising: packed with the heap's charcoal in a box of kiln bricks, soaked in the pottery kiln.
        ItemStack boxBricks = brick(3);
        ItemStack box = craft("carburising box", 2, 2, boxBricks, boxBricks, boxBricks, of(TRTRItems.TEMPERED_CLAY.get()));
        check(box.is(ForgeModule.CARBURISING_BOX.get()), "Kiln bricks make the carburising box");
        ItemStack packed = craft("packing the box", 2, 2, box, head, charcoal(), null);
        check(CarburisingBoxItem.isPacked(packed) && CarburisingBoxItem.contents(packed).is(ToolKind.CHISEL.head()), "The forged head is sealed in with charcoal");
        helper.setBlock(STEEL_KILN, TRTRBlocks.KILN.get());
        KilnBlockEntity kiln = helper.getBlockEntity(STEEL_KILN);
        check(use(STEEL_KILN, packed).isEmpty(), "The pottery kiln takes the packed box");
        int seconds = 0;
        while (CarburisingBoxItem.state(kiln.getItem(2)).seconds() < 240 && seconds < 600) {
            fire(STEEL_KILN, kiln, 1);
            seconds++;
        }
        check(CarburisingBoxItem.state(kiln.getItem(2)).seconds() == 240, "Four minutes at heat, after " + seconds + " s");
        unload(STEEL_KILN);
        ItemStack soaked = need(ForgeModule.CARBURISING_BOX.get(), "The box comes out of the kiln");
        player.setItemInHand(InteractionHand.MAIN_HAND, soaked);
        soaked.use(level, player, InteractionHand.MAIN_HAND);
        player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
        ItemStack steel = need(ToolKind.CHISEL.head(), "Breaking the seal gives the head back");
        check(Workpieces.family(steel) == IronProperties.Family.STEEL && Workpieces.carbon(steel).surface() > 0.6 && Workpieces.carbon(steel).surface() <= 0.9,
                "It took up carbon: " + Workpieces.carbon(steel));
        check(near(IronProperties.ironMol(Compositions.of(steel)), IronProperties.ironMol(Compositions.of(head)), 0.01), "and kept its iron");
        check(!ProgressLinks.isHardenedSteelTool(steel), "Unquenched steel is not hardened steel");

        // Cherry red in the forge hearth (kiln bricks again), then into the water.
        ItemStack hearthBricks = brick(3);
        check(craft("forge hearth", 2, 2, hearthBricks, charcoal(), hearthBricks, hearthBricks).is(ForgeModule.FORGE_HEARTH_ITEM.get()), "Kiln bricks and charcoal make the forge hearth");
        helper.setBlock(FORGE, ForgeModule.FORGE_HEARTH.get());
        ForgeHearthBlockEntity hearth = helper.getBlockEntity(FORGE);
        for (int i = 0; i < 3; i++) check(use(FORGE, charcoal(), Direction.UP).isEmpty(), "The hearth burns the heap's charcoal");
        use(FORGE, torch, Direction.UP);
        helper.assertBlockProperty(FORGE, ForgeHearthBlock.LIT, true);
        check(use(FORGE, steel, Direction.UP).isEmpty() && hearth.getPiece(0).is(ToolKind.CHISEL.head()), "The cold head goes into the fire by hand");
        for (int second = 0; second < 200 && Workpieces.temperature(hearth.getPiece(0), now) < ForgeHeat.AUSTENITE_K; second++) { if (hearth.fuelCount() == 0) use(FORGE, charcoal(), Direction.UP); hearth.stepSecond(); Pacing.seconds(1); }
        check(Workpieces.temperature(hearth.getPiece(0), now) >= ForgeHeat.AUSTENITE_K, "Cherry red: " + Workpieces.temperature(hearth.getPiece(0), now));
        tongs = use(FORGE, tongs, Direction.UP);
        tongs = use(TUB, tongs, Direction.UP);
        ItemStack hard = TongsItem.held(tongs);
        check(Workpieces.treatment(hard).hardened() && Workpieces.treatment(hard).quench() == IronProperties.Quench.WATER, "Water-hardened: " + hard);
        check(ProgressLinks.isHardenedSteelTool(hard), "A quenched steel head is what the steel-and-water milestone looks for");
        check(Workpieces.hardness(hard) > Workpieces.hardness(head) + 1.5, "and far harder than the iron it was: " + Workpieces.hardness(hard));
        tongs = use(ANVIL, tongs, Direction.UP);
        use(ANVIL, ItemStack.EMPTY, Direction.UP);
        steelCutter = need(ToolKind.CHISEL.head(), "The steel chisel head");
    }

    // ---- stage 5: coal to coke, with the tar that will bind the anode

    private static final PowerSettlement.Result FULL_POWER = PowerSettlement.Result.turning(1);

    private void coke() {
        BlockPos core = new BlockPos(3, 2, 3);
        BlockPos condenser = core.east();
        BlockState wall = LimeModule.MORTARED_REFRACTORY_BRICKS.get().defaultBlockState().setValue(MasonryTags.CURED, true);
        helper.setBlock(core, IronworksModule.BYPRODUCT_OVEN.get());
        for (Direction side : Direction.Plane.HORIZONTAL) helper.setBlock(core.above().relative(side), wall);
        helper.setBlock(core.above(2), wall);
        helper.setBlock(condenser, FluidModule.CONDENSER.get());
        helper.setBlock(condenser.below(), FluidModule.block(VesselKind.LARGE_BARREL));
        CokeOvenBlockEntity oven = helper.getBlockEntity(core);
        VesselBlockEntity barrel = helper.getBlockEntity(condenser.below());
        check(oven.structureValid() && oven.capacity() == 10, "A by-product oven: " + oven.scan().failure());
        // 144 coke for the bed and ten rounds at the blast furnace and 8 for the anode: twenty-two charges of ten coal.
        int charges = 22;
        for (int charge = 0; charge < charges; charge++) {
            for (int i = 0; i < 10; i++) check(oven.chargeCoal(), "Coal " + i);
            use(core, torch);
            check(oven.coking(), "The torch lights the charge");
            for (int second = 0; second < 5 * Coking.COKING_SECONDS && oven.coking(); second++) oven.stepSecond();
            use(core, ItemStack.EMPTY);
            for (ItemStack drawn = take(IronworksModule.COKE.get()); !drawn.isEmpty(); drawn = take(IronworksModule.COKE.get())) coke += drawn.getCount();
            if (charge != 18) continue;
            // The barrel is full of liquor: it is emptied before the last charges.
            double tar = 10 * (charge + 1) * Coking.tarPerCoal().amountOf(IronworksChemistry.COAL_TAR); // 沉底的只是沥青；馏分留在液里（docs/038）
            for (int i = 0; i < 600 && barrel.sediment().amountOf(IronworksChemistry.COAL_TAR) < tar - 0.01; i++) barrel.stepSecond();
            check(near(barrel.sediment().amountOf(IronworksChemistry.COAL_TAR), tar, 0.01), "The tar settles under the liquor: " + barrel.sediment());
            use(condenser.below(), ItemStack.EMPTY);
            pitch = need(IronworksModule.COAL_TAR_PITCH.get(), "Pitch from the tar");
            check(pitch.getCount() == (int) Math.floor(tar / IronworksModule.PITCH_TAR_MOL), "A lump of pitch per mol of tar: " + pitch);
        }
        check(coke == 7 * charges, "Seven coke from every ten coal: " + coke);
    }

    /** n pieces of the oven's coke. */
    private ItemStack coke(int count) {
        check(coke >= count, "Enough coke left for " + count + ": " + coke);
        coke -= count;
        return new ItemStack(IronworksModule.COKE.get(), count);
    }

    @SuppressWarnings("unchecked")
    private <T> T place(BlockPos pos, BlockState state) {
        helper.setBlock(pos, state);
        Object entity = helper.getBlockEntity(pos);
        if (entity instanceof MechanicalBlockEntity mechanical) check(mechanical.ensureJoined(), "Mechanical node joins at " + pos);
        if (entity instanceof ElectricEndpoint endpoint) check(endpoint.ensureElectricJoined(), "Electric node joins at " + pos);
        return (T) entity;
    }

    // ---- stage 6: the blast furnace burns that coke; its iron runs into the converter and is blown to steel

    private void blastFurnaceAndConverter() {
        BlockPos core = new BlockPos(4, 1, 4);
        BlockPos tuyere = core.offset(2, 1, 0);
        BlockPos tap = core.offset(0, 1, -2);
        int shaft = 7;
        BlockPos bell = core.above(shaft + 1);
        // Masonry placed ready-made: mortared firebrick is the lime module's refractory line, a side branch of this walk.
        BlockState brick = LimeModule.MORTARED_REFRACTORY_BRICKS.get().defaultBlockState().setValue(MasonryTags.CURED, true);
        for (int dx = -1; dx <= 1; dx++) {
            for (int dz = -1; dz <= 1; dz++) helper.setBlock(core.offset(dx, 0, dz), brick);
        }
        helper.setBlock(core, IronworksModule.BLAST_FURNACE_HEARTH.get());
        for (int y = 1; y <= shaft; y++) {
            for (int a = -1; a <= 1; a++) {
                helper.setBlock(core.offset(a, y, -2), brick);
                helper.setBlock(core.offset(a, y, 2), brick);
                helper.setBlock(core.offset(-2, y, a), brick);
                helper.setBlock(core.offset(2, y, a), brick);
            }
        }
        helper.setBlock(tuyere, IronworksModule.BLAST_TUYERE.get().defaultBlockState().setValue(FurnacePartBlock.FACING, Direction.EAST));
        helper.setBlock(tap, IronworksModule.IRON_TAP_HOLE.get().defaultBlockState().setValue(FurnacePartBlock.FACING, Direction.NORTH));
        helper.setBlock(core.offset(-2, 1, 0), IronworksModule.SLAG_NOTCH.get().defaultBlockState().setValue(FurnacePartBlock.FACING, Direction.WEST));
        helper.setBlock(bell, IronworksModule.CHARGING_BELL.get());
        BlastFurnaceBlockEntity furnace = helper.getBlockEntity(core);
        check(furnace.ready() && furnace.height() == shaft && furnace.tuyereCount() == 1 && furnace.hasBell(), "A 3x3x7 firebrick blast furnace: " + furnace.scan().failure());

        check(BlastFurnaceBlockEntity.chargeKind(coke(1)) == 1, "The oven's coke is the furnace's fuel");
        coke++;
        int rounds = 10;
        for (int i = 0; i < 2; i++) check(use(bell, coke(12)).isEmpty(), "A bed of coke to heat the hearth");
        for (int round = 0; round < rounds; round++) {
            check(use(bell, GeoOres.chunk(OreType.HEMATITE, Ores.Grade.MEDIUM)).isEmpty(), "Ore down the bell");
            check(use(bell, coke(12)).isEmpty(), "Twelve coke down the bell");
            check(use(bell, new ItemStack(LimeModule.LIMESTONE_ITEM.get())).isEmpty(), "Limestone down the bell");
        }
        check(furnace.column().size() == rounds + 1, "The bed and ten rounds, eleven layers: " + furnace.column().size());
        use(core, torch);
        check(furnace.isLit() && !furnace.blownIn(), "The torch lights it");
        // Fallback (block entity method): the blowers are fed their settlement directly; the steam engine that would turn
        // them is the ironworks' own test and too much to build beside the furnace here.
        PistonBlowerBlockEntity blower = place(tuyere.east(), IronworksModule.PISTON_BLOWER.get().defaultBlockState().setValue(MachineBlock.FACING, Direction.WEST));
        check(blower.demandWatts() == 2000, "The blower sees the lit furnace: " + blower.demandWatts());
        for (int second = 0, running = 0; second < 900 && running < 240; second++) {
            blower.settled(FULL_POWER);
            furnace.stepSecond();
            if (furnace.blownIn()) running++;
        }
        check(furnace.blownIn() && furnace.stateKey().equals("running"), "Blown in and running: " + furnace.stateKey());
        double made = furnace.hearthIronMol();
        double carbon = IronProperties.carbonPercent(furnace.hearthIron());
        check(made > 55 && carbon >= 3.5 && carbon <= 4.6, "Pig iron in the hearth: " + made + " mol at " + carbon + "% C");

        // Tapped straight into the converter standing below the tap hole.
        BlockPos converterPos = tap.north().below();
        ConverterBlockEntity converter = place(converterPos, IronworksModule.ACID_CONVERTER.get().defaultBlockState());
        use(tap, ItemStack.EMPTY);
        check(near(IronProperties.ironMol(converter.bath()) + furnace.hearthIronMol(), made, 1e-6) && furnace.hearthIronMol() < 0.1,
                "The blast furnace's pig iron is the converter's charge: " + IronProperties.ironMol(converter.bath()));
        furnace.blowOut();
        PistonBlowerBlockEntity second = place(converterPos.east(), IronworksModule.PISTON_BLOWER.get().defaultBlockState().setValue(MachineBlock.FACING, Direction.WEST));
        check(second.demandWatts() == 2000, "The second blower sees the charge");
        int blown = 0;
        while (converter.phase() != Steelmaking.Phase.END && blown < 300) {
            second.settled(FULL_POWER);
            blown++;
        }
        check(converter.phase() == Steelmaking.Phase.END && Steelmaking.carbonPercent(converter.bath()) < 0.1, "Blown down in " + blown + " s: " + converter.phase());
        // Spiegeleisen is pig from a manganese burden (a side branch): one piece puts the carbon back.
        check(use(converterPos, new ItemStack(IronworksModule.SPIEGELEISEN.get())).isEmpty(), "Spiegel into the bath");
        double steelCarbon = Steelmaking.carbonPercent(converter.bath());
        // Fallback (block entity method): the vessel is tipped by hand only once the blast has died away, which takes game time.
        int bars = converter.pour();
        for (ItemStack stack : pickUp(ForgeModule.WROUGHT_IRON_BAR.get())) {
            for (int i = 0; i < stack.getCount(); i++) steelBars.add(stack.copyWithCount(1));
        }
        check(bars >= 5 && steelBars.size() == bars, "The heat pours as bars: " + bars);
        ItemStack bar = steelBars.getFirst();
        check(Workpieces.isBar(bar) && near(Workpieces.carbon(bar).surface(), steelCarbon, 0.02) && Workpieces.family(bar) == IronProperties.Family.STEEL,
                "Converter steel, " + steelCarbon + "% C: " + Workpieces.carbon(bar));
    }

    // ---- stage 7: the converter's bars on the machine tools, with the forge's steel chisel as the cutter

    private void run(MachineToolBlockEntity tool) {
        PowerSettlement.Result power = PowerSettlement.Result.turning(1);
        for (int second = 0; second < (int) MachineTools.SECONDS; second++) tool.settled(power);
    }

    private void machineTools() {
        BlockPos treadlePos = new BlockPos(1, 1, 1);
        BlockPos lathePos = new BlockPos(3, 1, 1);
        BlockPos grinderPos = new BlockPos(5, 1, 1);
        MachineToolBlockEntity treadle = place(treadlePos, IronworksModule.TREADLE_LATHE.get().defaultBlockState().setValue(MachineBlock.FACING, Direction.NORTH));
        MachineToolBlockEntity lathe = place(lathePos, IronworksModule.SCREW_LATHE.get().defaultBlockState().setValue(MachineBlock.FACING, Direction.NORTH));
        MachineToolBlockEntity grinder = place(grinderPos, IronworksModule.GRINDER.get().defaultBlockState().setValue(MachineBlock.FACING, Direction.NORTH));
        // Fallback (block entity method): the powered tools are fed their settlement directly, as in the ironworks' own test.
        check(use(treadlePos, steelBars.removeFirst()).isEmpty() && treadle.input().getCount() == 1, "A converter bar on the treadle lathe");
        use(treadlePos, ItemStack.EMPTY);
        run(treadle);
        use(treadlePos, ItemStack.EMPTY);
        ItemStack screw = need(IronworksModule.CRUDE_LEAD_SCREW.get(), "A hand-cut lead screw");

        check(lathe.wants(steelCutter) && use(lathePos, steelCutter).isEmpty() && lathe.cutter().is(ToolKind.CHISEL.head())
                && Workpieces.treatment(lathe.cutter()).hardened(), "The forge's hardened steel chisel head is the lathe's cutter");
        Item[] cut = {IronworksModule.LEAD_SCREW.get(), IronworksModule.PRECISION_LEAD_SCREW.get(), IronworksModule.STEEL_SHAFT.get()};
        ItemStack shaft = ItemStack.EMPTY;
        for (Item product : cut) {
            check(use(lathePos, screw).isEmpty(), "The screw is fitted");
            if (product == IronworksModule.STEEL_SHAFT.get()) lathe.choose(product);
            check(use(lathePos, steelBars.removeFirst()).isEmpty() && lathe.demandWatts() == 500, "A converter bar on the screw lathe");
            run(lathe);
            use(lathePos, ItemStack.EMPTY);
            screw = need(product, "Each screw cuts the next better thing: " + product);
            shaft = screw;
        }
        check(use(grinderPos, shaft).isEmpty() && grinder.input().is(IronworksModule.STEEL_SHAFT.get()), "The shaft on the grinder");
        run(grinder);
        use(grinderPos, ItemStack.EMPTY);
        bearing = need(IronworksModule.BEARING.get(), "The grinder makes a bearing");
        check(com.trtr.fit.Parts.size(bearing).form() <= 10, "Ground true to a hundredth of a millimetre: " + com.trtr.fit.Parts.size(bearing));
    }

    // ---- stage 8: the dynamo, built round that bearing with the crucible's copper, refines the crude copper

    private void dynamoAndCopper() {
        // The dynamo's frame and the draw plate ask for minecraft:iron_ingot, as some thirty machine recipes do. Bloomery,
        // forge and converter all end in trtr:wrought_iron_bar and vanilla smelting is off, so this hand-over was broken
        // (nothing gave an ingot); a bar now trims to an ingot in the crafting grid, mole for mole. One of the
        // converter's bars is the iron here.
        ItemStack iron = craft("iron ingot from a bar", 1, 1, steelBars.getLast());
        check(iron.is(Items.IRON_INGOT) && iron.getCount() == 1, "One bar trims to one ingot: " + iron);
        ItemStack paste = craft("porcelain paste", 1, 3, of(com.trtr.lime.LimeModule.FIRECLAY_BALL.get()), of(Items.FLINT), of(com.trtr.lime.LimeModule.FIRECLAY_BALL.get()));
        check(com.trtr.crafting.KilnRecipes.result(paste, 1420) == null, "The small kiln leaves the paste unfired");
        ItemStack insulator = com.trtr.crafting.KilnRecipes.result(paste, ElectricModule.PORCELAIN_K);
        ItemStack plate = craft("draw plate", 3, 3, null, iron, null, iron, of(Items.FLINT), iron, null, iron, null);
        check(insulator.is(ElectricModule.PORCELAIN_INSULATOR.get()) && plate.is(ElectricModule.DRAW_PLATE.get()), "Insulator and draw plate");
        ItemStack wires = craft("wire drawing", 3, 1, copperIngots.removeLast(), plate, insulator);
        check(wires.is(ElectricModule.OVERHEAD_WIRE.asItem()) && wires.getCount() == ConductorRecipe.WIRES
                && MaterialProperties.relativeResistance(Compositions.of(wires)) > 5, "A crucible copper ingot draws into eight wires, full of iron: " + wires);
        ItemStack dynamoItem = craft("dynamo", 3, 3, iron, wires, iron, wires, bearing, wires, iron, copperIngots.removeLast(), iron);
        check(dynamoItem.is(ElectricModule.DYNAMO.asItem()), "The ground bearing, copper wire and a copper ingot make the dynamo");
        wires.shrink(3);

        // An overshot wheel four high under eight springs, a five-to-one pair of gears, the dynamo; three of the same wires to the cell.
        BlockPos base = new BlockPos(1, 1, 1);
        BlockPos dynamoPos = new BlockPos(2, 1, 2);
        for (int i = 0; i < 4; i++) place(base.above(i), PowerModule.OVERSHOT_WHEEL.get().defaultBlockState().setValue(WheelBlock.AXIS, Direction.Axis.Z));
        List<BlockPos> water = new ArrayList<>();
        for (int i = 0; i < 8; i++) {
            water.add(base.above(4).east(i));
            helper.setBlock(water.getLast(), Blocks.WATER);
        }
        com.trtr.water.Waters.openSpring(helper.getLevel(), helper.absolutePos(water.getFirst()), 400_000);
        place(new BlockPos(1, 1, 2), PowerModule.GEARBOX.get().defaultBlockState().setValue(com.trtr.power.GearboxBlock.AXIS, Direction.Axis.Z)
                .setValue(com.trtr.power.GearboxBlock.RATIO, 5));
        DynamoBlockEntity dynamo = place(dynamoPos, ElectricModule.DYNAMO.get().defaultBlockState());
        dynamo.setWinding(dynamoItem.get(ElectricModule.WINDING.get()));
        check(dynamo.efficiency() > 0.3 && dynamo.efficiency() < 0.6, "Wound with crucible copper it wastes half and more: " + dynamo.efficiency());
        for (BlockPos pos : List.of(new BlockPos(2, 2, 2), new BlockPos(2, 2, 3), new BlockPos(3, 2, 3))) {
            ConductorBlockEntity wire = place(pos, ElectricModule.OVERHEAD_WIRE.get().defaultBlockState());
            wire.setComposition(Composition.of(Compositions.of(wires)));
        }
        BlockPos tankPos = new BlockPos(4, 1, 3);
        BlockPos cellPos = tankPos.above();
        helper.setBlock(tankPos, FluidModule.block(VesselKind.LEAD_TANK));
        VesselBlockEntity tank = helper.getBlockEntity(tankPos);
        // Blue vitriol in dilute acid: the acid line is a side branch of this walk.
        tank.setSolution(Solution.of(800, IntegrationGameTests.mix(FluidSubstances.COPPER_SULFATE, 0.6, FluidSubstances.SULFURIC_ACID, 0.5), Heat.AMBIENT_K));
        CellBlockEntity cell = place(cellPos, ElectricModule.COPPER_REFINING_CELL.get().defaultBlockState());
        for (BlockPos pos : BlockPos.betweenClosed(new BlockPos(0, 1, 0), new BlockPos(8, 5, 8))) {
            if (level.getBlockEntity(helper.absolutePos(pos)) instanceof ElectricEndpoint endpoint) endpoint.refreshElectricLinks();
        }
        check(!cell.ready(), "No anode yet");
        double anodeMol = 0;
        double anodeIron = 0;
        for (ItemStack crude : anodeCopper) {
            anodeMol += Compositions.of(crude).totalMoles();
            anodeIron += Compositions.of(crude).amountOf(TRTRSubstances.IRON);
            check(cell.wants(crude) && use(cellPos, crude, Direction.UP).isEmpty(), "The crucible furnace's crude copper hangs in the cell as the anode");
        }
        check(near(cell.anode().totalMoles(), anodeMol, 1e-6) && anodeIron > 0.2 && cell.ready(), "Anode and electrolyte: ready");
        var server = level.getServer();
        Civilization.set(server, CivLedger.SERVER, 0);
        ElectricSettlement.Result result = null;
        PowerSettlement.Result spin = null;
        for (int i = 0; i < 40; i++) {
            spin = MechanicalNetwork.settle(level, helper.absolutePos(dynamoPos));
            result = ElectricNetwork.settle(level, helper.absolutePos(cellPos));
        }
        check(spin != null && spin.line().sourceWatts() > 1200 && dynamo.shaftWatts() > 1000, "The wheel turns the dynamo: " + dynamo.shaftWatts() + " W");
        check(result != null && result.generation() > 400 && cell.cellAmperes() > 0 && cell.deposit().amountOf(TRTRSubstances.COPPER) > 0,
                "The dynamo's current plates copper in the cell: " + cell.cellAmperes() + " A, " + cell.deposit());
        check(Civilization.level(server) == Milestone.ELECTROLYSIS.level(), "A dynamo-fed cell making product reaches the electrolysis milestone");
        // Skip ahead with the cell's own electrolyse(): a hundred and twenty seconds at 1000 A.
        for (int i = 0; i < 120; i++) cell.electrolyse(1000, 1);
        player.setShiftKeyDown(true); // an empty hand that does not sneak opens the screen
        use(cellPos, ItemStack.EMPTY, Direction.UP);
        player.setShiftKeyDown(false);
        ItemStack cathode = need(Items.COPPER_INGOT, "An ingot of cathode copper");
        Mixture refined = Compositions.of(cathode);
        check(near(refined.totalMoles(), 10, 1e-6) && refined.purityOf(TRTRSubstances.COPPER) >= 0.9994, "Electrolytic copper: " + refined);
        check(tank.solution().solutes().amountOf(FluidSubstances.FERROUS_SULFATE) > 0, "The crude copper's iron stayed in the electrolyte");
        check(ConductorRecipe.isConductorStock(cathode) && MaterialProperties.relativeResistance(refined) == 1.0
                && MaterialProperties.relativeResistance(Compositions.of(anodeCopper.getFirst())) > 1.0, "and it conducts better than what went in");
        // Drawn into wire it must still be electrolytic copper (it was not: see ConductorRecipe.share).
        ItemStack fineWires = craft("wire drawing", 3, 1, cathode, plate, insulator);
        check(fineWires.is(ElectricModule.OVERHEAD_WIRE.asItem()) && fineWires.getCount() == ConductorRecipe.WIRES
                && MaterialProperties.relativeResistance(Compositions.of(fineWires)) == 1.0,
                "The cathode copper draws into wire that conducts like the ingot it came from: " + Compositions.of(fineWires).asMap());
        for (BlockPos pos : water) helper.setBlock(pos, Blocks.AIR);
        for (int i = 0; i < 4; i++) {
            if (helper.getBlockEntity(base.above(i)) instanceof SourceBlockEntity wheel) wheel.recheckWater();
        }
    }

    // ---- stage 9: coke and pitch to a carbon anode, bauxite to alumina, and the pot makes aluminium

    private void aluminium() {
        // The anode: eight of the oven's coke round one lump of its pitch, baked in the pottery kiln.
        ItemStack cokeItem = coke(8).copyWithCount(1);
        ItemStack green = craft("green anode", 3, 3, cokeItem, cokeItem, cokeItem, cokeItem, pitch, cokeItem, cokeItem, cokeItem, cokeItem);
        check(green.is(SynthesisModule.GREEN_ANODE.get()), "Coke and pitch press into a green anode");
        BlockPos kilnPos = new BlockPos(1, 1, 6);
        helper.setBlock(kilnPos, TRTRBlocks.KILN.get());
        KilnBlockEntity kiln = helper.getBlockEntity(kilnPos);
        check(use(kilnPos, green).isEmpty(), "The pottery kiln takes the green anode");
        int baked = 0;
        while (!kiln.getItem(2).is(SynthesisModule.CARBON_ANODE.get()) && baked < 400) {
            fire(kilnPos, kiln, 1);
            baked++;
        }
        unload(kilnPos);
        ItemStack anode = need(SynthesisModule.CARBON_ANODE.get(), "Baked to a carbon anode after " + baked + " s at " + kiln.temperature() + " K");

        // Alumina by the Bayer process: bauxite in hot lye, the red mud filtered off, the hydroxide seeded out and calcined.
        BlockPos digesterPos = new BlockPos(1, 4, 1);
        BlockPos rackPos = new BlockPos(2, 4, 1);
        BlockPos vatPos = new BlockPos(2, 3, 1);
        helper.setBlock(digesterPos.below(), Blocks.CAMPFIRE);
        helper.setBlock(digesterPos, SynthesisModule.BAYER_DIGESTER.get().defaultBlockState().setValue(BlockStateProperties.HORIZONTAL_FACING, Direction.EAST));
        DigesterBlockEntity digester = helper.getBlockEntity(digesterPos);
        helper.setBlock(rackPos, FluidModule.block(VesselKind.FILTER_RACK));
        VesselBlockEntity rack = helper.getBlockEntity(rackPos);
        helper.setBlock(vatPos, FluidModule.block(VesselKind.STONEWARE_VAT));
        VesselBlockEntity vat = helper.getBlockEntity(vatPos);
        use(rackPos, new ItemStack(FluidModule.FILTER_CLOTH.get()), Direction.UP);
        // Caustic soda comes from the chlor-alkali cell, a side branch: made by hand.
        digester.fill(Solution.of(1500, FluidSubstances.SODIUM_HYDROXIDE, 20));
        ItemStack bauxite = GeoOres.chunk(OreType.BAUXITE, Ores.Grade.MEDIUM);
        double perChunk = Compositions.of(bauxite).amountOf(SynthesisSubstances.GIBBSITE);
        int chunks = (int) Math.max(1, Math.min(4, Math.floor(16 / perChunk)));
        for (int i = 0; i < chunks; i++) check(use(digesterPos, bauxite.copy(), Direction.UP).isEmpty(), "Bauxite into the digester");
        double hydroxide = chunks * perChunk;
        for (int i = 0; i < 120; i++) digester.stepSecond();
        check(near(digester.solution().solutes().amountOf(SynthesisSubstances.SODIUM_ALUMINATE), hydroxide, 1e-6), "The hydroxide dissolves in hot lye: "
                + digester.solution().solutes().asMap());
        helper.setBlock(digesterPos.above(), Blocks.REDSTONE_BLOCK);
        for (int i = 0; i < 90; i++) {
            digester.stepSecond();
            rack.stepSecond();
            vat.stepSecond();
        }
        check(digester.solution().isEmpty() && near(vat.solution().solutes().amountOf(SynthesisSubstances.SODIUM_ALUMINATE), hydroxide, 1e-3),
                "Blown down through the filter: " + vat.solution().solutes().asMap());
        for (int i = 0; i < 200; i++) vat.stepSecond();
        use(vatPos, FluidItems.crystals(IntegrationGameTests.mix(SynthesisSubstances.GIBBSITE, 0.5)), Direction.UP);
        vat.stepSecond();
        double precipitated = vat.solution().suspended().amountOf(SynthesisSubstances.GIBBSITE) + vat.sediment().amountOf(SynthesisSubstances.GIBBSITE);
        check(near(precipitated, hydroxide + 0.5, 1e-3), "Seeded, the hydroxide comes down: " + precipitated);
        // The precipitate hangs in the liquor: bucket by bucket it goes through a second filter, and the lye runs on into a barrel.
        BlockPos secondRack = new BlockPos(4, 2, 1);
        helper.setBlock(secondRack.below(), FluidModule.block(VesselKind.LARGE_BARREL));
        helper.setBlock(secondRack, FluidModule.block(VesselKind.FILTER_RACK));
        VesselBlockEntity filter = helper.getBlockEntity(secondRack);
        ItemStack bucket = new ItemStack(FluidModule.item(VesselKind.WOODEN_BUCKET));
        for (int trip = 0; trip < 12 && vat.solution().volumeMb() >= 1; trip++) {
            if (filter.cloth() <= 0) use(secondRack, new ItemStack(FluidModule.FILTER_CLOTH.get()), Direction.UP);
            bucket = use(vatPos, bucket, Direction.UP);
            // A bucket that has been poured out keeps a trace (0.01 mB); the first click puts that back, the next one scoops.
            if (FluidItems.content(bucket).volumeMb() < 1) bucket = use(vatPos, bucket, Direction.UP);
            check(FluidItems.content(bucket).volumeMb() >= 1, "The bucket scoops the slurry: " + bucket.getComponentsPatch());
            bucket = use(secondRack, bucket, Direction.UP);
            for (int i = 0; i < 60 && filter.solution().volumeMb() >= 1; i++) filter.stepSecond();
            check(FluidItems.content(bucket).volumeMb() < 1 && filter.solution().volumeMb() < 1,
                    "and it runs through the cloth: " + filter.solution().volumeMb() + " mB on the rack, " + FluidItems.content(bucket).volumeMb() + " mB in the bucket");
        }
        check(vat.solution().volumeMb() < 1, "The vat is emptied: " + vat.solution());
        use(secondRack, ItemStack.EMPTY, Direction.UP);
        use(vatPos, ItemStack.EMPTY, Direction.UP);
        List<ItemStack> hydrate = new ArrayList<>();
        double shovelled = 0;
        for (ItemStack crystals = take(FluidModule.CRYSTALS.get()); !crystals.isEmpty(); crystals = take(FluidModule.CRYSTALS.get())) {
            shovelled += Compositions.of(crystals).amountOf(SynthesisSubstances.GIBBSITE) * crystals.getCount();
            hydrate.add(crystals);
        }
        check(near(shovelled, precipitated, 0.01), "The hydroxide comes off the cloth as crystals: " + shovelled + " of " + precipitated + " in " + hydrate);

        BlockPos rotaryPos = new BlockPos(5, 1, 5);
        helper.setBlock(rotaryPos, SynthesisModule.ROTARY_KILN.get());
        RotaryKilnBlockEntity rotary = helper.getBlockEntity(rotaryPos);
        for (ItemStack crystals : hydrate) {
            check(rotary.wants(crystals) && use(rotaryPos, crystals, Direction.UP).isEmpty(), "The rotary kiln takes the filtered hydroxide");
        }
        check(near(rotary.charge().amountOf(SynthesisSubstances.GIBBSITE), precipitated, 0.01), "All of it is in the kiln");
        // Fallback (block entity method): the kiln's shaft power is fed as its settlement.
        PowerSettlement.Result turning = PowerSettlement.Result.turning(1);
        for (int i = 0; i < 5; i++) check(use(rotaryPos, charcoal(), Direction.UP).isEmpty(), "The rotary kiln burns the heap's charcoal");
        for (int i = 0; i < 600 && rotary.charge().contains(SynthesisSubstances.GIBBSITE); i++) rotary.settled(turning);
        check(near(rotary.product().amountOf(ElectricSubstances.ALUMINA), shovelled / 2, 1e-6) && !rotary.charge().contains(SynthesisSubstances.GIBBSITE),
                "Calcined to alumina, " + shovelled / 2 + " mol, with " + rotary.fuelKJ() + " kJ of charcoal left, at " + rotary.temperatureK() + " K: " + rotary.product().asMap() + " left " + rotary.charge().asMap());
        use(rotaryPos, ItemStack.EMPTY, Direction.UP);
        ItemStack alumina = need(FluidModule.CRYSTALS.get(), "Alumina out of the kiln");
        double aluminaMol = Compositions.of(alumina).amountOf(ElectricSubstances.ALUMINA) * alumina.getCount();
        check(near(aluminaMol, shovelled / 2, 1e-3), "An item that holds the alumina: " + alumina);

        // The pot. Cryolite comes by way of hydrofluoric acid (the acid line, a side branch): made by hand.
        BlockPos potPos = new BlockPos(5, 1, 2);
        CellBlockEntity pot = place(potPos, ElectricModule.HALL_HEROULT_CELL.get().defaultBlockState());
        helper.setBlock(pot.anodeOutlet().subtract(helper.absolutePos(BlockPos.ZERO)), FluidModule.GAS_HOLDER.get());
        GasHolderBlockEntity flue = (GasHolderBlockEntity) level.getBlockEntity(pot.anodeOutlet());
        check(use(potPos, FluidItems.crystals(IntegrationGameTests.mix(ElectricSubstances.CRYOLITE, 10)), Direction.UP).isEmpty(), "Cryolite is charged");
        check(pot.wants(alumina), "The pot takes the Bayer alumina");
        while (!alumina.isEmpty()) {
            int before = alumina.getCount();
            use(potPos, alumina, Direction.UP);
            check(alumina.getCount() < before, "Alumina is charged");
        }
        check(near(pot.bath().amountOf(ElectricSubstances.ALUMINA), aluminaMol, 1e-6) && !pot.ready(), "Bath made up; no anode yet");
        check(pot.wants(anode) && use(potPos, anode, Direction.UP).isEmpty(), "The pot takes the baked carbon anode");
        check(near(pot.anode().amountOf(TRTRSubstances.CARBON), SynthesisModule.ANODE_CARBON_MOL, 1e-6) && pot.ready(), "The anode hangs in the bath: " + pot.anode());
        // The pot is run with its own electrolyse(): its rated current is a waterfall's worth, not one wheel's.
        int warming = 0;
        while (pot.temperature() < 1230 && warming < 400) {
            pot.electrolyse(pot.ratedAmperes(), 1);
            warming++;
        }
        check(pot.temperature() >= 1230, "Its own current melts the bath in " + warming + " s: " + pot.temperature());
        double before = pot.deposit().amountOf(ElectricSubstances.ALUMINUM);
        double carbonBefore = pot.anode().amountOf(TRTRSubstances.CARBON);
        int seconds = 0;
        while (!pot.anodeEffect() && seconds < 6) {
            pot.electrolyse(3 * Electrolysis.COULOMBS_PER_MOL, 1);
            seconds++;
        }
        double made = pot.deposit().amountOf(ElectricSubstances.ALUMINUM) - before;
        check(made > 3 && near(carbonBefore - pot.anode().amountOf(TRTRSubstances.CARBON), made * Electrolysis.CARBON_PER_ALUMINUM, 1e-6),
                "Aluminium on the cathode, the coke-and-pitch anode burning away: " + made + " mol");
        check(flue.gas().amountOf(TRTRSubstances.CARBON_DIOXIDE) > 0, "as carbon dioxide: " + flue.gas());
        player.setShiftKeyDown(true);
        use(potPos, ItemStack.EMPTY, Direction.UP);
        player.setShiftKeyDown(false);
        ItemStack button = need(ElectricModule.METAL_BUTTON.get(), "Aluminium is tapped");
        Mixture metal = Compositions.of(button);
        check(near(metal.amountOf(ElectricSubstances.ALUMINUM), made + before, 1e-3) && metal.components().size() == 1, "Aluminium: " + metal.asMap());
        check(ConductorRecipe.isConductorStock(button) && MaterialProperties.relativeResistance(metal) == MaterialProperties.ALUMINUM_RESISTANCE, "which is conductor stock in its turn");
    }

    /** Works the leather bellows south of the crucible furnace every few seconds while the furnace runs. */
    private void blow(CrucibleFurnaceBlockEntity furnace, int seconds) {
        Pacing.seconds(seconds);
        BlockPos bellows = CRUCIBLE.south();
        for (int second = 0; second < seconds; second++) {
            if (second % 4 == 0) {
                helper.getBlockState(bellows).useWithoutItem(level, player, hit(bellows, Direction.UP));
                Pacing.act(); // one pull of the bellows
            }
            stoke(furnace);
            furnace.stepSecond();
        }
    }

    /** Keeps four pieces of the heap's charcoal under the crucible. */
    private void stoke(CrucibleFurnaceBlockEntity furnace) {
        while (furnace.fuelCount() < 4) check(use(CRUCIBLE, charcoal(), Direction.EAST).isEmpty(), "Charcoal goes in through the side");
    }

    /** A wooden bucket of fresh water: the only bucket survival gives. */
    private static ItemStack pail() {
        return com.trtr.fluid.WaterPails.fullWooden();
    }
}
