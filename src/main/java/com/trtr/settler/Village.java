package com.trtr.settler;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Holder;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BiomeTags;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.block.BedBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.FarmBlock;
import net.minecraft.world.level.block.RotatedPillarBlock;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.entity.BaseContainerBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BedPart;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.neoforged.neoforge.common.Tags;

/**
 * 邻近聚落的村子（docs/021 邻近聚落"真实的地方"）：玩家走近时就地盖起来。什么地方用什么料盖：林地木板屋，
 * 山里石墙，针叶林原木屋，沙漠砂岩平顶，草原泥砖平顶；四到六间屋，大小、朝向各不相同，围着篝火，或沿一条路排开。
 * 靠什么过活看得出来：种粮的有一块麦田，养牲口的有一圈羊，伐木的堆着原木；每样出产都在仓库旗旁的箱子里。
 *
 * <p>同一个世界、同一处地方盖出来总是一样（随机数由世界种子和位置定）。每间屋落在自己脚下的地面上，水里和高差太大的地方不盖；
 * 门前到篝火修一条走得上去的路：高的地方挖低，低的地方垫高，每走一格最多上下一格。
 */
final class Village {
    private static final String HOME = "village_home";
    private static final int ROAM = 20;
    /** 屋子的地面和广场的高差最多这么多格。 */
    private static final int MAX_STEP = 6;

    /** 一处水土：墙、墙角、屋顶（stairs 为 null 是平顶）、床的颜色、门、地有多肥（平常的林地是 1），和它养得出来的东西。 */
    private record Style(Block wall, Block corner, Block roof, @org.jetbrains.annotations.Nullable Block stairs, Block bed, Block door,
            double fertility, List<String> goods) {}

    private static final Style PLAINS = new Style(Blocks.OAK_PLANKS, Blocks.OAK_LOG, Blocks.OAK_PLANKS, Blocks.OAK_STAIRS, Blocks.RED_BED,
            Blocks.OAK_DOOR, 1.5, List.of("minecraft:wheat", "minecraft:white_wool", "trtr:flax_fiber"));
    private static final Style FOREST = new Style(Blocks.OAK_PLANKS, Blocks.STRIPPED_OAK_LOG, Blocks.SPRUCE_PLANKS, Blocks.SPRUCE_STAIRS,
            Blocks.GREEN_BED, Blocks.OAK_DOOR, 1.1, List.of("minecraft:charcoal", "minecraft:oak_log", "trtr:bark"));
    private static final Style TAIGA = new Style(Blocks.SPRUCE_LOG, Blocks.SPRUCE_LOG, Blocks.SPRUCE_PLANKS, Blocks.SPRUCE_STAIRS,
            Blocks.BLUE_BED, Blocks.SPRUCE_DOOR, 0.8, List.of("minecraft:spruce_log", "minecraft:leather", "trtr:resin"));
    private static final Style MOUNTAIN = new Style(Blocks.COBBLESTONE, Blocks.STONE_BRICKS, Blocks.SPRUCE_PLANKS, Blocks.SPRUCE_STAIRS,
            Blocks.GRAY_BED, Blocks.SPRUCE_DOOR, 0.7, List.of("minecraft:white_wool", "trtr:squared_stone", "trtr:cheese"));
    private static final Style DESERT = new Style(Blocks.SANDSTONE, Blocks.CUT_SANDSTONE, Blocks.SMOOTH_SANDSTONE, null,
            Blocks.ORANGE_BED, Blocks.ACACIA_DOOR, 0.6, List.of("trtr:salt", "minecraft:leather", "trtr:alum"));
    private static final Style SAVANNA = new Style(Blocks.MUD_BRICKS, Blocks.ACACIA_LOG, Blocks.ACACIA_PLANKS, null, Blocks.YELLOW_BED,
            Blocks.ACACIA_DOOR, 1, List.of("minecraft:leather", "trtr:millet", "minecraft:white_wool"));
    private static final Style SWAMP = new Style(Blocks.MANGROVE_PLANKS, Blocks.MANGROVE_LOG, Blocks.MUD_BRICKS, Blocks.MUD_BRICK_STAIRS,
            Blocks.BROWN_BED, Blocks.MANGROVE_DOOR, 0.9, List.of("trtr:peat", "minecraft:clay_ball", "minecraft:sugar_cane"));
    private static final Style JUNGLE = new Style(Blocks.BAMBOO_PLANKS, Blocks.JUNGLE_LOG, Blocks.JUNGLE_PLANKS, Blocks.JUNGLE_STAIRS,
            Blocks.LIME_BED, Blocks.JUNGLE_DOOR, 1.1, List.of("minecraft:cocoa_beans", "minecraft:bamboo", "minecraft:sugar_cane"));
    private static final Style SHORE = new Style(Blocks.OAK_PLANKS, Blocks.STRIPPED_SPRUCE_LOG, Blocks.OAK_PLANKS, Blocks.OAK_STAIRS,
            Blocks.CYAN_BED, Blocks.OAK_DOOR, 1.2, List.of("trtr:salt", "minecraft:cod", "minecraft:clay_ball"));

