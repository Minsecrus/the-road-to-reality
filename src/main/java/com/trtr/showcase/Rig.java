package com.trtr.showcase;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ItemLike;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.util.FakePlayer;

/**
 * A working installation being assembled: its own corner (smallest x and z), and the moves a player makes — put a
 * block down, right-click it with something. Coordinates are relative to the corner, y from the floor's top.
 * Blocks put down through a rig are remembered in the world's showcase data, for the audit.
 */
public final class Rig {
    /** How a rig is laid out and charged. */
    public interface Recipe {
        void build(Rig rig) throws Exception;
    }

    /**
     * name: translation key suffix; width (x) and deep (z) of the footprint; fenced: a hazard behind a fence;
     * blast: a hazard that explodes, behind a two-high obsidian wall instead (an explosion's rays run five blocks).
     */
    public record Spec(String name, int width, int deep, boolean fenced, boolean blast, Recipe recipe) {}

    public final Stage stage;
    public final Spec spec;
    public final BlockPos origin;
    public final FakePlayer player;
    final List<ShowcaseData.RigBlock> blocks = new ArrayList<>();
    final List<ItemStack> supplies = new ArrayList<>();

    Rig(Stage stage, Spec spec, BlockPos origin) {
        this.stage = stage;
        this.spec = spec;
        this.origin = origin;
        this.player = stage.player();
        Vec3 stand = Vec3.atBottomCenterOf(origin.offset(spec.width() / 2, 0, -1));
        player.setPos(stand.x, stand.y, stand.z);
        player.getInventory().clearContent();
    }

    public BlockPos p(int x, int y, int z) {
        return origin.offset(x, y, z);
    }

    public void set(int x, int y, int z, BlockState state) {
        BlockPos pos = p(x, y, z);
        stage.level.setBlock(pos, state, Block.UPDATE_ALL);
        long key = pos.asLong();
        blocks.removeIf(block -> block.pos() == key);
        blocks.add(new ShowcaseData.RigBlock(key, BuiltInRegistries.BLOCK.getKey(state.getBlock()).toString(), spec.name()));
    }

    /** A block that is meant to change by itself (a burning heap, setting concrete, a crop): placed, not audited. */
    public void loose(int x, int y, int z, BlockState state) {
        long key = p(x, y, z).asLong();
        blocks.removeIf(block -> block.pos() == key);
        stage.level.setBlock(p(x, y, z), state, Block.UPDATE_ALL);
    }

    public void set(int x, int y, int z, Block block) {
        set(x, y, z, block.defaultBlockState());
    }

    public void fill(int x0, int y0, int z0, int x1, int y1, int z1, BlockState state) {
        for (BlockPos pos : BlockPos.betweenClosed(x0, y0, z0, x1, y1, z1)) set(pos.getX(), pos.getY(), pos.getZ(), state);
    }

    /** The walls, floor and (if asked) roof of a box; the inside is left alone. */
    public void shell(int x0, int y0, int z0, int x1, int y1, int z1, BlockState state, boolean roof) {
        for (BlockPos pos : BlockPos.betweenClosed(x0, y0, z0, x1, y1, z1)) {
            boolean wall = pos.getX() == x0 || pos.getX() == x1 || pos.getZ() == z0 || pos.getZ() == z1;
            if (wall || pos.getY() == y0 || (roof && pos.getY() == y1)) set(pos.getX(), pos.getY(), pos.getZ(), state);
        }
    }

    public BlockState state(int x, int y, int z) {
        return stage.level.getBlockState(p(x, y, z));
    }

    @SuppressWarnings("unchecked")
    public <T extends BlockEntity> T be(int x, int y, int z) {
        BlockEntity entity = stage.level.getBlockEntity(p(x, y, z));
        if (entity == null) throw new IllegalStateException("no block entity at " + x + "," + y + "," + z + " of rig " + spec.name());
        return (T) entity;
    }

    /** 架在快轴上的木齿轮箱：镶一副磨出来的轴承，木瓦的牛油二十来分钟就甩光了。 */
    public void bearing(int x, int y, int z) {
        this.<com.trtr.power.MechanicalBlockEntity>be(x, y, z).journal().install(stack("bearing"));
    }

    private BlockHitResult hit(BlockPos pos, Direction face) {
        return new BlockHitResult(Vec3.atCenterOf(pos), face, pos, false);
    }

    /**
     * Right-click a face with a stack (or an empty hand) exactly as a player's click is handled: the interaction event,
     * then the block, then the item. Returns what is left in the hand.
     */
    public ItemStack use(int x, int y, int z, ItemStack held, Direction face) {
        BlockPos pos = p(x, y, z);
        player.setItemInHand(InteractionHand.MAIN_HAND, held);
        player.gameMode.useItemOn(player, stage.level, held, InteractionHand.MAIN_HAND, hit(pos, face));
        if (!held.isEmpty()) player.getCooldowns().removeCooldown(held.getItem());
        ItemStack left = player.getMainHandItem();
        player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
        return left;
    }

