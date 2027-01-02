package com.trtr.town;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderGetter;
import net.minecraft.core.Vec3i;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.BaseFireBlock;
import net.minecraft.world.level.block.BedBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.SlabBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BedPart;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.level.block.state.properties.Property;
import net.minecraft.world.level.block.state.properties.SlabType;

/**
 * 一张测绘图：一块地方里人造的东西，一格一格是什么、朝哪边。照着它在原地看得出缺了哪些，换个地方就能照样再造一座。
 * 土、石、草木、水是地里本来的，不画。
 */
public final class Drawing {
    /** 一格：离图角多远，是什么。 */
    public record Cell(BlockPos at, BlockState state) {}

    private final int id;
    private final Vec3i size;
    private final List<Cell> cells;

    Drawing(int id, Vec3i size, List<Cell> cells) {
        this.id = id;
        this.size = size;
        this.cells = List.copyOf(cells);
    }

    public int id() {
        return id;
    }

    public Vec3i size() {
        return size;
    }

    public List<Cell> cells() {
        return cells;
    }

    /** 照着 from 到 to 这块地方此刻的样子画。画不出东西（一块都没有）返回 null。 */
    static List<Cell> survey(ServerLevel level, BlockPos low, BlockPos high) {
        List<Cell> cells = new ArrayList<>();
        for (BlockPos pos : BlockPos.betweenClosed(low, high)) {
            BlockState state = level.getBlockState(pos);
            if (drawn(state)) cells.add(new Cell(pos.subtract(low).immutable(), state));
        }
        return cells;
    }

    private static boolean drawn(BlockState state) {
        return !state.isAir() && !natural(state) && !(state.getBlock() instanceof BaseFireBlock) && state.getBlock().asItem() != Items.AIR;
    }

    /** 地里本来就有的：挖得开，也不用补。 */
    static boolean natural(BlockState state) {
        return state.is(BlockTags.DIRT) || state.is(BlockTags.BASE_STONE_OVERWORLD) || state.is(BlockTags.SAND) || state.is(BlockTags.LEAVES) || state.canBeReplaced()
                || state.is(net.minecraft.world.level.block.Blocks.GRAVEL) || state.is(BlockTags.FLOWERS) || state.is(BlockTags.SNOW) || state.is(BlockTags.CROPS) || state.is(BlockTags.ICE)
                || state.is(net.neoforged.neoforge.common.Tags.Blocks.ORES);
    }

    /** 放到 corner、转过 rotation 以后，这一格落在哪儿。 */
    static BlockPos place(Cell cell, BlockPos corner, Rotation rotation) {
        return corner.offset(cell.at().rotate(rotation));
    }

    // ---- 对不对得上

    /** 放的时候就定下来的几样；别的（亮没亮、连没连上、湿没湿）都是后来变的。 */
    private static final java.util.Set<String> LAID = java.util.Set.of("facing", "axis", "half", "type", "part", "hinge", "face", "rotation", "layers", "candles", "attachment");

    static boolean matches(BlockState there, BlockState want) {
        if (!there.is(want.getBlock())) return false;
        for (Property<?> property : want.getProperties()) {
            if (LAID.contains(property.getName()) && !there.getValue(property).equals(want.getValue(property))) return false;
        }
        return true;
    }

    /** 门的上半、床头：跟着另一半一起放，不单算。 */
    static boolean follows(BlockState state) {
        return state.hasProperty(BlockStateProperties.DOUBLE_BLOCK_HALF) && state.getValue(BlockStateProperties.DOUBLE_BLOCK_HALF) == DoubleBlockHalf.UPPER
                || state.getBlock() instanceof BedBlock && state.getValue(BedBlock.PART) == BedPart.HEAD;
    }

    /** 放这一格要的料。 */
    static ItemStack cost(BlockState state) {
        int count = state.getBlock() instanceof SlabBlock && state.getValue(SlabBlock.TYPE) == SlabType.DOUBLE ? 2
                : state.hasProperty(BlockStateProperties.CANDLES) ? state.getValue(BlockStateProperties.CANDLES)
                : state.hasProperty(BlockStateProperties.LAYERS) ? state.getValue(BlockStateProperties.LAYERS) : 1;
        return new ItemStack(state.getBlock(), count);
    }

    // ---- 存档

    CompoundTag save() {
        CompoundTag tag = new CompoundTag();
        tag.putInt("id", id);
        tag.putIntArray("size", new int[] {size.getX(), size.getY(), size.getZ()});
        List<BlockState> palette = new ArrayList<>();
        int[] packed = new int[cells.size() * 4];
        for (int i = 0; i < cells.size(); i++) {
            Cell cell = cells.get(i);
            int index = palette.indexOf(cell.state());
            if (index < 0) {
                index = palette.size();
                palette.add(cell.state());
            }
            packed[4 * i] = cell.at().getX();
            packed[4 * i + 1] = cell.at().getY();
            packed[4 * i + 2] = cell.at().getZ();
            packed[4 * i + 3] = index;
        }
        ListTag states = new ListTag();
        palette.forEach(state -> states.add(NbtUtils.writeBlockState(state)));
        tag.put("palette", states);
        tag.putIntArray("cells", packed);
        return tag;
    }

    static Drawing load(CompoundTag tag, HolderGetter<Block> blocks) {
        List<BlockState> palette = new ArrayList<>();
        for (Tag state : tag.getList("palette", Tag.TAG_COMPOUND)) palette.add(NbtUtils.readBlockState(blocks, (CompoundTag) state));
        int[] size = tag.getIntArray("size"), packed = tag.getIntArray("cells");
        List<Cell> cells = new ArrayList<>();
        for (int i = 0; i + 3 < packed.length; i += 4) {
            BlockState state = palette.get(packed[i + 3]);
            if (!state.isAir()) cells.add(new Cell(new BlockPos(packed[i], packed[i + 1], packed[i + 2]), state)); // a block of a mod that is gone
        }
        return new Drawing(tag.getInt("id"), new Vec3i(size[0], size[1], size[2]), cells);
    }
}