    private static Style style(ServerLevel level, BlockPos pos) {
        // Read from the generator: the chunk need not be there. At the top of the sky, so that no cave biome is taken for the country.
        Holder<Biome> biome = level.getBiome(pos.atY(level.getMaxBuildHeight() - 1));
        if (biome.is(Tags.Biomes.IS_DESERT) || biome.is(BiomeTags.IS_BADLANDS)) return DESERT;
        if (biome.is(Tags.Biomes.IS_SWAMP)) return SWAMP;
        if (biome.is(BiomeTags.IS_SAVANNA)) return SAVANNA;
        if (biome.is(BiomeTags.IS_JUNGLE)) return JUNGLE;
        if (biome.is(BiomeTags.IS_BEACH) || biome.is(BiomeTags.IS_RIVER) || biome.is(BiomeTags.IS_OCEAN)) return SHORE;
        if (biome.is(BiomeTags.IS_MOUNTAIN) || biome.is(BiomeTags.IS_HILL)) return MOUNTAIN;
        if (biome.is(BiomeTags.IS_TAIGA) || biome.is(Tags.Biomes.IS_SNOWY)) return TAIGA;
        return biome.is(BiomeTags.IS_FOREST) ? FOREST : PLAINS;
    }

    /** 这里的水土养得出来的东西，最出名的在前。 */
    static List<String> localGoods(ServerLevel level, BlockPos pos) {
        return style(level, pos).goods();
    }

    /** 这里的地有多肥，平常的林地是 1。 */
    static double fertility(ServerLevel level, BlockPos pos) {
        return style(level, pos).fertility();
    }

    // ---- 盖村子