    /** The same with the sneak key held. */
    public ItemStack sneakUse(int x, int y, int z, ItemStack held, Direction face) {
        player.setShiftKeyDown(true);
        try {
            return use(x, y, z, held, face);
        } finally {
            player.setShiftKeyDown(false);
        }
    }

    public ItemStack use(int x, int y, int z, ItemStack held) {
        return use(x, y, z, held, Direction.UP);
    }

    public ItemStack use(int x, int y, int z, ItemLike item, int count, Direction face) {
        return use(x, y, z, new ItemStack(item, count), face);
    }

    /** The same stack used several times, one click each. */
    public void useTimes(int times, int x, int y, int z, ItemLike item, Direction face) {
        for (int i = 0; i < times; i++) use(x, y, z, new ItemStack(item), face);
    }

    /** A rig that is not what it should be is reported, with the reason, and marked on its board. */
    public void check(boolean condition, String what) {
        if (!condition) throw new IllegalStateException(what);
    }

    /**
     * An overshot wheel of the given head at (x, 0..head-1, z), axle along Z, under a walled trough of eight water
     * sources running east from its top: 400 W per block of head.
     */
    public void wheel(int x, int z, int head) {
        wheel(x, 0, z, head);
    }

    /** The same wheel with its foot at height y, standing on posts. */
    public void wheel(int x, int y, int z, int head) {
        BlockState plank = net.minecraft.world.level.block.Blocks.SPRUCE_PLANKS.defaultBlockState();
        BlockState post = net.minecraft.world.level.block.Blocks.SPRUCE_FENCE.defaultBlockState();
        int top = y + head;
        for (int dx = -1; dx <= 8; dx++) {
            set(x + dx, top, z - 1, plank);
            set(x + dx, top, z + 1, plank);
            if (dx >= 1 && dx <= 7) set(x + dx, top - 1, z, plank);
        }
        set(x - 1, top, z, plank);
        set(x + 8, top, z, plank);
        for (int py = 0; py < top - 1; py++) set(x + 7, py, z, post);
        for (int py = 0; py < y; py++) set(x, py, z, post);
        for (int wy = y; wy < top; wy++) set(x, wy, z, s("overshot_wheel[axis=z]"));
        for (int dx = 0; dx <= 7; dx++) water(x + dx, top, z);
        com.trtr.water.Waters.openSpring(stage.level, p(x, top, z), SPRING_MB);
    }

    /** The halls have no river to lead in: every launder and pool is fed by a spring that nothing here drinks dry. */
    private static final double SPRING_MB = 400_000;

    /**
     * The closed chamber of a furnace whose core stands at (x, y, z): the cavity above the core walled on four sides
     * and roofed, with a stack of the given height on the roof.
     */
    public void chamber(int x, int y, int z, String wall, int stack) {
        for (Direction side : Direction.Plane.HORIZONTAL) set(x + side.getStepX(), y + 1, z + side.getStepZ(), wall);
        set(x, y + 2, z, wall);
        for (int up = 1; up <= stack; up++) set(x, y + 2 + up, z, "refractory_bricks");
    }

    /**
     * A water turbine at (x, 0, z) under a glass penstock of the given head with a pond of eight sources on top:
     * the power goes with the head to the three halves (head 4 gives 25 kW, head 6 45 kW).
     */
    public void turbine(int x, int z, int head) {
        BlockState glass = net.minecraft.world.level.block.Blocks.GLASS.defaultBlockState();
        set(x, 0, z, s("water_turbine"));
        for (int y = 1; y < head; y++) {
            for (Direction side : Direction.Plane.HORIZONTAL) set(x + side.getStepX(), y, z + side.getStepZ(), glass);
        }
        for (int dx = -1; dx <= 8; dx++) {
            set(x + dx, head, z - 1, glass);
            set(x + dx, head, z + 1, glass);
            if (dx >= 1 && dx <= 7) set(x + dx, head - 1, z, glass);
        }
        set(x - 1, head, z, glass);
        set(x + 8, head, z, glass);
        for (int y = 0; y < head - 1; y++) set(x + 7, y, z, net.minecraft.world.level.block.Blocks.SPRUCE_FENCE.defaultBlockState());
        for (int y = 1; y < head; y++) water(x, y, z);
        for (int dx = 0; dx <= 7; dx++) water(x + dx, head, z);
        com.trtr.water.Waters.openSpring(stage.level, p(x, head, z), SPRING_MB);
    }

