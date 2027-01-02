package com.trtr.handwork;

import com.trtr.TRTR;
import com.trtr.TRTRBlockEntities;
import com.trtr.TRTRBlocks;
import com.trtr.TRTRItems;
import com.trtr.interaction.WorkSpots;
import com.trtr.item.SieveItem;
import com.trtr.module.Module;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.level.material.PushReaction;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.UseItemOnBlockEvent;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredItem;
import org.jetbrains.annotations.Nullable;

/** 手工活模块（docs/056「让玩家找到下一个动作」）：碎矿、淘洗、刮皮各有一处看得见的工位，和双手快捷操作同一份计算。 */
@Module
@EventBusSubscriber(modid = TRTR.MODID)
public final class HandworkModule {
    public static final DeferredBlock<OreOnRockBlock> ORE_ON_ROCK = TRTRBlocks.BLOCKS.register("ore_on_rock",
            () -> new OreOnRockBlock(BlockBehaviour.Properties.of().mapColor(MapColor.STONE).strength(0.3F).sound(SoundType.STONE)
                    .noCollission().noOcclusion().noLootTable().pushReaction(PushReaction.DESTROY)));
    public static final DeferredBlock<RestingSieveBlock> RESTING_SIEVE = TRTRBlocks.BLOCKS.register("resting_sieve",
            () -> new RestingSieveBlock(BlockBehaviour.Properties.of().mapColor(MapColor.WOOD).strength(0.3F).sound(SoundType.SCAFFOLDING)
                    .noOcclusion().noLootTable().pushReaction(PushReaction.DESTROY)));
    public static final DeferredBlock<ScrapingBeamBlock> SCRAPING_BEAM = TRTRBlocks.BLOCKS.register("scraping_beam",
            () -> new ScrapingBeamBlock(BlockBehaviour.Properties.of().mapColor(MapColor.WOOD).strength(1.0F).sound(SoundType.WOOD)
                    .noOcclusion()));
    public static final DeferredItem<BlockItem> SCRAPING_BEAM_ITEM = TRTRItems.ITEMS.registerSimpleBlockItem(SCRAPING_BEAM);
    public static final DeferredBlock<ChoppingBlockBlock> CHOPPING_BLOCK = TRTRBlocks.BLOCKS.register("chopping_block",
            () -> new ChoppingBlockBlock(BlockBehaviour.Properties.of().mapColor(MapColor.WOOD).strength(1.2F).sound(SoundType.WOOD)
                    .noOcclusion()));
    public static final DeferredItem<BlockItem> CHOPPING_BLOCK_ITEM = TRTRItems.ITEMS.registerSimpleBlockItem(CHOPPING_BLOCK);

    /** 敲坏的燧石留下的碎片（{@link Sherds}）。 */
    public static final DeferredItem<net.minecraft.world.item.Item> FLINT_CHIPS = TRTRItems.ITEMS.registerSimpleItem("flint_chips");

    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<HandworkBlockEntity>> ENTITY =
            TRTRBlockEntities.TYPES.register("handwork", () -> BlockEntityType.Builder
                    .of(HandworkBlockEntity::new, ORE_ON_ROCK.get(), RESTING_SIEVE.get(), SCRAPING_BEAM.get(), CHOPPING_BLOCK.get()).build(null));

    private static final VoxelShape ORE_SPOT = Block.box(2, 0, 2, 14, 3, 14);

    public static void init(IEventBus modBus) {
        // 燧石是隐晶质的二氧化硅，和石英砂一样能当掺料、玻璃料。
        com.trtr.component.Compositions.registerDefault(stack -> stack.is(FLINT_CHIPS.get())
                ? com.trtr.chem.Mixture.of(com.trtr.chem.Heat.AMBIENT_K, com.trtr.chem.TRTRSubstances.SILICA, 2) : null);
        WorkSpots.registerTarget(HandworkModule::oreSpot);
        WorkSpots.registerTarget(HandworkModule::sieveSpot);
    }

    /** 矿块能放上准星指着的石面。 */
    @Nullable
    private static WorkSpots.Spot oreSpot(Level level, Player player, @Nullable BlockHitResult hit) {
        if (hit == null) return null;
        for (InteractionHand hand : InteractionHand.values()) {
            if (OreOnRockBlock.putting(level, hit.getBlockPos(), hit.getDirection(), player, hand) && OreOnRockBlock.isHard(level, hit.getBlockPos())) {
                return new WorkSpots.Spot(hit.getBlockPos().above(), ORE_SPOT);
            }
        }
        return null;
    }

    /** 筛子能搁进准星指着的水里。 */
    @Nullable
    private static WorkSpots.Spot sieveSpot(Level level, Player player, @Nullable BlockHitResult hit) {
        for (InteractionHand hand : InteractionHand.values()) {
            BlockPos water = SieveItem.restingPlace(level, player, hand);
            if (water != null) return new WorkSpots.Spot(water, RestingSieveBlock.SHAPE);
        }
        return null;
    }

    /** 矿块都是普通物品，原版的粗矿也算；方块自己没有接走这一下，才往石面上放。 */
    @SubscribeEvent
    public static void onUseOre(UseItemOnBlockEvent event) {
        Player player = event.getPlayer();
        Level level = event.getLevel();
        if (event.getUsePhase() != UseItemOnBlockEvent.UsePhase.ITEM_AFTER_BLOCK || player == null || event.getFace() != Direction.UP
                || !OreOnRockBlock.putting(level, event.getPos(), event.getFace(), player, event.getHand())
                || !player.getAbilities().mayBuild || !level.mayInteract(player, event.getPos().above())) {
            return;
        }
        if (!OreOnRockBlock.isHard(level, event.getPos())) {
            if (!level.isClientSide()) player.displayClientMessage(Component.translatable("message.trtr.rock_too_soft"), true);
            event.cancelWithResult(ItemInteractionResult.CONSUME);
            return;
        }
        if (!level.isClientSide()) OreOnRockBlock.put(level, event.getPos(), player, event.getItemStack());
        event.cancelWithResult(ItemInteractionResult.sidedSuccess(level.isClientSide()));
    }

    private HandworkModule() {}
}