    static void build(ServerLevel level, Town town) {
        RandomSource random = RandomSource.create(level.getSeed() ^ town.pos().asLong());
        Style style = style(level, town.pos());
        BlockPos plaza = ground(level, town.pos());
        level.setBlock(plaza.below(), Blocks.COBBLESTONE.defaultBlockState(), 3);
        level.setBlock(plaza, Blocks.CAMPFIRE.defaultBlockState(), 3);

        int houses = 4 + random.nextInt(3);
        int built = 0;
        boolean street = random.nextBoolean();
        boolean alongX = random.nextBoolean();
        double turn = random.nextDouble() * Math.PI * 2;
        List<BoundingBox> taken = new ArrayList<>(List.of(around(plaza, 6, 5))); // the fire, the store, the stall and the well
        for (int site = 0; site < 2 * houses && built < houses; site++) {
            BlockPos at;
            Direction door; // the wall with the door faces the fire, or the street
            if (street) {
                int along = 9 * (site / 2 - 1) + (site % 2 == 0 ? 0 : 3);
                int side = site % 2 == 0 ? -7 : 7;
                at = alongX ? plaza.offset(along, 0, side) : plaza.offset(side, 0, along);
                door = alongX ? (side < 0 ? Direction.SOUTH : Direction.NORTH) : side < 0 ? Direction.EAST : Direction.WEST;
            } else {
                double angle = turn + Math.PI * 2 * site * 2 / (2 * houses + 1); // twice round, so that the gaps fill
                int far = 11 + random.nextInt(4);
                at = plaza.offset((int) Math.round(Math.cos(angle) * far), 0, (int) Math.round(Math.sin(angle) * far));
                door = Direction.getNearest(-Math.cos(angle), 0, -Math.sin(angle));
            }
            int half = 2 + random.nextInt(2);
            int depth = 5 + random.nextInt(2);
            BoundingBox plot = BoundingBox.fromCorners(at.relative(door).relative(door.getClockWise(), half + 1),
                    at.relative(door, -depth).relative(door.getClockWise(), -half - 1));
            BlockPos front = free(taken, plot) ? house(level, plaza, at, door, half, depth, style, random) : null;
            if (front != null) {
                path(level, front.relative(door), door, plaza, taken);
                taken.add(plot);
                built++;
            }
        }

        // The store by the fire: one chest a trade, a market stall, and the well a little way off.
        BlockPos store = ground(level, plaza.offset(-4, 0, 0));
        clear(level, store, 2);
        level.setBlock(store, SettlerModule.STORAGE_FLAG.get().defaultBlockState(), 3);
        for (String good : town.goods()) {
            BlockPos chest = shelf(store, town.goods().indexOf(good));
            clear(level, chest, 2);
            fill(level, chest.below());
            level.setBlock(chest, Blocks.BARREL.defaultBlockState(), 3);
            town.shelves.put(good, chest); // what is in them comes out of the town's books (Towns.layOut)
        }
        BlockPos stall = ground(level, plaza.offset(-2, 0, -3));
        clear(level, stall, 2);
        level.setBlock(stall, SettlerModule.MARKET_STALL.get().defaultBlockState(), 3);
        well(level, ground(level, plaza.offset(3, 0, 3)));
        livelihood(level, plaza, town.goods(), taken, random);

        for (int i = 0; i < Math.max(3, built); i++) {
            SettlerEntity villager = SettlerModule.SETTLER.get().create(level);
            if (villager == null) continue;
            BlockPos spot = ground(level, plaza.offset(1 + i % 3, 0, -1 - i / 3));
            villager.moveTo(spot.getX() + 0.5, spot.getY(), spot.getZ() + 0.5, random.nextFloat() * 360, 0);
            villager.randomiseTint();
            villager.jobData().putLong(HOME, plaza.asLong());
            level.addFreshEntity(villager);
        }
    }

    private static BlockPos shelf(BlockPos flag, int index) {
        return flag.offset(-1, 0, 2 * index - 1);
    }

    /** 从前盖的村子没记下桶在哪儿：从仓库旗找。 */
    static void findShelves(ServerLevel level, Town town) {
        BlockPos plaza = ground(level, town.pos());
        for (BlockPos pos : BlockPos.betweenClosed(plaza.offset(-6, -MAX_STEP, -2), plaza.offset(-2, MAX_STEP, 2))) {
            if (!level.getBlockState(pos).is(SettlerModule.STORAGE_FLAG.get())) continue;
            for (String good : town.goods()) {
                BlockPos at = shelf(pos, town.goods().indexOf(good)).immutable();
                if (level.getBlockEntity(at) instanceof BaseContainerBlockEntity) town.shelves.put(good, at);
            }
            return;
        }
    }

    /** 村里人不属于玩家的聚落，记着自己的篝火，不往远处走。是村里人返回 true。 */
    static boolean stayHome(SettlerEntity settler) {
        if (!settler.jobData().contains(HOME)) return false;
        if (!settler.hasRestriction()) settler.restrictTo(BlockPos.of(settler.jobData().getLong(HOME)), ROAM);
        return true;
    }

    private static BoundingBox around(BlockPos pos, int x, int z) {
        return new BoundingBox(pos.getX() - x, 0, pos.getZ() - z, pos.getX() + x, 0, pos.getZ() + z);
    }

    /** 这块地还没盖东西；只看平面。 */
    private static boolean free(List<BoundingBox> taken, BoundingBox plot) {
        return taken.stream().noneMatch(other -> other.intersects(plot.minX(), plot.minZ(), plot.maxX(), plot.maxZ()));
    }

