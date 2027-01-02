package com.trtr.control;

import java.util.function.Supplier;

import com.trtr.TRTRBlockEntities;
import com.trtr.TRTRBlocks;
import com.trtr.TRTRItems;
import com.trtr.TRTRMenus;
import com.trtr.TRTRRecipes;
import com.trtr.module.Module;
import net.minecraft.network.chat.Component;
import net.minecraft.world.flag.FeatureFlags;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.item.crafting.SimpleCraftingRecipeSerializer;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.material.MapColor;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredItem;

/**
 * 自动控制（docs/052）：守住一个数的过程调节器，照步序表走的可编程控制器，把读数送上仪表线的变送器和发讯器，
 * 画在纸上的记录仪，听信号拨阀的执行机构。传感器、接触器、电磁阀、继电器逻辑都是现成的。线在 {@code signal} 里。
 */
@Module
public final class ControlModule {
    public static final DeferredItem<ProgramCardItem> PROGRAM_CARD =
            TRTRItems.ITEMS.registerItem("program_card", ProgramCardItem::new);

    public static final DeferredBlock<ControlBlock> PROCESS_CONTROLLER = block("process_controller",
            () -> new ControlBlock(metal(), ControlBlock.Kind.CONTROLLER, Block.box(0, 0, 0, 16, 16, 16), ProcessControllerBlockEntity::new));
    public static final DeferredBlock<ControlBlock> PROGRAMMABLE_CONTROLLER = block("programmable_controller",
            () -> new ControlBlock(metal(), ControlBlock.Kind.SEQUENCER, Block.box(0, 0, 0, 16, 16, 16), SequencerBlockEntity::new));

