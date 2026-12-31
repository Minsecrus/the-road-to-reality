package com.trtr.showcase;

import java.io.Reader;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.function.Consumer;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.logging.LogUtils;
import com.trtr.TRTR;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.commands.arguments.blocks.BlockStateParser;
import net.minecraft.locale.Language;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.TicketType;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.Property;
import net.minecraft.world.phys.AABB;
import org.slf4j.Logger;

/**
 * The exhibition (docs/035): one street, one hall per era. Each hall shows every block of its modules (the block
 * itself, and one small sample per distinct appearance), every item in a labelled frame, and behind them the working
 * rigs. Built by {@code /trtr showcase build}; server side only, deterministic, and safe to run again: a hall is
 * cleared within its own plot and rebuilt, nothing outside the plots is touched.
 */
public final class Showcase {
    public static final int LAYOUT_VERSION = 3;
    /** Plot of a hall: along the street, away from it, and the height that is cleared. */
    public static final int WIDTH = 48;
    public static final int DEPTH = 128;
    public static final int HEIGHT = 24;
    public static final int GAP = 4;
    public static final int STREET_HALF = 3;
    /** Hall slots kept free at the end of the street, on both sides, for content that is registered later. */
    public static final int RESERVED_SLOTS = 3;
    /** Free ground between the gallery and the first row of rigs. */
    public static final int RIG_GAP = 2;
    /** Half the width of the gate of a hall, between its pillars. */
    private static final int GATE_HALF = 4;
    /** A block with more other appearances than this is shown as a field of samples, this many to a row. */
    private static final int FIELD_FROM = 16;
    private static final int FIELD_COLUMNS = 20;
    private static final java.util.Set<String> CONNECTIONS = java.util.Set.of("north", "south", "east", "west", "up", "down");
    private static final long LOAD_TIMEOUT_NANOS = 120_000_000_000L;
    private static final Logger LOGGER = LogUtils.getLogger();
    private static final TicketType<ChunkPos> TICKET = TicketType.create("trtr_showcase", Comparator.comparingLong(ChunkPos::toLong));

    public enum Mode { BUILD, UPDATE, RESET }

    /** What a hall holds. */
    public record Contents(List<Block> blocks, List<Item> items) {}

    /** Outcome of one run of the builder. */
    public static final class Report {
        public final Map<Hall, int[]> halls = new EnumMap<>(Hall.class); // blocks, samples, items, rigs
        public final List<String> problems = new ArrayList<>();
        public final List<String> rebuilt = new ArrayList<>();
        public int blocks, samples, items, rigs;
    }

    // ---- what goes where

    public static Map<Hall, Contents> catalog() {
        Map<Object, String> owners = Owners.scan();
        Map<Hall, Contents> catalog = new EnumMap<>(Hall.class);
        for (Hall hall : Hall.values()) catalog.put(hall, new Contents(new ArrayList<>(), new ArrayList<>()));
        for (var entry : new TreeMap<>(ids(BuiltInRegistries.BLOCK.entrySet())).entrySet()) {
            catalog.get(Hall.of(Owners.moduleOf(entry.getValue(), owners), entry.getKey().getPath())).blocks().add(entry.getValue());
        }
        for (Item item : BuiltInRegistries.ITEM) {
            ResourceLocation id = BuiltInRegistries.ITEM.getKey(item);
            if (!id.getNamespace().equals(TRTR.MODID) || item instanceof BlockItem) continue;
            catalog.get(Hall.of(Owners.moduleOf(item, owners), id.getPath())).items().add(item);
        }
        return catalog;
    }

    private static <T> Map<ResourceLocation, T> ids(Iterable<? extends Map.Entry<? extends net.minecraft.resources.ResourceKey<T>, T>> entries) {
        Map<ResourceLocation, T> map = new LinkedHashMap<>();
        for (var entry : entries) {
            if (entry.getKey().location().getNamespace().equals(TRTR.MODID)) map.put(entry.getKey().location(), entry.getValue());
        }
        return map;
    }

    /** Every registry id a hall shows: blocks, the items of those blocks, and the plain items. */
    public static List<String> idsOf(Contents contents) {
        List<String> ids = new ArrayList<>();
        for (Block block : contents.blocks()) {
            ids.add("block/" + BuiltInRegistries.BLOCK.getKey(block));
            if (block.asItem() != net.minecraft.world.item.Items.AIR) ids.add("item/" + BuiltInRegistries.ITEM.getKey(block.asItem()));
        }
        for (Item item : contents.items()) ids.add("item/" + BuiltInRegistries.ITEM.getKey(item));
        return ids;
    }

    // ---- layout

    public static int slot(Hall hall) {
        return hall.ordinal() / 2;
    }

    public static int side(Hall hall) {
        return hall.ordinal() % 2 == 0 ? 1 : -1;
    }

    public static Stage stage(ServerLevel level, BlockPos origin, Hall hall) {
        int x = origin.getX() + 6 + slot(hall) * (WIDTH + GAP);
        int side = side(hall);
        return new Stage(level, hall, new BlockPos(x, origin.getY(), origin.getZ() + side * (STREET_HALF + 2)), WIDTH, DEPTH, side);
    }

    public static int streetLength() {
        return 6 + ((Hall.values().length + 1) / 2 + RESERVED_SLOTS) * (WIDTH + GAP);
    }