    /** 这一处地面之上的第一格：树冠不算地面。 */
    private static BlockPos ground(ServerLevel level, BlockPos pos) {
        BlockPos.MutableBlockPos at = level.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, new BlockPos(pos.getX(), 0, pos.getZ())).mutable();
        while (level.getBlockState(at.below()).is(BlockTags.LOGS)) at.move(Direction.DOWN);
        return at.immutable();
    }

    /** 清空这一格和往上 height 格；埋在坡里的一直挖到露天，不在头顶上留一块悬着的土。 */
    private static void clear(ServerLevel level, BlockPos pos, int height) {
        int top = Math.max(pos.getY() + height, level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, pos.getX(), pos.getZ()) - 1);
        for (BlockPos at = pos; at.getY() <= top; at = at.above()) {
            if (!level.getBlockState(at).isAir()) level.setBlock(at, Blocks.AIR.defaultBlockState(), 3);
        }
    }

    /** 垫石头最多垫这么深。 */
    private static final int FOOTING = 16;

    /** 从 top 往下垫石头，直到踩实。 */
    private static void fill(ServerLevel level, BlockPos top) {
        for (int y = 0; y < FOOTING; y++) {
            BlockPos at = top.below(y);
            if (level.getBlockState(at).isCollisionShapeFullBlock(level, at)) return;
            level.setBlock(at, Blocks.COBBLESTONE.defaultBlockState(), 3);
        }
    }

    /**
     * 一间屋：门开在朝 door 的那面墙正中，往里 depth 格，左右各 half 格；墙高三格，两侧开窗，人字顶或平顶，里面一两张床。
     * 返回门口那一格；水面上、高差太大的地方不盖，返回 null。
     */
    private static BlockPos house(ServerLevel level, BlockPos plaza, BlockPos site, Direction door, int half, int depth, Style style, RandomSource random) {
        BlockPos front = ground(level, site);
        if (Math.abs(front.getY() - plaza.getY()) > MAX_STEP || !level.getFluidState(front.below()).isEmpty()) return null;
        Direction back = door.getOpposite();
        Direction right = door.getClockWise();
        for (int in = -1; in <= depth; in++) {
            for (int side = -half - 1; side <= half + 1; side++) {
                BlockPos floor = front.relative(back, in).relative(right, side);
                clear(level, floor, style.stairs() == null ? 4 : half + 4);
                if (in < 0 || in >= depth || Math.abs(side) > half) continue;
                fill(level, floor.below());
                level.setBlock(floor.below(), Blocks.COBBLESTONE.defaultBlockState(), 3);
                boolean end = in == 0 || in == depth - 1;
                boolean edge = Math.abs(side) == half;
                for (int y = 0; y < 3 && (end || edge); y++) {
                    boolean window = y == 1 && edge && !end && in % 2 == 0;
                    BlockState wall = end && edge ? style.corner().defaultBlockState()
                            : window ? Blocks.OAK_FENCE.defaultBlockState() : style.wall().defaultBlockState();
                    if (wall.hasProperty(RotatedPillarBlock.AXIS) && !(end && edge)) {
                        wall = wall.setValue(RotatedPillarBlock.AXIS, end ? right.getAxis() : back.getAxis()); // log walls lie flat
                    }
                    level.setBlock(floor.above(y), wall, 3);
                }
            }
        }
        roof(level, front, back, right, half, depth, style);
        BlockState leaf = style.door().defaultBlockState().setValue(DoorBlock.FACING, back);
        level.setBlock(front, leaf.setValue(DoorBlock.HALF, DoubleBlockHalf.LOWER), 3);
        level.setBlock(front.above(), leaf.setValue(DoorBlock.HALF, DoubleBlockHalf.UPPER), 3);
        int beds = 1 + random.nextInt(2);
        for (int bed = 0; bed < beds; bed++) {
            BlockPos head = front.relative(back, depth - 2).relative(right, bed == 0 ? half - 1 : 1 - half);
            BlockState state = style.bed().defaultBlockState().setValue(BedBlock.FACING, back);
            level.setBlock(head.relative(door), state.setValue(BedBlock.PART, BedPart.FOOT), 3);
            level.setBlock(head, state.setValue(BedBlock.PART, BedPart.HEAD), 3);
        }
        level.setBlock(front.relative(back, 1).relative(right, half - 1), Blocks.TORCH.defaultBlockState(), 3);
        return front;
    }

    private static void roof(ServerLevel level, BlockPos front, Direction back, Direction right, int half, int depth, Style style) {
        BlockState flat = style.roof().defaultBlockState();
        for (int in = 0; in < depth; in++) {
            BlockPos row = front.relative(back, in).above(3);
            if (style.stairs() == null) {
                for (int side = -half; side <= half; side++) level.setBlock(row.relative(right, side), flat, 3);
                continue;
            }
            for (int rise = 0; rise <= half; rise++) {
                int side = half - rise;
                if (side == 0) {
                    level.setBlock(row.above(rise), flat, 3);
                    continue;
                }
                BlockState stairs = style.stairs().defaultBlockState();
                level.setBlock(row.above(rise).relative(right, side), stairs.setValue(StairBlock.FACING, right.getOpposite()), 3);
                level.setBlock(row.above(rise).relative(right, -side), stairs.setValue(StairBlock.FACING, right), 3);
                for (int inner = 1 - side; inner < side && (in == 0 || in == depth - 1); inner++) {
                    level.setBlock(row.above(rise).relative(right, inner), style.wall().defaultBlockState(), 3); // the gable
                }
            }
        }
    }

    /**
     * 从门口到篝火的一条路：先顺着门的朝向走到和篝火平齐，再拐过去。坡陡的地方挖低、垫高，每一格最多上下一格；
     * 别人家门前的院子已经平好了，只从上面过，不动土。
     */
    private static void path(ServerLevel level, BlockPos from, Direction door, BlockPos plaza, List<BoundingBox> taken) {
        BlockPos at = from;
        while (true) {
            int left = Math.abs(plaza.getX() - at.getX()) + Math.abs(plaza.getZ() - at.getZ());
            if (left <= 1) return;
            BlockPos column = at;
            if (level.getFluidState(ground(level, at).below()).isEmpty()
                    && taken.stream().skip(1).noneMatch(plot -> plot.isInside(new BlockPos(column.getX(), 0, column.getZ())))) {
                clear(level, at, 2);
                fill(level, at.below());
                BlockState under = level.getBlockState(at.below());
                if (under.is(BlockTags.DIRT) || under.is(BlockTags.SAND) || under.is(Blocks.COBBLESTONE)) {
                    level.setBlock(at.below(), SettlerModule.PACKED_EARTH_ROAD.get().defaultBlockState(), 3);
                }
            }
            boolean ahead = door.getAxis() == Direction.Axis.X ? at.getX() != plaza.getX() : at.getZ() != plaza.getZ();
            Direction next = ahead ? door : door.getAxis() == Direction.Axis.X
                    ? (plaza.getZ() > at.getZ() ? Direction.SOUTH : Direction.NORTH) : plaza.getX() > at.getX() ? Direction.EAST : Direction.WEST;
            int y = Mth.clamp(ground(level, at.relative(next)).getY(), at.getY() - 1, at.getY() + 1);
            at = at.relative(next).atY(Mth.clamp(y, plaza.getY() - left + 1, plaza.getY() + left - 1));
        }
    }

    /** 这一格不实就换成石头。 */
    private static void shore(ServerLevel level, BlockPos at) {
        if (!level.getBlockState(at).isCollisionShapeFullBlock(level, at)) level.setBlock(at, Blocks.COBBLESTONE.defaultBlockState(), 3);
    }

    private static void well(ServerLevel level, BlockPos mouth) {
        if (!level.getFluidState(mouth.below()).isEmpty()) return; // standing in water already
        clear(level, mouth, 2);
        for (int depth = 1; depth <= 4; depth++) {
            for (Direction side : Direction.Plane.HORIZONTAL) shore(level, mouth.below(depth).relative(side));
            level.setBlock(mouth.below(depth), (depth < 3 ? Blocks.AIR : Blocks.WATER).defaultBlockState(), 3);
        }
        shore(level, mouth.below(5));
        level.setBlock(mouth, SettlerModule.WELL.get().defaultBlockState(), 3);
    }

    /** 靠什么过活：麦田、羊圈、原木垛，看它出产什么，各来一处。 */
    private static void livelihood(ServerLevel level, BlockPos plaza, List<String> goods, List<BoundingBox> taken, RandomSource random) {
        List<BlockPos> corners = new ArrayList<>();
        for (int x : new int[] {-17, 0, 17}) {
            for (int z : new int[] {-17, 0, 17}) {
                if (free(taken, around(plaza.offset(x, 0, z), 6, 4))) corners.add(plaza.offset(x, 0, z));
            }
        }
        net.minecraft.Util.shuffle(corners, random);
        int next = 0;
        if (next < corners.size() && (goods.contains(Towns.FARM_GOOD) || goods.contains("trtr:millet") || goods.contains("trtr:flax_fiber"))) {
            field(level, plaza, corners.get(next++), random);
        }
        if (next < corners.size() && (goods.contains("minecraft:white_wool") || goods.contains("minecraft:leather") || goods.contains("trtr:cheese"))) {
            pen(level, plaza, corners.get(next++), goods.contains("minecraft:white_wool") ? EntityType.SHEEP : EntityType.COW);
        }
        Block log = goods.contains("minecraft:spruce_log") ? Blocks.SPRUCE_LOG
                : goods.contains("minecraft:oak_log") || goods.contains("minecraft:charcoal") ? Blocks.OAK_LOG : null;
        if (log != null && next < corners.size()) {
            for (int x = 0; x < 3; x++) {
                BlockPos at = ground(level, corners.get(next).offset(x, 0, 1)).north();
                if (!level.getFluidState(at.below()).isEmpty()) continue;
                BlockState lying = log.defaultBlockState().setValue(RotatedPillarBlock.AXIS, Direction.Axis.Z);
                for (int z = 0; z < 3; z++) {
                    clear(level, at.offset(0, 0, z), 1);
                    fill(level, at.offset(0, -1, z));
                    for (int y = 0; y <= (x == 1 ? 1 : 0); y++) level.setBlock(at.offset(0, y, z), lying, 3);
                }
            }
        }
    }

    private static void field(ServerLevel level, BlockPos plaza, BlockPos corner, RandomSource random) {
        BlockPos middle = ground(level, corner);
        if (Math.abs(middle.getY() - plaza.getY()) > MAX_STEP || !level.getFluidState(middle.below()).isEmpty()) return;
        for (int x = -4; x <= 4; x++) {
            for (int z = -2; z <= 2; z++) {
                BlockPos at = middle.offset(x, 0, z);
                fill(level, at.below(2));
                clear(level, at, 2);
                if (z == 0) {
                    level.setBlock(at.below(), Blocks.WATER.defaultBlockState(), 3);
                    continue;
                }
                level.setBlock(at.below(), Blocks.FARMLAND.defaultBlockState().setValue(FarmBlock.MOISTURE, 7), 3);
            }
        }
        // The crop goes in last and quietly: in ground just dug out of a slope the daylight is a tick behind, and in the dark it would pop off.
        for (int x = -4; x <= 4; x++) {
            for (int z = -2; z <= 2; z++) {
                if (z == 0) continue;
                level.setBlock(middle.offset(x, 0, z), ((net.minecraft.world.level.block.CropBlock) Blocks.WHEAT).getStateForAge(3 + random.nextInt(5)),
                        Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
            }
        }
        // a bank round it, so that the ditch does not run out over lower ground
        for (int x = -5; x <= 5; x++) {
            for (int z = -3; z <= 3; z++) {
                if (Math.abs(x) == 5 || Math.abs(z) == 3) fill(level, middle.offset(x, -1, z));
            }
        }
    }

    private static void pen(ServerLevel level, BlockPos plaza, BlockPos corner, EntityType<? extends Mob> kind) {
        BlockPos middle = ground(level, corner);
        if (Math.abs(middle.getY() - plaza.getY()) > MAX_STEP || !level.getFluidState(middle.below()).isEmpty()) return;
        for (int x = -3; x <= 3; x++) {
            for (int z = -3; z <= 3; z++) {
                BlockPos at = middle.offset(x, 0, z);
                clear(level, at, 2);
                fill(level, at.below());
            }
        }
        for (int x = -3; x <= 3; x++) {
            for (int z = -3; z <= 3; z++) {
                if (Math.abs(x) != 3 && Math.abs(z) != 3) continue;
                BlockPos at = middle.offset(x, 0, z);
                BlockState post = x == 0 && z == -3 ? Blocks.OAK_FENCE_GATE.defaultBlockState() : Blocks.OAK_FENCE.defaultBlockState();
                level.setBlock(at, Block.updateFromNeighbourShapes(post, level, at), 3);
            }
        }
        for (int head = 0; head < 3; head++) {
            Mob animal = kind.create(level);
            if (animal == null) continue;
            animal.moveTo(middle.getX() + head - 0.5, middle.getY(), middle.getZ() + 0.5, 90 * head, 0);
            animal.setPersistenceRequired();
            level.addFreshEntity(animal);
        }
    }

    private Village() {}
}