    public static final DeferredBlock<ControlBlock> NUMERIC_CONTROLLER = block("numeric_controller",
            () -> new ControlBlock(metal(), ControlBlock.Kind.NUMERIC, Block.box(0, 0, 0, 16, 16, 16), NumericControllerBlockEntity::new));
    public static final DeferredItem<TapeItem> PUNCHED_TAPE = TRTRItems.ITEMS.registerItem("punched_tape", TapeItem::new);
    public static final DeferredBlock<RobotArmBlock> ROBOT_ARM = block("robot_arm", () -> new RobotArmBlock(metal()));
    public static final DeferredItem<TeachPendantItem> TEACH_PENDANT = TRTRItems.ITEMS.registerItem("teach_pendant", TeachPendantItem::new);
    public static final DeferredItem<GripperItem> JAW_GRIPPER = gripper("jaw_gripper", com.trtr.process.Manipulator.Grip.JAWS), SUCTION_GRIPPER = gripper("suction_gripper", com.trtr.process.Manipulator.Grip.SUCTION),
            MAGNET_GRIPPER = gripper("magnet_gripper", com.trtr.process.Manipulator.Grip.MAGNET);
    /** 又平又光、吸盘吸得住的。 */
    public static final net.minecraft.tags.TagKey<net.minecraft.world.item.Item> FLAT = net.minecraft.tags.TagKey.create(net.minecraft.core.registries.Registries.ITEM,
            net.minecraft.resources.ResourceLocation.fromNamespaceAndPath(com.trtr.TRTR.MODID, "flat"));
    public static final DeferredBlock<ControlBlock> CHART_RECORDER = block("chart_recorder",
            () -> new ControlBlock(metal(), ControlBlock.Kind.RECORDER, Block.box(0, 0, 0, 16, 16, 16), RecorderBlockEntity::new));
    public static final DeferredBlock<ControlBlock> POSITIONER = block("positioner",
            () -> new ControlBlock(metal(), ControlBlock.Kind.POSITIONER, Block.box(2, 0, 2, 14, 14, 14), PositionerBlockEntity::new));
    public static final DeferredBlock<MountedBlock> TRANSMITTER = block("transmitter", () -> new MountedBlock(metal(), false, SenderBlockEntity::new));
    public static final DeferredBlock<MountedBlock> IMPULSE_SENDER = block("impulse_sender", () -> new MountedBlock(metal(), true, ImpulseBlockEntity::new));
    // —— 控制屏 ——
    public static final DeferredBlock<WallBlock> WALL_METER = block("wall_meter", () -> new WallBlock.Meter(metal()));
    public static final DeferredBlock<WallBlock> WALL_LAMP = block("signal_lamp", () -> new WallBlock.Lamp(metal()));
    public static final DeferredBlock<WallBlock> WALL_BUTTON = block("wall_button", () -> new WallBlock.Button(metal()));
    public static final DeferredBlock<WallBlock> WALL_SETTER = block("hand_station", () -> new WallBlock(metal(), WallBlock.Kind.SETTER, WallSetterBlockEntity::new));
    public static final DeferredBlock<WallBlock> EVENT_RECORDER = block("event_recorder", () -> new WallBlock(metal(), WallBlock.Kind.EVENTS, EventRecorderBlockEntity::new));
    public static final DeferredBlock<WallBlock> WALL_MIMIC = block("mimic_panel", () -> new WallBlock.Mimic(metal()));
    public static final DeferredBlock<LoadSwitchBlock> LOAD_SWITCH = block("load_switch", () -> new LoadSwitchBlock(metal()));
    public static final DeferredBlock<AuxiliaryRelayBlock> AUXILIARY_RELAY = block("auxiliary_relay", () -> new AuxiliaryRelayBlock(metal()));
    /** 存储板：插在可编程控制器、数控柜里，记数。 */
    public static final DeferredItem<net.minecraft.world.item.Item> MEMORY_BOARD = TRTRItems.ITEMS.registerSimpleItem("memory_board", new net.minecraft.world.item.Item.Properties().stacksTo(16));
    public static final DeferredItem<ChartStripItem> CHART_STRIP = TRTRItems.ITEMS.registerItem("chart_strip", ChartStripItem::new);

    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<RecorderBlockEntity>> RECORDER_ENTITY =
            entity("chart_recorder", RecorderBlockEntity::new, CHART_RECORDER);
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<PositionerBlockEntity>> POSITIONER_ENTITY =
            entity("positioner", PositionerBlockEntity::new, POSITIONER);
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<SenderBlockEntity>> TRANSMITTER_ENTITY =
            entity("signal_transmitter", SenderBlockEntity::new, TRANSMITTER);
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<ImpulseBlockEntity>> IMPULSE_SENDER_ENTITY =
            entity("impulse_sender", ImpulseBlockEntity::new, IMPULSE_SENDER);
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<ProcessControllerBlockEntity>> CONTROLLER_ENTITY =
            entity("process_controller", ProcessControllerBlockEntity::new, PROCESS_CONTROLLER);
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<SequencerBlockEntity>> SEQUENCER_ENTITY =
            entity("programmable_controller", SequencerBlockEntity::new, PROGRAMMABLE_CONTROLLER);

    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<NumericControllerBlockEntity>> NUMERIC_ENTITY = entity("numeric_controller", NumericControllerBlockEntity::new, NUMERIC_CONTROLLER);
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<RobotArmBlockEntity>> ROBOT_ARM_ENTITY = entity("robot_arm", RobotArmBlockEntity::new, ROBOT_ARM);
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<WallMeterBlockEntity>> WALL_METER_ENTITY = entity("wall_meter", WallMeterBlockEntity::new, WALL_METER);
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<WallLampBlockEntity>> WALL_LAMP_ENTITY = entity("signal_lamp", WallLampBlockEntity::new, WALL_LAMP);
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<WallButtonBlockEntity>> WALL_BUTTON_ENTITY = entity("wall_button", WallButtonBlockEntity::new, WALL_BUTTON);
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<WallSetterBlockEntity>> WALL_SETTER_ENTITY = entity("hand_station", WallSetterBlockEntity::new, WALL_SETTER);
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<EventRecorderBlockEntity>> EVENT_RECORDER_ENTITY = entity("event_recorder", EventRecorderBlockEntity::new, EVENT_RECORDER);
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<WallMimicBlockEntity>> WALL_MIMIC_ENTITY = entity("mimic_panel", WallMimicBlockEntity::new, WALL_MIMIC);
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<LoadSwitchBlockEntity>> LOAD_SWITCH_ENTITY = entity("load_switch", LoadSwitchBlockEntity::new, LOAD_SWITCH);
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<AuxiliaryRelayBlockEntity>> AUXILIARY_RELAY_ENTITY = entity("auxiliary_relay", AuxiliaryRelayBlockEntity::new, AUXILIARY_RELAY);

    public static final DeferredHolder<MenuType<?>, MenuType<ControlMenu>> CONTROLLER_MENU = menu("process_controller", () -> ControlModule.CONTROLLER_MENU.get());
    public static final DeferredHolder<MenuType<?>, MenuType<ControlMenu>> SEQUENCER_MENU = menu("programmable_controller", () -> ControlModule.SEQUENCER_MENU.get());
    public static final DeferredHolder<MenuType<?>, MenuType<ControlMenu>> NUMERIC_MENU = menu("numeric_controller", () -> ControlModule.NUMERIC_MENU.get());
    public static final DeferredHolder<MenuType<?>, MenuType<ControlMenu>> RECORDER_MENU = menu("chart_recorder", () -> ControlModule.RECORDER_MENU.get());
    /** 变送器、发讯器、执行机构的铭牌。 */
    public static final DeferredHolder<MenuType<?>, MenuType<ControlMenu>> HEAD_MENU = menu("signal_head", () -> ControlModule.HEAD_MENU.get());
    public static final DeferredHolder<MenuType<?>, MenuType<ControlMenu>> WALL_METER_MENU = menu("wall_meter", () -> ControlModule.WALL_METER_MENU.get());
    public static final DeferredHolder<MenuType<?>, MenuType<ControlMenu>> LOAD_SWITCH_MENU = menu("load_switch", () -> ControlModule.LOAD_SWITCH_MENU.get());
    public static final DeferredHolder<MenuType<?>, MenuType<ControlMenu>> EVENTS_MENU = menu("event_recorder", () -> ControlModule.EVENTS_MENU.get());

