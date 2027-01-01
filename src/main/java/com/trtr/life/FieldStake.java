package com.trtr.life;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;

import com.trtr.TRTR;
import com.trtr.TRTRBlockEntities;
import com.trtr.TRTRBlocks;
import com.trtr.TRTRItems;
import com.trtr.process.Nutrients;
import com.trtr.process.SoilRules;
import it.unimi.dsi.fastutil.longs.Long2IntOpenHashMap;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.network.Filterable;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.LecternMenu;
import net.minecraft.world.inventory.SimpleContainerData;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.WrittenBookContent;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.CropBlock;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredItem;

/**
 * 田头牌（docs/020 轮作）：插在地头，自己记账。每块地的收成记到离它最近的那块牌上：哪几天收的、什么庄稼、几块地、
 * 每块出多少、收的时候叶子什么样、上一茬到这一茬之间施了什么。两块试验田各插一块牌，翻开就能并排比。
 *
 * <p>照着次序拿种子点牌子，就排下了轮作的顺序：农夫照它换茬，玩家翻开看下一茬该种什么。
 */
public final class FieldStake extends Block implements EntityBlock {
    /** 这么远以内的地归它，还有更近的牌就归更近的。 */
    public static final int RANGE = 16;
    private static final VoxelShape SHAPE = Block.box(3, 0, 6, 13, 15, 9);

    public static final DeferredBlock<FieldStake> BLOCK = TRTRBlocks.BLOCKS.register("field_stake", () -> new FieldStake(
            BlockBehaviour.Properties.of().mapColor(MapColor.WOOD).strength(1.0F).sound(SoundType.WOOD).noOcclusion().noCollission()));
    public static final DeferredItem<BlockItem> ITEM = TRTRItems.ITEMS.registerSimpleBlockItem(BLOCK);
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<Ledger>> ENTITY =
            TRTRBlockEntities.TYPES.register("field_stake", () -> BlockEntityType.Builder.of(Ledger::new, BLOCK.get()).build(null));

    private FieldStake(Properties properties) {
        super(properties);
    }

    static void init() {}

    /** 一茬的账。 */
    private static final class Entry {
        final String crop;
        final long first;
        long last;
        int plots;
        double grown;
        final Map<String, Integer> pieces = new TreeMap<>();
        final Map<String, Integer> leaves = new TreeMap<>();
        Nutrients fed = Nutrients.NONE;
        /** 这一茬已经收过的地；同一块地再收就是下一茬了。只在收的那几天用得着。 */
        final LongOpenHashSet reaped = new LongOpenHashSet();

        Entry(String crop, long day) {
            this.crop = crop;
            first = day;
            last = day;
        }
    }

    /** 牌子上的账和轮作次序。 */
    public static final class Ledger extends BlockEntity {
        private final List<Entry> entries = new ArrayList<>();
        private final List<String> plan = new ArrayList<>();
        /** 每块地轮到次序里的第几茬。 */
        private final Long2IntOpenHashMap turn = new Long2IntOpenHashMap();
        private Nutrients fed = Nutrients.NONE;

        public Ledger(BlockPos pos, BlockState state) {
            super(ENTITY.get(), pos, state);
        }

        private void reaped(BlockPos plot, String crop, List<ItemStack> kept, double grown, String leaf, long day) {
            Entry open = null;
            for (Entry entry : entries) {
                if (entry.crop.equals(crop) && day - entry.last <= SoilRules.SEASON_DAYS && !entry.reaped.contains(plot.asLong())) open = entry;
            }
            if (open == null) {
                open = new Entry(crop, day);
                open.fed = fed;
                fed = Nutrients.NONE;
                entries.add(open);
            }
            open.last = day;
            open.plots++;
            open.grown += grown;
            open.reaped.add(plot.asLong());
            for (ItemStack stack : kept) open.pieces.merge(BuiltInRegistries.ITEM.getKey(stack.getItem()).toString(), stack.getCount(), Integer::sum);
            open.leaves.merge(leaf, 1, Integer::sum);
            int at = plan.isEmpty() ? -1 : Math.floorMod(turn.get(plot.asLong()), plan.size());
            for (int step = 0; at >= 0 && step < plan.size(); step++) {
                int next = (at + step) % plan.size();
                if (!plan.get(next).equals(crop.split("#")[0])) continue;
                turn.put(plot.asLong(), (next + 1) % plan.size());
                break;
            }
            setChanged();
        }

        /** 收了几茬、第 i 茬每块地平均长到几成（测试、比较用）。 */
        public int crops() {
            return entries.size();
        }

        public double grown(int i) {
            return entries.get(i).grown / entries.get(i).plots;
        }

        public int plots(int i) {
            return entries.get(i).plots;
        }