    /** Where a visitor of a hall stands: on the street in front of it. */
    public static BlockPos entrance(BlockPos origin, Hall hall) {
        return new BlockPos(origin.getX() + 6 + slot(hall) * (WIDTH + GAP) + WIDTH / 2, origin.getY(), origin.getZ());
    }

    public static AABB bounds(BlockPos origin) {
        int reach = STREET_HALF + 2 + DEPTH;
        return new AABB(origin.getX() - 8, origin.getY() - 4, origin.getZ() - reach, origin.getX() + streetLength() + 1,
                origin.getY() + HEIGHT, origin.getZ() + reach + 1);
    }

    // ---- the job: load, wait for the entities of the plots, build one hall a tick

    private static Job current;

    public static boolean busy() {
        return current != null;
    }

    public static boolean start(ServerLevel level, BlockPos origin, Mode mode, Hall only, boolean keepLoaded, Consumer<Report> done) {
        if (current != null) return false;
        current = new Job(level, origin, mode, only, keepLoaded, done);
        return true;
    }

    static void tick() {
        if (current == null) return;
        Job job = current;
        try {
            if (job.tick()) {
                current = null;
                job.finish();
            }
        } catch (RuntimeException error) {
            current = null;
            job.report.problems.add("builder: " + error);
            LOGGER.error("TRTR showcase: the builder failed", error);
            job.finish();
        }
    }

    private static final List<ChunkPos> held = new ArrayList<>();
    private static ServerLevel heldLevel;

    /** Lets go of the chunks a job with keepLoaded held. */
    public static void release() {
        if (heldLevel != null) {
            for (ChunkPos chunk : held) heldLevel.getChunkSource().removeRegionTicket(TICKET, chunk, 2, chunk, true);
        }
        held.clear();
        heldLevel = null;
    }

    static void keepAwake() {
        if (heldLevel != null) heldLevel.resetEmptyTime();
    }

    private static final class Job {
        final ServerLevel level;
        final BlockPos origin;
        final Mode mode;
        final boolean keepLoaded;
        final Consumer<Report> done;
        final Report report = new Report();
        final List<ChunkPos> chunks = new ArrayList<>();
        final List<Hall> queue = new ArrayList<>();
        final Map<Hall, Contents> catalog = catalog();
        final Map<String, List<BlockState>> appearances;
        final long startedAt = System.nanoTime();
        int waited;
        boolean warned;
        boolean streetDone;

        Job(ServerLevel level, BlockPos origin, Mode mode, Hall only, boolean keepLoaded, Consumer<Report> done) {
            this.level = level;
            this.origin = origin;
            this.mode = mode;
            this.keepLoaded = keepLoaded;
            this.done = done;
            this.appearances = loadAppearances(level);
            ShowcaseData data = ShowcaseData.get(level);
            boolean relaid = data.layoutVersion() != LAYOUT_VERSION || data.origin() == null || !data.origin().equals(origin);
            for (Hall hall : Hall.values()) {
                if (only != null && hall != only) continue;
                boolean changed = !idsOf(catalog.get(hall)).equals(data.hallIds(hall));
                if (mode != Mode.UPDATE || relaid || changed) queue.add(hall);
            }
            AABB area = bounds(origin);
            for (int cx = ((int) area.minX) >> 4; cx <= ((int) area.maxX) >> 4; cx++) {
                for (int cz = ((int) area.minZ) >> 4; cz <= ((int) area.maxZ) >> 4; cz++) chunks.add(new ChunkPos(cx, cz));
            }
            release();
            for (ChunkPos chunk : chunks) level.getChunkSource().addRegionTicket(TICKET, chunk, 2, chunk, true);
            held.addAll(chunks);
            heldLevel = level;
        }

        boolean tick() {
            level.resetEmptyTime();
            if (waited++ < 2) return false;
            // Entities put into a chunk whose own entities are not read in yet stay hidden, and the old displays of a hall
            // could not be cleared: wait for every plot. By the clock, not by ticks: a server that does not pace its ticks
            // (the game test server) gets through thousands of them while the chunks are still being made.
            if (System.nanoTime() - startedAt < LOAD_TIMEOUT_NANOS) {
                for (ChunkPos chunk : chunks) {
                    if (!level.areEntitiesLoaded(chunk.toLong()) || !level.getChunkSource().hasChunk(chunk.x, chunk.z)) {
                        try {
                            Thread.sleep(5);
                        } catch (InterruptedException interrupted) {
                            Thread.currentThread().interrupt();
                        }
                        return false;
                    }
                }
            } else if (!warned) {
                warned = true;
                report.problems.add("builder: the plots were not all loaded after two minutes; building anyway");
            }
            ShowcaseData data = ShowcaseData.get(level);
            if (!streetDone) {
                streetDone = true;
                data.setOrigin(origin);
                data.setLayoutVersion(LAYOUT_VERSION);
                street(level, origin, catalog);
                return false;
            }
            if (queue.isEmpty()) return true;
            Hall hall = queue.removeFirst();
            buildHall(stage(level, origin, hall), catalog.get(hall), appearances, data, report);
            report.rebuilt.add(hall.key());
            return queue.isEmpty();
        }