    /** Posts under something that stands above the floor. */
    public void posts(int x, int z, int below) {
        for (int y = 0; y < below; y++) set(x, y, z, net.minecraft.world.level.block.Blocks.SPRUCE_FENCE.defaultBlockState());
    }

    /** A vessel of the given kind with liquid in it. */
    public void vessel(int x, int y, int z, String kind, com.trtr.chem.Solution solution) {
        set(x, y, z, kind);
        if (solution != null) liquid(x, y, z, solution);
    }

    /** A conductor (wire, busbar, switch, fuse box, meter) drawn of pure copper. */
    public void wire(int x, int y, int z, String state) {
        set(x, y, z, state);
        if (stage.level.getBlockEntity(p(x, y, z)) instanceof com.trtr.electric.ConductorBlockEntity conductor) {
            conductor.setComposition(com.trtr.component.Composition.of(
                    com.trtr.chem.Mixture.of(com.trtr.chem.Heat.AMBIENT_K, com.trtr.chem.TRTRSubstances.COPPER, 1.25)));
        }
    }

    /** A quiet placement that is not audited and causes no updates (plants, specimens). */
    public void show(int x, int y, int z, String state) {
        stage.set(p(x, y, z), s(state));
    }

    /** A tub of water standing on a wet dressing machine. */
    public void tub(int x, int y, int z) {
        set(x, y, z, s("large_barrel"));
        if (stage.level.getBlockEntity(p(x, y, z)) instanceof com.trtr.fluid.VesselBlockEntity vessel) {
            vessel.fill(com.trtr.chem.Solution.water(4000));
        }
    }

    /** Liquid put into a vessel directly (what a player does with buckets, jars or a pipe). */
    public void liquid(int x, int y, int z, com.trtr.chem.Solution solution) {
        if (stage.level.getBlockEntity(p(x, y, z)) instanceof com.trtr.fluid.VesselBlockEntity vessel) vessel.setSolution(solution);
        else throw new IllegalStateException("no vessel at " + x + "," + y + "," + z + " of rig " + spec.name());
    }

    /** Reserved for devices with their own liquor store; does nothing where the block is not a vessel. */
    public void liquid0(int x, int y, int z) {
        if (stage.level.getBlockEntity(p(x, y, z)) instanceof com.trtr.fluid.LiquidPort port) port.fill(com.trtr.chem.Solution.water(1000));
    }

    /** A loose solid of the given make-up, as the crystals item the vessels and furnaces take. */
    public ItemStack solid(Object... pairs) {
        com.trtr.chem.Mixture mixture = com.trtr.chem.Mixture.empty(com.trtr.chem.Heat.AMBIENT_K);
        for (int index = 0; index < pairs.length; index += 2) {
            mixture = mixture.plus((com.trtr.chem.Substance) pairs[index], ((Number) pairs[index + 1]).doubleValue());
        }
        return com.trtr.fluid.FluidItems.crystals(mixture);
    }

    /** Every shaft, machine, wire and cell of the rig joins its network now instead of a tick later. */
    void join() {
        for (ShowcaseData.RigBlock block : blocks) {
            if (block.block().isEmpty()) continue;
            BlockEntity entity = stage.level.getBlockEntity(BlockPos.of(block.pos()));
            if (entity instanceof com.trtr.power.MechanicalBlockEntity mechanical) mechanical.ensureJoined();
            if (entity instanceof com.trtr.electric.ElectricEndpoint endpoint) endpoint.ensureElectricJoined();
        }
        for (ShowcaseData.RigBlock block : blocks) {
            if (stage.level.getBlockEntity(BlockPos.of(block.pos())) instanceof com.trtr.electric.ElectricEndpoint endpoint) {
                endpoint.refreshElectricLinks();
            }
        }
    }

    // ---- by name: "kiln[facing=north]" is trtr:kiln, "minecraft:bricks" is vanilla

    private static net.minecraft.resources.ResourceLocation id(String name) {
        return name.contains(":") ? net.minecraft.resources.ResourceLocation.parse(name)
                : net.minecraft.resources.ResourceLocation.fromNamespaceAndPath(com.trtr.TRTR.MODID, name);
    }

    public BlockState s(String text) {
        String full = text.contains(":") ? text : com.trtr.TRTR.MODID + ":" + text;
        try {
            return net.minecraft.commands.arguments.blocks.BlockStateParser.parseForBlock(
                    stage.level.holderLookup(net.minecraft.core.registries.Registries.BLOCK), full, false).blockState();
        } catch (com.mojang.brigadier.exceptions.CommandSyntaxException error) {
            throw new IllegalArgumentException("no such block state: " + full + " (" + error.getMessage() + ")");
        }
    }

    public net.minecraft.world.item.Item i(String name) {
        var item = BuiltInRegistries.ITEM.getOptional(id(name));
        if (item.isEmpty()) throw new IllegalArgumentException("no such item: " + name);
        return item.get();
    }