        /** 翻开看到的每一页。 */
        public List<Component> pages() {
            List<Component> pages = new ArrayList<>();
            MutableComponent title = Component.translatable("book.trtr.field_stake.title", worldPosition.getX(), worldPosition.getZ());
            title.append("\n\n");
            if (plan.isEmpty()) title.append(Component.translatable("book.trtr.field_stake.no_plan"));
            else {
                title.append(Component.translatable("book.trtr.field_stake.plan"));
                for (String crop : plan) title.append("\n· ").append(name(crop));
            }
            pages.add(title);
            for (int i = entries.size() - 1; i >= 0; i--) { // the latest first
                Entry entry = entries.get(i);
                MutableComponent page = Component.translatable("book.trtr.field_stake.crop", entry.first, entry.last, name(entry.crop), entry.plots).append("\n\n");
                page.append(Component.translatable("book.trtr.field_stake.each"));
                entry.pieces.forEach((item, count) -> page.append("\n· ").append(Component.translatable(
                        BuiltInRegistries.ITEM.get(ResourceLocation.parse(item)).getDescriptionId())).append(String.format(Locale.ROOT, " %.1f", count / (double) entry.plots)));
                entry.leaves.forEach((leaf, count) -> page.append("\n").append(Component.translatable("book.trtr.field_stake.leaf",
                        Component.translatable("sense.trtr.soil.leaf." + leaf), count)));
                if (!entry.fed.isEmpty()) {
                    page.append("\n\n").append(Component.translatable("book.trtr.field_stake.fed", String.format(Locale.ROOT, "%.1f", entry.fed.n()),
                            String.format(Locale.ROOT, "%.2f", entry.fed.p()), String.format(Locale.ROOT, "%.1f", entry.fed.k())));
                }
                pages.add(page);
            }
            return pages;
        }

        @Override
        protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
            super.saveAdditional(tag, registries);
            ListTag list = new ListTag();
            for (Entry entry : entries) {
                CompoundTag each = new CompoundTag();
                each.putString("crop", entry.crop);
                each.putLong("first", entry.first);
                each.putLong("last", entry.last);
                each.putInt("plots", entry.plots);
                each.putDouble("grown", entry.grown);
                each.put("pieces", counts(entry.pieces));
                each.put("leaves", counts(entry.leaves));
                each.put("fed", nutrients(entry.fed));
                each.putLongArray("reaped", entry.reaped.toLongArray());
                list.add(each);
            }
            tag.put("entries", list);
            ListTag order = new ListTag();
            plan.forEach(crop -> order.add(StringTag.valueOf(crop)));
            tag.put("plan", order);
            tag.putLongArray("turn_at", turn.keySet().toLongArray());
            tag.putIntArray("turn", turn.values().toIntArray());
            tag.put("fed", nutrients(fed));
        }