        void finish() {
            ShowcaseData data = ShowcaseData.get(level);
            data.exhibited().clear();
            for (Hall hall : Hall.values()) data.exhibited().addAll(data.hallIds(hall));
            data.setDirty();
            Map<net.minecraft.world.phys.Vec3, Integer> signs = new java.util.HashMap<>();
            for (var sign : level.getEntitiesOfClass(net.minecraft.world.entity.Display.TextDisplay.class, bounds(origin))) {
                signs.merge(sign.position(), 1, Integer::sum);
            }
            long piled = signs.values().stream().filter(count -> count > 1).count();
            if (piled > 0) report.problems.add("signs: more than one in the same place, " + piled + " place(s)");
            if (!keepLoaded) release();
            LOGGER.info("TRTR showcase: {} at {} rebuilt {} hall(s): {} blocks, {} state samples, {} items, {} rigs, {} problem(s)",
                    mode, origin.toShortString(), report.rebuilt.size(), report.blocks, report.samples, report.items, report.rigs,
                    report.problems.size());
            for (String problem : report.problems) LOGGER.warn("TRTR showcase problem: {}", problem);
            done.accept(report);
        }
    }

    /** Distinct appearances per block, written by the client check (scripts/generate_x_showcase_data.py). */
    private static Map<String, List<BlockState>> loadAppearances(ServerLevel level) {
        Map<String, List<BlockState>> result = new LinkedHashMap<>();
        var resource = level.getServer().getResourceManager()
                .getResource(ResourceLocation.fromNamespaceAndPath(TRTR.MODID, "trtr/showcase/appearances.json"));
        if (resource.isEmpty()) return result;
        try (Reader reader = resource.get().openAsReader()) {
            JsonObject root = JsonParser.parseReader(reader).getAsJsonObject();
            var lookup = level.holderLookup(Registries.BLOCK);
            for (var entry : root.entrySet()) {
                List<BlockState> states = new ArrayList<>();
                for (JsonElement element : entry.getValue().getAsJsonArray()) {
                    try {
                        states.add(BlockStateParser.parseForBlock(lookup, element.getAsString(), false).blockState());
                    } catch (Exception stale) {
                        // a state that no longer exists: the block falls back to its own properties below
                        states.clear();
                        break;
                    }
                }
                if (!states.isEmpty()) result.put(entry.getKey(), states);
            }
        } catch (Exception error) {
            LOGGER.warn("TRTR showcase: could not read the appearance list", error);
        }
        return result;
    }

    /** For a block the appearance list does not know: the default state, and every property varied on its own. */
    private static List<BlockState> guessAppearances(Block block) {
        List<BlockState> states = new ArrayList<>();
        BlockState base = block.defaultBlockState();
        states.add(base);
        for (Property<?> property : block.getStateDefinition().getProperties()) {
            if (property == BlockStateProperties.WATERLOGGED) continue;
            vary(base, property, states);
        }
        return states;
    }

    private static <T extends Comparable<T>> void vary(BlockState base, Property<T> property, List<BlockState> states) {
        for (T value : property.getPossibleValues()) {
            if (!value.equals(base.getValue(property))) states.add(base.setValue(property, value));
        }
    }

    private static String difference(BlockState state, BlockState base, boolean field) {
        StringBuilder text = new StringBuilder();
        for (Property<?> property : state.getProperties()) {
            if (field && CONNECTIONS.contains(property.getName())) continue;
            if (!state.getValue(property).equals(base.getValue(property))) {
                if (!text.isEmpty()) text.append('\n');
                text.append(property.getName()).append('=').append(name(state, property));
            }
        }
        return text.toString();
    }

    private static <T extends Comparable<T>> String name(BlockState state, Property<T> property) {
        return property.getName(state.getValue(property));
    }

    // ---- the street

    private static final BlockState PAVING = Blocks.SMOOTH_STONE.defaultBlockState();
    private static final BlockState WALL = Blocks.SMOOTH_QUARTZ.defaultBlockState();
    private static final BlockState AIR = Blocks.AIR.defaultBlockState();
    private static final String STREET_TAG = Stage.TAG + "_street";