    public static final DeferredHolder<RecipeSerializer<?>, RecipeSerializer<CardCopyRecipe>> CARD_COPY =
            TRTRRecipes.SERIALIZERS.register("program_card_copy", () -> new SimpleCraftingRecipeSerializer<>(CardCopyRecipe::new));

    public static void init(IEventBus modBus) {
        Program.PROGRAM.getId(); // registers the component
        Tape.TAPE.getId();
        TeachPendantItem.register();
        Chart.CHART.getId();
    }

    /** 一步写成一句话：按住的输出、走完的条件。channel 为 null 时读数不带单位（卡上的提示框）。 */
    static Component describe(Program.Step step, Channel channel) {
        Component held = step.outputs() == 0 ? Component.translatable("message.trtr.control.outputs_none")
                : Component.translatable("message.trtr.control.outputs", outputs(step));
        Component test = switch (step.test()) {
            case WAIT -> Component.translatable("message.trtr.control.test.wait", plain(step.value()));
            case ABOVE -> Component.translatable("message.trtr.control.test.above", reading(step.value(), channel));
            case BELOW -> Component.translatable("message.trtr.control.test.below", reading(step.value(), channel));
            case INPUT -> Component.translatable("message.trtr.control.test.input", plain(step.value()));
            case ALWAYS -> Component.translatable("message.trtr.control.test.always");
            case REACHED -> Component.translatable("message.trtr.control.test.reached", step.register() + 1, plain(step.value()));
        };
        Component line = Component.translatable("message.trtr.control.step", held, test, step.next() + 1);
        return step.op() == com.trtr.process.Registers.Op.NONE ? line : Component.empty().append(line).append(Component.translatable("message.trtr.control.op." + step.op().key(), step.register() + 1));
    }

    private static Component reading(double value, Channel channel) {
        return channel == null ? Component.literal(plain(value)) : channel.show(value);
    }

    /** 整数不写小数点。 */
    public static String plain(double value) {
        return value == Math.rint(value) ? String.valueOf(Math.round(value)) : String.valueOf(Math.round(value * 1000) / 1000.0);
    }

    private static String outputs(Program.Step step) {
        StringBuilder text = new StringBuilder();
        for (int k = 0; k < Program.OUTPUTS; k++) {
            if (step.holds(k)) text.append(text.isEmpty() ? "" : " ").append(k + 1);
        }
        return text.toString();
    }

    // —— 登记的助手 ——
    private static <B extends Block> DeferredBlock<B> block(String name, Supplier<B> supplier) {
        DeferredBlock<B> block = TRTRBlocks.BLOCKS.register(name, supplier);
        TRTRItems.ITEMS.registerSimpleBlockItem(block);
        return block;
    }

    private static DeferredItem<GripperItem> gripper(String name, com.trtr.process.Manipulator.Grip grip) {
        return TRTRItems.ITEMS.registerItem(name, properties -> new GripperItem(properties, grip));
    }

    private static BlockBehaviour.Properties metal() {
        return BlockBehaviour.Properties.of().mapColor(MapColor.METAL).strength(2.5F).sound(SoundType.METAL).noOcclusion();
    }

    private static DeferredHolder<MenuType<?>, MenuType<ControlMenu>> menu(String name, Supplier<MenuType<ControlMenu>> self) {
        return TRTRMenus.MENUS.register(name, () -> new MenuType<>((id, inventory) -> new ControlMenu(self.get(), id, inventory, null), FeatureFlags.DEFAULT_FLAGS));
    }

    @SafeVarargs
    private static <E extends BlockEntity> DeferredHolder<BlockEntityType<?>, BlockEntityType<E>> entity(String name,
            BlockEntityType.BlockEntitySupplier<E> factory, Supplier<? extends Block>... blocks) {
        return TRTRBlockEntities.TYPES.register(name, () -> {
            Block[] valid = new Block[blocks.length];
            for (int i = 0; i < blocks.length; i++) valid[i] = blocks[i].get();
            return BlockEntityType.Builder.of(factory, valid).build(null);
        });
    }

    private ControlModule() {}
}