    public ItemStack stack(String name, int count) {
        return new ItemStack(i(name), count);
    }

    public ItemStack stack(String name) {
        return stack(name, 1);
    }

    public void set(int x, int y, int z, String state) {
        set(x, y, z, s(state));
    }

    public void loose(int x, int y, int z, String state) {
        loose(x, y, z, s(state));
    }

    public void fill(int x0, int y0, int z0, int x1, int y1, int z1, String state) {
        fill(x0, y0, z0, x1, y1, z1, s(state));
    }

    /** One click per piece, the way most devices take their charge. */
    public void use(int times, int x, int y, int z, String item, Direction face) {
        for (int n = 0; n < times; n++) use(x, y, z, stack(item), face);
    }

    public void supply(String item, int count) {
        supplies.add(stack(item, count));
    }

    /** Water held in a basin sunk into the floor (or standing in a walled trough): a source that stays where it is. */
    public void water(int x, int y, int z) {
        stage.level.setBlock(p(x, y, z), net.minecraft.world.level.block.Blocks.WATER.defaultBlockState(), Block.UPDATE_ALL);
    }

    /** Water that a machine draws on or heats: a spring under it keeps it full and cool. */
    public void spring(int x, int y, int z) {
        water(x, y, z);
        com.trtr.water.Waters.openSpring(stage.level, p(x, y, z), SPRING_MB);
    }

    /** A lit campfire. */
    public void campfire(int x, int y, int z) {
        set(x, y, z, net.minecraft.world.level.block.Blocks.CAMPFIRE.defaultBlockState());
        net.minecraft.world.level.block.entity.BlockEntity fire = be(x, y, z);
        if (fire != null) com.trtr.heat.Fires.setCampfireJoules(fire, 1e12); // nobody tends the fires in the hall
    }

    /**
     * A free-standing masonry shaft: a ring of wall round the column above (x, y, z), from y+1 up to y+height.
     * The core block itself goes at (x, y, z) and is put down by the caller.
     */
    public void ring(int x, int y, int z, int height, BlockState wall) {
        for (int dy = 1; dy <= height; dy++) {
            for (int dx = -1; dx <= 1; dx++) {
                for (int dz = -1; dz <= 1; dz++) {
                    if (dx != 0 || dz != 0) set(x + dx, y + dy, z + dz, wall);
                }
            }
        }
    }

    /** The stages of a process as items in a row, left to right, each with its name. */
    public void chain(int x, int z, ItemStack... steps) {
        for (int index = 0; index < steps.length; index++) {
            BlockPos at = p(x + index, 0, z);
            stage.set(at, net.minecraft.world.level.block.Blocks.SMOOTH_STONE_SLAB.defaultBlockState());
            stage.item(at.getX() + 0.5, at.getY() + 0.85, at.getZ() + 0.5, steps[index], 0.6F);
            stage.label(at.getX() + 0.5, at.getY() + (index % 2 == 0 ? 1.25 : 1.6), at.getZ() + 0.5, 0.3F, 0x90101418,
                    net.minecraft.network.chat.Component.literal((index + 1) + " ").append(steps[index].getHoverName()));
        }
    }

    public void chain(int x, int z, String... items) {
        ItemStack[] steps = new ItemStack[items.length];
        for (int index = 0; index < items.length; index++) steps[index] = stack(items[index]);
        chain(x, z, steps);
    }

    /** What goes into the supply chest beside the rig. */
    public void supply(ItemStack... stacks) {
        supplies.addAll(Arrays.asList(stacks));
    }

    /**
     * A vanilla hopper at (x, y, z) pointing the given way ("down", "east", ...), its five slots filled in order with
     * the given stacks: how a lit furnace is kept in fuel, or a line in feed, without anyone at it.
     */
    public void hopper(int x, int y, int z, String facing, ItemStack... stacks) {
        set(x, y, z, "minecraft:hopper[facing=" + facing + "]");
        if (stage.level.getBlockEntity(p(x, y, z)) instanceof net.minecraft.world.Container hopper) {
            for (int slot = 0; slot < Math.min(stacks.length, hopper.getContainerSize()); slot++) hopper.setItem(slot, stacks[slot].copy());
        }
    }

    /** Five stacks of charcoal: about two game hours of burning for one furnace. */
    public ItemStack[] charcoal() {
        ItemStack[] stacks = new ItemStack[5];
        for (int slot = 0; slot < stacks.length; slot++) stacks[slot] = new ItemStack(net.minecraft.world.item.Items.CHARCOAL, 64);
        return stacks;
    }

    public void supply(ItemLike item, int count) {
        supplies.add(new ItemStack(item, count));
    }
}