    private static void street(ServerLevel level, BlockPos origin, Map<Hall, Contents> catalog) {
        Stage street = new Stage(level, Hall.ANNEX, origin, 0, 0, 1) {
            @Override public String hallTag() { return STREET_TAG; }
        };
        int length = streetLength();
        // Wide enough to hold the signs over the gates, which stand behind the kerb: a sign has no size, so one on the very
        // edge of the box would be missed and a new one put over it.
        AABB area = new AABB(origin.getX() - 8, origin.getY() - 2, origin.getZ() - STREET_HALF - 4, origin.getX() + length + 1,
                origin.getY() + HEIGHT, origin.getZ() + STREET_HALF + 5);
        for (Entity entity : level.getEntities((Entity) null, area, entity -> entity.getTags().contains(STREET_TAG))) entity.discard();
        for (int x = -6; x <= length; x++) {
            for (int z = -STREET_HALF; z <= STREET_HALF; z++) {
                BlockPos pos = origin.offset(x, -1, z);
                level.setBlock(pos, Math.abs(z) == STREET_HALF ? Blocks.POLISHED_ANDESITE.defaultBlockState() : PAVING, Stage.QUIET);
                for (int y = 0; y < 6; y++) {
                    if (!level.getBlockState(pos.above(y + 1)).isAir()) level.setBlock(pos.above(y + 1), AIR, Stage.QUIET | Block.UPDATE_SUPPRESS_DROPS);
                }
            }
        }
        // Directory at the head of the street: a board, and a book whose lines take the reader to a hall.
        MutableComponent board = Component.translatable("showcase.trtr.title").append("\n")
                .append(Component.translatable("showcase.trtr.directory").withColor(0xFFE08A));
        street.label(origin.getX() - 3.5, origin.getY() + 4.2, origin.getZ() + 0.5, 2.0F, 0xC0101418, board);
        MutableComponent list = Component.empty();
        List<net.minecraft.server.network.Filterable<Component>> pages = new ArrayList<>();
        MutableComponent page = Component.translatable("showcase.trtr.title").append("\n\n");
        int lines = 0;
        for (Hall hall : Hall.values()) {
            Component name = Component.translatable("showcase.trtr.hall." + hall.key());
            list.append(Component.literal((hall.ordinal() + 1) + " ")).append(name).append(hall.ordinal() % 2 == 0 ? "   " : "\n");
            page.append(Component.literal((hall.ordinal() + 1) + ". ").append(name).withStyle(style -> style
                    .withClickEvent(new net.minecraft.network.chat.ClickEvent(net.minecraft.network.chat.ClickEvent.Action.RUN_COMMAND,
                            "/trtr showcase goto " + hall.key())).withUnderlined(true))).append("\n");
            if (++lines % 11 == 0) {
                pages.add(net.minecraft.server.network.Filterable.passThrough(page));
                page = Component.empty();
            }
        }
        if (lines % 11 != 0) pages.add(net.minecraft.server.network.Filterable.passThrough(page));
        street.label(origin.getX() - 3.5, origin.getY() + 1.6, origin.getZ() + 0.5, 0.8F, 0xC0101418, list);
        BlockPos lectern = origin.offset(-2, 0, 2);
        level.setBlock(lectern, Blocks.LECTERN.defaultBlockState().setValue(net.minecraft.world.level.block.LecternBlock.FACING, Direction.EAST), Block.UPDATE_ALL);
        ItemStack book = new ItemStack(net.minecraft.world.item.Items.WRITTEN_BOOK);
        book.set(net.minecraft.core.component.DataComponents.WRITTEN_BOOK_CONTENT, new net.minecraft.world.item.component.WrittenBookContent(
                net.minecraft.server.network.Filterable.passThrough("TRTR Showcase"), "trtr", 0, pages, true));
        net.minecraft.world.level.block.LecternBlock.tryPlaceBook(null, level, lectern, level.getBlockState(lectern), book);
        for (Hall hall : Hall.values()) {
            BlockPos door = entrance(origin, hall);
            int side = side(hall);
            Contents contents = catalog.get(hall);
            if (contents.blocks().isEmpty() && contents.items().isEmpty() && Rigs.of(hall).isEmpty()) {
                street.label(door.getX() + 0.5, door.getY() + 3.0, door.getZ() + 0.5, 1.5F, 0x80101418, Component.translatable("showcase.trtr.reserved"));
                continue;
            }
            MutableComponent title = Component.literal((hall.ordinal() + 1) + " · ").append(Component.translatable("showcase.trtr.hall." + hall.key()))
                    .append("\n").append(Component.translatable("showcase.trtr.hall." + hall.key() + ".hint").withColor(0xFFE08A));
            street.label(door.getX() + 0.5, door.getY() + 5.0, door.getZ() + 0.5 + side * (STREET_HALF + 1.5), 2.2F, 0xC0101418, title);
            street.label(door.getX() + 0.5, door.getY() + 4.2, door.getZ() + 0.5 + side * (STREET_HALF + 1.5), 0.9F, 0x80101418,
                    Component.translatable("showcase.trtr.hall.counts", contents.blocks().size(), contents.items().size(), Rigs.of(hall).size()));
        }
        // Between the plots: a lamp on each kerb and a row of azaleas in the grass behind it.
        for (int slot = 0; slot <= (Hall.values().length + 1) / 2; slot++) {
            for (int z : new int[] {-STREET_HALF, STREET_HALF}) {
                BlockPos post = origin.offset(4 + slot * (WIDTH + GAP), 0, z);
                level.setBlock(post, Blocks.STONE_BRICK_WALL.defaultBlockState(), Block.UPDATE_ALL);
                level.setBlock(post.above(), Blocks.STONE_BRICK_WALL.defaultBlockState(), Block.UPDATE_ALL);
                level.setBlock(post.above(2), Blocks.LANTERN.defaultBlockState(), Block.UPDATE_ALL);
                for (int row = 1; row <= 6; row++) {
                    BlockPos bush = post.offset(0, 0, Integer.signum(z) * (1 + 2 * row));
                    if (level.getBlockState(bush.below()).is(net.minecraft.tags.BlockTags.DIRT)) {
                        level.setBlock(bush, (row % 2 == 0 ? Blocks.AZALEA : Blocks.FLOWERING_AZALEA).defaultBlockState(), Stage.QUIET);
                    }
                }
            }
        }
        for (int slot = 0; slot < RESERVED_SLOTS; slot++) {
            double x = origin.getX() + 6 + ((Hall.values().length + 1) / 2 + slot) * (WIDTH + GAP) + WIDTH / 2.0;
            street.label(x, origin.getY() + 3.0, origin.getZ() + 0.5, 1.5F, 0x80101418, Component.translatable("showcase.trtr.reserved"));
        }
    }

