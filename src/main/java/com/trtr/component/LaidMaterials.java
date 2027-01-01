package com.trtr.component;

import java.util.List;
import java.util.function.Supplier;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import com.trtr.TRTR;
import com.trtr.TRTRComponents;
import com.trtr.module.Module;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.attachment.AttachmentType;
import net.neoforged.neoforge.event.level.BlockDropsEvent;
import net.neoforged.neoforge.event.level.BlockEvent;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.registries.NeoForgeRegistries;

/**
 * 砌进去的料拆下来还是那块料：铜块、钢梁、铸铁管这些没有方块实体的方块，带着成分放下时记在区块上，挖起来原样写回掉落物；
 * 有方块实体的（铁砧）原版已经替它存着放下时的组件，这里只管写回去。没有成分的不记，所以只花真正带着料的那几块的地方。
 */
@Module
@EventBusSubscriber(modid = TRTR.MODID)
public final class LaidMaterials {
    private record Laid(long pos, Item item, Composition composition) {
        static final Codec<Laid> CODEC = RecordCodecBuilder.create(instance -> instance.group(
                Codec.LONG.fieldOf("pos").forGetter(Laid::pos),
                BuiltInRegistries.ITEM.byNameCodec().fieldOf("item").forGetter(Laid::item),
                Composition.CODEC.fieldOf("composition").forGetter(Laid::composition)).apply(instance, Laid::new));
    }

    /** 一个区块里砌着的料。 */
    public static final class Blocks {
        static final Codec<Blocks> CODEC = Laid.CODEC.listOf().xmap(Blocks::new, blocks -> List.copyOf(blocks.laid.values()));

        private final Long2ObjectOpenHashMap<Laid> laid = new Long2ObjectOpenHashMap<>();

        Blocks() {}

        private Blocks(List<Laid> all) {
            for (Laid one : all) laid.put(one.pos(), one);
        }
    }

    private static final DeferredRegister<AttachmentType<?>> ATTACHMENTS = DeferredRegister.create(NeoForgeRegistries.ATTACHMENT_TYPES, TRTR.MODID);
    private static final Supplier<AttachmentType<Blocks>> LAID = ATTACHMENTS.register("laid_materials",
            () -> AttachmentType.builder(() -> new Blocks()).serialize(Blocks.CODEC, blocks -> !blocks.laid.isEmpty()).build());

    public static void init(IEventBus modBus) {
        ATTACHMENTS.register(modBus);
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onPlace(BlockEvent.EntityPlaceEvent event) {
        if (event.getLevel().isClientSide()) return;
        take(event.getLevel(), event.getPos()); // 这一格从前砌过什么已经不作数了
        if (!(event.getEntity() instanceof Player player) || event.getPlacedBlock().hasBlockEntity()) return;
        Item item = event.getPlacedBlock().getBlock().asItem();
        for (InteractionHand hand : InteractionHand.values()) {
            ItemStack held = player.getItemInHand(hand);
            Composition composition = held.is(item) ? held.get(TRTRComponents.COMPOSITION.get()) : null;
            if (composition == null) continue;
            ChunkAccess chunk = event.getLevel().getChunk(event.getPos());
            chunk.getData(LAID).laid.put(event.getPos().asLong(), new Laid(event.getPos().asLong(), item, composition));
            chunk.setUnsaved(true);
            return;
        }
    }

    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void onDrops(BlockDropsEvent event) {
        Laid laid = take(event.getLevel(), event.getPos());
        Composition composition = laid != null ? laid.composition()
                : event.getBlockEntity() != null ? event.getBlockEntity().components().get(TRTRComponents.COMPOSITION.get()) : null;
        // A machine comes up with the record of its parts and of what use has made of its bearing (com.trtr.fit).
        var carried = event.getBlockEntity() == null ? net.minecraft.core.component.DataComponentMap.EMPTY : event.getBlockEntity().collectComponents();
        var built = carried.get(com.trtr.fit.FitModule.BUILT_OF.get());
        if (composition == null && built == null) return;
        Item item = laid != null ? laid.item() : event.getState().getBlock().asItem();
        for (var drop : event.getDrops()) {
            if (!drop.getItem().is(item)) continue;
            if (composition != null && !drop.getItem().has(TRTRComponents.COMPOSITION.get())) drop.getItem().set(TRTRComponents.COMPOSITION.get(), composition);
            if (built != null) {
                drop.getItem().set(com.trtr.fit.FitModule.BUILT_OF.get(), built);
                drop.getItem().set(com.trtr.fit.FitModule.WORN.get(), carried.get(com.trtr.fit.FitModule.WORN.get()));
            }
        }
    }

    private static Laid take(LevelAccessor level, BlockPos pos) {
        ChunkAccess chunk = level.getChunk(pos);
        if (!chunk.hasData(LAID)) return null;
        Laid laid = chunk.getData(LAID).laid.remove(pos.asLong());
        if (laid != null) chunk.setUnsaved(true);
        return laid;
    }

    private LaidMaterials() {}
}