        @Override
        protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
            super.loadAdditional(tag, registries);
            entries.clear();
            for (Tag each : tag.getList("entries", Tag.TAG_COMPOUND)) {
                CompoundTag in = (CompoundTag) each;
                Entry entry = new Entry(in.getString("crop"), in.getLong("first"));
                entry.last = in.getLong("last");
                entry.plots = Math.max(1, in.getInt("plots"));
                entry.grown = in.getDouble("grown");
                in.getCompound("pieces").getAllKeys().forEach(key -> entry.pieces.put(key, in.getCompound("pieces").getInt(key)));
                in.getCompound("leaves").getAllKeys().forEach(key -> entry.leaves.put(key, in.getCompound("leaves").getInt(key)));
                entry.fed = nutrients(in.getCompound("fed"));
                for (long plot : in.getLongArray("reaped")) entry.reaped.add(plot);
                entries.add(entry);
            }
            plan.clear();
            for (Tag each : tag.getList("plan", Tag.TAG_STRING)) plan.add(each.getAsString());
            turn.clear();
            long[] at = tag.getLongArray("turn_at");
            int[] step = tag.getIntArray("turn");
            for (int i = 0; i < Math.min(at.length, step.length); i++) turn.put(at[i], step[i]);
            fed = nutrients(tag.getCompound("fed"));
        }

        private static CompoundTag counts(Map<String, Integer> map) {
            CompoundTag tag = new CompoundTag();
            map.forEach(tag::putInt);
            return tag;
        }

        private static CompoundTag nutrients(Nutrients amount) {
            CompoundTag tag = new CompoundTag();
            tag.putDouble("n", amount.n());
            tag.putDouble("p", amount.p());
            tag.putDouble("k", amount.k());
            return tag;
        }

        private static Nutrients nutrients(CompoundTag tag) {
            return new Nutrients(tag.getDouble("n"), tag.getDouble("p"), tag.getDouble("k"));
        }
    }

    /** 庄稼的名字；自己留的种后面说明它长什么样。 */
    private static Component name(String crop) {
        String[] parts = crop.split("#");
        MutableComponent name = Component.translatable(BuiltInRegistries.BLOCK.get(ResourceLocation.parse(parts[0])).getDescriptionId());
        Component strain = parts.length > 1 ? SoilEvents.describe(com.trtr.process.Strain.parse(parts[1])) : null;
        return strain == null ? name : Component.translatable("book.trtr.field_stake.strain", name, strain);
    }

    // ---- 田里的人和机器来说一声

    /** 管这块地的那块牌；附近没有返回 null。 */
    public static Ledger of(ServerLevel level, BlockPos plot) {
        List<Ledger> near = new ArrayList<>();
        for (int x = plot.getX() - RANGE >> 4; x <= plot.getX() + RANGE >> 4; x++) {
            for (int z = plot.getZ() - RANGE >> 4; z <= plot.getZ() + RANGE >> 4; z++) {
                LevelChunk chunk = level.getChunkSource().getChunkNow(x, z);
                if (chunk == null) continue;
                for (BlockEntity entity : chunk.getBlockEntities().values()) {
                    if (entity instanceof Ledger ledger && entity.getBlockPos().closerThan(plot, RANGE + 0.5)) near.add(ledger);
                }
            }
        }
        return near.stream().min(Comparator.comparingDouble(ledger -> ledger.getBlockPos().distSqr(plot))).orElse(null);
    }

    /** 收了一块地。叶子的样子照收割前那一刻看。 */
    static void record(ServerLevel level, BlockPos plot, BlockState crop, List<ItemStack> kept, double grown) {
        Ledger ledger = of(level, plot);
        if (ledger == null) return;
        String strain = crop.getBlock() instanceof CropBlock ? Soils.get(level, plot).strain() : "";
        String name = BuiltInRegistries.BLOCK.getKey(crop.getBlock()) + (strain.isEmpty() ? "" : "#" + strain);
        ledger.reaped(plot, name, kept, grown,
                FieldLooks.look(level, plot, crop).leaf().key(), Perishables.today(level));
    }

    /** 在这块地上撒了一件肥料。 */
    static void fed(ServerLevel level, BlockPos plot, Nutrients dose) {
        Ledger ledger = of(level, plot);
        if (ledger == null || dose.isEmpty()) return;
        ledger.fed = ledger.fed.plus(dose);
        ledger.setChanged();
    }

    /** 照牌子上的次序，这块地下一茬该种哪种作物方块；没排次序返回 null。 */
    public static Block next(ServerLevel level, BlockPos plot) {
        Ledger ledger = of(level, plot);
        if (ledger == null || ledger.plan.isEmpty()) return null;
        return BuiltInRegistries.BLOCK.get(ResourceLocation.parse(ledger.plan.get(Math.floorMod(ledger.turn.get(plot.asLong()), ledger.plan.size()))));
    }

    // ---- 方块

    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new Ledger(pos, state);
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return SHAPE;
    }

    /** 拿种子点：排进轮作的次序，种子不用掉。 */
    @Override
    protected ItemInteractionResult useItemOn(ItemStack stack, BlockState state, Level level, BlockPos pos, Player player, InteractionHand hand, BlockHitResult hit) {
        if (!(stack.getItem() instanceof BlockItem seed) || !(seed.getBlock() instanceof CropBlock) || !LifeBlocks.allowed(player, level, pos)) {
            return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
        }
        if (level.getBlockEntity(pos) instanceof Ledger ledger && !level.isClientSide()) {
            ledger.plan.add(BuiltInRegistries.BLOCK.getKey(seed.getBlock()).toString());
            ledger.setChanged();
            player.displayClientMessage(order(ledger), true);
        }
        return ItemInteractionResult.sidedSuccess(level.isClientSide());
    }

    private static Component order(Ledger ledger) {
        MutableComponent text = Component.empty();
        for (String crop : ledger.plan) text = text.getSiblings().isEmpty() ? text.append(name(crop)) : text.append(" → ").append(name(crop));
        return text;
    }

    /** 空手翻开；蹲下空手抹掉次序。 */
    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        if (!(level.getBlockEntity(pos) instanceof Ledger ledger)) return InteractionResult.PASS;
        if (level.isClientSide()) return InteractionResult.SUCCESS;
        if (player.isShiftKeyDown() && !ledger.plan.isEmpty() && LifeBlocks.allowed(player, level, pos)) {
            ledger.plan.clear();
            ledger.turn.clear();
            ledger.setChanged();
            player.displayClientMessage(Component.translatable("message.trtr.field_stake_cleared"), true);
            return InteractionResult.SUCCESS;
        }
        ItemStack book = new ItemStack(Items.WRITTEN_BOOK);
        book.set(DataComponents.WRITTEN_BOOK_CONTENT, new WrittenBookContent(Filterable.passThrough("Field"), TRTR.MODID, 0,
                ledger.pages().stream().map(Filterable::passThrough).toList(), true));
        // The lectern's own screen turns the pages; the book is only there to be read.
        SimpleContainer shown = new SimpleContainer(book) {
            @Override
            public ItemStack removeItemNoUpdate(int slot) {
                return ItemStack.EMPTY;
            }
        };
        player.openMenu(new SimpleMenuProvider((id, inventory, reader) -> new LecternMenu(id, shown, new SimpleContainerData(1)), state.getBlock().getName()));
        return InteractionResult.SUCCESS;
    }
}