    // ---- one hall

    private static void buildHall(Stage stage, Contents contents, Map<String, List<BlockState>> appearances, ShowcaseData data, Report report) {
        ServerLevel level = stage.level;
        AABB bounds = stage.bounds();
        discardEntities(level, bounds);
        boolean empty = contents.blocks().isEmpty() && contents.items().isEmpty() && Rigs.of(stage.hall).isEmpty();
        BlockState floor = empty ? Blocks.GRASS_BLOCK.defaultBlockState() : stage.hall.era().floor.defaultBlockState();
        for (int u = 0; u < stage.width; u++) {
            for (int v = 0; v < stage.depth; v++) {
                for (int y = HEIGHT - 1; y >= 0; y--) {
                    BlockPos pos = stage.at(u, y, v);
                    if (!level.getBlockState(pos).isAir()) {
                        level.removeBlockEntity(pos);
                        level.setBlock(pos, AIR, Stage.QUIET | Block.UPDATE_SUPPRESS_DROPS);
                    }
                }
                boolean edge = u == 0 || v == 0 || u == stage.width - 1 || v == stage.depth - 1;
                level.removeBlockEntity(stage.at(u, -1, v));
                level.setBlock(stage.at(u, -1, v), edge && !empty ? Blocks.POLISHED_ANDESITE.defaultBlockState() : floor, Stage.QUIET | Block.UPDATE_SUPPRESS_DROPS);
                for (int y = -2; y >= -3; y--) {
                    BlockPos pos = stage.at(u, y, v);
                    if (!level.getBlockState(pos).is(Blocks.BEDROCK) && !level.getBlockState(pos).is(Blocks.STONE)) {
                        level.removeBlockEntity(pos);
                        level.setBlock(pos, Blocks.STONE.defaultBlockState(), Stage.QUIET | Block.UPDATE_SUPPRESS_DROPS);
                    }
                }
            }
        }
        discardEntities(level, bounds);

        int[] counts = new int[4];
        Direction toStreet = stage.side > 0 ? Direction.NORTH : Direction.SOUTH;
        // Blocks: the block itself, then one small sample for each other appearance, flowing along the street. A block
        // with more looks than fit in a row (pipes, valves, wires: one per combination of connections) gets a field:
        // its samples close together in a grid, labelled only where something other than a connection differs.
        int u = 2, v = 3, shown = 0, bandDeep = 3;
        for (Block block : contents.blocks()) {
            ResourceLocation id = BuiltInRegistries.BLOCK.getKey(block);
            List<BlockState> states = appearances.get(id.toString());
            if (states == null) states = guessAppearances(block);
            BlockState base = block.defaultBlockState();
            List<BlockState> samples = new ArrayList<>();
            for (BlockState state : states) {
                if (state != base) samples.add(state);
            }
            boolean field = samples.size() > FIELD_FROM;
            int columns = field ? Math.min(samples.size(), FIELD_COLUMNS) : samples.size();
            int rows = field ? (samples.size() + FIELD_COLUMNS - 1) / FIELD_COLUMNS : 1;
            int need = 2 + columns;
            if (u + need > stage.width - 1) {
                u = 2;
                v += bandDeep;
                bandDeep = 3;
            }
            bandDeep = Math.max(bandDeep, rows + 2);
            BlockPos pos = stage.at(u, 0, v);
            try {
                level.setBlock(pos, base, Stage.QUIET);
            } catch (RuntimeException error) {
                report.problems.add("block " + id + " could not be placed: " + error);
            }
            MutableComponent name = exhibitText(block.getDescriptionId(), id);
            if (field) name.append("\n").append(Component.translatable("showcase.trtr.appearances", samples.size() + 1).withColor(0x9AD0FF));
            stage.label(pos.getX() + 0.5, pos.getY() + (shown++ % 2 == 0 ? 1.25 : 1.95), pos.getZ() + 0.5, 0.4F, 0x90101418, name);
            for (int index = 0; index < samples.size(); index++) {
                BlockPos at = stage.at(u + 1 + index % Math.max(1, columns), 0, v + (field ? index / FIELD_COLUMNS : 0));
                stage.sample(at, samples.get(index), field ? 0.6F : 0.7F);
                String text = difference(samples.get(index), base, field);
                if (!text.isEmpty()) stage.label(at.getX() + 0.5, at.getY() + 0.78, at.getZ() + 0.5, 0.22F, 0x60101418, Component.literal(text));
            }
            counts[0]++;
            counts[1] += samples.size();
            u += need;
        }
        v += bandDeep - 3;
        // Items: frames on low walls that face the street.
        v += 4;
        u = 2;
        boolean wallOpen = false;
        shown = 0;
        int walkFrom = stage.width / 2 - 2, walkTo = stage.width / 2 + 2;
        for (Item item : contents.items()) {
            if (u >= walkFrom && u <= walkTo) u = walkTo + 2; // the walk to the rigs passes through the wall
            if (u + 1 > stage.width - 2) {
                u = 2;
                v += 3;
                wallOpen = false;
            }
            if (!wallOpen) {
                wallOpen = true;
                int end = 2 + (contents.items().size() - shown) * 2 - 1;
                if (end >= walkFrom) end += walkTo + 2 - walkFrom;
                end = Math.min(stage.width - 3, end);
                for (int wu = 1; wu <= end; wu++) {
                    if (wu >= walkFrom && wu <= walkTo) continue;
                    stage.set(stage.at(wu, 0, v), Blocks.SMOOTH_STONE.defaultBlockState());
                    stage.set(stage.at(wu, 1, v), WALL);
                }
            }
            ResourceLocation id = BuiltInRegistries.ITEM.getKey(item);
            ItemStack stack = item.getDefaultInstance();
            BlockPos frame = stage.at(u, 1, v - 1);
            stage.frame(frame, toStreet, stack);
            stage.label(frame.getX() + 0.5, frame.getY() + (shown++ % 2 == 0 ? 1.1 : 1.75), frame.getZ() + 0.5 + stage.side * 0.9, 0.4F, 0x90101418,
                    exhibitText(stack.getDescriptionId(), id));
            counts[2]++;
            u += 2;
        }
        int galleryDepth = v + 2;
        data.setGalleryDepth(stage.hall, galleryDepth);

        // Rigs: packed in rows behind the gallery; a supply chest and a board in front of each.
        data.rigBlocks(stage.hall).clear();
        int ru = 2, rv = galleryDepth + RIG_GAP, rowDeep = 0, used = galleryDepth;
        if (!empty) {
            // A paved walk from the gate to the rigs, and the gate itself on the edge of the plot.
            for (int v0 = 0; v0 < rv - 1; v0++) {
                for (int walk = stage.width / 2 - 1; walk <= stage.width / 2 + 1; walk++) stage.set(stage.at(walk, -1, v0), PAVING);
            }
            Hall.Era era = stage.hall.era();
            for (int gate = -GATE_HALF; gate <= GATE_HALF; gate++) {
                BlockPos foot = stage.at(stage.width / 2 + gate, 0, 0);
                if (Math.abs(gate) == GATE_HALF) {
                    for (int y = 0; y < 4; y++) stage.set(foot.above(y), era.pillar.defaultBlockState());
                }
                stage.set(foot.above(4), era.lintel.defaultBlockState());
            }
        }
        for (Rig.Spec spec : Rigs.of(stage.hall)) {
            int pad = spec.fenced() ? 1 : 0;
            int wide = spec.width() + 2 * pad, deep = spec.deep() + 2 * pad;
            if (ru + wide > stage.width - 2 && ru > 2) {
                ru = 2;
                rv += rowDeep + 4;
                rowDeep = 0;
            }
            if (rv + 2 + deep > stage.depth - 1) {
                report.problems.add("rig " + stage.hall.key() + "/" + spec.name() + ": no room left in the plot");
                continue;
            }
            BlockPos corner = stage.region(ru, rv + 2, deep);
            used = Math.max(used, rv + 2 + deep);
            if (spec.fenced()) {
                for (int x = 0; x < wide; x++) {
                    for (int z = 0; z < deep; z++) {
                        if (x == 0 || z == 0 || x == wide - 1 || z == deep - 1) {
                            if (spec.blast()) {
                                level.setBlock(corner.offset(x, 0, z), Blocks.OBSIDIAN.defaultBlockState(), Block.UPDATE_ALL);
                                level.setBlock(corner.offset(x, 1, z), Blocks.OBSIDIAN.defaultBlockState(), Block.UPDATE_ALL);
                            } else {
                                level.setBlock(corner.offset(x, 0, z), Blocks.OAK_FENCE.defaultBlockState(), Block.UPDATE_ALL);
                            }
                        }
                    }
                }
            }
            Rig rig = new Rig(stage, spec, corner.offset(pad, 0, pad));
            MutableComponent board = Component.translatable("showcase.trtr.rig." + spec.name()).append("\n")
                    .append(Component.translatable("showcase.trtr.rig." + spec.name() + ".hint").withColor(0xFFE08A));
            try {
                spec.recipe().build(rig);
                rig.join();
            } catch (Throwable error) {
                report.problems.add("rig " + stage.hall.key() + "/" + spec.name() + ": " + error);
                LOGGER.warn("TRTR showcase: rig {}/{} failed", stage.hall.key(), spec.name(), error);
                board = board.append("\n").append(Component.translatable("showcase.trtr.failed").withColor(0xFF6060));
            }
            // The footprint itself, as two corner entries without a block: rigs made only of things that are meant to
            // change (plants, hazards) would otherwise have no place on record for the cameras.
            String recorded = spec.fenced() ? "hazard:" + spec.name() : spec.name();
            data.rigBlocks(stage.hall).add(new ShowcaseData.RigBlock(rig.origin.asLong(), "", recorded));
            data.rigBlocks(stage.hall).add(new ShowcaseData.RigBlock(corner.asLong(), "", recorded));
            data.rigBlocks(stage.hall).add(new ShowcaseData.RigBlock(corner.offset(wide - 1, 2, deep - 1).asLong(), "", recorded));
            data.rigBlocks(stage.hall).addAll(rig.blocks.stream()
                    .map(block -> spec.fenced() ? new ShowcaseData.RigBlock(block.pos(), block.block(), "hazard:" + block.rig()) : block).toList());
            BlockPos chest = stage.at(ru, 0, rv);
            if (!rig.supplies.isEmpty()) stage.chest(chest, rig.supplies);
            stage.label(chest.getX() + 0.5 + Math.min(2, wide / 2), chest.getY() + 1.6, chest.getZ() + 0.5, 0.7F,
                    spec.fenced() ? 0xC0601010 : 0xC0101418, board, 340, "left");
            counts[3]++;
            ru += wide + 3;
            rowDeep = Math.max(rowDeep, deep + 2);
        }
        discardDrops(level, bounds);
        // The hall ends behind its last rig; what is left of the plot is lawn, kept for later.
        for (int back = used + 2; back < stage.depth && !empty; back++) {
            for (int across = 0; across < stage.width; across++) {
                stage.set(stage.at(across, -1, back), back == used + 2 ? Blocks.POLISHED_ANDESITE.defaultBlockState() : Blocks.GRASS_BLOCK.defaultBlockState());
            }
        }

        data.hallIds(stage.hall).clear();
        data.hallIds(stage.hall).addAll(idsOf(contents));
        data.setDirty();
        report.halls.put(stage.hall, counts);
        report.blocks += counts[0];
        report.samples += counts[1];
        report.items += counts[2];
        report.rigs += counts[3];
    }

