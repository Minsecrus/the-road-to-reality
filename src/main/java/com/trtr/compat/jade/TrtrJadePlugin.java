package com.trtr.compat.jade;

import java.util.List;

import com.trtr.TRTR;
import com.trtr.block.CharcoalHeapBlock;
import com.trtr.block.CrucibleFurnaceBlock;
import com.trtr.block.DryingRackBlock;
import com.trtr.block.FirewoodStackBlock;
import com.trtr.block.KilnBlock;
import com.trtr.block.entity.FirewoodStackBlockEntity;
import com.trtr.block.entity.ThermalBlockEntity;
import com.trtr.forge.ForgeHearthBlock;
import com.trtr.lime.FurnaceCoreBlock;
import com.trtr.lime.SlakingPitBlock;
import com.trtr.lime.SlakingPitBlockEntity;
import com.trtr.multiblock.FurnaceBlockEntity;
import com.trtr.power.MechBlock;
import com.trtr.power.MechanicalBlockEntity;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.block.Block;
import snownee.jade.api.BlockAccessor;
import snownee.jade.api.IBlockComponentProvider;
import snownee.jade.api.IServerDataProvider;
import snownee.jade.api.ITooltip;
import snownee.jade.api.IWailaClientRegistration;
import snownee.jade.api.IWailaCommonRegistration;
import snownee.jade.api.IWailaPlugin;
import snownee.jade.api.WailaPlugin;
import snownee.jade.api.config.IPluginConfig;

/**
 * Jade 插件（可选依赖）。只由 Jade 通过 {@link WailaPlugin} 注解发现并加载；模组自己的代码不引用本类。
 * 文字在服务端由 {@link DeviceStatus} 按提问的玩家生成，客户端只负责显示。
 */
@WailaPlugin
public class TrtrJadePlugin implements IWailaPlugin {
    static final ResourceLocation DEVICE_STATUS = ResourceLocation.fromNamespaceAndPath(TRTR.MODID, "device_status");
    static final ResourceLocation BLOCK_STATE = ResourceLocation.fromNamespaceAndPath(TRTR.MODID, "block_state");
    private static final String DATA_KEY = "trtr_status";

    @Override
    public void register(IWailaCommonRegistration registration) {
        // Jade matches by class hierarchy: ThermalBlockEntity covers kiln, crucible furnace and forge hearth;
        // FurnaceBlockEntity covers the masonry cores (kiln hearth, glass furnace) and the annealing oven.
        for (Class<?> type : List.of(ThermalBlockEntity.class, FurnaceBlockEntity.class, FirewoodStackBlockEntity.class,
                SlakingPitBlockEntity.class, MechanicalBlockEntity.class)) {
            registration.registerBlockDataProvider(ServerStatus.INSTANCE, type);
        }
    }

    @Override
    public void registerClient(IWailaClientRegistration registration) {
        for (Class<? extends Block> block : List.<Class<? extends Block>>of(KilnBlock.class, CrucibleFurnaceBlock.class,
                ForgeHearthBlock.class, FirewoodStackBlock.class, FurnaceCoreBlock.class, SlakingPitBlock.class, MechBlock.class)) {
            registration.registerBlockComponent(StatusTooltip.INSTANCE, block);
        }
        registration.registerBlockComponent(StateTooltip.INSTANCE, DryingRackBlock.class);
        registration.registerBlockComponent(StateTooltip.INSTANCE, CharcoalHeapBlock.class);
    }

    /** 服务端：把 {@link DeviceStatus} 的几行文字序列化进同步数据。 */
    enum ServerStatus implements IServerDataProvider<BlockAccessor> {
        INSTANCE;

        @Override
        public void appendServerData(CompoundTag data, BlockAccessor accessor) {
            if (accessor.getBlockEntity() == null) return;
            HolderLookup.Provider registries = accessor.getLevel().registryAccess();
            ListTag lines = new ListTag();
            for (Component line : DeviceStatus.lines(accessor.getBlockEntity(), accessor.getPlayer())) {
                lines.add(StringTag.valueOf(Component.Serializer.toJson(line, registries)));
            }
            if (!lines.isEmpty()) {
                data.put(DATA_KEY, lines);
            }
        }

        @Override
        public ResourceLocation getUid() {
            return DEVICE_STATUS;
        }
    }

    /** 客户端：显示服务端送来的几行。服务器没装 Jade 时没有数据，什么也不加。 */
    enum StatusTooltip implements IBlockComponentProvider {
        INSTANCE;

        @Override
        public void appendTooltip(ITooltip tooltip, BlockAccessor accessor, IPluginConfig config) {
            CompoundTag data = accessor.getServerData();
            if (!data.contains(DATA_KEY, Tag.TAG_LIST)) return;
            HolderLookup.Provider registries = accessor.getLevel().registryAccess();
            ListTag lines = data.getList(DATA_KEY, Tag.TAG_STRING);
            for (int i = 0; i < lines.size(); i++) {
                Component line = Component.Serializer.fromJson(lines.getString(i), registries);
                if (line != null) tooltip.add(line);
            }
        }

        @Override
        public ResourceLocation getUid() {
            return DEVICE_STATUS;
        }
    }

    /** 客户端：晾皮架、炭堆的状态就在方块状态里，不用问服务端。 */
    enum StateTooltip implements IBlockComponentProvider {
        INSTANCE;

        @Override
        public void appendTooltip(ITooltip tooltip, BlockAccessor accessor, IPluginConfig config) {
            Component line = DeviceStatus.stateLine(accessor.getBlockState());
            if (line != null) tooltip.add(line);
        }

        @Override
        public ResourceLocation getUid() {
            return BLOCK_STATE;
        }
    }
}
