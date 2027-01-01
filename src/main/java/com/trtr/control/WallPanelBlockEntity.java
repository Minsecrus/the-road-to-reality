package com.trtr.control;

import java.util.List;

import com.trtr.signal.SignalLines;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;

/**
 * 控制屏上各样东西共有的一面：屏后那条线、铭牌、左右上下接着的电源小母线、往客户端送的那几样。
 * 铭牌上的字自己会找：线那头是什么，就写什么；拿命过名的命名牌点它，就照牌子写。
 */
public abstract class WallPanelBlockEntity extends ControllerBlockEntity {
    private String label = "";
    /** 线那头是什么。线那头没加载时照着上回的写。 */
    private Component found = Component.empty();

    protected WallPanelBlockEntity(BlockEntityType<?> type, BlockPos pos, BlockState state) {
        super(type, pos, state);
    }

    /** 手点在面上：u 从左到右，v 从下到上，都是 0～1。 */
    protected abstract void press(Player player, double u, double v);

    public void label(String text) {
        label = text;
        sync();
    }

    public Component plate() {
        return label.isEmpty() ? found : Component.literal(label);
    }

    /** 屏上几块共用一条小母线：上下左右都通，正面和背后不通。背后是被控的设备，不能从它那里取电。 */
    @Override
    public boolean connects(Direction side) {
        return side.getAxis() != facing().getAxis();
    }

    @Override
    public void pickMeasure() {
    }

    @Override
    protected void second(boolean powered) {
        name();
    }

    /** 顺着线看看那头是什么。 */
    private void name() {
        Component now = found;
        if (wired() && level instanceof ServerLevel server) {
            for (SignalLines.Face face : SignalLines.get(server).others(worldPosition, facing().getOpposite())) {
                if (!level.isLoaded(face.pos())) return;
                now = called(face.pos());
                break;
            }
        } else if (!wired() && level != null && level.isLoaded(measuredPos()) && !level.getBlockState(measuredPos()).isAir()) {
            now = called(measuredPos());
        }
        if (now.equals(found)) return;
        found = now;
        sync();
    }

    /** “熔断器 (12, -30)”；变送器写它量着的那台设备和那个量。 */
    private Component called(BlockPos pos) {
        if (level.getBlockEntity(pos) instanceof MountedBlockEntity head && level.isLoaded(head.measuredPos())) {
            return Component.translatable("message.trtr.wall.measured", level.getBlockState(head.measuredPos()).getBlock().getName(), head.scale().label());
        }
        return Component.translatable("message.trtr.wall.at", level.getBlockState(pos).getBlock().getName(), pos.getX(), pos.getZ());
    }

    // ---- 手

    @Override
    public boolean wants(ItemStack held) {
        return held.is(Items.NAME_TAG) && held.has(DataComponents.CUSTOM_NAME);
    }

    @Override
    public void use(Player player, InteractionHand hand, ItemStack held) {
        label(held.getHoverName().getString());
        held.consume(1, player);
    }

    @Override
    public MenuType<ControlMenu> menu() {
        return null;
    }

    @Override
    public CompoundTag panel(HolderLookup.Provider registries) {
        return common(registries);
    }

    @Override
    public void act(ServerPlayer player, Panel.Action action) {
    }

    @Override
    protected void note(ServerPlayer player) {
    }

    @Override
    protected void report(List<Component> lines) {
        lines.add(plate());
    }

    // ---- 客户端画面上看得见的

    /** 客户端画指针、铭牌要的那几样变了。 */
    protected final void sync() {
        setChanged();
        if (level != null && !level.isClientSide()) level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), Block.UPDATE_CLIENTS);
    }

    /** 只送画面上看得见的。 */
    protected void look(CompoundTag tag) {
    }

    protected void seen(CompoundTag tag) {
    }

    @Override
    public CompoundTag getUpdateTag(HolderLookup.Provider registries) {
        CompoundTag tag = new CompoundTag();
        tag.putBoolean("seen", true);
        tag.putString("plate", Component.Serializer.toJson(plate(), registries));
        look(tag);
        return tag;
    }

    @Override
    public Packet<ClientGamePacketListener> getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this);
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        tag.putString("label", label);
        tag.putString("found", Component.Serializer.toJson(found, registries));
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        if (tag.getBoolean("seen")) {
            Component plate = Component.Serializer.fromJson(tag.getString("plate"), registries);
            label = "";
            found = plate == null ? Component.empty() : plate;
            seen(tag);
            return;
        }
        super.loadAdditional(tag, registries);
        label = tag.getString("label");
        Component was = tag.contains("found") ? Component.Serializer.fromJson(tag.getString("found"), registries) : null;
        found = was == null ? Component.empty() : was;
    }
}