    /**
     * Compares every rig with what was built: a block that is no longer the block that was put down means the rig broke
     * itself (burnt out, exploded, collapsed, was eaten by acid). Hazard pens are expected to change and are skipped.
     */
    public static List<String> audit(ServerLevel level) {
        ShowcaseData data = ShowcaseData.get(level);
        Map<String, Integer> broken = new TreeMap<>();
        Map<String, String> first = new TreeMap<>();
        for (Hall hall : Hall.values()) {
            for (ShowcaseData.RigBlock block : data.rigBlocks(hall)) {
                if (block.rig().startsWith("hazard:") || block.block().isEmpty()) continue;
                BlockPos pos = BlockPos.of(block.pos());
                if (!level.isLoaded(pos)) continue;
                String now = BuiltInRegistries.BLOCK.getKey(level.getBlockState(pos).getBlock()).toString();
                if (now.equals(block.block())) continue;
                String key = hall.key() + "/" + block.rig();
                broken.merge(key, 1, Integer::sum);
                first.putIfAbsent(key, block.block() + " at " + pos.toShortString() + " is now " + now);
            }
        }
        List<String> problems = new ArrayList<>();
        broken.forEach((key, count) -> problems.add(key + ": " + count + " block(s) changed, e.g. " + first.get(key)));
        return problems;
    }

