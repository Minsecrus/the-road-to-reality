package com.trtr.signal;

import com.trtr.TRTRBlocks;
import com.trtr.TRTRComponents;
import com.trtr.TRTRItems;
import com.trtr.module.Module;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.material.MapColor;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.tick.LevelTickEvent;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredItem;

/** 仪表线和表笔（docs/052）。接在线上的变送器、记录仪、执行机构在 {@code control} 里。 */
@Module
public final class SignalModule {
    public static final DeferredBlock<SignalWireBlock> SIGNAL_WIRE = TRTRBlocks.BLOCKS.register("signal_wire", () -> new SignalWireBlock(
            BlockBehaviour.Properties.of().mapColor(MapColor.NONE).strength(0.3F).sound(SoundType.WOOL).noOcclusion().noCollission()));
    public static final DeferredItem<TestLeadsItem> TEST_LEADS = TRTRItems.ITEMS.registerItem("test_leads", TestLeadsItem::new);

    /** 蜂鸣器夹在哪里。 */
    public static final DeferredHolder<DataComponentType<?>, DataComponentType<GlobalPos>> CLIPPED = TRTRComponents.COMPONENTS.registerComponentType(
            "clipped_to", builder -> builder.persistent(GlobalPos.CODEC).networkSynchronized(GlobalPos.STREAM_CODEC));

    static {
        TRTRItems.ITEMS.registerSimpleBlockItem(SIGNAL_WIRE);
    }

    public static void init(IEventBus modBus) {
        NeoForge.EVENT_BUS.addListener(LevelTickEvent.Post.class, event -> {
            if (event.getLevel() instanceof ServerLevel level && level.getGameTime() % 40 == 17) SignalLines.get(level).keepLoaded();
        });
    }

    private SignalModule() {}
}