    /** For every rig: how many of its blocks are burning or turning right now ("hall/rig" -> {lit, running}). */
    public static Map<String, int[]> activity(ServerLevel level) {
        ShowcaseData data = ShowcaseData.get(level);
        Map<String, int[]> active = new TreeMap<>();
        for (Hall hall : Hall.values()) {
            for (ShowcaseData.RigBlock block : data.rigBlocks(hall)) {
                BlockPos pos = BlockPos.of(block.pos());
                if (!level.isLoaded(pos) || block.block().isEmpty()) continue;
                BlockState state = level.getBlockState(pos);
                int[] counts = active.computeIfAbsent(hall.key() + "/" + block.rig(), key -> new int[2]);
                if (state.hasProperty(BlockStateProperties.LIT) && state.getValue(BlockStateProperties.LIT)) counts[0]++;
                if (state.hasProperty(com.trtr.block.Looks.RUNNING) && state.getValue(com.trtr.block.Looks.RUNNING)) counts[1]++;
            }
        }
        return active;
    }

    /**
     * What every device of every rig says about itself (the line a player gets by right-clicking it), and whether its
     * masonry is valid: "hall/rig block x,y,z: text". For the headless report.
     */
    public static List<String> statuses(ServerLevel level) {
        List<String> lines = new ArrayList<>();
        ShowcaseData data = ShowcaseData.get(level);
        for (Hall hall : Hall.values()) {
            for (ShowcaseData.RigBlock block : data.rigBlocks(hall)) {
                BlockPos pos = BlockPos.of(block.pos());
                if (!level.isLoaded(pos)) continue;
                var entity = level.getBlockEntity(pos);
                if (entity == null || block.block().isEmpty()) continue;
                StringBuilder text = new StringBuilder();
                for (String name : new String[] {"structureValid", "structureStatus", "status", "describe"}) {
                    try {
                        Object value = entity.getClass().getMethod(name).invoke(entity);
                        if (value instanceof Component component) text.append(' ').append(component.getString());
                        else if (value instanceof Boolean valid) text.append(valid ? " [structure valid]" : " [STRUCTURE INVALID]");
                    } catch (ReflectiveOperationException | RuntimeException none) {
                        // this device has no such line
                    }
                }
                if (entity instanceof com.trtr.power.MechanicalBlockEntity mechanical) {
                    text.append(" [shaft ratio ").append(String.format(java.util.Locale.ROOT, "%.2f", mechanical.ratio())).append(']');
                }
                if (!text.isEmpty()) {
                    lines.add(hall.key() + "/" + block.rig() + " " + block.block().substring(5) + " " + pos.toShortString() + ":" + text);
                }
            }
        }
        return lines;
    }

    /**
     * What every chest, hopper and other item store of every rig holds ("hall/rig block x,y,z: item=count, ..."): the
     * products a line has made, read as counts. Empty stores are listed too, so a line that made nothing shows it.
     */
    public static List<String> stores(ServerLevel level) {
        List<String> lines = new ArrayList<>();
        ShowcaseData data = ShowcaseData.get(level);
        for (Hall hall : Hall.values()) {
            for (ShowcaseData.RigBlock block : data.rigBlocks(hall)) {
                BlockPos pos = BlockPos.of(block.pos());
                if (!level.isLoaded(pos) || block.block().isEmpty()) continue;
                String where = hall.key() + "/" + block.rig() + " " + block.block().replace("minecraft:", "").replace("trtr:", "") + " "
                        + pos.toShortString() + ": ";
                if (level.getBlockEntity(pos) instanceof com.trtr.fluid.GasHolderBlockEntity holder) {
                    lines.add(where + "gas " + amounts(holder.gas()));
                    continue;
                }
                if (level.getBlockEntity(pos) instanceof com.trtr.electric.ElectricFurnaceBlockEntity furnace) {
                    lines.add(where + "in the furnace " + amounts(furnace.furnace().contents()) + "; charge " + furnace.inputs() + "; done " + furnace.outputs());
                    continue;
                }
                if (level.getBlockEntity(pos) instanceof com.trtr.fluid.VesselBlockEntity vessel) {
                    lines.add(where + "dissolved " + amounts(vessel.solution().solutes()) + "; suspended " + amounts(vessel.solution().suspended())
                            + "; on the bottom " + amounts(vessel.sediment()));
                    continue;
                }
                if (!(level.getBlockEntity(pos) instanceof net.minecraft.world.Container container)) continue;
                Map<String, Integer> held = new TreeMap<>();
                for (int slot = 0; slot < container.getContainerSize(); slot++) {
                    ItemStack stack = container.getItem(slot);
                    if (stack.isEmpty()) continue;
                    String name = BuiltInRegistries.ITEM.getKey(stack.getItem()).getPath();
                    // Crystals and metal buttons are one item each whatever they are made of: name the main substance.
                    if (name.equals("crystals") || name.equals("metal_button")) {
                        name += " of " + com.trtr.component.Compositions.of(stack).asMap().entrySet().stream().max(Map.Entry.comparingByValue())
                                .map(entry -> entry.getKey().id()).orElse("nothing");
                    }
                    held.merge(name, stack.getCount(), Integer::sum);
                }
                lines.add(where + (held.isEmpty() ? "empty" : held.toString()));
            }
        }
        return lines;
    }

    /** "hydrogen 30.2, nitrogen 10.0" for a mixture, largest first, in mol. */
    public static String amounts(com.trtr.chem.Mixture mixture) {
        if (mixture.isEmpty()) return "none";
        StringBuilder text = new StringBuilder();
        mixture.asMap().entrySet().stream().sorted((a, b) -> Double.compare(b.getValue(), a.getValue())).forEach(entry -> {
            if (!text.isEmpty()) text.append(", ");
            text.append(entry.getKey().id()).append(' ').append(String.format(java.util.Locale.ROOT, "%.2f", entry.getValue()));
        });
        return text.toString();
    }

    /** Where a rig's own coordinates start (the first thing recorded for it); null when the hall has no such rig. */
    public static BlockPos rigOrigin(ServerLevel level, Hall hall, String name) {
        for (ShowcaseData.RigBlock block : ShowcaseData.get(level).rigBlocks(hall)) {
            if (block.block().isEmpty() && (block.rig().equals(name) || block.rig().equals("hazard:" + name))) return BlockPos.of(block.pos());
        }
        return null;
    }

    /** The box round the blocks of every rig of a hall ("rig" -> {minX, minY, minZ, maxX, maxY, maxZ}), for cameras. */
    public static Map<String, int[]> rigBoxes(ServerLevel level, Hall hall) {
        Map<String, int[]> boxes = new LinkedHashMap<>();
        for (ShowcaseData.RigBlock block : ShowcaseData.get(level).rigBlocks(hall)) {
            BlockPos pos = BlockPos.of(block.pos());
            int[] box = boxes.computeIfAbsent(block.rig(), key -> new int[] {pos.getX(), pos.getY(), pos.getZ(), pos.getX(), pos.getY(), pos.getZ()});
            box[0] = Math.min(box[0], pos.getX());
            box[1] = Math.min(box[1], pos.getY());
            box[2] = Math.min(box[2], pos.getZ());
            box[3] = Math.max(box[3], pos.getX());
            box[4] = Math.max(box[4], pos.getY());
            box[5] = Math.max(box[5], pos.getZ());
        }
        return boxes;
    }

    private static MutableComponent exhibitText(String descriptionId, ResourceLocation id) {
        MutableComponent text = Stage.named(descriptionId, id.toString());
        String hint = "tooltip.trtr." + id.getPath();
        Language language = Language.getInstance();
        if (language.has(hint) && !language.getOrDefault(hint).contains("%")) {
            text.append("\n").append(Component.translatable(hint).withColor(0xC8C8C8));
        }
        return text;
    }

    private static void discardEntities(ServerLevel level, AABB bounds) {
        for (Entity entity : level.getEntities((Entity) null, bounds, entity -> !(entity instanceof Player))) entity.discard();
    }

    private static void discardDrops(ServerLevel level, AABB bounds) {
        for (Entity entity : level.getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class, bounds)) entity.discard();
    }

    private Showcase() {}
}
